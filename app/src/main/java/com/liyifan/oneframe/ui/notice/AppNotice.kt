/*
[INPUT]: 依赖 android.content.Context、androidx.annotation（PluralsRes、StringRes）、androidx.compose.runtime.Composable、androidx.compose.ui.res（pluralStringResource、stringResource）
[OUTPUT]: 导出 AppNoticeTone（NEUTRAL/DANGER）、AppNoticeText（Plain/Resource/Quantity 三种文案来源，Resource 与 Quantity 支持格式化 args 与 asString 组合解析）、AppNoticeAction(label、onAction)、AppNotice（id、text、tone、action、durationMillis、hasAction）、companion 构造器 plain/resource/plural 与 internal resolveNoticeResourceText(context, resId, args)、resolveNoticePluralText(context, resId, quantity, args) 非组合资源解析
[POS]: ui/notice 的唯一消息模型。全部页面与进程级总线经它投递提示，资源/复数文案可带格式化参数并延迟到宿主按当前语言解析；AppNoticeQueuePolicy 依据 action 判定时长与保护级别，AppNoticeHost 负责文案解析与渲染。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.notice

import android.content.Context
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

/** 提示文案的三种来源：纯字符串、字符串资源 id、复数资源 id + 数量；资源来源可附格式化参数。 */
sealed interface AppNoticeText {
    data class Plain(val text: String) : AppNoticeText

    data class Resource(
        @StringRes val resId: Int,
        val args: List<Any> = emptyList(),
    ) : AppNoticeText

    data class Quantity(
        @PluralsRes val resId: Int,
        val quantity: Int,
        val args: List<Any> = emptyList(),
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
            args: List<Any> = emptyList(),
        ): AppNotice = AppNotice(
            id = id,
            text = AppNoticeText.Resource(resId = resId, args = args),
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

/** 在组合内按当前语言解析三种文案来源与可选格式化参数。 */
@Composable
fun AppNoticeText.asString(): String = when (this) {
    is AppNoticeText.Plain -> text
    is AppNoticeText.Resource -> stringResourceWithArgs(resId, args)
    is AppNoticeText.Quantity -> pluralStringResourceWithArgs(resId, quantity, args)
}

private const val ARGS_COUNT_THREE: Int = 3
private const val ARGS_COUNT_FOUR: Int = 4
private const val ARG_INDEX_THIRD: Int = 3

@Composable
private fun stringResourceWithArgs(
    @StringRes resId: Int,
    args: List<Any>,
): String = when (args.size) {
    0 -> stringResource(resId)
    1 -> stringResource(resId, args[0])
    2 -> stringResource(resId, args[0], args[1])
    ARGS_COUNT_THREE -> stringResource(resId, args[0], args[1], args[2])
    ARGS_COUNT_FOUR -> stringResource(resId, args[0], args[1], args[2], args[ARG_INDEX_THIRD])
    else -> throw IllegalArgumentException("提示文案格式化参数最多支持 4 个")
}

@Composable
private fun pluralStringResourceWithArgs(
    @PluralsRes resId: Int,
    quantity: Int,
    args: List<Any>,
): String = when (args.size) {
    0 -> pluralStringResource(resId, quantity)
    1 -> pluralStringResource(resId, quantity, args[0])
    2 -> pluralStringResource(resId, quantity, args[0], args[1])
    ARGS_COUNT_THREE -> pluralStringResource(resId, quantity, args[0], args[1], args[2])
    ARGS_COUNT_FOUR -> pluralStringResource(
        resId,
        quantity,
        args[0],
        args[1],
        args[2],
        args[ARG_INDEX_THIRD],
    )
    else -> throw IllegalArgumentException("提示文案格式化参数最多支持 4 个")
}

/** 非组合路径按当前 Context 语言解析带格式化参数的字符串资源；最多支持 4 个格式化参数。 */
internal fun resolveNoticeResourceText(
    context: Context,
    @StringRes resId: Int,
    args: List<Any> = emptyList(),
): String = when (args.size) {
    0 -> context.getString(resId)
    1 -> context.getString(resId, args[0])
    2 -> context.getString(resId, args[0], args[1])
    ARGS_COUNT_THREE -> context.getString(resId, args[0], args[1], args[2])
    ARGS_COUNT_FOUR -> context.getString(resId, args[0], args[1], args[2], args[ARG_INDEX_THIRD])
    else -> throw IllegalArgumentException("提示文案格式化参数最多支持 4 个")
}

/** 非组合路径按当前 Context 语言解析带数量与格式化参数的复数资源；最多支持 4 个格式化参数。 */
internal fun resolveNoticePluralText(
    context: Context,
    @PluralsRes resId: Int,
    quantity: Int,
    args: List<Any> = emptyList(),
): String {
    val resources = context.resources
    return when (args.size) {
        0 -> resources.getQuantityString(resId, quantity)
        1 -> resources.getQuantityString(resId, quantity, args[0])
        2 -> resources.getQuantityString(resId, quantity, args[0], args[1])
        ARGS_COUNT_THREE -> resources.getQuantityString(resId, quantity, args[0], args[1], args[2])
        ARGS_COUNT_FOUR -> resources.getQuantityString(
            resId,
            quantity,
            args[0],
            args[1],
            args[2],
            args[ARG_INDEX_THIRD],
        )
        else -> throw IllegalArgumentException("提示文案格式化参数最多支持 4 个")
    }
}
