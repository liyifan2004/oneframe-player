/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner、Compose ui.input.InputMode 与主源码 ui.components.shouldScaleFocusedItem、ui.theme.AppFocusDefaults、MotionDuration、MotionEasing
[OUTPUT]: 导出 TvFocusScalePolicyTest（TV/键盘焦点缩放准入纯规则：电视或键盘输入且非触摸探索启用、触屏不缩放，TvFocusScale 位于 1.04–1.06× 区间；FocusScale 使用 graphicsLayer + animateFloatAsState + Motion token，目录页面（FolderMediaItems/FolderMediaGridTile）、共享按钮、首页轨道与页签骨架不再接入 tvFocusScale，共享 MediaListRow 保留共享 Modifier 接线源码门禁）
[POS]: test/ui/theme 的 TV 卡片焦点缩放纯规则与源码门禁。锁定缩放实现仅改绘制不改测量、只在 TV/键盘输入启用，并锁定目录页面与首页/导航取消接入。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.ui.input.InputMode
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.components.shouldScaleFocusedItem
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TvFocusScalePolicyTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }

    @Test
    fun focus_scale_only_enabled_for_tv_or_keyboard_without_touch_exploration() {
        assertFalse(
            "触屏手机不缩放",
            shouldScaleFocusedItem(InputMode.Touch, isTelevision = false),
        )
        assertTrue(
            "键盘输入启用缩放",
            shouldScaleFocusedItem(InputMode.Keyboard, isTelevision = false),
        )
        assertTrue(
            "TV 设备启用缩放",
            shouldScaleFocusedItem(InputMode.Touch, isTelevision = true),
        )
        assertFalse(
            "键盘输入叠加触摸探索时保持不缩放",
            shouldScaleFocusedItem(
                inputMode = InputMode.Keyboard,
                isTelevision = false,
                touchExplorationEnabled = true,
            ),
        )
        assertFalse(
            "TV 叠加触摸探索时保持不缩放",
            shouldScaleFocusedItem(
                inputMode = InputMode.Touch,
                isTelevision = true,
                touchExplorationEnabled = true,
            ),
        )
        assertTrue(
            "缩放倍率必须落在 1.04–1.06× 区间",
            AppFocusDefaults.TvFocusScale in 1.04f..1.06f,
        )
    }

    @Test
    fun focus_scale_modifier_uses_graphics_layer_and_motion_tokens() {
        val focusScale = codeOf("ui/theme/FocusScale.kt")
        assertTrue(
            "焦点缩放必须读取实际焦点态与输入模式准入纯规则",
            focusScale.contains("collectIsFocusedAsState()") &&
                focusScale.contains("rememberShouldScaleFocusedItem()"),
        )
        assertTrue(
            "焦点缩放必须经 graphicsLayer 仅改绘制阶段且不触发测量",
            focusScale.contains("this.graphicsLayer {") &&
                focusScale.contains("scaleX = scale.value") &&
                focusScale.contains("scaleY = scale.value") &&
                !focusScale.contains("Modifier.layout") &&
                !focusScale.contains("Modifier.scale("),
        )
        assertTrue(
            "焦点缩放动画必须使用 MotionDuration / MotionEasing token",
            focusScale.contains("animateFloatAsState(") &&
                focusScale.contains("durationMillis = MotionDuration.Fast") &&
                focusScale.contains("easing = MotionEasing.Standard") &&
                focusScale.contains("AppFocusDefaults.TvFocusScale") &&
                focusScale.contains("else 1f"),
        )
        val inputFocus = codeOf("ui/components/InputDeviceFocus.kt")
        assertTrue(
            "输入设备辅助必须导出 shouldScaleFocusedItem 与 rememberShouldScaleFocusedItem",
            inputFocus.contains("internal fun shouldScaleFocusedItem(") &&
                inputFocus.contains("fun rememberShouldScaleFocusedItem(): Boolean") &&
                inputFocus.contains("inputMode == InputMode.Keyboard"),
        )
    }

    @Test
    fun main_focusable_cards_buttons_rows_and_navigation_apply_focus_scale() {
        val ownedWithoutTvScale = listOf(
            "ui/components/AppClickableSurface.kt" to "文件夹卡/设置入口行共享表面",
            "ui/components/AppFocusIconButton.kt" to "图标按钮与播放控制主按钮",
            "ui/components/AppButtons.kt" to "主次按钮",
            "ui/components/AppTextButton.kt" to "文本按钮",
        )
        ownedWithoutTvScale.forEach { (path, role) ->
            val code = codeOf(path)
            assertTrue(
                "$path（$role）按 v3.1 取消 TV 焦点放大，不再接入 tvFocusScale",
                !code.contains("tvFocusScale"),
            )
        }
        listOf(
            "ui/folder/FolderMediaItems.kt" to "目录子文件夹行与媒体列表行",
            "ui/folder/FolderMediaGridTile.kt" to "媒体网格卡",
        ).forEach { (path, role) ->
            assertTrue(
                "$path（$role）按 v3.3 取消 TV 焦点放大，不再接入 tvFocusScale",
                !codeOf(path).contains("tvFocusScale"),
            )
        }
        val sharedMediaRow = codeOf("ui/components/MediaListRow.kt")
        assertTrue(
            "共享媒体列表行保留共享 Modifier.tvFocusScale(interactionSource) 接线",
            sharedMediaRow.contains("tvFocusScale") &&
                sharedMediaRow.contains(".tvFocusScale(interactionSource)"),
        )
        listOf(
            "ui/navigation/RootTabShell.kt" to "页签底栏与侧栏导航项",
            "ui/home/HomeRails.kt" to "首页最近与收藏卡片",
        ).forEach { (path, role) ->
            assertTrue(
                "$path（$role）按 v3.3 取消 TV 焦点放大，不再接入 tvFocusScale",
                !codeOf(path).contains("tvFocusScale"),
            )
        }
        val homeComponents = codeOf("ui/home/HomeComponents.kt")
        assertTrue(
            "首页文件夹卡继续经 AppClickableSurface 复用按压反馈与焦点环",
            homeComponents.contains("AppClickableSurface("),
        )
    }
}
