#!/usr/bin/env python3
from pathlib import Path
import argparse,subprocess,tempfile

import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import hyperceiler_test_paths as test_paths

classes={'hcs1':'CombinedSnapshotTest','recents':'RecentsAuthorizationTest','ordinary':'OrdinaryLayoutReuseTest'}
p=argparse.ArgumentParser();p.add_argument('--output',type=Path,help='Write HCS1 wire samples to <output>/corpus')
p.add_argument('--suite',choices=classes,default='hcs1',help='hcs1 checks the wire contract (default); ordinary checks HCL4 caller and snapshot isolation')
a=p.parse_args()

def stub_proc_reader(source):
    # Keep the real UID/package validation, replace only Android's /proc command-name source.
    first = source.index('        final byte[] command = new byte[64];')
    last = source.index('\n    }',first)
    return source[:first] + '        return pid == OrdinaryLayoutReuseTest.LAUNCHER_PID;' + source[last:]
b=Path(__file__).resolve().parent;r=b.parents[1]
production=[r/'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook'/f for f in ['rules/home/dock/HomeLayoutNativeEndpointOS4.java','provider/HomeLayoutPrefsSnapshot.java','provider/HomeGesturePrefsSnapshot.java','base/FrameworkHookGate.java']]
production += [r/'library/common/src/main/java/com/sevtinge/hyperceiler/common/log/ModuleLog.java']
stubs=[p for p in (r/'tests/home-layout-native/stubs').rglob('*.java') if p.name not in ('ContentResolver.java','ModuleLog.java')]+[r/'tests/home-dock-window/stubs/android/os'/f for f in ['Binder.java','IBinder.java','Parcel.java']]+list((r/'tests/hyos-control/java').rglob('*.java'))
with tempfile.TemporaryDirectory(prefix='hc-startup-snapshot-') as t:
 name=classes[a.suite]
 sources=stubs+production+[b/(name+'.java')]
 vm_args=['-Dhcs.corpus='+str(a.output/'corpus')] if a.suite=='hcs1' and a.output else []
 if a.suite=='ordinary':
  instrumented=Path(t)/'HomeLayoutNativeEndpointOS4.java'
  instrumented.write_text(stub_proc_reader(production[0].read_text(encoding='utf-8')),encoding='utf-8')
  overrides=list((b/'ordinary-stubs').glob('*.java'))
  sources=[f for f in sources if f!=production[0] and f.name not in {x.name for x in overrides}]
  sources += overrides+[instrumented,b/'CombinedSnapshotTest.java']
 cmd=[str(test_paths.java_tool('javac')),'--release','21','-encoding','UTF-8','-d',t,*map(str,sources)]
 subprocess.run(cmd,check=True,timeout=60)
 subprocess.run([str(test_paths.java_tool('java')),'-ea',*vm_args,'-cp',t,
                 'com.sevtinge.hyperceiler.libhook.rules.home.dock.'+name],check=True,timeout=60)
