package java.util.concurrent

/**
 * 시험이 디스크 줄을 막아 둘 때 쓰는 빗장. 웹에는 줄(스레드)이 하나라 맡긴 일은 시험이 쉴 때에야 시작한다.
 * 그때까지 빗장이 풀려 있으면 순서는 휴대폰과 같다. 풀리지 않은 채로 기다리면 영영 멈추므로 틀림으로 알린다.
 */
class CountDownLatch(count: Int) {
    private var left = count
    fun countDown() { if (left > 0) left-- }
    fun await() = check(left == 0) { "웹에서는 풀리지 않은 빗장을 기다릴 수 없음" }
}
