#!/usr/bin/env python3
"""Exercise the shipping property callback at the thread/startup boundary."""
from pathlib import Path
import subprocess, tempfile

ROOT = Path(__file__).resolve().parents[2]
source = (ROOT / 'app/src/main/cpp/targets/home/hyperceiler_home.cpp').read_text()
begin = source.index('int hooked_system_property_get(const char *name, char *value) {')
end = source.index('\n}', begin) + 2
callback = source[begin:end].replace('getpid()', 'fixture_pid()').replace('gettid()', 'fixture_tid()')

boundaries = r'''
#include <atomic>
#include <cassert>
#include <cstdio>
#include <cstring>
#include <string_view>
int tid=2; int fixture_pid(){return 1;} int fixture_tid(){return tid;}
bool blocked=false, launcher=true, recurse=false;
bool native_installation_blocked(){return blocked;}
unsigned motions=0, identity=0, preparations=0, starts=0, engine_prepares=0, engine_starts=0;
int hooked_system_property_get(const char*,char*);
void start_motion_after_specialization(){++motions;if(recurse){char value[16];assert(hooked_system_property_get("ro.config.device_level_for_animation",value)==1 && !strcmp(value,"2"));}}
bool is_launcher_process(){++identity;return launcher;}
void home_layout_prepare_for_launcher_child(){++preparations;}
void start_home_layout_hooks(const char*,void*,void*){++starts;}
namespace home_layout_engine {
void HomeLayoutEnginePrepareForLauncherChild(){++engine_prepares;}
void StartHomeLayoutEngine(){++engine_starts;}
}
int hook; void *g_hook_function=&hook, *g_unhook_function=nullptr;
std::atomic_bool g_high_device_level{true},g_disable_prestart{true},g_soft_glass{true};
bool is_prestart_property(std::string_view n){return n=="persist.sys.usap_pool_enabled";}
int copy_property_value(char* dst,std::string_view s){s.copy(dst,s.size());dst[s.size()]=0;return int(s.size());}
int original(const char*,char* dst){strcpy(dst,"OEM");return 3;}
auto g_original_system_property_get=original;
'''
cases = r'''
int main(){
    char value[16];
    auto check=[&](const char* key,const char* expected){assert(hooked_system_property_get(key,value)==int(strlen(expected))&&!strcmp(value,expected));};
    for(int i=0;i<3;++i)check("ordinary","OEM");
    check("ro.config.device_level_for_animation","2");check("persist.sys.usap_pool_enabled","false");check("persist.sys.background_blur_supported","true");
    assert(!motions&&!identity&&!preparations&&!starts&&!engine_prepares&&!engine_starts);
    tid=1;recurse=true;check("ordinary","OEM");
    assert(motions==1&&identity==1&&preparations==1&&starts==1&&engine_prepares==1&&engine_starts==1);
    launcher=false;check("ordinary","OEM");assert(motions==2&&identity==2&&starts==1&&engine_starts==1);
    blocked=true;check("ro.config.device_level_for_animation","OEM");assert(motions==2&&identity==2);
    puts("Property dispatch PASS: no startup on raster, main-thread signal, recursion guard, original/override and safe-mode passthrough");
}
'''
with tempfile.TemporaryDirectory(prefix='hc-property-dispatch-') as temp:
    src=Path(temp)/'test.cpp'; exe=Path(temp)/'test'
    src.write_text(boundaries+callback+cases)
    subprocess.run(['c++','-std=c++20','-O2','-Wall','-Wextra','-Werror',src,'-o',exe],check=True)
    subprocess.run([exe],check=True)
