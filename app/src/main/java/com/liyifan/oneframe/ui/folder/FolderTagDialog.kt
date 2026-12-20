/*
[INPUT]: 依赖 Compose foundation（selection.triStateToggleable、interaction.MutableInteractionSource、布局/PaddingValues/imePadding、键盘选项/动作）、Material3（Icon、Text）、语义（Role、liveRegion、contentDescription、heading）、focus、runtime（含 DisposableEffect、rememberUpdatedState）、ui.platform.LocalFocusManager、ui.state.ToggleableState、pluralStringResource/stringResource 与 R.string/R.plurals 的 folder_* 资源；依赖同包 FolderTagUiState、FolderTagError、folderTagErrorMessage；依赖 domain（TagPolicy、TagSelection、TagSummary）、ui.components（AppBottomSheet、AppButton、AppButtonOptions、AppButtonVariant、AppTextField、AppTextFieldOptions、AppSpinner、AppSpinnerDefaults、AppStatusMessage、AppMessageSeverity、AppShapeSmall、ChoiceChip、LocalAppHaptics、HapticTier、initialFocusGroup、rememberInitialScreenFocusRequester、rememberTelevisionOrKeyboardInput、moveFocusOrClear、restoreFocusOrFallback）、ui.theme（AppIconSize、AppIcons、AppList、AppSize、AppSpacing、AppTextStyles、Spacing、appDesignPalette、rememberAppFocusIndicationForShape、tabular）
[OUTPUT]: 导出 internal FolderTagDialog（多选/单媒体打标签底部弹层：W0 AppBottomSheet 容器可下滑关闭，预设标签多选芯片（复用共享 ChoiceChip 并传入 enabled，不存在时一键创建并关联）、快速新建输入（AppTextField 持久 label 与内联错误提示）与错误状态条、标签三态行列表、媒体计数（等宽数字）、关闭按钮；可选 returnFocusRequester 在关闭/取消后经父窗口归还焦点，失败 moveFocusOrClear 兜底）
[POS]: ui/folder 的批量/单媒体标签底部弹层。经 W0 AppBottomSheet 呈现（顶角 24dp、surface 底、拖柄由弹层自带，可下滑关闭）；仅在尚无任何标签时显示快捷预设芯片并标明点击即创建；单条媒体（selectedMediaIds.size == 1）副标题显示独立简短文案「点按标签添加或移除」，仅多选保留三态说明；新建输入行与按钮统一顶对齐（Alignment.Top）且按钮沿用 AppButton 默认 48dp 触控高度；新建错误状态经 rememberSaveable 保留错误名并由 AppTextField errorMessage 内联展示；新建输入框统一走 AppTextField，支持 IME 完成提交，失败时聚焦输入框并保留输入，新建成功时仅触屏清焦点、TV/键盘保持输入框焦点；弹层内容 lambda 内读取自身 LocalFocusManager 操作 clearFocus 与 moveFocusOrClear 兜底；可选 returnFocusRequester 在弹层销毁时经父窗口 restoreFocusOrFallback 归还焦点；标签行经独立 MutableInteractionSource 与 rememberAppFocusIndicationForShape(AppShapeSmall) 接入共享焦点环并保持 Role.Checkbox，点击经 LocalAppHaptics 触发 SELECT 触觉；单一 Column 承载标题/预设/输入/标签项/关闭按钮，整段滚动由 AppBottomSheet 自身承担；标签行三态切换、初始焦点与 focusRestorer 保持不变。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.TagPolicy
import com.liyifan.oneframe.domain.TagSelection
import com.liyifan.oneframe.domain.TagSummary
import com.liyifan.oneframe.ui.components.AppBottomSheet
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonOptions
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.components.AppMessageSeverity
import com.liyifan.oneframe.ui.components.AppShapeSmall
import com.liyifan.oneframe.ui.components.AppSpinner
import com.liyifan.oneframe.ui.components.AppSpinnerDefaults
import com.liyifan.oneframe.ui.components.AppStatusMessage
import com.liyifan.oneframe.ui.components.AppTextField
import com.liyifan.oneframe.ui.components.AppTextFieldOptions
import com.liyifan.oneframe.ui.components.ChoiceChip
import com.liyifan.oneframe.ui.components.HapticTier
import com.liyifan.oneframe.ui.components.LocalAppHaptics
import com.liyifan.oneframe.ui.components.initialFocusGroup
import com.liyifan.oneframe.ui.components.moveFocusOrClear
import com.liyifan.oneframe.ui.components.rememberInitialScreenFocusRequester
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.components.restoreFocusOrFallback
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppList
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndicationForShape
import com.liyifan.oneframe.ui.theme.tabular

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FolderTagDialog(
    state: FolderTagUiState,
    onDismiss: () -> Unit,
    onToggleTag: (Long) -> Unit,
    onCreateTag: (String, (FolderTagError?) -> Unit) -> Unit,
    returnFocusRequester: FocusRequester? = null,
) {
    val palette = appDesignPalette
    var newTagName by rememberSaveable { mutableStateOf("") }
    var createErrorName by rememberSaveable { mutableStateOf<String?>(null) }
    val createError: FolderTagError? = createErrorName?.let { name ->
        FolderTagError.entries.firstOrNull { error -> error.name == name }
    }
    val setCreateError: (FolderTagError?) -> Unit = { error -> createErrorName = error?.name }
    val televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput()
    val currentReturnFocusRequester by rememberUpdatedState(returnFocusRequester)
    val currentTelevisionOrKeyboardInput by rememberUpdatedState(televisionOrKeyboardInput)
    val newTagFocusRequester = remember { FocusRequester() }
    val loadingLabel = stringResource(R.string.folder_tag_loading)
    val initialFocusRequester = rememberInitialScreenFocusRequester(
        isReady = !state.loading,
        key = "folder-tag-dialog",
    )
    val interactionEnabled = !state.loading && !state.creating && state.pendingTagIds.isEmpty()
    val createErrorText = when (val error = createError) {
        null -> null
        else -> folderTagErrorMessage(error)
    }
    val stateErrorText = when (val error = state.error) {
        null -> null
        else -> folderTagErrorMessage(error)
    }

    AppBottomSheet(onDismissRequest = onDismiss) {
        val dialogFocusManager = LocalFocusManager.current
        val requestNewTagFocus: () -> Unit = {
            runCatching { newTagFocusRequester.requestFocus() }.onFailure {
                dialogFocusManager.moveFocusOrClear()
            }
        }
        val submitNewTag: () -> Unit = {
            if (interactionEnabled) {
                onCreateTag(newTagName) { error ->
                    if (error == null) {
                        newTagName = ""
                        setCreateError(null)
                        if (televisionOrKeyboardInput) {
                            requestNewTagFocus()
                        } else {
                            dialogFocusManager.clearFocus()
                        }
                    } else {
                        setCreateError(error)
                        requestNewTagFocus()
                    }
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .focusRestorer()
                .initialFocusGroup(initialFocusRequester),
        ) {
            Text(
                text = stringResource(R.string.folder_tag_dialog_title),
                style = AppTextStyles.title,
                color = palette.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(AppSpacing.sheetTitleGap))
            val subtitleText = if (state.selectedMediaIds.size == 1) {
                stringResource(R.string.folder_tag_dialog_subtitle_single)
            } else {
                pluralStringResource(
                    R.plurals.folder_tag_dialog_subtitle,
                    state.selectedMediaIds.size,
                    state.selectedMediaIds.size,
                )
            }
            Text(
                text = subtitleText,
                style = AppTextStyles.caption.tabular(),
                color = palette.textSecondary,
            )
            Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
            if (state.tags.isEmpty()) {
                Text(
                    text = stringResource(R.string.folder_tag_presets_title),
                    style = AppTextStyles.label,
                    color = palette.textSecondary,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(Spacing.s8))
                val presetNames = listOf(
                    stringResource(R.string.folder_tag_preset_1),
                    stringResource(R.string.folder_tag_preset_2),
                    stringResource(R.string.folder_tag_preset_3),
                    stringResource(R.string.folder_tag_preset_4),
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                    verticalArrangement = Arrangement.spacedBy(Spacing.s8),
                ) {
                    presetNames.forEach { presetName ->
                        TagPresetChip(
                            text = stringResource(
                                R.string.folder_tag_preset_create_format,
                                presetName,
                            ),
                            selected = false,
                            enabled = interactionEnabled,
                            onClick = {
                                onCreateTag(presetName) { error ->
                                    if (error == null) {
                                        setCreateError(null)
                                    } else {
                                        setCreateError(error)
                                        requestNewTagFocus()
                                    }
                                }
                            },
                        )
                    }
                }
                Spacer(Modifier.height(Spacing.s8))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
                verticalAlignment = Alignment.Top,
            ) {
                AppTextField(
                    value = newTagName,
                    onValueChange = {
                        newTagName = it
                        setCreateError(null)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(newTagFocusRequester),
                    options = AppTextFieldOptions(
                        label = stringResource(R.string.folder_tag_new_label),
                        placeholder = stringResource(R.string.folder_tag_new_placeholder),
                        errorMessage = createErrorText,
                        enabled = interactionEnabled,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submitNewTag() }),
                    ),
                )
                AppButton(
                    text = stringResource(R.string.folder_tag_add),
                    onClick = submitNewTag,
                    options = AppButtonOptions(
                        enabled = interactionEnabled,
                        loading = state.creating,
                    ),
                )
            }
            if (stateErrorText != null) {
                AppStatusMessage(
                    text = stateErrorText,
                    severity = AppMessageSeverity.ERROR,
                    modifier = Modifier.padding(top = Spacing.s4),
                )
            }
            when {
                state.loading -> {
                    Spacer(Modifier.height(AppSpacing.controlGap))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(AppSize.LoadingStateMinHeight)
                            .semantics(mergeDescendants = true) {
                                contentDescription = loadingLabel
                                liveRegion = LiveRegionMode.Polite
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        AppSpinner(
                            size = AppSpinnerDefaults.MediumSize,
                            strokeWidth = AppSpinnerDefaults.MediumStroke,
                            color = palette.accent,
                        )
                    }
                }

                state.tags.isEmpty() -> {
                    Text(
                        text = stringResource(R.string.folder_tag_empty),
                        style = AppTextStyles.body,
                        color = palette.textSecondary,
                        modifier = Modifier.padding(vertical = Spacing.s24),
                    )
                }

                else -> {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        state.tags.forEach { tag ->
                            FolderTagRow(
                                tag = tag,
                                selection = TagPolicy.tagSelectionState(
                                    selectedMediaIds = state.selectedMediaIds,
                                    tagIdsByMedia = state.tagIdsByMedia,
                                    tagId = tag.id,
                                ),
                                enabled = interactionEnabled,
                                onClick = { onToggleTag(tag.id) },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(AppSpacing.controlGap))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                AppButton(
                    text = stringResource(R.string.folder_tag_close),
                    onClick = onDismiss,
                    variant = AppButtonVariant.Ghost,
                )
            }
        }
    }
    val parentFocusManager = LocalFocusManager.current
    DisposableEffect(Unit) {
        onDispose {
            if (!currentTelevisionOrKeyboardInput) return@onDispose
            val requester = currentReturnFocusRequester ?: return@onDispose
            parentFocusManager.restoreFocusOrFallback(requester)
        }
    }
}

@Composable
private fun FolderTagRow(
    tag: TagSummary,
    selection: TagSelection,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val palette = appDesignPalette
    val toggleState = when (selection) {
        TagSelection.ALL -> ToggleableState.On
        TagSelection.SOME -> ToggleableState.Indeterminate
        TagSelection.NONE -> ToggleableState.Off
    }
    val icon = when (selection) {
        TagSelection.ALL -> AppIcons.CheckBox
        TagSelection.SOME -> AppIcons.IndeterminateCheckBox
        TagSelection.NONE -> AppIcons.CheckBoxOutlineBlank
    }
    val iconTint = when (selection) {
        TagSelection.ALL, TagSelection.SOME -> palette.accent
        TagSelection.NONE -> palette.textTertiary
    }
    val shape = AppShapeSmall
    val interactionSource = remember { MutableInteractionSource() }
    val focusIndication = rememberAppFocusIndicationForShape(
        shape = shape,
        drawPressOverlay = true,
    )
    val haptics = LocalAppHaptics.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .triStateToggleable(
                state = toggleState,
                interactionSource = interactionSource,
                indication = focusIndication,
                onClick = {
                    haptics.perform(HapticTier.SELECT)
                    onClick()
                },
                enabled = enabled,
                role = Role.Checkbox,
            )
            .heightIn(min = AppList.rowMinHeight)
            .padding(horizontal = Spacing.s4, vertical = Spacing.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(AppIconSize.nav),
        )
        Spacer(Modifier.width(Spacing.s12))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = tag.name,
                style = AppTextStyles.item,
                color = palette.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(AppSpacing.tightGap))
            Text(
                text = pluralStringResource(
                    R.plurals.folder_tag_row_media_count,
                    tag.mediaCount,
                    tag.mediaCount,
                ),
                style = AppTextStyles.caption.tabular(),
                color = palette.textTertiary,
            )
        }
    }
}

@Composable
private fun TagPresetChip(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    ChoiceChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        role = Role.Button,
    ) {
        Text(
            text = text,
            style = AppTextStyles.label,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
