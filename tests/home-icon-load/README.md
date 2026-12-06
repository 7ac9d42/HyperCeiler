在仓库根目录运行 `python tests/home-icon-load/run.py`（JDK 17+）。真实 `IconTitleLoader` 和 `AppIconCache` 在宿主队列上执行：相同请求合并但不共享 Drawable，包替换或清空标签缓存后，旧任务不得回填或发布。这不是 Adapter 绑定或设备耗时测试。
