# OS4 底栏图标水平边距

在支持 ASan/UBSan 的 C++20 宿主上运行 `JAVA_HOME=/path/to/jdk python3 tests/dock-horizontal-margin/run.py`（JDK 21+）。不需要桌面镜像。

夹具调用实际布局回调，检查改变 Dock 水平边距不影响桌面布局，以及两侧图标位移的对称性。它还检查缓存往返和截断、非法 HCHM 尾部的拒绝、旧缓存缺少该值时回到中性值。JVM 部分从一次偏好快照生成 HCHM 尾部，并检查独立 HCS1 回复仍为 188 字节。

这些检查针对配置、协议和数值行为，不验证特定 ROM 的指令位置、RTL 画面或点击命中。
