/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage、RoborazziOptions）、ApplicationProvider、Compose foundation Box/fillMaxSize、Compose runtime CompositionLocalProvider/CoroutineScope；依赖 OneFrameTheme、AppAppearance、AppThemeMode、AppAccentId、MediaRepository、testing（FakeImportedFolderDao、FakeMediaItemDao、FakeTagDao、DebugVariantComposeUiRule、cancelAndJoinScope、cancelViewModelScopeAndJoin、makeMediaItem）、kotlinx.coroutines（CoroutineScope、SupervisorJob、cancel、launch）与 kotlinx-coroutines-test.UnconfinedTestDispatcher、ui.tags（TagsRoute、TagsViewModel）、ui.hidden（HiddenMediaScreen）、ui.notice（AppNoticeHost、DefaultAppNoticeController、LocalAppNoticeController、UndoOfferSource、UndoOffer、UndoOfferUi）与 R.plurals 标签删除/隐藏恢复撤销摘要资源
[OUTPUT]: 导出 UndoFeedbackScreenshotTest（删除标签后撤销提示与隐藏页全部恢复后撤销提示 × 浅色/深色共 4 张 golden PNG 到 app/src/test/screenshots）
[POS]: test/ui/screenshots 的 B4 撤销提示 Roborazzi 截图回归测试。用真实 TagsRoute/HiddenMediaScreen 叠加全局唯一 AppNoticeHost 与真实撤销摘要文案，验证删除与全部恢复后「撤销」提示的浅深外观。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.MediaTagCrossRef
import com.liyifan.oneframe.data.TagEntity
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.FakeImportedFolderDao
import com.liyifan.oneframe.testing.FakeMediaItemDao
import com.liyifan.oneframe.testing.FakeTagDao
import com.liyifan.oneframe.testing.cancelAndJoinScope
import com.liyifan.oneframe.testing.cancelViewModelScopeAndJoin
import com.liyifan.oneframe.ui.hidden.HiddenMediaScreen
import com.liyifan.oneframe.ui.notice.AppNoticeHost
import com.liyifan.oneframe.ui.notice.DefaultAppNoticeController
import com.liyifan.oneframe.ui.notice.LocalAppNoticeController
import com.liyifan.oneframe.ui.notice.UndoOffer
import com.liyifan.oneframe.ui.notice.UndoOfferSource
import com.liyifan.oneframe.ui.notice.UndoOfferUi
import com.liyifan.oneframe.ui.tags.TagsRoute
import com.liyifan.oneframe.ui.tags.TagsViewModel
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class UndoFeedbackScreenshotTest {
    private val composeRule = createComposeRule()

    private val roborazziTaskGate = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val enabled = ROBORAZZI_TASK_PROPERTIES.any { property ->
                    System.getProperty(property) == "true"
                }
                assumeTrue(
                    "B4 撤销提示 golden 截图仅在 Roborazzi record/verify/compare 任务下执行",
                    enabled,
                )
                base.evaluate()
            }
        }
    }

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule)
        .around(roborazziTaskGate)
        .around(composeRule)

    private val roborazziOptions = RoborazziOptions(
        compareOptions = RoborazziOptions.CompareOptions(
            imageComparator = SimpleImageComparator(maxDistance = 0.02F),
            changeThreshold = 0.0001F,
        ),
    )

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val lightAppearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)
    private val darkAppearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)

    private lateinit var noticeScope: CoroutineScope
    private var externalScope: CoroutineScope? = null
    private var tagsViewModel: TagsViewModel? = null

    @After
    fun tearDown() {
        tagsViewModel?.let { viewModel -> runBlocking { viewModel.cancelViewModelScopeAndJoin() } }
        tagsViewModel = null
        externalScope?.let { scope -> runBlocking { scope.cancelAndJoinScope() } }
        externalScope = null
        if (::noticeScope.isInitialized) noticeScope.cancel()
    }

    private class FakeUndoOfferSource(
        private val recoveries: List<UndoOfferUi>,
    ) : UndoOfferSource {
        override val offers: Flow<UndoOffer> = emptyFlow()

        override suspend fun pendingRecovery(): UndoOffer? = recoveries.firstOrNull()

        override suspend fun pendingRecoveries(limit: Int): List<UndoOffer> = recoveries.take(limit)

        override suspend fun undo(id: Long) = Unit
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_tag_delete_undo_notice() {
        val dispatcher = UnconfinedTestDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        externalScope = scope
        val repository = MediaRepository(
            folderDao = FakeImportedFolderDao(),
            mediaItemDao = FakeMediaItemDao(),
            externalScope = scope,
            tagDao = FakeTagDao(
                initialTags = listOf(
                    TagEntity(id = 2L, name = "原声带", createdAt = 2L),
                    TagEntity(id = 3L, name = "待重看", createdAt = 3L),
                ),
                initialRefs = listOf(
                    MediaTagCrossRef(mediaId = 1L, tagId = 2L),
                    MediaTagCrossRef(mediaId = 2L, tagId = 2L),
                    MediaTagCrossRef(mediaId = 1L, tagId = 3L),
                ),
            ),
        )
        val viewModel = TagsViewModel(repository)
        tagsViewModel = viewModel
        noticeScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher())
        val controller = DefaultAppNoticeController(noticeScope)
        val summary = context.resources.getQuantityString(
            R.plurals.tag_undo_delete_success_format,
            3,
            "纪录片",
            3,
        )
        val undoSource = FakeUndoOfferSource(listOf(UndoOfferUi(id = 101L, summary = summary)))
        var currentAppearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = currentAppearance, fontScale = 1f) {
                CompositionLocalProvider(LocalAppNoticeController provides controller) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        TagsRoute(viewModel = viewModel, onBack = {})
                        AppNoticeHost(controller = controller, undoOfferSource = undoSource)
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText(summary).assertExists()

        composeRule.onRoot().captureRoboImage(
            filePath = "tags_delete_undo_light_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
        composeRule.runOnUiThread { currentAppearance = darkAppearance }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            filePath = "tags_delete_undo_dark_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_hidden_unhide_all_undo_notice() {
        noticeScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher())
        val controller = DefaultAppNoticeController(noticeScope)
        val summary = context.resources.getQuantityString(
            R.plurals.folder_unhide_success_format,
            3,
            3,
        )
        val undoSource = FakeUndoOfferSource(listOf(UndoOfferUi(id = 202L, summary = summary)))
        var currentAppearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = currentAppearance, fontScale = 1f) {
                CompositionLocalProvider(LocalAppNoticeController provides controller) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        HiddenMediaScreen(
                            items = emptyList(),
                            isLoading = false,
                            onBack = {},
                            onUnhide = {},
                        )
                        AppNoticeHost(controller = controller, undoOfferSource = undoSource)
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText(summary).assertExists()

        composeRule.onRoot().captureRoboImage(
            filePath = "hidden_unhide_all_undo_light_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
        composeRule.runOnUiThread { currentAppearance = darkAppearance }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            filePath = "hidden_unhide_all_undo_dark_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
    }

    private companion object {
        val ROBORAZZI_TASK_PROPERTIES = listOf(
            "roborazzi.test.record",
            "roborazzi.test.verify",
            "roborazzi.test.compare",
        )
    }
}
