/*
[INPUT]: 依赖 Compose foundation（background/Box/Row/fillMaxWidth/height/heightIn/padding/Spacer）、Material3.Text、runtime.Composable、ui.semantics（heading、contentDescription、semantics）、ui.text.style.TextOverflow、ui.res（pluralStringResource、stringResource）与 R.string/R.plurals 导入页资源；依赖 ui.components（AppBottomSheet、AppTextButton）、ui.theme（appDesignPalette、AppComponentTokens、AppSize、AppSpacing、AppTextStyles、Spacing）；依赖同包 ImportModels（SelectedFolderEntry、ImportBodyContext 等）
[OUTPUT]: 导出 internal ImportSelectedFoldersSheetHost（可下滑关闭的 AppBottomSheet 已选清单弹层挂载）与 internal SelectedFoldersSheetContent；文件内私有 SelectedFolderSheetRow（相对路径两行省略与移除读屏描述）
[POS]: ui/importflow 的已选文件夹清单弹层。ImportContentScaffold 末尾挂载 ImportSelectedFoldersSheetHost；逐行展示相对根路径并可点击移除，底栏管理入口打开弹层，弹层关闭由焦点效果归还管理按钮焦点。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.components.AppBottomSheet
import com.liyifan.oneframe.ui.components.AppTextButton
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

@Composable
internal fun ImportSelectedFoldersSheetHost(
    input: ImportContentInput,
    derived: ImportContentDerived,
    local: ImportContentLocalState,
) {
    if (!local.showSelectedFoldersSheet) return
    val onToggleSelection = input.actions.onToggleSelection
    AppBottomSheet(
        onDismissRequest = { local.showSelectedFoldersSheet = false },
    ) {
        SelectedFoldersSheetContent(
            entries = derived.selectedFolderEntries,
            enabled = !input.uiState.isImporting,
            onRemove = { path -> onToggleSelection(path) },
            onClose = { local.showSelectedFoldersSheet = false },
        )
    }
}

@Composable
internal fun SelectedFoldersSheetContent(
    entries: List<SelectedFolderEntry>,
    enabled: Boolean,
    onRemove: (String) -> Unit,
    onClose: () -> Unit,
) {
    val palette = appDesignPalette
    Text(
        text = pluralStringResource(
            R.plurals.import_selected_folders_dialog_title,
            entries.size,
            entries.size,
        ),
        style = AppTextStyles.title,
        color = palette.textPrimary,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(AppSpacing.blockGap))
    entries.forEachIndexed { index, entry ->
        SelectedFolderSheetRow(
            entry = entry,
            enabled = enabled,
            onRemove = onRemove,
        )
        if (index < entries.lastIndex) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(AppComponentTokens.HairlineWidth)
                    .background(palette.borderHairline),
            )
        }
    }
    Spacer(Modifier.height(AppSpacing.blockGap))
    AppTextButton(
        onClick = onClose,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppSize.TouchTarget),
    ) {
        Text(
            text = stringResource(R.string.import_close),
            style = AppTextStyles.label,
            color = palette.textSecondary,
        )
    }
}

@Composable
private fun SelectedFolderSheetRow(
    entry: SelectedFolderEntry,
    enabled: Boolean,
    onRemove: (String) -> Unit,
) {
    val palette = appDesignPalette
    val removeDescription = stringResource(
        R.string.import_selected_folder_remove_description,
        entry.relativePath,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = entry.relativePath,
            style = AppTextStyles.item,
            color = palette.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        AppTextButton(
            onClick = { onRemove(entry.path) },
            enabled = enabled,
            modifier = Modifier
                .heightIn(min = AppSize.TouchTarget)
                .semantics { contentDescription = removeDescription },
        ) {
            Text(
                text = stringResource(R.string.import_selected_folder_remove),
                style = AppTextStyles.label,
                color = if (enabled) palette.textSecondary else palette.textTertiary,
            )
        }
    }
}
