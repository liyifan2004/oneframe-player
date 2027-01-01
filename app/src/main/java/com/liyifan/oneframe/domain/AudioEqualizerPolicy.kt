/*
[INPUT]: 不依赖任何模块，仅使用 Kotlin 标准库与 kotlin.math.roundToInt；依赖同包 UserFacingText/DomainStringKey（及 DomainPluralKey）读取本地化用户文案资源
[OUTPUT]: 导出 EqualizerPreset（FLAT/ROCK/POP/CLASSICAL/BASS_BOOST/CUSTOM，标签经 presetLabel 读取 UserFacingText 资源）、AudioEqualizerPolicy（5 段中心频率、-15..+15 dB 增益范围、频段滑杆常量 BAND_SLIDER_STEPS / BAND_CENTER_GAIN_DB / BAND_MAGNETIC_RANGE_DB、预设段增益表 valuesFor、预设解析与非法回退、增益夹取 clampBandLevel、数值归一化与校验、增益格式化 formatGain、设备段数映射 mapValuesToBandCount、自定义调节 updateBand/assignedPresetAfterManualEdit/resetCustom/normalizeBandValues/presetLabel/customLabel 与 frequencyLabel）
[POS]: domain 层的音频均衡器纯规则。PlaybackEngine 用预设增益表与自定义 5 段增益驱动 Android Equalizer 并映射到设备实际段数；PlayerScreenActions 用自定义调节规则更新状态并判定归属预设；VolumeSheets 用预设标签、频段标签与增益格式化渲染均衡器区块。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import kotlin.math.roundToInt

enum class EqualizerPreset {
    FLAT,
    ROCK,
    POP,
    CLASSICAL,
    BASS_BOOST,
    CUSTOM,
}

object AudioEqualizerPolicy {
    const val MIN_GAIN_DB: Short = -15
    const val MAX_GAIN_DB: Short = 15
    const val DEFAULT_ENABLED: Boolean = false
    val DEFAULT_PRESET: EqualizerPreset = EqualizerPreset.FLAT

    /** 频段滑杆按 1 dB 离散停靠：-15..+15 共 31 档、30 个区间，AppSlider steps = 区间数 - 1。 */
    val BAND_SLIDER_STEPS: Int = (MAX_GAIN_DB - MIN_GAIN_DB).toInt() - 1
    const val BAND_CENTER_GAIN_DB: Float = 0f
    const val BAND_MAGNETIC_RANGE_DB: Float = 1f

    /** 预设增益表对应的 5 个频段中心频率（Hz）。 */
    val BAND_CENTER_FREQUENCIES_HZ: List<Int> = listOf(60, 230, 910, 3600, 14000)
    val BAND_COUNT: Int = BAND_CENTER_FREQUENCIES_HZ.size

    /** UI 可选的预设顺序，不含 CUSTOM。 */
    val SELECTABLE_PRESETS: List<EqualizerPreset> = listOf(
        EqualizerPreset.FLAT,
        EqualizerPreset.ROCK,
        EqualizerPreset.POP,
        EqualizerPreset.CLASSICAL,
        EqualizerPreset.BASS_BOOST,
    )

    private val FLAT_GAINS_DB: List<Short> = shortArrayOf(0, 0, 0, 0, 0).toList()
    private val ROCK_GAINS_DB: List<Short> = shortArrayOf(4, 2, -1, 2, 3).toList()
    private val POP_GAINS_DB: List<Short> = shortArrayOf(-1, 2, 4, 2, -1).toList()
    private val CLASSICAL_GAINS_DB: List<Short> = shortArrayOf(4, 2, -2, 2, 4).toList()
    private val BASS_BOOST_GAINS_DB: List<Short> = shortArrayOf(6, 4, 1, 0, 0).toList()

    fun valuesFor(preset: EqualizerPreset): List<Short> = when (preset) {
        EqualizerPreset.FLAT -> FLAT_GAINS_DB
        EqualizerPreset.ROCK -> ROCK_GAINS_DB
        EqualizerPreset.POP -> POP_GAINS_DB
        EqualizerPreset.CLASSICAL -> CLASSICAL_GAINS_DB
        EqualizerPreset.BASS_BOOST -> BASS_BOOST_GAINS_DB
        EqualizerPreset.CUSTOM -> FLAT_GAINS_DB
    }

    /** 预设展示标签，按当前应用语言读取 player_eq_preset_* 资源。 */
    fun presetLabel(preset: EqualizerPreset): String = UserFacingText.string(
        when (preset) {
            EqualizerPreset.FLAT -> DomainStringKey.EQ_PRESET_FLAT
            EqualizerPreset.ROCK -> DomainStringKey.EQ_PRESET_ROCK
            EqualizerPreset.POP -> DomainStringKey.EQ_PRESET_POP
            EqualizerPreset.CLASSICAL -> DomainStringKey.EQ_PRESET_CLASSICAL
            EqualizerPreset.BASS_BOOST -> DomainStringKey.EQ_PRESET_BASS_BOOST
            EqualizerPreset.CUSTOM -> DomainStringKey.EQ_PRESET_CUSTOM
        },
    )

    /** 解析存储或外部传入的预设名，忽略大小写；非法值回退默认预设 FLAT。 */
    fun parsePreset(raw: String?): EqualizerPreset {
        val normalized = raw?.trim().orEmpty()
        if (normalized.isEmpty()) return DEFAULT_PRESET
        return EqualizerPreset.entries.firstOrNull { it.name.equals(normalized, ignoreCase = true) }
            ?: DEFAULT_PRESET
    }

    /** 将增益夹取到给定范围；范围颠倒时自动交换上下界。 */
    fun clampBandLevel(
        level: Short,
        min: Short = MIN_GAIN_DB,
        max: Short = MAX_GAIN_DB,
    ): Short {
        if (min > max) return max
        return level.coerceIn(min, max)
    }

    /** 校验频段增益列表：必须为 5 段且全部落在 -15..+15 dB。 */
    fun isValidBandValues(values: List<Short>?): Boolean = values != null &&
        values.size == BAND_COUNT &&
        values.all { it >= MIN_GAIN_DB && it <= MAX_GAIN_DB }

    /** 归一化频段增益：长度非法时回退给定预设的固定表，否则逐段夹取到默认范围。 */
    fun normalizeValues(preset: EqualizerPreset, values: List<Short>?): List<Short> {
        if (values == null || values.size != BAND_COUNT) return valuesFor(preset)
        return values.map { clampBandLevel(it) }
    }

    /** 以 +4 dB / 0 dB / -2 dB 格式展示增益。 */
    fun formatGain(level: Short): String = if (level > 0) "+$level dB" else "$level dB"

    /** 将 5 段预设按比例映射到设备实际段数；bandCount ≤ 0 返回空列表。 */
    fun mapValuesToBandCount(values: List<Short>, bandCount: Int): List<Short> {
        if (bandCount <= 0 || values.isEmpty()) return emptyList()
        val lastIndex = values.lastIndex
        if (bandCount == 1) return listOf(values.first())
        if (bandCount == values.size) return values.toList()
        return List(bandCount) { index ->
            val sourceIndex = (index.toDouble() * lastIndex / (bandCount - 1))
                .roundToInt()
                .coerceIn(0, lastIndex)
            values[sourceIndex]
        }
    }

    /** 自定义调节的初始 5 段增益：全部为 0 dB（与 FLAT 一致）。 */
    fun resetCustom(): List<Int> = List(BAND_COUNT) { 0 }

    /** 归一化 Int 增益列表：null 或长度非法回退 5 段全 0，否则逐段夹取到 -15..+15 dB。 */
    fun normalizeBandValues(values: List<Int>?): List<Int> {
        if (values == null || values.size != BAND_COUNT) return resetCustom()
        return values.map(::clampGainInt)
    }

    /** 修改单段增益并返回新列表：长度非法回退 5 段全 0，index 越界返回归一化副本，其余段保持不变。 */
    fun updateBand(values: List<Int>, index: Int, newLevel: Int): List<Int> {
        val normalized = normalizeBandValues(values)
        if (index !in normalized.indices) return normalized
        return normalized.toMutableList().also { updated ->
            updated[index] = clampGainInt(newLevel)
        }
    }

    /** 手动调节后的归属预设：恰好等于某个可选预设表则归为该预设，否则 CUSTOM。 */
    fun assignedPresetAfterManualEdit(values: List<Int>): EqualizerPreset {
        if (values.size != BAND_COUNT) return EqualizerPreset.CUSTOM
        val normalized = values.map(::clampGainInt)
        return SELECTABLE_PRESETS.firstOrNull { preset ->
            valuesFor(preset).map { it.toInt() } == normalized
        } ?: EqualizerPreset.CUSTOM
    }

    /** 第 index 段频段标签（如 60 Hz / 3.6 kHz / 14 kHz）；越界返回空串。 */
    fun customLabel(index: Int): String = BAND_CENTER_FREQUENCIES_HZ.getOrNull(index)?.let(::frequencyLabel).orEmpty()

    /** 以 60 Hz / 3.6 kHz / 14 kHz 格式展示频率。 */
    fun frequencyLabel(frequencyHz: Int): String {
        if (frequencyHz < 1000) return "$frequencyHz Hz"
        val kilohertz = frequencyHz / 1000
        val tenths = (frequencyHz % 1000) / 100
        return if (tenths == 0) "$kilohertz kHz" else "$kilohertz.$tenths kHz"
    }

    private fun clampGainInt(level: Int): Int = level.coerceIn(MIN_GAIN_DB.toInt(), MAX_GAIN_DB.toInt())
}
