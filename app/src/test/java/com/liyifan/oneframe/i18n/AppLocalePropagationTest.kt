/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取主源码 util/AppLocaleContext.kt、宿主/服务/挂件/磁贴/通知/ViewModel/M3U 源码
[OUTPUT]: 导出 AppLocalePropagationTest（统一 AppLocale 助手实现门禁、Application/MainActivity/PlaybackService/ScreenRecordingService/PlaybackTileService attachBaseContext 接线门禁、Widget/Tile/UpdateNotification/ScreenRecordingNotifications/RecordingLibraryImporter/M3U/Home/Import/SettingsBackup/SettingsMissingMedia/SettingsCache/SettingsReset/PlayerScreenEffects/PlayerCapture 使用当前应用语言上下文门禁，3 个用例）
[POS]: test/i18n 的多上下文语言传播回归门禁。锁定 Activity 外路径与重建后 ViewModel/播放器轨道选项不直接使用进程启动语言 resources，首页本地化名称按当前语言实时读取并随语言切换刷新，语言切换主动刷新渠道/通知/挂件。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.i18n

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AppLocalePropagationTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun rawSource(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .readText(Charsets.UTF_8)

    private fun codeOf(path: String): String = KotlinSourceScanner.maskNonCode(rawSource(path))

    @Test
    fun shared_helper_builds_localized_context_from_lightweight_language_and_system_base() {
        val helper = codeOf("util/AppLocaleContext.kt")
        assertTrue(
            "AppLocale 必须读取 AppLanguageStore 当前语言并按系统基准调用 ResourceLocalePolicy",
            helper.contains("AppLanguageStore.current(context)") &&
                helper.contains("resolveResourceLocaleOverride(systemLocale, appLanguage)") &&
                helper.contains("Resources.getSystem()") &&
                helper.contains("LocaleManager"),
        )
        assertTrue(
            "AppLocale 必须以仅含 Locale 增量的 Configuration 经 createConfigurationContext 包装任意 Context，不得复制完整系统配置覆盖方向与尺寸",
            helper.contains("Configuration().apply") &&
                helper.contains("setLocale(targetLocale)") &&
                helper.contains("context.createConfigurationContext(configuration)") &&
                !helper.contains("Configuration(context.resources.configuration)") &&
                helper.contains("fun Context.withAppLocale(): Context"),
        )
        val hosts = mapOf(
            "OneFrameApplication.kt" to "super.attachBaseContext(base.withAppLocale())",
            "MainActivity.kt" to "super.attachBaseContext(newBase.withAppLocale())",
            "playback/PlaybackService.kt" to "super.attachBaseContext(base.withAppLocale())",
            "recording/ScreenRecordingService.kt" to "super.attachBaseContext(base.withAppLocale())",
            "system/PlaybackTileService.kt" to "super.attachBaseContext(base.withAppLocale())",
        )
        hosts.forEach { (path, attachCall) ->
            val code = codeOf(path)
            assertTrue(
                "$path 必须覆写 attachBaseContext 并经 withAppLocale 包装",
                code.contains("override fun attachBaseContext(") && code.contains(attachCall),
            )
        }
    }

    @Test
    fun non_activity_surfaces_localize_channels_notifications_widget_tile_and_m3u() {
        val updateNotification = codeOf("update/UpdateNotification.kt")
        assertTrue(
            "更新通知渠道与通知文案必须经 withAppLocale 本地化，同名渠道也按新语言更新名称/描述",
            updateNotification.contains("val localizedContext = appContext.withAppLocale()") &&
                updateNotification.contains("NotificationCompat.Builder(localizedContext") &&
                updateNotification.contains("existing.name == channelName") &&
                updateNotification.contains("existing.description == channelDescription") &&
                updateNotification.contains("fun refreshLocalization()") &&
                updateNotification.contains("hasSynced = false") &&
                !updateNotification.contains("getNotificationChannel(UPDATE_NOTIFICATION_CHANNEL_ID) != null) return"),
        )
        val updateManager = codeOf("update/UpdateManager.kt")
        assertTrue(
            "UpdateManager 必须暴露 refreshLocalization 并重发当前更新通知",
            updateManager.contains("fun refreshLocalization()") &&
                updateManager.contains("notificationController.refreshLocalization()") &&
                updateManager.contains("refreshNotification()"),
        )
        val playback = codeOf("playback/PlaybackService.kt")
        assertTrue(
            "播放通知渠道必须用 withAppLocale 上下文读取本地化名称与描述",
            playback.contains("val localizedContext = context.withAppLocale()") &&
                playback.contains("localizedContext.getString(R.string.player_playback_channel_name)") &&
                playback.contains("localizedContext.getString(R.string.player_playback_channel_description)"),
        )
        val recordingNotifications = codeOf("recording/ScreenRecordingNotifications.kt")
        assertTrue(
            "录屏通知与渠道必须经 withAppLocale 本地化并允许同名渠道更新",
            recordingNotifications.contains("internal fun ensureRecordingNotificationChannel(context: Context)") &&
                recordingNotifications.contains("val localizedContext = context.withAppLocale()") &&
                recordingNotifications.contains("NotificationCompat.Builder(") &&
                recordingNotifications.contains("localizedContext.getString(R.string.player_recording_channel_name)") &&
                recordingNotifications.contains("localizedContext.getString(R.string.player_recording_notification_title)") &&
                recordingNotifications.contains("existing.name == channelName"),
        )
        val recordingService = codeOf("recording/ScreenRecordingService.kt")
        assertTrue(
            "录屏服务 Toast 必须使用当前应用语言上下文",
            recordingService.contains("Toast.makeText(") &&
                recordingService.contains("withAppLocale(),"),
        )
        val tile = codeOf("system/PlaybackTileService.kt")
        assertTrue(
            "快速设置磁贴文案与失败 Toast 必须按当前应用语言读取",
            tile.contains("withAppLocale().getString(labelResId(state))") &&
                tile.contains("withAppLocale().getString(R.string.tile_state_open_app_description)") &&
                tile.contains("Toast.makeText(") &&
                tile.contains("withAppLocale(),"),
        )
        val widget = codeOf("widget/ContinueWatchingWidgetProvider.kt")
        assertTrue(
            "桌面挂件必须用 withAppLocale 上下文读取文案并把当前语言纳入内容签名",
            widget.contains("val localizedContext = appContext.withAppLocale()") &&
                widget.contains("querySnapshot(appContext, localizedContext, playback)") &&
                widget.contains("emptySnapshot(localizedContext, playback)") &&
                widget.contains("buildViews(") &&
                widget.contains("context = localizedContext") &&
                widget.contains("val appLanguage = AppLanguageStore.current(appContext)") &&
                widget.contains("appLanguage = appLanguage") &&
                widget.contains("appLanguage.storageKey"),
        )
        val recorderImporter = codeOf("recording/RecordingLibraryImporter.kt")
        assertTrue(
            "录屏自动入库文件夹名必须按当前应用语言读取",
            recorderImporter.contains(
                "app.withAppLocale().getString(R.string.player_recording_library_folder_name)",
            ),
        )
        val m3u = codeOf("ui/components/M3uPlaylistExportController.kt")
        assertTrue(
            "M3U 导出回退标题与文件名词干必须按当前应用语言读取",
            m3u.contains("val localizedContext = context.withAppLocale()") &&
                m3u.contains("localizedContext.getString(com.liyifan.oneframe.R.string.media_fallback_untitled)") &&
                m3u.contains("localizedContext.getString(com.liyifan.oneframe.R.string.playlist_fallback_file_stem)"),
        )
    }

    @Test
    fun viewmodels_and_background_capture_use_localized_application_context() {
        val home = codeOf("ui/home/HomeViewModel.kt")
        assertTrue(
            "HomeViewModel 必须按当前应用语言实时读取根目录与未命名文件夹名并随语言切换刷新",
            home.contains("application?.withAppLocale()?.getString(") &&
                home.contains("R.string.home_internal_storage") &&
                home.contains("R.string.settings_stats_unnamed_folder") &&
                home.contains("private val rootFolderName: String get() = rootFolderNameProvider()") &&
                home.contains("private val unnamedFolderName: String get() = unnamedFolderNameProvider()") &&
                home.contains("internal fun notifyAppLanguageChanged()") &&
                home.contains("registerComponentCallbacks") &&
                home.contains("unregisterComponentCallbacks") &&
                !home.contains("private val rootFolderName: String =") &&
                !home.contains("private val unnamedFolderName: String =") &&
                !home.contains("application?.getString("),
        )
        val settingsScreen = codeOf("ui/settings/SettingsScreen.kt")
        assertTrue(
            "设置页切换应用语言时在 Activity 重建前通知首页刷新本地化名称",
            settingsScreen.contains("HomeViewModel.notifyAppLanguageChanged()") &&
                settingsScreen.indexOf("HomeViewModel.notifyAppLanguageChanged()") <
                settingsScreen.indexOf("activity?.recreate()"),
        )
        val cacheViewModel = codeOf("ui/settings/SettingsCacheViewModel.kt")
        assertTrue(
            "SettingsCacheViewModel 清除结果文案必须经 withAppLocale 读取当前应用语言",
            cacheViewModel.contains("cacheClearMessage(context.applicationContext.withAppLocale(), outcome)") &&
                !cacheViewModel.contains("cacheClearMessage(context.applicationContext, outcome)"),
        )
        val resetViewModel = codeOf("ui/settings/SettingsResetViewModel.kt")
        assertTrue(
            "SettingsResetViewModel 结果文案必须经 withAppLocale 读取当前应用语言",
            resetViewModel.contains(
                "context.applicationContext.withAppLocale().getString(R.string.settings_reset_success)",
            ) &&
                resetViewModel.contains(
                    "context.applicationContext.withAppLocale().getString(R.string.settings_reset_failure)",
                ) &&
                !resetViewModel.contains("applicationContext.getString(R.string.settings_reset_"),
        )
        val playerEffects = codeOf("ui/player/PlayerTrackEffects.kt")
        assertTrue(
            "rememberPlayerTrackUiState 轨道选项必须基于 LocalContext.current 经 withAppLocale 构建",
            playerEffects.contains("val context = LocalContext.current") &&
                playerEffects.contains("val localizedContext = context.withAppLocale()") &&
                playerEffects.contains("buildLocalizedAudioChoices(localizedContext, audioDescriptors)") &&
                playerEffects.contains("buildLocalizedSubtitleChoices(") &&
                !playerEffects.contains("LocalContext.current.applicationContext"),
        )
        val import = codeOf("ui/importflow/ImportViewModel.kt")
        assertTrue(
            "ImportViewModel 扫描根目录名应经 withAppLocale 读取",
            import.contains("application.withAppLocale()") &&
                import.contains(".getString(R.string.home_internal_storage)") &&
                !import.contains("application.getString(R.string.home_internal_storage)"),
        )
        val backup = codeOf("ui/settings/SettingsBackupViewModel.kt")
        assertTrue(
            "SettingsBackupViewModel 所有提示文案与错误映射必须用 localizedContext（appContext.withAppLocale()）",
            backup.contains("private val localizedContext: Context") &&
                backup.contains("get() = appContext.withAppLocale()") &&
                backup.contains("localizedContext.getString(") &&
                backup.contains("localizedContext.resources.getQuantityString(") &&
                backup.contains("backupReadFailureMessage(localizedContext,") &&
                backup.contains("settingsBackupErrorMessage(localizedContext,") &&
                backup.contains("libraryBackupErrorMessage(localizedContext,") &&
                !backup.contains("appContext.getString(") &&
                !backup.contains("appContext.resources.getQuantityString("),
        )
        val missing = codeOf("ui/settings/SettingsMissingMediaViewModel.kt")
        assertTrue(
            "SettingsMissingMediaViewModel 提示与状态文案必须用 localizedContext",
            missing.contains("get() = appContext.withAppLocale()") &&
                missing.contains("localizedContext.getString(") &&
                missing.contains("localizedMissingMediaScanMessage(localizedContext, result)") &&
                missing.contains("context = localizedContext") &&
                !missing.contains("appContext.getString("),
        )
        val capture = codeOf("ui/player/PlayerCapture.kt")
        assertTrue(
            "后台截图失败文案必须经 withAppLocale 读取",
            capture.contains("appContext.withAppLocale().getString(R.string.player_capture_failed)"),
        )
    }
}
