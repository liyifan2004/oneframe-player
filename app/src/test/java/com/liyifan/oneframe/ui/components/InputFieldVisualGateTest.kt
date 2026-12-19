/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 ui.components（resolveTextFieldVisualState、AppTextFieldVisualState、shouldShowTextFieldLabel、textFieldEmptyHint）；读取 ui/components/AppOutlinedTextField.kt 源码
[OUTPUT]: 导出 InputFieldVisualGateTest（resolveTextFieldVisualState 禁用优先于错误/聚焦的纯规则、空值仅显示 placeholder 与非空值才显示浮动 label 的纯规则，填充式输入框 surfaceElevated/1dp 描边/共享 interactionSource 焦点环/48dp 高度/error 语义/空值可访问名称与完整参数兼容、标签行始终预留高度、空值输入区垂直居中校正与内置 releaseFocusOnBack 源码门禁，3 个用例）
[POS]: test/ui/components 的输入框视觉与语义门禁。锁定 AppOutlinedTextField 保持填充式外观、紧凑触达、空值单行占位不重复显示 label、非空值浮动小标签与原有错误语义契约，防止回退到 M3 默认描边外观。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class InputFieldVisualGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOnly(path: String): String {
        val file = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    @Test
    fun text_field_visual_state_prefers_disabled_then_error_then_focus() {
        assertEquals(
            AppTextFieldVisualState.DISABLED,
            resolveTextFieldVisualState(enabled = false, isError = true, focused = true),
        )
        assertEquals(
            AppTextFieldVisualState.DISABLED,
            resolveTextFieldVisualState(enabled = false, isError = false, focused = false),
        )
        assertEquals(
            AppTextFieldVisualState.ERROR,
            resolveTextFieldVisualState(enabled = true, isError = true, focused = true),
        )
        assertEquals(
            AppTextFieldVisualState.ERROR,
            resolveTextFieldVisualState(enabled = true, isError = true, focused = false),
        )
        assertEquals(
            AppTextFieldVisualState.FOCUSED,
            resolveTextFieldVisualState(enabled = true, isError = false, focused = true),
        )
        assertEquals(
            AppTextFieldVisualState.DEFAULT,
            resolveTextFieldVisualState(enabled = true, isError = false, focused = false),
        )
    }

    @Test
    fun label_shows_only_for_non_empty_value_and_empty_hint_prefers_placeholder() {
        assertEquals(false, shouldShowTextFieldLabel(label = "网址", value = ""))
        assertEquals(false, shouldShowTextFieldLabel(label = "  ", value = "abc"))
        assertEquals(false, shouldShowTextFieldLabel(label = null, value = "abc"))
        assertEquals(true, shouldShowTextFieldLabel(label = "网址", value = "https://example.com"))

        assertEquals("输入标签名称", textFieldEmptyHint(label = "搜索标签", placeholder = "输入标签名称"))
        assertEquals("搜索标签", textFieldEmptyHint(label = "搜索标签", placeholder = null))
        assertEquals("搜索标签", textFieldEmptyHint(label = "搜索标签", placeholder = "   "))
        assertEquals("输入", textFieldEmptyHint(label = null, placeholder = "输入"))
        assertEquals(null, textFieldEmptyHint(label = " ", placeholder = null))
    }

    @Test
    fun filled_text_field_keeps_compact_surface_border_and_error_semantics() {
        val code = codeOnly("ui/components/AppOutlinedTextField.kt")
        assertTrue(
            "输入框必须改为 BasicTextField + decorationBox 填充式实现",
            code.contains("BasicTextField(") && code.contains("decorationBox = { innerTextField ->"),
        )
        assertFalse(
            "输入框不得继续使用 Material3 OutlinedTextField 或 OutlinedTextFieldDefaults",
            code.contains("material3.OutlinedTextField") || code.contains("OutlinedTextFieldDefaults"),
        )
        assertTrue(
            "填充容器必须使用 surface 底色（禁用 surfaceSunken）、shapes.small 默认圆角与 48dp 最小触达",
            code.contains("val containerColor = if (enabled) palette.surface else palette.surfaceSunken") &&
                code.contains("background(containerColor)") &&
                code.contains("shape: Shape = AppShapeControl") &&
                code.contains("heightIn(min = AppComponentTokens.TouchTarget)"),
        )
        assertTrue(
            "描边必须为 1dp 且区分错误 danger、默认 borderControl 与禁用 borderHairline 语义色",
            code.contains(".border(AppComponentTokens.HairlineWidth, borderColor, shape)") &&
                code.contains("AppTextFieldVisualState.DISABLED -> palette.borderHairline") &&
                code.contains("AppTextFieldVisualState.ERROR -> palette.danger") &&
                code.contains("AppTextFieldVisualState.DEFAULT -> palette.borderControl") &&
                code.contains("AppTextFieldVisualState.FOCUSED -> palette.borderControl"),
        )
        assertTrue(
            "支持文案使用 caption 字阶，错误文案取 danger 色",
            code.contains("style = AppTextStyles.caption") &&
                code.contains("if (isError && normalizedError != null) palette.danger else palette.textSecondary"),
        )
        assertTrue(
            "错误语义仍只关联非空 errorMessage，且保留 supportingText 错误槽",
            code.contains("errorMessage?.takeIf { it.isNotBlank() }") &&
                code.contains("modifier.semantics { error(normalizedError) }") &&
                code.contains("visibleSupporting"),
        )
        assertTrue(
            "空值只渲染 placeholder 回退提示，非空值才显示浮动 label，并通过语义保留空值可访问名称",
            code.contains("val showFloatingLabel = shouldShowTextFieldLabel(label, value)") &&
                code.contains("val emptyHint = textFieldEmptyHint(label, placeholder)") &&
                code.contains("if (accessibleLabel != null)") &&
                code.contains("if (value.isEmpty() && emptyHint != null)") &&
                code.contains("errorModifier.semantics { contentDescription = accessibleLabel }"),
        )
        assertTrue(
            "标签槽必须始终占位且未展示时透明并清空语义，避免空值/有值切换时输入框高度跳动",
            code.contains("color = if (showFloatingLabel) labelColor else AppTransparent") &&
                code.contains("Modifier.clearAndSetSemantics { }") &&
                code.contains("heightIn(min = AppComponentTokens.TouchTarget)"),
        )
        assertTrue(
            "空值态经测量标签行高用 textFieldEmptyInputOffsetPx 垂直居中校正，不改变固定高度",
            code.contains("onSizeChanged") &&
                code.contains("textFieldEmptyInputOffsetPx(") &&
                code.contains(".offset {") &&
                code.contains("IntOffset("),
        )
        assertTrue(
            "输入框必须内置 releaseFocusOnBack，在 TV/键盘下先释放焦点与软键盘，触屏透传",
            code.contains("val televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput()") &&
                code.contains(".releaseFocusOnBack(") &&
                code.contains("enabled = televisionOrKeyboardInput,") &&
                code.contains("focusManager = focusManager,") &&
                code.contains("keyboardController = keyboardController,"),
        )
        listOf(
            "label: String? = null",
            "placeholder: String? = null",
            "supportingText: String? = null",
            "errorMessage: String? = null",
            "leadingIcon: ImageVector? = null",
            "trailingIcon: (@Composable () -> Unit)? = null",
            "keyboardOptions: KeyboardOptions = KeyboardOptions.Default",
            "keyboardActions: KeyboardActions = KeyboardActions.Default",
            "enabled: Boolean = true",
            "singleLine: Boolean = true",
            "isError: Boolean = false",
            "textStyle: TextStyle = AppTextStyles.body",
        ).forEach { signaturePart ->
            assertTrue("AppOutlinedTextField 必须保持参数 API：缺少 $signaturePart", code.contains(signaturePart))
        }
        assertTrue(
            "聚焦态必须复用共享 interactionSource 经 appFocusRingForShape 按实体 shape 叠加焦点环",
            code.contains(".appFocusRingForShape(") &&
                code.contains("interactionSource = interactionSource,") &&
                code.contains("shape = shape,") &&
                code.contains("val interactionSource = remember { MutableInteractionSource() }"),
        )
        assertFalse("输入框组件不得引入内联 FontWeight", code.contains("fontWeight"))
    }
}
