/*
[INPUT]: 依赖 Compose foundation（layout）、runtime.Composable、ui（Alignment/Modifier/TextStyle）、ui.unit（sp）、data.MediaItemEntity、ui.components（appTopSafeInsets/rememberTelevisionOverscanHorizontal/rememberTelevisionOverscanVertical）、ui.theme（AppSpacing/AppTextStyles/MediaOverlayTokens）与同包 PlayerTitleHeader、PlayerScreenState、kotlin.math.roundToInt
[OUTPUT]: 导出 internal PersistentChromeHost、PlayerTitleTypography、resolvePlayerTitleTypography、resolveAnimatedPlayerTitleTypography、ExpandedPlayerTitleTypography、PERSISTENT_TITLE_SIZE_SP/EXPANDED_TITLE_SIZE_SP 与 PERSISTENT_TITLE_ALPHA/PERSISTENT_PATH_ALPHA；文件内私有 PersistentTitleOverlay
[POS]: ui/player 的常驻标题排版唯一来源：常驻态 item 15sp（标题 60% / 路径 45%），呼出态 heading 17sp（完整不透明度），并给出按呼出进度插值的同一元素排版过渡；常驻标题不带整宽阴影。常驻进度条已并入底部控制层唯一 PlayerUnifiedSeekBar，本层不再渲染进度条。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.ui.components.appTopSafeInsets
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanHorizontal
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanVertical
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.withOverlayAlpha
import kotlin.math.roundToInt

/** 常驻标题透明度：标题约 60%、路径小字约 45%，放在画面上不抢戏；呼出控件态恢复完整对比度。 */
internal const val PERSISTENT_TITLE_ALPHA: Float = 0.60f
internal const val PERSISTENT_PATH_ALPHA: Float = 0.45f

/** 常驻与呼出两态标题字号：常驻 15sp、呼出 17sp（落在 16–18sp 区间内），两态由同一元素连续插值。 */
internal const val PERSISTENT_TITLE_SIZE_SP: Float = 15f
internal const val EXPANDED_TITLE_SIZE_SP: Float = 17f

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

/** 呼出控件态标题排版：顶栏 heading 17sp 主行 + caption 路径与完整对比度。 */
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
        titleStyle = AppTextStyles.item,
        pathStyle = AppTextStyles.caption,
        titleAlpha = PERSISTENT_TITLE_ALPHA,
        pathAlpha = PERSISTENT_PATH_ALPHA,
    )
}

/** 常驻 ↔ 呼出同一元素的连续排版过渡：按呼出分数在 15sp/0.60/0.45 与 17sp/1.0/0.88 之间插值。 */
internal fun resolveAnimatedPlayerTitleTypography(expansionFraction: Float): PlayerTitleTypography {
    val fraction = expansionFraction.coerceIn(0f, 1f)
    val titleSizeSp = PERSISTENT_TITLE_SIZE_SP + (EXPANDED_TITLE_SIZE_SP - PERSISTENT_TITLE_SIZE_SP) * fraction
    val titleStyle = AppTextStyles.item.copy(
        fontSize = titleSizeSp.sp,
        lineHeight = (titleSizeSp * LINE_HEIGHT_MULTIPLIER).roundToInt().sp,
    )
    return PlayerTitleTypography(
        titleStyle = titleStyle,
        pathStyle = AppTextStyles.caption,
        titleAlpha = PERSISTENT_TITLE_ALPHA + (1f - PERSISTENT_TITLE_ALPHA) * fraction,
        pathAlpha = PERSISTENT_PATH_ALPHA + (MediaOverlayTokens.overlayText.alpha - PERSISTENT_PATH_ALPHA) * fraction,
    )
}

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
    Box(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .windowInsetsPadding(appTopSafeInsets())
            .padding(
                horizontal = AppSpacing.screenHorizontal + tvOverscanHorizontal,
                vertical = AppSpacing.inlineGap + tvOverscanVertical,
            ),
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
