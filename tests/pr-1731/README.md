# Folder geometry contract (host regression)

Run `python3 tests/pr-1731/run_native.py` with a C++20 compiler (`CXX`, default `clang++`). No ROM checkout or Android toolchain is needed. The checked-in 7751 sample is input to the current production matcher: it must accept relocated code and changed field offsets, and reject wrong calls, branches, truncated bodies, frames, arithmetic and helper corruption. It does not run the launcher, its Binder endpoint or the Android UI.
