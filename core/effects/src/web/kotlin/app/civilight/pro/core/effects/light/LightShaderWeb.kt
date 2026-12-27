package app.civilight.pro.core.effects.light

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeShader
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

/* LightShaderAndroid.kt의 웹 짝. 셰이더의 글자는 앱과 같다(AGSL ≒ SkSL). */

/** 셰이더 하나. 값을 넣고 [brush]로 칠한다. 칠한 뒤에 값을 바꿔도 앞의 그림은 그대로다. */
internal interface LightShader {
    fun set(name: String, v: FloatArray)
    fun brush(): Brush
}

/** 브라우저의 그림(Skia)은 언제나 셰이더를 돌린다. */
internal val movingLight: Boolean = true

/** 셰이더 만들기. 만들지 못하면 null(부르는 쪽은 멈춘 그림으로). */
internal fun lightShader(source: String): LightShader? =
    runCatching { RuntimeLight(RuntimeEffect.makeForShader(source)) }.onFailure { println("빛 셰이더를 만들지 못함: ${it.message}") }.getOrNull()

private class RuntimeLight(effect: RuntimeEffect) : LightShader {
    private val values = RuntimeShaderBuilder(effect)
    override fun set(name: String, v: FloatArray) = values.uniform(name, v)

    /** 그때의 값으로 굳힌 새 셰이더라 뒤에 [set]을 불러도 바뀌지 않는다. */
    override fun brush(): Brush = ShaderBrush(values.makeShader().asComposeShader())
}

/** 브라우저는 주사율을 고를 수 없다. */
internal fun Modifier.lightRate(@Suppress("UNUSED_PARAMETER") fps: Int): Modifier = this

/** 브라우저는 절전 모드를 알려 주지 않는다. */
@Composable
internal fun rememberPowerSaving(): Boolean = false
