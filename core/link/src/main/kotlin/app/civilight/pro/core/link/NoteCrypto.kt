package app.civilight.pro.core.link

import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 중계로 오가는 쪽지의 암호(웹 link.js의 deriveKey · seal · open과 같다).
 * - 열쇠 = HKDF-SHA256(비밀, salt = 방 바이트, info = `civilight-link-v1`) → 32바이트(AES-256)
 * - 쪽지 = IV(12) ‖ AES-256-GCM(JSON 글, 인증 꼬리 16바이트)
 * 못 여는 쪽지(다른 방 · 위조 · 깨짐)는 null — 버린다.
 */
internal class NoteKey(secret: ByteArray, room: ByteArray) {
    private val key = SecretKeySpec(hkdfSha256(secret, room, INFO, 32), "AES")

    fun seal(plain: ByteArray, iv: ByteArray = randomBytes(12)): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        return iv + c.doFinal(plain)
    }

    fun open(bytes: ByteArray): ByteArray? {
        if (bytes.size < 12 + 16) return null
        return try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, 12))
            c.doFinal(bytes, 12, bytes.size - 12)
        } catch (e: Exception) {
            null
        }
    }

    companion object {
        private val INFO = "civilight-link-v1".toByteArray(Charsets.UTF_8)
    }
}

/** RFC 5869 HKDF(HMAC-SHA256). salt가 비면 해시 길이만큼 0. */
internal fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec(if (salt.isEmpty()) ByteArray(32) else salt, "HmacSHA256"))
    val prk = mac.doFinal(ikm)
    mac.init(SecretKeySpec(prk, "HmacSHA256"))
    val out = ByteArrayOutputStream()
    var t = ByteArray(0)
    var i = 1
    while (out.size() < length) {
        mac.update(t)
        mac.update(info)
        mac.update(i.toByte())
        t = mac.doFinal()
        out.write(t)
        i++
    }
    return out.toByteArray().copyOf(length)
}

private val random = SecureRandom()

internal fun randomBytes(n: Int): ByteArray = ByteArray(n).also { random.nextBytes(it) }
