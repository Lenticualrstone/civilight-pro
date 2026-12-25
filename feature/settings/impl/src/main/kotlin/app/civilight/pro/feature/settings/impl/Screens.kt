package app.civilight.pro.feature.settings.impl

import androidx.compose.runtime.Composable

/** 설정. 속 화면도 이 안에서 바뀐다(접고 펴도 보던 항목이 남게). */
@Composable fun SettingsScreen() = Settings()

// 다른 화면에서 바로 오는 자리. 넓은 화면에서는 목록 옆에 놓인다.
@Composable fun ThemeScreen() = Settings(Place.Theme)
@Composable fun FontScreen() = Settings(Place.Font)
@Composable fun TermsScreen() = Settings(Place.Terms)
@Composable fun AppIconScreen() = Settings(Place.Icon)
@Composable fun LinkSettingsScreen() = Settings(Place.Web)
@Composable fun AboutScreen() = Settings(Place.About)
@Composable fun LicenseScreen() = Settings(Place.License)

/** 옛 「화면 효과」. 새 설정에는 없다. 되살린 자리에 남아 있으면 설정을 보인다. */
@Composable fun EffectsScreen() = Settings()
