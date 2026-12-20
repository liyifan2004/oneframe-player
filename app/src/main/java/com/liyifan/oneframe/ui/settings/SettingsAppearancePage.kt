/*
[INPUT]: 依赖 foundation.layout.Box、foundation.lazy.LazyListScope、ui.Modifier 与同包 SettingsScreenState、SettingsActions、SettingsPageFocus、settingsPageFocusTarget、SettingsPage、SettingsCard、AppearancePreviewCard、AppearanceModeSection、AccentColorSection、FontScaleSection、AppIconStyleSection
[OUTPUT]: 导出 LazyListScope.settingsAppearanceItems 外观页 Lazy 列表渲染函数
[POS]: ui/settings 的外观页渲染层。按当前模式与强调色预览卡、四档模式单选卡、三张强调色色卡、字体倍率与应用图标样式顺序声明 Lazy item；模式与强调色各自只改写 AppAppearance 对应字段，互不联动；模式与强调色区块分别经 onAppearanceChange 写回设置仓库，不持有页面状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.Modifier

internal fun LazyListScope.settingsAppearanceItems(
    state: SettingsScreenState,
    actions: SettingsActions,
    focus: SettingsPageFocus,
) {
    val settings = state.settings
    val appearance = settings.appearance
    item(key = "appearance-preview", contentType = "settings-appearance-preview") {
        SettingsCard {
            AppearancePreviewCard(
                appearance = appearance,
                systemDark = state.systemDark,
            )
        }
    }
    item(key = "appearance-mode", contentType = "settings-options-card") {
        Box(
            modifier = Modifier.settingsPageFocusTarget(SettingsPage.APPEARANCE, focus),
        ) {
            SettingsCard {
                AppearanceModeSection(
                    selectedMode = appearance.mode,
                    onModeSelect = { mode ->
                        if (mode != appearance.mode) {
                            actions.onAppearanceChange(appearance.copy(mode = mode))
                        }
                    },
                )
            }
        }
    }
    item(key = "appearance-accent", contentType = "settings-options-card") {
        SettingsCard {
            AccentColorSection(
                selectedAccent = appearance.accent,
                mode = appearance.mode,
                systemDark = state.systemDark,
                onAccentSelect = { accent ->
                    if (accent != appearance.accent) {
                        actions.onAppearanceChange(appearance.copy(accent = accent))
                    }
                },
            )
        }
    }
    item(key = "font-scale", contentType = "settings-options-card") {
        SettingsCard {
            FontScaleSection(
                selectedScale = settings.fontScale,
                onFontScaleSelect = actions.onFontScaleSelect,
            )
        }
    }
    item(key = "app-icon", contentType = "settings-options-card") {
        SettingsCard {
            AppIconStyleSection(
                selectedStyle = settings.appIconStyle,
                onSelect = actions.onAppIconStyleSelect,
                applying = state.appIconApplying,
            )
        }
    }
}
