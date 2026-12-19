/*
[INPUT]: 依赖 Compose foundation（BasicTextField、interaction.MutableInteractionSource/collectIsFocusedAsState、background/border/clip、offset、布局、shape.Shape）、Material3（Icon/Text/LocalContentColor）、runtime（Composable/CompositionLocalProvider/getValue/setValue/mutableIntStateOf/remember）、foundation 文本键盘（KeyboardOptions/KeyboardActions）、ui.graphics（Color、SolidColor、ImageVector）、ui.layout.onSizeChanged、ui.platform（LocalFocusManager、LocalSoftwareKeyboardController）、ui.semantics（clearAndSetSemantics、contentDescription、error、semantics）、ui.text.TextStyle、ui.unit.IntOffset、同包 appFocusRingForShape/rememberTelevisionOrKeyboardInput/releaseFocusOnBack、ui.theme（AppComponentTokens、AppSpacing、AppTextStyles、AppTransparent、Spacing、appDesignPalette）
[OUTPUT]: 导出 AppOutlinedTextField 统一输入框组件与 internal 纯规则 resolveTextFieldVisualState、shouldShowTextFieldLabel、textFieldEmptyHint、textFieldEmptyInputOffsetPx；surface 填充容器（禁用 surfaceSunken）、1dp borderControl/danger/borderHairline 描边、radiusControl 12dp 圆角、48dp 最小高度、聚焦时经共享 interactionSource 与 appFocusRingForShape 按实体 shape 叠加 2dp focusRing 焦点环（TV/键盘 3dp）、可选 label/placeholder/supportingText/errorMessage/leading/trailing 图标、IME/键盘动作、禁用态与 error 语义关联、内置 TV/键盘 Back/Escape 释放焦点与软键盘；输入文字 AppTextStyles.body、标签/占位/支持文案 AppTextStyles.caption，label 行始终预留固定结构高度
[POS]: ui/components 的唯一输入框入口。搜索框、重命名与网络地址弹窗、标签输入等统一经 BasicTextField + decorationBox 绘制填充式外观，保持调用方传入 modifier 上的 focusRequester/semantics/liveRegion；聚焦态复用 BasicTextField 的 interactionSource 经 appFocusRingForShape 在输入框容器上绘制焦点环并随输入模式增强，与错误 danger 描边语义分离；候选 label 存在时始终渲染同一行高的小标签槽（未展示时以 AppTransparent 完全透明占位且 clearAndSetSemantics 清空语义），使空值/有值/聚焦切换时输入框高度稳定不跳动；空值仅渲染一行 placeholder（无 placeholder 时回退 label），非空时标签槽显示 label，空值态通过语义 contentDescription 保留 label 可访问名称；内置 Modifier.releaseFocusOnBack；error 语义只取非空 errorMessage。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.AppTransparent
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

internal enum class AppTextFieldVisualState {
    DISABLED,
    ERROR,
    FOCUSED,
    DEFAULT,
}

internal fun resolveTextFieldVisualState(
    enabled: Boolean,
    isError: Boolean,
    focused: Boolean,
): AppTextFieldVisualState = when {
    !enabled -> AppTextFieldVisualState.DISABLED
    isError -> AppTextFieldVisualState.ERROR
    focused -> AppTextFieldVisualState.FOCUSED
    else -> AppTextFieldVisualState.DEFAULT
}

/** 输入框浮动小标签仅在已有输入值时显示，空值态改用 placeholder 避免双行重复。 */
internal fun shouldShowTextFieldLabel(label: String?, value: String): Boolean = !label.isNullOrBlank() && value.isNotEmpty()

/** 输入框空值提示：优先 placeholder，缺省回退 label，保持字段用途可见。 */
internal fun textFieldEmptyHint(label: String?, placeholder: String?): String? = placeholder?.takeIf { it.isNotBlank() } ?: label?.takeIf { it.isNotBlank() }

/**
 * 空值输入区垂直校正位移（像素）：空值态透明标签槽仍占位以稳定高度，
 * 将输入区上移标签行高一半即可与前置图标及整行垂直中心对齐；非空值或标签未测量时不偏移。
 */
internal fun textFieldEmptyInputOffsetPx(labelHeightPx: Int, showFloatingLabel: Boolean): Int = if (showFloatingLabel || labelHeightPx <= 0) 0 else -(labelHeightPx / 2)

@Composable
fun AppOutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    isError: Boolean = false,
    label: String? = null,
    placeholder: String? = null,
    supportingText: String? = null,
    errorMessage: String? = null,
    leadingIcon: ImageVector? = null,
    leadingIconContentDescription: String? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    textStyle: TextStyle = AppTextStyles.body,
    shape: Shape = AppShapeControl,
) {
    val palette = appDesignPalette
    val normalizedError = errorMessage?.takeIf { it.isNotBlank() }
    val visibleSupporting = when {
        isError && normalizedError != null -> normalizedError
        else -> supportingText
    }
    val errorModifier = if (isError && normalizedError != null) {
        modifier.semantics { error(normalizedError) }
    } else {
        modifier
    }
    val accessibleLabel = label?.takeIf { it.isNotBlank() }
    val fieldModifier = if (accessibleLabel != null && value.isEmpty()) {
        errorModifier.semantics { contentDescription = accessibleLabel }
    } else {
        errorModifier
    }
    val showFloatingLabel = shouldShowTextFieldLabel(label, value)
    val emptyHint = textFieldEmptyHint(label, placeholder)
    var labelHeightPx by remember(accessibleLabel) { mutableIntStateOf(0) }
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val visualState = resolveTextFieldVisualState(
        enabled = enabled,
        isError = isError,
        focused = focused,
    )
    val containerColor = if (enabled) palette.surface else palette.surfaceSunken
    val borderColor = when (visualState) {
        AppTextFieldVisualState.DISABLED -> palette.borderHairline
        AppTextFieldVisualState.ERROR -> palette.danger
        AppTextFieldVisualState.FOCUSED -> palette.borderControl
        AppTextFieldVisualState.DEFAULT -> palette.borderControl
    }
    val labelColor = when (visualState) {
        AppTextFieldVisualState.DISABLED -> palette.textTertiary
        AppTextFieldVisualState.ERROR -> palette.danger
        AppTextFieldVisualState.FOCUSED -> palette.textSecondary
        AppTextFieldVisualState.DEFAULT -> palette.textTertiary
    }
    val iconTint = when (visualState) {
        AppTextFieldVisualState.DISABLED -> palette.textTertiary
        AppTextFieldVisualState.ERROR -> palette.danger
        else -> palette.textSecondary
    }
    val textColor = if (enabled) palette.textPrimary else palette.textTertiary
    val supportingColor = if (isError && normalizedError != null) palette.danger else palette.textSecondary
    val televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val builtInFieldModifier = fieldModifier.releaseFocusOnBack(
        enabled = televisionOrKeyboardInput,
        focusManager = focusManager,
        keyboardController = keyboardController,
    )
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = builtInFieldModifier,
        enabled = enabled,
        singleLine = singleLine,
        textStyle = textStyle.copy(color = textColor),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        interactionSource = interactionSource,
        cursorBrush = SolidColor(if (isError) palette.danger else palette.accent),
        decorationBox = { innerTextField ->
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppComponentTokens.TouchTarget)
                        .clip(shape)
                        .background(containerColor)
                        .border(AppComponentTokens.HairlineWidth, borderColor, shape)
                        .appFocusRingForShape(
                            interactionSource = interactionSource,
                            shape = shape,
                        )
                        .padding(horizontal = Spacing.s12),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (leadingIcon != null) {
                        Icon(
                            imageVector = leadingIcon,
                            contentDescription = leadingIconContentDescription,
                            tint = iconTint,
                            modifier = Modifier.size(AppComponentTokens.FieldLeadingIconSize),
                        )
                        Spacer(Modifier.width(Spacing.s8))
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = Spacing.s8),
                    ) {
                        if (accessibleLabel != null) {
                            Text(
                                text = accessibleLabel,
                                style = AppTextStyles.caption,
                                color = if (showFloatingLabel) labelColor else AppTransparent,
                                modifier = Modifier
                                    .onSizeChanged { size ->
                                        labelHeightPx = size.height
                                    }
                                    .then(
                                        if (showFloatingLabel) {
                                            Modifier
                                        } else {
                                            Modifier.clearAndSetSemantics { }
                                        },
                                    ),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .offset {
                                    IntOffset(
                                        x = 0,
                                        y = textFieldEmptyInputOffsetPx(
                                            labelHeightPx = labelHeightPx,
                                            showFloatingLabel = showFloatingLabel,
                                        ),
                                    )
                                },
                        ) {
                            if (value.isEmpty() && emptyHint != null) {
                                Text(
                                    text = emptyHint,
                                    style = AppTextStyles.caption,
                                    color = palette.textTertiary,
                                )
                            }
                            innerTextField()
                        }
                    }
                    if (trailingIcon != null) {
                        Spacer(Modifier.width(AppSpacing.tightGap))
                        CompositionLocalProvider(LocalContentColor provides iconTint) {
                            trailingIcon()
                        }
                    }
                }
                if (visibleSupporting != null) {
                    Text(
                        text = visibleSupporting,
                        style = AppTextStyles.caption,
                        color = supportingColor,
                        modifier = Modifier.padding(start = Spacing.s12, top = Spacing.s4),
                    )
                }
            }
        },
    )
}
