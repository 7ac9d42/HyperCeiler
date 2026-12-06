import com.sevtinge.hyperceiler.common.utils.PrefsBridge.values
import com.sevtinge.hyperceiler.libhook.safecrash.CrashScope
import com.sevtinge.hyperceiler.libhook.safecrash.SafeModeHandler.clearSafeModeByApp
import com.sevtinge.hyperceiler.libhook.safecrash.SafeModeHandler.setPackageSafeModeByApp
import com.sevtinge.hyperceiler.libhook.utils.api.PropUtils

fun main(xmlKeys: Array<String>) {
    for (entry in xmlKeys) {
        val (pkg, key) = entry.split('=')
        check(key == "prefs_key_${CrashScope.getSafeModeConfigKey(pkg)}") { entry }
    }
    val legacy = "system_settings_safe_mode_enable"
    val current = "settings_safe_mode_enable"
    val home = "home_safe_mode_enable"
    val before = mapOf(legacy to true, home to true)
    values.putAll(before)
    check(CrashScope.isSafeModeConfigEnabledByApp("com.android.settings"))

    // Rejected write, even though the property already contains the desired alias.
    PropUtils.name = CrashScope.PROP_SAFE_MODE
    PropUtils.value = "home,settings"
    check(!setPackageSafeModeByApp("settings", true) && values == before)
    PropUtils.accept = true  // Acknowledged write, unchanged readback.
    check(!setPackageSafeModeByApp("settings", false) && values == before)
    check(!clearSafeModeByApp() && values == before)
    PropUtils.value = null  // Unavailable is not a confirmed empty property.
    check(!clearSafeModeByApp() && values == before)

    PropUtils.value = "home"
    PropUtils.persist = true
    check(setPackageSafeModeByApp("settings", true) && values[current] == true)
    check(CrashScope.getCrashingAliases() == setOf("settings", "home"))
    check(setPackageSafeModeByApp("settings", false) && values == mapOf(home to true))
    check(PropUtils.value == "home")
    check(clearSafeModeByApp() && values.isEmpty() && PropUtils.value.isEmpty())
    println("PASS: manual safe mode preserves preferences on write failure; verified exits clear only their scope")
}
