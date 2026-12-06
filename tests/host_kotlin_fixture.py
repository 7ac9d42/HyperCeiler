# SPDX-License-Identifier: AGPL-3.0-or-later
"""Resolve the Kotlin compiler and JVM tools without downloading dependencies."""
import os
from pathlib import Path
import shutil
import subprocess

from hyperceiler_test_paths import KOTLIN_HOME, java_tool

CACHE = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / "caches/modules-2/files-2.1"


def cached(group, artifact, version, extension="jar"):
    hits = list((CACHE / group / artifact / version).glob(f"*/{artifact}-{version}.{extension}"))
    if len(hits) != 1:
        raise SystemExit(f"Need the offline artifact {group}:{artifact}:{version} ({extension}) in {CACHE}")
    return hits[0]


def run(tool, *args):
    configured = java_tool(tool)
    command = configured if configured.is_file() else shutil.which(tool) or configured
    subprocess.run([str(command), *map(str, args)], check=True, timeout=60)


def cp(*items):
    return os.pathsep.join(map(str, items))


def compiler_paths():
    lib = KOTLIN_HOME / "lib"
    if (lib / "kotlin-compiler.jar").is_file():
        return list(lib.glob("*.jar")), lib / "kotlin-stdlib.jar"
    group, version = "org.jetbrains.kotlin", "2.5.0"
    stdlib = cached(group, "kotlin-stdlib", version)
    return [stdlib, *(cached(group, artifact, version) for artifact in (
        "kotlin-compiler-embeddable", "kotlin-daemon-embeddable",
    )), cached(group, "kotlin-reflect", "2.4.21"),
        cached("org.jetbrains.kotlinx", "kotlinx-coroutines-core-jvm", "1.8.0"),
        cached("org.jetbrains", "annotations", "13.0")], stdlib
