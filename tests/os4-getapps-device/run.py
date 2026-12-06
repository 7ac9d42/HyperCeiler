#!/usr/bin/env python3
"""Actual production config/UI/route/rule through the real API102/EzHook callback chain."""
from pathlib import Path
import argparse,os,re,subprocess,tempfile,xml.etree.ElementTree as ET

import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import hyperceiler_test_paths as test_paths

BASE=Path(__file__).resolve().parent;SOURCE=BASE.parents[1];CACHE=test_paths.BUILD_CACHE;JAVA=test_paths.JAVA_HOME / 'bin'
FILES=[SOURCE/'library/common/src/main/java/com/sevtinge/hyperceiler/common/utils/GetAppsDeviceConfig.java',SOURCE/'library/core/src/main/java/com/sevtinge/hyperceiler/hooker/GetAppsFragment.java',SOURCE/'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/app/GetApps.java',SOURCE/'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/getapps/DeviceModify.java']
XML=SOURCE/'library/core/src/main/res/xml/getapps.xml'
DEPS=[CACHE/'changed-hooks-compile'/x for x in ['hook-xposed-102-1.3.0.jar','api-102.0.0.jar']]+[test_paths.KOTLIN_HOME / 'lib/kotlin-stdlib.jar',test_paths.ANDROID_HOME / 'platforms/android-37.0/android.jar']

def run(out):
 out.mkdir(parents=True,exist_ok=False)
 with tempfile.TemporaryDirectory(prefix='hc-getapps-')as folder:
  work=Path(folder);cp=os.pathsep.join(map(str,DEPS));cmd=[str(JAVA/'javac'),'--release','21','-proc:none','-cp',cp,'-d',str(work/'classes'),*map(str,FILES),*map(str,sorted((BASE/'fixtures').rglob('*.java')))]
  p=subprocess.run(cmd,capture_output=True,text=True);(out/'compile.txt').write_text(p.stdout+p.stderr);assert p.returncode==0,p.stdout+p.stderr
  p=subprocess.run([str(JAVA/'java'),'-ea','-cp',str(work/'classes')+os.pathsep+cp,'TestMain'],capture_output=True,text=True,timeout=60);(out/'tests.txt').write_text(p.stdout+p.stderr);m=re.search(r'RESULT passes=(\d+) failures=(\d+)',p.stdout);assert m,p.stdout+p.stderr
  print(m[0])
  if not (p.returncode==0 and int(m[2])==0): raise SystemExit('host fixture failed')
if __name__=='__main__':
 p=argparse.ArgumentParser();p.add_argument('--output',required=True,type=Path);a=p.parse_args()
 nodes={n.attrib.get('{http://schemas.android.com/apk/res/android}key'):n for n in ET.parse(XML).getroot().iter()}
 for k in ['device','model','manufacturer']:assert nodes['prefs_key_market_device_modify_'+k].attrib['{http://schemas.android.com/apk/res/android}dependency']=='prefs_key_market_device_modify_new1'
 assert ET.parse(XML).getroot().attrib['{http://schemas.android.com/apk/res-auto}quick_restart']=='com.xiaomi.market'
 run(a.output)
