#!/usr/bin/env python3
from pathlib import Path
import argparse,os,re,shlex,subprocess,tempfile

import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import hyperceiler_test_paths as test_paths

HERE=Path(__file__).resolve().parent;CACHE=test_paths.BUILD_CACHE;JAVA=test_paths.JAVA_HOME / 'bin';KH=test_paths.KOTLIN_HOME
SOURCE=test_paths.SOURCE_ROOT / 'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/systemui/controlcenter/media3/AmbientColorResolverOS4.kt';NATIVE_SOURCE=SOURCE.with_name('AmbientNativeColorOS4.kt')
def run(out):
 out.mkdir(parents=True,exist_ok=False)
 def command(cmd,name):
  r=subprocess.run(cmd,capture_output=True,text=True,timeout=90);(out/name).write_text(r.stdout+r.stderr);assert r.returncode==0,(name,r.stdout+r.stderr);return r
 with tempfile.TemporaryDirectory(prefix='hc-ambient-colors-')as t:
  w=Path(t);classes=w/'classes';classes.mkdir();jdk=JAVA.parent
  windows=os.name=='nt';so=w/('HyperCeilerAmbientOS4.dll' if windows else 'libHyperCeilerAmbientOS4.so')
  cxx=shlex.split(os.environ.get('CXX','g++'));platform='win32' if windows else 'linux'
  command([*cxx,'-shared',*([] if windows else ['-fPIC']),'-std=c++20','-Wall','-Wextra','-Werror','-I'+str(jdk/'include'),'-I'+str(jdk/'include'/platform),str(HERE/'native.cpp'),'-o',str(so)],'jni-build.txt')
  command([JAVA/'javac','--release','21','-proc:none','-d',classes,*sorted((HERE/'fixtures').rglob('*.java'))],'java-build.txt')
  command([JAVA/'java','-cp',KH/'lib/kotlin-compiler.jar','org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-kotlin-home',KH,'-jvm-target','21','-classpath',classes,'-d',classes,SOURCE,NATIVE_SOURCE,*sorted((HERE/'fixtures').glob('*.kt'))],'kotlin-build.txt')
  cp=os.pathsep.join(map(str,[classes,KH/'lib/kotlin-stdlib.jar']));cmd=[str(JAVA/'java'),'-ea','-Djava.library.path='+str(w),'-Dfixture.native='+str(so),'-cp',cp,'TestMainKt'];r=subprocess.run(cmd,capture_output=True,text=True,timeout=90);(out/'tests.txt').write_text(r.stdout+r.stderr);m=re.search(r'RESULT passes=(\d+) failures=(\d+)',r.stdout);assert m,r.stdout+r.stderr
  print(m[0])
  if not (r.returncode==0 and int(m[2])==0): raise SystemExit('host fixture failed')
  # Each bridge scenario starts a fresh JVM so that a previous library load cannot mask it.
  for main in ('BridgeMainKt','BridgeReloadMainKt'):
   for mode in ('loaded','missing'):
    libdir=w if mode=='loaded' else w/'missing'
    result=command([JAVA/'java','-ea','-Djava.library.path='+str(libdir),'-cp',cp,main,mode],f'{main}-{mode}.txt')
    print(result.stdout.strip())
if __name__=='__main__':
 p=argparse.ArgumentParser();p.add_argument('--output',required=True,type=Path);a=p.parse_args();run(a.output)
