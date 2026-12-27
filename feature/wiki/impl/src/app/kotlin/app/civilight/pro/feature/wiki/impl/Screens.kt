package app.civilight.pro.feature.wiki.impl

import androidx.compose.runtime.Composable
import app.civilight.pro.feature.wiki.api.NoteKey
import app.civilight.pro.feature.wiki.api.PageKey
import app.civilight.pro.feature.wiki.api.WikiKey

/** 위키: 페이지 종류 칩 · 목록 · 타임라인. 넓은 화면은 고른 페이지를 옆 칸에. */
@Composable fun WikiScreen(key: WikiKey) = WikiListScreen(key)

/** 페이지: 제목 · 속성 · 본문 블록 · 각주 · 관계 · 백링크. 누른 자리에서 바로 고친다. */
@Composable fun PageScreen(key: PageKey) = PageDetailScreen(key)

/** 메모 하나: 페이지와 같은 편집기에서 제목 · 속성 · 관계를 뺀 것. 첫 줄이 제목. */
@Composable fun NoteScreen(key: NoteKey) = NoteDetailScreen(key)
