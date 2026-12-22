/*
[INPUT]: 依赖同包的 PlaybackSpeedPolicy
[OUTPUT]: 导出 SpeedApplyScope、ManualSpeedUpdate 与 SpeedScopePolicy（倍速仅当前媒体或全局记忆的新媒体初始倍速、手动调速即时持久化裁决）
[POS]: domain 层的倍速作用域规则。PlayerScreen、PlayerViewModel、后台连播与挂件切换媒体时按它决定初始倍速；PlayerScreenActions 手动调速时按它决定立即生效值与需落盘的 rememberedSpeed。临时倍速与锁定倍速不经过本策略。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

enum class SpeedApplyScope {
    CURRENT_MEDIA,
    REMEMBER_GLOBALLY,
}

/** 手动倍速调整的裁决结果：appliedSpeed 立即作用于当前媒体；rememberedSpeed 非空时立即写入持久设置。 */
data class ManualSpeedUpdate(
    val appliedSpeed: Float,
    val rememberedSpeed: Float?,
)

object SpeedScopePolicy {
    fun speedForNewMedia(scope: SpeedApplyScope, rememberedSpeed: Float): Float = when (scope) {
        SpeedApplyScope.CURRENT_MEDIA -> 1f
        SpeedApplyScope.REMEMBER_GLOBALLY -> PlaybackSpeedPolicy.clamp(rememberedSpeed)
    }

    fun shouldPersistSelectedSpeed(scope: SpeedApplyScope): Boolean = scope == SpeedApplyScope.REMEMBER_GLOBALLY

    /**
     * 手动调速（滑杆预览或档位提交）统一裁决：
     * 全局记住档每次手动调整都立即持久化，不依赖松手提交回调是否触发；仅当前媒体档只更新当前条目。
     * 临时倍速与锁定倍速走手势路径，不进入本函数。
     */
    fun resolveManualSpeedUpdate(
        scope: SpeedApplyScope,
        requestedSpeed: Float,
    ): ManualSpeedUpdate {
        val applied = PlaybackSpeedPolicy.clamp(requestedSpeed)
        return ManualSpeedUpdate(
            appliedSpeed = applied,
            rememberedSpeed = applied.takeIf { shouldPersistSelectedSpeed(scope) },
        )
    }
}
