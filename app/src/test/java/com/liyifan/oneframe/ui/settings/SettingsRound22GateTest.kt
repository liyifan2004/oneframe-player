/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 domain/SubtitleStylePolicy.kt、ui/settings 下 SettingsLibraryStatsSection.kt、SettingsComponents.kt、SettingsResetSection.kt、SettingsCacheSection.kt、SettingsResetViewModel.kt、SettingsCacheViewModel.kt、SettingsLabelMappings.kt、SubtitlePreviewSection.kt、ui/player/PlayerScreenLayout.kt、ui/theme/Color.kt、ui/components/AppOutlinedTextField.kt、drawable/ic_notification_oneframe.xml、values/values-en 的 strings_settings.xml 与 docs/design-system.md
[OUTPUT]: 导出 SettingsRound22GateTest（统计已导入文件夹专用复数、应用图标选中卡勾选徽标、设计规范 v3.1 主题/语义 token/形状/布局基线/组件清单/禁忌与实现同构、设置备份确认列出应用语言、字幕无背景/描边透明与琥珀色资源源码、字幕预览中灰暖调纯色底四色文字 ≥4.5:1 对比度与设计规范 §1.7 token 登记门禁、设计规范 §1.8 隐藏标签槽 token 迁移与通知图标资源引用同步、恢复默认与缓存清理 ViewModel 作用域门禁，共 8 个用例）
[POS]: test/ui/settings 的第二十二轮验收回归门禁。锁定图表/文案/字幕样式与异步操作作用域的验收修复，防止统计单位、选中态单一颜色线索、设计规范 v3.1 契约失同步、备份确认遗漏语言、字幕假透明/禁用青色、字幕预览渐变亮底或绿色低对比不可读与组合作用域任务丢失复发。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsRound22GateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun rawSource(path: String): String = if (path == "ui/player/PlayerScreenLayout.kt") {
        KotlinSourceScanner.playerScreenLayoutSource(mainJavaDir, mask = false)
    } else {
        KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
            .readText(Charsets.UTF_8)
    }

    private fun codeOf(path: String): String = KotlinSourceScanner.maskNonCode(rawSource(path))

    private fun resource(relativePath: String): String {
        val candidates = listOf(
            File(workingDir, "src/main/res/$relativePath"),
            File(workingDir, "app/src/main/res/$relativePath"),
        )
        return candidates.first { it.isFile }.readText(Charsets.UTF_8)
    }

    private fun stringValue(xml: String, name: String): String = Regex("""<string name="$name">([^<]*)</string>""").find(xml)?.groupValues?.get(1).orEmpty()

    private fun pluralItems(xml: String, name: String): Map<String, String> {
        val block = Regex("""<plurals name="$name">([\s\S]*?)</plurals>""")
            .find(xml)?.groupValues?.get(1).orEmpty()
        return Regex("""<item quantity="([^"]+)">([^<]*)</item>""").findAll(block)
            .associate { match -> match.groupValues[1] to match.groupValues[2] }
    }

    private fun designSystemDoc(): String {
        val candidates = buildList {
            add(File(workingDir, "docs/design-system.md"))
            var cursor: File? = workingDir
            while (cursor != null) {
                add(File(cursor, "docs/design-system.md"))
                cursor = cursor.parentFile
            }
        }
        return candidates.first { it.isFile }.readText(Charsets.UTF_8)
    }

    @Test
    fun imported_folders_stat_uses_dedicated_folder_plural() {
        val stats = rawSource("ui/settings/SettingsLibraryStatsSection.kt")
        val labelIndex = stats.indexOf("R.string.settings_stats_imported_folders_label")
        assertTrue("找不到已导入文件夹统计项", labelIndex >= 0)
        val folderBlock = stats.substring(labelIndex, (labelIndex + 420).coerceAtMost(stats.length))
        assertTrue(
            "已导入文件夹必须使用文件夹专用复数资源而非通用条目复数",
            folderBlock.contains("R.plurals.settings_stats_folders_count_format") &&
                !folderBlock.contains("R.plurals.settings_stats_count_format"),
        )
        val totalBlock = stats.substring(
            stats.indexOf("R.string.settings_stats_total_label"),
            stats.indexOf("R.string.settings_stats_used_label"),
        )
        assertTrue(
            "媒体总数继续使用通用条目复数资源",
            totalBlock.contains("R.plurals.settings_stats_count_format"),
        )
        val zh = pluralItems(resource("values/strings_settings.xml"), "settings_stats_folders_count_format")
        val en = pluralItems(resource("values-en/strings_settings.xml"), "settings_stats_folders_count_format")
        assertEquals("中文单数值单位与媒体总数一致，不重复标签文件夹", "%1\$d 个", zh["one"])
        assertEquals("中文复数值单位与媒体总数一致，不重复标签文件夹", "%1\$d 个", zh["other"])
        assertEquals("英文单数值只保留数字避免 Imported folders / 1 folder 重复", "%1\$d", en["one"])
        assertEquals("英文复数值只保留数字避免 Imported folders / 4 folders 重复", "%1\$d", en["other"])
    }

    @Test
    fun selected_app_icon_card_shows_decorative_check_badge_without_layout_shift() {
        val components = rawSource("ui/settings/SettingsComponents.kt")
        val cardStart = components.indexOf("private fun AppIconStyleCard(")
        val cardEnd = components.indexOf("private fun AppIconStylePreview(", cardStart)
        assertTrue("找不到 AppIconStyleCard 实现", cardStart >= 0 && cardEnd > cardStart)
        val card = components.substring(cardStart, cardEnd)
        assertTrue(
            "选中图标卡必须叠加右上角 Check 徽标作为非颜色状态线索",
            card.contains("if (selected) {") &&
                card.contains(".align(Alignment.TopEnd)") &&
                card.contains("AppIcons.Check") &&
                card.contains("contentDescription = null") &&
                card.contains("appDesignPalette.onAccent"),
        )
        assertTrue(
            "徽标为装饰节点且叠加在填充宽度的 Box 内，不改变三列布局与卡片高度",
            card.contains("clearAndSetSemantics { }") &&
                card.contains("Box(modifier = Modifier.fillMaxWidth())") &&
                card.contains(".size(AppSize.SelectionBadgeSize)") &&
                card.contains("AppIconSize.s12"),
        )
        assertTrue(
            "选中语义继续由 RadioButton selectable 与 accent 描边表达",
            card.contains("selectable(") &&
                card.contains("role = Role.RadioButton") &&
                card.contains("selectableCardBorder(selected = selected, shape = shape)"),
        )
    }

    private fun designSystemVersionAtLeast(doc: String, major: Int, minor: Int): Boolean {
        val match = Regex("""(?m)^\s*version:\s*(\d+)\.(\d+)""").find(doc) ?: return false
        val currentMajor = match.groupValues[1].toInt()
        val currentMinor = match.groupValues[2].toInt()
        return currentMajor > major || (currentMajor == major && currentMinor >= minor)
    }

    @Test
    fun design_system_doc_v31_syncs_theme_color_shape_and_component_truth() {
        val doc = designSystemDoc()
        assertDocVersionAndThemePalette(doc)
        assertDocSemanticAndShapeTokens(doc)
        assertDocLayoutBaseline(doc)
        assertDocComponentAndTabooRules(doc)
    }

    private fun assertDocVersionAndThemePalette(doc: String) {
        assertTrue(
            "设计规范版本为 3.1 且变更记录按版本倒序",
            designSystemVersionAtLeast(doc, 3, 1) &&
                doc.contains("| 3.1 | active |") &&
                doc.contains("| 3.0 | active |"),
        )
        val themeSection = doc.substringAfter("### 1.1 主题模式与强调色")
            .substringBefore("### 1.2")
        assertTrue(
            "§1.1 登记 4 模式 × 3 强调色与禁止冷蓝色相",
            themeSection.contains("`system` / `light` / `dark` / `black`") &&
                themeSection.contains("`amber`（默认）/ `moss` / `berry`") &&
                themeSection.contains("禁止色相 | 任何冷蓝色相"),
        )
    }

    private fun assertDocSemanticAndShapeTokens(doc: String) {
        val semanticSection = doc.substringAfter("### 1.3 语义 Token 表")
            .substringBefore("### 1.4")
        assertTrue(
            "§1.3 固定 18 个语义 token 且不设 success 色",
            semanticSection.contains("18 个固定名字") &&
                semanticSection.contains("`onAccentSoft`") &&
                semanticSection.contains("`borderControl`") &&
                semanticSection.contains("不设 `success` 颜色"),
        )
        val shapeSection = doc.substringAfter("## 3. 形状")
            .substringBefore("## 4.")
        assertTrue(
            "§3 登记五档圆角与图标按钮热区 48dp/视觉 40dp",
            shapeSection.contains("| `radiusSmall` | 8dp |") &&
                shapeSection.contains("| `radiusControl` | 12dp |") &&
                shapeSection.contains("| `radiusCard` | 16dp |") &&
                shapeSection.contains("| `radiusSheet` | 24dp |") &&
                shapeSection.contains("| `radiusPill` |") &&
                shapeSection.contains("| 图标按钮热区 / 视觉 | 48dp / 40dp |"),
        )
    }

    private fun assertDocLayoutBaseline(doc: String) {
        val spacingSection = doc.substringAfter("### 4.2 布局基线（强制）")
            .substringBefore("## 5.")
        assertTrue(
            "§4.2 登记页面 20dp、列表行 16/12dp、分组 24dp、卡片 16dp、顶栏 56dp 与底部导航 56dp",
            spacingSection.contains("| 页面左右留白 | 20dp（`s5`） |") &&
                spacingSection.contains("| 列表行左右 / 上下内边距 | 16dp（`s4`） / 12dp（`s3`） |") &&
                spacingSection.contains("| 分组之间 | 24dp（`s6`） |") &&
                spacingSection.contains("| 卡片内边距 | 16dp（`s4`） |") &&
                spacingSection.contains("| 顶栏高度 | 56dp，左右内边距 20dp |") &&
                spacingSection.contains("| 底部导航栏高度 | 56dp + 导航栏安全区 |"),
        )
    }

    private fun assertDocComponentAndTabooRules(doc: String) {
        val componentSection = doc.substringAfter("## 13. 组件清单")
            .substringBefore("## 14.")
        assertTrue(
            "§13 登记 AppButton 五变体（含 Neutral 中性文字按钮）、AppTopBar 无底线、AppSwitch/AppCheckbox/AppRadio 与 AppConfirmSheet 默认焦点在取消",
            componentSection.contains(
                "| `AppButton` | 文字按钮唯一组件 | `primary` / `secondary` / `destructive` / `ghost` / `neutral` |",
            ) &&
                componentSection.contains("| `AppTopBar` | 页面顶栏 |") &&
                componentSection.contains("`bg` 底、无底线、标题 `textPrimary`、副标题 `textSecondary`") &&
                componentSection.contains("| `AppSwitch` | 布尔开关 |") &&
                componentSection.contains("| `AppCheckbox` / `AppRadio` |") &&
                componentSection.contains("默认焦点在取消；可下滑关闭"),
        )
        assertTrue(
            "§15 设计禁忌禁止 Material 3 外观、冷蓝与旧九套主题",
            doc.substringAfter("## 15. 设计禁忌（清单）")
                .substringBefore("## 16.")
                .let { section ->
                    section.contains("禁止使用 Material 3 组件外观") &&
                        section.contains("禁止冷蓝色相、旧九套主题色板")
                },
        )
    }

    @Test
    fun settings_backup_confirm_copy_lists_app_language_in_both_locales() {
        val zh = stringValue(resource("values/strings_settings.xml"), "settings_backup_confirm_message")
        val en = stringValue(resource("values-en/strings_settings.xml"), "settings_backup_confirm_message")
        assertTrue(zh.contains("应用语言（导入后界面语言会切换）"))
        assertTrue(en.contains("app language (the interface language switches after import)"))
        assertTrue(zh.contains("主题") && zh.contains("字幕") && zh.contains("应用图标样式"))
        assertTrue(en.contains("theme") && en.contains("subtitles") && en.contains("app icon style"))
    }

    @Test
    fun subtitle_style_uses_transparent_none_outline_and_amber_instead_of_cyan() {
        val zh = resource("values/strings_settings.xml")
        val en = resource("values-en/strings_settings.xml")
        assertTrue(zh.contains("name=\"settings_subtitle_color_amber\">琥珀</string>"))
        assertTrue(en.contains("name=\"settings_subtitle_color_amber\">Amber</string>"))
        assertFalse(zh.contains("settings_subtitle_color_cyan"))
        assertFalse(en.contains("settings_subtitle_color_cyan"))
        assertFalse(zh.contains("青色"))
        assertFalse(en.contains(">Cyan<"))
        val mappings = rawSource("ui/settings/SettingsLabelMappings.kt")
        assertTrue(mappings.contains("SubtitleTextColor.AMBER -> R.string.settings_subtitle_color_amber"))
        assertFalse(mappings.contains("CYAN"))
        val policy = rawSource("domain/SubtitleStylePolicy.kt")
        assertTrue(
            "NONE 与 OUTLINE 背景必须真透明且 OUTLINE 使用描边边线类型",
            policy.contains("NONE(\"none\", SUBTITLE_COLOR_TRANSPARENT, SubtitleEdgeType.NONE)") &&
                policy.contains("OUTLINE(\"outline\", SUBTITLE_COLOR_TRANSPARENT, SubtitleEdgeType.OUTLINE)"),
        )
        assertTrue(
            "旧 cyan 存储值映射为 AMBER，枚举只保留暖调/中性色且标签经资源键注入",
            policy.contains("AMBER(\"amber\", 0xFFFFD54F.toInt())") &&
                policy.contains("if (raw == LEGACY_SUBTITLE_COLOR_CYAN_STORAGE_KEY) return SubtitleTextColor.AMBER") &&
                policy.contains("DomainStringKey.SUBTITLE_COLOR_AMBER") &&
                !policy.contains("SubtitleTextColor.CYAN") &&
                !policy.contains("CYAN(\""),
        )
        val preview = rawSource("ui/settings/SubtitlePreviewSection.kt")
        assertTrue(
            "字幕预览继续从 SubtitleStylePolicy 解析前景/背景/描边而不写死底色",
            preview.contains("val captionStyle = resolved.captionStyle") &&
                preview.contains("Color(captionStyle.backgroundColor)") &&
                preview.contains("captionStyle.edgeType == SubtitleEdgeType.OUTLINE"),
        )
        val colors = rawSource("ui/theme/Color.kt")
        assertTrue(
            "字幕预览样张必须使用中灰暖调纯色底，不使用渐变且删除亮画面暗部 token",
            preview.contains("background(MediaOverlayTokens.SubtitlePreviewBackground)") &&
                !preview.contains("Brush") &&
                !preview.contains("linearGradient") &&
                !preview.contains("SubtitlePreviewBackdropDim") &&
                !preview.contains("background(Color.Black)") &&
                colors.contains("val SubtitlePreviewBackground = Color(0xFF5E5953)") &&
                !colors.contains("SubtitlePreviewBackdropDim"),
        )
        val player = rawSource("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "播放器外挂字幕继续直接应用策略的背景与描边参数",
            player.contains("captionStyle.backgroundColor") &&
                player.contains("SubtitleEdgeType.OUTLINE -> CaptionStyleCompat.EDGE_TYPE_OUTLINE"),
        )
    }

    private fun relativeLuminance(hex: String): Double {
        val clean = hex.removePrefix("#")
        fun channel(offset: Int): Double {
            val value = clean.substring(offset, offset + 2).toInt(16) / 255.0
            return if (value <= 0.03928) value / 12.92 else Math.pow((value + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(0) + 0.7152 * channel(2) + 0.0722 * channel(4)
    }

    private fun contrastRatio(first: String, second: String): Double {
        val firstLuminance = relativeLuminance(first)
        val secondLuminance = relativeLuminance(second)
        return (maxOf(firstLuminance, secondLuminance) + 0.05) /
            (minOf(firstLuminance, secondLuminance) + 0.05)
    }

    @Test
    fun subtitle_preview_solid_backdrop_meets_contrast_and_design_doc_registers_token() {
        val colors = rawSource("ui/theme/Color.kt")
        val match = Regex("""val SubtitlePreviewBackground = Color\(0xFF([0-9A-Fa-f]{6})\)""")
            .find(colors)
        assertTrue("Color.kt 必须定义中灰暖调 SubtitlePreviewBackground 纯色 token", match != null)
        val backdrop = match!!.groupValues[1].uppercase()
        assertEquals("字幕预览底色为中灰暖调 #5E5953", "5E5953", backdrop)
        val policy = rawSource("domain/SubtitleStylePolicy.kt")
        val expectedTextColors = listOf(
            "WHITE(\"white\", 0xFFFFFFFF.toInt())" to "FFFFFF",
            "YELLOW(\"yellow\", 0xFFFFEB3B.toInt())" to "FFEB3B",
            "AMBER(\"amber\", 0xFFFFD54F.toInt())" to "FFD54F",
            "GREEN(\"green\", 0xFFC8E6C9.toInt())" to "C8E6C9",
        )
        expectedTextColors.forEach { (declaration, textColor) ->
            assertTrue("SubtitleStylePolicy 必须声明 $declaration", policy.contains(declaration))
            assertTrue(
                "字幕前景色 #$textColor 对预览底色对比度必须 ≥4.5:1",
                contrastRatio(textColor, backdrop) >= 4.5,
            )
        }
        assertTrue(
            "黑色描边阴影在暖灰底上保持可辨（非文本图形 ≥3:1）",
            contrastRatio("000000", backdrop) >= 3.0,
        )
        val doc = designSystemDoc()
        val overlaySection = doc.substringAfter("### 1.7 媒体覆盖层组件 Token（例外层）")
            .substringBefore("### 1.8")
        assertTrue(
            "设计规范 v3.1 在 §1.7 登记字幕预览纯色底 token 与 #5E5953 值",
            designSystemVersionAtLeast(doc, 3, 1) &&
                doc.contains("| 3.1 | active |") &&
                overlaySection.contains("| `SubtitlePreviewBackground` | `#5E5953` | 字幕样式预览纯色底。 |"),
        )
    }

    @Test
    fun design_system_doc_v31_migrates_legacy_tokens_and_keeps_notification_icon_resource() {
        val doc = designSystemDoc()
        assertTrue(
            "设计规范版本为 3.1 且变更记录含兼容过渡说明",
            designSystemVersionAtLeast(doc, 3, 1) &&
                doc.contains("| 3.1 | active |") &&
                doc.contains("**兼容过渡（W0）**"),
        )
        val migrationSection = doc.substringAfter("### 1.8 颜色迁移对照")
            .substringBefore("### 1.9")
        assertTrue(
            "§1.8 将 hiddenLabelSlotColor 等旧派生色标记为删除并改由 surfaceSunken/textTertiary 表达",
            migrationSection.contains(
                "| `hiddenLabelSlotColor` / `thumbnailPlaceholderIcon` / `playerAudioSeekBarColors` | 删除 | 由 `surfaceSunken`、`textTertiary`、新进度 token 直接表达。 |",
            ),
        )
        val colors = rawSource("ui/theme/Color.kt")
        assertTrue(
            "Color.kt 在 W0 兼容过渡期保留 hiddenLabelSlotColor 兼容扩展别名",
            colors.contains("val AppColors.hiddenLabelSlotColor: Color"),
        )
        val textField = rawSource("ui/components/AppOutlinedTextField.kt")
        assertTrue(
            "隐藏标签槽按新规范使用 AppTransparent 透明占位，不再引用已删除的 hiddenLabelSlotColor",
            textField.contains("AppTransparent") &&
                textField.contains("clearAndSetSemantics { }") &&
                !textField.contains("appColors.hiddenLabelSlotColor"),
        )
        val notification = resource("drawable/ic_notification_oneframe.xml")
        assertTrue(
            "通知小图标描边取 @android:color/white",
            notification.contains("@android:color/white"),
        )
        val iconSection = doc.substringAfter("### 6.1 规格")
            .substringBefore("### 6.2")
        assertTrue(
            "§6.1 规定 Lucide 透明填充与唯一实心例外 Star，着色只用语义 token",
            iconSection.contains("透明填充；唯一例外 `Star` 为实心变体") &&
                iconSection.contains("着色只用语义 token"),
        )
    }

    @Test
    fun reset_and_cache_operations_run_in_viewmodel_scope_with_retained_events() {
        listOf(
            "ui/settings/SettingsResetSection.kt",
            "ui/settings/SettingsCacheSection.kt",
        ).forEach { path ->
            val code = codeOf(path)
            assertFalse("$path 不得再用 rememberCoroutineScope 承载异步任务", code.contains("rememberCoroutineScope"))
            assertTrue("$path 必须收集 ViewModel 状态", code.contains("collectAsStateWithLifecycle()"))
            assertTrue(
                "$path 必须经一次性事件队列投递全局提示并按 id 消费",
                code.contains("consumeEvent") &&
                    code.contains("clearEvents") &&
                    code.contains("shouldClearSettingsEventsOnDispose"),
            )
        }
        val resetViewModel = codeOf("ui/settings/SettingsResetViewModel.kt")
        assertTrue(
            "恢复默认 ViewModel 必须在 viewModelScope + IO 直接执行可撤销重置并保留进行中与失败事件状态",
            resetViewModel.contains("viewModelScope.launch") &&
                resetViewModel.contains("withContext(ioDispatcher)") &&
                resetViewModel.contains("MutableStateFlow") &&
                resetViewModel.contains("throw cancelled") &&
                resetViewModel.contains("resetToDefaultsUndoable(") &&
                !resetViewModel.contains("val confirming") &&
                resetViewModel.contains("val resetting") &&
                resetViewModel.contains("val events: List<SettingsOperationEvent>"),
        )
        val cacheViewModel = codeOf("ui/settings/SettingsCacheViewModel.kt")
        assertTrue(
            "缓存 ViewModel 必须在 viewModelScope + IO 执行读取/清除并保留 usage/clearing 与事件状态",
            cacheViewModel.contains("viewModelScope.launch") &&
                cacheViewModel.contains("withContext(ioDispatcher)") &&
                cacheViewModel.contains("MutableStateFlow") &&
                cacheViewModel.contains("throw cancelled") &&
                cacheViewModel.contains("val clearing") &&
                cacheViewModel.contains("val events: List<SettingsOperationEvent>"),
        )
        val cacheSection = rawSource("ui/settings/SettingsCacheSection.kt")
        assertTrue(
            "缓存清理入口继续在屏幕恢复时刷新并经全局提示总线投递结果事件",
            cacheSection.contains("LifecycleResumeEffect(cacheViewModel)") &&
                cacheSection.contains("cacheViewModel.refresh()") &&
                cacheSection.contains("AppNoticeBus.post(settingsOperationNotice(\"settings-cache\", event))") &&
                !cacheSection.contains("showSnackbar("),
        )
        val resetSection = rawSource("ui/settings/SettingsResetSection.kt")
        assertTrue(
            "恢复默认结果经全局提示总线投递且重建后保留未消费事件",
            resetSection.contains("AppNoticeBus.post(settingsOperationNotice(\"settings-reset\", event))") &&
                resetSection.contains("resetViewModel.consumeEvent(event.id)") &&
                !resetSection.contains("showSnackbar("),
        )
    }
}
