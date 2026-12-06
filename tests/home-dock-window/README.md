# HyperOS 4 Dock window regression checks

Current native implementation: [semantic dynamic motion resolution,
concurrent runtime banks, persistent acknowledged recovery, live Hotseat unlock projection,
and suspend/frame-channel recovery](NATIVE_DYNAMIC_RESOLUTION.md). The Java hook also fixes
remote glass surface lifetime and immediate recovery after a live renderer is force-stopped:
attach and detach are serialized on the IPC worker, never deferred in WMS's sync
transaction. Each generation is explicitly reparented to null before releasing
its SurfacePackage. Late attachment requests are rejected after retirement; a
failed detach retains the handle and prevents creation until bounded recovery
can clean it up. Parent visibility and recents motion remain WMS-controlled.
`DockGlassSurfaceLeaseTest` covers repeated renderer generations, late attaches,
partial attachment, failed-detach retry, cancellation and idempotent release.
The lease separately controls readiness opacity with `setReady`: attachment always
shows the host at alpha `1/255` during warmup, then readiness raises it to `1`.
The common WMS parent still owns actual launcher/rotation visibility. Hiding the
capture root while waiting for its first texture can starve the capture; alpha zero
can also exclude buffered layers from composition. The compositor fallback remains
active throughout warmup. Tests cover late readiness without reattachment, repeated
writes, failed-alpha retry and rejection of retired/unattached leases.
Device verification must additionally check that repeated renderer recovery does
not accumulate old SurfaceControlViewHost / Dock glass layers in SurfaceFlinger.
An unstable provider reference and a system-server service binding both allow
OS4 to freeze the rendering process, returning BR_FROZEN_REPLY and triggering
provider-death recovery. While at least one verified HyperCeiler glass lease is
active, the hook filters only HyperCeiler's exact UID/current PID out of OS4
Greeze freeze batches. The same live-PID verification adds HyperCeiler only to
the per-request whitelist of OS4 policy-1 OneKeyClean, so clearing recents cannot
destroy an active native-glass buffer. Direct force-stop and every other clean
policy remain untouched. It first verifies exclusive package ownership and checks
PID-to-UID identity to prevent PID reuse. The lease is removed on disposal,
mode change and hot reload; other UIDs are never altered and no persistent
whitelist, global setting, started service or foreground service is created.
Long process freezes and deep sleep are detected by comparing `CLOCK_BOOTTIME` with
`CLOCK_MONOTONIC`; the native worker rebuilds its dynamically acquired WindowManager
Binder before forwarding the next coalesced launcher sample. A five-second idle health
packet exercises the frame channel without extending the lifetime of stale motion.
Native hook bytes and the complete executable `libapp.so` mapping inventory are checked
independently. Each file identity/load bias receives its own immutable hook bank, so a
runtime generation change is covered without moving shared layout/trampoline state away
from a still-active older generation.
For glass-specific evidence, see [preset and texture checks](OS4_GLASS_NOTES.md)
and the [renderer lifetime regression](GLASS_LIFETIME_REGRESSION.md). The old
address profiles and opt-in probe are not used by current builds.

The September 4 device log shows `Loaded HyperOS Runtime native module` for
HyperCeiler, but no launcher Java hook entry. An `Activity.onCreate` hook cannot
create the Dock view in this dex-free launcher. `HomeDockWindow` instead runs in
the existing `system` scope and owns two child SurfaceControl layers under the
exact launcher window: a background blur effect and a separate translucent tint.
No host surface, input window or system property is changed by this hook.

OS4 now offers only system material (saved value 1, localized as 高级材质)
and soft-light glass (saved value 3). The removed solid value 0, legacy custom
value 2 and invalid values resolve to system material in both the settings UI
and system hook. Opening settings persists that migration; the hook also
handles it without requiring a settings visit. Older OS versions keep their
existing options. The solid color picker is hidden only on OS4.

## Native health startup (Linux/WSL)

Run `python3 tests/home-dock-window/run_health_start.py` with a local C++20 compiler.
It fault-injects Dock thread startup while using real Linux eventfd descriptors,
and checks that a producer holding the original descriptor still wakes the
transport after a retry. It does not run Android Binder or load launcher hooks.

## Host test (JDK 25)

From the repository root:

```sh
dock_test_dir=$(mktemp -d)
javac -d "$dock_test_dir" \
  library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/home/dock/DockWindowPolicy.java \
  library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/home/dock/DockGlassPreset.java \
  library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/home/dock/DockRecentsMotion.java \
  library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/home/dock/DockUnlockReveal.java \
  library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/home/dock/DockGlassRetryPolicy.java \
  library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/home/dock/DockGlassSurfaceLease.java \
  library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/home/dock/DockGlassProcessPolicy.java \
  library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/home/dock/DockWallpaperEndpoint.java \
  library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/home/dock/DockNativeMotion.java \
  library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/home/dock/DockNativeMotionEndpoint.java \
  library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/home/dock/DockGlassRecoveryGate.java \
  library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/home/dock/DockRotationPolicy.java \
  library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/home/dock/DockGlassGeometry.java \
  tests/home-dock-window/stubs/android/os/IBinder.java \
  tests/home-dock-window/stubs/android/os/Binder.java \
  tests/home-dock-window/stubs/android/os/Parcel.java \
  tests/home-dock-window/DockWindowPolicyTest.java \
  tests/home-dock-window/DockGlassPresetTest.java \
  tests/home-dock-window/DockRecentsMotionTest.java \
  tests/home-dock-window/DockUnlockRevealTest.java \
  tests/home-dock-window/DockGlassRetryPolicyTest.java \
  tests/home-dock-window/DockGlassSurfaceLeaseTest.java \
  tests/home-dock-window/DockGlassProcessPolicyTest.java \
  tests/home-dock-window/DockWallpaperEndpointTest.java \
  tests/home-dock-window/DockNativeMotionTest.java \
  tests/home-dock-window/DockNativeMotionEndpointTest.java \
  tests/home-dock-window/DockGlassRecoveryGateTest.java \
  tests/home-dock-window/DockRotationPolicyTest.java \
  tests/home-dock-window/DockGlassGeometryTest.java
for test in DockWindowPolicy DockGlassPreset DockRecentsMotion DockUnlockReveal DockGlassRetryPolicy DockGlassSurfaceLease DockGlassProcessPolicy DockWallpaperEndpoint DockNativeMotion DockNativeMotionEndpoint DockGlassRecoveryGate DockRotationPolicy DockGlassGeometry; do
  java -cp "$dock_test_dir" "com.sevtinge.hyperceiler.tests.dock.${test}Test"
done
```

## Required device verification (not covered by host tests)

Unlock reveal uses the early `keyguardGoingAway(int)` epoch. A late-created/visible
layer joins that epoch instead of replaying from zero. Repeated transition callbacks
use the same 1221ms restart guard for both existing layers and the pending epoch.
In direct mode, already-visible layers keep animation position/alpha/matrix writes
on the frame clock; ordinary WMS material traversals must not queue an older pose.
First-show and actual geometry changes still carry their pose in WMS's transaction.
`DockUnlockRevealTest` checks epoch alignment, duplicate events, expiry while hidden,
rapid successive unlocks, and uptime-zero boundaries. It does not validate SurfaceFlinger
transaction order or the actual Flutter icon trajectory. The AUTO_AIM tests do verify that only a
fresh scene-3 sample from the current unlock epoch is accepted, that its projected scale maps
one-to-one to the Dock matrix, and that the replay reproduces the launcher's logged
`prepareUserPresentAnimation` and `UserPresentAnimation[prepare]` numbers for the settings row and
all four Hotseat icons; visual phase/order still requires a device.
Clock expiry is separate from final-pose submission: a persistent pending-pose flag
survives repeated lost callbacks and is cleared only after submitting the resting pose.
The tests also cover rise-only residue after opacity reaches one, cancelled reveals,
and retrying the terminal frame without falsely acknowledging an unsubmitted pose.

The `lift-settle-v3` reveal rises from 96dp below the Dock, overshoots by about
5.5dp once, and lands with zero velocity within the same 821ms window. It holds
the start pose for a measured 10ms icon lead, because the launcher's own
`_showPresent` follows the keyguard epoch by 9-10ms, so the background starts on
the same phase as the dock icons. Opacity uses an independent 180ms smoothstep
fade so the return cannot pulse the glass.
The parent stays at scale 1; material presets and render surfaces are unchanged.
Tests bound the full trajectory, opacity, number of reversals, exact resting
endpoint, and a late-created surface joining the landing after skipped frames.

After loading the new system hook, verify
`phase=going-away pose=single-clock-v2 style=lift-settle-v3`.
Each transition-start also records `riseDp=96.0 style=lift-settle-v3`, so a
missed initialization log does not hide which curve is running. On the September 12
trace, native icon starts followed the keyguard epoch by 9–10ms and lasted about
0.8s. Verify the launcher's `_showPresent` actually occurs: a stuck
`isWorkspaceLoading=true` state can suppress icon fly-in while the background's
keyguard-triggered animation still runs.
Test fingerprint unlock from doze and unlock from the lit lock screen, including
repeated unlocks and a launcher-surface recreation. Record whether the Dock flashes at
rest before moving or abruptly jumps during the intended gentle landing. Host tests and an APK install alone
do not prove these visual results. The legacy styles' 821ms rise/fade remains a local
approximation. AUTO_AIM has no spring and no authored 3D tilt: it replays the launcher's own
projection, scaling the Dock about the `pivotPoint` its `prepareUserPresentAnimation` log prints,
from the footprint `camDis / (camDis - 1.71882 * radius)` gives for the Dock's own radius. Its
opacity is held at zero until that footprint passes `AUTO_AIM_VISIBLE_FROM`, because the launcher's
items are transparent and mirrored through zero at their pivot-side pose and so contribute nothing
there. The per-frame time curve is still this class's own. A live scene-3 sample within 100ms of
the unlock epoch always wins over the replay.

1. Install the APK, enable the System Framework scope, and reboot the device.
2. Enable Dock background; select system material. Confirm `HomeDockWindow` logs contain
   `WMS dock hook ready`, a matching launcher window, and `Dock surface created`.
3. Confirm background appears behind icons, with no touch interception. Verify
   height, margin, radius, and dark-mode changes.
4. Open apps, recents, folders and the drawer; lock/unlock and rotate. Check no
   background leaks into other apps and the launcher buffer does not obscure it.
5. Disable the feature, restart the launcher, and hot-reload the module. Verify
   no old `HyperCeiler Dock` SurfaceFlinger layers remain.

Unknown window titles are logged (at most twelve launcher-only titles) and are
not guessed. If no title matches, attach the new logs. If layers are created but
remain invisible, inspect the launcher SurfaceFlinger tree on-device before
changing Z order; an opaque Flutter buffer may require a different attachment.

## Native glass (separate style value 3)

`DockGlassHost` creates an input-transparent, windowless HWUI View in the
HyperCeiler process. `DockGlassClient` performs provider IPC on its own worker
with an unstable provider client, never under the WM lock. The system hook
parents only the returned HyperCeiler surface, underneath the launcher buffer.
The original compositor blur is retained until the host commits a frame **and**
reports a nonzero vendor background-texture timestamp. Unsupported APIs,
rejected pass-window background, missing textures, and renderer death fall back
to compositor blur. An unsupported ticket uses delayed retries of 2, 4, 8, 16
and 30 seconds. Once a ticket has successfully rendered native glass, the first
loss of its live renderer is recreated immediately; only a failed recreation
resumes the bounded backoff, capped at 30 seconds. Each attempt checks the vendor texture
twenty times at 500ms intervals. An attached host whose producer is still active then
keeps waiting on the same generation: ten checks at 3s, then checks at 15s. Missing or
inactive producers still enter bounded recovery. A live silent source no longer burns
the compatibility budget or undergoes speculative refreshes that discard its texture.
Successful readiness stops polling. Hiding the parent cancels readiness immediately,
including a create completing after the hide; returning opens a new loop. Disabling
or removal cancels the ticket, stale
generation callbacks cannot affect a newer attempt, and hot reload stops the
worker. Retries never run on the WMS thread or at frame rate.
After a launcher-home preset or parent visibility return, the renderer first
checks its own vendor ViewRoot producer state (`mLastSfState`, `mTextureVis` and
the live `SurfaceTexture`). A healthy producer is left untouched; static wallpaper
timestamps are valid and need not advance. Only a stale producer activates compositor
fallback, restarts its own pass-window background, reapplies the native material,
and rechecks readiness; the native output is limited to the warmup opacity during restart.

`DockGlassRetryPolicyTest` verifies the backoff/readiness limits on the host JDK.
Actual boot-time recovery and cancellation still require device verification.

### Rotation return verification

The new build logs `glass capture warmup=positive-alpha-v1 idleWait=retain-producer-v1`.
These changes have host coverage; capture recovery on the vendor compositor still needs
a device run. After a genuinely landscape app returns to the portrait launcher, verify:

1. Rotation suspend/resume advances the epoch and creates a new host.
2. The remote glass root is shown at positive warmup alpha beneath the fallback; it
   reaches a nonzero `textureTimestamp` and `glass ready` without another gesture.
3. If the source is still silent, `glass awaiting first texture ... retaining live host`
   appears at the 3s/15s cadence changes. Host id/count stays stable across several minutes;
   no `background texture timeout` creation loop or exhausted budget occurs.
4. Leaving the launcher stops checks, returning resumes them, and renderer death still
   recovers. Repeat rotations and check that SurfaceFlinger layers do not accumulate.

The positive-alpha rationale follows AOSP's
[LayerSnapshot visibility predicate](https://android.googlesource.com/platform/frameworks/native/+/refs/heads/main/services/surfaceflinger/FrontEnd/LayerSnapshot.cpp).
It is supporting evidence, not proof that Xiaomi's background producer uses the same gate.

### Preserve ready glass through rotation

`retained-capture-v2` pauses only the own ViewRoot producer with
`updateTextureState(backdrop, false)` when the launcher hides. The inspected ROM keeps
its SurfaceTexture/native consumer in state 2 (undraw); unregistering pass-window blur
would instead release them. A successful pause with a nonzero texture timestamp lets
the existing glass follow the visible launcher through its rotated return. Its rotation
epoch is acknowledged without destroying the host or selecting the compositor fallback.
Sampling resumes immediately when the display returns to portrait, with the same material
and source, so it follows the wallpaper return animation. The new-host 800ms settle guard
does not apply to this already-ready source. Missing,
unready, unsupported or dead sources retain the guarded rebuild path above.

Verify `glass rotation return=retained-capture-v2 resume=portrait-immediate`, then `glass capture paused ... retained=true`,
`glass rotation reused retained texture` and `glass capture resumed with retained texture`.
The host id/create count should not change on a normal rotation, and there should be no
intervening `native=false` material switch. The resumed event (`timing=portrait-return`)
should follow the portrait return without the former ~940ms delay. Blocked landscape
requests do not consume the refresh deduplication window; a queued request aborted by
rotation reversal cannot throttle the next portrait return. Visually check colour correctness throughout
return, including fast reversals and a long game where the launcher window may be removed.
The current retained path does not transfer a host across a removed WMS Layer.
Host policy tests cover eligibility and stale pause rejection, not vendor texture contents.

Every asynchronous glass entry point runs behind one boundary that catches
`Exception` only; `Error` and other VM-fatal throwables are never swallowed, so
the renderer path can no longer escape into the system-server uncaught handler.
The same restriction applies to the recoverable-failure helper used for
attachment, probe, refresh and cleanup: Kotlin's `runCatching` catches
`Throwable`, so it is deliberately not used here.
A temporarily unavailable renderer package is treated as a retryable dependency
outage rather than a hard failure: `PackageManager.NameNotFoundException` fails
the attempt safely and schedules a bounded 1/2/4/8/16/30s retry that never
exhausts and does not consume the compatibility budget. The resolved renderer UID
is cached and reused only while `getPackagesForUid` still attributes it to the
package; no `Context`, `ClassLoader` or file reference is cached across upgrades.
Recovery is single-flight: a duplicate request while one is pending is ignored and
counted, retired tickets reject stale generation/readiness/refresh callbacks, and
`release` is idempotent. `DockGlassRecoveryGateTest` covers the outage, the
single-flight latch, the exhausted budget, stale generations, idempotent
retirement, refresh deduplication and closed-client admission.

The diagnostic build records a bounded history (96 metadata events) in
HyperCeiler's private device-protected storage, independently of release logging
preferences. It includes hook endpoint resolution, glass attempt/failure/readiness,
up to twelve launcher wallpaper command samples, and limited motion-position
samples. No pixels, icons, user input or other application data are collected.
Provider history reads allow only app/system/shell; journal writes only app/system.
All IPC and diagnostic storage access happen away from WMS callbacks.

```sh
adb shell content call \
  --uri content://com.sevtinge.hyperceiler.provider.sharedprefs \
  --method dock_glass_history
```

The system hook must load the new code before it can produce these events;
installation alone does not guarantee that. Check for the versioned hook-init
event rather than assuming a reload occurred. Rebooting requires separate
permission. An empty history before reload does not prove observer failure.

Before testing the real desktop, ADB can run a fixed **unparented** host smoke
test through HyperCeiler (no screenshot or third-party app data):

```sh
adb shell content call \
  --uri content://com.sevtinge.hyperceiler.provider.sharedprefs \
  --method dock_glass_self_test
```

This does not prove that wallpaper delivery or final glass appearance works.
It releases its own host after the call. Other host-management methods accept
only system UID or the app UID, not arbitrary apps or ADB shell.

Additional device checks: glass day/night appearance and backdrop motion;
disable/re-enable; switch between system material and glass; rapid dimension changes;
HyperCeiler process death while glass is active; lock/unlock; launcher/window
removal; module hot reload. Verify touch still reaches icons and no host survives
removal. Device reboot/launcher restart and inspecting data outside HyperCeiler
require separate permission under this task's phone restrictions.

## Recents background lift

The OS4 native launcher animates its icons inside Flutter, independently of the
WindowState surface. The Dock observes the launcher's existing, window-scoped
`miui.wallpaper.animation` command without changing its arguments or result.
The APK's `WallpaperSceneAnimator` distinguishes recent (scene ratio `1.06`),
home (`1.0`), app (`1.14`) and home-hide (`1.18`). Its bIa presets also contain
a base factor `1.05`: actual device `scale_to` values are `1.113`, `1.05`,
`1.197` and `1.239`, respectively. The recent preset is `bIa@e88cd1`; home/app/
home-hide presets are at `pp+0x394a0`, `pp+0x394a8`, `pp+0x39490`.
Version-2 device history confirmed home `1.0499999523162842` and recent
`1.1129999160766602` as Float values. Both explicit base profiles (1 and 1.05)
are supported, with tight float tolerance; arbitrary scale ranges are not used.
`action=startAnim` animates the target and `setTo` finishes it immediately,
including interrupting an in-flight move toward the same target. Other commands,
scales and non-launcher windows are ignored.
Local APK evidence: the decoded Dart object pool has the recent-scene log at
`pp+0x393b8`; ARM64 code at `0x1a74184` writes `scale_to`, at `0x1a74194`
writes `action=startAnim`, and at `0x1a7420c` sends `miui.wallpaper.animation`.
The already-exported device `framework.jar` defines the Android 37 interface
`IWindowSession.sendWallpaperCommand(IBinder, String, int, int, int, Bundle): void`.
The old `sync` boolean is absent. The former seven-parameter-only resolver failed
on this device, as confirmed by its diagnostic history.

`DockWallpaperEndpoint` now checks exact six- and seven-parameter WindowState
overloads of WallpaperController's `sendWindowWallpaperCommandUnchecked` and
`sendWindowWallpaperCommand`. If unavailable, it selects the exact Session
`sendWallpaperCommand` overload with an IBinder source token, never a global
wallpaper overload. The Session fallback requires both the owning Session and
client binder to match an existing module-owned Dock layer's launcher window.
It never reads or moves unrelated windows. Missing fields disable only this
optional fallback. WM-global-lock then layer-lock ordering is preserved even
when a Session callback arrives without WMS holding its lock. If all scoped
endpoints are unavailable the static background remains usable.

Endpoint tests cover modern/legacy controller and Session signatures, rejection
of unscoped methods and incompatible return types, and rejection of foreign or
missing Session/token pairs. These tests do not establish on-device gesture
delivery; the version-3 hook must report both observer readiness and actual
motion-position events during user interaction.

The version-3 initial motion was a bounded 20dp lift over 250ms, reversed on a home/app
scene. This is a conservative approximation, **not** the native icon transform
or an exact gesture-progress match. Repeated targets do not restart it; a
reversal starts from the current position. Only the HyperCeiler effect parent's
position changes, in the WMS sync transaction. Glass host size, preset, key,
texture and child positions stay unchanged. A Choreographer callback requests
traversal while the visible background is moving; there is no idle polling.
Hidden layers finish at their latest endpoint. Removal/disabling discards the
layer's motion and hot reload cancels the pending callback.

After reloading the system hook (reboot requires user permission), verify:

1. From home, swipe up into recents: icons and background both lift; returning
   home restores the original bottom margin, without glass flashing/recreation.
2. Cancel halfway, rapidly enter/exit, and open an app from recents: no jumping,
   accumulated offset or background leaking over another application.
3. Try button-navigation recents and recents entered from an app. Confirm the
   native launcher emits the same recognized scene command in those paths.
4. Repeat for system material and glass styles, rotation, screen lock/unlock, and
   toggling the feature. Validate magnitude/timing visually on the device;
   host tests alone do not prove that this build receives the runtime signal.

## Retired motion experiments

The six-argument wallpaper endpoint was observed on the reference phone. It
receives overview commands, not the earlier Flutter finger-drag trajectory.
Direct VSync submissions and repeated native samples were observed; neither
proves that the Dock and icons were visible on the same frame. Do not broaden
window ownership checks or infer input progress from backdrop timing.

When checking frame submission, distinguish `source=vsync` from `source=layout`.
The direct transaction updates only the owned Dock pose. Preserve WM-global-lock
then layer-lock ordering; do not acknowledge a cached pose until submission
succeeds or rewind past a newer scene/layout timestamp. Hidden or retired layers
must stop requesting frames. Hot reload must release the callback and transaction.
The render observer cannot retain a Dart pointer or block on transport; its eventfd
must not be recycled while a callback can still reference it.

The v1–v7 installation history, discarded WindowOrganizer trigger, build-ID
probe and socket experiments are preserved in Git, not runnable instructions:
`git show e35894da3:tests/home-dock-window/README.md`. For current mapping,
Binder ownership and register-preservation contracts use the
[dynamic resolver notes](NATIVE_DYNAMIC_RESOLUTION.md); for cancellation,
restoration, rotation and material checks use the device checklist above.
