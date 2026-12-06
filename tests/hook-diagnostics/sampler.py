#!/usr/bin/env python3
"""Compile the actual monitor body with counted timing/locking/I/O boundaries."""
from pathlib import Path
import os, shutil, subprocess, tempfile

R = Path(__file__).resolve().parents[2]
entry = 'app/src/main/cpp/targets/home/tweaks/entry.cpp'
s = (R / entry).read_text(encoding='utf-8')
a = s.index('bool TryDiscoverImage()')
b = s.index('\n}\n\n}', s.index('void OnNativeLibraryLoaded(', a)) + 2
body = s[a:b].replace('for (;;) {', 'while (now < limit) {').replace('std::mutex', 'FixtureMutex')
prefix=r'''
#include <cassert>
#include <mutex>
#include <chrono>
#include <vector>
#include <cstdio>
#include <cstring>
#include <string_view>
#include <atomic>
#include <algorithm>
struct FixtureMutex {
    bool locked = false; unsigned acquisitions = 0;
    void lock() { assert(!locked); locked = true; ++acquisitions; }
    void unlock() { assert(locked); locked = false; }
    bool try_lock() { if (locked) return false; lock(); return true; }
};
FixtureMutex g_workMutex, g_wakeMutex;
uint64_t now = 0, limit = 60'000, pushAt = 0, firstSettleAfterPush = 0;
uint64_t mapAt = 0, firstDiscovery = 0;
unsigned timeouts = 0, repairs = 0, mapOpens = 0, phdrScans = 0, mapDumps = 0;
bool g_wakeFlag = false, debugBlob = false, emitLibrary = false, loseWake = false;
std::atomic<bool> g_imageKnown{true};
[[maybe_unused]] std::atomic<unsigned> g_loadedCount{0}, g_targetLoadGeneration{0};
struct Image { unsigned base=0, segmentCount=0; char path[32]{}; };
struct State {
    bool imageFound = true, configLoaded = true, repatchNeeded = false;
    bool restoreBlocked = false, writeRetryPending = false;
    std::vector<int> applied;
    Image image{}; char imageHow[32]{};
} g_state;
std::vector<uint64_t> observations;
uint64_t NowMs() { return now; }
bool FindImageByName(const char*, Image*) { ++phdrScans; return false; }
bool FindImageFromMappedApks(const char*, Image*) {
    ++mapOpens;
    if (!mapAt || now < mapAt) return false;
    firstDiscovery = now;
    return true;
}
void DumpLoadedLibraries(int) {} void DumpApkMaps(int) { ++mapDumps; }
void DumpImage(const Image&) {}
constexpr const char* kTargetLibName = "fixture";
#define LOGW(...) ((void)0)
#define LOGI(...) ((void)0)
void OnNativeLibraryLoaded(const char*, void*);
[[maybe_unused]] bool config_blob_channel_enabled() { return debugBlob; }
void RefreshConfigLocked(State*, bool, bool) {}
void SettleLocked(State*, bool) { if (pushAt && now >= pushAt && !firstSettleAfterPush) firstSettleAfterPush = now; }
void Watchdog(State*) { ++repairs; }
struct CV {
    template<class Lock, class Pred> bool wait_for(Lock&, std::chrono::milliseconds delay, Pred ready) {
        if (ready()) return true;
        if (pushAt > now && pushAt < now + delay.count()) {
            now = pushAt;
            g_state.repatchNeeded = true;
            g_wakeFlag = true;
            return ready();
        }
        const auto end = now + delay.count();
        if (emitLibrary && mapAt > now && mapAt < end) {
            now = mapAt;
            auto& m = g_wakeMutex;
            m.unlock(); // condition_variable releases its mutex during wait
            if (loseWake) m.lock(); // simulate a transient competing holder
            OnNativeLibraryLoaded(kTargetLibName, nullptr);
            if (loseWake) m.unlock();
            m.lock();
            if (ready()) return true;
        }
        now = end;
        ++timeouts;
        return false;
    }
    void notify_all() {}
} g_wakeCv;
void hc_home_diagnostic_sample() {
    assert(!g_workMutex.locked && !g_wakeMutex.locked);
    observations.push_back(now);
}
'''
main=r'''
void reset() {
    now = 0; limit = 60000; pushAt = 0; firstSettleAfterPush = 0;
    mapAt = firstDiscovery = 0; mapOpens = phdrScans = mapDumps = 0;
    timeouts = repairs = 0; g_workMutex.acquisitions = 0;
    debugBlob = g_wakeFlag = emitLibrary = loseWake = false;
    g_state = State{}; g_imageKnown = true; g_loadedCount = g_targetLoadGeneration = 0; observations.clear();
}
void missing() { reset(); g_state.imageFound = false; g_imageKnown = false; }
int main() {
    MonitorLoop();
    printf("Neutral 60s: waits=%u workLocks=%u repairs=%u diagnostics=%zu\n", timeouts,
           g_workMutex.acquisitions, repairs, observations.size());
    assert(timeouts == 12u && g_workMutex.acquisitions == timeouts && repairs == 0);
    assert(observations.size() == 12u);
    for (size_t i=0; i<observations.size(); ++i) assert(observations[i] == i * 5000);
    reset(); pushAt = 2345; MonitorLoop();
    assert(firstSettleAfterPush == pushAt && g_state.repatchNeeded);
    missing(); MonitorLoop();
    printf("Missing image 60s: maps=%u phdr=%u diagnosticMaps=%u workLocks=%u\n",mapOpens, phdrScans, mapDumps, g_workMutex.acquisitions);
    assert(timeouts == 40 && mapOpens == 20u && phdrScans == mapOpens);
    missing(); mapAt=8200; emitLibrary=true; MonitorLoop(); assert(firstDiscovery==8200);
    missing(); mapAt=8200; emitLibrary=loseWake=true; MonitorLoop(); assert(firstDiscovery==9000);
    missing(); mapAt=6200; MonitorLoop();
    assert(firstDiscovery >= mapAt && firstDiscovery <= mapAt + 3000);
    missing(); mapAt=8200; pushAt=8800; MonitorLoop();
    assert(firstSettleAfterPush==8800 && firstDiscovery==9000);
    missing(); now=70000; mapAt=1; limit=70001; MonitorLoop(); assert(firstDiscovery==70000 && mapOpens==1);
    reset(); g_state.configLoaded = false; MonitorLoop(); assert(timeouts == 40);
    reset(); g_state.restoreBlocked = true; MonitorLoop(); assert(timeouts == 40);
    reset(); g_state.writeRetryPending = true; MonitorLoop(); assert(timeouts == 40);
    reset(); debugBlob = true; MonitorLoop(); assert(timeouts == 40);
    reset(); g_state.applied = {1}; MonitorLoop(); assert(timeouts == 40 && repairs == 40);
    reset(); g_state.repatchNeeded = true; limit = 10000; MonitorLoop();
    assert(timeouts == 200 && observations.size() == 2 && observations[1] == 5000);
    reset(); now = 100000; limit = 100001; MonitorLoop();
    assert(observations.size() == 1 && observations[0] == 100000);
    puts("PASS: neutral deadlines, push wake, active/restore/watchdog/legacy fallbacks, fresh worker");
}
'''
with tempfile.TemporaryDirectory(prefix='hc-diag-sampler-') as temp:
    p = Path(temp)
    src = p / 'test.cpp'
    exe = p / ('test.exe' if os.name == 'nt' else 'test')
    src.write_text(prefix + body + main, encoding='utf-8')
    cxx = os.environ.get('CXX') or shutil.which('c++') or shutil.which('cl') or 'c++'
    flags = (['/nologo', '/std:c++20', '/EHsc', '/O2', '/utf-8', f'/Fe:{exe}', str(src)]
             if Path(cxx).stem.lower() == 'cl'
             else ['-std=c++20', '-O2', '-Wall', '-Wextra', '-Werror', str(src), '-o', str(exe)])
    subprocess.run([cxx, *flags], cwd=p, check=True, timeout=45)
    subprocess.run([str(exe)], check=True, timeout=10)
