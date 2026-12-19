/*
[INPUT]: 依赖 Compose foundation（background、layout.BoxWithConstraints/Column/Spacer/fillMaxWidth/heightIn/padding/size/verticalScroll、rememberScrollState、Arrangement）、Material3（Icon、Text、MaterialTheme）、runtime.Composable、graphics（Color、vector.ImageVector）、semantics（LiveRegionMode、heading、liveRegion、semantics）、text.style.TextAlign、ui.unit.Dp；依赖 ui.theme（appDesignPalette、AppComponentTokens、AppIconSize、AppSpacing、AppTextStyles、Spacing）与同包 ui.theme.AppIcons
[OUTPUT]: 导出 EmptyState 空状态/错误状态统一组件（56dp surfaceSunken 容器圆角 radiusCard、32dp 图标、图标与标题间距 16dp、heading 标题与 caption 说明、错误 danger 与警告 warning 语义色、居中且在有界高度内可滚动；标题与说明合并为单一 polite liveRegion 语义节点，操作区独立于朗读节点）、EmptyStateTone 枚举与 internal resolveEmptyStateTone 纯规则
[POS]: ui/components 的空状态统一组件。首页空库、目录空状态/不存在、导入权限与空扫描、播放器加载失败共用，保证间距与层级一致；图标默认 textSecondary 中性色，ErrorOutline 自动取 danger、WarningAmber 自动取 warning，强调色只留给主操作；标题+说明在内部合并节点以 polite liveRegion 单次播报，操作区独立于朗读节点；有界高度下垂直居中并允许滚动，位于滚动容器内时不嵌套滚动；调用方 modifier 只承载布局与调用方语义。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppDesignPalette
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

/** 空态图标测试定位标签。 */
internal const val EMPTY_STATE_ICON_TEST_TAG = "empty-state-icon"

/** 空态语义色档：错误用 danger、警告用 warning，其余中性。 */
enum class EmptyStateTone {
    NEUTRAL,
    ERROR,
    WARNING,
}

/** 未显式指定档位时按图标语义解析：ErrorOutline 视为错误、WarningAmber 视为警告。 */
internal fun resolveEmptyStateTone(icon: ImageVector, requested: EmptyStateTone): EmptyStateTone = when {
    requested != EmptyStateTone.NEUTRAL -> requested
    icon == AppIcons.ErrorOutline -> EmptyStateTone.ERROR
    icon == AppIcons.WarningAmber -> EmptyStateTone.WARNING
    else -> EmptyStateTone.NEUTRAL
}

/** 解析图标前景色：调用方显式覆盖优先，否则错误取 danger、警告取 warning、其余中性次级色。 */
internal fun resolveEmptyStateTint(
    iconTint: Color,
    tone: EmptyStateTone,
    palette: AppDesignPalette,
): Color = when {
    iconTint != palette.textSecondary -> iconTint
    tone == EmptyStateTone.ERROR -> palette.danger
    tone == EmptyStateTone.WARNING -> palette.warning
    else -> palette.textSecondary
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    iconTint: Color = appDesignPalette.textSecondary,
    iconContainer: Color = appDesignPalette.surfaceSunken,
    action: (@Composable () -> Unit)? = null,
    tone: EmptyStateTone = EmptyStateTone.NEUTRAL,
) {
    val palette = appDesignPalette
    val resolvedTone = resolveEmptyStateTone(icon = icon, requested = tone)
    val effectiveTint = resolveEmptyStateTint(iconTint = iconTint, tone = resolvedTone, palette = palette)
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val bounded = maxHeight != Dp.Infinity
        val scrollModifier = if (bounded) {
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
        } else {
            Modifier.fillMaxWidth()
        }
        Column(
            modifier = scrollModifier.padding(horizontal = Spacing.s24),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (bounded) Arrangement.Center else Arrangement.Top,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {
                        liveRegion = LiveRegionMode.Polite
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                EmptyStateIcon(
                    icon = icon,
                    iconTint = effectiveTint,
                    iconContainer = iconContainer,
                )
                Spacer(Modifier.height(AppSpacing.blockGap))
                Text(
                    text = title,
                    style = AppTextStyles.heading,
                    color = palette.textPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(AppSpacing.tightGap))
                Text(
                    text = description,
                    style = AppTextStyles.caption,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center,
                )
            }
            if (action != null) {
                Spacer(Modifier.height(AppSpacing.sectionGap))
                action()
            }
        }
    }
}

@Composable
private fun EmptyStateIcon(
    icon: ImageVector,
    iconTint: Color,
    iconContainer: Color,
) {
    Box(
        modifier = Modifier
            .size(AppComponentTokens.EmptyStateIconContainerSize)
            .clip(RoundedCornerShape(AppRadii.card))
            .background(iconContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier
                .testTag(EMPTY_STATE_ICON_TEST_TAG)
                .size(AppIconSize.empty),
        )
    }
}
