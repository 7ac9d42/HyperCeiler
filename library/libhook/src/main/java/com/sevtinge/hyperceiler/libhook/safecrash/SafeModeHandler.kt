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

import android.app.ApplicationErrorReport
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemProperties
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.common.utils.CrashIntentContract
import com.sevtinge.hyperceiler.common.utils.PrefsBridge
import com.sevtinge.hyperceiler.libhook.callback.ICrashHandler
import com.sevtinge.hyperceiler.libhook.utils.api.PropUtils.setProp

object SafeModeHandler : ICrashHandler {
    private const val TAG = "SafeModeHandler"

    override fun onCrashDetected(
        context: Context,
        pkgName: String,
        crashInfo: ApplicationErrorReport.CrashInfo?,
        longMsg: String?,
        stackTrace: String?
    ): Boolean {
        if (isInSafeModeByConfig(pkgName) || isInSafeModeByProp(pkgName)) {
            XposedLog.d(TAG, "$pkgName is already in safe mode, skipping UI launch.")
            return false
        }

        val alias = CrashScope.getAlias(pkgName) ?: return false
        updateCrashProp(alias)

        return runCatching {
            val intent = Intent().apply {
                component = ComponentName("com.sevtinge.hyperceiler", "com.sevtinge.hyperceiler.home.safemode.CrashActivity")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP

                putExtra(CrashIntentContract.KEY_PKG_ALIAS, alias)

                if (longMsg != null) putExtra(CrashIntentContract.KEY_LONG_MSG, longMsg)
                if (stackTrace != null) putExtra(CrashIntentContract.KEY_STACK_TRACE, stackTrace)

                crashInfo?.let {
                    putExtra(CrashIntentContract.KEY_THROW_CLASS, it.throwClassName)
                    putExtra(CrashIntentContract.KEY_THROW_FILE, it.throwFileName)
                    putExtra(CrashIntentContract.KEY_THROW_LINE, it.throwLineNumber)
                    putExtra(CrashIntentContract.KEY_THROW_METHOD, it.throwMethodName)
                }
            }
            context.startActivity(intent)
            true
        }.getOrElse {
            XposedLog.e(TAG, "Failed to start CrashActivity after safe mode update", it)
            true
        }
    }

    private fun isInSafeModeByConfig(pkgName: String): Boolean {
        return when (pkgName) {
            "com.android.systemui" -> PrefsBridge.getBoolean("system_ui_safe_mode_enable")
            "com.miui.home" -> PrefsBridge.getBoolean("home_safe_mode_enable")
            "com.android.settings" -> PrefsBridge.getBoolean("settings_safe_mode_enable")
            "com.miui.securitycenter" -> PrefsBridge.getBoolean("security_center_safe_mode_enable")
            else -> false
        }
    }

    private fun isInSafeModeByProp(pkgName: String): Boolean {
        return CrashScope.isPackageInSafeModeProp(pkgName)
    }

    @JvmStatic
    fun updateCrashProp(alias: String) {
        val uniqueProp = (CrashScope.getCrashingAliases() + alias)
            .filter { it.isNotEmpty() }
            .sorted()
            .joinToString(",")
        applyCrashProp(uniqueProp)
    }

    @JvmStatic
    fun setPackageSafeModeByApp(alias: String, enabled: Boolean): Boolean {
        val packageName = CrashScope.getPackageName(alias) ?: return false
        val key = CrashScope.getSafeModeConfigKey(packageName) ?: return false
        val aliases = CrashScope.readCrashingAliases() ?: return false
        if (!writeCrashAliasesByApp(if (enabled) aliases + alias else aliases - alias)) return false

        if (enabled) {
            PrefsBridge.putBoolean(key, true)
        } else {
            CrashScope.clearSafeModeConfigByApp(packageName)
        }
        return true
    }

    @JvmStatic
    fun clearSafeModeByApp(): Boolean {
        if (!writeCrashAliasesByApp(emptySet())) return false
        CrashScope.clearAllSafeModeConfigsByApp()
        return true
    }

    // 手动操作只有 Root 写入成功且回读一致后，才能改变持久化配置。
    private fun writeCrashAliasesByApp(aliases: Set<String>): Boolean =
        setProp(CrashScope.PROP_SAFE_MODE, aliases.sorted().joinToString(",")) &&
            CrashScope.readCrashingAliases() == aliases

    private fun applyCrashProp(value: String) {
        try {
            if (setProp(CrashScope.PROP_SAFE_MODE, value)) {
                return
            }
            XposedLog.w(TAG, "setProp returned false, falling back to SystemProperties.set")
        } catch (_: Throwable) {
            XposedLog.w(TAG, "setProp threw, falling back to SystemProperties.set")
        }

        try {
            SystemProperties.set(CrashScope.PROP_SAFE_MODE, value)
        } catch (ex: Exception) {
            XposedLog.e(TAG, "Failed to update safe mode prop", ex)
        }
    }
}
