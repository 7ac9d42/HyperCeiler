# HyperCeiler 重构与独立维护指南

本仓库的 `main` 独立维护 HyperOS 4 的自用版本。按功能查找回归夹具与反例，见[回归索引](regression-index.md)；判断哪些行为暂不宜改、重审需要什么证据，见[范围台账](refactor-scope-audit.md)。

## 不可破坏的边界

- **兼容性**：本分支仅维护 HyperOS 4；以 pudding、liuqin 的 Android 17 样本为基线，`compileSdk`、`minSdk`、`targetSdk` 均为 37。Android 最低版本由包管理器判定，不设应用级 ROM 白名单，不再检测宿主 APK 是否被修改。保留安全模式、功能级宿主形状检查和失败回退；单个 ROM 缺类、空壳包或目录无显式引用，不足以退役功能。
- **自用分发**：不在应用内鉴定“官方签名”、比对自身 DEX 的固定 CRC，或用上游公告与验证码决定能否继续。日志导出不生成稳定设备令牌。保留 Android 的 APK 更新签名约束、设置 Provider 的签名级写权限及首次引导的本地同意。首页只显示工具状态，不恢复随机提示、日期主题或外部宣传。关于页在本地展示版权与许可证；向他人分发二进制之前，须提供本版完整对应源码并保留[第三方声明](../THIRD_PARTY_NOTICES.md)和[原生组件的版权与来源](../app/src/main/cpp/nativehook/THIRD_PARTY_NOTICES.md)，核对各组件的再分发条件。
- **跨端契约**：保留 HCS1、HCY1、HCL4 和 Weather HWS1 的 ABI 与 wire 协议；跨端核对调用者、版本、长度、偏移及拒绝响应。保留 generation、ticket、revision、deadline 的发布检查和热重载清理。
- **后台工作**：Provider 只响应实际需求，不恢复普通桌面的全局预取、固定周期查询或失败自续命。通知只标记失效；查询失败保留适用的 last-good 数据，但授权失败关闭。
- **最近任务与窗口**：状态栏授权同时依赖有效观察、当前 publication 和 Insets 判定，保留 Overview、焦点、可见性及锁屏约束。Binder 回调不为取场景获取 WMS 全局锁；Surface lease 以实际提交和回调退出为恢复依据，不用固定超时代替。
- **仓库自动化**：Actions 只提供手动运行的原生宿主测试，作业只读源码。版本、依赖升级与签名由维护者在本地管理。

## 怎样推进

1. 优先处理授权、协议、恢复和常驻开销，再看交互与冷路径。先查真实装载、调用方和回退；有可复现缺陷或明确收益才改生产代码，没有证据就记下重审条件。
2. 选最小改动：消除无消费者的工作，去掉同次回调的等价查询，或按资源所有者收束生命周期。明确缓存失效、异步发布和回退，不为局部问题另建共享框架。
3. 复用已有检查，只长期保留能捕捉独有且重要回归的用例（如授权、跨端协议、资源生命周期和失败恢复）。规则摸底、历史版本对照、源码变异和只在修改时需要的核对按需临时执行；宿主夹具不等于 ROM 命中、真机表现或性能证据。
4. 按独立逻辑单元核对暂存差异、运行相应检查并本地提交，格式 `<type>(<scope>): <简练中文描述>`。一次性命令、计数和通过记录留在提交中；长期文档只维护仍影响决策的边界和未决事项。

Dock 开关在监听注册后仍须补读；读取失败时保留原开关和恢复标记，下次恢复刷新，不重复注册。[宿主回归](../tests/safe-mode/run_native_gate.py)可复现旧版误关，不验证真机 JNI。

## 本地验证与产物

Android 升级序号由[应用构建配置](../app/build.gradle.kts)的 `appVersionCode` 管理：旧分支最后的计算值是 4955，独立主线从 4956 接续。每次发布新版本时递增一次；同一源码在完整仓库、浅克隆和源码归档中使用相同序号。覆盖安装仍需沿用同一签名。

[测试入口与工具路径](../tests/PORTABILITY.md)说明如何选择既有 JDK、SDK、NDK 和离线缓存。桌面日志的成功与未验证状态按[诊断口径](hook-diagnostics.md)解释；需单独构建 Weather 组件时参见[同版本构建说明](weather-companion.md)。先检查 runner 的命令与输出位置；Gradle 使用 `--offline`，调用 wrapper 前确认发行版已缓存。缺少输入就记录受阻，不联网补齐或修改签名与 SDK 配置求通过。

使用 WSL 的 `Arch` 发行版时（脚本会检查发行版名称），在仓库根目录运行离线构建与 lint：

```sh
bash tools/arch-build.sh --offline :app:assembleRelease :app:lintRelease
```

[构建入口](../tools/arch-build.sh)打印独立的 Linux 缓存目录；APK 在该目录的 `build/app/outputs/apk/release/`，lint 文本、HTML 和 XML 在 `build/app/reports/`。默认用 pacman Gradle，滚动更新后若不兼容，可用 `HC_GRADLE="$PWD/gradlew"` 运行同一命令回到已缓存的 Wrapper。Miuix 依赖使用版本目录固定的 `fan.miuix:*:1.0.13.0`。已有 Maven 格式制品可放在 `.gradle/hc-public-maven/`，也可用 `-Phc.miuixRepository=<仓库 URL>` 指向自己选用的仓库。首次在线准备时省略 `--offline`；日常构建使用已准备好的本地制品和 Gradle 缓存。`.gradle/android-user-home` 下的本地签名身份用于覆盖升级。

改动首次引导入口或清单合并规则时，从 **Release APK** 验证入口存在且不对外导出；状态迁移夹具不读取模块清单。将 `apk` 指向要验收的 APK，在 Arch 执行：

```sh
"$HOME/Android/Sdk/cmdline-tools/latest/bin/apkanalyzer" manifest print "$apk" | python -c '
import sys, xml.etree.ElementTree as ET
ns = "{http://schemas.android.com/apk/res/android}"
name = "com.sevtinge.hyperceiler.provision.activity.DefaultActivity"
flags = [a.get(ns + "exported") for a in ET.parse(sys.stdin).findall("application/activity") if a.get(ns + "name") == name]
sys.exit(0 if flags == ["false"] else f"{name}: exported={flags}")'
```

首次准备工具链与日常离线构建分开。仅当用户明确选择联网初始化时，由用户运行 `sudo pacman -Syu --needed jdk25-openjdk gradle cmake ninja android-tools`，并将 Google 的 Linux 命令行工具放在 `~/Android/Sdk/cmdline-tools/latest`。用户审阅许可后，用其中的 `bin/sdkmanager --sdk_root="$HOME/Android/Sdk" 'platforms;android-37.2' 'build-tools;37.0.0' 'ndk;30.0.16248370' 'platform-tools'` 准备 SDK。JDK 保持 25，不要求切换系统默认 Java；原生编译使用 pacman 的 CMake、Ninja，不复用 Windows NDK/SDK。

完整应用 lint 用 `:app:lintRelease`；规则和出错退出行为保持不变。AGP 9.5.3 的 SARIF 报告器在本项目中仍会越界，默认不生成 SARIF。升级后可用 `-Phyperceiler.lint.sarif=true` 再复核。

临时夹具和编译输出使用独立目录；签名、缓存和设备采集结果不纳入源码仓库。
