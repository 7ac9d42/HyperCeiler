# SPDX-License-Identifier: AGPL-3.0-or-later
"""Exercise production pre-load gates and Dock recovery with property and JNI adapters."""
import os
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from hyperceiler_test_paths import KOTLIN_HOME, SOURCE_ROOT, java_tool

ROOT = SOURCE_ROOT / 'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook'
source = (ROOT / 'rules/home/other/NativeHomeHooksOS4.kt').read_text(encoding='utf-8')
start = source.index('    private fun preferencesAvailableLocked(')
end = source.index('\n    }', source.index('    private fun blockNativeLoadLocked(', start)) + len('\n    }')
gates = source[start:end]
recovery = source[source.index('    private fun onPreferencesReadyAfterRetryLocked()'):start]
watch = source[source.index('    private fun watchDockEnabled()'):source.rindex('\n}')]
listener = source[source.index('    private val dockEnabledListener ='):source.index('\n    /**', source.index('    private val dockEnabledListener ='))]
assert 'if (!nativeLoadAllowedLocked(source)) return' in source
lib = KOTLIN_HOME / 'lib'
compiler_cp = os.environ.get('HC_KOTLIN_COMPILER_CP') or str(lib / '*')
stdlib = os.environ.get('HC_KOTLIN_STDLIB') or str(lib / 'kotlin-stdlib.jar')

with TemporaryDirectory(prefix='hc-native-safe-mode-') as out:
    out = Path(out)
    paths = []
    for name, content in {
        'PrefsBridge.kt': '''package com.sevtinge.hyperceiler.common.utils
import android.content.SharedPreferences
object PrefsBridge : SharedPreferences {
    var ready = true
    var safe = false
    var broken = false
    var dock = true
    var failRegistration = false
    var failCatchUp = false
    var registrations = 0
    var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    fun getSharedPreferences(): SharedPreferences? = if (ready) this else null
    fun getBoolean(key: String): Boolean {
        check(!broken)
        return when (key) {
            "home_safe_mode_enable" -> safe
            "dock" -> { check(listener == null || !failCatchUp); dock }
            else -> false
        }
    }
    fun getStringAsInt(key: String, default: Int): Int = 1
    override fun registerOnSharedPreferenceChangeListener(value: SharedPreferences.OnSharedPreferenceChangeListener) {
        check(!failRegistration)
        registrations++
        listener = value
    }
    fun removeByApp(key: String) {}
}''',
        'SharedPreferences.kt': '''package android.content
interface SharedPreferences {
    fun interface OnSharedPreferenceChangeListener { fun change(prefs: SharedPreferences, key: String?) }
    fun registerOnSharedPreferenceChangeListener(value: OnSharedPreferenceChangeListener)
}''',
        'PropUtils.kt': '''package com.sevtinge.hyperceiler.libhook.utils.api
object PropUtils {
    var value = ""
    var readable = true
    fun getProp(key: String, fallback: String): String = if (readable) value else fallback
    fun getProp(key: String, fallback: Nothing?): String? = if (readable) value else fallback
}''',
        'GateFixture.kt': '''import android.content.SharedPreferences
import com.sevtinge.hyperceiler.common.utils.PrefsBridge
import com.sevtinge.hyperceiler.libhook.safecrash.CrashScope
import com.sevtinge.hyperceiler.libhook.utils.api.PropUtils
import java.util.concurrent.atomic.AtomicBoolean
class Gate {
    private val LAUNCHER_PACKAGE = "com.miui.home"
    private val DOCK_ENABLED_KEY = "dock"
    private val DOCK_ENABLED_STORAGE_KEY = "prefs_key_dock"
    private val loadStarted = AtomicBoolean(true)
    private val libraryLoaded = true
    private val preferencesRecoveryRunning = AtomicBoolean()
    private val dockWatchStarted = AtomicBoolean()
    val dockWrites = mutableListOf<Boolean>()
    private fun ensureLoadedLocked(source: String): Unit = error("Unexpected load")
    private fun nativeConfigure(high: Boolean, disable: Boolean, glass: Boolean) = 1
    private fun nativeSetDockEnabled(enabled: Boolean): Int { dockWrites += enabled; return 1 }
    private fun hex(n: Int) = n.toString()
    fun recover() = onPreferencesReadyAfterRetryLocked()
    val nativeLoadPending = AtomicBoolean()
    val nativeLoadBlocked = AtomicBoolean()
    val preferencesRecoveryPending = AtomicBoolean(true)
    private fun stage(message: String) {}
    private fun describe(error: Throwable) = error.toString()
    fun admit() = !nativeLoadBlocked.get() && nativeLoadAllowedLocked("fixture")
''' + gates + '\n' + recovery + '\n' + listener + '\n' + watch + '''
}
fun main() {
    PrefsBridge.ready = false
    val waiting = Gate()
    check(!waiting.admit() && waiting.nativeLoadPending.get() && !waiting.nativeLoadBlocked.get())
    PrefsBridge.ready = true
    check(waiting.admit())

    PropUtils.readable = false
    val unknown = Gate()
    check(!unknown.admit() && unknown.nativeLoadBlocked.get() && !unknown.preferencesRecoveryPending.get()) {
        "unreadable property was treated as an empty property"
    }
    check(!CrashScope.isPackageInSafeModeProp("com.miui.home")) // Legacy Java/UI behavior unchanged.
    PropUtils.readable = true
    check(!unknown.admit() && Gate().admit())
    PropUtils.value = " systemui, home "
    check(!Gate().admit())
    PropUtils.value = "systemui"
    check(Gate().admit())

    PrefsBridge.safe = true
    check(!Gate().admit())
    PrefsBridge.safe = false
    PrefsBridge.broken = true
    check(!Gate().admit())
    println("PASS: native safe-mode gate distinguishes unavailable, empty, enabled and deferred")

    val dock = Gate()
    dock.recover()
    check(dock.dockWrites.isEmpty() && dock.preferencesRecoveryPending.get())
    PrefsBridge.broken = false
    PrefsBridge.failRegistration = true
    dock.recover()
    check(dock.dockWrites == listOf(true) && dock.preferencesRecoveryPending.get())
    check(PrefsBridge.registrations == 0)
    PrefsBridge.failRegistration = false
    PrefsBridge.failCatchUp = true
    dock.recover()
    check(dock.dockWrites == listOf(true, true) && dock.preferencesRecoveryPending.get()) {
        "Failed catch-up must not turn Dock off or retire the pending recovery"
    }
    PrefsBridge.listener!!.change(PrefsBridge, "prefs_key_dock")
    check(dock.dockWrites == listOf(true, true))

    PrefsBridge.failCatchUp = false
    PrefsBridge.dock = false
    dock.recover()
    check(dock.dockWrites == listOf(true, true, false) && !dock.preferencesRecoveryPending.get())
    check(PrefsBridge.registrations == 1)
    PrefsBridge.dock = true
    PrefsBridge.listener!!.change(PrefsBridge, "prefs_key_dock")
    check(dock.dockWrites.last() && dock.dockWrites.size == 4)
    println("PASS: failed Dock reads preserve the last setting; recovery and listener retry succeed")
}''',
    }.items():
        target = out / name
        target.write_text(content, encoding='utf-8')
        paths.append(target)
    jar = out / 'fixture.jar'
    subprocess.run([java_tool('java'), '-cp', compiler_cp, 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler',
                    '-no-stdlib', '-no-reflect', '-classpath', stdlib, '-jvm-target', '17', '-d', jar,
                    ROOT / 'safecrash/CrashScope.kt', *paths], check=True, timeout=45)
    subprocess.run([java_tool('java'), '-cp', os.pathsep.join((str(jar), stdlib)), 'GateFixtureKt'],
                   check=True, timeout=20)
