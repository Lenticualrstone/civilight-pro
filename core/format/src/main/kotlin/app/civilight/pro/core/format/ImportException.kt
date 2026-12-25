package app.civilight.pro.core.format

import java.io.IOException

/** 가져오지 못한 까닭. 어느 쪽이든 기기의 프로젝트는 그대로다. */
enum class ImportFail {
    /** `.cvlt`가 아님. */
    NotCivilight,
    /** 파일이 중간에서 끊김. */
    Truncated,
    /** 내용이 망가졌거나 꼭 있어야 할 것이 없음. */
    Broken,
    /** 파일이 상한보다 크거나 기기에 풀 자리가 없음. */
    TooBig,
    /** 웹에서 고치는 중. */
    Locked,
}

/** 가져오기 실패. [message]는 화면에 그대로 쓸 수 있는 한 줄(까닭 · 할 일). */
class ImportException(
    val reason: ImportFail,
    message: String = text(reason),
    cause: Throwable? = null,
) : IOException(message, cause) {
    private companion object {
        fun text(r: ImportFail) = when (r) {
            ImportFail.NotCivilight -> "Civilight 파일(.cvlt)이 아님 · 다른 파일 선택"
            ImportFail.Truncated -> "파일이 중간에서 끊김 · 파일을 다시 받은 뒤 가져오기"
            ImportFail.Broken -> "파일 내용이 손상됨 · 다른 파일 선택"
            ImportFail.TooBig -> "파일이 너무 큼 · 다른 파일 선택"
            ImportFail.Locked -> "웹에서 고치는 중 · 연결을 끊은 뒤 가져오기"
        }
    }
}

/** 저장 공간이 모자라 실패했는지: 오류에 그렇게 적혀 있거나 남은 공간([usable] 바이트)이 거의 없다. */
fun isNoSpace(error: Throwable, usable: Long): Boolean {
    if (usable < 1024 * 1024) return true
    return generateSequence(error) { it.cause }.take(8).any { e ->
        val m = e.message.orEmpty()
        "ENOSPC" in m || "No space left" in m
    }
}
