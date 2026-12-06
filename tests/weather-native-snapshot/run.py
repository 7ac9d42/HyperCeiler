#!/usr/bin/env python3
"""Decode a current Java HWS1 reply and exercise the native snapshot cache."""
import argparse
import os
from pathlib import Path
import subprocess
import sys
import tempfile

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--wire', type=Path, help='current bridge reply from a separate Java host')
args = parser.parse_args()
here = Path(__file__).resolve().parent
with tempfile.TemporaryDirectory(prefix='hc-hws1-') as tmp:
    wire = args.wire
    if wire is None:
        wire = Path(tmp) / 'reply.bin'
        subprocess.run([sys.executable, '-B', here.parent / 'weather-native-bridge/run.py',
                        '--wire', wire], check=True, timeout=160)
    binary = Path(tmp) / 'snapshot-test'
    subprocess.run([os.environ.get('CXX', 'g++'), '-std=c++20', '-O2', '-pthread',
                    '-Wall', '-Wextra', '-Werror', '-fsanitize=undefined', '-fno-sanitize-recover=all',
                    '-I', here.parents[1] / 'app/src/main/cpp', here / 'snapshot_test.cpp',
                    '-o', binary], check=True, timeout=90)
    subprocess.run([binary, wire], check=True, timeout=45)
