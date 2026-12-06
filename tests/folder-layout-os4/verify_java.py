from pathlib import Path
import subprocess,sys
D=Path(__file__).resolve().parent;W=D.parents[1];R=Path(sys.argv[1]).resolve() if len(sys.argv)>1 else W
from tempfile import TemporaryDirectory
sys.path.insert(0, str(W/'tests'))
from hyperceiler_test_paths import java_tool
sources=list((W/'tests/home-layout-native/stubs').rglob('*.java'))+list((W/'tests/home-dock-window/stubs').rglob('*.java'))+[R/'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/provider/HomeLayoutPrefsSnapshot.java',R/'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/home/dock/HomeLayoutNativeEndpointOS4.java',D/'FolderLayoutEndpointTest.java',W/'tests/home-layout-native/HomeLayoutNativeEndpointOS4Test.java']
with TemporaryDirectory(prefix='hc-folder-layout-') as out:
 r=subprocess.run([java_tool('javac'),'-encoding','UTF-8','-d',out]+list(map(str,sources)),capture_output=True,text=True,encoding='utf8');print(r.stdout+r.stderr,end='')
 if r.returncode:sys.exit(r.returncode)
 for cls in ['HomeLayoutNativeEndpointOS4Test','FolderLayoutEndpointTest']:
  r=subprocess.run([java_tool('java'),'-ea','-cp',out,'com.sevtinge.hyperceiler.libhook.rules.home.dock.'+cls],capture_output=True,text=True,encoding='utf8');print(r.stdout+r.stderr,end='')
  if r.returncode:sys.exit(r.returncode)
print('LEGACY_JAVA_ENDPOINT=PASS; NEW_FOLDER_ENDPOINT=PASS')
