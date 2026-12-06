# Recents haptic delivery

From the repository root, run `JAVA_HOME=/path/to/jdk python3 tests/recents-haptic-os4/run.py` on Linux or macOS with a C++20 compiler and ASan/UBSan. The Java cases check profile construction, HCV1/HCV2 and reading the scroll/close switches from the same preference snapshot.

`python3 tests/recents-haptic-os4/runtime_test.py` runs the native worker alone. The Android Binder and log boundaries are substituted; the pipe, dispatch, reply parsing and delivery counters are real. Tests cover scroll vs. close operation codes, stationary gestures, disabled channels and HCV1 fallback. Linux also injects a pipe read failure to check that writes stop, descriptors close and a fresh worker can deliver after re-enabling.

These checks do not establish compatibility with a specific launcher image or the strength and timing of a physical motor.
