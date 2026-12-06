#!/usr/bin/env python3
from pathlib import Path
import argparse,os,re,subprocess,tempfile

import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import hyperceiler_test_paths as test_paths

BASE=Path(__file__).resolve().parent;SOURCE=BASE.parents[1];CACHE=test_paths.BUILD_CACHE;JAVA=test_paths.JAVA_HOME / 'bin'
RULE=SOURCE/'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/systemui/lockscreen/ScramblePIN.java'
DEPS=[CACHE/'changed-hooks-compile'/x for x in['hook-xposed-102-1.3.0.jar','api-102.0.0.jar']]+[test_paths.KOTLIN_HOME / 'lib/kotlin-stdlib.jar',test_paths.ANDROID_HOME / 'platforms/android-37.0/android.jar']

def run(out):
 out.mkdir(parents=True,exist_ok=False)
 with tempfile.TemporaryDirectory(prefix='hc-pin-')as t:
  w=Path(t);cp=os.pathsep.join(map(str,DEPS));cmd=[str(JAVA/'javac'),'--release','21','-proc:none','-cp',cp,'-d',str(w/'classes'),str(RULE),*map(str,(BASE/'fixtures').rglob('*.java'))];z=subprocess.run(cmd,capture_output=True,text=True);(out/'compile.txt').write_text(z.stdout+z.stderr);assert z.returncode==0,z.stdout+z.stderr
  z=subprocess.run([str(JAVA/'java'),'-ea','-cp',str(w/'classes')+os.pathsep+cp,'TestMain'],capture_output=True,text=True,timeout=60);(out/'tests.txt').write_text(z.stdout+z.stderr);print(z.stdout[-200:]);m=re.search(r'RESULT passes=(\d+) failures=(\d+)',z.stdout);assert m,z.stdout+z.stderr
  print(m[0])
  if not (z.returncode==0 and int(m[2])==0): raise SystemExit('host fixture failed')
if __name__=='__main__':
 p=argparse.ArgumentParser();p.add_argument('--output',type=Path,required=True);a=p.parse_args();run(a.output)
