// SPDX-License-Identifier: AGPL-3.0-or-later
package fixture

import java.util.Collections

annotation class RequiresPermission(val value: String)
object Manifest { object permission { const val ACCESS_NETWORK_STATE = "ACCESS_NETWORK_STATE" } }
class FixtureParam(val packageName: String = "fixture")
object XposedLog {
    fun e(tag: String, pkg: String, error: Throwable) {}
}
object System {
    var now = 1_000_000_000L
    fun nanoTime() = now
}
class Context {
    fun getSystemService(name: String): Any = ConnectivityManager
    companion object { const val CONNECTIVITY_SERVICE = "connectivity" }
}
object ConnectivityManager {
    var activeNetwork: Int? = NetworkCapabilities.TRANSPORT_WIFI
    fun getNetworkCapabilities(network: Int) = NetworkCapabilities(network)
}
class NetworkCapabilities(private val transport: Int) {
    fun hasTransport(value: Int) = transport == value
    companion object {
        const val TRANSPORT_WIFI = 1
        const val TRANSPORT_CELLULAR = 2
        const val TRANSPORT_VPN = 3
    }
}
class NetworkInterface(
    val name: String,
    val isUp: Boolean = true,
    val isVirtual: Boolean = false,
    val isLoopback: Boolean = false,
    val isPointToPoint: Boolean = false,
) {
    companion object {
        var snapshot: List<NetworkInterface>? = null
        @JvmStatic fun getNetworkInterfaces() = snapshot?.let(Collections::enumeration)
    }
}
object TrafficStats {
    var counters = mapOf("wlan0" to (0L to 0L))
    var total = 100_000L to 200_000L
    var failRx = false
    @JvmStatic fun getTxBytes(name: String) = counters.getValue(name).first
    @JvmStatic fun getRxBytes(name: String): Long { check(!failRx); return counters.getValue(name).second }
    @JvmStatic fun getTotalTxBytes() = total.first
    @JvmStatic fun getTotalRxBytes() = total.second
}

fun main() {
    NetworkInterface.snapshot = listOf(NetworkInterface("wlan0"), NetworkInterface("lo", isLoopback = true))
    val mismatches = mutableListOf<String>()
    fun expect(tx: Long, rx: Long, elapsedMs: Long = 1_000) {
        System.now += elapsedMs * 1_000_000L
        val speed = Sampling.tick()
        if (speed != tx to rx) {
            mismatches += "At ${System.now / 1_000_000L} ms: expected $tx/$rx, got $speed"
        }
    }
    fun addBytes(tx: Long, rx: Long) {
        val (oldTx, oldRx) = TrafficStats.counters.getValue("wlan0")
        TrafficStats.counters = mapOf("wlan0" to (oldTx + tx to oldRx + rx))
    }

    expect(0, 0)
    repeat(3) { i ->
        addBytes(5, 10)
        val windowReady = i == 2
        expect(if (windowReady) 100 else 0, if (windowReady) 200 else 0, 50)
    }
    addBytes(10, 20)
    expect(100, 200, 100) // Keep the last rate without consuming the short window.
    addBytes(20, 40)
    expect(100, 200, 200)
    addBytes(2_000, 4_000)
    expect(100, 200, 20_000) // A long interval still uses its full elapsed time.

    ConnectivityManager.activeNetwork = null
    expect(0, 0)
    addBytes(50_000, 80_000)
    ConnectivityManager.activeNetwork = NetworkCapabilities.TRANSPORT_WIFI
    expect(0, 0) // The same counter source must not reuse the disconnected window.
    addBytes(100, 250)
    expect(100, 250)

    TrafficStats.failRx = true
    expect(0, 0) // A partial interface read must switch both directions to total counters.
    TrafficStats.total = 100_400L to 200_900L
    expect(400, 900)
    TrafficStats.failRx = false
    TrafficStats.counters = mapOf("wlan0" to (300_000L to 600_000L))
    expect(0, 0)
    TrafficStats.counters = mapOf("wlan0" to (300_150L to 600_300L))
    expect(150, 300)

    ConnectivityManager.activeNetwork = NetworkCapabilities.TRANSPORT_CELLULAR
    NetworkInterface.snapshot = listOf(NetworkInterface("rmnet0"))
    TrafficStats.counters = mapOf("rmnet0" to (1_000_000L to 2_000_000L))
    expect(0, 0) // No disconnect callback before the interface changes.
    TrafficStats.counters = mapOf("rmnet0" to (1_000_200L to 2_000_400L))
    expect(200, 400)

    NetworkInterface.snapshot = listOf(NetworkInterface("rmnet0"), NetworkInterface("wlan0"))
    TrafficStats.counters += "wlan0" to (300_150L to 600_300L)
    expect(0, 0) // The aggregate changed even though the transport did not.
    NetworkInterface.snapshot = NetworkInterface.snapshot!!.reversed()
    TrafficStats.counters = mapOf("rmnet0" to (1_000_240L to 2_000_480L), "wlan0" to (300_170L to 600_340L))
    expect(60, 120) // Different enumeration order, same aggregate.

    check(mismatches.isEmpty()) { mismatches.joinToString("\n") }
    println("PASS: zero baseline, short and long windows, disconnects, counter sources, and interface order")
}
