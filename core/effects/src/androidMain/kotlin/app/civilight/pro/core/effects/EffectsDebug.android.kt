package app.civilight.pro.core.effects

/** 디버그: 모든 셰이더를 한 번씩 만들어 본다(이름 → 오류 글, 성공이면 null). API 33 미만이면 빈 목록. */
actual fun compileAllEffectShaders(): List<Pair<String, String?>> {
    if (android.os.Build.VERSION.SDK_INT < 33) return emptyList()
    return listOf(
        "3D 무대(lq3)" to app.civilight.pro.core.effects.stage.LQ3_AGSL,
        "현상 액자(card)" to app.civilight.pro.core.effects.card.CARD_AGSL,
        "액체 은 2D(liq)" to app.civilight.pro.core.effects.liquid.LIQ_AGSL,
        "밀랍 봉인(seal)" to app.civilight.pro.core.effects.seal.SEAL_AGSL,
    ).map { (n, src) -> n to try { android.graphics.RuntimeShader(src); null } catch (e: Throwable) { e.message ?: e.toString() } }
}
