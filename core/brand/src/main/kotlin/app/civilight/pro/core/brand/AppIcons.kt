package app.civilight.pro.core.brand

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * 앱 아이콘 후보 8개. [id]는 매니페스트 activity-alias 이름 `app.civilight.pro.Icon_<aliasSuffix>`와 짝.
 * 첫 칸 = 기본 아이콘 「한 색 펜촉 불꽃」.
 */
data class AppIcon(val id: String, val label: String, val aliasSuffix: String)

object AppIcons {
    const val DEFAULT_ID = "nib-flame-mono"
    val All: List<AppIcon> = listOf(
        AppIcon(DEFAULT_ID, "한 색 펜촉 불꽃", "NibFlameMono"),
    )
    fun byId(id: String) = All.firstOrNull { it.id == id } ?: All.first()
    fun aliasName(icon: AppIcon) = "app.civilight.pro.Icon_${icon.aliasSuffix}"
}

/** 아이콘 그림(설정 격자 · 스플래시 끝 모습). 임시. */
@Composable
fun AppIconImage(id: String, modifier: Modifier = Modifier) {}

/** 시작 장면 「먹 한 방울」. 임시: 바로 끝. */
@Composable
fun InkDropSplash(iconId: String, onFinished: () -> Unit, modifier: Modifier = Modifier) { onFinished() }
