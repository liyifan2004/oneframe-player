/*
[INPUT]: 依赖 JUnit 4；依赖主源码 update.UpdateDownloader 的纯函数 shouldReportProgress/parseContentRangeTotal/parseContentRangeStart、UpdateResumeRules.classifyResponse 与 UpdateResumeDecision
[OUTPUT]: 导出 UpdateDownloaderRulesTest（进度回调时间/字节阈值边界与从上次上报值累计、Content-Range 总长与起始偏移解析正常/异常边界、UpdateResumeRules.classifyResponse 的 206 续传起点匹配判定）
[POS]: update 层下载器纯规则边界单元测试。UpdateDownloader.download 依赖 Android Context/HttpURLConnection/包管理签名校验，JVM 单测仅覆盖其可独立验证的纯解析与节流规则。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateDownloaderRulesTest {
    @Test
    fun progress_threshold_boundaries_use_time_and_bytes_since_last_report() {
        assertFalse(
            UpdateDownloader.shouldReportProgress(
                downloadedBytes = 64L * 1024L - 1L,
                lastReportedBytes = 0L,
                elapsedSinceLastReportMs = 99L,
            ),
        )
        assertTrue(
            UpdateDownloader.shouldReportProgress(
                downloadedBytes = 0L,
                lastReportedBytes = 0L,
                elapsedSinceLastReportMs = 100L,
            ),
        )
        assertTrue(
            UpdateDownloader.shouldReportProgress(
                downloadedBytes = 64L * 1024L,
                lastReportedBytes = 0L,
                elapsedSinceLastReportMs = 0L,
            ),
        )
        assertTrue(
            UpdateDownloader.shouldReportProgress(
                downloadedBytes = 128L * 1024L,
                lastReportedBytes = 64L * 1024L,
                elapsedSinceLastReportMs = 10L,
            ),
        )
        assertFalse(
            UpdateDownloader.shouldReportProgress(
                downloadedBytes = 100L * 1024L,
                lastReportedBytes = 64L * 1024L,
                elapsedSinceLastReportMs = 10L,
            ),
        )
    }

    @Test
    fun content_range_total_parses_valid_and_rejects_malformed_headers() {
        assertEquals(1000L, UpdateDownloader.parseContentRangeTotal("bytes 100-999/1000"))
        assertEquals(1000L, UpdateDownloader.parseContentRangeTotal("bytes 0-0/1000"))
        assertEquals(1000L, UpdateDownloader.parseContentRangeTotal("bytes 0-99/1000  "))
        assertNull(UpdateDownloader.parseContentRangeTotal("bytes 0-99/*"))
        assertNull(UpdateDownloader.parseContentRangeTotal("bytes 0-99/0"))
        assertNull(UpdateDownloader.parseContentRangeTotal("bytes 0-99/-5"))
        assertNull(UpdateDownloader.parseContentRangeTotal("bytes 0-99/abc"))
        assertNull(UpdateDownloader.parseContentRangeTotal("bytes 0-99/"))
        assertNull(UpdateDownloader.parseContentRangeTotal("bytes 0-99"))
        assertNull(UpdateDownloader.parseContentRangeTotal(null))
    }

    @Test
    fun content_range_start_parses_offset_and_validates_resume_position() {
        assertEquals(100L, UpdateDownloader.parseContentRangeStart("bytes 100-999/1000"))
        assertEquals(0L, UpdateDownloader.parseContentRangeStart("bytes 0-99/*"))
        assertEquals(0L, UpdateDownloader.parseContentRangeStart("BYTES 0-0/1000"))
        assertNull(UpdateDownloader.parseContentRangeStart(null))
        assertNull(UpdateDownloader.parseContentRangeStart(""))
        assertNull(UpdateDownloader.parseContentRangeStart("items 0-99/1000"))
        assertNull(UpdateDownloader.parseContentRangeStart("bytes */1000"))
        assertNull(UpdateDownloader.parseContentRangeStart("bytes -1-99/1000"))
        assertNull(UpdateDownloader.parseContentRangeStart("bytes 100-/1000"))
        assertNull(UpdateDownloader.parseContentRangeStart("bytes 100-99/1000"))
        assertNull(UpdateDownloader.parseContentRangeStart("bytes abc-99/1000"))
        assertEquals(
            UpdateResumeDecision.Append,
            UpdateResumeRules.classifyResponse(206, "bytes 100-999/1000", localBytes = 100L),
        )
        assertEquals(
            "续传响应起点与请求偏移不一致时必须重新全量下载",
            UpdateResumeDecision.RestartFromScratch,
            UpdateResumeRules.classifyResponse(206, "bytes 50-999/1000", localBytes = 100L),
        )
        assertEquals(
            "缺少 Content-Range 时不得按续传追加",
            UpdateResumeDecision.RestartFromScratch,
            UpdateResumeRules.classifyResponse(206, null, localBytes = 100L),
        )
    }
}
