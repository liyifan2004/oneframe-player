/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner、domain（AppThemeMode、AppAccentId）与主源码 ui.theme（shouldAnimateThemeColors、appDesignPalette、toLegacyAppColors）；读取 ui/theme/Theme.kt
[OUTPUT]: 导出 ThemeTransitionPolicyTest（浅深同侧主题切换才启用颜色动画、跨明暗切换立即 snap 的纯规则测试；Theme 逐字段经 animateColorAsState + Motion.shortSpring<Color>() 过渡且不含 tween/MotionDuration/MotionEasing/updateTransition，并保留非快照持有器与 SideEffect 更新、不写快照状态回写触发二次重组的源码门禁，2 个用例）
[POS]: test/ui/theme 的主题切换过渡门禁。锁定跨明暗切换立即 snap，并防止上一目标色以快照状态在组合期读取、SideEffect 写回导致整棵主题子树二次重组。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ThemeTransitionPolicyTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }
    private val themeSource: String by lazy {
        val file = File(mainJavaDir, "com/liyifan/oneframe/ui/theme/Theme.kt")
        assertTrue("找不到 Theme.kt", file.isFile)
        KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    @Test
    fun same_side_themes_animate_but_light_dark_switch_snaps() {
        val zincLight = appDesignPalette(AppThemeMode.LIGHT, AppAccentId.AMBER)
            .toLegacyAppColors(isLight = true)
        val paperLight = appDesignPalette(AppThemeMode.LIGHT, AppAccentId.BERRY)
            .toLegacyAppColors(isLight = true)
        val zincDark = appDesignPalette(AppThemeMode.DARK, AppAccentId.AMBER)
            .toLegacyAppColors(isLight = false)
        val inkDark = appDesignPalette(AppThemeMode.DARK, AppAccentId.BERRY)
            .toLegacyAppColors(isLight = false)

        assertTrue(shouldAnimateThemeColors(zincLight, paperLight))
        assertTrue(shouldAnimateThemeColors(paperLight, zincLight))
        assertTrue(shouldAnimateThemeColors(zincDark, inkDark))
        assertTrue(shouldAnimateThemeColors(inkDark, zincDark))
        assertTrue(shouldAnimateThemeColors(zincLight, zincLight))

        assertFalse(shouldAnimateThemeColors(zincLight, zincDark))
        assertFalse(shouldAnimateThemeColors(inkDark, paperLight))
        assertFalse(
            "高对比调色板跨明暗仍须立即 snap",
            shouldAnimateThemeColors(zincLight.withHighContrast(true), zincDark.withHighContrast(true)),
        )
        assertTrue(
            "高对比调色板同明暗侧仍启用动画",
            shouldAnimateThemeColors(zincLight.withHighContrast(true), paperLight.withHighContrast(false)),
        )
    }

    @Test
    fun previous_target_colors_use_non_snapshot_holder_updated_in_side_effect() {
        assertTrue(
            "上一目标色必须保存在普通持有器而非快照状态中",
            themeSource.contains("private class PreviousTargetColorsHolder(initial: AppColors)") &&
                themeSource.contains("val previousTargetColors = remember { PreviousTargetColorsHolder(targetColors) }"),
        )
        assertTrue(
            "动画判定必须经纯规则计算并在 SideEffect 更新持有器",
            themeSource.contains("val animateColors = shouldAnimateThemeColors(previousTargetColors.value, targetColors)") &&
                themeSource.contains("SideEffect { previousTargetColors.value = targetColors }"),
        )
        assertFalse(
            "组合期不得以 mutableStateOf 持有上一目标色或读取其快照值",
            themeSource.contains("mutableStateOf(targetColors)") ||
                themeSource.contains("previousTargetColors.value.isLight"),
        )
        assertTrue(
            "颜色动画必须使用 animateColorAsState 与 Motion.shortSpring<Color>() 过渡规格且不再使用 tween/legacy 动效",
            themeSource.contains("animateColorAsState(") &&
                themeSource.contains("Motion.shortSpring<Color>()") &&
                !themeSource.contains("tween(") &&
                !themeSource.contains("MotionDuration") &&
                !themeSource.contains("MotionEasing") &&
                !themeSource.contains("updateTransition("),
        )
    }
}
