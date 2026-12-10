package app.civilight.pro.core.effects.input

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset

/** 웹: 기울기 센서 없음 — 늘 가운데. */
@Composable
actual fun rememberDeviceTilt(enabled: Boolean): State<Offset> = remember { mutableStateOf(Offset.Zero) }
