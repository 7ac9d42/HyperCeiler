from pathlib import Path
import subprocess, sys, tempfile

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import hyperceiler_test_paths as test_paths

if sys.argv[1:]:
    sys.exit('Usage: python tests/hide-statusbar-screenshot/run.py')
root = test_paths.SOURCE_ROOT
tests = Path(__file__).resolve().parent
libhook = root / 'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook'
rule = libhook / 'rules/systemui/statusbar/HideStatusBarBeforeScreenshot.java'

with tempfile.TemporaryDirectory(prefix='hc-hide-statusbar-') as out:
    sources = list((tests / 'stubs').rglob('*.java')) + [rule, tests / 'HideStatusBarScreenshotRuleTest.java']
    subprocess.run([test_paths.java_tool('javac'), '-encoding', 'UTF-8', '-d', out, *sources], check=True, timeout=30)
    subprocess.run([test_paths.java_tool('java'), '-ea', '-cp', out,
                    'com.sevtinge.hyperceiler.libhook.rules.systemui.statusbar.HideStatusBarScreenshotRuleTest'],
                   check=True, timeout=30)
