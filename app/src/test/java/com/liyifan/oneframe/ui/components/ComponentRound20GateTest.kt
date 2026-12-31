/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/components 与 ui/theme 源码及 FavoritesComponents.kt
[OUTPUT]: 导出 ComponentRound20GateTest（SectionHeader 标题权重两行省略与 meta 保留内容宽/大字号下移纯规则与源码门禁及收藏分组计数完整展示、AppClickableSurface/AppButtons/AppTextButton/AppFocusIconButton 统一 AppFocusIndication 覆盖层且不叠加 ripple 与不回归语义/触达/禁用态、Theme 全局 LocalIndication 与 AppFocusIndication 默认按压覆盖层门禁，4 个用例）
[POS]: test/ui/components 的第二十轮验收修复门禁。锁定区块标题不被长标题挤压计数、四个共享交互组件只绘制 16% accent + 12% onAccent 按压覆盖层且移除 Material3 ripple，保持焦点环、48dp、禁用态与 Role.Button 语义不回退。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ComponentRound20GateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun rawSource(path: String): String {
        val file = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        return file.readText(Charsets.UTF_8)
    }

    private fun codeOf(path: String): String = KotlinSourceScanner.maskNonCode(rawSource(path))

    @Test
    fun section_header_weights_title_and_keeps_meta_readable() {
        assertEquals(2, SECTION_HEADER_MAX_TITLE_LINES)
        assertEquals(2, SECTION_HEADER_MAX_META_LINES)
        assertFalse(shouldStackSectionHeaderMeta(1.0f))
        assertFalse(shouldStackSectionHeaderMeta(1.29f))
        assertTrue(shouldStackSectionHeaderMeta(1.3f))
        assertTrue(shouldStackSectionHeaderMeta(2.0f))

        val header = codeOf("ui/components/SectionHeader.kt")
        assertTrue(
            "SectionHeader 标题必须占 weight(1f) 并最多两行省略，保留 heading 语义",
            Regex("""SectionHeaderTitle\(title, Modifier\.weight\(1f\)\)""").findAll(header).count() == 2 &&
                header.contains("maxLines = SECTION_HEADER_MAX_TITLE_LINES") &&
                header.contains("overflow = TextOverflow.Ellipsis") &&
                header.contains("modifier = modifier.semantics { heading() }"),
        )
        assertTrue(
            "SectionHeader meta 不参与权重分配、允许两行换行并具备大字号下移布局",
            header.contains("SectionHeaderMeta(meta = meta)") &&
                Regex("""SectionHeaderMeta\(\s*meta = meta,""").containsMatchIn(header) &&
                header.contains("maxLines = SECTION_HEADER_MAX_META_LINES") &&
                header.contains("if (stackMeta)") &&
                !Regex("""SectionHeaderMeta\([^)]*weight\(""").containsMatchIn(header),
        )

        val favorites = codeOf("ui/favorites/FavoritesComponents.kt")
        val headerBlocks = KotlinSourceScanner.callBlocks(rawSource("ui/favorites/FavoritesComponents.kt"), "SectionHeader")
        assertTrue(
            "收藏分组标题必须继续传入复数计数 meta，由 SectionHeader 保留其内容宽完整展示",
            favorites.contains("R.plurals.favorites_group_item_count") &&
                headerBlocks.any { block ->
                    block.text.contains("meta = pluralStringResource(") &&
                        block.text.contains("R.plurals.favorites_group_item_count")
                },
        )
    }

    @Test
    fun shared_interactive_components_use_single_press_layer_without_ripple() {
        val ripplePattern = Regex("""(?i)\bripple\b|LocalRippleConfiguration|rememberRipple""")
        val clickableSurfaceWrappers = listOf(
            "ui/components/AppClickableSurface.kt",
            "ui/components/AppTextButton.kt",
        )
        val separateVisualPressWrappers = listOf(
            "ui/components/AppButtons.kt",
            "ui/components/AppFocusIconButton.kt",
        )
        (clickableSurfaceWrappers + separateVisualPressWrappers).forEach { path ->
            val code = codeOf(path)
            assertTrue(
                "$path 必须经 rememberAppFocusIndication 创建共享 indication",
                code.contains("rememberAppFocusIndication("),
            )
            assertTrue(
                "$path 必须把 focusIndication 交给 clickable indication 绘制焦点环",
                code.contains("indication = focusIndication") &&
                    code.contains("role = Role.Button"),
            )
            assertFalse(
                "$path 不得叠加 Material3 ripple",
                ripplePattern.containsMatchIn(code),
            )
        }
        clickableSurfaceWrappers.forEach { path ->
            val code = codeOf(path)
            assertTrue(
                "$path 由共享 AppFocusIndication 在控件边界内启用唯一按压覆盖层",
                code.contains("drawPressOverlay = true") &&
                    !code.contains("drawPressOverlay = false"),
            )
        }
        separateVisualPressWrappers.forEach { path ->
            val code = codeOf(path)
            assertTrue(
                "$path 焦点环只画焦点，按压覆盖层经共享 AppPressIndication 贴在视觉盒上",
                code.contains("drawPressOverlay = false") &&
                    !code.contains("drawPressOverlay = true") &&
                    code.contains("rememberAppPressIndication(") &&
                    code.contains("indication = pressIndication"),
            )
        }
    }

    @Test
    fun wrappers_replace_material_clickable_primitives_but_keep_semantics_and_states() {
        listOf(
            "ui/components/AppClickableSurface.kt",
            "ui/components/AppButtons.kt",
            "ui/components/AppTextButton.kt",
        ).forEach { path ->
            val raw = rawSource(path)
            val code = KotlinSourceScanner.maskNonCode(raw)
            val clickableSurfaces = KotlinSourceScanner.callBlocks(raw, "Surface")
                .filter { KotlinSourceScanner.hasTopLevelNamedArgument(it.text, "onClick") }
            assertTrue("$path 不得使用 Material3 可点击 Surface（内置 ripple）", clickableSurfaces.isEmpty())
            assertTrue("$path 不得调用 Material3 TextButton（内置 ripple）", !Regex("""\bTextButton\s*\(""").containsMatchIn(code))
            assertTrue("$path 不得调用 Material3 IconButton（内置 ripple）", !Regex("""\bIconButton\s*\(""").containsMatchIn(code))
        }

        val surface = codeOf("ui/components/AppClickableSurface.kt")
        assertTrue(
            "AppClickableSurface 保留 onClickLabel 语义、启用态判断与 Role.Button",
            surface.contains("if (enabled && onClickLabel != null)") &&
                surface.contains("onClick(label = onClickLabel)") &&
                surface.contains("performClick()") &&
                surface.contains("enabled = enabled,") &&
                surface.contains("minimumInteractiveComponentSize()"),
        )

        val buttons = codeOf("ui/components/AppButtons.kt")
        assertTrue(
            "AppButtons 保留加载/禁用态、48dp 最小高度与 loading 语义播报",
            buttons.contains("enabled = active,") &&
                buttons.contains("enabled = enabled,") &&
                buttons.contains("heightIn(min = height)") &&
                buttons.contains("stateDescription = processingDescription") &&
                buttons.contains("liveRegion = LiveRegionMode.Polite"),
        )

        val textButton = codeOf("ui/components/AppTextButton.kt")
        assertTrue(
            "AppTextButton 保留禁用内容色默认值、显式 colors 覆盖、48dp 触达与 RowScope 内容",
            textButton.contains("disabledContentColor = appDesignPalette.textTertiary") &&
                textButton.contains("colors: ButtonColors = ButtonDefaults.textButtonColors(") &&
                textButton.contains("colors.disabledContainerColor") &&
                textButton.contains("colors.disabledContentColor") &&
                textButton.contains("minimumInteractiveComponentSize()") &&
                textButton.contains("content: @Composable RowScope.() -> Unit") &&
                textButton.contains("content = content,") &&
                textButton.contains("haptics.perform(HapticTier.TAP)"),
        )

        val iconButton = codeOf("ui/components/AppFocusIconButton.kt")
        val iconButtonRaw = rawSource("ui/components/AppFocusIconButton.kt")
        assertTrue(
            "AppFocusIconButton 不得再包装 Material3 IconButton 且保持 48dp 触达、启用态、TAP 触觉与禁用内容色",
            KotlinSourceScanner.callBlocks(iconButtonRaw, "IconButton").isEmpty() &&
                iconButton.contains("AppComponentTokens.IconButtonSize") &&
                iconButton.contains("enabled = enabled,") &&
                iconButton.contains("palette.textTertiary") &&
                iconButton.contains("haptics.perform(HapticTier.TAP)") &&
                iconButton.contains("appFocusRing") == false,
        )
    }

    @Test
    fun theme_global_indication_and_press_overlay_token_policy() {
        val theme = codeOf("ui/theme/Theme.kt")
        assertTrue(
            "OneFrameTheme 必须继续向 LocalIndication 提供 drawPressOverlay = true 的 AppFocusIndication",
            theme.contains("LocalIndication provides focusIndication") &&
                theme.contains("drawPressOverlay = true"),
        )
        val indication = codeOf("ui/theme/AppFocusIndication.kt")
        assertTrue(
            "AppFocusIndication 默认启用按压覆盖层并叠加 16% accent 与 12% onAccent 圆角覆盖层",
            indication.contains("drawPressOverlay: Boolean = true") &&
                indication.contains("if (drawPressOverlay && pressed)") &&
                indication.contains("AppFocusDefaults.PressOnAccentAlpha") &&
                indication.contains("AppFocusDefaults.PressAccentAlpha"),
        )
    }
}
