#!/usr/bin/env python3
"""Compile current production classes against local Android transport adapters."""
import argparse
from pathlib import Path
import subprocess
import sys
import tempfile

here = Path(__file__).resolve().parent
sys.path.insert(0, str(here.parent))
from hyperceiler_test_paths import java_tool

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--wire', type=Path, help='emit one production HWS1 reply at a new path for the C++ reader')
args = parser.parse_args()
src = here.parents[1] / 'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook'
files = [src / name for name in (
    'provider/WeatherPrefsSnapshot.java', 'provider/SharedPrefsProvider.java',
    'provider/HomeRecentsHapticPrefs.java', 'provider/HomeLayoutPrefsSnapshot.java',
    'provider/HomeGesturePrefsSnapshot.java', 'base/FrameworkHookGate.java',
    'rules/weather/WeatherNativeEndpointOS4.java', 'rules/weather/WeatherNativeBridgeOS4.java')]
with tempfile.TemporaryDirectory(prefix='hc-weather-java-') as classes:
    javac = java_tool('javac')
    java = java_tool('java')
    subprocess.run([javac if javac.is_file() else 'javac', '--release', '21', '-encoding', 'UTF-8',
                    '-d', classes, *here.joinpath('stubs').rglob('*.java'), *files,
                    here / 'WeatherBridgeTest.java'], check=True, timeout=60)
    subprocess.run([java if java.is_file() else 'java', '-ea', '-cp', classes,
                    'com.sevtinge.hyperceiler.libhook.rules.weather.WeatherBridgeTest',
                    *([args.wire] if args.wire else [])], check=True, timeout=90)
