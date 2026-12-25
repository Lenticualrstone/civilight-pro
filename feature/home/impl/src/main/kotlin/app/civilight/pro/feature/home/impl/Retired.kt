package app.civilight.pro.feature.home.impl

import androidx.compose.runtime.Composable
import app.civilight.pro.feature.home.api.CategoryKey
import app.civilight.pro.feature.home.api.CoverSettingsKey
import app.civilight.pro.feature.home.api.HourglassColorsKey
import app.civilight.pro.feature.home.api.ProjectFavoritesKey

// 없어진 화면. 껍데기의 등록(app Screens.kt)에서 빠지면 이 파일도 지운다.

/** 위키의 종류 목록(`WikiKey`)으로 옮김. */
@Composable fun CategoryScreen(key: CategoryKey) {}

/** 모든 프로젝트에서 별이 붙은 것이 앞에 선다. */
@Composable fun FavoritesScreen() {}

/** 프로젝트 홈의 「즐겨찾기」 묶음으로 옮김. */
@Composable fun ProjectFavoritesScreen(key: ProjectFavoritesKey) {}

/** 모래시계 홈과 함께 없어짐. */
@Composable fun HourglassColorsScreen(key: HourglassColorsKey) {}

/** 프로젝트 설정의 「커버」로 옮김. */
@Composable fun CoverSettingsScreen(key: CoverSettingsKey) {}
