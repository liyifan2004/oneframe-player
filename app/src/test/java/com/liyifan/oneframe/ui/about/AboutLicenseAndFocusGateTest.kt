/*
[INPUT]: 依赖 JUnit 4、java.io.File、javax.xml.parsers.DocumentBuilderFactory 与 test/testing.KotlinSourceScanner；读取 ui/about/AboutScreen.kt、res/raw 许可证全文、values/strings.xml 与 values-en/strings.xml
[OUTPUT]: 导出 AboutLicenseAndFocusGateTest（Apache 2.0 与 Lucide ISC 全文资源存在且内容完整、开源组件清单与中英字符串覆盖实际依赖且页脚不再宣称仓库查看、许可行与 GitHub 链接统一使用可聚焦组件并带可读许可证底部弹层、许可行 ChevronRight 按 RTL 镜像、GitHub 打开为主操作且复制为等宽中性次操作及打开浏览器经应用内主动启动守卫且 suppressPause = false、许可详情必须经 AppBottomSheet 且不得用 AppAlertDialog 并保留 SelectionContainer 与 rememberFocusReturnOnDismiss 焦点归还、复制按钮与打开失败提示经全局 AppNotice/AppNoticeAction 投递且无 Snackbar 宿主源码门禁，共 3 个用例）
[POS]: test/ui/about 的关于页开源许可与链接焦点回归门禁。锁定许可证全文随包分发、组件清单完整、每个链接/许可能达 D-pad 焦点且许可详情底部弹层可读可选可滚、许可行尾箭头 RTL 镜像、GitHub 浏览器打开叠加 FLAG_ACTIVITY_NO_USER_ACTION、仅抑制自动画中画且不抑制后台播放暂停、关于页提示全部走全局提示通道。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.about

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class AboutLicenseAndFocusGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun resourceFile(relativePath: String): File {
        val candidates = listOf(
            File(workingDir, "src/main/res/$relativePath"),
            File(workingDir, "app/src/main/res/$relativePath"),
        )
        return candidates.first { it.isFile }
    }

    private fun readStrings(relativePath: String): Map<String, String> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(resourceFile(relativePath))
        val nodes = document.getElementsByTagName("string")
        val result = linkedMapOf<String, String>()
        for (index in 0 until nodes.length) {
            val element = nodes.item(index) as Element
            val name = element.getAttribute("name")
            if (name.startsWith("about_license_")) {
                result[name] = element.textContent.trim()
            }
        }
        return result
    }

    private fun rawSource(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .readText(Charsets.UTF_8)

    @Test
    fun raw_license_texts_are_bundled_with_full_content() {
        val apache = resourceFile("raw/license_apache_2_0.txt").readText(Charsets.UTF_8)
        val lucide = resourceFile("raw/license_lucide_isc.txt").readText(Charsets.UTF_8)
        assertTrue("Apache 2.0 全文缺少标题", apache.contains("Apache License") && apache.contains("Version 2.0"))
        assertTrue("Apache 2.0 全文缺少核心条款", apache.contains("TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION") && apache.contains("Grant of Patent License") && apache.contains("Limitation of Liability"))
        assertTrue("Apache 2.0 全文缺少结束标记", apache.contains("END OF TERMS AND CONDITIONS"))
        assertTrue("Apache 2.0 全文长度异常", apache.length > 10_000)
        assertTrue("Lucide ISC 全文缺少许可名称", lucide.contains("ISC License"))
        assertTrue("Lucide ISC 全文缺少授权条款", lucide.contains("Permission to use, copy, modify, and/or distribute"))
        assertTrue("Lucide ISC 全文缺少免责声明", lucide.contains("THE SOFTWARE IS PROVIDED \"AS IS\""))
        assertTrue("Lucide ISC 全文缺少 Feather 来源说明", lucide.contains("Feather"))
    }

    @Test
    fun strings_and_component_manifest_cover_actual_dependencies_in_both_locales() {
        val zh = readStrings("values/strings.xml")
        val en = readStrings("values-en/strings.xml")
        val requiredKeys = listOf(
            "about_license_component_kotlin_coroutines",
            "about_license_component_jetpack_compose",
            "about_license_component_androidx_core",
            "about_license_component_androidx_lifecycle",
            "about_license_component_navigation_compose",
            "about_license_component_media3_exoplayer",
            "about_license_component_room",
            "about_license_component_workmanager",
            "about_license_component_profileinstaller",
            "about_license_component_lucide",
            "about_license_apache_2_0",
            "about_license_isc",
            "about_license_view_action_format",
            "about_license_load_failed",
            "about_license_footer",
        )
        requiredKeys.forEach { key ->
            assertTrue("中文字符串缺少 $key", zh.containsKey(key) && zh.getValue(key).isNotBlank())
            assertTrue("英文字符串缺少 $key", en.containsKey(key) && en.getValue(key).isNotBlank())
        }
        assertTrue(
            "中英许可文案不得再声称完整文本仅在仓库提供或仓库查看",
            !zh.getValue("about_license_footer").contains("仓库") &&
                !en.getValue("about_license_footer").contains("repository", ignoreCase = true),
        )
        assertTrue("中文页脚应说明点按组件查看全文", zh.getValue("about_license_footer").contains("点按"))
        assertTrue("英文页脚应说明点按组件查看全文", en.getValue("about_license_footer").contains("Tap"))

        val about = rawSource("ui/about/AboutScreen.kt")
        requiredKeys.filter { it.startsWith("about_license_component_") || it == "about_license_isc" }
            .forEach { key ->
                assertTrue("关于页未引用 $key", about.contains("R.string.$key"))
            }
        assertTrue(
            "关于页必须从 res/raw 读取两份许可证全文",
            about.contains("R.raw.license_apache_2_0") && about.contains("R.raw.license_lucide_isc"),
        )
    }

    @Test
    fun license_rows_and_github_entries_are_focusable_and_dpad_accessible() {
        val source = rawSource("ui/about/AboutScreen.kt")
        val code = KotlinSourceScanner.maskNonCode(source)
        val rowStart = code.indexOf("private fun LicenseComponentRow(")
        val rowEnd = code.indexOf("private fun LicenseTextDialog(", rowStart)
        assertTrue("应找到许可行与许可弹窗实现", rowStart >= 0 && rowEnd > rowStart)
        val rowBlock = code.substring(rowStart, rowEnd)
        assertTrue(
            "许可组件行必须使用带焦点环与 Role.Button 语义的 AppClickableSurface",
            rowBlock.contains("AppClickableSurface(") &&
                rowBlock.contains("onClickLabel = viewAction") &&
                rowBlock.contains("R.string.about_license_view_action_format"),
        )
        assertTrue(
            "每个许可组件行必须挂接归还焦点用的 FocusRequester",
            code.contains("val licenseFocusRequesters = remember") &&
                source.contains("Modifier.focusRequester(licenseFocusRequesters[index])"),
        )
        assertTrue(
            "许可行尾 ChevronRight 必须按 RTL 镜像（读取 LocalLayoutDirection，RTL 时 scaleX = -1f）",
            rowBlock.contains("LocalLayoutDirection.current == LayoutDirection.Rtl") &&
                rowBlock.contains("AppIcons.ChevronRight") &&
                rowBlock.contains(".scale(scaleX = if (isRtl) -1f else 1f, scaleY = 1f)"),
        )
        val openUriStart = code.indexOf("override fun openUri(")
        assertTrue("应找到 GitHub 打开链接实现", openUriStart >= 0)
        val openUriEnd = (openUriStart + 700).coerceAtMost(code.length)
        val openUriBlock = code.substring(openUriStart, openUriEnd)
        assertTrue(
            "GitHub 浏览器打开必须经 markAppInitiatedExternalIntent 叠加 FLAG_ACTIVITY_NO_USER_ACTION 并经 launchAppInitiatedExternalActivity(suppressPause = false) 守卫，不抑制后台播放暂停",
            openUriBlock.contains("launchAppInitiatedExternalActivity(suppressPause = false)") &&
                openUriBlock.contains("markAppInitiatedExternalIntent(") &&
                openUriBlock.contains("Intent(Intent.ACTION_VIEW, Uri.parse(uri))") &&
                openUriBlock.contains("context.startActivity(intent)"),
        )
        assertFalse(
            "GitHub 浏览器打开不得使用默认 suppressPause = true 的 launchAppInitiatedExternalActivity 重载",
            Regex("""launchAppInitiatedExternalActivity\s*\{""").containsMatchIn(openUriBlock),
        )
        assertFalse(
            "GitHub 浏览器打开不得回退为裸 runCatching { context.startActivity }",
            Regex("""runCatching\s*\{\s*val intent = Intent""").containsMatchIn(openUriBlock),
        )
        val licenseDialogStart = code.indexOf("private fun LicenseTextDialog(")
        val licenseDialogEnd = code.indexOf("@Composable\nprivate fun BrandHeader(", licenseDialogStart)
        assertTrue("应找到 LicenseTextDialog 实现", licenseDialogStart >= 0 && licenseDialogEnd > licenseDialogStart)
        val licenseDialogBlock = code.substring(licenseDialogStart, licenseDialogEnd)
        val headingIndex = licenseDialogBlock.indexOf("AppTextStyles.heading")
        val closeButtonIndex = licenseDialogBlock.indexOf("AppButton(")
        val selectionIndex = licenseDialogBlock.indexOf("SelectionContainer")
        assertTrue(
            "许可弹层关闭按钮必须位于标题之下、SelectionContainer 之前且保持 AppButton Secondary",
            headingIndex >= 0 &&
                closeButtonIndex > headingIndex &&
                selectionIndex > closeButtonIndex &&
                licenseDialogBlock.contains("AppButtonVariant.Secondary"),
        )
        assertTrue(
            "许可详情必须经 AppBottomSheet 展示、保留 SelectionContainer 且不自带滚动限高，关闭经 rememberFocusReturnOnDismiss 归还行焦点",
            code.contains("private fun LicenseTextDialog(") &&
                code.contains("AppBottomSheet(") &&
                !code.contains("AppAlertDialog(") &&
                !code.contains("AppLayout.dialogMaxHeight") &&
                !code.contains("verticalScroll(rememberScrollState())") &&
                code.contains("paneTitle = title") &&
                code.contains("AppTextStyles.heading") &&
                code.contains("SelectionContainer") &&
                code.contains("AppButton(") &&
                code.contains("AppButtonVariant.Secondary") &&
                code.contains("rememberFocusReturnOnDismiss(") &&
                code.contains("visible = selectedLicenseIndex != null") &&
                code.contains("restoreRequester = licenseReturnRequester") &&
                code.contains("licenseReturnRequester = licenseFocusRequesters[index]") &&
                code.contains("AppLog.w(") &&
                code.contains("R.string.about_license_load_failed"),
        )
        val openButtons = KotlinSourceScanner.callBlocks(source, "AppPrimaryButton")
            .filter { block -> block.text.contains("R.string.about_open_github_repo") }
        val copyButtons = KotlinSourceScanner.callBlocks(source, "AppSecondaryButton")
            .filter { block -> block.text.contains("R.string.about_copy_github_repo") }
        assertTrue(
            "打开 GitHub 仓库必须使用强调主操作 AppPrimaryButton，复制地址使用中性 AppSecondaryButton",
            openButtons.size == 1 && copyButtons.size == 1,
        )
        assertTrue(
            "GitHub 两按钮在 FlowRow 中以 weight(1f) 等宽且沿用组件 48dp 最小高度、复制不声明危险语义",
            openButtons.single().text.contains("weight(1f)") &&
                copyButtons.single().text.contains("weight(1f)") &&
                !copyButtons.single().text.contains("destructive"),
        )
        assertTrue(
            "复制按钮必须写剪贴板并经全局 AppNotice 投递已复制提示，打开失败附 AppNoticeAction 一键复制，页面不得再自建 Snackbar 宿主",
            code.contains("clipboardManager.setText(AnnotatedString(REPOSITORY_URL))") &&
                copyButtons.single().text.contains("AppNotice") &&
                copyButtons.single().text.contains("R.string.about_github_repo_copied") &&
                code.contains("LocalAppNoticeController.current") &&
                code.contains("AppNotice.resource(") &&
                code.contains("AppNoticeAction(label = copyRepoLabel)") &&
                code.contains("AppNoticeTone.DANGER") &&
                code.contains("R.string.about_open_github_failed") &&
                !code.contains("showSnackbar(") &&
                !code.contains("SnackbarHostState") &&
                !code.contains("AppSnackbarHost"),
        )
        assertTrue(
            "关于页提示 id 必须经 nextAboutNoticeId( 与 aboutNoticeCounter 递增序号生成，防止固定 id 被同 id 去重吞掉",
            code.contains("aboutNoticeCounter") &&
                source.contains("aboutNoticeCounter.incrementAndGet()") &&
                source.contains("private val nextAboutNoticeId: (String) -> String") &&
                Regex("""nextAboutNoticeId\(""").findAll(source).count() >= 3,
        )
        assertFalse(
            "GitHub 链接区不得继续用 AppTextButton 承载复制主入口",
            KotlinSourceScanner.callBlocks(source, "AppTextButton")
                .any { block -> block.text.contains("R.string.about_copy_github_repo") },
        )
        assertFalse(
            "关于页不得用不可聚焦的 LinkAnnotation、裸 clickable 或 pointerInput 代替按钮入口",
            code.contains("LinkAnnotation") ||
                code.contains("Modifier.clickable") ||
                code.contains(".clickable(") ||
                code.contains("pointerInput("),
        )
        assertFalse("关于页不得引入内联 FontWeight", code.contains("fontWeight"))
    }
}
