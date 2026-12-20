/*
[INPUT]: 仅依赖 Kotlin 标准库，无 Android 与同包模块依赖
[OUTPUT]: 导出 AppThemeMode（SYSTEM/LIGHT/DARK/BLACK，storageKey 与 resolve(systemDark)）、AppAccentId（AMBER/MOSS/BERRY，storageKey）、AppAppearance（mode + accent，默认 LIGHT + AMBER）、AppAppearancePolicy（KEY_THEME_MODE/KEY_ACCENT/KEY_LEGACY_THEME_ID/KEY_LEGACY_FOLLOW_SYSTEM_THEME、parseMode、parseAccent、migrateLegacy）与 LegacyThemeId（九套旧主题存储键到 AppAppearance 的只读映射）
[POS]: domain 层的主题外观模型与旧九套存储迁移唯一入口。ui.theme 色板工厂与 widget 取色共用 AppThemeMode/AppAccentId；AppSettings、SettingsCodec、AppSettingsRepository、AppSettingsBackup 与 StartupThemePolicy 经 AppAppearance 读写外观。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

/** 主题模式：跟随系统、浅色、深色、纯黑。SYSTEM 只解析为 LIGHT 或 DARK，永不解析为 BLACK。 */
enum class AppThemeMode(val storageKey: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark"),
    BLACK("black"),
    ;

    /** 将模式按系统明暗解析为具体模式：SYSTEM 映射 LIGHT 或 DARK，其余原样返回。 */
    fun resolve(systemDark: Boolean): AppThemeMode = when (this) {
        SYSTEM -> if (systemDark) DARK else LIGHT
        LIGHT, DARK, BLACK -> this
    }
}

/** 强调色：琥珀（默认）、墨绿、莓红。 */
enum class AppAccentId(val storageKey: String) {
    AMBER("amber"),
    MOSS("moss"),
    BERRY("berry"),
}

/** 应用外观：主题模式与强调色的组合。默认浅色 + 琥珀，与旧默认锌白石墨一致。 */
data class AppAppearance(
    val mode: AppThemeMode = AppThemeMode.LIGHT,
    val accent: AppAccentId = AppAccentId.AMBER,
)

/** 旧九套主题存储键到 AppAppearance 的只读迁移映射。 */
enum class LegacyThemeId(val storageKey: String) {
    ZINC_LIGHT("zinc_light"),
    ZINC_DARK("zinc_dark"),
    PAPER_CINNABAR("paper_cinnabar"),
    INK_GILT("ink_gilt"),
    PINE_PERSIMMON("pine_persimmon"),
    MOON_BAMBOO("moon_bamboo"),
    ROSE_PLUM("rose_plum"),
    NIGHT_BERRY("night_berry"),
    AMOLED_BLACK("amoled_black"),
    ;

    /** 旧主题迁移为新外观：跟随系统为 true 时模式取 SYSTEM，强调色始终取旧主题对应色相。 */
    fun toAppearance(followSystemTheme: Boolean): AppAppearance = AppAppearance(
        mode = if (followSystemTheme) AppThemeMode.SYSTEM else baseMode(),
        accent = baseAccent(),
    )

    private fun baseMode(): AppThemeMode = when (this) {
        ZINC_LIGHT, PAPER_CINNABAR, MOON_BAMBOO, ROSE_PLUM -> AppThemeMode.LIGHT
        ZINC_DARK, INK_GILT, PINE_PERSIMMON, NIGHT_BERRY -> AppThemeMode.DARK
        AMOLED_BLACK -> AppThemeMode.BLACK
    }

    private fun baseAccent(): AppAccentId = when (this) {
        ZINC_LIGHT, ZINC_DARK, INK_GILT, PINE_PERSIMMON, AMOLED_BLACK -> AppAccentId.AMBER
        MOON_BAMBOO -> AppAccentId.MOSS
        PAPER_CINNABAR, ROSE_PLUM, NIGHT_BERRY -> AppAccentId.BERRY
    }
}

object AppAppearancePolicy {
    const val KEY_THEME_MODE: String = "theme_mode"
    const val KEY_ACCENT: String = "accent"
    const val KEY_LEGACY_THEME_ID: String = "theme_id"
    const val KEY_LEGACY_FOLLOW_SYSTEM_THEME: String = "follow_system_theme"

    val DEFAULT_APPEARANCE: AppAppearance = AppAppearance()

    /** 解析模式存储键（system/light/dark/black）；null 与未知键回退默认 LIGHT。 */
    fun parseMode(raw: String?): AppThemeMode =
        AppThemeMode.entries.firstOrNull { it.storageKey == raw } ?: DEFAULT_APPEARANCE.mode

    /** 解析强调色存储键（amber/moss/berry）；null 与未知键回退默认 AMBER。 */
    fun parseAccent(raw: String?): AppAccentId =
        AppAccentId.entries.firstOrNull { it.storageKey == raw } ?: DEFAULT_APPEARANCE.accent

    /** 旧九套主题键与跟随系统开关迁移为新外观；未知或缺失主题键按旧默认 ZINC_LIGHT 迁移。 */
    fun migrateLegacy(themeIdKey: String?, followSystemTheme: Boolean): AppAppearance {
        val legacy = LegacyThemeId.entries.firstOrNull { it.storageKey == themeIdKey } ?: LegacyThemeId.ZINC_LIGHT
        return legacy.toAppearance(followSystemTheme)
    }
}
