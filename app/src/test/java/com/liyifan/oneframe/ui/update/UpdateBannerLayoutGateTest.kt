/*
[INPUT]: 依赖 JUnit 4、Compose ui.unit.dp、java.io.File、test/testing.KotlinSourceScanner；依赖主源码 update.UpdateUiState、update.shouldAnnounceUpdateStatusInCard、ui.update 的 updateBannerTopOffset/updateBannerSearchInputHeight/updateBannerFolderActionRowHeight 与 ui.navigation.Routes，以及 ui/update/UpdatePrompt.kt、ui/navigation/AppTopBarObstruction.kt、ui/components/AppWindowInsets.kt、AppTopBar.kt、AppTopBarMetrics.kt 源码
[OUTPUT]: 导出 UpdateBannerLayoutGateTest（全局横幅与设置卡单源 liveRegion 判定；按 Search/Folder/带副标题/普通路由计算横幅偏移、目录路由叠加动态遮挡高度且 TV 纵向过扫描只由 appTopSafeInsets 叠加一次的纯规则；按字体倍率动态计算搜索输入框高度（1.0× 72dp、1.5× 86dp、2.0× 104dp 与 <1.0×/NaN/Infinity/负值兜底）的纯规则及调用方以 fontScale=1f 基准行高避免重复缩放的源码门禁；resolveGlobalBannerVisible 在播放页隐藏全局横幅的纯规则；横幅读取 CurrentAppRoute.route、AppTopBarObstruction.extraHeightDp 与 token 高度并共用 AppTopBarMetrics.computeAppTopBarExpandedHeight 源码门禁；错误提示中性样式与离开界面自动清理瞬时错误源码门禁；横幅进出场使用 Motion.Enter/Motion.Exit 与 short/micro spring 位移 token 且无 tween/MotionDuration/MotionEasing 源码门禁，9 个用例）
[POS]: test/ui/update 的更新提示布局与无障碍门禁。防止横幅与设置卡同时播报同一状态，锁定横幅按当前路由与字体倍率准确避开搜索输入框、目录副标题顶栏、第二操作行与目录动态顶栏遮挡、带副标题页面且不重复叠加 TV 过扫描，播放页不叠加全局横幅遮挡画面与拦截点击，并锁定横幅/设置卡错误提示使用中性 textSecondary 样式、离开界面自动清除瞬时错误以及搜索输入框避让高度不重复乘 fontScale；同时锁定横幅进出场使用 Motion.Enter/Motion.Exit 与 short/micro spring 位移 token（绑定 offsetY 像素变量而非整条高度）且无 tween/MotionDuration/MotionEasing。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.update

import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.navigation.Routes
import com.liyifan.oneframe.update.UpdateGlobalBannerKind
import com.liyifan.oneframe.update.UpdateUiState
import com.liyifan.oneframe.update.shouldAnnounceUpdateStatusInCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UpdateBannerLayoutGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }

    @Test
    fun card_status_announces_only_when_global_banner_is_hidden() {
        val idle = UpdateUiState(currentVersionName = "1.0.0")
        assertTrue(shouldAnnounceUpdateStatusInCard(idle))

        val found = UpdateUiState(currentVersionName = "1.0.0", availableVersionName = "1.1.0")
        assertFalse(shouldAnnounceUpdateStatusInCard(found))

        val downloading = found.copy(downloading = true, downloadProgress = 0.4f)
        assertFalse(shouldAnnounceUpdateStatusInCard(downloading))

        val waitingWifi = found.copy(waitingForWifi = true)
        assertFalse(shouldAnnounceUpdateStatusInCard(waitingWifi))

        val offline = found.copy(offlineMode = true)
        assertTrue(shouldAnnounceUpdateStatusInCard(offline))

        val skipped = found.copy(skippedVersion = "1.1.0")
        assertTrue(shouldAnnounceUpdateStatusInCard(skipped))
    }

    @Test
    fun banner_offset_follows_route_chrome_without_double_tv_overscan() {
        val normalTopBar = 64.dp
        val subtitledTopBar = 81.dp
        val searchInput = 72.dp
        val folderActionRow = 52.dp

        assertEquals(
            "普通页面只偏移顶栏内容高度",
            normalTopBar,
            updateBannerTopOffset(null, normalTopBar, subtitledTopBar, searchInput, folderActionRow),
        )
        assertEquals(
            "搜索页需偏移顶栏与搜索输入框高度",
            normalTopBar + searchInput,
            updateBannerTopOffset(Routes.SEARCH, normalTopBar, subtitledTopBar, searchInput, folderActionRow),
        )
        assertEquals(
            "目录页需偏移副标题顶栏与第二操作行高度",
            subtitledTopBar + folderActionRow,
            updateBannerTopOffset(Routes.FOLDER, normalTopBar, subtitledTopBar, searchInput, folderActionRow),
        )
        assertEquals(
            "带路径参数的目录路由同样按目录结构计算",
            subtitledTopBar + folderActionRow,
            updateBannerTopOffset(
                "folder/7?path=Movies",
                normalTopBar,
                subtitledTopBar,
                searchInput,
                folderActionRow,
            ),
        )
        assertEquals(
            "带副标题页面按副标题顶栏高度偏移",
            subtitledTopBar,
            updateBannerTopOffset(Routes.TAGS, normalTopBar, subtitledTopBar, searchInput, folderActionRow),
        )
        assertEquals(
            "TV 纵向过扫描由 appTopSafeInsets 提供，偏移规则不再叠加第二份",
            normalTopBar,
            updateBannerTopOffset(Routes.HOME, normalTopBar, subtitledTopBar, searchInput, folderActionRow),
        )
    }

    @Test
    fun banner_extra_heights_derive_from_existing_tokens() {
        assertEquals(48.dp + 4.dp, updateBannerFolderActionRowHeight(48.dp, 4.dp))
    }

    @Test
    fun banner_search_input_height_scales_with_font_scale() {
        val fieldMinHeight = 56.dp
        val labelLineHeight = 16.dp
        val inputLineHeight = 20.dp
        val fieldPadding = 8.dp
        val containerPadding = 8.dp

        assertEquals(
            "1.0× 字号搜索框保持上下容器内边距加 56dp 最小高度",
            72.dp,
            updateBannerSearchInputHeight(
                fieldMinHeight = fieldMinHeight,
                fontScale = 1f,
                labelLineHeight = labelLineHeight,
                inputLineHeight = inputLineHeight,
                fieldVerticalPadding = fieldPadding,
                containerVerticalPadding = containerPadding,
            ),
        )
        assertEquals(
            "2.0× 字号标签与输入双行撑高到 104dp，横幅不得覆盖输入框底部",
            104.dp,
            updateBannerSearchInputHeight(
                fieldMinHeight = fieldMinHeight,
                fontScale = 2f,
                labelLineHeight = labelLineHeight,
                inputLineHeight = inputLineHeight,
                fieldVerticalPadding = fieldPadding,
                containerVerticalPadding = containerPadding,
            ),
        )
        assertEquals(
            "1.5× 字号按行高线性增长",
            86.dp,
            updateBannerSearchInputHeight(
                fieldMinHeight = fieldMinHeight,
                fontScale = 1.5f,
                labelLineHeight = labelLineHeight,
                inputLineHeight = inputLineHeight,
                fieldVerticalPadding = fieldPadding,
                containerVerticalPadding = containerPadding,
            ),
        )
        assertEquals(
            "小于 1.0× 的倍率不低于 1.0× 基准高度",
            72.dp,
            updateBannerSearchInputHeight(
                fieldMinHeight = fieldMinHeight,
                fontScale = 0.8f,
                labelLineHeight = labelLineHeight,
                inputLineHeight = inputLineHeight,
                fieldVerticalPadding = fieldPadding,
                containerVerticalPadding = containerPadding,
            ),
        )
        assertEquals(
            "非法字体倍率回退 1.0× 基准高度",
            72.dp,
            updateBannerSearchInputHeight(
                fieldMinHeight = fieldMinHeight,
                fontScale = Float.NaN,
                labelLineHeight = labelLineHeight,
                inputLineHeight = inputLineHeight,
                fieldVerticalPadding = fieldPadding,
                containerVerticalPadding = containerPadding,
            ),
        )
        assertEquals(
            "无穷大字体倍率回退 1.0× 基准高度",
            72.dp,
            updateBannerSearchInputHeight(
                fieldMinHeight = fieldMinHeight,
                fontScale = Float.POSITIVE_INFINITY,
                labelLineHeight = labelLineHeight,
                inputLineHeight = inputLineHeight,
                fieldVerticalPadding = fieldPadding,
                containerVerticalPadding = containerPadding,
            ),
        )
        assertEquals(
            "负数字体倍率回退 1.0× 基准高度",
            72.dp,
            updateBannerSearchInputHeight(
                fieldMinHeight = fieldMinHeight,
                fontScale = -1.5f,
                labelLineHeight = labelLineHeight,
                inputLineHeight = inputLineHeight,
                fieldVerticalPadding = fieldPadding,
                containerVerticalPadding = containerPadding,
            ),
        )
        val update = codeOf("ui/update/UpdatePrompt.kt")
        assertTrue(
            "调用方必须以 fontScale=1f 的 Density 取未缩放基准行高，避免 toDp() 已乘 fontScale 后再乘一次",
            update.contains("Density(density.density, fontScale = 1f)") &&
                Regex("""with\(baseTextDensity\)\s*\{\s*MaterialTheme\.typography\.labelMedium\.lineHeight\.toDp\(\)\s*\}""")
                    .containsMatchIn(update) &&
                Regex("""with\(baseTextDensity\)\s*\{\s*MaterialTheme\.typography\.bodyMedium\.lineHeight\.toDp\(\)\s*\}""")
                    .containsMatchIn(update) &&
                !Regex("""with\(density\)\s*\{\s*MaterialTheme\.typography\.(labelMedium|bodyMedium)\.lineHeight\.toDp\(\)\s*\}""")
                    .containsMatchIn(update),
        )
    }

    @Test
    fun banner_offset_avoids_folder_dynamic_obstruction() {
        val normalTopBar = 64.dp
        val subtitledTopBar = 81.dp
        val searchInput = 72.dp
        val folderActionRow = 52.dp
        val folderBase = subtitledTopBar + folderActionRow

        assertEquals(
            "目录页搜索展开/多选操作栏写入的额外高度必须叠加到横幅偏移",
            folderBase + 48.dp,
            updateBannerTopOffset(
                route = Routes.FOLDER,
                normalTopBarHeight = normalTopBar,
                subtitledTopBarHeight = subtitledTopBar,
                searchInputHeight = searchInput,
                folderActionRowHeight = folderActionRow,
                folderObstructionHeight = 48.dp,
            ),
        )
        assertEquals(
            "带路径参数的目录路由同样叠加动态遮挡高度",
            folderBase + 96.dp,
            updateBannerTopOffset(
                route = "folder/7?path=Movies",
                normalTopBarHeight = normalTopBar,
                subtitledTopBarHeight = subtitledTopBar,
                searchInputHeight = searchInput,
                folderActionRowHeight = folderActionRow,
                folderObstructionHeight = 96.dp,
            ),
        )
        assertEquals(
            "负值动态遮挡高度按 0 处理，不得向上回拉横幅",
            folderBase,
            updateBannerTopOffset(
                route = Routes.FOLDER,
                normalTopBarHeight = normalTopBar,
                subtitledTopBarHeight = subtitledTopBar,
                searchInputHeight = searchInput,
                folderActionRowHeight = folderActionRow,
                folderObstructionHeight = (-12).dp,
            ),
        )
        assertEquals(
            "非目录路由忽略目录动态遮挡高度",
            normalTopBar,
            updateBannerTopOffset(
                route = Routes.HOME,
                normalTopBarHeight = normalTopBar,
                subtitledTopBarHeight = subtitledTopBar,
                searchInputHeight = searchInput,
                folderActionRowHeight = folderActionRow,
                folderObstructionHeight = 48.dp,
            ),
        )
        val obstruction = codeOf("ui/navigation/AppTopBarObstruction.kt")
        assertTrue(
            "AppTopBarObstruction 必须暴露可观察的 extraHeightDp 快照状态",
            obstruction.contains("object AppTopBarObstruction") &&
                obstruction.contains("var extraHeightDp: Float by mutableStateOf(0f)"),
        )
    }

    @Test
    fun global_banner_is_hidden_on_player_route() {
        assertFalse(
            "播放页路由不得叠加全局更新横幅",
            resolveGlobalBannerVisible(Routes.PLAYER, UpdateGlobalBannerKind.DOWNLOADING),
        )
        assertFalse(
            "带具体媒体 id 的播放页路由同样隐藏全局横幅",
            resolveGlobalBannerVisible("player/42", UpdateGlobalBannerKind.FOUND),
        )
        assertTrue(
            "非播放页存在横幅状态时显示全局横幅",
            resolveGlobalBannerVisible(Routes.HOME, UpdateGlobalBannerKind.DOWNLOADING),
        )
        assertFalse(
            "无横幅状态时任何路由都不显示横幅",
            resolveGlobalBannerVisible(Routes.HOME, null),
        )
        val update = codeOf("ui/update/UpdatePrompt.kt")
        assertTrue(
            "UpdateStatusBannerHost 必须经 isUpdateBannerVisible（调用 resolveGlobalBannerVisible）读取当前路由控制可见性且保留路由变化清理瞬时错误",
            update.contains("isUpdateBannerVisible(currentRoute, bannerKind, currentKey, dismissedKey)") &&
                update.contains("resolveGlobalBannerVisible(route, kind)") &&
                update.contains("route == Routes.PLAYER") &&
                update.contains("startsWith(") &&
                Regex(
                    """DisposableEffect\(currentRoute\)\s*\{\s*onDispose\s*\{\s*updateManager\.clearTransientError\(\)\s*\}""",
                ).containsMatchIn(update),
        )
    }

    @Test
    fun banner_is_offset_below_route_chrome_and_card_live_region_is_gated() {
        val update = codeOf("ui/update/UpdatePrompt.kt")
        assertTrue(
            "全局横幅必须位于状态栏安全区与按路由计算的顶栏偏移之后",
            update.contains(".windowInsetsPadding(appTopSafeInsets())") &&
                update.contains(".padding(top = bannerTopOffset)"),
        )
        assertTrue(
            "横幅必须读取当前路由并按路由选择顶栏高度与输入框/操作行高度",
            update.contains("CurrentAppRoute.route") &&
                update.contains("appTopBarHeight(hasSubtitle = false)") &&
                update.contains("appTopBarHeight(hasSubtitle = true)") &&
                update.contains("TextFieldDefaults.MinHeight") &&
                update.contains("AppComponentTokens.IconButtonSize") &&
                update.contains("updateBannerTopOffset("),
        )
        assertTrue(
            "横幅必须读取 AppTopBarObstruction 状态并传给偏移规则实现动态避让",
            update.contains("AppTopBarObstruction.extraHeightDp") &&
                update.contains(".extraHeightDp.dp") &&
                update.contains("folderObstructionHeight = folderObstructionHeight"),
        )
        assertTrue(
            "搜索输入框避让高度必须按当前字体倍率与 typography 行高动态计算",
            update.contains("LocalDensity.current") &&
                update.contains("density.fontScale") &&
                update.contains("MaterialTheme.typography.labelMedium.lineHeight.toDp()") &&
                update.contains("MaterialTheme.typography.bodyMedium.lineHeight.toDp()") &&
                !Regex(
                    """updateBannerSearchInputHeight\(\s*TextFieldDefaults\.MinHeight\s*\)""",
                ).containsMatchIn(update),
        )
        assertTrue(
            "TV 纵向过扫描只由 appTopSafeInsets 叠加一次，横幅偏移不再重复叠加",
            !update.contains("rememberTelevisionOverscanVertical") &&
                !update.contains("overscanVertical = televisionOverscanVertical"),
        )
        assertTrue(
            "UpdateSettingsCard 必须按全局横幅可见性决定是否声明 liveRegion",
            update.contains("val announceStatus = shouldAnnounceUpdateStatusInCard(state)") &&
                update.contains("if (announceStatus)") &&
                update.contains("Modifier.semantics { liveRegion = LiveRegionMode.Polite }"),
        )
        val insets = codeOf("ui/components/AppWindowInsets.kt")
        assertTrue(
            "AppWindowInsets 必须提供 appTopBarHeight(hasSubtitle) 并经共享纯规则计算顶栏内容高度",
            insets.contains("internal fun appTopBarHeight(hasSubtitle: Boolean = false): Dp") &&
                insets.contains("TopAppBarDefaults.TopAppBarExpandedHeight") &&
                insets.contains("computeAppTopBarExpandedHeight("),
        )
        val topBar = codeOf("ui/components/AppTopBar.kt")
        assertTrue(
            "AppTopBar 必须与 appTopBarHeight 共用 computeAppTopBarExpandedHeight 并按实际副标题传入 hasSubtitle",
            topBar.contains("computeAppTopBarExpandedHeight(") &&
                topBar.contains("hasSubtitle = subtitle != null"),
        )
        val metrics = codeOf("ui/components/AppTopBarMetrics.kt")
        assertTrue(
            "AppTopBarMetrics 必须持有换行阈值与顶栏高度纯规则",
            metrics.contains("internal fun computeAppTopBarExpandedHeight(") &&
                metrics.contains("internal fun shouldWrapAppTopBarText(") &&
                metrics.contains("APP_TOP_BAR_MAX_SUBTITLE_LINES"),
        )
    }

    @Test
    fun update_error_ui_uses_neutral_tokens_and_clears_transient_errors_on_leave() {
        val update = codeOf("ui/update/UpdatePrompt.kt")
        val bannerTint = Regex(
            """updateBannerIcon\(view\.kind\),\s*contentDescription = null,\s*tint = appColors\.(\w+)""",
            RegexOption.DOT_MATCHES_ALL,
        ).find(update)?.groupValues?.get(1)
        assertEquals("横幅图标统一使用中性 textSecondary，不得使用红色 error 或强调色", "textSecondary", bannerTint)
        val statusColor = Regex(
            """color = if \(state\.hasError\) \{\s*appColors\.(\w+)""",
        ).find(update)?.groupValues?.get(1)
        assertEquals("设置卡错误状态文字必须使用中性 textSecondary，不得使用红色 error", "textSecondary", statusColor)
        assertTrue(
            "横幅与设置卡离开组合时必须调用 clearTransientError 清除瞬时错误",
            Regex("""DisposableEffect\([^)]*\)\s*\{\s*onDispose\s*\{\s*updateManager\.clearTransientError\(\)\s*\}""")
                .findAll(update).count() >= 2,
        )
        assertTrue(
            "关闭横幅时同时清除瞬时错误",
            update.contains("updateManager.clearTransientError()") &&
                update.contains("dismissedKey = currentKey"),
        )
    }

    @Test
    fun banner_enter_exit_uses_motion_tokens_without_tween() {
        val update = codeOf("ui/update/UpdatePrompt.kt")
        val host = update.substring(
            update.indexOf("fun UpdateStatusBannerHost("),
            update.indexOf("internal fun resolveGlobalBannerVisible("),
        )
        val enterSlide = Regex(
            """slideInVertically\(animationSpec = Motion\.shortSpring<IntOffset>\(\)\)\s*\{\s*bannerEnterOffsetPx\s*\}""",
        )
        val exitSlide = Regex(
            """slideOutVertically\(animationSpec = Motion\.microSpring<IntOffset>\(\)\)\s*\{\s*bannerExitOffsetPx\s*\}""",
        )
        assertTrue(
            "横幅进入必须淡入并用 Motion.Enter 与 Motion.shortSpring 位移，且 lambda 绑定 offsetY 变量",
            host.contains("fadeIn(animationSpec = Motion.Enter.spec)") &&
                host.contains(
                    "val bannerEnterOffsetPx = remember(density) { with(density) { Motion.Enter.offsetY.roundToPx() } }",
                ) &&
                enterSlide.containsMatchIn(host),
        )
        assertTrue(
            "横幅退出必须淡出并用 Motion.Exit 与 Motion.microSpring 位移，且 lambda 绑定 offsetY 变量",
            host.contains("fadeOut(animationSpec = Motion.Exit.spec)") &&
                host.contains(
                    "val bannerExitOffsetPx = remember(density) { with(density) { Motion.Exit.offsetY.roundToPx() } }",
                ) &&
                exitSlide.containsMatchIn(host),
        )
        assertFalse(
            "横幅进出场位移不得再使用整条横幅高度的 -it",
            host.contains("-it"),
        )
        assertFalse(
            "横幅动效不得再使用 tween、MotionDuration 或 MotionEasing",
            update.contains("tween(") ||
                update.contains("MotionDuration.") ||
                update.contains("MotionEasing."),
        )
    }
}
