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

/** 설정 › 화면 효과 (탐정 시안 7–9판): 뒤 배경 처리 · 연결 줄 두께 · 큰 연출 · 연출 품질 · 기울기 · 홈 배치 · 홈 보기. */
@Serializable
data object EffectsKey : NavKey
