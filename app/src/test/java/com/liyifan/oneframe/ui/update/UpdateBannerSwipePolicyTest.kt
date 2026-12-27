/*
[INPUT]: 依赖 JUnit 4、Compose geometry.Offset 与 unit.IntSize、test/testing.KotlinSourceScanner；读取 ui/update/UpdatePrompt.kt 源码与 update.UpdateUiState/UpdateGlobalBannerKind、ui.navigation.Routes
[OUTPUT]: 导出 UpdateBannerSwipePolicyTest（横幅滑动方向与阈值规则：左/右/上越过阈值收起、下滑永不收起、位移限制仅纵向向上、滑出目标方向；滑动收起仅改本地横幅键不改下载状态、下载完成后换键重新出现；宿主滑动收起路径不调用取消下载、取消只经文字按钮入口，5 个用例）
[POS]: test/ui/update 的横幅滑动收起语义门禁。锁定滑动收起只隐藏提示而不取消、不暂停下载，下载完成换横幅键后提示可再次出现，取消下载只由「取消下载」文字按钮触发。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.update

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.navigation.Routes
import com.liyifan.oneframe.update.UpdateGlobalBannerKind
import com.liyifan.oneframe.update.UpdateUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UpdateBannerSwipePolicyTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }

    @Test
    fun swipe_left_right_and_up_dismiss_while_down_does_not() {
        val threshold = 144f
        assertTrue("左滑越过阈值收起", shouldDismissUpdateBannerBySwipe(Offset(-200f, 10f), threshold))
        assertTrue("右滑越过阈值收起", shouldDismissUpdateBannerBySwipe(Offset(200f, 10f), threshold))
        assertTrue("上滑越过阈值收起", shouldDismissUpdateBannerBySwipe(Offset(5f, -200f), threshold))
        assertTrue("位移等于阈值即收起", shouldDismissUpdateBannerBySwipe(Offset(-144f, 0f), threshold))
        assertFalse("下滑永不收起", shouldDismissUpdateBannerBySwipe(Offset(0f, 200f), threshold))
        assertFalse("未达阈值不收起", shouldDismissUpdateBannerBySwipe(Offset(40f, -40f), threshold))
        assertTrue("横向分量更大时按横向判定", shouldDismissUpdateBannerBySwipe(Offset(-200f, -190f), threshold))
        assertTrue("纵向分量更大且上滑时按纵向判定", shouldDismissUpdateBannerBySwipe(Offset(40f, -200f), threshold))
        assertFalse("零阈值不收起", shouldDismissUpdateBannerBySwipe(Offset(-200f, 0f), 0f))
        assertFalse("非法阈值不收起", shouldDismissUpdateBannerBySwipe(Offset(-200f, 0f), Float.NaN))
    }

    @Test
    fun drag_clamp_allows_horizontal_and_upward_only() {
        assertEquals(
            "横向与上滑自由跟手",
            Offset(-30f, -20f),
            clampUpdateBannerDrag(Offset(-10f, -5f), Offset(-20f, -15f)),
        )
        assertEquals(
            "下滑位移被夹取到 0",
            Offset(12f, 0f),
            clampUpdateBannerDrag(Offset(12f, -4f), Offset(0f, 80f)),
        )
    }

    @Test
    fun fly_out_target_points_toward_swipe_direction() {
        val size = IntSize(600, 200)
        val left = updateBannerFlyOutTarget(Offset(-200f, 0f), size, horizontal = true)
        assertTrue("左滑朝左飞出卡片宽度外", left.x <= -800f)
        val right = updateBannerFlyOutTarget(Offset(200f, 0f), size, horizontal = true)
        assertTrue("右滑朝右飞出卡片宽度外", right.x >= 800f)
        val up = updateBannerFlyOutTarget(Offset(0f, -200f), size, horizontal = false)
        assertTrue("上滑朝上飞出卡片高度外", up.y <= -400f)
    }

    @Test
    fun swipe_collapse_only_changes_dismissed_key_and_completion_reappears() {
        val downloading = UpdateUiState(
            currentVersionName = "0.11.4",
            availableVersionName = "0.11.5",
            downloading = true,
            downloadProgress = 0.23f,
        )
        val downloadingKey = bannerKey(UpdateGlobalBannerKind.DOWNLOADING, downloading)
        assertTrue(
            "下载中横幅初始可见",
            isUpdateBannerVisible(Routes.HOME, UpdateGlobalBannerKind.DOWNLOADING, downloadingKey, null),
        )
        assertFalse(
            "滑动收起后同一横幅键隐藏",
            isUpdateBannerVisible(
                Routes.HOME,
                UpdateGlobalBannerKind.DOWNLOADING,
                downloadingKey,
                dismissedKey = downloadingKey,
            ),
        )
        val progressed = downloading.copy(downloadProgress = 0.5f)
        assertEquals(
            "进度增长不改变横幅键，收起状态保持隐藏",
            downloadingKey,
            bannerKey(UpdateGlobalBannerKind.DOWNLOADING, progressed),
        )
        assertFalse(
            "进度增长期间横幅保持收起",
            isUpdateBannerVisible(
                Routes.HOME,
                UpdateGlobalBannerKind.DOWNLOADING,
                bannerKey(UpdateGlobalBannerKind.DOWNLOADING, progressed),
                dismissedKey = downloadingKey,
            ),
        )
        assertEquals(
            "进度增长不影响下载状态",
            true,
            progressed.downloading,
        )
        val ready = UpdateUiState(
            currentVersionName = "0.11.4",
            readyVersionName = "0.11.5",
            promptSuspended = true,
        )
        val readyKey = bannerKey(UpdateGlobalBannerKind.READY_SUSPENDED, ready)
        assertTrue(
            "下载完成后横幅键变化，提示重新出现",
            isUpdateBannerVisible(
                Routes.HOME,
                UpdateGlobalBannerKind.READY_SUSPENDED,
                readyKey,
                dismissedKey = downloadingKey,
            ),
        )
    }

    @Test
    fun host_swipe_and_close_paths_never_cancel_download() {
        val update = codeOf("ui/update/UpdatePrompt.kt")
        val hostStart = update.indexOf("fun UpdateStatusBannerHost(")
        val hostEnd = update.indexOf("internal fun isUpdateBannerVisible(")
        assertTrue("找不到 UpdateStatusBannerHost 区块", hostStart >= 0 && hostEnd > hostStart)
        val host = update.substring(hostStart, hostEnd)
        val dismissStart = host.indexOf("onDismiss = {")
        val dismissEnd = host.indexOf("showNotificationPermissionHint", dismissStart)
        assertTrue("找不到横幅 onDismiss 处理块", dismissStart >= 0 && dismissEnd > dismissStart)
        val dismissBlock = host.substring(dismissStart, dismissEnd)
        assertFalse(
            "滑动收起只记录 dismissedKey，不得调用取消下载",
            dismissBlock.contains("cancelWaitingDownload"),
        )
        assertTrue(
            "滑动收起记录当前横幅键并清除瞬时错误",
            dismissBlock.contains("dismissedKey = currentKey") &&
                dismissBlock.contains("clearTransientError()"),
        )
        assertTrue(
            "横幅每态右上角提供明确关闭入口，关闭与滑动都只走 onDismiss，取消下载只绑定文字按钮回调",
            update.contains("dragKey = presentation.dragKey") &&
                update.contains("onSwipeDismiss = callbacks.onDismiss") &&
                update.contains("AppIcons.Close") &&
                update.contains("R.string.update_banner_dismiss") &&
                update.contains("onClick = view.onDismiss") &&
                update.contains("onClick = view.onCancelAutoDownload"),
        )
    }
}
