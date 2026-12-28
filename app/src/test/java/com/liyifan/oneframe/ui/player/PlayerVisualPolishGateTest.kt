/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 ui.player（PLAYER_TOOL_GRID_COLUMNS、playerToolGridRows、playerToolGridRowsByGroup、portraitArtworkRequestDp、portraitArtworkMedallionSizeDp）与 ui.theme.AppSpacing；读取主源码 ui/player 的 PlayerSettingsTools、PlayerControls、PlayerAudioLayout
[OUTPUT]: 导出 PlayerVisualPolishGateTest（媒体工具等宽网格与功能成组排布纯规则、320dp/200% 字号门禁、可点击 AppCard 工具项与 stateDescription/禁用语义/可换行标签、音量 >100% 中性色提示、竖屏音频居中与封面尺寸上限，4 个用例）
[POS]: test/ui/player 的播放页视觉复验结构门禁。锁定媒体工具 2 列等宽网格、功能成组不拆行与末行等宽占位、工具项采用 W0 可点击 AppCard 承载图标与可换行文字、音量增益不再引入琥珀第二强调色、竖屏音频留白均衡与封面体量收敛。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.theme.AppSpacing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayerVisualPolishGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun source(relativePath: String): String {
        val file = File(mainJavaDir, "com/liyifan/oneframe/$relativePath")
        assertTrue("找不到源码：$relativePath", file.isFile)
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    @Test
    fun mediaToolsUseEqualWidthTwoColumnRowsWithTrailingPlaceholder() {
        assertEquals(2, PLAYER_TOOL_GRID_COLUMNS)
        assertTrue(playerToolGridRows(emptyList<Int>()).isEmpty())
        val rows = playerToolGridRows(listOf(1, 2, 3, 4, 5, 6, 7))
        assertEquals(listOf(2, 2, 2, 1), rows.map { it.size })
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7), rows.flatten())

        val groupedRows = playerToolGridRowsByGroup(
            listOf(
                listOf(1, 2),
                listOf(3),
                listOf(4, 5),
                emptyList<Int>(),
            ),
        )
        assertEquals(listOf(2, 1, 2), groupedRows.map { it.size })
        assertEquals(listOf(1, 2, 3, 4, 5), groupedRows.flatten())
        assertTrue(playerToolGridRowsByGroup(emptyList<List<Int>>()).isEmpty())

        val settings = source("ui/player/PlayerSettingsTools.kt")
        assertTrue(
            "媒体工具区必须经 playerToolGridRowsByGroup 按功能成组切行并保留末行等宽占位",
            settings.contains("playerToolGridRowsByGroup(toolGroups)") &&
                settings.contains("repeat(PLAYER_TOOL_GRID_COLUMNS - rowTools.size)"),
        )
        val builderIndex = settings.indexOf("private fun buildPlayerToolGroups(")
        val builderBlock = settings.substring(builderIndex, settings.indexOf("private fun frameStepToolActions(", builderIndex))
        assertTrue(
            "逐帧、画面/录屏、分享各自同组成对，外链单独成组",
            builderBlock.contains("frameStepToolActions(state, callbacks, labels),") &&
                builderBlock.contains("captureAndRecordToolActions(state, callbacks, televisionUi, labels),") &&
                builderBlock.contains("shareToolActions(callbacks, televisionUi, labels),") &&
                builderBlock.contains("externalToolActions(callbacks, televisionUi, labels),") &&
                builderBlock.indexOf("frameStepToolActions(") in 0 until builderBlock.indexOf("captureAndRecordToolActions(") &&
                builderBlock.indexOf("captureAndRecordToolActions(") in 0 until builderBlock.indexOf("shareToolActions(") &&
                builderBlock.indexOf("shareToolActions(") in 0 until builderBlock.indexOf("externalToolActions("),
        )
        assertTrue(
            "每行等宽 Row 使用 weight(1f) 与末行等宽 Spacer 占位",
            settings.contains(".height(IntrinsicSize.Max)") &&
                settings.contains(".weight(1f)") &&
                settings.contains("Spacer(Modifier.weight(1f))"),
        )
        assertFalse(
            "媒体工具区不得退回宽度参差的 FlowRow",
            settings.contains("FlowRow("),
        )
        val contentWidthDp = 320f - AppSpacing.sheetHorizontal.value * 2f
        val columnWidthDp = (contentWidthDp - AppSpacing.controlGap.value) / PLAYER_TOOL_GRID_COLUMNS
        assertEquals(136f, columnWidthDp, 0.01f)
    }

    @Test
    fun mediaToolChipKeepsAccessibilityAndGrowsForLargeFontLabels() {
        val settings = source("ui/player/PlayerSettingsTools.kt")
        val card = settings.substringAfter("private fun PlayerToolCard(")
            .substringBefore("@Composable\nprivate fun PlayerMediaInfoSection")
        assertTrue(
            "工具项复用 W0 可点击 AppCard 并在禁用时忽略点击且声明禁用语义",
            card.contains("AppCard(") &&
                card.contains("onClick = { if (tool.enabled) tool.onClick() }") &&
                card.contains("if (!tool.enabled)") &&
                card.contains("disabled()") &&
                card.contains("heightIn(min = AppComponentTokens.TouchTarget)"),
        )
        assertFalse(
            "工具项不得退回旧 AppTextButton/appColors 写法",
            card.contains("AppTextButton(") || card.contains("appColors") || card.contains("AppTooltip("),
        )
        assertTrue(
            "工具项必须暴露可选 stateDescription 并使用 20dp 控件图标",
            card.contains("stateDescription = tool.stateDescription") &&
                card.contains("AppIconSize.control"),
        )
        assertFalse(
            "工具标签不得限制单行，320dp/200% 字号下应自动换行",
            card.contains("maxLines = 1") ||
                card.contains("softWrap = false"),
        )
        assertTrue(
            "工具标签最多三行并居中换行",
            card.contains("textAlign = TextAlign.Center") && card.contains("maxLines = 3"),
        )
    }

    @Test
    fun volumeBoostUsesNeutralTextColorsInsteadOfWarningAccent() {
        val controls = source("ui/player/PlayerControls.kt")
        val volumeButton = controls
            .substringAfter("private fun PlayerVolumeUtilityButton(")
            .substringBefore("private fun PlayerSpeedUtilityButton(")
        assertTrue(
            "音量 >100% 激活态只把图标染成主题 accent，非激活态保持中性 primaryText，不画底色块",
            volumeButton.contains("active = level > 1f") &&
                volumeButton.contains("activeTint = appDesignPalette.accent") &&
                volumeButton.contains("normalText = primaryText") &&
                !volumeButton.contains("accentSoft"),
        )
        assertFalse(
            "音量增益按钮不得再使用 warning 或 overlayWarning 作为第二强调色",
            volumeButton.contains("warning") || controls.contains("overlayWarning"),
        )
    }

    @Test
    fun portraitAudioCentersContentAndCapsArtworkSize() {
        assertEquals(256, portraitArtworkRequestDp(1000f, 24f, 196))
        assertEquals(256, portraitArtworkRequestDp(411f, 24f, 196))
        assertEquals(107, portraitArtworkMedallionSizeDp(256))

        val audio = source("ui/player/PlayerAudioLayout.kt")
        val portrait = audio.substringAfter("private fun PortraitAudioLayout")
        assertTrue(
            "竖屏音频内容列在加权内容区内垂直居中，使顶部与控制组上方留白均衡",
            portrait.contains("verticalArrangement = Arrangement.Center"),
        )
        assertFalse(
            "竖屏音频内容列不得底部对齐堆积顶部空白",
            portrait.contains("Arrangement.Bottom"),
        )
        assertTrue(
            "竖屏音频封面请求上限收敛为 256dp 且继续受预算收缩",
            audio.contains("PORTRAIT_AUDIO_MAX_ARTWORK_DP: Int = 256") &&
                portrait.contains("resolvePortraitAudioContentBudget("),
        )
    }
}
