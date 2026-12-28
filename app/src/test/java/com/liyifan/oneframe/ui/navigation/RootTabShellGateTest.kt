package com.liyifan.oneframe.ui.navigation

import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 页签骨架门禁：四个一级页签必须共用 RootTabShell，导航项保持自绘（无 Material3 导航项、无 ripple），
 * 底栏无顶部描边，选中态由一级文字色与图标背后 surfaceSunken 中性胶囊共同表达（距底 ≥16dp），
 * 按压覆盖层为中性灰，标签使用 micro 字阶，页签切换触发 SELECT 触觉，页签根路由仅淡入淡出不做纵向位移、选中指示胶囊与 16dp 距底断言。
 */
class RootTabShellGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }

    private fun resDir(): File {
        val candidates = listOf(
            File(workingDir, "src/main/res"),
            File(workingDir, "app/src/main/res"),
        )
        return candidates.firstOrNull { File(it, "values").isDirectory && File(it, "values-en").isDirectory }
            ?: error("找不到 res 目录，当前目录：${workingDir.absolutePath}")
    }

    private fun stringValue(stringsXml: String, name: String): String {
        val match = Regex("""<string name="$name">([^<]*)</string>""").find(stringsXml)
        assertTrue("strings_home.xml 缺少 $name", match != null)
        return match!!.groupValues[1]
    }

    @Test
    fun root_tab_labels_are_short_in_both_locales() {
        val zh = File(resDir(), "values/strings_home.xml").readText(Charsets.UTF_8)
        val en = File(resDir(), "values-en/strings_home.xml").readText(Charsets.UTF_8)
        val enLimits = mapOf(
            "home_nav_library" to 7,
            "home_nav_history" to 7,
            "home_nav_favorites" to 9,
            "home_nav_settings" to 8,
        )
        enLimits.keys.forEach { name ->
            val zhLabel = stringValue(zh, name)
            val enLabel = stringValue(en, name)
            assertTrue("中文页签标签 $name 必须非空", zhLabel.isNotBlank())
            assertTrue(
                "中文页签标签 $name 过长（$zhLabel），应不超过 4 个字符",
                zhLabel.codePointCount(0, zhLabel.length) <= 4,
            )
            assertTrue(
                "英文页签标签 $name 过长（$enLabel），应不超过 ${enLimits.getValue(name)} 个字符",
                enLabel.length <= enLimits.getValue(name),
            )
            assertFalse("英文页签标签 $name 不得含空格换行风险", enLabel.contains(' '))
        }
    }

    @Test
    fun library_tab_uses_library_icon() {
        val tab = codeOf("ui/navigation/RootTab.kt")
        assertTrue(
            "一级页签媒体库使用 AppIcons.Library 图标",
            tab.contains("LIBRARY(Routes.HOME, R.string.home_nav_library, AppIcons.Library)"),
        )
        assertFalse("一级页签不再使用 FolderOpen 图标", tab.contains("AppIcons.FolderOpen"))
    }

    @Test
    fun tab_bar_and_rail_are_custom_without_material3_items_or_ripple() {
        val shell = codeOf("ui/navigation/RootTabShell.kt")
        val ripplePattern = Regex("""(?i)\bripple\b|LocalRippleConfiguration|rememberRipple""")
        assertFalse("页签骨架不得使用 Material3 NavigationBarItem", Regex("""(?<![A-Za-z])NavigationBarItem\(""").containsMatchIn(shell))
        assertFalse("页签骨架不得使用 Material3 NavigationRailItem", Regex("""(?<![A-Za-z])NavigationRailItem\(""").containsMatchIn(shell))
        assertFalse("页签骨架不得出现 ripple 配置或实现", ripplePattern.containsMatchIn(shell))
        assertTrue("底栏与侧栏容器均声明 selectableGroup", Regex("""\.selectableGroup\(\)""").findAll(shell).count() >= 2)
        assertTrue("底栏与侧栏都由 RootTab.entries 渲染同一组页签", Regex("""RootTab\.entries\.forEach""").findAll(shell).count() == 2)
        val itemStart = shell.indexOf("private fun RootTabItem(")
        assertTrue("找不到 RootTabItem 实现", itemStart >= 0)
        val item = shell.substring(itemStart)
        assertTrue("RootTabItem 必须共享 MutableInteractionSource", item.contains("remember { MutableInteractionSource() }"))
        assertTrue(
            "RootTabItem 必须经 selectable 保留选中语义与 Role.Tab 并触发 SELECT 触觉",
            item.contains(".selectable(") &&
                item.contains("selected = selected") &&
                item.contains("interactionSource = interactionSource") &&
                item.contains("indication = focusIndication") &&
                item.contains("role = Role.Tab") &&
                item.contains("haptics.perform(HapticTier.SELECT)"),
        )
        assertTrue(
            "RootTabItem 必须保留 AppRadii.control 形状裁切、48dp 以上触达与最小高度",
            item.contains("RoundedCornerShape(AppRadii.control)") &&
                item.contains(".clip(tabShape)") &&
                item.contains("heightIn(min = AppSize.NavigationRailItemMinHeight)") &&
                item.contains("widthIn(min = AppComponentTokens.TouchTarget)"),
        )
        assertTrue("RootTabItem 必须调用 interactivePointerIcon() 设置桌面手型光标", item.contains(".interactivePointerIcon()"))
        assertFalse("页签项不再使用 TV 焦点缩放", item.contains("tvFocusScale"))
    }

    @Test
    fun tab_bar_is_borderless_with_micro_labels_and_neutral_capsule() {
        val shell = codeOf("ui/navigation/RootTabShell.kt")
        assertFalse("底栏不得有顶部描边分隔线", shell.contains("HorizontalDivider"))
        assertTrue(
            "底栏必须以 heightIn(min = AppSize.NavigationBarMinHeight) 保持最小高度并允许大字号撑高",
            shell.contains(".heightIn(min = AppSize.NavigationBarMinHeight)") &&
                !shell.contains("Modifier.height(AppSize.NavigationBarMinHeight)"),
        )
        assertTrue("底栏必须承接系统导航栏安全区", shell.contains("WindowInsets.navigationBars"))
        assertTrue("骨架必须消费底部安全区，避免页面 Scaffold 重复叠加", shell.contains("consumeWindowInsets(WindowInsets.navigationBars)"))
        assertTrue(
            "页签标签必须使用 micro 字阶并仅在大字号倍率下允许两行",
            shell.contains("style = AppTextStyles.micro") &&
                shell.contains("fontScale >= FontScaleOption.XLARGE.scale") &&
                shell.contains("maxLines = if (wrapLabel) 2 else 1"),
        )
        assertTrue("页签标签必须居中并占满宽度", shell.contains("textAlign = TextAlign.Center") && shell.contains(".fillMaxWidth()"))
        assertTrue("页签图标必须使用 AppIconSize.nav", shell.contains("AppIconSize.nav"))
    }

    @Test
    fun tab_item_press_feedback_uses_icon_capsule_matching_selected_indicator() {
        val shell = codeOf("ui/navigation/RootTabShell.kt")
        val itemStart = shell.indexOf("private fun RootTabItem(")
        assertTrue("找不到 RootTabItem 实现", itemStart >= 0)
        val item = shell.substring(itemStart)
        assertTrue(
            "页签项指示层只绘制焦点环；按压与选中统一用同一 surfaceSunken 图标胶囊（同宽同高同圆角）",
            item.contains("rememberNeutralPressIndication(") &&
                item.contains("cornerRadius = AppRadii.control") &&
                item.contains("drawPressOverlay = false") &&
                item.contains("val pressed by interactionSource.collectIsPressedAsState()") &&
                item.contains("if (selected || pressed)") &&
                item.contains("Modifier.background(palette.surfaceSunken, AppRadii.pill)") &&
                !item.contains("capsulePressIndication") &&
                !item.contains("rememberAppFocusIndication("),
        )
    }

    @Test
    fun selected_tab_indicator_is_surface_sunken_capsule() {
        val shell = codeOf("ui/navigation/RootTabShell.kt")
        val item = shell.substring(shell.indexOf("private fun RootTabItem("))
        assertTrue(
            "选中页签在图标背后显示 surfaceSunken 中性胶囊，底栏宽 64dp、侧栏宽 56dp、高 32dp；按压态复用同一胶囊尺寸与底色",
            item.contains("indicatorWidth: Dp") &&
                item.contains(".width(indicatorWidth)") &&
                item.contains(".height(AppSize.NavigationIndicatorHeight)") &&
                item.contains("if (selected || pressed)") &&
                item.contains("Modifier.background(palette.surfaceSunken, AppRadii.pill)") &&
                item.contains(".clip(AppRadii.pill)") &&
                item.contains("private fun RootTabIcon("),
        )
        assertTrue(
            "底栏与侧栏分别传 NavigationBarIndicatorWidth 与 NavigationRailIndicatorWidth，不再有圆点或强调色",
            shell.contains("indicatorWidth = AppSize.NavigationBarIndicatorWidth") &&
                shell.contains("indicatorWidth = AppSize.NavigationRailIndicatorWidth") &&
                !shell.contains("TabSelectionDot") &&
                !shell.contains("palette.accent"),
        )
    }

    @Test
    fun selected_tab_indicator_keeps_sixteen_dp_bottom_clearance() {
        assertTrue(
            "选中胶囊距页签项底部至少 16dp（底内边距 4 + micro 行高 15 + 间距 4 = 23dp）",
            Spacing.s4.value + AppTextStyles.micro.lineHeight.value + Spacing.s4.value >= 16f,
        )
        assertTrue(
            "页签指示令牌满足高 32dp、底栏宽 64dp 与侧栏宽 56dp",
            AppSize.NavigationIndicatorHeight.value >= 32f &&
                AppSize.NavigationBarIndicatorWidth.value >= 64f &&
                AppSize.NavigationRailIndicatorWidth.value >= 56f,
        )
    }

    @Test
    fun selected_tab_uses_text_hierarchy_and_neutral_capsule() {
        val shell = codeOf("ui/navigation/RootTabShell.kt")
        val item = shell.substring(shell.indexOf("private fun RootTabItem("))
        assertTrue(
            "选中页签图标与文字使用一级色，未选三级色",
            item.contains("val contentColor = if (selected) palette.textPrimary else palette.textTertiary") &&
                item.contains("tint = contentColor") &&
                item.contains("color = contentColor"),
        )
        assertTrue(
            "选中背景使用 surfaceSunken 中性胶囊而非强调色或 accentSoft",
            item.contains("palette.surfaceSunken") &&
                !item.contains("onAccent") &&
                !item.contains("accentSoft"),
        )
    }

    @Test
    fun app_nav_host_mounts_shell_for_four_root_tabs_and_hides_back() {
        val nav = codeOf("ui/navigation/AppNavHost.kt")
        listOf("RootTab.LIBRARY", "RootTab.HISTORY", "RootTab.FAVORITES", "RootTab.SETTINGS").forEach { tab ->
            assertTrue("$tab 必须挂载 RootTabShell", nav.contains("RootTabShell(currentTab = $tab"))
        }
        assertTrue("页签根页面必须隐藏返回键", Regex("""showBack = false""").findAll(nav).count() >= 2)
        assertTrue("页签切换必须保存并恢复各页签状态", nav.contains("saveState = true") && nav.contains("restoreState = true"))
        assertTrue("从播放页进入设置仍是带返回键的下钻页", nav.contains("showBack = !settingsAsTab"))
    }

    @Test
    fun root_tab_transitions_are_fade_only_without_vertical_shift() {
        val transitions = codeOf("ui/navigation/PageTransitions.kt")
        val rootTabStart = transitions.indexOf("internal fun NavGraphBuilder.rootTabComposable(")
        assertTrue("找不到 rootTabComposable", rootTabStart >= 0)
        val rootTabBlock = transitions.substring(rootTabStart)
        assertTrue(
            "页签根路由必须使用仅淡入淡出的 enterRootTabTransition / exitRootTabTransition",
            rootTabBlock.contains("transitions.enterRootTabTransition()") &&
                rootTabBlock.contains("transitions.exitRootTabTransition()") &&
                transitions.contains("fun enterRootTabTransition(): EnterTransition = fadeIn(") &&
                transitions.contains("fun exitRootTabTransition(): ExitTransition = fadeOut("),
        )
        assertFalse(
            "页签根路由不得携带纵向位移转场，避免切换页签时底栏整栏抽动",
            rootTabBlock.contains("slideInVertically") ||
                rootTabBlock.contains("slideOutVertically") ||
                rootTabBlock.contains("enterPageTransition") ||
                rootTabBlock.contains("exitPageTransition"),
        )
    }

    @Test
    fun app_nav_host_transitions_use_motion_spring_presets_without_tween_or_scale() {
        val nav = codeOf("ui/navigation/AppNavHost.kt")
        assertTrue(
            "页面转场使用 Motion.Enter / Motion.Exit 弹簧预设",
            nav.contains("Motion.Enter.spec") &&
                nav.contains("Motion.Exit.spec") &&
                nav.contains("enterPageTransition(") &&
                nav.contains("exitPageTransition("),
        )
        assertFalse("页面转场不得使用 tween", nav.contains("tween("))
        assertFalse("页面转场不得使用缩放进出", nav.contains("scaleIn(") || nav.contains("scaleOut("))
        assertFalse("不得保留旧动效 token", nav.contains("MotionDuration.") || nav.contains("MotionEasing."))
    }
}
