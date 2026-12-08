package app.civilight.pro.feature.home.impl

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import app.civilight.pro.feature.home.api.ArchiveKey
import app.civilight.pro.feature.home.api.CategoryKey
import app.civilight.pro.feature.home.api.OverviewKey

// 임시(기능 작업 전): 앱이 조립되는지 확인용.
@Composable fun LibraryScreen() { Text("서재") }
@Composable fun OverviewScreen(key: OverviewKey) { Text("개요 ${key.projectId}") }
@Composable fun CategoryScreen(key: CategoryKey) { Text("분류 ${key.categoryId}") }
@Composable fun ArchiveScreen(key: ArchiveKey) { Text("보관한 문서") }
