package app.civilight.pro.core.brand

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource

private class IconArt(@param:ColorRes val bg: Int, @param:DrawableRes val fg: Int)

private val Arts = mapOf(
    "book" to IconArt(R.color.ic_book_open_bg, R.drawable.ic_book_open_fg),
    "nib-flame-mono" to IconArt(R.color.ic_nib_flame_mono_bg, R.drawable.ic_nib_flame_mono_fg),
    "nib" to IconArt(R.color.ic_nib_bg, R.drawable.ic_nib_fg),
    "nib-flame" to IconArt(R.color.ic_nib_flame_bg, R.drawable.ic_nib_flame_fg),
    "book-flame" to IconArt(R.color.ic_book_bg, R.drawable.ic_book_fg),
    "flame2" to IconArt(R.color.ic_flame2_bg, R.drawable.ic_flame2_fg),
    "flame-ink" to IconArt(R.color.ic_flame_ink_bg, R.drawable.ic_flame_ink_fg),
    "nib-ink" to IconArt(R.color.ic_nib_ink_bg, R.drawable.ic_nib_ink_fg),
    "book-ink" to IconArt(R.color.ic_book_ink_bg, R.drawable.ic_book_ink_fg),
)

/**
 * 홈 화면에 놓일 아이콘 그대로(실제 자원의 바탕 + 앞 층, 원 마스크). 적응형 아이콘은 108 가운데 72만 보인다.
 * 장식이라 읽을 이름은 부르는 쪽이 붙인다.
 */
@Composable
fun AppIconImage(id: String, modifier: Modifier = Modifier) {
    val art = Arts.getValue(AppIcons.byId(id).id)
    val bg = colorResource(art.bg)
    val fg = painterResource(art.fg)
    Canvas(modifier.clip(CircleShape)) {
        drawRect(bg)
        val side = size.minDimension * 108f / 72f
        translate((size.width - side) / 2f, (size.height - side) / 2f) { with(fg) { draw(Size(side, side)) } }
    }
}

/**
 * 앱 아이콘 바꾸기(activity-alias를 켜고 끔). 별칭의 클래스 이름은 빌드 종류와 상관없이 같고 패키지 이름만 다르다.
 * Android 13부터는 한 번에 바꿔 둘이 켜지거나 하나도 없는 순간이 없다. 그 전에는 새것을 켠 다음 끈다.
 */
object AppIconSwitch {
    /** 켜진 별칭과 설정값 [saved]를 맞추고, 맞춘 뒤의 id를 돌려준다. 읽지 못하면 건드리지 않는다. */
    fun match(context: Context, saved: String): String = runCatching {
        val plan = matchAliases(states(context), saved)
        apply(context, plan)
        plan.icon.id
    }.getOrDefault(saved)

    /** [target]으로 바꾼다. 대개 이 직후 시스템이 앱 화면을 닫는다(프로세스는 살아 있음). 못 바꾸면 이전대로 되돌리고 false. */
    fun turn(context: Context, now: AppIcon, target: AppIcon): Boolean {
        val before = runCatching { states(context) }.getOrNull() ?: return false
        return try {
            apply(context, turnAliases(before, now, target))
            true
        } catch (e: Exception) {
            runCatching { apply(context, AliasPlan(now, listOf(now), if (now == target) emptyList() else listOf(target))) }
            false
        }
    }

    private fun states(context: Context) = AppIcons.All.associateWith {
        when (context.packageManager.getComponentEnabledSetting(it.component(context))) {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> AliasState.Default
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> AliasState.On
            else -> AliasState.Off
        }
    }

    private fun apply(context: Context, plan: AliasPlan) {
        val steps = plan.on.map { it to PackageManager.COMPONENT_ENABLED_STATE_ENABLED } + plan.off.map { it to PackageManager.COMPONENT_ENABLED_STATE_DISABLED }
        if (steps.isEmpty()) return
        val pm = context.packageManager
        if (Build.VERSION.SDK_INT >= 33) {
            pm.setComponentEnabledSettings(steps.map { (icon, state) -> PackageManager.ComponentEnabledSetting(icon.component(context), state, PackageManager.DONT_KILL_APP) })
        } else {
            for ((icon, state) in steps) pm.setComponentEnabledSetting(icon.component(context), state, PackageManager.DONT_KILL_APP)
        }
    }

    private fun AppIcon.component(context: Context) = ComponentName(context.packageName, AppIcons.aliasName(this))
}
