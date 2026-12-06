#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-or-later
import os,re,shutil,subprocess,tempfile
from pathlib import Path
root=Path(__file__).resolve().parents[2];here=Path(__file__).parent
cpp=root/'app/src/main/cpp';lib=root/'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook'
jdk=Path(os.environ.get('JAVA_HOME','/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home'))/'bin'
def run(command):subprocess.run([str(c) for c in command],check=True)
with tempfile.TemporaryDirectory(prefix='hc-dock-horizontal-') as folder:
    out=Path(folder)
    source=(cpp/'targets/home/home_layout_hooks.cpp').read_text();start=source.index('extern "C" void hc_layout_workspace_layout(');end=source.index('\nextern "C"',start+1)
    (out/'actual_callback.h').write_text(source[start:end])
    source=(cpp/'targets/home/home_layout_config.cpp').read_text();start=source.index('void serialize_config(');end=source.index('bool write_config_cache(',start)
    version=re.search(r'constexpr uint32_t kCacheVersion = (\d+);',source)[1]
    (out/'actual_cache.h').write_text('namespace home_layout {\nconstexpr char kCacheMagic[]={\'H\',\'C\',\'L\',\'C\'};constexpr uint32_t kCacheVersion='+version+';\n'+source[start:end]+'\n}\n')
    run([os.environ.get('CXX',shutil.which('c++')),'-std=c++20','-O1','-g','-fsanitize=address,undefined','-I'+str(cpp),'-I'+str(root/'tests/home-layout-native'),'-I'+str(out),here/'native_test.cpp','-o',out/'native'])
    run([out/'native'])
    stubs=[p for p in (root/'tests/home-layout-native/stubs').rglob('*.java') if p.name not in ('ContentResolver.java','ModuleLog.java')]
    stubs += list((root/'tests/hyos-control/java').rglob('*.java'))
    stubs += [root/'tests/home-dock-window/stubs/android/os'/f for f in ['Binder.java','IBinder.java','Parcel.java']]
    prod=[lib/f for f in ['base/FrameworkHookGate.java','provider/HomeLayoutPrefsSnapshot.java','provider/HomeGesturePrefsSnapshot.java','rules/home/dock/HomeLayoutNativeEndpointOS4.java']]
    prod += [root/'library/common/src/main/java/com/sevtinge/hyperceiler/common/log/ModuleLog.java']
    run([jdk/'javac','--release','21','-encoding','UTF-8','-d',out,*stubs,*prod,here/'EndpointTest.java'])
    run([jdk/'java','-ea','-cp',out,'com.sevtinge.hyperceiler.libhook.rules.home.dock.EndpointTest'])
