/*
[INPUT]: 依赖 android.appwidget.AppWidgetProvider/AppWidgetManager、android.content.Context/Intent/ComponentName、android.app.PendingIntent、android.content.res.ColorStateList、android.net.Uri、android.os.Build/Bundle/Handler/Looper、util.AppLog、util.withAppLocale、android.view.View、android.widget.RemoteViews、Media3 Player、MainActivity、OneFrameApplication、R（widget_*、widget_toggle_* 字符串与 ic_widget_play/ic_widget_pause 图标）、data.AppLanguageStore/MediaItemEntity/ContentResolverMediaAccessChecker/MediaAccessState/AppPreferences/PlaybackStateSnapshot/PlaybackStateSnapshotStore、domain.AppAppearance/AppLanguage/AppSettings/DynamicShortcutPolicy/ExternalFilePolicy/PlayerLaunchRoute/PlayerLaunchRoutePolicy/WidgetPolicy/WidgetPlaybackPolicy/WidgetPlaybackAction/WidgetPlaybackIcon/PlaybackResumePolicy/PlaybackRestartPolicy/PlaybackRestartAction/SpeedScopePolicy、playback.PlaybackEngine 与 playback.PlaybackService、同包 resolveWidgetThemeStyle/readWidgetPlaybackSettings/applyWidgetPlaybackSettings/widgetPlaybackSettings 及 kotlinx.coroutines（delay、withTimeoutOrNull、Dispatchers、withContext）
[OUTPUT]: 导出 ContinueWatchingWidgetProvider（桌面继续播放小组件，含 ACTION_TOGGLE_PLAYBACK 播放/暂停按钮广播）及其 companion 方法 updateAll(context)
[POS]: widget 子包的唯一桌面挂件入口。冷启动播放（PLAY_CURRENT 的 prepare/play 与 PLAY_TARGET 的 prepareAndPlay 前）经同包 WidgetPlaybackInitialization 读取 AppSettingsRepository 并应用 appVolumeLevel、均衡器状态与首选音轨/字幕语言，再执行播放；启动播放前经 ui.player.BackgroundPlaybackNotificationPrompt.markIfNeeded 在 Android 13+ 未授权 POST_NOTIFICATIONS 时置位一次性前台通知引导标记，不改变播放行为。AndroidManifest 注册不导出的 receiver 后由用户重加/调整挂件、系统广播或应用内事件触发 onUpdate（widget info updatePeriodMillis=0，不再 30 分钟周期唤醒）；onAppWidgetOptionsChanged 读取新 options 的 OPTION_APPWIDGET_MIN_HEIGHT 经 isCompactWidgetHeight 判定紧凑布局后仅针对该实例走同一 goAsync 刷新（8 秒 withTimeoutOrNull 保护，compact 纳入签名使 compact 布局与更新时间随尺寸刷新）；goAsync 工作负载收敛到共享 SupervisorJob 作用域并以 8 秒 withTimeoutOrNull 保护，在 IO 协程调用 MediaRepository.getRecentHistory(20) 取有界历史，筛选最新未播完条目，经 WidgetPolicy 计算标题截断/百分比/时钟并用 withAppLocale 包装后的上下文按当前应用语言生成中英文文案填充 RemoteViews（签名纳入当前应用语言，切换语言后即使内容不变也重绘）；有可续播条目时整卡点按经 DynamicShortcutPolicy.deepLinkFor 生成 oneframe://player/{id} 以 ACTION_VIEW 深链直达播放页，空态或失败回退打开 MainActivity 首页；按钮状态经 WidgetPlaybackPolicy 结合进程内轻量快照 PlaybackStateSnapshotStore（onUpdate 不触碰 PlaybackEngine，避免冷启动主线程构造 ExoPlayer）解析，有可播放媒体时显示播放/暂停 ImageButton 并按 WidgetThemeStyle.iconColor 以 setColorFilter 着色（内容描述带媒体标题）并通过显式广播 Action 控制应用级 PlaybackEngine：播放中暂停，已加载媒体未播放时经 PlaybackRestartPolicy 在 STATE_IDLE 先 prepare()、在 STATE_ENDED 先 seekToDefaultPosition() 回到开头，再经 PlaybackService.ensureRunning 拉起服务后 play()（准备失败不拉起服务直接转交前台播放页；服务拉起后 play() 抛错立即停止服务并回退打开页面，避免留下未进入前台的服务），无媒体时在 IO 协程读取同一可续播历史目标经 PlaybackResumePolicy 续播起点与 SpeedScopePolicy 倍速调用 prepareAndPlay 并写入 mediaId=item.id 供 PlaybackService 后台进度落盘定位媒体（prepareAndPlay 抛错时停止新拉起的服务并回退打开页面）；每次播放动作与主线程挂件刷新均回写 PlaybackStateSnapshotStore；后台拉起服务被系统拒绝时或播放失败时不播放/停止新服务，按 PlayerLaunchRoutePolicy 优先携带 oneframe://player/{mediaId} 深链（PLAY_TARGET 用 target.id、PLAY_CURRENT 读当前 mediaId）打开 MainActivity 保留续播，仅 mediaId 为空或外部媒体才回退受支持外部 URI（失败记录 AppLog 原因），无历史/无媒体隐藏按钮只显示空态，失败回退打开 MainActivity；任何查询、渲染或广播异常记录 AppLog 后回退空态文案，不崩溃。挂件配色经 resolveWidgetThemeStyle 按设置 appearance（模式 × 强调色，SYSTEM 按系统明暗解析）动态映射三档模式背景 drawable（widget_background_light/dark/black，BLACK 纯黑底）与文字/图标/进度色，图标对挂件背景不足 3:1 回退 textPrimary，API 31+ 同时设置进度 tint（高对比派生填充 + 高对比 inactiveTrack 底轨，底轨对挂件背景 ≥3:1、填充对底轨 ≥3:1）；API 26–30 进度条使用 widget_progress_drawable 固定高对比中性色（底轨对三档模式表面 ≥3:1、填充对底轨 ≥3:1），不依赖系统明暗与 App 主题是否一致，values/widget_colors.xml 与 values-night/widget_colors.xml 保持主题色资源同步；更新入口 updateAll 做 600ms 防抖合并，防抖等待、AppWidgetManager.getAppWidgetIds 与刷新广播均移出主线程到 workScope 执行，主线程调用时仅在播放器已观测或播放服务运行中才写快照；onUpdate 按实例紧凑高度隐藏更新时间并跳过内容未变化的实例；自定义 ACTION_TOGGLE_PLAYBACK 广播在 onReceive 中立即 goAsync，在 workScope IO 协程读取私有随机令牌校验（第三方显式广播被忽略）、finally 中 finish，随后经主线程执行播放切换并在 IO 读取挂件播放设置；续播前检查目标媒体可访问性，失败时在挂件字幕区域短暂显示错误文案（4 秒后自动刷新），错误文案与到期时间以单个原子引用发布避免并发读写错配。根节点 contentDescription 由 widget_content_description_format 动态生成标题与进度摘要。 挂件 PLAY_TARGET 经 engine.prepareAndPlay 标记播放会话来源为自动续播。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.RemoteViews
import androidx.media3.common.Player
import com.liyifan.oneframe.MainActivity
import com.liyifan.oneframe.OneFrameApplication
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.AppLanguageStore
import com.liyifan.oneframe.data.AppPreferences
import com.liyifan.oneframe.data.ContentResolverMediaAccessChecker
import com.liyifan.oneframe.data.MediaAccessState
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.PlaybackStateSnapshot
import com.liyifan.oneframe.data.PlaybackStateSnapshotStore
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppLanguage
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.DynamicShortcutPolicy
import com.liyifan.oneframe.domain.ExternalFilePolicy
import com.liyifan.oneframe.domain.PlaybackRestartAction
import com.liyifan.oneframe.domain.PlaybackRestartPolicy
import com.liyifan.oneframe.domain.PlaybackResumePolicy
import com.liyifan.oneframe.domain.PlaybackSessionSource
import com.liyifan.oneframe.domain.PlayerLaunchRoute
import com.liyifan.oneframe.domain.PlayerLaunchRoutePolicy
import com.liyifan.oneframe.domain.SpeedScopePolicy
import com.liyifan.oneframe.domain.WidgetPlaybackAction
import com.liyifan.oneframe.domain.WidgetPlaybackIcon
import com.liyifan.oneframe.domain.WidgetPlaybackPolicy
import com.liyifan.oneframe.domain.WidgetPolicy
import com.liyifan.oneframe.playback.PlaybackEngine
import com.liyifan.oneframe.playback.PlaybackService
import com.liyifan.oneframe.ui.player.BackgroundPlaybackNotificationPrompt
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.util.withAppLocale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

class ContinueWatchingWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        launchWidgetRefresh(
            context = context,
            appWidgetManager = appWidgetManager,
            appWidgetIds = appWidgetIds,
            compactOverrides = emptyMap(),
        )
    }

    /**
     * 调整挂件尺寸后读取系统传入的新 options，按该实例的紧凑高度重绘，
     * compact 布局与更新时间随尺寸立即刷新；沿用 goAsync 与 8 秒超时保护。
     */
    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val minHeightDp = newOptions.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        launchWidgetRefresh(
            context = context,
            appWidgetManager = appWidgetManager,
            appWidgetIds = intArrayOf(appWidgetId),
            compactOverrides = mapOf(appWidgetId to WidgetPolicy.isCompactWidgetHeight(minHeightDp)),
        )
    }

    private fun launchWidgetRefresh(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
        compactOverrides: Map<Int, Boolean>,
    ) {
        if (appWidgetIds.isEmpty()) return
        val appContext = context.applicationContext
        val localizedContext = appContext.withAppLocale()
        val appLanguage = AppLanguageStore.current(appContext)
        val playback = readPlaybackStateSnapshot()
        val pendingResult = goAsync()
        workScope.launch {
            try {
                withTimeoutOrNull(WORK_TIMEOUT_MS) {
                    val snapshot = try {
                        querySnapshot(appContext, localizedContext, playback)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        AppLog.w(TAG, "读取挂件快照失败", error)
                        emptySnapshot(localizedContext, playback)
                    }
                    val errorMessage = activeWidgetError()
                    val style = try {
                        resolveWidgetThemeStyle(appContext)
                    } catch (error: Exception) {
                        AppLog.w(TAG, "解析挂件主题失败", error)
                        widgetThemeStyle(AppAppearance())
                    }
                    for (appWidgetId in appWidgetIds) {
                        val compact = compactOverrides[appWidgetId]
                            ?: isCompactWidget(appWidgetManager, appWidgetId)
                        val signature = snapshotSignature(
                            snapshot = snapshot,
                            compact = compact,
                            style = style,
                            errorMessage = errorMessage,
                            appLanguage = appLanguage,
                        )
                        if (lastRenderedSignatures[appWidgetId] == signature) continue
                        val views = try {
                            buildViews(
                                context = localizedContext,
                                snapshot = snapshot,
                                style = style,
                                compact = compact,
                                errorMessage = errorMessage,
                            )
                        } catch (error: Exception) {
                            AppLog.w(TAG, "构建挂件视图失败 id=$appWidgetId", error)
                            null
                        }
                        if (views == null) continue
                        try {
                            appWidgetManager.updateAppWidget(appWidgetId, views)
                            lastRenderedSignatures[appWidgetId] = signature
                        } catch (error: Exception) {
                            AppLog.w(TAG, "更新挂件实例失败 id=$appWidgetId", error)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            lastRenderedSignatures.remove(appWidgetId)
        }
        super.onDeleted(context, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_TOGGLE_PLAYBACK) {
            val appContext = context.applicationContext
            val pendingResult = goAsync()
            workScope.launch {
                try {
                    val expectedToken = toggleToken(appContext)
                    if (intent.getStringExtra(EXTRA_TOGGLE_TOKEN) != expectedToken) {
                        AppLog.w(TAG, "忽略未携带有效令牌的挂件播放广播")
                        return@launch
                    }
                    withTimeoutOrNull(WORK_TIMEOUT_MS) {
                        withContext(Dispatchers.Main.immediate) {
                            performToggle(appContext)
                        }
                    }
                    try {
                        updateAll(appContext)
                    } catch (error: Exception) {
                        AppLog.w(TAG, "刷新挂件失败", error)
                    }
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    AppLog.e(TAG, "处理挂件播放切换失败", error)
                    showWidgetError(
                        appContext,
                        appContext.withAppLocale().getString(R.string.widget_playback_failed),
                    )
                } finally {
                    pendingResult.finish()
                }
            }
            return
        }
        super.onReceive(context, intent)
    }

    private suspend fun performToggle(context: Context) {
        val localizedContext = context.withAppLocale()
        val application = context.applicationContext as? OneFrameApplication
        if (application == null) {
            openApp(context)
            return
        }
        val engine = try {
            application.container.playbackEngine
        } catch (error: Exception) {
            AppLog.w(TAG, "获取播放引擎失败", error)
            null
        }
        if (engine == null) {
            openApp(context)
            return
        }
        PlaybackStateSnapshotStore.noteEngineObserved()
        val settings = withContext(Dispatchers.IO) {
            readWidgetPlaybackSettings(context)
        }
        val player = engine.player
        val playback = capturePlaybackState(player)
        recordPlaybackSnapshot(playback)
        val loadedAction = WidgetPlaybackPolicy.resolveAction(
            isPlaying = playback.isPlaying,
            hasLoadedMedia = playback.hasLoadedMedia,
            hasResumableTarget = false,
        )
        if (loadedAction != WidgetPlaybackAction.OPEN_APP) {
            performPlayerAction(context, engine, loadedAction, target = null, settings = settings)
            return
        }
        val target = withContext(Dispatchers.IO) {
            try {
                queryResumableTarget(context)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLog.w(TAG, "读取挂件续播目标失败", error)
                null
            }
        }
        val action = WidgetPlaybackPolicy.resolveAction(
            isPlaying = playback.isPlaying,
            hasLoadedMedia = playback.hasLoadedMedia,
            hasResumableTarget = target != null,
        )
        if (target == null || action == WidgetPlaybackAction.OPEN_APP) {
            openApp(context)
            return
        }
        if (action == WidgetPlaybackAction.PLAY_TARGET && !isTargetAccessible(context, target)) {
            AppLog.w(TAG, "挂件续播目标不可访问 mediaId=${target.id}")
            showWidgetError(
                context,
                localizedContext.getString(R.string.widget_playback_unavailable),
            )
            return
        }
        try {
            performPlayerAction(context, engine, action, target, settings)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLog.w(TAG, "执行挂件播放操作失败", error)
            showWidgetError(
                context,
                localizedContext.getString(R.string.widget_playback_failed),
            )
        }
    }

    private suspend fun isTargetAccessible(context: Context, target: MediaItemEntity): Boolean = try {
        val state = withContext(Dispatchers.IO) {
            ContentResolverMediaAccessChecker(context).check(target)
        }
        state != MediaAccessState.MISSING
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        AppLog.w(TAG, "检查挂件目标可访问性失败 mediaId=${target.id}", error)
        true
    }

    private fun performPlayerAction(
        context: Context,
        engine: PlaybackEngine,
        action: WidgetPlaybackAction,
        target: MediaItemEntity?,
        settings: AppSettings?,
    ) {
        val player = engine.player
        when (action) {
            WidgetPlaybackAction.PAUSE -> {
                player.pause()
                recordPlaybackSnapshot(player)
            }

            WidgetPlaybackAction.PLAY_CURRENT -> {
                val mediaId = currentMediaId(player)
                val mediaUri = currentMediaUri(player)
                settings?.let {
                    applyWidgetPlaybackSettings(
                        engine = engine,
                        settings = widgetPlaybackSettings(it),
                        resetTrackSelection = false,
                    )
                }
                if (!preparePlayerForPlayback(player)) {
                    openApp(context, mediaId = mediaId, mediaUri = mediaUri)
                    return
                }
                BackgroundPlaybackNotificationPrompt.markIfNeeded(context)
                val wasRunning = PlaybackService.isRunning()
                if (!PlaybackService.ensureRunning(context)) {
                    openApp(context, mediaId = mediaId, mediaUri = mediaUri)
                    return
                }
                try {
                    player.play()
                    recordPlaybackSnapshot(player)
                } catch (error: RuntimeException) {
                    AppLog.w(TAG, "挂件继续播放失败", error)
                    if (!wasRunning) PlaybackService.stop(context)
                    openApp(context, mediaId = mediaId, mediaUri = mediaUri)
                }
            }

            WidgetPlaybackAction.PLAY_TARGET -> {
                val item = target ?: return
                BackgroundPlaybackNotificationPrompt.markIfNeeded(context)
                val wasRunning = PlaybackService.isRunning()
                if (!PlaybackService.ensureRunning(context)) {
                    openApp(context, mediaId = item.id)
                    return
                }
                val rewindMs = (settings?.resumeRewindSeconds ?: 0) * MILLIS_PER_SECOND
                val speed = settings?.let {
                    SpeedScopePolicy.speedForNewMedia(it.speedScope, it.rememberedSpeed)
                } ?: DEFAULT_PLAYBACK_SPEED
                val startPositionMs = PlaybackResumePolicy.startPositionMs(
                    savedPositionMs = item.positionMs,
                    durationMs = item.durationMs,
                    rewindMs = rewindMs,
                )
                val title = item.title.trim().ifEmpty { item.fileName.trim() }
                try {
                    settings?.let {
                        applyWidgetPlaybackSettings(
                            engine = engine,
                            settings = widgetPlaybackSettings(it),
                            resetTrackSelection = true,
                        )
                    }
                    engine.prepareAndPlay(
                        uri = item.uri,
                        startPositionMs = startPositionMs,
                        speed = speed,
                        title = title,
                        displayTitle = title,
                        mediaId = item.id,
                        sessionSource = PlaybackSessionSource.AUTO_RESUME,
                    )
                    recordPlaybackSnapshot(player)
                } catch (error: RuntimeException) {
                    AppLog.w(TAG, "挂件续播目标失败", error)
                    if (!wasRunning) PlaybackService.stop(context)
                    openApp(context, mediaId = item.id)
                }
            }

            WidgetPlaybackAction.OPEN_APP -> openApp(context)
        }
    }

    /**
     * 播放器处于 STATE_IDLE（例如播放错误或停止后）时先 prepare() 回到 BUFFERING/READY，
     * 处于 STATE_ENDED（播完停在片尾）时先 seekToDefaultPosition() 回到开头，避免点击播放无反应
     * 或服务启动后不进入播放态触发前台服务超时；准备失败返回 false 由调用方不拉起服务并转交前台播放页。
     */
    private fun preparePlayerForPlayback(player: Player): Boolean = runCatching {
        when (
            PlaybackRestartPolicy.resolve(
                isIdle = player.playbackState == Player.STATE_IDLE,
                isEnded = player.playbackState == Player.STATE_ENDED,
            )
        ) {
            PlaybackRestartAction.PREPARE -> player.prepare()
            PlaybackRestartAction.SEEK_TO_START -> player.seekToDefaultPosition()
            PlaybackRestartAction.NONE -> Unit
        }
    }.onFailure { AppLog.w(TAG, "挂件播放前准备播放器失败", it) }.isSuccess

    private fun recordPlaybackSnapshot(player: Player) {
        recordPlaybackSnapshot(capturePlaybackState(player))
    }

    private fun recordPlaybackSnapshot(state: WidgetPlaybackState) {
        PlaybackStateSnapshotStore.record(
            PlaybackStateSnapshot(
                isPlaying = state.isPlaying,
                hasLoadedMedia = state.hasLoadedMedia,
            ),
        )
    }

    private fun currentMediaUri(player: Player): String? = runCatching {
        player.currentMediaItem
            ?.localConfiguration
            ?.uri
            ?.toString()
            ?.takeIf { uri -> ExternalFilePolicy.isSupportedIncomingUri(uri) }
    }.onFailure { AppLog.w(TAG, "读取当前媒体地址失败", it) }.getOrNull()

    private fun currentMediaId(player: Player): Long? = runCatching {
        PlayerLaunchRoutePolicy.mediaIdFromPlayerString(player.currentMediaItem?.mediaId)
    }.onFailure { AppLog.w(TAG, "读取当前媒体 id 失败", it) }.getOrNull()

    private suspend fun querySnapshot(
        context: Context,
        localizedContext: Context,
        playback: WidgetPlaybackState,
    ): WidgetSnapshot {
        val application = context.applicationContext as? OneFrameApplication
            ?: return emptySnapshot(localizedContext, playback)
        val history = application.container.repository.getRecentHistory(HISTORY_QUERY_LIMIT)
        val target = resumableTarget(history) ?: return emptySnapshot(localizedContext, playback)
        val action = WidgetPlaybackPolicy.resolveAction(
            isPlaying = playback.isPlaying,
            hasLoadedMedia = playback.hasLoadedMedia,
            hasResumableTarget = true,
        )
        return WidgetSnapshot(
            title = localizedDisplayTitle(localizedContext, target.title),
            subtitle = localizedProgressLabel(
                localizedContext,
                target.positionMs,
                target.durationMs,
            ),
            percent = WidgetPolicy.progressPercent(target.positionMs, target.durationMs),
            updated = localizedUpdatedLabel(
                localizedContext,
                target.lastPlayedAt,
                System.currentTimeMillis(),
            ),
            hasItem = true,
            toggleAction = action,
            mediaId = target.id,
        )
    }

    private suspend fun queryResumableTarget(context: Context): MediaItemEntity? {
        val application = context.applicationContext as? OneFrameApplication ?: return null
        val history = application.container.repository.getRecentHistory(HISTORY_QUERY_LIMIT)
        return resumableTarget(history)
    }

    private fun resumableTarget(history: List<MediaItemEntity>): MediaItemEntity? = history.firstOrNull { item ->
        WidgetPolicy.isResumable(positionMs = item.positionMs, durationMs = item.durationMs)
    }

    private fun emptySnapshot(
        context: Context,
        playback: WidgetPlaybackState,
    ): WidgetSnapshot = WidgetSnapshot(
        title = context.getString(R.string.widget_continue_watching_empty_title),
        subtitle = context.getString(R.string.widget_continue_watching_empty_subtitle),
        percent = 0,
        updated = "",
        hasItem = false,
        toggleAction = WidgetPlaybackPolicy.resolveAction(
            isPlaying = playback.isPlaying,
            hasLoadedMedia = playback.hasLoadedMedia,
            hasResumableTarget = false,
        ),
        mediaId = null,
    )

    private fun localizedDisplayTitle(context: Context, title: String): String {
        val normalized = title.trim().replace(WHITESPACE_REGEX, " ")
        if (normalized.isEmpty()) return context.getString(R.string.widget_unknown_title)
        return WidgetPolicy.displayTitle(normalized)
    }

    private fun localizedProgressLabel(
        context: Context,
        positionMs: Long,
        durationMs: Long,
    ): String {
        if (durationMs <= 0L) return context.getString(R.string.widget_unknown_duration)
        val percent = WidgetPolicy.progressPercent(positionMs, durationMs)
        val remainingMs = (durationMs - positionMs.coerceAtLeast(0L)).coerceAtLeast(0L)
        return context.getString(
            R.string.widget_progress_format,
            percent,
            WidgetPolicy.formatClock(remainingMs),
        )
    }

    private fun localizedUpdatedLabel(
        context: Context,
        lastPlayedAtMs: Long?,
        nowMs: Long,
    ): String {
        if (lastPlayedAtMs == null || lastPlayedAtMs <= 0L) return ""
        val elapsedMs = nowMs - lastPlayedAtMs
        if (elapsedMs <= 0L) return context.getString(R.string.widget_updated_just_now)
        val minutes = elapsedMs / MILLIS_PER_MINUTE
        return when {
            minutes < 1L -> context.getString(R.string.widget_updated_just_now)
            minutes < 60L -> context.getString(R.string.widget_updated_minutes_ago, minutes)
            elapsedMs < MILLIS_PER_DAY -> context.getString(
                R.string.widget_updated_hours_ago,
                elapsedMs / MILLIS_PER_HOUR,
            )
            else -> context.getString(
                R.string.widget_updated_days_ago,
                elapsedMs / MILLIS_PER_DAY,
            )
        }
    }

    private fun buildViews(
        context: Context,
        snapshot: WidgetSnapshot,
        style: WidgetThemeStyle,
        compact: Boolean,
        errorMessage: String?,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_continue_watching)
        views.setInt(R.id.widget_root, "setBackgroundResource", style.backgroundDrawableRes)
        views.setTextColor(R.id.widget_title, style.titleColor)
        views.setTextColor(R.id.widget_subtitle, style.subtitleColor)
        views.setTextColor(R.id.widget_updated, style.updatedColor)
        applyProgressTint(views, style)
        views.setTextViewText(R.id.widget_title, snapshot.title)
        val subtitle = errorMessage ?: snapshot.subtitle
        views.setTextViewText(R.id.widget_subtitle, subtitle)
        views.setContentDescription(
            R.id.widget_root,
            context.getString(R.string.widget_content_description_format, snapshot.title, subtitle),
        )
        views.setOnClickPendingIntent(R.id.widget_root, launchPendingIntent(context, snapshot.mediaId))
        if (errorMessage != null) {
            views.setViewVisibility(R.id.widget_progress, View.INVISIBLE)
            views.setViewVisibility(R.id.widget_updated, View.INVISIBLE)
            views.setViewVisibility(R.id.widget_toggle, View.GONE)
            return views
        }
        views.setProgressBar(R.id.widget_progress, WidgetPolicy.PROGRESS_MAX, snapshot.percent, false)
        views.setViewVisibility(
            R.id.widget_progress,
            if (snapshot.hasItem) View.VISIBLE else View.INVISIBLE,
        )
        views.setTextViewText(R.id.widget_updated, snapshot.updated)
        val showUpdated = snapshot.updated.isNotEmpty() && !compact
        views.setViewVisibility(
            R.id.widget_updated,
            if (showUpdated) View.VISIBLE else View.INVISIBLE,
        )
        applyToggle(
            views = views,
            context = context,
            action = snapshot.toggleAction,
            mediaTitle = snapshot.title.takeIf { snapshot.hasItem },
            iconColor = style.iconColor,
        )
        return views
    }

    private fun applyProgressTint(views: RemoteViews, style: WidgetThemeStyle) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                views.setColorStateList(
                    R.id.widget_progress,
                    "setProgressTintList",
                    ColorStateList.valueOf(style.progressColor),
                )
                views.setColorStateList(
                    R.id.widget_progress,
                    "setProgressBackgroundTintList",
                    ColorStateList.valueOf(style.progressTrackColor),
                )
            } catch (error: Exception) {
                AppLog.w(TAG, "设置挂件进度配色失败", error)
            }
        }
    }

    private fun isCompactWidget(manager: AppWidgetManager, appWidgetId: Int): Boolean {
        val options = try {
            manager.getAppWidgetOptions(appWidgetId)
        } catch (error: Exception) {
            AppLog.w(TAG, "读取挂件尺寸选项失败 id=$appWidgetId", error)
            return false
        }
        val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        return WidgetPolicy.isCompactWidgetHeight(minHeight)
    }

    private fun snapshotSignature(
        snapshot: WidgetSnapshot,
        compact: Boolean,
        style: WidgetThemeStyle,
        errorMessage: String?,
        appLanguage: AppLanguage,
    ): String = listOf(
        snapshot.title,
        snapshot.subtitle,
        snapshot.percent,
        snapshot.updated,
        snapshot.hasItem,
        snapshot.toggleAction.name,
        snapshot.mediaId,
        compact,
        style.appearance.mode.storageKey,
        style.appearance.accent.storageKey,
        errorMessage.orEmpty(),
        appLanguage.storageKey,
    ).joinToString(SEPARATOR)

    private fun applyToggle(
        views: RemoteViews,
        context: Context,
        action: WidgetPlaybackAction,
        mediaTitle: String?,
        iconColor: Int,
    ) {
        if (!WidgetPlaybackPolicy.isButtonVisible(action)) {
            views.setViewVisibility(R.id.widget_toggle, View.GONE)
            return
        }
        val iconRes = when (WidgetPlaybackPolicy.icon(action)) {
            WidgetPlaybackIcon.PLAY -> R.drawable.ic_widget_play
            WidgetPlaybackIcon.PAUSE -> R.drawable.ic_widget_pause
            WidgetPlaybackIcon.NONE -> {
                views.setViewVisibility(R.id.widget_toggle, View.GONE)
                return
            }
        }
        val description = when (action) {
            WidgetPlaybackAction.PAUSE -> if (mediaTitle != null) {
                context.getString(R.string.widget_toggle_pause_named, mediaTitle)
            } else {
                context.getString(R.string.widget_toggle_pause)
            }
            WidgetPlaybackAction.PLAY_CURRENT,
            WidgetPlaybackAction.PLAY_TARGET,
            -> if (mediaTitle != null) {
                context.getString(R.string.widget_toggle_play_named, mediaTitle)
            } else {
                context.getString(R.string.widget_toggle_play)
            }

            WidgetPlaybackAction.OPEN_APP -> {
                views.setViewVisibility(R.id.widget_toggle, View.GONE)
                return
            }
        }
        views.setViewVisibility(R.id.widget_toggle, View.VISIBLE)
        views.setImageViewResource(R.id.widget_toggle, iconRes)
        views.setInt(R.id.widget_toggle, "setColorFilter", iconColor)
        views.setContentDescription(R.id.widget_toggle, description)
        views.setOnClickPendingIntent(R.id.widget_toggle, togglePendingIntent(context))
    }

    private fun launchPendingIntent(context: Context, mediaId: Long?): PendingIntent {
        val deepLink = mediaId?.let { DynamicShortcutPolicy.deepLinkFor(it) }
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (deepLink != null) {
                action = Intent.ACTION_VIEW
                data = Uri.parse(deepLink)
            }
        }
        return PendingIntent.getActivity(
            context,
            REQUEST_CODE_OPEN_APP,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun togglePendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ContinueWatchingWidgetProvider::class.java).apply {
            action = ACTION_TOGGLE_PLAYBACK
            putExtra(EXTRA_TOGGLE_TOKEN, toggleToken(context))
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_TOGGLE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /**
     * 回退打开 MainActivity：优先携带库内媒体 oneframe://player/{mediaId} 深链保留续播路由，
     * 仅当 mediaId 为空或外部媒体（≤0）时回退受支持的外部 URI，均无则打开首页。
     */
    private fun openApp(
        context: Context,
        mediaId: Long? = null,
        mediaUri: String? = null,
    ) {
        val route = PlayerLaunchRoutePolicy.resolve(mediaId = mediaId, mediaUri = mediaUri)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            when (route) {
                is PlayerLaunchRoute.LibraryMedia -> {
                    val deepLink = PlayerLaunchRoutePolicy.deepLinkForLibraryMedia(route.mediaId)
                    if (deepLink != null) {
                        action = Intent.ACTION_VIEW
                        data = Uri.parse(deepLink)
                    }
                }

                is PlayerLaunchRoute.ExternalMedia -> {
                    action = Intent.ACTION_VIEW
                    data = Uri.parse(route.uri)
                }

                PlayerLaunchRoute.AppHome -> Unit
            }
        }
        try {
            context.startActivity(intent)
        } catch (error: RuntimeException) {
            AppLog.w(TAG, "从桌面挂件打开应用失败", error)
        }
    }

    /** 读取进程内轻量播放快照，不触碰 PlaybackEngine，避免冷启动主线程构造 ExoPlayer。 */
    private fun readPlaybackStateSnapshot(): WidgetPlaybackState {
        val snapshot = PlaybackStateSnapshotStore.snapshot() ?: return WidgetPlaybackState()
        return WidgetPlaybackState(
            isPlaying = snapshot.isPlaying,
            hasLoadedMedia = snapshot.hasLoadedMedia,
        )
    }

    private fun capturePlaybackState(player: Player): WidgetPlaybackState = runCatching {
        WidgetPlaybackState(
            isPlaying = player.isPlaying,
            hasLoadedMedia = player.mediaItemCount > 0,
        )
    }.onFailure { AppLog.w(TAG, "捕获播放器状态失败", it) }
        .getOrDefault(WidgetPlaybackState())

    private data class WidgetPlaybackState(
        val isPlaying: Boolean = false,
        val hasLoadedMedia: Boolean = false,
    )

    private data class WidgetSnapshot(
        val title: String,
        val subtitle: String,
        val percent: Int,
        val updated: String,
        val hasItem: Boolean,
        val toggleAction: WidgetPlaybackAction,
        val mediaId: Long?,
    )

    private fun showWidgetError(context: Context, message: String) {
        val appContext = context.applicationContext
        val nextError = WidgetError(
            message = message,
            expiresAtMs = System.currentTimeMillis() + ERROR_DISPLAY_MS,
        )
        activeError.set(nextError)
        updateAll(appContext)
        mainHandler.postDelayed({
            if (System.currentTimeMillis() >= nextError.expiresAtMs &&
                activeError.compareAndSet(nextError, null)
            ) {
                dispatchUpdateAll(appContext)
            }
        }, ERROR_DISPLAY_MS + ERROR_CLEAR_GRACE_MS)
    }

    private fun activeWidgetError(): String? {
        val current = activeError.get() ?: return null
        if (System.currentTimeMillis() > current.expiresAtMs) {
            activeError.compareAndSet(current, null)
            return null
        }
        return current.message
    }

    private data class WidgetError(
        val message: String,
        val expiresAtMs: Long,
    )

    companion object {
        const val ACTION_TOGGLE_PLAYBACK =
            "com.liyifan.oneframe.widget.action.TOGGLE_PLAYBACK"
        const val EXTRA_TOGGLE_TOKEN = "com.liyifan.oneframe.widget.extra.TOGGLE_TOKEN"

        private const val TAG = "ContinueWatchingWidget"
        private const val REQUEST_CODE_OPEN_APP = 0
        private const val REQUEST_CODE_TOGGLE = 1
        private const val MILLIS_PER_SECOND = 1_000L
        private const val DEFAULT_PLAYBACK_SPEED = 1f
        private const val WORK_TIMEOUT_MS = 8_000L
        private const val REFRESH_DEBOUNCE_MS = 600L
        private const val SNAPSHOT_CAPTURE_RETRY_MS = 200L
        private const val ERROR_DISPLAY_MS = 4_000L
        private const val ERROR_CLEAR_GRACE_MS = 250L
        private const val HISTORY_QUERY_LIMIT = 20
        private const val SEPARATOR = "\u0000"
        private const val SECURITY_PREFERENCES = "widget_security"
        private const val KEY_TOGGLE_TOKEN = "toggle_token"
        private const val MILLIS_PER_MINUTE = 60_000L
        private const val MILLIS_PER_HOUR = 3_600_000L
        private const val MILLIS_PER_DAY = 86_400_000L
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val workScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val mainHandler = Handler(Looper.getMainLooper())
        private val refreshLock = Any()
        private val lastRenderedSignatures = ConcurrentHashMap<Int, String>()

        @Volatile
        private var refreshScheduled = false

        @Volatile
        private var pendingRefreshContext: Context? = null

        private val activeError = AtomicReference<WidgetError?>(null)

        /**
         * 向所有已添加的挂件实例发送刷新广播，入口做 600ms 防抖合并避免高频播放事件引发广播风暴。
         * 主线程调用时顺手从已就绪的播放器写入进程内轻量快照；防抖等待与 AppWidgetManager IPC/广播
         * 均移出主线程在 workScope 执行。
         */
        fun updateAll(context: Context) {
            val appContext = context.applicationContext
            if (!capturePlaybackSnapshotIfReady(appContext) &&
                Looper.myLooper() == Looper.getMainLooper()
            ) {
                // 播放服务 onCreate 可能晚于首帧状态回调，短暂延迟后再尝试读取已就绪播放器。
                mainHandler.postDelayed(
                    { capturePlaybackSnapshotIfReady(appContext) },
                    SNAPSHOT_CAPTURE_RETRY_MS,
                )
            }
            val shouldSchedule = synchronized(refreshLock) {
                pendingRefreshContext = appContext
                if (refreshScheduled) {
                    false
                } else {
                    refreshScheduled = true
                    true
                }
            }
            if (!shouldSchedule) return
            workScope.launch {
                try {
                    delay(REFRESH_DEBOUNCE_MS)
                    val scheduledContext = synchronized(refreshLock) {
                        refreshScheduled = false
                        pendingRefreshContext.also { pendingRefreshContext = null }
                    }
                    if (scheduledContext != null) {
                        dispatchUpdateAll(scheduledContext)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    AppLog.w(TAG, "调度挂件刷新失败", error)
                }
            }
        }

        /**
         * 仅在主线程且播放器已就绪（本进程已观测或前台播放服务运行中）时读取状态写入快照，
         * 避免冷启动或后台 AppWidgetManager 回调路径在主线程构造 ExoPlayer。
         */
        private fun capturePlaybackSnapshotIfReady(context: Context): Boolean {
            if (Looper.myLooper() != Looper.getMainLooper()) return false
            if (!PlaybackStateSnapshotStore.isEngineObserved() && !PlaybackService.isRunning()) return false
            val application = context.applicationContext as? OneFrameApplication ?: return false
            return runCatching {
                val player = application.container.playbackEngine.player
                PlaybackStateSnapshotStore.record(
                    PlaybackStateSnapshot(
                        isPlaying = player.isPlaying,
                        hasLoadedMedia = player.mediaItemCount > 0,
                    ),
                )
            }.onFailure { AppLog.w(TAG, "刷新挂件播放快照失败", it) }.isSuccess
        }

        private fun dispatchUpdateAll(context: Context) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, ContinueWatchingWidgetProvider::class.java)
            val appWidgetIds = appWidgetManager.getAppWidgetIds(component)
            if (appWidgetIds.isEmpty()) return
            val intent = Intent(context, ContinueWatchingWidgetProvider::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, appWidgetIds)
            }
            context.sendBroadcast(intent)
        }

        private fun toggleToken(context: Context): String = synchronized(refreshLock) {
            val preferences = AppPreferences(
                context = context,
                fileName = SECURITY_PREFERENCES,
                tag = TAG,
            )
            val existing = preferences.getString(
                key = KEY_TOGGLE_TOKEN,
                failureMessage = "读取挂件播放令牌失败",
            )
            if (!existing.isNullOrBlank()) {
                existing
            } else {
                val token = UUID.randomUUID().toString()
                preferences.putString(
                    key = KEY_TOGGLE_TOKEN,
                    value = token,
                    failureMessage = "写入挂件播放令牌失败",
                )
                token
            }
        }
    }
}
