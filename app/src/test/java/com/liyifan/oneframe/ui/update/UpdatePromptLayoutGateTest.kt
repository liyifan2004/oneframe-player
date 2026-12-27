/*
[INPUT]: 依赖 JUnit 4、Compose ui.unit.dp、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/update/UpdatePrompt.kt 源码与 ui/theme/Spacing.kt
[OUTPUT]: 导出 UpdatePromptLayoutGateTest（更新就绪弹层经 AppBottomSheet 承载并声明 paneTitle、主操作/稍后/忽略按钮变体与忽略/稍后 FlowRow 换行门禁、设置卡等待 Wi-Fi 两动作并排一行门禁、横幅每态关闭入口与主操作强调实底、整行轨道进度条、三向滑动收起接线、横幅动态顶栏遮挡与字体倍率搜索框避让状态接线门禁，3 个用例）
[POS]: test/ui/update 的更新弹层与横幅大字号布局门禁。锁定 200% 字体或窄屏下按钮可读可点，全宽按钮之间保持 8dp 控件间距，横幅按 AppTopBarObstruction 动态状态与字体倍率避让顶栏附加内容与搜索框。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.update

import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.Spacing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UpdatePromptLayoutGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun code(): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/update/UpdatePrompt.kt" }
        .let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }

    private fun block(code: String, startMarker: String, endMarker: String): String {
        val start = code.indexOf(startMarker)
        val end = code.indexOf(endMarker, start + startMarker.length)
        assertTrue("找不到区块 $startMarker → $endMarker", start >= 0 && end > start)
        return code.substring(start, end)
    }

    @Test
    fun dismiss_actions_wrap_in_flow_row_and_full_width_buttons_keep_control_gap() {
        assertEquals(8.dp, Spacing.s8)
        assertEquals(8.dp, AppSpacing.controlGap)
        val code = code()
        val host = block(code, "fun UpdatePromptHost(", "fun UpdateStatusBannerHost(")
        assertTrue(
            "UpdatePromptHost 必须声明 ExperimentalLayoutApi 以使用 FlowRow",
            code.contains("@OptIn(ExperimentalLayoutApi::class)\n@Composable\nfun UpdatePromptHost("),
        )
        assertTrue(
            "更新就绪提示必须经可下滑关闭的 AppBottomSheet 承载并声明 paneTitle",
            host.contains("AppBottomSheet(") &&
                host.contains("onDismissRequest = updateManager::dismissPrompt") &&
                host.contains("paneTitle = promptTitle") &&
                !host.contains("AppAlertDialog("),
        )
        assertTrue(
            "更新就绪提示主操作使用 primary，稍后使用 secondary，忽略此版本使用 ghost",
            host.contains("variant = AppButtonVariant.Primary") &&
                host.contains("variant = AppButtonVariant.Secondary") &&
                host.contains("variant = AppButtonVariant.Ghost"),
        )
        val dismiss = block(host, "FlowRow(", "if (skipConfirmVisible)")
        assertTrue(
            "忽略版本与稍后两个按钮必须放入可换行的 FlowRow，200% 字体或窄屏不裁切",
            dismiss.contains("FlowRow(") &&
                dismiss.contains("horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap)") &&
                dismiss.contains("verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap)") &&
                dismiss.contains("R.string.update_skip_version") &&
                dismiss.contains("R.string.update_later"),
        )
        assertFalse(
            "忽略版本与稍后不得再用不可换行的 Row 并排",
            Regex("""\bRow\(""").containsMatchIn(dismiss),
        )
        val waiting = block(
            code,
            "private fun UpdateSettingsWaitingWifiAction(",
            "private fun UpdateSettingsCheckUpdatesAction(",
        )
        assertTrue(
            "等待 Wi-Fi 区块两个动作并排一行，主操作强调实底、取消为次按钮，间距 8dp",
            waiting.contains("Row(") &&
                waiting.contains("horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap)") &&
                waiting.contains("AppPrimaryButton(") &&
                waiting.contains("AppSecondaryButton(") &&
                Regex("""Modifier\s*\.weight\(1f\)""").findAll(waiting).count() >= 2,
        )
        assertFalse(
            "等待 Wi-Fi 区块不得保留 4dp tightGap 挤在按钮之间",
            waiting.contains("tightGap"),
        )
    }

    @Test
    fun banner_has_explicit_close_primary_action_and_full_width_progress_track() {
        val code = code()
        assertBannerCloseEntry(code)
        assertBannerCancelEntry(code)
        assertBannerSwipeDismiss(code)
        assertBannerPrimaryAction(code)
        assertBannerFullWidthProgressTrack(code)
    }

    private fun assertBannerCloseEntry(code: String) {
        assertTrue(
            "横幅每态右上角提供明确关闭入口，关闭只触发 onDismiss",
            code.contains("AppIcons.Close") &&
                code.contains("R.string.update_banner_dismiss") &&
                code.contains("onClick = view.onDismiss"),
        )
    }

    private fun assertBannerCancelEntry(code: String) {
        assertTrue(
            "下载与等待 Wi-Fi 时以明确文字按钮「取消下载」提供取消操作",
            code.contains("showCancelDownload") &&
                code.contains("R.string.update_banner_cancel_download") &&
                code.contains("onCancelAutoDownload"),
        )
    }

    private fun assertBannerSwipeDismiss(code: String) {
        assertTrue(
            "横幅支持左、右、上滑动收起，滑动收起只调用 onDismiss 而不触发取消下载",
            code.contains("detectDragGestures(") &&
                code.contains("clampUpdateBannerDrag(") &&
                code.contains("shouldDismissUpdateBannerBySwipe(") &&
                code.contains("dragKey = presentation.dragKey") &&
                code.contains("onSwipeDismiss = callbacks.onDismiss"),
        )
    }

    private fun assertBannerPrimaryAction(code: String) {
        assertTrue(
            "主操作使用强调实底 AppButton Primary",
            code.contains("variant = AppButtonVariant.Primary") &&
                Regex("""AppButton\(\s*text = action\.label,""").containsMatchIn(code),
        )
    }

    private fun assertBannerFullWidthProgressTrack(code: String) {
        val progressRow = block(code, "private fun UpdateBannerProgressRow(", "private fun UpdateBannerActions(")
        assertTrue(
            "横幅进度条使用新 AppLinearProgress 的 fraction 轨道补满整行并按百分比填充，百分比在条下方另起一行",
            progressRow.contains("AppLinearProgress(") &&
                progressRow.contains("fraction = progress ?: 0f") &&
                progressRow.contains("fillMaxWidth()") &&
                progressRow.contains("progressPercentText") &&
                code.contains("UpdateBannerProgressRow(") &&
                !Regex("""AppLinearProgress\(\s*progress =""").containsMatchIn(progressRow),
        )
    }

    @Test
    fun banner_offset_reads_dynamic_obstruction_state_and_font_scaled_search_height() {
        val code = code()
        val host = block(code, "fun UpdateStatusBannerHost(", "internal fun resolveGlobalBannerVisible(")
        assertTrue(
            "横幅偏移必须读取 AppTopBarObstruction.extraHeightDp 快照状态并转发给 updateBannerTopOffset",
            host.contains("AppTopBarObstruction.extraHeightDp.dp") &&
                host.contains("val folderObstructionHeight = AppTopBarObstruction.extraHeightDp.dp") &&
                host.contains("folderObstructionHeight = folderObstructionHeight") &&
                host.contains("updateBannerTopOffset("),
        )
        assertTrue(
            "搜索框避让高度必须按当前字体倍率与 Material typography 行高动态计算",
            host.contains("LocalDensity.current") &&
                host.contains("density.fontScale") &&
                host.contains("MaterialTheme.typography.labelMedium.lineHeight.toDp()") &&
                host.contains("MaterialTheme.typography.bodyMedium.lineHeight.toDp()") &&
                host.contains("Spacing.s8"),
        )
        assertFalse(
            "搜索框高度不得再以固定单参数常量计算",
            Regex("""updateBannerSearchInputHeight\(\s*TextFieldDefaults\.MinHeight\s*\)""")
                .containsMatchIn(host),
        )
    }
}
