/*
[INPUT]: 依赖 JUnit 4；依赖主源码 domain（AppAppearance、AppThemeMode、AppAccentId、AppAppearancePolicy、LegacyThemeId）
[OUTPUT]: 导出 AppAppearancePolicyTest（默认外观与存储键契约、SYSTEM 解析永不进入 BLACK、模式与强调色解析及非法值回退、旧九套主题 9 × 2 迁移表、未知或缺失旧键回退锌白石墨，6 个用例）
[POS]: test/domain 的外观模型与旧主题迁移唯一入口单测。锁定四档模式 × 三强调色契约、新存储键与旧键迁移映射，供仓库读取、启动主题、备份与设计色板测试共同依赖。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppAppearancePolicyTest {
    private val expectedLegacyAccent: Map<LegacyThemeId, AppAccentId> = mapOf(
        LegacyThemeId.ZINC_LIGHT to AppAccentId.AMBER,
        LegacyThemeId.ZINC_DARK to AppAccentId.AMBER,
        LegacyThemeId.PAPER_CINNABAR to AppAccentId.BERRY,
        LegacyThemeId.INK_GILT to AppAccentId.AMBER,
        LegacyThemeId.PINE_PERSIMMON to AppAccentId.AMBER,
        LegacyThemeId.MOON_BAMBOO to AppAccentId.MOSS,
        LegacyThemeId.ROSE_PLUM to AppAccentId.BERRY,
        LegacyThemeId.NIGHT_BERRY to AppAccentId.BERRY,
        LegacyThemeId.AMOLED_BLACK to AppAccentId.AMBER,
    )

    private val expectedLegacyMode: Map<LegacyThemeId, AppThemeMode> = mapOf(
        LegacyThemeId.ZINC_LIGHT to AppThemeMode.LIGHT,
        LegacyThemeId.ZINC_DARK to AppThemeMode.DARK,
        LegacyThemeId.PAPER_CINNABAR to AppThemeMode.LIGHT,
        LegacyThemeId.INK_GILT to AppThemeMode.DARK,
        LegacyThemeId.PINE_PERSIMMON to AppThemeMode.DARK,
        LegacyThemeId.MOON_BAMBOO to AppThemeMode.LIGHT,
        LegacyThemeId.ROSE_PLUM to AppThemeMode.LIGHT,
        LegacyThemeId.NIGHT_BERRY to AppThemeMode.DARK,
        LegacyThemeId.AMOLED_BLACK to AppThemeMode.BLACK,
    )

    @Test
    fun defaults_and_storage_keys_match_contract() {
        assertEquals(AppAppearance(AppThemeMode.LIGHT, AppAccentId.AMBER), AppAppearance())
        assertEquals(AppAppearance(AppThemeMode.LIGHT, AppAccentId.AMBER), AppAppearancePolicy.DEFAULT_APPEARANCE)
        assertEquals("theme_mode", AppAppearancePolicy.KEY_THEME_MODE)
        assertEquals("accent", AppAppearancePolicy.KEY_ACCENT)
        assertEquals("theme_id", AppAppearancePolicy.KEY_LEGACY_THEME_ID)
        assertEquals("follow_system_theme", AppAppearancePolicy.KEY_LEGACY_FOLLOW_SYSTEM_THEME)
        assertEquals(
            mapOf(
                AppThemeMode.SYSTEM to "system",
                AppThemeMode.LIGHT to "light",
                AppThemeMode.DARK to "dark",
                AppThemeMode.BLACK to "black",
            ),
            AppThemeMode.entries.associateWith { it.storageKey },
        )
        assertEquals(
            mapOf(
                AppAccentId.AMBER to "amber",
                AppAccentId.MOSS to "moss",
                AppAccentId.BERRY to "berry",
            ),
            AppAccentId.entries.associateWith { it.storageKey },
        )
        assertEquals(4, AppThemeMode.entries.size)
        assertEquals(3, AppAccentId.entries.size)
    }

    @Test
    fun system_mode_resolves_to_light_or_dark_and_never_black() {
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.SYSTEM.resolve(systemDark = false))
        assertEquals(AppThemeMode.DARK, AppThemeMode.SYSTEM.resolve(systemDark = true))
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.LIGHT.resolve(systemDark = false))
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.LIGHT.resolve(systemDark = true))
        assertEquals(AppThemeMode.DARK, AppThemeMode.DARK.resolve(systemDark = false))
        assertEquals(AppThemeMode.DARK, AppThemeMode.DARK.resolve(systemDark = true))
        assertEquals(AppThemeMode.BLACK, AppThemeMode.BLACK.resolve(systemDark = false))
        assertEquals(AppThemeMode.BLACK, AppThemeMode.BLACK.resolve(systemDark = true))
    }

    @Test
    fun resolve_never_returns_black_for_system_or_fixed_modes() {
        AppThemeMode.entries.forEach { mode ->
            listOf(false, true).forEach { systemDark ->
                val resolved = mode.resolve(systemDark)
                if (mode == AppThemeMode.SYSTEM) {
                    assertNotEquals("SYSTEM 永不解析为 BLACK", AppThemeMode.BLACK, resolved)
                    assertTrue("SYSTEM 只解析为 LIGHT 或 DARK", resolved == AppThemeMode.LIGHT || resolved == AppThemeMode.DARK)
                }
                if (mode != AppThemeMode.BLACK) {
                    assertNotEquals("$mode 不得解析为 BLACK", AppThemeMode.BLACK, resolved)
                }
            }
        }
    }

    @Test
    fun parse_mode_and_accent_accept_storage_keys_and_fall_back_to_defaults() {
        assertEquals(AppThemeMode.SYSTEM, AppAppearancePolicy.parseMode("system"))
        assertEquals(AppThemeMode.LIGHT, AppAppearancePolicy.parseMode("light"))
        assertEquals(AppThemeMode.DARK, AppAppearancePolicy.parseMode("dark"))
        assertEquals(AppThemeMode.BLACK, AppAppearancePolicy.parseMode("black"))
        assertEquals(AppAccentId.AMBER, AppAppearancePolicy.parseAccent("amber"))
        assertEquals(AppAccentId.MOSS, AppAppearancePolicy.parseAccent("moss"))
        assertEquals(AppAccentId.BERRY, AppAppearancePolicy.parseAccent("berry"))

        listOf(null, "", "unknown", "SYSTEM", "DARK", "amoled_black").forEach { raw ->
            assertEquals("非法模式 $raw 回退 LIGHT", AppThemeMode.LIGHT, AppAppearancePolicy.parseMode(raw))
        }
        listOf(null, "", "unknown", "AMBER", "paper_cinnabar", "purple").forEach { raw ->
            assertEquals("非法强调色 $raw 回退 AMBER", AppAccentId.AMBER, AppAppearancePolicy.parseAccent(raw))
        }
    }

    @Test
    fun migrate_legacy_maps_all_nine_themes_with_and_without_follow_system() {
        assertEquals(9, LegacyThemeId.entries.size)
        assertEquals(9, expectedLegacyMode.size)
        assertEquals(9, expectedLegacyAccent.size)
        assertEquals(
            "旧主题存储键必须互不重复",
            LegacyThemeId.entries.size,
            LegacyThemeId.entries.map { it.storageKey }.toSet().size,
        )
        LegacyThemeId.entries.forEach { legacy ->
            val accent = expectedLegacyAccent.getValue(legacy)
            val baseMode = expectedLegacyMode.getValue(legacy)
            assertEquals(
                "固定模式迁移 ${legacy.storageKey}",
                AppAppearance(mode = baseMode, accent = accent),
                AppAppearancePolicy.migrateLegacy(
                    themeIdKey = legacy.storageKey,
                    followSystemTheme = false,
                ),
            )
            assertEquals(
                "跟随系统迁移 ${legacy.storageKey}",
                AppAppearance(mode = AppThemeMode.SYSTEM, accent = accent),
                AppAppearancePolicy.migrateLegacy(
                    themeIdKey = legacy.storageKey,
                    followSystemTheme = true,
                ),
            )
            assertEquals(
                "LegacyThemeId.toAppearance 与策略结果一致",
                legacy.toAppearance(followSystemTheme = false),
                AppAppearancePolicy.migrateLegacy(legacy.storageKey, followSystemTheme = false),
            )
            assertEquals(
                "LegacyThemeId.toAppearance 跟随系统与策略结果一致",
                legacy.toAppearance(followSystemTheme = true),
                AppAppearancePolicy.migrateLegacy(legacy.storageKey, followSystemTheme = true),
            )
        }
        assertEquals(
            "AMOLED_BLACK 固定模式保持 BLACK + AMBER",
            AppAppearance(AppThemeMode.BLACK, AppAccentId.AMBER),
            AppAppearancePolicy.migrateLegacy(LegacyThemeId.AMOLED_BLACK.storageKey, followSystemTheme = false),
        )
    }

    @Test
    fun migrate_legacy_falls_back_to_zinc_light_for_unknown_or_missing_keys() {
        listOf(null, "", "unknown", "legacy_blue", "blue").forEach { raw ->
            assertEquals(
                "未知旧键 $raw 固定模式按旧默认锌白石墨迁移",
                AppAppearance(AppThemeMode.LIGHT, AppAccentId.AMBER),
                AppAppearancePolicy.migrateLegacy(themeIdKey = raw, followSystemTheme = false),
            )
            assertEquals(
                "未知旧键 $raw 跟随系统只改模式不改默认强调色",
                AppAppearance(AppThemeMode.SYSTEM, AppAccentId.AMBER),
                AppAppearancePolicy.migrateLegacy(themeIdKey = raw, followSystemTheme = true),
            )
        }
    }
}
