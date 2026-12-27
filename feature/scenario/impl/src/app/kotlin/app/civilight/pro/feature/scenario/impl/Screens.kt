package app.civilight.pro.feature.scenario.impl

import androidx.compose.runtime.Composable
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.scenario.api.ManuscriptKey

/** 장 목록과 순서 변경. */
@Composable fun ManuscriptScreen(key: ManuscriptKey) = ManuscriptContent(key)

/** 한 장을 쓰는 화면. [ChapterKey.focusBlockId]가 있으면 그 블록을 가운데쯤에 놓고 잠깐 표시한다. */
@Composable fun ChapterScreen(key: ChapterKey) = ChapterContent(key)
