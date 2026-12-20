/*
[INPUT]: 依赖 JUnit 4 与 ui.theme（AppCard、AppSettingsLayout、AppSpacing、Spacing）
[OUTPUT]: 导出 ComponentTokensTest（卡片与设置行令牌与间距阶梯同源且大小关系成立，1 个用例）
[POS]: test/ui/theme 的组件令牌同源门禁。卡片内边距与设置入口行尺寸必须来自间距阶梯而不是散落数值，本测试锁住同源关系
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComponentTokensTest {
    @Test
    fun card_and_settings_row_tokens_come_from_the_spacing_scale() {
        assertEquals(AppSpacing.cardPadding, AppCard.padding)
        assertEquals(AppSpacing.cardPaddingCompact, AppCard.paddingDense)
        assertEquals(Spacing.s16, AppCard.rowPaddingHorizontal)
        assertEquals(Spacing.s12, AppCard.rowPaddingVertical)
        assertTrue("紧凑内边距必须小于常规内边距", AppCard.paddingDense < AppCard.padding)
        assertEquals(Spacing.s16, AppSettingsLayout.menuRowPaddingHorizontal)
        assertEquals(Spacing.s12, AppSettingsLayout.menuRowPaddingVertical)
        assertTrue("入口行最小高度必须大于行内边距之和", AppSettingsLayout.menuRowMinHeight > AppSettingsLayout.menuRowPaddingVertical * 2)
    }
}
