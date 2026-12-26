/*
[INPUT]: 无外部依赖；仅声明 Macrobenchmark 共享常量
[OUTPUT]: 导出 BenchmarkTarget（PACKAGE_NAME、STARTUP_ITERATIONS、SCROLL_ITERATIONS、SCROLL_SWIPE_COUNT、SWIPE_STEPS、UI_WAIT_TIMEOUT_MILLIS，以及种子媒体库的 SEED_MEDIA_DIRECTORY、SEED_FOLDER_PREFIX、SEED_FOLDER_COUNT、SEED_FILE_NAME）
[POS]: macrobenchmark 模块的共享配置常量。StartupBenchmark 与 ScrollBenchmark 共用目标包名、迭代次数与固定滑动次数；BenchmarkLibrarySeed 与 ScrollBenchmark 共用首页种子媒体库目录、文件夹命名与数量，避免魔法数字散落。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.macrobenchmark

internal object BenchmarkTarget {
    /** 被测应用（:app 的 benchmark 变体）applicationId。 */
    const val PACKAGE_NAME: String = "com.liyifan.oneframe"

    const val STARTUP_ITERATIONS: Int = 5
    const val SCROLL_ITERATIONS: Int = 5
    const val SCROLL_SWIPE_COUNT: Int = 5
    const val SWIPE_STEPS: Int = 30
    const val UI_WAIT_TIMEOUT_MILLIS: Long = 30_000L

    /** 滚动基准种子媒体所在 MediaStore 媒体目录（建立「媒体目录/种子文件夹」两级结构）。 */
    const val SEED_MEDIA_DIRECTORY: String = "Music"
    const val SEED_FOLDER_PREFIX: String = "Bench"
    /** 种子文件夹数量：2 列网格在手机视口下需足够行数，使固定 5 次上滑全程有内容可滚。 */
    const val SEED_FOLDER_COUNT: Int = 32
    const val SEED_FILE_NAME: String = "clip.wav"
}
