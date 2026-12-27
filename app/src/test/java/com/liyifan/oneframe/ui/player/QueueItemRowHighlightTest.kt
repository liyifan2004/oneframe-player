/*
[INPUT]: 依赖 JUnit 4、KotlinSourceScanner、domain（AppAccentId、AppThemeMode）、ui.player（QueueItemHighlight、resolveQueueItemHighlight、resolveQueueItemBackground、resolveQueueItemTitleColor）与 ui.theme（AppTransparent、appDesignPalette）
[OUTPUT]: 导出 QueueItemRowHighlightTest（3 模式 × 3 强调色下当前播放行取 accentSoft/accent、拖动抬升行取中性 surfaceSunken/textPrimary 且不取强调底、当前+拖动仍归当前档，并锁定 QueueItemRow 源码经共享规则决策，2 个用例）
[POS]: test/ui/player 的队列条目强调焦点单元测试。锁定同屏最多一个强调焦点：正在播放行保留强调，拖动抬升卡改中性抬升。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.theme.AppTransparent
import com.liyifan.oneframe.ui.theme.appDesignPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class QueueItemRowHighlightTest {
    private val mainJavaDir: File by lazy {
        val workingDir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        KotlinSourceScanner.resolveMainJavaDir(workingDir)
    }

    @Test
    fun current_row_keeps_accent_and_dragging_row_uses_neutral_lift_in_all_modes() {
        val modes = listOf(AppThemeMode.LIGHT, AppThemeMode.DARK, AppThemeMode.BLACK)
        modes.forEach { mode ->
            AppAccentId.entries.forEach { accent ->
                val palette = appDesignPalette(mode, accent)
                val current = resolveQueueItemHighlight(isCurrent = true, isDragging = false)
                val dragging = resolveQueueItemHighlight(isCurrent = false, isDragging = true)
                val none = resolveQueueItemHighlight(isCurrent = false, isDragging = false)
                val currentAndDragging = resolveQueueItemHighlight(isCurrent = true, isDragging = true)

                assertEquals("$mode/$accent 当前播放行应取 CURRENT 档", QueueItemHighlight.CURRENT, current)
                assertEquals("$mode/$accent 拖动抬升行应取 DRAGGING 档", QueueItemHighlight.DRAGGING, dragging)
                assertEquals("$mode/$accent 普通行应取 NONE 档", QueueItemHighlight.NONE, none)
                assertEquals("$mode/$accent 正在播放项被拖动时仍归 CURRENT 档", QueueItemHighlight.CURRENT, currentAndDragging)

                assertEquals(
                    "$mode/$accent 当前播放行背景取 accentSoft",
                    palette.accentSoft,
                    resolveQueueItemBackground(palette, current),
                )
                assertEquals(
                    "$mode/$accent 当前播放行标题取 accent",
                    palette.accent,
                    resolveQueueItemTitleColor(palette, current),
                )
                assertEquals(
                    "$mode/$accent 拖动抬升行背景取中性 surfaceSunken",
                    palette.surfaceSunken,
                    resolveQueueItemBackground(palette, dragging),
                )
                assertEquals(
                    "$mode/$accent 拖动抬升行标题保持 textPrimary",
                    palette.textPrimary,
                    resolveQueueItemTitleColor(palette, dragging),
                )
                assertNotEquals(
                    "$mode/$accent 拖动抬升行不得使用强调容器底",
                    palette.accentSoft,
                    resolveQueueItemBackground(palette, dragging),
                )
                assertNotEquals(
                    "$mode/$accent 同屏拖动行与当前行背景必须不同",
                    resolveQueueItemBackground(palette, current),
                    resolveQueueItemBackground(palette, dragging),
                )
                assertEquals(
                    "$mode/$accent 普通行背景透明",
                    AppTransparent,
                    resolveQueueItemBackground(palette, none),
                )
                assertEquals(
                    "$mode/$accent 普通行标题保持 textPrimary",
                    palette.textPrimary,
                    resolveQueueItemTitleColor(palette, none),
                )
            }
        }
    }

    @Test
    fun queue_item_row_uses_shared_highlight_resolution() {
        val file = File(mainJavaDir, "com/liyifan/oneframe/ui/player/QueueItemRow.kt")
        assertTrue("找不到 QueueItemRow.kt", file.isFile)
        val code = KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
        assertTrue(
            "QueueItemRow 必须经 resolveQueueItemHighlight 决出唯一强调档",
            code.contains("resolveQueueItemHighlight(isCurrent = isCurrent, isDragging = isDragging)") &&
                code.contains("resolveQueueItemBackground(palette, highlight)") &&
                code.contains("resolveQueueItemTitleColor(palette, highlight)"),
        )
        assertTrue(
            "QueueItemRow 不得再合并 isCurrent || isDragging 共用强调底",
            !code.contains("isCurrent || isDragging"),
        )
    }
}
