/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing（KotlinSourceScanner、FakeImportedFolderDao、FakeMediaItemDao）、data（ImportedFolderDao、ImportedFolderEntity、MediaRepository）、kotlinx.coroutines（runBlocking、Dispatchers、flow.first/onStart）与 strings_settings 中英资源；读取 ui/settings 下 SettingsScreen.kt、SettingsOverviewPage.kt、SettingsAboutPage.kt、SettingsComponents.kt、SettingsBackupSection.kt、SettingsBackupViewModel.kt、SettingsLibraryStatsSection.kt、SubtitlePreviewSection.kt、SettingsThemeSection.kt、data/MediaRepository.kt 与 docs/design-system.md
[OUTPUT]: 导出 SettingsRound21GateTest（备份导出/导入进行中按钮文案/加载/stateDescription/liveRegion 与中英资源、概览首块顶留白收敛 8dp、字幕预览标题 AppTextStyles.item 与 SettingLabel 对齐、统计视频/音频值占位符资源化、observeLibraryStats 经 flowOn(Dispatchers.Default) 后台聚合源码与运行线程断言、设计规范 v3.1 与实现同构门禁（覆盖层/语义 token/字阶/描边/动效/主题卡），共 6 个用例）
[POS]: test/ui/settings 的第二十一轮验收回归门禁。锁定设置备份进行中反馈、顶部留白一致性、标题层级、统计文案资源化、媒体库统计后台调度与设计规范同构，防止本轮验收问题复发。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.data.ImportedFolderDao
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.testing.FakeImportedFolderDao
import com.liyifan.oneframe.testing.FakeMediaItemDao
import com.liyifan.oneframe.testing.KotlinSourceScanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsRound21GateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun rawSource(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .readText(Charsets.UTF_8)

    private fun codeOf(path: String): String = KotlinSourceScanner.maskNonCode(rawSource(path))

    private fun resource(relativePath: String): String {
        val candidates = listOf(
            File(workingDir, "src/main/res/$relativePath"),
            File(workingDir, "app/src/main/res/$relativePath"),
        )
        return candidates.first { it.isFile }.readText(Charsets.UTF_8)
    }

    private fun stringValue(xml: String, name: String): String = Regex("""<string name="$name">([^<]*)</string>""").find(xml)?.groupValues?.get(1).orEmpty()

    private fun designSystemDoc(): String {
        val candidates = buildList {
            add(File(workingDir, "docs/design-system.md"))
            var cursor: File? = workingDir
            while (cursor != null) {
                add(File(cursor, "docs/design-system.md"))
                cursor = cursor.parentFile
            }
        }
        return candidates.first { it.isFile }.readText(Charsets.UTF_8)
    }

    @Test
    fun backup_export_and_import_show_in_progress_state_in_both_locales() {
        val viewModel = rawSource("ui/settings/SettingsBackupViewModel.kt")
        assertTrue(
            "备份 ViewModel 必须区分导出/导入进行中操作类型",
            viewModel.contains("internal enum class SettingsBackupOperation") &&
                viewModel.contains("val settingsOperation: SettingsBackupOperation? = null") &&
                viewModel.contains("val libraryOperation: SettingsBackupOperation? = null") &&
                Regex("""fun beginSettingsExport\(\): Boolean \{[\s\S]*?settingsOperation = SettingsBackupOperation\.EXPORT""")
                    .containsMatchIn(viewModel) &&
                Regex("""fun beginSettingsImport\(\): Boolean \{[\s\S]*?settingsOperation = SettingsBackupOperation\.IMPORT""")
                    .containsMatchIn(viewModel) &&
                Regex("""fun beginLibraryExport\(\): Boolean \{[\s\S]*?libraryOperation = SettingsBackupOperation\.EXPORT""")
                    .containsMatchIn(viewModel) &&
                Regex("""fun beginLibraryImport\(\): Boolean \{[\s\S]*?libraryOperation = SettingsBackupOperation\.IMPORT""")
                    .containsMatchIn(viewModel),
        )
        val components = rawSource("ui/settings/SettingsComponents.kt")
        val backupStart = components.indexOf("internal fun BackupSection(")
        val backupEnd = components.indexOf("internal fun SettingsCard(", backupStart)
        assertTrue("找不到 BackupSection 实现块", backupStart >= 0 && backupEnd > backupStart)
        val backupBlock = components.substring(backupStart, backupEnd)
        assertTrue(
            "BackupSection 必须接收 exportBusy/importBusy 并渲染进行中文案、stateDescription、AppSpinner 与 polite liveRegion 状态行",
            backupBlock.contains("exportBusy: Boolean = false") &&
                backupBlock.contains("importBusy: Boolean = false") &&
                backupBlock.contains("R.string.settings_backup_export_in_progress_action") &&
                backupBlock.contains("R.string.settings_backup_import_in_progress_action") &&
                backupBlock.contains("stateDescription = exportDescription") &&
                backupBlock.contains("stateDescription = importDescription") &&
                backupBlock.contains("AppSpinner(") &&
                backupBlock.contains("liveRegion = LiveRegionMode.Polite") &&
                backupBlock.contains("exportBusy || importBusy"),
        )
        val screen = rawSource("ui/settings/SettingsScreen.kt")
        val aboutPage = rawSource("ui/settings/SettingsAboutPage.kt")
        assertTrue(
            "设置页必须把设置与媒体库备份进行中操作类型透传至 BackupSection",
            aboutPage.contains("exportBusy = state.settingsBackupOperation == SettingsBackupOperation.EXPORT") &&
                aboutPage.contains("importBusy = state.settingsBackupOperation == SettingsBackupOperation.IMPORT") &&
                aboutPage.contains("exportBusy = state.libraryBackupOperation == SettingsBackupOperation.EXPORT") &&
                aboutPage.contains("importBusy = state.libraryBackupOperation == SettingsBackupOperation.IMPORT") &&
                screen.contains("settingsBackupOperation = backupControls.settingsOperation") &&
                screen.contains("libraryBackupOperation = backupControls.libraryOperation"),
        )
        val zh = resource("values/strings_settings.xml")
        val en = resource("values-en/strings_settings.xml")
        assertEquals("正在导出…", stringValue(zh, "settings_backup_export_in_progress_action"))
        assertEquals("Exporting…", stringValue(en, "settings_backup_export_in_progress_action"))
        assertEquals("正在导入…", stringValue(zh, "settings_backup_import_in_progress_action"))
        assertEquals("Importing…", stringValue(en, "settings_backup_import_in_progress_action"))
        assertEquals("正在导出备份", stringValue(zh, "settings_backup_export_in_progress_description"))
        assertEquals("Exporting backup", stringValue(en, "settings_backup_export_in_progress_description"))
        assertEquals("正在导入备份", stringValue(zh, "settings_backup_import_in_progress_description"))
        assertEquals("Importing backup", stringValue(en, "settings_backup_import_in_progress_description"))
    }

    @Test
    fun overview_first_block_uses_single_top_bar_divider_gap_without_extra_search_padding() {
        val screen = rawSource("ui/settings/SettingsScreen.kt")
        val overviewPage = rawSource("ui/settings/SettingsOverviewPage.kt")
        val searchStart = overviewPage.indexOf("SettingsOverviewSearchField(")
        val searchEnd = overviewPage.indexOf("val categories = overview.categories", searchStart)
        assertTrue("找不到概览搜索框调用块", searchStart >= 0 && searchEnd > searchStart)
        val searchBlock = overviewPage.substring(searchStart, searchEnd)
        assertTrue(
            "概览搜索框不再叠加 sectionGap 上间距，首块留白统一取 LazyColumn contentPadding 顶部",
            searchBlock.contains("modifier = Modifier.fillMaxWidth(),") &&
                !searchBlock.contains("padding(top = AppSpacing.sectionGap)"),
        )
        val listStart = screen.indexOf("contentPadding = PaddingValues(")
        val listEnd = screen.indexOf("verticalArrangement = Arrangement.spacedBy(", listStart)
        assertTrue("找不到设置 LazyColumn contentPadding 块", listStart >= 0 && listEnd > listStart)
        assertTrue(
            "设置 LazyColumn 顶部留白统一取 AppLayout.topBarDividerGap（8dp）与二级页一致",
            screen.substring(listStart, listEnd).contains("top = AppLayout.topBarDividerGap"),
        )
        val groupStart = overviewPage.indexOf("key = \"overview-group-")
        val groupBlock = overviewPage.substring(groupStart)
        assertTrue(
            "概览三组仍以 AppSpacing.sectionGap 上间距分层",
            groupBlock.contains("padding(top = AppSpacing.sectionGap)"),
        )
    }

    @Test
    fun subtitle_preview_title_uses_item_style_matching_setting_label() {
        val preview = rawSource("ui/settings/SubtitlePreviewSection.kt")
        val titleStart = preview.indexOf("settings_subtitle_preview_title")
        val previewBox = preview.indexOf("Box(", titleStart)
        assertTrue("找不到字幕预览标题块", titleStart >= 0 && previewBox > titleStart)
        val titleBlock = preview.substring(titleStart, previewBox)
        assertTrue(
            "字幕预览标题使用 item 与条目标题层级一致并保留 heading 语义",
            titleBlock.contains("AppTextStyles.item") &&
                titleBlock.contains("heading()") &&
                !titleBlock.contains("titleMedium") &&
                !titleBlock.contains("titleSmall"),
        )
        val components = rawSource("ui/settings/SettingsComponents.kt")
        val labelStart = components.indexOf("internal fun SettingLabel(")
        val labelEnd = components.indexOf("@OptIn", labelStart)
        assertTrue("找不到 SettingLabel 实现", labelStart >= 0 && labelEnd > labelStart)
        val labelBlock = components.substring(labelStart, labelEnd)
        assertTrue(
            "SettingLabel 标题保持 item 与 heading 语义",
            labelBlock.contains("AppTextStyles.item") &&
                labelBlock.contains("heading()") &&
                !labelBlock.contains("titleMedium"),
        )
    }

    @Test
    fun library_stats_video_audio_value_uses_localized_placeholder_resource() {
        val stats = rawSource("ui/settings/SettingsLibraryStatsSection.kt")
        assertTrue(
            "视频与音频数量必须经字符串资源占位符渲染，不再硬编码分隔符拼接",
            stats.contains("R.string.settings_stats_video_audio_value_format") &&
                !stats.contains("\"\${stats.videoCount} / \${stats.audioCount}\"") &&
                !stats.contains("\" / \""),
        )
        val statsCode = codeOf("ui/settings/SettingsLibraryStatsSection.kt")
        assertFalse("统计值不得残留硬编码斜杠拼接", statsCode.contains("/"))
        val zh = resource("values/strings_settings.xml")
        val en = resource("values-en/strings_settings.xml")
        assertEquals("%1\$d / %2\$d", stringValue(zh, "settings_stats_video_audio_value_format"))
        assertEquals("%1\$d / %2\$d", stringValue(en, "settings_stats_video_audio_value_format"))
    }

    @Test
    fun library_stats_aggregation_runs_off_the_caller_thread() = runBlocking {
        val repository = rawSource("data/MediaRepository.kt")
        val statsStart = repository.indexOf("fun observeLibraryStats()")
        val statsEnd = repository.indexOf("suspend fun getFolderById", statsStart)
        assertTrue("找不到 observeLibraryStats 实现块", statsStart >= 0 && statsEnd > statsStart)
        val statsBlock = repository.substring(statsStart, statsEnd)
        assertTrue(
            "observeLibraryStats 必须在后台调度聚合，避免主线程排序计算",
            repository.contains("import kotlinx.coroutines.flow.flowOn") &&
                statsBlock.contains("}.flowOn(Dispatchers.Default)"),
        )
        val callerThread = Thread.currentThread().name
        var flowThread: String? = null
        val baseFolderDao = FakeImportedFolderDao()
        val recordingFolderDao = object : ImportedFolderDao by baseFolderDao {
            override fun observeAll(): Flow<List<ImportedFolderEntity>> = baseFolderDao.observeAll().onStart { flowThread = Thread.currentThread().name }
        }
        val mediaRepository = MediaRepository(
            folderDao = recordingFolderDao,
            mediaItemDao = FakeMediaItemDao(),
            externalScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
        )
        val stats = mediaRepository.observeLibraryStats().first()
        assertEquals(0, stats.totalCount)
        val observedThread = flowThread
        assertTrue("observeLibraryStats 必须收集上游 DAO 流", observedThread != null)
        assertNotEquals(
            "observeLibraryStats 上游聚合必须离开调用线程",
            callerThread,
            observedThread,
        )
    }

    private fun designSystemVersionAtLeast(doc: String, major: Int, minor: Int): Boolean {
        val match = Regex("""(?m)^\s*version:\s*(\d+)\.(\d+)""").find(doc) ?: return false
        val currentMajor = match.groupValues[1].toInt()
        val currentMinor = match.groupValues[2].toInt()
        return currentMajor > major || (currentMajor == major && currentMinor >= minor)
    }

    @Test
    fun design_system_doc_matches_implementation_truths() {
        val doc = designSystemDoc()
        assertDesignSystemVersionThirtyOne(doc)
        assertDesignSystemOverlayAndSemanticTokens(doc)
        assertDesignSystemTypographyAndBorders(doc)
        assertDesignSystemMotionAndThemeSectionComment(doc)
    }

    private fun assertDesignSystemVersionThirtyOne(doc: String) {
        assertTrue(
            "设计规范版本为 3.1 且变更记录首行同步",
            designSystemVersionAtLeast(doc, 3, 1) &&
                doc.contains("| 3.1 | active |") &&
                doc.contains("| 3.0 | active |"),
        )
    }

    private fun assertDesignSystemOverlayAndSemanticTokens(doc: String) {
        val overlaySection = doc.substringAfter("### 1.7 媒体覆盖层组件 Token（例外层）")
            .substringBefore("### 1.8")
        assertTrue(
            "播放器顶/底栏遮罩统一使用 MediaOverlayTokens 固定档位且仅限覆盖层",
            overlaySection.contains("`scrimSoft` / `scrim` / `scrimStrong` / `scrimDense`") &&
                overlaySection.contains("`CardProgressTrack`") &&
                overlaySection.contains("`ProgressTrack`") &&
                overlaySection.contains("`ProgressBufferedTrack`") &&
                overlaySection.contains("`HudTrack`") &&
                overlaySection.contains("非覆盖层界面一律不得引用本节 token"),
        )
        val semanticSection = doc.substringAfter("### 1.3 语义 Token 表")
            .substringBefore("### 1.4")
        assertTrue(
            "三层表面与三级文字语义 token 在 §1.3 登记",
            semanticSection.contains("| `bg` |") &&
                semanticSection.contains("| `surface` |") &&
                semanticSection.contains("| `surfaceSunken` |") &&
                semanticSection.contains("| `textPrimary` |") &&
                semanticSection.contains("| `textSecondary` |") &&
                semanticSection.contains("| `textTertiary` |"),
        )
    }

    private fun assertDesignSystemTypographyAndBorders(doc: String) {
        val typographySection = doc.substringAfter("### 2.2 语义角色表（固定八个）")
            .substringBefore("### 2.3")
        assertTrue(
            "分组标题 heading 17/600、条目标题 item 15/500、说明 caption 13/400 在 §2.2 登记",
            typographySection.contains("| `heading` | 17 / 23 / 600 | `textPrimary` |") &&
                typographySection.contains("| `item` | 15 / 20 / 500 | `textPrimary` |") &&
                typographySection.contains("| `caption` | 13 / 18 / 400 | `textSecondary` |"),
        )
        val borderSection = doc.substringAfter("## 5. 描边与投影")
            .substringBefore("## 6.")
        assertTrue(
            "静态容器与内容卡片不描边不投影，可点击 AppCard 保留边界例外，borderHairline 只用于分隔线、弱边界与控件边界",
            borderSection.contains(
                "| 静态容器 | 静态卡片、列表容器、页面区块不描边、不投影，靠留白与 `surface` 或 `surfaceSunken` 底色区分。 |",
            ) &&
                borderSection.contains(
                    "| 内容卡片 | 文件夹卡、子文件夹卡与媒体卡不描边、不投影，统一用 `surface` 底色与留白区分；可点击卡片经按压缩放、触觉与标题文字标识可点击性。 |",
                ) &&
                borderSection.contains("| 可点击卡片例外 | 可点击 `AppCard` 用 1dp `borderHairline`") &&
                borderSection.contains("| 列表分隔线 | 仅同组条目之间使用 1dp `borderHairline`"),
        )
    }

    private fun assertDesignSystemMotionAndThemeSectionComment(doc: String) {
        val motionSection = doc.substringAfter("## 7. 动效")
            .substringBefore("## 8.")
        assertTrue(
            "按压反馈缩放至 0.98 并由 motionMicro 驱动且禁止回弹",
            motionSection.contains("| 按压反馈 | 缩放至 0.98 | 回到 1.0 | `motionMicro` |") &&
                motionSection.contains("禁止回弹或过冲") &&
                motionSection.contains("`dampingRatio` 不得小于 1.0"),
        )
        val themeSection = rawSource("ui/settings/SettingsThemeSection.kt")
        assertTrue(
            "SettingsThemeSection 注释与代码一致使用 borderControl 描边",
            themeSection.contains("AccentCard 使用 shapes.medium、selectableCardBorder（选中 accent、未选 borderControl）描边") &&
                themeSection.contains("val shape = MaterialTheme.shapes.medium") &&
                themeSection.contains("Modifier.selectableCardBorder(selected = selected, shape = shape)") &&
                !themeSection.contains("borderSubtle"),
        )
    }
}
