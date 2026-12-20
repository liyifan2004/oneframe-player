/*
[INPUT]: 依赖 java.lang.reflect.Proxy 生成 Media3 Player 替身；依赖 JUnit 4；依赖主源码 ui.player.StepSeekPlaybackController
[OUTPUT]: 导出 StepSeekPlaybackControllerTest（播放中进入暂停并松手恢复、进入前已暂停保持暂停、缓冲中 playWhenReady 仍暂停并恢复、未进入或多调用的幂等退出 4 个用例）
[POS]: test/ui/player 的逐秒位移播放控制器单元测试。用内存 Player 替身验证 StepSeekEnter / StepSeekExit 对 pause/play 的调用与恢复标记清理，不依赖 Media3 运行时。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class StepSeekPlaybackControllerTest {
    private class FakePlayer(
        initialPlayWhenReady: Boolean,
        initialIsPlaying: Boolean,
    ) {
        var playWhenReady: Boolean = initialPlayWhenReady
        var isPlaying: Boolean = initialIsPlaying
        val calls = mutableListOf<String>()

        val player: Player = Proxy.newProxyInstance(
            Player::class.java.classLoader,
            arrayOf(Player::class.java),
        ) { proxy, method, args ->
            when (method.name) {
                "getPlayWhenReady" -> playWhenReady
                "isPlaying" -> isPlaying
                "pause" -> {
                    calls += "pause"
                    playWhenReady = false
                    isPlaying = false
                    Unit
                }

                "play" -> {
                    calls += "play"
                    playWhenReady = true
                    isPlaying = true
                    Unit
                }

                "equals" -> proxy === args?.getOrNull(0)
                "hashCode" -> System.identityHashCode(proxy)
                "toString" -> "FakePlayer"
                else -> defaultValue(method.returnType)
            }
        } as Player

        private fun defaultValue(type: Class<*>): Any? = when (type) {
            Boolean::class.javaPrimitiveType -> false
            Int::class.javaPrimitiveType -> 0
            Long::class.javaPrimitiveType -> 0L
            Float::class.javaPrimitiveType -> 0f
            Double::class.javaPrimitiveType -> 0.0
            else -> null
        }
    }

    @Test
    fun playing_playback_pauses_on_enter_and_resumes_on_exit() {
        val fake = FakePlayer(initialPlayWhenReady = true, initialIsPlaying = true)
        val controller = StepSeekPlaybackController(fake.player)
        assertFalse(controller.isResumePending)

        controller.onStepSeekEnter()
        assertEquals(listOf("pause"), fake.calls)
        assertTrue(controller.isResumePending)
        assertFalse(fake.playWhenReady)

        controller.onStepSeekExit()
        assertEquals(listOf("pause", "play"), fake.calls)
        assertFalse(controller.isResumePending)
        assertTrue(fake.playWhenReady)
    }

    @Test
    fun paused_playback_stays_paused_on_enter_and_exit() {
        val fake = FakePlayer(initialPlayWhenReady = false, initialIsPlaying = false)
        val controller = StepSeekPlaybackController(fake.player)

        controller.onStepSeekEnter()
        assertTrue(fake.calls.isEmpty())
        assertFalse(controller.isResumePending)

        controller.onStepSeekExit()
        assertTrue(fake.calls.isEmpty())
        assertFalse(fake.playWhenReady)
    }

    @Test
    fun buffering_with_play_when_ready_pauses_and_resumes() {
        val fake = FakePlayer(initialPlayWhenReady = true, initialIsPlaying = false)
        val controller = StepSeekPlaybackController(fake.player)

        controller.onStepSeekEnter()
        assertEquals(listOf("pause"), fake.calls)
        assertTrue(controller.isResumePending)

        controller.onStepSeekExit()
        assertEquals(listOf("pause", "play"), fake.calls)
        assertFalse(controller.isResumePending)
    }

    @Test
    fun exit_without_enter_and_repeated_exit_do_not_call_player() {
        val fake = FakePlayer(initialPlayWhenReady = true, initialIsPlaying = true)
        val controller = StepSeekPlaybackController(fake.player)

        controller.onStepSeekExit()
        assertTrue(fake.calls.isEmpty())

        controller.onStepSeekEnter()
        controller.onStepSeekExit()
        controller.onStepSeekExit()
        assertEquals(listOf("pause", "play"), fake.calls)
        assertFalse(controller.isResumePending)
    }
}
