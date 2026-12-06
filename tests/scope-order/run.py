#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-or-later
"""Run the production ScopeManager, custom-order fragment and header persistence on the host."""
from pathlib import Path
import sys
import tempfile

sys.dont_write_bytecode = True
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from host_kotlin_fixture import cached, compiler_paths, cp, run
from hyperceiler_test_paths import SOURCE_ROOT
from stubs import STUBS


HERE = Path(__file__).resolve().parent
APP = SOURCE_ROOT / "app/src/main/java/com/sevtinge/hyperceiler/home"
SCOPE = SOURCE_ROOT / "library/core/src/main/java/com/sevtinge/hyperceiler/utils/ScopeManager.kt"

if __name__ == "__main__":
    compiler_jars, stdlib = compiler_paths()
    coroutines = stdlib.with_name('kotlinx-coroutines-core-jvm.jar')
    if not coroutines.is_file():
        coroutines = cached('org.jetbrains.kotlinx', 'kotlinx-coroutines-core-jvm', '1.8.0')
    with tempfile.TemporaryDirectory(prefix="hc-scope-order-") as temp:
        root = Path(temp)
        classes = root / "classes"
        sources = []
        for name, definition in STUBS.items():
            path = root.joinpath("stubs", *name.split(".")).with_suffix(".java")
            path.parent.mkdir(parents=True, exist_ok=True)
            package = name.rsplit(".", 1)[0]
            path.write_text(f"package {package};\n{definition}\n", encoding="utf-8")
            sources.append(path)
        run("javac", "--release", 17, "-d", classes, *sources)
        classpath = cp(classes, stdlib, coroutines)
        run("java", "-cp", cp(*compiler_jars), "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler",
            "-no-stdlib", "-no-reflect", "-jvm-target", 17, "-classpath", classpath, "-d", classes, SCOPE)
        run("javac", "--release", 17, "-cp", classpath, "-d", classes,
            APP / "order/CustomOrderFragment.java", APP / "order/CustomOrderManager.java",
            APP / "order/OnCompleteCallBack.java", APP / "utils/HeaderManager.java", HERE / "ScopeOrderTest.java")
        run("java", "-ea", "-cp", classpath, "ScopeOrderTest")
