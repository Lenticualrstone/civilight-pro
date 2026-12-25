package app.civilight.pro.core.link

import java.util.Base64

/**
 * QR 글 `CVL1.<방 12바이트 base64url>.<비밀 16바이트 base64url>`.
 * 웹이 5분마다 새로 만들고, 휴대폰이 찍어(지금은 붙여 넣어) 같은 방에 들어온다.
 */
class LinkCode private constructor(
    /** 방 번호(무작위 12바이트). 중계 주제 이름과 열쇠 만들기의 salt로 쓴다. */
    internal val room: ByteArray,
    /** 비밀(16바이트). 중계 서버는 보지 못한다 — 쪽지 열쇠의 재료. */
    internal val secret: ByteArray,
) {
    /** MQTT 주제 `civilight/link/v1/<방 hex>`. */
    internal val topic: String get() = TOPIC_PREFIX + room.toHex()

    /** 화면 표시용 — 비밀은 보이지 않는다. */
    val roomHint: String get() = room.toHex().take(8)

    internal val roomText: String get() = ENCODER.encodeToString(room)
    /** 이어진 채널과 이 휴대폰의 장부([KeptBook])에만 쓴다. 기록에 남기지 않는다. */
    internal val secretText: String get() = ENCODER.encodeToString(secret)

    companion object {
        internal const val TOPIC_PREFIX = "civilight/link/v1/"
        private val PATTERN = Regex("^CVL1\\.([A-Za-z0-9_-]+)\\.([A-Za-z0-9_-]+)$")

        private val ENCODER = Base64.getUrlEncoder().withoutPadding()

        /** 새 방과 새 비밀(「이 컴퓨터 기억」). */
        internal fun fresh() = LinkCode(randomBytes(12), randomBytes(16))

        internal fun of(room: String?, secret: String?): LinkCode? = parse("CVL1.$room.$secret")

        /** 글이 연결 코드가 아니면 null. 앞뒤 공백 · 줄바꿈은 무시한다. */
        fun parse(text: String): LinkCode? {
            val m = PATTERN.matchEntire(text.trim()) ?: return null
            val dec = Base64.getUrlDecoder() // '=' 없이도 읽는다
            val room = runCatching { dec.decode(m.groupValues[1]) }.getOrNull() ?: return null
            val secret = runCatching { dec.decode(m.groupValues[2]) }.getOrNull() ?: return null
            if (room.size != 12 || secret.size != 16) return null
            return LinkCode(room, secret)
        }
    }
}

internal fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it.toInt() and 0xff) }
