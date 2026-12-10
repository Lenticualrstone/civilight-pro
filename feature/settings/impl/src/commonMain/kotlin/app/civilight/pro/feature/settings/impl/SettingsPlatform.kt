package app.civilight.pro.feature.settings.impl

import androidx.compose.runtime.Composable
import app.civilight.pro.core.brand.AppIcon
import app.civilight.pro.core.data.SettingsRepository
import app.civilight.pro.core.model.ThemeTokens

/** 설정 화면이 기기에 맡기는 일. 안드로이드와 웹이 다르게 한다. */
internal interface SettingsPlatform {
    /** 앱 아이콘 바꾸기. 웹은 런처 아이콘이 없어 null(설정에서 그 행을 숨김). */
    val appIcons: AppIconPort?
    /** 웹 링크를 연다. 열지 못하면 false. */
    fun openUrl(url: String): Boolean
    /** 앱 이름 · 버전(앱 정보 행). */
    fun nameAndVersion(): Pair<String, String>
}

/** 앱 아이콘 별칭 맞추기 · 바꾸기(안드로이드 [AppIconSwitcher]). */
internal interface AppIconPort {
    fun reconcile(settings: SettingsRepository)
    fun switch(settings: SettingsRepository, previous: AppIcon, target: AppIcon): Boolean
}

@Composable
internal expect fun rememberSettingsPlatform(): SettingsPlatform

/**
 * 테마 파일 불러오기. 돌려준 함수를 부르면 파일 고르는 창이 뜨고, 결과가 [onResult]로 온다(고르지 않으면 null).
 * 읽기 · 크기 상한 · 검사 규칙은 core:data(ThemeRepository)와 같다.
 */
@Composable
internal expect fun rememberThemeImporter(onResult: (Result<ThemeTokens>?) -> Unit): () -> Unit
