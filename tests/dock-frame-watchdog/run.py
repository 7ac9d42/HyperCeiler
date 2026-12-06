# SPDX-License-Identifier: AGPL-3.0-or-later
"""Check lost frame recovery and reject stale callbacks on a virtual Handler."""
from pathlib import Path
import re
import subprocess
import sys
import tempfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
sys.path[:0] = [str(HERE.parent / 'scope-order'), str(HERE.parent)]
from run import kotlin_jars, classpath, jdk  # reuse the local Kotlin compiler launcher

path = 'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/home/dock/HomeDockWindow.kt'
source = (ROOT / path).read_text(encoding='utf-8')
prefix = source[:source.index('    private fun scheduleAnimationFrame(')]
fields = re.findall(r'^    private (?:data class ScheduledFrame[^\n]*(?:\n {8}[^\n]+)?|inner class FrameWatchdog[^\n]+\n[^}]+}|(?:val|var) (?:frameScheduleLock|frameEpoch|frameWatchdog|scheduledFrame\w*|urgentFrameRecoveryScheduled)\b[^\n]*)', prefix, re.M)
methods = source[source.index('    private fun scheduleAnimationFrame('):source.index('    private fun scheduleDirectMotionRecovery(')]
constants = re.findall(r'^        const val (?:STALE_FRAME_NS|FRAME_INTERVAL_MS|FRAME_RECOVERY_MS).*$', source, re.M)
compiler, deps = kotlin_jars()
with tempfile.TemporaryDirectory(prefix='hc-dock-watchdog-') as temp:
    output = Path(temp)
    fixture = output / 'DockWatchdog.kt'
    template = (HERE / 'DockWatchdog.fixture').read_text(encoding='utf-8')
    fixture.write_text(template.replace('// FIELDS', '\n'.join(fields)).replace('// METHODS', methods)
                       .replace('// CONSTANTS', '\n'.join(constants)), encoding='utf-8')
    subprocess.run([str(jdk('java')), '-cp', classpath(compiler), 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler',
                    '-no-stdlib', '-no-reflect', '-jvm-target', '17', '-classpath', classpath(deps), '-d', str(output),
                    str(fixture)], check=True, timeout=50)
    subprocess.run([str(jdk('java')), '-cp', classpath([output, *deps]), 'DockWatchdogKt'], check=True, timeout=20)
