/*
[INPUT]: 依赖 JUnit 4 与 test/testing.KotlinSourceScanner；依赖主源码 ui/importflow 的 ImportScreen.kt、ImportComponents.kt、ImportSearchBar.kt、ImportViewModel.kt 源码
[OUTPUT]: 导出 ImportModernizationGateTest（导入页全局提示通道无自建 Snackbar、已选清单 AppBottomSheet、AppSearchField 与 AppIconButton 必填说明及 AppSpinner、扫描取消空态中性信息图标与 AppStatusBanner 语义档及 AppIconSize 四档、ImportViewModel 导入进度与取消接线 5 个源码门禁用例）
[POS]: ui/importflow 的单元测试。锁定导入页现代化组件与提示通道契约，以及 ViewModel 导入任务接线；与 ImportScreenSemanticsTest 同目录。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ImportModernizationGateTest {
    @Test
    fun import_page_routes_notices_through_global_host_without_custom_snackbar() {
        val screen = maskedSource("ui/importflow/ImportScreen.kt")
        val rawScreen = rawSource("ui/importflow/ImportScreen.kt")
        assertFalse(
            "导入页不得自建 Snackbar 宿主或调用 showSnackbar",
            rawScreen.contains("SnackbarHostState") ||
                rawScreen.contains("AppSnackbarHost") ||
                screen.contains("showSnackbar("),
        )
        assertTrue(
            "导入页提示统一经 LocalAppNoticeController 投递 AppNotice",
            screen.contains("LocalAppNoticeController.current") &&
                screen.contains("AppNotice.plain(") &&
                screen.contains("AppNotice.resource(") &&
                screen.contains("importNoticeTone(") &&
                screen.contains("importNoticeId("),
        )
    }

    @Test
    fun selected_folder_list_uses_app_bottom_sheet() {
        val screen = maskedSource("ui/importflow/ImportScreen.kt")
        assertTrue(
            "已选清单使用 AppBottomSheet 并可逐行移除",
            screen.contains("AppBottomSheet(") && !screen.contains("AppAlertDialog"),
        )
    }

    @Test
    fun import_page_uses_app_search_field_icon_button_hints_and_spinner() {
        val screen = maskedSource("ui/importflow/ImportScreen.kt")
        val searchBar = maskedSource("ui/importflow/ImportSearchBar.kt")
        assertTrue(
            "搜索输入改用 W0 AppSearchField 并删除旧输入框与旧图标按钮",
            searchBar.contains("AppSearchField(") &&
                !searchBar.contains("AppOutlinedTextField") &&
                !searchBar.contains("AppFocusIconButton"),
        )
        assertTrue(
            "顶栏图标按钮使用 AppIconButton 并传必填说明，扫描中显示 AppSpinner",
            screen.contains("AppIconButton(") &&
                screen.contains("hint =") &&
                screen.contains("AppSpinner(") &&
                !screen.contains("AppFocusIconButton"),
        )
    }

    @Test
    fun scan_cancel_empty_state_uses_info_icon_and_status_banners_use_semantic_tones() {
        val screen = maskedSource("ui/importflow/ImportScreen.kt")
        val components = maskedSource("ui/importflow/ImportComponents.kt")
        assertTrue(
            "扫描取消空态不再使用 SearchOff，改为中性信息图标",
            screen.contains("icon = AppIcons.Info") &&
                !screen.contains("icon = AppIcons.SearchOff"),
        )
        assertTrue(
            "错误与受限状态使用 AppStatusBanner 语义档，图标尺寸只用 AppIconSize 四档",
            components.contains("AppStatusBanner(") &&
                components.contains("AppStatusBannerTone.Error") &&
                components.contains("AppStatusBannerTone.Warning") &&
                !components.contains("AppIconSize.s18") &&
                !components.contains("AppIconSize.s22"),
        )
    }

    @Test
    fun import_view_model_wires_import_progress_and_cancel() {
        val viewModel = maskedSource("ui/importflow/ImportViewModel.kt")
        assertTrue(
            "ImportViewModel 接入导入进度与取消导入",
            viewModel.contains("ImportTaskState.Cancelled") &&
                viewModel.contains("repository.importTaskState.collect") &&
                viewModel.contains("fun cancelImport()") &&
                viewModel.contains("importProgress =") &&
                viewModel.contains("withImportRunning(") &&
                viewModel.contains("withImportCancelled()"),
        )
    }

    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile

    private val mainJavaDir: File by lazy {
        KotlinSourceScanner.resolveMainJavaDir(workingDir)
    }

    private fun rawSource(relativePath: String): String {
        if (relativePath == "ui/importflow/ImportScreen.kt") {
            return KotlinSourceScanner.importScreenSource(mainJavaDir, mask = false)
        }
        return KotlinSourceScanner.kotlinSources(mainJavaDir).first {
            KotlinSourceScanner.relativePath(it, mainJavaDir) == relativePath
        }.readText(Charsets.UTF_8)
    }

    private fun maskedSource(relativePath: String): String = KotlinSourceScanner.maskNonCode(rawSource(relativePath))
}
