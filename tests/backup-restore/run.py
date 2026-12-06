"""Host regressions: real scalar codec and restore/permission method bodies, no Android device."""
from pathlib import Path
import shutil
import subprocess
import sys
from tempfile import TemporaryDirectory

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
from hyperceiler_test_paths import java_tool

ROOT = HERE.parents[1]
SOURCE = ROOT / 'app/src/main/java/com/sevtinge/hyperceiler/settings/SettingsFragment.java'
CODEC = ROOT / 'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/utils/api/BackupValueCodec.java'


def tool(name):
    configured = java_tool(name)
    return configured if configured.is_file() else Path(shutil.which(name) or name)


def method(source, decl):
    start = source.index('    ' + decl)
    return source[start:source.index('\n    }', start) + 6]


with TemporaryDirectory() as tmp:
    temp = Path(tmp)
    text = SOURCE.read_text(encoding='utf8')
    methods = '\n'.join(method(text, decl) for decl in (
        'public void onCreate(Bundle', 'public void onSaveInstanceState(', 'private void processRestore(',
        'private void continueRestoredScope(', 'public void onRequestPermissionsResult('))
    # Compile the production decisions with counters at the Android/backup/authorization boundaries.
    fixture = (HERE / 'RestoreFlow.fixture').read_text(encoding='utf8')
    java = temp / 'RestoreFlow.java'
    java.write_text(fixture.replace('/* PRODUCTION_METHODS */', methods.replace(
        'com.sevtinge.hyperceiler.core.R.string.', 'Labels.')), encoding='utf8')
    subprocess.run([str(tool('javac')), '-encoding', 'UTF-8', '-d', tmp, str(java), str(CODEC),
                    str(HERE / 'BackupValueCodecTest.java')], check=True, timeout=30)
    for main in ('com.sevtinge.hyperceiler.libhook.utils.api.BackupValueCodecTest', 'RestoreFlow'):
        subprocess.run([str(tool('java')), '-cp', tmp, main], check=True, timeout=15)
    print('Backup value types and restore permission flow: PASS (host fixtures)')
