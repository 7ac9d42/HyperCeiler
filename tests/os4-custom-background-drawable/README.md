# OS4 media artwork bounds

Run `python3 tests/os4-custom-background-drawable/run_host.py` from the repository root.
It compiles the **complete production drawable and color config**, using an axis-aligned
coverage recorder. It checks a shifted `60×100` rectangle (visible artwork y `[25,85)`,
not `[5,65)`), wide and square style 4 backgrounds, and the unchanged oversized artwork
rectangle for style 1. It deliberately does not composite alpha or gradients.

Use a JDK and `kotlinc` on PATH (override with `JAVA_HOME` and `KOTLINC`), and point
`KOTLIN_HOME` at a local compiler distribution. For an existing embeddable compiler,
set `KOTLIN_COMPILER_CLASSPATH` to its complete host classpath and `KOTLIN_STDLIB` to
its stdlib JAR instead. No Android SDK, device, network, or Gradle is needed.

The host recorder does not exercise Android bitmap pixels, PixelCopy or GPU behavior.
