/*
[INPUT]: 依赖 java.net.HttpURLConnection/URL、java.net.URLDecoder、kotlinx.coroutines.Dispatchers/withContext 与 domain.AppVersion
[OUTPUT]: 导出 UpdateReleaseSource 接口（fetchLatest）、GitHubReleaseSource（读取 releases/latest 重定向解析最新 tag 并拼装固定资产 APK 地址）与 parseLatestReleaseLocation 纯解析函数及 internal resolveLatestReleaseResponse 响应判定函数（非 3xx/缺 Location/地址无法解析 throw IOException）
[POS]: update 包的更新信息源。直接访问公开仓库网页端 releases/latest，由 302 Location 解析 tag，再按固定资产名 app-release.apk 构造下载地址；不使用 GitHub REST API，不受匿名 60 次/小时限流影响，也无需内置任何密钥。网络与解析失败一律抛 IOException 交由 UpdateErrorPolicy 归类，不再返回 null 伪装已是最新版本。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import com.liyifan.oneframe.domain.AppVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder

interface UpdateReleaseSource {
    suspend fun fetchLatest(): ReleaseInfo?
}

class GitHubReleaseSource(
    private val repository: String = DEFAULT_REPOSITORY,
) : UpdateReleaseSource {
    override suspend fun fetchLatest(): ReleaseInfo? = withContext(Dispatchers.IO) {
        val url = URL("https://github.com/$repository/releases/latest")
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            return@withContext resolveLatestReleaseResponse(
                statusCode = connection.responseCode,
                location = connection.getHeaderField("Location"),
                repository = repository,
            )
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val DEFAULT_REPOSITORY: String = "liyifan2004/oneframe-player"
        const val APK_ASSET_NAME: String = "app-release.apk"
        private const val USER_AGENT: String = "oneframe-player-updater"
        private const val TAG_MARKER = "/releases/tag/"
        private const val HTTP_REDIRECT_MIN = 300
        private const val HTTP_REDIRECT_MAX = 399

        /**
         * 将 releases/latest 的 HTTP 响应解析为最新发布信息。
         * 非 3xx 状态、缺少 Location 或跳转地址无法解析出 tag 均抛出 IOException，
         * 由 UpdateErrorPolicy 归类为检查失败并展示「无法检查更新」，不再静默当作已是最新版本。
         */
        internal fun resolveLatestReleaseResponse(
            statusCode: Int,
            location: String?,
            repository: String = DEFAULT_REPOSITORY,
        ): ReleaseInfo {
            val invalidReason = when {
                statusCode !in HTTP_REDIRECT_MIN..HTTP_REDIRECT_MAX -> "GitHub 返回 HTTP $statusCode"
                location.isNullOrBlank() -> "GitHub 未返回跳转地址"
                else -> null
            }
            if (invalidReason != null) {
                throw IOException(invalidReason)
            }
            return parseLatestReleaseLocation(location.orEmpty(), repository)
                ?: throw IOException("GitHub 跳转地址无法解析")
        }

        /**
         * 从 releases/latest 的 302 Location 解析最新发布信息。
         * Location 可以是绝对 URL，也可以是 /owner/repo/releases/tag/<tag> 相对路径；
         * 没有 tag 标记（例如尚无 Release）时返回 null。
         */
        fun parseLatestReleaseLocation(
            location: String,
            repository: String = DEFAULT_REPOSITORY,
        ): ReleaseInfo? {
            val markerIndex = location.indexOf(TAG_MARKER)
            if (markerIndex < 0) return null
            val rawTag = location.substring(markerIndex + TAG_MARKER.length)
                .substringBefore('?')
                .substringBefore('#')
                .trimEnd('/')
            if (rawTag.isEmpty()) return null
            val tag = URLDecoder.decode(rawTag, Charsets.UTF_8.name())
            val versionName = AppVersion.normalizeTag(tag)
            if (versionName.isEmpty()) return null
            return ReleaseInfo(
                versionName = versionName,
                tagName = tag,
                apkUrl = "https://github.com/$repository/releases/download/$tag/$APK_ASSET_NAME",
                releaseNotes = "",
                releaseUrl = "https://github.com/$repository/releases/tag/$tag",
            )
        }
    }
}
