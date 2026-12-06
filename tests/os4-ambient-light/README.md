# OS4 AmbientLight lifecycle regression

`run.py --output <new-directory>` compiles the whole production
`AmbientLightOS4.kt` and the whole `AmbientLight.kt` route. It executes the actual
EzHook 1.3.0 / libxposed API102 before/after chain. The registration backend and
Android views/Looper, shader, color resolver, ROM original methods, and executor
scheduling are explicit host fixtures. The executor intentionally permits stale
and reentrant deliveries so the production generation checks must reject them.
This suite does not execute Xiaomi SystemUI, the GPU, or LSPosed on a phone.

By default the runner uses the configured local hook dependency JARs; supply explicit JARs or AARs instead with:

```sh
python3 tests/os4-ambient-light/run.py --output /tmp/hc-ambient-host \
  --host-classpath /path/to/core-1.3.0.jar /path/to/hook-xposed-102-1.3.0.aar /path/to/api-102.0.0.aar
```

Extracted JARs work too. Use a JDK 21+ and Kotlin distribution (`KOTLIN_HOME`), or set
`KOTLIN_COMPILER_CLASSPATH` and `KOTLIN_STDLIB` for a local embeddable compiler. The
host fixture does not verify an Android SDK build. The route tests verify that OS4 registers both the
notification center and island hooks, and that OS3 neither reads
preferences nor installs hooks even with both locations enabled, including the
obsolete island key.

Relevant scenarios include independent NC/DI selection; DI modes 0/1/2 and
unknown imports; only selected dependency resolution; all-hook activation and
rollback; separate NC/DI controllers and both island holders; original skip and
exceptions; attach/detach nesting; pairing mismatch cleanup; pre-window color
preparation; original bounds and outline ownership; current full-AOD/dark mode;
playing/drag state and dummy offset; failure restoring OEM backgrounds; stale
and reentrant result rejection; listener/removal failures attempting all owned
cleanup; successful null DI binds restoring OEM while NC null binds remain no-ops; and hot reload revocation.

OEM background/parent ownership changes are respected. A failed restore is
reported rather than called a successful cleanup. Full-AOD static state is
re-read at every supported event/commit; the five NC entry points do not prove
zero transitional frames immediately after every external static flag write.
The pending-size cases assert the NC overlay moves from `300×100` to `300×60`
before the original is laid out again, positive dimensions take precedence per axis,
and `WRAP_CONTENT`, `MATCH_PARENT`, zero, and null parameters fall back to view size.
They also verify that off-main callbacks and foreign parents cannot update the overlay.
This is simulated layout state, not measured Android pixels.

Preference changes use the existing SystemUI restart boundary. Device status
remains NOT_TESTED. This component suite does not approve the independent
native-backed color algorithm or the final APK.
