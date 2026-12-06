#!/usr/bin/env python3
"""Check cache compatibility and the provider/endpoint protocol without a ROM."""
import argparse,re,subprocess,tempfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2];HERE=Path(__file__).resolve().parent
parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument('--suite',choices=('cache','endpoint','all'),default='all');args=parser.parse_args()
def cache(work):
 out=Path(work);config=(ROOT/'app/src/main/cpp/targets/home/home_layout_config.cpp').read_text()
 version=re.search(r'constexpr uint32_t kCacheVersion = (\d+);',config)[1]
 functions=config[config.index('void serialize_config('):config.index('bool write_config_cache(')]
 (out/'cache.cpp').write_text('#include "targets/home/home_layout_config.h"\n#include <iostream>\n#include <cassert>\n#include <cstring>\nusing namespace home_layout;\nconstexpr char kCacheMagic[]={\'H\',\'C\',\'L\',\'C\'};constexpr uint32_t kCacheVersion='+version+';\n'+functions+(HERE/'cache_test.inc').read_text())
 subprocess.run(['c++','-std=c++20','-Wall','-Wextra','-Werror','-I'+str(ROOT/'app/src/main/cpp'),str(out/'cache.cpp'),'-o',str(out/'cache')],check=True)
 subprocess.run([str(out/'cache')],check=True)

def endpoint(work):
 lib=ROOT/'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook'
 sources=list((ROOT/'tests/home-layout-native/stubs').rglob('*.java'))+list((ROOT/'tests/home-dock-window/stubs').rglob('*.java'))
 sources = [p for p in sources if p.name != 'ModuleLog.java']
 sources += [lib/'provider/HomeLayoutPrefsSnapshot.java',lib/'provider/HomeGesturePrefsSnapshot.java',lib/'base/FrameworkHookGate.java',lib/'rules/home/dock/HomeLayoutNativeEndpointOS4.java',ROOT/'library/common/src/main/java/com/sevtinge/hyperceiler/common/log/ModuleLog.java',HERE/'EndpointTest.java']
 subprocess.run(['javac','-encoding','UTF-8','-d',work]+list(map(str,sources)),check=True)
 subprocess.run(['java','-ea','-cp',work,'com.sevtinge.hyperceiler.libhook.rules.home.dock.EndpointTest'],check=True)

with tempfile.TemporaryDirectory(prefix='hc-recents-') as work:
 if args.suite in ('cache','all'): cache(work)
 if args.suite in ('endpoint','all'): endpoint(work)
