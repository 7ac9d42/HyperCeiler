Test14 CustomBackground OS4 lifecycle and shader-tint regression

Production under test:
- CustomBackground.kt: OS4-only routing with the shared progress-bar key and island check.
- CustomBackgroundOS4.kt: four selected styles, NC/DI owner generations, views,
  foreground journal, exact late layout writer, receiver and worker lifecycle.
- MediaSeekBarColorOS4.kt: exact current-owned high/middle draw scope only.

Reproduce from project root:
  python3 tests/os4-custom-background-runtime/run.py --output NEW_DIR
Choose a new output directory for build and test diagnostics.

The host suite compiles the production runtime and dispatch route and
runs the real EzHook1.3.0/API102 before/after chain. Android views/Looper,
controller method bodies, renderer/drawer and asynchronous scheduling are
explicit stand-ins. It does not run Xiaomi SystemUI or LSPosed. The separately
compiled route tests OS4 dispatch and verifies that OS3 installs no hooks even with both modes enabled.

Actual ROM differences:
- NC Normal.DayNight style sets progressBarMode=0. Phone marketing tier does not
  imply this NC view selects the high-end shader.
- Both DI layouts use DayNight with no override; constructor default -1 selects
  DeviceUtils level. Primary setters accept 0/1; level2 ignores all four.
- The additional exact drawHighEndMode(Canvas) hook therefore temporarily colors
  only the current custom presentation's Paint. The original shader, uniforms,
  texture, geometry, alpha, original call and exception continue. SRC_IN changes
  the decorative head hue by design to the custom foreground palette. Level1's
  primary path remains outside the temporary draw scope. No global Paint or
  onDraw hook and no change to device level.
- An additional module SeekBar retains its own thumb/progress/background tint
  journal. No album field, original holder background, material callback or
  original view is removed.

Host coverage includes styles1..4, independent NC/DI options (including actual
control_control_color_anim keys), all12 registration failure positions,
original skip/throw and invocation counts, before/after args replacement,
nested attach/detach/bind, retained data at attach, null DI binds, stale jobs,
shared DI render with separate drawers, background bounds/outline/transforms,
paused/screen/AOD/drag state, current insertion order, weak-owner collection,
one receiver per group, partial cleanup faults, foreign background replacement,
primary and alternate seekbar colors, independent updateLayout$1 color writer,
transitionAlpha suppression/restoration, shader levels0/1/2, unknown/unowned
view passthrough, nested Paint scopes, foreign filter writes and cleanup.

Limits:
- Physical Xiaomi17ProMax OS4.0.0.44 UI, LSPosed injection and long-run behavior
  remain NOT_TESTED. Resource overlays, future ROMs, arbitrary reflection or
  unobserved third-party writers are not inferred safe by static seed scans.
- External writes of transitionAlpha=0 equal to the owned0 cannot be
  distinguished. Known actual callback writes transitionAlpha to the player
  parent, not this media background; parent transitions remain original.
- Cleanup attempts every owned action and reports failures. Permanent framework
  setter/removal failure is not represented as guaranteed recovery.
- Change mode/preferences with SystemUI restart; this suite checks current
  configuration activation and cleanup, not a new preference IPC mechanism.
