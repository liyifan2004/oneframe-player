/*
[INPUT]: 依赖 Compose foundation（background、clickable、layout、rememberScrollState、verticalScroll）、material3（Icon、Text、MaterialTheme）、ui.platform.LocalDensity、ui.layout.onSizeChanged、ui.components（MediaThumbnail、LocalThumbnailStore、rememberTelevisionOverscanHorizontal/Vertical）、同包 rememberPlayerFoldPosture/PlayerFoldPosture/TabletopCenterControlsPlacement、ui.res.stringResource、ui.semantics.Role、data.MediaItemEntity、domain.LrcLine、同包 AudioLyricsView、resolvePortraitAudioContentBudget 与 ui.theme（AppComponentTokens、AppIconSize、AppIcons、AppPlayerLayout、Spacing、appColors）、R.string.player_open_directory
[OUTPUT]: 导出 AudioPlayerLayout 可组合函数（音频页竖屏自适应内容区布局、横屏左封面布局与折叠屏 tabletop 上下分区布局，通过插槽接收 centerControls(primaryOnly) 与底部控制栏及 tabletopControlsPlacement(实测底栏高度)，可选参数接收 folderName（已导入文件夹名）、外挂歌词行、延迟读取的当前播放位置 lambda 与 onOpenDirectory 回调；私有 TabletopAudioLayout 在 HALF_OPENED 水平铰链（tabletop）时按 PlayerFoldPosture 顶部封面信息区与底部控制区上下分区并避开铰链带，顶部内容经 resolveTabletopAudioContentBudget 按字体倍率优先收缩歌词行数、封面与标题行数，仍不足时仅歌词块用 weight(1f) 按实测剩余高度垂直滚动且视口至少容纳一行当前歌词，连封面与一行歌词都放不下时退回整块上区垂直滚动（scrollWholeContent），绝不传 0dp 高度上限；下区把实测底栏高度交给 tabletopControlsPlacement 判定，空间不足时传 primaryOnly 紧凑主播放键，紧凑主播放键仍放不下时隐藏中心控制组；TabletopAudioContentBudget、tabletopLyricsMinViewportHeightDp 与 resolveTabletopAudioContentBudget 纯规则；私有 PortraitAudioLayout 外层 Column 水平居中，固定控制区在加权内容区之外，中心控制组包在 fillMaxWidth Box 内以 contentAlignment Center 居中并保留 contentHorizontal 加 TV 过扫描水平安全边距，按宽度与最大 256dp 请求封面尺寸后交剩余高度预算收缩封面与限制歌词行数，内容列在加权区垂直居中使顶部与控制组上方留白均衡；横屏左侧封面按 resolveLandscapeAudioContentBudget 计入标题/目录与字体倍率的剩余高度预算收缩封面并限制歌词行数，右侧中心控制组容器同样保留 contentHorizontal 加 TV 过扫描水平内边距；AudioArtwork 支持 titleMaxLines 限制标题行数且无可用缩略图时显示中性 surfaceElevated 底与 borderHairline 圆形弱化徽章大音符图标，标题与目录行复用 playerTitleText/playerPathText(item, folderName) 与顶栏规则一致（去扩展名文件名、已导入文件夹名加相对路径且根目录文件同样显示，folderName 缺失时退回仅相对路径并去重），hasDirectory 同样按 playerPathText(item, folderName) 判定；导出 portraitArtworkRequestDp、portraitArtworkMedallionSizeDp 与 LandscapeAudioContentBudget/resolveLandscapeAudioContentBudget 纯规则）
[POS]: ui/player 的音频页布局（读取 WindowLayoutInfo 折叠姿态，tabletop 半折态将封面信息与控制区分置上下并避让铰链，上区按标题/目录行/歌词实际高度收缩封面与标题行数并优先仅于歌词块内按实测剩余高度垂直滚动、仍不足整块上区滚动，下区复用与视频页一致的 tabletop placement/compact 判定并传 primaryOnly，其余姿态保持既有横竖屏布局；顶部使用 appTopSafeInsets，TV 叠加过扫描安全边距；封面使用 extraLarge 圆角无描边，标题竖屏 headlineSmall 横屏 titleLarge，目录行取 textSecondary 颜色，元数据间距紧凑）。PlayerScreen 在非视频媒体时调用它并传入与视频页共享的 tabletopControlsPlacement lambda；竖屏在加权 BoxWithConstraints 内容区按宽度减边距与 256dp 上限确定封面请求尺寸，再经 resolvePortraitAudioContentBudget 约束封面尺寸与歌词行数，内容列在加权区内垂直居中使封面/信息区与顶部、控制组之间留白均衡；中心控制组与底部控制栏固定在加权区之外，中心控制组经 fillMaxWidth Box(contentAlignment = Center) 与 AppPlayerLayout.contentHorizontal + tvOverscanHorizontal 水平内边距水平居中且保留窄屏 24dp 安全边距，保证小屏大字号下控制栏始终可达；横屏左侧展示封面与标题信息、右侧居中控制组（左右两侧均保留 contentHorizontal + tvOverscanHorizontal 水平内边距）、底部进度栏横跨全宽，左侧封面高度预算经 resolveLandscapeAudioContentBudget 计入两行标题、目录行 48dp 触达与字体倍率并优先收缩封面与歌词行数（最多两行），避免大字体与歌词溢出挤压控件；封面缩略图可用时复用 MediaThumbnail 淡入真实封面，不可用或仍在读取时以柔和 tonal 徽章占位避免大空方框；目录行在提供 onOpenDirectory 时是可点击的 48dp 宽高按钮（role=Button，onClickLabel 为打开所在文件夹），外部媒体传 null；仅有歌词行时在竖屏标题下方、横屏左侧封面信息下方渲染 AudioLyricsView；播放位置经 lambda 透传给歌词视图，不在本布局组合期读取进度状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.LrcLine
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.components.MediaThumbnail
import com.liyifan.oneframe.ui.components.appTopSafeInsets
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanHorizontal
import com.liyifan.oneframe.ui.components.rememberTelevisionOverscanVertical
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppPlayerLayout
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndicationForShape

/** 竖屏音频封面请求上限：控制占位封面体量，同时受宽度减边距与高度预算约束。 */
internal const val PORTRAIT_AUDIO_MAX_ARTWORK_DP: Int = 256

private const val LANDSCAPE_AUDIO_TITLE_LINE_HEIGHT_DP: Float = 26f
private const val LANDSCAPE_AUDIO_TITLE_MAX_LINES: Int = 2
private const val LANDSCAPE_AUDIO_LYRICS_LINE_HEIGHT_DP: Float = 32f
private const val LANDSCAPE_AUDIO_MAX_LYRICS_LINES: Int = 2

internal data class LandscapeAudioContentBudget(
    val artworkSizeDp: Int,
    val lyricsMaxLines: Int,
)

/**
 * 横屏音频左侧内容预算：按加权内容区可用高度计入两行标题、目录行触达高度、间隔与字体倍率，
 * 收缩封面并优先将歌词从两行降为一行；高度非法时回退按字体倍率收缩后的封面与请求歌词行数。
 */
internal fun resolveLandscapeAudioContentBudget(
    artworkSizeDp: Int,
    fontScale: Float,
    availableHeightDp: Float,
    hasLyrics: Boolean,
    hasDirectory: Boolean,
): LandscapeAudioContentBudget {
    val safeFontScale = fontScale.takeIf { it.isFinite() && it > 0f }?.coerceAtLeast(1f) ?: 1f
    val minArtworkDp = AppPlayerLayout.landscapeArtworkMinSize.value.toInt()
    val baseArtwork = (artworkSizeDp.coerceAtLeast(1) / safeFontScale).toInt()
        .coerceAtLeast(minArtworkDp)
    val requestedLyricsLines = if (hasLyrics) LANDSCAPE_AUDIO_MAX_LYRICS_LINES else 0
    val availableHeight = availableHeightDp.takeIf { it.isFinite() && it > 0f }
        ?: return LandscapeAudioContentBudget(
            artworkSizeDp = baseArtwork,
            lyricsMaxLines = requestedLyricsLines,
        )
    val chromeReserve = AppSpacing.cardGap.value +
        LANDSCAPE_AUDIO_TITLE_LINE_HEIGHT_DP * safeFontScale * LANDSCAPE_AUDIO_TITLE_MAX_LINES +
        if (hasDirectory) AppSpacing.tightGap.value + AppComponentTokens.TouchTarget.value else 0f
    fun lyricsReserve(lines: Int): Float = if (lines <= 0) {
        0f
    } else {
        AppSpacing.cardGap.value + lines * LANDSCAPE_AUDIO_LYRICS_LINE_HEIGHT_DP * safeFontScale * 2f
    }
    fun artworkRoom(lines: Int): Float = availableHeight - chromeReserve - lyricsReserve(lines)
    var lyricsLines = requestedLyricsLines
    var room = artworkRoom(lyricsLines)
    if (hasLyrics && room < baseArtwork && lyricsLines > 1) {
        lyricsLines = 1
        room = artworkRoom(lyricsLines)
    }
    val artwork = if (room >= baseArtwork) {
        baseArtwork
    } else {
        room.toInt().coerceAtLeast(minArtworkDp)
    }
    return LandscapeAudioContentBudget(
        artworkSizeDp = artwork,
        lyricsMaxLines = lyricsLines,
    )
}

private const val TABLETOP_AUDIO_TITLE_MIN_LINES: Int = 1
private const val TABLETOP_AUDIO_TITLE_LINE_HEIGHT_DP: Float = 28f
private const val TABLETOP_AUDIO_TITLE_MAX_LINES: Int = 2
private const val TABLETOP_AUDIO_DIRECTORY_LINE_HEIGHT_DP: Float = 17f
private const val TABLETOP_AUDIO_LYRICS_CURRENT_LINE_HEIGHT_DP: Float = 22f
private const val TABLETOP_AUDIO_LYRICS_UPCOMING_LINE_HEIGHT_DP: Float = 20f
private const val TABLETOP_AUDIO_MIN_ARTWORK_DP: Int = 72
private const val TABLETOP_AUDIO_MAX_LYRICS_LINES: Int = 2
private const val TABLETOP_AUDIO_METADATA_GAP_DP: Float = 16f
private const val TABLETOP_AUDIO_LYRICS_GAP_DP: Float = 12f
private const val TABLETOP_AUDIO_DIRECTORY_GAP_DP: Float = 4f
private const val TABLETOP_AUDIO_LYRIC_LINES_GAP_DP: Float = 4f

internal data class TabletopAudioContentBudget(
    val artworkSizeDp: Int,
    val lyricsMaxLines: Int,
    val needsScroll: Boolean,
    val lyricsViewportHeightDp: Float = 0f,
    val titleMaxLines: Int = TABLETOP_AUDIO_TITLE_MAX_LINES,
    val scrollWholeContent: Boolean = false,
)

/** 歌词滚动视口最小高度：按字体倍率至少容纳一行当前歌词。 */
internal fun tabletopLyricsMinViewportHeightDp(fontScale: Float): Float {
    val safeFontScale = fontScale.takeIf { it.isFinite() && it > 0f }?.coerceAtLeast(1f) ?: 1f
    return TABLETOP_AUDIO_LYRICS_CURRENT_LINE_HEIGHT_DP * safeFontScale
}

/**
 * 折叠屏 tabletop 上区音频内容预算：固定计入封面与标题间距、目录行触达高度与字体倍率，
 * 优先把歌词从两行降为一行并收缩封面；仍放不下最小封面时先把标题从两行收缩为一行，
 * 若仅剩歌词视口不足一行当前歌词则退回整块上区滚动（scrollWholeContent），
 * 否则标记 needsScroll 并给出歌词视口下限 lyricsViewportHeightDp（≥ 一行当前歌词），
 * 由布局以实测剩余高度（weight）承载歌词滚动视口，封面与标题保持固定以保留手势层命中。
 */
internal fun resolveTabletopAudioContentBudget(
    artworkSizeDp: Int,
    fontScale: Float,
    availableHeightDp: Float,
    hasLyrics: Boolean,
    hasDirectory: Boolean = true,
): TabletopAudioContentBudget {
    val safeFontScale = fontScale.takeIf { it.isFinite() && it > 0f }?.coerceAtLeast(1f) ?: 1f
    val baseArtwork = (artworkSizeDp.coerceAtLeast(1) / safeFontScale).toInt()
        .coerceAtLeast(TABLETOP_AUDIO_MIN_ARTWORK_DP)
    val requestedLyricsLines = if (hasLyrics) TABLETOP_AUDIO_MAX_LYRICS_LINES else 0
    val availableHeight = availableHeightDp.takeIf { it.isFinite() && it > 0f }
        ?: return TabletopAudioContentBudget(
            artworkSizeDp = baseArtwork,
            lyricsMaxLines = requestedLyricsLines,
            needsScroll = false,
        )
    val directoryReserve = if (hasDirectory) {
        TABLETOP_AUDIO_DIRECTORY_GAP_DP + maxOf(
            AppComponentTokens.TouchTarget.value,
            safeFontScale * TABLETOP_AUDIO_DIRECTORY_LINE_HEIGHT_DP,
        )
    } else {
        0f
    }
    fun titleReserve(lines: Int): Float = safeFontScale * TABLETOP_AUDIO_TITLE_LINE_HEIGHT_DP * lines
    fun lyricsReserve(lines: Int): Float = if (lines <= 0 || !hasLyrics) {
        0f
    } else {
        TABLETOP_AUDIO_LYRICS_GAP_DP +
            TABLETOP_AUDIO_LYRIC_LINES_GAP_DP +
            lines * safeFontScale *
            (TABLETOP_AUDIO_LYRICS_CURRENT_LINE_HEIGHT_DP + TABLETOP_AUDIO_LYRICS_UPCOMING_LINE_HEIGHT_DP)
    }
    fun roomFor(titleLines: Int, lyricsLines: Int): Float = availableHeight - TABLETOP_AUDIO_METADATA_GAP_DP - titleReserve(titleLines) -
        directoryReserve - lyricsReserve(lyricsLines)

    var titleLines = TABLETOP_AUDIO_TITLE_MAX_LINES
    var lyricsLines = requestedLyricsLines
    var room = roomFor(titleLines, lyricsLines)
    if (hasLyrics && room < baseArtwork && lyricsLines > 1) {
        lyricsLines = 1
        room = roomFor(titleLines, lyricsLines)
    }
    if (room < TABLETOP_AUDIO_MIN_ARTWORK_DP && titleLines > TABLETOP_AUDIO_TITLE_MIN_LINES) {
        titleLines = TABLETOP_AUDIO_TITLE_MIN_LINES
        room = roomFor(titleLines, lyricsLines)
    }
    if (room >= TABLETOP_AUDIO_MIN_ARTWORK_DP) {
        val artwork = if (room >= baseArtwork) {
            baseArtwork
        } else {
            room.toInt().coerceAtLeast(TABLETOP_AUDIO_MIN_ARTWORK_DP)
        }
        return TabletopAudioContentBudget(
            artworkSizeDp = artwork,
            lyricsMaxLines = lyricsLines,
            needsScroll = false,
            lyricsViewportHeightDp = 0f,
            titleMaxLines = titleLines,
            scrollWholeContent = false,
        )
    }
    val lyricsViewportRoom = availableHeight -
        TABLETOP_AUDIO_METADATA_GAP_DP -
        titleReserve(TABLETOP_AUDIO_TITLE_MIN_LINES) -
        directoryReserve -
        TABLETOP_AUDIO_LYRICS_GAP_DP -
        TABLETOP_AUDIO_MIN_ARTWORK_DP
    val minLyricsViewport = tabletopLyricsMinViewportHeightDp(safeFontScale)
    if (hasLyrics && lyricsLines > 0 && lyricsViewportRoom >= minLyricsViewport) {
        return TabletopAudioContentBudget(
            artworkSizeDp = TABLETOP_AUDIO_MIN_ARTWORK_DP,
            lyricsMaxLines = lyricsLines,
            needsScroll = true,
            lyricsViewportHeightDp = lyricsViewportRoom,
            titleMaxLines = TABLETOP_AUDIO_TITLE_MIN_LINES,
            scrollWholeContent = false,
        )
    }
    return TabletopAudioContentBudget(
        artworkSizeDp = TABLETOP_AUDIO_MIN_ARTWORK_DP,
        lyricsMaxLines = if (hasLyrics) 1 else 0,
        needsScroll = false,
        lyricsViewportHeightDp = 0f,
        titleMaxLines = TABLETOP_AUDIO_TITLE_MIN_LINES,
        scrollWholeContent = true,
    )
}

private const val PORTRAIT_AUDIO_PLACEHOLDER_LARGE_ICON_MIN_DP: Int = 120
private const val PORTRAIT_AUDIO_MEDALLION_MIN_DP: Int = 48
private const val PORTRAIT_AUDIO_MEDALLION_MAX_DP: Int = 144
private const val PORTRAIT_AUDIO_MEDALLION_RATIO: Float = 0.42f

/** 竖屏封面请求尺寸：基准与 256dp 上限取大，再受可用宽度减左右边距约束。 */
internal fun portraitArtworkRequestDp(
    availableWidthDp: Float,
    horizontalInsetDp: Float,
    baseArtworkSizeDp: Int,
): Int {
    val base = baseArtworkSizeDp.coerceAtLeast(1)
    val usableWidth = availableWidthDp - horizontalInsetDp * 2f
    if (!usableWidth.isFinite() || usableWidth <= 0f) return base
    val widthBound = usableWidth.toInt().coerceAtLeast(1)
    return minOf(widthBound, maxOf(base, minOf(PORTRAIT_AUDIO_MAX_ARTWORK_DP, widthBound)))
}

/** 无封面占位 tonal 圆形徽章边长：随封面等比放大并夹在 48–144dp。 */
internal fun portraitArtworkMedallionSizeDp(artworkSizeDp: Int): Int = (artworkSizeDp.coerceAtLeast(1) * PORTRAIT_AUDIO_MEDALLION_RATIO).toInt()
    .coerceIn(PORTRAIT_AUDIO_MEDALLION_MIN_DP, PORTRAIT_AUDIO_MEDALLION_MAX_DP)

@Composable
fun AudioPlayerLayout(
    item: MediaItemEntity,
    folderName: String? = null,
    artworkSizeDp: Int,
    isLandscape: Boolean,
    controlsShown: Boolean,
    tabletopControlsPlacement: (Float) -> TabletopCenterControlsPlacement = {
        TabletopCenterControlsPlacement(visible = false, bottomPaddingDp = 0f)
    },
    centerControls: @Composable (primaryOnly: Boolean) -> Unit,
    bottomControls: @Composable () -> Unit,
    lyricsLines: List<LrcLine> = emptyList(),
    lyricsPositionProvider: () -> Long = { 0L },
    onOpenDirectory: (() -> Unit)? = null,
) {
    val tvOverscanHorizontal = rememberTelevisionOverscanHorizontal()
    val tvOverscanVertical = rememberTelevisionOverscanVertical()
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val hasDirectory = playerPathText(item, folderName).isNotEmpty()
    val foldPosture = rememberPlayerFoldPosture()
    if (foldPosture.isTabletop) {
        TabletopAudioLayout(
            item = item,
            folderName = folderName,
            artworkSizeDp = artworkSizeDp,
            fontScale = fontScale,
            controlsShown = controlsShown,
            tabletopControlsPlacement = tabletopControlsPlacement,
            centerControls = centerControls,
            bottomControls = bottomControls,
            lyricsLines = lyricsLines,
            lyricsPositionProvider = lyricsPositionProvider,
            onOpenDirectory = onOpenDirectory,
            tvOverscanHorizontal = tvOverscanHorizontal,
            tvOverscanVertical = tvOverscanVertical,
            foldPosture = foldPosture,
        )
    } else if (isLandscape) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(appTopSafeInsets()),
        ) {
            Spacer(Modifier.height(AppPlayerLayout.topClearance + tvOverscanVertical))
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                val contentBudget = resolveLandscapeAudioContentBudget(
                    artworkSizeDp = artworkSizeDp,
                    fontScale = fontScale,
                    availableHeightDp = maxHeight.value,
                    hasLyrics = lyricsLines.isNotEmpty(),
                    hasDirectory = hasDirectory,
                )
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.44f)
                            .padding(
                                start = AppPlayerLayout.contentHorizontal + tvOverscanHorizontal,
                                end = Spacing.s8,
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AudioArtwork(
                            item = item,
                            folderName = folderName,
                            artworkSizeDp = contentBudget.artworkSizeDp,
                            isLandscape = true,
                            onOpenDirectory = onOpenDirectory,
                        )
                        if (lyricsLines.isNotEmpty()) {
                            Spacer(Modifier.height(Spacing.s12))
                            AudioLyricsView(
                                lines = lyricsLines,
                                positionMs = lyricsPositionProvider,
                                maxLines = contentBudget.lyricsMaxLines,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(0.56f)
                            .fillMaxHeight()
                            .padding(horizontal = AppPlayerLayout.contentHorizontal + tvOverscanHorizontal),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (controlsShown) {
                            centerControls(false)
                        }
                    }
                }
            }
            if (controlsShown) {
                Box(Modifier.navigationBarsPadding()) {
                    bottomControls()
                }
            }
        }
    } else {
        PortraitAudioLayout(
            item = item,
            folderName = folderName,
            artworkSizeDp = artworkSizeDp,
            fontScale = fontScale,
            controlsShown = controlsShown,
            centerControls = { centerControls(false) },
            bottomControls = bottomControls,
            lyricsLines = lyricsLines,
            lyricsPositionProvider = lyricsPositionProvider,
            onOpenDirectory = onOpenDirectory,
            tvOverscanHorizontal = tvOverscanHorizontal,
            tvOverscanVertical = tvOverscanVertical,
        )
    }
}

@Composable
private fun TabletopAudioLayout(
    item: MediaItemEntity,
    folderName: String?,
    artworkSizeDp: Int,
    fontScale: Float,
    controlsShown: Boolean,
    tabletopControlsPlacement: (Float) -> TabletopCenterControlsPlacement,
    centerControls: @Composable (primaryOnly: Boolean) -> Unit,
    bottomControls: @Composable () -> Unit,
    lyricsLines: List<LrcLine>,
    lyricsPositionProvider: () -> Long,
    onOpenDirectory: (() -> Unit)?,
    tvOverscanHorizontal: Dp,
    tvOverscanVertical: Dp,
    foldPosture: PlayerFoldPosture,
) {
    var bottomBarHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val measuredBottomBarHeightDp = if (bottomBarHeightPx > 0 && density.density > 0f) {
        bottomBarHeightPx / density.density
    } else {
        0f
    }
    val controlsPlacement = tabletopControlsPlacement(measuredBottomBarHeightDp)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(foldPosture.topPaneHeight)
                .windowInsetsPadding(appTopSafeInsets())
                .clipToBounds(),
            contentAlignment = Alignment.Center,
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = AppPlayerLayout.contentHorizontal + tvOverscanHorizontal,
                        end = AppPlayerLayout.contentHorizontal + tvOverscanHorizontal,
                        top = AppPlayerLayout.topClearance + tvOverscanVertical,
                    ),
            ) {
                val contentBudget = resolveTabletopAudioContentBudget(
                    artworkSizeDp = portraitArtworkRequestDp(
                        availableWidthDp = maxWidth.value,
                        horizontalInsetDp = 0f,
                        baseArtworkSizeDp = artworkSizeDp,
                    ),
                    fontScale = fontScale,
                    availableHeightDp = maxHeight.value,
                    hasLyrics = lyricsLines.isNotEmpty(),
                    hasDirectory = playerPathText(item, folderName).isNotEmpty(),
                )
                val lyricsScrollState = rememberScrollState()
                val wholeScrollState = rememberScrollState()
                if (contentBudget.scrollWholeContent) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(wholeScrollState),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AudioArtwork(
                            item = item,
                            folderName = folderName,
                            artworkSizeDp = contentBudget.artworkSizeDp,
                            isLandscape = false,
                            onOpenDirectory = onOpenDirectory,
                            titleMaxLines = contentBudget.titleMaxLines,
                        )
                        if (lyricsLines.isNotEmpty() && contentBudget.lyricsMaxLines > 0) {
                            Spacer(Modifier.height(Spacing.s12))
                            AudioLyricsView(
                                lines = lyricsLines,
                                positionMs = lyricsPositionProvider,
                                maxLines = contentBudget.lyricsMaxLines,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        AudioArtwork(
                            item = item,
                            folderName = folderName,
                            artworkSizeDp = contentBudget.artworkSizeDp,
                            isLandscape = false,
                            onOpenDirectory = onOpenDirectory,
                            titleMaxLines = contentBudget.titleMaxLines,
                        )
                        if (lyricsLines.isNotEmpty() && contentBudget.lyricsMaxLines > 0) {
                            Spacer(Modifier.height(Spacing.s12))
                            val lyricsModifier = if (contentBudget.needsScroll) {
                                Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .verticalScroll(lyricsScrollState)
                            } else {
                                Modifier.fillMaxWidth()
                            }
                            AudioLyricsView(
                                lines = lyricsLines,
                                positionMs = lyricsPositionProvider,
                                maxLines = contentBudget.lyricsMaxLines,
                                modifier = lyricsModifier,
                            )
                        }
                    }
                }
            }
        }
        if (foldPosture.hingeBottom > foldPosture.hingeTop) {
            Spacer(Modifier.height(foldPosture.hingeBottom - foldPosture.hingeTop))
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (controlsShown) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = AppPlayerLayout.contentHorizontal + tvOverscanHorizontal),
                    contentAlignment = Alignment.Center,
                ) {
                    if (controlsPlacement.visible) {
                        centerControls(controlsPlacement.compact)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { size -> bottomBarHeightPx = size.height },
                ) {
                    bottomControls()
                }
            }
        }
    }
}

@Composable
private fun PortraitAudioLayout(
    item: MediaItemEntity,
    folderName: String?,
    artworkSizeDp: Int,
    fontScale: Float,
    controlsShown: Boolean,
    centerControls: @Composable () -> Unit,
    bottomControls: @Composable () -> Unit,
    lyricsLines: List<LrcLine>,
    lyricsPositionProvider: () -> Long,
    onOpenDirectory: (() -> Unit)?,
    tvOverscanHorizontal: Dp,
    tvOverscanVertical: Dp,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(appTopSafeInsets())
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(AppPlayerLayout.topClearance + tvOverscanVertical))
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds(),
        ) {
            val contentBudget = resolvePortraitAudioContentBudget(
                artworkSizeDp = portraitArtworkRequestDp(
                    availableWidthDp = maxWidth.value,
                    horizontalInsetDp = (AppPlayerLayout.contentHorizontal + tvOverscanHorizontal).value,
                    baseArtworkSizeDp = artworkSizeDp,
                ),
                fontScale = fontScale,
                availableHeightDp = maxHeight.value,
                hasLyrics = lyricsLines.isNotEmpty(),
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = AppPlayerLayout.contentHorizontal + tvOverscanHorizontal),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                AudioArtwork(
                    item = item,
                    folderName = folderName,
                    artworkSizeDp = contentBudget.artworkSizeDp,
                    isLandscape = false,
                    onOpenDirectory = onOpenDirectory,
                )
                if (lyricsLines.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.s12))
                    AudioLyricsView(
                        lines = lyricsLines,
                        positionMs = lyricsPositionProvider,
                        maxLines = contentBudget.lyricsMaxLines,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        if (controlsShown) {
            Spacer(Modifier.height(Spacing.s16))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppPlayerLayout.contentHorizontal + tvOverscanHorizontal),
                contentAlignment = Alignment.Center,
            ) {
                centerControls()
            }
            Spacer(Modifier.height(Spacing.s12))
            bottomControls()
        }
    }
}

@Composable
private fun AudioArtwork(
    item: MediaItemEntity,
    folderName: String?,
    artworkSizeDp: Int,
    isLandscape: Boolean,
    onOpenDirectory: (() -> Unit)? = null,
    titleMaxLines: Int = 2,
    modifier: Modifier = Modifier,
) {
    val title = playerTitleText(item)
    val directory = playerPathText(item, folderName)
    val thumbnailStore = LocalThumbnailStore.current
    var hasThumbnail by remember(item.uri, item.mediaType) {
        mutableStateOf(thumbnailStore.peek(item.uri) != null)
    }
    LaunchedEffect(item.uri, item.mediaType) {
        if (!hasThumbnail && thumbnailStore.load(item.uri, item.mediaType) != null) {
            hasThumbnail = true
        }
    }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (hasThumbnail) {
            MediaThumbnail(
                uri = item.uri,
                mediaType = item.mediaType,
                modifier = Modifier.size(artworkSizeDp.dp),
                shape = MaterialTheme.shapes.extraLarge,
                iconSize = if (isLandscape) AppIconSize.s40 else AppIconSize.s48,
                showBorder = false,
            )
        } else {
            AudioArtworkPlaceholder(artworkSizeDp = artworkSizeDp)
        }
        Spacer(Modifier.height(if (isLandscape) Spacing.s12 else Spacing.s16))
        Text(
            text = title,
            style = if (isLandscape) {
                MaterialTheme.typography.titleLarge
            } else {
                MaterialTheme.typography.headlineSmall
            },
            color = appColors.textPrimary,
            textAlign = TextAlign.Center,
            maxLines = titleMaxLines,
            overflow = TextOverflow.Ellipsis,
        )
        if (directory.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.s4))
            val directoryShape = MaterialTheme.shapes.extraSmall
            val directoryInteractionSource = remember { MutableInteractionSource() }
            val directoryFocusIndication = rememberAppFocusIndicationForShape(directoryShape)
            val directoryModifier = if (onOpenDirectory != null) {
                Modifier
                    .clip(directoryShape)
                    .clickable(
                        interactionSource = directoryInteractionSource,
                        indication = directoryFocusIndication,
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.player_open_directory),
                        onClick = onOpenDirectory,
                    )
                    .heightIn(min = AppComponentTokens.TouchTarget)
                    .widthIn(min = AppComponentTokens.TouchTarget)
                    .padding(horizontal = Spacing.s8)
            } else {
                Modifier
            }
            Box(
                modifier = directoryModifier,
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = directory,
                    style = MaterialTheme.typography.bodySmall,
                    color = appColors.textSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun AudioArtworkPlaceholder(artworkSizeDp: Int) {
    val shape = MaterialTheme.shapes.extraLarge
    val medallionSizeDp = portraitArtworkMedallionSizeDp(artworkSizeDp)
    Box(
        modifier = Modifier
            .size(artworkSizeDp.dp)
            .clip(shape)
            .background(appColors.surfaceElevated),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(medallionSizeDp.dp)
                .clip(CircleShape)
                .background(appDesignPalette.borderHairline),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = AppIcons.MusicNote,
                contentDescription = null,
                tint = appDesignPalette.textSecondary,
                modifier = Modifier.size(
                    if (artworkSizeDp >= PORTRAIT_AUDIO_PLACEHOLDER_LARGE_ICON_MIN_DP) {
                        AppIconSize.s48
                    } else {
                        AppIconSize.s24
                    },
                ),
            )
        }
    }
}
