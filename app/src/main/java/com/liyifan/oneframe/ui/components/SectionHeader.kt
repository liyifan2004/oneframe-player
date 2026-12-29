/*
[INPUT]: 依赖 androidx.compose.foundation.layout（Column、Row、RowScope、Spacer、alignByBaseline、fillMaxWidth、padding、width）、runtime.Composable、ui（Alignment、Modifier、platform.LocalDensity、semantics heading 与 semantics、text.style.TextOverflow）；依赖 ui.theme（appDesignPalette、AppSpacing、AppTextStyles、tabular）
[OUTPUT]: 导出 SectionHeader 区块标题组件（带标题语义的主标题 + 可选数量说明 + 可选右侧 trailing 操作槽，可选 baselineAlignedTrailing 使标题、计数与直接子项操作共用一条文字基线）与 internal shouldStackSectionHeaderMeta 纯规则及 SECTION_HEADER_MAX_TITLE_LINES / SECTION_HEADER_MAX_META_LINES 常量
[POS]: ui/components 的区块标题统一组件。首页、目录页、导入页与收藏分组共用，仅用字阶与颜色区分层级，不使用装饰性色条；标题使用 heading 17/600 主文字色确保高于条目 item 15/500，计数使用 caption 13/400 次级文字色与等宽数字特性；标题占 weight(1f) 并最多两行省略，meta 保留内容宽不参与权重分配，最多两行允许换行；字体倍率 ≥1.3× 时 meta 下移到标题下方独占整行；trailing 槽在 RowScope 内执行，供区块标题右侧放置文本按钮等操作；baselineAlignedTrailing 为真时标题、计数与在 trailing 中声明 Modifier.alignByBaseline() 的直接子项按首行文字基线对齐。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular

internal const val SECTION_HEADER_MAX_TITLE_LINES = 2
internal const val SECTION_HEADER_MAX_META_LINES = 2
private const val SECTION_HEADER_META_STACK_FONT_SCALE = 1.3f

/** 字体倍率达到大字号档位（1.3×）时把 meta 下移到标题下一行，避免标题、计数与 trailing 互相挤压。 */
internal fun shouldStackSectionHeaderMeta(fontScale: Float): Boolean = fontScale >= SECTION_HEADER_META_STACK_FONT_SCALE

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    meta: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    baselineAlignedTrailing: Boolean = false,
) {
    val stackMeta = shouldStackSectionHeaderMeta(LocalDensity.current.fontScale)
    if (stackMeta) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = AppSpacing.tightGap),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionHeaderTitle(title, Modifier.weight(1f))
                if (trailing != null) trailing()
            }
            if (meta != null) {
                SectionHeaderMeta(
                    meta = meta,
                    modifier = Modifier.padding(top = AppSpacing.tightGap),
                )
            }
        }
    } else if (baselineAlignedTrailing) {
        BaselineAlignedSectionHeaderRow(
            title = title,
            meta = meta,
            trailing = trailing,
            modifier = modifier,
        )
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = AppSpacing.tightGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionHeaderTitle(title, Modifier.weight(1f))
            if (meta != null) {
                Spacer(Modifier.width(AppSpacing.inlineGap))
                SectionHeaderMeta(meta = meta)
            }
            if (trailing != null) {
                if (meta != null) Spacer(Modifier.width(AppSpacing.inlineGap))
                trailing()
            }
        }
    }
}

@Composable
private fun BaselineAlignedSectionHeaderRow(
    title: String,
    meta: String?,
    trailing: (@Composable RowScope.() -> Unit)?,
    modifier: Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = AppSpacing.tightGap),
        verticalAlignment = Alignment.Top,
    ) {
        val titleModifier = Modifier
            .weight(1f)
            .alignByBaseline()
        SectionHeaderTitle(title, titleModifier)
        if (meta != null) {
            Spacer(Modifier.width(AppSpacing.inlineGap))
            SectionHeaderMeta(
                meta = meta,
                modifier = Modifier.alignByBaseline(),
            )
        }
        if (trailing != null) {
            if (meta != null) Spacer(Modifier.width(AppSpacing.inlineGap))
            trailing()
        }
    }
}

@Composable
private fun SectionHeaderTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = AppTextStyles.heading,
        color = appDesignPalette.textPrimary,
        maxLines = SECTION_HEADER_MAX_TITLE_LINES,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.semantics { heading() },
    )
}

@Composable
private fun SectionHeaderMeta(meta: String, modifier: Modifier = Modifier) {
    Text(
        text = meta,
        style = AppTextStyles.caption.tabular(),
        color = appDesignPalette.textSecondary,
        maxLines = SECTION_HEADER_MAX_META_LINES,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}
