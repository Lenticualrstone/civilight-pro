package app.civilight.pro.core.effects.input

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlin.math.asin
import kotlin.math.atan2

@Composable
actual fun rememberDeviceTilt(enabled: Boolean): State<Offset> {
    val state = remember { mutableStateOf(Offset.Zero) }
    val context = LocalContext.current
    val view = LocalView.current
    val started = LocalLifecycleOwner.current.lifecycle.currentStateAsState().value.isAtLeast(Lifecycle.State.STARTED)
    DisposableEffect(enabled && started, context) {
        if (!enabled || !started) { state.value = Offset.Zero; return@DisposableEffect onDispose { } }
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: sm?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        if (sm == null || sensor == null) { state.value = Offset.Zero; return@DisposableEffect onDispose { } }
        val r = FloatArray(9); val rr = FloatArray(9)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(r, e.values)
                val (ax, ay) = when (view.display?.rotation ?: Surface.ROTATION_0) {
                    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                }
                SensorManager.remapCoordinateSystem(r, ax, ay, rr)
                // 세계 위(Z)를 기기 좌표로 = 회전 행렬 셋째 줄
                val ux = rr[6]; val uy = rr[7]; val uz = rr[8]
                val gamma = asin((-ux).coerceIn(-1f, 1f))          // 좌우
                val beta = atan2(uy, uz)                             // 앞뒤(세우면 90°, 눕히면 0°)
                val x = (gamma / G_MAX).coerceIn(-1f, 1f)
                val y = ((beta - Math.PI.toFloat() / 4f) * .3f / P_MAX).coerceIn(-1f, 1f)
                state.value = Offset(x, y)
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm.unregisterListener(listener); state.value = Offset.Zero }
    }
    return state
}

private const val G_MAX = .61f   // ±35°
private const val P_MAX = .15f   // ±8.6°
