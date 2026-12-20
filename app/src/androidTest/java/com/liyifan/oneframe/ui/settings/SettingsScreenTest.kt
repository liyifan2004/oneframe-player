/*
[INPUT]: 依赖 Compose UI Test（createAndroidComposeRule、ComponentActivity、hasTestTag、hasText、hasScrollAction、performScrollToNode、onNodeWithTag、assertIsSelected、assertIsNotSelected、assertIsDisplayed、performClick）、SharedPreferences、AppSettingsRepository、LocalAppSettingsRepository、ThumbnailStore、LocalThumbnailStore、SettingsRoute、OneFrameTheme、domain（AppAppearance、AppThemeMode、AppAccentId）与 R.string 的 appearance_mode_* / appearance_accent_* 与 settings_section_appearance 字符串资源
[OUTPUT]: 导出 SettingsScreenTest（模式四档 appearance_mode_* 与强调色三档 appearance_accent_* 各自独立选择、互不联动并各自落库且新实例可读回、1.5×/2.0× 字号与 320dp 小屏横屏最大字号下模式与强调色区块可达可见、模式与强调色说明文案常显，4 个仪器测试，并备份/恢复本机设置）
[POS]: androidTest 的设置页外观切换测试。经 ComponentActivity 宿主挂载真实 SettingsRoute 与 OneFrameTheme(appearance)，通过固定 testTag 选择四档模式与三档强调色，验证改动仅替换 AppAppearance 对应字段并持久化到 SharedPreferences。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.data.ThumbnailStore
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class SettingsScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private lateinit var preferences: SharedPreferences
    private var backup: Map<String, Any?> = emptyMap()

    @Before
    fun clearSettingsWithBackup() {
        preferences = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        backup = preferences.all.toMap()
        preferences.edit().clear().commit()
    }

    @After
    fun restoreSettings() {
        val editor = preferences.edit().clear()
        backup.forEach { (key, value) ->
            when (value) {
                is String -> editor.putString(key, value)
                is Float -> editor.putFloat(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Long -> editor.putLong(key, value)
                is Int -> editor.putInt(key, value)
            }
        }
        editor.commit()
    }

    private fun scrolledNode(tag: String): SemanticsNodeInteraction {
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag(tag))
        composeRule.waitForIdle()
        return composeRule.onNodeWithTag(tag)
    }

    private fun openAppearancePage() {
        val appearanceTitle = context.getString(R.string.settings_section_appearance)
        composeRule.onNodeWithText(appearanceTitle).performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun selecting_mode_and_accent_persists_independently() {
        val repository = AppSettingsRepository(context)
        val thumbnailStore = ThumbnailStore(context)
        composeRule.setContent {
            val settings by repository.settings.collectAsState()
            CompositionLocalProvider(
                LocalAppSettingsRepository provides repository,
                LocalThumbnailStore provides thumbnailStore,
            ) {
                OneFrameTheme(appearance = settings.appearance) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        SettingsRoute(onBack = {})
                    }
                }
            }
        }
        openAppearancePage()
        scrolledNode("appearance_mode_light").assertIsSelected()
        scrolledNode("appearance_accent_amber").assertIsSelected()

        scrolledNode("appearance_mode_dark").performClick()
        composeRule.waitForIdle()
        assertEquals(
            AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER),
            repository.settings.value.appearance,
        )
        assertEquals(
            AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER),
            AppSettingsRepository(context).settings.value.appearance,
        )
        scrolledNode("appearance_mode_dark").assertIsSelected()
        scrolledNode("appearance_mode_light").assertIsNotSelected()
        scrolledNode("appearance_accent_amber").assertIsSelected()

        scrolledNode("appearance_accent_moss").performClick()
        composeRule.waitForIdle()
        assertEquals(
            AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.MOSS),
            repository.settings.value.appearance,
        )
        assertEquals(
            AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.MOSS),
            AppSettingsRepository(context).settings.value.appearance,
        )
        scrolledNode("appearance_accent_moss").assertIsSelected()
        scrolledNode("appearance_accent_amber").assertIsNotSelected()
        scrolledNode("appearance_mode_dark").assertIsSelected()

        scrolledNode("appearance_mode_black").performClick()
        composeRule.waitForIdle()
        assertEquals(
            AppAppearance(mode = AppThemeMode.BLACK, accent = AppAccentId.MOSS),
            repository.settings.value.appearance,
        )
        assertEquals(
            AppAppearance(mode = AppThemeMode.BLACK, accent = AppAccentId.MOSS),
            AppSettingsRepository(context).settings.value.appearance,
        )
        scrolledNode("appearance_mode_black").assertIsSelected()
        scrolledNode("appearance_accent_moss").assertIsSelected()

        scrolledNode("appearance_mode_system").performClick()
        composeRule.waitForIdle()
        assertEquals(
            AppAppearance(mode = AppThemeMode.SYSTEM, accent = AppAccentId.MOSS),
            repository.settings.value.appearance,
        )
        scrolledNode("appearance_mode_system").assertIsSelected()
        scrolledNode("appearance_accent_moss").assertIsSelected()
        scrolledNode("appearance_accent_berry").performClick()
        composeRule.waitForIdle()
        assertEquals(
            AppAppearance(mode = AppThemeMode.SYSTEM, accent = AppAccentId.BERRY),
            AppSettingsRepository(context).settings.value.appearance,
        )
        scrolledNode("appearance_mode_system").assertIsSelected()
        scrolledNode("appearance_accent_berry").assertIsSelected()
    }

    @Test
    fun large_font_scale_keeps_mode_and_accent_sections_visible() {
        val repository = AppSettingsRepository(context)
        val thumbnailStore = ThumbnailStore(context)
        val scale = mutableStateOf(1.5f)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppSettingsRepository provides repository,
                LocalThumbnailStore provides thumbnailStore,
            ) {
                OneFrameTheme(appearance = AppAppearance(), fontScale = scale.value) {
                    SettingsRoute(onBack = {})
                }
            }
        }
        val modeTitle = context.getString(R.string.appearance_mode_title)
        val accentTitle = context.getString(R.string.appearance_accent_title)
        openAppearancePage()
        composeRule.onNodeWithText(modeTitle).assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(accentTitle))
        composeRule.waitForIdle()
        composeRule.onNodeWithText(accentTitle).assertIsDisplayed()

        composeRule.runOnUiThread { scale.value = 2.0f }
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(modeTitle))
        composeRule.waitForIdle()
        composeRule.onNodeWithText(modeTitle).assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(accentTitle))
        composeRule.waitForIdle()
        composeRule.onNodeWithText(accentTitle).assertIsDisplayed()
    }

    @Test
    fun compact_landscape_and_max_font_keep_settings_header_and_accent_section_visible() {
        val repository = AppSettingsRepository(context)
        val thumbnailStore = ThumbnailStore(context)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppSettingsRepository provides repository,
                LocalThumbnailStore provides thumbnailStore,
            ) {
                Box(modifier = Modifier.width(320.dp).height(320.dp)) {
                    OneFrameTheme(appearance = AppAppearance(), fontScale = 2.0f) {
                        SettingsRoute(onBack = {})
                    }
                }
            }
        }
        val appearanceTitle = context.getString(R.string.settings_section_appearance)
        val modeTitle = context.getString(R.string.appearance_mode_title)
        val accentTitle = context.getString(R.string.appearance_accent_title)
        openAppearancePage()
        composeRule.onAllNodesWithText(appearanceTitle).onFirst().assertIsDisplayed()
        composeRule.onNodeWithText(modeTitle).assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(accentTitle))
        composeRule.waitForIdle()
        composeRule.onNodeWithText(accentTitle).assertIsDisplayed()
    }

    @Test
    fun appearance_descriptions_are_always_visible() {
        val repository = AppSettingsRepository(context)
        val thumbnailStore = ThumbnailStore(context)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppSettingsRepository provides repository,
                LocalThumbnailStore provides thumbnailStore,
            ) {
                OneFrameTheme(appearance = AppAppearance()) {
                    SettingsRoute(onBack = {})
                }
            }
        }
        val modeTitle = context.getString(R.string.appearance_mode_title)
        val accentTitle = context.getString(R.string.appearance_accent_title)
        val modeSubtitle = context.getString(R.string.appearance_mode_subtitle)
        val accentSubtitle = context.getString(R.string.appearance_accent_subtitle)
        openAppearancePage()
        composeRule.onNodeWithText(modeTitle).assertIsDisplayed()
        composeRule.onAllNodesWithText(modeSubtitle).onFirst().assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(accentTitle))
        composeRule.waitForIdle()
        composeRule.onNodeWithText(accentTitle).assertIsDisplayed()
        composeRule.onAllNodesWithText(accentSubtitle).onFirst().assertIsDisplayed()
    }
}
