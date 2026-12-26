module: macrobenchmark/src/main/java/com/liyifan/oneframe/macrobenchmark/
level: L2
parent: ../../../../../../../../CLAUDE.md
members:
  BenchmarkTarget.kt: macrobenchmark 共享常量，目标包名 com.liyifan.oneframe、启动/滚动迭代次数、固定滑动参数与种子媒体库的 Music 目录、Bench 前缀、32 个种子文件夹
  BenchmarkLibrarySeed.kt: 首页滚动基准夹具，授予媒体读权限、向 MediaStore 写入 1 秒静音 WAV 种子媒体并驱动导入页选中导入 32 个种子文件夹（经 contentDescription 子节点的 checkable 父节点点击与判定勾选态），幂等并在结束前 force-stop 被测应用；失败时在异常信息附带动作轨迹与窗口层级 dump
  StartupBenchmark.kt: 冷启动基准用例，StartupTimingMetric 对比 CompilationMode.DEFAULT 与 None 的 timeToInitialDisplayMs/timeToFullDisplayMs
  ScrollBenchmark.kt: 首页滚动基准用例，先经 BenchmarkLibrarySeed 准备可滚动首页，再以 FrameTimingMetric 经 UiAutomator 固定次数上滑
protocol: 变更时更新此头部，然后检查 CLAUDE.md
