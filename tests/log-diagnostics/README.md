# Failure diagnostics

```sh
python3 tests/log-diagnostics/run.py
python3 tests/log-diagnostics/lspd_load_failure.py
python3 tests/logcat-import/run.py
```

The tests compile the production diagnostic writer against Android/DAO stubs and
run it with no ordinary AndroidLog implementation on the classpath. They cover
Root denial/exception/recovery, deduplication, environment identity, database-failure
fallback without recursion, and diagnostic records surviving refresh/export SQL.

The C++ fixture uses the production binding-failure reporter and trailing endpoint
metadata reader. It checks per-feature/stage deduplication, old snapshots, missing,
malformed and future metadata, capability presence, and Java/native constants. The production
shell-copy method is compiled from the Java source and run in disposable directories for
empty/success/cp-failure/chmod-failure cases. The capture path tries direct root, `/proc/1/root`,
and both common `nsenter` syntaxes, and accepts both `modules_*.log`/`verbose_*.log` and legacy
`modules.log`/`verbose.log` names. Health checks accept both raw LSPosed timestamp headers and
HyperCeiler export page markers. A failed staged capture leaves the previous app-local copy intact.

In the built-in **Xposed** log tab, refresh with the level/tag filters set to All:

- `LogSync.Root`: usable Root, denial or check exception.
- `LogSync.Logcat`: collection success, command exit + bounded stderr, interruption or exception.
- `LogSync.HomeCoverage`: whether launcher-native records remain in the current buffers;
  absence does not prove that hooks never ran.
- `LogSync.LSPosed.*`: the successful access strategy, missing/empty directories and copy/chmod
  failures; failed staged captures preserve the previous database logs.
- `LSPosed.ModuleLoad`: APK open/parse failures from verbose logs, including their
  original severity and stack. These are scanned even when modules logs exist;
  ordinary module records are not imported twice.
- `LogSync.Environment`: installed module/launcher versions, update times and Android build;
  installed versions do not prove that running processes loaded them.
- `HyperCeiler.HomeConfig`: transport, accepted endpoint revision/capabilities/PID,
  missing old extensions, version mismatch and live/cache/fallback config source.
- `HyperCeiler.HomeLayout`: six scale binding families report the unavailable symbol,
  producer/consumer instruction guard or replay-window failure, only when the failure
  stage changes. Requests include switches/percentages even at neutral 100%.

Diagnostic collection events are persisted directly to Room, independently of the
ordinary logging-level preference. Native records are still imported from logcat;
expired native buffer records cannot be recovered. No reboot, hook-guard relaxation,
extra background poller or database schema migration is introduced.
