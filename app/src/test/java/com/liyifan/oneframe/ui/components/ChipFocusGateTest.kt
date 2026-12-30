/*
[INPUT]: 依赖 JUnit 4 与 test/testing.KotlinSourceScanner；读取 app/src/main/java 下全部 Kotlin 源文件
[OUTPUT]: 导出 ChipFocusGateTest（appFocusRingForShape 按 Shape 委托 rememberAppFocusIndicationForShape、ChoiceChip/FilterToggleChip 保留形状焦点环与 48dp 触达、TagFilterChip 保留 ChoiceChip 触达与焦点归还、FilterToggleChip 委托 ChoiceChip 共享容器配色并支持 enabled 禁用态且选中态为 tonal accentContainer 底/onAccentContainer 字/accent 描边并复用 14dp Check 勾选图标线索、未选态 surfaceElevated/controlBorder、筛选页迁移文件复用共享芯片且页面不重定义同名芯片、ui/components 的 11/12sp labelSmall/labelMedium 文本不覆盖字重、收藏与历史筛选行 FlowRow 换行且禁止横向滚动、ChoiceChip 移除 expand 参数且全部调用改由 Modifier.fillMaxWidth()/weight(1f) 控制展开，共 9 个用例）
[POS]: test/ui/components 的芯片与焦点环源码门禁。锁定页面迁移后的共享芯片焦点环、48dp 热区、焦点归还路径与小字号字重规则，防止回退为无焦点环或无触达保证的私有实现。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ChipFocusGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun kotlinSources(): List<File> = KotlinSourceScanner.kotlinSources(mainJavaDir)

    private fun relativePath(file: File): String = KotlinSourceScanner.relativePath(file, mainJavaDir)

    private fun codeOnly(path: String): String {
        val file = kotlinSources().first { relativePath(it) == path }
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    @Test
    fun app_focus_ring_for_shape_delegates_to_shape_derived_indication() {
        val code = codeOnly("ui/components/AppFocusRing.kt")
        assertTrue(
            "AppFocusRing.kt 必须导出 Modifier.appFocusRingForShape",
            code.contains("fun Modifier.appFocusRingForShape("),
        )
        assertTrue(
            "appFocusRingForShape 必须接受 InteractionSource 与 Shape",
            code.contains("interactionSource: InteractionSource") && code.contains("shape: Shape"),
        )
        assertTrue(
            "appFocusRingForShape 必须经 rememberAppFocusIndicationForShape 按 Shape 推导圆角",
            code.contains("indication = rememberAppFocusIndicationForShape(") &&
                code.contains("shape = shape") &&
                code.contains("drawPressOverlay = drawPressOverlay"),
        )
    }

    @Test
    fun choice_chip_keeps_shape_focus_ring_and_touch_targets() {
        val code = codeOnly("ui/components/ChoiceChip.kt")
        assertTrue(
            "ChoiceChip 焦点环按 shape 推导且只画焦点环，按压覆盖层经共享 AppPressIndication 只铺在芯片视觉盒内",
            code.contains("rememberAppFocusIndication(") &&
                code.contains("appFocusCornerRadiusFor(shape)") &&
                code.contains("drawPressOverlay = false") &&
                code.contains("rememberAppPressIndication(cornerRadius = cornerRadius)") &&
                code.contains("indication = pressIndication"),
        )
        assertTrue(
            "ChoiceChip 必须经 LocalIndication 向 selectable 提供统一焦点环",
            code.contains("LocalIndication provides focusIndication") &&
                code.contains(".selectable(") &&
                code.contains("role = role"),
        )
        assertTrue(
            "ChoiceChip 必须使用 36dp 芯片高与 44dp 最小宽 token 并对齐 8dp radiusSmall 圆角",
            code.contains("widthIn(min = AppChipMinWidth)") &&
                code.contains("heightIn(min = AppChipHeight)") &&
                code.contains("shape: Shape = AppShapeSmall"),
        )
        assertTrue(
            "ChoiceChip 选中切换必须触发 SELECT 触觉",
            code.contains("haptics.perform(HapticTier.SELECT)"),
        )
    }

    @Test
    fun small_label_text_in_components_keeps_default_weight() {
        val smallLabel = Regex("""\btypography\.label(?:Small|Medium)\b""")
        val weightOverride = Regex("""\bFontWeight\s*\.\s*(?:SemiBold|Bold|ExtraBold|Black|Light|Thin|ExtraLight)\b""")
        val violations = kotlinSources().flatMap { file ->
            val path = relativePath(file)
            if (!path.startsWith("ui/components/")) return@flatMap emptyList()
            val content = file.readText(Charsets.UTF_8)
            KotlinSourceScanner.callBlocks(content, "Text").mapNotNull { block ->
                val masked = KotlinSourceScanner.maskNonCode(block.text)
                if (smallLabel.containsMatchIn(masked) && weightOverride.containsMatchIn(masked)) {
                    "$path:${KotlinSourceScanner.lineOf(content, block.start)}: 11/12sp 小标签不得覆盖为 SemiBold 等字重（§9.5）"
                } else {
                    null
                }
            }
        }
        assertTrue(
            "12sp 及以下标签必须保持 labelSmall/labelMedium 默认 Medium 字重：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun filter_toggle_chip_keeps_shape_focus_ring_and_touch_targets() {
        val code = codeOnly("ui/components/FilterChips.kt")
        assertTrue(
            "FilterToggleChip 焦点环按 shape 推导且只画焦点环，按压覆盖层经共享 AppPressIndication 只铺在芯片视觉盒内",
            code.contains("rememberAppFocusIndication(") &&
                code.contains("appFocusCornerRadiusFor(shape)") &&
                code.contains("drawPressOverlay = false") &&
                code.contains("rememberAppPressIndication(cornerRadius = cornerRadius)") &&
                code.contains("indication = pressIndication"),
        )
        assertTrue(
            "FilterToggleChip 必须经 LocalIndication 向 toggleable 提供统一焦点环并保持 Switch 语义",
            code.contains("LocalIndication provides focusIndication") &&
                code.contains(".toggleable(") &&
                code.contains("role = role"),
        )
        assertTrue(
            "FilterToggleChip 必须保留 36dp 芯片高与 44dp 最小宽 token 与 SELECT 触觉",
            code.contains("widthIn(min = AppChipMinWidth)") &&
                code.contains("heightIn(min = AppChipHeight)") &&
                code.contains("haptics.perform(HapticTier.SELECT)"),
        )
    }

    @Test
    fun filter_toggle_chip_shares_choice_chip_visual_container_and_supports_disabled() {
        val choice = codeOnly("ui/components/ChoiceChip.kt")
        val filter = codeOnly("ui/components/FilterChips.kt")
        assertTrue(
            "ChoiceChip.kt 必须导出共享配色 appChipColors 与容器绘制 appChipContainer",
            choice.contains("internal fun appChipColors(") &&
                choice.contains("internal fun Modifier.appChipContainer("),
        )
        assertTrue(
            "共享配色必须统一定义禁用态 surfaceSunken 底、borderHairline 描边与 textTertiary 内容色",
            choice.contains("ChipVisualState.DISABLED -> palette.surfaceSunken") &&
                choice.contains("ChipVisualState.DISABLED -> palette.textTertiary") &&
                choice.contains("ChipVisualState.DISABLED -> palette.borderHairline"),
        )
        assertTrue(
            "选中态必须收敛为 accentSoft 底、onAccentSoft 文字与 accent 描边，未选态保持 surface 与 borderControl 描边",
            choice.contains("ChipVisualState.SELECTED -> palette.accentSoft") &&
                choice.contains("ChipVisualState.SELECTED -> palette.onAccentSoft") &&
                choice.contains("ChipVisualState.SELECTED -> palette.accent") &&
                choice.contains("ChipVisualState.UNSELECTED -> palette.surface") &&
                choice.contains("ChipVisualState.UNSELECTED -> palette.textSecondary") &&
                choice.contains("ChipVisualState.UNSELECTED -> palette.borderControl"),
        )
        assertTrue(
            "共享容器必须为选中与未选态统一绘制 1dp 描边并在禁用态保留描边",
            choice.contains(".border(AppComponentTokens.HairlineWidth, colors.border, shape)") &&
                !choice.contains("if (selected && enabled)"),
        )
        assertTrue(
            "FilterToggleChip 必须暴露 enabled 参数并委托共享容器、配色与 ChipContentRow",
            filter.contains("enabled: Boolean = true") &&
                filter.contains("appChipColors(selected = checked, enabled = enabled).content") &&
                filter.contains(".appChipContainer(selected = checked, enabled = enabled, shape = shape)") &&
                filter.contains("ChipContentRow(") &&
                filter.contains("enabled = enabled,"),
        )
        assertTrue(
            "FilterToggleChip 不得再复制 ChoiceChip 的视觉绘制代码",
            !filter.contains(".background(") &&
                !filter.contains("appColors.surfaceElevated") &&
                !filter.contains("if (checked) appColors.onAccent"),
        )
        val toggleCode = filter.substringBefore("fun TagFilterChip(")
        assertTrue(
            "FilterToggleChip 选中态必须复用 shouldShowChipSelectedMark 与共享 ChipContentRow 勾选线索",
            toggleCode.contains("shouldShowChipSelectedMark(selected = checked, enabled = enabled)") &&
                toggleCode.contains("ChipContentRow(") &&
                choice.contains("imageVector = AppIcons.Check") &&
                choice.contains("AppIconSize.inline") &&
                choice.contains("if (showSelectedMark)"),
        )
        assertTrue(
            "FilterToggleChip 保持 toggleable Role.Switch 语义与焦点环接线",
            toggleCode.contains(".toggleable(") &&
                toggleCode.contains("role = role") &&
                toggleCode.contains("LocalIndication provides focusIndication"),
        )
    }

    @Test
    fun tag_filter_chip_keeps_choice_chip_touch_target_and_focus_return() {
        val code = codeOnly("ui/components/FilterChips.kt")
        val tagChipStart = code.indexOf("fun TagFilterChip(")
        val tagChipCode = code.substring(tagChipStart)
        assertTrue(
            "TagFilterChip 必须复用 ChoiceChip 获得统一焦点环与 36dp 芯片 height",
            tagChipCode.contains("ChoiceChip(") &&
                tagChipCode.contains("shape = AppShapeSmall,"),
        )
        assertTrue(
            "TagFilterChip 必须是 Button 角色并保留菜单关闭后的焦点归还",
            tagChipCode.contains("role = Role.Button") &&
                tagChipCode.contains("returnFocusRequester = triggerFocusRequester"),
        )
    }

    @Test
    fun favorites_filter_row_wraps_and_history_filter_row_wraps() {
        val favorites = codeOnly("ui/favorites/FavoritesComponents.kt")
        assertTrue(
            "收藏筛选行必须经 FlowRow 换行并保留相邻可点控件 8dp 间距",
            favorites.contains("FlowRow(") &&
                Regex("""Arrangement\.spacedBy\(Spacing\.s8\)""").containsMatchIn(favorites),
        )
        assertTrue(
            "收藏筛选行标签与类型分别经 TagFilterChip/ChoiceChip 与 selectableGroup 语义分组",
            favorites.contains("TagFilterChip(") &&
                favorites.contains("ChoiceChip(") &&
                favorites.contains(".selectableGroup()"),
        )
        assertTrue("收藏筛选行不得保留窄条横向滑动", !favorites.contains("horizontalScroll"))
        val history = codeOnly("ui/history/HistoryFilterControls.kt")
        assertTrue(
            "历史筛选类型芯片必须经 FlowRow 换行并保留 selectableGroup 语义",
            history.contains("FlowRow(") &&
                history.contains(".selectableGroup()") &&
                history.contains("ChoiceChip(") &&
                Regex("""Arrangement\.spacedBy\(Spacing\.s8\)""").containsMatchIn(history),
        )
        assertTrue(
            "历史筛选行不得再使用单行横向滚动",
            !history.contains("horizontalScroll") &&
                !history.contains("rememberScrollState"),
        )
    }

    @Test
    fun page_filters_reuse_shared_chips_without_private_reimplementations() {
        val sharedChips = setOf(
            "ui/components/ChoiceChip.kt",
            "ui/components/FilterChips.kt",
        )
        val chipDefinition = Regex("""\bfun\s+(?:ChoiceChip|FilterToggleChip|TagFilterChip)\s*\(""")
        val violations = kotlinSources().flatMap { file ->
            val path = relativePath(file)
            if (!path.startsWith("ui/") || path in sharedChips) return@flatMap emptyList()
            val code = KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
            if (chipDefinition.containsMatchIn(code)) listOf(path) else emptyList()
        }
        assertTrue(
            "页面子包不得重定义 ChoiceChip/FilterToggleChip/TagFilterChip，请复用 ui/components 共享实现：\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )

        val expectedSharedChipUsage = mapOf(
            "ui/search/SearchFilterControls.kt" to listOf("TagFilterChip(", "FilterToggleChip(", "ChoiceChip("),
            "ui/history/HistoryFilterControls.kt" to listOf("TagFilterChip(", "ChoiceChip("),
            "ui/favorites/FavoritesComponents.kt" to listOf("TagFilterChip(", "ChoiceChip("),
            "ui/folder/FolderControls.kt" to listOf("TagFilterChip(", "FilterToggleChip(", "ChoiceChip("),
            "ui/folder/FolderSearchBar.kt" to listOf("FilterToggleChip("),
            "ui/player/QueueSheet.kt" to listOf("FilterToggleChip(", "ChoiceChip("),
        )
        val missingUsage = buildList {
            for ((path, symbols) in expectedSharedChipUsage) {
                val code = codeOnly(path)
                for (symbol in symbols) {
                    if (!code.contains(symbol)) add("$path 缺少 $symbol")
                }
            }
        }
        assertTrue(
            "筛选页迁移必须继续复用共享芯片组件：\n${missingUsage.joinToString("\n")}",
            missingUsage.isEmpty(),
        )
    }

    @Test
    fun choice_chip_removes_expand_flag_and_callers_control_width_by_modifier() {
        val choiceCode = codeOnly("ui/components/ChoiceChip.kt")
        assertTrue(
            "ChoiceChip 两个重载与内部内容函数不得再声明 expand 参数或按 expand 切换 fillMaxWidth",
            !Regex("""\bexpand\s*:""").containsMatchIn(choiceCode) &&
                !Regex("""\bexpand\s*=""").containsMatchIn(choiceCode) &&
                !Regex("""if\s*\(\s*expand\s*\)""").containsMatchIn(choiceCode),
        )
        val callViolations = kotlinSources().flatMap { file ->
            val path = relativePath(file)
            val raw = file.readText(Charsets.UTF_8)
            KotlinSourceScanner.callBlocks(raw, "ChoiceChip").mapNotNull { block ->
                val masked = KotlinSourceScanner.maskNonCode(block.text)
                if (Regex("""\bexpand\s*=""").containsMatchIn(masked)) {
                    "$path:${KotlinSourceScanner.lineOf(raw, block.start)}: ChoiceChip 调用仍传入 expand 参数"
                } else {
                    null
                }
            }
        }
        assertTrue(
            "全部 ChoiceChip 调用必须移除 expand 参数，展开由调用方 Modifier.fillMaxWidth()/weight(1f) 控制：\n" +
                callViolations.joinToString("\n"),
            callViolations.isEmpty(),
        )
        val themeSection = codeOnly("ui/settings/SettingsThemeSection.kt")
        assertTrue(
            "外观三段选择继续由 weight(1f) 控制等宽且不再依赖 expand 参数",
            !themeSection.contains("expand =") &&
                Regex("""Modifier\s*\.weight\(1f\)""").containsMatchIn(themeSection),
        )
        val settingsSheet = codeOnly("ui/player/PlayerSettingsSheet.kt")
        assertTrue(
            "播放设置分段行用 weight(1f) 控制芯片等宽展开且不再传 expand",
            !settingsSheet.contains("expand =") &&
                settingsSheet.contains("Modifier.fillMaxWidth()") &&
                Regex("""Modifier\s*\.weight\(1f\)""").containsMatchIn(settingsSheet),
        )
    }
}
