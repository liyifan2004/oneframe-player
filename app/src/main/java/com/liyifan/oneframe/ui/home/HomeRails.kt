/*
[INPUT]: 依赖 Compose foundation（clickable、MutableInteractionSource、RoundedCornerShape、RowScope、alignByBaseline、布局/LazyRow）、Material3.Text、pluralStringResource/stringResource 与 R.string/R.plurals 首页资源、ui.components（AppButton、AppButtonOptions、AppButtonVariant、AppMediaCard、SectionHeader、HapticTier、appHaptic、interactivePointerIcon）、ui.formatDuration、ui.theme（AppRadii、AppIconSize、AppSpacing、AppTextStyles、Spacing、appDesignPalette、rememberAppFocusIndication、tabular）、ui.focus（focusRestorer）、data（MediaItemEntity、progressFraction）、domain
[OUTPUT]: 导出 internal 可组合 RecentRail、FavoriteCard、RecentCard 与 internal 可组合 FavoritesRail（带「查看全部」入口回调）；文件内私有可组合 homeFavoriteLocationLabel 与 RowScope.RecentRailActions
[POS]: ui/home 的横向轨道层。FavoriteCard 与 RecentCard 进度比例复用 MediaItemEntity.progressFraction()，缩略图/时长角标/续播进度条/两行标题/元信息统一经共享 AppMediaCard 渲染（16:9、AppRadii.card 圆角、AppIconSize.control 图标尺寸、item 字阶标题与 caption 字阶元信息），卡片外层不做圆角裁切，保留 MutableInteractionSource + rememberAppFocusIndication(cornerRadius = AppRadii.card) 焦点环、clickable Role.Button/onClickLabel、appHaptic(HapticTier.TAP) 与 interactivePointerIcon；最近播放与收藏轨道标题统一复用 SectionHeader，最近播放常规字号经 baselineAlignedTrailing 使标题与行尾「查看全部」（AppButton Ghost compact 12dp 横向内边距，accent 可点按文字）、「清空」（AppButton Neutral compact，textSecondary 中性文字按钮，页面正文破坏性触发器，清空确认由 HomeScreen 的 AppConfirmSheet 承担）共用文字基线且两入口等内边距紧邻右对齐，字号倍率 ≥1.3 时操作移至标题下方独立右对齐行；收藏卡片展示去重后的位置与类型元信息（间隔号分隔）；两条 LazyRow 使用 items(list) 重载、挂 focusRestorer 并区分 contentType；全部可见文案取自字符串/复数资源。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
*/

package com.liyifan.oneframe.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.progressFraction
import com.liyifan.oneframe.domain.HomeLibraryPolicy
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.MediaWatchStatus
import com.liyifan.oneframe.domain.MediaWatchStatusPolicy
import com.liyifan.oneframe.domain.ScreenLayoutPolicy
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonOptions
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.components.AppMediaCard
import com.liyifan.oneframe.ui.components.HapticTier
import com.liyifan.oneframe.ui.components.SectionHeader
import com.liyifan.oneframe.ui.components.appHaptic
import com.liyifan.oneframe.ui.components.interactivePointerIcon
import com.liyifan.oneframe.ui.formatDuration
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndication
import com.liyifan.oneframe.ui.theme.tabular

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun RecentRail(
    items: List<MediaItemEntity>,
    onPlayItem: (Long) -> Unit,
    onHistoryClick: () -> Unit,
    onClearRequest: () -> Unit,
) {
    val stackHeaderActions = LocalDensity.current.fontScale >= LargeRecentHeaderFontScaleThreshold
    Column {
        if (stackHeaderActions) {
            Column(modifier = Modifier.fillMaxWidth()) {
                SectionHeader(
                    title = stringResource(R.string.home_recently_played),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    RecentRailActions(
                        hasItems = items.isNotEmpty(),
                        onHistoryClick = onHistoryClick,
                        onClearRequest = onClearRequest,
                    )
                }
            }
        } else {
            SectionHeader(
                title = stringResource(R.string.home_recently_played),
                baselineAlignedTrailing = true,
                trailing = {
                    RecentRailActions(
                        hasItems = items.isNotEmpty(),
                        onHistoryClick = onHistoryClick,
                        onClearRequest = onClearRequest,
                    )
                },
            )
        }
        Spacer(Modifier.height(Spacing.s4))
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalBleed(AppSpacing.screenHorizontal)
                .focusRestorer(),
            contentPadding = PaddingValues(horizontal = AppSpacing.screenHorizontal),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.cardGap),
        ) {
            items(
                items = items,
                key = { item -> item.id },
                contentType = { "recent-card" },
            ) { item ->
                RecentCard(item = item, onClick = { onPlayItem(item.id) })
            }
        }
    }
}

@Composable
private fun RowScope.RecentRailActions(
    hasItems: Boolean,
    onHistoryClick: () -> Unit,
    onClearRequest: () -> Unit,
) {
    AppButton(
        text = stringResource(R.string.home_view_all),
        onClick = onHistoryClick,
        variant = AppButtonVariant.Ghost,
        options = AppButtonOptions(compact = true),
        modifier = Modifier.alignByBaseline(),
    )
    if (hasItems) {
        AppButton(
            text = stringResource(R.string.home_clear),
            onClick = onClearRequest,
            variant = AppButtonVariant.Neutral,
            options = AppButtonOptions(compact = true),
            modifier = Modifier.alignByBaseline(),
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun FavoritesRail(
    items: List<MediaItemEntity>,
    folderNames: Map<Long, String>,
    onPlayItem: (Long) -> Unit,
    onFavoritesClick: () -> Unit,
) {
    Column {
        SectionHeader(
            title = stringResource(R.string.home_favorites),
            meta = pluralStringResource(
                R.plurals.home_favorites_count_format,
                items.size,
                items.size,
            ),
            trailing = {
                AppButton(
                    text = stringResource(R.string.home_view_all),
                    onClick = onFavoritesClick,
                    variant = AppButtonVariant.Ghost,
                )
            },
        )
        Spacer(Modifier.height(Spacing.s4))
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalBleed(AppSpacing.screenHorizontal)
                .focusRestorer(),
            contentPadding = PaddingValues(horizontal = AppSpacing.screenHorizontal),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.cardGap),
        ) {
            items(
                items = items,
                key = { item -> item.id },
                contentType = { "favorite-card" },
            ) { item ->
                FavoriteCard(
                    item = item,
                    folderName = folderNames[item.folderId].orEmpty(),
                    onClick = { onPlayItem(item.id) },
                )
            }
        }
    }
}

@Composable
internal fun FavoriteCard(
    item: MediaItemEntity,
    folderName: String,
    onClick: () -> Unit,
) {
    val progress = item.progressFraction()
    val locationLabel = homeFavoriteLocationLabel(
        folderName = folderName,
        parentPath = item.parentPath,
    )
    val typeLabel = stringResource(
        if (item.mediaType == MediaType.VIDEO) {
            R.string.home_favorite_type_video
        } else {
            R.string.home_favorite_type_audio
        },
    )
    val metaLabel = stringResource(
        R.string.home_favorite_meta_format,
        locationLabel,
        typeLabel,
    )
    val cardWidth = ScreenLayoutPolicy.recentCardWidthDp(LocalDensity.current.fontScale)
    val playLabel = stringResource(R.string.home_play_action)
    val palette = appDesignPalette
    val cardShape = RoundedCornerShape(AppRadii.card)
    val interactionSource = remember { MutableInteractionSource() }
    val focusIndication = rememberAppFocusIndication(cornerRadius = AppRadii.card, drawPressOverlay = true)
    Column(
        modifier = Modifier
            .width(cardWidth.dp)
            .interactivePointerIcon()
            .appHaptic(HapticTier.TAP)
            .clickable(
                interactionSource = interactionSource,
                indication = focusIndication,
                onClickLabel = playLabel,
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        AppMediaCard(
            title = item.title,
            uri = item.uri,
            mediaType = item.mediaType,
            durationMs = item.durationMs,
            progressFraction = progress,
            thumbnailAspectRatio = 16f / 9f,
            shape = cardShape,
            thumbnailShape = cardShape,
            thumbnailIconSize = AppIconSize.control,
            titleStyle = AppTextStyles.item.tabular(),
            meta = {
                Column {
                    Text(
                        text = metaLabel,
                        style = AppTextStyles.caption.tabular(),
                        color = palette.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
        )
    }
}

@Composable
internal fun RecentCard(
    item: MediaItemEntity,
    onClick: () -> Unit,
) {
    val progress = item.progressFraction()
    val watchStatus = MediaWatchStatusPolicy.status(
        positionMs = item.positionMs,
        durationMs = item.durationMs,
        lastPlayedAt = item.lastPlayedAt,
        isWatchedCompleted = item.isWatchedCompleted,
    )
    val progressLabel = if (watchStatus == MediaWatchStatus.IN_PROGRESS) {
        stringResource(
            R.string.home_recent_watched_format,
            formatDuration(item.positionMs),
        )
    } else {
        stringResource(R.string.home_recent_finished)
    }
    val cardWidth = ScreenLayoutPolicy.recentCardWidthDp(LocalDensity.current.fontScale)
    val playLabel = stringResource(R.string.home_play_action)
    val palette = appDesignPalette
    val cardShape = RoundedCornerShape(AppRadii.card)
    val interactionSource = remember { MutableInteractionSource() }
    val focusIndication = rememberAppFocusIndication(cornerRadius = AppRadii.card, drawPressOverlay = true)
    Column(
        modifier = Modifier
            .width(cardWidth.dp)
            .interactivePointerIcon()
            .appHaptic(HapticTier.TAP)
            .clickable(
                interactionSource = interactionSource,
                indication = focusIndication,
                onClickLabel = playLabel,
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        AppMediaCard(
            title = item.title,
            uri = item.uri,
            mediaType = item.mediaType,
            durationMs = item.durationMs,
            progressFraction = progress,
            thumbnailAspectRatio = 16f / 9f,
            shape = cardShape,
            thumbnailShape = cardShape,
            thumbnailIconSize = AppIconSize.control,
            titleStyle = AppTextStyles.item.tabular(),
            meta = {
                Text(
                    text = progressLabel,
                    style = AppTextStyles.caption.tabular(),
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
        )
    }
}

@Composable
private fun homeFavoriteLocationLabel(folderName: String, parentPath: String): String {
    val folder = folderName.trim()
    val path = parentPath.trim().trim('/', '\\')
    return if (folder.isEmpty() && path.isEmpty()) {
        stringResource(R.string.home_favorite_location_library)
    } else {
        HomeLibraryPolicy.favoriteLocationLabel(folderName, parentPath)
    }
}

private const val LargeRecentHeaderFontScaleThreshold = 1.3f

/** 让横向列表突破父级 16dp 栅格内边距，贴到屏幕边缘裁切；列表自身用 contentPadding 保持首尾对齐。 */
private fun Modifier.horizontalBleed(bleed: Dp): Modifier = layout { measurable, constraints ->
    val extra = bleed.roundToPx() * 2
    val width = constraints.maxWidth
    val placeable = measurable.measure(
        constraints.copy(
            minWidth = width + extra,
            maxWidth = width + extra,
        ),
    )
    layout(width, placeable.height) {
        placeable.place(-extra / 2, 0)
    }
}
