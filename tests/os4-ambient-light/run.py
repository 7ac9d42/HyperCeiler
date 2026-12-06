#!/usr/bin/env python3
from pathlib import Path
import argparse,os,re,shutil,subprocess,tempfile,zipfile

import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import hyperceiler_test_paths as test_paths

BASE=Path(__file__).resolve().parent;SOURCE=BASE.parents[1];CACHE=test_paths.BUILD_CACHE;KH=test_paths.KOTLIN_HOME

def java_tool(name):
 p=test_paths.java_tool(name)
 return str(p) if p.is_file() else shutil.which(name) or str(p)

def kotlin_command():
 compiler_cp=os.environ.get('KOTLIN_COMPILER_CLASSPATH')
 if compiler_cp:
  return [java_tool('java'),'-cp',compiler_cp,'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-stdlib','-no-reflect']
 return [java_tool('java'),'-cp',str(KH/'lib/kotlin-compiler.jar'),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-kotlin-home',str(KH)]
RULE=SOURCE/'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/systemui/controlcenter/media3/AmbientLightOS4.kt'
ROUTE=RULE.with_name('AmbientLight.kt')
HOOK_DEPS=[CACHE/'changed-hooks-compile'/x for x in ['hook-xposed-102-1.3.0.jar','core-1.3.0.jar','api-102.0.0.jar']]
STDLIB=Path(os.environ.get('KOTLIN_STDLIB',KH/'lib/kotlin-stdlib.jar'))

def run(out,host_deps=None):
 out.mkdir(parents=True,exist_ok=False);logs=''
 with tempfile.TemporaryDirectory(prefix='hc-ambient-')as t:
  w=Path(t);classes=w/'classes';classes.mkdir()
  deps=[*(host_deps or HOOK_DEPS),STDLIB];runtime_deps=[]
  for index,dep in enumerate(deps):
   if dep.suffix=='.aar':
    jar=w/f'{index}-{dep.stem}.jar'
    with zipfile.ZipFile(dep) as aar: jar.write_bytes(aar.read('classes.jar'))
    runtime_deps.append(jar)
   else: runtime_deps.append(dep)
  cp=os.pathsep.join(map(str,runtime_deps));allcp=str(classes)+os.pathsep+cp
  def cmd(c):
   nonlocal logs
   r=subprocess.run(c,capture_output=True,text=True,timeout=90);logs+=r.stdout+r.stderr;(out/'build.txt').write_text(logs,encoding='utf-8');assert r.returncode==0,logs
  files=[p for p in (BASE/'fixtures').rglob('*.java')if p.name not in ['TestMain.java','Targets.java']]
  cmd([java_tool('javac'),'--release','21','-proc:none','-cp',cp,'-d',str(classes),*map(str,files)])
  adapter_sources=[str(RULE),*map(str,(BASE/'fixtures').rglob('*.kt'))]
  adapter_sources.append(str(ROUTE))
  cmd([*kotlin_command(),'-jvm-target','21','-classpath',allcp,'-d',str(classes),*adapter_sources])
  cmd([java_tool('javac'),'--release','21','-proc:none','-cp',allcp,'-d',str(classes),str(BASE/'fixtures/Targets.java'),str(BASE/'fixtures/TestMain.java')])
  r=subprocess.run([java_tool('java'),'-ea','-cp',allcp,'TestMain'],capture_output=True,text=True,timeout=60);(out/'tests.txt').write_text(r.stdout+r.stderr,encoding='utf-8');print(r.stdout[-1500:]);m=re.search(r'RESULT passes=(\d+) failures=(\d+)',r.stdout);assert m,r.stdout+r.stderr
  print(m[0])
  if not (r.returncode==0 and int(m[2])==0 and int(m[1])==100): raise SystemExit('host fixture failed')

if __name__=='__main__':
 p=argparse.ArgumentParser();p.add_argument('--output',type=Path,required=True)
 p.add_argument('--host-classpath',type=Path,nargs='+',metavar='JAR_OR_AAR',help='Compile the adapter and route with host fixtures and supplied API102/EzHook inputs, without historical SDK or peer artifacts.')
 a=p.parse_args();run(a.output,host_deps=a.host_classpath)
