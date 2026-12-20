/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取主源码 update/UpdateDownloader.kt、update/UpdateManager.kt、update/UpdateNotification.kt、update/UpdateWorkers.kt、update/UpdateDownloadSession.kt 与 AndroidManifest.xml
[OUTPUT]: 导出 UpdateRound18GateTest（下载取消保留断点与校验失败删除损坏文件门禁、续传 Range/If-Range 与 206/416 规则接线门禁、会话续传不重新探测与检查不阻塞门禁、下载中检查不取消下载与系统停止兜底续传门禁、通知接收器 goAsync 后台处理与偏好初始化缓存门禁、前台 dataSync 下载、清单权限与服务合并与冷启动通知保护门禁，9 个用例）
[POS]: test/update 的更新链路验收门禁。锁定断点续传协议、下载会话持久化后续传、检查与下载互斥释放、用户取消与系统停止的临时文件生命周期、前台 dataSync 服务与冷启动通知行为。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UpdateRound18GateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun source(relativePath: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == relativePath }
        .readText(Charsets.UTF_8)

    private fun code(relativePath: String): String = KotlinSourceScanner.maskNonCode(source(relativePath))

    private fun functionBody(code: String, signature: String, nextSignature: String): String {
        val start = code.indexOf(signature)
        val end = code.indexOf(nextSignature, start + signature.length)
        assertTrue("找不到函数 $signature 或边界 $nextSignature", start >= 0 && end > start)
        return code.substring(start, end)
    }

    private fun manifestText(): String {
        val manifestFile = listOf(
            File(workingDir, "app/src/main/AndroidManifest.xml"),
            File(workingDir, "src/main/AndroidManifest.xml"),
        ).first { it.isFile }
        return manifestFile.readText(Charsets.UTF_8)
    }

    @Test
    fun downloader_checks_cancellation_in_read_loop_and_retains_temp_file_on_cancel() {
        val downloader = code("update/UpdateDownloader.kt")
        val readBody = functionBody(
            downloader,
            "private suspend fun readBody(",
            "private suspend fun writeStream(",
        )
        assertTrue(
            "取消监听协程必须在取消时关闭输入流并断开连接以唤醒阻塞读取",
            readBody.contains("awaitCancellation()") &&
                readBody.contains("runCatching { activeInput.getAndSet(null)?.close() }") &&
                readBody.contains("runCatching { spec.response.disconnect() }") &&
                readBody.contains("cancellationCloser.cancel()"),
        )
        val writeStream = functionBody(
            downloader,
            "private suspend fun writeStream(",
            "private fun isRetryable(",
        )
        assertTrue(
            "读循环每块读取前必须检查协程取消状态",
            writeStream.contains("while (true) {") &&
                writeStream.contains("currentCoroutineContext().ensureActive()") &&
                writeStream.contains("val read = stream.read(buffer)"),
        )
        val download = functionBody(
            downloader,
            "suspend fun download(",
            "private fun updatesDirectory(",
        )
        assertTrue(
            "取消可能让阻塞读取以 IOException 形式返回时必须先 ensureActive 再判定重试",
            download.contains("if (error is CancellationException) throw error") &&
                Regex("""if \(error is CancellationException\) throw error\s+// .*\n\s*currentCoroutineContext\(\)\.ensureActive\(\)""")
                    .containsMatchIn(download) ||
                Regex("""if \(error is CancellationException\) throw error\s+currentCoroutineContext\(\)\.ensureActive\(\)""")
                    .containsMatchIn(download),
        )
        assertFalse(
            "取消不得再走兜底分支删除临时文件或目标文件",
            download.contains("catch (cancelled: CancellationException)") ||
                download.contains("runCatching { tempFile.delete() }") ||
                download.contains("runCatching { targetFile.delete() }"),
        )
        val validateOrDiscard = functionBody(
            downloader,
            "private fun validateOrDiscard(",
            "private fun publishTarget(",
        )
        assertTrue(
            "只有校验失败（含长度不一致与包校验失败）才删除损坏临时文件",
            validateOrDiscard.contains("tempFile.delete()") &&
                validateOrDiscard.contains("isExpectedLengthSatisfied("),
        )
    }

    @Test
    fun downloader_uses_resume_headers_and_response_classification() {
        val downloader = code("update/UpdateDownloader.kt")
        assertTrue(
            "续传请求必须经 UpdateResumeRules.buildResumeHeaders 构造 Range 与 If-Range",
            downloader.contains("UpdateResumeRules.buildResumeHeaders(existingBytes, resumeValidator)"),
        )
        assertTrue(
            "响应必须经纯规则分类并按 206/200/416/412 决策处理",
            downloader.contains("UpdateResumeRules.classifyResponse(") &&
                downloader.contains("UpdateResumeDecision.AlreadyComplete") &&
                downloader.contains("UpdateResumeDecision.RestartFromScratch") &&
                downloader.contains("UpdateResumeDecision.FullBody") &&
                downloader.contains("UpdateResumeDecision.Append") &&
                downloader.contains("MAX_RESUME_RESTARTS = 1"),
        )
        val rawDownloader = source("update/UpdateDownloader.kt")
        assertTrue(
            "响应头必须解析并回传 ETag/Last-Modified 与期望总长",
            rawDownloader.contains("response.header(\"ETag\")") &&
                rawDownloader.contains("response.header(\"Last-Modified\")") &&
                downloader.contains("onResponseMetadata(totalBytes, validator)"),
        )
        val openFinal = functionBody(
            downloader,
            "private suspend fun openFinalResponse(",
            "private fun redirectLocation(",
        )
        assertTrue(
            "execute 之后的取消/非法地址/Location 解析异常路径必须断开响应",
            Regex("""catch \(error: Exception\) \{\s*response\.disconnect\(\)\s*throw error\s*\}""")
                .containsMatchIn(openFinal),
        )
        assertTrue(
            "临时与目标文件必须经 UpdateDownloadFiles 白名单清洗与路径边界",
            downloader.contains("UpdateDownloadFiles.tempFile(") &&
                downloader.contains("UpdateDownloadFiles.targetFile(") &&
                source("update/UpdateDownloadSession.kt").contains("isPathInsideUpdatesDir(directory, candidate)"),
        )
        assertEquals(
            UpdateResumeDecision.RestartFromScratch,
            UpdateResumeRules.classifyResponse(206, "bytes 0-99/100", localBytes = 40L),
        )
        assertEquals(
            UpdateResumeDecision.Append,
            UpdateResumeRules.classifyResponse(206, "bytes 100-999/1000", localBytes = 100L),
        )
        assertEquals(
            UpdateResumeDecision.RestartFromScratch,
            UpdateResumeRules.classifyResponse(206, "bytes 0-999/1000", localBytes = 100L),
        )
    }

    @Test
    fun check_only_probes_and_enqueues_while_worker_owns_download() {
        val manager = code("update/UpdateManager.kt")
        val checkLocked = functionBody(
            manager,
            "private suspend fun checkInternalLocked(",
            "private data class PreparedDownload(",
        )
        assertFalse(
            "检查路径不得内联调用下载器",
            checkLocked.contains("downloader.download"),
        )
        assertTrue(
            "检查发现新版本后必须统一经 UpdateScheduler.enqueueDownload 交给 Worker",
            checkLocked.contains("UpdateScheduler.enqueueDownload(") &&
                checkLocked.contains("hasActiveSession = activeSession() != null") &&
                checkLocked.contains("downloading = onUnmetered") &&
                checkLocked.contains("waitingForWifi = !onUnmetered"),
        )
        val checkInternal = functionBody(
            manager,
            "private suspend fun checkInternal(",
            "private fun isDownloadSessionActive(",
        )
        assertTrue(
            "会话进行中且非手动检查时 checkInternal 直接返回当前状态而不去探测或等待锁",
            checkInternal.contains("if (!manual && isDownloadSessionActive()) return BackgroundCheckOutcome.SUCCESS") &&
                checkInternal.contains("mutex.withLock { checkInternalLocked(manual) }") &&
                checkInternal.contains("isDownloadWorkerActive()"),
        )
        assertTrue(
            "isDownloadSessionActive 必须覆盖下载中状态与进行中可续传会话",
            manager.contains("_state.value.downloading || resumableSession() != null"),
        )
        val networkChanged = functionBody(
            manager,
            "private fun onNetworkEnvironmentChanged()",
            "private fun startCheckJob(",
        )
        assertTrue(
            "等待 Wi-Fi 切到 Wi-Fi 时必须重新入队 Worker 而不是在进程 scope 内联下载",
            networkChanged.contains("UpdateScheduler.enqueueDownload(") &&
                networkChanged.contains("hasActiveSession = activeSession() != null") &&
                !networkChanged.contains("startCheckJob(") &&
                !networkChanged.contains("cancelDownload("),
        )
    }

    @Test
    fun background_download_resumes_without_holding_mutex() {
        val manager = code("update/UpdateManager.kt")
        val prepare = functionBody(
            manager,
            "private suspend fun prepareDownloadTarget(",
            "private suspend fun probeAndCreateDownloadSession(",
        )
        assertTrue(
            "会话进行中且临时文件存在时直接续传不重新探测，否则只在互斥锁内探测建会话",
            prepare.contains("val resumable = resumableSession()") &&
                prepare.contains("probeAndCreateDownloadSession(manual)") &&
                prepare.contains("mutex.withLock"),
        )
        val backgroundDownload = functionBody(
            manager,
            "private suspend fun backgroundDownloadLocked(",
            "private fun handleDownloadError(",
        )
        assertTrue(
            "真实下载只在 Worker 调用的 backgroundDownloadLocked 内执行",
            backgroundDownload.contains("prepareDownloadTarget(manual)") &&
                backgroundDownload.contains("downloader.download(") &&
                backgroundDownload.contains("downloading = true") &&
                backgroundDownload.contains("completeDownloadSuccess(") &&
                manager.contains("readyVersionName = release.versionName"),
        )
        assertFalse(
            "backgroundDownloadLocked 不得全程持有 mutex 阻塞检查",
            backgroundDownload.contains("mutex.withLock"),
        )
        val backgroundDownloadPublic = functionBody(
            manager,
            "suspend fun backgroundDownload(",
            "fun cancelWaitingDownload()",
        )
        assertTrue(
            "backgroundDownload 必须等待初始化并经下载写互斥串行化而不持探测锁",
            backgroundDownloadPublic.contains("initialization.await()") &&
                backgroundDownloadPublic.contains("downloadWriteMutex.withLock") &&
                backgroundDownloadPublic.contains("backgroundDownloadLocked(manual = manual)") &&
                backgroundDownloadPublic.contains("userCancelledDownload = false") &&
                !backgroundDownloadPublic.contains("return mutex.withLock"),
        )
    }

    @Test
    fun completion_order_and_cancel_marker_order_gate() {
        val manager = code("update/UpdateManager.kt")
        val complete = functionBody(
            manager,
            "private fun completeDownloadSuccess(",
            "private suspend fun backgroundDownloadLocked(",
        )
        assertTrue(
            "完成时先写 VERIFIED 标记再 commit 就绪键",
            complete.indexOf("writeSession(verifiedSession)") in 0 until complete.indexOf("readyEditor.commit()"),
        )
        val cancelBlock = functionBody(
            manager,
            "internal fun cancelWaitingDownload(versionName: String?): Job? {",
            "private fun clearDownloadSessionAndTemp(",
        )
        assertTrue(
            "用户取消标记在启动清理与取消 Worker 之前置位",
            cancelBlock.indexOf("userCancelledDownload = true") in 0 until cancelBlock.indexOf("UpdateScheduler.cancelDownload"),
        )
    }

    @Test
    fun worker_owns_download_and_scheduler_keeps_active_session_work() {
        val workers = code("update/UpdateWorkers.kt")
        assertTrue(
            "UpdateCheckWorker 仅调用 backgroundCheck 探测入队，UpdateDownloadWorker 才调用 backgroundDownload",
            workers.contains("manager.backgroundCheck()") &&
                workers.contains("manager.backgroundDownload(requireUnmetered = requireUnmetered)"),
        )
        assertEquals(
            "存在进行中会话时默认 KEEP 不替换",
            androidx.work.ExistingWorkPolicy.KEEP,
            UpdateScheduler.resolveDownloadWorkPolicy(hasActiveSession = true, replaceActiveSession = false),
        )
        assertEquals(
            "用户明确动作允许 REPLACE",
            androidx.work.ExistingWorkPolicy.REPLACE,
            UpdateScheduler.resolveDownloadWorkPolicy(hasActiveSession = true, replaceActiveSession = true),
        )
        assertEquals(
            "无进行中会话时可按新请求替换",
            androidx.work.ExistingWorkPolicy.REPLACE,
            UpdateScheduler.resolveDownloadWorkPolicy(hasActiveSession = false, replaceActiveSession = false),
        )
    }

    @Test
    fun foreground_and_manual_check_do_not_cancel_download_job() {
        val manager = code("update/UpdateManager.kt")
        val foreground = functionBody(
            manager,
            "fun checkOnForeground()",
            "fun manualCheck()",
        )
        val manual = functionBody(
            manager,
            "fun manualCheck()",
            "suspend fun backgroundCheck()",
        )
        assertTrue(
            "下载中前台检查必须直接返回，不启动新检查任务取消下载",
            foreground.contains("if (_state.value.downloading) return") &&
                foreground.contains("startCheckJob(manual = false)"),
        )
        assertTrue(
            "下载中且 Worker 活跃时手动检查直接返回，无活跃 Worker 时允许绕过短路",
            manual.contains("if (_state.value.downloading && isDownloadWorkerActive()) return") &&
                manual.contains("startCheckJob(manual = true)"),
        )
        val checkLocked = functionBody(
            manager,
            "private suspend fun checkInternalLocked(",
            "private data class PreparedDownload(",
        )
        assertTrue(
            "检查开始发现 downloading 时直接成功返回且不重置下载状态",
            checkLocked.contains("if (_state.value.downloading) {\n            return BackgroundCheckOutcome.SUCCESS\n        }"),
        )
        val checkCancellationStart = checkLocked.lastIndexOf("catch (error: CancellationException)")
        assertTrue("检查必须区分取消分支", checkCancellationStart >= 0)
        val checkCancellation = checkLocked.substring(checkCancellationStart)
        assertFalse(
            "检查任务取消不得重置 Worker 的下载状态",
            checkCancellation.contains("resetDownloadStateAfterCancellation()"),
        )
        val backgroundDownload = functionBody(
            manager,
            "private suspend fun backgroundDownloadLocked(",
            "private fun handleDownloadError(",
        )
        assertTrue(
            "Worker 下载协程取消仅在当前代际时复位下载态，并在非用户取消时 KEEP 补入队续传",
            Regex(
                """if \(latestDownloadGeneration == generation\) \{\s*resetDownloadStateAfterCancellation\(\)\s*if \(!userCancelledDownload\) \{\s*runCatching \{ enqueueResumeIfSessionActive\(\) \}""",
            ).containsMatchIn(backgroundDownload) &&
                backgroundDownload.contains("throw error"),
        )
        val workers = code("update/UpdateWorkers.kt")
        assertTrue(
            "Worker 在 finally 中检测 isStopped 并在非用户取消时兜底续跑，且不把停止当失败",
            workers.contains("if (isStopped) manager.handleDownloadWorkerStopped()") &&
                !workers.contains("override fun onStopped()") &&
                manager.contains("internal fun handleDownloadWorkerStopped()") &&
                manager.contains("if (userCancelledDownload || isOfflineActive()) return"),
        )
    }

    @Test
    fun notification_receiver_and_manager_prefs_reads_stay_off_main_thread() {
        val notification = code("update/UpdateNotification.kt")
        val receiver = notification.substringAfter("class UpdateNotificationActionReceiver")
        assertTrue(
            "通知动作接收器必须立即 goAsync 并在 IO 协程处理动作、finally finish",
            notification.contains("updateNotificationActionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)") &&
                receiver.contains("val pendingResult = goAsync()") &&
                receiver.contains("updateNotificationActionScope.launch") &&
                receiver.contains("UPDATE_ACTION_RETRY_DOWNLOAD -> UpdateManager.getInstance(appContext).retryDownload()") &&
                receiver.contains("pendingResult.finish()"),
        )
        val manager = code("update/UpdateManager.kt")
        val offlineGetter = functionBody(
            manager,
            "fun isOfflineModeEnabled()",
            "fun setOfflineMode(",
        )
        assertTrue(
            "isOfflineModeEnabled 必须返回 IO 初始化时读取的缓存而不直接读偏好",
            offlineGetter.contains("fun isOfflineModeEnabled(): Boolean = cachedOfflineMode") &&
                !offlineGetter.contains("settingsPreferences.getBoolean"),
        )
        val refresh = functionBody(
            manager,
            "private fun refreshDismissedReminderIfDue()",
            "fun skipCurrentVersion()",
        )
        assertTrue(
            "稍后提醒到期判定必须使用 IO 初始化缓存，不在调用线程读 app_update",
            refresh.contains("cachedDismissedVersion") &&
                refresh.contains("cachedDismissedAtMs") &&
                !refresh.contains("preferences.getString") &&
                !refresh.contains("preferences.getLong"),
        )
        val init = functionBody(
            manager,
            "private fun initializeOnIo()",
            "private fun connectivityManager()",
        )
        assertTrue(
            "初始化 IO 协程必须把离线模式与稍后提醒缓存写入内存",
            init.contains("cachedOfflineMode = initial.offlineMode") &&
                init.contains("offlineMode = offlineRestored"),
        )
        val workers = code("update/UpdateWorkers.kt")
        assertFalse(
            "UpdateScheduler/Worker 不得直接 getSharedPreferences 同步解析偏好",
            workers.contains("getSharedPreferences("),
        )
        assertFalse(
            "UpdateScheduler/Worker 不得依赖 UpdateDownloadSessionStore 读偏好",
            workers.contains("UpdateDownloadSessionStore"),
        )
        assertTrue(
            "enqueueDownload 由调用方传入是否已有进行中会话",
            workers.contains("hasActiveSession: Boolean") &&
                manager.contains("hasActiveSession = activeSession() != null"),
        )
    }

    @Test
    fun foreground_download_manifest_and_cold_start_notification_gate() {
        val workers = code("update/UpdateWorkers.kt")
        val notification = code("update/UpdateNotification.kt")
        assertTrue(
            "下载 Worker 必须实现 getForegroundInfo 并在 doWork 中 setForeground",
            workers.contains("override suspend fun getForegroundInfo(): ForegroundInfo") &&
                workers.contains("setForeground(createForegroundInfo(manager.downloadForegroundSpec()))") &&
                notification.contains("ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC") &&
                notification.contains("internal fun createDownloadForegroundInfo("),
        )
        assertTrue(
            "下载 Worker 必须节流上报前台通知与 setProgressAsync",
            workers.contains("shouldReportForegroundProgress(") &&
                workers.contains("setProgressAsync(") &&
                workers.contains("KEY_DOWNLOAD_PROGRESS_PERCENT"),
        )
        val manifest = manifestText()
        assertTrue(
            "清单必须声明 FOREGROUND_SERVICE_DATA_SYNC 权限",
            manifest.contains("android:name=\"android.permission.FOREGROUND_SERVICE_DATA_SYNC\""),
        )
        val foregroundService = Regex(
            """<service\b[^>]*android:name="androidx\.work\.impl\.foreground\.SystemForegroundService"[^>]*/>""",
            RegexOption.DOT_MATCHES_ALL,
        ).find(manifest)?.value ?: throw AssertionError("清单缺少 SystemForegroundService 合并声明")
        assertTrue(
            "SystemForegroundService 必须用 tools:node=merge 叠加 dataSync 前台服务类型",
            foregroundService.contains("android:foregroundServiceType=\"dataSync\"") &&
                foregroundService.contains("tools:node=\"merge\""),
        )
        val manager = code("update/UpdateManager.kt")
        assertTrue(
            "冷启动初始化完成前不得同步清理通知，完成后刷新当前状态",
            manager.contains("if (initialLoadCompleted) syncNotification(state)") &&
                manager.contains("initialLoadCompleted = true") &&
                Regex("""finally \{\s*initialLoadCompleted = true\s*initialization\.complete\(Unit\)\s*refreshNotification\(\)""")
                    .containsMatchIn(manager),
        )
    }
}
