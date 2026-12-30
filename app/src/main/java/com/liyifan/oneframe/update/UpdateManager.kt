/*
[INPUT]: 依赖 android.content.Context、ConnectivityManager/NetworkCapabilities、SystemClock、BuildConfig、domain.AppVersion/SettingsCodec、util.AppLog、同包 UpdateReleaseSource/GitHubReleaseSource/UpdateDownloader/UpdateDownloadSessionStore/UpdateDownloadFiles/UpdateDownloadSession/UpdateResumeRules/UpdateVerification/UpdateScheduler/UpdateInstallCoordinator/UpdateInstallPolicy/UpdateReadyPackageVerifier/UpdateNotificationSpec/UpdateErrorPolicy（含 isInstallIncompatibleErrorKind/shouldSilentlyClearDownloadError/shouldAutoClearUpdateError/shouldRetryBackgroundDownload）/shouldKeepPromptDismissed/shouldSkipDownloadForCancelledVersion/UpdateNotificationController/resolveUpdateNotification/withoutSilentDownloadFailure/resolveCancelledDownloadReset、kotlinx.coroutines（CoroutineScope/Dispatchers/SupervisorJob/Mutex/StateFlow/MutableStateFlow/Job/CancellationException/CoroutineStart/CompletableDeferred/cancel/flow.collect/withLock）、java.util.concurrent.atomic（AtomicInteger/AtomicLong/AtomicReference）
[OUTPUT]: 导出 UpdateManager 单例（state 状态流、isOfflineModeEnabled、setOfflineMode、checkOnForeground、manualCheck（同步置 checking=true 并清除旧错误，弱网等待期间立即显示检查中）、backgroundCheck、backgroundDownload(requireUnmetered) 返回 BackgroundCheckOutcome、downloadOnCurrentNetwork、retryDownload、cancelWaitingDownload(versionName)/cancelWaitingDownloadFromNotification、dismissDownloadFailureNotification、refreshLocalization、clearTransientError、dismissPrompt、skipCurrentVersion、setPlaybackScreenActive、startInstall、onHostResumed、onHostPaused、hasNetworkConnection、release、companion releaseInstance；内部 handleDownloadWorkerStopped、beginDownloadWorker/endDownloadWorker、downloadForegroundSpec 与 buildVerifiedDownloadSession）
[POS]: update 包的核心协调者。构造可内部注入 UpdateReleaseSource、UpdateDownloader 与 UpdateReadyPackageVerifier 供测试，构造期不读 SharedPreferences、不扫描更新包也不注册网络回调，由 IO 协程加载初始状态：无「已校验」标记的合法旧就绪包经 UpdateReadyPackageVerifier 现场包校验通过后补写 VERIFIED 标记并保留就绪态，失败走删除清理；恢复 ready/dismissed/skipped/pending_install/lastChecked、从进行中下载会话与临时文件长度恢复 availableVersion/downloading/downloadProgress（会话 apkUrl 为空或不在白名单、版本过旧或临时文件缺失时清理会话/临时文件并回退正常探测），把离线模式与稍后提醒读入缓存；会话状态经进程内 cachedSession 镜像管理（writeSession/clearSession 同步更新，调度入队不读磁盘偏好）；冷启动恢复 downloading 时立即 enqueueResumeIfSessionActive 以 KEEP 补入队续传；冷启动初始化完成前不向通知层同步空状态，完成后刷新当前状态，避免误清进行中会话通知；在 IO 作用域收集状态流经 UpdateNotificationController.sync(resolveUpdateNotification(state)) 同步下载进度、等待 Wi-Fi、失败与就绪安装通知；前台按节流经 releases/latest 重定向探测最新版本，检查路径只探测并统一经 UpdateScheduler.enqueueDownload 交给 UpdateDownloadWorker 下载，不内联下载；backgroundDownloadLocked 经 prepareDownloadTarget：sessionStore 有进行中会话且临时文件存在时直接续传不重新探测，否则只在 mutex 内探测最新版本并写入新会话（清理旧临时文件）；backgroundDownload 不全程持 mutex，下载进行中或存在可续传会话时 checkInternal 直接返回当前状态；下载订阅进度与响应元数据回调，把期望总长与续传校验子持久化到会话；完成时用 commit 写就绪键并保存 VERIFIED 会话标记（版本、文件长度、lastModified），写入状态流并清除取消记录；下载失败仅在校验失败（DOWNLOAD_APK_EMPTY 或安装不兼容）时清理会话与临时文件，网络/超时等失败保留断点供续传；Worker 下载协程取消在 CancellationException 重抛前经 resolveCancelledDownloadReset 复位并按场景回到 waitingForWifi 或空闲，非用户取消时经 UpdateManager.enqueueResumeIfSessionActive 以 KEEP 补入队续传；用户 cancelWaitingDownload 先置 userCancelledDownload 标记再取消检查与 Worker、复位下载态，并在 IO 协程清理进行中会话与临时文件（不清 VERIFIED 标记及其他版本进行中会话）、commit 持久化 cancelled_version（通知接收器 join 等待），使自动检查与网络恢复在重启后仍对同版本跳过下载，手动检查、重新下载、新版本、无更新与下载完成清除该记录；等 Wi-Fi 切到不计费网络时重新入队并进入下载中；downloadOnCurrentNetwork、retryDownload 与离线关闭恢复会话等用户明确动作允许 REPLACE 活跃会话并保留临时文件；retryDownload(requireUnmetered = true) 默认计费网络等待 Wi-Fi，确认后传 false 立即下载，无网络时写 NETWORK_UNAVAILABLE；设置 offlineMode 开启取消下载但保留断点，关闭时在 IO 协程若存在进行中会话恢复下载态并重新入队，否则前台检查；安装仅由用户主动 startInstall 触发，等待初始化后传入 readyApkPath 与 readyVersionName 委托 UpdateInstallCoordinator 经 UpdateReadyPackageVerifier 复验已校验标记与 APK（无标记旧包校验通过后补标记）、查询安装权限、构造 FileProvider Intent 并启动，授权返回后携带同一版本续装；支持持久化「稍后」「忽略此版本」与取消版本、downloadUserInitiated 手动下载标记（手动检查/下载/重试为 true，自动检查为 false，供取消按钮文案区分）、24 小时稍后提醒、播放页暂缓弹窗、结构化错误与安装不兼容错误静默清理、clearTransientError 离开界面清理瞬时错误、refreshLocalization 重发通知、release 注销网络回调并取消协程、releaseInstance 收口单例；检查、下载、取消清理、删包与启动安装器失败均记录 AppLog。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.SystemClock
import com.liyifan.oneframe.BuildConfig
import com.liyifan.oneframe.domain.AppVersion
import com.liyifan.oneframe.domain.SettingsCodec
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

class UpdateManager internal constructor(
    context: Context,
    private val releaseSource: UpdateReleaseSource = GitHubReleaseSource(),
    private val downloader: UpdateDownloader = UpdateDownloader(context.applicationContext),
    private val readyPackageVerifierOverride: UpdateReadyPackageVerifier? = null,
) {
    private val appContext = context.applicationContext
    private val preferences by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        appContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    }
    private val sessionStore: UpdateDownloadSessionStore by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        UpdateDownloadSessionStore(preferences)
    }
    private val readyPackageVerifier: UpdateReadyPackageVerifier by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        readyPackageVerifierOverride ?: UpdateReadyPackageVerifier(
            context = appContext,
            sessionStore = sessionStore,
            onSessionSaved = { session -> cachedSession = session },
        )
    }
    private val settingsPreferences by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        appContext.getSharedPreferences(SettingsCodec.PREFERENCES_NAME, Context.MODE_PRIVATE)
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val checkJobRef = AtomicReference<Job?>(null)
    private val mutex = Mutex()
    private val downloadWriteMutex = Mutex()
    private val downloadGeneration = AtomicLong(0L)
    private val activeDownloadWorkers = AtomicInteger(0)
    private val notificationController = UpdateNotificationController(appContext)
    private val updatesDirectory: File by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        File(appContext.filesDir, UpdateDownloader.UPDATES_DIRECTORY)
    }
    private val installCoordinator = UpdateInstallCoordinator(
        appContext = appContext,
        updatesDirectoryProvider = { updatesDirectory },
        scope = scope,
        onNeedsPermission = {
            pendingInstallAfterPermission = true
            preferences.edit().putBoolean(KEY_PENDING_INSTALL, true).apply()
            _state.update { it.copy(needsInstallPermission = true) }
        },
        onClearReady = { kind, message, detail, detailKind ->
            clearReadyState(kind, message, detail, detailKind)
        },
        onError = { kind, message, detail, detailKind ->
            setError(kind, message, detail, detailKind)
        },
    )
    private val networkCallbackLock = Any()
    private var networkCallbackRegistered: Boolean = false
    private var released: Boolean = false
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            onNetworkEnvironmentChanged()
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) {
                onNetworkEnvironmentChanged()
            }
        }
    }

    private val _state = MutableStateFlow(UpdateUiState(currentVersionName = BuildConfig.VERSION_NAME))
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    @Volatile
    private var pendingInstallAfterPermission: Boolean = false

    @Volatile
    private var lastForegroundCheckElapsedMs: Long = 0L

    @Volatile
    private var hostResumed: Boolean = false

    /** 用户主动点击重试/立即下载后置位，供 WorkManager 下载回调区分手动更新与后台自动下载。 */
    @Volatile
    private var userInitiatedDownload: Boolean = false

    /** 用户明确取消下载后置位，防止 Worker 取消清理路径误将同一会话重新入队；新下载启动时复位。 */
    @Volatile
    private var userCancelledDownload: Boolean = false

    /** 冷启动初始状态加载完成前置位，期间状态流不清理残留通知，避免误清进行中会话的通知。 */
    @Volatile
    private var initialLoadCompleted: Boolean = false

    /** 下载会话的进程内镜像，避免主线程调度入队时同步读 SharedPreferences；所有写入经 writeSession/clearSession 同步更新。 */
    @Volatile
    private var cachedSession: UpdateDownloadSession? = null

    /** 当前最近一次下载协程的代际令牌，用于忽略被替换旧 Worker 取消时的过期状态复位。 */
    @Volatile
    private var latestDownloadGeneration: Long = 0L

    /** 本次进程内已被后台静默放弃的不兼容版本，避免自动检查重复下载同一安装不兼容更新包；手动检查会解除。 */
    @Volatile
    private var suppressedIncompatibleVersion: String? = null

    /** 用户取消自动下载的目标版本：自动检查与网络恢复对该版本跳过下载，手动检查或主动重新下载解除。 */
    @Volatile
    private var cancelledVersionName: String? = null

    /** 当前下载任务是否要求不计费网络，用于取消后决定回到等待 Wi-Fi 还是空闲。 */
    @Volatile
    private var activeDownloadRequiresUnmetered: Boolean = true

    /** 仅离线模式在 IO 初始化时从 app_settings 读取的进程内缓存；主线程判定不再同步读 SharedPreferences。 */
    @Volatile
    private var cachedOfflineMode: Boolean = false

    /** 用户已在本进程显式同步离线模式后置位，避免迟到的 IO 初始读取覆盖最新选择。 */
    @Volatile
    private var offlineModeTouched: Boolean = false

    /** 「稍后」版本与时间在 IO 初始化时读入缓存，前台提醒到期判定不再同步读 app_update。 */
    @Volatile
    private var cachedDismissedVersion: String? = null

    @Volatile
    private var cachedDismissedAtMs: Long = 0L

    private fun consumeUserInitiatedDownload(): Boolean = userInitiatedDownload.also { userInitiatedDownload = false }

    private fun activeSession(): UpdateDownloadSession? = cachedSession?.takeIf { it.state == UpdateDownloadSessionState.IN_PROGRESS }

    private fun writeSession(session: UpdateDownloadSession): Boolean {
        val saved = sessionStore.save(session)
        // IN_PROGRESS 写盘失败时仍更新进程内缓存：本进程继续下载与续传入队偏保守选择 KEEP，避免误判无会话而重下。
        if (saved || session.state == UpdateDownloadSessionState.IN_PROGRESS) {
            cachedSession = session
        }
        return saved
    }

    private fun clearSession() {
        cachedSession = null
        sessionStore.clear()
    }

    private fun deleteTempFile(versionName: String) {
        runCatching {
            val tempFile = UpdateDownloadFiles.tempFile(updatesDirectory, versionName)
            if (tempFile.exists()) tempFile.delete()
        }.onFailure { AppLog.w(TAG, "删除临时更新文件失败 version=$versionName", it) }
    }

    private fun isDownloadWorkerActive(): Boolean = activeDownloadWorkers.get() > 0

    internal fun beginDownloadWorker() {
        activeDownloadWorkers.incrementAndGet()
    }

    internal fun endDownloadWorker() {
        if (activeDownloadWorkers.decrementAndGet() < 0) {
            activeDownloadWorkers.set(0)
        }
    }

    /** 会话仍为进行中时以 KEEP 幂等补入队一次，用于冷启动恢复与 Worker 停止/取消后的兜底续跑。 */
    private fun enqueueResumeIfSessionActive(): Boolean {
        if (isOfflineActive()) return false
        val session = activeSession() ?: return false
        UpdateScheduler.enqueueDownload(
            context = appContext,
            requireUnmetered = session.requireUnmetered,
            replaceActiveSession = false,
            hasActiveSession = true,
        )
        return true
    }

    /** 供前台下载 Worker 构建初始/刷新通知规格：优先当前状态，其次恢复出的进行中会话与临时文件进度。 */
    internal suspend fun downloadForegroundSpec(): UpdateNotificationSpec {
        initialization.await()
        val state = _state.value
        resolveUpdateNotification(state)
            ?.takeIf { it.kind == UpdateNotificationKind.DOWNLOADING }
            ?.let { return it }
        val session = activeSession()
        val sessionProgress = session?.let { activeSessionSnapshot ->
            val tempFile = UpdateDownloadFiles.tempFile(updatesDirectory, activeSessionSnapshot.versionName)
            val localBytes = if (tempFile.exists()) tempFile.length().coerceAtLeast(0L) else 0L
            UpdateResumeRules.progressFraction(localBytes, activeSessionSnapshot.expectedTotalBytes)
        }
        return downloadingNotificationSpec(
            versionName = session?.versionName ?: state.availableVersionName.orEmpty(),
            progress = sessionProgress ?: state.downloadProgress,
        )
    }

    /** 初始状态加载与网络回调注册在 IO 协程完成；检查与宿主恢复等待其完成后再读取持久化状态。 */
    private val initialization = CompletableDeferred<Unit>()

    init {
        scope.launch { initializeOnIo() }
        scope.launch {
            _state.collect { state ->
                if (initialLoadCompleted) syncNotification(state)
            }
        }
    }

    /** 按当前状态刷新更新通知；权限变化或取消复位后也可主动调用。 */
    private fun refreshNotification() {
        syncNotification(_state.value)
    }

    /** 应用语言切换后刷新更新通知渠道与活跃通知文案（由设置页在重建 Activity 前调用）。 */
    fun refreshLocalization() {
        scope.launch {
            runCatching { notificationController.refreshLocalization() }
                .onFailure { AppLog.w(TAG, "刷新更新通知本地化失败", it) }
            refreshNotification()
        }
    }

    private fun syncNotification(state: UpdateUiState) {
        runCatching { notificationController.sync(resolveUpdateNotification(state)) }
            .onFailure { AppLog.w(TAG, "同步更新通知失败", it) }
    }

    /** 取消后按场景重置下载态并刷新通知，防 WorkManager 取消后残留下载中状态与旧进度通知。 */
    private fun resetDownloadStateAfterCancellation() {
        val current = _state.value
        val reset = resolveCancelledDownloadReset(
            wasDownloading = current.downloading,
            isOffline = false,
            requireUnmetered = activeDownloadRequiresUnmetered,
            onUnmeteredNetwork = isOnUnmeteredNetwork(),
        )
        _state.update {
            it.copy(
                downloading = reset.downloading,
                downloadProgress = reset.downloadProgress,
                downloadUserInitiated = false,
                waitingForWifi = reset.waitingForWifi,
            )
        }
        refreshNotification()
    }

    private fun initializeOnIo() {
        try {
            if (released) return
            val initial = loadInitialState()
            if (!offlineModeTouched) cachedOfflineMode = initial.offlineMode
            if (cancelledVersionName == null) {
                cancelledVersionName = preferences.getString(KEY_CANCELLED_VERSION, null)
            }
            pendingInstallAfterPermission = preferences.getBoolean(KEY_PENDING_INSTALL, false)
            val offlineRestored = if (offlineModeTouched) _state.value.offlineMode else initial.offlineMode
            val shouldResumeDownload = !offlineRestored && hasResumableTempFile()
            _state.update { current ->
                current.copy(
                    availableVersionName = initial.availableVersionName,
                    downloading = shouldResumeDownload,
                    downloadProgress = if (offlineRestored) null else initial.downloadProgress,
                    downloadUserInitiated = false,
                    waitingForWifi = false,
                    readyVersionName = initial.readyVersionName,
                    readyApkPath = initial.readyApkPath,
                    promptDismissed = initial.promptDismissed,
                    needsInstallPermission = initial.needsInstallPermission,
                    lastCheckedAtMs = initial.lastCheckedAtMs,
                    skippedVersion = initial.skippedVersion,
                    offlineMode = offlineRestored,
                )
            }
            if (shouldResumeDownload) {
                runCatching { enqueueResumeIfSessionActive() }
                    .onFailure { AppLog.w(TAG, "恢复下载会话后补入队续传失败", it) }
            }
            registerNetworkCallback()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLog.w(TAG, "异步加载更新初始状态失败", error)
        } finally {
            initialLoadCompleted = true
            initialization.complete(Unit)
            refreshNotification()
        }
    }

    private fun connectivityManager(): ConnectivityManager? = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private fun registerNetworkCallback() {
        val manager = connectivityManager() ?: return
        synchronized(networkCallbackLock) {
            if (released || networkCallbackRegistered) return
            try {
                manager.registerDefaultNetworkCallback(networkCallback)
                networkCallbackRegistered = true
            } catch (error: Exception) {
                AppLog.w(TAG, "注册网络状态回调失败", error)
            }
        }
    }

    /** 注销网络回调并取消全部协程任务；供应用退出或测试宿主显式释放单例资源。 */
    fun release() {
        cancelCheckJob()
        val manager = connectivityManager()
        val shouldUnregister = synchronized(networkCallbackLock) {
            released = true
            val registered = networkCallbackRegistered
            networkCallbackRegistered = false
            registered
        }
        if (shouldUnregister && manager != null) {
            runCatching { manager.unregisterNetworkCallback(networkCallback) }
                .onFailure { AppLog.w(TAG, "注销网络状态回调失败", it) }
        }
        initialization.complete(Unit)
        scope.cancel()
    }

    /** 网络恢复或切换到不计费网络时立即继续等待中的下载，并在尚无下载时自动检查更新。 */
    private fun onNetworkEnvironmentChanged() {
        if (isOfflineActive()) return
        val state = _state.value
        if (isOnUnmeteredNetwork() &&
            state.waitingForWifi &&
            !state.downloading &&
            state.availableVersionName != null &&
            !shouldSkipDownloadForCancelledVersion(
                latestVersion = state.availableVersionName,
                cancelledVersion = cancelledVersionName,
                manual = false,
            )
        ) {
            activeDownloadRequiresUnmetered = true
            UpdateScheduler.enqueueDownload(
                appContext,
                requireUnmetered = true,
                hasActiveSession = activeSession() != null,
            )
            _state.update {
                it.copy(downloading = true, downloadProgress = 0f, waitingForWifi = false)
                    .withoutUpdateError()
            }
            return
        }
        if (!state.downloading && state.readyVersionName == null) {
            checkOnForeground()
        }
    }

    /** 原子替换检查任务：新的 Job 先以 LAZY 创建，换入后取消旧任务再启动；下载由 WorkManager Worker 独立执行。 */
    private fun startCheckJob(manual: Boolean) {
        val job = scope.launch(start = CoroutineStart.LAZY) {
            checkInternal(manual = manual)
        }
        checkJobRef.getAndSet(job)?.cancel()
        job.start()
    }

    private fun cancelCheckJob() {
        checkJobRef.getAndSet(null)?.cancel()
    }

    private data class RestoredDownloadSession(
        val versionName: String,
        val progress: Float?,
    )

    /** 就绪包候选必须位于更新目录、文件存在且版本仍新于当前版本；是否需要/如何迁移标记交由 UpdateReadyPackageVerifier。 */
    private fun isValidReadyCandidate(storedReadyVersion: String?, storedReadyFile: File?): Boolean {
        if (storedReadyVersion == null || storedReadyFile == null) return false
        if (!AppVersion.isNewer(storedReadyVersion, BuildConfig.VERSION_NAME)) return false
        if (!UpdateVerification.isPathInsideUpdatesDir(updatesDirectory, storedReadyFile)) return false
        return storedReadyFile.exists()
    }

    /** 冷启动补偿入队判据：cachedSession 为进行中且临时文件真实存在，避免依赖 loadInitialState 的 offline 快照。 */
    private fun hasResumableTempFile(): Boolean {
        val session = activeSession() ?: return false
        if (!UpdateVerification.isAllowedDownloadUrl(session.apkUrl)) return false
        if (!AppVersion.isNewer(session.versionName, BuildConfig.VERSION_NAME)) return false
        return UpdateDownloadFiles.tempFile(updatesDirectory, session.versionName).exists()
    }

    /** 可续传会话：状态为进行中、apkUrl 合法、目标版本仍新于当前版本且临时文件存在；否则清理过期/非法会话。 */
    private fun resumableSession(): UpdateDownloadSession? {
        val session = activeSession() ?: return null
        if (restoredDownloadFromSession(session) == null) return null
        return session
    }

    private fun restoredDownloadFromSession(session: UpdateDownloadSession): RestoredDownloadSession? {
        if (!UpdateVerification.isAllowedDownloadUrl(session.apkUrl)) {
            clearSession()
            deleteTempFile(session.versionName)
            return null
        }
        val tempFile = UpdateDownloadFiles.tempFile(updatesDirectory, session.versionName)
        if (!AppVersion.isNewer(session.versionName, BuildConfig.VERSION_NAME)) {
            clearSession()
            deleteTempFile(session.versionName)
            return null
        }
        if (!tempFile.exists()) {
            clearSession()
            return null
        }
        val localBytes = tempFile.length().coerceAtLeast(0L)
        return RestoredDownloadSession(
            versionName = session.versionName,
            progress = UpdateResumeRules.progressFraction(localBytes, session.expectedTotalBytes),
        )
    }

    private fun loadInitialState(): UpdateUiState {
        val currentVersion = BuildConfig.VERSION_NAME
        val storedReadyVersion = preferences.getString(KEY_READY_VERSION, null)
        val storedReadyPath = preferences.getString(KEY_READY_PATH, null)
        val storedDismissedVersion = preferences.getString(KEY_DISMISSED_VERSION, null)
        val storedDismissedAtMs = preferences.getLong(KEY_DISMISSED_AT, 0L)
        val storedSkippedVersion = preferences.getString(KEY_SKIPPED_VERSION, null)
        val storedReadyFile = storedReadyPath?.let(::File)
        val readyCandidate = isValidReadyCandidate(storedReadyVersion, storedReadyFile)
        val readyVerificationError = if (readyCandidate && storedReadyVersion != null && storedReadyFile != null) {
            readyPackageVerifier.verifyOrMigrate(updatesDirectory, storedReadyFile, storedReadyVersion)
        } else {
            null
        }
        if (readyCandidate && readyVerificationError != null) {
            AppLog.w(
                TAG,
                "就绪更新包校验失败将重新下载 version=$storedReadyVersion kind=${readyVerificationError.kind}",
            )
        }
        val validReady = readyCandidate && readyVerificationError == null
        val storedSession = sessionStore.load()
        if (storedSession?.state == UpdateDownloadSessionState.VERIFIED && !validReady) {
            clearSession()
        }
        if (!validReady &&
            (
                storedReadyVersion != null ||
                    storedReadyPath != null ||
                    storedDismissedVersion != null ||
                    storedSkippedVersion != null
                )
        ) {
            if (storedReadyFile != null &&
                UpdateVerification.isPathInsideUpdatesDir(updatesDirectory, storedReadyFile)
            ) {
                try {
                    storedReadyFile.delete()
                } catch (error: Exception) {
                    AppLog.w(
                        TAG,
                        "删除失效更新包失败 file=${storedReadyFile.name} version=$storedReadyVersion",
                        error,
                    )
                }
            }
            preferences.edit()
                .remove(KEY_READY_VERSION)
                .remove(KEY_READY_PATH)
                .remove(KEY_PENDING_INSTALL)
                .remove(KEY_DISMISSED_VERSION)
                .remove(KEY_DISMISSED_AT)
                .remove(KEY_SKIPPED_VERSION)
                .apply()
            pendingInstallAfterPermission = false
        } else if (validReady) {
            if (storedDismissedVersion != null && storedDismissedVersion != storedReadyVersion) {
                preferences.edit()
                    .remove(KEY_DISMISSED_VERSION)
                    .remove(KEY_DISMISSED_AT)
                    .apply()
            }
            if (storedSkippedVersion != null && storedSkippedVersion != storedReadyVersion) {
                preferences.edit().remove(KEY_SKIPPED_VERSION).apply()
            }
        }
        val dismissedStillActive = storedDismissedVersion == storedReadyVersion &&
            shouldKeepPromptDismissed(
                dismissedAtMs = storedDismissedAtMs.takeIf { it > 0L },
                nowMs = System.currentTimeMillis(),
            )
        if (validReady && storedDismissedVersion == storedReadyVersion && !dismissedStillActive) {
            preferences.edit()
                .remove(KEY_DISMISSED_VERSION)
                .remove(KEY_DISMISSED_AT)
                .apply()
        }
        val promptDismissed = validReady && dismissedStillActive
        cachedDismissedVersion = if (promptDismissed) storedDismissedVersion else null
        cachedDismissedAtMs = if (promptDismissed) storedDismissedAtMs else 0L
        val offlineMode = readOfflineModePreference()
        val restoredDownload = storedSession
            ?.takeIf { it.state == UpdateDownloadSessionState.IN_PROGRESS }
            ?.let(::restoredDownloadFromSession)
        cachedSession = when {
            restoredDownload != null -> storedSession
            validReady && storedSession?.state == UpdateDownloadSessionState.VERIFIED -> storedSession
            else -> null
        }
        return UpdateUiState(
            currentVersionName = currentVersion,
            availableVersionName = restoredDownload?.versionName,
            downloading = restoredDownload != null && !offlineMode,
            downloadProgress = if (offlineMode) null else restoredDownload?.progress,
            waitingForWifi = false,
            readyVersionName = if (validReady) storedReadyVersion else null,
            readyApkPath = if (validReady) storedReadyPath else null,
            promptDismissed = promptDismissed,
            needsInstallPermission = !installCoordinator.canRequestInstall(),
            lastCheckedAtMs = preferences.getLong(KEY_LAST_CHECKED_AT, 0L).takeIf { it > 0L },
            skippedVersion = if (validReady && storedSkippedVersion == storedReadyVersion) {
                storedSkippedVersion
            } else {
                null
            },
            offlineMode = offlineMode,
        )
    }

    /** 仅离线模式是否开启：返回 IO 初始化时从 app_settings 的 offline_mode 键读取的进程内缓存，不阻塞调用线程。 */
    fun isOfflineModeEnabled(): Boolean = cachedOfflineMode

    /** 设置页切换仅离线模式时立即同步状态；开启时取消进行中的检查与后台下载任务。相同状态早返回避免重置前台检查节流。 */
    fun setOfflineMode(enabled: Boolean) {
        offlineModeTouched = true
        cachedOfflineMode = enabled
        if (!shouldApplyOfflineMode(_state.value.offlineMode, enabled, enabled)) return
        if (enabled) {
            cancelCheckJob()
            UpdateScheduler.cancelDownload(appContext)
            applyOfflineState()
        } else {
            lastForegroundCheckElapsedMs = 0L
            _state.update { it.copy(offlineMode = false) }
            scope.launch {
                if (resumeSessionAfterOfflineDisabled()) return@launch
                checkOnForeground()
            }
        }
    }

    /** 关闭仅离线模式时若存在进行中会话，直接恢复下载态并以 KEEP 重新入队续传（IO 协程调用，不在主线程读盘）。 */
    private suspend fun resumeSessionAfterOfflineDisabled(): Boolean {
        val session = activeSession() ?: return false
        val restored = restoredDownloadFromSession(session) ?: return false
        activeDownloadRequiresUnmetered = session.requireUnmetered
        _state.update {
            it.copy(
                availableVersionName = restored.versionName,
                downloading = true,
                downloadProgress = restored.progress,
                waitingForWifi = false,
            )
        }
        UpdateScheduler.enqueueDownload(
            appContext,
            requireUnmetered = session.requireUnmetered,
            hasActiveSession = true,
        )
        return true
    }

    private fun readOfflineModePreference(): Boolean = runCatching {
        settingsPreferences.getBoolean(SettingsCodec.KEY_OFFLINE_MODE, false)
    }.getOrDefault(false)

    private fun isOfflineActive(): Boolean = _state.value.offlineMode || isOfflineModeEnabled()

    private fun setError(
        kind: UpdateErrorKind,
        message: String,
        detail: String? = null,
        detailKind: UpdateErrorKind? = null,
    ) {
        _state.update { it.withUpdateError(kind, message, detail, detailKind) }
    }

    /** 用户离开更新界面或关闭提示条时清除瞬时网络/下载失败与不兼容提示，保留安装权限引导类错误。 */
    fun clearTransientError() {
        val state = _state.value
        if (!state.hasError) return
        if (!shouldAutoClearUpdateError(state.errorKind)) return
        _state.update { it.withoutUpdateError() }
    }

    private fun applyOfflineState() {
        userInitiatedDownload = false
        activeDownloadRequiresUnmetered = false
        _state.update {
            it.copy(
                offlineMode = true,
                checking = false,
                availableVersionName = null,
                downloading = false,
                downloadProgress = null,
                downloadUserInitiated = false,
                waitingForWifi = false,
            ).withoutUpdateError()
        }
    }

    fun checkOnForeground() {
        refreshDismissedReminderIfDue()
        if (isOfflineActive()) {
            applyOfflineState()
            return
        }
        // 下载由 Worker 独立执行；检查不替换或取消正在进行的下载任务。
        if (_state.value.downloading) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastForegroundCheckElapsedMs < FOREGROUND_CHECK_THROTTLE_MS) return
        lastForegroundCheckElapsedMs = now
        startCheckJob(manual = false)
    }

    fun manualCheck() {
        refreshDismissedReminderIfDue()
        if (isOfflineActive()) {
            applyOfflineState()
            return
        }
        if (_state.value.downloading && isDownloadWorkerActive()) return
        // 同步进入检查中并清除上次错误，避免弱网等待期间界面停留在旧状态或已是最新版本。
        _state.update { it.copy(checking = true).withoutUpdateError() }
        lastForegroundCheckElapsedMs = SystemClock.elapsedRealtime()
        startCheckJob(manual = true)
    }

    suspend fun backgroundCheck(): BackgroundCheckOutcome {
        if (isOfflineActive()) {
            applyOfflineState()
            return BackgroundCheckOutcome.SUCCESS
        }
        return checkInternal(manual = false)
    }

    /** 非 Wi-Fi 下等待自动下载时，用户主动选择使用当前网络（移动数据）立即下载。 */
    fun downloadOnCurrentNetwork() {
        if (isOfflineActive()) {
            applyOfflineState()
            return
        }
        val state = _state.value
        if (state.downloading || state.readyVersionName != null) return
        if (state.availableVersionName == null) {
            manualCheck()
            return
        }
        updateCancelledVersion(null)
        if (!hasNetworkConnection()) {
            reportNetworkUnavailableForRetry()
            return
        }
        userInitiatedDownload = true
        userCancelledDownload = false
        activeDownloadRequiresUnmetered = false
        UpdateScheduler.enqueueDownload(
            appContext,
            requireUnmetered = false,
            replaceActiveSession = true,
            hasActiveSession = activeSession() != null,
        )
        _state.update {
            it.copy(
                downloading = true,
                downloadProgress = 0f,
                downloadUserInitiated = true,
                waitingForWifi = false,
            ).withoutUpdateError()
        }
    }

    /**
     * 下载失败后重试：默认要求不计费网络（requireUnmetered = true），当前为计费网络时排队等待 Wi-Fi 并进入等待态；
     * 调用方在移动数据场景须经确认后传入 requireUnmetered = false 才使用当前网络立即下载。
     */
    fun retryDownload(requireUnmetered: Boolean = true) {
        if (isOfflineActive()) {
            applyOfflineState()
            return
        }
        val state = _state.value
        if (state.downloading) return
        if (state.availableVersionName == null) {
            manualCheck()
            return
        }
        updateCancelledVersion(null)
        if (!hasNetworkConnection()) {
            reportNetworkUnavailableForRetry()
            return
        }
        val waitForWifi = shouldWaitForWifiOnRetry(
            requireUnmetered = requireUnmetered,
            onUnmeteredNetwork = isOnUnmeteredNetwork(),
        )
        userInitiatedDownload = true
        userCancelledDownload = false
        activeDownloadRequiresUnmetered = requireUnmetered
        UpdateScheduler.enqueueDownload(
            appContext,
            requireUnmetered = requireUnmetered,
            replaceActiveSession = true,
            hasActiveSession = activeSession() != null,
        )
        _state.update {
            if (waitForWifi) {
                it.copy(
                    downloading = false,
                    downloadProgress = null,
                    downloadUserInitiated = true,
                    waitingForWifi = true,
                ).withoutUpdateError()
            } else {
                it.copy(
                    downloading = true,
                    downloadProgress = 0f,
                    downloadUserInitiated = true,
                    waitingForWifi = false,
                ).withoutUpdateError()
            }
        }
    }

    suspend fun backgroundDownload(requireUnmetered: Boolean = true): BackgroundCheckOutcome {
        initialization.await()
        if (isOfflineActive()) {
            userInitiatedDownload = false
            applyOfflineState()
            return BackgroundCheckOutcome.SUCCESS
        }
        activeDownloadRequiresUnmetered = requireUnmetered
        userCancelledDownload = false
        val manual = consumeUserInitiatedDownload()
        return downloadWriteMutex.withLock {
            backgroundDownloadLocked(manual = manual)
        }
    }

    /** 取消等待 Wi-Fi 或进行中的自动下载：取消排队任务、记录被取消版本并回到仅有可用新版本的状态，不记住忽略。 */
    fun cancelWaitingDownload() {
        cancelWaitingDownload(versionName = null)
    }

    /**
     * 取消自动下载并持久化被取消版本；versionName 供冷进程通知取消传入目标版本，
     * 不依赖异步初始化完成后的状态流，进程重启后自动检查与网络恢复仍跳过该版本。
     */
    internal fun cancelWaitingDownload(versionName: String?): Job? {
        val state = _state.value
        val activeDownload = state.waitingForWifi || state.downloading
        if (!activeDownload && versionName == null) return null
        val targetVersion = state.availableVersionName
            ?: state.readyVersionName
            ?: versionName
            ?: cancelledVersionName
        // 先置位用户取消标记，再启动清理与取消 Worker，避免取消清理路径被误判为系统停止而重新入队。
        userCancelledDownload = true
        userInitiatedDownload = false
        activeDownloadRequiresUnmetered = false
        val persistJob = if (targetVersion != null) updateCancelledVersion(targetVersion) else null
        cancelCheckJob()
        UpdateScheduler.cancelDownload(appContext)
        _state.update {
            it.copy(downloading = false, downloadProgress = null, downloadUserInitiated = false, waitingForWifi = false)
        }
        return scope.launch {
            clearDownloadSessionAndTemp(targetVersion)
            persistJob?.join()
        }
    }

    /**
     * 清除进行中下载会话并删除对应临时文件；IO 协程调用。
     * 不清 VERIFIED 标记（避免取消清理抹掉刚完成的已校验标记），也不清新版本或其他版本的进行中会话。
     */
    private fun clearDownloadSessionAndTemp(versionName: String?) {
        runCatching {
            val current = cachedSession ?: sessionStore.load()
            if (current?.state == UpdateDownloadSessionState.VERIFIED) return@runCatching
            if (isOtherVersionInProgress(current, versionName)) return@runCatching
            if (current?.state == UpdateDownloadSessionState.IN_PROGRESS) {
                clearSession()
            } else if (current == null) {
                cachedSession = null
            }
            val deleteVersion = versionName ?: current?.versionName
            if (deleteVersion != null) deleteTempFile(deleteVersion)
        }.onFailure { AppLog.w(TAG, "清理下载会话与临时文件失败 version=$versionName", it) }
    }

    private fun isOtherVersionInProgress(current: UpdateDownloadSession?, versionName: String?): Boolean {
        if (current == null || versionName == null) return false
        return current.state == UpdateDownloadSessionState.IN_PROGRESS && current.versionName != versionName
    }

    /**
     * 通知接收器在 IO 协程调用：等待初始化完成后再取消，冷进程也不依赖未加载的状态流；
     * 等待取消版本 commit 写盘任务完成后再返回，确保接收器 finish 前记录已落盘。
     */
    internal suspend fun cancelWaitingDownloadFromNotification(versionName: String?) {
        initialization.await()
        cancelWaitingDownload(versionName)?.join()
    }

    /**
     * 更新被取消版本缓存并投递 IO 写盘任务：null 清除 app_update 中的取消记录。
     * 写盘使用 commit 保证任务完成时记录已落盘，通知接收器可 join 等待后再 finish。
     */
    private fun updateCancelledVersion(version: String?): Job? {
        if (cancelledVersionName == version) return null
        cancelledVersionName = version
        return scope.launch {
            runCatching {
                val editor = preferences.edit()
                if (version == null) {
                    editor.remove(KEY_CANCELLED_VERSION)
                } else {
                    editor.putString(KEY_CANCELLED_VERSION, version)
                }
                if (!editor.commit()) {
                    AppLog.w(TAG, "保存取消下载版本失败 version=$version commit=false")
                }
            }.onFailure { AppLog.w(TAG, "保存取消下载版本失败 version=$version", it) }
        }
    }

    /** 用户关闭失败通知：仅清理通知，不改变更新错误状态，同一失败状态不立即重复弹出。 */
    internal fun dismissDownloadFailureNotification() {
        notificationController.dismiss()
    }

    /** Worker 因系统停止（含约束丢失与 Android 15 dataSync 6 小时上限）结束且非用户取消时补入队续传。 */
    internal fun handleDownloadWorkerStopped() {
        if (userCancelledDownload || isOfflineActive()) return
        runCatching { enqueueResumeIfSessionActive() }
            .onFailure { AppLog.w(TAG, "Worker 停止后补入队续传失败", it) }
    }

    private suspend fun checkInternal(manual: Boolean): BackgroundCheckOutcome {
        initialization.await()
        if (manual && _state.value.downloading && !isDownloadWorkerActive()) {
            // 冷启动恢复出的下载态可能已无活跃 Worker，手动检查先清掉过期下载态再正常探测。
            _state.update {
                it.copy(downloading = false, downloadProgress = null, downloadUserInitiated = false, waitingForWifi = false)
            }
        }
        if (!manual && isDownloadSessionActive()) return BackgroundCheckOutcome.SUCCESS
        if (manual && isDownloadWorkerActive() && _state.value.downloading) return BackgroundCheckOutcome.SUCCESS
        return mutex.withLock { checkInternalLocked(manual) }
    }

    /** 存在进行中下载会话或正在下载时检查直接返回当前状态，不探测也不等待下载互斥锁。 */
    private fun isDownloadSessionActive(): Boolean = _state.value.downloading || resumableSession() != null

    private sealed interface ReleaseProbe {
        /** 已完成探测：无新版本、已被忽略、已就绪、已抑制或离线，无需下载或入队。 */
        data object Settled : ReleaseProbe

        /** 发现可下载/可入队的新版本，附带最新忽略版本判定。 */
        data class Downloadable(
            val latest: ReleaseInfo,
            val skippedForLatest: String?,
        ) : ReleaseProbe
    }

    /** 检查与 Worker 下载共用的 Release 探测：更新 lastChecked/可用版本/就绪状态，不发起下载或入队。 */
    private suspend fun probeLatestLocked(manual: Boolean): ReleaseProbe {
        if (isOfflineActive()) {
            applyOfflineState()
            return ReleaseProbe.Settled
        }
        if (_state.value.offlineMode) {
            _state.update { it.copy(offlineMode = false) }
        }
        if (manual) {
            suppressedIncompatibleVersion = null
            updateCancelledVersion(null)
            _state.update { it.copy(checking = true).withoutUpdateError() }
        }
        val latest = releaseSource.fetchLatest()
        if (isOfflineActive()) {
            applyOfflineState()
            return ReleaseProbe.Settled
        }
        val checkedAt = System.currentTimeMillis()
        preferences.edit().putLong(KEY_LAST_CHECKED_AT, checkedAt).apply()
        if (latest == null || !AppVersion.isNewer(latest.versionName, BuildConfig.VERSION_NAME)) {
            updateCancelledVersion(null)
            clearStaleReadyLocked()
            preferences.edit().remove(KEY_SKIPPED_VERSION).apply()
            _state.update {
                it.copy(
                    checking = false,
                    availableVersionName = null,
                    downloading = false,
                    downloadProgress = null,
                    downloadUserInitiated = false,
                    waitingForWifi = false,
                    skippedVersion = null,
                    lastCheckedAtMs = checkedAt,
                ).withoutUpdateError()
            }
            return ReleaseProbe.Settled
        }
        if (cancelledVersionName != null && cancelledVersionName != latest.versionName) {
            updateCancelledVersion(null)
        }
        if (!manual && latest.versionName == suppressedIncompatibleVersion) {
            _state.update {
                it.copy(
                    checking = false,
                    availableVersionName = null,
                    downloading = false,
                    downloadProgress = null,
                    downloadUserInitiated = false,
                    waitingForWifi = false,
                    lastCheckedAtMs = checkedAt,
                ).withoutUpdateError()
            }
            return ReleaseProbe.Settled
        }
        val readyPath = _state.value.readyApkPath ?: preferences.getString(KEY_READY_PATH, null)
        val readyVersion = _state.value.readyVersionName ?: preferences.getString(KEY_READY_VERSION, null)
        val storedSkippedVersion = _state.value.skippedVersion
            ?: preferences.getString(KEY_SKIPPED_VERSION, null)
        val skippedForLatest = resolveSkippedVersionForCheck(
            storedSkippedVersion = storedSkippedVersion,
            latestVersion = latest.versionName,
            manual = manual,
        )
        if (storedSkippedVersion != null && skippedForLatest == null) {
            preferences.edit().remove(KEY_SKIPPED_VERSION).apply()
            if (_state.value.skippedVersion != null) {
                _state.update { it.copy(skippedVersion = null) }
            }
        }
        if (readyVersion == latest.versionName && isReadyFileValid(latest.versionName, readyPath)) {
            _state.update {
                it.copy(
                    checking = false,
                    availableVersionName = latest.versionName,
                    downloading = false,
                    downloadProgress = null,
                    downloadUserInitiated = false,
                    waitingForWifi = false,
                    readyVersionName = latest.versionName,
                    readyApkPath = readyPath,
                    skippedVersion = skippedForLatest,
                    lastCheckedAtMs = checkedAt,
                ).withoutUpdateError()
            }
            return ReleaseProbe.Settled
        }
        _state.update {
            it.copy(
                checking = false,
                availableVersionName = latest.versionName,
                skippedVersion = skippedForLatest,
                lastCheckedAtMs = checkedAt,
            ).withoutUpdateError()
        }
        return ReleaseProbe.Downloadable(latest = latest, skippedForLatest = skippedForLatest)
    }

    private fun isReadyFileValid(versionName: String, path: String?): Boolean {
        if (path == null) return false
        val file = File(path)
        if (!UpdateVerification.isPathInsideUpdatesDir(updatesDirectory, file)) return false
        if (!file.exists()) return false
        val marker = cachedSession ?: sessionStore.load()
        return UpdateInstallPolicy.isReadyMarkerValid(marker, file) && marker?.versionName == versionName
    }

    /** 前台/后台检查只探测最新版本并统一经 UpdateScheduler.enqueueDownload 入队 Worker，不内联下载。 */
    private suspend fun checkInternalLocked(manual: Boolean): BackgroundCheckOutcome {
        if (isOfflineActive()) {
            applyOfflineState()
            return BackgroundCheckOutcome.SUCCESS
        }
        if (_state.value.downloading) {
            return BackgroundCheckOutcome.SUCCESS
        }
        try {
            val probe = probeLatestLocked(manual)
            if (probe !is ReleaseProbe.Downloadable) {
                return BackgroundCheckOutcome.SUCCESS
            }
            if (probe.skippedForLatest != null) {
                return BackgroundCheckOutcome.SUCCESS
            }
            val latest = probe.latest
            if (shouldSkipDownloadForCancelledVersion(
                    latestVersion = latest.versionName,
                    cancelledVersion = cancelledVersionName,
                    manual = manual,
                )
            ) {
                _state.update {
                    it.copy(
                        checking = false,
                        downloading = false,
                        downloadProgress = null,
                        downloadUserInitiated = false,
                        waitingForWifi = false,
                    )
                }
                return BackgroundCheckOutcome.SUCCESS
            }
            val currentState = _state.value
            if ((currentState.downloading || currentState.waitingForWifi) &&
                currentState.availableVersionName == latest.versionName
            ) {
                _state.update { it.copy(checking = false) }
                return BackgroundCheckOutcome.SUCCESS
            }
            if (isOfflineActive()) {
                applyOfflineState()
                return BackgroundCheckOutcome.SUCCESS
            }
            val onUnmetered = isOnUnmeteredNetwork()
            if (manual) userInitiatedDownload = true
            activeDownloadRequiresUnmetered = true
            _state.update {
                it.copy(
                    checking = false,
                    downloading = onUnmetered,
                    downloadProgress = if (onUnmetered) 0f else null,
                    downloadUserInitiated = manual,
                    waitingForWifi = !onUnmetered,
                )
            }
            UpdateScheduler.enqueueDownload(
                appContext,
                requireUnmetered = true,
                hasActiveSession = activeSession() != null,
            )
            return BackgroundCheckOutcome.SUCCESS
        } catch (error: CancellationException) {
            if (isOfflineActive()) {
                applyOfflineState()
                return BackgroundCheckOutcome.SUCCESS
            }
            _state.update { if (it.checking) it.copy(checking = false) else it }
            throw error
        } catch (error: Exception) {
            AppLog.w(TAG, "检查更新失败 manual=$manual", error)
            val failure = UpdateErrorPolicy.classifyCheckFailure(error)
            _state.update {
                it.copy(
                    checking = false,
                    downloading = false,
                    downloadProgress = null,
                    downloadUserInitiated = false,
                ).withUpdateError(
                    failure.kind,
                    failure.message,
                    failure.detail,
                    failure.detailKind,
                )
            }
            return if (failure.retryable) {
                BackgroundCheckOutcome.RETRY
            } else {
                BackgroundCheckOutcome.FAILURE
            }
        }
    }

    private data class PreparedDownload(
        val release: ReleaseInfo,
        val session: UpdateDownloadSession,
        val skippedForLatest: String?,
    )

    /** 会话进行中且临时文件存在时直接续传不重新探测；否则在互斥锁内探测并写入新会话。 */
    private suspend fun prepareDownloadTarget(manual: Boolean): PreparedDownload? {
        val resumable = resumableSession()
        if (resumable != null) {
            return PreparedDownload(
                release = ReleaseInfo(
                    versionName = resumable.versionName,
                    tagName = resumable.versionName,
                    apkUrl = resumable.apkUrl,
                    releaseNotes = "",
                    releaseUrl = "",
                ),
                session = resumable,
                skippedForLatest = null,
            )
        }
        return mutex.withLock { probeAndCreateDownloadSession(manual) }
    }

    private suspend fun probeAndCreateDownloadSession(manual: Boolean): PreparedDownload? {
        val probe = probeLatestLocked(manual)
        if (probe !is ReleaseProbe.Downloadable) {
            _state.update {
                it.copy(downloading = false, downloadProgress = null, downloadUserInitiated = false, waitingForWifi = false)
            }
            return null
        }
        val latest = probe.latest
        val skippedForLatest = probe.skippedForLatest
        if (shouldSkipDownloadForCancelledVersion(
                latestVersion = latest.versionName,
                cancelledVersion = cancelledVersionName,
                manual = manual,
            )
        ) {
            _state.update {
                it.copy(
                    checking = false,
                    downloading = false,
                    downloadProgress = null,
                    downloadUserInitiated = false,
                    waitingForWifi = false,
                )
            }
            return null
        }
        if (isOfflineActive()) {
            applyOfflineState()
            return null
        }
        deleteTempFile(latest.versionName)
        val session = UpdateDownloadSession(
            versionName = latest.versionName,
            apkUrl = latest.apkUrl,
            expectedTotalBytes = 0L,
            resumeValidator = "",
            requireUnmetered = activeDownloadRequiresUnmetered,
            state = UpdateDownloadSessionState.IN_PROGRESS,
        )
        writeSession(session)
        return PreparedDownload(latest, session, skippedForLatest)
    }

    /** 下载响应头确定期望总长与续传校验子后立即持久化到当前进行中会话。 */
    private fun persistDownloadMetadata(
        versionName: String,
        expectedTotalBytes: Long,
        resumeValidator: String,
    ) {
        val current = cachedSession ?: sessionStore.load() ?: return
        if (current.state != UpdateDownloadSessionState.IN_PROGRESS || current.versionName != versionName) {
            return
        }
        if (current.expectedTotalBytes == expectedTotalBytes && current.resumeValidator == resumeValidator) {
            return
        }
        writeSession(
            current.copy(
                expectedTotalBytes = expectedTotalBytes,
                resumeValidator = resumeValidator,
            ),
        )
    }

    private fun completeDownloadSuccess(
        release: ReleaseInfo,
        apkFile: File,
        skippedForLatest: String?,
        session: UpdateDownloadSession,
    ): Boolean {
        val skippedOnComplete = (_state.value.skippedVersion ?: skippedForLatest)
            ?.takeIf { it == release.versionName }
        val verifiedSession = buildVerifiedDownloadSession(
            currentSession = cachedSession ?: sessionStore.load(),
            startedSession = session,
            release = release,
            apkFile = apkFile,
        )
        if (!writeSession(verifiedSession)) {
            AppLog.w(TAG, "保存已校验标记失败，保留就绪状态回滚机会 version=${release.versionName}")
            return false
        }
        val readyEditor = preferences.edit()
            .putString(KEY_READY_VERSION, release.versionName)
            .putString(KEY_READY_PATH, apkFile.absolutePath)
            .remove(KEY_PENDING_INSTALL)
            .remove(KEY_DISMISSED_VERSION)
            .remove(KEY_DISMISSED_AT)
        if (skippedOnComplete == null) readyEditor.remove(KEY_SKIPPED_VERSION)
        if (!readyEditor.commit()) {
            AppLog.w(TAG, "保存就绪更新状态失败 version=${release.versionName} commit=false")
            clearSession()
            return false
        }
        cachedDismissedVersion = null
        cachedDismissedAtMs = 0L
        updateCancelledVersion(null)
        pendingInstallAfterPermission = false
        _state.update {
            it.copy(
                checking = false,
                downloading = false,
                downloadProgress = null,
                downloadUserInitiated = false,
                waitingForWifi = false,
                readyVersionName = release.versionName,
                readyApkPath = apkFile.absolutePath,
                promptDismissed = false,
                skippedVersion = skippedOnComplete,
                needsInstallPermission = !installCoordinator.canRequestInstall(),
            ).withoutUpdateError()
        }
        return true
    }

    /**
     * 仅在 UpdateDownloadWorker 协程内执行真实下载：会话进行中且有临时文件时直接续传不重新探测；
     * 否则探测最新 Release 并写入新会话，再调用 UpdateDownloader 下载、校验、保存就绪包并更新状态流与通知。
     */
    private suspend fun backgroundDownloadLocked(manual: Boolean): BackgroundCheckOutcome {
        val generation = downloadGeneration.incrementAndGet()
        latestDownloadGeneration = generation
        try {
            val prepared = prepareDownloadTarget(manual)
            if (prepared == null) {
                return BackgroundCheckOutcome.SUCCESS
            }
            val release = prepared.release
            val session = prepared.session.copy(requireUnmetered = activeDownloadRequiresUnmetered)
            if (session != prepared.session) writeSession(session)
            val tempFile = UpdateDownloadFiles.tempFile(updatesDirectory, release.versionName)
            val initialBytes = if (tempFile.exists()) tempFile.length().coerceAtLeast(0L) else 0L
            _state.update {
                it.copy(
                    checking = false,
                    availableVersionName = release.versionName,
                    downloading = true,
                    downloadProgress = UpdateResumeRules.progressFraction(initialBytes, session.expectedTotalBytes),
                    waitingForWifi = false,
                ).withoutUpdateError()
            }
            try {
                val apkFile = downloader.download(
                    release = release,
                    session = session,
                    onProgress = { downloadedBytes, totalBytes ->
                        if (isOfflineActive()) throw CancellationException("仅离线模式已开启")
                        val progress = UpdateResumeRules.progressFraction(downloadedBytes, totalBytes)
                        _state.update { current ->
                            if (current.downloading) current.copy(downloadProgress = progress) else current
                        }
                    },
                    onResponseMetadata = { totalBytes, validator ->
                        persistDownloadMetadata(release.versionName, totalBytes, validator)
                    },
                )
                if (!completeDownloadSuccess(release, apkFile, prepared.skippedForLatest, session)) {
                    throw IOException("保存已校验更新状态失败")
                }
                return BackgroundCheckOutcome.SUCCESS
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLog.w(TAG, "后台下载处理失败", error)
                return handleDownloadError(latest = release, manual = manual, error = error)
            }
        } catch (error: CancellationException) {
            if (isOfflineActive()) {
                applyOfflineState()
                return BackgroundCheckOutcome.SUCCESS
            }
            if (latestDownloadGeneration == generation) {
                resetDownloadStateAfterCancellation()
                if (!userCancelledDownload) {
                    runCatching { enqueueResumeIfSessionActive() }
                        .onFailure { AppLog.w(TAG, "取消后补入队续传失败", it) }
                }
            }
            throw error
        } catch (error: Exception) {
            AppLog.w(TAG, "后台下载更新失败 manual=$manual", error)
            val failure = UpdateErrorPolicy.classifyCheckFailure(error)
            _state.update {
                it.copy(
                    checking = false,
                    downloading = false,
                    downloadProgress = null,
                    downloadUserInitiated = false,
                    waitingForWifi = false,
                ).withUpdateError(
                    failure.kind,
                    failure.message,
                    failure.detail,
                    failure.detailKind,
                )
            }
            return if (failure.retryable) {
                BackgroundCheckOutcome.RETRY
            } else {
                BackgroundCheckOutcome.FAILURE
            }
        }
    }

    private fun isDownloadUrlPermanentError(kind: UpdateErrorKind?): Boolean = when (kind) {
        UpdateErrorKind.DOWNLOAD_URL_INSECURE,
        UpdateErrorKind.DOWNLOAD_REDIRECT_INSECURE,
        UpdateErrorKind.DOWNLOAD_REDIRECT_MISSING,
        UpdateErrorKind.DOWNLOAD_TOO_MANY_REDIRECTS,
        UpdateErrorKind.DOWNLOAD_REDIRECT_INVALID,
        -> true
        else -> false
    }

    /** 下载异常归类：后台自动下载遇安装不兼容错误静默清理，用户主动下载展示中性提示；超时返回可重试。 */
    private fun handleDownloadError(
        latest: ReleaseInfo,
        manual: Boolean,
        error: Exception,
    ): BackgroundCheckOutcome {
        AppLog.e(TAG, "下载更新失败 version=${latest.versionName} manual=$manual", error)
        val downloadError = error as? UpdateDownloadException
        val downloadKind = downloadError?.kind
        if (shouldSilentlyClearDownloadError(downloadKind, manual)) {
            AppLog.w(
                TAG,
                "更新包与当前设备不兼容，已静默清理下载状态 version=${latest.versionName} kind=$downloadKind",
            )
            suppressedIncompatibleVersion = latest.versionName
            clearDownloadSessionAndTemp(latest.versionName)
            _state.update { it.withoutSilentDownloadFailure() }
            return BackgroundCheckOutcome.SUCCESS
        }
        if (downloadKind == UpdateErrorKind.DOWNLOAD_APK_EMPTY || isDownloadUrlPermanentError(downloadKind)) {
            clearDownloadSessionAndTemp(latest.versionName)
        }
        val isTimeout = downloadKind == UpdateErrorKind.DOWNLOAD_TIMEOUT ||
            error is java.net.SocketTimeoutException ||
            error.message?.contains("timeout", ignoreCase = true) == true
        if (isTimeout) {
            _state.update {
                it.copy(
                    checking = false,
                    downloading = false,
                    downloadProgress = null,
                    downloadUserInitiated = false,
                    waitingForWifi = false,
                ).withUpdateError(
                    kind = UpdateErrorKind.DOWNLOAD_TIMEOUT,
                    message = "下载更新超时，请检查网络后重试",
                    detail = null,
                )
            }
            return BackgroundCheckOutcome.RETRY
        }
        if (isInstallIncompatibleErrorKind(downloadKind)) {
            clearDownloadSessionAndTemp(latest.versionName)
            _state.update {
                it.copy(
                    checking = false,
                    downloading = false,
                    downloadProgress = null,
                    downloadUserInitiated = false,
                    waitingForWifi = false,
                ).withUpdateError(
                    kind = downloadKind ?: UpdateErrorKind.DOWNLOAD_FAILED,
                    message = "更新包无法在当前设备安装，请前往 GitHub 发布页下载",
                    detail = null,
                    detailKind = null,
                )
            }
            return BackgroundCheckOutcome.SUCCESS
        }
        val detailKind = downloadKind ?: UpdateErrorKind.RETRY_LATER
        val retryable = shouldRetryBackgroundDownload(error)
        _state.update {
            it.copy(
                checking = false,
                downloading = false,
                downloadProgress = null,
                downloadUserInitiated = false,
                waitingForWifi = false,
            ).withUpdateError(
                kind = UpdateErrorKind.DOWNLOAD_FAILED,
                message = "下载更新失败，请检查网络后重试",
                detail = if (downloadError != null) downloadError.detail else error.message,
                detailKind = detailKind,
            )
        }
        return if (retryable) {
            BackgroundCheckOutcome.RETRY
        } else {
            BackgroundCheckOutcome.FAILURE
        }
    }

    private fun clearStaleReadyLocked() {
        val readyVersion = _state.value.readyVersionName
        if (readyVersion == null || !AppVersion.isNewer(readyVersion, BuildConfig.VERSION_NAME)) {
            val stalePath = _state.value.readyApkPath ?: preferences.getString(KEY_READY_PATH, null)
            if (stalePath != null) {
                val staleFile = File(stalePath)
                if (UpdateVerification.isPathInsideUpdatesDir(updatesDirectory, staleFile)) {
                    try {
                        staleFile.delete()
                    } catch (error: Exception) {
                        AppLog.w(TAG, "删除过期更新包失败 file=${staleFile.name}", error)
                    }
                }
            }
            preferences.edit()
                .remove(KEY_READY_VERSION)
                .remove(KEY_READY_PATH)
                .remove(KEY_PENDING_INSTALL)
                .remove(KEY_DISMISSED_VERSION)
                .remove(KEY_DISMISSED_AT)
                .remove(KEY_SKIPPED_VERSION)
                .apply()
            val currentSession = cachedSession ?: sessionStore.load()
            if (currentSession?.state == UpdateDownloadSessionState.VERIFIED) {
                clearSession()
            }
            cachedDismissedVersion = null
            cachedDismissedAtMs = 0L
            pendingInstallAfterPermission = false
            if (_state.value.readyVersionName != null ||
                _state.value.readyApkPath != null ||
                _state.value.promptDismissed ||
                _state.value.skippedVersion != null
            ) {
                _state.update {
                    it.copy(
                        readyVersionName = null,
                        readyApkPath = null,
                        promptDismissed = false,
                        skippedVersion = null,
                        needsInstallPermission = !installCoordinator.canRequestInstall(),
                    )
                }
            }
        }
    }

    fun dismissPrompt() {
        val readyVersion = _state.value.readyVersionName
        if (readyVersion != null) {
            val dismissedAtMs = System.currentTimeMillis()
            cachedDismissedVersion = readyVersion
            cachedDismissedAtMs = dismissedAtMs
            scope.launch {
                runCatching {
                    preferences.edit()
                        .putString(KEY_DISMISSED_VERSION, readyVersion)
                        .putLong(KEY_DISMISSED_AT, dismissedAtMs)
                        .apply()
                }.onFailure { AppLog.w(TAG, "保存稍后提醒失败", it) }
            }
        }
        _state.update { it.copy(promptDismissed = true) }
    }

    /** 稍后提醒到期或已切换为其他就绪版本时重新放行弹窗；使用 IO 初始化缓存判定，不在调用线程读偏好。 */
    private fun refreshDismissedReminderIfDue() {
        val state = _state.value
        val readyVersion = state.readyVersionName ?: return
        if (!state.promptDismissed) return
        val storedVersion = cachedDismissedVersion
        val stillDismissed = storedVersion == readyVersion &&
            shouldKeepPromptDismissed(
                dismissedAtMs = cachedDismissedAtMs.takeIf { it > 0L },
                nowMs = System.currentTimeMillis(),
            )
        if (!stillDismissed) {
            cachedDismissedVersion = null
            cachedDismissedAtMs = 0L
            _state.update { it.copy(promptDismissed = false) }
            scope.launch {
                runCatching {
                    preferences.edit()
                        .remove(KEY_DISMISSED_VERSION)
                        .remove(KEY_DISMISSED_AT)
                        .apply()
                }.onFailure { AppLog.w(TAG, "清理过期稍后提醒失败", it) }
            }
        }
    }

    fun skipCurrentVersion() {
        val version = _state.value.readyVersionName ?: _state.value.availableVersionName ?: return
        _state.update { it.copy(skippedVersion = version) }
        scope.launch {
            runCatching {
                preferences.edit().putString(KEY_SKIPPED_VERSION, version).apply()
            }.onFailure { AppLog.w(TAG, "保存忽略版本失败", it) }
        }
    }

    fun setPlaybackScreenActive(active: Boolean) {
        if (_state.value.promptSuspended != active) {
            _state.update { it.copy(promptSuspended = active) }
        }
    }

    /** 用户主动触发安装：等待异步初始化加载就绪状态后，委托 UpdateInstallCoordinator 在 IO 线程校验并拉起或引导安装权限。 */
    fun startInstall() {
        scope.launch {
            initialization.await()
            invalidateVerifiedCacheForInstall()
            installCoordinator.startInstall(_state.value.readyApkPath, _state.value.readyVersionName)
        }
    }

    /** 安装前复验可能由安装协调器迁移补写 VERIFIED 标记；失效旧缓存让后续读取回到磁盘最新标记。 */
    private fun invalidateVerifiedCacheForInstall() {
        if (cachedSession?.state == UpdateDownloadSessionState.VERIFIED) {
            cachedSession = null
        }
    }

    /** 宿主回到前台时在 IO 线程检查安装权限，仅对用户主动安装请求执行授权续装，不自动拉起安装器。 */
    fun onHostResumed() {
        hostResumed = true
        scope.launch { handleHostResumed() }
    }

    private suspend fun handleHostResumed() {
        initialization.await()
        if (!hostResumed) return
        val canInstall = installCoordinator.canRequestInstall()
        if (_state.value.needsInstallPermission != !canInstall) {
            _state.update { it.copy(needsInstallPermission = !canInstall) }
        }
        if (pendingInstallAfterPermission && canInstall) {
            pendingInstallAfterPermission = false
            preferences.edit().putBoolean(KEY_PENDING_INSTALL, false).apply()
            if (!hostResumed) return
            invalidateVerifiedCacheForInstall()
            if (installCoordinator.continuePendingInstall(_state.value.readyApkPath, _state.value.readyVersionName)) return
        }
        refreshNotification()
        checkOnForeground()
    }

    fun onHostPaused() {
        hostResumed = false
        clearTransientError()
    }

    private fun clearReadyState(
        kind: UpdateErrorKind,
        message: String,
        detail: String? = null,
        detailKind: UpdateErrorKind? = null,
    ) {
        val apkPath = _state.value.readyApkPath ?: preferences.getString(KEY_READY_PATH, null)
        if (apkPath != null) {
            val apkFile = File(apkPath)
            if (UpdateVerification.isPathInsideUpdatesDir(updatesDirectory, apkFile)) {
                try {
                    apkFile.delete()
                } catch (error: Exception) {
                    AppLog.w(TAG, "删除不可用更新包失败 file=${apkFile.name}", error)
                }
            }
        }
        val currentSession = cachedSession ?: sessionStore.load()
        if (currentSession?.state == UpdateDownloadSessionState.VERIFIED) {
            clearSession()
        }
        preferences.edit()
            .remove(KEY_READY_VERSION)
            .remove(KEY_READY_PATH)
            .remove(KEY_PENDING_INSTALL)
            .remove(KEY_DISMISSED_VERSION)
            .remove(KEY_DISMISSED_AT)
            .remove(KEY_SKIPPED_VERSION)
            .apply()
        cachedDismissedVersion = null
        cachedDismissedAtMs = 0L
        pendingInstallAfterPermission = false
        _state.update {
            it.copy(
                readyVersionName = null,
                readyApkPath = null,
                downloading = false,
                downloadProgress = null,
                downloadUserInitiated = false,
                waitingForWifi = false,
                promptDismissed = false,
                skippedVersion = null,
            ).withUpdateError(kind, message, detail, detailKind)
        }
    }

    /** 当前默认网络是否具备互联网连接；无活动网络或缺少互联网能力时视为断网。 */
    fun hasNetworkConnection(): Boolean {
        val connectivityManager = connectivityManager() ?: return false
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** 当前默认网络是否具备互联网且为不计费网络（Wi-Fi 等），供界面决定重试前是否需移动网络确认。 */
    fun isOnUnmeteredNetwork(): Boolean {
        val connectivityManager = connectivityManager() ?: return false
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    /** 断网重试时直接写入网络不可用错误并清除下载态，避免停在 0% 无提示。 */
    private fun reportNetworkUnavailableForRetry() {
        _state.update {
            it.copy(downloading = false, downloadProgress = null, waitingForWifi = false, downloadUserInitiated = false).withUpdateError(
                UpdateErrorKind.NETWORK_UNAVAILABLE,
                "网络不可用，请检查网络后重试",
                null,
                null,
            )
        }
    }

    companion object {
        private const val TAG = "UpdateManager"
        private const val PREFERENCES_NAME = "app_update"
        private const val KEY_READY_VERSION = "ready_version"
        private const val KEY_READY_PATH = "ready_apk_path"
        private const val KEY_LAST_CHECKED_AT = "last_checked_at"
        private const val KEY_PENDING_INSTALL = "pending_install"
        private const val KEY_DISMISSED_VERSION = "dismissed_version"
        private const val KEY_DISMISSED_AT = "dismissed_at"
        private const val KEY_SKIPPED_VERSION = "skipped_version"
        private const val KEY_CANCELLED_VERSION = "cancelled_version"
        private const val FOREGROUND_CHECK_THROTTLE_MS = 60_000L

        @Volatile
        private var instance: UpdateManager? = null

        fun getInstance(context: Context): UpdateManager = instance ?: synchronized(this) {
            instance ?: UpdateManager(context.applicationContext).also { instance = it }
        }

        /** 释放并清空进程内单例；供 Application.onTerminate 与测试宿主收口资源。 */
        fun releaseInstance() {
            synchronized(this) {
                instance?.release()
                instance = null
            }
        }
    }
}

/** 以最新会话（保留下载响应期间持久化的续传校验子）构建 VERIFIED 标记；仅同版本最新会话可沿用。 */
internal fun buildVerifiedDownloadSession(
    currentSession: UpdateDownloadSession?,
    startedSession: UpdateDownloadSession,
    release: ReleaseInfo,
    apkFile: File,
): UpdateDownloadSession {
    val latest = currentSession?.takeIf { it.versionName == release.versionName } ?: startedSession
    return latest.copy(
        apkUrl = release.apkUrl,
        expectedTotalBytes = apkFile.length(),
        state = UpdateDownloadSessionState.VERIFIED,
        verifiedLength = apkFile.length(),
        verifiedLastModifiedMs = apkFile.lastModified(),
    )
}
