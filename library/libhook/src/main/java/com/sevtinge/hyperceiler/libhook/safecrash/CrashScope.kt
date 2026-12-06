/*
 * This file is part of HyperCeiler.
 *
 * HyperCeiler is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 * Copyright (C) 2023-2026 HyperCeiler Contributions
 */
package com.sevtinge.hyperceiler.libhook.safecrash

import com.sevtinge.hyperceiler.common.utils.PrefsBridge
import com.sevtinge.hyperceiler.libhook.utils.api.PropUtils

object CrashScope {
    const val PROP_SAFE_MODE: String = "persist.service.hyperceiler.crash.report"
    private const val SETTINGS_PACKAGE = "com.android.settings"
    private const val LEGACY_SETTINGS_CONFIG_KEY = "system_settings_safe_mode_enable"

    // 包名 -> 简写别名
    private val scopeMap: Map<String, String> by lazy {
        mapOf(
            "com.android.systemui" to "systemui",
            SETTINGS_PACKAGE to "settings",
            "com.miui.home" to "home",
            "com.miui.securitycenter" to "center",
            "com.hchen.demo" to "demo"
        )
    }

    private val safeModeConfigMap: Map<String, String> by lazy {
        mapOf(
            "com.android.systemui" to "system_ui_safe_mode_enable",
            "com.miui.home" to "home_safe_mode_enable",
            SETTINGS_PACKAGE to "settings_safe_mode_enable",
            "com.miui.securitycenter" to "security_center_safe_mode_enable",
            "com.hchen.demo" to "demo_safe_mode_enable"
        )
    }

    // 简写别名 -> 包名
    private val swappedMap: Map<String, String> by lazy {
        scopeMap.entries.associate { (k, v) -> v to k }
    }

    @JvmStatic
    fun getAlias(packageName: String): String? = scopeMap[packageName]

    @JvmStatic
    fun getPackageName(alias: String): String? = swappedMap[alias]

    @JvmStatic
    fun isScopeApp(packageName: String?): Boolean = scopeMap.containsKey(packageName)

    @JvmStatic
    fun getSafeModeConfigKey(packageName: String): String? = safeModeConfigMap[packageName]

    @JvmStatic
    fun isSafeModeConfigEnabledByApp(packageName: String): Boolean {
        val key = getSafeModeConfigKey(packageName) ?: return false
        // 旧 Settings 开关只在应用端回显和清理，不改变 Hook 端门控。
        return PrefsBridge.getBoolean(key) ||
            (packageName == SETTINGS_PACKAGE && PrefsBridge.getBoolean(LEGACY_SETTINGS_CONFIG_KEY))
    }

    internal fun clearSafeModeConfigByApp(packageName: String) {
        val key = getSafeModeConfigKey(packageName) ?: return
        PrefsBridge.removeByApp(key)
        if (packageName == SETTINGS_PACKAGE) PrefsBridge.removeByApp(LEGACY_SETTINGS_CONFIG_KEY)
    }

    internal fun clearAllSafeModeConfigsByApp() {
        safeModeConfigMap.keys.forEach(::clearSafeModeConfigByApp)
    }

    @JvmStatic
    fun getCrashingAliases(): Set<String> = parseCrashingAliases(PropUtils.getProp(PROP_SAFE_MODE, ""))

    // PropUtils 在读取异常时返回默认值；不能把异常当成属性已清空。
    internal fun readCrashingAliases(): Set<String>? =
        PropUtils.getProp(PROP_SAFE_MODE, null)?.let(::parseCrashingAliases)

    private fun parseCrashingAliases(prop: String): Set<String> = prop.split(",")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .toSet()

    @JvmStatic
    fun isPackageInSafeModeProp(packageName: String): Boolean {
        val alias = getAlias(packageName) ?: return false
        return getCrashingAliases().contains(alias)
    }

    /**
     * 获取当前处于 Crash 状态的应用包名列表 (从属性读取)
     */
    @JvmStatic
    fun getCrashingPackages(): List<String> {
        return getCrashingAliases().mapNotNull { alias ->
            swappedMap[alias]
        }
    }
}
