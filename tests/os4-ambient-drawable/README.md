# Ambient drawable bounds

Run `python3 tests/os4-ambient-drawable/run_host.py` from the repository root. Use a JDK
and `kotlinc` on PATH (override with `JAVA_HOME` and `KOTLINC`), and point `KOTLIN_HOME`
at a local compiler distribution. For an existing embeddable compiler, set
`KOTLIN_COMPILER_CLASSPATH` to its complete host classpath and `KOTLIN_STDLIB` to its
stdlib JAR instead. No Android SDK, device, network, or Gradle is needed.

The runner compiles the complete production Drawable and animation enum. A host
Canvas models translation, rectangular clip and save/restore; a shader fixture records
alpha and emits simulated solid coverage only when alpha is nonzero. This checks
positive coverage inside `(17,23,177,103)` and no coverage outside, including when the
previous height temporarily exceeds the new bounds. It also checks empty and origin
bounds, the caller's clip/translation, and restoration after a thrown draw.

The host recorder does not exercise Android bitmap pixels, PixelCopy or GPU behavior.
