/*
[INPUT]: 依赖 JUnit 4；依赖 ui.navigation（Routes、PageTransitions、mediaSharedContainerKey、shouldShareMediaContainer、shouldHideSharedContainerOverlays、shouldHidePlayerChromeDuringSharedTransition）与 ui.theme.Motion
[OUTPUT]: 导出 MediaSharedTransitionPolicyTest（共享容器 key 唯一性与库内媒体准入、转场期间叠加层与离场控件隐藏规则、播放页起止路由只淡入淡出与其余路由保持位移转场，3 个用例）
[POS]: test/ui/navigation 的共享容器转场与路由转场规格单测。锁定同一 mediaId 的共享容器 key 稳定、非正 mediaId 不参与转场且转场进行中隐藏共享容器叠加层、播放页离场隐藏控件层，以及播放页 ↔ 任意页面仅淡入淡出、普通路由仍用 Motion.Enter/Exit 位移转场。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.navigation

import com.liyifan.oneframe.ui.theme.Motion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaSharedTransitionPolicyTest {
    @Test
    fun shared_container_key_is_stable_per_media_and_rejects_non_library_ids() {
        assertEquals(mediaSharedContainerKey(42L), mediaSharedContainerKey(42L))
        assertNotEquals(mediaSharedContainerKey(42L), mediaSharedContainerKey(43L))
        assertTrue(mediaSharedContainerKey(42L).startsWith(MEDIA_SHARED_CONTAINER_KEY_PREFIX))
        assertTrue(shouldShareMediaContainer(1L))
        assertFalse(shouldShareMediaContainer(0L))
        assertFalse(shouldShareMediaContainer(-1L))
        assertFalse(shouldShareMediaContainer(Long.MIN_VALUE))
    }

    @Test
    fun overlays_and_leaving_player_chrome_hide_only_during_shared_transition() {
        assertTrue(shouldHideSharedContainerOverlays(42L, transitionActive = true))
        assertFalse(shouldHideSharedContainerOverlays(42L, transitionActive = false))
        assertFalse(shouldHideSharedContainerOverlays(null, transitionActive = true))
        assertFalse(shouldHideSharedContainerOverlays(-1L, transitionActive = true))
        assertTrue(shouldHidePlayerChromeDuringSharedTransition(transitionActive = true, routeLeaving = true))
        assertFalse(shouldHidePlayerChromeDuringSharedTransition(transitionActive = false, routeLeaving = true))
        assertFalse(shouldHidePlayerChromeDuringSharedTransition(transitionActive = true, routeLeaving = false))
    }

    @Test
    fun player_route_pairs_fade_without_slide_while_other_routes_keep_motion() {
        val transitions = PageTransitions(
            enterOffsetPx = 16,
            exitOffsetPx = 8,
            enterSpec = Motion.Enter.spec,
            exitSpec = Motion.Exit.spec,
        )
        assertTrue(transitions.isPlayerRoutePair(Routes.HOME, Routes.PLAYER))
        assertTrue(transitions.isPlayerRoutePair(Routes.PLAYER, Routes.FOLDER))
        assertTrue(transitions.isPlayerRoutePair(Routes.FOLDER, Routes.PLAYER))
        assertTrue(transitions.isPlayerRoutePair(Routes.PLAYER, Routes.HOME))
        assertFalse(transitions.isPlayerRoutePair(Routes.FOLDER, Routes.SEARCH))
        assertFalse(transitions.isPlayerRoutePair(Routes.SEARCH, Routes.PLAYBACK_HISTORY))
        assertFalse(transitions.isPlayerRoutePair(null, Routes.FOLDER))
        assertNotEquals(transitions.enterRootTabTransition(), transitions.enterPageTransition())
        assertNotEquals(transitions.exitRootTabTransition(), transitions.exitPageTransition())
        val pageEnter = transitions.enterPageTransition()
        val pageExit = transitions.exitPageTransition()
        assertNotEquals(
            pageEnter,
            transitions.enterRouteTransition(Routes.HOME, Routes.PLAYER, pageEnter),
        )
        assertNotEquals(
            pageExit,
            transitions.exitRouteTransition(Routes.PLAYER, Routes.FOLDER, pageExit),
        )
        assertEquals(
            pageEnter,
            transitions.enterRouteTransition(Routes.FOLDER, Routes.SEARCH, pageEnter),
        )
        assertEquals(
            pageExit,
            transitions.exitRouteTransition(Routes.SEARCH, Routes.PLAYBACK_HISTORY, pageExit),
        )
    }
}
