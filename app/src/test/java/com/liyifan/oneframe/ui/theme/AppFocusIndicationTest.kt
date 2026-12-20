/*
[INPUT]: 依赖 JUnit 4、Compose foundation.interaction.MutableInteractionSource、Compose ui.graphics.Color、Compose ui.unit.dp 与 ui.theme（AppFocusDefaults、AppFocusIndication）
[OUTPUT]: 导出 AppFocusIndicationTest（动态提供者构造的实例按提供者引用与参数判等、固定颜色次构造器可建节点，2 个用例）
[POS]: test/ui/theme 的焦点指示工厂契约单测。AppFocusIndication 的相等性决定 remember 是否复用同一实例（跨主题动画不重建节点），本测试锁住判等规则与节点创建
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Test

class AppFocusIndicationTest {
    @Test
    fun equality_compares_provider_references_and_parameters() {
        val accent = { Color.Red }
        val onAccent = { Color.White }
        val enhanced = { false }
        val first = AppFocusIndication(
            accentColor = accent,
            onAccentColor = onAccent,
            cornerRadius = 8.dp,
            strokeWidth = 2.dp,
            drawPressOverlay = true,
            enhancedForTv = enhanced,
        )
        val second = AppFocusIndication(
            accentColor = accent,
            onAccentColor = onAccent,
            cornerRadius = 8.dp,
            strokeWidth = 2.dp,
            drawPressOverlay = true,
            enhancedForTv = enhanced,
        )
        assertEquals(first, second)
        assertEquals(first.hashCode(), second.hashCode())
        assertEquals(first, first)
        assertNotSame(first, second)
        assertNotEquals(
            first,
            AppFocusIndication(
                accentColor = { Color.Red },
                onAccentColor = onAccent,
                cornerRadius = 8.dp,
                strokeWidth = 2.dp,
                drawPressOverlay = true,
                enhancedForTv = enhanced,
            ),
        )
        assertNotEquals(
            first,
            AppFocusIndication(
                accentColor = accent,
                onAccentColor = onAccent,
                cornerRadius = 8.dp,
                strokeWidth = 2.dp,
                drawPressOverlay = false,
                enhancedForTv = enhanced,
            ),
        )
        assertNotEquals(first, null as AppFocusIndication?)
        assertFalse(first.equals("AppFocusIndication"))
    }

    @Test
    fun fixed_color_constructor_creates_a_node_for_an_interaction_source() {
        val indication = AppFocusIndication(
            accentColor = Color.Red,
            onAccentColor = Color.White,
            cornerRadius = 0.dp,
            drawPressOverlay = false,
            enhancedForTv = true,
        )
        assertEquals(indication, indication)
        assertEquals(indication.hashCode(), indication.hashCode())
        assertNotNull(indication.create(MutableInteractionSource()))
        // 两个构造器的默认参数分支：都不传圆角、描边、按压覆盖层与 TV 增强。
        assertNotNull(AppFocusIndication(accentColor = { Color.Red }, onAccentColor = { Color.White }))
        assertNotNull(AppFocusIndication(accentColor = Color.Red, onAccentColor = Color.White))
    }
}
