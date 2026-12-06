# SPDX-License-Identifier: AGPL-3.0-or-later
"""Check retirement of real worker pools without Android."""
from pathlib import Path
import sys

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
from host_java_fixture import run_fixture

ROOT = HERE.parents[1]
run_fixture([ROOT / 'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/utils/api/ThreadPoolManager.java',
             HERE / 'ThreadPoolRetirementTest.java'], {}, 'ThreadPoolRetirementTest')
