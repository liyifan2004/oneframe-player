/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot、onAllNodes、isRoot、onNodeWithContentDescription、performClick）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage、RoborazziOptions）、Compose foundation（Column/Row/background/fillMaxSize/fillMaxWidth/weight/padding）、Material3.HorizontalDivider、runtime（CompositionLocalProvider/getValue/mutableStateOf/setValue）、OneFrameTheme、AppAppearance/AppThemeMode/AppAccentId、data（ImportedFolderEntity）、domain（MediaSortField、SortDirection、MediaBrowsePolicy、MediaSortKey、MediaType）、testing（DebugVariantComposeUiRule、makeMediaItem）、ui.components.AppSortMenu、ui.folder（FolderUiState、FolderListContent）与 ui.theme（appDesignPalette、AppTextStyles）
[OUTPUT]: 导出 NaturalSortScreenshotTest（F-33 自然排序（数字）排序菜单展开态与中阿混合命名文件排序结果各浅色/深色 w400dp 共 4 张 golden 截图）
[POS]: test/ui/screenshots 的 F-33 中文数字自然排序 Roborazzi 截图回归测试。仅在 Roborazzi record/verify/compare 任务下执行，普通 testDebugUnitTest 经 RuleChain 前置假设跳过；排序结果经真实 MediaBrowsePolicy.compareMedia(NATURAL_DIGITS) 计算后交由真实 FolderListContent 渲染，菜单使用真实 AppSortMenu。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.MediaBrowsePolicy
import com.liyifan.oneframe.domain.MediaSortField
import com.liyifan.oneframe.domain.MediaSortKey
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.SortDirection
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.makeMediaItem
import com.liyifan.oneframe.ui.components.AppSortMenu
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.folder.FolderListContent
import com.liyifan.oneframe.ui.folder.FolderUiState
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appDesignPalette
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
class NaturalSortScreenshotTest {
    private val composeRule = createComposeRule()

    private val roborazziTaskGate = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val enabled = ROBORAZZI_TASK_PROPERTIES.any { property ->
                    System.getProperty(property) == "true"
                }
                assumeTrue(
                    "F-33 自然排序 golden 截图仅在 Roborazzi record/verify/compare 任务下执行",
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

    private val lightAppearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)
    private val darkAppearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_natural_digits_sort_menu_light_and_dark() {
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent { NaturalSortStage(appearance, state = null) }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("排序方式").performClick()
        composeRule.waitForIdle()
        val roots = composeRule.onAllNodes(isRoot())
        val rootCount = roots.fetchSemanticsNodes().size
        listOf(
            lightAppearance to "natural_sort_menu_light_w400dp.png",
            darkAppearance to "natural_sort_menu_dark_w400dp.png",
        ).forEach { (nextAppearance, fileName) ->
            composeRule.runOnUiThread { appearance = nextAppearance }
            composeRule.waitForIdle()
            if (rootCount > 1) {
                roots[rootCount - 1].captureRoboImage(filePath = fileName, roborazziOptions = roborazziOptions)
            } else {
                composeRule.onRoot().captureRoboImage(filePath = fileName, roborazziOptions = roborazziOptions)
            }
        }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_natural_digits_sorted_results_light_and_dark() {
        val state = sortedFolderState()
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent { NaturalSortStage(appearance, state = state) }
        composeRule.waitForIdle()
        listOf(
            lightAppearance to "natural_sort_results_light_w400dp.png",
            darkAppearance to "natural_sort_results_dark_w400dp.png",
        ).forEach { (nextAppearance, fileName) ->
            composeRule.runOnUiThread { appearance = nextAppearance }
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(filePath = fileName, roborazziOptions = roborazziOptions)
        }
    }

    @Composable
    private fun NaturalSortStage(appearance: AppAppearance, state: FolderUiState?) {
        val thumbnailStore = NoThumbnailStore(ApplicationProvider.getApplicationContext<Application>())
        CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(appDesignPalette.bg),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "第 1 季",
                            style = AppTextStyles.title,
                            color = appDesignPalette.textPrimary,
                        )
                        AppSortMenu(
                            sortField = MediaSortField.NATURAL_DIGITS,
                            sortDirection = SortDirection.ASC,
                            onSortFieldChange = {},
                            onSortDirectionChange = {},
                        )
                    }
                    HorizontalDivider(color = appDesignPalette.borderHairline)
                    if (state != null) {
                        FolderListContent(
                            uiState = state,
                            onOpenDirectory = {},
                            onItemClick = {},
                            onToggleFavorite = {},
                            onToggleSelection = {},
                            onClearFilters = {},
                            onClearSearch = {},
                            initialScroll = null,
                            onSaveScroll = { _, _, _, _ -> },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }

    private fun sortedFolderState(): FolderUiState {
        val sortedItems = sampleItems().sortedWith { first, second ->
            MediaBrowsePolicy.compareMedia(
                first = first.toSortKey(),
                second = second.toSortKey(),
                field = MediaSortField.NATURAL_DIGITS,
                direction = SortDirection.ASC,
            )
        }
        return FolderUiState(
            isLoading = false,
            folder = ImportedFolderEntity(id = 1L, name = "第 1 季", sourcePath = "Movies/Season1", importedAt = 1L),
            items = sortedItems,
            allItems = sortedItems,
            totalMediaCount = sortedItems.size,
            mediaInDirectoryCount = sortedItems.size,
            sortField = MediaSortField.NATURAL_DIGITS,
            sortDirection = SortDirection.ASC,
            gridMode = false,
        )
    }

    private fun sampleItems() = listOf(
        folderItem(1L, "第一集.mp4"),
        folderItem(2L, "第2集.mp4"),
        folderItem(3L, "第十集.mp4"),
        folderItem(4L, "第100集.mp4"),
        folderItem(5L, "第一百零五集.mp4"),
        folderItem(6L, "第1集.mp4"),
        folderItem(7L, "第一〇二集.mp4"),
        folderItem(8L, "第10集.mp4"),
    )

    private fun folderItem(id: Long, fileName: String) = makeMediaItem(
        id = id,
        folderId = 1L,
        title = fileName.substringBeforeLast('.'),
        fileName = fileName,
        mediaType = MediaType.VIDEO,
        relativePath = fileName,
        parentPath = "",
        addedAt = 100L + id,
        durationMs = 180_000L + id * 15_000L,
        sizeBytes = 10_000_000L * id,
        uri = "content://sample/$id",
    )

    private fun MediaItemEntity.toSortKey(): MediaSortKey = MediaSortKey(
        id = id,
        fileName = fileName,
        addedAt = addedAt,
        durationMs = durationMs,
        sizeBytes = sizeBytes,
        positionMs = positionMs,
    )

    private companion object {
        val ROBORAZZI_TASK_PROPERTIES: List<String> = listOf(
            "roborazzi.test.record",
            "roborazzi.test.verify",
            "roborazzi.test.compare",
        )
    }
}
