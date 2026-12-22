/*
[INPUT]: 依赖 JUnit 4；依赖 Compose animation（EnterTransition、ExitTransition）与 ui.theme.Motion；依赖 ui.navigation（RootTab、Routes、AppTopBarObstruction、PageTransitions、deepLinkErrorMessageRes）与 R.string 深链错误资源
[OUTPUT]: 导出 NavigationTransitionsAndRoutesTest（四个一级页签路由与唯一标签图标、AppTopBarObstruction 快照状态读写与复位、PageTransitions 普通位移转场与页签纯淡入淡出转场均非空且互不相同、无效深链目标失效与格式错误资源区分，4 个用例）
[POS]: test/ui/navigation 的导航纯规则与转场规格单测。锁定一级页签与 Routes 常量映射、顶栏遮挡高度状态默认值与可写性、PageTransitions 使用 Motion 弹簧预设组合进出转场，以及 deepLinkErrorMessageRes 对失效目标与格式错误的区分。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.theme.Motion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class NavigationTransitionsAndRoutesTest {
    @Test
    fun root_tab_entries_map_to_root_routes_with_unique_labels_and_icons() {
        val tabs = RootTab.entries
        assertEquals(4, tabs.size)
        assertEquals(
            listOf(Routes.HOME, Routes.HISTORY, Routes.FAVORITES, Routes.SETTINGS),
            tabs.map { it.route },
        )
        assertEquals(4, tabs.map { it.labelRes }.toSet().size)
        assertEquals(4, tabs.map { it.icon }.toSet().size)
    }

    @Test
    fun app_top_bar_obstruction_exposes_writable_snapshot_state() {
        try {
            assertEquals(0f, AppTopBarObstruction.extraHeightDp, 0f)
            AppTopBarObstruction.extraHeightDp = 56f
            assertEquals(56f, AppTopBarObstruction.extraHeightDp, 0f)
        } finally {
            AppTopBarObstruction.extraHeightDp = 0f
        }
        assertEquals(0f, AppTopBarObstruction.extraHeightDp, 0f)
    }

    @Test
    fun page_transitions_compose_non_empty_enter_and_exit_transitions() {
        val transitions = PageTransitions(
            enterOffsetPx = 8,
            exitOffsetPx = 4,
            enterSpec = Motion.Enter.spec,
            exitSpec = Motion.Exit.spec,
        )

        val enter = transitions.enterPageTransition()
        val exit = transitions.exitPageTransition()

        assertNotEquals(EnterTransition.None, enter)
        assertNotEquals(ExitTransition.None, exit)
        assertNotEquals(EnterTransition.None, transitions.enterRootTabTransition())
        assertNotEquals(ExitTransition.None, transitions.exitRootTabTransition())
        assertNotEquals(enter, transitions.enterRootTabTransition())
        assertNotEquals(exit, transitions.exitRootTabTransition())
    }

    @Test
    fun invalid_deep_link_messages_distinguish_stale_target_from_malformed_format() {
        assertEquals(
            R.string.home_deep_link_invalid_target,
            deepLinkErrorMessageRes("oneframe://player/not-a-number"),
        )
        assertEquals(
            R.string.home_deep_link_invalid_target,
            deepLinkErrorMessageRes("oneframe://folder/"),
        )
        assertEquals(
            R.string.home_deep_link_invalid_format,
            deepLinkErrorMessageRes("https://example.com/watch"),
        )
        assertEquals(
            R.string.home_deep_link_invalid_format,
            deepLinkErrorMessageRes("oneframe://unknown/1"),
        )
    }
}
