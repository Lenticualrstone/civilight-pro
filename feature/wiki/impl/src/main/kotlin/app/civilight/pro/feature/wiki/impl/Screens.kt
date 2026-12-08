package app.civilight.pro.feature.wiki.impl

import androidx.compose.runtime.Composable
import app.civilight.pro.feature.wiki.api.PageKey
import app.civilight.pro.feature.wiki.api.WikiKey

/** 위키: 찾기 · 분류 칩 · 카드 목록 · 떠 있는 +(새 문서). */
@Composable fun WikiScreen(key: WikiKey) = WikiListScreen(key)

/** 문서 세부: 머리 · 인포박스 · 번호 섹션 · 각주 · 관계. 읽기/편집 전환. */
@Composable fun PageScreen(key: PageKey) = PageDetailScreen(key)
