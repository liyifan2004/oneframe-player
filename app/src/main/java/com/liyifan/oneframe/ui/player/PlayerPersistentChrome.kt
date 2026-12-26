/*
[INPUT]: 依赖 Compose foundation（layout）、runtime.Composable、ui（Alignment/Modifier/TextStyle）、ui.unit（sp）、data.MediaItemEntity、ui.components（rememberAppWindowSize/rememberTelevisionOverscanHorizontal/rememberTelevisionOverscanVertical）、ui.theme（AppSpacing/AppTextStyles/MediaOverlayTokens）与同包 PlayerTitleHeader、PlayerScreenState、rememberPlayerChromeInsets、resolvePlayerChromeOrientation、kotlin.math.roundToInt
[OUTPUT]: 导出 internal PersistentChromeHost、PlayerTitleTypography、resolvePlayerTitleTypography、resolveAnimatedPlayerTitleTypography、ExpandedPlayerTitleTypography、PERSISTENT_TITLE_SIZE_SP、PERSISTENT_PATH_SIZE_SP、EXPANDED_TITLE_SIZE_SP、PERSISTENT_TITLE_ALPHA 与 PERSISTENT_PATH_ALPHA；文件内私有 PersistentTitleOverlay
[POS]: ui/player 的常驻标题排版唯一来源：常驻态标题 13sp / 路径 11sp（alpha 0.72 / 0.55），呼出态 heading 17sp / caption 13sp（alpha 1.0 / 0.88），并给出按呼出进度在同一曲线上插值字号与透明度的同一元素排版过渡；常驻标题贴安全区顶边且不带整宽阴影。常驻进度条已并入底部控制层唯一 PlayerUnifiedSeekBar，本层不再渲染进度条。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.ui.components.rememberAppWindowSize
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanHorizontal
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanVertical
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.withOverlayAlpha
import kotlin.math.roundToInt

/** 常驻标题透明度：标题 0.72、路径小字 0.55，放在画面上不抢戏；呼出控件态恢复完整对比度。 */
internal const val PERSISTENT_TITLE_ALPHA: Float = 0.72f
internal const val PERSISTENT_PATH_ALPHA: Float = 0.55f

/** 常驻与呼出两态标题字号：标题 13sp ↔ 17sp、路径 11sp ↔ 13sp，两态由同一元素连续插值。 */
internal const val PERSISTENT_TITLE_SIZE_SP: Float = 13f
internal const val PERSISTENT_PATH_SIZE_SP: Float = 11f
internal const val EXPANDED_TITLE_SIZE_SP: Float = 17f
internal const val EXPANDED_PATH_SIZE_SP: Float = 13f

/** 播放页标题排版：controlsVisible=true 为呼出控件态（大字号、完整对比度），false 为常驻态（小字号、低对比度）。 */
internal data class PlayerTitleTypography(
    val titleStyle: TextStyle,
    val pathStyle: TextStyle,
    val titleAlpha: Float,
    val pathAlpha: Float,
)

/** 由常驻标题层提供常驻态排版；未提供时顶栏按呼出控件态 ExpandedPlayerTitleTypography 渲染。 */
internal val LocalPlayerTitleTypography = compositionLocalOf<PlayerTitleTypography> {
    ExpandedPlayerTitleTypography
}

/** 呼出控件态标题排版：顶栏 heading 17sp 主行 + caption 13sp 路径与完整对比度。 */
internal val ExpandedPlayerTitleTypography = PlayerTitleTypography(
    titleStyle = AppTextStyles.heading,
    pathStyle = AppTextStyles.caption,
    titleAlpha = 1f,
    pathAlpha = MediaOverlayTokens.overlayText.alpha,
)

internal fun resolvePlayerTitleTypography(controlsVisible: Boolean): PlayerTitleTypography = if (controlsVisible) {
    ExpandedPlayerTitleTypography
} else {
    PlayerTitleTypography(
        titleStyle = titleStyleForSize(PERSISTENT_TITLE_SIZE_SP),
        pathStyle = pathStyleForSize(PERSISTENT_PATH_SIZE_SP),
        titleAlpha = PERSISTENT_TITLE_ALPHA,
        pathAlpha = PERSISTENT_PATH_ALPHA,
    )
}

/** 常驻 ↔ 呼出同一元素的连续排版过渡：按呼出分数在 13sp/11sp/0.72/0.55 与 17sp/13sp/1.0/0.88 之间插值。 */
internal fun resolveAnimatedPlayerTitleTypography(expansionFraction: Float): PlayerTitleTypography {
    val fraction = expansionFraction.coerceIn(0f, 1f)
    val titleSizeSp = PERSISTENT_TITLE_SIZE_SP + (EXPANDED_TITLE_SIZE_SP - PERSISTENT_TITLE_SIZE_SP) * fraction
    val pathSizeSp = PERSISTENT_PATH_SIZE_SP + (EXPANDED_PATH_SIZE_SP - PERSISTENT_PATH_SIZE_SP) * fraction
    return PlayerTitleTypography(
        titleStyle = titleStyleForSize(titleSizeSp),
        pathStyle = pathStyleForSize(pathSizeSp),
        titleAlpha = PERSISTENT_TITLE_ALPHA + (1f - PERSISTENT_TITLE_ALPHA) * fraction,
        pathAlpha = PERSISTENT_PATH_ALPHA + (MediaOverlayTokens.overlayText.alpha - PERSISTENT_PATH_ALPHA) * fraction,
    )
}

private fun titleStyleForSize(sizeSp: Float): TextStyle = AppTextStyles.item.copy(
    fontSize = sizeSp.sp,
    lineHeight = (sizeSp * LINE_HEIGHT_MULTIPLIER).roundToInt().sp,
)

private fun pathStyleForSize(sizeSp: Float): TextStyle = AppTextStyles.caption.copy(
    fontSize = sizeSp.sp,
    lineHeight = (sizeSp * LINE_HEIGHT_MULTIPLIER).roundToInt().sp,
)

private const val LINE_HEIGHT_MULTIPLIER: Float = 1.35f

@Composable
internal fun BoxScope.PersistentChromeHost(
    item: MediaItemEntity,
    ui: PlayerScreenState,
    incognitoBadge: @Composable () -> Unit = {},
    folderName: String? = null,
) {
    PersistentTitleOverlay(item = item, ui = ui, incognitoBadge = incognitoBadge, folderName = folderName)
}

@Composable
private fun BoxScope.PersistentTitleOverlay(
    item: MediaItemEntity,
    ui: PlayerScreenState,
    incognitoBadge: @Composable () -> Unit = {},
    folderName: String? = null,
) {
    if (ui.controlsVisible) return
    val typography = resolvePlayerTitleTypography(controlsVisible = false)
    val tvOverscanHorizontal = rememberTelevisionOverscanHorizontal()
    val tvOverscanVertical = rememberTelevisionOverscanVertical()
    val orientation = resolvePlayerChromeOrientation(rememberAppWindowSize().isLandscape)
    val insets = rememberPlayerChromeInsets(
        orientation = orientation,
        extraTop = tvOverscanVertical,
        extraHorizontal = tvOverscanHorizontal,
    )
    Box(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .padding(top = insets.top, start = insets.horizontal, end = insets.horizontal),
    ) {
        val titleContent: @Composable () -> Unit = {
            Column {
                PlayerTitleHeader(
                    item = item,
                    foreground = MediaOverlayTokens.OverlayTextPrimary.withOverlayAlpha(typography.titleAlpha),
                    secondaryForeground = MediaOverlayTokens.overlayText.withOverlayAlpha(typography.pathAlpha),
                    folderName = folderName,
                )
                incognitoBadge()
            }
        }
        CompositionLocalProvider(LocalPlayerTitleTypography provides typography, content = titleContent)
    }
}
