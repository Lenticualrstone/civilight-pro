package app.civilight.pro.feature.scenario.impl

import androidx.compose.runtime.Composable
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.scenario.api.ManuscriptKey

/** 원고: 장 목록(제목 · 블록 수 · 마지막 줄), + = 새 장. */
@Composable fun ManuscriptScreen(key: ManuscriptKey) = ManuscriptContent(key)

/** 채팅형 에디터(장 하나). [ChapterKey.focusBlockId]가 있으면 그 블록으로 스크롤하고 한 번 표시. */
@Composable fun ChapterScreen(key: ChapterKey) = ChapterContent(key)
