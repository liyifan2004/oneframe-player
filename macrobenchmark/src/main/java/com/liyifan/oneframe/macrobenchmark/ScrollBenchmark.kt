/*
[INPUT]: 依赖 androidx.benchmark.macro（CompilationMode、FrameTimingMetric、StartupMode）与 androidx.benchmark.macro.junit4.MacrobenchmarkRule、androidx.test.ext.junit.runners.AndroidJUnit4、androidx.test.platform.app.InstrumentationRegistry、androidx.test.uiautomator.UiDevice、JUnit4 与同包 BenchmarkTarget、BenchmarkLibrarySeed
[OUTPUT]: 导出 ScrollBenchmark 测试类，含 homeScroll 首页可滚动文件夹网格基准用例
[POS]: macrobenchmark 模块的滚动基准。measureRepeated 前由 BenchmarkLibrarySeed 幂等准备含种子文件夹的真实媒体库；每轮启动后等待首页显示种子文件夹，再经 UiAutomator 固定次数上滑，保证测量窗口内首页网格真实滚动并渲染帧，产出 FrameTimingMetric（frameDurationCpuMs / frameOverrunMs）。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.macrobenchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.benchmark.macro.StartupMode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScrollBenchmark {
    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun homeScroll() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        BenchmarkLibrarySeed.ensureSeeded(device)
        benchmarkRule.measureRepeated(
            packageName = BenchmarkTarget.PACKAGE_NAME,
            metrics = listOf(FrameTimingMetric()),
            compilationMode = CompilationMode.DEFAULT,
            iterations = BenchmarkTarget.SCROLL_ITERATIONS,
            startupMode = StartupMode.WARM,
            setupBlock = {
                startActivityAndWait()
                BenchmarkLibrarySeed.awaitSeededHome(device, BenchmarkTarget.UI_WAIT_TIMEOUT_MILLIS)
            },
        ) {
            val centerX = device.displayWidth / 2
            val startY = (device.displayHeight * 0.72).toInt()
            val endY = (device.displayHeight * 0.30).toInt()
            repeat(BenchmarkTarget.SCROLL_SWIPE_COUNT) {
                device.swipe(centerX, startY, centerX, endY, BenchmarkTarget.SWIPE_STEPS)
            }
        }
    }
}
