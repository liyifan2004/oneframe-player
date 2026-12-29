/*
[INPUT]: 依赖 Compose animation（EnterExitState、ExperimentalSharedTransitionApi、SharedTransitionLayout、SharedTransitionScope、AnimatedVisibilityScope、fadeIn/fadeOut、rememberSharedContentState、sharedBounds、ResizeMode、OverlayClip）、Compose foundation.shape.RoundedCornerShape、Compose runtime（Composable、CompositionLocalProvider、compositionLocalOf、staticCompositionLocalOf、remember、Stable）、Compose ui（Alignment、Modifier、geometry.Rect、graphics.Shape、layout.ContentScale）、ui.theme（AppRadii、Motion）
[OUTPUT]: 导出 internal MediaSharedTransitionRoot、MediaSharedRouteHost、LocalMediaSharedTransitionActive、LocalMediaSharedTransitionLeaving、shouldHideSharedContainerOverlays、shouldHidePlayerChromeDuringSharedTransition、rememberMediaSharedContainerModifier、mediaSharedContainerKey、shouldShareMediaContainer
[POS]: ui/navigation 的播放页 ↔ 媒体库共享容器转场接线层。MediaSharedTransitionRoot 在 NavHost 外层提供 SharedTransitionLayout；MediaSharedRouteHost 为路由注入 AnimatedVisibilityScope、共享转场进行中标记（isTransitionActive）与路由离场标记（targetState 为 PostExit）；rememberMediaSharedContainerModifier 为媒体封面与播放页根容器生成同一 key 的 sharedBounds 容器（Motion.medium 边界弹簧 + Motion.Enter/Exit 内容淡入淡出 + 卡片圆角胶囊裁切），非库内媒体（非正 mediaId）与无路由作用域时返回空 Modifier；shouldHideSharedContainerOverlays 让参与共享的库内缩略图在转场期间隐藏角标/进度/文案叠加，避免被 Crop 缩放裁切残字；shouldHidePlayerChromeDuringSharedTransition 让播放页离场时隐藏控件层，避免控件残留在收缩容器内。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.navigation

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SharedTransitionScope.ResizeMode
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.Motion

internal const val MEDIA_SHARED_CONTAINER_KEY_PREFIX: String = "media-shared-container-"

/** 共享容器 key：同一媒体 id 在媒体封面与播放页根容器之间匹配。 */
internal fun mediaSharedContainerKey(mediaId: Long): String = "$MEDIA_SHARED_CONTAINER_KEY_PREFIX$mediaId"

/** 仅库内正 mediaId 参与共享容器转场；外部/网络媒体（负值 id）与无效 id 不参与。 */
internal fun shouldShareMediaContainer(mediaId: Long): Boolean = mediaId > 0L

/** 共享转场进行期间，参与共享的媒体缩略图容器隐藏角标/进度/文案叠加，避免被 Crop 缩放裁切出残字。 */
internal fun shouldHideSharedContainerOverlays(mediaId: Long?, transitionActive: Boolean): Boolean = transitionActive && mediaId != null && shouldShareMediaContainer(mediaId)

/** 播放页路由离场且共享容器动画进行中时隐藏全部控件层，只保留容器底色与画面区域。 */
internal fun shouldHidePlayerChromeDuringSharedTransition(transitionActive: Boolean, routeLeaving: Boolean): Boolean = transitionActive && routeLeaving

@Stable
internal class MediaSharedRouteScope(
    val sharedTransitionScope: SharedTransitionScope,
    val animatedVisibilityScope: AnimatedVisibilityScope,
)

private val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }
private val LocalMediaSharedRouteScope = staticCompositionLocalOf<MediaSharedRouteScope?> { null }

/** 共享容器转场进行中标记：为真时播放页不挂载视频表面，避免 SurfaceView 脱离共享容器变换。 */
internal val LocalMediaSharedTransitionActive = compositionLocalOf { false }

/** 当前路由正在离场（targetState 为 PostExit）标记：播放页据此在离场转场期间隐藏控件层。 */
internal val LocalMediaSharedTransitionLeaving = compositionLocalOf { false }

/** 在 NavHost 外层建立共享元素作用域。 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun MediaSharedTransitionRoot(content: @Composable () -> Unit) {
    SharedTransitionLayout {
        val scope = this
        CompositionLocalProvider(LocalSharedTransitionScope provides scope, content = content)
    }
}

/** 为当前路由注入共享转场作用域、全局共享转场进行中标记与当前路由离场标记。 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun MediaSharedRouteHost(
    animatedVisibilityScope: AnimatedVisibilityScope,
    content: @Composable () -> Unit,
) {
    val sharedScope = LocalSharedTransitionScope.current
    val routeScope = if (sharedScope == null) {
        null
    } else {
        remember(sharedScope, animatedVisibilityScope) {
            MediaSharedRouteScope(sharedScope, animatedVisibilityScope)
        }
    }
    val transitionActive = sharedScope != null && sharedScope.isTransitionActive
    val routeLeaving = sharedScope != null &&
        animatedVisibilityScope.transition.targetState == EnterExitState.PostExit
    CompositionLocalProvider(
        LocalMediaSharedRouteScope provides routeScope,
        LocalMediaSharedTransitionActive provides transitionActive,
        LocalMediaSharedTransitionLeaving provides routeLeaving,
        content = content,
    )
}

/** 生成同一媒体共享容器的 sharedBounds 修饰符；未在共享转场作用域内或非库内媒体时返回空 Modifier。 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun rememberMediaSharedContainerModifier(
    mediaId: Long,
    clipShape: Shape = RoundedCornerShape(AppRadii.card),
): Modifier {
    val routeScope = LocalMediaSharedRouteScope.current ?: return Modifier
    if (!shouldShareMediaContainer(mediaId)) return Modifier
    return with(routeScope.sharedTransitionScope) {
        Modifier.sharedBounds(
            sharedContentState = rememberSharedContentState(key = mediaSharedContainerKey(mediaId)),
            animatedVisibilityScope = routeScope.animatedVisibilityScope,
            enter = fadeIn(animationSpec = Motion.Enter.spec),
            exit = fadeOut(animationSpec = Motion.Exit.spec),
            boundsTransform = { _, _ -> Motion.mediumSpring<Rect>() },
            resizeMode = ResizeMode.scaleToBounds(ContentScale.Crop, Alignment.Center),
            clipInOverlayDuringTransition = OverlayClip(clipShape),
        )
    }
}
