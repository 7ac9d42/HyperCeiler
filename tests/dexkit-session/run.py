# SPDX-License-Identifier: AGPL-3.0-or-later
"""Run production BaseLoad against deterministic executor and bridge test doubles."""
from pathlib import Path
import sys

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
from host_java_fixture import run_fixture

PKG = 'com.sevtinge.hyperceiler.'
HOOK = PKG + 'libhook.'
BASE = HOOK + 'base.'
STUBS = {
    'android.content.Context': 'public class Context {}',
    'io.github.libxposed.api.XposedInterface': 'public interface XposedInterface {}',
    'io.github.lingqiqi5211.ezhooktool.xposed.EzResources': 'public class EzResources { public static void inject(android.content.Context c) {} }',
    'io.github.lingqiqi5211.ezhooktool.xposed.EzXposed': 'public class EzXposed { public static android.content.Context getAppContextOrNull() { return null; } }',
    PKG + 'common.log.XposedLog': '''public class XposedLog {
        public static void init(io.github.libxposed.api.XposedInterface i) {}
        public static void i(String... s) {} public static void e(Object... o) {} public static void w(String... s) {}
    }''',
    PKG + 'common.utils.api.ProjectApi': 'public class ProjectApi { public static final String mAppModulePkg = "fixture.host"; }',
    HOOK + 'utils.api.ContextUtils': '''public class ContextUtils {
        public static void getWaitContext(java.util.function.Consumer<android.content.Context> callback, boolean system) {}
    }''',
    HOOK + 'utils.api.ThreadPoolManager': '''public class ThreadPoolManager {
        public static java.util.concurrent.ExecutorService executor;
        public static java.util.concurrent.ExecutorService getInstance() { return executor; }
    }''',
    HOOK + 'utils.hookapi.dexkit.DexKit': '''public class DexKit {
        public static volatile int closes;
        public static void ready(com.sevtinge.hyperceiler.libhook.base.PackageTarget t, String s) {}
        public static void close() { closes++; }
    }''',
    BASE + 'PackageTarget': '''public class PackageTarget {
        public String getPackageName() { return "fixture.host"; }
        public ClassLoader getClassLoader() { return getClass().getClassLoader(); }
        public boolean isSystemServer() { return false; }
    }''',
    BASE + 'BaseHook': '''public class BaseHook {
        public final String TAG = getClass().getSimpleName();
        public static void prepareHotReload() {}
        protected boolean useDexKit() { return true; }
        protected boolean initDexKit() { return true; }
        protected void setDexKitInitInProgress(boolean b) {}
        protected void init() {}
    }''',
    BASE + 'HookDiagnostics': '''public class HookDiagnostics {
        public static void lifecycle(BaseHook h, String s, String p, String reason) {}
        public static void failure(String h, String s, Throwable t) {}
        public interface Scope extends AutoCloseable { @Override void close(); }
        public static Scope scope(BaseHook h) { return () -> {}; }
    }''',
}

run_fixture([HERE.parents[1] / ('library/libhook/src/main/java/' + BASE.replace('.', '/') + 'BaseLoad.java'),
             HERE / 'DexKitSessionTest.java'], STUBS, BASE + 'DexKitSessionTest')
