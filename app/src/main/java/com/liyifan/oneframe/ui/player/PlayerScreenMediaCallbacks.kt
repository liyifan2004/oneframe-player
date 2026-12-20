/*
[INPUT]: 依赖 android.app.Activity、android.content.Context、android.net.Uri、Compose 图标（OpenInNew、PhotoCamera、Share）、Media3 PlayerView/UnstableApi、kotlinx.coroutines（CoroutineScope、Dispatchers、SupervisorJob、launch、withContext）、data.MediaItemEntity、domain（MediaFileSharePolicy、MediaType）、R.string.player_capture_*、player_hud_*、player_share_position、player_record_screen_share_subject 资源、recording.ScreenRecordingPolicy 与同包 PlayerCapture/CaptureResult、PlayerHud、PlayerScreenState、PlayerShareText、PlayerMediaSharePolicy、MediaFileActionOutcome、launchShareMediaFile、launchShareMediaFiles、launchOpenMediaExternally、launchShareMediaLink、launchShareText、launchOpenUriInBrowser
[OUTPUT]: 导出 internal capturePlayerFrame（成功可回调 onSuccess，失败 HUD）、shareCapturedImage（可选 scope）、shareRecordedVideos（录屏分段分享）、sharePlaybackPosition、shareMediaFile、openMediaExternally 动作函数
[POS]: ui/player 的播放页媒体动作回调集合。PlayerScreen 绑定上下文、当前条目、PlayerView 与 showHud 为截图、截图分享、录屏分享、分享时间点、分享文件与外部打开回调；分享时间点经 launchShareText 走统一外部动作守卫；经历 PlayerMediaSharePolicy 将网络直链分流为「分享链接」与「浏览器打开」，本地媒体的 ContentResolver.getType 查询下沉 Dispatchers.IO，分享/外部打开经协程调用挂起函数 launchShareMediaFile/launchOpenMediaExternally 在 IO 线程完成 file:// 净化，不阻塞主线程，回主线程启动分享/打开与 HUD 提示；shareCapturedImage 在传入 scope 或文件级主线程作用域内协程调用；全部外部 Action 经 PlayerMediaFileActions 叠加 FLAG_ACTIVITY_NO_USER_ACTION 并标记应用内主动启动抑制；截图占用经 PlayerScreenState.setCapturing 更新；成功结果交由播放页全局提示呈现分享下一步；不持有长期状态、不触碰播放引擎。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.MediaFileSharePolicy
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.recording.ScreenRecordingPolicy
import com.liyifan.oneframe.ui.theme.AppIcons
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@androidx.annotation.OptIn(UnstableApi::class)
internal fun capturePlayerFrame(
    context: Context,
    playerView: PlayerView?,
    title: String,
    ui: PlayerScreenState,
    scope: CoroutineScope,
    showHud: (PlayerHud) -> Unit,
    onSuccess: ((CaptureResult.Success) -> Unit)? = null,
) {
    if (ui.isCapturing) return
    if (playerView == null) {
        showHud(
            PlayerHud(
                AppIcons.PhotoCamera,
                context.getString(R.string.player_capture_unavailable),
            ),
        )
        return
    }
    ui.applyCapturing(true)
    PlayerCapture.captureFrame(
        context = context,
        playerView = playerView,
        title = title,
        scope = scope,
        onResult = { result ->
            ui.applyCapturing(false)
            when (result) {
                is CaptureResult.Success -> {
                    if (onSuccess != null) {
                        onSuccess(result)
                    } else {
                        showHud(PlayerHud(AppIcons.PhotoCamera, result.message))
                    }
                }
                is CaptureResult.Failure -> {
                    showHud(PlayerHud(AppIcons.PhotoCamera, result.message))
                }
            }
        },
    )
}

internal fun shareCapturedImage(
    context: Context,
    activity: Activity?,
    uri: Uri,
    showHud: (PlayerHud) -> Unit,
    scope: CoroutineScope? = null,
) {
    val subject = context.getString(R.string.player_capture_share_subject)
    (scope ?: mediaActionScope).launch {
        val outcome = launchShareMediaFile(
            context = context,
            activity = activity,
            uri = uri,
            mimeType = "image/png",
            subject = subject,
        )
        if (outcome == MediaFileActionOutcome.FAILED) {
            showHud(
                PlayerHud(
                    AppIcons.Share,
                    context.getString(R.string.player_hud_share_failed_open),
                ),
            )
        }
    }
}

internal fun shareRecordedVideos(
    context: Context,
    activity: Activity?,
    uris: List<String>,
    showHud: (PlayerHud) -> Unit,
    scope: CoroutineScope? = null,
) {
    val parsedUris = uris.mapNotNull { raw -> runCatching { Uri.parse(raw) }.getOrNull() }
    if (parsedUris.isEmpty()) return
    val subject = context.getString(R.string.player_record_screen_share_subject)
    (scope ?: mediaActionScope).launch {
        val outcome = launchShareMediaFiles(
            context = context,
            activity = activity,
            uris = parsedUris,
            mimeType = ScreenRecordingPolicy.MIME_TYPE,
            subject = subject,
        )
        if (outcome != MediaFileActionOutcome.STARTED) {
            showHud(
                PlayerHud(
                    AppIcons.Share,
                    context.getString(R.string.player_hud_share_failed_open),
                ),
            )
        }
    }
}

internal fun sharePlaybackPosition(
    context: Context,
    activity: Activity?,
    item: MediaItemEntity,
    positionMs: Long,
    durationMs: Long,
    showHud: (PlayerHud) -> Unit,
) {
    val shareTitle = item.title
    val shareFileName = item.fileName
    val shareDurationMs = durationMs.takeIf { it > 0L } ?: item.durationMs
    val shareText = PlayerShareText.buildSharePositionBody(
        context = context,
        title = shareTitle,
        fileName = shareFileName,
        relativePath = item.relativePath,
        positionMs = positionMs,
        durationMs = shareDurationMs,
    )
    val outcome = launchShareText(
        context = context,
        activity = activity,
        text = shareText,
        subject = PlayerShareText.buildSharePositionSubject(context, shareTitle, shareFileName),
        chooserTitle = context.getString(R.string.player_share_position),
    )
    if (outcome == MediaFileActionOutcome.FAILED) {
        showHud(
            PlayerHud(
                AppIcons.Share,
                context.getString(R.string.player_hud_share_failed_open),
            ),
        )
    }
}

internal fun shareMediaFile(
    context: Context,
    activity: Activity?,
    item: MediaItemEntity,
    showHud: (PlayerHud) -> Unit,
    scope: CoroutineScope,
) {
    val uri = Uri.parse(item.uri)
    if (PlayerMediaSharePolicy.isNetworkMediaUri(item.uri)) {
        val subject = PlayerShareText.buildShareFileSubject(context, item.title, item.fileName)
        val outcome = launchShareMediaLink(context, activity, uri, subject)
        if (outcome == MediaFileActionOutcome.FAILED) {
            showHud(
                PlayerHud(
                    AppIcons.Share,
                    context.getString(R.string.player_hud_share_link_failed),
                ),
            )
        }
        return
    }
    scope.launch {
        val mimeType = withContext(Dispatchers.IO) {
            resolveMediaMimeType(context, uri, item.mediaType)
        }
        val subject = PlayerShareText.buildShareFileSubject(context, item.title, item.fileName)
        val outcome = launchShareMediaFile(context, activity, uri, mimeType, subject)
        if (outcome == MediaFileActionOutcome.FAILED) {
            showHud(
                PlayerHud(
                    AppIcons.Share,
                    context.getString(R.string.player_hud_share_file_failed),
                ),
            )
        }
    }
}

internal fun openMediaExternally(
    context: Context,
    activity: Activity?,
    item: MediaItemEntity,
    showHud: (PlayerHud) -> Unit,
    scope: CoroutineScope,
) {
    val uri = Uri.parse(item.uri)
    if (PlayerMediaSharePolicy.isNetworkMediaUri(item.uri)) {
        when (launchOpenUriInBrowser(context, activity, uri)) {
            MediaFileActionOutcome.STARTED -> Unit
            MediaFileActionOutcome.NO_HANDLER -> showHud(
                PlayerHud(
                    AppIcons.OpenInNew,
                    context.getString(R.string.player_hud_no_browser),
                ),
            )
            MediaFileActionOutcome.FAILED -> showHud(
                PlayerHud(
                    AppIcons.OpenInNew,
                    context.getString(R.string.player_hud_open_browser_failed),
                ),
            )
        }
        return
    }
    scope.launch {
        val mimeType = withContext(Dispatchers.IO) {
            resolveMediaMimeType(context, uri, item.mediaType)
        }
        when (val outcome = launchOpenMediaExternally(context, activity, uri, mimeType)) {
            MediaFileActionOutcome.STARTED -> Unit
            MediaFileActionOutcome.NO_HANDLER -> showHud(
                PlayerHud(
                    AppIcons.OpenInNew,
                    context.getString(R.string.player_hud_no_app_open),
                ),
            )
            MediaFileActionOutcome.FAILED -> showHud(
                PlayerHud(
                    AppIcons.OpenInNew,
                    context.getString(R.string.player_hud_open_failed),
                ),
            )
        }
    }
}

private fun resolveMediaMimeType(context: Context, uri: Uri, mediaType: MediaType): String {
    val detectedMime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
    return MediaFileSharePolicy.resolveMimeType(detectedMime, mediaType)
}

private val mediaActionScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
