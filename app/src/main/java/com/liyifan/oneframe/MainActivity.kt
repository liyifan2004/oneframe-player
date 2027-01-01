/*
[INPUT]: 依赖 androidx.activity.ComponentActivity、enableEdgeToEdge、CompositionLocalProvider、LaunchedEffect、isSystemInDarkTheme、lifecycle-runtime-compose、repeatOnLifecycle、lifecycleScope、ui.player.BackgroundPlaybackNotificationPromptEffect、android.content.Intent、PackageManager、android.graphics.drawable.Icon、android.net.Uri、android.os（Build、Bundle）、Toast、android.app（PendingIntent、PictureInPictureParams、RemoteAction）、android.util.Rational、androidx.core.splashscreen.SplashScreen、Media3 Player、data.PlaybackStateSnapshotStore、util.AppLog、util.withAppLocale、kotlinx.coroutines（CancellationException、CompletableDeferred、CoroutineScope、Dispatchers、SupervisorJob、flow MutableStateFlow/map/distinctUntilChanged/combine/collect、launch、withContext）、java.util.concurrent.atomic.AtomicBoolean、同包 AppContainer、domain（AppAppearance、AppThemeMode、AutoPipPolicy、ExternalFilePolicy、DeepLinkPolicy、DynamicShortcutEntry、DynamicShortcutPolicy、StartupThemePolicy）、playback（LocalPlaybackEngineProvider、PlaybackService、PipPlaybackToggle、resolvePipPlaybackToggle）、ui.navigation（AppNavHost、AppShortcut、PendingExternalMedia、PendingDeepLink、DynamicShortcutUpdater）、ui.player.PipModeState、ui.player.MAX_EXTERNAL_MEDIA_ITEMS、ui.components.LocalThumbnailStore、ui.components.LocalHapticsEnabled、ui.notice（AppNoticeHost、RepositoryUndoOfferSource；后者注入 notice_folder_restore_retry_associations 动作文案与组合 scope 用于文件夹关联部分失败后只重试部分快照）、ui.settings（LocalAppSettingsRepository、LocalMediaRepository）、ui.update（LocalUpdateManager、UpdateLifecycleEffect、UpdatePromptHost、UpdateStatusBannerHost）与 ui.components.AppFocusReturnSinkHost、ui.theme（OneFrameTheme、appDesignPalette）、update.ACTION_INSTALL_READY_UPDATE、widget.ContinueWatchingWidgetProvider
[OUTPUT]: 导出 MainActivity（单 Activity 宿主）与 internal 纯规则/策略 shouldHandleRestoredIncomingIntent(incomingFingerprint, handledFingerprint)、shouldUseDarkScrimForLightNavigationBar(isLightTheme, sdkInt)、buildStartupContentState(appearance, fontScale, systemDark) 与 StartupContentState（appearance、fontScale、resolvedAppearance）、boundPendingExternalMediaForState（保留非负 droppedCount）、restorePendingExternalMediaFromState（droppedCount 缺省 0）、boundPendingDeepLinkForState、restorePendingDeepLinkFromState、intentFingerprintForState 及保存上限常量
[POS]: 应用唯一 Activity，attachBaseContext 经 withAppLocale 按当前应用语言（AppLanguageStore 缓存与轻量小文件）包装资源 Locale（显式语言优先于系统每应用语言）；Manifest 声明 android:configChanges="orientation|screenSize|screenLayout|keyboardHidden"，旋转与窗口尺寸变化不重建 Activity 而由系统回调 onConfigurationChanged 驱动 Compose 重排（包装上下文仅覆盖 Locale 增量，旋转后资源与 LocalConfiguration 由框架随新配置自动更新）；其余配置变化（语言、深浅模式等）仍走系统标准重建。以 Compose 承载全部界面，经 ThemeConfig 派生流只订阅外观（AppAppearance）与字体倍率，避免无关设置变更驱动根重组，另以独立派生流收集设置中的 hapticsEnabled 并在根部经 LocalHapticsEnabled 注入应用级触觉开关，并按设置中的 enhancedMotionEnabled 与 longMotionEnabled 经 LocalMotionOptions 注入两个默认关闭的动效选项；注入缩略图/惰性播放引擎提供者（LocalPlaybackEngineProvider，冷启动不构造 ExoPlayer）/设置仓库/媒体库仓库/更新管理器 CompositionLocal，并经 LocalNavigationEventDispatcherOwner 提供 Activity 自身的导航事件分发器；onCreate 仅安装 SplashScreen 并设置 keepOnScreenCondition，在进程级 IO 作用域异步预热 container.repository（避免组合期首次构造 Room 与读取 SharedPreferences），在 IO 协程经 settingsRepository 异步预读设置与 StartupThemePolicy.resolve 解析启动期生效外观（不阻塞 super.onCreate 主线程），冷启动等待预热与设置解析完成、配置重建时以内存 settingsRepository.settings.value 经 buildStartupContentState 构造首帧 StartupContentState（失败回退启动缓存）并仅在 isRepositoryWarmedUp 为 false 时异步等待预热完成后，在主线程先校验 isDestroyed 再按 resolvedAppearance 经 appDesignPalette 取色应用对应启动主题样式、系统栏明暗与窗口底色并释放 Splash，PiP 参数与主题内容等预读完成后再访问设置仓库；启动与主题明暗变化时经 applyEdgeToEdgeAppearance 按已解析模式是否为 LIGHT 同步系统栏明暗，浅色主题在 API 26 导航栏不支持深色图标时改用 60% 黑半透明 scrim 深色样式（白图标在浅底可见），API 27+ 保持透明浅色样式，并在 API 29+ 关闭导航栏对比遮罩，窗口底色随 bg 更新；组合期经 StartupThemePolicy.resolve 解析 SYSTEM 外观并用 appDesignPalette 取色，向 OneFrameTheme 传原始 appearance 与 fontScale；通过 UpdateLifecycleEffect 单次触发前台检查与权限返回续装，收集 PipModeState.isInPip 并始终挂载 BackgroundPlaybackNotificationPromptEffect 消费挂件/磁贴后台播放置位的通知权限引导、仅在非 PiP 时渲染 UpdateStatusBannerHost/UpdatePromptHost（退出 PiP 恢复），并在根部 Box 常驻挂载 AppFocusReturnSinkHost 作为更新操作焦点回收锚点；入口 Intent 解析 ACTION_INSTALL_READY_UPDATE 时消费一次性动作并调用 updateManager.startInstall 复用前台安装与权限引导流程；解析静态快捷方式、oneframe:// 深链与 ACTION_VIEW/SEND/SEND_MULTIPLE 外部媒体（ExternalFilePolicy.selectIncomingUris 过滤并截断至上限、记录溢出日志并把 droppedCount 写入 PendingExternalMedia 供解析层提示），对 content:// URI 在进程级 IO 作用域异步尝试 takePersistableUriPermission 持久授权；以载荷指纹区分已消费旧载荷与新 Intent：onSaveInstanceState/restorePendingPayloads 保留未消费载荷、请求序号与最近处理的 Intent 指纹，写入 Bundle 前经策略限长限额（外部媒体 URI 数量 ≤200、单条 ≤4096 字符、总字符 ≤48000 且 MIME ≤256、droppedCount 非负且随 Bundle 保存恢复（缺省 0）；深链 raw ≤4096；超长指纹经 SHA-256 摘要收敛；超限载荷整体丢弃并记录 AppLog），带 savedInstanceState 重建时安全过滤并限额恢复旧载荷、仅处理指纹不同或未记录的新外部 Intent；PiP 状态写入 PipModeState，API 31+ 以 setAutoEnterEnabled/setSeamlessResizeEnabled 与播放/暂停/±10 秒 RemoteAction（经 PlaybackService 认证命令 Intent 到 PlaybackService）更新参数，播放/暂停图标与标题按 resolvePipPlaybackToggle(playWhenReady, playbackState, hasMedia) 判定（缓冲/准备中显示暂停，结束态显示播放），API 26–30 才在 onUserLeaveHint 经 AutoPipPolicy（排除配置重建，并读取 PipModeState 应用内主动启动外部 Activity 抑制标记跳过误触发）回退自动进入并失败 Toast 提示，onResume 清除该抑制标记，视频宽高比、onIsPlayingChanged/onPlayWhenReadyChanged/onPlaybackStateChanged 播放状态与应用内主动启动外部 Activity 抑制标记（PipModeState.appInitiatedActivityLaunchMarked）变化时同步刷新 PiP 参数（抑制期间关闭 setAutoEnterEnabled，返回 onResume 清除后恢复）；PiP 路径仅在播放器已观测、播放服务运行、视频活跃或处于 PiP 时惰性访问应用级播放器并挂载监听，冷启动未观测播放直接返回；onStop/onResume 异步刷新桌面继续观看小组件，onResume 与 onStop 取消旧协程后经 getRecentHistory(HISTORY_FETCH_LIMIT) 有界读取并在 IO 映射最近历史刷新最多 3 个动态快捷方式（失败记录 AppLog 且不误清），onDestroy 仅移除已挂载的播放器监听。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.Player
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.liyifan.oneframe.data.PlaybackStateSnapshotStore
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.AutoPipPolicy
import com.liyifan.oneframe.domain.DeepLinkPolicy
import com.liyifan.oneframe.domain.DynamicShortcutEntry
import com.liyifan.oneframe.domain.DynamicShortcutPolicy
import com.liyifan.oneframe.domain.ExternalFilePolicy
import com.liyifan.oneframe.domain.StartupThemePolicy
import com.liyifan.oneframe.playback.LocalPlaybackEngineProvider
import com.liyifan.oneframe.playback.PipPlaybackToggle
import com.liyifan.oneframe.playback.PlaybackService
import com.liyifan.oneframe.playback.resolvePipPlaybackToggle
import com.liyifan.oneframe.ui.components.AppFocusReturnSinkHost
import com.liyifan.oneframe.ui.components.LocalHapticsEnabled
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.navigation.AppNavHost
import com.liyifan.oneframe.ui.navigation.AppShortcut
import com.liyifan.oneframe.ui.navigation.DynamicShortcutUpdater
import com.liyifan.oneframe.ui.navigation.PendingDeepLink
import com.liyifan.oneframe.ui.navigation.PendingExternalMedia
import com.liyifan.oneframe.ui.notice.AppNoticeHost
import com.liyifan.oneframe.ui.notice.RepositoryUndoOfferSource
import com.liyifan.oneframe.ui.player.BackgroundPlaybackNotificationPromptEffect
import com.liyifan.oneframe.ui.player.MAX_EXTERNAL_MEDIA_ITEMS
import com.liyifan.oneframe.ui.player.PipModeState
import com.liyifan.oneframe.ui.settings.LocalAppSettingsRepository
import com.liyifan.oneframe.ui.settings.LocalMediaRepository
import com.liyifan.oneframe.ui.theme.LocalMotionOptions
import com.liyifan.oneframe.ui.theme.MotionOptions
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.update.LocalUpdateManager
import com.liyifan.oneframe.ui.update.UpdateLifecycleEffect
import com.liyifan.oneframe.ui.update.UpdatePromptHost
import com.liyifan.oneframe.ui.update.UpdateStatusBannerHost
import com.liyifan.oneframe.update.ACTION_INSTALL_READY_UPDATE
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.util.withAppLocale
import com.liyifan.oneframe.widget.ContinueWatchingWidgetProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

private data class ThemeConfig(
    val appearance: AppAppearance,
    val fontScale: Float,
)

internal data class StartupContentState(
    val appearance: AppAppearance,
    val fontScale: Float,
    val resolvedAppearance: AppAppearance,
)

/** 由外观设置字段与系统深浅模式构造启动主题状态；供冷启动预读与配置重建内存读取共用。 */
internal fun buildStartupContentState(
    appearance: AppAppearance,
    fontScale: Float,
    systemDark: Boolean,
): StartupContentState = StartupContentState(
    appearance = appearance,
    fontScale = fontScale,
    resolvedAppearance = StartupThemePolicy.resolve(appearance, systemDark),
)

/**
 * 带 savedInstanceState 重建时判断是否应处理当前 Intent：
 * 指纹为空（无入口载荷）或与已处理指纹相同（旧启动 Intent 被系统还原）时跳过，仅新载荷返回 true。
 */
internal fun shouldHandleRestoredIncomingIntent(
    incomingFingerprint: String?,
    handledFingerprint: String?,
): Boolean = !incomingFingerprint.isNullOrBlank() && incomingFingerprint != handledFingerprint

internal const val SAVED_PAYLOAD_MAX_TOTAL_CHARS: Int = 48_000
internal const val SAVED_PAYLOAD_MAX_URI_COUNT: Int = 200
internal const val SAVED_PAYLOAD_MAX_URI_CHARS: Int = 4_096
internal const val SAVED_PAYLOAD_MAX_MIME_CHARS: Int = 256
internal const val SAVED_PAYLOAD_MAX_DEEP_LINK_CHARS: Int = 4_096
internal const val SAVED_PAYLOAD_MAX_FINGERPRINT_CHARS: Int = 4_096

/** API 26 浅色主题导航栏深色半透明 scrim：60% 黑（0x99000000），白色导航图标在纯白底上对比度 ≥4.5:1。 */
internal const val API_26_LIGHT_NAVIGATION_BAR_SCRIM: Int = -1_728_053_248

private const val API_LEVEL_26 = 26

/** API 26 导航栏不支持浅色主题深色图标：浅色主题下改用深色半透明 scrim 兼容，API 27+ 使用透明浅色样式。 */
internal fun shouldUseDarkScrimForLightNavigationBar(isLightTheme: Boolean, sdkInt: Int): Boolean = isLightTheme && sdkInt <= API_LEVEL_26

/** 外部媒体待消费载荷写入 SavedState Bundle 前的上限校验：超限整体丢弃，避免带 savedInstanceState 重建（深浅模式、分屏、进程恢复）时 Binder 事务超限崩溃。 */
internal fun boundPendingExternalMediaForState(pending: PendingExternalMedia?): PendingExternalMedia? {
    pending ?: return null
    if (pending.uris.isEmpty() || pending.uris.size > SAVED_PAYLOAD_MAX_URI_COUNT) return null
    if (pending.uris.any { it.isBlank() || it.length > SAVED_PAYLOAD_MAX_URI_CHARS }) return null
    val mimeType = pending.mimeType
        ?.takeIf { it.isNotBlank() && it.length <= SAVED_PAYLOAD_MAX_MIME_CHARS }
    val totalChars = pending.uris.sumOf { it.length } + (mimeType?.length ?: 0)
    if (totalChars > SAVED_PAYLOAD_MAX_TOTAL_CHARS) return null
    return pending.copy(
        mimeType = mimeType,
        droppedCount = pending.droppedCount.coerceAtLeast(0),
    )
}

/** 从 SavedState 恢复外部媒体载荷：过滤空白 URI 后按同一上限策略校验，非法或超限返回 null。 */
internal fun restorePendingExternalMediaFromState(
    uris: List<String>?,
    mimeType: String?,
    requestId: Long,
    droppedCount: Int = 0,
): PendingExternalMedia? {
    if (uris.isNullOrEmpty()) return null
    val cleaned = uris.filter { it.isNotBlank() }
    if (cleaned.isEmpty()) return null
    return boundPendingExternalMediaForState(
        PendingExternalMedia(
            uris = cleaned,
            mimeType = mimeType,
            requestId = requestId,
            droppedCount = droppedCount,
        ),
    )
}

/** 深链待消费载荷写入 SavedState Bundle 前的上限校验：空或超长整体丢弃。 */
internal fun boundPendingDeepLinkForState(pending: PendingDeepLink?): PendingDeepLink? {
    pending ?: return null
    if (pending.raw.isBlank() || pending.raw.length > SAVED_PAYLOAD_MAX_DEEP_LINK_CHARS) return null
    return pending
}

/** 从 SavedState 恢复深链载荷：空或超长返回 null。 */
internal fun restorePendingDeepLinkFromState(raw: String?, requestId: Long): PendingDeepLink? {
    val rawValue = raw ?: return null
    return boundPendingDeepLinkForState(
        PendingDeepLink(
            raw = rawValue,
            requestId = requestId,
        ),
    )
}

/** 入口载荷指纹写入 SavedState 前的收敛：短指纹原样保留，超过 4096 字符改用稳定 SHA-256 摘要。 */
internal fun intentFingerprintForState(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    if (raw.length <= SAVED_PAYLOAD_MAX_FINGERPRINT_CHARS) return raw
    val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
    val hexDigits = "0123456789abcdef"
    val hex = CharArray(digest.size * 2)
    digest.forEachIndexed { index, byte ->
        val value = byte.toInt() and 0xFF
        hex[index * 2] = hexDigits[value ushr 4]
        hex[index * 2 + 1] = hexDigits[value and 0x0F]
    }
    return "sha256:" + String(hex)
}

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase.withAppLocale())
    }

    private val pendingShortcut = MutableStateFlow<AppShortcut?>(null)
    private val pendingExternalMedia = MutableStateFlow<PendingExternalMedia?>(null)
    private var externalMediaRequestId = 0L
    private val pendingDeepLink = MutableStateFlow<PendingDeepLink?>(null)
    private var deepLinkRequestId = 0L
    private var shortcutRefreshJob: Job? = null
    private var observedPipPlayer: Player? = null
    private var lastHandledIntentFingerprint: String? = null
    private var startupPrefsLoaded: Boolean = false

    private val pipPlayerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            updatePictureInPictureParams()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            updatePictureInPictureParams()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            updatePictureInPictureParams()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        PipModeState.setInPip(isInPictureInPictureMode)
        updatePictureInPictureParams()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        pendingShortcut.value?.let { outState.putString(STATE_PENDING_SHORTCUT, it.name) }
        val boundedExternal = boundPendingExternalMediaForState(pendingExternalMedia.value)
        if (pendingExternalMedia.value != null && boundedExternal == null) {
            AppLog.w(TAG, "待消费外部媒体载荷超过保存上限，已跳过写入 savedInstanceState")
        }
        boundedExternal?.let { pending ->
            outState.putStringArrayList(STATE_PENDING_EXTERNAL_URIS, ArrayList(pending.uris))
            pending.mimeType?.let { mimeType ->
                outState.putString(STATE_PENDING_EXTERNAL_MIME, mimeType)
            }
            outState.putLong(STATE_PENDING_EXTERNAL_REQUEST_ID, pending.requestId)
            outState.putInt(STATE_PENDING_EXTERNAL_DROPPED, pending.droppedCount)
        }
        val boundedDeepLink = boundPendingDeepLinkForState(pendingDeepLink.value)
        if (pendingDeepLink.value != null && boundedDeepLink == null) {
            AppLog.w(TAG, "待消费深链载荷超过保存上限，已跳过写入 savedInstanceState")
        }
        boundedDeepLink?.let { pending ->
            outState.putString(STATE_PENDING_DEEP_LINK, pending.raw)
            outState.putLong(STATE_PENDING_DEEP_LINK_REQUEST_ID, pending.requestId)
        }
        outState.putLong(STATE_EXTERNAL_REQUEST_ID, externalMediaRequestId)
        outState.putLong(STATE_DEEP_LINK_REQUEST_ID, deepLinkRequestId)
        outState.putString(
            STATE_HANDLED_INTENT_FINGERPRINT,
            intentFingerprintForState(lastHandledIntentFingerprint),
        )
        super.onSaveInstanceState(outState)
    }

    /** 配置重建或进程恢复后还原尚未消费的入口载荷与请求序号，避免深链/分享队列丢失。 */
    private fun restorePendingPayloads(savedInstanceState: Bundle) {
        externalMediaRequestId = savedInstanceState.getLong(STATE_EXTERNAL_REQUEST_ID, 0L)
        deepLinkRequestId = savedInstanceState.getLong(STATE_DEEP_LINK_REQUEST_ID, 0L)
        savedInstanceState.getString(STATE_PENDING_SHORTCUT)?.let { name ->
            AppShortcut.entries.firstOrNull { it.name == name }?.let { pendingShortcut.value = it }
        }
        restorePendingExternalMediaFromState(
            uris = savedInstanceState.getStringArrayList(STATE_PENDING_EXTERNAL_URIS),
            mimeType = savedInstanceState.getString(STATE_PENDING_EXTERNAL_MIME),
            requestId = savedInstanceState.getLong(STATE_PENDING_EXTERNAL_REQUEST_ID, 0L),
            droppedCount = savedInstanceState.getInt(STATE_PENDING_EXTERNAL_DROPPED, 0),
        )?.let { pendingExternalMedia.value = it }
        restorePendingDeepLinkFromState(
            raw = savedInstanceState.getString(STATE_PENDING_DEEP_LINK),
            requestId = savedInstanceState.getLong(STATE_PENDING_DEEP_LINK_REQUEST_ID, 0L),
        )?.let { pendingDeepLink.value = it }
    }

    /** 先分流更新通知安装动作、快捷方式与 oneframe:// 应用内深链，其余 VIEW/SEND 交给外部媒体流程；消费后重置 Intent 并记录指纹防重播。 */
    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        if (action == ACTION_INSTALL_READY_UPDATE) {
            lastHandledIntentFingerprint = incomingIntentFingerprint(intent)
            setIntent(Intent(Intent.ACTION_MAIN))
            (application as? OneFrameApplication)?.container?.updateManager?.startInstall()
            return
        }
        AppShortcut.fromAction(action)?.let { shortcut ->
            lastHandledIntentFingerprint = incomingIntentFingerprint(intent)
            pendingShortcut.value = shortcut
            setIntent(Intent(Intent.ACTION_MAIN))
            return
        }
        if (action == Intent.ACTION_VIEW &&
            intent.data?.scheme.equals(DeepLinkPolicy.SCHEME, ignoreCase = true)
        ) {
            val raw = intent.dataString ?: intent.data?.toString()
            val fingerprint = incomingIntentFingerprint(intent)
            setIntent(Intent(Intent.ACTION_MAIN))
            if (raw != null) {
                lastHandledIntentFingerprint = fingerprint
                pendingDeepLink.value = PendingDeepLink(
                    raw = raw,
                    requestId = ++deepLinkRequestId,
                )
            }
            return
        }
        handleIncomingExternalMedia(intent)
    }

    private fun handleIncomingExternalMedia(intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        if (action != Intent.ACTION_VIEW &&
            action != Intent.ACTION_SEND &&
            action != Intent.ACTION_SEND_MULTIPLE
        ) {
            return
        }
        lastHandledIntentFingerprint = incomingIntentFingerprint(intent)
        val candidateUris: List<String> = when (action) {
            Intent.ACTION_VIEW -> listOfNotNull(
                intent.data ?: intent.clipData
                    ?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)
                    ?.uri,
            ).map { it.toString() }

            Intent.ACTION_SEND -> extractSharedUris(intent, multiple = false).map { it.toString() }
            else -> extractSharedUris(intent, multiple = true).map { it.toString() }
        }
        val selection = ExternalFilePolicy.selectIncomingUris(candidateUris, MAX_EXTERNAL_MEDIA_ITEMS)
        val supportedUris = selection.uris
        if (selection.droppedCount > 0) {
            AppLog.w(
                TAG,
                "外部媒体数量超过上限，已截断 dropped=${selection.droppedCount}",
            )
        }
        // 立即清空外部 Intent 的 action/data，避免配置重建或进程恢复时重复进入播放器。
        setIntent(Intent(Intent.ACTION_MAIN))
        if (supportedUris.isEmpty()) {
            Toast.makeText(this, R.string.external_media_unsupported, Toast.LENGTH_SHORT).show()
            return
        }
        persistExternalUriPermissionsAsync(supportedUris)
        val mimeType = intent.type?.takeIf { it.isNotBlank() }
            ?: intent.clipData?.description?.getMimeType(0)?.takeIf { it.isNotBlank() }
        pendingExternalMedia.value = PendingExternalMedia(
            uris = supportedUris,
            mimeType = mimeType,
            requestId = ++externalMediaRequestId,
            droppedCount = selection.droppedCount,
        )
    }

    /** 入口载荷指纹：用于在带 savedInstanceState 重建时区分已消费旧 Intent 与新分享/深链/快捷方式。 */
    private fun incomingIntentFingerprint(intent: Intent?): String? {
        if (intent == null) return null
        val action = intent.action ?: return null
        if (action == ACTION_INSTALL_READY_UPDATE) return "update-install"
        if (AppShortcut.fromAction(action) != null) return "shortcut:$action"
        if (action == Intent.ACTION_VIEW &&
            intent.data?.scheme.equals(DeepLinkPolicy.SCHEME, ignoreCase = true)
        ) {
            return "deeplink:${intent.dataString ?: intent.data?.toString().orEmpty()}"
        }
        if (action != Intent.ACTION_VIEW &&
            action != Intent.ACTION_SEND &&
            action != Intent.ACTION_SEND_MULTIPLE
        ) {
            return null
        }
        val candidateUris: List<String> = when (action) {
            Intent.ACTION_VIEW -> listOfNotNull(
                intent.data ?: intent.clipData
                    ?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)
                    ?.uri,
            ).map { it.toString() }

            Intent.ACTION_SEND -> extractSharedUris(intent, multiple = false).map { it.toString() }
            else -> extractSharedUris(intent, multiple = true).map { it.toString() }
        }
        return buildString {
            append("external:")
            append(action)
            append('|')
            append(intent.type.orEmpty())
            append('|')
            append(intent.dataString.orEmpty())
            append('|')
            append(candidateUris.joinToString("\u0001"))
        }
    }

    /** 外部 content:// URI 的持久授权走系统 IPC，移到进程级 IO 作用域避免阻塞 onCreate 主线程。 */
    private fun persistExternalUriPermissionsAsync(uris: List<String>) {
        backgroundScope.launch {
            uris.forEach { uriString ->
                val uri = Uri.parse(uriString)
                if (uri.scheme.equals("content", ignoreCase = true)) {
                    runCatching {
                        contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION,
                        )
                    }.onFailure { error ->
                        AppLog.d(TAG, "外部媒体 URI 不支持持久授权 uri=$uri error=${error.message}")
                    }
                }
            }
        }
    }

    private fun extractSharedUris(intent: Intent, multiple: Boolean): List<Uri> {
        val direct = mutableListOf<Uri>()
        if (multiple) {
            direct += runCatching { extractParcelableUriList(intent) }.getOrDefault(emptyList<Uri>())
            if (direct.isEmpty()) {
                runCatching { extractParcelableUri(intent) }.getOrNull()?.let { direct += it }
            }
        } else {
            runCatching { extractParcelableUri(intent) }.getOrNull()?.let { direct += it }
            if (direct.isEmpty()) {
                direct += runCatching { extractParcelableUriList(intent) }.getOrDefault(emptyList<Uri>())
            }
        }
        if (direct.isNotEmpty()) return direct
        val clipData = intent.clipData ?: return emptyList()
        return buildList<Uri> {
            for (index in 0 until clipData.itemCount) {
                clipData.getItemAt(index)?.uri?.let { add(it) }
            }
        }
    }

    private fun extractParcelableUri(intent: Intent): Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
    } else {
        @Suppress("DEPRECATION")
        intent.getParcelableExtra(Intent.EXTRA_STREAM)
    }

    private fun extractParcelableUriList(intent: Intent): List<Uri> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
    } else {
        @Suppress("DEPRECATION")
        intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (AutoPipPolicy.shouldUseLegacyUserLeaveHint(Build.VERSION.SDK_INT)) {
            maybeEnterAutoPip()
        }
    }

    override fun onResume() {
        super.onResume()
        PipModeState.clearAppInitiatedActivityLaunch()
        runCatching { PipModeState.setInPip(isInPictureInPictureMode) }
        updatePictureInPictureParams()
        refreshWidgetsAsync()
        refreshDynamicShortcuts()
    }

    override fun onDestroy() {
        runCatching { PipModeState.setInPip(false) }
        observedPipPlayer?.let { player ->
            runCatching { player.removeListener(pipPlayerListener) }
        }
        observedPipPlayer = null
        super.onDestroy()
    }

    /** 小组件刷新含 AppWidgetManager IPC，移到进程级 IO 作用域避免阻塞 onResume/onStop 主线程。 */
    private fun refreshWidgetsAsync() {
        backgroundScope.launch {
            try {
                ContinueWatchingWidgetProvider.updateAll(applicationContext)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLog.w(TAG, "刷新桌面继续观看小组件失败", error)
            }
        }
    }

    /** 有界读取播放历史刷新动态快捷方式；DB 读取与映射在 IO，失败或协程取消时不写入，避免误清已有快捷方式。 */
    private fun refreshDynamicShortcuts() {
        val container = (application as? OneFrameApplication)?.container ?: return
        shortcutRefreshJob?.cancel()
        shortcutRefreshJob = lifecycleScope.launch {
            val entries: List<DynamicShortcutEntry>? = withContext(Dispatchers.IO) {
                try {
                    container.repository
                        .getRecentHistory(DynamicShortcutPolicy.HISTORY_FETCH_LIMIT)
                        .map { item ->
                            DynamicShortcutEntry(
                                mediaId = item.id,
                                title = item.title,
                                fileName = item.fileName,
                                lastPlayedAtMs = item.lastPlayedAt,
                                positionMs = item.positionMs,
                                durationMs = item.durationMs,
                            )
                        }
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    AppLog.w(TAG, "读取播放历史刷新动态快捷方式失败", error)
                    null
                }
            }
            if (entries == null) return@launch
            DynamicShortcutUpdater.update(this@MainActivity, entries)
        }
    }

    override fun onStop() {
        super.onStop()
        refreshWidgetsAsync()
        refreshDynamicShortcuts()
    }

    /** 自动画中画需要系统支持 PiP 且不是 TV 设备；无能力或 TV 直接跳过，避免触发失败异常。 */
    private fun supportsAutoPictureInPicture(): Boolean {
        val hasPipFeature = runCatching {
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        }.getOrDefault(false)
        if (!hasPipFeature) return false
        val uiMode = resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
        if (uiMode == Configuration.UI_MODE_TYPE_TELEVISION) return false
        val isLeanback = runCatching {
            packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        }.getOrDefault(false)
        val isTelevision = runCatching {
            packageManager.hasSystemFeature(PackageManager.FEATURE_TELEVISION)
        }.getOrDefault(false)
        return !isLeanback && !isTelevision
    }

    private fun maybeEnterAutoPip() {
        if (!startupPrefsLoaded) return
        if (!supportsAutoPictureInPicture()) return
        if (PipModeState.isAppInitiatedActivityLaunchMarked()) return
        val container = (application as? OneFrameApplication)?.container ?: return
        val videoActive = PipModeState.videoActive.value
        if (!videoActive) return
        val autoPipEnabled = runCatching {
            container.settingsRepository.settings.value.autoPipEnabled
        }.getOrDefault(false)
        val player = observedPlaybackPlayerForPip()
        val isPlaying = runCatching { player?.isPlaying == true }.getOrDefault(false)
        val toggle = resolvePipPlaybackToggleFor(player)
        val shouldEnter = AutoPipPolicy.shouldEnterAutoPip(
            autoPipEnabled = autoPipEnabled,
            videoActive = videoActive,
            isPlaying = isPlaying,
            isInPip = isInPictureInPictureMode || PipModeState.isInPip.value,
            isFinishing = isFinishing,
            isChangingConfigurations = isChangingConfigurations,
            appInitiatedExternalLaunch = PipModeState.isAppInitiatedActivityLaunchMarked(),
        )
        if (!shouldEnter) return
        val entered = runCatching {
            enterPictureInPictureMode(buildPipParams(toggle = toggle))
        }.onFailure { error ->
            AppLog.w(TAG, "自动进入画中画失败", error)
        }.getOrDefault(false)
        if (!entered) {
            AppLog.w(TAG, "系统拒绝自动进入画中画")
            runCatching {
                Toast.makeText(this, R.string.player_hud_pip_failed, Toast.LENGTH_SHORT).show()
            }.onFailure { error -> AppLog.w(TAG, "显示画中画失败提示失败", error) }
        }
    }

    /**
     * 仅在播放器已观测、播放服务运行、视频活跃或处于 PiP 时访问应用级播放器并挂载状态监听；
     * 冷启动未观测播放时直接返回，避免 PiP 参数刷新路径在主线程构造 ExoPlayer。
     */
    private fun observedPlaybackPlayerForPip(): Player? {
        val container = (application as? OneFrameApplication)?.container ?: return null
        val shouldAccess = PipModeState.videoActive.value ||
            PipModeState.isInPip.value ||
            PlaybackService.isRunning() ||
            PlaybackStateSnapshotStore.isEngineObserved()
        if (!shouldAccess) return null
        val player = runCatching { container.playbackEngine.player }
            .onFailure { AppLog.w(TAG, "获取播放器失败", it) }
            .getOrNull() ?: return null
        if (observedPipPlayer !== player) {
            observedPipPlayer?.let { previous ->
                runCatching { previous.removeListener(pipPlayerListener) }
            }
            runCatching { player.addListener(pipPlayerListener) }
            observedPipPlayer = player
            PlaybackStateSnapshotStore.noteEngineObserved()
        }
        return player
    }

    /** 按当前播放状态与视频宽高比更新 PiP 参数：API 31+ 开启 AutoEnter 与无缝合缩放，并挂载播放/跳转 RemoteAction。 */
    private fun updatePictureInPictureParams() {
        if (!startupPrefsLoaded) return
        if (!supportsAutoPictureInPicture()) return
        val container = (application as? OneFrameApplication)?.container ?: return
        val player = observedPlaybackPlayerForPip()
        if (player == null && !PipModeState.isInPip.value && !isInPictureInPictureMode) {
            return
        }
        val isPlaying = runCatching { player?.isPlaying == true }.getOrDefault(false)
        val toggle = resolvePipPlaybackToggleFor(player)
        val autoPipEnabled = runCatching {
            container.settingsRepository.settings.value.autoPipEnabled
        }.getOrDefault(false)
        val autoEnter = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            AutoPipPolicy.shouldEnterAutoPip(
                autoPipEnabled = autoPipEnabled,
                videoActive = PipModeState.videoActive.value,
                isPlaying = isPlaying,
                isInPip = isInPictureInPictureMode || PipModeState.isInPip.value,
                isFinishing = isFinishing,
                isChangingConfigurations = isChangingConfigurations,
                appInitiatedExternalLaunch = PipModeState.isAppInitiatedActivityLaunchMarked(),
            )
        runCatching {
            setPictureInPictureParams(buildPipParams(toggle = toggle, autoEnter = autoEnter))
        }.onFailure { error ->
            AppLog.w(TAG, "更新画中画参数失败", error)
        }
    }

    private fun resolvePipPlaybackToggleFor(player: Player?): PipPlaybackToggle = resolvePipPlaybackToggle(
        playWhenReady = runCatching { player?.playWhenReady == true }.getOrDefault(false),
        playbackState = runCatching { player?.playbackState ?: Player.STATE_IDLE }
            .getOrDefault(Player.STATE_IDLE),
        hasMedia = runCatching { (player?.mediaItemCount ?: 0) > 0 }.getOrDefault(false),
    )

    private fun buildPipParams(
        toggle: PipPlaybackToggle,
        autoEnter: Boolean = false,
    ): PictureInPictureParams {
        val ratio = PipModeState.videoAspectRatio.value
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(ratio.width, ratio.height))
            .setActions(buildPipActions(toggle))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    private fun buildPipActions(toggle: PipPlaybackToggle): List<RemoteAction> {
        val toggleIcon = if (toggle == PipPlaybackToggle.PAUSE) {
            android.R.drawable.ic_media_pause
        } else {
            android.R.drawable.ic_media_play
        }
        val toggleLabel = if (toggle == PipPlaybackToggle.PAUSE) R.string.player_pause else R.string.player_play
        return listOf(
            buildPipAction(
                iconRes = toggleIcon,
                title = getString(toggleLabel),
                requestCode = PIP_REQUEST_TOGGLE,
                action = PlaybackService.ACTION_PIP_TOGGLE_PLAYBACK,
            ),
            buildPipAction(
                iconRes = android.R.drawable.ic_media_rew,
                title = getString(
                    R.string.player_rewind_seconds,
                    (PlaybackService.PIP_SEEK_STEP_MS / 1_000L).toInt(),
                ),
                requestCode = PIP_REQUEST_REWIND,
                action = PlaybackService.ACTION_PIP_REWIND,
            ),
            buildPipAction(
                iconRes = android.R.drawable.ic_media_ff,
                title = getString(
                    R.string.player_forward_seconds,
                    (PlaybackService.PIP_SEEK_STEP_MS / 1_000L).toInt(),
                ),
                requestCode = PIP_REQUEST_FORWARD,
                action = PlaybackService.ACTION_PIP_FORWARD,
            ),
        )
    }

    private fun buildPipAction(
        iconRes: Int,
        title: String,
        requestCode: Int,
        action: String,
    ): RemoteAction {
        val intent = PlaybackService.createCommandIntent(this, action)
        val pendingIntent = PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return RemoteAction(
            Icon.createWithResource(this, iconRes),
            title,
            title,
            pendingIntent,
        )
    }

    private fun applyEdgeToEdgeAppearance(isLight: Boolean) {
        val statusBarStyle = if (isLight) {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        } else {
            SystemBarStyle.dark(Color.TRANSPARENT)
        }
        val navigationBarStyle = when {
            !isLight -> SystemBarStyle.dark(Color.TRANSPARENT)
            shouldUseDarkScrimForLightNavigationBar(isLight, Build.VERSION.SDK_INT) ->
                SystemBarStyle.dark(API_26_LIGHT_NAVIGATION_BAR_SCRIM)
            else -> SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = statusBarStyle, navigationBarStyle = navigationBarStyle)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { window.isNavigationBarContrastEnforced = false }
                .onFailure { AppLog.w(TAG, "关闭导航栏对比遮罩失败", it) }
        }
    }

    /** 安装 SplashScreen 前按系统深浅设置默认启动样式（仅读配置无磁盘 I/O），待异步预读后再切换为持久主题。 */
    private fun defaultStartupThemeStyle(systemDark: Boolean): Int = if (systemDark) R.style.Theme_OneFrame_Splash_Dark else R.style.Theme_OneFrame_Splash_Light

    /** 已解析外观到启动窗口样式的映射：按已解析模式选取 Light / Dark / Black 三档 Splash 样式。 */
    private fun AppAppearance.startupThemeStyle(): Int = when (mode) {
        AppThemeMode.LIGHT, AppThemeMode.SYSTEM -> R.style.Theme_OneFrame_Splash_Light
        AppThemeMode.DARK -> R.style.Theme_OneFrame_Splash_Dark
        AppThemeMode.BLACK -> R.style.Theme_OneFrame_Splash_Black
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val startupSystemDark = (
            resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK
            ) == Configuration.UI_MODE_NIGHT_YES
        setTheme(defaultStartupThemeStyle(startupSystemDark))
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        } else {
            restorePendingPayloads(savedInstanceState)
            lastHandledIntentFingerprint = intentFingerprintForState(
                savedInstanceState.getString(STATE_HANDLED_INTENT_FINGERPRINT),
            )
            val incomingFingerprint = intentFingerprintForState(incomingIntentFingerprint(intent))
            if (shouldHandleRestoredIncomingIntent(incomingFingerprint, lastHandledIntentFingerprint)) {
                handleIncomingIntent(intent)
            }
        }
        val container = (application as OneFrameApplication).container
        val startupContent = mutableStateOf<StartupContentState?>(null)
        val startupLoaded = CompletableDeferred<Unit>()
        val splashDismissed = AtomicBoolean(false)
        val repositoryWarmUp = CompletableDeferred<Unit>()
        backgroundScope.launch {
            try {
                container.warmUpRepository()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLog.w(TAG, "后台预热媒体库仓库失败", error)
            } finally {
                repositoryWarmUp.complete(Unit)
            }
        }
        splashScreen.setKeepOnScreenCondition { !splashDismissed.get() }
        val cachedStartup = if (savedInstanceState != null) {
            // 带 savedInstanceState 重建（深浅模式切换、分屏、进程恢复等未声明 configChanges 的场景）时以内存设置仓库构造首帧主题，避免复用过期启动缓存闪旧主题。
            runCatching {
                val settings = container.settingsRepository.settings.value
                buildStartupContentState(
                    appearance = settings.appearance,
                    fontScale = settings.fontScale,
                    systemDark = startupSystemDark,
                )
            }.onFailure { error ->
                AppLog.w(TAG, "配置重建读取当前主题设置失败，回退启动缓存", error)
            }.getOrElse {
                cachedStartupContent?.let { cached ->
                    cached.copy(
                        resolvedAppearance = StartupThemePolicy.resolve(
                            appearance = cached.appearance,
                            systemDark = startupSystemDark,
                        ),
                    )
                }
            }
        } else {
            null
        }
        fun applyLoadedStartupContent(loaded: StartupContentState) {
            val resolved = loaded.resolvedAppearance
            val palette = appDesignPalette(resolved.mode, resolved.accent)
            setTheme(resolved.startupThemeStyle())
            applyEdgeToEdgeAppearance(resolved.mode == AppThemeMode.LIGHT)
            window.setBackgroundDrawable(ColorDrawable(palette.bg.toArgb()))
            startupPrefsLoaded = true
            cachedStartupContent = loaded
            startupContent.value = loaded
            startupLoaded.complete(Unit)
            splashDismissed.set(true)
        }
        if (cachedStartup != null) {
            if (container.isRepositoryWarmedUp) {
                applyLoadedStartupContent(cachedStartup)
            } else {
                lifecycleScope.launch {
                    repositoryWarmUp.await()
                    if (isDestroyed) return@launch
                    applyLoadedStartupContent(cachedStartup)
                }
            }
        }
        if (cachedStartup == null) {
            lifecycleScope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    val loadedState = try {
                        val settings = container.settingsRepository.settings.value
                        buildStartupContentState(
                            appearance = settings.appearance,
                            fontScale = settings.fontScale,
                            systemDark = startupSystemDark,
                        )
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        AppLog.w(TAG, "异步预读启动主题失败，回退默认主题", error)
                        StartupContentState(
                            appearance = AppAppearance(),
                            fontScale = 1f,
                            resolvedAppearance = StartupThemePolicy.resolve(AppAppearance(), startupSystemDark),
                        )
                    }
                    repositoryWarmUp.await()
                    loadedState
                }
                if (isDestroyed) return@launch
                applyLoadedStartupContent(loaded)
            }
        }
        lifecycleScope.launch {
            startupLoaded.await()
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(
                    PipModeState.videoActive,
                    PipModeState.videoAspectRatio,
                    PipModeState.isInPip,
                    PipModeState.appInitiatedActivityLaunchMarked,
                    container.settingsRepository.settings
                        .map { it.autoPipEnabled }
                        .distinctUntilChanged(),
                ) { _, _, _, _, _ -> Unit }.collect {
                    updatePictureInPictureParams()
                }
            }
        }
        setContent {
            val startup = startupContent.value
            if (startup != null) {
                val themeConfigFlow = remember(container) {
                    container.settingsRepository.settings
                        .map { settings ->
                            ThemeConfig(
                                appearance = settings.appearance,
                                fontScale = settings.fontScale,
                            )
                        }
                        .distinctUntilChanged()
                }
                val themeConfig by themeConfigFlow.collectAsStateWithLifecycle(
                    initialValue = ThemeConfig(
                        appearance = startup.appearance,
                        fontScale = startup.fontScale,
                    ),
                )
                val appSettings by container.settingsRepository.settings.collectAsStateWithLifecycle()
                val hapticsEnabled = appSettings.hapticsEnabled
                val motionOptions = MotionOptions(
                    enhancedMotionEnabled = appSettings.enhancedMotionEnabled,
                    longMotionEnabled = appSettings.longMotionEnabled,
                )
                val shortcut by pendingShortcut.collectAsStateWithLifecycle()
                val externalMedia by pendingExternalMedia.collectAsStateWithLifecycle()
                val deepLink by pendingDeepLink.collectAsStateWithLifecycle()
                val isInPip by PipModeState.isInPip.collectAsStateWithLifecycle()
                val systemDark = isSystemInDarkTheme()
                val effectiveAppearance = remember(themeConfig.appearance, systemDark) {
                    StartupThemePolicy.resolve(themeConfig.appearance, systemDark)
                }
                val palette = remember(effectiveAppearance) {
                    appDesignPalette(effectiveAppearance.mode, effectiveAppearance.accent)
                }
                val isLightTheme = effectiveAppearance.mode == AppThemeMode.LIGHT
                val playbackEngineProvider = remember(container) {
                    { container.playbackEngine }
                }
                LaunchedEffect(isLightTheme) {
                    applyEdgeToEdgeAppearance(isLightTheme)
                }
                LaunchedEffect(palette.bg) {
                    window.setBackgroundDrawable(ColorDrawable(palette.bg.toArgb()))
                }
                CompositionLocalProvider(
                    LocalThumbnailStore provides container.thumbnailStore,
                    LocalPlaybackEngineProvider provides playbackEngineProvider,
                    LocalAppSettingsRepository provides container.settingsRepository,
                    LocalMediaRepository provides container.repository,
                    LocalUpdateManager provides container.updateManager,
                    LocalNavigationEventDispatcherOwner provides this@MainActivity,
                ) {
                    CompositionLocalProvider(
                        LocalHapticsEnabled provides hapticsEnabled,
                        LocalMotionOptions provides motionOptions,
                    ) {
                        OneFrameTheme(
                            appearance = themeConfig.appearance,
                            fontScale = themeConfig.fontScale,
                        ) {
                            UpdateLifecycleEffect(container.updateManager)
                            Box(modifier = Modifier.fillMaxSize().background(palette.bg)) {
                                AppNavHost(
                                    dependencies = container,
                                    pendingShortcut = shortcut,
                                    onShortcutHandled = { pendingShortcut.value = null },
                                    pendingExternalMedia = externalMedia,
                                    onExternalMediaHandled = { pendingExternalMedia.value = null },
                                    pendingDeepLink = deepLink,
                                    onDeepLinkHandled = { pendingDeepLink.value = null },
                                )
                                val noticeScope = rememberCoroutineScope()
                                val retryAssociationsLabel = stringResource(R.string.notice_folder_restore_retry_associations)
                                AppNoticeHost(
                                    undoOfferSource = remember(container, noticeScope, retryAssociationsLabel) {
                                        RepositoryUndoOfferSource(
                                            repository = container.undoRepository,
                                            retryAssociationsLabel = retryAssociationsLabel,
                                            scope = noticeScope,
                                        )
                                    },
                                )
                                BackgroundPlaybackNotificationPromptEffect(
                                    context = this@MainActivity,
                                    isInPip = isInPip,
                                )
                                if (!isInPip) {
                                    UpdateStatusBannerHost(container.updateManager)
                                    UpdatePromptHost(container.updateManager)
                                }
                                AppFocusReturnSinkHost()
                            }
                        }
                    }
                }
            }
        }
    }

    private companion object {
        const val TAG = "MainActivity"

        @Volatile private var cachedStartupContent: StartupContentState? = null
        val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        const val STATE_PENDING_SHORTCUT = "main_pending_shortcut"
        const val STATE_PENDING_EXTERNAL_URIS = "main_pending_external_uris"
        const val STATE_PENDING_EXTERNAL_MIME = "main_pending_external_mime"
        const val STATE_PENDING_EXTERNAL_REQUEST_ID = "main_pending_external_request_id"
        const val STATE_PENDING_EXTERNAL_DROPPED = "main_pending_external_dropped"
        const val STATE_PENDING_DEEP_LINK = "main_pending_deep_link"
        const val STATE_PENDING_DEEP_LINK_REQUEST_ID = "main_pending_deep_link_request_id"
        const val STATE_EXTERNAL_REQUEST_ID = "main_external_request_id"
        const val STATE_DEEP_LINK_REQUEST_ID = "main_deep_link_request_id"
        const val STATE_HANDLED_INTENT_FINGERPRINT = "main_handled_intent_fingerprint"
        const val PIP_REQUEST_TOGGLE = 10
        const val PIP_REQUEST_REWIND = 11
        const val PIP_REQUEST_FORWARD = 12
    }
}
