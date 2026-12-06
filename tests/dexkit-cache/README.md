# DexKit 缓存解析回归（N02）

从仓库根目录执行 `python tests/dexkit-cache/run.py`。需要 Python 3、JDK（`JAVA_HOME` 或 `PATH`），以及本地 DexKit 2.3.0 AAR 和 Kotlin 2.5.0 编译器（`KOTLIN_HOME` 或 `GRADLE_USER_HOME` 指向已有缓存）。不调用 Gradle，不联网，不连接设备。

夹具编译生产 `DexKitCacheManager`、`JsonFileCache` 和两个查询接口，使用 DexKit 本身的描述符解析、反射包装及结果类型。只替换 Android 服务、JNI 查询调度及反射补查、JSON 文件 I/O；原样执行实际缓存的内存映射、写队列和加锁逻辑。

覆盖单值和列表同名时只失效对应类型、只查一次、有效命中不进原生桥、失败结果不发布、空列表和列表顺序、缓存损坏与反射异常的边界、并发替换（含相同描述符重新写入）和会话重新使用同一进程缓存但按当前 ClassLoader 解析。不验证 Android JSON 文件 I/O、跨进程写入或原生桥真正关闭的时序（N03）。
