/*
[INPUT]: 依赖 android.Manifest、android.content.（Context/Intent）、android.content.pm.PackageManager、android.net.Uri、android.os.Build、android.provider.Settings、androidx.core.content.ContextCompat、Compose animation（AnimatedVisibility、fadeIn、fadeOut、slideInVertically、slideOutVertically）、Compose Material3（ExperimentalMaterial3Api、Icon、MaterialTheme、Surface、Text、TextFieldDefaults.MinHeight）、Compose runtime（Composable、DisposableEffect、LaunchedEffect、SideEffect、getValue、mutableIntStateOf、mutableStateOf、remember、rememberSaveable、setValue、staticCompositionLocalOf、withFrameNanos）、foundation（Canvas、focusable、gestures.detectDragGestures、interaction.MutableInteractionSource、layout 的 Arrangement/Box/Column/ExperimentalLayoutApi/FlowRow/Row/Spacer/fillMaxSize/fillMaxWidth/height/heightIn/offset/padding/size/width/widthIn/windowInsetsPadding、shape.RoundedCornerShape）、ui（Alignment、Modifier、focus 的 FocusDirection/FocusRequester/focusRequester/onFocusChanged、geometry.CornerRadius/Offset/Size、graphics.vector.ImageVector、input.pointer.PointerEventPass/PointerEventType/pointerInput、layout.onGloballyPositioned/onSizeChanged/positionInRoot、platform 的 LocalContext/LocalDensity/LocalFocusManager/LocalLayoutDirection/testTag、res.stringResource、semantics 的 LiveRegionMode/ProgressBarRangeInfo/contentDescription/heading/liveRegion/paneTitle/progressBarRangeInfo/semantics/stateDescription、unit 的 Density/Dp/IntOffset/IntSize/LayoutDirection/dp）、lifecycle-runtime-compose（LifecycleResumeEffect、collectAsStateWithLifecycle）、ui.components（AppBottomSheet、AppButton、AppButtonVariant、AppCardContainer、AppConfirmSheet、AppConfirmSheetTexts、AppFocusIconButton、AppLinearProgress、AppPrimaryButton、AppSecondaryButton、AppTextButton、AppTopBarBannerReservation、appFocusRing、appTopBarHeight、appTopSafeInsets、focusReturnAnchor、initialFocusGroup、rememberFocusReturnOnDismiss、rememberTelevisionOrKeyboardInput）、ui.navigation（AppTopBarObstruction、CurrentAppRoute、Routes）、ui.player（PipModeState、launchAppInitiatedExternalActivity、markAppInitiatedExternalIntent）、ui.settings（CurrentSettingsPage、LocalAppSettingsRepository、SettingsPage）、domain.InteractionTiming、update（UpdateCancelDownloadLabel、UpdateGlobalBannerKind、UpdateManager、UpdateRetryNetworkAction、UpdateUiState、canCancelAutoDownload、isCheckErrorKind、isSkippedUpdate、readyUpdateNeedsInstallPermission、resolveCancelDownloadLabel、resolveGlobalUpdateBanner、resolveUpdateRetryNetworkAction、shouldAnnounceUpdateStatusInCard、shouldShowPrompt、shouldShowUpdateNotificationPermissionGuide）、ui.theme（AppComponentTokens、AppIconSize、AppIcons、AppLayout、AppRadii、AppSpacing、AppTextStyles、MediaOverlayTokens、Motion、Spacing、appColors、appDesignPalette、tabular）、kotlinx.coroutines（Job、delay、flow Flow/flowOf、launch）、kotlin.math（abs、roundToInt）、同包 localizedUpdateError 与 R.string.update_* 资源
[OUTPUT]: 导出 LocalUpdateManager、UpdateBannerDismissState（横幅滑动收起键共享状态）、UpdateLifecycleEffect、UpdatePromptHost（就绪+错误优先展示错误文案，位于设置软件更新页时经 suppressOnUpdatesPage 抑制）（按 shouldShowPrompt 决定可见性，经 AppBottomSheet 自定义底部弹层承载并声明 paneTitle：标题 AppTextStyles.heading 与 heading 语义、正文 AppTextStyles.body 与单一 liveRegion 语义且不自行限高滚动（弹层内容区统一滚动、最大高 90%）、主操作「立即更新」/「去开启安装权限」用 primary、「稍后」用 secondary、「忽略此版本」用 ghost，忽略与稍后按钮经 FlowRow 按 8dp 控件间距自动换行适配大字号窄屏，权限未开启返回后提示仍未授权；忽略确认改用 AppConfirmSheet 并保留原确认/取消文案资源，`rememberFocusReturnOnDismiss` 经 skipTriggerRequester 归还焦点且 allowMoveFocusFallback = false 不跳页面首个按钮）、UpdateStatusBannerHost（位于设置软件更新页时经 !inUpdatesPage 抑制全局横幅；Android 13+ 未授予通知权限且正在下载或等待 Wi-Fi 时在横幅内展示「播放与更新通知共用权限、下载继续但通知不显示」说明与「开启通知」入口，经 markAppInitiatedExternalIntent + launchAppInitiatedExternalActivity(suppressPause = false) 打开系统通知设置并以应用详情设置回退，移动网络下载两处确认改用 AppConfirmSheet 并经 `rememberFocusReturnOnDismiss`（fallbackRequester = bannerActionsFocusRequester、allowMoveFocusFallback = false）归还横幅操作焦点，读取 CurrentAppRoute.route 按路由精确计算顶栏偏移（播放页 Routes.PLAYER 或 player/ 路由经 resolveGlobalBannerVisible 隐藏横幅避免遮挡视频画面与拦截点击）：Search 含顶栏与按当前字体倍率及 labelMedium/bodyMedium 行高动态计算的搜索输入框高度、Folder 含副标题顶栏、该页第二操作行高度与读取 AppTopBarObstruction.extraHeightDp 的搜索展开/多选操作栏动态遮挡高度（仅目录路由叠加且负值按 0 处理）、Tags 等带副标题页按 appTopBarHeight(hasSubtitle = true)、普通页按 hasSubtitle = false，再叠加 appTopSafeInsets 状态栏安全区（TV 顶部过扫描已含其中、偏移规则不再重复叠加），进场经 fadeIn(Motion.Enter.spec) + slideInVertically(Motion.shortSpring<IntOffset>()) 位移 Motion.Enter.offsetY（8dp→0），出场经 fadeOut(Motion.Exit.spec) + slideOutVertically(Motion.microSpring<IntOffset>()) 位移 Motion.Exit.offsetY（0→4dp），可见时无操作经 InteractionTiming.UpdateBannerAutoDismissMs（5 秒）自动淡出收起（记录当前横幅键不重复弹出），Initial 阶段 pointerInput 监听 Press（点击/滑动/按钮）取消本次自动收起计时且不消费事件，可手动关闭且 TV/键盘下关闭前先 moveFocus 归还应用内容焦点、状态变化重新显示，消息与操作区上下/Column（纵向间距 8dp）排版适配窄屏与 2.0× 字体，就绪横幅缺安装权限时切换「去开启安装权限」按钮、安装权限说明与 stateDescription，等待 Wi-Fi 标题与说明分行展示并提供经确认的移动网络下载，下载中也提供取消自动下载（唯一右上角关闭入口），横幅容器使用 appDesignPalette.surface 底色 + updateBannerBorder 浮层边界（borderHairline 叠 textPrimary 4 成，三模式对页面底 ≥3:1）、AppRadii.card 16dp 圆角与页面同水平边距 16dp；滑动位移修饰符先于 border 使边框与内容同步位移淡出；主操作 AppButton Primary 全宽实底、次操作 AppButton Secondary 全宽描边，按钮左右缘与卡片内容盒对齐；宿主把卡片布局底边发布到 AppTopBarBannerReservation 供顶栏末端占位把页面内容推下，不压在其它卡片上；进度条使用新 AppLinearProgress(fraction) 轨道铺满整行并按百分比填充，已下载百分比在进度条下方另起一行，带「更新下载进度」contentDescription 与百分比 stateDescription；每态右上角提供 AppIconButton Close（hint=update_banner_dismiss）关闭入口只调用 onDismiss，主操作使用 AppButton Primary 强调实底，取消下载为 AppButton Secondary 全宽描边按钮，操作区位于卡片底部 Column 纵向 8dp 间距）、UpdateBottomProgressBar 与 UpdateBottomProgressBarContent（导航条上边界 2dp 下载进度细线：Canvas 全宽绘制，无衬底、无描边、无端帽、无文字卡片与点击交互，强调色填充 + MediaOverlayTokens.ProgressTrack 中性灰半透明轨道，与播放页常驻进度条同款；横幅收起（手动或自动）后下载中显示，下载完成或失败后经 AnimatedVisibility 淡出消失，携带 UPDATE_BOTTOM_PROGRESS_TAG、更新下载进度 contentDescription 与百分比 stateDescription）、UpdateNotificationPermissionCard（关于页独立通知权限提示卡：Android 13+ 未授予通知权限且非离线时显示一行紧凑提示与 textSecondary 文字按钮「开启通知」，经 rememberUpdateNotificationPermissionGranted 随生命周期刷新权限状态，打开系统通知设置复用同一跳转）与 UpdateSettingsCard（支持 showNotificationPermissionGuide 开关与 contentPadding 参数；Android 13+ 未授予通知权限且非离线时展示播放与更新同权说明、下载继续但通知不显示的提示与「开启通知」按钮，经 markAppInitiatedExternalIntent + launchAppInitiatedExternalActivity(suppressPause = false) 跳系统通知设置并随生命周期恢复刷新权限状态，状态文案仅在全局横幅不可见时启用 liveRegion 避免双节点重复播报、需安装权限时显示安装权限说明并以「去开启安装权限」按钮与 stateDescription 进入授权、就绪版本被忽略时优先显示取消忽略入口、AppLinearProgress 默认高对比轨道/分隔带下载进度条（带更新下载进度 contentDescription 与百分比 stateDescription）与百分比等宽数字、检查更新按钮保持动作名并以 stateDescription 说明忙碌状态、操作区以 Column 纵向排列（等待 Wi-Fi 采用被动状态行加并排一行的移动数据下载与取消自动下载等宽按钮，离线条目与按钮纵向不重叠）并弹移动数据确认 AppConfirmSheet（焦点归还经 `rememberFocusReturnOnDismiss` 指向移动数据下载或重试触发 requester，失败回退到更新卡操作区焦点且不移动焦点到页面首个按钮）、下载/等待 Wi-Fi 取消按钮经 resolveCancelDownloadLabel 区分手动「取消下载」与自动「取消自动下载」、仅离线模式展示离线影响说明与「去关闭离线模式」按钮；检查失败类错误显示「无法检查更新」并把操作按钮换成「重试」并直接 manualCheck（经 LocalAppSettingsRepository.setOfflineMode(false) 与 UpdateManager.setOfflineMode(false) 同步关闭）；已忽略版本取消忽略按钮；无可用操作时保留可聚焦状态行供 Updates 页与 About 页首屏初始焦点落在卡内，操作恢复可聚焦且卡内保持焦点时重新请求焦点到操作区）、shouldShowUpdateBottomProgress、shouldStartUpdateBannerAutoDismiss 与 cancelDownloadLabelRes 纯规则、updateBannerRouteChrome/updateBannerSearchInputHeight/updateBannerFolderActionRowHeight/updateBannerTopOffset 路由偏移纯规则与 resolveGlobalBannerVisible（播放页隐藏全局横幅）纯规则、isCancelledDownloadOffer 与 updateSettingsCardHasFocusableAction 纯规则、rememberUpdateUiState 组合观察助手；取消自动下载统一调用 UpdateManager.cancelWaitingDownload 清除等待/下载状态；isCancelledDownloadOffer 识别已取消待重新下载状态，横幅与设置卡统一显示已取消文案并提供「重新下载」调用 retryDownload；
[POS]: ui/update 的更新提示与设置展示组件。更新横幅作为独立卡片由 AppTopBarBannerReservation 占位推下页面内容避免压住其它卡片；设置软件更新页内不显示横幅；检查失败类错误展示「无法检查更新」与「重试」；更新弹层焦点归还关闭 moveFocus 兜底并优先回到更新卡/横幅操作，失败转入 AppFocusReturnSink。自动收起计时只在横幅可见且当前横幅键未发生用户操作时启动，5 秒后仅写入 dismissedKey 使同一次更新不重复弹出，用户触摸或滑动经 PointerEventPass.Initial 取消本次计时；底部下载进度细线叠放在导航条上边界（或展开布局内容区底部），不进入页签按压/选中胶囊区域、不接收点击，下载完成后由横幅/设置页继续呈现更新状态。所有更新错误提示采用中性 textSecondary/surface 样式（横幅错误图标与设置卡错误状态文字为 textSecondary，不使用错误红），横幅与设置卡经 DisposableEffect 在离开组合时调用 UpdateManager.clearTransientError 自动清除瞬时网络/下载与不兼容提示，关闭横幅时同步清除；全局横幅固定在当前路由顶栏实际结构（含按字体倍率动态计算的搜索输入框、目录副标题顶栏、第二操作行与经 AppTopBarObstruction.extraHeightDp 读取的搜索展开/多选操作栏动态高度、带副标题页）之下避免遮挡返回/搜索/输入框/导入，搜索输入框行高先以 fontScale=1f 的 Density 取未缩放基准 dp 再交 updateBannerSearchInputHeight 统一乘一次字体倍率，TV 顶部过扫描仅由 appTopSafeInsets 提供一次；全局横幅在播放页（Routes.PLAYER 或 player/ 路由）隐藏避免叠加视频画面与拦截点击，DisposableEffect 仍随路由变化清理瞬时错误；更新状态同一时刻只由横幅或设置卡之一播报。状态横幅 liveRegion 仅挂在阶段消息 Text（下载百分比单独文本不播报）；横幅、设置卡与底部细线经 contentDescription/stateDescription 向 TalkBack 提供更新下载上下文与进度；错误重试先经 resolveUpdateRetryNetworkAction 区分无网络（直接调用 retryDownload 写入网络不可用错误、不弹移动数据确认）、不计费网络（立即重试）与计费网络（先经移动网络确认弹层，经确认才 requireUnmetered=false 立即下载）；就绪与错误并存时弹层正文与全局横幅、设置卡状态优先展示错误文案（多段正文经 update_prompt_with_*_format 与 update_banner_error_with_ready_permission_format 中英占位符资源本地化拼接，避免代码内手工换行符），横幅错误操作转为安装；MainActivity 注入 LocalUpdateManager、驱动前台检查并在应用内弹出一键更新提示（经 AppBottomSheet 自定义底部弹层，弹层内容区统一滚动、最大高 90%、可下滑/返回/点遮罩关闭）；忽略此版本先弹 AppConfirmSheet 确认（确认按钮由组件使用 primary accent 而非危险红，仅删除/移除等不可逆操作使用 error），就绪或可用版本被忽略后设置卡均显示取消忽略并重新检查入口，手动检查清除忽略；就绪版本缺少安装权限时设置卡显示说明与去开启安装权限按钮；等待 Wi-Fi 与自动下载中均可取消自动下载；等待 Wi-Fi 时默认继续等待，使用移动网络下载前弹 AppConfirmSheet 确认说明可能产生流量费用；设置页与关于页通过 UpdateSettingsCard（关闭内置通知引导）与独立的 UpdateNotificationPermissionCard 显示当前版本、检查/下载进度、手动检查/安装入口与一行通知权限提示，关于页显式保持 statusFocusableWhenDisabled = true 可聚焦状态行；状态错误文案经 localizedUpdateError 优先按结构化 errorKind 映射当前语言资源；全部文案取自 strings_update 资源（含多段正文占位符格式）。打开系统通知设置与应用详情回退两处单向外部跳转均以 launchAppInitiatedExternalActivity(suppressPause = false) 启动：仅经 markAppInitiatedExternalIntent 与守卫标记抑制自动画中画，不抑制后台暂停，避免从播放器进入更新提示后点跳转关闭后台播放仍继续播放；双回退均失败时清除抑制标记。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.update

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.domain.InteractionTiming
import com.liyifan.oneframe.ui.components.AppBottomSheet
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.components.AppCardContainer
import com.liyifan.oneframe.ui.components.AppConfirmSheet
import com.liyifan.oneframe.ui.components.AppConfirmSheetTexts
import com.liyifan.oneframe.ui.components.AppIconButton
import com.liyifan.oneframe.ui.components.AppIconButtonOptions
import com.liyifan.oneframe.ui.components.AppLinearProgress
import com.liyifan.oneframe.ui.components.AppPrimaryButton
import com.liyifan.oneframe.ui.components.AppSecondaryButton
import com.liyifan.oneframe.ui.components.AppTextButton
import com.liyifan.oneframe.ui.components.AppTopBarBannerReservation
import com.liyifan.oneframe.ui.components.appFocusRing
import com.liyifan.oneframe.ui.components.appTopBarHeight
import com.liyifan.oneframe.ui.components.appTopSafeInsets
import com.liyifan.oneframe.ui.components.focusReturnAnchor
import com.liyifan.oneframe.ui.components.initialFocusGroup
import com.liyifan.oneframe.ui.components.rememberFocusReturnOnDismiss
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.navigation.AppTopBarObstruction
import com.liyifan.oneframe.ui.navigation.CurrentAppRoute
import com.liyifan.oneframe.ui.navigation.Routes
import com.liyifan.oneframe.ui.player.PipModeState
import com.liyifan.oneframe.ui.player.launchAppInitiatedExternalActivity
import com.liyifan.oneframe.ui.player.markAppInitiatedExternalIntent
import com.liyifan.oneframe.ui.settings.CurrentSettingsPage
import com.liyifan.oneframe.ui.settings.LocalAppSettingsRepository
import com.liyifan.oneframe.ui.settings.SettingsPage
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppLayout
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular
import com.liyifan.oneframe.ui.theme.updateBannerBorder
import com.liyifan.oneframe.update.UpdateCancelDownloadLabel
import com.liyifan.oneframe.update.UpdateGlobalBannerKind
import com.liyifan.oneframe.update.UpdateManager
import com.liyifan.oneframe.update.UpdateRetryNetworkAction
import com.liyifan.oneframe.update.UpdateUiState
import com.liyifan.oneframe.update.canCancelAutoDownload
import com.liyifan.oneframe.update.isCheckErrorKind
import com.liyifan.oneframe.update.isSkippedUpdate
import com.liyifan.oneframe.update.readyUpdateNeedsInstallPermission
import com.liyifan.oneframe.update.resolveCancelDownloadLabel
import com.liyifan.oneframe.update.resolveGlobalUpdateBanner
import com.liyifan.oneframe.update.resolveUpdateRetryNetworkAction
import com.liyifan.oneframe.update.shouldAnnounceUpdateStatusInCard
import com.liyifan.oneframe.update.shouldShowPrompt
import com.liyifan.oneframe.update.shouldShowUpdateNotificationPermissionGuide
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

val LocalUpdateManager = staticCompositionLocalOf<UpdateManager?> { null }

/** 全局更新横幅卡片测试标签，供 Compose 边界测量定位卡片外框。 */
internal const val UPDATE_BANNER_CARD_TAG: String = "update_banner_card"

/**
 * 全局更新横幅被滑动收起后的横幅键状态：横幅宿主写入，底部导航栏分界处的
 * 常驻下载进度条读取，使提示卡收起后仍能看到下载进度。
 */
object UpdateBannerDismissState {
    var dismissedKey: String? by mutableStateOf(null)
}

@Composable
fun UpdateLifecycleEffect(updateManager: UpdateManager) {
    LifecycleResumeEffect(updateManager) {
        updateManager.onHostResumed()
        onPauseOrDispose { updateManager.onHostPaused() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UpdatePromptHost(updateManager: UpdateManager) {
    val state by updateManager.state.collectAsStateWithLifecycle()
    var skipConfirmVersion by rememberSaveable { mutableStateOf<String?>(null) }
    val skipTriggerRequester = remember { FocusRequester() }
    var permissionRequested by rememberSaveable { mutableStateOf(false) }
    var returnedFromPermission by rememberSaveable { mutableStateOf(false) }
    val readyVersion = state.readyVersionName
    val skipConfirmVisible = readyVersion != null && skipConfirmVersion == readyVersion
    rememberFocusReturnOnDismiss(
        visible = skipConfirmVisible,
        restoreRequester = skipTriggerRequester,
        allowMoveFocusFallback = false,
    )
    LaunchedEffect(readyVersion) {
        permissionRequested = false
        returnedFromPermission = false
    }
    LifecycleResumeEffect(updateManager) {
        if (permissionRequested) returnedFromPermission = true
        onPauseOrDispose {}
    }
    if (readyVersion == null) return
    val dismissedVersion = if (state.promptDismissed) readyVersion else null
    val inUpdatesPage = CurrentAppRoute.route == Routes.SETTINGS &&
        CurrentSettingsPage.page == SettingsPage.UPDATES
    if (!shouldShowPrompt(
            readyVersion = readyVersion,
            dismissedVersion = dismissedVersion,
            skippedVersion = state.skippedVersion,
            suspended = state.promptSuspended,
            suppressOnUpdatesPage = inUpdatesPage,
        )
    ) {
        return
    }
    val palette = appDesignPalette
    val promptTitle = stringResource(R.string.update_new_version_ready, readyVersion)
    AppBottomSheet(
        onDismissRequest = updateManager::dismissPrompt,
        modifier = Modifier.semantics { paneTitle = promptTitle },
    ) {
        val baseText = if (state.needsInstallPermission) {
            stringResource(R.string.update_prompt_needs_permission)
        } else {
            stringResource(R.string.update_prompt_ready)
        }
        val errorText = if (state.hasError) localizedUpdateError(state) else null
        val permissionStillMissing = state.needsInstallPermission &&
            permissionRequested &&
            returnedFromPermission
        val permissionStillMissingText = stringResource(R.string.update_prompt_permission_still_missing)
        val promptText = when {
            errorText != null && permissionStillMissing -> stringResource(
                R.string.update_prompt_with_error_and_permission_missing_format,
                baseText,
                errorText,
                permissionStillMissingText,
            )
            errorText != null -> stringResource(
                R.string.update_prompt_with_error_format,
                baseText,
                errorText,
            )
            permissionStillMissing -> stringResource(
                R.string.update_prompt_with_permission_missing_format,
                baseText,
                permissionStillMissingText,
            )
            else -> baseText
        }
        Text(
            text = promptTitle,
            style = AppTextStyles.heading,
            color = palette.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(Spacing.s8))
        Text(
            text = promptText,
            style = AppTextStyles.body,
            color = palette.textSecondary,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        Spacer(Modifier.height(Spacing.s12))
        val confirmStateDescription = if (state.needsInstallPermission) {
            stringResource(R.string.update_install_permission_state)
        } else {
            stringResource(R.string.update_install_version_state, readyVersion)
        }
        AppButton(
            text = stringResource(
                if (state.needsInstallPermission) {
                    R.string.update_open_install_permission
                } else {
                    R.string.update_now
                },
            ),
            onClick = {
                if (state.needsInstallPermission) {
                    permissionRequested = true
                }
                updateManager.startInstall()
            },
            variant = AppButtonVariant.Primary,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { stateDescription = confirmStateDescription },
        )
        Spacer(Modifier.height(AppSpacing.controlGap))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
        ) {
            val laterStateDescription = stringResource(R.string.update_later_state)
            AppButton(
                text = stringResource(R.string.update_later),
                onClick = updateManager::dismissPrompt,
                variant = AppButtonVariant.Secondary,
                modifier = Modifier.semantics { stateDescription = laterStateDescription },
            )
            val skipStateDescription = stringResource(R.string.update_skip_version_state)
            AppButton(
                text = stringResource(R.string.update_skip_version),
                onClick = { skipConfirmVersion = readyVersion },
                variant = AppButtonVariant.Ghost,
                modifier = Modifier
                    .focusReturnAnchor(skipTriggerRequester)
                    .semantics { stateDescription = skipStateDescription },
            )
        }
    }
    if (skipConfirmVisible) {
        AppConfirmSheet(
            texts = AppConfirmSheetTexts(
                title = stringResource(R.string.update_skip_confirm_title),
                message = stringResource(R.string.update_skip_confirm_message, readyVersion),
                confirmText = stringResource(R.string.update_skip_confirm_action),
                dismissText = stringResource(R.string.update_cancel),
            ),
            onConfirm = {
                skipConfirmVersion = null
                updateManager.skipCurrentVersion()
            },
            onDismiss = { skipConfirmVersion = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateStatusBannerHost(updateManager: UpdateManager?) {
    if (updateManager == null) return
    val state by updateManager.state.collectAsStateWithLifecycle()
    val kind = resolveGlobalUpdateBanner(state)
    val currentRoute = CurrentAppRoute.route
    val inUpdatesPage = currentRoute == Routes.SETTINGS &&
        CurrentSettingsPage.page == SettingsPage.UPDATES
    DisposableEffect(currentRoute) {
        onDispose { updateManager.clearTransientError() }
    }
    val normalTopBarHeight = appTopBarHeight(hasSubtitle = false)
    val subtitledTopBarHeight = appTopBarHeight(hasSubtitle = true)
    val density = LocalDensity.current
    val bannerEnterOffsetPx = remember(density) { with(density) { Motion.Enter.offsetY.roundToPx() } }
    val bannerExitOffsetPx = remember(density) { with(density) { Motion.Exit.offsetY.roundToPx() } }
    // toDp() 会按当前 fontScale 缩放 sp；先以 fontScale=1f 取未缩放基准行高，交由纯规则统一乘一次字体倍率。
    val baseTextDensity = Density(density.density, fontScale = 1f)
    val searchInputHeight = updateBannerSearchInputHeight(
        fieldMinHeight = TextFieldDefaults.MinHeight,
        fontScale = density.fontScale,
        labelLineHeight = with(baseTextDensity) {
            MaterialTheme.typography.labelMedium.lineHeight.toDp()
        },
        inputLineHeight = with(baseTextDensity) {
            MaterialTheme.typography.bodyMedium.lineHeight.toDp()
        },
        fieldVerticalPadding = Spacing.s8,
        containerVerticalPadding = Spacing.s8,
    )
    val folderActionRowHeight = updateBannerFolderActionRowHeight(
        iconButtonSize = AppComponentTokens.IconButtonSize,
        bottomGap = Spacing.s4,
    )
    val folderObstructionHeight = AppTopBarObstruction.extraHeightDp.dp
    val bannerTopOffset = updateBannerTopOffset(
        route = currentRoute,
        normalTopBarHeight = normalTopBarHeight,
        subtitledTopBarHeight = subtitledTopBarHeight,
        searchInputHeight = searchInputHeight,
        folderActionRowHeight = folderActionRowHeight,
        folderObstructionHeight = folderObstructionHeight,
    )
    val cancelAutoDownload: () -> Unit = updateManager::cancelWaitingDownload
    val context = LocalContext.current
    val notificationPermissionGranted = rememberUpdateNotificationPermissionGranted(context)
    val showNotificationPermissionHint = shouldShowUpdateNotificationPermissionGuide(
        sdkInt = Build.VERSION.SDK_INT,
        hasPermission = notificationPermissionGranted,
    ) &&
        (kind == UpdateGlobalBannerKind.DOWNLOADING || kind == UpdateGlobalBannerKind.WAITING_WIFI)
    val focusManager = LocalFocusManager.current
    val televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput()
    val bannerActionFocusRequester = remember { FocusRequester() }
    val bannerActionsFocusRequester = remember { FocusRequester() }
    var bannerCardHeightPx by remember { mutableIntStateOf(0) }
    var bannerContentTopPx by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        onDispose { AppTopBarBannerReservation.clear() }
    }
    val currentKey = kind?.let { bannerKey(it, state) }
    var dismissedKey by rememberSaveable { mutableStateOf(UpdateBannerDismissState.dismissedKey) }
    var userInteractedKey by rememberSaveable { mutableStateOf<String?>(null) }
    SideEffect {
        UpdateBannerDismissState.dismissedKey = dismissedKey
    }
    LaunchedEffect(currentKey) {
        if (currentKey == null) {
            dismissedKey = null
            userInteractedKey = null
        } else if (userInteractedKey != currentKey) {
            userInteractedKey = null
        }
    }
    val bannerKind = kind
    val visible = !inUpdatesPage &&
        isUpdateBannerVisible(currentRoute, bannerKind, currentKey, dismissedKey)
    LaunchedEffect(visible, currentKey, userInteractedKey) {
        if (shouldStartUpdateBannerAutoDismiss(visible, currentKey, userInteractedKey)) {
            delay(InteractionTiming.UpdateBannerAutoDismissMs)
            dismissedKey = currentKey
        }
    }
    var confirmMobileDownload by rememberSaveable { mutableStateOf(false) }
    var confirmMobileRetry by rememberSaveable { mutableStateOf(false) }
    rememberFocusReturnOnDismiss(
        visible = confirmMobileDownload,
        restoreRequester = bannerActionFocusRequester,
        fallbackRequester = bannerActionsFocusRequester,
        allowMoveFocusFallback = false,
    )
    rememberFocusReturnOnDismiss(
        visible = confirmMobileRetry,
        restoreRequester = bannerActionFocusRequester,
        fallbackRequester = bannerActionsFocusRequester,
        allowMoveFocusFallback = false,
    )
    if (confirmMobileDownload) {
        MobileDownloadConfirmSheet(
            versionName = state.availableVersionName.orEmpty(),
            onConfirm = {
                confirmMobileDownload = false
                updateManager.downloadOnCurrentNetwork()
            },
            onDismiss = { confirmMobileDownload = false },
        )
    }
    if (confirmMobileRetry) {
        MobileDownloadConfirmSheet(
            versionName = state.availableVersionName.orEmpty(),
            onConfirm = {
                confirmMobileRetry = false
                updateManager.retryDownload(requireUnmetered = false)
            },
            onDismiss = { confirmMobileRetry = false },
        )
    }
    val requestRetry: () -> Unit = {
        if (state.availableVersionName == null || isCheckErrorKind(state.errorKind)) {
            updateManager.manualCheck()
        } else {
            when (
                resolveUpdateRetryNetworkAction(
                    hasNetworkConnection = updateManager.hasNetworkConnection(),
                    onUnmeteredNetwork = updateManager.isOnUnmeteredNetwork(),
                )
            ) {
                UpdateRetryNetworkAction.START_NOW -> updateManager.retryDownload()
                UpdateRetryNetworkAction.CONFIRM_MOBILE_DATA -> confirmMobileRetry = true
                UpdateRetryNetworkAction.NETWORK_UNAVAILABLE -> updateManager.retryDownload()
            }
        }
    }
    val measuredCardHeightPx = bannerCardHeightPx
    val measuredContentTopPx = bannerContentTopPx
    SideEffect {
        if (visible && measuredCardHeightPx > 0 && measuredContentTopPx > 0) {
            AppTopBarBannerReservation.publishBottom(measuredContentTopPx + measuredCardHeightPx)
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(appTopSafeInsets())
            .padding(top = bannerTopOffset)
            .padding(horizontal = AppLayout.screenHorizontal, vertical = Spacing.s8)
            .onGloballyPositioned { coordinates ->
                val topPx = coordinates.positionInRoot().y.roundToInt()
                if (topPx != bannerContentTopPx) {
                    bannerContentTopPx = topPx
                }
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = Motion.Enter.spec) +
                slideInVertically(animationSpec = Motion.shortSpring<IntOffset>()) {
                    bannerEnterOffsetPx
                },
            exit = fadeOut(animationSpec = Motion.Exit.spec) +
                slideOutVertically(animationSpec = Motion.microSpring<IntOffset>()) {
                    bannerExitOffsetPx
                },
        ) {
            if (bannerKind != null) {
                Box(
                    modifier = Modifier
                        .onSizeChanged { bannerCardHeightPx = it.height }
                        .pointerInput(currentKey) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (event.type == PointerEventType.Press) {
                                        userInteractedKey = currentKey
                                    }
                                }
                            }
                        },
                ) {
                    DisposableEffect(Unit) {
                        onDispose { AppTopBarBannerReservation.clear() }
                    }
                    UpdateStatusBanner(
                        kind = bannerKind,
                        state = state,
                        callbacks = UpdateBannerCallbacks(
                            onRetry = requestRetry,
                            onInstall = updateManager::startInstall,
                            onDownloadOnMobile = { confirmMobileDownload = true },
                            onCancelAutoDownload = cancelAutoDownload,
                            onDismiss = {
                                if (televisionOrKeyboardInput) {
                                    val moved = focusManager.moveFocus(FocusDirection.Previous) ||
                                        focusManager.moveFocus(FocusDirection.Next)
                                    if (!moved) focusManager.clearFocus()
                                }
                                updateManager.clearTransientError()
                                dismissedKey = currentKey
                            },
                            onOpenNotificationSettings = { openUpdateNotificationSettings(context) },
                        ),
                        presentation = UpdateBannerPresentation(
                            actionFocusRequester = bannerActionFocusRequester,
                            actionsFocusRequester = bannerActionsFocusRequester,
                            showNotificationPermissionHint = showNotificationPermissionHint,
                            dragKey = currentKey,
                        ),
                    )
                }
            }
        }
    }
}

/**
 * 全局横幅可见性纯规则：有横幅状态且当前不在播放页时可见。
 * 播放页承载全屏视频画面，横幅不得叠加其上遮挡画面或拦截点击。
 */
internal fun resolveGlobalBannerVisible(
    route: String?,
    kind: UpdateGlobalBannerKind?,
): Boolean {
    if (kind == null) return false
    if (route == Routes.PLAYER || route?.startsWith("player/") == true) return false
    return true
}

/** 全局横幅可见性：横幅类型与路由允许、当前不在设置软件更新页内，且当前横幅键未被滑动收起。 */
internal fun isUpdateBannerVisible(
    route: String?,
    kind: UpdateGlobalBannerKind?,
    currentKey: String?,
    dismissedKey: String?,
    suppressOnUpdatesPage: Boolean = false,
): Boolean = !suppressOnUpdatesPage &&
    resolveGlobalBannerVisible(route, kind) &&
    currentKey != null &&
    dismissedKey != currentKey

/** 横幅是否应启动无操作自动收起计时：仅当前横幅可见且用户尚未操作本次横幅键时启动。 */
internal fun shouldStartUpdateBannerAutoDismiss(
    visible: Boolean,
    currentKey: String?,
    userInteractedKey: String?,
): Boolean = visible && currentKey != null && userInteractedKey != currentKey

/** 横幅滑动位移限制：横向自由跟手，纵向只允许上滑（下滑位移归零）。 */
internal fun clampUpdateBannerDrag(current: Offset, delta: Offset): Offset = Offset(
    x = current.x + delta.x,
    y = (current.y + delta.y).coerceAtMost(0f),
)

/**
 * 判定横幅滑动是否达到收起阈值：左、右、上三个方向越过阈值收起；
 * 下滑永远不收起；阈值非正或位移非法时不收起。
 */
internal fun shouldDismissUpdateBannerBySwipe(offset: Offset, thresholdPx: Float): Boolean {
    if (!thresholdPx.isFinite() || thresholdPx <= 0f) return false
    if (!offset.x.isFinite() || !offset.y.isFinite()) return false
    return if (abs(offset.x) >= abs(offset.y)) {
        abs(offset.x) >= thresholdPx
    } else {
        -offset.y >= thresholdPx
    }
}

/** 横幅滑出目标位移：横向朝滑动方向飞出，纵向向上飞出，附 1px 余量确保完全移出卡片。 */
internal fun updateBannerFlyOutTarget(offset: Offset, bannerSize: IntSize, horizontal: Boolean): Offset {
    if (horizontal) {
        val direction = if (offset.x >= 0f) 1f else -1f
        val width = bannerSize.width.toFloat().coerceAtLeast(abs(offset.x))
        return Offset(direction * (width + abs(offset.x) + 1f), offset.y)
    }
    val height = bannerSize.height.toFloat().coerceAtLeast(abs(offset.y))
    return Offset(offset.x, -(height + abs(offset.y) + 1f))
}

/** 全局横幅需避让的当前路由顶栏结构：搜索含输入框、目录含副标题顶栏与第二操作行、标签含副标题顶栏。 */
internal enum class UpdateBannerRouteChrome {
    SEARCH,
    FOLDER,
    SUBTITLED,
    DEFAULT,
}

internal fun updateBannerRouteChrome(route: String?): UpdateBannerRouteChrome = when {
    route == Routes.SEARCH -> UpdateBannerRouteChrome.SEARCH
    route == Routes.FOLDER || route?.startsWith("folder/") == true -> UpdateBannerRouteChrome.FOLDER
    route == Routes.TAGS -> UpdateBannerRouteChrome.SUBTITLED
    else -> UpdateBannerRouteChrome.DEFAULT
}

/**
 * 搜索页输入框总高度：上下容器内边距加输入框高度。
 * 输入框高度取字段最小高度与「上下字段内边距 + (标签行高 + 输入行高) × 字体倍率」两者较大值，
 * 保证 2.0× 字号下标签与输入双行撑高后横幅仍低于输入框底部。
 */
internal fun updateBannerSearchInputHeight(
    fieldMinHeight: Dp,
    fontScale: Float,
    labelLineHeight: Dp,
    inputLineHeight: Dp,
    fieldVerticalPadding: Dp,
    containerVerticalPadding: Dp,
): Dp {
    val safeFontScale = if (fontScale.isFinite()) fontScale.coerceAtLeast(1f) else 1f
    val textHeight = (labelLineHeight + inputLineHeight) * safeFontScale
    val fieldHeight = maxOf(fieldMinHeight, textHeight + fieldVerticalPadding * 2)
    return fieldHeight + containerVerticalPadding * 2
}

/** 目录页第二操作行高度：图标按钮触达尺寸加底部 s4 内边距。 */
internal fun updateBannerFolderActionRowHeight(iconButtonSize: Dp, bottomGap: Dp): Dp = iconButtonSize + bottomGap

/**
 * 横幅相对状态栏安全区顶部的偏移：按当前路由顶栏实际结构叠加。
 * 目录路由额外叠加 FolderScreen 经 AppTopBarObstruction 写入的动态遮挡高度
 * （搜索输入框展开或多选操作栏可见时），负值按 0 处理且非目录路由忽略。
 * TV 顶部过扫描已由外层 appTopSafeInsets() 提供一次，此处不再叠加避免双倍下移。
 */
internal fun updateBannerTopOffset(
    route: String?,
    normalTopBarHeight: Dp,
    subtitledTopBarHeight: Dp,
    searchInputHeight: Dp,
    folderActionRowHeight: Dp,
    folderObstructionHeight: Dp = Spacing.none,
): Dp {
    val chrome = updateBannerRouteChrome(route)
    val chromeOffset = when (chrome) {
        UpdateBannerRouteChrome.SEARCH -> normalTopBarHeight + searchInputHeight
        UpdateBannerRouteChrome.FOLDER -> subtitledTopBarHeight + folderActionRowHeight
        UpdateBannerRouteChrome.SUBTITLED -> subtitledTopBarHeight
        UpdateBannerRouteChrome.DEFAULT -> normalTopBarHeight
    }
    val obstruction = if (chrome == UpdateBannerRouteChrome.FOLDER) {
        folderObstructionHeight.coerceAtLeast(Spacing.none)
    } else {
        Spacing.none
    }
    return chromeOffset + obstruction
}

/**
 * 判断当前是否处于「已取消自动下载」的待重新下载状态：
 * 已有可用新版本但未在检查/下载/等待 Wi-Fi、无错误且未忽略。
 */
internal fun isCancelledDownloadOffer(state: UpdateUiState): Boolean {
    val available = state.availableVersionName ?: return false
    return !state.offlineMode &&
        state.readyVersionName == null &&
        !state.checking &&
        !state.downloading &&
        !state.waitingForWifi &&
        !state.hasError &&
        state.skippedVersion != available
}

/**
 * 设置卡是否存在可聚焦操作按钮：与 UpdateSettingsCard 分支一一对应，
 * 离线模式提供「去关闭离线模式」入口，仅检查中且无其他操作时返回 false，供设置页 Updates 子页判定恢复重聚焦。
 */
internal fun updateSettingsCardHasFocusableAction(state: UpdateUiState): Boolean {
    if (state.offlineMode) return true
    if (isSkippedUpdate(state)) return true
    if (state.readyVersionName != null) return true
    if (state.hasError && state.availableVersionName != null) return true
    if (state.waitingForWifi) return true
    if (canCancelAutoDownload(state)) return true
    if (isCancelledDownloadOffer(state)) return true
    val busy = state.checking || state.downloading || state.waitingForWifi
    return !busy
}

/** 观察更新管理器状态；null 管理器返回 null，供设置页判定更新卡可聚焦性。 */
@Composable
internal fun rememberUpdateUiState(updateManager: UpdateManager?): UpdateUiState? {
    val stateFlow: Flow<UpdateUiState?> = remember(updateManager) {
        updateManager?.state ?: flowOf(null)
    }
    return stateFlow.collectAsStateWithLifecycle(initialValue = null).value
}

private fun hasUpdateNotificationPermission(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
    PackageManager.PERMISSION_GRANTED

/** 观察 Android 13+ 通知权限授权状态并在宿主回到前台时刷新。 */
@Composable
internal fun rememberUpdateNotificationPermissionGranted(context: Context): Boolean {
    var granted by remember(context) { mutableStateOf(hasUpdateNotificationPermission(context)) }
    LifecycleResumeEffect(context) {
        granted = hasUpdateNotificationPermission(context)
        onPauseOrDispose {}
    }
    return granted
}

/** 打开系统通知设置并复用应用内主动启动守卫；失败时回退到应用详情设置。 */
private fun openUpdateNotificationSettings(context: Context) {
    val appContext = context.applicationContext
    val notificationIntent = markAppInitiatedExternalIntent(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, appContext.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
    val opened = launchAppInitiatedExternalActivity(suppressPause = false) {
        appContext.startActivity(notificationIntent)
    }
    if (opened) return
    val fallbackIntent = markAppInitiatedExternalIntent(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${appContext.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
    val fallbackOpened = launchAppInitiatedExternalActivity(suppressPause = false) {
        appContext.startActivity(fallbackIntent)
    }
    if (!fallbackOpened) {
        PipModeState.clearAppInitiatedActivityLaunch()
    }
}

internal fun bannerKey(kind: UpdateGlobalBannerKind, state: UpdateUiState): String {
    val version = state.readyVersionName ?: state.availableVersionName.orEmpty()
    return when (kind) {
        UpdateGlobalBannerKind.ERROR ->
            "$kind:$version:${state.errorKind}:${state.errorDetail}"
        else -> "$kind:$version"
    }
}

private data class UpdateBannerAction(
    val label: String,
    val onClick: () -> Unit,
    val needsInstallPermission: Boolean,
)

private fun updateBannerIcon(kind: UpdateGlobalBannerKind): ImageVector = when (kind) {
    UpdateGlobalBannerKind.ERROR -> AppIcons.WarningAmber
    UpdateGlobalBannerKind.READY_SUSPENDED -> AppIcons.CheckCircle
    else -> AppIcons.FileDownload
}

@Composable
private fun updateBannerMessage(
    kind: UpdateGlobalBannerKind,
    version: String,
    state: UpdateUiState,
    readyNeedsPermission: Boolean,
    readyPermissionMessage: String,
): String = when (kind) {
    UpdateGlobalBannerKind.FOUND -> if (isCancelledDownloadOffer(state)) {
        stringResource(R.string.update_banner_download_cancelled, version)
    } else {
        stringResource(R.string.update_banner_found, version)
    }
    UpdateGlobalBannerKind.DOWNLOADING ->
        stringResource(R.string.update_banner_downloading, version)
    UpdateGlobalBannerKind.WAITING_WIFI ->
        stringResource(R.string.update_banner_waiting_wifi_title, version)
    UpdateGlobalBannerKind.ERROR -> {
        val errorText = localizedUpdateError(state)
            ?: stringResource(R.string.update_error_download_failed)
        if (readyNeedsPermission) {
            stringResource(
                R.string.update_banner_error_with_ready_permission_format,
                errorText,
                readyPermissionMessage,
            )
        } else {
            errorText
        }
    }
    UpdateGlobalBannerKind.READY_SUSPENDED -> if (readyNeedsPermission) {
        readyPermissionMessage
    } else {
        stringResource(R.string.update_banner_ready, version)
    }
}

internal data class UpdateBannerCallbacks(
    val onRetry: () -> Unit,
    val onInstall: () -> Unit,
    val onDownloadOnMobile: () -> Unit,
    val onCancelAutoDownload: () -> Unit,
    val onDismiss: () -> Unit,
    val onOpenNotificationSettings: () -> Unit = {},
)

internal data class UpdateBannerPresentation(
    val actionFocusRequester: FocusRequester? = null,
    val actionsFocusRequester: FocusRequester? = null,
    val showNotificationPermissionHint: Boolean = false,
    val dragKey: String? = null,
)

@Composable
private fun updateBannerAction(
    kind: UpdateGlobalBannerKind,
    state: UpdateUiState,
    readyNeedsPermission: Boolean,
    readyWithError: Boolean,
    callbacks: UpdateBannerCallbacks,
): UpdateBannerAction? {
    val label: String
    val onClick: () -> Unit
    val needsPermission: Boolean
    when (kind) {
        UpdateGlobalBannerKind.ERROR -> if (readyWithError) {
            label = stringResource(
                if (readyNeedsPermission) R.string.update_open_install_permission else R.string.update_now,
            )
            onClick = callbacks.onInstall
            needsPermission = readyNeedsPermission
        } else {
            label = stringResource(
                if (state.availableVersionName == null || isCheckErrorKind(state.errorKind)) {
                    R.string.update_retry_check
                } else {
                    R.string.update_retry_download
                },
            )
            onClick = callbacks.onRetry
            needsPermission = false
        }
        UpdateGlobalBannerKind.READY_SUSPENDED -> {
            label = stringResource(
                if (readyNeedsPermission) R.string.update_open_install_permission else R.string.update_now,
            )
            onClick = callbacks.onInstall
            needsPermission = readyNeedsPermission
        }
        UpdateGlobalBannerKind.WAITING_WIFI -> {
            label = stringResource(R.string.update_download_on_mobile)
            onClick = callbacks.onDownloadOnMobile
            needsPermission = false
        }
        UpdateGlobalBannerKind.FOUND -> if (isCancelledDownloadOffer(state)) {
            label = stringResource(R.string.update_redownload)
            onClick = callbacks.onRetry
            needsPermission = false
        } else {
            return null
        }
        UpdateGlobalBannerKind.DOWNLOADING -> return null
    }
    return UpdateBannerAction(label = label, onClick = onClick, needsInstallPermission = needsPermission)
}

@Composable
private fun UpdateBannerProgressRow(
    progress: Float?,
    progressPercentText: String?,
) {
    val progressDescription = stringResource(R.string.update_download_progress_description)
    val progressState = progressPercentText.orEmpty()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.s8),
    ) {
        AppLinearProgress(
            fraction = progress ?: 0f,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = progressDescription
                    stateDescription = progressState
                },
        )
        if (progressPercentText != null) {
            Spacer(Modifier.height(Spacing.s4))
            Text(
                text = progressPercentText,
                style = AppTextStyles.caption.tabular(),
                color = appColors.textSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun UpdateBannerActions(view: UpdateBannerViewState) {
    val action = view.action
    if (action == null && !view.showCancelDownload) return
    val installPermissionStateDescription = stringResource(R.string.update_install_permission_state)
    Spacer(Modifier.height(Spacing.s12))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (view.actionsFocusRequester != null) {
                    Modifier.initialFocusGroup(view.actionsFocusRequester)
                } else {
                    Modifier
                },
            ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
    ) {
        if (action != null) {
            AppButton(
                text = action.label,
                onClick = action.onClick,
                variant = AppButtonVariant.Primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (view.actionFocusRequester != null) {
                            Modifier.focusReturnAnchor(view.actionFocusRequester)
                        } else {
                            Modifier
                        },
                    )
                    .semantics {
                        if (action.needsInstallPermission) {
                            stateDescription = installPermissionStateDescription
                        }
                    },
            )
        }
        if (view.showCancelDownload) {
            AppButton(
                text = view.cancelDownloadLabel,
                onClick = view.onCancelAutoDownload,
                variant = AppButtonVariant.Secondary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private data class UpdateBannerViewState(
    val kind: UpdateGlobalBannerKind,
    val message: String,
    val action: UpdateBannerAction?,
    val progress: Float?,
    val progressPercentText: String?,
    val actionFocusRequester: FocusRequester?,
    val actionsFocusRequester: FocusRequester?,
    val showNotificationPermissionHint: Boolean,
    val showCancelDownload: Boolean,
    val cancelDownloadLabel: String,
    val onOpenNotificationSettings: () -> Unit,
    val onCancelAutoDownload: () -> Unit,
    val onDismiss: () -> Unit,
)

@Composable
private fun UpdateBannerTextColumn(
    view: UpdateBannerViewState,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = view.message,
            style = AppTextStyles.item,
            color = if (view.kind == UpdateGlobalBannerKind.ERROR) {
                appColors.textSecondary
            } else {
                appColors.textPrimary
            },
            modifier = Modifier
                .padding(top = Spacing.s4)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (view.kind == UpdateGlobalBannerKind.WAITING_WIFI) {
            Text(
                text = stringResource(R.string.update_banner_waiting_wifi_subtitle),
                style = AppTextStyles.caption,
                color = appColors.textSecondary,
                modifier = Modifier.padding(top = Spacing.s4),
            )
        }
        if (view.showNotificationPermissionHint) {
            Text(
                text = stringResource(R.string.update_notification_permission_message),
                style = AppTextStyles.caption,
                color = appColors.textSecondary,
                modifier = Modifier.padding(top = Spacing.s4),
            )
        }
    }
}

@Composable
private fun rememberUpdateBannerSwipeModifier(
    dragKey: String?,
    bannerSize: IntSize,
    onMeasured: (IntSize) -> Unit,
    onSwipeDismiss: () -> Unit,
): Modifier {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissThresholdPx = remember(density) { with(density) { AppComponentTokens.TouchTarget.toPx() } }
    var dragOffset by remember(dragKey) { mutableStateOf(Offset.Zero) }
    val settleJob = remember(dragKey) { SettleJobHolder() }
    val latestSwipeDismiss = rememberUpdatedState(onSwipeDismiss)
    return Modifier
        .onSizeChanged(onMeasured)
        .offset { IntOffset(dragOffset.x.roundToInt(), dragOffset.y.roundToInt()) }
        .pointerInput(dragKey, bannerSize, dismissThresholdPx) {
            detectDragGestures(
                onDragStart = {
                    settleJob.job?.cancel()
                    settleJob.job = null
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    dragOffset = clampUpdateBannerDrag(dragOffset, dragAmount)
                },
                onDragEnd = {
                    val released = dragOffset
                    val horizontal = abs(released.x) >= abs(released.y)
                    val passed = shouldDismissUpdateBannerBySwipe(released, dismissThresholdPx)
                    val target = if (passed) {
                        updateBannerFlyOutTarget(released, bannerSize, horizontal)
                    } else {
                        Offset.Zero
                    }
                    val spec = if (passed) Motion.shortSpring<Offset>() else Motion.microSpring<Offset>()
                    settleJob.job = scope.launch {
                        animateBannerOffset(released, target, spec) { value -> dragOffset = value }
                        if (passed) latestSwipeDismiss.value()
                    }
                },
                onDragCancel = {
                    val released = dragOffset
                    settleJob.job = scope.launch {
                        animateBannerOffset(released, Offset.Zero, Motion.microSpring<Offset>()) { value ->
                            dragOffset = value
                        }
                    }
                },
            )
        }
}

@Composable
private fun UpdateBannerCard(
    view: UpdateBannerViewState,
    dragKey: String?,
    onSwipeDismiss: () -> Unit,
) {
    var bannerSize by remember { mutableStateOf(IntSize.Zero) }
    val swipeModifier = rememberUpdateBannerSwipeModifier(
        dragKey = dragKey,
        bannerSize = bannerSize,
        onMeasured = { bannerSize = it },
        onSwipeDismiss = onSwipeDismiss,
    )
    val dismissLabel = stringResource(R.string.update_banner_dismiss)
    val cardShape = RoundedCornerShape(AppRadii.card)
    Surface(
        shape = cardShape,
        color = appDesignPalette.surface,
        modifier = Modifier
            .widthIn(max = AppLayout.bannerMaxWidth)
            .fillMaxWidth()
            .then(swipeModifier)
            .border(
                AppComponentTokens.HairlineWidth,
                appDesignPalette.updateBannerBorder,
                cardShape,
            )
            .testTag(UPDATE_BANNER_CARD_TAG),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = AppLayout.screenHorizontal,
                    end = AppLayout.screenHorizontal,
                    top = Spacing.s8,
                    bottom = AppSpacing.cardPadding,
                ),
        ) {
            UpdateBannerHeaderRow(view = view, dismissLabel = dismissLabel)
            UpdateBannerExtras(view = view)
        }
    }
}

@Composable
private fun UpdateBannerHeaderRow(
    view: UpdateBannerViewState,
    dismissLabel: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = updateBannerIcon(view.kind),
            contentDescription = null,
            tint = appColors.textSecondary,
            modifier = Modifier
                .padding(top = Spacing.s4, end = Spacing.s8)
                .size(AppIconSize.s20),
        )
        UpdateBannerTextColumn(view = view, modifier = Modifier.weight(1f))
        AppIconButton(
            icon = AppIcons.Close,
            hint = dismissLabel,
            onClick = view.onDismiss,
            options = AppIconButtonOptions(),
        )
    }
}

@Composable
private fun UpdateBannerExtras(view: UpdateBannerViewState) {
    if (view.showNotificationPermissionHint) {
        Spacer(Modifier.height(Spacing.s8))
        AppButton(
            text = stringResource(R.string.update_notification_permission_action),
            onClick = view.onOpenNotificationSettings,
            variant = AppButtonVariant.Secondary,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (view.kind == UpdateGlobalBannerKind.DOWNLOADING) {
        UpdateBannerProgressRow(
            progress = view.progress,
            progressPercentText = view.progressPercentText,
        )
    }
    UpdateBannerActions(view = view)
}

/** 非快照可变持有器：仅保存横幅滑出/归位的挂起任务。 */
private class SettleJobHolder {
    var job: Job? = null
}

private suspend fun animateBannerOffset(
    initial: Offset,
    target: Offset,
    spec: SpringSpec<Offset>,
    onValue: (Offset) -> Unit,
) {
    animate(
        typeConverter = Offset.VectorConverter,
        initialValue = initial,
        targetValue = target,
        animationSpec = spec,
        block = { value, _ -> onValue(value) },
    )
}

@Composable
internal fun UpdateStatusBanner(
    kind: UpdateGlobalBannerKind,
    state: UpdateUiState,
    callbacks: UpdateBannerCallbacks,
    presentation: UpdateBannerPresentation = UpdateBannerPresentation(),
) {
    val version = state.readyVersionName ?: state.availableVersionName.orEmpty()
    val progress = state.downloadProgress?.coerceIn(0f, 1f)
    val progressPercentText = if (kind == UpdateGlobalBannerKind.DOWNLOADING && progress != null) {
        stringResource(
            R.string.update_downloaded_percent,
            (progress * 100f).roundToInt().coerceIn(0, 100),
        )
    } else {
        null
    }
    val readyWithError = kind == UpdateGlobalBannerKind.ERROR && state.readyVersionName != null
    val readyNeedsPermission = readyUpdateNeedsInstallPermission(state)
    val readyPermissionMessage = stringResource(R.string.update_banner_ready_permission, version)
    val showCancelDownload = kind == UpdateGlobalBannerKind.WAITING_WIFI ||
        kind == UpdateGlobalBannerKind.DOWNLOADING
    val view = UpdateBannerViewState(
        kind = kind,
        message = updateBannerMessage(kind, version, state, readyNeedsPermission, readyPermissionMessage),
        action = updateBannerAction(
            kind = kind,
            state = state,
            readyNeedsPermission = readyNeedsPermission,
            readyWithError = readyWithError,
            callbacks = callbacks,
        ),
        progress = progress,
        progressPercentText = progressPercentText,
        actionFocusRequester = presentation.actionFocusRequester,
        actionsFocusRequester = presentation.actionsFocusRequester,
        showNotificationPermissionHint = presentation.showNotificationPermissionHint,
        showCancelDownload = showCancelDownload,
        cancelDownloadLabel = stringResource(cancelDownloadLabelRes(state)),
        onOpenNotificationSettings = callbacks.onOpenNotificationSettings,
        onCancelAutoDownload = callbacks.onCancelAutoDownload,
        onDismiss = callbacks.onDismiss,
    )
    UpdateBannerCard(
        view = view,
        dragKey = presentation.dragKey,
        onSwipeDismiss = callbacks.onDismiss,
    )
}

private data class UpdateSettingsCardFocus(
    val actionFocusRequester: FocusRequester,
    val statusFocusRequester: FocusRequester,
    val statusFocusRing: Modifier,
    val statusFocusableModifier: Modifier,
    val onCardFocusChanged: (Boolean) -> Unit,
)

@Composable
private fun rememberUpdateSettingsCardFocus(
    actionFocusable: Boolean,
    statusFocusableWhenDisabled: Boolean,
): UpdateSettingsCardFocus {
    val actionFocusRequester = remember { FocusRequester() }
    val statusFocusRequester = remember { FocusRequester() }
    var cardHasFocus by remember { mutableStateOf(false) }
    var previousActionFocusable by remember { mutableStateOf(actionFocusable) }
    LaunchedEffect(actionFocusable) {
        val focusTargetChanged = actionFocusable != previousActionFocusable
        if (focusTargetChanged && cardHasFocus) {
            withFrameNanos { }
            val target = if (actionFocusable) actionFocusRequester else statusFocusRequester
            runCatching { target.requestFocus() }
        }
        previousActionFocusable = actionFocusable
    }
    val statusFocusInteractionSource = remember { MutableInteractionSource() }
    val statusFocusEnabled = !actionFocusable && statusFocusableWhenDisabled
    val statusFocusRing = if (statusFocusEnabled) {
        Modifier.appFocusRing(interactionSource = statusFocusInteractionSource)
    } else {
        Modifier
    }
    val statusFocusableModifier = if (statusFocusEnabled) {
        Modifier
            .focusRequester(statusFocusRequester)
            .focusable(interactionSource = statusFocusInteractionSource)
    } else {
        Modifier
    }
    val onCardFocusChanged: (Boolean) -> Unit = { hasFocus ->
        if (hasFocus) {
            cardHasFocus = true
        } else if (actionFocusable == previousActionFocusable) {
            cardHasFocus = false
        }
    }
    return UpdateSettingsCardFocus(
        actionFocusRequester = actionFocusRequester,
        statusFocusRequester = statusFocusRequester,
        statusFocusRing = statusFocusRing,
        statusFocusableModifier = statusFocusableModifier,
        onCardFocusChanged = onCardFocusChanged,
    )
}

@Composable
private fun rememberUpdateNotificationGuideVisible(
    enabled: Boolean,
    offlineMode: Boolean,
    context: Context,
): Boolean {
    val notificationPermissionGranted = rememberUpdateNotificationPermissionGranted(context)
    return enabled &&
        !offlineMode &&
        shouldShowUpdateNotificationPermissionGuide(
            sdkInt = Build.VERSION.SDK_INT,
            hasPermission = notificationPermissionGranted,
        )
}

private data class UpdateSettingsActionCallbacks(
    val cancelDownloadLabel: String,
    val onDownloadOnMobile: () -> Unit,
    val onRetry: () -> Unit,
    val mobileDownloadTriggerRequester: FocusRequester,
    val retryTriggerRequester: FocusRequester,
)

@Composable
private fun UpdateSettingsConfirmFocusReturn(
    confirmMobileDownload: Boolean,
    confirmMobileRetry: Boolean,
    focus: UpdateSettingsCardFocus,
    mobileDownloadTriggerRequester: FocusRequester,
    retryTriggerRequester: FocusRequester,
) {
    rememberFocusReturnOnDismiss(
        visible = confirmMobileDownload,
        restoreRequester = mobileDownloadTriggerRequester,
        fallbackRequester = focus.actionFocusRequester,
        allowMoveFocusFallback = false,
    )
    rememberFocusReturnOnDismiss(
        visible = confirmMobileRetry,
        restoreRequester = retryTriggerRequester,
        fallbackRequester = focus.actionFocusRequester,
        allowMoveFocusFallback = false,
    )
}

@Composable
private fun UpdateSettingsCardSurface(
    contentPadding: Dp,
    onFocusChanged: (Boolean) -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focusState ->
                onFocusChanged(focusState.hasFocus)
            },
    ) {
        AppCardContainer(padding = contentPadding, content = content)
    }
}

@Composable
fun UpdateSettingsCard(
    updateManager: UpdateManager?,
    statusFocusableWhenDisabled: Boolean = true,
    showNotificationPermissionGuide: Boolean = true,
    contentPadding: Dp = AppSpacing.cardPadding,
) {
    if (updateManager == null) return
    DisposableEffect(updateManager) {
        onDispose { updateManager.clearTransientError() }
    }
    val state by updateManager.state.collectAsStateWithLifecycle()
    val settingsRepository = LocalAppSettingsRepository.current
    val context = LocalContext.current
    val showNotificationGuide = rememberUpdateNotificationGuideVisible(
        enabled = showNotificationPermissionGuide,
        offlineMode = state.offlineMode,
        context = context,
    )
    val actionFocusable = updateSettingsCardHasFocusableAction(state)
    val focus = rememberUpdateSettingsCardFocus(actionFocusable, statusFocusableWhenDisabled)
    var confirmMobileDownload by rememberSaveable { mutableStateOf(false) }
    var confirmMobileRetry by rememberSaveable { mutableStateOf(false) }
    val cancelDownloadLabel = stringResource(cancelDownloadLabelRes(state))
    val mobileDownloadTriggerRequester = remember { FocusRequester() }
    val retryTriggerRequester = remember { FocusRequester() }
    UpdateSettingsConfirmFocusReturn(
        confirmMobileDownload = confirmMobileDownload,
        confirmMobileRetry = confirmMobileRetry,
        focus = focus,
        mobileDownloadTriggerRequester = mobileDownloadTriggerRequester,
        retryTriggerRequester = retryTriggerRequester,
    )
    val versionName = state.availableVersionName.orEmpty()
    UpdateSettingsConfirmDialogs(
        versionName = versionName,
        mobileDownload = UpdateSettingsMobileConfirm(confirmMobileDownload, {
            confirmMobileDownload = false
            updateManager.downloadOnCurrentNetwork()
        }, { confirmMobileDownload = false }),
        mobileRetry = UpdateSettingsMobileConfirm(confirmMobileRetry, {
            confirmMobileRetry = false
            updateManager.retryDownload(requireUnmetered = false)
        }, { confirmMobileRetry = false }),
    )
    val actionCallbacks = UpdateSettingsActionCallbacks(
        cancelDownloadLabel = cancelDownloadLabel,
        onDownloadOnMobile = { confirmMobileDownload = true },
        onRetry = updateRetryRequest(updateManager) { confirmMobileRetry = true },
        mobileDownloadTriggerRequester = mobileDownloadTriggerRequester,
        retryTriggerRequester = retryTriggerRequester,
    )
    val announceStatus = shouldAnnounceUpdateStatusInCard(state)
    UpdateSettingsCardSurface(contentPadding, focus.onCardFocusChanged) {
        UpdateSettingsStatusSection(state, focus, announceStatus)
        if (showNotificationGuide) UpdateSettingsNotificationGuideSection(context)
        UpdateSettingsDownloadProgressSection(state)
        Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
        UpdateSettingsActionSection(state, updateManager, settingsRepository, focus, actionCallbacks)
    }
}

private fun updateRetryRequest(
    updateManager: UpdateManager,
    onConfirmMobileData: () -> Unit,
): () -> Unit = {
    when (
        resolveUpdateRetryNetworkAction(
            hasNetworkConnection = updateManager.hasNetworkConnection(),
            onUnmeteredNetwork = updateManager.isOnUnmeteredNetwork(),
        )
    ) {
        UpdateRetryNetworkAction.START_NOW -> updateManager.retryDownload()
        UpdateRetryNetworkAction.CONFIRM_MOBILE_DATA -> onConfirmMobileData()
        UpdateRetryNetworkAction.NETWORK_UNAVAILABLE -> updateManager.retryDownload()
    }
}

private data class UpdateSettingsMobileConfirm(
    val visible: Boolean,
    val onConfirm: () -> Unit,
    val onDismiss: () -> Unit,
)

@Composable
private fun UpdateSettingsConfirmDialogs(
    versionName: String,
    mobileDownload: UpdateSettingsMobileConfirm,
    mobileRetry: UpdateSettingsMobileConfirm,
) {
    UpdateSettingsConfirmDialog(versionName, mobileDownload)
    UpdateSettingsConfirmDialog(versionName, mobileRetry)
}

@Composable
private fun UpdateSettingsConfirmDialog(
    versionName: String,
    confirm: UpdateSettingsMobileConfirm,
) {
    if (!confirm.visible) return
    MobileDownloadConfirmSheet(
        versionName = versionName,
        onConfirm = confirm.onConfirm,
        onDismiss = confirm.onDismiss,
    )
}

@Composable
private fun UpdateSettingsStatusSection(
    state: UpdateUiState,
    focus: UpdateSettingsCardFocus,
    announceStatus: Boolean,
) {
    Text(
        text = stringResource(R.string.update_current_version, state.currentVersionName),
        style = MaterialTheme.typography.titleSmall,
        color = appColors.textPrimary,
    )
    Spacer(Modifier.height(AppSpacing.tightGap))
    Text(
        text = updateStatusText(state),
        style = MaterialTheme.typography.bodySmall,
        color = if (state.hasError) {
            appColors.textSecondary
        } else {
            appColors.textTertiary
        },
        modifier = Modifier
            .fillMaxWidth()
            .then(focus.statusFocusRing)
            .then(focus.statusFocusableModifier)
            .then(
                if (announceStatus) {
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                } else {
                    Modifier
                },
            ),
    )
    if (readyUpdateNeedsInstallPermission(state)) {
        Spacer(Modifier.height(AppSpacing.tightGap))
        Text(
            text = stringResource(R.string.update_settings_install_permission_hint),
            style = MaterialTheme.typography.bodySmall,
            color = appColors.textSecondary,
        )
    }
}

@Composable
private fun UpdateSettingsNotificationGuideSection(context: Context) {
    Spacer(Modifier.height(AppSpacing.tightGap))
    Text(
        text = stringResource(R.string.update_notification_permission_title),
        style = MaterialTheme.typography.titleSmall,
        color = appColors.textPrimary,
    )
    Spacer(Modifier.height(Spacing.s4))
    Text(
        text = stringResource(R.string.update_notification_permission_message),
        style = MaterialTheme.typography.bodySmall,
        color = appColors.textSecondary,
    )
    Spacer(Modifier.height(AppSpacing.tightGap))
    AppSecondaryButton(
        text = stringResource(R.string.update_notification_permission_action),
        onClick = { openUpdateNotificationSettings(context) },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun UpdateSettingsDownloadProgressSection(state: UpdateUiState) {
    val downloadProgress = state.downloadProgress
    if (!state.downloading || downloadProgress == null) return
    val clampedProgress = downloadProgress.coerceIn(0f, 1f)
    val percent = (clampedProgress * 100f).roundToInt().coerceIn(0, 100)
    val progressDescription = stringResource(R.string.update_download_progress_description)
    val progressPercentText = stringResource(R.string.update_downloaded_percent, percent)
    Spacer(Modifier.height(AppSpacing.tightGap))
    AppLinearProgress(
        progress = clampedProgress,
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = progressDescription
                stateDescription = progressPercentText
            },
    )
    Spacer(Modifier.height(AppSpacing.tightGap))
    Text(
        text = progressPercentText,
        style = MaterialTheme.typography.labelSmall.tabular(),
        color = appColors.textTertiary,
    )
}

@Composable
private fun UpdateSettingsActionSection(
    state: UpdateUiState,
    updateManager: UpdateManager,
    settingsRepository: AppSettingsRepository,
    focus: UpdateSettingsCardFocus,
    callbacks: UpdateSettingsActionCallbacks,
) {
    val skippedCurrent = isSkippedUpdate(state)
    val readyVersion = state.readyVersionName
    val installPermissionDescription = stringResource(R.string.update_install_permission_state)
    val actionFocusRequester = focus.actionFocusRequester
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .initialFocusGroup(actionFocusRequester),
    ) {
        if (skippedCurrent) {
            UpdateSettingsSecondaryAction(stringResource(R.string.update_unskip_version), updateManager::manualCheck)
        } else if (readyVersion != null) {
            UpdateSettingsReadyAction(state, readyVersion, installPermissionDescription, updateManager::startInstall)
        } else if (state.offlineMode) {
            UpdateSettingsOfflineAction(settingsRepository, updateManager)
        } else if (state.hasError && state.availableVersionName != null && !isCheckErrorKind(state.errorKind)) {
            UpdateSettingsRetryAction(
                stringResource(R.string.update_retry_download),
                callbacks.onRetry,
                callbacks.retryTriggerRequester,
            )
        } else if (state.waitingForWifi) {
            UpdateSettingsWaitingWifiAction(
                cancelDownloadLabel = callbacks.cancelDownloadLabel,
                onDownloadOnMobile = callbacks.onDownloadOnMobile,
                onCancelAutoDownload = updateManager::cancelWaitingDownload,
                mobileDownloadTriggerRequester = callbacks.mobileDownloadTriggerRequester,
            )
        } else if (canCancelAutoDownload(state)) {
            UpdateSettingsSecondaryAction(callbacks.cancelDownloadLabel, updateManager::cancelWaitingDownload)
        } else if (isCancelledDownloadOffer(state)) {
            UpdateSettingsRetryAction(
                stringResource(R.string.update_redownload),
                callbacks.onRetry,
                callbacks.retryTriggerRequester,
            )
        } else {
            UpdateSettingsCheckUpdatesAction(state, updateManager::manualCheck)
        }
    }
}

@Composable
private fun UpdateSettingsSecondaryAction(text: String, onClick: () -> Unit) {
    AppSecondaryButton(
        text = text,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun UpdateSettingsReadyAction(
    state: UpdateUiState,
    readyVersion: String,
    installPermissionDescription: String,
    onInstall: () -> Unit,
) {
    val needsPermission = readyUpdateNeedsInstallPermission(state)
    AppPrimaryButton(
        text = if (needsPermission) {
            stringResource(R.string.update_open_install_permission)
        } else {
            stringResource(R.string.update_now_to_version, readyVersion)
        },
        onClick = onInstall,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (needsPermission) {
                    Modifier.semantics { stateDescription = installPermissionDescription }
                } else {
                    Modifier
                },
            ),
    )
}

@Composable
private fun UpdateSettingsOfflineAction(
    settingsRepository: AppSettingsRepository,
    updateManager: UpdateManager,
) {
    Text(
        text = stringResource(R.string.update_offline_mode_effect),
        style = MaterialTheme.typography.bodySmall,
        color = appColors.textSecondary,
    )
    Spacer(Modifier.height(AppSpacing.tightGap))
    AppSecondaryButton(
        text = stringResource(R.string.update_disable_offline_mode),
        onClick = {
            settingsRepository.setOfflineMode(false)
            updateManager.setOfflineMode(false)
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun UpdateSettingsRetryAction(
    text: String,
    onRetry: () -> Unit,
    retryTriggerRequester: FocusRequester,
) {
    AppPrimaryButton(
        text = text,
        onClick = onRetry,
        modifier = Modifier
            .fillMaxWidth()
            .focusReturnAnchor(retryTriggerRequester),
    )
}

@Composable
private fun UpdateSettingsWaitingWifiAction(
    cancelDownloadLabel: String,
    onDownloadOnMobile: () -> Unit,
    onCancelAutoDownload: () -> Unit,
    mobileDownloadTriggerRequester: FocusRequester,
) {
    Text(
        text = stringResource(R.string.update_waiting_for_wifi_status),
        style = MaterialTheme.typography.bodySmall,
        color = appColors.textSecondary,
    )
    Spacer(Modifier.height(AppSpacing.controlGap))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppPrimaryButton(
            text = stringResource(R.string.update_download_on_mobile),
            onClick = onDownloadOnMobile,
            modifier = Modifier
                .weight(1f)
                .focusReturnAnchor(mobileDownloadTriggerRequester),
        )
        AppSecondaryButton(
            text = cancelDownloadLabel,
            onClick = onCancelAutoDownload,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun UpdateSettingsCheckUpdatesAction(
    state: UpdateUiState,
    onManualCheck: () -> Unit,
) {
    val busy = state.checking || state.downloading || state.waitingForWifi
    val buttonText = stringResource(
        if (state.hasError) R.string.update_retry_check else R.string.update_check_for_updates,
    )
    val busyLabel = when {
        state.checking -> stringResource(R.string.update_checking)
        state.downloading -> stringResource(R.string.update_downloading)
        state.waitingForWifi -> stringResource(R.string.update_waiting_for_wifi)
        else -> buttonText
    }
    val busyStateDescription = stringResource(R.string.update_busy_state_description, busyLabel)
    val buttonModifier = if (busy) {
        Modifier
            .fillMaxWidth()
            .semantics { stateDescription = busyStateDescription }
    } else {
        Modifier.fillMaxWidth()
    }
    AppSecondaryButton(
        text = buttonText,
        onClick = onManualCheck,
        enabled = !busy,
        modifier = buttonModifier,
    )
}

/**
 * 关于页独立的通知权限提示卡：Android 13+ 未授予通知权限且非离线时显示，
 * 以一行提示与文字按钮提供权限入口，与版本更新卡分成两块卡片。
 */
@Composable
fun UpdateNotificationPermissionCard(
    updateManager: UpdateManager?,
    modifier: Modifier = Modifier,
) {
    if (updateManager == null) return
    val state by updateManager.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val notificationPermissionGranted = rememberUpdateNotificationPermissionGranted(context)
    val visible = !state.offlineMode &&
        shouldShowUpdateNotificationPermissionGuide(
            sdkInt = Build.VERSION.SDK_INT,
            hasPermission = notificationPermissionGranted,
        )
    if (!visible) return
    AppCardContainer(modifier = modifier, padding = Spacing.s4) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
        ) {
            Text(
                text = stringResource(R.string.update_notification_permission_compact),
                style = AppTextStyles.caption,
                color = appColors.textSecondary,
                modifier = Modifier.weight(1f),
            )
            AppTextButton(
                onClick = { openUpdateNotificationSettings(context) },
                modifier = Modifier.heightIn(min = AppComponentTokens.TouchTarget),
            ) {
                Text(text = stringResource(R.string.update_notification_permission_action))
            }
        }
    }
}

/** 取消下载按钮文案：用户主动点击触发显示「取消下载」，自动下载显示「取消自动下载」。 */
private fun cancelDownloadLabelRes(state: UpdateUiState): Int = when (resolveCancelDownloadLabel(state)) {
    UpdateCancelDownloadLabel.MANUAL -> R.string.update_banner_cancel_download
    UpdateCancelDownloadLabel.AUTO -> R.string.update_cancel_download
}

/**
 * 底栏分界处下载进度细线的可见性纯规则：仅下载进行中且更新横幅已被收起（手动或 5 秒自动收起）时显示；
 * 下载完成（downloading=false）或取消后隐藏，播放页不显示避免叠加视频画面。
 */
internal fun shouldShowUpdateBottomProgress(
    state: UpdateUiState,
    dismissedKey: String?,
    route: String?,
): Boolean {
    if (state.offlineMode || !state.downloading) return false
    val kind = resolveGlobalUpdateBanner(state) ?: return false
    if (kind != UpdateGlobalBannerKind.DOWNLOADING) return false
    if (!resolveGlobalBannerVisible(route, kind)) return false
    val currentKey = bannerKey(kind, state)
    return dismissedKey != null && dismissedKey == currentKey
}

/** 底栏分界处下载进度细线测试标签，供 Compose 测距与像素扫描定位。 */
internal const val UPDATE_BOTTOM_PROGRESS_TAG: String = "update_bottom_progress"

/** 底栏分界处下载进度细线：提示条收起后显示，下载完成或失败后淡出消失。 */
@Composable
fun UpdateBottomProgressBar(
    updateManager: UpdateManager?,
    modifier: Modifier = Modifier,
) {
    if (updateManager == null) return
    val state by updateManager.state.collectAsStateWithLifecycle()
    val route = CurrentAppRoute.route
    val visible = shouldShowUpdateBottomProgress(state, UpdateBannerDismissState.dismissedKey, route)
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(animationSpec = Motion.Enter.spec),
        exit = fadeOut(animationSpec = Motion.Exit.spec),
    ) {
        UpdateBottomProgressBarContent(progress = state.downloadProgress)
    }
}

/**
 * 导航条上边界 2dp 进度细线：与播放页常驻进度条同款样式，强调色填充加中性灰半透明轨道，
 * 无衬底、无描边、无端帽；不接收点击，不与导航选中/按压胶囊竞争触摸。
 */
@Composable
internal fun UpdateBottomProgressBarContent(
    progress: Float?,
    modifier: Modifier = Modifier,
) {
    val palette = appDesignPalette
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val progressDescription = stringResource(R.string.update_download_progress_description)
    val clampedProgress = (progress ?: 0f).coerceIn(0f, 1f)
    val percent = (clampedProgress * 100f).roundToInt().coerceIn(0, 100)
    val progressState = stringResource(R.string.update_downloaded_percent, percent)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(AppComponentTokens.ProgressThinHeight)
            .testTag(UPDATE_BOTTOM_PROGRESS_TAG)
            .semantics {
                contentDescription = progressDescription
                stateDescription = progressState
                progressBarRangeInfo = ProgressBarRangeInfo(clampedProgress, 0f..1f)
            },
    ) {
        val corner = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(
            color = MediaOverlayTokens.ProgressTrack,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = corner,
        )
        val fillWidth = size.width * clampedProgress
        if (fillWidth > 0f) {
            drawRoundRect(
                color = palette.accent,
                topLeft = Offset(if (isRtl) size.width - fillWidth else 0f, 0f),
                size = Size(fillWidth, size.height),
                cornerRadius = corner,
            )
        }
    }
}

@Composable
private fun MobileDownloadConfirmSheet(
    versionName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val message = if (versionName.isNotBlank()) {
        stringResource(R.string.update_mobile_confirm_message, versionName)
    } else {
        stringResource(R.string.update_mobile_confirm_message_generic)
    }
    AppConfirmSheet(
        texts = AppConfirmSheetTexts(
            title = stringResource(R.string.update_mobile_confirm_title),
            message = message,
            confirmText = stringResource(R.string.update_mobile_confirm_action),
            dismissText = stringResource(R.string.update_cancel),
        ),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

@Composable
private fun updateStatusText(state: UpdateUiState): String = when {
    state.offlineMode -> stringResource(R.string.update_status_offline)
    state.hasError -> localizedUpdateError(state).orEmpty()
    isSkippedUpdate(state) -> {
        val version = state.skippedVersion.orEmpty()
        if (state.readyVersionName != null) {
            stringResource(R.string.update_status_skipped_ready, version)
        } else {
            stringResource(R.string.update_status_skipped, version)
        }
    }
    state.readyVersionName != null ->
        stringResource(R.string.update_status_ready, state.readyVersionName)
    state.checking -> stringResource(R.string.update_checking)
    state.downloading ->
        stringResource(R.string.update_status_downloading, state.availableVersionName.orEmpty())
    state.waitingForWifi ->
        stringResource(
            R.string.update_status_waiting_for_wifi,
            state.availableVersionName.orEmpty(),
        )
    isCancelledDownloadOffer(state) ->
        stringResource(
            R.string.update_status_download_cancelled,
            state.availableVersionName.orEmpty(),
        )
    state.lastCheckedAtMs != null -> stringResource(R.string.update_status_up_to_date)
    else -> stringResource(R.string.update_status_auto_check_hint)
}
