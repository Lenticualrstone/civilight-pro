package app.civilight.pro.core.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.model.Ids
import app.civilight.pro.core.model.PageBlock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.civilight.pro.core.data.saveImage

/**
 * 다른 앱의 「공유하기」로 받은 글 · 링크 · 사진 → 조사 노트의 새 메모(시안 17 3부).
 * - 제목(첫 줄)은 공유한 쪽이 준 제목([Intent.EXTRA_SUBJECT])만 쓴다. 없으면 빈 첫 줄(직접 적게).
 * - 글 안의 주소(http · https)는 링크 줄 하나로(이름 = 받은 제목). 주소를 뺀 나머지 글은 문단으로.
 * - 사진은 바로 읽어 조사 노트 폴더에 저장하고 사진 블록으로(받은 주소의 읽기 권한은 잠깐만 유효).
 * 네트워크는 쓰지 않는다(링크 미리보기 없음). 새 권한도 없다.
 */
object ShareToNote {
    private val Url = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

    /** 공유 인텐트에서 꺼낸 것. 받을 것이 없으면 null. */
    class Shared(val subject: String?, val text: String?, val image: Uri?)

    fun parse(intent: Intent?): Shared? {
        if (intent?.action != Intent.ACTION_SEND) return null
        val type = intent.type.orEmpty()
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim()?.takeIf { it.isNotEmpty() }
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val image = if (type.startsWith("image/")) streamUri(intent) else null
        if (subject == null && text == null && image == null) return null
        return Shared(subject, text, image)
    }

    @Suppress("DEPRECATION")
    private fun streamUri(intent: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)

    /** 새 메모를 만들고 그 id를 돌려준다. 아무것도 담지 못했으면 null. */
    suspend fun receive(context: Context, app: AppContainer, shared: Shared): String? {
        val notes = app.projects.notes
        notes.awaitLoaded()
        val rest = mutableListOf<PageBlock>()

        shared.text?.let { text ->
            val url = Url.find(text)?.value?.trimEnd('.', ',', ')', ']', '」')
            val remain = (if (url != null) text.replace(url, "") else text).trim()
            if (remain.isNotEmpty() && remain != shared.subject) rest += PageBlock(Ids.pageBlock(), PageBlock.Paragraph, remain)
            if (url != null) rest += PageBlock(Ids.pageBlock(), PageBlock.Link, shared.subject.orEmpty(), target = url)
        }

        shared.image?.let { uri ->
            val path = runCatching {
                val bmp = withContext(Dispatchers.IO) { PhotoDecode.decode(context, uri) } ?: return@runCatching null
                notes.saveImage(bmp)
            }.getOrNull()
            if (path != null) rest += PageBlock(Ids.pageBlock(), PageBlock.Image, image = path)
        }

        if (shared.subject == null && rest.isEmpty()) return null
        return withContext(Dispatchers.Main) { notes.createNote(shared.subject.orEmpty(), rest).id.also { NewClues.add(it) } }
    }
}

/**
 * 조사 노트에 새로 들어온 메모(공유하기로 받음 · 새로 적음) — 목록에 처음 보일 때 「새 단서」 순간 효과를 한 번 보이고 지운다.
 * 앱이 떠 있는 동안만 기억한다(저장하지 않음).
 */
object NewClues {
    val ids = androidx.compose.runtime.mutableStateSetOf<String>()
    fun add(id: String) { ids.add(id) }
    fun seen(id: String) { ids.remove(id) }
}
