/*
[INPUT]: 依赖 Compose foundation（layout）、Material3（Box/HorizontalDivider/Icon/Text）、runtime（mutableStateOf/remember/getValue/setValue）、ui.graphics.vector.ImageVector、semantics（stateDescription）、ui.focus（FocusRequester/focusRequester）、ui.theme（AppComponentTokens、AppIconSize、AppIcons? 无、AppTextStyles、Spacing、appDesignPalette）；菜单容器与菜单项复用同包 AppDropdownMenu/AppDropdownMenuItem，触发按钮复用同包 AppFocusIconButton
[OUTPUT]: 导出 AppPlayQueueMenuItem（标签、图标、回调、可选 stateDescription、启用态与破坏性着色）与 AppPlayQueueMenu（触发图标按钮、状态描述、可选 visible/外部 triggerFocusRequester 与按组分隔的菜单项列表）
[POS]: ui/components 的共享播放队列菜单。目录与收藏顶栏唯一播放/导出/导入/清除菜单实现：48dp 中性 textSecondary 图标触发按钮（24dp 图标、长按说明 tooltip）以 stateDescription 播报当前可见条数，AppDropdownMenu 按组渲染 AppDropdownMenuItem（44dp 项、20dp 图标、body 文字、可选 stateDescription、禁用态 textTertiary 与破坏项 danger），组间以 borderHairline 发丝分隔线分区，关闭后经 returnFocusRequester 把焦点归还触发按钮；全部文案与复数描述由调用方按页面资源传入，只接受状态与回调，不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

data class AppPlayQueueMenuItem(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val stateDescription: String? = null,
    val enabled: Boolean = true,
    val destructive: Boolean = false,
)

@Composable
internal fun AppPlayQueueMenu(
    triggerIcon: ImageVector,
    triggerContentDescription: String,
    triggerStateDescription: String,
    groups: List<List<AppPlayQueueMenuItem>>,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    triggerFocusRequester: FocusRequester? = null,
) {
    if (!visible) return
    val palette = appDesignPalette
    var menuExpanded by remember { mutableStateOf(false) }
    val localTriggerFocusRequester = remember { FocusRequester() }
    val resolvedTriggerFocusRequester = triggerFocusRequester ?: localTriggerFocusRequester
    val visibleGroups = groups.filter { group -> group.isNotEmpty() }
    Box(modifier = modifier) {
        AppFocusIconButton(
            onClick = { menuExpanded = true },
            modifier = Modifier
                .size(AppComponentTokens.IconButtonSize)
                .focusRequester(resolvedTriggerFocusRequester)
                .semantics {
                    stateDescription = triggerStateDescription
                },
            tooltip = triggerContentDescription,
        ) {
            Icon(
                imageVector = triggerIcon,
                contentDescription = triggerContentDescription,
                tint = palette.textSecondary,
                modifier = Modifier.size(AppIconSize.nav),
            )
        }
        AppDropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            returnFocusRequester = resolvedTriggerFocusRequester,
        ) {
            visibleGroups.forEachIndexed { groupIndex, group ->
                if (groupIndex > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = Spacing.s4),
                        color = palette.borderHairline,
                    )
                }
                group.forEach { item ->
                    val itemStateDescription = item.stateDescription
                    val textColor = when {
                        item.destructive -> palette.danger
                        !item.enabled -> palette.textTertiary
                        else -> palette.textPrimary
                    }
                    val iconTint = when {
                        item.destructive -> palette.danger
                        !item.enabled -> palette.textTertiary
                        else -> palette.textSecondary
                    }
                    AppDropdownMenuItem(
                        enabled = item.enabled,
                        destructive = item.destructive,
                        modifier = Modifier.then(
                            if (itemStateDescription != null) {
                                Modifier.semantics { stateDescription = itemStateDescription }
                            } else {
                                Modifier
                            },
                        ),
                        text = {
                            Text(
                                text = item.label,
                                style = AppTextStyles.body,
                                color = textColor,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier.size(AppIconSize.control),
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            item.onClick()
                        },
                    )
                }
            }
        }
    }
}
