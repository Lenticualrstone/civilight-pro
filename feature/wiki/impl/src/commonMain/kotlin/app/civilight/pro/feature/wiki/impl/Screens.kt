package app.civilight.pro.feature.wiki.impl

import androidx.compose.runtime.Composable
import app.civilight.pro.feature.wiki.api.NoteKey
import app.civilight.pro.feature.wiki.api.PageKey
import app.civilight.pro.feature.wiki.api.WikiKey

/** 위키: 찾기 · 분류 칩 · 카드 목록 · 떠 있는 +(새 문서). */
@Composable fun WikiScreen(key: WikiKey) = WikiListScreen(key)

/** 문서 세부: 머리 · 인포박스 · 번호 섹션 · 각주 · 관계. 읽기/편집 전환. */
@Composable fun PageScreen(key: PageKey) = PageDetailScreen(key)

/** 조사 노트의 메모 하나(시안 17): 문서 편집기의 메모 모드. 첫 줄이 제목. */
@Composable fun NoteScreen(key: NoteKey) = NoteDetailScreen(key)
