package app.civilight.pro.core.link

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** 웹(link.js)과 같은 바이트를 내는지 — 실제 휴대폰 없이 확인할 수 있는 부분. */
class LinkProtocolTest {
    private fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    // 규약 문서의 예시 코드. 값은 Node 22 Web Crypto로 link.js와 같은 호출(deriveKey · AES-GCM, IV만 고정)을 돌려 얻었다.
    private val code = "CVL1.qMBgdb70AIEtqVh4.fNW8uOaiuyUHlLL9k0ievQ"
    private val webKey = "ca7ec6606961bef0b0c2a3156892f72c01419858cd63cf1221631605acbb3976"
    private val webSealed =
        "0102030405060708090a0b0c34faca76c7432440449446ed41c87fae4df3c37edb19b230d95aa6c9d88ba14e0ef837f05ee18a70e74d7ee9" +
            "5a5af78022b030a8ee828a0678d7b23721ba4fb033d612f732492a6a88bd2e13bdec7ec98af12fcbb742bf1a6918a1ae6125907bb2e40a" +
            "de3e864d5dfa375ea1f842591d12df2320ac731a7a11"
    private val webPlain =
        """{"from":"web","id":"0011223344556677","ts":1765000000000,"t":"offer","to":"aabbccddeeff0011","sdp":"v=0"}"""

    @Test fun parsesCode() {
        val c = assertNotNull(LinkCode.parse("  $code\n"))
        assertEquals("civilight/link/v1/a8c06075bef400812da95878", c.topic)
        assertEquals(16, c.secret.size)
    }

    @Test fun rejectsOtherText() {
        assertNull(LinkCode.parse("https://example.com"))
        assertNull(LinkCode.parse("CVL1.abc.def")) // 길이가 맞지 않음
        assertNull(LinkCode.parse("CVL2.qMBgdb70AIEtqVh4.fNW8uOaiuyUHlLL9k0ievQ"))
    }

    @Test fun keyMatchesWeb() {
        val c = LinkCode.parse(code)!!
        val k = hkdfSha256(c.secret, c.room, "civilight-link-v1".toByteArray(), 32)
        assertContentEquals(hex(webKey), k)
    }

    @Test fun opensWebNoteAndSealsTheSame() {
        val c = LinkCode.parse(code)!!
        val key = NoteKey(c.secret, c.room)
        val plain = assertNotNull(key.open(hex(webSealed)))
        assertEquals(webPlain, plain.toString(Charsets.UTF_8))
        assertContentEquals(hex(webSealed), key.seal(webPlain.toByteArray(), iv = hex("0102030405060708090a0b0c")))
    }

    @Test fun dropsTamperedNote() {
        val c = LinkCode.parse(code)!!
        val bad = hex(webSealed).also { it[20] = (it[20].toInt() xor 1).toByte() }
        assertNull(NoteKey(c.secret, c.room).open(bad))
        val other = LinkCode.parse("CVL1.AAAAAAAAAAAAAAAA.fNW8uOaiuyUHlLL9k0ievQ")!!
        assertNull(NoteKey(other.secret, other.room).open(hex(webSealed)))
    }

    /** RFC 5869 부록 A.1. */
    @Test fun hkdfRfc5869Case1() {
        val okm = hkdfSha256(
            ikm = hex("0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b"),
            salt = hex("000102030405060708090a0b0c"),
            info = hex("f0f1f2f3f4f5f6f7f8f9"),
            length = 42,
        )
        assertContentEquals(
            hex("3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865"),
            okm,
        )
    }

    @Test fun mqttPacketsMatchWeb() {
        // link.js: CONNECT 가변 머리 [0,4,'M','Q','T','T',4,0x02,0,30] + 클라이언트 id
        assertContentEquals(
            byteArrayOf(0x10, 16, 0, 4, 77, 81, 84, 84, 4, 2, 0, 30, 0, 4, 'c'.code.toByte(), 'i'.code.toByte(), 'v'.code.toByte(), '-'.code.toByte()),
            MqttCodec.connect("civ-"),
        )
        assertContentEquals(
            byteArrayOf(0x82.toByte(), 8, 0, 1, 0, 3, 'a'.code.toByte(), '/'.code.toByte(), 'b'.code.toByte(), 0),
            MqttCodec.subscribe("a/b"),
        )
        // 남은 길이 200 = 0xC8 0x01(가변 길이 정수 두 바이트)
        val big = MqttCodec.publish("t", ByteArray(197))
        assertEquals(0x30, big[0].toInt())
        assertEquals(0xC8, big[1].toInt() and 0xff)
        assertEquals(0x01, big[2].toInt())
    }

    @Test fun readerJoinsSplitFrames() {
        val payload = ByteArray(300) { it.toByte() }
        val packet = MqttCodec.publish("civilight/link/v1/x", payload)
        val r = MqttCodec.Reader()
        assertEquals(0, r.feed(packet.copyOfRange(0, 2)).size)
        val connack = byteArrayOf(0x20, 2, 0, 0)
        val got = r.feed(packet.copyOfRange(2, packet.size) + connack)
        assertEquals(listOf(MqttCodec.PUBLISH, MqttCodec.CONNACK), got.map { it.type })
        assertContentEquals(payload, got[0].publishPayload())
    }

    @Test fun countsCandidatesWithoutAddresses() {
        val sdp = """
            v=0
            a=candidate:1 1 udp 2113937151 4f3a-1b.local 54321 typ host generation 0
            a=candidate:2 1 udp 2113937151 0e2d-9c.local 54322 typ host generation 0
            a=candidate:3 1 udp 1677729535 203.0.113.7 61000 typ srflx raddr 0.0.0.0 rport 0
        """.trimIndent()
        assertEquals("host 2(mDNS 2) · srflx 1", candidateSummary(sdp))
        assertEquals("없음", candidateSummary("v=0"))
    }

    @Test fun webJsonParses() {
        val m = Json.parseToJsonElement(webPlain).jsonObject
        assertEquals("offer", m.str("t"))
        assertEquals("aabbccddeeff0011", m.str("to"))
    }
}
