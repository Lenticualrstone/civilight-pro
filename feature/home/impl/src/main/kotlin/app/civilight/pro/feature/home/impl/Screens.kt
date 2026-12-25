package app.civilight.pro.feature.home.impl

import androidx.compose.runtime.Composable
import app.civilight.pro.feature.home.api.ArchiveKey
import app.civilight.pro.feature.home.api.OverviewKey
import app.civilight.pro.feature.home.api.ProjectSettingsKey

// 앱 껍데기가 부르는 공개 화면. 이름과 매개변수는 바꾸지 않는다. 내용은 같은 패키지의 다른 파일에 있다.

/** 메인 홈(앱 첫 화면): 검색 · 새로 만들기 · 이어 쓰기 · 최근 프로젝트. */
@Composable fun HomeScreen() = MainHome()

/** 모든 프로젝트. */
@Composable fun LibraryScreen() = ProjectList()

/** 프로젝트 홈. */
@Composable fun OverviewScreen(key: OverviewKey) = ProjectHome(key)

/** 프로젝트 설정. */
@Composable fun ProjectSettingsScreen(key: ProjectSettingsKey) = ProjectSetup(key)

/** 프로젝트 보관함: 보관한 장 · 페이지. */
@Composable fun ArchiveScreen(key: ArchiveKey) = ArchiveContent(key)

/** 숨긴 프로젝트. */
@Composable fun HiddenScreen() = HiddenContent()

/** 메모 목록. */
@Composable fun NotesScreen() = NotesContent()
