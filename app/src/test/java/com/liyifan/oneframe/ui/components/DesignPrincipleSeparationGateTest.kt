/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/components、ui/settings、ui/update、ui/importflow 与 ui/home 受改动源码
[OUTPUT]: 导出 DesignPrincipleSeparationGateTest（静态卡片/状态徽标/内层信息行/全局更新横幅/受限访问横幅/分组头无外框、可点击对象保留描边、分组头操作位于行尾右侧、Hero 不重复顶部百分比、受改动文件无内联字重，6 个用例；LongPressInfoRow 不得嵌套 Surface 或额外底色）
[POS]: test/ui/components 的设计原则源码门禁。锁定「外框只留给可操作对象」与「分隔由弱到强」在共享卡片、状态徽标、横幅与首页分组头上的落地，防止静态容器回退到非交互描边。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DesignPrincipleSeparationGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun rawSource(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .readText(Charsets.UTF_8)

    private fun codeOf(path: String): String = KotlinSourceScanner.maskNonCode(rawSource(path))

    @Test
    fun static_and_clickable_cards_follow_flat_surface_separation() {
        val code = codeOf("ui/components/AppCardContainer.kt")
        val staticStart = code.indexOf("fun AppCardContainer(")
        assertTrue("应找到 AppCardContainer", staticStart >= 0)
        val staticBody = code.substring(staticStart)
        assertTrue(
            "静态 AppCardContainer 不描边、不投影，靠 surface 与 surfaceSunken 色阶分层",
            !staticBody.contains("BorderStroke") &&
                !staticBody.contains("border =") &&
                staticBody.contains("palette.surfaceSunken") &&
                staticBody.contains("palette.surface") &&
                staticBody.contains("AppShapeCard") &&
                staticBody.contains("AppComponentTokens.NoElevation"),
        )
        assertTrue(
            "死代码 AppCardClickableContainer 已删除",
            !code.contains("fun AppCardClickableContainer("),
        )
        val surface = codeOf("ui/components/AppClickableSurface.kt")
        assertTrue(
            "可点击表面按下 0.98 并切换 surfaceSunken 底，焦点环按 shape 推导",
            surface.contains("SURFACE_PRESS_SCALE = 0.98f") &&
                surface.contains("animationSpec = Motion.micro") &&
                surface.contains("palette.surfaceSunken") &&
                surface.contains("rememberAppFocusIndication("),
        )
    }

    @Test
    fun watch_status_badge_has_no_border_but_clickable_tags_keep_border() {
        val code = codeOf("ui/components/MediaStatusIndicators.kt")
        val badgeStart = code.indexOf("fun WatchStatusBadge(")
        val tagsStart = code.indexOf("fun MediaTagChips(", badgeStart)
        assertTrue("应找到 WatchStatusBadge 与 MediaTagChips", badgeStart >= 0 && tagsStart > badgeStart)
        val badgeBody = code.substring(badgeStart, tagsStart)
        assertFalse(
            "非交互 WatchStatusBadge 不得描边，仅保留底色、图标与文字",
            badgeBody.contains("BorderStroke") || badgeBody.contains("border ="),
        )
        assertTrue(
            "WatchStatusBadge 保留状态底色与内容色，播放中状态不借 PlayArrow",
            badgeBody.contains("background(container)") &&
                badgeBody.contains("color = content") &&
                !badgeBody.contains("AppIcons.PlayArrow"),
        )
        val tagsBody = code.substring(tagsStart)
        assertTrue(
            "可点击标签与添加入口保留 borderControl 描边标识可操作性",
            tagsBody.contains("border(AppComponentTokens.HairlineWidth, palette.borderControl, shape)"),
        )
    }

    @Test
    fun static_inner_row_and_banners_use_fill_separation_without_border() {
        val settings = codeOf("ui/settings/SettingsComponents.kt")
        val rowStart = settings.indexOf("internal fun LongPressInfoRow(")
        val rowEnd = settings.indexOf("internal fun Modifier.selectableCardBorder(", rowStart)
        assertTrue("应找到 LongPressInfoRow 块", rowStart >= 0 && rowEnd > rowStart)
        val rowBody = settings.substring(rowStart, rowEnd)
        assertFalse(
            "LongPressInfoRow 内层信息行不得描边",
            rowBody.contains("BorderStroke") || rowBody.contains("border ="),
        )
        assertFalse(
            "LongPressInfoRow 不得在 SettingsCard 内再包 Surface 或嵌套底色，避免卡片套卡片",
            rowBody.contains("Surface(") || rowBody.contains("appColors.surfaceElevated"),
        )
        assertTrue(
            "LongPressInfoRow 直接铺陈在卡片表面并保留单选组与区块描述",
            rowBody.contains(".selectableGroup()") &&
                rowBody.contains("contentDescription = sectionTitle"),
        )

        val importCode = codeOf("ui/importflow/ImportComponents.kt")
        val bannerStart = importCode.indexOf("internal fun LimitedAccessBanner(")
        val bannerEnd = importCode.indexOf("private val GroupedCornerRadius", bannerStart)
        assertTrue("应找到 LimitedAccessBanner 块", bannerStart >= 0 && bannerEnd > bannerStart)
        val bannerBody = importCode.substring(bannerStart, bannerEnd)
        assertFalse(
            "LimitedAccessBanner 不得描边",
            bannerBody.contains("BorderStroke") || bannerBody.contains("border ="),
        )
        assertTrue("LimitedAccessBanner 保留底色分层", bannerBody.contains("appDesignPalette.surfaceSunken"))

        val updateCode = codeOf("ui/update/UpdatePrompt.kt")
        assertFalse(
            "全局更新横幅不得使用 BorderStroke 外框",
            updateCode.contains("BorderStroke") || updateCode.contains("border ="),
        )
        val updateRaw = rawSource("ui/update/UpdatePrompt.kt")
        val updateBannerStart = updateRaw.indexOf("UpdateGlobalBannerKind")
        assertTrue("UpdatePrompt 仍保留更新横幅", updateBannerStart >= 0)
        assertTrue("全局更新横幅保留 surfaceElevated 底色容器", updateCode.contains("appColors.surfaceElevated"))
    }

    @Test
    fun folder_group_header_uses_spacing_hierarchy_and_trailing_action() {
        val code = codeOf("ui/home/HomeComponents.kt")
        val start = code.indexOf("internal fun FolderGroupHeader(")
        val end = code.indexOf("internal fun EmptyHome(", start)
        assertTrue("应找到 FolderGroupHeader 块", start >= 0 && end > start)
        val body = code.substring(start, end)
        assertFalse(
            "FolderGroupHeader 不得包外框或卡片 Surface",
            body.contains("BorderStroke") || body.contains("Surface("),
        )
        assertTrue(
            "FolderGroupHeader 以留白与标题层级分组并保留 heading 语义",
            body.contains(".padding(vertical = AppSpacing.tightGap)") &&
                body.contains("AppTextStyles.heading") &&
                body.contains(".semantics { heading() }") &&
                body.contains("AppButton("),
        )
        assertFalse(
            "FolderGroupHeader 合并操作不再单独占用下一行",
            body.contains("horizontalArrangement = Arrangement.End"),
        )
    }

    @Test
    fun continue_hero_does_not_repeat_percentage_at_top() {
        val code = codeOf("ui/home/HomeHeroCard.kt")
        val start = code.indexOf("internal fun ContinueHeroCard(")
        val end = code.indexOf("@Composable\nprivate fun HeroPrimaryButton(", start)
        assertTrue("应找到 ContinueHeroCard 块", start >= 0 && end > start)
        val body = code.substring(start, end)
        assertFalse(
            "Hero 顶部不得再渲染重复百分比，百分比只在底部进度块出现",
            body.contains("home_watched_percent_format") || body.contains("watchedPercent"),
        )
        assertTrue(
            "Hero 底部保留进度文案与进度条",
            body.contains("watchedProgress") && body.contains("PlaybackProgressBar("),
        )
    }

    @Test
    fun owned_components_do_not_introduce_inline_font_weight() {
        val ownedPaths = listOf(
            "ui/components/AppCardContainer.kt",
            "ui/components/AppOutlinedTextField.kt",
            "ui/components/ChoiceChip.kt",
            "ui/components/FilterChips.kt",
            "ui/components/MediaStatusIndicators.kt",
            "ui/settings/SettingsComponents.kt",
            "ui/about/AboutScreen.kt",
            "ui/update/UpdatePrompt.kt",
            "ui/importflow/ImportComponents.kt",
            "ui/home/HomeComponents.kt",
            "ui/home/HomeRails.kt",
        )
        val violations = ownedPaths.filter { path -> codeOf(path).contains("fontWeight") }
        assertTrue(
            "受改动组件不得引入内联 FontWeight：$violations",
            violations.isEmpty(),
        )
    }
}
