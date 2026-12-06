#!/usr/bin/env python3
from pathlib import Path
import argparse,os,re,subprocess,tempfile

import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import hyperceiler_test_paths as test_paths

HERE=Path(__file__).resolve().parent;CACHE=test_paths.BUILD_CACHE;JAVA=test_paths.JAVA_HOME / 'bin';KH=test_paths.KOTLIN_HOME;SOURCE=test_paths.SOURCE_ROOT / 'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/systemui/controlcenter/media3/CustomBackgroundRendererOS4.kt';CONFIG=test_paths.SOURCE_ROOT / 'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/utils/hookapi/systemui/controlcenter/media/MediaViewColorConfig.kt'
def run(out):
 out.mkdir(parents=True,exist_ok=False)
 def command(cmd,name):
  cmd=list(map(str,cmd));r=subprocess.run(cmd,capture_output=True,text=True,timeout=90);(out/name).write_text(r.stdout+r.stderr);assert r.returncode==0,(name,r.stdout+r.stderr);return r
 with tempfile.TemporaryDirectory(prefix='hc-background-renderer-')as t:
  w=Path(t);classes=w/'classes';classes.mkdir();cp=os.pathsep.join(map(str,[classes,KH/'lib/kotlin-stdlib.jar']))
  k=[JAVA/'java','-cp',KH/'lib/kotlin-compiler.jar','org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-kotlin-home',KH,'-jvm-target','21','-classpath',cp,'-d',classes]
  command([*k,CONFIG],'config-build.txt')
  command([JAVA/'javac','--release','21','-proc:none','-cp',cp,'-d',classes,*sorted((HERE/'fixtures').rglob('*.java'))],'java-build.txt')
  command([*k,SOURCE,HERE/'fixtures/TestMain.kt'],'kotlin-build.txt')
  cmd=[str(JAVA/'java'),'-ea','-cp',cp,'TestMainKt'];r=subprocess.run(cmd,capture_output=True,text=True,timeout=90);(out/'tests.txt').write_text(r.stdout+r.stderr);m=re.search(r'RESULT passes=(\d+) failures=(\d+)',r.stdout);assert m,r.stdout+r.stderr
  print(m[0])
  if not (r.returncode==0 and int(m[2])==0): raise SystemExit('host fixture failed')
if __name__=='__main__':
 p=argparse.ArgumentParser();p.add_argument('--output',type=Path,required=True);a=p.parse_args();run(a.output)
