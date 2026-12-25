package app.civilight.pro.core.brand

/** 앱 아이콘 하나. 매니페스트 activity-alias `app.civilight.pro.Icon_<aliasSuffix>`와 짝. */
data class AppIcon(val id: String, val label: String, val aliasSuffix: String)

/**
 * 앱 아이콘 아홉. 순서 = 설정 격자의 순서.
 *
 * 기본 「열리는 책」은 옛 기본의 별칭 `Icon_NibFlameMono`를 그대로 물려받는다. 홈 화면의 바로 가기는 별칭을 가리키므로,
 * 새 별칭을 기본으로 켜면 업데이트한 사람의 바로 가기가 사라지거나 아이콘이 둘이 된다. 그림만 바꾸면 그런 순간이 없다.
 * 옛 그림은 새 별칭 `Icon_NibFlameMonoOld`로 옮겼다. 별칭 이름은 바꾸지 않는다.
 */
object AppIcons {
    const val DEFAULT_ID = "book"

    val All: List<AppIcon> = listOf(
        AppIcon(DEFAULT_ID, "열리는 책", "NibFlameMono"),
        AppIcon("nib-flame-mono", "한 색 펜촉 불꽃", "NibFlameMonoOld"),
        AppIcon("nib", "불꽃 펜촉", "Nib"),
        AppIcon("nib-flame", "펜촉 불꽃", "NibFlame"),
        AppIcon("book-flame", "책에서 오르는 불", "Book"),
        AppIcon("flame2", "두 색 불꽃", "Flame2"),
        AppIcon("flame-ink", "검정 배경 한 색 불꽃", "FlameInk"),
        AppIcon("nib-ink", "검정 배경 불꽃 펜촉", "NibInk"),
        AppIcon("book-ink", "검정 배경 책 불꽃", "BookInk"),
    )

    fun byId(id: String) = All.firstOrNull { it.id == id } ?: All.first()
    fun aliasName(icon: AppIcon) = "app.civilight.pro.Icon_${icon.aliasSuffix}"
}

/** 별칭의 상태. [Default] = 손대지 않음(매니페스트 값 그대로: 기본 아이콘만 켜짐). */
enum class AliasState { Default, On, Off }

/** 맞춘 뒤의 아이콘과 그러려면 할 일. [on]을 켠 다음 [off]를 차례로 끈다. */
class AliasPlan(val icon: AppIcon, val on: List<AppIcon>, val off: List<AppIcon>)

/**
 * 켜진 별칭과 설정값 [saved]를 맞춘다. 런처가 보는 것은 별칭이라, 어긋나면 별칭을 믿는다.
 * (0.5까지 「책에서 오르는 불」의 id는 지금 기본과 같은 `book`이었다. 켜진 별칭이 그 둘을 가른다.)
 */
fun matchAliases(states: Map<AppIcon, AliasState>, saved: String): AliasPlan {
    fun on(icon: AppIcon) = states[icon] == AliasState.On || (states[icon] == AliasState.Default && icon.id == AppIcons.DEFAULT_ID)
    val lit = AppIcons.All.filter(::on)
    if (lit.isEmpty()) return AppIcons.byId(AppIcons.DEFAULT_ID).let { AliasPlan(it, listOf(it), emptyList()) }
    // 여럿이면 바꾸다 멈춘 것: 고르던 것, 없으면 사람이 켠 것.
    val keep = lit.firstOrNull { it.id == saved } ?: lit.firstOrNull { states[it] == AliasState.On } ?: lit.first()
    return AliasPlan(keep, emptyList(), lit - keep)
}

/** [target]만 켜는 차례. 지금 쓰는 별칭은 맨 끝에 끈다(끄는 순간 시스템이 화면을 닫는다). */
fun turnAliases(states: Map<AppIcon, AliasState>, now: AppIcon, target: AppIcon): AliasPlan {
    val rest = AppIcons.All.filter { it != target && it != now && states[it] == AliasState.On }
    return AliasPlan(target, listOf(target), if (now == target) rest else rest + now)
}
