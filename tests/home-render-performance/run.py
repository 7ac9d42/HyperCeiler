#!/usr/bin/env python3
"""Host regressions for render-thread bootstrap and process identity overhead."""
from pathlib import Path
import subprocess,sys,tempfile
ROOT=Path(__file__).resolve().parents[2];HERE=Path(__file__).resolve().parent
with tempfile.TemporaryDirectory(prefix='hc-render-perf-')as work:
 binary=Path(work)/'identity'
 subprocess.run(['c++','-std=c++20','-O2','-Wall','-Wextra','-Werror','-I'+str(ROOT/'app/src/main/cpp'),str(HERE/'process_test.cpp'),'-o',str(binary)],check=True)
 subprocess.run([str(binary)],check=True)
# This compiles the actual shipping bootstrap body against a counted slot host,
# including optional-missing, backend-failure, busy-config and late-image cases.
subprocess.run([sys.executable,str(ROOT/'tests/layout-refresh-os4/run.py')],check=True)
subprocess.run([sys.executable,str(HERE/'property_path.py')],check=True)

# Check loader lock contention and generation retirement independently of ROM data.
for regression in ("loader_lookup.py", "hot_reload.py"):
 subprocess.run([sys.executable,str(HERE/regression)],check=True)
