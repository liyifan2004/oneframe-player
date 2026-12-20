/*
[INPUT]: 依赖 JUnit 4；依赖主源码 domain（AppAppearance、AppThemeMode、AppAccentId、StartupThemePolicy）
[OUTPUT]: 导出 StartupThemePolicyTest（固定模式原样保留、跟随系统按系统明暗解析为 LIGHT/DARK 且强调色不变、SYSTEM 永不解析为 BLACK、全模式与强调色组合矩阵，3 个用例）
[POS]: test/domain 的启动主题纯规则测试。锁定 MainActivity 冷启动与配置重建按 AppAppearance 解析启动期生效外观，与设置页外观行为一致。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class StartupThemePolicyTest {
    @Test
    fun fixed_modes_apply_directly_and_ignore_system_darkness() {
        AppAccentId.entries.forEach { accent ->
            listOf(AppThemeMode.LIGHT, AppThemeMode.DARK, AppThemeMode.BLACK).forEach { mode ->
                val appearance = AppAppearance(mode = mode, accent = accent)
                listOf(false, true).forEach { systemDark ->
                    assertEquals(
                        "$mode/$accent 固定模式不随 systemDark=$systemDark 改变",
                        appearance,
                        StartupThemePolicy.resolve(appearance, systemDark = systemDark),
                    )
                }
            }
        }
    }

    @Test
    fun system_mode_resolves_by_system_darkness_and_keeps_accent() {
        AppAccentId.entries.forEach { accent ->
            val systemAppearance = AppAppearance(mode = AppThemeMode.SYSTEM, accent = accent)
            assertEquals(
                "SYSTEM 浅色环境解析为 LIGHT 并保留强调色",
                AppAppearance(mode = AppThemeMode.LIGHT, accent = accent),
                StartupThemePolicy.resolve(systemAppearance, systemDark = false),
            )
            assertEquals(
                "SYSTEM 深色环境解析为 DARK 并保留强调色",
                AppAppearance(mode = AppThemeMode.DARK, accent = accent),
                StartupThemePolicy.resolve(systemAppearance, systemDark = true),
            )
            assertNotEquals(
                "SYSTEM 永不解析为 BLACK",
                AppAppearance(mode = AppThemeMode.BLACK, accent = accent),
                StartupThemePolicy.resolve(systemAppearance, systemDark = true),
            )
        }
    }

    @Test
    fun resolve_never_returns_system_mode() {
        AppThemeMode.entries.forEach { mode ->
            AppAccentId.entries.forEach { accent ->
                listOf(false, true).forEach { systemDark ->
                    val resolved = StartupThemePolicy.resolve(AppAppearance(mode, accent), systemDark)
                    assertNotEquals(
                        "$mode/$accent systemDark=$systemDark 解析结果不得仍为 SYSTEM",
                        AppThemeMode.SYSTEM,
                        resolved.mode,
                    )
                    assertEquals("强调色解析后不变", accent, resolved.accent)
                }
            }
        }
    }
}
