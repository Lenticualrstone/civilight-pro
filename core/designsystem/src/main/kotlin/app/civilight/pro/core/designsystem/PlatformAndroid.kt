package app.civilight.pro.core.designsystem

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/*
 * 기기마다 다른 것만 모은 파일. 웹 갈래(claude/qr-wireless-web)에는 같은 이름의 함수가 브라우저용으로 있다.
 * 나머지 파일은 android.*를 쓰지 않아 웹으로 그대로 옮겨진다.
 */

/** 시스템 「애니메이션 삭제」. 앱을 켠 채로 바꿔도 바로 따라간다. */
@Composable
fun rememberSystemReducedMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    fun read() = runCatching { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    var reduced by remember(resolver) { mutableStateOf(read()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { reduced = read() }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        reduced = read()
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return reduced
}

private val Fonts = CvFonts(
    ui = FontFamily(
        Font(R.font.pretendard_regular, FontWeight.Normal), Font(R.font.pretendard_medium, FontWeight.Medium),
        Font(R.font.pretendard_semibold, FontWeight.SemiBold), Font(R.font.pretendard_bold, FontWeight.Bold),
    ),
    serif = FontFamily.Serif,
    device = FontFamily.Default,
)

/** 프리텐다드(OFL, 앱에 들어 있음) · 기기의 본명조(시스템 Serif) · 기기 글꼴. */
fun platformFonts(): CvFonts = Fonts

/** 뒤로(안드로이드 뒤로 제스처 · 웹 Esc). 나중에 그려진 켜진 것 하나만 불린다. */
@Composable
fun CvBack(enabled: Boolean = true, onBack: () -> Unit) = androidx.activity.compose.BackHandler(enabled, onBack)
