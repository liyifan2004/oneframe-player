/*
[INPUT]: 依赖 Compose Foundation（Image/background/border/clip）、Animation、Material3（Icon、MaterialTheme）、android.graphics.Bitmap；依赖 data.ThumbnailStore、domain.MediaType、ui.theme（AppIconSize、AppComponentTokens、AppIcons、Motion、appDesignPalette）与同包 MediaPlaceholderCover
[OUTPUT]: 导出 LocalThumbnailStore（CompositionLocal）与 MediaThumbnail 可组合函数（shape 为 null 时取 AppRadii.card 圆角，iconSize 默认 AppIconSize.nav 24dp，showBorder 默认 false 控制可选 1dp borderHairline 描边，showPlaceholderIcon 控制占位类型图标，clipToShape 默认 true 控制是否在组件内裁切圆角）
[POS]: ui/components 的缩略图展示组件。首页封面拼图、最近播放卡片、目录媒体卡片与播放器音频封面共用它；加载中占位为 surfaceSunken + 24dp textTertiary 类型图标，加载完成按 Motion.short 淡入真实画面，加载失败无画面时回落到按当前主题模式取色的中性灰阶生成封面 MediaPlaceholderCover；默认不绘制静态描边，MediaThumbnailIconPlacement 默认居中零内边距，供列表小缩略图把类型图标左移让开右下角时长角标；clipToShape 默认 true，外包已有单层圆角裁切的容器（如首页 Hero 卡片）传 false 以避免双层圆角抗锯齿透底亮边。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.data.ThumbnailStore
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.appDesignPalette

val LocalThumbnailStore = staticCompositionLocalOf<ThumbnailStore> {
    error("LocalThumbnailStore 未提供：请在 MainActivity 注入 AppContainer.thumbnailStore")
}

data class MediaThumbnailIconPlacement(
    val alignment: Alignment = Alignment.Center,
    val padding: PaddingValues = PaddingValues(),
)

private data class ThumbnailPlaceholderSpec(
    val iconSize: Dp,
    val iconAlignment: Alignment,
    val iconPadding: PaddingValues,
)

@Composable
fun MediaThumbnail(
    uri: String,
    mediaType: MediaType,
    modifier: Modifier = Modifier,
    shape: Shape? = null,
    contentScale: ContentScale = ContentScale.Crop,
    iconSize: Dp = AppIconSize.nav,
    showBorder: Boolean = false,
    showPlaceholderIcon: Boolean = true,
    iconPlacement: MediaThumbnailIconPlacement = MediaThumbnailIconPlacement(),
    clipToShape: Boolean = true,
) {
    val palette = appDesignPalette
    val resolvedShape = shape ?: RoundedCornerShape(AppRadii.card)
    val thumbnailStore = LocalThumbnailStore.current
    val typeIcon = if (mediaType == MediaType.VIDEO) AppIcons.Movie else AppIcons.MusicNote
    var bitmap by remember(uri, mediaType) {
        mutableStateOf(thumbnailStore.peek(uri))
    }
    var loadCompleted by remember(uri, mediaType) {
        mutableStateOf(bitmap != null)
    }
    LaunchedEffect(uri, mediaType) {
        if (bitmap == null) {
            bitmap = thumbnailStore.load(uri, mediaType)
            loadCompleted = true
        }
    }

    Box(
        modifier = modifier
            .then(if (clipToShape) Modifier.clip(resolvedShape) else Modifier)
            .background(palette.surfaceSunken)
            .then(
                if (showBorder) {
                    Modifier.border(AppComponentTokens.HairlineWidth, palette.borderHairline, resolvedShape)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        val imageBitmap = bitmap?.asImageBitmap()
        if (imageBitmap == null) {
            MediaThumbnailPlaceholder(
                uri,
                typeIcon,
                ThumbnailPlaceholderSpec(iconSize, iconPlacement.alignment, iconPlacement.padding),
                showPlaceholderIcon,
                loadCompleted,
            )
        }
        val imageAlpha = animateFloatAsState(
            targetValue = if (imageBitmap != null) 1f else 0f,
            animationSpec = Motion.short,
            label = "media-thumbnail-alpha",
        )
        if (imageBitmap != null) {
            Image(
                bitmap = imageBitmap,
                contentDescription = null,
                contentScale = contentScale,
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = imageAlpha.value },
            )
        }
    }
}

@Composable
private fun BoxScope.MediaThumbnailPlaceholder(
    uri: String,
    typeIcon: ImageVector,
    spec: ThumbnailPlaceholderSpec,
    showPlaceholderIcon: Boolean,
    loadCompleted: Boolean,
) {
    if (loadCompleted) {
        MediaPlaceholderCover(
            seed = uri,
            icon = typeIcon,
            modifier = Modifier.matchParentSize(),
            iconSize = spec.iconSize,
            showIcon = false,
        )
    }
    if (showPlaceholderIcon) {
        Box(
            modifier = Modifier.matchParentSize().padding(spec.iconPadding),
            contentAlignment = spec.iconAlignment,
        ) {
            Icon(
                imageVector = typeIcon,
                contentDescription = null,
                tint = appDesignPalette.textTertiary,
                modifier = Modifier.size(spec.iconSize),
            )
        }
    }
}
