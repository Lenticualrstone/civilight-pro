package app.civilight.pro.core.brand

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import app.civilight.pro.core.brand.res.Res
import app.civilight.pro.core.brand.res.ic_book_fg
import app.civilight.pro.core.brand.res.ic_book_ink_fg
import app.civilight.pro.core.brand.res.ic_book_open_fg
import app.civilight.pro.core.brand.res.ic_flame2_fg
import app.civilight.pro.core.brand.res.ic_flame_ink_fg
import app.civilight.pro.core.brand.res.ic_nib_fg
import app.civilight.pro.core.brand.res.ic_nib_flame_fg
import app.civilight.pro.core.brand.res.ic_nib_flame_mono_fg
import app.civilight.pro.core.brand.res.ic_nib_ink_fg
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/* AppIconsAndroid.kt의 웹 짝. 아이콘을 바꾸는 일은 휴대폰에만 있고, 여기서는 그림만 그린다. */

private class IconArt(val bg: Color, val fg: DrawableResource)

/** 그림은 앱의 res/drawable 그대로(tools/sync-app.py), 바탕색은 앱의 res/values/{brand_icon,book}_colors.xml과 같은 값. */
private val Arts = mapOf(
    "book" to IconArt(Color(0xFFFCFCFC), Res.drawable.ic_book_open_fg),
    "nib-flame-mono" to IconArt(Color(0xFFF1EEFB), Res.drawable.ic_nib_flame_mono_fg),
    "nib" to IconArt(Color(0xFF16151F), Res.drawable.ic_nib_fg),
    "nib-flame" to IconArt(Color(0xFFFCFCFC), Res.drawable.ic_nib_flame_fg),
    "book-flame" to IconArt(Color(0xFFFCFCFC), Res.drawable.ic_book_fg),
    "flame2" to IconArt(Color(0xFFF1EEFB), Res.drawable.ic_flame2_fg),
    "flame-ink" to IconArt(Color(0xFF202020), Res.drawable.ic_flame_ink_fg),
    "nib-ink" to IconArt(Color(0xFF202020), Res.drawable.ic_nib_ink_fg),
    "book-ink" to IconArt(Color(0xFF202020), Res.drawable.ic_book_ink_fg),
)

/** 홈 화면에 놓일 아이콘 그대로(바탕 + 앞 층, 원 마스크). 적응형 아이콘은 108 가운데 72만 보인다. */
@Composable
fun AppIconImage(id: String, modifier: Modifier = Modifier) {
    val art = Arts.getValue(AppIcons.byId(id).id)
    val fg = painterResource(art.fg)
    Canvas(modifier.clip(CircleShape)) {
        drawRect(art.bg)
        val side = size.minDimension * 108f / 72f
        translate((size.width - side) / 2f, (size.height - side) / 2f) { with(fg) { draw(Size(side, side)) } }
    }
}
