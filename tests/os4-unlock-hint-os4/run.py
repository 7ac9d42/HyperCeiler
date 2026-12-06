#!/usr/bin/env python3
"""Production Kotlin + real EzHook/API102 on a host fixture, not the OEM queue."""
from pathlib import Path
import argparse,os,re,subprocess,tempfile

import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import hyperceiler_test_paths as test_paths

BASE=Path(__file__).resolve().parent;SOURCE=BASE.parents[1];CACHE=test_paths.BUILD_CACHE;JAVA=test_paths.JAVA_HOME / 'bin';KH=test_paths.KOTLIN_HOME
RULE=SOURCE/'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/systemui/lockscreen/HideLockScreenHintOS4.kt';ROUTE=RULE.with_name('HideLockScreenHint.kt')
DEPS=[CACHE/'changed-hooks-compile'/x for x in ['hook-xposed-102-1.3.0.jar','core-1.3.0.jar','api-102.0.0.jar']]+[KH/'lib/kotlin-stdlib.jar',test_paths.ANDROID_HOME / 'platforms/android-37.0/android.jar']

def run(out):
 out.mkdir(parents=True,exist_ok=False);logs=''
 with tempfile.TemporaryDirectory(prefix='hc-unlock-hint-')as t:
  w=Path(t);classes=w/'classes';classes.mkdir();cp=os.pathsep.join(map(str,DEPS));allcp=str(classes)+os.pathsep+cp
  def cmd(c):
   nonlocal logs
   c=list(map(str,c));p=subprocess.run(c,capture_output=True,text=True);logs+=p.stdout+p.stderr;(out/'build.txt').write_text(logs);assert p.returncode==0,logs
  def kotlin(dest,classpath,src):cmd([JAVA/'java','-cp',KH/'lib/kotlin-compiler.jar','org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-kotlin-home',KH,'-jvm-target','21','-classpath',classpath,'-d',dest,*src])
  fixtures=[p for p in (BASE/'fixtures').rglob('*.java')if p.name!='TestMain.java']
  cmd([JAVA/'javac','--release','21','-proc:none','-cp',cp,'-d',classes,*fixtures]);kotlin(classes,allcp,[RULE,ROUTE])
  cmd([JAVA/'javac','--release','21','-proc:none','-cp',allcp,'-d',classes,BASE/'fixtures/TestMain.java'])
  p=subprocess.run([str(JAVA/'java'),'-ea','-cp',allcp,'TestMain'],capture_output=True,text=True,timeout=60);(out/'tests.txt').write_text(p.stdout+p.stderr);m=re.search(r'RESULT passes=(\d+) failures=(\d+)',p.stdout);assert m,p.stdout+p.stderr
  print(m[0])
  if not (p.returncode==0 and int(m[2])==0 and int(m[1])+int(m[2])==58): raise SystemExit('host fixture failed')
if __name__=='__main__':
 p=argparse.ArgumentParser();p.add_argument('--output',type=Path,required=True);a=p.parse_args();run(a.output)
