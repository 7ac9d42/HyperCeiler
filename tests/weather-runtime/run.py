#!/usr/bin/env python3
"""Run independent controller, material and page lifetime checks on x86-64 Linux."""
import os
from pathlib import Path
import subprocess
import tempfile

here = Path(__file__).resolve().parent
tests = here.parent
cpp = tests.parent / 'app/src/main/cpp'
fixtures = [here / 'runtime_test.cpp', tests / 'weather-material-runtime/runtime_test.cpp',
            tests / 'weather-card-lifetime/lifetime_test.cpp']
with tempfile.TemporaryDirectory(prefix='hc-weather-') as tmp:
    for source in fixtures:
        binary = Path(tmp) / source.parent.name
        flags = ['-Wno-misleading-indentation'] if source.name == 'lifetime_test.cpp' else []
        subprocess.run([os.environ.get('CXX', 'g++'), '-std=c++20', '-O1', '-pthread',
                        '-Wall', '-Wextra', '-Werror', *flags, '-fno-omit-frame-pointer',
                        '-fsanitize=undefined', '-fno-sanitize-recover=all',
                        '-I', cpp, '-I', cpp / 'targets/weather', '-I', tests / 'hyos-control/stubs',
                        source, '-o', binary], check=True, timeout=90)
        subprocess.run([binary], check=True, timeout=60)
