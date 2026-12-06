# Launcher render-path host regressions

Run `JAVA_HOME=/path/to/jdk python3 tests/home-render-performance/run.py` on a POSIX host with Python 3, a C++20 compiler and a JDK. No launcher image or APK is required.

- The process identity cache must invalidate across forks, renames and invalidation during a read; unknown names and failed reads remain retryable.
- The [first-render bootstrap](../layout-refresh-os4/README.md) must avoid repeated installation while admitting a late image or a previously unavailable configuration.
- Property callbacks must not start a worker or perform discovery on a cold raster thread. The callback must still signal startup on the launcher main thread, preserve scalar overrides on background threads and return the original value in safe mode.
- Loader lookup must not wait on a busy worker lock or build an index; native hot-reload preflight must not retire a live launcher generation.

The fixture measures calls at observable boundaries, not on-device frame times or touch latency.
