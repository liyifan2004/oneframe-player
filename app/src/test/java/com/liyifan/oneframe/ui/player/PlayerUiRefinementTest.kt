/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 ui.player（GestureHintItem、gestureHintItems）与 ui.theme（MediaOverlayTokens）；读取 ui/player 的 PlayerScreenLayout、PlayerOverlays、PlayerControls、PlayerLockOverlay、PlayerAudioLayout、PlayerStateViews、PlayerSettingsSpeedSection、TrackSelectionSheet、BrightnessTimerSheets、VolumeSheets、PlayerSettingsSheet 与中英 strings_player.xml
[OUTPUT]: 导出 PlayerUiRefinementTest（手势提示顶栏槽位与逐项卡片样式、音频封面无描边与标题层级及 tonal 占位徽章、视频顶栏与常驻标题共用 PlayerTitleHeader（display 文件名去扩展名 + caption 已导入文件夹名加相对路径单行元数据，文件夹名缺失时退回相对路径）、控制层主播放键 72dp、步进按钮自适应胶囊 52dp 最小高度/宽度与 28dp 圆形焦点圆角、48dp 次级按钮及等宽时间工具行、终态/错误遮罩图标容器、弹层分区标题与间距统一的结构门禁与纯规则断言）
[POS]: test/ui/player 的新版播放页视觉精修结构门禁。锁定顶栏手势提示不再遮挡中央控制、音频封面去边框、控制层尺寸与排版统一、遮罩图标容器和弹层分区标题复用，防止后续视觉回退。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayerUiRefinementTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun source(relativePath: String): String {
        if (relativePath == "ui/player/PlayerScreenLayout.kt") {
            return KotlinSourceScanner.playerScreenLayoutSource(mainJavaDir)
        }
        val file = File(mainJavaDir, "com/liyifan/oneframe/$relativePath")
        assertTrue("找不到源码：$relativePath", file.isFile)
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    private fun resolveResDir(): File {
        val candidates = listOf(
            File(workingDir, "src/main/res"),
            File(workingDir, "app/src/main/res"),
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: throw AssertionError("找不到 res 目录：${workingDir.absolutePath}")
    }

    private fun countOccurrences(text: String, needle: String): Int {
        var count = 0
        var index = text.indexOf(needle)
        while (index >= 0) {
            count++
            index = text.indexOf(needle, index + needle.length)
        }
        return count
    }

    @Test
    fun gestureHintSitsBelowTopBarAndUsesCompactItemCard() {
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "手势提示必须经 PlayerTopBarOverlay 的 gestureHint 插槽排在标题下方",
            layout.contains("PlayerTopBarOverlay(") &&
                layout.contains("val gestureHintSlot: (@Composable () -> Unit)? = if (showGestureHint)") &&
                layout.contains("gestureHint = gestureHintSlot"),
        )
        assertFalse(
            "手势提示不得再以底部固定预留偏移压在中央控制区",
            layout.contains("bottom = AppPlayerLayout.bottomReserved + tvOverscanVertical"),
        )
        val banner = layout.substringAfter("fun GestureHintBanner")
            .substringBefore("fun RecordingIndicator")
        assertTrue(
            "手势提示卡必须逐项排布短句并带关闭图标",
            banner.contains("FlowRow(") &&
                banner.contains("items.forEach") &&
                banner.contains("AppIcons.Close"),
        )
        assertTrue(
            "手势提示卡使用深色遮罩底、主文字与次级圆点文字 token 与大圆角",
            banner.contains("MediaOverlayTokens.scrimStrong") &&
                banner.contains("MediaOverlayTokens.OverlayTextPrimary") &&
                banner.contains("MediaOverlayTokens.overlayText") &&
                banner.contains("MaterialTheme.shapes.large"),
        )
        assertTrue(
            "手势提示卡保持 48dp 最小触达并声明关闭动作与 polite liveRegion",
            banner.contains("heightIn(min = AppComponentTokens.TouchTarget)") &&
                banner.contains("clearAndSetSemantics") &&
                banner.contains("onClick(label = dismissLabel)") &&
                banner.contains("liveRegion = LiveRegionMode.Polite"),
        )
        assertTrue(
            "手势提示图层必须保留 gestureHint 插槽并渲染在顶栏标题流下方",
            source("ui/player/PlayerOverlays.kt").let { overlays ->
                overlays.contains("gestureHint: (@Composable () -> Unit)? = null") &&
                    overlays.contains("gestureHint?.let {") &&
                    overlays.contains("hint()")
            },
        )
        val resDir = resolveResDir()
        val zh = File(resDir, "values/strings_player.xml").readText(Charsets.UTF_8)
        val en = File(resDir, "values-en/strings_player.xml").readText(Charsets.UTF_8)
        assertTrue("中文缺少手势提示分隔圆点资源", zh.contains("name=\"player_gesture_hint_dot\""))
        assertTrue("英文缺少手势提示分隔圆点资源", en.contains("name=\"player_gesture_hint_dot\""))
        assertTrue("手势提示遮罩 token 必须保证白字可读", MediaOverlayTokens.scrimStrong.alpha >= 0.72f)
    }

    @Test
    fun gestureHintItemsStayInStableOrder() {
        assertEquals(
            listOf(
                GestureHintItem.DOUBLE_TAP,
                GestureHintItem.HORIZONTAL_SEEK,
                GestureHintItem.VERTICAL_AUDIO,
                GestureHintItem.LONG_PRESS_SPEED,
            ),
            gestureHintItems(
                isVideo = false,
                gestureHorizontalSeekEnabled = true,
                gestureDoubleTapSeekEnabled = true,
                gestureLongPressSpeedEnabled = true,
            ),
        )
        assertEquals(
            listOf(GestureHintItem.VERTICAL_VIDEO),
            gestureHintItems(
                isVideo = true,
                gestureHorizontalSeekEnabled = false,
                gestureDoubleTapSeekEnabled = false,
                gestureLongPressSpeedEnabled = false,
            ),
        )
    }

    @Test
    fun audioArtworkIsBorderlessWithRefinedTitleHierarchy() {
        val audio = source("ui/player/PlayerAudioLayout.kt")
        val artwork = audio.substringAfter("private fun AudioArtwork")
        assertTrue(
            "音频封面占位必须关闭描边并使用 24dp extraLarge 圆角",
            artwork.contains("showBorder = false") &&
                artwork.contains("shape = MaterialTheme.shapes.extraLarge"),
        )
        assertTrue(
            "音频标题竖屏 headlineSmall 横屏 titleLarge 保持 20-22sp SemiBold",
            artwork.contains("MaterialTheme.typography.headlineSmall") &&
                artwork.contains("MaterialTheme.typography.titleLarge"),
        )
        assertTrue(
            "音频目录行使用次级文字色保持标题与辅助信息层级",
            artwork.contains("color = appColors.textSecondary"),
        )
        assertTrue(
            "音频无封面占位使用中性圆形弱化徽章与单一居中大图标",
            artwork.contains("AudioArtworkPlaceholder(") &&
                audio.contains("background(appColors.surfaceElevated)") &&
                audio.contains("background(appDesignPalette.borderHairline)") &&
                audio.contains("AppIcons.MusicNote"),
        )
    }

    @Test
    fun videoTopBarMetadataUsesTitleAndPathSingleLineRows() {
        val controls = source("ui/player/PlayerTopBarControls.kt")
        val titleHeader = controls.substringAfter("internal fun PlayerTitleHeader(")
        assertTrue(
            "共用标题组件大字取 AppTextStyles.display、小字取 AppTextStyles.caption 且两行均单行省略",
            titleHeader.contains("LocalPlayerTitleTypography.current") &&
                titleHeader.contains("style = typography.pathStyle") &&
                Regex("""maxLines = 1,""").findAll(titleHeader).count() >= 2 &&
                !titleHeader.contains("maxLines = 2"),
        )
        assertTrue(
            "标题主行取去扩展名文件名，副行优先取 文件夹名/相对路径，文件夹名缺失时退回相对路径且根目录文件不重复显示文件名",
            controls.contains("internal fun playerTitleText(") &&
                controls.contains("internal fun playerPathText(") &&
                controls.contains("val folder = folderName?.takeIf { it.isNotBlank() }") &&
                controls.contains("if (folder != null) return") &&
                controls.contains("return if (relative == item.fileName)"),
        )
        val persistent = source("ui/player/PlayerPersistentChrome.kt")
        assertTrue(
            "常驻标题与顶栏共用 PlayerTitleHeader 且保持覆盖层文字层级",
            persistent.contains("PlayerTitleHeader(") &&
                persistent.contains("foreground = MediaOverlayTokens.OverlayTextPrimary") &&
                persistent.contains("secondaryForeground = MediaOverlayTokens.overlayText") &&
                !persistent.contains("PersistentProgressBar"),
        )
    }

    @Test
    fun videoControlsUnifyTopBarTouchTargetsCenterButtonsAndBottomTypography() {
        val topBarControls = source("ui/player/PlayerTopBarControls.kt")
        val controls = source("ui/player/PlayerControls.kt")
        val centerControls = source("ui/player/PlayerCenterControls.kt")
        val back = topBarControls.substringAfter("private fun TopBarBackButton")
            .substringBefore("private fun TopBarTitleBlock")
        assertTrue(
            "顶栏返回按钮统一 48dp 触达与 24dp 图标",
            back.contains("AppComponentTokens.IconButtonSize") &&
                back.contains("AppIconSize.s24"),
        )
        val titleBlock = topBarControls.substringAfter("internal fun PlayerTitleHeader(")
        assertTrue(
            "顶栏与常驻标题共用大字 display 形成清晰标题层级",
            titleBlock.contains("LocalPlayerTitleTypography.current"),
        )
        assertTrue(
            "顶栏与常驻标题共用小字 caption 形成清晰副标题层级",
            titleBlock.contains("style = typography.pathStyle"),
        )
        val center = centerControls.substringAfter("fun PlayerCenterControls")
            .substringBefore("fun PlayerBottomControls(")
        assertTrue(
            "主播放键保持 72dp token 并收敛为 32dp 图标与无描边纯色圆",
            center.contains("AppPlayerLayout.primaryButtonSize") &&
                center.contains("AppIconSize.s32") &&
                !center.contains("AppIconSize.s36") &&
                !center.contains(".border("),
        )
        val stepButton = centerControls.substringAfter("private fun SeekStepButton")
            .substringBefore("@Composable\nfun PlayerCenterControls")
        assertTrue(
            "快进/快退步进按钮按设计规范统一 52dp 最小高度、自适应最小宽度与 28dp 圆形焦点圆角 token",
            stepButton.contains("AppPlayerLayout.stepButtonSize") &&
                stepButton.contains("AppPlayerLayout.stepButtonCornerRadius") &&
                stepButton.contains("widthIn(min = minWidth)") &&
                stepButton.contains("heightIn(min = size)") &&
                !stepButton.contains(".size(AppPlayerLayout.stepButtonSize)") &&
                !stepButton.contains("AppComponentTokens.TouchTarget") &&
                !stepButton.contains("AppComponentTokens.IconButtonCornerRadius"),
        )
        val timeTexts = controls.substringAfter("private fun LivePlaybackTimeTexts")
            .substringBefore("private fun PlayerUtilityButton")
        assertTrue(
            "底栏时间与时长统一 labelMedium 等宽数字并收紧间距",
            countOccurrences(timeTexts, "MaterialTheme.typography.labelMedium.tabular()") == 2 &&
                timeTexts.contains("Spacer(Modifier.width(Spacing.s4))"),
        )
        val utility = controls.substringAfter("private fun PlayerUtilityButton")
            .substringBefore("internal fun formatBrightnessPercent")
        assertTrue(
            "底栏工具图标统一取 PLAYER_UTILITY_ICON_SIZE（18dp）与标签对齐",
            utility.contains("PLAYER_UTILITY_ICON_SIZE") &&
                utility.contains("MaterialTheme.typography.labelMedium.tabular()"),
        )
        assertTrue(
            "底栏锁定入口图标按 PLAYER_LOCK_ICON_SIZE 光学修正与其他工具图标视觉等重",
            source("ui/player/PlayerLockOverlay.kt").let { lock ->
                val entry = lock.substringAfter("internal fun PlayerLockEntryButton")
                    .substringBefore("internal fun BoxScope.PlayerLockOverlay")
                entry.contains("PLAYER_LOCK_ICON_SIZE")
            },
        )
    }

    @Test
    fun terminalAndErrorOverlaysUseIconContainerHeader() {
        val stateViews = source("ui/player/PlayerStateViews.kt")
        val scaffold = stateViews.substringAfter("private fun PlayerOverlayScaffold")
            .substringBefore("@Composable\nfun EndedOverlay")
        assertTrue(
            "遮罩头部图标容器复用空态容器尺寸并置于标题上方",
            scaffold.contains("icon != null") &&
                scaffold.contains("AppComponentTokens.EmptyStateIconContainerSize") &&
                scaffold.contains("Icon(") &&
                scaffold.indexOf("icon != null") < scaffold.indexOf("style = MaterialTheme.typography.titleLarge"),
        )
        val ended = stateViews.substringAfter("fun EndedOverlay")
            .substringBefore("fun ErrorOverlay")
        assertTrue(
            "终态遮罩使用 CheckCircle 与中性表面容器层级",
            ended.contains("AppIcons.CheckCircle") &&
                ended.contains("appColors.surfaceHigh") &&
                ended.contains("appColors.textSecondary"),
        )
        val error = stateViews.substringAfter("fun ErrorOverlay")
            .substringBefore("internal fun RemoveCurrentMediaDialog")
        assertTrue(
            "错误遮罩使用 ErrorOutline 与中性表面容器层级",
            error.contains("AppIcons.ErrorOutline") &&
                error.contains("appColors.surfaceHigh") &&
                error.contains("appColors.textSecondary") &&
                !error.contains("errorContainerColor") &&
                !error.contains("onErrorContainer"),
        )
    }

    @Test
    fun sheetsReuseSharedSectionTitlesAndConsistentHeaderSpacing() {
        val speed = source("ui/player/PlayerSettingsSpeedSection.kt")
        assertTrue(
            "播放速度分区复用共享设置分区容器与倍速范围标题",
            speed.contains("PlayerSettingsSection(") &&
                speed.contains("R.string.settings_speed_scope_title") &&
                speed.contains("R.string.player_settings_speed_preserve_pitch"),
        )
        val track = source("ui/player/TrackSelectionSheet.kt")
        assertTrue(
            "音轨弹层录制编码与偏移标题复用共享分区标题",
            countOccurrences(track, "PlayerSheetSectionTitle(") >= 6 &&
                track.contains("PlayerSheetSectionTitle(text = stringResource(R.string.player_subtitle_encoding_label))") &&
                track.contains("PlayerSheetSectionTitle(text = stringResource(R.string.player_subtitle_offset_label))"),
        )
        val settings = source("ui/player/PlayerSettingsSheet.kt")
        assertTrue(
            "设置弹层标题后使用统一区块间距",
            settings.contains("Spacer(Modifier.height(AppSpacing.sectionGap))"),
        )
        listOf(
            "ui/player/BrightnessTimerSheets.kt",
            "ui/player/VolumeSheets.kt",
        ).forEach { path ->
            val sheet = source(path)
            assertTrue("$path 标题区后必须使用 sectionGap 统一间距", sheet.contains("AppSpacing.sectionGap"))
        }
    }
}
