# OS4 recents host contracts

`python3 tests/recents-layout-os4/run.py` checks the current cache reader/writer and provider/endpoint without a launcher image. Run just `--suite cache` with a C++20 compiler (`c++`) or `--suite endpoint` with a JDK 21+ (`javac` and `java` on PATH). The cache suite covers old-version defaults, truncated packets and invalid optional tails. The JVM suite checks immutable publication and the exact core and optional header written to the reply.

An independent ABI check, `python3 tests/recents-layout-os4/verify_arm.py /path/to/android-ndk`, executes the assembled gateways with deliberately clobbered registers under Python Unicorn. Neither test validates launcher discovery, rendering or device interaction.
