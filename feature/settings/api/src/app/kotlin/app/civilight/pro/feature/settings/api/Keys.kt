package app.civilight.pro.feature.settings.api

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** 설정. 속 화면(글꼴 · 테마 …)은 이 화면 안에서 바뀐다. 아래 열쇠들은 다른 화면에서 바로 올 때 쓴다. */
@Serializable
data object SettingsKey : NavKey

/** 설정 › 앱 아이콘 (아홉). */
@Serializable
data object AppIconKey : NavKey

/** 설정 › 용어. */
@Serializable
data object TermsKey : NavKey

/** 설정 › 테마: 밝기 · 테마 · 테마 가져오기 · 배경 빛. */
@Serializable
data object ThemeKey : NavKey

/** 설정 › 글꼴. */
@Serializable
data object FontKey : NavKey

/** 설정 › 웹 연결(속은 [app.civilight.pro.core.ui] `LinkDoor.Settings`). */
@Serializable
data object LinkSettingsKey : NavKey

/** 설정 › 정보. */
@Serializable
data object AboutKey : NavKey

/** 설정 › 정보 › 오픈소스 라이선스. */
@Serializable
data object LicenseKey : NavKey
