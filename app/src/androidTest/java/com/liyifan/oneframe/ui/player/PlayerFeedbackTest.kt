/*
[INPUT]: 依赖 java.lang.reflect.Proxy；依赖 Compose UI Test（createComposeRule、performTouchInput、waitUntil、click/down/up/onRoot、onNodeWithText/onAllNodesWithText、assertIsDisplayed/assertDoesNotExist）、OneFrameTheme、ui.components.PlayerGestureLayer/rememberPlayerGestureLayerState、ui.player.gesture（PlayerGestureConfig、PlayerGestureEffect）、同包 PlayerTemporarySpeedHud/StepSeekPlaybackController、Media3 Player；依赖 InstrumentationRegistry 与 JUnit4 断言
[OUTPUT]: 导出 PlayerFeedbackTest（长按显示 2.0× 临时倍速 HUD 松手隐藏、逐秒位移进入暂停播放且松手恢复、进入前已暂停则松手保持暂停 3 个集成仪器测试）
[POS]: androidTest 的播放器手势反馈集成测试。组合真实手势翻译层、临时倍速 HUD 与逐秒位移播放控制器，验证长按临时倍速视觉反馈和逐秒位移暂停/恢复播放语义。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.media3.common.Player
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.ui.components.PlayerGestureLayer
import com.liyifan.oneframe.ui.components.rememberPlayerGestureLayerState
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureConfig
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureEffect
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

private const val TEMPORARY_SPEED_TEXT: String = "2.0\u00D7"
private const val WAIT_TIMEOUT_MS: Long = 3_000L

class PlayerFeedbackTest {
    @get:Rule
    val composeRule = createComposeRule()

    private class FakePlaybackPlayer {
        @Volatile
        var playWhenReady: Boolean = true

        @Volatile
        var isPlaying: Boolean = true

        val calls = CopyOnWriteArrayList<String>()

        val player: Player = java.lang.reflect.Proxy.newProxyInstance(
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
                "toString" -> "FakePlaybackPlayer"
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

    private fun leftPoint(): Offset {
        val size = composeRule.onRoot().fetchSemanticsNode().size
        return Offset(size.width * 0.15f, size.height / 2f)
    }

    @Test
    fun long_press_shows_temporary_speed_hud_then_hides_on_release() {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                val layerState = rememberPlayerGestureLayerState()
                val gestureState = layerState.state.value
                Box(modifier = Modifier.fillMaxSize()) {
                    PlayerGestureLayer(
                        config = PlayerGestureConfig(),
                        state = layerState,
                        onEffect = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                    PlayerTemporarySpeedHud(
                        visible = gestureState.temporarySpeed != null,
                        speed = gestureState.temporarySpeed ?: 1f,
                    )
                }
            }
        }
        composeRule.onNodeWithText(TEMPORARY_SPEED_TEXT).assertDoesNotExist()
        composeRule.onRoot().performTouchInput { down(center) }
        composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MS) {
            composeRule.onAllNodesWithText(TEMPORARY_SPEED_TEXT)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeRule.onNodeWithText(TEMPORARY_SPEED_TEXT).assertIsDisplayed()

        composeRule.onRoot().performTouchInput { up() }
        composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MS) {
            composeRule.onAllNodesWithText(TEMPORARY_SPEED_TEXT)
                .fetchSemanticsNodes()
                .isEmpty()
        }
        composeRule.onNodeWithText(TEMPORARY_SPEED_TEXT).assertDoesNotExist()
    }

    @Test
    fun step_seek_pauses_playback_on_enter_and_resumes_on_release() {
        val fake = FakePlaybackPlayer()
        val controller = StepSeekPlaybackController(fake.player)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                val layerState = rememberPlayerGestureLayerState()
                val currentController = remember { controller }
                Box(modifier = Modifier.fillMaxSize()) {
                    PlayerGestureLayer(
                        config = PlayerGestureConfig(),
                        state = layerState,
                        onEffect = { effect ->
                            when (effect) {
                                PlayerGestureEffect.StepSeekEnter -> currentController.onStepSeekEnter()
                                PlayerGestureEffect.StepSeekExit -> currentController.onStepSeekExit()
                                else -> Unit
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        val left = leftPoint()
        composeRule.onRoot().performTouchInput {
            click(left)
            down(left)
        }
        composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MS) { fake.calls.contains("pause") }
        composeRule.waitForIdle()
        assertFalse("逐秒位移进入后播放器已暂停", fake.playWhenReady)
        assertTrue("进入前在播放，退出时应恢复播放", controller.isResumePending)

        composeRule.onRoot().performTouchInput { up() }
        composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MS) { fake.calls.contains("play") }
        composeRule.waitForIdle()
        assertTrue("松手后播放器恢复播放", fake.playWhenReady)
        assertFalse("恢复后待恢复标记应清除", controller.isResumePending)
    }

    @Test
    fun step_seek_keeps_paused_playback_paused_on_release() {
        val fake = FakePlaybackPlayer().apply {
            playWhenReady = false
            isPlaying = false
        }
        val controller = StepSeekPlaybackController(fake.player)
        val effects = CopyOnWriteArrayList<PlayerGestureEffect>()
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                val layerState = rememberPlayerGestureLayerState()
                val currentController = remember { controller }
                Box(modifier = Modifier.fillMaxSize()) {
                    PlayerGestureLayer(
                        config = PlayerGestureConfig(),
                        state = layerState,
                        onEffect = { effect ->
                            effects += effect
                            when (effect) {
                                PlayerGestureEffect.StepSeekEnter -> currentController.onStepSeekEnter()
                                PlayerGestureEffect.StepSeekExit -> currentController.onStepSeekExit()
                                else -> Unit
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        val left = leftPoint()
        composeRule.onRoot().performTouchInput {
            click(left)
            down(left)
        }
        composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MS) {
            effects.contains(PlayerGestureEffect.StepSeekEnter)
        }
        composeRule.waitForIdle()
        assertFalse(fake.playWhenReady)
        assertEquals(0, fake.calls.count { it == "pause" })
        composeRule.onRoot().performTouchInput { up() }
        composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MS) {
            effects.contains(PlayerGestureEffect.StepSeekExit)
        }
        composeRule.waitForIdle()
        assertEquals(0, fake.calls.count { it == "play" })
        assertFalse(fake.playWhenReady)
    }
}
