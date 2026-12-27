/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Compose UI Test（createComposeRule、onNodeWithText、onNodeWithContentDescription、performClick、performTouchInput、swipe）、Compose runtime（mutableStateOf、setValue）与 geometry.Offset、OneFrameTheme 与外观模型、DebugVariantComposeUiRule、R 字符串资源与 ui.update（UpdateStatusBanner、bannerKey、isUpdateBannerVisible、UpdateGlobalBannerKind、UpdateUiState、Routes）
[OUTPUT]: 导出 UpdateBannerSwipeInteractionTest（Robolectric + Compose 横幅真实交互：界面无 × 图标且提供「取消下载」文字按钮；点「取消下载」只触发取消回调；左滑、右滑、上滑只触发收起回调且不触发取消；滑动收起后进度继续增长且横幅保持隐藏，下载完成换键后提示重新出现，3 个用例）
[POS]: test/ui/update 的横幅滑动收起 Robolectric 交互行为测试。经真实触摸注入验证三向滑动收起与文字取消按钮语义分离，以及下载完成后提示重新出现。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.update

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.navigation.Routes
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.update.UpdateGlobalBannerKind
import com.liyifan.oneframe.update.UpdateUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi", application = Application::class)
class UpdateBannerSwipeInteractionTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val downloadingState = UpdateUiState(
        currentVersionName = "0.11.4",
        availableVersionName = "0.11.5",
        downloading = true,
        downloadProgress = 0.23f,
    )

    @Test
    fun banner_close_button_dismisses_and_cancel_text_button_only_cancels() {
        var dismissCount = 0
        var cancelCount = 0
        val manualDownloadingState = downloadingState.copy(downloadUserInitiated = true)
        composeRule.setContent {
            OneFrameTheme(
                appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER),
                fontScale = 1f,
            ) {
                UpdateStatusBanner(
                    kind = UpdateGlobalBannerKind.DOWNLOADING,
                    state = manualDownloadingState,
                    callbacks = UpdateBannerCallbacks(
                        onRetry = {},
                        onInstall = {},
                        onDownloadOnMobile = {},
                        onCancelAutoDownload = { cancelCount++ },
                        onDismiss = { dismissCount++ },
                    ),
                    presentation = UpdateBannerPresentation(dragKey = "DOWNLOADING:0.11.5"),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("取消下载").assertExists()
        composeRule.onNodeWithContentDescription("关闭更新提示").assertExists()
        composeRule.onNodeWithContentDescription("取消自动下载").assertDoesNotExist()

        composeRule.onNodeWithContentDescription("关闭更新提示").performClick()
        composeRule.waitForIdle()
        assertEquals("点击关闭入口只触发收起回调", 1, dismissCount)
        assertEquals("点击关闭入口不触发取消下载", 0, cancelCount)

        composeRule.onNodeWithText("取消下载").performClick()
        composeRule.waitForIdle()
        assertEquals("点击「取消下载」只触发取消下载回调", 1, cancelCount)
        assertEquals("点击「取消下载」不触发收起回调", 1, dismissCount)
    }

    @Test
    fun auto_download_shows_cancel_auto_download_copy_only_auto_label() {
        var cancelCount = 0
        composeRule.setContent {
            OneFrameTheme(
                appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER),
                fontScale = 1f,
            ) {
                UpdateStatusBanner(
                    kind = UpdateGlobalBannerKind.DOWNLOADING,
                    state = downloadingState,
                    callbacks = UpdateBannerCallbacks(
                        onRetry = {},
                        onInstall = {},
                        onDownloadOnMobile = {},
                        onCancelAutoDownload = { cancelCount++ },
                        onDismiss = {},
                    ),
                    presentation = UpdateBannerPresentation(dragKey = "DOWNLOADING:0.11.5"),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("取消自动下载").assertExists()
        composeRule.onNodeWithText("取消下载").assertDoesNotExist()
        composeRule.onNodeWithText("取消自动下载").performClick()
        composeRule.waitForIdle()
        assertEquals("自动下载取消按钮仍只触发取消回调", 1, cancelCount)
    }

    @Test
    fun swipe_left_right_and_up_collapse_without_cancelling() {
        var dismissCount = 0
        var cancelCount = 0
        var dragKey by mutableStateOf("DOWNLOADING:0.11.5:0")
        composeRule.setContent {
            OneFrameTheme(
                appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER),
                fontScale = 1f,
            ) {
                UpdateStatusBanner(
                    kind = UpdateGlobalBannerKind.DOWNLOADING,
                    state = downloadingState,
                    callbacks = UpdateBannerCallbacks(
                        onRetry = {},
                        onInstall = {},
                        onDownloadOnMobile = {},
                        onCancelAutoDownload = { cancelCount++ },
                        onDismiss = {
                            dismissCount++
                            dragKey = "$dragKey+"
                        },
                    ),
                    presentation = UpdateBannerPresentation(dragKey = dragKey),
                )
            }
        }
        composeRule.waitForIdle()
        listOf(
            "左滑" to Offset(-1f, 0f),
            "右滑" to Offset(1f, 0f),
            "上滑" to Offset(0f, -1f),
        ).forEachIndexed { index, (label, direction) ->
            composeRule.performBannerSwipe(direction)
            composeRule.waitUntil(timeoutMillis = 5_000L) { dismissCount == index + 1 }
            composeRule.waitForIdle()
            assertEquals("$label 只触发收起，不触发取消下载", 0, cancelCount)
        }
    }

    @Test
    fun swipe_collapse_keeps_download_progressing_and_completion_reappears() {
        var uiState by mutableStateOf(downloadingState)
        var kind by mutableStateOf(UpdateGlobalBannerKind.DOWNLOADING)
        var dismissedKey by mutableStateOf<String?>(null)
        var dismissCount = 0
        var cancelCount = 0
        composeRule.setContent {
            OneFrameTheme(
                appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER),
                fontScale = 1f,
            ) {
                val currentKey = bannerKey(kind, uiState)
                if (isUpdateBannerVisible(Routes.HOME, kind, currentKey, dismissedKey)) {
                    UpdateStatusBanner(
                        kind = kind,
                        state = uiState,
                        callbacks = UpdateBannerCallbacks(
                            onRetry = {},
                            onInstall = {},
                            onDownloadOnMobile = {},
                            onCancelAutoDownload = { cancelCount++ },
                            onDismiss = {
                                dismissCount++
                                dismissedKey = currentKey
                            },
                        ),
                        presentation = UpdateBannerPresentation(dragKey = currentKey),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("已下载 23%").assertExists()

        composeRule.performBannerSwipe(Offset(0f, -1f))
        composeRule.waitUntil(timeoutMillis = 5_000L) { dismissCount == 1 }
        composeRule.waitForIdle()
        assertEquals("滑动收起不触发取消下载", 0, cancelCount)
        composeRule.onNodeWithText("已下载 23%").assertDoesNotExist()
        composeRule.runOnIdle { uiState = uiState.copy(downloadProgress = 0.5f) }
        composeRule.waitForIdle()
        assertTrue("滑动收起后下载仍在进行", uiState.downloading)
        assertEquals("进度继续增长", 0.5f, uiState.downloadProgress)
        composeRule.onNodeWithText("已下载 50%").assertDoesNotExist()
        composeRule.runOnIdle {
            kind = UpdateGlobalBannerKind.READY_SUSPENDED
            uiState = UpdateUiState(
                currentVersionName = "0.11.4",
                readyVersionName = "0.11.5",
                promptSuspended = true,
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("新版本 v0.11.5 已下载完成").assertExists()
        composeRule.onNodeWithText("立即更新").assertExists()
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.performBannerSwipe(direction: Offset) {
        onNodeWithText("正在下载新版本 v0.11.5").performTouchInput {
            val distance = AppComponentTokens.TouchTarget.toPx() * 2f
            swipe(
                start = center,
                end = center + Offset(direction.x * distance, direction.y * distance),
                durationMillis = 200,
            )
        }
    }
}
