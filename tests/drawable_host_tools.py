"""Compile and run the two Drawable geometry fixtures in isolated host directories."""
import os
from pathlib import Path
import shutil
import subprocess
import tempfile

import hyperceiler_test_paths as paths

LIBHOOK = paths.SOURCE_ROOT / 'library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook'


def java_tool(name):
    tool = paths.java_tool(name)
    return str(tool) if tool.is_file() else shutil.which(name)


def run_geometry(host, sources, prefix, *, mixed_java=False):
    stdlib = Path(os.environ.get('KOTLIN_STDLIB', paths.KOTLIN_HOME / 'lib/kotlin-stdlib.jar'))
    java = java_tool('java')
    javac = java_tool('javac') if mixed_java else None
    if not stdlib.is_file() or not java or (mixed_java and not javac):
        raise SystemExit('Provide a JDK and Kotlin stdlib (KOTLIN_HOME or KOTLIN_STDLIB).')
    compiler_cp = os.environ.get('KOTLIN_COMPILER_CLASSPATH')
    compiler = [java, '-cp', compiler_cp, 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler'] if compiler_cp else [os.environ.get('KOTLINC', 'kotlinc')]
    java_sources = sorted(host.glob('*.java')) if mixed_java else []
    with tempfile.TemporaryDirectory(prefix=prefix) as temp:
        cp = os.pathsep.join((temp, str(stdlib)))
        subprocess.run([*compiler, '-no-stdlib', '-no-reflect', '-classpath', str(stdlib), '-d', temp,
                        *sources, *sorted(host.glob('*.kt')), *java_sources], check=True, timeout=90)
        if mixed_java:
            subprocess.run([javac, '-proc:none', '-cp', cp, '-d', temp, *java_sources], check=True, timeout=30)
        return subprocess.run([java, '-cp', cp, 'GeometryTestKt'], timeout=30).returncode
