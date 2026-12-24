/*
[INPUT]: 依赖 android.content（Context、ContextWrapper、SharedPreferences）、androidx.room.Room、androidx.test.platform.app.InstrumentationRegistry、androidx.test.ext.junit.runners.AndroidJUnit4、Compose（foundation.layout.Box/fillMaxSize、runtime.MutableState/mutableStateOf、Material3 无）、Compose UI Test（createComposeRule、onRoot、performTouchInput、click/down/up/cancel、waitUntil、waitForIdle、runOnIdle）、Media3 Player、data（MediaLibraryDatabase、MediaRepository、AppSettingsRepository、SubtitleAssociationStore、LyricsAssociationStore）、domain（EqualizerPreset、MediaType）、playback.PlaybackEngine、ui.player（PlayerGestureHost、PlayerScreenState、PlayerItemState、PlayerScreenActions、PlayerSleepTimerCoordinator、PlayerExternalSubtitleController、PlayerLyricsController、ExternalSubtitleMediaTarget、SharedPreferencesExternalSubtitleTransformStore、PlaybackSessionHolder、PlayerTrackUiState、PlayerUiState）、ui.player.gesture.PlayerGestureUiState、ui.theme.OneFrameTheme、ui.components.HapticFeedback、kotlinx.coroutines（CoroutineScope、Dispatchers、SupervisorJob、cancel）、java.lang.reflect.Proxy、java.util.concurrent.CopyOnWriteArrayList/atomic.AtomicReference
[OUTPUT]: 导出 PlayerGestureHostStepSeekTest（宿主层进入逐秒位移 UI 暂停且松手恢复、进入前已暂停保持暂停、取消/第二指/关闭逐秒位移开关/组合销毁四条退出路径恢复播放与 UI 播放态、按住期间 player.currentPosition 不前进 7 个仪器测试）
[POS]: androidTest/ui/player 的逐秒位移宿主接线集成测试。组合真实 PlayerGestureHost 与 PlayerGestureLayer、真实 PlayerScreenState/PlayerScreenActions 与假 Media3 Player 替身，验证 StepSeekEnter/StepSeekExit 对 pauseOptimistic/playOptimistic 与播放器 pause/play 的接线以及四条退出路径的最终恢复播放语义。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.test.cancel
import androidx.compose.ui.test.click
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.media3.common.Player
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.data.LyricsAssociationStore
import com.liyifan.oneframe.data.MediaLibraryDatabase
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.SubtitleAssociationStore
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.EqualizerPreset
import com.liyifan.oneframe.playback.PlaybackEngine
import com.liyifan.oneframe.ui.player.gesture.PlayerGestureUiState
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.lang.reflect.Proxy
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference

private const val MEDIA_URI: String = "content://test/step-seek"
private const val MEDIA_ID: Long = 1L
private const val WAIT_TIMEOUT_MS: Long = 3_000L
private const val INITIAL_POSITION_MS: Long = 10_000L
private const val DEFAULT_DURATION_MS: Long = 120_000L
private const val TEST_PREFERENCES_PREFIX: String = "step_seek_test_"

@RunWith(AndroidJUnit4::class)
class PlayerGestureHostStepSeekTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context get() = instrumentation.targetContext.applicationContext

    private lateinit var database: MediaLibraryDatabase
    private lateinit var externalScope: CoroutineScope
    private lateinit var testScope: CoroutineScope
    private lateinit var repository: MediaRepository
    private lateinit var settingsRepository: AppSettingsRepository
    private lateinit var engine: PlaybackEngine
    private lateinit var viewModel: PlayerViewModel
    private lateinit var ui: PlayerScreenState
    private lateinit var itemUi: PlayerItemState
    private lateinit var sleepTimer: PlayerSleepTimerCoordinator
    private lateinit var actions: PlayerScreenActions
    private lateinit var fake: FakePlaybackPlayer
    private var hostVisible: MutableState<Boolean> = mutableStateOf(true)
    private val gestureState = AtomicReference<PlayerGestureUiState?>(null)

    @Before
    fun setUp() {
        PlaybackSessionHolder.resetForTest()
        database = Room.inMemoryDatabaseBuilder(context, MediaLibraryDatabase::class.java).build()
        externalScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        testScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        repository = MediaRepository(
            folderDao = database.importedFolderDao(),
            mediaItemDao = database.mediaItemDao(),
            externalScope = externalScope,
        )
        settingsRepository = AppSettingsRepository(TestSettingsContext(context))
        settingsRepository.setGestureStepSeekEnabled(true)
    }

    @After
    fun tearDown() {
        runCatching { PlaybackSessionHolder.resetForTest() }
        runCatching { testScope.cancel() }
        runCatching {
            instrumentation.runOnMainSync {
                runCatching { engine.player.release() }
            }
        }
        runCatching { externalScope.cancel() }
        runCatching { database.close() }
    }

    private class TestSettingsContext(base: Context) : ContextWrapper(base) {
        override fun getApplicationContext(): Context = this

        override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = super.getSharedPreferences("$TEST_PREFERENCES_PREFIX$name", mode)
    }

    private class FakePlaybackPlayer(
        @Volatile var playWhenReady: Boolean = true,
        @Volatile var isPlaying: Boolean = true,
        initialPositionMs: Long = INITIAL_POSITION_MS,
        val durationMs: Long = DEFAULT_DURATION_MS,
    ) {
        @Volatile
        var positionMs: Long = initialPositionMs

        val calls = CopyOnWriteArrayList<String>()
        val seekTargets = CopyOnWriteArrayList<Long>()

        /** 模拟播放推进：仅在 isPlaying 为真时推进位置，用于验证暂停期间位置不前进。 */
        fun advancePlayingTime(deltaMs: Long) {
            if (isPlaying) positionMs += deltaMs
        }

        val player: Player = Proxy.newProxyInstance(
            Player::class.java.classLoader,
            arrayOf(Player::class.java),
        ) { proxy, method, args ->
            when (method.name) {
                "getPlayWhenReady" -> playWhenReady
                "isPlaying" -> isPlaying
                "getCurrentPosition" -> positionMs
                "getDuration" -> durationMs
                "getPlaybackState" -> Player.STATE_READY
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

                "seekTo" -> {
                    val target = args?.takeIf { it.size == 1 }?.getOrNull(0) as? Long
                    if (target != null) {
                        calls += "seekTo:$target"
                        positionMs = target
                        seekTargets += target
                    }
                    Unit
                }

                "equals" -> proxy === args?.getOrNull(0)
                "hashCode" -> System.identityHashCode(proxy)
                "toString" -> "FakeStepSeekPlayer"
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

    private val noOpHaptic = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
    }

    private fun <T> onMain(block: () -> T): T {
        val result = AtomicReference<T>()
        val failure = AtomicReference<Throwable?>()
        instrumentation.runOnMainSync {
            try {
                result.set(block())
            } catch (throwable: Throwable) {
                failure.set(throwable)
            }
        }
        failure.get()?.let { throw it }
        @Suppress("UNCHECKED_CAST")
        return result.get() as T
    }

    private fun buildHost(
        initialPlaying: Boolean,
        playerDurationMs: Long = DEFAULT_DURATION_MS,
        longPressSpeed: Float = 2f,
    ) {
        gestureState.set(null)
        fake = FakePlaybackPlayer(
            playWhenReady = initialPlaying,
            isPlaying = initialPlaying,
            durationMs = playerDurationMs,
        )
        onMain {
            engine = PlaybackEngine(context)
            viewModel = PlayerViewModel(repository, MEDIA_ID)
            ui = PlayerScreenState(
                initialDurationMs = playerDurationMs,
                initialVolumeLevel = 1f,
                equalizerSupportedInitially = false,
                equalizerEnabledInitially = false,
                equalizerPresetInitially = EqualizerPreset.FLAT,
            )
            ui.applyPlaybackSnapshot(
                isPlaying = initialPlaying,
                playWhenReady = initialPlaying,
                isBuffering = false,
                durationMs = playerDurationMs,
                bufferedPositionMs = INITIAL_POSITION_MS,
                currentPositionMs = INITIAL_POSITION_MS,
            )
            itemUi = PlayerItemState(initialSpeed = 1f)
            sleepTimer = PlayerSleepTimerCoordinator(
                scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            )
            val subtitleState = PlayerExternalSubtitleController(
                context = context,
                engine = engine,
                player = fake.player,
                subtitleStore = SubtitleAssociationStore(context),
                transformStore = SharedPreferencesExternalSubtitleTransformStore(context),
                coroutineScope = testScope,
                showHud = {},
                currentMediaTarget = { ExternalSubtitleMediaTarget(MEDIA_ID, MEDIA_URI) },
            )
            val lyricsState = PlayerLyricsController(
                context = context,
                store = LyricsAssociationStore(context),
                coroutineScope = testScope,
                showHud = {},
                currentMediaUri = { MEDIA_URI },
                currentMediaId = { MEDIA_ID },
            )
            actions = PlayerScreenActions(
                context = context,
                activity = null,
                engine = engine,
                player = fake.player,
                viewModel = viewModel,
                settingsRepository = settingsRepository,
                haptic = noOpHaptic,
                itemUri = MEDIA_URI,
                ui = ui,
                itemUi = itemUi,
                sleepTimer = sleepTimer,
                subtitleState = subtitleState,
                lyricsState = lyricsState,
                persistProgress = { _, _ -> },
                isVideo = true,
                isInPip = false,
                scope = testScope,
                onBack = {},
                onOpenDirectory = { _, _ -> },
            )
        }
        hostVisible = mutableStateOf(true)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (hostVisible.value) {
                        PlayerGestureHost(
                            player = fake.player,
                            ui = ui,
                            itemUi = itemUi,
                            actions = actions,
                            settingsRepository = settingsRepository,
                            haptic = noOpHaptic,
                            rewindStepMs = 5_000L,
                            forwardStepMs = 10_000L,
                            isVideo = true,
                            enabled = true,
                            longPressSpeed = longPressSpeed,
                            modifier = Modifier.fillMaxSize(),
                            onGestureState = { state -> gestureState.set(state) },
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun leftPoint(): Offset {
        val size = composeRule.onRoot().fetchSemanticsNode().size
        return Offset(size.width * 0.15f, size.height / 2f)
    }

    private fun enterStepSeek() {
        val left = leftPoint()
        composeRule.onRoot().performTouchInput {
            click(left)
            down(left)
        }
        composeRule.waitUntil(WAIT_TIMEOUT_MS) {
            gestureState.get()?.phase == PlayerGestureUiState.Phase.STEP_SEEK
        }
    }

    private fun waitForStepSeekExit() {
        composeRule.waitUntil(WAIT_TIMEOUT_MS) {
            gestureState.get()?.phase == PlayerGestureUiState.Phase.IDLE
        }
    }

    private fun assertUiPlaybackState(playing: Boolean) {
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertEquals("UI isPlaying 应为 $playing", playing, ui.isPlaying)
            assertEquals("UI playWhenReady 应为 $playing", playing, ui.playWhenReady)
        }
    }

    @Test
    fun entering_step_seek_pauses_player_and_ui_then_release_resumes_both() {
        buildHost(initialPlaying = true)
        enterStepSeek()
        composeRule.waitUntil(WAIT_TIMEOUT_MS) { fake.calls.contains("pause") }
        assertUiPlaybackState(playing = false)
        assertFalse("进入逐秒位移后播放器应已暂停", fake.playWhenReady)

        composeRule.onRoot().performTouchInput { up() }
        composeRule.waitUntil(WAIT_TIMEOUT_MS) { fake.calls.contains("play") }
        waitForStepSeekExit()
        composeRule.waitUntil(WAIT_TIMEOUT_MS) { fake.playWhenReady }
        assertUiPlaybackState(playing = true)
        assertEquals(listOf("pause", "play"), fake.calls.filter { it == "pause" || it == "play" })
    }

    @Test
    fun paused_before_step_seek_stays_paused_on_release() {
        buildHost(initialPlaying = false)
        enterStepSeek()
        composeRule.waitForIdle()
        assertUiPlaybackState(playing = false)
        assertFalse(fake.playWhenReady)

        composeRule.onRoot().performTouchInput { up() }
        waitForStepSeekExit()
        composeRule.waitForIdle()
        assertUiPlaybackState(playing = false)
        assertFalse("进入前已暂停，松手不得调用 play", fake.playWhenReady)
        assertTrue(
            "进入前已暂停不应触发 pause/play，实际=${fake.calls}",
            fake.calls.none { it == "pause" || it == "play" },
        )
    }

    @Test
    fun cancel_exits_step_seek_and_resumes_playback_and_ui() {
        buildHost(initialPlaying = true)
        enterStepSeek()
        composeRule.waitUntil(WAIT_TIMEOUT_MS) { fake.calls.contains("pause") }
        assertUiPlaybackState(playing = false)

        composeRule.onRoot().performTouchInput { cancel() }
        composeRule.waitUntil(WAIT_TIMEOUT_MS) { fake.calls.contains("play") }
        waitForStepSeekExit()
        composeRule.waitUntil(WAIT_TIMEOUT_MS) { fake.playWhenReady }
        assertUiPlaybackState(playing = true)
        assertTrue("取消退出后必须恢复播放", fake.calls.contains("play"))
    }

    @Test
    fun second_pointer_down_exits_step_seek_and_resumes_playback_and_ui() {
        buildHost(initialPlaying = true)
        enterStepSeek()
        composeRule.waitUntil(WAIT_TIMEOUT_MS) { fake.calls.contains("pause") }
        assertUiPlaybackState(playing = false)

        val size = composeRule.onRoot().fetchSemanticsNode().size
        composeRule.onRoot().performTouchInput {
            down(pointerId = 1, position = Offset(size.width * 0.8f, size.height * 0.5f))
        }
        composeRule.waitUntil(WAIT_TIMEOUT_MS) { fake.calls.contains("play") }
        waitForStepSeekExit()
        composeRule.waitUntil(WAIT_TIMEOUT_MS) { fake.playWhenReady }
        assertUiPlaybackState(playing = true)
        composeRule.onRoot().performTouchInput {
            up(pointerId = 0)
            up(pointerId = 1)
        }
        composeRule.waitForIdle()
        assertTrue("第二指按下退出后必须恢复播放", fake.calls.contains("play"))
    }

    @Test
    fun disabling_step_seek_setting_exits_and_resumes_playback_and_ui() {
        buildHost(initialPlaying = true)
        enterStepSeek()
        composeRule.waitUntil(WAIT_TIMEOUT_MS) { fake.calls.contains("pause") }
        assertUiPlaybackState(playing = false)

        composeRule.runOnIdle { settingsRepository.setGestureStepSeekEnabled(false) }
        composeRule.waitUntil(WAIT_TIMEOUT_MS) { fake.calls.contains("play") }
        waitForStepSeekExit()
        composeRule.waitUntil(WAIT_TIMEOUT_MS) { fake.playWhenReady }
        assertUiPlaybackState(playing = true)
        assertTrue("关闭逐秒位移开关后必须恢复播放", fake.calls.contains("play"))
    }

    @Test
    fun disposing_composition_exits_and_resumes_playback_and_ui() {
        buildHost(initialPlaying = true)
        enterStepSeek()
        composeRule.waitUntil(WAIT_TIMEOUT_MS) { fake.calls.contains("pause") }
        assertUiPlaybackState(playing = false)

        composeRule.runOnIdle { hostVisible.value = false }
        composeRule.waitUntil(WAIT_TIMEOUT_MS) { fake.calls.contains("play") }
        composeRule.waitUntil(WAIT_TIMEOUT_MS) { fake.playWhenReady }
        assertUiPlaybackState(playing = true)
        assertTrue("组合销毁触发 reset 后必须恢复播放", fake.calls.contains("play"))
    }

    @Test
    fun current_position_does_not_advance_while_holding_step_seek() {
        buildHost(initialPlaying = true, playerDurationMs = 0L)
        fake.advancePlayingTime(250L)
        assertEquals(INITIAL_POSITION_MS + 250L, fake.player.currentPosition)

        enterStepSeek()
        composeRule.waitUntil(WAIT_TIMEOUT_MS) { fake.calls.contains("pause") }
        composeRule.waitForIdle()
        val positionAtPause = fake.player.currentPosition
        assertFalse("按住逐秒位移期间播放器应处于暂停", fake.isPlaying)

        fake.advancePlayingTime(500L)
        composeRule.waitForIdle()
        assertEquals(
            "按住逐秒位移期间 player.currentPosition 不得因播放推进",
            positionAtPause,
            fake.player.currentPosition,
        )

        composeRule.onRoot().performTouchInput { up() }
        composeRule.waitUntil(WAIT_TIMEOUT_MS) { fake.calls.contains("play") }
        waitForStepSeekExit()
        assertTrue(fake.playWhenReady)
    }
}
