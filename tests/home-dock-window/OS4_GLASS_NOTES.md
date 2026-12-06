# HyperOS 4 native glass investigation

These notes distinguish evidence for the material ABI, delivery of a background
texture, and the final visible result. Notification and Control Center presets
were earlier experiments, not fallbacks to apply to the folder-icon preset.
The offsets below describe one HWUI build, not stable API. Do not check vendor
binaries into Git. For the original framework, HWUI and APK hashes and timeline:
`git show 4f1402b6e:tests/home-dock-window/OS4_GLASS_NOTES.md`.

## Confirmed call path and gating

- `View.setMiGlass(float[])` checks `ViewRootImpl.getSupportedBionicMaterial()`,
  then calls `RenderNode.setMiGlass(float[])` and invalidates the View on change.
- The capability is initialized from `persist.sys.bionic_material_supported`.
  Do not force that property or substitute API presence for capability support.
- `RenderNode.nSetMiGlass(long, float[])` JNI registration is at file offset
  `0xe5cd70` in this libhwui; the function address is `0x984210`.
- The native function requires exactly **42 floats** (`cmp w4, #0x2a` at
  `0x984294`). A successful call alone does not prove that glass was rendered.
- `BackgroundBlurBlendProperties::setGlassFilterParam` at `0xa32034` compares
  the first `0xa8` bytes. Its internal struct also contains trailing geometry
  and state: do not pass its full native size as the Java array length.
- `SurfaceControl.Transaction` exposes blur, blend and stroke methods on this
  phone, but the API inventory found no equivalent direct glass setter.

## Partial native field mapping

The shader setup near `0xa45d14` loads the following fields from the glass
parameter struct into named uniforms. This is useful ABI evidence, **not a
complete validated preset**. In particular, mode values, supported ranges and
the full producer-to-renderer path still need a real framework client example.

| Struct float index (zero-based) | Uniform destination |
| --- | --- |
| 11–14 | `uGlassColor` |
| 15, 16, 33, 34 | `uInClrWhiteMix_bgClrSatBri` |
| 18, 19, 21, 22 | `uAlpha_shapeEdgeThickReflect` |
| 32, 24, 23, 17 | `uRefractIORStrengthLight_clrpow` |
| 8, 9, 7, constant zero | `uDarkRangeDark_hit` |
| 28, 29, 10, 4 | `uDirLightIntensityOpp_inBottom_lumiAmount` |

Do not guess the remaining entries or test speculative native parameters inside
system_server. Index 19 is the shape-edge field, **not alpha**; its use as a
validity threshold in the string formatter does not make it an enable flag.

## Cross-window background is a separate requirement

`View.setPassWindowBlurEnabled(true)` checks MiBlur support and a package filter
before registering the View with `ViewRootImpl.addTextureView`. The root then
uses `SetPassBlurSurface` and `setUpdateTextureFlag` on its own SurfaceControl to
request the background texture. It can return false when the View is unattached,
when unsupported/filtered, or when the requested state is already set.

The source container owns pass-window background and dual blur radii; its child
owns element blur and the glass material. If a package filter blocks capture,
only the renderer’s own ViewRoot instance filter may be extended for its own
package. Do not change a static filter, system property, or another app's root.

When authorized, distinguish a real Dock create from an unparented smoke test
with the read-only provider diagnostic. It accepts only the app, system, or shell
UID and reports status and timestamps, not background pixels:

```sh
content call --uri content://com.sevtinge.hyperceiler.provider.sharedprefs --method dock_glass_diagnostics
```

A frame commit alone does not show wallpaper delivery. A historical real host
reported `backgroundReady=true` and a nonzero texture timestamp with separate
container and child roles. That establishes texture delivery for that run, not
final compositor state, refraction, or equivalence to a folder icon. For release,
retry and cleanup checks see the [lifetime regression](GLASS_LIFETIME_REGRESSION.md).

## Folder icon material (not the expanded folder)

The reference producer is `FolderBlurUtils.buildFolderGlass` in `libapp.so`;
offline Dart object offsets are not runtime addresses.

Producer/call chain confirmed offline:

1. `FolderBlurUtils.buildFolderGlass` reads `WallpaperGetxController`
   (`safeAppliedLightWallpaper`), cross-checked against
   `LauncherStateManager._hasAppliedLightWallpaper`.
2. A light wallpaper selects `Glass_Common_Medium_Thin_High`; otherwise
   `Glass_Common_Medium_Thin_Low`. **This is wallpaper brightness, not
   `Configuration.UI_MODE_NIGHT_YES`.**
3. `WallpaperUtils.hasAppliedLightWallpaper` reads the wallpaper colour hints and
   tests the low bit (`& 1 == 1`), i.e. "supports dark text".
4. The token carries its own dual blur radii (36/500) and 42 floats.

`DockGlassPreset` now carries the two folder tokens and radii.
`DockGlassHost.applyMaterial` resolves the brightness on every (re)apply by
reading `WallpaperManager.getWallpaperColors(FLAG_SYSTEM).getColorHints() & 1`,
so the material follows a wallpaper change instead of being frozen at host
creation. `probe()` reports "not ready" while the resolved bit differs from the
one the live material was built from, which routes the launcher through the
existing `refresh()` path. `entry.dark` is retained only for the fallback tint
and diagnostics; it no longer selects the glass.

The regression test pins `Arrays.hashCode` `-616200191` (Medium_Thin_Low) and
`-1650047496` (Medium_Thin_High), the shared field groups, and the
wallpaper-branched refractive index and background field.

Open, unverified items: the Flutter `ImageFilter` sigma values and the HWUI
`setMiGlassBlurRadius` unit are **not** proven to be the same blur unit, so 36/500
is carried across unchanged and must be confirmed on-device. Matching parameters
alone does not establish pixel-identical rendering: the Dock is produced by the
same HWUI glass API but under different geometry and input than a folder icon, and
the whole chain still needs on-device visual confirmation.

