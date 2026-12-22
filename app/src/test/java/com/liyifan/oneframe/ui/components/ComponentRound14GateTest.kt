/*
[INPUT]: 依赖 JUnit 4 与 test/testing.KotlinSourceScanner；读取 app/src/main/java 下 ui/components 源码
[OUTPUT]: 导出 ComponentRound14GateTest（AppDropdownMenu 弹窗自身 LocalFocusManager 兜底不在父窗移动焦点、AppClickableSurface 与 AppCardClickableContainer onClickLabel 语义、TagFilterChip 媒体计数 tabular() 等宽、AppTextButton 默认禁用内容色 appColors.textTertiary 且保留显式覆盖、PlayerSeekBar 使用 onSizeChanged 宽度持有器替代 BoxWithConstraints 并保留气泡夹取/RTL/语义，5 个用例）
[POS]: test/ui/components 的第十四轮组件焦点、无障碍、设计 token 与进度条布局性能源码门禁。防止下拉菜单焦点逃逸到遮罩后父页面、可点击表面丢失 TalkBack 动作标签、计数数字宽度跳动、文本按钮禁用色回退 M3 38% 透明度，以及进度条每 200ms 进度更新重新进入 BoxWithConstraints 子组合测量。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ComponentRound14GateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String {
        val file = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    @Test
    fun dropdown_menu_fallback_uses_popup_focus_manager_not_parent_window() {
        val code = codeOf("ui/components/AppDropdownMenu.kt")
        val menuStart = code.indexOf("fun AppDropdownMenu(")
        val menuEnd = code.indexOf("fun AppDropdownMenuItem(", menuStart)
        val menuCode = code.substring(menuStart, menuEnd)
        assertTrue(
            "AppDropdownMenu 不得在父页面窗口捕获 LocalFocusManager 用于菜单兜底",
            !menuCode.contains("val focusManager = LocalFocusManager.current"),
        )
        val contentStart = menuCode.indexOf("content = {")
        assertTrue("AppDropdownMenu 必须显式包装 DropdownMenu content lambda", contentStart >= 0)
        val contentCode = menuCode.substring(contentStart)
        assertTrue(
            "必须在 DropdownMenu 内容区内获取弹窗自身的 LocalFocusManager",
            contentCode.contains("val menuFocusManager = LocalFocusManager.current"),
        )
        assertTrue(
            "菜单首个可聚焦项请求失败后必须经弹窗自身 FocusManager 执行 moveFocusOrClear",
            code.contains("state.fallbackRequested = true") &&
                contentCode.contains("LaunchedEffect(focusState.fallbackRequested)") &&
                contentCode.contains("menuFocusManager.moveFocusOrClear()"),
        )
        assertFalse(
            "兜底不得再调用父页面窗口 focusManager.moveFocusOrClear",
            menuCode.contains("focusManager.moveFocusOrClear()"),
        )
        assertTrue(
            "菜单展开首焦与重试逻辑保持保留",
            code.contains("LaunchedEffect(expanded, televisionOrKeyboardInput)") &&
                code.contains("menuFocusRequester.requestFocus()") &&
                code.contains("var focused = state.hasFocus"),
        )
    }

    @Test
    fun clickable_surface_forwards_on_click_label_into_semantics() {
        val surface = codeOf("ui/components/AppClickableSurface.kt")
        assertTrue(
            "AppClickableSurface 必须提供可选 onClickLabel 参数",
            surface.contains("onClickLabel: String? = null"),
        )
        assertTrue(
            "onClickLabel 非空且启用时必须写入语义 onClick 标签并保留点击动作",
            surface.contains("if (enabled && onClickLabel != null)") &&
                surface.contains("onClick(label = onClickLabel)") &&
                surface.contains("performClick()") &&
                surface.contains("role = Role.Button"),
        )
        val card = codeOf("ui/components/AppCardContainer.kt")
        assertTrue(
            "死代码 AppCardClickableContainer 已删除，静态卡片保持无描边且可点击卡由 AppClickableSurface 承担",
            !card.contains("fun AppCardClickableContainer(") &&
                !card.contains("BorderStroke(") &&
                surface.contains("hapticTier: HapticTier = HapticTier.TAP"),
        )
    }

    @Test
    fun tag_filter_media_count_uses_tabular_numbers() {
        val code = codeOf("ui/components/FilterChips.kt")
        assertTrue(
            "FilterChips.kt 必须导入 tabular 扩展",
            code.contains("import com.liyifan.oneframe.ui.theme.tabular"),
        )
        assertTrue(
            "标签菜单媒体计数必须使用 tabular() 等宽数字避免选中态数字宽度跳动",
            code.contains("style = AppTextStyles.caption.tabular()") &&
                code.contains("text = trailingText"),
        )
    }

    @Test
    fun text_button_defaults_disabled_content_to_text_tertiary() {
        val code = codeOf("ui/components/AppTextButton.kt")
        assertTrue(
            "AppTextButton 默认 colors 的内容色取 appDesignPalette.accent、禁用内容色取 appDesignPalette.textTertiary",
            code.contains("contentColor = appDesignPalette.accent") &&
                code.contains("disabledContentColor = appDesignPalette.textTertiary") &&
                code.contains("import com.liyifan.oneframe.ui.theme.appDesignPalette"),
        )
        assertFalse(
            "不得继续使用 M3 默认 38% onSurface 禁用色",
            code.contains("ButtonDefaults.textButtonColors(),"),
        )
        assertTrue(
            "显式 colors 参数覆盖必须继续解析容器色与禁用内容色",
            code.contains("colors: ButtonColors = ButtonDefaults.textButtonColors(") &&
                code.contains("colors.containerColor") &&
                code.contains("colors.disabledContainerColor") &&
                code.contains("colors.contentColor") &&
                code.contains("colors.disabledContentColor"),
        )
        assertTrue(
            "AppTextButton ghost 默认无底无描边并接入 TAP 触觉与按下 0.98",
            code.contains("haptics.perform(HapticTier.TAP)") &&
                code.contains("animationSpec = Motion.micro") &&
                code.contains("AppTextStyles.label"),
        )
    }

    @Test
    fun player_seek_bar_measures_width_without_box_with_constraints() {
        val code = codeOf("ui/components/PlayerSeekBar.kt")
        assertFalse(
            "PlayerSeekBar 不得使用 BoxWithConstraints，避免进度更新触发约束子组合测量",
            code.contains("BoxWithConstraints"),
        )
        assertTrue(
            "宽度必须经 onSizeChanged 写入非快照持有器",
            code.contains("private class SeekBarWidthHolder") &&
                code.contains("var widthPx: Float = 0f") &&
                code.contains(".onSizeChanged { size -> barWidthHolder.widthPx = size.width.toFloat() }"),
        )
        assertTrue(
            "拖动气泡布局期必须读取持有器宽度并经 clampSeekBubbleOffset 夹取",
            code.contains("barWidthPx = barWidthHolder.widthPx") &&
                code.contains("clampSeekBubbleOffset("),
        )
        val holderStart = code.indexOf("private class SeekBarWidthHolder")
        val holderCode = code.substring(holderStart, code.indexOf("\n}", holderStart))
        assertFalse(
            "宽度持有器不得使用快照状态，避免尺寸回调触发额外重组",
            holderCode.contains("mutableStateOf") || holderCode.contains("mutableFloatStateOf"),
        )
        assertTrue(
            "RTL 镜像轨道与触摸映射不得回归（以内缩后的轨道起点 trackLeft 与宽度 trackWidth 为基准）",
            code.contains("if (isRtl) trackLeft + trackWidth - activeWidth else trackLeft") &&
                code.contains("trackLeft + trackWidth * (1f - fraction)") &&
                code.contains("trackLeft + trackWidth * fraction"),
        )
        assertTrue(
            "TalkBack 语义与标准 SetProgress 动作不得回归",
            code.contains("setProgress {") &&
                code.contains("stateDescription = seekStateFormat.format(") &&
                code.contains("progressBarRangeInfo = ProgressBarRangeInfo(semanticFraction, 0f..1f)"),
        )
    }
}
