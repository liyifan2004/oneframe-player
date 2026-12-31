/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、androidx.activity.ComponentActivity、androidx.compose.ui.test.junit4.createAndroidComposeRule、Compose UI Test（hasClickAction、onNodeWithTag、onNodeWithText、onAllNodes、onRoot、performTouchInput、down、up、center）、Compose ui（Modifier、SemanticsNode、SemanticsProperties、getOrNull、unit.dp）、runtime（CompositionLocalProvider）、OneFrameTheme、domain（AppAccentId、AppAppearance、AppThemeMode、MediaType）、data.MediaItemEntity、testing（DebugVariantComposeUiRule、KotlinSourceScanner、makeMediaItem）、ui.components.LocalThumbnailStore、ui.screenshots.NoThumbnailStore、ui.home（ContinueCardState、ContinueHeroCard、HERO_NEXT_ACTION_TAG、HERO_PRIMARY_ACTION_TAG、RecentRail）与 ui.theme.appDesignPalette
[OUTPUT]: 导出 Q17ContinueCardTest（G-42/G-44 继续播放卡片第二轮开头/中段/结尾按钮语义与文案、G-43 最近播放展示当前进度且不再出现已播完标签、目录外不使用 WatchStatusBadge 而目录视图保留已播完徽标的源码门禁，5 个用例）
[POS]: test/ui/home 的 Q17 继续播放逻辑修复（G-42–G-45）行为与源码门禁。经真实 ContinueHeroCard 与 RecentRail 渲染验证主条目、主次按钮语义与当前进度文案，锁定「已播完」标签不进入继续播放与目录外展示。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.home

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.center
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.testing.makeMediaItem
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.screenshots.NoThumbnailStore
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appDesignPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
class Q17ContinueCardTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val lightAppearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun currentItem(
        positionMs: Long,
        lastPlayedAt: Long = 1_700_000_500_000L,
        isWatchedCompleted: Boolean = true,
    ): MediaItemEntity = makeMediaItem(
        id = 1L,
        folderId = 1L,
        title = "1.4-思考的真相-因果",
        fileName = "1.4-思考的真相-因果.mp4",
        mediaType = MediaType.VIDEO,
        relativePath = "思考的真相/1.4-思考的真相-因果.mp4",
        parentPath = "思考的真相",
        durationMs = 330_000L,
        positionMs = positionMs,
        lastPlayedAt = lastPlayedAt,
        isWatchedCompleted = isWatchedCompleted,
    )

    private fun nextItem(): MediaItemEntity = makeMediaItem(
        id = 2L,
        folderId = 1L,
        title = "1.5-思考的真相-决策",
        fileName = "1.5-思考的真相-决策.mp4",
        mediaType = MediaType.VIDEO,
        relativePath = "思考的真相/1.5-思考的真相-决策.mp4",
        parentPath = "思考的真相",
        durationMs = 330_000L,
        positionMs = 0L,
        lastPlayedAt = 1_700_000_400_000L,
        isWatchedCompleted = true,
    )

    private fun card(positionMs: Long, isResume: Boolean): ContinueCardState {
        val item = currentItem(positionMs = positionMs)
        return ContinueCardState(
            primaryItem = item,
            nextItem = nextItem(),
            isResume = isResume,
            lastPlayedItem = item,
        )
    }

    private fun setHero(card: ContinueCardState) {
        val thumbnailStore = NoThumbnailStore(ApplicationProvider.getApplicationContext())
        composeRule.setContent {
            CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
                OneFrameTheme(appearance = lightAppearance) {
                    Box(
                        modifier = Modifier
                            .width(400.dp)
                            .background(appDesignPalette.bg)
                            .padding(horizontal = 16.dp),
                    ) {
                        ContinueHeroCard(card = card, onPlayItem = {}, onOpenDirectory = {})
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun textsUnder(node: SemanticsNode): List<String> {
        val texts = mutableListOf<String>()
        fun walk(current: SemanticsNode) {
            current.config.getOrNull(SemanticsProperties.Text)?.forEach { texts += it.text }
            current.children.forEach(::walk)
        }
        walk(node)
        return texts
    }

    private fun rootTexts(): List<String> = textsUnder(composeRule.onRoot(useUnmergedTree = true).fetchSemanticsNode())

    @Test
    fun second_round_start_card_points_to_current_item_with_resume_button_and_next() {
        setHero(card(positionMs = 5_000L, isResume = true))
        val primaryLabel = textsUnder(
            composeRule.onNodeWithTag(HERO_PRIMARY_ACTION_TAG, useUnmergedTree = true).fetchSemanticsNode(),
        ).joinToString("")
        val nextLabel = textsUnder(
            composeRule.onNodeWithTag(HERO_NEXT_ACTION_TAG, useUnmergedTree = true).fetchSemanticsNode(),
        ).joinToString("")
        val texts = rootTexts()
        assertEquals("主按钮为继续播放", "继续播放", primaryLabel)
        assertEquals("次按钮为下一个", "下一个", nextLabel)
        assertTrue("卡片标题指向当前播放的 1.4", texts.contains("1.4-思考的真相-因果"))
        assertTrue("副标题展示当前进度", texts.contains("播放中 00:05 / 05:30"))
        assertTrue("剩余时间按当前进度计算", texts.contains("还剩 05:25"))
        assertFalse("卡片不得把下一个视频当作主标题展示", texts.contains("1.5-思考的真相-决策"))
        assertFalse("不得出现播放下一个主按钮", texts.any { it.contains("播放下一个") })
        assertFalse("不得出现已播完副标题", texts.any { it.contains("接着播放同文件夹") || it.contains("已播完") })
    }

    @Test
    fun second_round_mid_card_keeps_current_item_and_progress() {
        val played = mutableListOf<Long>()
        val item = currentItem(positionMs = 150_000L)
        val state = ContinueCardState(
            primaryItem = item,
            nextItem = nextItem(),
            isResume = true,
            lastPlayedItem = item,
        )
        val thumbnailStore = NoThumbnailStore(ApplicationProvider.getApplicationContext())
        composeRule.setContent {
            CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
                OneFrameTheme(appearance = lightAppearance) {
                    Box(
                        modifier = Modifier
                            .width(400.dp)
                            .background(appDesignPalette.bg)
                            .padding(horizontal = 16.dp),
                    ) {
                        ContinueHeroCard(card = state, onPlayItem = { played += it }, onOpenDirectory = {})
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val texts = rootTexts()
        assertTrue("中段展示当前进度", texts.contains("播放中 02:30 / 05:30"))
        assertTrue("中段剩余时间", texts.contains("还剩 03:00"))
        assertTrue("主标题仍是 1.4", texts.contains("1.4-思考的真相-因果"))
        composeRule.onNodeWithTag(HERO_PRIMARY_ACTION_TAG).performTouchInput { down(center) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(HERO_PRIMARY_ACTION_TAG).performTouchInput { up() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(HERO_NEXT_ACTION_TAG).performTouchInput { down(center) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(HERO_NEXT_ACTION_TAG).performTouchInput { up() }
        composeRule.waitForIdle()
        assertEquals("主按钮继续当前视频、次按钮跳到下一个", listOf(1L, 2L), played)
    }

    @Test
    fun finished_current_item_uses_replay_instead_of_play_next_and_still_offers_next() {
        setHero(card(positionMs = 330_000L, isResume = false))
        val primaryLabel = textsUnder(
            composeRule.onNodeWithTag(HERO_PRIMARY_ACTION_TAG, useUnmergedTree = true).fetchSemanticsNode(),
        ).joinToString("")
        val nextLabel = textsUnder(
            composeRule.onNodeWithTag(HERO_NEXT_ACTION_TAG, useUnmergedTree = true).fetchSemanticsNode(),
        ).joinToString("")
        val texts = rootTexts()
        assertEquals("本次播到结尾时主按钮改为重新播放", "重新播放", primaryLabel)
        assertEquals("次按钮仍为下一个", "下一个", nextLabel)
        assertTrue("主标题仍为当前视频", texts.contains("1.4-思考的真相-因果"))
        assertTrue("展示当前播放到结尾的进度", texts.contains("播放中 05:30 / 05:30"))
        assertTrue("剩余为 00:00", texts.contains("还剩 00:00"))
        assertFalse("不得出现播放下一个", texts.any { it.contains("播放下一个") })
        assertFalse("不得出现接下来播放文案", texts.any { it.contains("接着播放同文件夹") || it.contains("已播完") })
        assertFalse("不得展示下一个视频标题作为主标题", texts.contains("1.5-思考的真相-决策"))
        val clickable = composeRule.onNodeWithTag(HERO_PRIMARY_ACTION_TAG).fetchSemanticsNode()
        assertTrue("主按钮存在且可点击", clickable.config.getOrNull(SemanticsProperties.Role) != null)
    }

    @Test
    fun recent_cards_show_current_playback_progress_instead_of_finished_label() {
        val secondRoundStart = currentItem(positionMs = 5_000L)
        val finished = nextItem()
        val thumbnailStore = NoThumbnailStore(ApplicationProvider.getApplicationContext())
        composeRule.setContent {
            CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
                OneFrameTheme(appearance = lightAppearance) {
                    Box(
                        modifier = Modifier
                            .width(400.dp)
                            .background(appDesignPalette.bg)
                            .padding(horizontal = 16.dp),
                    ) {
                        RecentRail(
                            items = listOf(secondRoundStart, finished),
                            onPlayItem = {},
                            onHistoryClick = {},
                            onClearRequest = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val texts = rootTexts()
        assertTrue("第二轮开头项展示当前进度而非已播完", texts.contains("播放到 00:05"))
        assertTrue("自然播完归零项展示全长作为当前进度", texts.contains("播放到 05:30"))
        assertFalse("最近播放轨道不得出现已播完标签", texts.contains("已播完"))
    }

    @Test
    fun progress_badge_is_used_outside_folder_and_folder_view_keeps_watched_badge() {
        fun codeOf(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
            .let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }

        val search = codeOf("ui/search/SearchResults.kt")
        val favorites = codeOf("ui/favorites/FavoritesComponents.kt")
        val rails = codeOf("ui/home/HomeRails.kt")
        val history = codeOf("ui/history/HistoryMediaItemRow.kt")
        val historyMenu = codeOf("ui/history/HistoryRowMenu.kt")
        val folderGrid = codeOf("ui/folder/FolderMediaGridTile.kt")
        val folderItems = codeOf("ui/folder/FolderMediaItems.kt")

        assertTrue("搜索结果使用当前进度徽标", search.contains("PlaybackProgressBadge(") && !search.contains("WatchStatusBadge("))
        assertTrue("收藏行使用当前进度徽标", favorites.contains("PlaybackProgressBadge(") && !favorites.contains("WatchStatusBadge("))
        assertTrue("首页最近播放展示当前进度文案", rails.contains("currentPlaybackPositionMs") && !rails.contains("home_recent_finished"))
        assertTrue("历史行展示当前进度文案而非已播完", history.contains("currentPlaybackPositionMs") && !history.contains("history_progress_finished"))
        assertTrue("历史行菜单状态描述展示当前进度", historyMenu.contains("currentPlaybackPositionMs") && !historyMenu.contains("history_state_finished"))
        assertTrue("目录网格视图保留已播完徽标", folderGrid.contains("WatchStatusBadge("))
        assertTrue("目录列表视图保留已播完徽标", folderItems.contains("WatchStatusBadge("))
        val indicators = codeOf("ui/components/MediaStatusIndicators.kt")
        val badgeStart = indicators.indexOf("fun PlaybackProgressBadge(")
        val badgeEnd = indicators.indexOf("@OptIn(ExperimentalLayoutApi::class)", badgeStart)
        assertTrue("应找到 PlaybackProgressBadge", badgeStart >= 0 && badgeEnd > badgeStart)
        val badgeBody = indicators.substring(badgeStart, badgeEnd)
        assertFalse("当前进度徽标不得读取已播完标签", badgeBody.contains("isWatchedCompleted"))
        assertFalse("当前进度徽标不得显示已播完文案", badgeBody.contains("media_status_watched"))
    }
}
