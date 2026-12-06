#!/usr/bin/env python3
"""Run manual safe-mode transactions with in-memory properties and preferences."""
import os
from pathlib import Path
import re
import sys
from tempfile import TemporaryDirectory
from xml.etree import ElementTree

here = Path(__file__).resolve().parent
sys.dont_write_bytecode = True
sys.path.insert(0, str(here.parent))
from host_kotlin_fixture import compiler_paths, cp, run
from hyperceiler_test_paths import ANDROID_HOME, SOURCE_ROOT as root

java = Path('src/main/java/com/sevtinge/hyperceiler')
libhook = root / 'library/libhook' / java / 'libhook'
fragment = (root / 'app' / java / 'home/safemode/SafeModeFragment.java').read_text(encoding='utf-8')
xml = ElementTree.parse(root / 'app/src/main/res/xml/prefs_settings_safe_mode.xml')
android = '{http://schemas.android.com/apk/res/android}'

switches = list(xml.iter('SwitchPreference'))
keys = {switch.get(android + 'key') for switch in switches}
assert len(switches) == len(keys) == 5
assert all(switch.get(android + 'persistent') == 'false' for switch in switches)
assert keys == set(re.findall(r'"(prefs_key_\w+)"', fragment))

compiler, stdlib = compiler_paths()
android_jar = Path(os.environ.get('ANDROID_JAR', ANDROID_HOME / 'platforms/android-37.2/android.jar'))
if not android_jar.is_file():
    raise SystemExit('Set ANDROID_JAR to the local Android platform jar.')
with TemporaryDirectory(prefix='hc-manual-safe-mode-') as classes:
    dependencies = cp(classes, android_jar, stdlib)
    run('javac', '--release', '17', '-proc:none', '-d', classes, here / 'PropUtils.java')
    run('java', '-cp', cp(*compiler), 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler',
        '-no-stdlib', '-no-reflect', '-classpath', dependencies, '-d', classes,
        libhook / 'safecrash/CrashScope.kt', libhook / 'safecrash/SafeModeHandler.kt',
        libhook / 'callback/ICrashHandler.kt', root / 'library/common' / java / 'common/utils/CrashIntentContract.java',
        root / 'library/hidden-api/src/main/java/android/os/SystemProperties.java', *here.glob('*.kt'))
    run('java', '-cp', dependencies, 'ManualSafeModeTestKt',
        *(s.attrib[android + 'summary'] + '=' + s.attrib[android + 'key'] for s in switches))
