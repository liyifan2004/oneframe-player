/*
[INPUT]: 依赖 Compose foundation 布局（Arrangement、Column、Row、Spacer、fillMaxWidth、height、padding）、Material3.Text、runtime（Composable、getValue、remember）、ui.platform.LocalDensity、ui.text.style.TextOverflow、ui.res.stringResource/pluralStringResource 与 R.string/R.plurals 的 settings_* 资源、semantics（mergeDescendants、semantics）、lifecycle-runtime-compose.collectAsStateWithLifecycle；依赖 kotlinx.coroutines.flow（Flow、flowOf、map）；依赖 data.MediaRepository、domain（FolderStats、FontScaleOption、LibraryStats）、ui.theme（AppSpacing、AppTextStyles、Spacing、appDesignPalette、tabular）与同包 SettingsGroupHeading、formatCacheSize
[OUTPUT]: 导出 LibraryStatsUiState、rememberLibraryStatsState、libraryStatsColumns 纯规则（常规 2 列、字体倍率 ≥1.3× 降 1 列）、LIBRARY_STATS_COLUMNS_DEFAULT/LIBRARY_STATS_COLUMNS_LARGE_FONT 常量与 LibraryStatsSection 可组合函数
[POS]: ui/settings 的只读媒体库统计区块。rememberLibraryStatsState 直接观察 MediaRepository.observeLibraryStats() 的 SQL 聚合流（COUNT/SUM/GROUP BY），不加载全量媒体条目到内存；LibraryStatsSection 以 SettingsGroupHeading 呈现统计分区标题（heading 17/600 textPrimary）与 caption 说明，四项总览按 libraryStatsColumns 分列排布并用 AppTextStyles.display 等宽大数字 textPrimary，统计卡标签与排行小标题用 caption textSecondary，文件夹名用 item 两行省略，占位与空态说明用 body textSecondary 带单一 polite liveRegion；LocalMediaRepository 为 null 时返回 null，由 SettingsLibraryPage 隐藏卡片。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.domain.FolderStats
import com.liyifan.oneframe.domain.FontScaleOption
import com.liyifan.oneframe.domain.LibraryStats
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

internal data class LibraryStatsUiState(
    val loading: Boolean = true,
    val stats: LibraryStats? = null,
)

internal const val LIBRARY_STATS_COLUMNS_DEFAULT: Int = 2
internal const val LIBRARY_STATS_COLUMNS_LARGE_FONT: Int = 1

/** 统计卡列数：常规两列；字体倍率 ≥1.3× 降为单列，避免 28sp 大数字被挤压截断。 */
internal fun libraryStatsColumns(fontScale: Float): Int = if (fontScale >= FontScaleOption.XLARGE.scale) {
    LIBRARY_STATS_COLUMNS_LARGE_FONT
} else {
    LIBRARY_STATS_COLUMNS_DEFAULT
}

private data class StatTileSpec(
    val label: String,
    val value: String,
)

/** 观察 SQL 聚合统计流；未注入媒体库仓库时返回 null 表示隐藏卡片。 */
@Composable
internal fun rememberLibraryStatsState(mediaRepository: MediaRepository?): LibraryStatsUiState? {
    val statsFlow: Flow<LibraryStats?> = remember(mediaRepository) {
        mediaRepository?.observeLibraryStats()?.map<LibraryStats, LibraryStats?> { it } ?: flowOf(null)
    }
    val stats by statsFlow.collectAsStateWithLifecycle(initialValue = null)
    if (mediaRepository == null) return null
    return LibraryStatsUiState(loading = stats == null, stats = stats)
}

@Composable
internal fun LibraryStatsSection(state: LibraryStatsUiState) {
    Column {
        SettingsGroupHeading(title = stringResource(R.string.settings_stats_title))
        Spacer(Modifier.height(AppSpacing.tightGap))
        Text(
            text = stringResource(R.string.settings_stats_subtitle),
            style = AppTextStyles.caption,
            color = appDesignPalette.textSecondary,
        )
        Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
        val stats = state.stats
        when {
            stats == null && state.loading -> StatsPlaceholder(stringResource(R.string.settings_stats_loading))
            stats == null -> StatsPlaceholder(stringResource(R.string.settings_stats_unavailable))
            else -> LibraryStatsContent(stats = stats)
        }
    }
}

@Composable
private fun LibraryStatsContent(stats: LibraryStats) {
    Column {
        LibraryStatsGrid(stats = stats)
        if (stats.totalCount == 0) {
            Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
            Text(
                text = stringResource(
                    if (stats.folderCount == 0) {
                        R.string.settings_stats_empty_no_folders
                    } else {
                        R.string.settings_stats_empty_no_media
                    },
                ),
                style = AppTextStyles.body,
                color = appDesignPalette.textSecondary,
            )
        } else if (stats.folderCount > 0) {
            Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
            FolderRanking(stats = stats)
        }
    }
}

@Composable
private fun LibraryStatsGrid(stats: LibraryStats) {
    val columns = libraryStatsColumns(LocalDensity.current.fontScale)
    val tiles = listOf(
        StatTileSpec(
            label = stringResource(R.string.settings_stats_total_label),
            value = pluralStringResource(
                R.plurals.settings_stats_count_format,
                stats.totalCount,
                stats.totalCount,
            ),
        ),
        StatTileSpec(
            label = stringResource(R.string.settings_stats_used_label),
            value = formatCacheSize(stats.totalSizeBytes),
        ),
        StatTileSpec(
            label = stringResource(R.string.settings_stats_video_audio_label),
            value = stringResource(
                R.string.settings_stats_video_audio_value_format,
                stats.videoCount,
                stats.audioCount,
            ),
        ),
        StatTileSpec(
            label = stringResource(R.string.settings_stats_imported_folders_label),
            value = pluralStringResource(
                R.plurals.settings_stats_folders_count_format,
                stats.folderCount,
                stats.folderCount,
            ),
        ),
    )
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap)) {
        tiles.chunked(columns).forEach { rowTiles ->
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap)) {
                rowTiles.forEach { tile ->
                    StatTile(
                        label = tile.label,
                        value = tile.value,
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(columns - rowTiles.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun FolderRanking(stats: LibraryStats) {
    val topFolders = stats.topFolders()
    val hiddenCount = (stats.folderCount - topFolders.size).coerceAtLeast(0)
    Text(
        text = stringResource(R.string.settings_stats_top_folders_label),
        style = AppTextStyles.caption,
        color = appDesignPalette.textSecondary,
    )
    Spacer(Modifier.height(AppSpacing.controlGap))
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap)) {
        topFolders.forEach { folder ->
            FolderStatsRow(folder = folder)
        }
    }
    if (hiddenCount > 0) {
        Spacer(Modifier.height(AppSpacing.controlGap))
        Text(
            text = pluralStringResource(
                R.plurals.settings_stats_other_folders_format,
                hiddenCount,
                hiddenCount,
            ),
            style = AppTextStyles.caption.tabular(),
            color = appDesignPalette.textSecondary,
        )
    }
}

@Composable
private fun FolderStatsRow(folder: FolderStats) {
    val folderName = if (folder.folderName.isBlank()) {
        stringResource(R.string.settings_stats_unnamed_folder)
    } else {
        folder.folderName
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
    ) {
        Text(
            text = folderName,
            style = AppTextStyles.item,
            color = appDesignPalette.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(AppSpacing.tightGap))
        Text(
            text = pluralStringResource(
                R.plurals.settings_stats_folder_meta_format,
                folder.itemCount,
                folder.itemCount,
                formatCacheSize(folder.totalSizeBytes),
            ),
            style = AppTextStyles.caption.tabular(),
            color = appDesignPalette.textSecondary,
        )
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .semantics(mergeDescendants = true) {}
            .padding(vertical = Spacing.s4),
    ) {
        Text(
            text = label,
            style = AppTextStyles.caption,
            color = appDesignPalette.textSecondary,
        )
        Spacer(Modifier.height(AppSpacing.tightGap))
        Text(
            text = value,
            style = AppTextStyles.display.tabular(),
            color = appDesignPalette.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StatsPlaceholder(text: String) {
    Text(
        text = text,
        style = AppTextStyles.body,
        color = appDesignPalette.textSecondary,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}
