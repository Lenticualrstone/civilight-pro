package app.civilight.pro.core.effects.light

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.RuntimeShader
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.preferredFrameRate

/*
 * 기기마다 다른 것만 모은 파일. 웹에는 같은 이름의 함수가 Skia RuntimeEffect로 있게 된다(셰이더 글자는 같음).
 */

/** 셰이더 하나. 값을 넣고 [brush]로 칠한다. 칠한 뒤에 값을 바꿔도 앞의 그림은 그대로다. */
internal interface LightShader {
    fun set(name: String, v: FloatArray)
    fun brush(): Brush
}

/** 움직이는 빛을 그릴 수 있는 기기인가(API 33 이상). 아니면 멈춘 그림만. */
internal val movingLight: Boolean = Build.VERSION.SDK_INT >= 33

/** 셰이더 만들기. 못 쓰는 기기(API 33 미만)이거나 만들지 못하면 null(부르는 쪽은 멈춘 그림으로). */
internal fun lightShader(source: String): LightShader? {
    if (!movingLight) return null
    return try { RuntimeLight(source) } catch (e: IllegalArgumentException) { Log.e("CivLight", "빛 셰이더를 만들지 못함: ${e.message}"); null }
}

@RequiresApi(33)
private class RuntimeLight(source: String) : LightShader {
    private val shader = RuntimeShader(source)
    private val paint = ShaderBrush(shader)
    override fun set(name: String, v: FloatArray) = shader.setFloatUniform(name, v)
    override fun brush(): Brush = paint
}

/** 이 층이 다시 그려지는 동안 화면에 바라는 주사율(안드로이드 15 이상). 뒤에 층(graphicsLayer · clip)을 둔다. */
internal fun Modifier.lightRate(fps: Int): Modifier = if (Build.VERSION.SDK_INT >= 35) preferredFrameRate(fps.toFloat()) else this

/** 절전 모드. 켜면 늘 도는 빛이 그 자리에 멈춘다. */
@Composable
internal fun rememberPowerSaving(): Boolean {
    val context = LocalContext.current
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    var saving by remember(power) { mutableStateOf(power?.isPowerSaveMode == true) }
    DisposableEffect(power) {
        val seen = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { saving = power?.isPowerSaveMode == true } }
        context.registerReceiver(seen, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        saving = power?.isPowerSaveMode == true
        onDispose { context.unregisterReceiver(seen) }
    }
    return saving
}
