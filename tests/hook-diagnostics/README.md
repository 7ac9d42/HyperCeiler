# Hook diagnostics regressions

## Host checks (from the repository root)

`python3 tests/hook-diagnostics/run.py` is the [suite entry](run.py). It invokes `python3` (with SQLite), `java`, `javac` and a GNU-style C++20 `c++` by name on `PATH`; setting `JAVA_HOME` or `CXX` alone does not configure the full suite.

| Scope | What can be checked without a device |
| --- | --- |
| Rules, summary and export | Production Java with host fixtures: current execution vs installation alone, stale or duplicate evidence, saved-token export, immutable generations and retention. Migration/trim SQL runs on in-memory SQLite, not Android Room. |
| [Observer](observer.py) and [native hook bank](native.cpp) | Warm callbacks, original results/exceptions and non-launcher passthrough; simulated native reads/writes cover re-arm and refusal of foreign patches. |
| [Sampler](sampler.py) | Run `python3 tests/hook-diagnostics/sampler.py` independently with a C++20 compiler (`CXX`, `c++` or MSVC `cl` in its build environment). The monitor body runs against a simulated clock, not a live launcher. |
| [Presentation](presentation.py) | Run `python3 tests/hook-diagnostics/presentation.py` independently with the suite toolchain. It checks native labels against the legacy registry, status counts, resource copy and the launcher entry; it does not render Android UI. |

The suite does not include device reports or replay their results. See [diagnostic semantics](../../docs/hook-diagnostics.md) for the distinction between recorded execution and visible effects.
