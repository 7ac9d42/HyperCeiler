"""Run the unmodified hook on a JVM with EzHook core 1.3.0 and a controlled main queue."""
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile

here = Path(__file__).resolve().parent
sys.dont_write_bytecode = True
sys.path.insert(0, str(here.parent))
import hyperceiler_test_paths as paths

lib = paths.KOTLIN_HOME / 'lib'
compiler = os.environ.get('KOTLIN_COMPILER_CLASSPATH', str(lib / 'kotlin-compiler.jar'))
stdlib = os.environ.get('KOTLIN_STDLIB', str(lib / 'kotlin-stdlib.jar'))
cache = Path(os.environ.get('GRADLE_USER_HOME', Path.home() / '.gradle')) / 'caches/modules-2/files-2.1'
core, = (cache / 'io.github.lingqiqi5211.ezhooktool/core/1.3.0').glob('*/core-1.3.0.jar')
cp = os.pathsep.join([stdlib, str(core)])
java = paths.java_tool('java') if paths.java_tool('java').is_file() else shutil.which('java')
rule = paths.SOURCE_ROOT / 'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/systemui/controlcenter/ExpandNotificationKt.kt'
hooks = here.parent / 'os4-notification-expansion'
with tempfile.TemporaryDirectory(prefix='hc-heads-up-') as out:
    subprocess.run([java, '-cp', compiler, 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler', '-no-stdlib', '-no-reflect',
                    '-classpath', cp, '-d', out, rule, hooks/'HookParam.kt', hooks/'Hooks.kt', *here.glob('*.kt')], check=True, timeout=60)
    subprocess.run([java, '-cp', os.pathsep.join([out, cp]), 'com.android.systemui.statusbar.notification.row.HostTestKt'], check=True, timeout=20)
