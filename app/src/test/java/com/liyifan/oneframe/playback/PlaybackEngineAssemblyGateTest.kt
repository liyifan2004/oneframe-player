/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取主源码 playback/PlaybackEngine.kt
[OUTPUT]: 导出 PlaybackEngineAssemblyGateTest（媒体源/音频处理器/重试/缓冲/音频属性/唤醒模式装配源码门禁、ensurePreparedForPlayback 与 playFromCurrentState 状态恢复与失败降级门禁、prepareAndPlay 媒体项元数据/字幕配置/起播位置/倍速/playWhenReady 顺序门禁，3 个用例）
[POS]: test/playback 的播放内核装配与恢复路径源码门禁。补足 PlaybackEqualizerPolicyTest（均衡器纯规则）与 PlaybackLocalDataSourceTest（本地数据源）之外的内核配置、状态恢复与准备媒体契约。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.playback

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlaybackEngineAssemblyGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun engineRawSource(): String {
        val mainJavaDir = KotlinSourceScanner.resolveMainJavaDir(
            File(System.getProperty("user.dir") ?: ".").absoluteFile,
        )
        return KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "playback/PlaybackEngine.kt" }
            .readText(Charsets.UTF_8)
    }

    private fun engineSource(): String {
        val file = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "playback/PlaybackEngine.kt" }
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    @Test
    fun engine_assembly_configures_gain_load_control_retry_audio_attributes_and_wake_mode() {
        val source = engineSource()
        assertTrue(
            "渲染器音频链路必须接入软限幅 GainAudioProcessor",
            source.contains("private val gainProcessor = GainAudioProcessor()") &&
                source.contains("setAudioProcessors(arrayOf<androidx.media3.common.audio.AudioProcessor>(gainProcessor))"),
        )
        assertTrue(
            "媒体源工厂必须配置网络加载重试策略常量",
            source.contains("DefaultLoadErrorHandlingPolicy(PlaybackTransportPolicy.NETWORK_LOAD_ERROR_RETRY_COUNT)"),
        )
        assertTrue(
            "LoadControl 缓冲阈值必须全部引用 PlaybackTransportPolicy 常量",
            source.contains("setBufferDurationsMs(") &&
                source.contains("PlaybackTransportPolicy.LOAD_CONTROL_MIN_BUFFER_MS") &&
                source.contains("PlaybackTransportPolicy.LOAD_CONTROL_MAX_BUFFER_MS") &&
                source.contains("PlaybackTransportPolicy.LOAD_CONTROL_BUFFER_FOR_PLAYBACK_MS") &&
                source.contains("PlaybackTransportPolicy.LOAD_CONTROL_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS"),
        )
        assertTrue(
            "ExoPlayer 必须挂载媒体源工厂、LoadControl 与媒体音频属性并自动处理音频焦点",
            source.contains(".setMediaSourceFactory(mediaSourceFactory)") &&
                source.contains(".setLoadControl(loadControl)") &&
                source.contains(".setUsage(C.USAGE_MEDIA)") &&
                source.contains(".setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)") &&
                source.contains("true,") &&
                source.contains(".build()"),
        )
        assertTrue(
            "初始唤醒模式为本地且开启拔耳机自动暂停",
            source.contains("player.setWakeMode(C.WAKE_MODE_LOCAL)") &&
                source.contains("player.setHandleAudioBecomingNoisy(true)"),
        )
        val wakeBlock = source.substringAfter("private fun applyWakeModeForUri(uri: String?)")
            .substringBefore("private var externalSubtitleConfig")
        assertTrue(
            "网络 URI 切换 WAKE_MODE_NETWORK，本地保持 WAKE_MODE_LOCAL 且失败安全降级",
            wakeBlock.contains("PlaybackTransportPolicy.isRemoteUri(uri)") &&
                wakeBlock.contains("C.WAKE_MODE_NETWORK") &&
                wakeBlock.contains("C.WAKE_MODE_LOCAL") &&
                wakeBlock.contains("runCatching { player.setWakeMode(mode) }"),
        )
    }

    @Test
    fun engine_recovery_handles_missing_media_ended_idle_and_logs_failures() {
        val source = engineSource()
        val ensureBlock = source.substringAfter("fun ensurePreparedForPlayback(): Boolean")
            .substringBefore("fun playFromCurrentState()")
        assertTrue(
            "无已加载媒体时返回 false",
            ensureBlock.contains("if (player.mediaItemCount <= 0) return false"),
        )
        assertTrue(
            "结束态先 seekToDefaultPosition、空闲态 prepare，其余状态不动",
            ensureBlock.contains("Player.STATE_ENDED -> player.seekToDefaultPosition()") &&
                ensureBlock.contains("Player.STATE_IDLE -> player.prepare()") &&
                ensureBlock.contains("else -> Unit"),
        )
        assertTrue(
            "恢复准备失败记录 AppLog 并返回失败",
            ensureBlock.contains("runCatching") &&
                engineRawSource().contains("onFailure { AppLog.w(TAG, \"播放前恢复准备状态失败 state=\${player.playbackState}\", it) }") &&
                ensureBlock.contains(".isSuccess"),
        )
        val playBlock = source.substringAfter("fun playFromCurrentState(): Boolean")
            .substringBefore("fun clearExternalSubtitleForNextItem()")
        assertTrue(
            "恢复播放先经 ensurePreparedForPlayback 再调用 player.play，失败记录 AppLog 返回 false",
            playBlock.contains("if (!ensurePreparedForPlayback()) return false") &&
                playBlock.contains("runCatching { player.play() }") &&
                engineRawSource().contains("onFailure { AppLog.w(TAG, \"恢复播放失败\", it) }") &&
                playBlock.contains(".isSuccess"),
        )
    }

    @Test
    fun prepare_and_play_applies_media_id_metadata_subtitle_start_position_speed_and_play_when_ready() {
        val source = engineSource()
        val block = source.substringAfter("fun prepareAndPlay(")
            .substringBefore("fun ensurePreparedForPlayback()")
        assertTrue(
            "媒体项必须携带来源 URI、可选 mediaId 与标题/显示标题元数据",
            block.contains("MediaItem.Builder().setUri(uri)") &&
                block.contains("if (mediaId != null)") &&
                block.contains("mediaItemBuilder.setMediaId(mediaId.toString())") &&
                block.contains("metadataBuilder.setTitle(title)") &&
                block.contains("metadataBuilder.setDisplayTitle(displayTitle)"),
        )
        assertTrue(
            "待附加外挂字幕配置必须并入媒体项并经源修订键构建",
            block.contains("externalSubtitleConfig?.let") &&
                block.contains("mediaItemBuilder.setSubtitleConfigurations(listOf(subtitleConfig))") &&
                block.contains("withExternalSubtitleSourceRevision(mediaItemBuilder.build())"),
        )
        assertTrue(
            "准备顺序：唤醒模式 -> setMediaItem(起点) -> 倍速 -> prepare -> 均衡器同步 -> playWhenReady -> 清理过期字幕临时文件",
            block.contains("applyWakeModeForUri(uri)") &&
                block.contains("player.setMediaItem(withExternalSubtitleSourceRevision(mediaItemBuilder.build()), startPositionMs)") &&
                block.contains("player.playbackParameters = PlaybackSpeedPolicy.playbackParameters(speed, currentSpeedPreservePitch())") &&
                block.contains("player.prepare()") &&
                block.contains("player.playWhenReady = playWhenReady") &&
                block.contains("cleanupStaleSubtitleTempFiles()") &&
                block.indexOf("player.setMediaItem(") < block.indexOf("PlaybackSpeedPolicy.playbackParameters(speed") &&
                block.indexOf("PlaybackSpeedPolicy.playbackParameters(speed") < block.indexOf("player.prepare()") &&
                block.indexOf("player.prepare()") < block.indexOf("player.playWhenReady = playWhenReady"),
        )
    }
}
