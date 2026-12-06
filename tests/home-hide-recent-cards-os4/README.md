# OS4 最近任务卡片筛选

在仓库根运行 `JAVA_HOME=/path/to/jdk python3 tests/home-hide-recent-cards-os4/run.py`。需要 JDK 21+ 及本地 Gradle 缓存中的 EzHookTool 1.3.0、libxposed API 102、Kotlin stdlib 2.5.0；夹具不下载依赖或操作设备。

回归编译实际 Provider、分组筛选器和 SystemUI Hook，替代 Android 服务与 Hook 安装边界。它检查：

- 只有桌面的授权查询成功后才筛选；未知形状、其他调用方和原始异常保持原行为。分屏任务按整组筛选，不改变保留项顺序或原数组。
- 未改动的整数参数走原始 `proceed`，不重新装箱并替换参数。
- 没有请求或订阅时不查 Provider；设置变化使旧读取失效，Provider 故障可恢复，热查询无额外 I/O。
- 注销、Binder 死亡、重连和热重载不会留下重复监听或让已退役的观察者发布。

这些是宿主边界检查，不是对实际设备的分屏、工作资料或视觉效果验收。
