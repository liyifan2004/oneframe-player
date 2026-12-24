/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/settings/SettingsPlaybackPage.kt
[OUTPUT]: 导出 SettingsPlaybackSwitchCardTest（软件设置播放页只保留自动下一集开关、常驻显示开关已迁移至播放设置面板且不再重复的源码门禁，1 个用例）
[POS]: test/ui/settings 的播放页开关分组门禁。锁定软件设置播放页不再承载常驻标题/进度条开关，开关卡只保留自动下一集一行。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsPlaybackSwitchCardTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun rawSource(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .readText(Charsets.UTF_8)

    @Test
    fun playback_switches_share_one_card_with_divider() {
        val block = rawSource("ui/settings/SettingsPlaybackPage.kt")
        assertTrue("应找到播放页区块", block.contains("internal fun LazyListScope.settingsPlaybackItems("))
        assertFalse(
            "自动下一集与常驻显示不得再各占一张开关卡",
            block.contains("auto-play-next-card") || block.contains("persistent-chrome-card"),
        )
        val cardStart = block.indexOf("playback-switches-card")
        assertTrue("播放页开关必须合入同一带 contentType 的 item", cardStart >= 0)
        val nextItem = block.indexOf("item(key =", cardStart + 1)
        val cardBlock = block.substring(cardStart, if (nextItem < 0) block.length else nextItem)
        val autoIndex = cardBlock.indexOf("R.string.settings_auto_play_next_title")
        assertTrue("卡片内保留自动下一集开关", autoIndex >= 0)
        assertTrue(
            "同卡复用 SwitchRow 并保留回调",
            Regex("""SwitchRow\(""").findAll(cardBlock).count() == 1 &&
                cardBlock.contains("onCheckedChange = actions.onAutoPlayNextChange"),
        )
        assertFalse(
            "软件设置不再保留常驻标题/进度条开关，避免与播放设置两处各留一份",
            block.contains("persistentPlayer") ||
                block.contains("persistent_chrome") ||
                block.contains("onPersistentPlayer"),
        )
    }
}
