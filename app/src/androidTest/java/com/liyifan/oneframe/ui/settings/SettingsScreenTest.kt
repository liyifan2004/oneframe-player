/*
[INPUT]: 依赖 Android Configuration（uiMode 判断系统深浅）、Compose UI Test（createAndroidComposeRule、ComponentActivity、isSelectable、hasText、hasContentDescription、hasClickAction、hasScrollAction、performScrollToNode、断言）、SharedPreferences、AppSettingsRepository、LocalAppSettingsRepository、ThumbnailStore、LocalThumbnailStore、SettingsRoute、OneFrameTheme、appColors、ZincDarkPalette、domain.AppThemeId 与 R.string 的 appearance_mode_*、settings_option_content_description_format 与 settings_theme_*_title 字符串资源
[OUTPUT]: 导出 SettingsScreenTest（按当前明暗侧主题分组选卡（深色侧点选锌夜石墨主题卡后卡片选中态、深色模式 Chip、全局强调色与持久化同步更新，跟随系统下点击当前明暗侧主题卡关闭跟随并选中该主题），三段明暗模式切换主题并同步 followSystemTheme，1.5×/2.0× 字号与 320dp 小屏横屏最大字号下主题模式与「主题」区可达可见，说明文案常显，6 个仪器测试，并备份/恢复本机设置）
[POS]: androidTest 的设置页主题切换测试。经 ComponentActivity 宿主挂载真实 SettingsRoute 与 OneFrameTheme，验证默认锌白石墨、主题模式三段（跟随系统/浅色/深色）位于九套主题预览网格上方、主题卡以 RadioButton 选中态直接选择主题并同步强调色与 SharedPreferences 持久化；主题卡与模式文案从 targetContext 字符串资源动态读取以兼容中英文环境，外观模式三段选择器同时以区块选项内容描述定位以与英文应用图标「Light」卡片消歧。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.data.ThumbnailStore
import com.liyifan.oneframe.domain.AppThemeId
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.ZincDarkPalette
import com.liyifan.oneframe.ui.theme.appColors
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

    private fun appearanceModeNode(label: String) = composeRule.onNode(
        hasText(label) and
            isSelectable() and
            hasContentDescription(
                context.getString(
                    R.string.settings_option_content_description_format,
                    context.getString(R.string.appearance_mode_title),
                    label,
                ),
            ),
    )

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

    @Test
    fun selecting_zinc_dark_theme_updates_selection_palette_and_persistence() {
        val repository = AppSettingsRepository(context)
        repository.setTheme(AppThemeId.NIGHT_BERRY)
        val thumbnailStore = ThumbnailStore(context)
        composeRule.setContent {
            val settings by repository.settings.collectAsState()
            CompositionLocalProvider(
                LocalAppSettingsRepository provides repository,
                LocalThumbnailStore provides thumbnailStore,
            ) {
                OneFrameTheme(themeId = settings.themeId) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        SettingsRoute(onBack = {})
                        Text(
                            text = if (appColors.accent == ZincDarkPalette.accent) {
                                "ZINC_DARK_ACTIVE"
                            } else {
                                "OTHER_THEME"
                            },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }
            }
        }
        val nightBerryTitle = context.getString(R.string.settings_theme_night_berry_title)
        val zincDarkTitle = context.getString(R.string.settings_theme_zinc_dark_title)
        val lightLabel = context.getString(R.string.appearance_mode_light)
        val darkLabel = context.getString(R.string.appearance_mode_dark)
        val appearanceTitle = context.getString(R.string.settings_section_appearance)
        composeRule.onNodeWithText(appearanceTitle).performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(nightBerryTitle))
        composeRule.waitForIdle()
        appearanceModeNode(darkLabel).assertIsSelected()
        composeRule.onNode(hasText(nightBerryTitle) and isSelectable()).assertIsSelected()
        composeRule.onNodeWithText("OTHER_THEME").assertIsDisplayed()

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(zincDarkTitle))
        composeRule.waitForIdle()
        composeRule.onNode(hasText(zincDarkTitle) and isSelectable()).performClick()
        composeRule.waitForIdle()

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(darkLabel))
        composeRule.waitForIdle()
        appearanceModeNode(darkLabel).assertIsSelected()
        appearanceModeNode(lightLabel).assertIsNotSelected()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(zincDarkTitle))
        composeRule.waitForIdle()
        composeRule.onNode(hasText(zincDarkTitle) and isSelectable()).assertIsSelected()
        composeRule.onNodeWithText("ZINC_DARK_ACTIVE").assertIsDisplayed()
        assertEquals(AppThemeId.ZINC_DARK, repository.settings.value.themeId)
        assertEquals(AppThemeId.ZINC_DARK, AppSettingsRepository(context).settings.value.themeId)
    }

    @Test
    fun large_font_scale_keeps_settings_theme_section_visible() {
        val repository = AppSettingsRepository(context)
        val thumbnailStore = ThumbnailStore(context)
        val scale = mutableStateOf(1.5f)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppSettingsRepository provides repository,
                LocalThumbnailStore provides thumbnailStore,
            ) {
                OneFrameTheme(themeId = AppThemeId.ZINC_LIGHT, fontScale = scale.value) {
                    SettingsRoute(onBack = {})
                }
            }
        }
        val appearanceTitle = context.getString(R.string.settings_section_appearance)
        val themeModeTitle = context.getString(R.string.appearance_mode_title)
        val themeSectionTitle = context.getString(R.string.settings_theme_section_title)
        composeRule.onNodeWithText(appearanceTitle).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(themeModeTitle).assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(themeSectionTitle))
        composeRule.waitForIdle()
        composeRule.onNodeWithText(themeSectionTitle).assertIsDisplayed()
        composeRule.onAllNodesWithText(appearanceTitle).onFirst().assertIsDisplayed()

        composeRule.runOnUiThread { scale.value = 2.0f }
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(themeSectionTitle))
        composeRule.waitForIdle()
        composeRule.onNodeWithText(themeSectionTitle).assertIsDisplayed()
        composeRule.onAllNodesWithText(appearanceTitle).onFirst().assertIsDisplayed()
    }

    @Test
    fun compact_landscape_and_max_font_keep_settings_header_and_theme_section_visible() {
        val repository = AppSettingsRepository(context)
        val thumbnailStore = ThumbnailStore(context)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppSettingsRepository provides repository,
                LocalThumbnailStore provides thumbnailStore,
            ) {
                Box(modifier = Modifier.width(320.dp).height(320.dp)) {
                    OneFrameTheme(themeId = AppThemeId.ZINC_LIGHT, fontScale = 2.0f) {
                        SettingsRoute(onBack = {})
                    }
                }
            }
        }
        val appearanceTitle = context.getString(R.string.settings_section_appearance)
        val themeModeTitle = context.getString(R.string.appearance_mode_title)
        val themeSectionTitle = context.getString(R.string.settings_theme_section_title)
        composeRule.onNodeWithText(appearanceTitle).performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText(appearanceTitle).onFirst().assertIsDisplayed()
        composeRule.onNodeWithText(themeModeTitle).assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(themeSectionTitle))
        composeRule.waitForIdle()
        composeRule.onNodeWithText(themeSectionTitle).assertIsDisplayed()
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
                OneFrameTheme(themeId = AppThemeId.ZINC_LIGHT) {
                    SettingsRoute(onBack = {})
                }
            }
        }
        val appearanceTitle = context.getString(R.string.settings_section_appearance)
        val modeTitle = context.getString(R.string.appearance_mode_title)
        val subtitle = context.getString(R.string.appearance_mode_subtitle)
        composeRule.onNodeWithText(appearanceTitle).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(modeTitle).assertIsDisplayed()
        composeRule.onAllNodesWithText(subtitle).onFirst().assertIsDisplayed()
    }

    @Test
    fun selecting_theme_card_while_following_system_turns_follow_off_and_selects_clicked_theme() {
        val repository = AppSettingsRepository(context)
        val thumbnailStore = ThumbnailStore(context)
        composeRule.setContent {
            val settings by repository.settings.collectAsState()
            CompositionLocalProvider(
                LocalAppSettingsRepository provides repository,
                LocalThumbnailStore provides thumbnailStore,
            ) {
                OneFrameTheme(
                    themeId = settings.themeId,
                    followSystemTheme = settings.followSystemTheme,
                ) {
                    SettingsRoute(onBack = {})
                }
            }
        }
        val appearanceTitle = context.getString(R.string.settings_section_appearance)
        val systemLabel = context.getString(R.string.appearance_mode_system)
        val lightLabel = context.getString(R.string.appearance_mode_light)
        val darkLabel = context.getString(R.string.appearance_mode_dark)
        val systemDark = (
            composeRule.activity.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK
            ) == Configuration.UI_MODE_NIGHT_YES
        val clickedTheme = if (systemDark) AppThemeId.NIGHT_BERRY else AppThemeId.MOON_BAMBOO
        val clickedTitle = context.getString(
            if (systemDark) {
                R.string.settings_theme_night_berry_title
            } else {
                R.string.settings_theme_moon_bamboo_title
            },
        )
        val expectedModeLabel = if (systemDark) darkLabel else lightLabel
        composeRule.onNodeWithText(appearanceTitle).performClick()
        composeRule.waitForIdle()
        appearanceModeNode(systemLabel).performClick()
        composeRule.waitForIdle()
        assertEquals(true, repository.settings.value.followSystemTheme)
        appearanceModeNode(systemLabel).assertIsSelected()

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(clickedTitle))
        composeRule.waitForIdle()
        composeRule.onNode(hasText(clickedTitle) and isSelectable()).performClick()
        composeRule.waitForIdle()
        assertEquals(false, repository.settings.value.followSystemTheme)
        assertEquals(clickedTheme, repository.settings.value.themeId)
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(expectedModeLabel))
        composeRule.waitForIdle()
        appearanceModeNode(expectedModeLabel).assertIsSelected()
        appearanceModeNode(systemLabel).assertIsNotSelected()
    }

    @Test
    fun appearance_mode_segments_switch_theme_and_follow_system() {
        val repository = AppSettingsRepository(context)
        val thumbnailStore = ThumbnailStore(context)
        composeRule.setContent {
            val settings by repository.settings.collectAsState()
            CompositionLocalProvider(
                LocalAppSettingsRepository provides repository,
                LocalThumbnailStore provides thumbnailStore,
            ) {
                OneFrameTheme(
                    themeId = settings.themeId,
                    followSystemTheme = settings.followSystemTheme,
                ) {
                    SettingsRoute(onBack = {})
                }
            }
        }
        val appearanceTitle = context.getString(R.string.settings_section_appearance)
        val systemLabel = context.getString(R.string.appearance_mode_system)
        val lightLabel = context.getString(R.string.appearance_mode_light)
        val darkLabel = context.getString(R.string.appearance_mode_dark)
        composeRule.onNodeWithText(appearanceTitle).performClick()
        composeRule.waitForIdle()
        appearanceModeNode(lightLabel).assertIsSelected()

        appearanceModeNode(darkLabel).performClick()
        composeRule.waitForIdle()
        assertEquals(false, repository.settings.value.followSystemTheme)
        assertEquals(AppThemeId.ZINC_DARK, repository.settings.value.themeId)
        appearanceModeNode(darkLabel).assertIsSelected()
        appearanceModeNode(lightLabel).assertIsNotSelected()

        appearanceModeNode(systemLabel).performClick()
        composeRule.waitForIdle()
        assertEquals(true, repository.settings.value.followSystemTheme)
        appearanceModeNode(systemLabel).assertIsSelected()

        appearanceModeNode(lightLabel).performClick()
        composeRule.waitForIdle()
        assertEquals(false, repository.settings.value.followSystemTheme)
        assertEquals(AppThemeId.ZINC_LIGHT, repository.settings.value.themeId)
        appearanceModeNode(lightLabel).assertIsSelected()
    }
}
