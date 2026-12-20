/*
[INPUT]: 依赖 ui.theme 的 AppIcons；依赖同包 Routes；依赖 R.string 的 home_nav_* 文案
[OUTPUT]: 导出 RootTab 枚举（route、labelRes、icon）
[POS]: ui/navigation 的一级页签定义。RootTabShell 用它渲染常驻导航条，AppNavHost 用它切换页签
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
*/

package com.liyifan.oneframe.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.theme.AppIcons

/** 一级页签。四个页签根页面共用导航条，页签之间切换不产生返回键。 */
enum class RootTab(
    val route: String,
    @param:StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    LIBRARY(Routes.HOME, R.string.home_nav_library, AppIcons.Library),
    HISTORY(Routes.HISTORY, R.string.home_nav_history, AppIcons.History),
    FAVORITES(Routes.FAVORITES, R.string.home_nav_favorites, AppIcons.StarBorder),
    SETTINGS(Routes.SETTINGS, R.string.home_nav_settings, AppIcons.Settings),
}
