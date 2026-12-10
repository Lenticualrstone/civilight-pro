package app.civilight.pro.core.effects.input

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.geometry.Offset

/**
 * 기기 기울기(설정 › 화면 효과 › 기울이면 따라 움직임). 회전 벡터 센서 → 세계 「위」 방향을 기기 좌표로.
 * 돌려주는 값은 -1‥1로 맞춘 Offset:
 * - x = 좌우(오른쪽이 내려가면 +). 원본 웹 시안의 gamma / 35°
 * - y = 앞뒤(손에 든 45°가 0, 세우면 +). 원본의 (beta − 45°) · 0.3 / 8.6°
 * 화면 회전(가로)은 remapCoordinateSystem으로 맞춘다. [enabled]가 거짓이거나 센서가 없으면 늘 (0, 0).
 * 부드럽게 따라가는 스프링은 무대 쪽에 있다(강성 60 · 감쇠비 0.7).
 * 화면이 안 보이면(STOPPED) 센서를 끈다. 폴드의 반쯤 펼친 자세 보정은 하지 않는다(플렉스 모드 없음, 사용자 결정).
 */
@Composable
expect fun rememberDeviceTilt(enabled: Boolean): State<Offset>
