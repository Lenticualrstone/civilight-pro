package app.civilight.pro.feature.settings.impl

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import app.civilight.pro.core.brand.AppIcon
import app.civilight.pro.core.brand.AppIcons
import app.civilight.pro.core.data.SettingsRepository

/**
 * 앱 아이콘 바꾸기(activity-alias 켜고 끄기). 근거: artifact 저장소 research/app-icon-picker.md.
 *
 * - 별칭 클래스 이름은 빌드 종류와 상관없이 `app.civilight.pro.Icon_<접미어>`이고, 패키지 이름만 다르다
 *   (디버그 = `app.civilight.pro.debug`). 그래서 `ComponentName(context.packageName, AppIcons.aliasName(icon))`.
 * - 새 별칭을 먼저 켜고 나머지를 끈다(진입점 0개인 순간 방지). 지금 쓰는 별칭은 맨 마지막에 끈다 —
 *   그것을 끄는 순간 시스템이 앱 화면(태스크)을 닫는다.
 */
internal object AppIconSwitcher {

    private fun component(context: Context, icon: AppIcon) = ComponentName(context.packageName, AppIcons.aliasName(icon))

    /** 별칭이 켜져 있는지. DEFAULT(손대지 않음)는 매니페스트 값 = 기본 아이콘만 켜짐. 읽지 못하면 null. */
    private fun isEnabled(context: Context, icon: AppIcon): Boolean? = runCatching {
        when (context.packageManager.getComponentEnabledSetting(component(context, icon))) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> icon.id == AppIcons.DEFAULT_ID
            else -> false
        }
    }.getOrNull()

    private fun set(context: Context, icon: AppIcon, enabled: Boolean) {
        context.packageManager.setComponentEnabledSetting(
            component(context, icon),
            if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
    }

    /**
     * 시작할 때 맞추기: PackageManager에 켜진 별칭이 설정값과 다르면 PackageManager를 믿고 설정을 고친다.
     * - 하나만 켜짐: 설정을 그것으로.
     * - 하나도 안 켜짐: 기본 아이콘을 다시 켜고 설정도 기본으로(진입점이 없으면 런처에서 앱이 사라짐).
     * - 여럿 켜짐(바꾸다 멈춘 경우): 설정값이 그중에 있으면 그것을, 없으면 첫 것을 남기고 나머지를 끈다.
     */
    fun reconcile(context: Context, settings: SettingsRepository) {
        val states = AppIcons.All.map { it to isEnabled(context, it) }
        if (states.any { it.second == null }) return // 읽지 못하면 건드리지 않는다.
        val enabled = states.filter { it.second == true }.map { it.first }
        val saved = AppIcons.byId(settings.settings.value.appIcon)
        when {
            enabled.isEmpty() -> {
                val def = AppIcons.byId(AppIcons.DEFAULT_ID)
                runCatching { set(context, def, true) }
                if (saved.id != def.id) settings.setAppIcon(def.id)
            }
            enabled.size == 1 -> if (enabled[0].id != saved.id) settings.setAppIcon(enabled[0].id)
            else -> {
                val keep = enabled.firstOrNull { it.id == saved.id } ?: enabled.first()
                if (keep.id != saved.id) settings.setAppIcon(keep.id)
                enabled.filter { it.id != keep.id }.forEach { runCatching { set(context, it, false) } }
            }
        }
    }

    /**
     * [target]으로 바꾼다. 순서: 설정 저장 → 새 별칭 켜기 → 다른 별칭 끄기(이전 별칭은 맨 마지막).
     * 실패하면 이전 별칭을 다시 켜고 새 별칭을 끈 뒤 설정도 되돌리고 false.
     * 성공하면 대개 이 직후 앱 화면이 닫힌다(프로세스는 DONT_KILL_APP으로 살아 있어 설정 저장은 끝난다).
     */
    fun switch(context: Context, settings: SettingsRepository, previous: AppIcon, target: AppIcon): Boolean {
        settings.setAppIcon(target.id)
        return try {
            set(context, target, true)
            AppIcons.All.filter { it.id != target.id && it.id != previous.id }.forEach { set(context, it, false) }
            if (previous.id != target.id) set(context, previous, false)
            true
        } catch (e: Exception) {
            // 되돌리기: 진입점이 하나도 없는 상태는 만들지 않는다.
            runCatching { set(context, previous, true) }
            if (previous.id != target.id) runCatching { set(context, target, false) }
            settings.setAppIcon(previous.id)
            false
        }
    }
}
