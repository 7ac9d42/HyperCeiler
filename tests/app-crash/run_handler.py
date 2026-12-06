# SPDX-License-Identifier: AGPL-3.0-or-later
"""Drive the actual App uncaught-exception callback with failing report adapters."""
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from hyperceiler_test_paths import java_tool

source = Path(__file__).resolve().parents[2] / 'app/src/main/java/com/sevtinge/hyperceiler/Application.java'
app = source.read_text(encoding='utf-8')
start = app.index('    private void setupCrashHandler()')
method = app[start:app.index('\n    }', start) + len('\n    }')]

with TemporaryDirectory(prefix='hc-crash-handler-') as tmp:
    java = Path(tmp) / 'CrashHandlerTest.java'
    java.write_text('''
class CrashHandlerTest {
    static int persisted, logged, delegated, killed;
    static boolean failStorage, failLog;
    static Thread crashThread;
    static Throwable crash;
    static class Process { static int myPid() { return 42; } }
    static class System { static void exit(int code) { if (code != 1 || killed != 1) throw new AssertionError(); } }
    static class AppCrashStore {
        static void persist(Object context, Throwable ex) {
            persisted++;
            if (failStorage) throw new OutOfMemoryError("report allocation");
        }
    }
    static class AndroidLog {
        static void e(String tag, String message) {
            logged++;
            if (failLog) throw new IllegalStateException("logger unavailable");
        }
    }
    static void killProcess(int pid) { if (pid != 42) throw new AssertionError(); killed++; }
    Object getApplicationContext() { return this; }
''' + method + '''
    public static void main(String[] args) {
        crashThread = new Thread();
        crash = new IllegalArgumentException("original");
        for (int flags = 0; flags < 4; flags++) {
            persisted = logged = delegated = 0;
            failStorage = (flags & 1) != 0;
            failLog = (flags & 2) != 0;
            Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
                if (t != crashThread || e != crash) throw new AssertionError("original failure was replaced");
                delegated++;
            });
            new CrashHandlerTest().setupCrashHandler();
            Thread.getDefaultUncaughtExceptionHandler().uncaughtException(crashThread, crash);
            if (persisted != 1 || delegated != 1) throw new AssertionError("missing or repeated callback");
        }
        Thread.setDefaultUncaughtExceptionHandler(null);
        new CrashHandlerTest().setupCrashHandler();
        Thread.getDefaultUncaughtExceptionHandler().uncaughtException(crashThread, crash);
        if (killed != 1) throw new AssertionError("no-handler fallback did not run");
        java.lang.System.out.println("PASS: uncaught exception delegated once despite reporting failures");
    }
}
''', encoding='utf-8')
    subprocess.run([java_tool('javac'), '-encoding', 'UTF-8', '-d', tmp, java], check=True, timeout=30)
    subprocess.run([java_tool('java'), '-cp', tmp, 'CrashHandlerTest'], check=True, timeout=30)
