package app.civilight.pro.feature.scenario.impl

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.scenario.api.ManuscriptKey

@Composable fun ManuscriptScreen(key: ManuscriptKey) { Text("원고") }
@Composable fun ChapterScreen(key: ChapterKey) { Text("장 ${key.chapterId}") }
