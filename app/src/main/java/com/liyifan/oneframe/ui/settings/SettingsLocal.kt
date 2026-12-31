/*
[INPUT]: 依赖 androidx.compose.runtime.staticCompositionLocalOf；依赖 data.AppSettingsRepository、data.MediaRepository 与 BuildConfig.VERSION_NAME
[OUTPUT]: 导出 LocalAppSettingsRepository、LocalMediaRepository 与 LocalSettingsVersionName（CompositionLocal，默认 BuildConfig.VERSION_NAME 供截图测试固定概览版本号）
[POS]: ui/settings 的依赖注入点。MainActivity 注入 AppContainer.settingsRepository 与 AppContainer.repository；设置页通过它们读写设置与媒体库备份。LocalMediaRepository 默认 null，未注入时设置页仍渲染但禁用媒体库备份按钮（仪器测试不注入也可挂载）。LocalSettingsVersionName 默认 BuildConfig.VERSION_NAME，设置概览入口摘要读取它显示版本号，截图测试可提供 SCREENSHOT_CURRENT_VERSION_NAME。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import androidx.compose.runtime.staticCompositionLocalOf
import com.liyifan.oneframe.BuildConfig
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.data.MediaRepository

val LocalAppSettingsRepository = staticCompositionLocalOf<AppSettingsRepository> {
    error("LocalAppSettingsRepository 未提供：请在 MainActivity 注入 AppContainer.settingsRepository")
}

val LocalMediaRepository = staticCompositionLocalOf<MediaRepository?> { null }

val LocalSettingsVersionName = staticCompositionLocalOf { BuildConfig.VERSION_NAME }
