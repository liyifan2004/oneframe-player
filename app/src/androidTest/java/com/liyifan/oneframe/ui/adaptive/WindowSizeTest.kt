/*
[INPUT]: 依赖 Compose UI Test（createAndroidComposeRule、ComponentActivity、DeviceConfigurationOverride 的 ForcedSize/FontScale/DarkMode、testTag/onNodeWithTag、getUnclippedBoundsInRoot、assertIsDisplayed/assertHeightIsAtLeast、hasText/hasClickAction）、CompositionLocalProvider、LocalDensity、SideEffect、OneFrameTheme、appColors、AppAppearance、AppThemeMode、AppAccentId、AppTopBar、AppPrimaryButton、AppSecondaryButton、AudioPlayerLayout、LocalThumbnailStore、ThumbnailStore、MediaItemEntity、MediaType 与 DpSize/dp
[OUTPUT]: 导出 WindowSizeTest（320×568dp + 2.0× 字号下顶栏与主次按钮可见且触控高度达标、891×411dp 横屏下 AudioPlayerLayout 控制组位于标题右侧、1280×800dp 展开尺寸下顶栏与操作区完整显示、DarkMode 覆盖使跟随系统主题切换为深色，4 个窗口尺寸与配置覆盖仪器测试）
[POS]: androidTest 的窗口尺寸、字体倍率与系统深浅覆盖测试。经 DeviceConfigurationOverride 强制配置子树尺寸/字号/深浅，验证紧凑竖屏、横屏与宽屏布局关键元素可达且不裁切。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.adaptive

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.DarkMode
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.ThumbnailStore
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.ui.components.AppPrimaryButton
import com.liyifan.oneframe.ui.components.AppSecondaryButton
import com.liyifan.oneframe.ui.components.AppTopBar
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.player.AudioPlayerLayout
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

class WindowSizeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun compact_320dp_with_2x_font_keeps_header_and_actions_visible() {
        var observedFontScale = 1f
        composeRule.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(320.dp, 568.dp)),
            ) {
                DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(2.0f)) {
                    OneFrameTheme(appearance = AppAppearance()) {
                        val density = LocalDensity.current
                        SideEffect { observedFontScale = density.fontScale }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("window-root")
                                .padding(16.dp),
                        ) {
                            AppTopBar(
                                title = "很长很长的媒体库标题用于验证两倍字号换行",
                                subtitle = "共 12 个文件夹",
                                onBack = {},
                            )
                            Spacer(Modifier.height(16.dp))
                            AppPrimaryButton(text = "导入文件夹", onClick = {})
                            Spacer(Modifier.height(8.dp))
                            AppSecondaryButton(text = "取消", onClick = {})
                        }
                    }
                }
            }
        }

        composeRule.waitForIdle()
        val rootBounds = composeRule.onNodeWithTag("window-root").getUnclippedBoundsInRoot()
        assertTrue(
            "紧凑屏宽度应受 ForcedSize 约束为 320dp：width=${rootBounds.right.value - rootBounds.left.value}",
            abs((rootBounds.right.value - rootBounds.left.value) - 320f) <= 1f,
        )
        assertEquals(2.0f, observedFontScale, 0.001f)
        composeRule.onNodeWithText("导入文件夹").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("取消").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("共 12 个文件夹").assertIsDisplayed()
    }

    @Test
    fun landscape_891dp_audio_layout_places_controls_beside_title() {
        val thumbnailStore = ThumbnailStore(context)
        val item = MediaItemEntity(
            id = 1L,
            folderId = 2L,
            uri = "content://test/audio/1",
            title = "测试音频",
            fileName = "test.mp3",
            mediaType = MediaType.AUDIO,
            durationMs = 60_000L,
            sizeBytes = 2_048L,
            relativePath = "Season1/test.mp3",
            parentPath = "Season1",
            addedAt = 0L,
        )
        composeRule.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(891.dp, 411.dp)),
            ) {
                CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
                    OneFrameTheme(appearance = AppAppearance()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("window-root"),
                        ) {
                            AudioPlayerLayout(
                                item = item,
                                artworkSizeDp = 160,
                                isLandscape = true,
                                controlsShown = true,
                                centerControls = { _ -> Text("CENTER") },
                                bottomControls = { Text("BOTTOM") },
                            )
                        }
                    }
                }
            }
        }

        composeRule.waitForIdle()
        val rootBounds = composeRule.onNodeWithTag("window-root").getUnclippedBoundsInRoot()
        assertTrue(
            "横屏宽度应受 ForcedSize 约束为 891dp：width=${rootBounds.right.value - rootBounds.left.value}",
            abs((rootBounds.right.value - rootBounds.left.value) - 891f) <= 1f,
        )
        assertTrue(
            "横屏高度应受 ForcedSize 约束为 411dp：height=${rootBounds.bottom.value - rootBounds.top.value}",
            abs((rootBounds.bottom.value - rootBounds.top.value) - 411f) <= 1f,
        )
        val titleBounds = composeRule.onNodeWithText("test").assertIsDisplayed().getUnclippedBoundsInRoot()
        val centerBounds = composeRule.onNodeWithText("CENTER").assertIsDisplayed().getUnclippedBoundsInRoot()
        composeRule.onNodeWithText("BOTTOM").assertIsDisplayed()
        assertTrue(
            "横屏控制组应位于标题信息右侧：title.right=${titleBounds.right.value}, center.left=${centerBounds.left.value}",
            centerBounds.left.value >= titleBounds.right.value,
        )
    }

    @Test
    fun expanded_1280dp_keeps_header_and_primary_actions_visible_at_1_3x() {
        composeRule.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(1280.dp, 800.dp)),
            ) {
                DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(1.3f)) {
                    OneFrameTheme(appearance = AppAppearance()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("window-root")
                                .padding(24.dp),
                        ) {
                            AppTopBar(
                                title = "宽屏媒体库",
                                subtitle = "平板与折叠屏展开布局",
                                onBack = {},
                            )
                            Spacer(Modifier.height(24.dp))
                            AppPrimaryButton(text = "开始导入", onClick = {})
                            Spacer(Modifier.height(8.dp))
                            AppSecondaryButton(text = "稍后再说", onClick = {})
                        }
                    }
                }
            }
        }

        composeRule.waitForIdle()
        val rootBounds = composeRule.onNodeWithTag("window-root").getUnclippedBoundsInRoot()
        assertTrue(
            "宽屏宽度应受 ForcedSize 约束为 1280dp：width=${rootBounds.right.value - rootBounds.left.value}",
            abs((rootBounds.right.value - rootBounds.left.value) - 1280f) <= 1f,
        )
        composeRule.onNodeWithText("宽屏媒体库").assertIsDisplayed()
        composeRule.onNodeWithText("平板与折叠屏展开布局").assertIsDisplayed()
        composeRule.onNodeWithText("开始导入").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("稍后再说").assertIsDisplayed()
    }

    @Test
    fun dark_mode_override_switches_follow_system_theme() {
        var resolvedIsLight = true
        composeRule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.DarkMode(true)) {
                OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.SYSTEM, accent = AppAccentId.AMBER)) {
                    val colors = appColors
                    SideEffect { resolvedIsLight = colors.isLight }
                    Box(modifier = Modifier.fillMaxSize())
                }
            }
        }
        composeRule.waitForIdle()
        assertFalse("DarkMode(true) 覆盖下跟随系统主题应解析为深色", resolvedIsLight)
    }
}
