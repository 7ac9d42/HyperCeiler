# 框架授权事务

运行 `python tests/framework-status-transaction/run.py`（本地 JDK 21+）。夹具执行当前 `Application` 的绑定和死亡回调、`FrameworkStatusManager`、`PrefsBridge` 和 `FrameworkHookGate`。

- R00：绑定 B 后到达的 A 死亡事件不能解除 B 的授权、作用域或镜像；B 自身死亡才应清理。
- R01：本地、App 所持远端句柄的缓存和服务后端分别观察。授权或撤权在缓存更新后传输失败，同态重试也要把授权位与元数据写入同一个 Editor；健康状态不重复写授权位。
- 本地提交失败不发布远端更新和通知；远端失败不掩盖本地成功。并发写入或换绑不应复活旧快照，通知不能阻塞另一个线程解绑。

存储和服务由宿主替身提供；这些断言不保证跨存储原子提交、Android 磁盘持久性或真机 Binder 送达。
