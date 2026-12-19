/*
[INPUT]: 依赖 runtime Composable、ui（Modifier、layout.BoxScope/Column/Spacer/fillMaxWidth/height）、domain.MediaType、同包 ui.components.AppMediaCard（作为共享媒体卡内容）、ui.theme（AppComponentTokens、AppRadii、AppTextStyles、appDesignPalette）与同包 TvCard
[OUTPUT]: 导出内部组合函数 TvMediaCard(title, uri, mediaType, onClick, modifier, cardModifier, onLongClick, onClickLabel, onLongClickLabel, selected, durationMs, progressFraction, highlightQuery, thumbnailOverlay, subtitle, meta)
[POS]: ui/components/tv 的 TV 媒体网格卡组件，外层经 TvCard 映射 tv-material Card 并承担 Role.Button、点击/长按标签、选中语义与 3dp focusRing 焦点描边（不缩放）；内容复用共享 AppMediaCard 渲染 16:10 无描边缩略图、时长角标、续播进度条、item 字阶两行高亮标题与 caption 副标题/元信息槽，底部预留 48dp 操作行高度，供目录媒体网格卡在电视设备上替换手机卡。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components.tv

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.ui.components.AppMediaCard
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.appDesignPalette

@Composable
internal fun TvMediaCard(
    title: String,
    uri: String,
    mediaType: MediaType,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cardModifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    onLongClickLabel: String? = null,
    selected: Boolean? = null,
    durationMs: Long = 0L,
    progressFraction: Float = 0f,
    highlightQuery: String = "",
    thumbnailOverlay: (@Composable BoxScope.() -> Unit)? = null,
    subtitle: (@Composable () -> Unit)? = null,
    meta: (@Composable () -> Unit)? = null,
) {
    val palette = appDesignPalette
    val shape = RoundedCornerShape(AppRadii.card)
    TvCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        cardModifier = cardModifier,
        onLongClick = onLongClick,
        onClickLabel = onClickLabel,
        onLongClickLabel = onLongClickLabel,
        selected = selected,
        shape = shape,
        containerColor = palette.surface,
        contentColor = palette.textPrimary,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            AppMediaCard(
                title = title,
                uri = uri,
                mediaType = mediaType,
                durationMs = durationMs,
                progressFraction = progressFraction,
                highlightQuery = highlightQuery,
                thumbnailAspectRatio = 16f / 10f,
                shape = shape,
                thumbnailShape = shape,
                titleStyle = AppTextStyles.item,
                titleColor = palette.textPrimary,
                thumbnailOverlay = thumbnailOverlay,
                subtitle = subtitle,
                meta = meta,
            )
            Spacer(Modifier.height(AppComponentTokens.TouchTarget))
        }
    }
}
