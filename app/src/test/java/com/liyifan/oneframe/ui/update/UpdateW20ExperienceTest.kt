/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取主源码 update.UpdatePromptPolicy、ui.update.UpdatePrompt 纯规则与 ui/update、ui/navigation、ui/settings 源码
[OUTPUT]: 导出 UpdateW20ExperienceTest（设置软件更新页内抑制提示、手动与自动下载取消文案区分、底栏分界处常驻下载进度细线可见性纯规则与宿主接线、底栏细线不依赖设置页导航请求源码门禁，6 个用例）
[POS]: test/ui/update 的更新体验门禁。锁定 G-20 底栏 2dp 下载进度细线挂载、C2 设置页内不弹卡与 C3 手动/自动取消文案的决策规则和真实接线。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.update

import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.update.UpdateCancelDownloadLabel
import com.liyifan.oneframe.update.UpdateGlobalBannerKind
import com.liyifan.oneframe.update.UpdateUiState
import com.liyifan.oneframe.update.resolveCancelDownloadLabel
import com.liyifan.oneframe.update.shouldShowPrompt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UpdateW20ExperienceTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun rawSource(relativePath: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == relativePath }
        .readText(Charsets.UTF_8)

    private fun codeOf(relativePath: String): String = KotlinSourceScanner.maskNonCode(rawSource(relativePath))

    private val downloadingState = UpdateUiState(
        currentVersionName = "0.11.4",
        availableVersionName = "0.11.5",
        downloading = true,
        downloadProgress = 0.42f,
    )

    @Test
    fun prompt_is_suppressed_on_settings_updates_page_only() {
        assertTrue(
            "普通页面就绪版本仍弹提示卡",
            shouldShowPrompt(
                readyVersion = "0.11.5",
                dismissedVersion = null,
                skippedVersion = null,
                suspended = false,
            ),
        )
        assertFalse(
            "已处于设置 → 软件更新页时不再弹更新提示卡",
            shouldShowPrompt(
                readyVersion = "0.11.5",
                dismissedVersion = null,
                skippedVersion = null,
                suspended = false,
                suppressOnUpdatesPage = true,
            ),
        )
    }

    @Test
    fun cancel_label_distinguishes_manual_and_auto_downloads() {
        assertEquals(
            "用户手动触发的下载显示取消下载",
            UpdateCancelDownloadLabel.MANUAL,
            resolveCancelDownloadLabel(downloadingState.copy(downloadUserInitiated = true)),
        )
        assertEquals(
            "自动下载显示取消自动下载",
            UpdateCancelDownloadLabel.AUTO,
            resolveCancelDownloadLabel(downloadingState),
        )
        assertEquals(
            "等待 Wi-Fi 时保留手动标记以显示取消下载",
            UpdateCancelDownloadLabel.MANUAL,
            resolveCancelDownloadLabel(
                downloadingState.copy(downloading = false, waitingForWifi = true, downloadUserInitiated = true),
            ),
        )
    }

    @Test
    fun bottom_progress_visibility_follows_dismissed_downloading_state() {
        val key = bannerKey(UpdateGlobalBannerKind.DOWNLOADING, downloadingState)
        val visibleCases = listOf(
            "进度增长不改变横幅键，底栏进度条保持可见" to
                shouldShowUpdateBottomProgress(
                    downloadingState.copy(downloadProgress = 0.8f),
                    dismissedKey = key,
                    route = "home",
                ),
        )
        val hiddenCases = listOf(
            "横幅未收起时不显示" to shouldShowUpdateBottomProgress(downloadingState, null, "home"),
            "横幅键不匹配时隐藏" to shouldShowUpdateBottomProgress(downloadingState, "OTHER", "home"),
            "下载完成进入就绪态后消失" to shouldShowUpdateBottomProgress(
                UpdateUiState(currentVersionName = "0.11.4", readyVersionName = "0.11.5"),
                key,
                "home",
            ),
            "取消下载后消失" to shouldShowUpdateBottomProgress(
                downloadingState.copy(downloading = false, downloadProgress = null, downloadUserInitiated = false),
                key,
                "home",
            ),
            "等待 Wi-Fi 不显示" to shouldShowUpdateBottomProgress(
                downloadingState.copy(downloading = false, waitingForWifi = true),
                key,
                "home",
            ),
            "播放页不显示" to shouldShowUpdateBottomProgress(downloadingState, key, "player/1"),
            "离线模式不显示" to shouldShowUpdateBottomProgress(
                downloadingState.copy(offlineMode = true),
                key,
                "home",
            ),
        )
        assertTrue(
            "横幅被滑动收起且仍下载中时底栏进度条可见",
            shouldShowUpdateBottomProgress(downloadingState, dismissedKey = key, route = "home"),
        )
        visibleCases.forEach { (message, visible) -> assertTrue(message, visible) }
        hiddenCases.forEach { (message, visible) -> assertFalse(message, visible) }
    }

    @Test
    fun prompt_host_reads_current_settings_page_and_skips_sheet() {
        val code = codeOf("ui/update/UpdatePrompt.kt")
        val host = code.substring(code.indexOf("fun UpdatePromptHost("), code.indexOf("fun UpdateStatusBannerHost("))
        assertTrue(
            "UpdatePromptHost 必须识别设置页与当前二级页并传给 shouldShowPrompt",
            host.contains("CurrentAppRoute.route == Routes.SETTINGS") &&
                host.contains("CurrentSettingsPage.page == SettingsPage.UPDATES") &&
                host.contains("suppressOnUpdatesPage = inUpdatesPage"),
        )
        val settings = codeOf("ui/settings/SettingsScreen.kt")
        assertTrue(
            "设置页必须同步当前二级页状态并在离开时清除",
            settings.contains("SideEffect { CurrentSettingsPage.page = page }") &&
                settings.contains("CurrentSettingsPage.page = null") &&
                settings.contains("SettingsPageRequest.consume()"),
        )
    }

    @Test
    fun bottom_progress_line_is_mounted_at_tab_bar_boundary_without_card_or_text() {
        val shell = codeOf("ui/navigation/RootTabShell.kt")
        assertTrue(
            "页签骨架必须在紧凑底栏上边界与展开内容区底部挂载下载进度细线",
            Regex("""UpdateBottomProgressBar\(""").findAll(shell).count() >= 2 &&
                shell.contains("LocalUpdateManager.current") &&
                shell.contains("Modifier.align(Alignment.BottomCenter)") &&
                shell.contains("Modifier.align(Alignment.TopCenter)"),
        )
        assertFalse(
            "下载进度细线不再点击跳转软件更新，页签骨架不依赖设置页请求",
            shell.contains("SettingsPageRequest") || shell.contains("SettingsPage.UPDATES"),
        )
        val prompt = codeOf("ui/update/UpdatePrompt.kt")
        assertTrue(
            "底部下载进度细线保留无障碍进度描述且不再使用旧卡片文案资源",
            prompt.contains("R.string.update_download_progress_description") &&
                !prompt.contains("R.string.update_bottom_progress_label") &&
                !prompt.contains("R.string.update_bottom_progress_open_settings"),
        )
        assertTrue(
            "底部下载进度细线使用 2dp 高度与中性灰轨道/强调色填充 token",
            prompt.contains("AppComponentTokens.ProgressThinHeight") &&
                prompt.contains("MediaOverlayTokens.ProgressTrack") &&
                prompt.contains("palette.accent"),
        )
    }

    @Test
    fun host_mirrors_dismissed_banner_key_and_source_gates_cancel_copy() {
        val code = codeOf("ui/update/UpdatePrompt.kt")
        assertTrue(
            "横幅滑动收起键同步到共享状态供底栏进度条读取",
            code.contains("UpdateBannerDismissState.dismissedKey = dismissedKey") &&
                code.contains("SideEffect {"),
        )
        assertTrue(
            "横幅与设置卡统一经 cancelDownloadLabelRes 区分手动与自动文案",
            code.contains("resolveCancelDownloadLabel(state)") &&
                code.contains("R.string.update_banner_cancel_download") &&
                code.contains("R.string.update_cancel_download"),
        )
        val manager = codeOf("update/UpdateManager.kt")
        assertTrue(
            "手动检查/下载路径写入 downloadUserInitiated=true，自动检查写入 manual 标记",
            manager.contains("downloadUserInitiated = true") &&
                manager.contains("downloadUserInitiated = manual") &&
                manager.contains("downloadOnCurrentNetwork()"),
        )
    }
}
