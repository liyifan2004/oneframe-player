/*
[INPUT]: 依赖 android.content.Context、java.io（File/FileOutputStream/InputStream/IOException）、java.net（SocketTimeoutException/SocketException/ConnectException）、java.util.concurrent.atomic.AtomicReference、util.AppLog、kotlinx.coroutines（Dispatchers、delay、withContext、coroutineScope、currentCoroutineContext、ensureActive、awaitCancellation、launch、CancellationException）、同包 UpdateVerification、UpdateDownloadSession.kt 的 UpdateDownloadFiles/UpdateResumeRules/UpdateDownloadSession、UpdateHttpConnection（可注入传输层）、UpdateApkVerifier 与 UpdateModels（UpdateErrorKind/UpdateDownloadException）；本文件声明 UpdateTransferRequest 与 UpdateTransferResult
[OUTPUT]: 导出 UpdateDownloader.download(release, session, onProgress, onResponseMetadata)（5 次自动重试、指数退避 1s→2s→4s→8s 封顶 8s、30s 连接 / 60s 读取超时、优先复用 302 后的 CDN 直链缓存并在 400/401/403/404/410 时回退原始地址、经可注入 UpdateHttpTransport 发起请求并带 Range 与 If-Range、按 206/200/416/412 分类安全追加/重写/直接校验/从头重下且只重启一次（未知状态码返回 Unsupported 并报 HTTP 错误，206 校验子与本地不一致按 RestartFromScratch），execute 之后取消/缺 Location/非法最终地址等异常路径断开响应，已知总长前正常 EOF 抛可重试 IOException 保留断点，200 chunked 不沿用旧会话期望总长，取消与最终失败保留临时文件供续传、仅校验失败（超长/串包）删除临时文件、期望总长与文件长度校验、APK 校验（经 UpdateApkVerifier.validate 仍执行包名/versionCode/versionName/签名 SHA-256）与旧包清理、GitHub HTTPS 白名单与重定向校验）、内部 transferToFile(request) 与纯函数 retryDelayMs、isResolvedAssetLinkExpired、shouldReportProgress、parseContentRangeTotal、parseContentRangeStart
[POS]: update 包的 APK 下载器。UpdateManager 在 WorkManager Worker 中调用它并订阅进度与响应元数据（期望总长、ETag/Last-Modified 校验子）以持久化下载会话；网络超时、连接失败与 5xx 按指数退避自动重试并从本地临时文件断点续传，302 跳转后的 CDN 直链在同进程内缓存复用、失效时回退原始地址，取消或最终失败时不删除半成品，校验失败才丢弃损坏文件；校验失败抛出结构化错误类型供 UI 映射本地化资源。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import android.content.Context
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.atomic.AtomicReference

class UpdateDownloader internal constructor(
    context: Context,
    private val transport: UpdateHttpTransport,
    private val apkValidator: (File, String) -> Unit,
    private val sleep: suspend (Long) -> Unit,
) {
    internal constructor(context: Context, transport: UpdateHttpTransport) : this(
        context = context,
        transport = transport,
        apkValidator = { file, versionName ->
            UpdateApkVerifier(context.applicationContext).validate(file, versionName)
        },
        sleep = { delay(it) },
    )

    constructor(context: Context) : this(context, HttpUrlConnectionTransport())

    private val appContext = context.applicationContext

    /**
     * 302 跳转后的 CDN 直链缓存（按发布原始地址索引，最多保留 4 条）：
     * 重试或同进程后续下载直接命中 CDN，省去每次再走一遍 github.com 的跳转往返。
     */
    private val resolvedAssetUrls = object : LinkedHashMap<String, String>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > RESOLVED_URL_CACHE_SIZE
    }

    suspend fun download(
        release: ReleaseInfo,
        session: UpdateDownloadSession? = null,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
        onResponseMetadata: (expectedTotalBytes: Long, resumeValidator: String) -> Unit = { _, _ -> },
    ): File = withContext(Dispatchers.IO) {
        val directory = updatesDirectory().apply { mkdirs() }
        val tempFile = UpdateDownloadFiles.tempFile(directory, release.versionName)
        val targetFile = UpdateDownloadFiles.targetFile(directory, release.versionName)
        val sameVersionSession = session?.takeIf { it.versionName == release.versionName }
        var expectedTotalBytes = sameVersionSession?.expectedTotalBytes ?: 0L
        var resumeValidator = sameVersionSession?.resumeValidator.orEmpty()
        var lastError: Exception? = null
        val canonicalUrl = release.apkUrl
        for (attempt in 1..MAX_ATTEMPTS) {
            val startUrl = resolveStartUrl(canonicalUrl)
            try {
                currentCoroutineContext().ensureActive()
                val result = transferToFile(
                    UpdateTransferRequest(
                        apkUrl = startUrl,
                        canonicalApkUrl = canonicalUrl,
                        destination = tempFile,
                        resumeValidator = resumeValidator,
                        expectedTotalBytes = expectedTotalBytes,
                        onProgress = onProgress,
                        onResponseMetadata = { total, validator ->
                            expectedTotalBytes = total
                            resumeValidator = validator
                            onResponseMetadata(total, validator)
                        },
                    ),
                )
                expectedTotalBytes = result.expectedTotalBytes
                validateOrDiscard(tempFile, release.versionName, expectedTotalBytes)
                publishTarget(tempFile, targetFile)
                cleanupOldFiles(directory, targetFile)
                return@withContext targetFile
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                // 取消可能让阻塞读取以 IOException 形式返回，先确认协程状态再进入重试。
                currentCoroutineContext().ensureActive()
                lastError = error
                when (handleAttemptError(error, startUrl, canonicalUrl, attempt, release.versionName)) {
                    AttemptErrorAction.RETRY_NOW -> continue
                    AttemptErrorAction.RETRY_AFTER_DELAY -> sleep(retryDelayMs(attempt))
                    AttemptErrorAction.FAIL -> throw normalizeFinalError(error)
                }
            }
        }
        throw normalizeFinalError(lastError ?: IOException("下载失败"))
    }

    /** 判断一次尝试失败后的动作：CDN 直链失效立即回退原始地址，临时故障退避等待，其余失败终止。 */
    private fun handleAttemptError(
        error: Exception,
        startUrl: String,
        canonicalUrl: String,
        attempt: Int,
        versionName: String,
    ): AttemptErrorAction {
        if (startUrl != canonicalUrl && isResolvedAssetLinkExpired(error)) {
            forgetResolvedAssetUrl(canonicalUrl)
            AppLog.w(
                TAG,
                "CDN 直链失效，回退发布原始地址 version=$versionName attempt=$attempt",
                error,
            )
            return if (attempt < MAX_ATTEMPTS) AttemptErrorAction.RETRY_NOW else AttemptErrorAction.FAIL
        }
        if (!isRetryable(error) || attempt == MAX_ATTEMPTS) {
            AppLog.e(TAG, "下载更新失败 version=$versionName attempt=$attempt", error)
            return AttemptErrorAction.FAIL
        }
        AppLog.w(TAG, "下载更新暂失败将重试 version=$versionName attempt=$attempt", error)
        return AttemptErrorAction.RETRY_AFTER_DELAY
    }

    private enum class AttemptErrorAction {
        RETRY_NOW,
        RETRY_AFTER_DELAY,
        FAIL,
    }

    /** 优先返回已缓存的 CDN 直链（仅 https 白名单域），否则回退发布原始地址。 */
    private fun resolveStartUrl(canonicalUrl: String): String {
        if (!UpdateVerification.isAllowedDownloadUrl(canonicalUrl)) return canonicalUrl
        val direct = synchronized(resolvedAssetUrls) { resolvedAssetUrls[canonicalUrl] }
        return direct?.takeIf { it != canonicalUrl && UpdateVerification.isAllowedDownloadUrl(it) } ?: canonicalUrl
    }

    private fun rememberResolvedAssetUrl(canonicalUrl: String, finalUrl: String) {
        if (canonicalUrl == finalUrl) return
        if (!UpdateVerification.isAllowedDownloadUrl(canonicalUrl)) return
        if (!UpdateVerification.isAllowedDownloadUrl(finalUrl)) return
        synchronized(resolvedAssetUrls) { resolvedAssetUrls[canonicalUrl] = finalUrl }
    }

    private fun forgetResolvedAssetUrl(canonicalUrl: String) {
        synchronized(resolvedAssetUrls) { resolvedAssetUrls.remove(canonicalUrl) }
    }

    private fun updatesDirectory(): File = File(appContext.filesDir, UPDATES_DIRECTORY)

    private fun validateOrDiscard(tempFile: File, versionName: String, expectedTotalBytes: Long) {
        try {
            if (!UpdateResumeRules.isExpectedLengthSatisfied(tempFile.length(), expectedTotalBytes)) {
                throw UpdateDownloadException(
                    kind = UpdateErrorKind.DOWNLOAD_APK_EMPTY,
                    message = "下载的更新包长度与预期不一致",
                )
            }
            apkValidator(tempFile, versionName)
        } catch (error: Exception) {
            runCatching { tempFile.delete() }
            throw error
        }
    }

    private fun publishTarget(tempFile: File, targetFile: File) {
        if (targetFile.exists()) targetFile.delete()
        if (!tempFile.renameTo(targetFile)) {
            tempFile.copyTo(targetFile, overwrite = true)
            tempFile.delete()
        }
    }

    /**
     * 将 APK 内容写入 destination（测试可直接调用）：
     * 续传带 Range/If-Range；响应按 206/200/416/412 纯规则分类，最多从头重启一次；
     * 取消与网络异常均保留 destination，由上层决定是否删除。
     */
    internal suspend fun transferToFile(request: UpdateTransferRequest): UpdateTransferResult {
        var currentValidator = request.resumeValidator
        var currentExpectedTotal = request.expectedTotalBytes
        for (restartRound in 0..MAX_RESUME_RESTARTS) {
            currentCoroutineContext().ensureActive()
            val existingBytes = request.destination.length().coerceAtLeast(0L)
            val response = openFinalResponse(request.apkUrl, request.canonicalApkUrl, existingBytes, currentValidator)
            val outcome = try {
                handleResponse(
                    request = request,
                    response = response,
                    existingBytes = existingBytes,
                    resumeState = ResumeState(currentValidator, currentExpectedTotal),
                )
            } finally {
                response.disconnect()
            }
            when (outcome) {
                is TransferOutcome.Completed -> return UpdateTransferResult(
                    expectedTotalBytes = outcome.expectedTotalBytes,
                    resumeValidator = outcome.resumeValidator,
                )
                is TransferOutcome.Restart -> {
                    if (restartRound == MAX_RESUME_RESTARTS) {
                        throw UpdateDownloadException(
                            kind = UpdateErrorKind.DOWNLOAD_HTTP_STATUS,
                            message = "下载服务器响应不一致",
                            detail = outcome.statusCode.toString(),
                        )
                    }
                    request.destination.delete()
                    currentValidator = ""
                    currentExpectedTotal = 0L
                    request.onResponseMetadata(0L, "")
                }
            }
        }
        throw UpdateDownloadException(
            kind = UpdateErrorKind.DOWNLOAD_HTTP_STATUS,
            message = "下载服务器响应不一致",
        )
    }

    private suspend fun handleResponse(
        request: UpdateTransferRequest,
        response: UpdateHttpResponse,
        existingBytes: Long,
        resumeState: ResumeState,
    ): TransferOutcome {
        currentCoroutineContext().ensureActive()
        val code = response.statusCode
        val decision = UpdateResumeRules.classifyResponse(
            statusCode = code,
            contentRangeHeader = response.header("Content-Range"),
            localBytes = existingBytes,
        )
        if (decision == UpdateResumeDecision.Append &&
            existingBytes > 0L &&
            resumeState.validator.isNotEmpty()
        ) {
            val responseValidator = UpdateResumeRules.resolveResumeValidator(
                response.header("ETag"),
                response.header("Last-Modified"),
            )
            if (responseValidator.isNotEmpty() && responseValidator != resumeState.validator) {
                return TransferOutcome.Restart(code)
            }
        }
        return when (decision) {
            UpdateResumeDecision.AlreadyComplete -> {
                request.onProgress(existingBytes, existingBytes)
                request.onResponseMetadata(existingBytes, resumeState.validator)
                TransferOutcome.Completed(existingBytes, resumeState.validator)
            }
            UpdateResumeDecision.RestartFromScratch -> TransferOutcome.Restart(code)
            UpdateResumeDecision.FullBody,
            UpdateResumeDecision.Append,
            -> receiveBody(
                request = request,
                response = response,
                existingBytes = existingBytes,
                isPartial = decision == UpdateResumeDecision.Append && existingBytes > 0L,
                resumeState = resumeState,
            )
            UpdateResumeDecision.Unsupported -> throw UpdateDownloadException(
                kind = UpdateErrorKind.DOWNLOAD_HTTP_STATUS,
                message = "下载服务器返回 HTTP $code",
                detail = code.toString(),
            )
        }
    }

    private suspend fun receiveBody(
        request: UpdateTransferRequest,
        response: UpdateHttpResponse,
        existingBytes: Long,
        isPartial: Boolean,
        resumeState: ResumeState,
    ): TransferOutcome.Completed {
        val computedTotal = UpdateResumeRules.resolveExpectedTotalBytes(
            isPartial = isPartial,
            contentLength = response.contentLength,
            contentRangeHeader = response.header("Content-Range"),
            localBytes = existingBytes,
        )
        val totalBytes = if (isPartial) {
            if (computedTotal > 0L) computedTotal else resumeState.expectedTotalBytes
        } else {
            computedTotal
        }
        val headerValidator = UpdateResumeRules.resolveResumeValidator(
            response.header("ETag"),
            response.header("Last-Modified"),
        )
        val validator = if (isPartial && headerValidator.isEmpty()) resumeState.validator else headerValidator
        request.onResponseMetadata(totalBytes, validator)
        val initialDownloadedBytes = if (isPartial) existingBytes else 0L
        val downloadedBytes = readBody(
            BodyReadSpec(
                response = response,
                destination = request.destination,
                totalBytes = totalBytes,
                initialDownloadedBytes = initialDownloadedBytes,
                onProgress = request.onProgress,
            ),
        )
        request.onProgress(downloadedBytes, totalBytes)
        if (totalBytes > 0L && downloadedBytes < totalBytes) {
            throw IOException("下载不完整：$downloadedBytes/$totalBytes")
        }
        return TransferOutcome.Completed(totalBytes, validator)
    }

    private fun failDownload(kind: UpdateErrorKind, message: String, detail: String? = null): Nothing = throw UpdateDownloadException(kind = kind, message = message, detail = detail)

    private suspend fun openFinalResponse(
        startUrl: String,
        canonicalApkUrl: String,
        existingBytes: Long,
        resumeValidator: String,
    ): UpdateHttpResponse {
        var currentUrl = startUrl
        val headers = UpdateResumeRules.buildResumeHeaders(existingBytes, resumeValidator)
        for (hop in 0..MAX_REDIRECTS) {
            currentCoroutineContext().ensureActive()
            if (!UpdateVerification.isAllowedDownloadUrl(currentUrl)) {
                failDownload(UpdateErrorKind.DOWNLOAD_URL_INSECURE, "更新下载地址不安全：仅支持 GitHub HTTPS 链接")
            }
            val response = transport.execute(
                UpdateHttpRequest(
                    url = currentUrl,
                    headers = headers,
                    connectTimeoutMs = CONNECT_TIMEOUT_MS,
                    readTimeoutMs = READ_TIMEOUT_MS,
                ),
            )
            val location = try {
                currentCoroutineContext().ensureActive()
                val finalUrl = response.url.orEmpty()
                if (!UpdateVerification.isAllowedDownloadUrl(finalUrl)) {
                    failDownload(UpdateErrorKind.DOWNLOAD_REDIRECT_INSECURE, "更新下载被重定向到不安全地址")
                }
                redirectLocation(currentUrl, response)
            } catch (error: Exception) {
                response.disconnect()
                throw error
            }
            if (location == null) {
                rememberResolvedAssetUrl(canonicalApkUrl, response.url?.takeIf { it.isNotBlank() } ?: currentUrl)
                return response
            }
            response.disconnect()
            currentUrl = location
            if (hop == MAX_REDIRECTS) {
                failDownload(UpdateErrorKind.DOWNLOAD_TOO_MANY_REDIRECTS, "更新下载重定向次数过多")
            }
        }
        failDownload(UpdateErrorKind.DOWNLOAD_TOO_MANY_REDIRECTS, "更新下载重定向次数过多")
    }

    /** 非 3xx 返回 null；3xx 校验并解析 Location 为下一个绝对地址。 */
    private fun redirectLocation(currentUrl: String, response: UpdateHttpResponse): String? {
        val code = response.statusCode
        if (code !in REDIRECT_STATUS_FIRST..REDIRECT_STATUS_LAST) return null
        val location = response.header("Location")
            ?: throw UpdateDownloadException(
                kind = UpdateErrorKind.DOWNLOAD_REDIRECT_MISSING,
                message = "下载服务器未返回跳转地址",
            )
        return try {
            URL(URL(currentUrl), location).toString()
        } catch (error: Exception) {
            AppLog.w(
                TAG,
                "解析更新下载重定向地址失败 currentUrl=$currentUrl location=$location",
                error,
            )
            throw UpdateDownloadException(
                kind = UpdateErrorKind.DOWNLOAD_REDIRECT_INVALID,
                message = "更新下载跳转地址无效",
            )
        }
    }

    private data class BodyReadSpec(
        val response: UpdateHttpResponse,
        val destination: File,
        val totalBytes: Long,
        val initialDownloadedBytes: Long,
        val onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ) {
        val isPartial: Boolean get() = initialDownloadedBytes > 0L
    }

    /**
     * 读取响应体并写入目标文件；读循环每块检查协程取消状态，
     * 同时在取消时由监听协程关闭输入流并断开连接，立即唤醒阻塞读取。
     */
    private suspend fun readBody(spec: BodyReadSpec): Long = coroutineScope {
        val activeInput = AtomicReference<InputStream?>(null)
        val cancellationCloser = launch {
            try {
                awaitCancellation()
            } finally {
                runCatching { activeInput.getAndSet(null)?.close() }
                runCatching { spec.response.disconnect() }
            }
        }
        try {
            currentCoroutineContext().ensureActive()
            val input = spec.response.inputStream()
            activeInput.set(input)
            input.use { stream ->
                FileOutputStream(spec.destination, spec.isPartial).use { output ->
                    writeStream(stream, output, spec)
                }
            }
        } finally {
            activeInput.set(null)
            cancellationCloser.cancel()
        }
    }

    private suspend fun writeStream(
        stream: InputStream,
        output: FileOutputStream,
        spec: BodyReadSpec,
    ): Long {
        var downloadedBytes = spec.initialDownloadedBytes
        var lastReportedBytes = downloadedBytes
        var lastReportedAtMs = System.nanoTime() / NANOS_PER_MILLI
        if (spec.isPartial) {
            spec.onProgress(downloadedBytes, spec.totalBytes)
        }
        val buffer = ByteArray(DOWNLOAD_BUFFER_BYTES)
        while (true) {
            currentCoroutineContext().ensureActive()
            val read = stream.read(buffer)
            if (read < 0) break
            output.write(buffer, 0, read)
            downloadedBytes += read
            val nowMs = System.nanoTime() / NANOS_PER_MILLI
            if (shouldReportProgress(
                    downloadedBytes = downloadedBytes,
                    lastReportedBytes = lastReportedBytes,
                    elapsedSinceLastReportMs = nowMs - lastReportedAtMs,
                )
            ) {
                spec.onProgress(downloadedBytes, spec.totalBytes)
                lastReportedBytes = downloadedBytes
                lastReportedAtMs = nowMs
            }
        }
        return downloadedBytes
    }

    private fun isRetryable(error: Exception): Boolean = when (error) {
        is UpdateDownloadException ->
            error.kind == UpdateErrorKind.DOWNLOAD_HTTP_STATUS &&
                error.detail?.toIntOrNull()?.let { code ->
                    code == HTTP_REQUEST_TIMEOUT ||
                        code == HTTP_TOO_MANY_REQUESTS ||
                        code in HTTP_SERVER_ERROR_FIRST..HTTP_SERVER_ERROR_LAST
                } == true
        is SocketTimeoutException,
        is ConnectException,
        is SocketException,
        -> true
        is IOException -> true
        else -> false
    }

    private fun normalizeFinalError(error: Exception): Exception {
        if (error is SocketTimeoutException) {
            return UpdateDownloadException(
                kind = UpdateErrorKind.DOWNLOAD_TIMEOUT,
                message = "下载更新超时，请检查网络后重试",
                detail = error.message,
            )
        }
        if (error.message?.contains("timeout", ignoreCase = true) == true &&
            error !is UpdateDownloadException
        ) {
            return UpdateDownloadException(
                kind = UpdateErrorKind.DOWNLOAD_TIMEOUT,
                message = "下载更新超时，请检查网络后重试",
                detail = error.message,
            )
        }
        return error
    }

    private fun cleanupOldFiles(directory: File, keepFile: File) {
        val keepTemp = File(directory, "download-${keepFile.name.removePrefix("update-").removeSuffix(".apk")}.tmp")
        directory.listFiles()?.forEach { file ->
            if (file != keepFile &&
                file != keepTemp &&
                (file.name.endsWith(".apk") || file.name.endsWith(".tmp"))
            ) {
                file.delete()
            }
        }
    }

    private data class ResumeState(
        val validator: String,
        val expectedTotalBytes: Long,
    )

    private sealed interface TransferOutcome {
        data class Completed(
            val expectedTotalBytes: Long,
            val resumeValidator: String,
        ) : TransferOutcome

        data class Restart(val statusCode: Int) : TransferOutcome
    }

    companion object {
        private const val TAG = "UpdateDownloader"
        const val UPDATES_DIRECTORY = "updates"
        private const val MAX_REDIRECTS = 5
        internal const val MAX_ATTEMPTS = 5
        private const val MAX_RESUME_RESTARTS = 1
        private const val RESOLVED_URL_CACHE_SIZE = 4
        private const val CONNECT_TIMEOUT_MS = 30_000
        private const val READ_TIMEOUT_MS = 60_000
        internal const val RETRY_BASE_DELAY_MS = 1_000L
        internal const val RETRY_MAX_DELAY_MS = 8_000L
        private const val DOWNLOAD_BUFFER_BYTES = 32 * 1024
        private const val PROGRESS_THROTTLE_MS = 100L
        private const val PROGRESS_THROTTLE_BYTES = 64L * 1024L
        private const val NANOS_PER_MILLI = 1_000_000L
        private const val REDIRECT_STATUS_FIRST = 300
        private const val REDIRECT_STATUS_LAST = 399
        private const val HTTP_REQUEST_TIMEOUT = 408
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private const val HTTP_SERVER_ERROR_FIRST = 500
        private const val HTTP_SERVER_ERROR_LAST = 599

        /**
         * 指数退避重试间隔：第 1 次失败等 base，第 2 次 2×base，依次翻倍并以 maxMs 封顶。
         * 非法次数（≤0）按首次处理，避免调用方传入异常值时出现负延迟或溢出。
         */
        internal fun retryDelayMs(
            attempt: Int,
            baseMs: Long = RETRY_BASE_DELAY_MS,
            maxMs: Long = RETRY_MAX_DELAY_MS,
        ): Long {
            val safeBase = baseMs.coerceAtLeast(0L)
            val safeMax = maxMs.coerceAtLeast(0L)
            val shift = (attempt.coerceAtLeast(1) - 1).coerceAtMost(MAX_BACKOFF_SHIFT)
            val delay = safeBase shl shift
            return if (delay <= 0L) safeMax else minOf(delay, safeMax)
        }

        /** CDN 签名直链过期或资源失效（400/401/403/404/410）时回退发布原始地址重新解析。 */
        internal fun isResolvedAssetLinkExpired(error: Exception): Boolean {
            if (error !is UpdateDownloadException) return false
            if (error.kind != UpdateErrorKind.DOWNLOAD_HTTP_STATUS) return false
            return error.detail?.toIntOrNull() in EXPIRED_ASSET_HTTP_STATUS
        }

        private val EXPIRED_ASSET_HTTP_STATUS = setOf(400, 401, 403, 404, 410)
        private const val MAX_BACKOFF_SHIFT = 16

        internal fun shouldReportProgress(
            downloadedBytes: Long,
            lastReportedBytes: Long,
            elapsedSinceLastReportMs: Long,
        ): Boolean = elapsedSinceLastReportMs >= PROGRESS_THROTTLE_MS ||
            downloadedBytes - lastReportedBytes >= PROGRESS_THROTTLE_BYTES

        /** 解析 Content-Range 的完整长度（如 bytes 100-999/1000 → 1000）；缺失或非法返回 null。 */
        internal fun parseContentRangeTotal(header: String?): Long? {
            val slash = header?.lastIndexOf('/') ?: return null
            if (slash < 0 || slash == header.lastIndex) return null
            return header.substring(slash + 1).trim().toLongOrNull()?.takeIf { it > 0L }
        }

        /** 解析 Content-Range 起始偏移（如 bytes 100-999/1000 → 100）；缺失或非法返回 null。 */
        internal fun parseContentRangeStart(header: String?): Long? {
            val value = header?.trim().orEmpty()
            if (!value.startsWith("bytes ", ignoreCase = true)) return null
            val range = value.substringAfter(' ', "").substringBefore('/')
            val dash = range.indexOf('-')
            if (dash <= 0 || dash == range.lastIndex) return null
            val start = range.substring(0, dash).trim().toLongOrNull() ?: return null
            val end = range.substring(dash + 1).trim().toLongOrNull() ?: return null
            return start.takeIf { it >= 0L && end >= it }
        }
    }
}

internal data class UpdateTransferRequest(
    val apkUrl: String,
    val canonicalApkUrl: String = apkUrl,
    val destination: File,
    val resumeValidator: String,
    val expectedTotalBytes: Long,
    val onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    val onResponseMetadata: (expectedTotalBytes: Long, resumeValidator: String) -> Unit,
)

internal data class UpdateTransferResult(
    val expectedTotalBytes: Long,
    val resumeValidator: String,
)
