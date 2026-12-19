/*
[INPUT]: 依赖 android.content（Context、SharedPreferences）、java.io.File、util.AppLog 与同包 UpdateVerification、UpdateDownloader（parseContentRangeStart/parseContentRangeTotal）
[OUTPUT]: 导出 UpdateDownloadSessionState（IN_PROGRESS/VERIFIED）、UpdateDownloadSession（版本、下载地址、期望总长、续传校验子、是否需不计费网络、状态与已校验长度/修改时间）、UpdateDownloadSessionStore（load/save/clear/hasInProgressSession，app_update 内 commit 写盘）、UpdateDownloadFiles（safeVersionToken 白名单清洗与确定性回退、tempFile/targetFile canonical 路径边界断言）、UpdateResumeRules（buildResumeHeaders 含 Range 与 If-Range、classifyResponse 响应分类、resolveExpectedTotalBytes、resolveResumeValidator、isExpectedLengthSatisfied、progressFraction）
[POS]: update 包的下载会话与断点续传纯规则层。UpdateManager 与 UpdateDownloader 共用它在 app_update 持久化下载会话（已下字节数始终从临时文件长度得出），并让下载器按 206/200/416/412 响应安全决定追加、重写、直接校验或从头重下；文件名只允许白名单字符且最终路径必须位于 filesDir/updates 内；不依赖 Android 运行时以外的组件，规则可纯 JVM 测试。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import android.content.Context
import android.content.SharedPreferences
import com.liyifan.oneframe.util.AppLog
import java.io.File

enum class UpdateDownloadSessionState(val storedValue: String) {
    IN_PROGRESS("in_progress"),
    VERIFIED("verified"),
    ;

    companion object {
        fun fromStoredValue(value: String?): UpdateDownloadSessionState? = entries.firstOrNull { it.storedValue == value }
    }
}

data class UpdateDownloadSession(
    val versionName: String,
    val apkUrl: String,
    val expectedTotalBytes: Long,
    val resumeValidator: String,
    val requireUnmetered: Boolean,
    val state: UpdateDownloadSessionState,
    val verifiedLength: Long = 0L,
    val verifiedLastModifiedMs: Long = 0L,
)

internal object UpdateDownloadSessionKeys {
    const val PREFERENCES_NAME = "app_update"
    const val KEY_STATE = "download_session_state"
    const val KEY_VERSION = "download_session_version"
    const val KEY_APK_URL = "download_session_apk_url"
    const val KEY_EXPECTED_TOTAL = "download_session_expected_total"
    const val KEY_RESUME_VALIDATOR = "download_session_resume_validator"
    const val KEY_REQUIRE_UNMETERED = "download_session_require_unmetered"
    const val KEY_VERIFIED_LENGTH = "download_verified_length"
    const val KEY_VERIFIED_LAST_MODIFIED = "download_verified_last_modified"

    val ALL_KEYS: List<String> = listOf(
        KEY_STATE,
        KEY_VERSION,
        KEY_APK_URL,
        KEY_EXPECTED_TOTAL,
        KEY_RESUME_VALIDATOR,
        KEY_REQUIRE_UNMETERED,
        KEY_VERIFIED_LENGTH,
        KEY_VERIFIED_LAST_MODIFIED,
    )
}

/** 下载会话持久化存储：所有字段写入 app_update 并以 commit 落盘，状态缺失即视为无会话。 */
class UpdateDownloadSessionStore internal constructor(
    private val preferencesProvider: () -> SharedPreferences,
) {
    constructor(context: Context) : this({
        context.applicationContext.getSharedPreferences(
            UpdateDownloadSessionKeys.PREFERENCES_NAME,
            Context.MODE_PRIVATE,
        )
    })

    constructor(preferences: SharedPreferences) : this({ preferences })

    fun load(): UpdateDownloadSession? {
        val preferences = preferencesProvider()
        val state = UpdateDownloadSessionState.fromStoredValue(
            preferences.getString(UpdateDownloadSessionKeys.KEY_STATE, null),
        ) ?: return null
        val versionName = preferences.getString(UpdateDownloadSessionKeys.KEY_VERSION, null)
            ?.takeIf { it.isNotBlank() }
            ?: return null
        return UpdateDownloadSession(
            versionName = versionName,
            apkUrl = preferences.getString(UpdateDownloadSessionKeys.KEY_APK_URL, "").orEmpty(),
            expectedTotalBytes = preferences.getLong(UpdateDownloadSessionKeys.KEY_EXPECTED_TOTAL, 0L),
            resumeValidator = preferences.getString(UpdateDownloadSessionKeys.KEY_RESUME_VALIDATOR, "").orEmpty(),
            requireUnmetered = preferences.getBoolean(UpdateDownloadSessionKeys.KEY_REQUIRE_UNMETERED, true),
            state = state,
            verifiedLength = preferences.getLong(UpdateDownloadSessionKeys.KEY_VERIFIED_LENGTH, 0L),
            verifiedLastModifiedMs = preferences.getLong(
                UpdateDownloadSessionKeys.KEY_VERIFIED_LAST_MODIFIED,
                0L,
            ),
        )
    }

    fun save(session: UpdateDownloadSession): Boolean = commit { editor ->
        editor
            .putString(UpdateDownloadSessionKeys.KEY_STATE, session.state.storedValue)
            .putString(UpdateDownloadSessionKeys.KEY_VERSION, session.versionName)
            .putString(UpdateDownloadSessionKeys.KEY_APK_URL, session.apkUrl)
            .putLong(UpdateDownloadSessionKeys.KEY_EXPECTED_TOTAL, session.expectedTotalBytes)
            .putString(UpdateDownloadSessionKeys.KEY_RESUME_VALIDATOR, session.resumeValidator)
            .putBoolean(UpdateDownloadSessionKeys.KEY_REQUIRE_UNMETERED, session.requireUnmetered)
            .putLong(UpdateDownloadSessionKeys.KEY_VERIFIED_LENGTH, session.verifiedLength)
            .putLong(UpdateDownloadSessionKeys.KEY_VERIFIED_LAST_MODIFIED, session.verifiedLastModifiedMs)
    }

    fun clear(): Boolean = commit { editor ->
        UpdateDownloadSessionKeys.ALL_KEYS.fold(editor) { current, key -> current.remove(key) }
    }

    fun hasInProgressSession(): Boolean = load()?.state == UpdateDownloadSessionState.IN_PROGRESS

    fun isVerifiedFor(versionName: String): Boolean {
        val session = load() ?: return false
        return session.state == UpdateDownloadSessionState.VERIFIED && session.versionName == versionName
    }

    private fun commit(edit: (SharedPreferences.Editor) -> SharedPreferences.Editor): Boolean = runCatching {
        val committed = edit(preferencesProvider().edit()).commit()
        if (!committed) {
            AppLog.w(TAG, "保存下载会话失败 commit=false")
        }
        committed
    }.onFailure { AppLog.w(TAG, "保存下载会话异常", it) }.getOrDefault(false)

    private companion object {
        const val TAG = "UpdateDownloadSessionStore"
    }
}

/** 更新文件命名与路径边界：远程 tag 只允许白名单字符，非法值使用确定性 SHA-256 回退名。 */
object UpdateDownloadFiles {
    private const val FALLBACK_PREFIX = "fallback-"
    private const val FALLBACK_DIGEST_CHARS = 16
    private val SAFE_TOKEN = Regex("[A-Za-z0-9._-]+")

    /** 白名单 [A-Za-z0-9._-]，拒绝 "."、".."、含 ".." 或路径分隔符，不合规则返回确定性回退名。 */
    fun safeVersionToken(versionName: String): String {
        val trimmed = versionName.trim()
        val isSafe = trimmed.isNotEmpty() &&
            trimmed != "." &&
            trimmed != ".." &&
            !trimmed.contains("..") &&
            SAFE_TOKEN.matches(trimmed)
        if (isSafe) return trimmed
        val digest = UpdateVerification.sha256Hex(versionName.toByteArray(Charsets.UTF_8))
        return FALLBACK_PREFIX + digest.take(FALLBACK_DIGEST_CHARS)
    }

    fun tempFile(directory: File, versionName: String): File = secureFile(directory, "download-${safeVersionToken(versionName)}.tmp")

    fun targetFile(directory: File, versionName: String): File = secureFile(directory, "update-${safeVersionToken(versionName)}.apk")

    private fun secureFile(directory: File, fileName: String): File {
        val candidate = File(directory, fileName)
        if (UpdateVerification.isPathInsideUpdatesDir(directory, candidate)) {
            return candidate
        }
        throw SecurityException("更新文件路径越界：$fileName")
    }
}

sealed interface UpdateResumeDecision {
    data object Append : UpdateResumeDecision

    data object FullBody : UpdateResumeDecision

    data object AlreadyComplete : UpdateResumeDecision

    data object RestartFromScratch : UpdateResumeDecision
}

/** 断点续传纯规则：请求头构造、响应分类、期望总长与校验子解析、长度一致性判定。 */
object UpdateResumeRules {
    private const val HTTP_OK = 200
    private const val HTTP_PARTIAL_CONTENT = 206
    private const val HTTP_RANGE_NOT_SATISFIABLE = 416
    private const val HTTP_PRECONDITION_FAILED = 412
    private const val HTTP_SUCCESS_FIRST = 200
    private const val HTTP_SUCCESS_LAST = 299

    /** 本地已有字节时发送 Range；校验子非空且强校验时附带 If-Range 防止新旧字节拼接。 */
    fun buildResumeHeaders(localBytes: Long, validator: String): Map<String, String> {
        if (localBytes <= 0L) return emptyMap()
        val headers = linkedMapOf("Range" to "bytes=$localBytes-")
        val trimmed = validator.trim()
        if (trimmed.isNotEmpty()) {
            headers["If-Range"] = trimmed
        }
        return headers
    }

    /** 响应分类：206 起点一致才追加；200 截断重写；412 与不一致的 206 删除后从头重下；416 已完整直接校验。 */
    fun classifyResponse(
        statusCode: Int,
        contentRangeHeader: String?,
        localBytes: Long,
    ): UpdateResumeDecision = when (statusCode) {
        HTTP_PARTIAL_CONTENT -> classifyPartialContent(contentRangeHeader, localBytes)
        HTTP_RANGE_NOT_SATISFIABLE -> classifyRangeNotSatisfiable(contentRangeHeader, localBytes)
        HTTP_PRECONDITION_FAILED -> UpdateResumeDecision.RestartFromScratch
        HTTP_OK -> UpdateResumeDecision.FullBody
        in HTTP_SUCCESS_FIRST..HTTP_SUCCESS_LAST -> UpdateResumeDecision.FullBody
        else -> UpdateResumeDecision.FullBody
    }

    private fun classifyPartialContent(
        contentRangeHeader: String?,
        localBytes: Long,
    ): UpdateResumeDecision {
        val start = UpdateDownloader.parseContentRangeStart(contentRangeHeader)
            ?: return UpdateResumeDecision.RestartFromScratch
        if (start != localBytes) return UpdateResumeDecision.RestartFromScratch
        val total = UpdateDownloader.parseContentRangeTotal(contentRangeHeader)
        if (total != null && total < localBytes) return UpdateResumeDecision.RestartFromScratch
        return UpdateResumeDecision.Append
    }

    private fun classifyRangeNotSatisfiable(
        contentRangeHeader: String?,
        localBytes: Long,
    ): UpdateResumeDecision {
        val total = UpdateDownloader.parseContentRangeTotal(contentRangeHeader)
        return if (total != null && total == localBytes) {
            UpdateResumeDecision.AlreadyComplete
        } else {
            UpdateResumeDecision.RestartFromScratch
        }
    }

    /** 首次响应时确定期望总长：206 优先 Content-Range 总长，否则本地长度加 Content-Length；未知返回 0。 */
    fun resolveExpectedTotalBytes(
        isPartial: Boolean,
        contentLength: Long,
        contentRangeHeader: String?,
        localBytes: Long,
    ): Long {
        if (isPartial) {
            val rangeTotal = UpdateDownloader.parseContentRangeTotal(contentRangeHeader)
            if (rangeTotal != null) return rangeTotal
            return if (contentLength >= 0L) localBytes + contentLength else 0L
        }
        return contentLength.takeIf { it > 0L } ?: 0L
    }

    /** 优先取强 ETag 作为 If-Range 校验子；弱 ETag 或缺失时回退 Last-Modified，均缺失返回空串。 */
    fun resolveResumeValidator(etag: String?, lastModified: String?): String {
        val trimmedEtag = etag?.trim().orEmpty()
        if (trimmedEtag.isNotEmpty() && !trimmedEtag.startsWith("W/", ignoreCase = true)) {
            return trimmedEtag
        }
        return lastModified?.trim().orEmpty()
    }

    /** 期望总长已知时必须与文件实际长度相等；未知（0）视为通过。 */
    fun isExpectedLengthSatisfied(actualLength: Long, expectedTotalBytes: Long): Boolean = expectedTotalBytes <= 0L || actualLength == expectedTotalBytes

    /** 由本地临时文件长度与期望总长得出 0..1 进度；总长未知或非进行中返回 null。 */
    fun progressFraction(downloadedBytes: Long, expectedTotalBytes: Long): Float? {
        if (expectedTotalBytes <= 0L) return null
        return (downloadedBytes.toFloat() / expectedTotalBytes.toFloat()).coerceIn(0f, 1f)
    }
}
