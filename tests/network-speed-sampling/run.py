#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-or-later
"""Run production sampling bodies with real EzHook and local JVM fixtures (offline)."""

from pathlib import Path
import re
import sys
import tempfile

sys.dont_write_bytecode = True
HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
from host_kotlin_fixture import cached, compiler_paths, cp, run
from hyperceiler_test_paths import SOURCE_ROOT

SOURCE = "library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/systemui/statusbar/network/NewNetworkSpeed.kt"


def sampler(source):
    # Leave method bodies unchanged. The fixture package supplies Android types,
    # the interface enumeration seam and the clock only; there is no EzHook stub.
    imports = "\n".join(re.findall(
        r"^import (?:io\.github\.lingqiqi5211\.ezhooktool\.core\.findMethodBestMatch|"
        r"kotlin\.math\.roundToLong)\b.*", source, re.M,
    ))
    fields = re.search(r"^object NewNetworkSpeed : BaseHook\(\) \{\s*\n(.*?)^    //  隐藏慢速", source, re.M | re.S)
    functions = [re.search(rf"^    private fun {func}\(.*?^    \}}$", source, re.M | re.S)
                 for func in ("getTrafficBytes", "updateNetworkSpeed")]
    if not fields or any(func is None for func in functions):
        raise SystemExit("Production sampling boundaries changed; update the extraction seam")
    bodies = "\n".join(func.group() for func in functions)
    return f"""package fixture
{imports}
object Sampling {{
{fields.group(1)}
    private val TAG = "fixture"
    private val lpparam = FixtureParam()
{bodies}
    fun tick(): Pair<Long, Long> {{ updateNetworkSpeed(Context()); return txSpeed to rxSpeed }}
}}
"""


def main():
    compiler, stdlib = compiler_paths()
    ezhook = cached("io.github.lingqiqi5211.ezhooktool", "core", "1.3.0")
    with tempfile.TemporaryDirectory(prefix="hc-network-sampling-") as path:
        temp = Path(path)
        fixture = temp / "Sampling.kt"
        fixture.write_text(sampler((SOURCE_ROOT / SOURCE).read_text(encoding="utf-8")), encoding="utf-8")
        classes = temp / "classes"
        run("java", "-cp", cp(*compiler), "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler",
            "-no-stdlib", "-no-reflect", "-jvm-target", "17", "-classpath", cp(stdlib, ezhook),
            "-d", classes, fixture, HERE / "SamplingTest.kt")
        run("java", "-cp", cp(classes, stdlib, ezhook), "fixture.SamplingTestKt")


if __name__ == "__main__":
    main()
