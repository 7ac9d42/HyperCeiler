# 截屏隐藏状态栏收尾恢复回归

Run `python tests/hide-statusbar-screenshot/run.py` with JDK 25. Set
`JAVA_HOME` to its installation directory, or use the configured build cache as
described in [PORTABILITY.md](../PORTABILITY.md).

测试把规则的真实源码和最小 android / androidx / libhook stub 一起编译后在宿主机执行，
不需要设备、也不需要完整 Gradle 依赖。

Coverage:

- 只注册一次时开始隐藏、结束恢复（`view` 可见性 + 窗口 alpha 0 → 1）；
- 上游重复 `initHook` 时同一个状态栏 view 只注册一个 receiver；
- 热重载后旧 receiver 与新 receiver 同时盯着同一个 view 时，收尾只恢复一次
  （旧实现在这里会把状态栏重新隐藏）；
- 状态栏 view 被重建后新旧 view 都会被恢复；
- 重复开始广播不会把 INVISIBLE 记成恢复值；
- 没有开始广播的结束广播不会强行显示状态栏；
- 隐藏前就已不可见时恢复成 INVISIBLE（保留上游“记住隐藏前可见性”的语义）；
- 截屏期间窗口 Surface 被重建时，收尾不会留下 0 alpha；
- SDK 37 冷启动只挂接 `MiuiPhoneStatusBarView#onAttachedToWindow`，以无参后置回调验证 receiver 注册、隐藏和恢复。

本入口只覆盖 SystemUI 接收端，不执行真实截屏、Android 广播或设备渲染。
