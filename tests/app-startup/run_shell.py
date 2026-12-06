# SPDX-License-Identifier: AGPL-3.0-or-later
"""An explicit init may retry a failed shell, but must reuse a healthy one."""
from pathlib import Path
import sys

here = Path(__file__).resolve().parent
sys.path.insert(0, str(here.parent))
from host_java_fixture import run_fixture

owner = 'com.sevtinge.hyperceiler.common.utils.shell.'
src = here.parents[1] / 'library/common/src/main/java' / owner.replace('.', '/')
run_fixture([src / 'ShellInit.java', src / 'IResult.java'], {
    'com.sevtinge.hyperceiler.common.log.AndroidLog': '''public class AndroidLog {
        public static void e(String tag, String msg, Throwable t) {} public static void w(String tag, String msg) {}
    }''',
    owner + 'ShellExec': '''public class ShellExec {
        static int attempts; boolean dead;
        // ShellExec catches IOException: the first object is neither ready nor destroyed.
        final boolean started = ++attempts > 1;
        public ShellExec(boolean root, boolean output, IResult listener) {
            if (!root || !output || listener != null) throw new AssertionError();
        }
        public boolean ready() { return started; } public boolean isDestroy() { return dead; }
        public boolean isRoot() { return true; } public int close() { dead = true; return 0; }
    }''',
    owner + 'ShellStartupTest': '''public class ShellStartupTest {
        public static void main(String[] args) {
            ShellInit.init();
            if (ShellInit.ready() || ShellExec.attempts != 1) throw new AssertionError("failed init retried itself");
            ShellInit.init(); ShellInit.init();
            if (!ShellInit.ready() || ShellExec.attempts != 2) throw new AssertionError("retry/reuse");
            ShellInit.destroy(); ShellInit.init();
            if (!ShellInit.ready() || ShellExec.attempts != 3) throw new AssertionError("reopen");
            System.out.println("PASS: failed shell retries on demand, healthy shell reused, closed shell reopened");
        }
    }''',
}, owner + 'ShellStartupTest')
