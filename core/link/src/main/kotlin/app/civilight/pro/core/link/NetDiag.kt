package app.civilight.pro.core.link

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * 지금 쓸 수 있는 인터넷이 있는지(시스템이 바깥까지 닿는다고 확인한 망). 중계에 못 붙었을 때 까닭을 가르는 데만 쓴다 —
 * 읽지 못하면 있는 것으로 본다(없다고 잘못 말하지 않게).
 */
internal fun hasInternet(context: Context): Boolean = runCatching {
    val cm = context.getSystemService(ConnectivityManager::class.java)
    val caps = cm.getNetworkCapabilities(cm.activeNetwork)
    caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}.getOrDefault(true)

/**
 * 진단(폴드8에서 ICE 후보 0개, 2026-12-12): 이 기기에서 Java 쪽이 보는 망을 한 줄씩.
 * - `NetworkInterface`(libcore → bionic getifaddrs): 네이티브 WebRTC의 망 찾기(netlink)와 같은 길인지 비교용.
 * - ConnectivityManager LinkProperties: 안드로이드 NetworkMonitor가 WebRTC에 넘기는 목록과 같은 출처.
 * 둘 다 망이 보이는데 WebRTC 후보가 0개면 → 시점(망 목록이 늦게 옴) 쪽, Java도 비면 → OS가 망 찾기를 막는 쪽.
 * 디버그 기록 · Logcat에만 남는다(주소 포함).
 */
internal fun networkDiag(context: Context): List<String> {
    val out = mutableListOf<String>()
    runCatching {
        val ifs = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        out += "Java 인터페이스 ${ifs.size}개"
        ifs.filter { it.isUp && !it.isLoopback }.forEach { ni ->
            val addrs = ni.inetAddresses.toList()
            out += "  ${ni.name}: up · IPv4 ${addrs.count { it is Inet4Address }} · IPv6 ${addrs.count { it !is Inet4Address }} " +
                addrs.filterIsInstance<Inet4Address>().joinToString(" ") { it.hostAddress ?: "?" }
        }
    }.onFailure { out += "Java 인터페이스 읽기 실패: ${it::class.simpleName}: ${it.message}" }
    runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        @Suppress("DEPRECATION") val nets = cm.allNetworks
        out += "ConnectivityManager 망 ${nets.size}개 · 기본 망 ${cm.activeNetwork?.toString() ?: "없음"}"
        nets.forEach { n ->
            val lp = cm.getLinkProperties(n)
            val caps = cm.getNetworkCapabilities(n)
            val kind = when {
                caps == null -> "?"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "vpn"
                else -> "기타"
            }
            out += "  망 $n $kind · 이름 ${lp?.interfaceName ?: "없음"} · 주소 ${lp?.linkAddresses?.size ?: 0}개 " +
                lp?.linkAddresses.orEmpty().joinToString(" ") { it.toString() } +
                " · 인터넷 ${caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true}"
        }
    }.onFailure { out += "ConnectivityManager 읽기 실패: ${it::class.simpleName}: ${it.message}" }
    return out
}
