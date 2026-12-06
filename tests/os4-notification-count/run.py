#!/usr/bin/env python3
"""Execute the complete OS4 rule + SystemUIB route via the real EzHook API102 chain.
Android registration/target methods are host adapters; this is not a device test.
"""
from pathlib import Path
import argparse,os,re,subprocess,tempfile

import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import hyperceiler_test_paths as test_paths

BASE=Path(__file__).resolve().parent
SOURCE=BASE.parents[1]
ROOT=test_paths.TEST_DATA_ROOT
PKG=SOURCE/'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook'
RULE=PKG/'rules/systemui/controlcenter/RemoveNotifNumLimitOS4.java'
ROUTE=PKG/'app/SystemUI/SystemUIB.java'
CACHE=test_paths.BUILD_CACHE
JAVA=test_paths.JAVA_HOME / 'bin'
DEPS=[CACHE/'changed-hooks-compile'/x for x in ['hook-xposed-102-1.3.0.jar','api-102.0.0.jar']]+list((CACHE/'gradle-home/caches/modules-2/files-2.1/org.jetbrains.kotlin/kotlin-stdlib/2.4.10').rglob('*.jar'))+[test_paths.ANDROID_HOME / 'platforms/android-37.0/android.jar']
def write(w,name,text):
 p=w/(name.replace('.','/')+'.java');p.parent.mkdir(parents=True,exist_ok=True);p.write_text(text)
def run(out):
 out.mkdir(parents=True,exist_ok=True);rule=RULE.read_text();route=ROUTE.read_text()
 cp=os.pathsep.join(map(str,DEPS))
 with tempfile.TemporaryDirectory(prefix='hc-notif-count-')as tmp:
  w=Path(tmp)
  for p in (BASE/'fixtures').rglob('*.java'):
   dest=w/p.relative_to(BASE/'fixtures');dest.parent.mkdir(parents=True,exist_ok=True);dest.write_bytes(p.read_bytes())
  write(w,'com.sevtinge.hyperceiler.libhook.rules.systemui.controlcenter.RemoveNotifNumLimitOS4',rule)
  write(w,'com.sevtinge.hyperceiler.libhook.app.SystemUI.SystemUIB',route)
  write(w,'com.hchen.database.HookBase','package com.hchen.database; public @interface HookBase { String targetPackage(); int minSdk(); }')
  write(w,'com.sevtinge.hyperceiler.common.utils.PrefsBridge','''package com.sevtinge.hyperceiler.common.utils;
public class PrefsBridge {public static boolean enabled;
public static boolean getBoolean(String k){return k.equals("system_ui_control_center_remove_notif_num_limit")&&enabled;}
public static boolean getBoolean(String k,boolean d){return getBoolean(k);}
public static int getInt(String k,int d){return d;}public static int getStringAsInt(String k,int d){return d;}
public static String getString(String k,String d){return d;}public static java.util.Set<String>getStringSet(String k){return java.util.Set.of();}}''')
  write(w,'com.sevtinge.hyperceiler.libhook.base.BaseLoad','''package com.sevtinge.hyperceiler.libhook.base;
public abstract class BaseLoad {public abstract void onPackageLoaded();protected void initHook(BaseHook h){h.init();}protected void initHook(BaseHook h,boolean enabled){if(enabled)h.init();}}''')
  write(w,'com.sevtinge.hyperceiler.common.BuildConfig','package com.sevtinge.hyperceiler.common; public class BuildConfig {public static final boolean STATUS_BAR_FOLLOW_AVAILABLE=false;}')
  write(w,'com.sevtinge.hyperceiler.libhook.utils.api.DeviceHelper','package com.sevtinge.hyperceiler.libhook.utils.api; public class DeviceHelper {public static class Miui {public static boolean isPad(){return false;}}public static class System {public static float version=4f;public static boolean isHyperOSVersion(float v){return version==v;}public static boolean isMoreHyperOSVersion(float v){if(v!=4f)throw new AssertionError("unexpected gate threshold");return version>=v;}}}')
  peers=re.findall(r'^import (com\.[\w.]+);',route,re.M)
  peers+=re.findall(r'\bnew (com\.sevtinge\.hyperceiler\.libhook\.rules\.[\w.]+)\(',route)
  for name in peers:
   if (w/(name.replace('.','/')+'.java')).exists():continue
   package,short=name.rsplit('.',1)
   write(w,name,f'package {package};public class {short} extends com.sevtinge.hyperceiler.libhook.base.BaseHook {{public static final {short} INSTANCE=new {short}();public void init(){{}}public static void createHook(){{}}}}')
  cmd=[str(JAVA/'javac'),'--release','21','-proc:none','-encoding','UTF-8','-cp',cp,'-d',str(w/'classes'),*map(str,w.rglob('*.java'))]
  z=subprocess.run(cmd,text=True,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,timeout=60);(out/'build.txt').write_text(z.stdout)
  if z.returncode:print(z.stdout);raise RuntimeError('fixture compile failed')
  z=subprocess.run([str(JAVA/'java'),'-ea','-cp',str(w/'classes')+os.pathsep+cp,'TestMain'],text=True,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,timeout=60);(out/'tests.txt').write_text(z.stdout);print(z.stdout,end='');m=re.search(r'RESULT passes=(\d+) failures=(\d+)',z.stdout)
  if not m:raise RuntimeError('fixture did not complete')
  print(m[0])
  if not (z.returncode==0 and int(m[2])==0): raise SystemExit('host fixture failed')
if __name__=='__main__':
 p=argparse.ArgumentParser();p.add_argument('--output',type=Path,required=True);a=p.parse_args();run(a.output)
