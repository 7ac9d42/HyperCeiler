"""Exercise preference notifications and the Dock refresh gates on the host JVM."""
from pathlib import Path
import subprocess
import sys
import tempfile

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
from hyperceiler_test_paths import SOURCE_ROOT, java_tool

common = SOURCE_ROOT / 'library/common/src/main/java/com/sevtinge/hyperceiler/common/utils'
dock = SOURCE_ROOT / 'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/home/dock'
gates = ('DockGeometryRefreshGate', 'DockRevealStyleRefreshGate')
sources = [*sorted((HERE / 'stubs').rglob('*.java')), common / 'PrefsBridge.java',
           common / 'prefs/PrefType.java', HERE / 'PrefsBridgeNotificationTest.java']
for gate in gates:
    sources.extend((dock / f'{gate}.java', HERE / f'{gate}Test.java'))
with tempfile.TemporaryDirectory(prefix='hc-dock-style-') as tmp:
    subprocess.run([java_tool('javac'), '-encoding', 'UTF-8', '-d', tmp, *sources], check=True, timeout=45)
    for cls in ['PrefsBridgeNotificationTest', *('com.sevtinge.hyperceiler.libhook.rules.home.dock.' + g + 'Test' for g in gates)]:
        subprocess.run([java_tool('java'), '-ea', '-cp', tmp, cls], check=True, timeout=20)
