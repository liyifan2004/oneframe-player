/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/update/UpdatePrompt.kt 与 strings_update 中英资源
[OUTPUT]: 导出 UpdateRound12AccessibilityTest（更新就绪弹层经 AppBottomSheet 内容区滚动且不自行限高/嵌套滚动/imePadding、忽略与移动数据确认改用 AppConfirmSheet 且关闭经 rememberFocusReturnOnDismiss 归还焦点、保留标题 heading 与正文 polite liveRegion、横幅与设置卡进度条补充上下文 contentDescription 与进度 stateDescription、资源键中英完整，2 个用例）
[POS]: test/ui/update 的第十二轮无障碍与大字布局回归门禁。锁定弹层滚动与焦点归还统一由共享组件承担、TalkBack 朗读下载进度上下文而非仅百分比。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.update

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UpdateRound12AccessibilityTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun rawSource(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .readText(Charsets.UTF_8)

    private fun codeOf(path: String): String = KotlinSourceScanner.maskNonCode(rawSource(path))

    private fun resource(relativePath: String): String {
        val candidates = listOf(
            File(workingDir, "src/main/res/$relativePath"),
            File(workingDir, "app/src/main/res/$relativePath"),
        )
        return candidates.first { it.isFile }.readText(Charsets.UTF_8)
    }

    @Test
    fun ready_prompt_uses_bottom_sheet_scroll_without_nested_bounds() {
        val code = codeOf("ui/update/UpdatePrompt.kt")
        assertTrue(
            "更新就绪弹层必须由 AppBottomSheet 承载并声明 paneTitle",
            code.contains("AppBottomSheet(") &&
                code.contains("paneTitle = promptTitle"),
        )
        assertFalse(
            "更新弹层不得再使用居中 AppAlertDialog",
            code.contains("AppAlertDialog("),
        )
        assertTrue(
            "忽略确认与移动数据确认必须改用 AppConfirmSheet",
            Regex("""AppConfirmSheet\(""").findAll(code).count() >= 2 &&
                code.contains("AppConfirmSheetTexts("),
        )
        assertFalse(
            "弹层正文不得自行限高、嵌套滚动或叠加 imePadding，滚动与最大 90% 高度由 AppBottomSheet 内容区统一承担",
            code.contains("AppLayout.dialogMaxHeight") ||
                code.contains("verticalScroll(") ||
                code.contains("imePadding("),
        )
        val host = code.substring(code.indexOf("fun UpdatePromptHost("), code.indexOf("fun UpdateStatusBannerHost("))
        assertTrue(
            "更新就绪弹层保留标题 heading 与正文 polite liveRegion 语义",
            host.contains("heading()") && host.contains("liveRegion = LiveRegionMode.Polite"),
        )
        assertTrue(
            "忽略确认与四处移动数据确认关闭后焦点归还统一经 rememberFocusReturnOnDismiss",
            Regex("""rememberFocusReturnOnDismiss\(""").findAll(code).count() >= 5 &&
                !code.contains("returnFocusRequester"),
        )
    }

    @Test
    fun progress_bars_expose_context_description_and_progress_state() {
        val code = codeOf("ui/update/UpdatePrompt.kt")
        assertTrue(
            "更新横幅与设置卡两处进度条都必须提供带更新下载上下文的 contentDescription",
            Regex("""contentDescription\s*=\s*progressDescription""").findAll(code).count() >= 2,
        )
        assertTrue(
            "两处进度条都必须提供已下载百分比 stateDescription",
            code.contains("stateDescription = progressState") &&
                code.contains("stateDescription = progressPercentText"),
        )
        val raw = rawSource("ui/update/UpdatePrompt.kt")
        assertTrue(
            "进度条上下文文案取自 update_download_progress_description 资源",
            Regex("""R\.string\.update_download_progress_description""").findAll(raw).count() >= 2,
        )
        val zh = resource("values/strings_update.xml")
        val en = resource("values-en/strings_update.xml")
        assertTrue("中文缺少更新下载进度描述", zh.contains("\"update_download_progress_description\""))
        assertTrue("英文缺少更新下载进度描述", en.contains("\"update_download_progress_description\""))
    }
}
