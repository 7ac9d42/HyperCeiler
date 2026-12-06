From the repository root on x86-64 Linux, run:

  python3 tests/weather-runtime/run.py

Requires a C++20 compiler (CXX, default g++) with UBSan. Each fixture compiles
current production code in a temporary directory. The shared controller checks
Binder error handling, stopped/late replies and cleanup; the material controller
checks missed callbacks and ownership rollback; the card lifetime fixture checks
page claims, in-flight readers, release and forwarding. Binder, image identity
and selected syscalls use test adapters. No ROM, prior reports, Android runtime
or device required. These tests do not execute the ARM gateway or Dart VM.
