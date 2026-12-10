package app.civilight.pro.feature.settings.impl

import androidx.compose.runtime.Composable

/** 설정: 밝기 · 테마 · 파일에서 테마 불러오기 · 앱 아이콘 · 정보. 서재와 사이드 패널 아래 「설정」에서 온다. */
@Composable fun SettingsScreen() { SettingsContent() }

/** 설정 › 앱 아이콘: 8개 격자 + 확인 대화상자. */
@Composable fun AppIconScreen() { AppIconContent() }

/** 설정 › 용어 · 말투: 위 미리보기 + 용어 셋 · 말투 둘(고르는 즉시 적용). */
@Composable fun TermsScreen() { TermsContent() }

/** 설정 › 화면 효과: 위 미리보기(자리표시) + 뒤 배경 처리 · 서리유리 세기 · 연결 줄 두께 · 큰 연출 · 연출 품질 · 기울기 · 홈 배치 · 홈 보기. */
@Composable fun EffectsScreen() { EffectsContent() }
