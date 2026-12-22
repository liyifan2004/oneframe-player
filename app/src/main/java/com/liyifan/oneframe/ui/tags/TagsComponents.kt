/*
[INPUT]: 依赖 Compose foundation（布局、键盘选项/动作、verticalScroll/rememberScrollState）、Material3（Icon、MaterialTheme、Text）、图标（Close、Search、SearchOff、Edit、DeleteOutline）、focus、platform（LocalFocusManager、LocalSoftwareKeyboardController）、ui.res.stringResource 与 R.string 的 tags_* 字符串资源、ui.components（AppCardContainer、AppOutlinedTextField、AppPrimaryButton、EmptyState）、ui.theme（AppSpacing、Spacing、appColors）、domain（TagPolicy、TagSummary）；焦点控件复用 ui.components 的 AppFocusIconButton
[OUTPUT]: 导出内部 TagRow（标签行，经 AppCardContainer 渲染）、TagsSearchField（带持久可见标签与可访问名称的标签搜索输入框）与 TagsSearchEmptyState（无匹配空态）
[POS]: ui/tags 的展示组件层。TagsScreen 渲染标签搜索框（清除/提交后焦点保留输入框，TV/键盘 Back 先释放焦点）、可滚动并消费 bottomInset/IME 的无匹配搜索空态（标题说明由 EmptyState 统一播报）与两行标题标签卡片行（复数媒体数采用等宽数字，编辑与删除相邻 48dp 图标按钮间距 AppSpacing.controlGap 8dp，编辑与删除图标常态统一 textSecondary、禁用态 textTertiary，仅删除确认弹窗的确认操作保留 appDesignPalette.danger 危险色），仅接收状态与回调；搜索框与编辑弹窗统一走 AppOutlinedTextField，以 label「搜索标签」作为空值可访问名称并配占位提示「输入标签名称」。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.tags

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.TagPolicy
import com.liyifan.oneframe.domain.TagSummary
import com.liyifan.oneframe.ui.components.AppCardContainer
import com.liyifan.oneframe.ui.components.AppFocusIconButton
import com.liyifan.oneframe.ui.components.AppOutlinedTextField
import com.liyifan.oneframe.ui.components.AppPrimaryButton
import com.liyifan.oneframe.ui.components.EmptyState
import com.liyifan.oneframe.ui.components.releaseFocusOnBack
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.tabular

@Composable
internal fun TagsSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput()
    val focusRequester = remember { FocusRequester() }
    AppOutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier
            .fillMaxWidth()
            .releaseFocusOnBack(
                enabled = televisionOrKeyboardInput,
                focusManager = focusManager,
                keyboardController = keyboardController,
            )
            .focusRequester(focusRequester),
        label = stringResource(R.string.tags_search_placeholder),
        placeholder = stringResource(R.string.tags_search_placeholder_hint),
        leadingIcon = AppIcons.Search,
        leadingIconContentDescription = null,
        trailingIcon = {
            if (query.isNotEmpty()) {
                AppFocusIconButton(
                    onClick = {
                        onClearQuery()
                        runCatching { focusRequester.requestFocus() }
                    },
                    tooltip = stringResource(R.string.tags_clear_search),
                ) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = stringResource(R.string.tags_clear_search),
                        tint = appColors.textSecondary,
                        modifier = Modifier.size(AppIconSize.nav),
                    )
                }
            }
        },
        singleLine = true,
        shape = MaterialTheme.shapes.small,
        textStyle = MaterialTheme.typography.bodyMedium,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(
            onSearch = {
                keyboardController?.hide()
                runCatching { focusRequester.requestFocus() }
            },
        ),
    )
}

@Composable
internal fun TagsSearchEmptyState(
    query: String,
    onClearSearch: () -> Unit,
    modifier: Modifier = Modifier,
    bottomInset: Dp = Spacing.none,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = bottomInset),
        contentAlignment = Alignment.Center,
    ) {
        EmptyState(
            icon = AppIcons.SearchOff,
            title = stringResource(R.string.tags_search_empty_title),
            description = stringResource(
                R.string.tags_search_empty_description_format,
                TagPolicy.normalizeName(query),
            ),
            action = {
                AppPrimaryButton(
                    text = stringResource(R.string.tags_clear_search),
                    onClick = onClearSearch,
                )
            },
        )
    }
}

@Composable
internal fun TagRow(
    tag: TagSummary,
    enabled: Boolean,
    onEdit: (FocusRequester) -> Unit,
    onDelete: (FocusRequester) -> Unit,
) {
    val editFocusRequester = remember { FocusRequester() }
    val deleteFocusRequester = remember { FocusRequester() }
    AppCardContainer(padding = Spacing.none) {
        Row(
            modifier = Modifier.padding(
                start = Spacing.s16,
                end = Spacing.s4,
                top = Spacing.s8,
                bottom = Spacing.s8,
            ),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tag.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = appColors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(AppSpacing.tightGap))
                Text(
                    text = pluralStringResource(
                        R.plurals.tags_media_count_format,
                        tag.mediaCount,
                        tag.mediaCount,
                    ),
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = appColors.textTertiary,
                )
            }
            AppFocusIconButton(
                onClick = { onEdit(editFocusRequester) },
                enabled = enabled,
                modifier = Modifier.focusRequester(editFocusRequester),
                tooltip = stringResource(R.string.tags_edit_content_description_format, tag.name),
            ) {
                Icon(
                    imageVector = AppIcons.Edit,
                    contentDescription = stringResource(
                        R.string.tags_edit_content_description_format,
                        tag.name,
                    ),
                    tint = if (enabled) appColors.textSecondary else appColors.textTertiary,
                    modifier = Modifier.size(AppIconSize.nav),
                )
            }
            AppFocusIconButton(
                onClick = { onDelete(deleteFocusRequester) },
                enabled = enabled,
                modifier = Modifier.focusRequester(deleteFocusRequester),
                tooltip = stringResource(R.string.tags_delete_content_description_format, tag.name),
            ) {
                Icon(
                    imageVector = AppIcons.DeleteOutline,
                    contentDescription = stringResource(
                        R.string.tags_delete_content_description_format,
                        tag.name,
                    ),
                    tint = if (enabled) appColors.textSecondary else appColors.textTertiary,
                    modifier = Modifier.size(AppIconSize.nav),
                )
            }
        }
    }
}
