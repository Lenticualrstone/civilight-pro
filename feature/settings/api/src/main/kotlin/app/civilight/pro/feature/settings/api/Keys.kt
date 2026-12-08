package app.civilight.pro.feature.settings.api

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** 설정: 밝기 · 테마 · 앱 아이콘 · 정보. */
@Serializable
data object SettingsKey : NavKey

/** 설정 › 앱 아이콘 (8개 격자). */
@Serializable
data object AppIconKey : NavKey

/** 설정 › 용어 · 말투 (시안 18). */
@Serializable
data object TermsKey : NavKey
