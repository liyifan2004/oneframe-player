/*
[INPUT]: 依赖 android.app.Activity、android.content（Context、Intent）、android.media.projection.MediaProjectionManager、android.os.Build、androidx.activity.compose.rememberLauncherForActivityResult、androidx.activity.result.contract.ActivityResultContracts、androidx.core.content.ContextCompat、androidx.lifecycle.compose.collectAsStateWithLifecycle；依赖 Compose（Composable、Stable、State、LaunchedEffect、getValue、mutableStateOf、remember、rememberCoroutineScope、rememberUpdatedState、rememberSaveable、setValue、LocalContext、ui.focus.FocusRequester、ui.res.stringResource/pluralStringResource）、ui.components（AppConfirmSheet、AppConfirmSheetTexts、rememberFocusReturnOnDismiss）、ui.notice（AppNotice、AppNoticeAction、AppNoticeController、AppNoticeTone、LocalAppNoticeController）、图标 AppIcons；依赖 R.string.player_record_* / player_recording_* 资源、recording 包（ScreenRecordingAudioMode、ScreenRecordingOutcome、ScreenRecordingPolicy、ScreenRecordingService、ScreenRecordingState）、util.AppLog、kotlinx.coroutines（Dispatchers、launch、withContext）与同包 PlayerHud、DeferredSharedPreferences、markAppInitiatedExternalIntent、launchAppInitiatedExternalActivity、shouldShowRecordingResult、isRecordingShareable、decideRecordingResultPresentation、nextPlayerNoticeId
[OUTPUT]: 导出 internal ScreenRecordingController、rememberScreenRecordingController 可组合控制器、rememberScreenRecordingResultEffect 结果反馈副作用（可分享保存结果经全局 AppNotice 带「分享」动作投递，失败类投递 DANGER 提示，其余走 HUD）与纯规则 shouldShowRecordingResult、isRecordingShareable、RecordingResultPresentation、decideRecordingResultPresentation
[POS]: ui/player 的屏幕录制入口。点击录制在 API 29+ 先经应用内守卫请求 RECORD_AUDIO 权限（已授予则跳过），再经 markAppInitiatedExternalIntent 叠加 NO_USER_ACTION 并通过 launchAppInitiatedExternalActivity 发起 MediaProjection 授权（标记抑制自动画中画），授权后启动无音频参数的 ScreenRecordingService 或发布失败/拒绝结果；权限被拒时经 PlayerRecordingAudioPermissionDeniedDialog 提供仅录画面或取消；API 26–28 先经 PlayerRecordingLegacyAudioDialog 提示「此系统版本不支持录制内部声音」，确认后进入同一授权流程。录制不采集麦克风、不展示麦克风选择流程；consentPending 与 showLegacyAudioDialog 使用 rememberSaveable 抵抗 Activity 重建；两个提示弹层均经非破坏性 AppConfirmSheet（AppConfirmSheetTexts 取既有四项资源、标题 heading 与正文 polite liveRegion 由组件提供、默认焦点在取消、下滑关闭等于取消），焦点归还在 rememberScreenRecordingController 调用点经 rememberFocusReturnOnDismiss(visible = showLegacyAudioDialog / showAudioPermissionDeniedDialog, restoreRequester = dialogReturnFocusRequester) 完成（该 FocusRequester 由调用方挂载在真实可见主播放键上，无 0dp 焦点锚点），控制器同时暴露该归还器。录屏分段结果文案经 plurals 资源；结果副作用经 DeferredSharedPreferences 在 Dispatchers.IO 读取并写回 player_recording_prefs 的 last_shown_result_id，读取完成前不重复提示，离开播放页期间产生的保存/失败结果在返回后只提示一次且不被丢弃；结果反馈经 RecordingResultPresentation 分流：可分享保存结果以唯一序号 id 投递 AppNotice.plain（AppNoticeAction 点击回调 onShareRecording 传回分段 URI，不抢占顶掉当前提示），FAILED / PERMISSION_DENIED 投递 AppNoticeTone.DANGER 提示，其余结果仍以 HUD 展示；保存成功文案说明正在加入媒体库「录屏」（由录制服务异步导入）。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liyifan.oneframe.R
import com.liyifan.oneframe.recording.ScreenRecordingAudioMode
import com.liyifan.oneframe.recording.ScreenRecordingOutcome
import com.liyifan.oneframe.recording.ScreenRecordingPolicy
import com.liyifan.oneframe.recording.ScreenRecordingResult
import com.liyifan.oneframe.recording.ScreenRecordingService
import com.liyifan.oneframe.recording.ScreenRecordingState
import com.liyifan.oneframe.ui.components.AppConfirmSheet
import com.liyifan.oneframe.ui.components.AppConfirmSheetTexts
import com.liyifan.oneframe.ui.components.rememberFocusReturnOnDismiss
import com.liyifan.oneframe.ui.notice.AppNotice
import com.liyifan.oneframe.ui.notice.AppNoticeAction
import com.liyifan.oneframe.ui.notice.AppNoticeController
import com.liyifan.oneframe.ui.notice.AppNoticeTone
import com.liyifan.oneframe.ui.notice.LocalAppNoticeController
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val RECORDING_PREFERENCES_NAME = "player_recording_prefs"
private const val KEY_LAST_SHOWN_RESULT_ID = "last_shown_result_id"
private const val TAG = "PlayerScreenRecording"

@Stable
internal class ScreenRecordingController(
    val isRecording: State<Boolean>,
    val onToggleRecording: () -> Unit,
    val dialogReturnFocusRequester: FocusRequester,
)

/** 是否展示录屏结果 HUD：异步读取已完成且该结果 id 尚未展示过。 */
internal fun shouldShowRecordingResult(
    currentResultId: Long,
    lastShownResultId: Long,
    preferencesLoaded: Boolean,
): Boolean = preferencesLoaded && currentResultId != lastShownResultId

/** 保存完成的录屏结果是否提供「分享」下一步：仅已保存且携带至少一个非空分段 URI 时为 true。 */
internal fun isRecordingShareable(
    outcome: ScreenRecordingOutcome,
    shareUris: List<String>,
): Boolean = when (outcome) {
    ScreenRecordingOutcome.SAVED,
    ScreenRecordingOutcome.SAVED_APP_STORAGE,
    -> shareUris.any { uri -> uri.isNotBlank() }
    ScreenRecordingOutcome.STARTED,
    ScreenRecordingOutcome.FAILED,
    ScreenRecordingOutcome.PERMISSION_DENIED,
    -> false
}

/** 录屏结果反馈通道：可分享保存结果走全局提示分享动作，失败类走 DANGER 提示，其余仍走 HUD。 */
internal enum class RecordingResultPresentation {
    SHARE_NOTICE,
    FAILURE_NOTICE,
    HUD,
}

internal fun decideRecordingResultPresentation(
    outcome: ScreenRecordingOutcome,
    shareUris: List<String>,
    canShare: Boolean,
): RecordingResultPresentation = when {
    canShare && isRecordingShareable(outcome, shareUris) -> RecordingResultPresentation.SHARE_NOTICE
    outcome == ScreenRecordingOutcome.FAILED ||
        outcome == ScreenRecordingOutcome.PERMISSION_DENIED -> RecordingResultPresentation.FAILURE_NOTICE
    else -> RecordingResultPresentation.HUD
}

@Composable
internal fun rememberScreenRecordingController(
    context: Context,
    dialogReturnFocusRequester: FocusRequester,
): ScreenRecordingController {
    val appContext = context.applicationContext ?: context
    val isRecording = ScreenRecordingState.isRecording.collectAsStateWithLifecycle()
    var consentPending by rememberSaveable { mutableStateOf(false) }
    var showLegacyAudioDialog by rememberSaveable { mutableStateOf(false) }
    val projectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        consentPending = false
        val data: Intent? = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val started = runCatching {
                ContextCompat.startForegroundService(
                    appContext,
                    ScreenRecordingService.startIntent(appContext, result.resultCode, data),
                )
            }.isSuccess
            if (!started) {
                ScreenRecordingState.publishOutcome(ScreenRecordingOutcome.FAILED)
            }
        } else {
            ScreenRecordingState.publishOutcome(ScreenRecordingOutcome.PERMISSION_DENIED)
        }
    }
    val launchProjectionConsent: () -> Unit = {
        val projectionManager = appContext.getSystemService(MediaProjectionManager::class.java)
        val captureIntent = runCatching {
            projectionManager?.createScreenCaptureIntent()?.let { intent ->
                markAppInitiatedExternalIntent(intent)
            }
        }.getOrNull()
        if (captureIntent == null) {
            consentPending = false
            ScreenRecordingState.publishOutcome(ScreenRecordingOutcome.FAILED)
        } else {
            val launched = launchAppInitiatedExternalActivity {
                projectionLauncher.launch(captureIntent)
            }
            if (!launched) {
                consentPending = false
                ScreenRecordingState.publishOutcome(ScreenRecordingOutcome.FAILED)
            }
        }
    }
    var showAudioPermissionDeniedDialog by rememberSaveable { mutableStateOf(false) }
    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = AppInitiatedRequestPermissionContract,
    ) { granted ->
        if (granted) {
            consentPending = true
            launchProjectionConsent()
        } else {
            consentPending = false
            showAudioPermissionDeniedDialog = true
        }
    }
    val launchConsentWithInternalAudioPermission: () -> Unit = {
        consentPending = true
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            launchProjectionConsent()
        } else {
            // 内部播放采集的配置构建要求录音权限；应用不采集麦克风。
            val launched = launchAppInitiatedExternalActivity {
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
            if (!launched) {
                consentPending = false
                ScreenRecordingState.publishOutcome(ScreenRecordingOutcome.FAILED)
            }
        }
    }
    val onToggleRecording: () -> Unit = {
        if (ScreenRecordingState.isRecording.value) {
            val stopped = runCatching {
                appContext.startService(ScreenRecordingService.stopIntent(appContext))
            }.isSuccess
            if (!stopped) {
                ScreenRecordingState.publishOutcome(ScreenRecordingOutcome.FAILED)
            }
        } else if (!consentPending) {
            if (ScreenRecordingPolicy.audioMode(Build.VERSION.SDK_INT) == ScreenRecordingAudioMode.INTERNAL_PLAYBACK) {
                launchConsentWithInternalAudioPermission()
            } else {
                showLegacyAudioDialog = true
            }
        }
    }
    if (showLegacyAudioDialog) {
        PlayerRecordingLegacyAudioDialog(
            onConfirm = {
                showLegacyAudioDialog = false
                consentPending = true
                launchProjectionConsent()
            },
            onDismiss = { showLegacyAudioDialog = false },
        )
    }
    if (showAudioPermissionDeniedDialog) {
        PlayerRecordingAudioPermissionDeniedDialog(
            onRecordVideoOnly = {
                showAudioPermissionDeniedDialog = false
                consentPending = true
                launchProjectionConsent()
            },
            onDismiss = { showAudioPermissionDeniedDialog = false },
        )
    }
    rememberFocusReturnOnDismiss(
        visible = showLegacyAudioDialog,
        restoreRequester = dialogReturnFocusRequester,
    )
    rememberFocusReturnOnDismiss(
        visible = showAudioPermissionDeniedDialog,
        restoreRequester = dialogReturnFocusRequester,
    )
    return ScreenRecordingController(
        isRecording = isRecording,
        onToggleRecording = onToggleRecording,
        dialogReturnFocusRequester = dialogReturnFocusRequester,
    )
}

@Composable
private fun PlayerRecordingLegacyAudioDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    PlayerRecordingNoticeDialog(
        notice = PlayerRecordingNotice(
            titleRes = R.string.player_record_internal_audio_unsupported_title,
            messageRes = R.string.player_record_internal_audio_unsupported_message,
            confirmRes = R.string.player_record_internal_audio_unsupported_continue,
            dismissRes = R.string.player_record_internal_audio_unsupported_cancel,
        ),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

@Composable
private fun PlayerRecordingAudioPermissionDeniedDialog(
    onRecordVideoOnly: () -> Unit,
    onDismiss: () -> Unit,
) {
    PlayerRecordingNoticeDialog(
        notice = PlayerRecordingNotice(
            titleRes = R.string.player_record_audio_permission_denied_title,
            messageRes = R.string.player_record_audio_permission_denied_message,
            confirmRes = R.string.player_record_internal_audio_unsupported_continue,
            dismissRes = R.string.player_record_internal_audio_unsupported_cancel,
        ),
        onConfirm = onRecordVideoOnly,
        onDismiss = onDismiss,
    )
}

private data class PlayerRecordingNotice(
    val titleRes: Int,
    val messageRes: Int,
    val confirmRes: Int,
    val dismissRes: Int,
)

@Composable
private fun PlayerRecordingNoticeDialog(
    notice: PlayerRecordingNotice,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppConfirmSheet(
        texts = AppConfirmSheetTexts(
            title = stringResource(notice.titleRes),
            message = stringResource(notice.messageRes),
            confirmText = stringResource(notice.confirmRes),
            dismissText = stringResource(notice.dismissRes),
        ),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

private class RecordingNoticeSink(
    val noticeController: AppNoticeController,
    val shareActionLabel: String,
)

@Composable
private fun rememberRecordingResultText(current: ScreenRecordingResult): String {
    val segmentCount = current.segmentCount.coerceAtLeast(1)
    val segmented = current.isSegmented || current.segmentCount > 1
    return when (current.outcome) {
        ScreenRecordingOutcome.STARTED -> stringResource(R.string.player_record_screen_started)
        ScreenRecordingOutcome.SAVED -> if (segmented) {
            pluralStringResource(R.plurals.player_record_screen_saved_segments, segmentCount, segmentCount)
        } else {
            stringResource(R.string.player_record_screen_saved)
        }
        ScreenRecordingOutcome.SAVED_APP_STORAGE -> if (segmented) {
            pluralStringResource(
                R.plurals.player_record_screen_saved_segments_app_storage,
                segmentCount,
                segmentCount,
            )
        } else {
            stringResource(R.string.player_record_screen_saved_app_storage)
        }
        ScreenRecordingOutcome.FAILED -> stringResource(R.string.player_record_screen_failed)
        ScreenRecordingOutcome.PERMISSION_DENIED -> stringResource(R.string.player_record_screen_permission_denied)
    }
}

private fun postRecordingResult(
    current: ScreenRecordingResult,
    text: String,
    sink: RecordingNoticeSink,
    onShareRecording: ((List<String>) -> Unit)?,
    showHud: (PlayerHud) -> Unit,
) {
    when (
        decideRecordingResultPresentation(
            outcome = current.outcome,
            shareUris = current.shareUris,
            canShare = onShareRecording != null,
        )
    ) {
        RecordingResultPresentation.SHARE_NOTICE -> {
            val handler = onShareRecording ?: return
            val shareUris = current.shareUris
            sink.noticeController.post(
                AppNotice.plain(
                    id = nextPlayerNoticeId("player-recording-share"),
                    text = text,
                    // handler 在点击时才读取最新回调：旋转后指向新组合的 context / activity。
                    action = AppNoticeAction(label = sink.shareActionLabel) { handler(shareUris) },
                ),
            )
        }
        RecordingResultPresentation.FAILURE_NOTICE -> {
            sink.noticeController.post(
                AppNotice.plain(
                    id = nextPlayerNoticeId("player-recording-failure"),
                    text = text,
                    tone = AppNoticeTone.DANGER,
                ),
            )
        }
        RecordingResultPresentation.HUD -> showHud(PlayerHud(AppIcons.Videocam, text))
    }
}

@Composable
internal fun rememberScreenRecordingResultEffect(
    showHud: (PlayerHud) -> Unit,
    onShareRecording: ((List<String>) -> Unit)? = null,
) {
    val result by ScreenRecordingState.result.collectAsStateWithLifecycle()
    val noticeController = LocalAppNoticeController.current
    val shareActionLabel = stringResource(R.string.player_record_screen_share_action)
    val noticeSink = remember(noticeController, shareActionLabel) {
        RecordingNoticeSink(noticeController, shareActionLabel)
    }
    val currentOnShareRecording by rememberUpdatedState(onShareRecording)
    val context = LocalContext.current
    val ioScope = rememberCoroutineScope()
    val preferences = remember(context.applicationContext) {
        DeferredSharedPreferences(context.applicationContext, RECORDING_PREFERENCES_NAME)
    }
    var lastShownResultId by rememberSaveable { mutableStateOf(0L) }
    var persistedResultId by remember { mutableStateOf(0L) }
    var persistedResultIdLoaded by remember { mutableStateOf(false) }
    val currentResult = result
    val resultText = if (currentResult != null) rememberRecordingResultText(currentResult) else ""
    LaunchedEffect(preferences) {
        persistedResultId = withContext(Dispatchers.IO) {
            runCatching { preferences.getLong(KEY_LAST_SHOWN_RESULT_ID, 0L) }
                .onFailure { AppLog.w(TAG, "读取录屏结果提示记录失败", it) }
                .getOrDefault(0L)
        }
        persistedResultIdLoaded = true
    }
    LaunchedEffect(currentResult?.id, persistedResultIdLoaded, noticeController) {
        val current = currentResult ?: return@LaunchedEffect
        val baselineResultId = maxOf(persistedResultId, lastShownResultId)
        if (!shouldShowRecordingResult(current.id, baselineResultId, persistedResultIdLoaded)) {
            return@LaunchedEffect
        }
        lastShownResultId = current.id
        ioScope.launch(Dispatchers.IO) {
            runCatching {
                preferences.edit().putLong(KEY_LAST_SHOWN_RESULT_ID, current.id).apply()
            }.onFailure { AppLog.w(TAG, "写入录屏结果提示记录失败", it) }
        }
        postRecordingResult(
            current = current,
            text = resultText,
            sink = noticeSink,
            // 包一层：动作点击时才读取 currentOnShareRecording 的最新值，不绑定投递时的旧闭包。
            onShareRecording = currentOnShareRecording?.let { { uris: List<String> -> currentOnShareRecording?.invoke(uris) } },
            showHud = showHud,
        )
    }
}
