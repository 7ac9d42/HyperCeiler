#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-or-later
"""Run host resolver, state and repair checks without touching a device."""
from pathlib import Path
import argparse,subprocess,tempfile
R=Path(__file__).resolve().parents[2];H=Path(__file__).parent
p=argparse.ArgumentParser();p.add_argument('images',nargs='*');a=p.parse_args()
def run(args):subprocess.run(list(map(str,args)),check=True)
with tempfile.TemporaryDirectory(prefix='hc-recent-dart-')as tmp:
 out=Path(tmp);binary=out/'scene'
 flags=['c++','-std=c++20','-O1','-g','-fsanitize=address,undefined','-I'+str(R/'app/src/main/cpp')]
 run([*flags,H/'dart_scene_test.cpp','-o',binary]);run([binary,*a.images])
 repair=out/'scene-repair'
 run([*flags,'-pthread',H/'scene_repair_test.cpp','-o',repair]);run([repair])
