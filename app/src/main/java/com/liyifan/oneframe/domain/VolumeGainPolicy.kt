/*
[INPUT]: 不依赖任何模块，仅使用 Kotlin 标准库与 kotlin.math（abs、roundToInt、tanh）
[OUTPUT]: 导出 VolumeGainPolicy（0–300% 应用内音量、拖拽调节、关键档位磁吸、刻度尺常量 RULER_STEP 0.05 / RULER_MINOR_TICK_STEP 0.25 / RULER_MAJOR_LEVELS 0–3.0 每 0.5 / RULER_STRONG_LEVELS 每 0.5 的倍数、percentLabel、播放器音量与软件增益拆分、PCM16 与 PCM Float 增益与软限幅）
[POS]: domain 层的应用内音量规则。低于 100% 用播放器音量衰减以突破系统最小音量限制；高于 100% 用软件增益突破系统最大音量限制，超过膝点的采样经 tanh 软限幅平滑压缩到 [-1, 1] 避免硬削波失真。增益 ≤1 时 PCM16 与 PCM Float 采样原样直通不经软限幅，增益为 0 时输出静音。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tanh

object VolumeGainPolicy {
    const val MIN_LEVEL: Float = 0f
    const val MAX_LEVEL: Float = 3f
    const val DEFAULT_LEVEL: Float = 1f
    const val DRAG_RANGE: Float = 3f
    const val KEY_LEVEL_SNAP_THRESHOLD: Float = 0.02f
    const val RULER_STEP: Float = 0.05f
    const val RULER_MINOR_TICK_STEP: Float = 0.25f
    const val RULER_STRONG_STEP: Float = 0.5f
    private const val RULER_MAJOR_INTERVALS: Int = 6

    /** 刻度尺主刻度与强震档位：0%、50%、100%、150%、200%、250%、300%。 */
    val RULER_MAJOR_LEVELS: List<Float> = (0..RULER_MAJOR_INTERVALS).map { it * RULER_STRONG_STEP }
    val RULER_STRONG_LEVELS: List<Float> = RULER_MAJOR_LEVELS

    private val KEY_LEVELS: List<Float> = listOf(MIN_LEVEL, DEFAULT_LEVEL, 2f, MAX_LEVEL)

    fun clampLevel(level: Float): Float {
        if (level.isNaN()) return DEFAULT_LEVEL
        return level.coerceIn(MIN_LEVEL, MAX_LEVEL)
    }

    /** 音量滑杆靠近 0% / 100% / 200% / 300% 时吸附到整数关键档位。 */
    fun snapToKeyLevel(level: Float, threshold: Float = KEY_LEVEL_SNAP_THRESHOLD): Float {
        if (level.isNaN()) return DEFAULT_LEVEL
        val clamped = clampLevel(level)
        val nearest = KEY_LEVELS.minByOrNull { kotlin.math.abs(it - clamped) } ?: return clamped
        return if (kotlin.math.abs(nearest - clamped) <= threshold.coerceAtLeast(0f)) nearest else clamped
    }

    fun adjustByDrag(startLevel: Float, dyFraction: Float): Float = clampLevel(startLevel - dyFraction * DRAG_RANGE)

    fun playerVolume(level: Float): Float = clampLevel(level).coerceAtMost(1f)

    fun softwareGain(level: Float): Float {
        val clamped = clampLevel(level)
        return if (clamped > 1f) clamped else 1f
    }

    fun percentLabel(level: Float): String = "${(clampLevel(level) * 100f).roundToInt()}%"

    /** 软限幅膝点：归一化幅度低于该值时保持线性，超过后经 tanh 平滑压缩到 1 以内。 */
    private const val SOFT_CLIP_KNEE: Float = 0.5f
    private const val SOFT_CLIP_CEILING: Float = 0.999999f

    fun applyGainPcm16(sample: Short, gain: Float): Short {
        val safeGain = if (gain.isNaN()) 1f else gain.coerceAtLeast(0f)
        if (safeGain == 0f) return 0
        if (safeGain <= 1f) return sample
        val normalized = sample.toFloat() / Short.MAX_VALUE.toFloat()
        val limited = softLimit(normalized * safeGain)
        return (limited * Short.MAX_VALUE.toFloat()).roundToInt()
            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            .toShort()
    }

    fun applyGain(samples: ShortArray, gain: Float): ShortArray = ShortArray(samples.size) { index -> applyGainPcm16(samples[index], gain) }

    /** PCM Float 采样放大并软限幅到 [-1, 1]；非有限采样归零，非有限增益回退为 1，负增益归零，增益 ≤1 时原样直通。 */
    fun applyGainPcmFloat(sample: Float, gain: Float): Float {
        if (!sample.isFinite()) return 0f
        val safeGain = if (gain.isFinite()) gain.coerceAtLeast(0f) else 1f
        if (safeGain == 0f) return 0f
        if (safeGain <= 1f) return sample
        return softLimit(sample * safeGain)
    }

    /** 线性区保持不变，超过膝点后按 tanh 渐近压缩到 [-1, 1]，单调且无硬削波。 */
    fun softLimit(sample: Float): Float {
        if (!sample.isFinite()) {
            return if (sample > 0f) {
                1f
            } else if (sample < 0f) {
                -1f
            } else {
                0f
            }
        }
        val magnitude = abs(sample)
        if (magnitude <= SOFT_CLIP_KNEE) return sample
        val headroom = 1f - SOFT_CLIP_KNEE
        val compressed = (SOFT_CLIP_KNEE + headroom * tanh((magnitude - SOFT_CLIP_KNEE) / headroom))
            .coerceAtMost(SOFT_CLIP_CEILING)
        return if (sample < 0f) -compressed else compressed
    }
}
