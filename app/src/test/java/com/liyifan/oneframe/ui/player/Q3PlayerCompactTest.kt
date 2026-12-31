/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、androidx.test.core.app.ApplicationProvider、androidx.activity.ComponentActivity、androidx.compose.ui.test.junit4.createAndroidComposeRule、Compose foundation（Box、fillMaxSize、fillMaxWidth、width）、runtime（Composable、CompositionLocalProvider、MutableState、mutableStateOf）、ui（Alignment、Modifier、graphics.Color、platform.LocalContext/LocalResources/LocalConfiguration、unit.dp）、Compose UI Test（onNodeWithTag、onNodeWithText、onNodeWithContentDescription、onRoot、getUnclippedBoundsInRoot、assertExists、assertIsDisplayed）、OneFrameTheme、domain（AppAccentId、AppAppearance、AppSettings、AppThemeMode、MediaType、VolumeGainPolicy）、testing（DebugVariantComposeUiRule、KotlinSourceScanner、makeMediaItem）、ui.components.seekBarTrackCenterY、ui.player（PlayerBottomControlsLive、TopBarOverlay、PlayerTopBarTransitionState、LocalPlayerTopBarTransition、PlayerSettingsSheetContent、PlayerSettingsState、PlayerSettingsCallbacks、PlayerGestureFeedbackLayer、PlayerGestureFeedbackState、PlayerSpeedLockRing、PLAYER_CHROME_TIME_TAG、PLAYER_CHROME_TOOLS_TAG、PLAYER_CHROME_TOP_TITLE_TAG、playerUtilityButtonDescription、shouldInlineTimeAndTools、bottomBarUsableWidthDp、resolvePlayerCalloutHeights、PlayerChromeOrientation）与 ui.theme（AppPlayerLayout、OneFrameTheme、Spacing）、androidx.core.view（ViewCompat、WindowInsetsCompat）、androidx.core.graphics.Insets、android.view（DisplayCutout、View、ViewGroup）与 R.string.player_* 资源
[OUTPUT]: 导出 Q3PlayerCompactTest（G-05 shouldInlineTimeAndTools 阈值矩阵、400dp 竖屏时间与工具同行且工具未缩放、resolvePlayerCalloutHeights 横竖屏预算、G-06 seekBarTrackCenterY 横屏 36dp 与默认 28dp、横屏 TopBarOverlay 单行标题与容器高度、G-07 手势反馈层源码门禁与默认/不对称 cutout 下锁定圆环槽水平居中（倍速信息已迁至进度条气泡）、G-08 播放设置滚动区顶部让位源码门禁与首项播放速度可见，8 个用例）
[POS]: test/ui/player 的 Q3 播放器紧凑化批次（G-05–G-08）回归测试。混合纯规则断言、Robolectric + Compose 真实渲染测距与源码门禁，验证竖屏时间工具同行、横屏标题单行与进度轨道下移、手势反馈顶部栈居中及播放设置首项完整可见。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Application
import android.content.Context
import android.view.DisplayCutout
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.VolumeGainPolicy
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.testing.makeMediaItem
import com.liyifan.oneframe.ui.components.seekBarTrackCenterY
import com.liyifan.oneframe.ui.formatPlaybackSpeed
import com.liyifan.oneframe.ui.theme.AppPlayerLayout
import com.liyifan.oneframe.ui.theme.OneFrameTheme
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
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
class Q3PlayerCompactTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun source(relativePath: String): String {
        val file = File(mainJavaDir, "com/liyifan/oneframe/$relativePath")
        assertTrue("找不到源码：$relativePath", file.isFile)
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    private fun toolDescriptions(): List<String> = listOf(
        context.getString(R.string.player_playback_queue),
        playerUtilityButtonDescription(
            context.getString(R.string.player_playback_speed),
            formatPlaybackSpeed(1f),
        ),
        context.getString(R.string.player_sleep_timer_title),
        playerUtilityButtonDescription(
            context.getString(R.string.player_playback_volume),
            VolumeGainPolicy.percentLabel(1f),
        ),
        context.getString(R.string.player_lock_controls),
    )

    @Test
    fun inline_time_and_tools_threshold_matrix() {
        assertEquals(368f, bottomBarUsableWidthDp(400f, 16f), 0.001f)
        assertEquals(379f, bottomBarUsableWidthDp(411f, 16f), 0.001f)
        assertTrue("400dp 默认字号可用宽 368dp 应合回同行", shouldInlineTimeAndTools(1f, 368f))
        assertTrue("411dp 默认字号可用宽 379dp 应合回同行", shouldInlineTimeAndTools(1f, 379f))
        assertFalse("360dp 可用宽 328dp 不放同行", shouldInlineTimeAndTools(1f, 328f))
        assertFalse("320dp 可用宽 288dp 不放同行", shouldInlineTimeAndTools(1f, 288f))
        assertFalse("字体倍率 ≥1.3 不放同行", shouldInlineTimeAndTools(1.3f, 379f))
        assertFalse("字体倍率 2.0 不放同行", shouldInlineTimeAndTools(2f, 800f))
        assertFalse("1.2× 可用宽 368dp 低于 375.2dp 不放同行", shouldInlineTimeAndTools(1.2f, 368f))
        assertTrue("1.2× 可用宽 379dp 不低于 375.2dp 可放同行", shouldInlineTimeAndTools(1.2f, 379f))
    }

    @Test
    fun portrait_400dp_time_and_tools_share_one_row_without_scaling() {
        composeRule.setContent {
            OneFrameTheme(
                appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER),
                fontScale = 1f,
            ) {
                Box(modifier = Modifier.width(400.dp)) {
                    PlayerBottomControlsLive(
                        positionMs = { 60_000L },
                        bufferedPositionMs = { 60_000L },
                        durationMs = { 120_000L },
                        timerLabel = { null },
                        speed = { 1f },
                        volumeLevel = { 1f },
                        isScrubbing = false,
                        onScrubStart = {},
                        onScrub = {},
                        onScrubEnd = {},
                        onSpeedClick = {},
                        onTimerClick = {},
                        onVolumeClick = {},
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val time = composeRule.onNodeWithTag(PLAYER_CHROME_TIME_TAG)
            .assertExists()
            .getUnclippedBoundsInRoot()
        val tools = composeRule.onNodeWithTag(PLAYER_CHROME_TOOLS_TAG)
            .assertExists()
            .getUnclippedBoundsInRoot()
        val timeCenterY = (time.top.value + time.bottom.value) / 2f
        val toolsCenterY = (tools.top.value + tools.bottom.value) / 2f
        assertTrue(
            "时间与工具行必须同一行：time=$time tools=$tools",
            abs(timeCenterY - toolsCenterY) <= 1f,
        )
        assertEquals("时间左缘贴 16dp 内容盒内缩", 16f, time.left.value, 1f)
        assertToolRowGeometry()
    }

    private fun assertToolRowGeometry() {
        val bounds = toolDescriptions().map { description ->
            composeRule.onNodeWithContentDescription(description)
                .assertExists()
                .getUnclippedBoundsInRoot()
        }
        val centers = bounds.map { (it.left.value + it.right.value) / 2f }
        centers.zipWithNext().forEachIndexed { index, (first, second) ->
            assertEquals(
                "第 ${index + 1} 与第 ${index + 2} 个工具中心距应为 52dp",
                52f,
                second - first,
                1f,
            )
        }
        bounds.forEach { bound ->
            assertEquals("工具槽位宽度 48dp（未缩放）", 48f, (bound.right - bound.left).value, 1f)
            assertEquals("工具按钮保持 48dp 槽位高度（未缩放）", 48f, (bound.bottom - bound.top).value, 1f)
        }
        assertEquals("最右锁定按钮 right = 400dp − 16dp", 384f, bounds.last().right.value, 2f)
    }

    @Test
    fun callout_heights_reflect_inline_row_and_landscape_compact_title() {
        val landscape = resolvePlayerCalloutHeights(
            orientation = PlayerChromeOrientation.Landscape,
            layoutWidthDp = 800f,
        )
        assertEquals("横屏顶部单行 = 返回 + 标题路径 + 按钮同处 48dp", 48f, landscape.top.value, 0.001f)
        assertEquals("横屏底部 = 进度槽 48 + 时间工具同行 48", 96f, landscape.bottom.value, 0.001f)
        assertEquals("横屏合计 144dp", 144f, landscape.total.value, 0.001f)
        assertTrue("横屏比例仍 ≤ 55%", landscape.total.value / 400f <= 0.55f + 0.0001f)

        val portrait = resolvePlayerCalloutHeights(
            orientation = PlayerChromeOrientation.Portrait,
            layoutWidthDp = 400f,
        )
        assertEquals("竖屏 400dp 默认字号顶部 104dp", 104f, portrait.top.value, 0.001f)
        assertEquals("竖屏 400dp 默认字号底部 = 传输 80 + 进度 48 + 同行 48", 176f, portrait.bottom.value, 0.001f)
        assertEquals("竖屏合计压到 280dp", 280f, portrait.total.value, 0.001f)
        assertTrue("竖屏比例仍 ≤ 45%", portrait.total.value / 800f <= 0.45f + 0.0001f)
        assertTrue("横屏合计低于竖屏", landscape.total < portrait.total)
    }

    @Test
    fun seek_bar_center_uses_landscape_token_and_defaults_to_portrait_token() {
        assertEquals(36f, AppPlayerLayout.landscapeSeekBarCenterY.value, 0.001f)
        assertEquals(28f, AppPlayerLayout.seekBarCenterY.value, 0.001f)
        assertEquals(
            "横屏展开态轨道中心下移到 36dp",
            36f,
            seekBarTrackCenterY(1f, AppPlayerLayout.landscapeSeekBarCenterY).value,
            0.001f,
        )
        assertEquals(
            "默认展开态仍为 28dp",
            AppPlayerLayout.seekBarCenterY,
            seekBarTrackCenterY(1f),
        )
        assertEquals("常驻细条 0 值仍为 1dp", 1f, seekBarTrackCenterY(0f).value, 0.001f)
        val landscapeDistanceToBottom = 48f - AppPlayerLayout.landscapeSeekBarCenterY.value
        val portraitDistanceToBottom = 48f - AppPlayerLayout.seekBarCenterY.value
        assertTrue(
            "横屏轨道距槽底 12dp 小于旧 20dp：$landscapeDistanceToBottom vs $portraitDistanceToBottom",
            landscapeDistanceToBottom < portraitDistanceToBottom,
        )
        assertEquals(12f, landscapeDistanceToBottom, 0.001f)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w800dp-h400dp-land-xhdpi")
    fun landscape_top_bar_renders_title_and_path_on_single_line() {
        val item = makeMediaItem(
            id = 9L,
            folderId = 1L,
            title = "深潜第一集",
            fileName = "深潜第一集.mp4",
            mediaType = MediaType.VIDEO,
            relativePath = "第 1 季/深潜第一集.mp4",
            parentPath = "第 1 季",
            durationMs = 2_368_000L,
            positionMs = 1_429_000L,
            uri = "content://sample/9",
        )
        composeRule.setContent {
            OneFrameTheme(
                appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER),
                fontScale = 1f,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    CompositionLocalProvider(
                        LocalPlayerTopBarTransition provides PlayerTopBarTransitionState(),
                    ) {
                        TopBarOverlay(
                            item = item,
                            folderName = "电影收藏",
                            onBack = {},
                            withScrim = true,
                            showTitle = true,
                            showPipButton = true,
                            showFullscreenButton = true,
                            showSettingsButton = true,
                            isLandscape = true,
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        assertLandscapeTopRowGeometry(titleText = "深潜第一集", pathText = "电影收藏/第 1 季/深潜第一集.mp4")
    }

    private fun assertLandscapeTopRowGeometry(titleText: String, pathText: String) {
        val title = composeRule.onNodeWithText(titleText).assertExists().getUnclippedBoundsInRoot()
        val path = composeRule.onNodeWithText(pathText).assertExists().getUnclippedBoundsInRoot()
        val titleCenterY = (title.top.value + title.bottom.value) / 2f
        val pathCenterY = (path.top.value + path.bottom.value) / 2f
        assertTrue(
            "横屏标题与路径需同一行：title=$title path=$path",
            abs(titleCenterY - pathCenterY) <= 1f,
        )
        assertTrue("路径位于标题右侧", path.left.value > title.right.value)
        val container = composeRule.onNodeWithTag(PLAYER_CHROME_TOP_TITLE_TAG)
            .assertExists()
            .getUnclippedBoundsInRoot()
        assertTrue(
            "横屏标题容器单行高度应 ≤32dp：$container",
            (container.bottom - container.top).value <= 32f,
        )
        val row = composeRule.onNodeWithTag(PLAYER_CHROME_TOP_ACTIONS_TAG)
            .assertExists()
            .getUnclippedBoundsInRoot()
        assertEquals("横屏顶部整行高度固定 48dp", 48f, (row.bottom - row.top).value, 0.5f)
        val back = composeRule.onNodeWithContentDescription(context.getString(R.string.player_back))
            .assertExists()
            .getUnclippedBoundsInRoot()
        val actionBounds = listOf(
            context.getString(R.string.player_exit_fullscreen),
            context.getString(R.string.player_player_settings),
        ).map { label ->
            composeRule.onNodeWithContentDescription(label)
                .assertExists()
                .getUnclippedBoundsInRoot()
        }
        val rowCenterY = (row.top.value + row.bottom.value) / 2f
        (listOf(back, title, path, container) + actionBounds).forEach { bound ->
            val centerY = (bound.top.value + bound.bottom.value) / 2f
            assertTrue(
                "横屏返回/标题/路径/按钮必须同一行居中对齐：centerY=$centerY rowCenterY=$rowCenterY",
                abs(centerY - rowCenterY) <= 1f,
            )
            assertTrue(
                "横屏顶部元素必须落在 48dp 行内：bound=$bound row=$row",
                bound.top.value >= row.top.value - 1f && bound.bottom.value <= row.bottom.value + 1f,
            )
        }
        val firstActionLeft = actionBounds.minOf { it.left.value }
        assertTrue(
            "返回按钮在左、标题紧跟其右且不重叠：back=$back container=$container",
            container.left.value >= back.right.value - 0.5f,
        )
        assertTrue(
            "标题/路径容器右缘与右侧按钮组保持不重叠：container=$container actionsLeft=$firstActionLeft",
            container.right.value <= firstActionLeft + 0.5f,
        )
        assertTrue(
            "右侧按钮组靠右且最右缘落在内容盒右缘：lastAction=${actionBounds.last()}",
            actionBounds.last().right.value <= row.right.value + 0.5f &&
                actionBounds.zipWithNext().all { (first, second) -> second.left.value >= first.right.value },
        )
    }

    @Test
    fun gesture_feedback_layer_consumes_only_top_inset() {
        val layout = source("ui/player/PlayerScreenLayout.kt")
        assertTrue(
            "手势反馈层必须仅消费 appTopSafeInsets 顶部 side",
            layout.contains("appTopSafeInsets().only(WindowInsetsSides.Top)"),
        )
        val layer = layout.substringAfter("internal fun BoxScope.PlayerGestureFeedbackLayer(")
        assertTrue("反馈层位于 PlayerGestureFeedbackLayer 内", layer.contains("PlayerGestureFeedbackStack("))
        assertTrue(
            "反馈层必须使用 .only(WindowInsetsSides.Top) 消费顶部 inset",
            layer.contains("windowInsetsPadding(appTopSafeInsets().only(WindowInsetsSides.Top))"),
        )
        assertFalse(
            "反馈层不得整窗消费水平 inset",
            layer.contains("windowInsetsPadding(appTopSafeInsets())") ||
                layer.contains("navigationBarsPadding()"),
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w800dp-h400dp-land-xhdpi")
    fun gesture_feedback_layer_stays_centered_under_asymmetric_cutout() {
        composeRule.setContent {
            OneFrameTheme(
                appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER),
                fontScale = 1f,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    PlayerGestureFeedbackLayer(
                        state = PlayerGestureFeedbackState(
                            guideVisible = false,
                            guideFirstTime = false,
                            lockInProgress = true,
                        ),
                        tvOverscanVertical = 0.dp,
                        lockRing = {
                            PlayerSpeedLockRing(visible = true, progress = 0.6f, locked = false)
                        },
                    )
                }
            }
        }
        composeRule.waitForIdle()
        assertFeedbackRingCentered("默认 inset")

        val density = composeRule.activity.resources.displayMetrics.density
        val leftCutoutPx = (40f * density).toInt()
        val cutoutInsets = android.graphics.Insets.of(leftCutoutPx, 0, 0, 0)
        val cutout = DisplayCutout.Builder()
            .setSafeInsets(cutoutInsets)
            .build()
        val platformInsets = android.view.WindowInsets.Builder()
            .setDisplayCutout(cutout)
            .setInsets(android.view.WindowInsets.Type.displayCutout(), cutoutInsets)
            .build()
        val insets = WindowInsetsCompat.toWindowInsetsCompat(platformInsets)
        composeRule.runOnUiThread {
            ViewCompat.dispatchApplyWindowInsets(composeRule.activity.window.decorView, insets)
        }
        composeRule.waitForIdle()
        assertFeedbackRingCentered("左侧 40dp 不对称 cutout")
    }

    private fun assertFeedbackRingCentered(label: String) {
        val root = composeRule.onRoot().getUnclippedBoundsInRoot()
        val rootCenterX = (root.left.value + root.right.value) / 2f
        val ringLabel = context.getString(R.string.player_speed_lock_ring_label)
        val ring = composeRule.onNodeWithContentDescription(ringLabel)
            .assertExists()
            .getUnclippedBoundsInRoot()
        val ringCenterX = (ring.left.value + ring.right.value) / 2f
        assertTrue(
            "$label 下手势反馈顶部栈槽需水平居中：rootCenterX=$rootCenterX ringCenterX=$ringCenterX",
            abs(rootCenterX - ringCenterX) <= 1f,
        )
    }

    @Test
    fun player_settings_scroll_content_reserves_top_fade_height() {
        val sheet = source("ui/player/PlayerSettingsSheet.kt")
        assertTrue(
            "播放设置滚动 Column 需在 verticalScroll 后增加顶部 12dp 让位",
            sheet.contains("verticalScroll(rememberScrollState())") &&
                sheet.contains(".padding(top = AppSize.ScrollHintTopFadeHeight)"),
        )
        composeRule.setContent {
            OneFrameTheme(
                appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER),
                fontScale = 1f,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    PlayerSettingsSheetContent(
                        state = PlayerSettingsState(
                            item = makeMediaItem(id = 7L, title = "测试视频", fileName = "测试视频.mp4", mediaType = MediaType.VIDEO),
                            isVideo = true,
                            currentSpeed = 1f,
                            brightnessValue = 0.5f,
                            resizeIndex = 0,
                            settings = AppSettings(),
                            positionMs = { 0L },
                            durationMs = { 60_000L },
                        ),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("播放速度").assertExists()
    }
}
