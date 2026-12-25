/*
[INPUT]: 依赖 Compose foundation（Canvas、background、clip、layout、LazyColumn）、Material3（Icon、Scaffold、Text）、runtime（Composable、getValue、mutableStateOf、remember、rememberSaveable、setValue）、ui（Alignment、Modifier、graphics、res.stringResource、semantics、text.style.TextOverflow）、lifecycle-runtime-compose.collectAsStateWithLifecycle、R.string.playback_history_*、domain（PlaybackSessionRecord、PlaybackSessionSource、ScreenLayoutPolicy）、ui.components（AppButton、AppButtonOptions、AppButtonVariant、AppCard、AppConfirmSheet、AppConfirmSheetOptions、AppConfirmSheetTexts、AppTopBar、DelayedLoadingIndicator、EmptyState、SectionHeader）、ui.formatPlaybackTime、ui.theme（AppComponentTokens、AppIconSize、AppIcons、AppRadii、AppSpacing、AppTextStyles、Spacing、appDesignPalette、tabular）
[OUTPUT]: 导出 PlaybackHistoryRoute 与 PlaybackHistoryScreen 可组合函数（详情页顶栏、媒体名与累计覆盖率卡片、已看完徽标、会话卡片起止时间/来源/区间分段条/播完状态、空态、加载与错误态、清空二次确认）
[POS]: ui/playbackhistory 的播放记录详情界面层。数据与回调由 PlaybackHistoryViewModel 提供；区间条按媒体时长比例在一条轨道上绘制区间高亮，空态说明仅记录自本次更新起的播放，清空经破坏性 AppConfirmSheet 二次确认。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.playbackhistory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.ScreenLayoutPolicy
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonOptions
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.components.AppCard
import com.liyifan.oneframe.ui.components.AppConfirmSheet
import com.liyifan.oneframe.ui.components.AppConfirmSheetOptions
import com.liyifan.oneframe.ui.components.AppConfirmSheetTexts
import com.liyifan.oneframe.ui.components.AppTopBar
import com.liyifan.oneframe.ui.components.DelayedLoadingIndicator
import com.liyifan.oneframe.ui.components.EmptyState
import com.liyifan.oneframe.ui.components.SectionHeader
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular

@Composable
fun PlaybackHistoryRoute(
    viewModel: PlaybackHistoryViewModel,
    onBack: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    PlaybackHistoryScreen(
        uiState = uiState,
        onBack = onBack,
        onRetry = viewModel::retryLoad,
        onClearPlaybackRecords = viewModel::clearPlaybackRecords,
    )
}

@Composable
internal fun PlaybackHistoryScreen(
    uiState: PlaybackHistoryUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onClearPlaybackRecords: () -> Unit,
) {
    val screenTitle = stringResource(R.string.playback_history_title)
    var showClearConfirm by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        modifier = Modifier.semantics { paneTitle = screenTitle },
        containerColor = appDesignPalette.bg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = { AppTopBar(title = screenTitle, onBack = onBack) },
    ) { padding ->
        PlaybackHistoryStage(
            uiState = uiState,
            padding = padding,
            onRetry = onRetry,
            onRequestClear = { showClearConfirm = true },
        )
    }
    if (showClearConfirm) {
        PlaybackHistoryClearConfirm(
            uiState = uiState,
            onConfirm = {
                showClearConfirm = false
                onClearPlaybackRecords()
            },
            onDismiss = { showClearConfirm = false },
        )
    }
}

@Composable
private fun PlaybackHistoryStage(
    uiState: PlaybackHistoryUiState,
    padding: PaddingValues,
    onRetry: () -> Unit,
    onRequestClear: () -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val maxContentWidth = ScreenLayoutPolicy.contentMaxWidthDp(maxWidth.value)
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .then(
                    if (maxContentWidth != null) {
                        Modifier.widthIn(max = maxContentWidth.dp)
                    } else {
                        Modifier.fillMaxSize()
                    },
                ),
        ) {
            PlaybackHistoryStateContent(
                uiState = uiState,
                padding = padding,
                onRetry = onRetry,
                onRequestClear = onRequestClear,
            )
        }
    }
}

@Composable
private fun PlaybackHistoryStateContent(
    uiState: PlaybackHistoryUiState,
    padding: PaddingValues,
    onRetry: () -> Unit,
    onRequestClear: () -> Unit,
) {
    when {
        uiState.isLoading -> CenteredBox(padding) { DelayedLoadingIndicator() }

        uiState.notFound -> CenteredBox(padding) {
            EmptyState(
                icon = AppIcons.History,
                title = stringResource(R.string.playback_history_media_not_found),
                description = stringResource(R.string.playback_history_not_found_description),
            )
        }

        uiState.loadFailed -> CenteredBox(padding) {
            EmptyState(
                icon = AppIcons.ErrorOutline,
                title = stringResource(R.string.playback_history_load_failed),
                description = stringResource(R.string.playback_history_load_failed_description),
                action = {
                    AppButton(
                        text = stringResource(R.string.playback_history_retry),
                        onClick = onRetry,
                        options = AppButtonOptions(leadingIcon = AppIcons.Refresh),
                    )
                },
            )
        }

        uiState.sessions.isEmpty() -> CenteredBox(padding) {
            EmptyState(
                icon = AppIcons.History,
                title = stringResource(R.string.playback_history_empty_title),
                description = stringResource(R.string.playback_history_empty_description),
                modifier = Modifier.padding(horizontal = AppSpacing.screenHorizontal),
            )
        }

        else -> PlaybackHistoryContent(
            uiState = uiState,
            padding = padding,
            onRequestClear = onRequestClear,
        )
    }
}

@Composable
private fun CenteredBox(
    padding: PaddingValues,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun PlaybackHistoryClearConfirm(
    uiState: PlaybackHistoryUiState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppConfirmSheet(
        texts = AppConfirmSheetTexts(
            title = stringResource(R.string.playback_history_clear_dialog_title),
            message = stringResource(
                R.string.playback_history_clear_dialog_message,
                uiState.mediaTitle,
            ),
            confirmText = stringResource(R.string.playback_history_clear_confirm),
            dismissText = stringResource(R.string.playback_history_clear_cancel),
        ),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        options = AppConfirmSheetOptions(
            destructive = true,
            confirming = uiState.isClearing,
        ),
    )
}

@Composable
private fun PlaybackHistoryContent(
    uiState: PlaybackHistoryUiState,
    padding: PaddingValues,
    onRequestClear: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        contentPadding = PaddingValues(
            start = AppSpacing.screenHorizontal,
            end = AppSpacing.screenHorizontal,
            top = AppSpacing.inlineGap,
            bottom = AppSpacing.screenBottom,
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.s12),
    ) {
        item(key = "playback-history-header", contentType = "header") {
            PlaybackHistoryHeaderCard(uiState = uiState)
        }
        item(key = "playback-history-sessions-title", contentType = "section-header") {
            SectionHeader(
                title = stringResource(R.string.playback_history_sessions_title),
                meta = uiState.sessions.size.toString(),
                modifier = Modifier.padding(top = Spacing.s4),
            )
        }
        items(
            items = uiState.sessions,
            key = { session -> session.id },
            contentType = { "session" },
        ) { session ->
            PlaybackSessionCard(
                session = session,
                durationMs = uiState.durationMs,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item(key = "playback-history-clear", contentType = "action") {
            PlaybackHistoryClearAction(
                isClearing = uiState.isClearing,
                onRequestClear = onRequestClear,
            )
        }
    }
}

@Composable
private fun PlaybackHistoryHeaderCard(uiState: PlaybackHistoryUiState) {
    val palette = appDesignPalette
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = uiState.mediaTitle,
            style = AppTextStyles.heading,
            color = palette.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = stringResource(R.string.playback_history_coverage_label),
                    style = AppTextStyles.caption,
                    color = palette.textSecondary,
                )
                Spacer(Modifier.height(Spacing.s4))
                Text(
                    text = stringResource(
                        R.string.playback_history_coverage_value_format,
                        uiState.coveragePercent,
                    ),
                    style = AppTextStyles.title.tabular(),
                    color = palette.textPrimary,
                )
            }
            CompletedBadge(completed = uiState.isCompleted)
        }
    }
}

@Composable
private fun PlaybackHistoryClearAction(
    isClearing: Boolean,
    onRequestClear: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.s8),
        contentAlignment = Alignment.Center,
    ) {
        AppButton(
            text = stringResource(R.string.playback_history_clear_action),
            onClick = onRequestClear,
            variant = AppButtonVariant.Destructive,
            options = AppButtonOptions(
                enabled = !isClearing,
                loading = isClearing,
                leadingIcon = AppIcons.DeleteOutline,
            ),
        )
    }
}
