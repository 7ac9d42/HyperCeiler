/*
  * This file is part of HyperCeiler.

  * HyperCeiler is free software: you can redistribute it and/or modify
  * it under the terms of the GNU Affero General Public License as
  * published by the Free Software Foundation, either version 3 of the
  * License.

  * This program is distributed in the hope that it will be useful,
  * but WITHOUT ANY WARRANTY; without even the implied warranty of
  * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
  * GNU Affero General Public License for more details.

  * You should have received a copy of the GNU Affero General Public License
  * along with this program.  If not, see <https://www.gnu.org/licenses/>.

  * Copyright (C) 2023-2026 HyperCeiler Contributions
*/
package com.sevtinge.hyperceiler.libhook.rules.systemui.statusbar.network

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.text.TextUtils
import android.widget.TextView
import androidx.annotation.RequiresPermission
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.common.utils.PrefsBridge
import com.sevtinge.hyperceiler.libhook.R
import com.sevtinge.hyperceiler.libhook.base.BaseHook
import com.sevtinge.hyperceiler.libhook.utils.api.DeviceHelper.System.isMoreHyperOSVersion
import com.sevtinge.hyperceiler.libhook.utils.hookapi.tool.AppsTool.getModuleRes
import io.github.lingqiqi5211.ezhooktool.core.findMethod
import io.github.lingqiqi5211.ezhooktool.core.findMethodBestMatch as resolveMethod
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.getObjectField
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.getObjectFieldAs
import io.github.lingqiqi5211.ezhooktool.core.loadClassOrNull
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createAfterHooks
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createBeforeHook
import java.net.NetworkInterface
import kotlin.math.roundToLong

object NewNetworkSpeed : BaseHook() {
    private var connectivityManager: ConnectivityManager? = null
    private val trafficBytes = LongArray(2)
    private var measureTimeNanos: Long = 0L
    private var hasTrafficBaseline = false

    private var txBytesTotal: Long = 0
    private var rxBytesTotal: Long = 0

    private var txSpeed: Long = 0
    private var rxSpeed: Long = 0
    private var trafficBaselineInterfaces: Set<String>? = null

    // 仅缓存成功解析的方法；初始化抛异常时，下一次有可用接口仍会重试。
    private val trafficMethods by lazy {
        val owner = TrafficStats::class.java
        resolveMethod(owner, "getTxBytes", String::class.java) to
            resolveMethod(owner, "getRxBytes", String::class.java)
    }

    //  隐藏慢速
    private val hideLow by lazy {
        PrefsBridge.getBoolean("system_ui_statusbar_network_speed_hide")
    }
    // 网速均低于设定值隐藏
    private val allHideLow by lazy {
        PrefsBridge.getBoolean("system_ui_statusbar_network_speed_hide_all")
    }
    //  慢速水平
    private val lowLevel by lazy {
        PrefsBridge.getInt("system_ui_statusbar_network_speed_hide_slow", 1) * 1024
    }
    // 交换图标与网速位置
    private val swapPlaces by lazy {
        PrefsBridge.getBoolean("system_ui_statusbar_network_speed_swap_places")
    }
    // 网速图标
    private val icons by lazy {
        PrefsBridge.getStringAsInt("system_ui_statusbar_network_speed_icon", 2)
    }
    // 网速指示器样式
    private val networkStyle by lazy {
        PrefsBridge.getStringAsInt("system_ui_statusbar_network_speed_style", 0)
    }

    private val sharedStrArr = arrayOf("", "")
    @Volatile
    private var cachedUnits: CharArray? = null
    @Volatile
    private var cachedUnitSuffix: String? = null
    private const val KB = 1024.0
    private const val MB = KB * KB
    private const val GB = MB * 1024.0

    private val nscCls by lazy {
        loadClassOrNull("com.android.systemui.statusbar.policy.NetworkSpeedController", lpparam.classLoader)
    }
    private val nsvCls by lazy {
        loadClassOrNull("com.android.systemui.statusbar.views.NetworkSpeedView", lpparam.classLoader)
    }

    @RequiresPermission(Manifest.permission.ACCESS_NETWORK_STATE)
    override fun init() {
        if (isMoreHyperOSVersion(3f) && networkStyle != 0) {
            // 仅 HyperOS 3+ 出现末尾加空格的情况
            nsvCls?.let { cls ->
                runCatching {
                    cls.declaredMethods.filter {
                        (it.name.startsWith("updateNetworkSpeed") && it.parameterCount == 0) ||
                        (it.name == "setNetworkSpeed" && it.parameterCount == 2)
                    }.createAfterHooks {
                        val mNetworkSpeedNumberText = it.thisObject.getObjectFieldAs<TextView>("mNetworkSpeedNumberText")
                        val mNetworkSpeedNumber = it.thisObject.getObjectFieldAs<CharSequence>("mNetworkSpeedNumber")
                        if (mNetworkSpeedNumber != null && mNetworkSpeedNumberText != null) {
                            if (!TextUtils.equals(mNetworkSpeedNumber, mNetworkSpeedNumberText.text)) {
                                mNetworkSpeedNumberText.text = mNetworkSpeedNumber
                            }
                        }
                    }
                }.onFailure { e ->
                    XposedLog.e(TAG, lpparam.packageName, "failed to hook NetworkSpeedView space fix: ${e.message}", e)
                }
            }
        }

        runCatching {
            nscCls!!.findMethod { name("updateText"); paramCount(1) }.createBeforeHook {
                // 获取该方法中的 Context
                val mContext = it.thisObject.getObjectField("mContext") as Context

                // 更新网速
                updateNetworkSpeed(mContext)

                val strArr = sharedStrArr
                strArr[0] = ""
                strArr[1] = ""
                val totalSpeed = txSpeed + rxSpeed
                val isLowSpeed = hideLow && totalSpeed < lowLevel

                when (networkStyle) {
                    1, 2 -> {
                        // 单/双排显示总速率
                        if (!isLowSpeed) {
                            strArr[0] = humanReadableByteCount(mContext, totalSpeed)
                        }
                        it.args[0] = strArr
                    }
                    3, 4 -> {
                        val txLow = txSpeed < lowLevel
                        val rxLow = rxSpeed < lowLevel
                        val isAllLowSpeed = hideLow && allHideLow && txLow && rxLow
                        if (!isAllLowSpeed) {
                            val hideEachLow = hideLow && !allHideLow
                            val txStr = if (hideEachLow && txLow) "" else {
                                val arrow = when (icons) {
                                    2 -> if (txLow) "△" else "▲"
                                    3 -> if (txLow) " ▵" else " ▴"
                                    4 -> if (txLow) " ☖" else " ☗"
                                    5 -> "↑"
                                    6 -> "⇧"
                                    else -> ""
                                }
                                formatDirection(mContext, txSpeed, arrow)
                            }
                            val rxStr = if (hideEachLow && rxLow) "" else {
                                val arrow = when (icons) {
                                    2 -> if (rxLow) "▽" else "▼"
                                    3 -> if (rxLow) " ▿" else " ▾"
                                    4 -> if (rxLow) " ⛉" else " ⛊"
                                    5 -> "↓"
                                    6 -> "⇩"
                                    else -> ""
                                }
                                formatDirection(mContext, rxSpeed, arrow)
                            }
                            strArr[0] = when {
                                networkStyle == 4 -> "$txStr\n$rxStr"
                                rxStr.isNotEmpty() -> "$txStr $rxStr"
                                else -> txStr
                            }
                        }
                        it.args[0] = strArr
                    }
                    else -> {
                        if (isLowSpeed) {
                            it.args[0] = strArr
                        }
                    }
                }
            }
        }.onFailure { e ->
            XposedLog.e(TAG, lpparam.packageName, "hook failed by network speed: ${e.message}", e)
        }
    }

    private fun formatDirection(context: Context, speed: Long, arrow: String): String {
        val text = humanReadableByteCount(context, speed)
        return if (swapPlaces) "$arrow$text" else "$text$arrow"
    }

    // 返回参与计数的接口集合；null 表示总计数兜底，空集合仍是分接口口径的零值。
    private fun getTrafficBytes(out: LongArray): Set<String>? {
        out[0] = 0L // tx
        out[1] = 0L // rx

        return try {
            val interfaces = HashSet<String>()
            val list = NetworkInterface.getNetworkInterfaces()
            list?.asSequence()
                ?.filter { it.isUp && !it.isVirtual && !it.isLoopback && !it.isPointToPoint && it.name.isNotEmpty() }
                ?.forEach { iFace ->
                    val (txMethod, rxMethod) = trafficMethods
                    val name = iFace.name
                    out[0] += txMethod.invoke(null, name) as Long
                    out[1] += rxMethod.invoke(null, name) as Long
                    interfaces.add(name)
                }
            interfaces
        } catch (t: Throwable) {
            XposedLog.e(TAG, this.lpparam.packageName, t)
            out[0] = TrafficStats.getTotalTxBytes()
            out[1] = TrafficStats.getTotalRxBytes()
            null
        }
    }

    //  网速计算与隐藏相关
    @SuppressLint("DefaultLocale")
    private fun humanReadableByteCount(ctx: Context, bytes: Long): String {
        try {
            // 缓存模块 resources/units/suffix 以提高性能
            if (cachedUnits == null) {
                val modRes = getModuleRes(ctx)
                cachedUnitSuffix = if (PrefsBridge.getBoolean("system_ui_statusbar_network_speed_sec_unit")) "" else modRes.getString(R.string.system_ui_statusbar_network_speed_Bs)
                val unitsStr = modRes.getString(R.string.system_ui_statusbar_network_speed_speedunits)
                cachedUnits = when {
                    unitsStr.isNotEmpty() -> unitsStr.toCharArray()
                    else -> charArrayOf('K', 'M', 'G')
                }
            }

            val units = cachedUnits!!
            val unitSuffix = cachedUnitSuffix ?: ""

            val value: Double
            val expIndex: Int

            if (bytes >= GB) {
                value = bytes / GB
                expIndex = 2
            } else if (bytes >= MB) {
                value = bytes / MB
                expIndex = 1
            } else {
                value = bytes / KB
                expIndex = 0
            }

            val valueStr = if (value < 100.0f) String.format("%.1f", value) else String.format("%.0f", value)
            val pre = units.getOrElse(expIndex) { if (expIndex >= 2) 'G' else if (expIndex == 1) 'M' else 'K' }
            return if (networkStyle == 2) {
                "$valueStr\n${pre}$unitSuffix"
            } else {
                "$valueStr${pre}$unitSuffix"
            }
        } catch (t: Throwable) {
            XposedLog.e(TAG, this.lpparam.packageName, t)
            return ""
        }
    }

    @RequiresPermission(Manifest.permission.ACCESS_NETWORK_STATE)
    private fun updateNetworkSpeed(mContext: Context) {
        val connectivityManager = this.connectivityManager ?: (mContext.getSystemService(Context.CONNECTIVITY_SERVICE)
            as? ConnectivityManager)?.also { this.connectivityManager = it } ?: return
        val network = connectivityManager.activeNetwork
        val capabilities = network?.let { connectivityManager.getNetworkCapabilities(it) }
        val isConnected = capabilities?.run {
            hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        } ?: false

        if (!isConnected) {
            // 重连首帧重新读取计数，不用断网前的样本计算速度。
            hasTrafficBaseline = false
            txSpeed = 0L
            rxSpeed = 0L
            return
        }

        val nowNanos = System.nanoTime()
        val interval = nowNanos - measureTimeNanos

        // 短回调保留上次速率，不推进时间或字节基线。
        if (hasTrafficBaseline && interval in 0L..<150_000_000L) return

        val out = trafficBytes
        val interfaces = getTrafficBytes(out)
        val newTxBytes = out[0]
        val newRxBytes = out[1]

        if (hasTrafficBaseline && interval > 0L && interfaces == trafficBaselineInterfaces) {
            val txDelta = (newTxBytes - txBytesTotal).coerceAtLeast(0L)
            val rxDelta = (newRxBytes - rxBytesTotal).coerceAtLeast(0L)

            val seconds = interval / 1_000_000_000.0
            txSpeed = (txDelta / seconds).roundToLong()
            rxSpeed = (rxDelta / seconds).roundToLong()
        } else {
            txSpeed = 0L
            rxSpeed = 0L
        }

        // 时间、字节及计数口径始终来自同一个已采纳的样本。
        measureTimeNanos = nowNanos
        trafficBaselineInterfaces = interfaces
        txBytesTotal = newTxBytes
        rxBytesTotal = newRxBytes
        hasTrafficBaseline = true
    }
}
