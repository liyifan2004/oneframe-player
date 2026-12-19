/*
[INPUT]: 依赖 androidx.annotation（PluralsRes、StringRes）、androidx.compose.runtime.Composable、androidx.compose.ui.res（pluralStringResource、stringResource）
[OUTPUT]: 导出 AppNoticeTone（NEUTRAL/DANGER）、AppNoticeText（Plain/Resource/Quantity 三种文案来源与 asString 组合解析）、AppNoticeAction(label、onAction)、AppNotice（id、text、tone、action、durationMillis、hasAction）与 companion 构造器 plain/resource/plural
[POS]: ui/notice 的唯一消息模型，替代旧 AppUiMessage 与 AppUndoSnackbarMessage 双模型。全部页面与进程级总线经它投递提示，AppNoticeQueuePolicy 依据 action 判定时长与保护级别，AppNoticeHost 负责文案解析与渲染。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.notice

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource

/** 提示语气：中性提示与危险提示（正文取 danger 色）。 */
enum class AppNoticeTone {
    NEUTRAL,
    DANGER,
}

/** 提示文案的三种来源：纯字符串、字符串资源 id、复数资源 id + 数量。 */
sealed interface AppNoticeText {
    data class Plain(val text: String) : AppNoticeText

    data class Resource(
        @StringRes val resId: Int,
    ) : AppNoticeText

    data class Quantity(
        @PluralsRes val resId: Int,
        val quantity: Int,
    ) : AppNoticeText
}

/** 提示上的唯一可选动作，label 为动作按钮显示文字。 */
data class AppNoticeAction(
    val label: String,
    val onAction: () -> Unit,
)

/**
 * 唯一提示消息模型：id 用于同 id 去重，action 非空时停留 6000ms 且永不丢弃，否则停留 4000ms。
 */
data class AppNotice(
    val id: String,
    val text: AppNoticeText,
    val tone: AppNoticeTone = AppNoticeTone.NEUTRAL,
    val action: AppNoticeAction? = null,
) {
    /** 当前提示停留时长：有动作 6000ms，无动作 4000ms。 */
    val durationMillis: Long
        get() = if (action != null) DURATION_WITH_ACTION_MS else DURATION_WITHOUT_ACTION_MS

    /** 是否携带动作（带动作提示受队列保护且永不被顶掉）。 */
    val hasAction: Boolean
        get() = action != null

    companion object {
        const val DURATION_WITHOUT_ACTION_MS: Long = 4_000L
        const val DURATION_WITH_ACTION_MS: Long = 6_000L

        fun plain(
            id: String,
            text: String,
            tone: AppNoticeTone = AppNoticeTone.NEUTRAL,
            action: AppNoticeAction? = null,
        ): AppNotice = AppNotice(
            id = id,
            text = AppNoticeText.Plain(text),
            tone = tone,
            action = action,
        )

        fun resource(
            id: String,
            @StringRes resId: Int,
            tone: AppNoticeTone = AppNoticeTone.NEUTRAL,
            action: AppNoticeAction? = null,
        ): AppNotice = AppNotice(
            id = id,
            text = AppNoticeText.Resource(resId = resId),
            tone = tone,
            action = action,
        )

        fun plural(
            id: String,
            @PluralsRes resId: Int,
            quantity: Int,
            tone: AppNoticeTone = AppNoticeTone.NEUTRAL,
            action: AppNoticeAction? = null,
        ): AppNotice = AppNotice(
            id = id,
            text = AppNoticeText.Quantity(resId = resId, quantity = quantity),
            tone = tone,
            action = action,
        )
    }
}

/** 在组合内按当前语言解析三种文案来源。 */
@Composable
fun AppNoticeText.asString(): String = when (this) {
    is AppNoticeText.Plain -> text
    is AppNoticeText.Resource -> stringResource(resId)
    is AppNoticeText.Quantity -> pluralStringResource(resId, quantity)
}
