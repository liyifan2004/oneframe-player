/*
[INPUT]: 依赖 JUnit 4、android.content.res.Configuration、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 ui.components.resolveTelevisionUi；读取 ui/components、ui/settings/SettingsComponents.kt 与 ui/theme 源码
[OUTPUT]: 导出 ComponentRound11GateTest（AppAlertDialog 安全归还/弹窗内首焦兜底/标题 heading 与 AppDialogTitle、AppAlertDialog 默认形状与语义色 token、AppSnackbarHost 消息 Text 独立 polite liveRegion 与 AppTextButton 操作、ChoiceChip 禁用态、HighlightedText 无内联字重、InputDeviceFocus 输入模式不重跑首焦与 LaunchedEffect 仅 isReady/key 为键、TV 判定仅按 UI 模式/Leanback/电视特性、MediaStatusIndicators 添加入口使用 AppIcons.Add、AppWindowInsets TV 过扫描、SettingsComponents 禁用外观与等高与图标尺寸，10 个用例）
[POS]: test/ui/components 的组件交互与无障碍源码门禁。锁定弹窗焦点安全、Snackbar 独立消息播报与焦点环、芯片禁用外观、高亮字重基线、输入模式翻转首焦、TV 设备分类、标签添加入口图标、TV 弹层过扫描与设置图标卡外观。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.content.res.Configuration
import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ComponentRound11GateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String {
        val file = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    @Test
    fun alert_dialog_preserves_parent_focus_and_uses_dialog_focus_manager_with_heading_title() {
        val dialog = codeOf("ui/components/AppAlertDialog.kt")
        assertTrue(
            "未提供 returnFocusRequester 时不得调用 restoreFocusOrFallback/moveFocus，仅显式目标归还",
            dialog.contains("if (currentReturnFocusRequester != null)") &&
                dialog.contains("focusManager.restoreFocusOrFallback(currentReturnFocusRequester)"),
        )
        assertTrue(
            "弹窗初始焦点兜底必须使用弹窗窗口自身的 LocalFocusManager",
            dialog.contains("val focusManager = LocalFocusManager.current") &&
                dialog.contains("dialogFocusManager.moveFocusOrClear()") &&
                dialog.contains("focusManager.moveFocusOrClear()"),
        )
        assertTrue(
            "标准 title 槽必须包裹合并 heading 语义节点且不重复",
            dialog.contains("val renderedTitle: (@Composable () -> Unit)? = if (titleContent != null)") &&
                dialog.contains("Modifier.semantics(mergeDescendants = true) { heading() }") &&
                dialog.contains("renderedTitle()"),
        )
        assertTrue(
            "已删除死代码 AppDialogTitle，标题排版由标准 title 槽统一提供 heading 语义",
            !dialog.contains("fun AppDialogTitle("),
        )
    }

    @Test
    fun app_alert_dialog_defaults_use_shape_token_and_semantic_colors() {
        val dialog = codeOf("ui/components/AppAlertDialog.kt")
        assertTrue(
            "AppAlertDialog 默认形状必须取 radiusCard（MaterialTheme.shapes.medium 18dp）",
            dialog.contains("shape: Shape = AppShapeCard"),
        )
        assertTrue(
            "默认容器/标题/正文/图标配色必须取 appDesignPalette 语义 token",
            dialog.contains("containerColor: Color = appDesignPalette.surface") &&
                dialog.contains("iconContentColor: Color = appDesignPalette.textSecondary") &&
                dialog.contains("titleContentColor: Color = appDesignPalette.textPrimary") &&
                dialog.contains("textContentColor: Color = appDesignPalette.textSecondary") &&
                dialog.contains("contentColor: Color = appDesignPalette.textSecondary"),
        )
        val withoutM3Appearance = !dialog.contains("import androidx.compose.material3.AlertDialog") &&
            !dialog.contains("AlertDialogDefaults")
        assertTrue("对话框必须去 Material3 AlertDialog 外观", withoutM3Appearance)
        assertTrue("对话框必须经自建 Dialog 与 palette.scrim 遮罩自绘 24dp 内边距", dialog.contains("palette.scrim") && dialog.contains(".padding(Spacing.s24)"))
        assertTrue("对话框按钮必须右对齐并保持 8dp 间距", dialog.contains("Arrangement.End") && dialog.contains("AppSpacing.controlGap"))
        assertTrue(
            "显式形状与容器色必须透传给 Surface",
            dialog.contains("shape = shape,") && dialog.contains("color = containerColor,"),
        )
        assertTrue(
            "显式内容色必须透传给各语义色槽",
            dialog.contains("contentColor = contentColor,") &&
                dialog.contains("LocalContentColor provides titleContentColor") &&
                dialog.contains("LocalContentColor provides textContentColor") &&
                dialog.contains("LocalContentColor provides iconContentColor"),
        )
    }

    @Test
    fun snackbar_host_announces_and_uses_focus_ring_action_button() {
        val snackbar = codeOf("ui/components/AppSnackbarHost.kt")
        assertTrue(
            "仅消息 Text 节点声明 polite liveRegion 播报撤销/导入，不得合并 Snackbar 操作与关闭按钮",
            snackbar.contains("liveRegion = LiveRegionMode.Polite") &&
                !snackbar.contains("mergeDescendants = true"),
        )
        assertTrue(
            "Snackbar 操作与关闭按钮必须使用带焦点环的 AppTextButton 与 AppFocusIconButton",
            snackbar.contains("AppTextButton(") &&
                snackbar.contains("AppFocusIconButton(") &&
                snackbar.contains("appDesignPalette") &&
                snackbar.contains("palette.accent") &&
                snackbar.contains("palette.borderHairline"),
        )
        assertFalse(
            "不得继续使用 Material3 Snackbar(snackbarData = data) 默认无焦点环按钮",
            snackbar.contains("snackbarData = data"),
        )
        assertFalse(
            "不得继续使用 Material3 反色 Snackbar 外观 token",
            snackbar.contains("inverseSurface") || snackbar.contains("inversePrimary"),
        )
    }

    @Test
    fun choice_chip_exposes_enabled_state_with_distinct_disabled_colors() {
        val chip = codeOf("ui/components/ChoiceChip.kt")
        assertTrue(
            "ChoiceChip 两个重载都必须支持 enabled 参数并透传",
            Regex("""enabled: Boolean = true""").findAll(chip).count() >= 2 &&
                chip.contains("enabled = enabled"),
        )
        assertTrue(
            "禁用态必须切换 surfaceSunken 底、borderHairline 描边与 textTertiary 内容色",
            chip.contains("ChipVisualState.DISABLED -> palette.surfaceSunken") &&
                chip.contains("ChipVisualState.DISABLED -> palette.textTertiary") &&
                chip.contains("ChipVisualState.DISABLED -> palette.borderHairline") &&
                chip.contains("LocalContentColor provides contentColor"),
        )
        assertTrue(
            "选中态使用 accentSoft 底与 onAccentSoft 文字，未选态使用 surface 底",
            chip.contains("ChipVisualState.SELECTED -> palette.accentSoft") &&
                chip.contains("ChipVisualState.SELECTED -> palette.onAccentSoft") &&
                chip.contains("ChipVisualState.UNSELECTED -> palette.surface"),
        )
    }

    @Test
    fun highlighted_text_no_longer_overrides_font_weight() {
        val highlighted = codeOf("ui/components/HighlightedText.kt")
        assertFalse(
            "HighlightedText 高亮片段不得再写入内联 FontWeight，避免 12sp 及以下中文粘连",
            highlighted.contains("FontWeight"),
        )
        assertTrue(
            "高亮仅以 accentSoft 作为底色，不改写前景色",
            highlighted.contains("SpanStyle(background = highlightColor)"),
        )
    }

    @Test
    fun initial_screen_focus_effect_does_not_rerun_on_input_mode_flip() {
        val focus = codeOf("ui/components/InputDeviceFocus.kt")
        assertTrue(
            "rememberInitialScreenFocusRequester 必须以 isReady/key 为键并经 rememberUpdatedState 读取 enabled",
            focus.contains("val currentEnabled by rememberUpdatedState(enabled)") &&
                focus.contains("LaunchedEffect(isReady, key)"),
        )
        assertTrue(
            "首焦准入必须在 effect 内读取当前 enabled 与已请求 key",
            focus.contains("shouldStartInitialScreenFocus(isReady, currentEnabled, lastRequestedKey.value, key)"),
        )
        val effectKeys = Regex("""LaunchedEffect\(([^)]*)\)""")
            .findAll(focus)
            .map { it.groupValues[1].replace(" ", "") }
            .toList()
        assertTrue("必须存在以 isReady,key 为键的首焦 effect", effectKeys.any { it == "isReady,key" })
        assertFalse("首焦 LaunchedEffect 键不得包含 enabled", effectKeys.any { it.contains("enabled") })
    }

    @Test
    fun tv_classification_uses_ui_mode_and_leanback_features_not_missing_touchscreen() {
        assertTrue(resolveTelevisionUi(Configuration.UI_MODE_TYPE_TELEVISION, false, false))
        assertTrue(resolveTelevisionUi(Configuration.UI_MODE_TYPE_NORMAL, hasLeanbackFeature = true, hasTelevisionHardwareFeature = false))
        assertTrue(resolveTelevisionUi(Configuration.UI_MODE_TYPE_NORMAL, hasLeanbackFeature = false, hasTelevisionHardwareFeature = true))
        assertFalse(
            "无触屏桌面或外接键鼠设备不得仅因缺少触控特性被判为 TV",
            resolveTelevisionUi(Configuration.UI_MODE_TYPE_NORMAL, hasLeanbackFeature = false, hasTelevisionHardwareFeature = false),
        )
        val focus = codeOf("ui/components/InputDeviceFocus.kt")
        assertTrue(
            "isTelevisionUi 必须委托 resolveTelevisionUi 并读取 Leanback 与电视硬件特性",
            focus.contains("resolveTelevisionUi(") &&
                focus.contains("PackageManager.FEATURE_LEANBACK") &&
                focus.contains("PackageManager.FEATURE_TELEVISION") &&
                focus.contains("Configuration.UI_MODE_TYPE_TELEVISION"),
        )
        assertFalse(
            "TV 判定不得再以无触屏设备特征作为条件",
            focus.contains("TOUCHSCREEN_NOTOUCH") || focus.contains("FEATURE_TOUCHSCREEN"),
        )
        assertTrue(
            "TV/键盘输入交互辅助仍需叠加输入模式 Keyboard",
            focus.contains("isTelevisionUi(context, configuration) || inputMode == InputMode.Keyboard"),
        )
    }

    @Test
    fun media_status_add_entry_uses_add_icon_instead_of_text_plus() {
        val indicators = codeOf("ui/components/MediaStatusIndicators.kt")
        assertTrue(
            "已有标签时添加入口必须使用 AppIcons.Add 图标",
            indicators.contains("imageVector = AppIcons.Add"),
        )
        assertFalse(
            "添加入口不得再使用文本 + 充当图标",
            indicators.contains("text = \"+\""),
        )
    }

    @Test
    fun window_insets_add_tv_overscan_to_standalone_sheets_and_unconsumed_top_insets() {
        val insets = codeOf("ui/components/AppWindowInsets.kt")
        val sheetStart = insets.indexOf("fun appSheetWindowInsets(")
        assertTrue("应找到 appSheetWindowInsets", sheetStart >= 0)
        val sheetBody = insets.substring(sheetStart)
        assertTrue(
            "appSheetWindowInsets 必须保持底部 safeDrawing 语义、排除 IME 并叠加 TV 过扫描",
            sheetBody.contains("WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)") &&
                sheetBody.contains(".exclude(WindowInsets.ime)") &&
                sheetBody.contains(".union(televisionOverscanWindowInsets())"),
        )
        assertFalse(
            "appSheetWindowInsets 不得改为复用 appTopSafeInsets 或把顶部/横向 safeDrawing 混入",
            sheetBody.contains("appTopSafeInsets") ||
                sheetBody.contains("WindowInsetsSides.Top") ||
                sheetBody.contains("WindowInsetsSides.Horizontal"),
        )
        assertTrue(
            "TV 过扫描 helper 必须读取设备判定与既有横向/纵向 token",
            insets.contains("rememberTelevisionDevice()") &&
                insets.contains("TelevisionOverscanHorizontal") &&
                insets.contains("TelevisionOverscanVertical"),
        )
        assertTrue(
            "appTopSafeInsets 必须为未被过扫描容器消费的独立窗口叠加 TV 过扫描顶部与横向边距",
            insets.contains("LocalAppOverscanInsetsConsumed") &&
                insets.contains("base.union(televisionOverscanTopInsets())"),
        )
        val navHost = codeOf("ui/navigation/AppNavHost.kt")
        assertTrue(
            "AppNavHost 必须把已由容器或播放器处理过扫描的页面标记为已消费，避免顶栏重复叠加",
            navHost.contains("CompositionLocalProvider(LocalAppOverscanInsetsConsumed provides true)"),
        )
    }

    @Test
    fun settings_components_equal_height_icon_cards_and_disabled_appearance() {
        val settings = codeOf("ui/settings/SettingsComponents.kt")
        assertTrue(
            "设置入口行 ChevronRight 必须引用 AppIconSize.s20，与其余入口图标统一",
            settings.contains(".size(AppIconSize.s20)") &&
                settings.contains("imageVector = AppIcons.ChevronRight"),
        )
        assertTrue(
            "应用图标样式卡行必须以 IntrinsicSize.Max 与 fillMaxHeight 保证同行等高",
            settings.contains(".height(IntrinsicSize.Max)") &&
                settings.contains("Modifier.weight(1f).fillMaxHeight()"),
        )
        assertTrue(
            "应用图标样式卡禁用态必须切换 borderHairline 描边与 textTertiary 标签色且不再引用 legacy appColors",
            settings.contains("BorderStroke(AppComponentTokens.CardBorderWidth, appDesignPalette.borderHairline)") &&
                settings.contains("val labelColor = if (enabled) appDesignPalette.textPrimary else appDesignPalette.textTertiary") &&
                !settings.contains("appColors."),
        )
    }
}
