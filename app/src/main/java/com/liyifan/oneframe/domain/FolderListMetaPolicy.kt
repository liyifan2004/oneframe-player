/*
[INPUT]: 依赖同包的 MediaSortField、MediaBrowsePolicy.playbackProgress、MediaWatchStatusPolicy 与 ImportSelectionPreviewPolicy.formatSelectionSize；依赖 java.text.SimpleDateFormat、java.util.Date、java.util.Locale、java.util.TimeZone；依赖同包 UserFacingText/DomainStringKey（及 DomainPluralKey）读取本地化用户文案资源
[OUTPUT]: 导出 FolderListMetaPolicy（formatAddedDate、progressPercent、nameMeta、listMetaText），按目录排序字段生成列表行的元信息文本，标签经 UserFacingText 读取资源
[POS]: domain 层的目录列表元信息纯规则。FolderMediaItems 的 MediaListRow 按当前排序字段调用 listMetaText 展示大小、添加日期、播放进度或目录路径，名称排序直接复用公开的 nameMeta；播放进度按可选 lastPlayedAt 与 isWatchedCompleted 委托 MediaWatchStatusPolicy（零进度自然播完与持久已看完显示已播完资源文案）；时长排序返回空串，因徽标与副标题已展示时长。不依赖 Android，可直接单元测试。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

object FolderListMetaPolicy {
    val UNKNOWN_DATE_LABEL: String get() = UserFacingText.string(DomainStringKey.UNKNOWN)
    val UNKNOWN_ADDED_LABEL: String get() = UserFacingText.string(DomainStringKey.ADDED_UNKNOWN)
    val UNWATCHED_LABEL: String get() = UserFacingText.string(DomainStringKey.UNWATCHED)

    /** 把 epoch 毫秒按指定时区格式化为 yyyy-MM-dd；非正时间戳返回「未知」。 */
    fun formatAddedDate(
        addedAtMs: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String {
        if (addedAtMs <= 0L) return UNKNOWN_DATE_LABEL
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        formatter.timeZone = timeZone
        return formatter.format(Date(addedAtMs))
    }

    /**
     * 播放进度百分比：时长非正返回 null；位置经 [MediaBrowsePolicy.playbackProgress] 夹取到 0..1，
     * 乘 100 四舍五入后再夹取到 0..100。
     */
    fun progressPercent(
        positionMs: Long,
        durationMs: Long,
        lastPlayedAt: Long? = null,
        isWatchedCompleted: Boolean = false,
    ): Int? {
        if (durationMs <= 0L) return null
        if (MediaWatchStatusPolicy.isWatched(positionMs, durationMs, lastPlayedAt, isWatchedCompleted)) {
            return 100
        }
        val fraction = MediaBrowsePolicy.playbackProgress(positionMs, durationMs)
        return (fraction * 100.0).roundToInt().coerceIn(0, 100)
    }

    /**
     * 按排序字段生成列表行元信息文本：
     * - NAME / NATURAL_DIGITS：relativePath 的目录部分（规范化斜杠并去首尾空白）；无目录时回退文件名或路径本身；都空返回空串。
     * - ADDED_AT：合法时间戳返回「添加于 yyyy-MM-dd」，否则「添加时间未知」。
     * - DURATION：返回空串，避免与时长徽标和副标题重复。
     * - SIZE：返回「大小 <B/KB/MB/GB>」，非正值按 0 B。
     * - PROGRESS：时长未知返回空串；未开始返回「未播放」；否则返回「已播放 N%」（0..100 夹取）。
     */
    fun listMetaText(
        sortField: MediaSortField,
        sizeBytes: Long,
        addedAtMs: Long,
        positionMs: Long,
        durationMs: Long,
        relativePath: String,
        fileName: String,
        timeZone: TimeZone = TimeZone.getDefault(),
        lastPlayedAt: Long? = null,
        isWatchedCompleted: Boolean = false,
    ): String = when (sortField) {
        MediaSortField.NAME, MediaSortField.NATURAL_DIGITS -> nameMeta(relativePath = relativePath, fileName = fileName)

        MediaSortField.ADDED_AT -> if (addedAtMs <= 0L) {
            UNKNOWN_ADDED_LABEL
        } else {
            UserFacingText.string(
                DomainStringKey.ADDED_FORMAT,
                formatAddedDate(addedAtMs, timeZone),
            )
        }

        MediaSortField.DURATION -> ""

        MediaSortField.SIZE -> UserFacingText.string(
            DomainStringKey.SIZE_FORMAT,
            ImportSelectionPreviewPolicy.formatSelectionSize(sizeBytes),
        )

        MediaSortField.PROGRESS -> progressMeta(
            positionMs = positionMs,
            durationMs = durationMs,
            lastPlayedAt = lastPlayedAt,
            isWatchedCompleted = isWatchedCompleted,
        )
    }

    /**
     * 名称排序元信息：relativePath 的目录部分（规范化斜杠并去首尾空白）；
     * 无目录时回退文件名或路径本身；relativePath 为 null、空白且 fileName 空白时返回空串。
     */
    fun nameMeta(relativePath: String?, fileName: String): String {
        val normalizedPath = relativePath.orEmpty().trim().replace('\\', '/').trim('/')
        if (normalizedPath.isNotEmpty()) {
            if (normalizedPath.contains('/')) {
                val directory = normalizedPath.substringBeforeLast('/').trim('/')
                if (directory.isNotEmpty()) return directory
            }
            return normalizedPath
        }
        return fileName.trim()
    }

    private fun progressMeta(
        positionMs: Long,
        durationMs: Long,
        lastPlayedAt: Long? = null,
        isWatchedCompleted: Boolean = false,
    ): String {
        if (durationMs <= 0L) return ""
        if (MediaWatchStatusPolicy.isWatched(positionMs, durationMs, lastPlayedAt, isWatchedCompleted)) {
            return UserFacingText.string(DomainStringKey.PROGRESS_COMPLETE)
        }
        if (positionMs <= 0L) return UNWATCHED_LABEL
        val percent = progressPercent(positionMs, durationMs, lastPlayedAt, isWatchedCompleted) ?: return ""
        return UserFacingText.string(DomainStringKey.PROGRESS_FORMAT, percent)
    }
}
