#!/usr/bin/env python3
import os
from pathlib import Path
import subprocess
import sys
import tempfile

sys.dont_write_bytecode = True
BASE = Path(__file__).resolve().parent
sys.path.insert(0, str(BASE.parent))
import hyperceiler_test_paths as test_paths

CACHE = test_paths.BUILD_CACHE
KH = test_paths.KOTLIN_HOME
RULE = test_paths.SOURCE_ROOT / 'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/systemui/statusbar/icon/v/WifiStandard.kt'
DEPS = [CACHE / 'changed-hooks-compile' / name for name in (
    'hook-xposed-102-1.3.0.jar', 'core-1.3.0.jar', 'api-102.0.0.jar',
)] + [KH / 'lib/kotlin-stdlib.jar', test_paths.ANDROID_HOME / 'platforms/android-37.0/android.jar']
COROUTINES = CACHE / 'gradle-home/caches/modules-2/files-2.1/org.jetbrains.kotlinx/kotlinx-coroutines-core-jvm/1.9.0'


def run():
    with tempfile.TemporaryDirectory(prefix='hc-wifi-') as temp:
        classes = Path(temp) / 'classes'
        classes.mkdir()
        cp = os.pathsep.join(map(str, [*DEPS, *COROUTINES.glob('*/*.jar')]))
        allcp = str(classes) + os.pathsep + cp
        javac, java = (test_paths.java_tool(name) for name in ('javac', 'java'))
        fixtures = BASE / 'fixtures'
        steps = (
            ([javac, '--release', '21', '-proc:none', '-cp', cp, '-d', classes,
              *fixtures.rglob('*.java')], 90),
            ([java, '-cp', KH / 'lib/kotlin-compiler.jar', 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler',
              '-kotlin-home', KH, '-jvm-target', '21', '-classpath', allcp, '-d', classes,
              RULE, fixtures / 'TestMain.kt'], 90),
            ([java, '-ea', '-cp', allcp, 'TestMainKt'], 60),
        )
        for command, timeout in steps:
            result = subprocess.run(command, timeout=timeout)
            if result.returncode:
                return result.returncode
    return 0


if __name__ == '__main__':
    if len(sys.argv) != 1:
        raise SystemExit(f'Usage: {sys.argv[0]}')
    raise SystemExit(run())
