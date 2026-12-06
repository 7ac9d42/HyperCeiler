#!/usr/bin/env python3
"""Execute the production AAPCS/Rust entry wrapper with a clobbering helper."""
import tempfile
import os
from pathlib import Path
import subprocess

import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import hyperceiler_test_paths as test_paths

if sys.argv[1:]:
    sys.exit('Usage: python tests/hyos-entry/run_arm64.py')
here = Path(__file__).resolve().parent
production = here.parents[1] / 'app/src/main/cpp/targets/hyos/hyos_app_entry_arm64.S'
runtime = test_paths.BUILD_CACHE / 'arm64-emulation/root'
env = dict(os.environ, LD_LIBRARY_PATH=str(runtime / 'usr/lib/x86_64-linux-gnu'))
compiler = runtime / 'usr/bin/aarch64-linux-gnu-g++-13'
emulator = runtime / 'usr/bin/qemu-aarch64-static'
for tool in (compiler, emulator):
    if not tool.is_file():
        raise SystemExit(f'Missing local tool: {tool}')
with tempfile.TemporaryDirectory(prefix='hc-hyos-entry-') as tmp:
    binary = Path(tmp) / 'wrapper'
    subprocess.run([compiler, '--sysroot=' + str(runtime), '-std=c++20', '-O2', '-Wall', '-Wextra', '-Werror',
                    '-static', here / 'arm64_test.cpp', here / 'arm64_probe.S', production, '-o', binary],
                   env=env, check=True, timeout=90)
    subprocess.run([emulator, binary], env=env, check=True, timeout=20)
