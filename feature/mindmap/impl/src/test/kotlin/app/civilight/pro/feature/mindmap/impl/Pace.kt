package app.civilight.pro.feature.mindmap.impl

/**
 * 셈의 빠르기를 재는 시험의 자. 느린 기계(시험 서버)에서도 같게 판정하려고 밀리초로 자르지 않고
 * 같은 기계에서 방금 잰 다른 셈과 견준다. 옆에서 도는 일에 밀린 회차를 버리려고 여러 번 가운데 가장 빠른 것을 쓴다.
 */
internal fun fastest(times: Int, work: () -> Unit): Double =
    (1..times).minOf { val t = System.nanoTime(); work(); (System.nanoTime() - t) / 1e6 }
