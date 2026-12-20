/*
[INPUT]: 依赖 Compose UI Test（createAndroidComposeRule、ComponentActivity、waitUntil、语义点击与断言）、CompositionLocalProvider、Room.inMemoryDatabaseBuilder、MediaLibraryDatabase、MediaRepository、ThumbnailStore、AppSettingsRepository、PlaybackEngine、AppDependencies、AppNavHost、LocalThumbnailStore/LocalPlaybackEngine/LocalAppSettingsRepository、OneFrameTheme、PlaybackService 与 domain（MediaType、MediaCandidate、PlannedImportFolder/PlannedImportItem）；依赖 Media3 Player
[OUTPUT]: 导出 AppPlayerFlowTest（首页→目录→播放器自动播放→暂停/恢复→返回目录→返回首页→进度落盘，以及 2.0× 大字号首页/目录/播放器关键标签可见 2 个端到端仪器测试）
[POS]: androidTest 的应用链路测试。经 ComponentActivity 宿主用内存 Room 库 + 真实 ExoPlayer + 生产 AppNavHost 验证导航返回栈、播放状态切换与离开时进度保存，不读写本机媒体库或设置。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.flow

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.media3.common.Player
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.liyifan.oneframe.AppDependencies
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.data.MediaLibraryDatabase
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.ThumbnailStore
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.MediaCandidate
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.PlannedImportFolder
import com.liyifan.oneframe.domain.PlannedImportItem
import com.liyifan.oneframe.playback.LocalPlaybackEngine
import com.liyifan.oneframe.playback.PlaybackEngine
import com.liyifan.oneframe.playback.PlaybackService
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.navigation.AppNavHost
import com.liyifan.oneframe.ui.settings.LocalAppSettingsRepository
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.sin

class AppPlayerFlowTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context get() = instrumentation.targetContext.applicationContext

    private lateinit var database: MediaLibraryDatabase
    private lateinit var playbackEngine: PlaybackEngine
    private lateinit var dependencies: AppDependencies
    private lateinit var mediaFile: File
    private var mediaItemId: Long = -1L

    @Before
    fun setUp() {
        grantNotificationPermissionIfNeeded()
        clearTestSettings()
        mediaFile = File(context.cacheDir, "e2e_tone.wav").also {
            writeWavFile(it, durationMs = 8_000, sampleRate = 8_000)
        }
        database = Room.inMemoryDatabaseBuilder(context, MediaLibraryDatabase::class.java).build()
        val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val mediaRepository = MediaRepository(
            folderDao = database.importedFolderDao(),
            mediaItemDao = database.mediaItemDao(),
            externalScope = applicationScope,
        )
        lateinit var createdEngine: PlaybackEngine
        instrumentation.runOnMainSync {
            createdEngine = PlaybackEngine(context)
        }
        playbackEngine = createdEngine
        val thumbnailStore = ThumbnailStore(context)
        val settingsRepository = AppSettingsRepository(TestSettingsContext(context))
        dependencies = object : AppDependencies {
            override val repository: MediaRepository = mediaRepository
            override val thumbnailStore: ThumbnailStore = thumbnailStore
            override val settingsRepository: AppSettingsRepository = settingsRepository
            override val playbackEngine: PlaybackEngine = this@AppPlayerFlowTest.playbackEngine
        }
        runBlocking {
            val candidate = MediaCandidate(
                uri = Uri.fromFile(mediaFile).toString(),
                fileName = mediaFile.name,
                title = "测试音轨",
                directoryPath = "E2E/Trip",
                mediaType = MediaType.AUDIO,
                durationMs = 8_000L,
                sizeBytes = mediaFile.length(),
                dateModifiedMs = 0L,
            )
            mediaRepository.importFolders(
                listOf(
                    PlannedImportFolder(
                        sourcePath = "E2E/Trip",
                        name = "E2E 音频文件夹",
                        items = listOf(
                            PlannedImportItem(
                                candidate = candidate,
                                relativePath = "测试音轨.wav",
                                parentPath = "",
                                fileName = mediaFile.name,
                            ),
                        ),
                    ),
                ),
            )
            mediaItemId = mediaRepository.observeAllItems().first().first().id
        }
    }

    @After
    fun tearDown() {
        runCatching { PlaybackService.stop(context) }
        runCatching { onMain { playbackEngine.player.release() } }
        runCatching { database.close() }
        runCatching { mediaFile.delete() }
        runCatching { clearTestSettings() }
    }

    @Test
    fun home_to_folder_to_player_play_pause_back_and_progress_persist() {
        val player = playbackEngine.player
        val backToPrevious = context.getString(R.string.folder_back)
        val homeTitle = context.getString(R.string.home_title)
        val pauseLabel = context.getString(R.string.player_pause)
        val playLabel = context.getString(R.string.player_play)
        val backLabel = context.getString(R.string.player_back)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalThumbnailStore provides dependencies.thumbnailStore,
                LocalPlaybackEngine provides dependencies.playbackEngine,
                LocalAppSettingsRepository provides dependencies.settingsRepository,
            ) {
                OneFrameTheme(appearance = AppAppearance()) {
                    AppNavHost(dependencies = dependencies)
                }
            }
        }

        // 首页：导入的测试文件夹可见并可进入
        composeRule.waitUntil(timeoutMillis = 15_000L) {
            hasNodeWithText("E2E 音频文件夹")
        }
        composeRule.onNode(hasText("E2E 音频文件夹") and hasClickAction()).performClick()

        // 目录页：直属媒体可见
        composeRule.waitUntil(timeoutMillis = 15_000L) {
            hasNodeWithText("测试音轨")
        }
        composeRule.onNode(hasText("测试音轨") and hasClickAction()).performClick()

        // 播放器：真实 ExoPlayer 建立音频输出并开始播放
        composeRule.waitUntil(timeoutMillis = 15_000L) {
            onMain { player.isPlaying && player.currentPosition > 0L }
        }
        composeRule.waitUntil(timeoutMillis = 15_000L) {
            hasNodeWithContentDescription(pauseLabel)
        }
        composeRule.waitUntil(timeoutMillis = 15_000L) {
            onMain { player.duration } in 7_000L..9_000L
        }
        assertEquals(Player.STATE_READY, onMain { player.playbackState })
        assertTrue(onMain { player.playWhenReady })
        composeRule.onNodeWithText("e2e_tone").assertIsDisplayed()

        // 暂停与恢复：UI 主按钮与播放器状态同步
        composeRule.onNodeWithContentDescription(pauseLabel).performClick()
        composeRule.waitUntil(timeoutMillis = 15_000L) { onMain { !player.playWhenReady } }
        assertFalse(onMain { player.isPlaying })
        composeRule.waitUntil(timeoutMillis = 15_000L) {
            hasNodeWithContentDescription(playLabel)
        }
        composeRule.onNodeWithContentDescription(playLabel).performClick()
        composeRule.waitUntil(timeoutMillis = 15_000L) { onMain { player.playWhenReady && player.isPlaying } }
        composeRule.waitUntil(timeoutMillis = 15_000L) { onMain { player.currentPosition >= 800L } }

        // 返回目录：播放器停止并清空媒体，回到目录页
        composeRule.onNodeWithContentDescription(backLabel).performClick()
        composeRule.waitUntil(timeoutMillis = 15_000L) {
            onMain { player.currentMediaItem == null && !player.isPlaying }
        }
        composeRule.waitUntil(timeoutMillis = 15_000L) {
            hasNodeWithContentDescription(backToPrevious)
        }
        composeRule.onNodeWithText("测试音轨").assertIsDisplayed()

        // 返回首页：回到媒体库，文件夹仍在
        composeRule.onNodeWithContentDescription(backToPrevious).performClick()
        composeRule.waitUntil(timeoutMillis = 15_000L) {
            hasNodeWithText(homeTitle) && hasNodeWithText("E2E 音频文件夹")
        }

        // 进度已由离开播放页时的清理逻辑异步落盘
        composeRule.waitUntil(timeoutMillis = 15_000L) {
            runBlocking { database.mediaItemDao().getById(mediaItemId)?.positionMs ?: 0L } > 0L
        }
        val saved = runBlocking { database.mediaItemDao().getById(mediaItemId) }
        assertNotNull(saved)
        assertTrue(saved!!.positionMs > 0L)
    }

    @Test
    fun large_font_scale_keeps_home_folder_and_player_key_labels_visible() {
        dependencies.settingsRepository.setFontScale(2.0f)
        val homeTitle = context.getString(R.string.home_title)
        val pauseLabel = context.getString(R.string.player_pause)
        val playLabel = context.getString(R.string.player_play)
        val backLabel = context.getString(R.string.player_back)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalThumbnailStore provides dependencies.thumbnailStore,
                LocalPlaybackEngine provides dependencies.playbackEngine,
                LocalAppSettingsRepository provides dependencies.settingsRepository,
            ) {
                OneFrameTheme(appearance = AppAppearance(), fontScale = 2.0f) {
                    AppNavHost(dependencies = dependencies)
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 15_000L) {
            hasNodeWithText(homeTitle) && hasNodeWithText("E2E 音频文件夹")
        }
        composeRule.onNode(hasText("E2E 音频文件夹") and hasClickAction()).performClick()
        composeRule.waitUntil(timeoutMillis = 15_000L) {
            hasNodeWithText("测试音轨")
        }
        composeRule.onNode(hasText("测试音轨") and hasClickAction()).performClick()
        composeRule.waitUntil(timeoutMillis = 15_000L) {
            hasNodeWithContentDescription(backLabel) &&
                (hasNodeWithContentDescription(pauseLabel) || hasNodeWithContentDescription(playLabel))
        }
        composeRule.onNodeWithText("e2e_tone").assertIsDisplayed()
        composeRule.onNodeWithContentDescription(backLabel).assertIsDisplayed()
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

    private fun hasNodeWithText(text: String): Boolean = composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun hasNodeWithContentDescription(description: String): Boolean = composeRule.onAllNodesWithContentDescription(description)
        .fetchSemanticsNodes()
        .isNotEmpty()

    private fun grantNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val command = "pm grant ${context.packageName} ${Manifest.permission.POST_NOTIFICATIONS}"
        val descriptor = instrumentation.uiAutomation.executeShellCommand(command)
        ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
    }

    private fun clearTestSettings() {
        context.getSharedPreferences(TEST_PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    private fun writeWavFile(file: File, durationMs: Int, sampleRate: Int) {
        val sampleCount = sampleRate * durationMs / 1_000
        val dataSize = sampleCount * 2
        val buffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray(Charsets.US_ASCII))
        buffer.putInt(36 + dataSize)
        buffer.put("WAVE".toByteArray(Charsets.US_ASCII))
        buffer.put("fmt ".toByteArray(Charsets.US_ASCII))
        buffer.putInt(16)
        buffer.putShort(1)
        buffer.putShort(1)
        buffer.putInt(sampleRate)
        buffer.putInt(sampleRate * 2)
        buffer.putShort(2)
        buffer.putShort(16)
        buffer.put("data".toByteArray(Charsets.US_ASCII))
        buffer.putInt(dataSize)
        for (index in 0 until sampleCount) {
            val sample = (sin(2.0 * PI * 440.0 * index / sampleRate) * 1_200.0).toInt().toShort()
            buffer.putShort(sample)
        }
        file.writeBytes(buffer.array())
    }

    private class TestSettingsContext(base: Context) : ContextWrapper(base) {
        override fun getApplicationContext(): Context = this

        override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = super.getSharedPreferences("${TEST_PREFERENCES_NAME_PREFIX}$name", mode)
    }

    private companion object {
        const val TEST_PREFERENCES_NAME = "e2e_app_settings"
        const val TEST_PREFERENCES_NAME_PREFIX = "e2e_"
    }
}
