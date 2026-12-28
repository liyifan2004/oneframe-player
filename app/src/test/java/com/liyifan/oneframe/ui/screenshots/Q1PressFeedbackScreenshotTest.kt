/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onAllNodes、onNodeWithTag、onNodeWithText、onRoot、performTouchInput）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage、RoborazziOptions）、OneFrameTheme、domain（AppAccentId、AppAppearance、AppThemeMode、AbRepeatState、Breadcrumb、MediaType）、ui.navigation（RootTab、RootTabShell）、ui.components（MediaListRow、AppButton、AppButtonVariant、AppTextButton、AppIconButton、AppIconButtonOptions、AppIcons、BreadcrumbBar、LocalThumbnailStore）、ui.player（PlayerBottomControlsLive、PlayerBottomChromeState、LocalPlayerBottomChromeState、LocalPlayerScreenCornerRadius、PlayerScreenCornerRadiusSource）、ui.theme（MediaOverlayTokens、AppTextStyles、Spacing、appDesignPalette）与同包 NoThumbnailStore
[OUTPUT]: 导出 Q1PressFeedbackScreenshotTest（G-01 底部导航按压浅/深 2 张、G-02 媒体列表按压与长按浅/深 4 张、G-02 带 ⋮ 溢出按钮媒体行按压与长按浅/深 4 张、G-03 播放器底栏五按钮按压浅/深 10 张、G-03 w600dp 与横屏播放器按压浅/深各 2 张共 4 张、G-04 可点按文字常态与按压浅/深 4 张，共 28 张 q1_* PNG 到 app/src/test/screenshots）
[POS]: test/ui/screenshots 的 Q1 交互反馈与可点按语义（G-01–G-04）Roborazzi 验收证据测试。仅用于主控看图验收与回归对照，使用真实共享组件与真实触摸按下状态；仅在 Roborazzi record/verify/compare 任务下执行，普通单测经 RuleChain 前置假设跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.oneframe.domain.AbRepeatState
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.Breadcrumb
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.components.AppIconButton
import com.liyifan.oneframe.ui.components.AppIconButtonOptions
import com.liyifan.oneframe.ui.components.AppTextButton
import com.liyifan.oneframe.ui.components.BreadcrumbBar
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.components.MediaListRow
import com.liyifan.oneframe.ui.navigation.RootTab
import com.liyifan.oneframe.ui.navigation.RootTabShell
import com.liyifan.oneframe.ui.player.LocalPlayerBottomChromeState
import com.liyifan.oneframe.ui.player.LocalPlayerScreenCornerRadius
import com.liyifan.oneframe.ui.player.PLAYER_CHROME_TOOL_LOCK_TAG
import com.liyifan.oneframe.ui.player.PLAYER_CHROME_TOOL_QUEUE_TAG
import com.liyifan.oneframe.ui.player.PLAYER_CHROME_TOOL_SPEED_TAG
import com.liyifan.oneframe.ui.player.PLAYER_CHROME_TOOL_TIMER_TAG
import com.liyifan.oneframe.ui.player.PLAYER_CHROME_TOOL_VOLUME_TAG
import com.liyifan.oneframe.ui.player.PlayerBottomChromeState
import com.liyifan.oneframe.ui.player.PlayerBottomControlsLive
import com.liyifan.oneframe.ui.player.PlayerScreenCornerRadiusSource
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import org.junit.Assert.assertTrue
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
@Config(sdk = [34], application = Application::class, qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
class Q1PressFeedbackScreenshotTest {
    private val composeRule = createComposeRule()

    private val roborazziTaskGate = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val enabled = ROBORAZZI_TASK_PROPERTIES.any { property ->
                    System.getProperty(property) == "true"
                }
                assumeTrue("Q1 交互反馈截图仅在 Roborazzi record/verify/compare 任务下执行", enabled)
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

    private fun capture(fileName: String) {
        composeRule.onRoot().captureRoboImage(filePath = fileName, roborazziOptions = roborazziOptions)
    }

    @Test
    fun capture_g01_bottom_nav_pressed_light_and_dark() {
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                RootTabShell(currentTab = RootTab.LIBRARY, onTabSelected = {}) {
                    Box(modifier = Modifier.fillMaxSize().background(appDesignPalette.bg))
                }
            }
        }
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, suffix) ->
            composeRule.runOnUiThread { appearance = target }
            composeRule.waitForIdle()
            val historyTab = composeRule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))[1]
            historyTab.performTouchInput { down(center) }
            composeRule.waitForIdle()
            capture("q1_g01_bottom_nav_pressed_${suffix}_w400dp.png")
            historyTab.performTouchInput { up() }
            composeRule.waitForIdle()
        }
    }

    @Test
    fun capture_g02_media_list_press_and_long_press_light_and_dark() {
        var appearance by mutableStateOf(lightAppearance)
        var longPressed by mutableStateOf(false)
        val thumbnailStore = NoThumbnailStore(ApplicationProvider.getApplicationContext<Application>())
        composeRule.setContent {
            MediaListStage(
                appearance = appearance,
                thumbnailStore = thumbnailStore,
                onLongPress = { longPressed = true },
            )
        }
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, suffix) ->
            composeRule.runOnUiThread {
                appearance = target
                longPressed = false
            }
            composeRule.waitForIdle()
            val row = composeRule.onNodeWithText("第二集：长按与按压测试")
            row.performTouchInput { down(center) }
            composeRule.waitForIdle()
            capture("q1_g02_media_list_press_${suffix}_w400dp.png")
            composeRule.mainClock.advanceTimeBy(700L)
            composeRule.waitForIdle()
            composeRule.runOnIdle {
                assertTrue("按住 700ms 必须触发 MediaListRow onLongClick", longPressed)
            }
            capture("q1_g02_media_list_long_press_${suffix}_w400dp.png")
            row.performTouchInput { up() }
            composeRule.waitForIdle()
        }
    }

    @Test
    fun capture_g02_media_list_with_overflow_press_and_long_press_light_and_dark() {
        var appearance by mutableStateOf(lightAppearance)
        var longPressed by mutableStateOf(false)
        val thumbnailStore = NoThumbnailStore(ApplicationProvider.getApplicationContext<Application>())
        composeRule.setContent {
            MediaListOverflowStage(
                appearance = appearance,
                thumbnailStore = thumbnailStore,
                onLongPress = { longPressed = true },
            )
        }
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, suffix) ->
            composeRule.runOnUiThread {
                appearance = target
                longPressed = false
            }
            composeRule.waitForIdle()
            val row = composeRule.onNodeWithText("第二集：长按与按压测试")
            row.performTouchInput { down(center) }
            composeRule.waitForIdle()
            capture("q1_g02_overflow_press_${suffix}_w400dp.png")
            composeRule.mainClock.advanceTimeBy(700L)
            composeRule.waitForIdle()
            composeRule.runOnIdle {
                assertTrue("按住 700ms 必须触发 MediaListRow onLongClick（长按与按压共享同一层高亮）", longPressed)
            }
            capture("q1_g02_overflow_long_press_${suffix}_w400dp.png")
            row.performTouchInput { up() }
            composeRule.waitForIdle()
        }
    }

    @Test
    fun capture_g03_player_bottom_five_buttons_pressed_light_and_dark() {
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                PlayerBottomStage()
            }
        }
        val buttonTags = listOf(
            "queue" to PLAYER_CHROME_TOOL_QUEUE_TAG,
            "speed" to PLAYER_CHROME_TOOL_SPEED_TAG,
            "timer" to PLAYER_CHROME_TOOL_TIMER_TAG,
            "volume" to PLAYER_CHROME_TOOL_VOLUME_TAG,
            "lock" to PLAYER_CHROME_TOOL_LOCK_TAG,
        )
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, suffix) ->
            composeRule.runOnUiThread { appearance = target }
            composeRule.waitForIdle()
            buttonTags.forEach { (name, tag) ->
                val node = composeRule.onNodeWithTag(tag)
                node.performTouchInput { down(center) }
                composeRule.waitForIdle()
                capture("q1_g03_player_bottom_${name}_pressed_${suffix}_w400dp.png")
                node.performTouchInput { up() }
                composeRule.waitForIdle()
            }
        }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w600dp-h800dp-port-xhdpi")
    fun capture_g03_player_bottom_w600dp_pressed_light_and_dark() {
        captureRepresentativePlayerPress(
            filePrefix = "q1_g03_player_bottom_w600dp_queue_pressed",
            sizeSuffix = "w600dp",
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w800dp-h400dp-land-xhdpi")
    fun capture_g03_player_bottom_landscape_pressed_light_and_dark() {
        captureRepresentativePlayerPress(
            filePrefix = "q1_g03_player_bottom_landscape_queue_pressed",
            sizeSuffix = "w800dp",
        )
    }

    private fun captureRepresentativePlayerPress(filePrefix: String, sizeSuffix: String) {
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                PlayerBottomStage()
            }
        }
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, suffix) ->
            composeRule.runOnUiThread { appearance = target }
            composeRule.waitForIdle()
            val queue = composeRule.onNodeWithTag(PLAYER_CHROME_TOOL_QUEUE_TAG)
            queue.performTouchInput { down(center) }
            composeRule.waitForIdle()
            capture("${filePrefix}_${suffix}_$sizeSuffix.png")
            queue.performTouchInput { up() }
            composeRule.waitForIdle()
        }
    }

    @Test
    fun capture_g04_text_action_vs_plain_text_light_and_dark() {
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                TextActionStage()
            }
        }
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, suffix) ->
            composeRule.runOnUiThread { appearance = target }
            composeRule.waitForIdle()
            capture("q1_g04_text_action_normal_${suffix}_w400dp.png")
            val action = composeRule.onNodeWithText("管理")
            action.performTouchInput { down(center) }
            composeRule.waitForIdle()
            capture("q1_g04_text_action_pressed_${suffix}_w400dp.png")
            action.performTouchInput { up() }
            composeRule.waitForIdle()
        }
    }

    private companion object {
        val ROBORAZZI_TASK_PROPERTIES: List<String> = listOf(
            "roborazzi.test.record",
            "roborazzi.test.verify",
            "roborazzi.test.compare",
        )
    }
}

private val Q1_VIDEO_BACKDROP: Color = Color(0xFFD5D1CB)

@Composable
private fun PlayerBottomStage() {
    val expansion = remember { mutableFloatStateOf(1f) }
    val chromeState = remember { PlayerBottomChromeState(expansion = expansion, expanded = true) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Q1_VIDEO_BACKDROP),
    ) {
        CompositionLocalProvider(
            LocalPlayerBottomChromeState provides chromeState,
            LocalPlayerScreenCornerRadius provides PlayerScreenCornerRadiusSource.Fixed(24.dp),
        ) {
            PlayerBottomControlsLive(
                positionMs = { 1_429_000L },
                bufferedPositionMs = { 2_100_000L },
                durationMs = { 2_368_000L },
                timerLabel = { null },
                speed = { 1.2f },
                volumeLevel = { 1.5f },
                isScrubbing = false,
                onScrubStart = {},
                onScrub = {},
                onScrubEnd = {},
                onSpeedClick = {},
                onVolumeClick = {},
                onTimerClick = {},
                onLockClick = {},
                darkOverlay = true,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                keyboardSeekStepMs = 10_000L,
                abRepeatState = AbRepeatState(),
                abRepeatEnabled = false,
            )
        }
    }
}

@Composable
private fun TextActionStage() {
    val palette = appDesignPalette
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .padding(horizontal = Spacing.s16, vertical = Spacing.s24),
        verticalArrangement = Arrangement.spacedBy(Spacing.s12),
    ) {
        BreadcrumbBar(
            crumbs = listOf(
                Breadcrumb(path = "/", label = "存储"),
                Breadcrumb(path = "/课程", label = "课程"),
                Breadcrumb(path = "/课程/写作", label = "写作"),
            ),
            onNavigate = {},
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppTextButton(onClick = {}) {
                Text(text = "管理")
            }
            AppButton(text = "查看全部", onClick = {}, variant = AppButtonVariant.Ghost)
            AppButton(text = "清空", onClick = {}, variant = AppButtonVariant.Destructive)
        }
        Spacer(Modifier.height(Spacing.s8))
        Text(
            text = "这是页面正文：不可点按，不应出现按压反馈。",
            style = AppTextStyles.body,
            color = palette.textPrimary,
        )
        Text(
            text = "这是次级说明文字：同样只是纯文本。",
            style = AppTextStyles.caption,
            color = palette.textSecondary,
        )
    }
}

@Composable
private fun MediaListStage(
    appearance: AppAppearance,
    thumbnailStore: NoThumbnailStore,
    onLongPress: () -> Unit,
) {
    CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
        OneFrameTheme(appearance = appearance, fontScale = 1f) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(appDesignPalette.bg)
                    .padding(top = Spacing.s32),
            ) {
                MediaListRow(
                    title = "第一集：列表普通行",
                    uri = "content://sample/1",
                    mediaType = MediaType.VIDEO,
                    durationMs = 2_430_000L,
                    onClick = {},
                    onLongClick = {},
                )
                MediaListRow(
                    title = "第二集：长按与按压测试",
                    uri = "content://sample/2",
                    mediaType = MediaType.VIDEO,
                    durationMs = 2_430_000L,
                    onClick = {},
                    onLongClick = onLongPress,
                )
                MediaListRow(
                    title = "第三集：列表普通行",
                    uri = "content://sample/3",
                    mediaType = MediaType.VIDEO,
                    durationMs = 2_430_000L,
                    onClick = {},
                    showDivider = false,
                )
            }
        }
    }
}

@Composable
private fun MediaListOverflowStage(
    appearance: AppAppearance,
    thumbnailStore: NoThumbnailStore,
    onLongPress: () -> Unit,
) {
    CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
        OneFrameTheme(appearance = appearance, fontScale = 1f) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(appDesignPalette.bg)
                    .padding(top = Spacing.s32),
            ) {
                OverflowMediaRow(title = "第一集：列表普通行", uri = "content://sample/1")
                OverflowMediaRow(
                    title = "第二集：长按与按压测试",
                    uri = "content://sample/2",
                    onLongClick = onLongPress,
                )
                OverflowMediaRow(
                    title = "第三集：列表普通行",
                    uri = "content://sample/3",
                    showDivider = false,
                )
            }
        }
    }
}

@Composable
private fun OverflowMediaRow(
    title: String,
    uri: String,
    showDivider: Boolean = true,
    onLongClick: () -> Unit = {},
) {
    val palette = appDesignPalette
    MediaListRow(
        title = title,
        uri = uri,
        mediaType = MediaType.VIDEO,
        durationMs = 2_430_000L,
        onClick = {},
        onLongClick = onLongClick,
        showDivider = showDivider,
        trailing = {
            AppIconButton(
                icon = AppIcons.MoreVert,
                hint = "更多操作",
                onClick = {},
                options = AppIconButtonOptions(tint = palette.textTertiary),
            )
        },
    )
}
