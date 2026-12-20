/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/settings/SettingsPlaybackPage.kt
[OUTPUT]: 导出 SettingsPlaybackSwitchCardTest（播放页自动下一集与常驻标题两个开关合卡并以分割线分隔的源码门禁，1 个用例）
[POS]: test/ui/settings 的播放页开关分组门禁。锁定相邻同类开关合于同一个 SettingsCard item，且两项之间使用 1dp appDesignPalette.borderHairline HorizontalDivider。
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
            "自动下一集与常驻标题不得再各占一张开关卡",
            block.contains("auto-play-next-card") || block.contains("persistent-chrome-card"),
        )
        val cardStart = block.indexOf("playback-switches-card")
        assertTrue("播放页开关必须合入同一带 contentType 的 item", cardStart >= 0)
        val nextItem = block.indexOf("item(key =", cardStart + 1)
        val cardBlock = block.substring(cardStart, if (nextItem < 0) block.length else nextItem)
        val autoIndex = cardBlock.indexOf("R.string.settings_auto_play_next_title")
        val dividerIndex = cardBlock.indexOf("HorizontalDivider(color = appDesignPalette.borderHairline)")
        val chromeIndex = cardBlock.indexOf("R.string.settings_persistent_chrome_title")
        assertTrue(
            "同一卡片内按自动下一集、分割线、常驻标题顺序排列",
            autoIndex >= 0 && dividerIndex > autoIndex && chromeIndex > dividerIndex,
        )
        assertTrue(
            "同卡两开关复用 SwitchRow 并保留各自回调",
            Regex("""SwitchRow\(""").findAll(cardBlock).count() == 2 &&
                cardBlock.contains("onCheckedChange = actions.onAutoPlayNextChange") &&
                cardBlock.contains("onCheckedChange = actions.onPersistentPlayerChromeChange"),
        )
    }
}
