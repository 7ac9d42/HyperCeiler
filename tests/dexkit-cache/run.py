#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-or-later
"""Run the DexKit cache manager and JSON cache against local DexKit JVM types."""
from pathlib import Path
import sys
import tempfile
import zipfile

sys.dont_write_bytecode = True
HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
from host_kotlin_fixture import cached, compiler_paths, cp, run
from hyperceiler_test_paths import SOURCE_ROOT

SOURCE = SOURCE_ROOT / "library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/utils/hookapi/dexkit"


if __name__ == "__main__":
    compiler, stdlib = compiler_paths()
    with tempfile.TemporaryDirectory(prefix="hc-dexkit-cache-") as path:
        root = Path(path)
        dexkit = root / "dexkit.jar"
        with zipfile.ZipFile(cached("org.luckypray", "dexkit", "2.3.0", "aar")) as aar:
            dexkit.write_bytes(aar.read("classes.jar"))

        stubs = root / "stubs"
        classes = root / "classes"
        java_api = [SOURCE / "IDexKit.java", SOURCE / "IDexKitList.java"]
        kotlin = ("-cp", cp(*compiler), "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler",
                  "-no-stdlib", "-no-reflect", "-jvm-target", "17")
        run("java", *kotlin, "-classpath", cp(stdlib, dexkit), "-d", stubs,
            *sorted((HERE / "fixtures").glob("*.kt")))
        dependencies = cp(stubs, dexkit, stdlib)
        run("java", *kotlin, "-classpath", dependencies, "-d", classes,
            SOURCE / "DexKitCacheManager.kt", SOURCE / "JsonFileCache.kt",
            *java_api, HERE / "DexKitCacheTest.kt")
        run("javac", "--release", "17", "-proc:none", "-cp", dependencies, "-d", classes, *java_api)
        run("java", "-ea", "-cp", cp(classes, dependencies),
            "com.sevtinge.hyperceiler.libhook.utils.hookapi.dexkit.DexKitCacheTestKt", root)
