# Weather HWS1 host checks

Run `python3 -B tests/weather-native-snapshot/run.py` from the repository root with JDK 21+ and a C++20 compiler with UBSan (`CXX`, default `g++`). It compiles the current Java provider, endpoint and registered WMS callback, then passes a fresh 48-byte production writer frame to the native decoder. Both suites exercise denial, expiry and stale-publication cases. The Java suite also checks that a blocked query cannot start another worker or republish after endpoint retirement. No prior checkout, report or ROM input is used.

For Java alone, run `python3 -B tests/weather-native-bridge/run.py`. To split hosts, pass `--wire <new-file>` to the Java runner and `--wire <same-file>` to the C++ runner. The bridge uses a host Parcel, clock and hook adapter. Only Linux hosts with `/proc` run the two live process-identity checks. These tests do not prove Android Binder transport, device effects or worker exclusion across classloaders.
