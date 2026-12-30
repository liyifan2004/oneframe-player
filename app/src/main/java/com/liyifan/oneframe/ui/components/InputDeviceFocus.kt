/*
[INPUT]: 依赖 android.content.Context、android.content.pm.PackageManager、android.content.res.Configuration、Compose foundation 布局无关焦点修饰（focusProperties、focusRequester、focusTarget、onFocusChanged）、runtime（Composable、LaunchedEffect、getValue、mutableStateOf、remember、setValue、withFrameNanos）、ui（Dp、focus.FocusDirection/FocusManager/FocusRequester、input.InputMode、input.key（Key、KeyEventType、key、onPreviewKeyEvent、type）、input.pointer（PointerIcon、pointerHoverIcon）、platform（LocalConfiguration、LocalContext、LocalFocusManager、LocalInputModeManager、SoftwareKeyboardController））、util.AppLog、ui.theme.Spacing
[OUTPUT]: 导出 isTelevisionUi(context, configuration)、纯规则 resolveTelevisionUi(uiModeType, hasLeanbackFeature, hasTelevisionHardwareFeature)、rememberTelevisionDevice()、rememberTelevisionOrKeyboardInput()、Modifier.interactivePointerIcon()、TelevisionOverscanHorizontal/Vertical、rememberTelevisionOverscanHorizontal()/rememberTelevisionOverscanVertical()、rememberInitialScreenFocusRequester(isReady, key, enabled) 与纯规则 shouldStartInitialScreenFocus(isReady, enabled, lastRequestedKey, currentKey)、Modifier.initialFocusGroup(requester)、Modifier.focusReturnAnchor(requester)、AppFocusReturnSink 与 AppFocusReturnSinkHost()、Modifier.releaseFocusOnBack(enabled, focusManager, keyboardController, onFocusReleased) 与焦点确认辅助 FocusObservationRegistry、FocusRequester.requestFocusBestEffort()、FocusRequester.requestFocusVerified(focusManager, hasFocus, tag, moveFocusOnFailure)、FocusManager.moveFocusOrClear()、FocusManager.restoreFocusOrFallback(requester)
[POS]: ui/components 的输入设备判定、TV 过扫描边距与焦点交互辅助。isTelevisionUi 仅按 UI 模式 TELEVISION、FEATURE_LEANBACK 或 FEATURE_TELEVISION 硬件特性判定电视，无触屏桌面与手机均返回 false；rememberTelevisionOrKeyboardInput 在 TV 判定之上叠加 InputMode.Keyboard 供 TV/键盘交互辅助使用；触屏手机返回 false 不主动请求焦点；AppFocusReturnSink 为全局不可见 1dp 焦点回收锚点（无视觉、无读屏语义），由 MainActivity 根部挂载，更新操作无可用焦点目标时承接焦点避免 Compose 把焦点落到页面首个按钮；focusReturnAnchor 为直接挂 focusRequester 的触发控件登记真实焦点观测；interactivePointerIcon 为可交互控件提供桌面鼠标手型指针，触屏无指针时无效果；TV 过扫描引用 Spacing.s32 横向 / Spacing.s24 纵向，手机与桌面返回 Spacing.none；releaseFocusOnBack 在 TV/键盘输入下先消费 Back/Escape 释放输入焦点与软键盘，避免直接退出页面；rememberInitialScreenFocusRequester 以 isReady/key 为 LaunchedEffect 键并经 rememberUpdatedState 读取 enabled，输入模式翻转不重跑首焦；initialFocusGroup 把不可聚焦容器作为焦点组并经 onFocusChanged 把组内实际 hasFocus 写入 FocusObservationRegistry；requestFocus 在 Compose 1.7 返回 Unit，焦点成败一律以 FocusState.hasFocus 或 moveFocus 返回的 Boolean 判定，失败重试一次并回退；requestFocusVerified 读取调用方 onFocusChanged 实际焦点状态，失败重试一次仍失败时记录 AppLog 并经 moveFocusOrClear 兜底。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.util.AppLog
import java.util.WeakHashMap

/**
 * 电视设备判定纯规则：仅 UI 模式 TELEVISION、Leanback 特性或电视硬件特性命中；
 * 无触屏设备（桌面/外接键鼠）不再仅凭缺少触控被判为电视。
 */
internal fun resolveTelevisionUi(
    uiModeType: Int,
    hasLeanbackFeature: Boolean,
    hasTelevisionHardwareFeature: Boolean,
): Boolean = uiModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
    hasLeanbackFeature ||
    hasTelevisionHardwareFeature

/** 统一 TV 设备判定：只按 UI 模式 TELEVISION 与 Leanback/电视硬件特性判定。 */
fun isTelevisionUi(
    context: Context,
    configuration: Configuration = context.resources.configuration,
): Boolean {
    val uiModeType = configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
    val packageManager = context.packageManager
    return resolveTelevisionUi(
        uiModeType = uiModeType,
        hasLeanbackFeature = packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK),
        hasTelevisionHardwareFeature = packageManager.hasSystemFeature(PackageManager.FEATURE_TELEVISION),
    )
}

/** TV 过扫描安全横向内边距（32dp）。 */
val TelevisionOverscanHorizontal: Dp = Spacing.s32

/** TV 过扫描安全纵向内边距（24dp）。 */
val TelevisionOverscanVertical: Dp = Spacing.s24

/** 仅 TV 设备（UI 模式 TELEVISION 或 Leanback/电视硬件特性）返回 true；带外接键盘的手机与无触屏桌面不命中。 */
@Composable
fun rememberTelevisionDevice(): Boolean {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(context, configuration) {
        isTelevisionUi(context, configuration)
    }
}

/** 组合内统一的 TV/键盘输入交互辅助判定；触屏手机与未接键盘的桌面返回 false。 */
@Composable
fun rememberTelevisionOrKeyboardInput(): Boolean {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val inputMode = LocalInputModeManager.current.inputMode
    return remember(context, configuration, inputMode) {
        isTelevisionUi(context, configuration) || inputMode == InputMode.Keyboard
    }
}

/** 桌面鼠标悬停在可交互控件上时显示手型指针；触屏无鼠标指针时不产生变化。 */
fun Modifier.interactivePointerIcon(): Modifier = pointerHoverIcon(PointerIcon.Hand)

/** TV 过扫描横向边距；手机返回 0dp。 */
@Composable
fun rememberTelevisionOverscanHorizontal(): Dp = if (rememberTelevisionDevice()) TelevisionOverscanHorizontal else Spacing.none

/** TV 过扫描纵向边距；手机返回 0dp。 */
@Composable
fun rememberTelevisionOverscanVertical(): Dp = if (rememberTelevisionDevice()) TelevisionOverscanVertical else Spacing.none

/**
 * 在 TV/键盘输入下拦截 Back/Escape：KeyDown 先消费，KeyUp 释放输入焦点与软键盘并消费，
 * 让外层返回键处理只在下一次按键时触发。触屏手机 [enabled] 为 false 时完全透传。
 */
fun Modifier.releaseFocusOnBack(
    enabled: Boolean,
    focusManager: FocusManager,
    keyboardController: SoftwareKeyboardController?,
    onFocusReleased: (() -> Unit)? = null,
): Modifier {
    if (!enabled) return this
    return onPreviewKeyEvent { event ->
        if (event.key == Key.Back || event.key == Key.Escape) {
            if (event.type == KeyEventType.KeyUp) {
                focusManager.clearFocus()
                keyboardController?.hide()
                onFocusReleased?.invoke()
            }
            true
        } else {
            false
        }
    }
}

/**
 * 焦点组实际焦点状态注册表：initialFocusGroup 经 onFocusChanged 写入 hasFocus，
 * rememberInitialScreenFocusRequester / rememberFocusReturnOnDismiss 读取真实 FocusState 判定成败。
 */
internal object FocusObservationRegistry {
    private class Entry {
        var observed: Boolean = false
        var hasFocus: Boolean by mutableStateOf(false)
    }

    private val lock = Any()
    private val entries = WeakHashMap<FocusRequester, Entry>()

    fun observe(requester: FocusRequester) {
        synchronized(lock) {
            val entry = entries.getOrPut(requester) { Entry() }
            entry.observed = true
        }
    }

    fun update(requester: FocusRequester, hasFocus: Boolean) {
        synchronized(lock) {
            val entry = entries[requester] ?: return
            entry.hasFocus = hasFocus
        }
    }

    fun reset(requester: FocusRequester) {
        synchronized(lock) {
            entries[requester]?.hasFocus = false
        }
    }

    fun isObserved(requester: FocusRequester): Boolean = synchronized(lock) {
        entries[requester]?.observed == true
    }

    fun hasFocus(requester: FocusRequester): Boolean = synchronized(lock) {
        entries[requester]?.hasFocus == true
    }
}

/**
 * 请求焦点且不依赖 requestFocus 返回值：仅把抛出异常视为本次请求失败。
 * 供没有 FocusState 回调（外部触发节点）的路径在帧边界后重试一次。
 */
internal suspend fun FocusRequester.requestFocusBestEffort(): Boolean {
    val firstAttempt = runCatching {
        requestFocus()
        true
    }.getOrDefault(false)
    if (firstAttempt) return true
    withFrameNanos { }
    return runCatching {
        requestFocus()
        true
    }.getOrDefault(false)
}

/**
 * 以调用方 onFocusChanged 记录的实际焦点状态判定请求成败：等待一帧后请求，失败重试一次；
 * 仍失败记录 AppLog 并经 moveFocusOrClear 兜底。返回最终是否获得焦点或兜底移动成功。
 */
internal suspend fun FocusRequester.requestFocusVerified(
    focusManager: FocusManager,
    hasFocus: () -> Boolean,
    tag: String = "Focus",
    moveFocusOnFailure: Boolean = true,
): Boolean {
    withFrameNanos { }
    runCatching { requestFocus() }
    withFrameNanos { }
    if (hasFocus()) return true
    withFrameNanos { }
    runCatching { requestFocus() }
    withFrameNanos { }
    if (hasFocus()) return true
    return if (moveFocusOnFailure) {
        fallbackMoveFocus(focusManager, tag)
    } else {
        fallbackToFocusReturnSink(focusManager, tag)
    }
}

private suspend fun fallbackToFocusReturnSink(focusManager: FocusManager, tag: String): Boolean {
    FocusObservationRegistry.reset(AppFocusReturnSink.requester)
    runCatching { AppFocusReturnSink.requester.requestFocus() }
    withFrameNanos { }
    if (FocusObservationRegistry.hasFocus(AppFocusReturnSink.requester)) {
        AppLog.w(tag, "焦点请求失败，已转移到不可见焦点回收锚点")
        return true
    }
    AppLog.w(tag, "焦点请求失败，已清除焦点避免跳转到页面首个按钮")
    runCatching { focusManager.clearFocus() }
    return false
}

private fun fallbackMoveFocus(focusManager: FocusManager, tag: String): Boolean {
    AppLog.w(tag, "焦点请求失败，尝试 moveFocus 兜底")
    val moved = focusManager.moveFocusOrClear(FocusDirection.Next)
    if (moved) {
        AppLog.w(tag, "焦点请求失败后已 moveFocus 兜底")
    } else {
        AppLog.w(tag, "焦点请求与兜底均失败，已清除焦点")
    }
    return moved
}

/** 以 moveFocus 返回的 Boolean 判定回退焦点是否成功；仍失败则清焦点避免悬空。 */
internal fun FocusManager.moveFocusOrClear(
    direction: FocusDirection = FocusDirection.Next,
): Boolean {
    val moved = runCatching { moveFocus(direction) }.getOrDefault(false)
    if (!moved) {
        runCatching { clearFocus() }
    }
    return moved
}

/**
 * 组合销毁或跨窗口关闭时同步归还焦点：requestFocus 抛出（目标未挂载/已移除）时
 * 回退 moveFocus(Next)，仍失败清焦点。
 */
internal fun FocusManager.restoreFocusOrFallback(requester: FocusRequester?): Boolean {
    if (requester != null) {
        val requested = runCatching {
            requester.requestFocus()
            true
        }.getOrDefault(false)
        if (requested) return true
    }
    return moveFocusOrClear()
}

private object NoInitialFocusRequested

/**
 * 首焦请求准入纯规则：仅在已就绪、处于 TV/键盘输入模式且当前状态 key 尚未请求过首焦时返回 true。
 * 同一 key 只请求一次，输入模式翻转得到的新 enabled 不改变既有 key 的请求状态。
 */
internal fun shouldStartInitialScreenFocus(
    isReady: Boolean,
    enabled: Boolean,
    lastRequestedKey: Any?,
    currentKey: Any?,
): Boolean = isReady && enabled && lastRequestedKey != currentKey

/**
 * 在 TV/键盘输入下等待页面就绪并在下一帧请求一次焦点；触屏手机不请求。
 * [key] 变化（如空态/内容态或页面切换）时重新触发，同一状态不重复抢焦点。
 * 输入模式不在 LaunchedEffect 键中：触屏手机首次按下硬件键盘使 enabled 翻转时不重新请求首焦，避免抢走用户焦点。
 * 目标经 initialFocusGroup 挂载时以 FocusObservationRegistry 的真实 hasFocus 判定成败，
 * 其余直接挂 focusRequester 的目标以请求是否抛出异常判定；失败重试一次并 moveFocus 兜底。
 */
@Composable
fun rememberInitialScreenFocusRequester(
    isReady: Boolean,
    key: Any? = Unit,
    enabled: Boolean = rememberTelevisionOrKeyboardInput(),
): FocusRequester {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val currentEnabled by rememberUpdatedState(enabled)
    val lastRequestedKey = remember { mutableStateOf<Any?>(NoInitialFocusRequested) }
    LaunchedEffect(isReady, key) {
        if (!shouldStartInitialScreenFocus(isReady, currentEnabled, lastRequestedKey.value, key)) {
            return@LaunchedEffect
        }
        lastRequestedKey.value = key
        withFrameNanos { }
        var focused: Boolean
        if (FocusObservationRegistry.isObserved(focusRequester)) {
            FocusObservationRegistry.reset(focusRequester)
            runCatching { focusRequester.requestFocus() }
            withFrameNanos { }
            focused = FocusObservationRegistry.hasFocus(focusRequester)
            if (!focused) {
                withFrameNanos { }
                runCatching { focusRequester.requestFocus() }
                withFrameNanos { }
                focused = FocusObservationRegistry.hasFocus(focusRequester)
            }
        } else {
            focused = focusRequester.requestFocusBestEffort()
        }
        if (!focused) {
            focusManager.moveFocusOrClear()
        }
    }
    return focusRequester
}

/**
 * 将不可聚焦容器声明为焦点组：requestFocus 会落到组内首个可聚焦子项，
 * 容器本身不参与方向键遍历，也不显示额外焦点节点；经 onFocusChanged 写入实际焦点状态。
 */
fun Modifier.initialFocusGroup(requester: FocusRequester): Modifier {
    FocusObservationRegistry.observe(requester)
    return this
        .onFocusChanged { FocusObservationRegistry.update(requester, it.hasFocus) }
        .focusRequester(requester)
        .focusProperties { canFocus = false }
        .focusTarget()
}

/**
 * 焦点归还锚点：为直接挂 focusRequester 的触发控件同步登记 FocusObservationRegistry，
 * 供 rememberFocusReturnOnDismiss 以真实 hasFocus 判定归还是否成功，节点被移除时能转入后备目标或清焦点。
 */
fun Modifier.focusReturnAnchor(requester: FocusRequester): Modifier {
    FocusObservationRegistry.observe(requester)
    return this
        .onFocusChanged { FocusObservationRegistry.update(requester, it.hasFocus) }
        .focusRequester(requester)
}

/**
 * 更新操作焦点回收锚点：全部可见更新目标均不可用时承接焦点，
 * 避免 Compose 清焦点或焦点节点移除后把焦点自动落到页面首个按钮（顶栏返回）并显示焦点环与气泡。
 */
object AppFocusReturnSink {
    val requester: FocusRequester = FocusRequester()
}

/** 全局唯一不可见焦点回收锚点，挂载在 MainActivity 根部；无视觉、无读屏语义。 */
@Composable
fun AppFocusReturnSinkHost() {
    Box(
        modifier = Modifier
            .size(AppComponentTokens.SemanticsAnchorSize)
            .focusReturnAnchor(AppFocusReturnSink.requester)
            .focusable()
            .clearAndSetSemantics { },
    )
}
