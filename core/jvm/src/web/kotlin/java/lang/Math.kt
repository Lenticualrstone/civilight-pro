package java.lang

import kotlin.math.pow

/** 앱이 쓰는 것만. 새 코드는 kotlin.math를 쓴다. */
object Math {
    const val PI: Double = kotlin.math.PI
    const val E: Double = kotlin.math.E

    fun pow(a: Double, b: Double): Double = a.pow(b)
    fun sqrt(a: Double): Double = kotlin.math.sqrt(a)
    fun rint(a: Double): Double = kotlin.math.round(a)   // 둘 다 반은 짝수로
    fun toRadians(deg: Double): Double = deg / 180.0 * PI
    fun toDegrees(rad: Double): Double = rad * 180.0 / PI
}
