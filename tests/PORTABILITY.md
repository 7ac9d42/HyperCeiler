# Running host regressions

Choose a suite by the [behavior being changed](../docs/regression-index.md). Run from the repository root; no device or historical checkout is required for the examples below.

| Command | Inputs and scope |
| --- | --- |
| `python3 tests/backup-restore/run.py` | A JDK (configured JDK, then `PATH`). Checks that a permission reply resumes synchronization without importing twice. |
| `python3 tests/home-layout-native/run_geometry.py` | Host C++20 (`CXX`, `c++`, `clang++`, or `cl` in a developer shell). Checks geometry, stale snapshots and rollback using synthetic frames. |
| `bash tests/run_host_native_tests.sh` | Bash and a C++20 compiler (`CXX`, default `clang++`). Used by CI. Without an argument the resolver still runs its standalone checks; image checks require supplied `libapp.so` files or `NHK_FLUTTER_LIB`. Weather bounded reads require Linux; the assembly harness needs Linux/aarch64. Read PASS / SKIP / FAIL per check. |
| `python3 tests/weather-native-snapshot/run.py` | JDK, Linux C++20 compiler with UBSan. The native consumer checks a frame from the current Java HWS1 writer. Use `--wire` to supply that frame from a separate Java host. |

[Path defaults](hyperceiler_test_paths.py) apply only to runners that import the helper:

- **JDK and SDK:** On WSL `Arch`, or on Linux when both `/usr/lib/jvm/java-25-openjdk` and `~/Android/Sdk` exist, those are the defaults. Otherwise the helper looks for `jdk-25.0.4.1` and `android-sdk` under `HYPERCEILER_BUILD_CACHE` (default `~/.cache/hyperceiler-build`). Set `JAVA_HOME` or `ANDROID_HOME` (`ANDROID_SDK_ROOT` is the fallback) to override them.
- **NDK and Kotlin:** The default NDK is `ndk/30.0.16248370` under the selected SDK. Kotlin is independent of the SDK: the default is `tools-cache/kotlin-2.5.0/kotlinc` under `HYPERCEILER_TEST_DATA` (the repository’s parent by default). Override with `ANDROID_NDK_HOME` or `KOTLIN_HOME` respectively.

The [diagnostics runner](hook-diagnostics/README.md) instead requires tools on `PATH`. Kotlin fixtures may require a local Kotlin distribution or matching Gradle-cache jars; consult the individual runner. Some specialized checks still need an NDK, Linux, or emulator. An unavailable input is not a pass.

## What belongs here

Keep a test when it runs current production behavior and would fail on a specific regression. Prefer one assertion at the owning boundary over reproducing the same transaction in every layer. Do not check in one-off ROM inventories, captured output, benchmark comparisons to a Git revision, screenshots, or scripts which operate a particular phone. Production-table generators are tools, not passing tests.
