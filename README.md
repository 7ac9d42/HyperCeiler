<div align="center">

<img src="imgs/icon.webp" width="160" height="160" style="display: block; margin: 0 auto;" alt="icon" />

# HyperCeiler

简体中文&nbsp;&nbsp;|&nbsp;&nbsp;[English](README_en-US.md)

</div>

- 本项目是上游项目 [HyperCeiler](https://github.com/ReChronoRain/HyperCeiler) 的自用修改版本，目标平台为 **HyperOS 4 / Android 17（API 37）**。
- 本项目几乎完全基于vibecoding改进，人类仅参与部分决策定夺和方向指引，定位自用；如需使用，请自行核验代码质量并编译，本项目不做release分发亦不对代码质量做出任何承诺；(但如果发现任何问题欢迎issue，非常感谢^_^)

## 主要改动方向

1. 精简原项目，去除目标平台以外的平台支持   
2. 精简代码逻辑，优化性能开销   
3. 其它灵机一动( ?

## 构建与使用

1. 按[本地构建指南](docs/refactor-guide.md#本地验证与产物)编译并安装 APK，完成首次引导与权限检查。
2. 在 LSPosed 中启用模块并选择[推荐作用域](library/libhook/src/main/resources/META-INF/xposed/scope.list)中的目标应用。启用所需功能后，重启目标进程。

## 致谢

感谢 [HyperCeiler](https://github.com/ReChronoRain/HyperCeiler) 的维护者和所有贡献者，本版本的修改建立在他们的工作之上。感谢 LSPosed、DexKit 等项目的开发者提供模块运行与开发所需的框架和工具。更多项目与作者见[来源记录](docs/credits.md)。

## 维护与许可

本项目面向个人使用，欢迎按许可自行编译或 fork 定制；本项目不进行release发版；使用者自编译版本由使用者自行安装和排障，本项目亦不提供技术支持；欢迎围绕技术实现与使用经验开展友好交流。

项目采用 [GNU AGPL v3 或更高版本](LICENSE)，保留 HyperCeiler 和第三方作者的版权。分发构建产物时，请提供对应源码并核对各组件条款。应用内「关于 → 许可证与版权」可离线查阅。

[MIT 署名与条款](MIT_License.md) · [第三方声明](THIRD_PARTY_NOTICES.md) · [原生组件声明](app/src/main/cpp/nativehook/THIRD_PARTY_NOTICES.md) · [来源记录](docs/credits.md)
