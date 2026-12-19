/*
[INPUT]: 依赖 androidx.compose.material3（LocalContentColor、Text）、androidx.compose.runtime.remember、androidx.compose.ui.text（AnnotatedString/buildAnnotatedString/SpanStyle/TextStyle）、androidx.compose.ui.graphics.Color、androidx.compose.ui.semantics（semantics/text）、androidx.compose.ui.text.style.TextOverflow；依赖 domain.MediaSearchPolicy 与 MatchRange
[OUTPUT]: 导出 HighlightedText 关键词高亮文本组件（命中片段以 highlightColor 作为高亮底色，文本色沿用 color 或当前内容色）
[POS]: ui/components 的可复用文本渲染组件。按 MediaSearchPolicy.matchRanges 为命中片段附加仅含 background 底色的 SpanStyle，不改写字重与前景色；调用方传入 accentSoft 作为高亮底色；无命中时直接渲染普通 Text；语义文本覆盖为原始 text 供 TalkBack 朗读，其余样式、行数、溢出与颜色透传。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import com.liyifan.oneframe.domain.MediaSearchPolicy

@Composable
fun HighlightedText(
    text: String,
    query: String,
    style: TextStyle,
    highlightColor: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    color: Color = LocalContentColor.current,
) {
    val ranges = remember(text, query) { MediaSearchPolicy.matchRanges(text, query) }
    val semanticsModifier = modifier.semantics { this.text = AnnotatedString(text) }
    if (ranges.isEmpty()) {
        Text(
            text = text,
            modifier = semanticsModifier,
            color = color,
            maxLines = maxLines,
            overflow = overflow,
            style = style,
        )
        return
    }
    val highlightedText = remember(text, ranges, highlightColor) {
        buildAnnotatedString {
            var cursor = 0
            for (range in ranges) {
                if (range.start > cursor) append(text.substring(cursor, range.start))
                withStyle(SpanStyle(background = highlightColor)) {
                    append(text.substring(range.start, range.end))
                }
                cursor = range.end
            }
            if (cursor < text.length) append(text.substring(cursor))
        }
    }
    Text(
        text = highlightedText,
        modifier = semanticsModifier,
        color = color,
        maxLines = maxLines,
        overflow = overflow,
        style = style,
    )
}
