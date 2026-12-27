/*
[INPUT]: 依赖 Compose Material3（Scaffold、Icon、HorizontalDivider）、foundation（Canvas、background、Canvas 几何、布局、FlowRow、heightIn）、ui.components（AppCardContainer、AppTopBar、AppBottomSheet、AppButton、AppButtonVariant、AppClickableSurface、AppPrimaryButton、AppSecondaryButton、SectionHeader、initialFocusGroup、rememberFocusReturnOnDismiss、rememberTelevisionOrKeyboardInput）、selection、ui.geometry（CornerRadius/Offset/Size）、ui.graphics（Path、drawscope.Stroke）、ui.text（SelectionContainer/AnnotatedString）、LocalContext、LocalClipboardManager、UriHandler、LocalLayoutDirection 与 LayoutDirection、ui.draw.scale、ui.semantics（heading、paneTitle、semantics）、FocusDirection、FocusManager、FocusRequester/focusRequester、LocalFocusManager、onFocusChanged、rememberUpdatedState、withFrameNanos 与 lifecycle-runtime-compose（LifecycleResumeEffect）、android.content.Intent/ACTION_VIEW；依赖 RawRes/StringRes、R.raw 的 license_apache_2_0.txt 与 license_lucide_isc.txt 许可证全文、ui.res.stringResource 与 R.string 字符串资源；依赖 ui.components（AppTopBar、AppBottomSheet、AppButton、AppButtonVariant、AppClickableSurface、AppPrimaryButton、AppSecondaryButton、SectionHeader、initialFocusGroup、rememberFocusReturnOnDismiss、rememberTelevisionOrKeyboardInput）、ui.notice（AppNotice、AppNoticeAction、AppNoticeTone、LocalAppNoticeController）、ui.theme（AppIcons、AppComponentTokens、AppIconSize、AppSpacing、AppTextStyles、Spacing、AppTransparent、appColors、appDesignPalette）、ui.player（markAppInitiatedExternalIntent、launchAppInitiatedExternalActivity）、ui.update（LocalUpdateManager、UpdateNotificationPermissionCard、UpdateSettingsCard）、util.AppLog 与 java.util.concurrent.atomic.AtomicLong
[OUTPUT]: 导出 AboutRoute 可组合函数；页面主体 AboutScreen 与 AboutScreenContent 为该文件私有实现（无容器品牌区与 Canvas 几何品牌标记、AppCardContainer 卡片内以卡内标题「隐私说明」承载「本机数据/网络与追踪」两组隐私说明、与 build.gradle.kts 依赖一致的十项开源组件完整清单（每项经 AppClickableSurface 可聚焦打开许可证全文 AppBottomSheet，弹层根按组件名声明 paneTitle、标题 AppTextStyles.heading + heading 语义、正文保留 SelectionContainer 可选中复制且不自带滚动限高（内容区自带 verticalScroll 与最大高 90%）、关闭按钮为 AppButton Secondary、全文读取 res/raw 读取失败记录 AppLog 并显示中性提示、关闭后经 rememberFocusReturnOnDismiss 归还行焦点，行尾 ChevronRight 按 RTL 镜像）、可选中复制的 GitHub 仓库 URL 与 FlowRow 内等宽排列的强调主操作 AppPrimaryButton 打开仓库 / 中性次操作 AppSecondaryButton 复制地址（打开浏览器经 markAppInitiatedExternalIntent 与 launchAppInitiatedExternalActivity(suppressPause = false) 守卫，仅抑制自动画中画而不抑制后台播放暂停）；打开失败与复制地址结果经组合内 LocalAppNoticeController 投递 AppNotice（失败为 DANGER 语气并附 AppNoticeAction 一键复制仓库地址，动作写剪贴板后再投递已复制提示，提示 id 带递增序号），页面不自建 Snackbar 宿主；更新卡保持可聚焦状态行并携带版本信息，首屏初始焦点与页面无焦点补焦目标恒为更新卡）
[POS]: ui/about 的唯一页面。由 AppNavHost 的 about 路由挂载，设置页「关于与数据」入口进入；不读取版本号、全部文案取自字符串资源（values 默认中文、values-en 英文），不发起任何网络请求。品牌标记以 Compose Canvas 在 accent 圆角方形底上绘制 onAccent 圆角描边框与播放三角，黑白 Zinc 单色协调；隐私说明收入 AppCardContainer 卡片，页标题「隐私说明」作卡内 heading 标题，卡内按本机数据与网络追踪两组分小标题层级（PrivacyGroup 标题带 heading 语义），涵盖本地存储、系统云备份关闭、主动导出、媒体库备份仅含 URI/进度/收藏、无统计上报与网络用途；开源许可列表覆盖 Kotlin/Coroutines、Jetpack Compose/Material3、AndroidX Core/Splashscreen、Lifecycle/Activity Compose、Navigation Compose、Media3 ExoPlayer（含 HLS/DASH/UI/Session）、Room、WorkManager、ProfileInstaller 与 Lucide 图标，点击各行经 AppClickableSurface 焦点环与 Role.Button/onClickLabel 语义打开许可证全文底部弹层（AppBottomSheet，内容区自带滚动，保留 SelectionContainer，全文取自 res/raw/license_apache_2_0.txt 与 license_lucide_isc.txt，读取失败记录 AppLog 并显示中性提示，关闭经 rememberFocusReturnOnDismiss 归还行焦点），行尾 ChevronRight 读取 LocalLayoutDirection 在 RTL 时 scaleX = -1f 镜像；仓库区保留可选中复制的 URL 文本，打开浏览器为 AppPrimaryButton 主操作、复制地址为中性 AppSecondaryButton 次操作，两按钮在 FlowRow 中以 weight(1f) 等宽排列并保持 48dp 最小高度，浏览器 Intent 经 markAppInitiatedExternalIntent 叠加 FLAG_ACTIVITY_NO_USER_ACTION 并经 launchAppInitiatedExternalActivity(suppressPause = false) 标记应用内主动启动（从播放器进入设置再打开 GitHub 时允许后台播放暂停），打开失败与复制地址经 LocalAppNoticeController 投递 AppNotice 全局提示（失败 DANGER 语气附「复制仓库地址」AppNoticeAction，动作写剪贴板并投递已复制提示），不自建 Snackbar 宿主；隐私条目使用 typographic bullet 文本而非装饰圆点；Scaffold 设置页面 paneTitle、onFocusChanged 记录页面实际焦点状态，品牌区为居中留白排版，隐私说明为 surface 卡片容器，开源许可直接铺陈在页面背景上，区块之间以 AppSpacing.blockGap 留白、SectionHeader 标题与 borderSubtle 发丝分隔线分层，内容以 widthIn(max = 840dp) 居中替代 BoxWithConstraints，Scaffold 内边距保留顶部与横向、底部经 LazyColumn contentPadding 叠加使列表可滚到系统栏后，LazyColumn 每项声明稳定 contentType 并挂 focusRestorer。首屏更新区拆为版本更新卡（UpdateSettingsCard，statusFocusableWhenDisabled = true、showNotificationPermissionGuide = false、紧凑内边距）与独立的通知权限卡（UpdateNotificationPermissionCard，一行提示 + 文字按钮），两卡以 12dp 间距同处 update-card 项内；TV/键盘输入下首屏初始焦点与回退目标恒为更新卡（挂 initialFocusGroup），以 onFocusChanged 实际焦点状态判定成功并失败 moveFocus(Next) 兜底；LifecycleResume 页面无焦点时补焦更新卡；触屏手机不主动请求。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.about

import android.content.Intent
import android.net.Uri
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.ScreenLayoutPolicy
import com.liyifan.oneframe.ui.components.AppBottomSheet
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.components.AppCardContainer
import com.liyifan.oneframe.ui.components.AppClickableSurface
import com.liyifan.oneframe.ui.components.AppPrimaryButton
import com.liyifan.oneframe.ui.components.AppSecondaryButton
import com.liyifan.oneframe.ui.components.AppTopBar
import com.liyifan.oneframe.ui.components.SectionHeader
import com.liyifan.oneframe.ui.components.initialFocusGroup
import com.liyifan.oneframe.ui.components.rememberFocusReturnOnDismiss
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.notice.AppNotice
import com.liyifan.oneframe.ui.notice.AppNoticeAction
import com.liyifan.oneframe.ui.notice.AppNoticeTone
import com.liyifan.oneframe.ui.notice.LocalAppNoticeController
import com.liyifan.oneframe.ui.player.launchAppInitiatedExternalActivity
import com.liyifan.oneframe.ui.player.markAppInitiatedExternalIntent
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.AppTransparent
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.update.LocalUpdateManager
import com.liyifan.oneframe.ui.update.UpdateNotificationPermissionCard
import com.liyifan.oneframe.ui.update.UpdateSettingsCard
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

private const val REPOSITORY_URL = "https://github.com/liyifan2004/oneframe-player"

private val aboutNoticeCounter = AtomicLong()

/** 关于页提示 id：稳定前缀加进程内递增序号，避免重复触发被队列同 id 去重吞掉。 */
private val nextAboutNoticeId: (String) -> String = { prefix ->
    "$prefix-${aboutNoticeCounter.incrementAndGet()}"
}

private val privacyDeviceResources = listOf(
    R.string.about_privacy_local_database,
    R.string.about_privacy_local_preferences,
    R.string.about_privacy_cloud_backup_disabled,
    R.string.about_privacy_settings_export,
    R.string.about_privacy_library_backup,
)

private val privacyNetworkResources = listOf(
    R.string.about_privacy_no_account_or_tracking,
    R.string.about_privacy_network_usage,
)

/** 随应用打包的第三方许可证全文资源。 */
private enum class AboutLicenseDocument(@RawRes val rawResourceId: Int) {
    APACHE_2_0(R.raw.license_apache_2_0),
    LUCIDE_ISC(R.raw.license_lucide_isc),
}

private data class AboutOpenSourceComponent(
    @StringRes val nameRes: Int,
    @StringRes val licenseLabelRes: Int,
    val licenseDocument: AboutLicenseDocument,
)

private val openSourceComponents = listOf(
    AboutOpenSourceComponent(
        R.string.about_license_component_kotlin_coroutines,
        R.string.about_license_apache_2_0,
        AboutLicenseDocument.APACHE_2_0,
    ),
    AboutOpenSourceComponent(
        R.string.about_license_component_jetpack_compose,
        R.string.about_license_apache_2_0,
        AboutLicenseDocument.APACHE_2_0,
    ),
    AboutOpenSourceComponent(
        R.string.about_license_component_androidx_core,
        R.string.about_license_apache_2_0,
        AboutLicenseDocument.APACHE_2_0,
    ),
    AboutOpenSourceComponent(
        R.string.about_license_component_androidx_lifecycle,
        R.string.about_license_apache_2_0,
        AboutLicenseDocument.APACHE_2_0,
    ),
    AboutOpenSourceComponent(
        R.string.about_license_component_navigation_compose,
        R.string.about_license_apache_2_0,
        AboutLicenseDocument.APACHE_2_0,
    ),
    AboutOpenSourceComponent(
        R.string.about_license_component_media3_exoplayer,
        R.string.about_license_apache_2_0,
        AboutLicenseDocument.APACHE_2_0,
    ),
    AboutOpenSourceComponent(
        R.string.about_license_component_room,
        R.string.about_license_apache_2_0,
        AboutLicenseDocument.APACHE_2_0,
    ),
    AboutOpenSourceComponent(
        R.string.about_license_component_workmanager,
        R.string.about_license_apache_2_0,
        AboutLicenseDocument.APACHE_2_0,
    ),
    AboutOpenSourceComponent(
        R.string.about_license_component_profileinstaller,
        R.string.about_license_apache_2_0,
        AboutLicenseDocument.APACHE_2_0,
    ),
    AboutOpenSourceComponent(
        R.string.about_license_component_lucide,
        R.string.about_license_isc,
        AboutLicenseDocument.LUCIDE_ISC,
    ),
)

@Composable
fun AboutRoute(onBack: () -> Unit) {
    val context = LocalContext.current
    val noticeController = LocalAppNoticeController.current
    val clipboardManager = LocalClipboardManager.current
    val copyRepoLabel = stringResource(R.string.about_copy_github_repo)
    val safeUriHandler = remember(
        context,
        noticeController,
        clipboardManager,
        copyRepoLabel,
    ) {
        object : UriHandler {
            override fun openUri(uri: String) {
                val opened = launchAppInitiatedExternalActivity(suppressPause = false) {
                    val intent = markAppInitiatedExternalIntent(
                        Intent(Intent.ACTION_VIEW, Uri.parse(uri)),
                    )
                    context.startActivity(intent)
                }
                if (!opened) {
                    noticeController.post(
                        AppNotice.resource(
                            id = nextAboutNoticeId("about-open-github-failed"),
                            resId = R.string.about_open_github_failed,
                            tone = AppNoticeTone.DANGER,
                            action = AppNoticeAction(label = copyRepoLabel) {
                                clipboardManager.setText(AnnotatedString(REPOSITORY_URL))
                                noticeController.post(
                                    AppNotice.resource(
                                        id = nextAboutNoticeId("about-open-github-failed-copied"),
                                        resId = R.string.about_github_repo_copied,
                                    ),
                                )
                            },
                        ),
                    )
                }
            }
        }
    }
    CompositionLocalProvider(LocalUriHandler provides safeUriHandler) {
        AboutScreen(onBack = onBack)
    }
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalLayoutApi::class)
@Composable
private fun AboutScreen(
    onBack: () -> Unit,
) {
    val licenseFocusRequesters = remember {
        List(openSourceComponents.size) { FocusRequester() }
    }
    var selectedLicenseIndex by remember { mutableStateOf<Int?>(null) }
    var licenseReturnRequester by remember { mutableStateOf<FocusRequester?>(null) }
    rememberFocusReturnOnDismiss(
        visible = selectedLicenseIndex != null,
        restoreRequester = licenseReturnRequester,
    )
    AboutScreenContent.Page(
        onBack = onBack,
        licenseFocusRequesters = licenseFocusRequesters,
        onLicenseSelected = { index ->
            licenseReturnRequester = licenseFocusRequesters[index]
            selectedLicenseIndex = index
        },
    )
    selectedLicenseIndex?.let { index ->
        val component = openSourceComponents.getOrNull(index) ?: return@let
        LicenseTextDialog(
            component = component,
            onDismiss = { selectedLicenseIndex = null },
        )
    }
}

/** 关于页主体分块：页面骨架与焦点恢复、更新卡、隐私与许可条目、GitHub 仓库操作。 */
private object AboutScreenContent {
    @Composable
    fun Page(
        onBack: () -> Unit,
        licenseFocusRequesters: List<FocusRequester>,
        onLicenseSelected: (Int) -> Unit,
    ) {
        val updateManager = LocalUpdateManager.current
        var rootHasFocus by remember { mutableStateOf(false) }
        val screenTitle = stringResource(R.string.about_title)
        Scaffold(
            modifier = Modifier
                .semantics { paneTitle = screenTitle }
                .onFocusChanged { rootHasFocus = it.hasFocus },
            containerColor = appDesignPalette.bg,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                AppTopBar(
                    title = screenTitle,
                    onBack = onBack,
                )
            },
        ) { padding ->
            Body(
                padding = padding,
                updateManagerAvailable = updateManager != null,
                rootHasFocus = rootHasFocus,
                licenseFocusRequesters = licenseFocusRequesters,
                onLicenseSelected = onLicenseSelected,
            )
        }
    }

    @Composable
    private fun ResumeFocusEffect(
        updateManagerAvailable: Boolean,
        rootHasFocus: Boolean,
        updateCardHasFocus: Boolean,
        initialFocusRequester: FocusRequester,
    ) {
        val focusManager = LocalFocusManager.current
        val televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput()
        val currentRootHasFocus by rememberUpdatedState(rootHasFocus)
        val currentUpdateCardHasFocus by rememberUpdatedState(updateCardHasFocus)
        val currentFocusRequester by rememberUpdatedState(initialFocusRequester)
        val resumeScope = rememberCoroutineScope()
        val currentTvInput by rememberUpdatedState(televisionOrKeyboardInput)
        LifecycleResumeEffect(Unit) {
            if (currentTvInput && updateManagerAvailable && !currentRootHasFocus) {
                resumeScope.launch {
                    withFrameNanos { }
                    if (!currentRootHasFocus) {
                        currentFocusRequester.requestFocusVerified(focusManager) {
                            currentUpdateCardHasFocus
                        }
                    }
                }
            }
            onPauseOrDispose { }
        }
    }

    @Composable
    private fun Body(
        padding: PaddingValues,
        updateManagerAvailable: Boolean,
        rootHasFocus: Boolean,
        licenseFocusRequesters: List<FocusRequester>,
        onLicenseSelected: (Int) -> Unit,
    ) {
        val updateManager = LocalUpdateManager.current
        var updateCardHasFocus by remember { mutableStateOf(false) }
        val initialFocusRequester = rememberFirstEntryFocusRequester(isReady = updateManager != null, key = "update-card", hasFocus = { updateCardHasFocus })
        ResumeFocusEffect(updateManagerAvailable, rootHasFocus, updateCardHasFocus, initialFocusRequester)
        val layoutDirection = LocalLayoutDirection.current
        Box(
            modifier = Modifier.fillMaxSize().padding(
                start = padding.calculateStartPadding(layoutDirection),
                end = padding.calculateEndPadding(layoutDirection),
                top = padding.calculateTopPadding(),
            ),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxHeight().widthIn(max = ScreenLayoutPolicy.WIDE_CONTENT_MAX_WIDTH_DP.dp).fillMaxWidth().focusRestorer(),
                contentPadding = PaddingValues(
                    start = AppSpacing.screenHorizontal,
                    end = AppSpacing.screenHorizontal,
                    top = AppSpacing.screenTop,
                    bottom = AppSpacing.screenBottom + padding.calculateBottomPadding(),
                ),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.blockGap),
            ) {
                item(key = "brand", contentType = "about-brand") { BrandHeader() }
                if (updateManager != null) {
                    item(key = "update-card", contentType = "about-update-card") {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s12)) {
                            Box(
                                modifier = Modifier
                                    .onFocusChanged { updateCardHasFocus = it.hasFocus }
                                    .initialFocusGroup(initialFocusRequester),
                            ) {
                                UpdateSettingsCard(
                                    updateManager = updateManager,
                                    statusFocusableWhenDisabled = true,
                                    showNotificationPermissionGuide = false,
                                    contentPadding = AppSpacing.cardPaddingCompact,
                                )
                            }
                            UpdateNotificationPermissionCard(updateManager = updateManager)
                        }
                    }
                }
                remainingItems(licenseFocusRequesters, onLicenseSelected)
            }
        }
    }

    private fun LazyListScope.remainingItems(
        licenseFocusRequesters: List<FocusRequester>,
        onLicenseSelected: (Int) -> Unit,
    ) {
        item(key = "privacy-card", contentType = "about-privacy-card") {
            AppCardContainer(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.about_privacy_section_title),
                    style = AppTextStyles.heading,
                    color = appDesignPalette.textPrimary,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.s16)) {
                    PrivacyGroup(
                        title = stringResource(R.string.about_privacy_device_title),
                        statements = privacyDeviceResources,
                    )
                    PrivacyGroup(
                        title = stringResource(R.string.about_privacy_network_title),
                        statements = privacyNetworkResources,
                    )
                }
            }
        }
        item(key = "license-header", contentType = "about-section-header") {
            SectionHeader(title = stringResource(R.string.about_license_section_title))
        }
        item(key = "license-card", contentType = "about-license-card") {
            LicenseCard(licenseFocusRequesters, onLicenseSelected)
        }
    }

    @Composable
    private fun LicenseCard(
        licenseFocusRequesters: List<FocusRequester>,
        onLicenseSelected: (Int) -> Unit,
    ) {
        Column {
            Text(
                text = stringResource(R.string.about_license_intro),
                style = AppTextStyles.body,
                color = appDesignPalette.textSecondary,
            )
            Spacer(Modifier.height(Spacing.s12))
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s4)) {
                openSourceComponents.forEachIndexed { index, component ->
                    LicenseComponentRow(
                        name = stringResource(component.nameRes),
                        licenseLabel = stringResource(component.licenseLabelRes),
                        onClick = { onLicenseSelected(index) },
                        modifier = Modifier.focusRequester(licenseFocusRequesters[index]),
                    )
                }
            }
            Spacer(Modifier.height(Spacing.s12))
            Text(
                text = stringResource(R.string.about_license_footer),
                style = AppTextStyles.caption,
                color = appDesignPalette.textTertiary,
            )
            Spacer(Modifier.height(Spacing.s16))
            HorizontalDivider(color = appDesignPalette.borderHairline)
            Spacer(Modifier.height(Spacing.s16))
            Text(
                text = stringResource(R.string.about_github_repo_label),
                style = AppTextStyles.item,
                color = appDesignPalette.textPrimary,
            )
            Spacer(Modifier.height(AppSpacing.tightGap))
            SelectionContainer {
                Text(
                    text = REPOSITORY_URL,
                    style = AppTextStyles.body,
                    color = appDesignPalette.textSecondary,
                )
            }
            Spacer(Modifier.height(Spacing.s12))
            GithubButtons()
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun GithubButtons() {
        val clipboardManager = LocalClipboardManager.current
        val noticeController = LocalAppNoticeController.current
        val uriHandler = LocalUriHandler.current
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
        ) {
            AppPrimaryButton(
                text = stringResource(R.string.about_open_github_repo),
                onClick = { uriHandler.openUri(REPOSITORY_URL) },
                modifier = Modifier.weight(1f),
            )
            AppSecondaryButton(
                text = stringResource(R.string.about_copy_github_repo),
                onClick = {
                    clipboardManager.setText(AnnotatedString(REPOSITORY_URL))
                    noticeController.post(
                        AppNotice.resource(
                            id = nextAboutNoticeId("about-copy-github-repo-copied"),
                            resId = R.string.about_github_repo_copied,
                        ),
                    )
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 请求焦点后以 onFocusChanged 实际状态判定成功；失败重试一次，再失败 moveFocus(Next) 兜底。 */
private suspend fun FocusRequester.requestFocusVerified(
    focusManager: FocusManager,
    hasFocus: () -> Boolean,
): Boolean {
    withFrameNanos { }
    runCatching { requestFocus() }
    withFrameNanos { }
    if (hasFocus()) return true
    withFrameNanos { }
    runCatching { requestFocus() }
    withFrameNanos { }
    if (hasFocus()) return true
    return runCatching { focusManager.moveFocus(FocusDirection.Next) }.getOrDefault(false)
}

/** 仅在页面首次就绪或焦点目标 key 变化时请求初始焦点；以实际焦点状态判定成功并失败回退。 */
@Composable
private fun rememberFirstEntryFocusRequester(
    isReady: Boolean,
    key: Any? = Unit,
    hasFocus: () -> Boolean,
): FocusRequester {
    val enabled = rememberTelevisionOrKeyboardInput()
    val focusManager = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    var lastRequestedKey by rememberSaveable { mutableStateOf<String?>(null) }
    val currentEnabled by rememberUpdatedState(enabled)
    LaunchedEffect(isReady, key) {
        val targetKey = key?.toString() ?: return@LaunchedEffect
        if (!currentEnabled || !isReady || targetKey == lastRequestedKey) return@LaunchedEffect
        val focused = requester.requestFocusVerified(focusManager, hasFocus)
        if (focused) lastRequestedKey = targetKey
    }
    return requester
}

@Composable
private fun LicenseComponentRow(
    name: String,
    licenseLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewAction = stringResource(R.string.about_license_view_action_format, name)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    AppClickableSurface(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        color = AppTransparent,
        contentColor = appDesignPalette.textPrimary,
        onClickLabel = viewAction,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AppComponentTokens.TouchTarget),
    ) {
        Row(
            modifier = Modifier.padding(vertical = Spacing.s8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = name,
                style = AppTextStyles.body,
                color = appDesignPalette.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(Spacing.s8))
            Text(
                text = licenseLabel,
                style = AppTextStyles.label,
                color = appDesignPalette.textTertiary,
            )
            Spacer(Modifier.width(Spacing.s4))
            Icon(
                imageVector = AppIcons.ChevronRight,
                contentDescription = null,
                tint = appDesignPalette.textTertiary,
                modifier = Modifier
                    .size(AppIconSize.s20)
                    .scale(scaleX = if (isRtl) -1f else 1f, scaleY = 1f),
            )
        }
    }
}

@Composable
private fun LicenseTextDialog(
    component: AboutOpenSourceComponent,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val palette = appDesignPalette
    val title = stringResource(component.nameRes)
    val licenseText: String? = remember(component.licenseDocument) {
        runCatching {
            context.resources.openRawResource(component.licenseDocument.rawResourceId)
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
        }.getOrElse { error ->
            AppLog.w("About", "readLicense:${component.licenseDocument.name}", error)
            null
        }
    }
    AppBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.semantics { paneTitle = title },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Spacing.s8),
        ) {
            Text(
                text = title,
                style = AppTextStyles.heading,
                color = palette.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(component.licenseLabelRes),
                style = AppTextStyles.caption,
                color = palette.textTertiary,
            )
            AppButton(
                text = stringResource(R.string.components_dismiss),
                onClick = onDismiss,
                variant = AppButtonVariant.Secondary,
                modifier = Modifier.fillMaxWidth(),
            )
            SelectionContainer {
                Text(
                    text = licenseText ?: stringResource(R.string.about_license_load_failed),
                    style = AppTextStyles.body,
                    color = palette.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun BrandHeader() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.s16, vertical = Spacing.s16),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BrandMark()
        Spacer(Modifier.height(Spacing.s12))
        Text(
            text = stringResource(R.string.about_brand_name),
            style = AppTextStyles.display,
            color = appDesignPalette.textPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(AppSpacing.tightGap))
        Text(
            text = stringResource(R.string.about_brand_tagline),
            style = AppTextStyles.body,
            color = appDesignPalette.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun BrandMark() {
    val markColor = appDesignPalette.onAccent
    Box(
        modifier = Modifier
            .size(AppComponentTokens.BrandMarkSize)
            .clip(MaterialTheme.shapes.large)
            .background(appDesignPalette.accent),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(AppIconSize.s40)) {
            val strokeWidth = size.minDimension * 0.085f
            val inset = strokeWidth / 2f
            drawRoundRect(
                color = markColor,
                topLeft = Offset(inset, inset),
                size = Size(size.width - strokeWidth, size.height - strokeWidth),
                cornerRadius = CornerRadius(
                    size.minDimension * 0.18f,
                    size.minDimension * 0.18f,
                ),
                style = Stroke(width = strokeWidth),
            )
            val playPath = Path().apply {
                moveTo(size.width * 0.40f, size.height * 0.30f)
                lineTo(size.width * 0.72f, size.height * 0.50f)
                lineTo(size.width * 0.40f, size.height * 0.70f)
                close()
            }
            drawPath(path = playPath, color = markColor)
        }
    }
}

@Composable
private fun PrivacyGroup(title: String, statements: List<Int>) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s12)) {
        Text(
            text = title,
            style = AppTextStyles.item,
            color = appDesignPalette.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
        statements.forEach { statementRes ->
            BulletLine(text = stringResource(statementRes))
        }
    }
}

@Composable
private fun BulletLine(text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            text = "•",
            style = AppTextStyles.body,
            color = appDesignPalette.textTertiary,
        )
        Spacer(Modifier.width(Spacing.s8))
        Text(
            text = text,
            style = AppTextStyles.body,
            color = appDesignPalette.textSecondary,
            modifier = Modifier.weight(1f),
        )
    }
}
