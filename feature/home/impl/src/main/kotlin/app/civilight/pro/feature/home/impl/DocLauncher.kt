package app.civilight.pro.feature.home.impl

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull

/*
 * 시스템 파일 고르기(SAF: ACTION_OPEN_DOCUMENT · ACTION_CREATE_DOCUMENT).
 *
 * 이 모듈의 컴파일 경로에는 androidx.activity(activity-compose)가 없어서
 * rememberLauncherForActivityResult를 쓸 수 없다. 그래서 프레임워크의 머리 없는(headless) Fragment가
 * startActivityForResult를 대신 부르고, 결과는 모듈 전역 보관함([DocResults])으로 돌려준다.
 * 파일 고르는 사이 기기를 펼치거나 접어 화면이 다시 만들어져도, 같은 [tag]로 다시 구독한 화면이 결과를 받는다.
 *
 * activity-compose가 이 모듈에 들어오면 rememberLauncherForActivityResult로 바꾸면 된다(호출하는 쪽은 그대로).
 */

/** 고른 결과 하나. [extra] = 부를 때 넘긴 값(예: 내보낼 프로젝트 id). 취소면 [uri]가 null. */
internal data class DocResult(val tag: String, val uri: Uri?, val extra: String?)

internal object DocResults {
    val pending = MutableStateFlow<DocResult?>(null)
    fun deliver(r: DocResult) { pending.value = r }
    fun consume(r: DocResult) { pending.compareAndSet(r, null) }
}

/** 화면이 쓰는 손잡이. */
internal class DocLauncher(private val context: Context, private val tag: String) {
    /** 파일 열기. */
    fun open(mime: String = "*/*") = launch(Bundle().apply {
        putString(DocPickerFragment.ARG_MODE, DocPickerFragment.MODE_OPEN)
        putString(DocPickerFragment.ARG_MIME, mime)
    })

    /** 새 파일 만들기(내보내기). [name] = 추천 파일 이름. */
    fun create(mime: String, name: String, extra: String? = null) = launch(Bundle().apply {
        putString(DocPickerFragment.ARG_MODE, DocPickerFragment.MODE_CREATE)
        putString(DocPickerFragment.ARG_MIME, mime)
        putString(DocPickerFragment.ARG_NAME, name)
        putString(DocPickerFragment.ARG_EXTRA, extra)
    })

    @Suppress("DEPRECATION")
    private fun launch(args: Bundle): Boolean {
        val activity = context.findActivity() ?: return false
        val fm = activity.fragmentManager
        val fragTag = "cv-doc-$tag"
        if (fm.findFragmentByTag(fragTag) != null) return true
        args.putString(DocPickerFragment.ARG_TAG, tag)
        val f = DocPickerFragment().apply { arguments = args }
        return runCatching { fm.beginTransaction().add(f, fragTag).commitAllowingStateLoss() }.isSuccess
    }
}

/**
 * [tag]는 부르는 자리마다 고정된 이름(예: "library-open"). 결과는 [onResult]로 한 번 온다.
 * 취소하면 부르지 않는다.
 */
@Composable
internal fun rememberDocLauncher(tag: String, onResult: (uri: Uri, extra: String?) -> Unit): DocLauncher {
    val context = LocalContext.current
    val current by rememberUpdatedState(onResult)
    LaunchedEffect(tag) {
        DocResults.pending.filterNotNull().collect { r ->
            if (r.tag == tag) {
                DocResults.consume(r)
                r.uri?.let { current(it, r.extra) }
            }
        }
    }
    return remember(context, tag) { DocLauncher(context, tag) }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** 화면 없는 Fragment: 시스템 파일 화면을 띄우고 결과를 [DocResults]로 넘긴 뒤 스스로 빠진다. */
@Suppress("DEPRECATION")
class DocPickerFragment : android.app.Fragment() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return // 다시 만들어진 경우: 이미 띄웠다. 결과만 기다린다.
        val args = arguments ?: return finish(null)
        val intent = when (args.getString(ARG_MODE)) {
            MODE_CREATE -> Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = args.getString(ARG_MIME) ?: "*/*"
                putExtra(Intent.EXTRA_TITLE, args.getString(ARG_NAME))
            }
            else -> Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = args.getString(ARG_MIME) ?: "*/*"
            }
        }
        if (runCatching { startActivityForResult(intent, REQUEST) }.isFailure) finish(null)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != REQUEST) return
        finish(if (resultCode == Activity.RESULT_OK) data?.data else null)
    }

    private fun finish(uri: Uri?) {
        val args = arguments
        DocResults.deliver(DocResult(args?.getString(ARG_TAG).orEmpty(), uri, args?.getString(ARG_EXTRA)))
        runCatching { fragmentManager?.beginTransaction()?.remove(this)?.commitAllowingStateLoss() }
    }

    companion object {
        internal const val ARG_MODE = "mode"
        internal const val ARG_MIME = "mime"
        internal const val ARG_NAME = "name"
        internal const val ARG_TAG = "tag"
        internal const val ARG_EXTRA = "extra"
        internal const val MODE_OPEN = "open"
        internal const val MODE_CREATE = "create"
        private const val REQUEST = 0x4356
    }
}
