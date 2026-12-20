/*
[INPUT]: 依赖 JUnit 4、test/testing.KotlinSourceScanner 与主源码 playback/PlaybackEngine.kt
[OUTPUT]: 导出 PlaybackLocalDataSourceTest（本地 file/content URI 必须经 DefaultDataSource.Factory 包装 HTTP 数据源，防止本地媒体被当作网络 URI 交给 HttpDataSource 导致全部本地视频播放失败；外挂字幕更新必须经 replaceMediaItem 与源修订键且不在替换路径调用 setMediaItem+prepare）
[POS]: test/playback 的本地播放数据源回归门禁。锁定 PlaybackEngine 媒体源工厂对本地文件的兼容性与网络超时配置保留。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.playback

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlaybackLocalDataSourceTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    @Test
    fun media_source_factory_wraps_http_source_in_default_data_source() {
        val file = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "playback/PlaybackEngine.kt" }
        val source = KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
        assertTrue(
            "PlaybackEngine 必须使用 DefaultDataSource.Factory 包装 HTTP 数据源以支持 content/file 等本地 URI",
            Regex("""DefaultMediaSourceFactory\(\s*DefaultDataSource\.Factory\(\s*appContext,\s*DefaultHttpDataSource\.Factory\(\)""")
                .containsMatchIn(source),
        )
        assertFalse(
            "不得直接把 DefaultHttpDataSource.Factory 交给 DefaultMediaSourceFactory，否则本地视频被当作网络 URI 播放失败",
            Regex("""DefaultMediaSourceFactory\(\s*DefaultHttpDataSource\.Factory\(\)""").containsMatchIn(source),
        )
        assertTrue(
            "网络超时配置仍需保留",
            source.contains("setConnectTimeoutMs(PlaybackTransportPolicy.NETWORK_CONNECT_TIMEOUT_MS)") &&
                source.contains("setReadTimeoutMs(PlaybackTransportPolicy.NETWORK_READ_TIMEOUT_MS)"),
        )
    }

    @Test
    fun external_subtitle_updates_use_replace_media_item_with_source_revision_key() {
        val file = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "playback/PlaybackEngine.kt" }
        val source = KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
        val replaceBlock = source.substringAfter("private fun replaceCurrentMediaItem(")
            .substringBefore("private fun withExternalSubtitleSourceRevision(")
        assertTrue(
            "外挂字幕挂载/移除必须经 player.replaceMediaItem 原位替换当前媒体项",
            replaceBlock.contains("player.replaceMediaItem(index, withExternalSubtitleSourceRevision(mediaItem))"),
        )
        assertFalse(
            "外挂字幕替换路径不得再调用 setMediaItem 重置播放状态",
            replaceBlock.contains("player.setMediaItem("),
        )
        assertTrue(
            "外挂字幕替换必须保留 playWhenReady 与播放速度并仅在空闲且已准备时 prepare",
            replaceBlock.contains("player.playWhenReady = keepPlaying") &&
                replaceBlock.contains("PlaybackSpeedPolicy.playbackParameters(playbackSpeed, currentSpeedPreservePitch())") &&
                replaceBlock.contains("player.playbackParameters != playbackParameters") &&
                replaceBlock.contains("wasPrepared && player.playbackState == Player.STATE_IDLE"),
        )
        assertTrue(
            "字幕源变化必须通过 externalSubtitleSourceRevisionKey 生成 customCacheKey 驱动重建",
            source.contains("externalSubtitleSourceRevisionKey(identity)") &&
                source.contains("setCustomCacheKey(externalSubtitleSourceRevisionKey(identity))") &&
                source.contains("withExternalSubtitleSourceRevision(mediaItemBuilder.build())"),
        )
    }
}
