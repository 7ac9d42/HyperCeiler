<div align="center">

<img src="imgs/icon.webp" width="160" height="160" style="display: block; margin: 0 auto;" alt="icon" />

# HyperCeiler

[简体中文](README.md)&nbsp;&nbsp;|&nbsp;&nbsp;English

</div>

- This is a personal fork of [HyperCeiler](https://github.com/ReChronoRain/HyperCeiler) for **HyperOS 4 on Android 17 (API 37)**.
- Almost all changes in this fork are made through “vibe coding.” Human input is mostly limited to setting the direction and making selected decisions. If you plan to use it, review the code and build it yourself. This project does not publish releases or guarantee code quality. If you find a problem, an issue is always appreciated. ^_^

## What changes in this fork

1. Narrow the scope of the upstream project by removing support for platforms other than the target above.
2. Simplify the code and reduce runtime overhead.
3. Try out other ideas as they come up.

## Build and use

1. Follow the [local build guide (Chinese)](docs/refactor-guide.md#本地验证与产物) to build and install the APK, then complete the initial setup and permission checks.
2. Enable the module in LSPosed and select the target apps from the [recommended scope](library/libhook/src/main/resources/META-INF/xposed/scope.list). Enable the desired features and restart the target processes.

## Acknowledgments

Thank you to the [HyperCeiler](https://github.com/ReChronoRain/HyperCeiler) maintainers and all contributors whose work this fork builds on. Thanks also to the developers of LSPosed, DexKit and the other projects that provide the frameworks and tools used to run and develop the module. See the [source credits](docs/credits.md) for more projects and authors.

## Maintenance and licensing

This project is maintained for personal use. You are welcome to build it yourself or customize a fork under the applicable licenses. The project does not publish releases or provide technical support; users install and troubleshoot their own builds. Friendly discussion of the implementation and your experience using it is welcome.

The project uses the [GNU AGPL v3 or later](LICENSE). HyperCeiler and third-party authors retain their copyrights. When distributing builds, provide the corresponding source and check the terms for each component. The legal texts are available offline under **About → Licenses and copyright**.

[MIT notices and terms](MIT_License.md) · [Third-party notices](THIRD_PARTY_NOTICES.md) · [Native component notices](app/src/main/cpp/nativehook/THIRD_PARTY_NOTICES.md) · [Source acknowledgments](docs/credits.md)
