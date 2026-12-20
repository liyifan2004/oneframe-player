/*
[INPUT]: 依赖 android.Manifest/Build/PackageManager/Context/Intent/Uri/Settings、ContextCompat、Compose foundation.layout（ExperimentalLayoutApi、FlowRow、heightIn、Arrangement）、Material3（ButtonDefaults、MaterialTheme、Text）与 runtime（Composable、DisposableEffect、LaunchedEffect、getValue、mutableStateOf、remember、setValue）、activity.compose.rememberLauncherForActivityResult、lifecycle-runtime-compose（LifecycleResumeEffect、collectAsStateWithLifecycle）、ui.focus.FocusRequester、semantics（LiveRegionMode、heading、liveRegion、semantics、stateDescription）、ui.res.stringResource 与 R.string.player_notification_* / player_recording_* 资源、ui.theme（AppSpacing、appColors、AppComponentTokens）、ui.components（AlertDialogInitialFocus、AppAlertDialog、AppTextButton）、recording（ScreenRecordingState、ScreenRecordingService、areRecordingNotificationsVisible）、data.AppPreferences（惰性偏好后端、安全编辑与异常记录）、util.AppLog、kotlinx.coroutines（CoroutineScope、SupervisorJob、sync.Mutex、withLock、launch）、java.util.concurrent.atomic.AtomicBoolean、同包 PipModeState、AppInitiatedRequestPermissionContract、markAppInitiatedExternalIntent 与 launchAppInitiatedExternalActivity
[OUTPUT]: 导出 POST_NOTIFICATIONS_MIN_SDK、shouldShowRationale、shouldAutoRequest、shouldRequestPermissionOnAllow、shouldMarkBackgroundPlaybackNotificationPrompt、BackgroundPlaybackNotificationPrompt（进程内原子标记 + 经 AppPreferences 持久化待引导标记）、BackgroundPlaybackPromptStore（可注入 AppPreferences）、NotificationPermissionStore、SharedPreferencesNotificationPermissionStore（可注入 AppPreferences）、PlayerNotificationPermissionEffect（含 playbackStarted 触发门槛）、BackgroundPlaybackNotificationPromptEffect（MainActivity 前台恢复消费进程内与持久化标记的后台引导宿主）与内部对话框
[POS]: ui/player 的通知权限单次引导与录屏通知缺失兜底边界。纯规则只判断 Android 13+ 未授权且从未说明/询问时展示引导；挂件/磁贴后台播放前置位的 BackgroundPlaybackNotificationPrompt 在 Android 13+ 未授权时置位进程内原子标记并在 IO 协程经 AppPreferences 把待引导键 background_playback_prompt_pending 以 commit 异步持久化到 player_permission_prefs，MainActivity 的 BackgroundPlaybackNotificationPromptEffect 在非 PiP 前台恢复经 IO 协程 consumePersisted 读取并清除进程内与持久化标记，按通知权限仍缺失且未提示复用同一弹窗/权限请求守卫，用户响应或系统回调后 clear 清除持久化标记；NotificationPermissionRationaleClaim 进程级互斥保证主界面与播放页不同时展示；SharedPreferencesNotificationPermissionStore 经 AppPreferences 读写 player_permission_prefs 的已提示标记；PlayerNotificationPermissionEffect 在首帧后经 IO 协程异步读取提示标记、权限与录屏通知可见性（读取完成前不展示权限说明），仅在非 PiP 且用户已产生播放意图（playbackStarted）后展示说明弹窗，点「允许」才经 AppInitiatedRequestPermissionContract（叠加 FLAG_ACTIVITY_NO_USER_ACTION）与 launchAppInitiatedExternalActivity 启动系统权限请求并标记抑制自动画中画，暂不/关闭/系统回调均写入 prompted 标记；录屏进行中且系统不会展示录屏通知时优先弹出停止录制/打开通知设置/继续录制弹窗（按钮行改用 FlowRow 防 200% 字号溢出，横纵间距取 AppSpacing.controlGap 满足相邻可点控件 ≥8dp 并支持 returnFocusRequester），通知设置与详情设置 Intent 经 markAppInitiatedExternalIntent 叠加 FLAG_ACTIVITY_NO_USER_ACTION 并经 launchAppInitiatedExternalActivity(suppressPause = false) 启动，仅标记抑制自动画中画不抑制后台暂停，双回退均失败时清除。两个弹窗标题带 heading 语义且不叠加 liveRegion，仅正文做 polite 播报；弹窗按钮经 AppTextButton 与 ButtonDefaults.textButtonColors 规范配色（终止录屏 error、次要操作 textSecondary，禁用统一 textTertiary），文案继承主题字重。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.AppPreferences
import com.liyifan.oneframe.recording.ScreenRecordingService
import com.liyifan.oneframe.recording.ScreenRecordingState
import com.liyifan.oneframe.recording.areRecordingNotificationsVisible
import com.liyifan.oneframe.ui.components.AlertDialogInitialFocus
import com.liyifan.oneframe.ui.components.AppAlertDialog
import com.liyifan.oneframe.ui.components.AppTextButton
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

const val POST_NOTIFICATIONS_MIN_SDK: Int = 33
private const val PLAYER_NOTIFICATION_PERMISSION_TAG = "PlayerNotificationPermission"

fun shouldShowRationale(
    hasPermission: Boolean,
    sdkInt: Int,
    alreadyExplained: Boolean,
): Boolean = sdkInt >= POST_NOTIFICATIONS_MIN_SDK && !hasPermission && !alreadyExplained

fun shouldAutoRequest(
    hasPermission: Boolean,
    sdkInt: Int,
    alreadyPrompted: Boolean,
): Boolean = shouldShowRationale(
    hasPermission = hasPermission,
    sdkInt = sdkInt,
    alreadyExplained = alreadyPrompted,
)

fun shouldRequestPermissionOnAllow(
    sdkInt: Int,
    hasPermission: Boolean,
): Boolean = sdkInt >= POST_NOTIFICATIONS_MIN_SDK && !hasPermission

/** 挂件/磁贴在后台拉起播放前，仅在 Android 13+ 且缺少通知权限时登记一次性前台引导。 */
fun shouldMarkBackgroundPlaybackNotificationPrompt(
    sdkInt: Int,
    hasPermission: Boolean,
): Boolean = sdkInt >= POST_NOTIFICATIONS_MIN_SDK && !hasPermission

/**
 * 后台播放通知权限待引导标记：挂件或快速设置磁贴后台拉起播放前置位，
 * 除进程内原子标记外异步持久化到偏好文件（经 AppPreferences 安全编辑器与 IO 写盘），
 * 进程回收后 MainActivity 前台恢复仍可读取；消费或用户响应后清除。
 */
object BackgroundPlaybackNotificationPrompt {
    private val pending = AtomicBoolean(false)
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val persistMutex = Mutex()

    /** 挂件/磁贴播放前调用：Android 13+ 未授权时置位，权限检查不读盘，持久化异步投递 IO。 */
    fun markIfNeeded(context: Context) {
        if (shouldMarkBackgroundPlaybackNotificationPrompt(
                sdkInt = Build.VERSION.SDK_INT,
                hasPermission = hasNotificationPermission(context),
            )
        ) {
            mark(context)
        }
    }

    internal fun mark() {
        pending.set(true)
    }

    internal fun mark(context: Context) {
        pending.set(true)
        schedulePersist(context.applicationContext ?: context)
    }

    /** 读取并清除进程内一次性标记；返回 true 表示本次前台恢复需要展示引导。 */
    fun consume(): Boolean = pending.getAndSet(false)

    /** 读取并清除进程内与持久化待引导标记；在 IO 协程调用，返回 true 表示需要展示引导。 */
    suspend fun consumePersisted(context: Context): Boolean {
        val appContext = context.applicationContext ?: context
        return persistMutex.withLock {
            val memoryPending = pending.getAndSet(false)
            val persistedPending = withContext(Dispatchers.IO) {
                val store = BackgroundPlaybackPromptStore(appContext)
                val stored = store.isPending()
                if (stored || memoryPending) store.setPending(false)
                stored
            }
            memoryPending || persistedPending
        }
    }

    /** 用户响应（允许/稍后/系统回调）后清除进程内与持久化待引导标记。 */
    fun clear(context: Context) {
        pending.set(false)
        schedulePersist(context.applicationContext ?: context)
    }

    private fun schedulePersist(appContext: Context) {
        persistScope.launch {
            persistMutex.withLock {
                BackgroundPlaybackPromptStore(appContext).setPending(pending.get())
            }
        }
    }

    internal fun resetForTest() {
        pending.set(false)
    }
}

/** 后台播放通知权限待引导标记的持久化存储；经 AppPreferences 读写，须由调用方置于 Dispatchers.IO。 */
internal class BackgroundPlaybackPromptStore internal constructor(
    private val preferences: AppPreferences,
) {
    constructor(context: Context) : this(
        AppPreferences(
            context,
            SharedPreferencesNotificationPermissionStore.PREFERENCES_NAME,
            PLAYER_NOTIFICATION_PERMISSION_TAG,
        ),
    )

    fun isPending(): Boolean = preferences.getBoolean(KEY_PENDING_BACKGROUND_PROMPT, false)

    fun setPending(pending: Boolean) {
        val editor = preferences.edit("写入后台播放通知引导标记失败")
        if (pending) {
            editor.putBoolean(KEY_PENDING_BACKGROUND_PROMPT, true)
        } else {
            editor.remove(KEY_PENDING_BACKGROUND_PROMPT)
        }
        if (!editor.commit()) {
            AppLog.w(PLAYER_NOTIFICATION_PERMISSION_TAG, "写入后台播放通知引导标记失败 commit=false")
        }
    }

    companion object {
        const val KEY_PENDING_BACKGROUND_PROMPT: String = "background_playback_prompt_pending"
    }
}

/** 进程级互斥：同一时刻只允许一个通知权限引导弹窗可见，避免主界面与播放页同时挂载重复展示。 */
private object NotificationPermissionRationaleClaim {
    private val claimed = AtomicBoolean(false)

    fun tryClaim(): Boolean = claimed.compareAndSet(false, true)

    fun release() {
        claimed.set(false)
    }
}

interface NotificationPermissionStore {
    fun isPrompted(): Boolean
    fun markPrompted()
}

class SharedPreferencesNotificationPermissionStore internal constructor(
    private val preferences: AppPreferences,
) : NotificationPermissionStore {
    constructor(context: Context) : this(
        AppPreferences(context, PREFERENCES_NAME, PLAYER_NOTIFICATION_PERMISSION_TAG),
    )

    override fun isPrompted(): Boolean = preferences.getBoolean(KEY_NOTIFICATION_PERMISSION_PROMPTED, false)

    override fun markPrompted() {
        preferences.putBoolean(
            KEY_NOTIFICATION_PERMISSION_PROMPTED,
            true,
            "保存通知权限提示标记失败",
        )
    }

    companion object {
        const val PREFERENCES_NAME = "player_permission_prefs"
        const val KEY_NOTIFICATION_PERMISSION_PROMPTED = "notification_permission_prompted"
    }
}

private fun hasNotificationPermission(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
    PackageManager.PERMISSION_GRANTED

@Composable
fun PlayerNotificationPermissionEffect(
    context: Context,
    isInPip: Boolean = false,
    playbackStarted: Boolean = true,
) {
    val store = remember(context) { SharedPreferencesNotificationPermissionStore(context) }
    val resumeScope = rememberCoroutineScope()
    var hasPermission by remember(context) { mutableStateOf(true) }
    var notificationsVisible by remember(context) { mutableStateOf(true) }
    var prompted by remember(store) { mutableStateOf(false) }
    var promptedLoaded by remember(store) { mutableStateOf(false) }
    var rationaleVisible by remember { mutableStateOf(false) }
    var ownsRationaleClaim by remember { mutableStateOf(false) }
    val releaseRationaleClaim: () -> Unit = {
        if (ownsRationaleClaim) {
            ownsRationaleClaim = false
            NotificationPermissionRationaleClaim.release()
        }
    }
    DisposableEffect(Unit) {
        onDispose { releaseRationaleClaim() }
    }
    val isRecording by ScreenRecordingState.isRecording.collectAsStateWithLifecycle()
    var recordingNoticeDismissed by remember { mutableStateOf(false) }
    val markPrompted: () -> Unit = {
        prompted = true
        store.markPrompted()
        BackgroundPlaybackNotificationPrompt.clear(context)
    }
    val launcher = rememberLauncherForActivityResult(
        contract = AppInitiatedRequestPermissionContract,
    ) {
        hasPermission = hasNotificationPermission(context)
        markPrompted()
        rationaleVisible = false
    }
    LaunchedEffect(store, context) {
        val loadedPrompted = withContext(Dispatchers.IO) {
            runCatching { store.isPrompted() }.getOrDefault(false)
        }
        val permission = withContext(Dispatchers.IO) { hasNotificationPermission(context) }
        val visible = withContext(Dispatchers.IO) {
            runCatching { areRecordingNotificationsVisible(context) }.getOrDefault(true)
        }
        prompted = loadedPrompted
        promptedLoaded = true
        hasPermission = permission
        notificationsVisible = visible
    }
    LifecycleResumeEffect(context) {
        resumeScope.launch {
            val permission = withContext(Dispatchers.IO) { hasNotificationPermission(context) }
            val visible = withContext(Dispatchers.IO) {
                runCatching { areRecordingNotificationsVisible(context) }.getOrDefault(true)
            }
            hasPermission = permission
            notificationsVisible = visible
        }
        onPauseOrDispose { }
    }
    LaunchedEffect(isRecording) {
        if (!isRecording) recordingNoticeDismissed = false
    }
    LaunchedEffect(isInPip, hasPermission, prompted, promptedLoaded, playbackStarted) {
        // 仅在用户产生真实播放意图且首选项读取完成后才展示通知权限说明，避免首次打开播放页即打断。
        val shouldShow = promptedLoaded &&
            !isInPip &&
            playbackStarted &&
            shouldShowRationale(
                hasPermission = hasPermission,
                sdkInt = Build.VERSION.SDK_INT,
                alreadyExplained = prompted,
            )
        if (shouldShow) {
            if (!rationaleVisible && NotificationPermissionRationaleClaim.tryClaim()) {
                ownsRationaleClaim = true
                rationaleVisible = true
            }
        } else if (rationaleVisible) {
            rationaleVisible = false
            releaseRationaleClaim()
        }
    }
    val showRecordingNotice = isRecording &&
        !isInPip &&
        !notificationsVisible &&
        !recordingNoticeDismissed
    if (showRecordingNotice) {
        RecordingNotificationMissingDialog(
            onStop = {
                runCatching {
                    context.applicationContext.startService(
                        ScreenRecordingService.stopIntent(context.applicationContext),
                    )
                }
            },
            onOpenSettings = {
                recordingNoticeDismissed = true
                openNotificationSettings(context.applicationContext)
            },
            onKeepRecording = { recordingNoticeDismissed = true },
        )
    } else if (rationaleVisible && !isInPip) {
        val requestPermission = {
            rationaleVisible = false
            releaseRationaleClaim()
            markPrompted()
            if (shouldRequestPermissionOnAllow(Build.VERSION.SDK_INT, hasPermission)) {
                launchAppInitiatedExternalActivity {
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
        PlayerNotificationPermissionDialog(
            onAllow = requestPermission,
            onLater = {
                rationaleVisible = false
                releaseRationaleClaim()
                markPrompted()
            },
        )
    }
}

private fun openNotificationSettings(context: Context) {
    val notificationIntent = markAppInitiatedExternalIntent(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
    PipModeState.markAppInitiatedActivityLaunch(pauseSuppression = false)
    val opened = launchAppInitiatedExternalActivity(suppressPause = false) {
        context.startActivity(notificationIntent)
    }
    if (!opened) {
        val fallbackIntent = markAppInitiatedExternalIntent(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        val fallbackOpened = launchAppInitiatedExternalActivity(suppressPause = false) {
            context.startActivity(fallbackIntent)
        }
        if (!fallbackOpened) {
            PipModeState.clearAppInitiatedActivityLaunch()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecordingNotificationMissingDialog(
    onStop: () -> Unit,
    onOpenSettings: () -> Unit,
    onKeepRecording: () -> Unit,
    returnFocusRequester: FocusRequester? = null,
) {
    AppAlertDialog(
        onDismissRequest = onKeepRecording,
        initialFocus = AlertDialogInitialFocus.DISMISS,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = appColors.surfaceElevated,
        titleContentColor = appColors.textPrimary,
        textContentColor = appColors.textSecondary,
        returnFocusRequester = returnFocusRequester,
        title = {
            Text(
                text = stringResource(R.string.player_recording_notification_missing_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Text(
                text = stringResource(R.string.player_recording_notification_missing_message),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        },
        confirmButton = {
            AppTextButton(
                onClick = onStop,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = appColors.error,
                    disabledContentColor = appColors.textTertiary,
                ),
                modifier = Modifier.heightIn(min = AppComponentTokens.TouchTarget),
            ) {
                Text(
                    text = stringResource(R.string.player_recording_notification_stop),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
        dismissButton = {
            FlowRow(
                verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
            ) {
                AppTextButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.heightIn(min = AppComponentTokens.TouchTarget),
                ) {
                    Text(
                        text = stringResource(R.string.player_recording_notification_settings),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                AppTextButton(
                    onClick = onKeepRecording,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = appColors.textSecondary,
                        disabledContentColor = appColors.textTertiary,
                    ),
                    modifier = Modifier.heightIn(min = AppComponentTokens.TouchTarget),
                ) {
                    Text(
                        text = stringResource(R.string.player_recording_notification_keep),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        },
    )
}

/**
 * 由挂件/磁贴后台拉起播放后的一次性前台通知权限引导宿主。
 * 在 MainActivity 根组合挂载，每次前台恢复读取并消费进程级标记；复用既有弹窗与权限请求守卫，
 * 与播放页引导经进程级互斥避免重复展示。
 */
@Composable
fun BackgroundPlaybackNotificationPromptEffect(
    context: Context,
    isInPip: Boolean = false,
) {
    val store = remember(context) { SharedPreferencesNotificationPermissionStore(context) }
    val resumeScope = rememberCoroutineScope()
    var rationaleVisible by remember { mutableStateOf(false) }
    var ownsRationaleClaim by remember { mutableStateOf(false) }
    val releaseRationaleClaim: () -> Unit = {
        if (ownsRationaleClaim) {
            ownsRationaleClaim = false
            NotificationPermissionRationaleClaim.release()
        }
    }
    DisposableEffect(store) {
        onDispose { releaseRationaleClaim() }
    }
    val launcher = rememberLauncherForActivityResult(
        contract = AppInitiatedRequestPermissionContract,
    ) {
        markPromptedForBackground(context, store)
        releaseRationaleClaim()
        rationaleVisible = false
    }
    LifecycleResumeEffect(context, isInPip) {
        if (!isInPip) {
            resumeScope.launch {
                val shouldShow = withContext(Dispatchers.IO) {
                    if (!BackgroundPlaybackNotificationPrompt.consumePersisted(context)) {
                        return@withContext false
                    }
                    val prompted = runCatching { store.isPrompted() }.getOrDefault(false)
                    val permission = hasNotificationPermission(context)
                    shouldShowRationale(
                        hasPermission = permission,
                        sdkInt = Build.VERSION.SDK_INT,
                        alreadyExplained = prompted,
                    )
                }
                if (shouldShow && !rationaleVisible && NotificationPermissionRationaleClaim.tryClaim()) {
                    ownsRationaleClaim = true
                    rationaleVisible = true
                }
            }
        }
        onPauseOrDispose { }
    }
    if (rationaleVisible && !isInPip) {
        val requestPermission = {
            rationaleVisible = false
            releaseRationaleClaim()
            markPromptedForBackground(context, store)
            if (shouldRequestPermissionOnAllow(Build.VERSION.SDK_INT, hasNotificationPermission(context))) {
                launchAppInitiatedExternalActivity {
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
        PlayerNotificationPermissionDialog(
            onAllow = requestPermission,
            onLater = {
                rationaleVisible = false
                releaseRationaleClaim()
                markPromptedForBackground(context, store)
            },
        )
    }
}

private fun markPromptedForBackground(context: Context, store: NotificationPermissionStore) {
    runCatching { store.markPrompted() }
        .onFailure { error -> AppLog.w("PlayerNotificationPermission", "写入通知引导标记失败", error) }
    BackgroundPlaybackNotificationPrompt.clear(context)
}

@Composable
internal fun PlayerNotificationPermissionDialog(
    onAllow: () -> Unit,
    onLater: () -> Unit,
    returnFocusRequester: FocusRequester? = null,
) {
    val allowStateDescription = stringResource(R.string.player_notification_allow_state)
    val laterStateDescription = stringResource(R.string.player_notification_later_state)
    AppAlertDialog(
        onDismissRequest = onLater,
        initialFocus = AlertDialogInitialFocus.CONFIRM,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = appColors.surfaceElevated,
        titleContentColor = appColors.textPrimary,
        textContentColor = appColors.textSecondary,
        returnFocusRequester = returnFocusRequester,
        title = {
            Text(
                text = stringResource(R.string.player_notification_rationale_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Text(
                text = stringResource(R.string.player_notification_rationale_message),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        },
        confirmButton = {
            AppTextButton(
                onClick = onAllow,
                modifier = Modifier
                    .heightIn(min = AppComponentTokens.TouchTarget)
                    .semantics { stateDescription = allowStateDescription },
            ) {
                Text(
                    text = stringResource(R.string.player_notification_allow),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
        dismissButton = {
            AppTextButton(
                onClick = onLater,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = appColors.textSecondary,
                    disabledContentColor = appColors.textTertiary,
                ),
                modifier = Modifier
                    .heightIn(min = AppComponentTokens.TouchTarget)
                    .semantics { stateDescription = laterStateDescription },
            ) {
                Text(
                    text = stringResource(R.string.player_notification_later),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}
