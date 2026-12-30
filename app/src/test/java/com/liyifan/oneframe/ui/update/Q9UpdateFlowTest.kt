/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application/Context/SharedPreferences、Compose UI Test（createComposeRule、onNodeWithTag、onNodeWithText、onNodeWithContentDescription、performClick、performSemanticsAction、performTouchInput、assertExists/assertDoesNotExist/assertIsFocused/assertIsNotFocused/getUnclippedBoundsInRoot）、Compose runtime（CompositionLocalProvider、mutableStateOf、remember、getValue/setValue）、Compose layout（Box、Column、fillMaxSize、fillMaxWidth、height）、ui.unit.dp、InputMode/InputModeManager、OneFrameTheme、DebugVariantComposeUiRule、KotlinSourceScanner、ui.components（AppTopBar、AppButton、AppConfirmSheet、AppConfirmSheetTexts、initialFocusGroup、rememberFocusReturnOnDismiss）、ui.navigation（CurrentAppRoute、Routes）、ui.settings（CurrentSettingsPage、LocalAppSettingsRepository、SettingsPage、SettingsPageRequest）、ui.update（UpdateStatusBanner、UpdateStatusBannerHost、UpdateSettingsCard、UpdatePromptHost、UpdateBannerDismissState、UPDATE_BANNER_CARD_TAG、LocalUpdateManager、bannerKey）、update（UpdateManager、UpdateUiState、UpdateGlobalBannerKind、UpdateDownloadSessionStore、UpdateDownloadSession、UpdateDownloadSessionState、UpdateDownloadFiles、UpdateDownloader）与 UpdateTestFakes；读取 ui/update/UpdatePrompt.kt、ui/components/AppAlertDialog.kt、ui/components/InputDeviceFocus.kt、ui/settings/SettingsScreen.kt 与 ui/components/AppTopBarBannerReservation.kt 源码
[OUTPUT]: 导出 Q9UpdateFlowTest（G-23 横幅独立卡片同边距 16dp 圆角/按钮左右缘对齐内容盒 ±1dp/不压下方卡片/滑动位移携带边框、G-24 焦点归还失败不清向页面首按钮与键盘焦点回到后备操作、G-25 设置卡等待 Wi-Fi 与离线按钮不压文字、G-26 软件更新页抑制横幅且离页恢复、G-27 拖动时整卡含边框同步位移、G-28 失败态显示无法检查更新与重试且不显示已是最新版本，源码门禁与 Robolectric + Compose 行为测试）
[POS]: test/ui/update 的 Q9 更新流程批次（G-23–G-28）反馈回归测试。锁定更新横幅、设置卡、焦点归还与检查失败的当前契约。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.update

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppConfirmSheet
import com.liyifan.oneframe.ui.components.AppConfirmSheetTexts
import com.liyifan.oneframe.ui.components.AppTopBar
import com.liyifan.oneframe.ui.components.AppTopBarBannerReservation
import com.liyifan.oneframe.ui.components.initialFocusGroup
import com.liyifan.oneframe.ui.components.rememberFocusReturnOnDismiss
import com.liyifan.oneframe.ui.navigation.CurrentAppRoute
import com.liyifan.oneframe.ui.navigation.Routes
import com.liyifan.oneframe.ui.settings.CurrentSettingsPage
import com.liyifan.oneframe.ui.settings.LocalAppSettingsRepository
import com.liyifan.oneframe.ui.settings.SettingsPage
import com.liyifan.oneframe.ui.settings.SettingsPageRequest
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.update.CountingReleaseSource
import com.liyifan.oneframe.update.FakeHttpTransport
import com.liyifan.oneframe.update.UpdateDownloadFiles
import com.liyifan.oneframe.update.UpdateDownloadSession
import com.liyifan.oneframe.update.UpdateDownloadSessionKeys
import com.liyifan.oneframe.update.UpdateDownloadSessionState
import com.liyifan.oneframe.update.UpdateDownloadSessionStore
import com.liyifan.oneframe.update.UpdateDownloader
import com.liyifan.oneframe.update.UpdateErrorKind
import com.liyifan.oneframe.update.UpdateGlobalBannerKind
import com.liyifan.oneframe.update.UpdateManager
import com.liyifan.oneframe.update.UpdateUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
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
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi", application = Application::class)
class Q9UpdateFlowTest {
    private val composeRule = createComposeRule()
    private lateinit var context: Context
    private lateinit var preferences: SharedPreferences
    private lateinit var updatesDirectory: File
    private var manager: UpdateManager? = null

    private val lightAppearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        preferences = context.getSharedPreferences(UpdateDownloadSessionKeys.PREFERENCES_NAME, Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        updatesDirectory = File(context.filesDir, UpdateDownloader.UPDATES_DIRECTORY)
        updatesDirectory.deleteRecursively()
        updatesDirectory.mkdirs()
        CurrentAppRoute.route = null
        CurrentSettingsPage.page = null
        SettingsPageRequest.consume()
        UpdateBannerDismissState.dismissedKey = null
        AppTopBarBannerReservation.clear()
    }

    @After
    fun tearDown() {
        manager?.release()
        manager = null
        preferences.edit().clear().commit()
        updatesDirectory.deleteRecursively()
        CurrentAppRoute.route = null
        CurrentSettingsPage.page = null
        SettingsPageRequest.consume()
        UpdateBannerDismissState.dismissedKey = null
        AppTopBarBannerReservation.clear()
    }

    private fun source(relativePath: String): String {
        val file = File(mainJavaDir, "com/liyifan/oneframe/$relativePath")
        assertTrue("找不到源码：$relativePath", file.isFile)
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    @Suppress("UNCHECKED_CAST")
    private fun overrideManagerState(manager: UpdateManager, transform: (UpdateUiState) -> UpdateUiState) {
        val stateField = UpdateManager::class.java.getDeclaredField("_state")
        stateField.isAccessible = true
        val stateFlow = stateField.get(manager) as MutableStateFlow<UpdateUiState>
        stateFlow.value = transform(stateFlow.value)
    }

    private fun createInitializedManager(): UpdateManager {
        val created = UpdateManager(
            context = context,
            releaseSource = CountingReleaseSource(),
            downloader = UpdateDownloader(context, FakeHttpTransport(emptyList())),
        )
        manager = created
        runBlocking { created.downloadForegroundSpec() }
        return created
    }

    private fun createDownloadingManager(): UpdateManager {
        val tempFile = UpdateDownloadFiles.tempFile(updatesDirectory, "99.0.0")
        tempFile.writeBytes(ByteArray(42) { 1 })
        UpdateDownloadSessionStore(preferences).save(
            UpdateDownloadSession(
                versionName = "99.0.0",
                apkUrl = "https://github.com/liyifan2004/oneframe-player/releases/download/v99.0.0/app-release.apk",
                expectedTotalBytes = 100L,
                resumeValidator = "\"etag-1\"",
                requireUnmetered = true,
                state = UpdateDownloadSessionState.IN_PROGRESS,
            ),
        )
        val created = UpdateManager(
            context = context,
            releaseSource = CountingReleaseSource(),
            downloader = UpdateDownloader(context, FakeHttpTransport(emptyList())),
        )
        manager = created
        runBlocking { created.downloadForegroundSpec() }
        overrideManagerState(created) {
            it.copy(
                availableVersionName = "99.0.0",
                downloading = true,
                downloadProgress = 0.42f,
                waitingForWifi = false,
                needsInstallPermission = false,
            )
        }
        return created
    }

    @Test
    fun g23_banner_card_uses_page_margins_card_radius_and_aligned_full_width_buttons() {
        val code = source("ui/update/UpdatePrompt.kt")
        val card = code.substringAfter("private fun UpdateBannerCard(")
            .substringBefore("/** 非快照可变持有器")
        assertTrue(
            "弹窗卡片必须使用 AppRadii.card 16dp 圆角与页面同一水平边距",
            card.contains("RoundedCornerShape(AppRadii.card)") &&
                card.contains("start = AppLayout.screenHorizontal") &&
                card.contains("end = AppLayout.screenHorizontal") &&
                card.contains("UPDATE_BANNER_CARD_TAG"),
        )
        val actions = code.substringAfter("private fun UpdateBannerActions(")
            .substringBefore("private data class UpdateBannerViewState(")
        assertTrue(
            "主操作实底全宽、次操作描边全宽，按钮左右缘与卡片内容盒对齐",
            actions.contains("variant = AppButtonVariant.Primary") &&
                actions.contains("variant = AppButtonVariant.Secondary") &&
                Regex("""Modifier\s*\.fillMaxWidth\(\)""").findAll(actions).count() >= 2 &&
                code.contains("AppRadii.card"),
        )
        assertTrue("页面卡片圆角与弹窗共享 16dp token", com.liyifan.oneframe.ui.theme.AppRadii.card == 16.dp)
        val topBarReservation = source("ui/components/AppTopBar.kt")
        assertTrue(
            "顶栏必须挂载横幅占位以推下页面内容避免压住下方卡片",
            topBarReservation.contains("AppTopBarBannerReservationSpacer(") &&
                topBarReservation.contains("reserveBannerSpace: Boolean = true"),
        )
        val search = source("ui/search/SearchScreen.kt")
        val folder = source("ui/folder/FolderScreenTopBar.kt")
        assertTrue(
            "搜索页与目录页顶栏在全部顶栏内容之后保留横幅占位",
            search.contains("reserveBannerSpace = false") &&
                search.contains("AppTopBarBannerReservationSpacer()") &&
                folder.contains("reserveBannerSpace = false") &&
                folder.contains("AppTopBarBannerReservationSpacer()"),
        )
        assertTrue(
            "横幅宿主必须发布卡片布局底边供顶栏计算占位",
            code.contains("AppTopBarBannerReservation.publishBottom(measuredContentTopPx + measuredCardHeightPx)") &&
                code.contains("onGloballyPositioned { coordinates ->") &&
                code.contains("bannerCardHeightPx = it.height"),
        )
    }

    private fun assertButtonAlignedToContentBox(
        buttonText: String,
        contentLeft: Float,
        contentRight: Float,
    ) {
        val bounds = composeRule.onNodeWithText(buttonText).getUnclippedBoundsInRoot()
        assertTrue(
            "$buttonText 左缘对齐卡片内容盒 ±1dp：button=$bounds contentLeft=$contentLeft",
            abs(bounds.left.value - contentLeft) <= 1f,
        )
        assertTrue(
            "$buttonText 右缘对齐卡片内容盒 ±1dp：button=$bounds contentRight=$contentRight",
            abs(bounds.right.value - contentRight) <= 1f,
        )
    }

    private fun mountBannerAlignmentPage(created: UpdateManager) {
        CurrentAppRoute.route = Routes.HOME
        composeRule.setContent {
            OneFrameTheme(appearance = lightAppearance, fontScale = 1f) {
                CompositionLocalProvider(LocalUpdateManager provides created) {
                    Box(Modifier.fillMaxSize()) {
                        Column(Modifier.fillMaxSize()) {
                            AppTopBar(title = "媒体库", onBack = {})
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("q9_page_card"),
                            ) {
                                AppButton(
                                    text = "继续播放",
                                    onClick = {},
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(120.dp),
                                )
                            }
                        }
                        UpdateStatusBannerHost(created)
                    }
                }
            }
        }
    }

    @Test
    fun g23_banner_does_not_overlap_page_cards_and_buttons_align_to_content_box() {
        val created = createDownloadingManager()
        overrideManagerState(created) {
            it.copy(
                availableVersionName = "99.0.0",
                downloading = false,
                waitingForWifi = true,
                downloadProgress = null,
                needsInstallPermission = false,
            )
        }
        mountBannerAlignmentPage(created)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("发现新版本 v99.0.0").assertExists()
        val cardBounds = composeRule.onNodeWithTag(UPDATE_BANNER_CARD_TAG).getUnclippedBoundsInRoot()
        val pageCardBounds = composeRule.onNodeWithTag("q9_page_card").getUnclippedBoundsInRoot()
        assertTrue(
            "弹窗不得压在下方的继续播放卡片上：banner=$cardBounds page=$pageCardBounds",
            cardBounds.bottom.value <= pageCardBounds.top.value + 0.5f,
        )
        assertEquals("弹窗水平边距与页面内容一致（左侧 16dp）", 16f, cardBounds.left.value, 1f)
        assertEquals("弹窗水平边距与页面内容一致（右侧 16dp）", 384f, cardBounds.right.value, 1f)
        val contentLeft = cardBounds.left.value + 16f
        val contentRight = cardBounds.right.value - 16f
        assertButtonAlignedToContentBox("使用移动网络下载", contentLeft, contentRight)
        assertButtonAlignedToContentBox("取消自动下载", contentLeft, contentRight)
    }

    @Test
    fun g25_settings_card_action_section_is_vertical_and_buttons_never_overlap_text() {
        val code = source("ui/update/UpdatePrompt.kt")
        val actionSection = code.substringAfter("private fun UpdateSettingsActionSection(")
            .substringBefore("private fun UpdateSettingsSecondaryAction(")
        assertTrue(
            "设置卡操作区必须为 Column 纵向排布且保留 initialFocusGroup，不得用 Box 叠放文字与按钮",
            actionSection.contains("Column(") &&
                actionSection.contains("initialFocusGroup(actionFocusRequester)") &&
                !Regex("""\bBox\(""").containsMatchIn(actionSection),
        )
        val created = createInitializedManager()
        val settingsRepository = AppSettingsRepository(context.applicationContext)
        overrideManagerState(created) {
            it.copy(
                availableVersionName = "99.0.0",
                waitingForWifi = true,
                needsInstallPermission = false,
            )
        }
        composeRule.setContent {
            OneFrameTheme(appearance = lightAppearance, fontScale = 1f) {
                CompositionLocalProvider(
                    LocalUpdateManager provides created,
                    LocalAppSettingsRepository provides settingsRepository,
                ) {
                    UpdateSettingsCard(created)
                }
            }
        }
        composeRule.waitForIdle()
        val statusBounds = composeRule.onNodeWithText("连接 Wi-Fi 后自动下载新版本").getUnclippedBoundsInRoot()
        val primaryBounds = composeRule.onNodeWithText("使用移动网络下载").getUnclippedBoundsInRoot()
        val secondaryBounds = composeRule.onNodeWithText("取消自动下载").getUnclippedBoundsInRoot()
        assertTrue(
            "等待 Wi-Fi 状态文案不得被按钮覆盖：text=$statusBounds primary=$primaryBounds",
            statusBounds.bottom.value <= primaryBounds.top.value + 0.5f,
        )
        assertTrue(
            "等待 Wi-Fi 两个按钮并排等宽且互不重叠：primary=$primaryBounds secondary=$secondaryBounds",
            primaryBounds.right.value <= secondaryBounds.left.value + 0.5f &&
                abs(primaryBounds.top.value - secondaryBounds.top.value) <= 0.5f,
        )
    }

    @Test
    fun g26_updates_page_suppresses_global_banner_and_restores_after_leaving() {
        val downloading = UpdateUiState(
            currentVersionName = "0.11.46",
            availableVersionName = "99.0.0",
            downloading = true,
            downloadProgress = 0.42f,
        )
        val key = bannerKey(UpdateGlobalBannerKind.DOWNLOADING, downloading)
        assertFalse(
            "设置软件更新页内抑制全局更新横幅",
            isUpdateBannerVisible(
                route = Routes.SETTINGS,
                kind = UpdateGlobalBannerKind.DOWNLOADING,
                currentKey = key,
                dismissedKey = null,
                suppressOnUpdatesPage = true,
            ),
        )
        assertTrue(
            "非软件更新页照常显示横幅",
            isUpdateBannerVisible(
                route = Routes.SETTINGS,
                kind = UpdateGlobalBannerKind.DOWNLOADING,
                currentKey = key,
                dismissedKey = null,
                suppressOnUpdatesPage = false,
            ),
        )
        val created = createDownloadingManager()
        CurrentAppRoute.route = Routes.SETTINGS
        CurrentSettingsPage.page = SettingsPage.UPDATES
        composeRule.setContent {
            OneFrameTheme(appearance = lightAppearance, fontScale = 1f) {
                CompositionLocalProvider(LocalUpdateManager provides created) {
                    Box(Modifier.fillMaxSize().testTag("q9_root")) {
                        UpdateStatusBannerHost(created)
                        UpdatePromptHost(created)
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("正在下载新版本 v99.0.0").assertDoesNotExist()
        composeRule.runOnIdle { CurrentSettingsPage.page = null }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("正在下载新版本 v99.0.0").assertExists()
    }

    @Test
    fun g27_banner_swipe_moves_border_with_card_and_returns_when_below_threshold() {
        val code = source("ui/update/UpdatePrompt.kt")
        val card = code.substringAfter("private fun UpdateBannerCard(")
            .substringBefore("/** 非快照可变持有器")
        val swipeIndex = card.indexOf(".then(swipeModifier)")
        val borderIndex = card.indexOf(".border(")
        assertTrue(
            "滑动位移修饰符必须先于 border，使拖动与退出时边框与内容同步位移并淡出",
            swipeIndex >= 0 && borderIndex > swipeIndex,
        )
        val state = UpdateUiState(
            currentVersionName = "0.11.46",
            availableVersionName = "99.0.0",
            downloading = false,
            waitingForWifi = true,
            needsInstallPermission = false,
        )
        composeRule.setContent {
            OneFrameTheme(appearance = lightAppearance, fontScale = 1f) {
                UpdateStatusBanner(
                    kind = UpdateGlobalBannerKind.WAITING_WIFI,
                    state = state,
                    callbacks = UpdateBannerCallbacks(
                        onRetry = {},
                        onInstall = {},
                        onDownloadOnMobile = {},
                        onCancelAutoDownload = {},
                        onDismiss = {},
                    ),
                    presentation = UpdateBannerPresentation(dragKey = "WAITING_WIFI:99.0.0"),
                )
            }
        }
        composeRule.waitForIdle()
        val before = composeRule.onNodeWithTag(UPDATE_BANNER_CARD_TAG).getUnclippedBoundsInRoot()
        composeRule.onNodeWithTag(UPDATE_BANNER_CARD_TAG).performTouchInput {
            down(center)
            moveBy(Offset(-60f, 0f))
        }
        composeRule.waitForIdle()
        val dragged = composeRule.onNodeWithTag(UPDATE_BANNER_CARD_TAG).getUnclippedBoundsInRoot()
        assertTrue(
            "拖动时整卡（含边框）随手指左移：before=$before dragged=$dragged",
            dragged.left.value < before.left.value - 10f &&
                abs(dragged.right.value - dragged.left.value - (before.right.value - before.left.value)) <= 0.5f,
        )
        composeRule.onNodeWithTag(UPDATE_BANNER_CARD_TAG).performTouchInput { up() }
        composeRule.waitForIdle()
        val released = composeRule.onNodeWithTag(UPDATE_BANNER_CARD_TAG).getUnclippedBoundsInRoot()
        assertTrue(
            "未过阈值松手后归位：released=$released before=$before",
            abs(released.left.value - before.left.value) <= 1f,
        )
    }

    @Test
    fun g28_check_failure_shows_unable_to_check_and_retry_instead_of_up_to_date() {
        val created = createInitializedManager()
        val settingsRepository = AppSettingsRepository(context.applicationContext)
        overrideManagerState(created) {
            it.copy(
                checking = false,
                lastCheckedAtMs = 1_700_000_000_000L,
                errorKind = UpdateErrorKind.CHECK_FAILED,
                errorMessage = "检查更新失败，请稍后重试",
                errorDetail = null,
                errorDetailKind = UpdateErrorKind.RETRY_LATER,
            )
        }
        composeRule.setContent {
            OneFrameTheme(appearance = lightAppearance, fontScale = 1f) {
                CompositionLocalProvider(
                    LocalUpdateManager provides created,
                    LocalAppSettingsRepository provides settingsRepository,
                ) {
                    UpdateSettingsCard(created)
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("无法检查更新", substring = true).assertExists()
        composeRule.onNodeWithText("已是最新版本").assertDoesNotExist()
        composeRule.onNodeWithText("重试").assertExists()
        val code = source("ui/update/UpdatePrompt.kt")
        assertTrue(
            "设置卡失败态提供重试入口且保留错误文案",
            code.contains("R.string.update_retry_check") &&
                code.contains("if (state.hasError) R.string.update_retry_check else R.string.update_check_for_updates"),
        )
        val stringsZh = File(workingDir, "app/src/main/res/values/strings_update.xml")
            .takeIf { it.isFile }
            ?: File(workingDir, "src/main/res/values/strings_update.xml")
        val stringsEn = File(workingDir, "app/src/main/res/values-en/strings_update.xml")
            .takeIf { it.isFile }
            ?: File(workingDir, "src/main/res/values-en/strings_update.xml")
        listOf(stringsZh, stringsEn).forEach { file ->
            val xml = file.readText(Charsets.UTF_8)
            assertTrue("${file.name} 缺少无法检查更新失败文案", xml.contains("Unable to check for updates") || xml.contains("无法检查更新"))
            assertTrue("${file.name} 缺少重试入口文案", xml.contains("update_retry_check"))
        }
    }

    @Test
    fun g24_focus_return_source_gates_disable_move_focus_fallback() {
        val code = source("ui/update/UpdatePrompt.kt")
        val focusReturnCalls = Regex("""rememberFocusReturnOnDismiss\(""").findAll(code).count()
        assertTrue("UpdatePrompt 的焦点归还调用必须全部禁止跳回页面首个按钮", focusReturnCalls >= 5)
        assertTrue(
            "更新相关焦点归还必须显式关闭 moveFocus 兜底并优先回到更新卡或横幅操作",
            Regex("""allowMoveFocusFallback = false""").findAll(code).count() >= 5 &&
                code.contains("fallbackRequester = focus.actionFocusRequester") &&
                code.contains("fallbackRequester = bannerActionsFocusRequester"),
        )
        val settings = source("ui/settings/SettingsScreen.kt")
        assertTrue(
            "设置软件更新页二级页恢复焦点失败时不得 moveFocus 到页面首个按钮",
            settings.contains("moveFocusOnFailure = page != SettingsPage.UPDATES"),
        )
        val focusHelper = source("ui/components/InputDeviceFocus.kt")
        assertTrue(
            "requestFocusVerified 支持失败时不跳转页面首个按钮，并保留既有兜底分支",
            focusHelper.contains("moveFocusOnFailure: Boolean = true") &&
                focusHelper.contains("fallbackToFocusReturnSink") &&
                focusHelper.contains("focusManager.moveFocusOrClear(FocusDirection.Next)"),
        )
        val dialog = source("ui/components/AppAlertDialog.kt")
        assertTrue(
            "rememberFocusReturnOnDismiss 支持后备焦点目标与关闭 moveFocus 兜底",
            dialog.contains("fallbackRequester: FocusRequester? = null") &&
                dialog.contains("allowMoveFocusFallback: Boolean = true") &&
                dialog.contains("restoreFocusToRequester") &&
                dialog.contains("focusManager.moveFocusOrClear()"),
        )
    }

    @Test
    fun g24_focus_return_moves_focus_to_fallback_not_page_first_button() {
        val keyboardInputMode = object : InputModeManager {
            override val inputMode: InputMode = InputMode.Keyboard
            override fun requestInputMode(inputMode: InputMode): Boolean = true
        }
        var sheetVisible by mutableStateOf(false)
        var triggerVisible by mutableStateOf(true)
        var replacementVisible by mutableStateOf(false)
        composeRule.setContent {
            CompositionLocalProvider(LocalInputModeManager provides keyboardInputMode) {
                OneFrameTheme(appearance = lightAppearance, fontScale = 1f) {
                    val triggerRequester = remember { FocusRequester() }
                    val actionsRequester = remember { FocusRequester() }
                    rememberFocusReturnOnDismiss(
                        visible = sheetVisible,
                        restoreRequester = triggerRequester,
                        fallbackRequester = actionsRequester,
                        allowMoveFocusFallback = false,
                    )
                    Column(Modifier.fillMaxSize()) {
                        AppTopBar(title = "软件更新", onBack = {})
                        if (triggerVisible) {
                            AppButton(
                                text = "使用移动网络下载",
                                onClick = { sheetVisible = true },
                                modifier = Modifier.focusRequester(triggerRequester),
                            )
                        }
                        if (replacementVisible) {
                            Box(modifier = Modifier.initialFocusGroup(actionsRequester)) {
                                AppButton(text = "取消下载", onClick = {})
                            }
                        }
                    }
                    if (sheetVisible) {
                        AppConfirmSheet(
                            texts = AppConfirmSheetTexts("使用移动网络下载更新？", "将使用移动数据下载。", "确定", "取消"),
                            onConfirm = {
                                sheetVisible = false
                                triggerVisible = false
                                replacementVisible = true
                            },
                            onDismiss = { sheetVisible = false },
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("使用移动网络下载").performSemanticsAction(SemanticsActions.RequestFocus)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("使用移动网络下载").assertIsFocused()
        composeRule.onNodeWithText("使用移动网络下载").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("取消").assertIsFocused()
        composeRule.onNodeWithText("确定").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("返回").assertIsNotFocused()
        composeRule.onNodeWithText("取消下载").assertExists()
    }
}
