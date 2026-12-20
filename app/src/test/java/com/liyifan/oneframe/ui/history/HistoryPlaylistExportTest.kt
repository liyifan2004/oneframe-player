/*
[INPUT]: 依赖 JUnit 4；依赖主源码 ui.history（HistoryEntry、HISTORY_PLAYLIST_EXPORT_MIME_TYPE、historyPlaylistEntries）与 data.MediaItemEntity、domain（M3uEntry、M3uPlaylistPolicy、MediaType）；依赖 javax.xml.parsers 与 java.io.File 读取 strings_history 中英资源
[OUTPUT]: 导出 HistoryPlaylistExportTest（可见历史条目按日期分组展示顺序映射、标题回退文件名、空白 URI 过滤、空列表、省略 nowMs/timeZone 时默认当前时间与默认时区、MIME 常量、M3U 文本集成与中英导出资源 key/占位符一致性用例）
[POS]: ui/history 的 M3U 导出单元测试。锁定历史页导出快照的展示顺序、字段映射与 SAF MIME 常量，并校验新增中英字符串资源完整与占位符一致。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.history

import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.M3uEntry
import com.liyifan.oneframe.domain.M3uPlaylistPolicy
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.testing.DomainStringsTestRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone
import javax.xml.parsers.DocumentBuilderFactory

class HistoryPlaylistExportTest {
    @get:Rule
    val domainStringsRule = DomainStringsTestRule()

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")
    private val nowMs: Long = millis(2026, 12, 17, 12)

    private fun millis(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 0,
        minute: Int = 0,
    ): Long = LocalDateTime.of(year, month, day, hour, minute)
        .atZone(ZoneId.of("UTC"))
        .toInstant()
        .toEpochMilli()

    @Test
    fun entries_follow_date_group_display_order_and_map_fields() {
        val todayNewest = entry(
            id = 1L,
            title = "今天第一集",
            uri = "content://media/1",
            durationMs = 12_000L,
            lastPlayedAt = millis(2026, 12, 17, 10),
        )
        val yesterday = entry(
            id = 2L,
            title = "昨天那集",
            uri = "content://media/2",
            durationMs = -1L,
            lastPlayedAt = millis(2026, 12, 16, 23),
        )
        val todayEarlier = entry(
            id = 3L,
            title = "今天较早",
            uri = "content://media/3",
            durationMs = 0L,
            lastPlayedAt = millis(2026, 12, 17, 9),
        )
        val unknown = entry(
            id = 4L,
            title = "未知时间",
            uri = "content://media/4",
            durationMs = 5_000L,
            lastPlayedAt = null,
        )
        assertEquals(
            listOf(
                M3uEntry(title = "今天第一集", uri = "content://media/1", durationMs = 12_000L),
                M3uEntry(title = "今天较早", uri = "content://media/3", durationMs = 0L),
                M3uEntry(title = "昨天那集", uri = "content://media/2", durationMs = -1L),
                M3uEntry(title = "未知时间", uri = "content://media/4", durationMs = 5_000L),
            ),
            historyPlaylistEntries(
                entries = listOf(todayNewest, yesterday, todayEarlier, unknown),
                nowMs = nowMs,
                timeZone = utc,
            ),
        )
    }

    @Test
    fun entries_fall_back_to_file_name_when_title_blank() {
        val entries = historyPlaylistEntries(
            entries = listOf(
                entry(
                    id = 1L,
                    title = "   ",
                    fileName = "clip.mp3",
                    uri = "content://media/1",
                    lastPlayedAt = nowMs,
                ),
            ),
            nowMs = nowMs,
            timeZone = utc,
        )
        assertEquals(
            listOf(M3uEntry(title = "clip.mp3", uri = "content://media/1", durationMs = 1_000L)),
            entries,
        )
    }

    @Test
    fun entries_filter_out_blank_uris() {
        val entries = historyPlaylistEntries(
            entries = listOf(
                entry(id = 1L, title = "有效", uri = "content://media/1", lastPlayedAt = nowMs),
                entry(id = 2L, title = "空白", uri = "   ", lastPlayedAt = nowMs - 1),
                entry(id = 3L, title = "空串", uri = "", lastPlayedAt = nowMs - 2),
                entry(id = 4L, title = "控制字符", uri = "content://media/\n4", lastPlayedAt = nowMs - 3),
            ),
            nowMs = nowMs,
            timeZone = utc,
        )
        assertEquals(
            listOf(M3uEntry(title = "有效", uri = "content://media/1", durationMs = 1_000L)),
            entries,
        )
    }

    @Test
    fun empty_entries_produce_empty_playlist() {
        assertEquals(
            emptyList<M3uEntry>(),
            historyPlaylistEntries(entries = emptyList(), nowMs = nowMs, timeZone = utc),
        )
    }

    @Test
    fun entries_fall_back_to_current_time_and_default_time_zone_when_omitted() {
        val nowEntry = entry(
            id = 1L,
            title = "当前时间",
            uri = "content://media/1",
            lastPlayedAt = System.currentTimeMillis(),
        )
        assertEquals(
            listOf(M3uEntry(title = "当前时间", uri = "content://media/1", durationMs = 1_000L)),
            historyPlaylistEntries(entries = listOf(nowEntry)),
        )
        assertEquals(emptyList<M3uEntry>(), historyPlaylistEntries(entries = emptyList()))
    }

    @Test
    fun mime_type_is_m3u8_saf_value() {
        assertEquals("audio/x-mpegurl", HISTORY_PLAYLIST_EXPORT_MIME_TYPE)
    }

    @Test
    fun entries_build_valid_m3u_text() {
        val entries = historyPlaylistEntries(
            entries = listOf(
                entry(
                    id = 1L,
                    title = "第一集",
                    uri = "content://media/1",
                    durationMs = 12_500L,
                    lastPlayedAt = nowMs,
                ),
            ),
            nowMs = nowMs,
            timeZone = utc,
        )
        assertEquals(
            "#EXTM3U\n#EXTINF:12,第一集\ncontent://media/1\n",
            M3uPlaylistPolicy.buildM3u(entries),
        )
    }

    @Test
    fun export_strings_exist_in_both_locales_with_matching_placeholders() {
        val chinese = loadStrings("values")
        val english = loadStrings("values-en")
        val keys = listOf(
            "history_export_playlist",
            "history_export_playlist_state_description",
            "history_export_playlist_state_exporting",
            "history_export_source_name",
            "history_export_playlist_success_format",
            "history_export_playlist_failed",
        )
        keys.forEach { key ->
            assertTrue("中文缺少 $key", chinese.containsKey(key))
            assertTrue("英文缺少 $key", english.containsKey(key))
            assertEquals(
                "占位符不一致：$key",
                placeholders(chinese.getValue(key)),
                placeholders(english.getValue(key)),
            )
        }
        assertEquals(
            "已导出 %1\$d 个条目到 M3U 播放列表",
            chinese.getValue("history_export_playlist_success_format"),
        )
        assertEquals("播放历史", chinese.getValue("history_export_source_name"))
        assertEquals("Playback History", english.getValue("history_export_source_name"))
        assertEquals("导出播放列表失败，请重试", chinese.getValue("history_export_playlist_failed"))
    }

    private fun placeholders(text: String): List<String> = Regex("%\\d+\\$[a-zA-Z]").findAll(text).map { it.value }.sorted().toList()

    private fun loadStrings(localeDir: String): Map<String, String> {
        val candidates = listOf(
            File("src/main/res/$localeDir/strings_history.xml"),
            File("app/src/main/res/$localeDir/strings_history.xml"),
        )
        val file = candidates.firstOrNull { it.isFile }
            ?: error("找不到 $localeDir/strings_history.xml，当前目录：${File(".").absolutePath}")
        val factory = DocumentBuilderFactory.newInstance()
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        val root = factory.newDocumentBuilder().parse(file).documentElement
        val strings = mutableMapOf<String, String>()
        val nodes = root.childNodes
        for (index in 0 until nodes.length) {
            val node = nodes.item(index)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val element = node as Element
            val name = element.getAttribute("name")
            if (name.isBlank()) continue
            when (element.tagName) {
                "string" -> strings[name] = element.textContent ?: ""
                "plurals" -> {
                    val children = element.childNodes
                    for (childIndex in 0 until children.length) {
                        val child = children.item(childIndex)
                        if (child.nodeType != Node.ELEMENT_NODE) continue
                        val item = child as Element
                        if (item.tagName == "item" && item.getAttribute("quantity") == "other") {
                            strings[name] = item.textContent ?: ""
                        }
                    }
                }
            }
        }
        return strings
    }

    private fun entry(
        id: Long,
        title: String,
        fileName: String = "media-$id.mp4",
        uri: String = "content://media/$id",
        durationMs: Long = 1_000L,
        lastPlayedAt: Long? = null,
    ): HistoryEntry = HistoryEntry(
        item = MediaItemEntity(
            id = id,
            folderId = 1L,
            uri = uri,
            title = title,
            fileName = fileName,
            mediaType = MediaType.VIDEO,
            durationMs = durationMs,
            sizeBytes = 1_000L,
            relativePath = fileName,
            parentPath = "",
            addedAt = id,
            lastPlayedAt = lastPlayedAt,
        ),
        folderName = "文件夹",
    )
}
