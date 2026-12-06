# Weather companion: local build

[`tools/build_hyos_companion.py`](../tools/build_hyos_companion.py) builds
and stages only the Weather companion (`HYPERCEILER_HYOS_WEATHER_ONLY=ON`).
Build the APK and companion from the same revision: the on-demand Weather
bridge can return an unavailable first reply, which older companions do not
retry before deciding whether to install their startup hooks.

The source tree includes the unmodified [Zygisk Next API header](../app/src/main/cpp/nativehook/zygisk_next_api.h) from [LSPosed/ZygiskNext at commit `22fe3208`](https://github.com/LSPosed/ZygiskNext/blob/22fe320814656e7b44715b5f32c967ceb51cda08/zygisk_next_api.h). The script checks its SHA-256 (`957922aeec1bb31091cc37dca29267b7fa41e4e109f679af1526ee4c5e4325c8`) before compiling. Neither the APK nor the staged Weather companion contains the header as a source file. See the [native third-party notices](../app/src/main/cpp/nativehook/THIRD_PARTY_NOTICES.md) for attribution and scope.
The reviewed toolchain is NDK 28.2.13676358 and CMake 3.22.1, with Ninja.
The default NDK host tag is `linux-x86_64`; use `--ndk-host-tag` if the NDK
uses a different host directory. From the repository root, use a fresh build
directory and unused staging and report paths:

```sh
python3 tools/build_hyos_companion.py \
  --source-dir . --build-dir /tmp/hc-weather-build \
  --sdk app/src/main/cpp/nativehook --ndk /path/to/android-ndk \
  --cmake /path/to/cmake --ninja /path/to/ninja \
  --stage /tmp/hc-weather-stage --label test15 \
  --report /tmp/hc-weather-build-report.json
```

The script stages the library, installer metadata and notices without
installing anything. The label is packaging metadata; record the exact Git
commit used. A staged build does not verify installation or device behavior.

## Scope and provenance

The APK contains its own Home native code; there is no separate Home companion to build. Keep the HCY1/HCS1 replies for existing clients. The original popsicle draft targeted one reviewed OTA, not all HyperOS 4 images. Its generated guard tables include target-specific signatures and instruction fragments derived from that OTA, not newly authored OEM code. For example, the [Weather guard table](../app/src/main/cpp/targets/weather/weather_guard.generated.h) records the source image digest and the expected bytes; do not reuse the table as evidence for a different build.
