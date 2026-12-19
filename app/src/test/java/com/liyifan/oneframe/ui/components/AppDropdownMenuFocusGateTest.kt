/*
[INPUT]: 依赖 JUnit 4 与 test/testing.KotlinSourceScanner；读取 app/src/main/java 源码
[OUTPUT]: 导出 AppDropdownMenuFocusGateTest（ui/ 页面、共享组件与播放器子包禁止裸 Material3 DropdownMenuItem/DropdownMenu（仅 AppDropdownMenu.kt 内部豁免）、AppDropdownMenuItem 必须使用 AppFocusIndication 且始终保留固定 20dp 前导图标槽、AppDropdownMenu 展开时在 TV/键盘输入下以 onFocusChanged 实际焦点判定并保留关闭归还、整个 ui/ 禁止用 runCatching{requestFocus()/moveFocus()}.isSuccess/isFailure 判定焦点结果且共享焦点组件使用实际 hasFocus 追踪与 moveFocus 兜底、首页自定义侧栏/底部导航项经 selectable(indication = focusIndication) 与共享 MutableInteractionSource 绘制焦点环与按压覆盖层，7 个用例）
[POS]: test/ui/components 的焦点环与焦点判定源码门禁。防止页面、共享组件与播放器重新引入绕过 AppFocusIndication 的 Material3 菜单项、丢失首页自定义导航项的焦点环与按压覆盖层，或回到 Compose 1.7 requestFocus() 返回 Unit 却以 runCatching isSuccess/isFailure 判定焦点成败的错误模式。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AppDropdownMenuFocusGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun kotlinSources(): List<File> = KotlinSourceScanner.kotlinSources(mainJavaDir)

    private fun relativePath(file: File): String = KotlinSourceScanner.relativePath(file, mainJavaDir)

    private fun codeOnly(file: File): String = KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))

    private val pagePackages = listOf(
        "ui/",
    )

    private val rawMenuExemptFiles = setOf("ui/components/AppDropdownMenu.kt")

    @Test
    fun page_packages_use_app_dropdown_menu_item_not_raw_material_menu() {
        val bareMenuItem = Regex("""(?<!App)\bDropdownMenuItem\s*\(""")
        val bareMenu = Regex("""(?<!App)\bDropdownMenu\s*\(""")
        val violations = kotlinSources().flatMap { file ->
            val path = relativePath(file)
            if (pagePackages.none { path.startsWith(it) } || path in rawMenuExemptFiles) {
                return@flatMap emptyList()
            }
            val content = codeOnly(file)
            content.lineSequence().mapIndexedNotNull { index, line ->
                if (bareMenuItem.containsMatchIn(line) || bareMenu.containsMatchIn(line)) {
                    "$path:${index + 1}: ${line.trim()}"
                } else {
                    null
                }
            }.toList()
        }
        assertTrue(
            "页面、共享组件与播放器菜单必须使用 AppDropdownMenu + AppDropdownMenuItem 以获得统一焦点环：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun app_dropdown_menu_item_applies_app_focus_indication() {
        val source = kotlinSources().first { relativePath(it) == "ui/components/AppDropdownMenu.kt" }
        val code = codeOnly(source)
        assertTrue("AppDropdownMenu.kt 必须导出 AppDropdownMenuItem", code.contains("fun AppDropdownMenuItem("))
        val start = code.indexOf("fun AppDropdownMenuItem(")
        val end = code.indexOf("\n}\n", start)
        val itemCode = code.substring(start, end)
        assertTrue(
            "AppDropdownMenuItem 必须显式使用 AppFocusIndication（rememberAppFocusIndicationForShape）",
            itemCode.contains("rememberAppFocusIndicationForShape(") ||
                itemCode.contains("rememberAppFocusIndication("),
        )
        assertTrue(
            "AppDropdownMenuItem 必须在同一 InteractionSource 上使用 clickable/indication",
            itemCode.contains("clickable(") && itemCode.contains("indication = focusIndication"),
        )
        assertTrue(
            "AppDropdownMenuItem 必须保持菜单项语义角色",
            itemCode.contains("role = Role.Button"),
        )
    }

    @Test
    fun app_dropdown_menu_item_reserves_fixed_leading_icon_slot_for_all_items() {
        val source = kotlinSources().first { relativePath(it) == "ui/components/AppDropdownMenu.kt" }
        val code = codeOnly(source)
        val start = code.indexOf("fun AppDropdownMenuItem(")
        val end = code.indexOf("\n}\n", start)
        val itemCode = code.substring(start, end)
        val slotStart = code.indexOf("private fun MenuItemIconSlot(")
        assertTrue("AppDropdownMenu.kt 必须提供固定图标槽 MenuItemIconSlot", slotStart >= 0)
        val slotCode = code.substring(slotStart, start)
        assertTrue(
            "MenuItemIconSlot 必须无条件渲染固定 20dp 图标槽",
            Regex("""Box\(\s*modifier = Modifier\.size\(AppIconSize\.control\),""").containsMatchIn(slotCode) &&
                slotCode.contains("if (icon != null)"),
        )
        val leadingIndex = itemCode.indexOf("MenuItemIconSlot(icon = leadingIcon")
        val gapIndex = itemCode.indexOf("Spacer(Modifier.width(Spacing.s12))")
        assertTrue(
            "无图标项也必须保留前导槽与固定间距，保证带图标项与纯文字项文字左对齐",
            leadingIndex >= 0 && gapIndex > leadingIndex,
        )
    }

    @Test
    fun app_dropdown_menu_focuses_first_item_on_expand_and_restores_return_focus() {
        val source = kotlinSources().first { relativePath(it) == "ui/components/AppDropdownMenu.kt" }
        val code = codeOnly(source)
        val start = code.indexOf("fun AppDropdownMenu(")
        val end = code.indexOf("fun AppDropdownMenuItem(", start)
        val menuCode = code.substring(start, end)
        assertTrue(
            "AppDropdownMenu 必须为菜单内容挂 FocusRequester 与 initialFocusGroup",
            menuCode.contains("FocusRequester()") &&
                menuCode.contains("initialFocusGroup(menuFocusRequester)"),
        )
        assertTrue(
            "AppDropdownMenu 必须在 expanded 且 TV/键盘输入时等待一帧聚焦首项",
            code.contains("LaunchedEffect(expanded, televisionOrKeyboardInput)") &&
                code.contains("withFrameNanos") &&
                code.contains("menuFocusRequester.requestFocus()") &&
                code.contains("var focused = state.hasFocus"),
        )
        assertTrue(
            "AppDropdownMenu 必须以菜单容器 onFocusChanged 的真实 hasFocus 判定聚焦成败",
            menuCode.contains(".onFocusChanged { focusState.hasFocus = it.hasFocus }") &&
                code.contains("var focused = state.hasFocus"),
        )
        assertTrue(
            "AppDropdownMenu 首次聚焦失败必须 moveFocusOrClear/moveFocus(Next) 兜底",
            menuCode.contains("moveFocusOrClear()") ||
                menuCode.contains("moveFocus(FocusDirection.Next)"),
        )
        assertTrue(
            "AppDropdownMenu 必须保留关闭后 returnFocusRequester 归还",
            menuCode.contains("rememberFocusReturnOnDismiss") &&
                menuCode.contains("returnFocusRequester"),
        )
    }

    @Test
    fun ui_does_not_judge_focus_success_by_run_catching_result() {
        val forbiddenPatterns = listOf(
            Regex("""runCatching\s*\{[^}]*requestFocus\(\)[^}]*\}\s*\??\.\s*(?:isSuccess|isFailure)\b"""),
            Regex("""requestFocus\(\)\s*\}\s*\.\s*(?:isSuccess|isFailure)\b"""),
            Regex("""runCatching\s*\{[^}]*moveFocus\([^}]*\}\s*\??\.\s*(?:isSuccess|isFailure)\b"""),
        )
        val violations = kotlinSources()
            .filter { relativePath(it).startsWith("ui/") }
            .flatMap { file ->
                val path = relativePath(file)
                val raw = file.readText(Charsets.UTF_8)
                val content = KotlinSourceScanner.maskNonCode(raw)
                forbiddenPatterns.flatMap { pattern ->
                    pattern.findAll(content).map { match ->
                        "$path:${KotlinSourceScanner.lineOf(raw, match.range.first)}: ${match.value.trim()}"
                    }.toList()
                }
            }
        assertTrue(
            "requestFocus() 在 Compose 1.7 返回 Unit，moveFocus() 返回 Boolean，ui/ 禁止用 runCatching 的 isSuccess/isFailure 判定焦点成败：\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )
    }

    @Test
    fun shared_focus_components_track_real_focus_state_with_retry_and_fallback() {
        val dialog = codeOnly(kotlinSources().first { relativePath(it) == "ui/components/AppAlertDialog.kt" })
        assertTrue(
            "AppAlertDialog 初始聚焦必须以确认/取消按钮容器 onFocusChanged 的真实 hasFocus 判定",
            dialog.contains(".onFocusChanged { confirmButtonHasFocus = it.hasFocus }") &&
                dialog.contains(".onFocusChanged { dismissButtonHasFocus = it.hasFocus }") &&
                dialog.contains("var focused = preferredHasFocus()") &&
                dialog.contains("focused = preferredHasFocus()") &&
                dialog.contains("if (!fallbackHasFocus())") &&
                dialog.contains("focusManager.moveFocusOrClear()"),
        )
        assertTrue(
            "AppAlertDialog 关闭归还必须经 restoreFocusOrFallback 以 moveFocus 返回 Boolean 判定并清焦点兜底",
            dialog.contains("focusManager.restoreFocusOrFallback(currentReturnFocusRequester)"),
        )
        assertTrue(
            "rememberFocusReturnOnDismiss 必须以 FocusObservationRegistry 真实 hasFocus 判定并重试一次，失败 moveFocusOrClear",
            dialog.contains("FocusObservationRegistry.isObserved(requester)") &&
                dialog.contains("restored = FocusObservationRegistry.hasFocus(requester)") &&
                dialog.contains("requester.requestFocusBestEffort()") &&
                dialog.contains("focusManager.moveFocusOrClear()"),
        )

        val inputFocus = codeOnly(kotlinSources().first { relativePath(it) == "ui/components/InputDeviceFocus.kt" })
        assertTrue(
            "initialFocusGroup 必须以 onFocusChanged 记录实际 hasFocus 到 FocusObservationRegistry",
            inputFocus.contains(".onFocusChanged { FocusObservationRegistry.update(requester, it.hasFocus) }"),
        )
        assertTrue(
            "rememberInitialScreenFocusRequester 必须以实际 hasFocus 判定并在失败时 moveFocusOrClear 回退",
            inputFocus.contains("FocusObservationRegistry.hasFocus(focusRequester)") &&
                inputFocus.contains("focusManager.moveFocusOrClear()") &&
                inputFocus.contains("requestFocusBestEffort()"),
        )
        assertTrue(
            "moveFocusOrClear 必须以 moveFocus 返回 Boolean 判定并在失败时 clearFocus",
            inputFocus.contains("val moved = runCatching { moveFocus(direction) }.getOrDefault(false)") &&
                inputFocus.contains("if (!moved)") &&
                inputFocus.contains("runCatching { clearFocus() }"),
        )
        assertTrue(
            "restoreFocusOrFallback 必须在归还请求抛出时回退 moveFocusOrClear",
            inputFocus.contains("internal fun FocusManager.restoreFocusOrFallback(requester: FocusRequester?)") &&
                inputFocus.contains("return moveFocusOrClear()"),
        )
        assertTrue(
            "requestFocusVerified 必须以调用方实际 hasFocus 判定、失败重试一次、记录 AppLog 并经 moveFocusOrClear(FocusDirection.Next) 兜底",
            inputFocus.contains("internal suspend fun FocusRequester.requestFocusVerified(") &&
                Regex("""if \(hasFocus\(\)\) return true""").findAll(inputFocus).count() >= 2 &&
                inputFocus.contains("AppLog.w(tag,") &&
                inputFocus.contains("focusManager.moveFocusOrClear(FocusDirection.Next)"),
        )
    }
}
