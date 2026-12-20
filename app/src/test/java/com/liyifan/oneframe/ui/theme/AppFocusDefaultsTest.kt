/*
[INPUT]: 依赖 JUnit 4；依赖 ui.theme 的 AppFocusDefaults、AppShapes、AppComponentTokens、AppRadii 与 ui.graphics（RectangleShape、RoundedCornerShape）、unit.dp
[OUTPUT]: 导出 AppFocusDefaultsTest（焦点环圆角随 shapes.extraSmall/small/medium/large/extraLarge 对齐对应半径 8/12/18/24/24，RectangleShape 推导 0dp，未匹配形状回退默认 12dp，AppShapes 与 AppRadii / AppComponentTokens 圆角 token 同源）
[POS]: ui/theme 焦点环圆角推导与形状 token 单测。锁定 AppTextButton/AppPrimaryButton/AppSecondaryButton/AppClickableSurface/AppDropdownMenu/ChoiceChip/BreadcrumbBar 使用形状圆角对齐焦点环时的映射规则与新 AppRadii 阶梯一致。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class AppFocusDefaultsTest {
    @Test
    fun cornerRadiusFor_maps_material_shapes_to_theme_tokens() {
        assertEquals(
            AppComponentTokens.ShapeCornerRadiusExtraSmall,
            AppFocusDefaults.cornerRadiusFor(AppShapes.extraSmall, AppShapes),
        )
        assertEquals(
            AppComponentTokens.ShapeCornerRadiusSmall,
            AppFocusDefaults.cornerRadiusFor(AppShapes.small, AppShapes),
        )
        assertEquals(
            AppComponentTokens.ShapeCornerRadiusMedium,
            AppFocusDefaults.cornerRadiusFor(AppShapes.medium, AppShapes),
        )
        assertEquals(
            AppComponentTokens.ShapeCornerRadiusLarge,
            AppFocusDefaults.cornerRadiusFor(AppShapes.large, AppShapes),
        )
        assertEquals(
            AppComponentTokens.ShapeCornerRadiusExtraLarge,
            AppFocusDefaults.cornerRadiusFor(AppShapes.extraLarge, AppShapes),
        )
    }

    @Test
    fun cornerRadiusFor_falls_back_to_default_for_unknown_shapes() {
        assertEquals(
            AppFocusDefaults.CornerRadius,
            AppFocusDefaults.cornerRadiusFor(RoundedCornerShape(3.dp), AppShapes),
        )
    }

    @Test
    fun cornerRadiusFor_rectangle_shape_uses_zero_radius() {
        assertEquals(
            0.dp,
            AppFocusDefaults.cornerRadiusFor(RectangleShape, AppShapes),
        )
    }

    @Test
    fun app_radii_and_shapes_share_the_new_radius_ladder() {
        assertEquals(8.dp, AppRadii.small)
        assertEquals(12.dp, AppRadii.control)
        assertEquals(16.dp, AppRadii.card)
        assertEquals(24.dp, AppRadii.sheet)
        assertEquals(RoundedCornerShape(8.dp), AppShapes.extraSmall)
        assertEquals(RoundedCornerShape(12.dp), AppShapes.small)
        assertEquals(RoundedCornerShape(16.dp), AppShapes.medium)
        assertEquals(RoundedCornerShape(24.dp), AppShapes.large)
        assertEquals(RoundedCornerShape(24.dp), AppShapes.extraLarge)
        assertEquals(AppRadii.small, AppComponentTokens.ShapeCornerRadiusExtraSmall)
        assertEquals(AppRadii.control, AppComponentTokens.ShapeCornerRadiusSmall)
        assertEquals(AppRadii.card, AppComponentTokens.ShapeCornerRadiusMedium)
        assertEquals(AppRadii.sheet, AppComponentTokens.ShapeCornerRadiusLarge)
        assertEquals(AppRadii.sheet, AppComponentTokens.ShapeCornerRadiusExtraLarge)
        assertEquals(AppComponentTokens.ShapeCornerRadiusSmall, AppComponentTokens.ButtonCornerRadius)
        assertEquals(AppComponentTokens.ShapeCornerRadiusSmall, AppFocusDefaults.CornerRadius)
        assertEquals("AppRadii.pill 必须为全圆角", CircleShape, AppRadii.pill)
    }
}
