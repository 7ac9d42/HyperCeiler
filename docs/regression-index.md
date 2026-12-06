# 回归索引

修改一条路径时，先找对应的反例和夹具，再看[范围台账](refactor-scope-audit.md)中哪些行为还缺设备证据。这里列的是仍保留的检查，不是历史覆盖率清单。宿主断言不能换算成真机功耗或帧时间。[运行环境与外部输入](../tests/PORTABILITY.md)单独维护。

## 数据发布与恢复

| 改动位置 | 不能退化的行为与检查入口 |
| --- | --- |
| 设置与作用域 | [授权排序](../tests/scope-order/run.py)只提交用户实际改动，不把打开页面时的未知状态视为未授权。[备份恢复](../tests/backup-restore/run.py)只导入一次；[相机与小爱视觉](../tests/camera-capability/check.py)遇到未知宿主版本不清键。 |
| 框架服务与偏好镜像 | [事务夹具](../tests/framework-status-transaction/README.md)区分本地值、句柄缓存与远端后端：旧服务死亡不撤新绑定（R00），当前绑定提交失败时，同态重试也要补写授权位（R01）。本地成功仍通知，Hook 读无锁。宿主强制交回同一历史句柄（A→B→原 A）可复现分歧；真实服务是否会复用旧句柄仍待核实。 |
| 日志清空 | [清空夹具](../tests/log-clear-refresh/run.py)覆盖两个容易漏掉的顺序：第一次删库成功、第二次失败时，页面重查但不复采，只提示最后一次结果；两个活跃窗口无论谁先观察，最多共享一次采集，标签与各自页面一致。无已建页不采集；普通下拉不被合并。 |
| 首次启动 | [引导状态](../tests/provision/run.py)区分旧完成标记、显式同意和旧页面位置；拒绝或重置后，过期页面不能重新启用 Hook。[首页壳初始化](../tests/app-startup/run_shell.py)验证失败后按需重试、成功后复用，不调用真实 `su`。 |
| 搜索、崩溃恢复 | [搜索](../tests/search-route/run.py)覆盖 XML 子页和完整索引发布。[崩溃记录](../tests/app-crash/run_store.py)限制体积，写记录失败也要[转交原异常](../tests/app-crash/run_handler.py)。 |
| Hook 装载与退出 | [手动安全模式](../tests/safe-mode/verify.py)写入失败或回读不符时不改偏好；[原生装载门控](../tests/safe-mode/run_native_gate.py)不可读时阻止加载；[DexKit 缓存](../tests/dexkit-cache/run.py)只发布完整解析结果。[扫描会话](../tests/dexkit-session/run.py)和[线程池](../tests/thread-pool-retirement/run.py)以任务实际退出为准；取消或等待超时不等于 JNI 已退出。[注册表](../tests/hook-processor/run.py)用增改删序列对照全量编译。 |

## 生命周期、协议与几何

| 路径 | 保留的反例与入口 |
| --- | --- |
| SystemUI | [网速采样](../tests/network-speed-sampling/run.py)的时间和字节基线随同一采样推进，重连、计数口径或接口集合变化时重建基线；[手势回调](../tests/home-extra-gestures/verify.py)不能把窗口归属跨事件缓存。电池详情在广播注册失败或热重载后的恢复、以及空闲功耗，须在目标系统验证，不再维护虚拟一分钟的 A/B 计数。 |
| 桌面与 Dock | [HCS1 回包](../tests/home-startup-snapshot/CombinedSnapshotTest.java)与[普通布局请求](../tests/home-startup-snapshot/OrdinaryLayoutReuseTest.java)分别检查调用方、快照和租约边界；[Dock 恢复](../tests/dock-frame-watchdog/run.py)不能跨代执行。[几何状态](../tests/dock-style-refresh/run_geometry_cursor.py)须来自同一偏好快照；[原生几何](../tests/home-layout-native/run_geometry.py)另验克隆网格、过期布局和部分写入回滚。 |
| 原生映像与天气 | [监视循环](../tests/hook-diagnostics/sampler.py)在漏通知后仍要限时发现目标；[双库选择](../tests/home-image-inventory/run.py)不放宽映像归属。天气 [HWS1](../tests/weather-native-snapshot/run.py)用当前 Java 写端产生数据交给 C++ 解码；[原生运行时](../tests/weather-runtime/run.py)验证迟到回包和资源释放。 |
| 模块界面与媒体 | [图标加载](../tests/home-icon-load/run.py)检查同键在途请求与跨代隔离；[语言检查](../tests/app-languages/run.py)验证中英文选择、旧偏好迁移与跟随系统。[封面](../tests/os4-custom-background-drawable/run_host.py)、[环境光边界](../tests/os4-ambient-drawable/run_host.py)和[待布局尺寸](../tests/os4-ambient-light/run.py)是宿主几何检查，不验证 Android 像素。 |

偏好初始化还有一处覆盖缺口：入口首次读取失败后的目标回调重试，以及偏好就绪后的 Home JNI 恢复。旧夹具假定偏好未就绪时已加载，与当前延迟加载约定不符，已撤下；其他授权和通知用例不能替它证明这条链路。

## 移植规则的行为边界

时钟判断（`d49fe6f91`）和三项媒体几何调整（`6606d1d50`、`1dced2071`、`86093c729`）来自原项目的局部修复，不代表整套规则均适用。手势清理、磁贴圆角等仍受[宿主证据限制](refactor-scope-audit.md)。

| 来源 | 本分支的验收边界 |
| --- | --- |
| 短信 `53c4e01fe`、`f60b8484d` | 只处理已有自动复制开关下的明确复制动作；普通正文、已读和删除动作不复制，调试日志不含验证码。 |
| 首页／关于页 | 普通首页不读取搜索历史或创建标签。关于页不再展示动态版本卡，也不为展示读取私有设备名；已退役的展示卡夹具不算作当前回归。 |
| 状态栏时钟、悬浮通知（`955c66201`） | 同一视图字号被重置后才补写；[悬浮延迟任务](../tests/heads-up-expand/run.py)不可跨通知或用户操作执行，读不到必要状态不点击。普通通知的原展开规则不因此扩大。 |
