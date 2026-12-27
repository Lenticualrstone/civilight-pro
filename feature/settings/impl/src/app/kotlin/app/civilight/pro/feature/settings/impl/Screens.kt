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

