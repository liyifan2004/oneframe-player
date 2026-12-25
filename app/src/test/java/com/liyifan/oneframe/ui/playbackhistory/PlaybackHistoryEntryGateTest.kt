/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing/KotlinSourceScanner；读取 ui/folder/FolderMediaItemMenu.kt、ui/history/HistoryRowMenu.kt、ui/player/PlayerScreen.kt 与 domain.PlaybackHistoryPolicy
[OUTPUT]: 导出 PlaybackHistoryEntryGateTest（入口对非正 mediaId 不显示：目录菜单、历史菜单与播放页入口均以 PlaybackHistoryPolicy.isEntryAvailableForMedia 守卫，2 个用例）
[POS]: test/ui/playbackhistory 的播放记录入口可见性门禁。以真实源码扫描锁定三个入口只在正内部 mediaId 时展示播放记录菜单项或回调，外部媒体与非正 id 不出现入口。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.playbackhistory

import com.liyifan.oneframe.domain.PlaybackHistoryPolicy
import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlaybackHistoryEntryGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun source(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .readText(Charsets.UTF_8)

    @Test
    fun non_positive_media_id_hides_playback_history_entry() {
        assertTrue(PlaybackHistoryPolicy.isEntryAvailableForMedia(1L))
        assertFalse(PlaybackHistoryPolicy.isEntryAvailableForMedia(0L))
        assertFalse(PlaybackHistoryPolicy.isEntryAvailableForMedia(-1L))
        assertFalse(PlaybackHistoryPolicy.isEntryAvailableForMedia(-2L))
        assertFalse(PlaybackHistoryPolicy.isEntryAvailableForMedia(Long.MIN_VALUE))
    }

    @Test
    fun folder_history_and_player_entries_guard_with_positive_media_policy() {
        val folderMenu = source("ui/folder/FolderMediaItemMenu.kt")
        assertTrue(
            "目录媒体更多菜单必须仅在正 mediaId 时展示播放记录入口",
            folderMenu.contains("onPlaybackHistory != null && PlaybackHistoryPolicy.isEntryAvailableForMedia(item.id)"),
        )
        val historyMenu = source("ui/history/HistoryRowMenu.kt")
        assertTrue(
            "历史行更多菜单必须仅在正 mediaId 时展示播放记录入口",
            historyMenu.contains("PlaybackHistoryPolicy.isEntryAvailableForMedia(mediaId)"),
        )
        val playerScreen = source("ui/player/PlayerScreen.kt")
        assertTrue(
            "播放页媒体信息入口必须仅在正内部 mediaId 时提供",
            playerScreen.contains("PlaybackHistoryPolicy.isEntryAvailableForMedia(item.id)"),
        )
        val playerSheets = source("ui/player/PlayerSheetsBinding.kt")
        assertTrue(
            "播放设置面板把播放记录回调下传媒体信息区",
            playerSheets.contains("onPlaybackHistoryClick = callbacks.onOpenPlaybackHistory"),
        )
    }
}
