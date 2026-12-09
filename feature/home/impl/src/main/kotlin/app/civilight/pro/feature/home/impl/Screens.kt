package app.civilight.pro.feature.home.impl

import androidx.compose.runtime.Composable
import app.civilight.pro.feature.home.api.ArchiveKey
import app.civilight.pro.feature.home.api.CategoryKey
import app.civilight.pro.feature.home.api.OverviewKey

// 앱 껍데기(Root.kt)가 부르는 공개 화면. 이름과 매개변수는 바꾸지 않는다. 내용은 같은 패키지의 다른 파일에 있다.

/** 홈(앱 첫 화면): 먹 무대 위 모래시계 · 현상 액자를 넘겨 즐겨찾기 프로젝트를 고르고 「열기」. 길게 누르면 홈 정리. */
@Composable fun HomeScreen() = HomeContent()

/** 프로젝트 설정 › 표지(표지 사진 · 아이콘 · 모래시계 색). */
@Composable fun CoverSettingsScreen(key: app.civilight.pro.feature.home.api.CoverSettingsKey) = CoverSettingsContent(key)

/** 프로젝트 설정 › 표지 › 모래시계 색. */
@Composable fun HourglassColorsScreen(key: app.civilight.pro.feature.home.api.HourglassColorsKey) = HourglassColorsContent(key)

/** 서재(관리 화면): 이어 쓰기 · 진행 중 | 보관 · 프로젝트 목록 · 새 프로젝트 · 파일 열기. */
@Composable fun LibraryScreen() = LibraryContent()

/** 개요: 프로젝트 홈 = 문서 목차(제목 · 소개 · 이어 쓰기 · 찾기 · 분류 목록 · 새 문서). */
@Composable fun OverviewScreen(key: OverviewKey) = OverviewContent(key)

/** 분류 페이지: 소속별 묶음 · 분류 안 찾기 · 그 분류로 새 문서. */
@Composable fun CategoryScreen(key: CategoryKey) = CategoryContent(key)

/** 보관한 문서: 숨긴 장 · 위키 문서를 되돌리거나 영구 삭제. */
@Composable fun ArchiveScreen(key: ArchiveKey) = ArchiveContent(key)

/** 서재 패널 › 즐겨찾기: 즐겨찾기한 프로젝트. */
@Composable fun FavoritesScreen() = FavoritesContent()

/** 서재 패널 › 가린 항목: 기기 인증 뒤 가린 프로젝트 목록. */
@Composable fun HiddenScreen() = HiddenContent()

/** 프로젝트 설정. */
@Composable fun ProjectSettingsScreen(key: app.civilight.pro.feature.home.api.ProjectSettingsKey) = ProjectSettingsContent(key)

/** 프로젝트 즐겨찾기: 별을 붙인 위키 문서(분류별). */
@Composable fun ProjectFavoritesScreen(key: app.civilight.pro.feature.home.api.ProjectFavoritesKey) = ProjectFavoritesContent(key)

/** 서재 패널 › 조사 노트(시안 17): 프로젝트 밖 메모 · 노드 노트. */
@Composable fun NotesScreen() = NotesContent()
