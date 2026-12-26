/*
[INPUT]: 依赖 android.content（ContentValues、Context）、android.os.SystemClock、android.provider.MediaStore、androidx.test.platform.app.InstrumentationRegistry、androidx.test.uiautomator（By、UiDevice、UiObject2）与同包 BenchmarkTarget
[OUTPUT]: 导出 BenchmarkLibrarySeed（ensureSeeded 准备可滚动的首页种子媒体库，awaitSeededHome 等待首页显示种子文件夹）
[POS]: macrobenchmark 的首页滚动基准夹具。ScrollBenchmark 在 measureRepeated 前调用 ensureSeeded：授予被测应用媒体读权限、向 MediaStore 写入 N 条静音 WAV，再经 UiAutomator 在导入页选中并导入 N 个种子文件夹，使首页网格具备真实可滚动内容；已导入时幂等跳过，已勾选的种子文件夹按 Compose 无障碍树真实结构定位 checkable 父节点；任何失败在异常信息附带动作轨迹、焦点/前台 Activity 与窗口层级 dump。不修改被测应用代码。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.macrobenchmark

import android.content.ContentValues
import android.content.Context
import android.os.SystemClock
import android.provider.MediaStore
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

internal object BenchmarkLibrarySeed {
    private val IMPORT_BUTTON_DESCRIPTIONS = listOf("Import folder", "导入文件夹")
    private val EMPTY_HOME_TITLES = listOf("No media imported yet", "还没有导入媒体")
    private val HOME_TITLE_TEXTS = listOf("Media library", "媒体库")
    private val IMPORT_TO_LIBRARY_TEXTS = listOf("Import to library", "导入到媒体库")
    private val MEDIA_READ_PERMISSIONS = listOf(
        "android.permission.READ_MEDIA_AUDIO",
        "android.permission.READ_MEDIA_VIDEO",
    )

    private const val HOME_TIMEOUT_MILLIS = 20_000L
    private const val ALREADY_INSIDE_TIMEOUT_MILLIS = 3_000L
    private const val SCAN_TIMEOUT_MILLIS = 30_000L
    private const val IMPORT_TIMEOUT_MILLIS = 60_000L
    private const val CHECKED_TIMEOUT_MILLIS = 3_000L
    private const val POLL_INTERVAL_MILLIS = 100L
    private const val SCROLL_SETTLE_MILLIS = 250L
    private const val MAX_SCROLL_ATTEMPTS = 40
    private const val SCROLL_DRAG_STEPS = 20
    private const val WAV_SAMPLE_RATE = 8_000
    private const val WAV_DATA_BYTES = WAV_SAMPLE_RATE * 2
    private const val MAX_DIAGNOSTICS_CHARS = 24_000
    private const val DIAGNOSTICS_FILE_NAME = "BenchmarkLibrarySeed-diagnostics.xml"

    private enum class HomeState { SEEDED, EMPTY }

    private val actionTrail = mutableListOf<String>()

    /** 幂等准备：已导入种子文件夹时仅授予权限并停掉应用；否则写入媒体并走导入页完成导入。 */
    fun ensureSeeded(device: UiDevice) {
        actionTrail.clear()
        try {
            runEnsureSeeded(device)
        } catch (error: Throwable) {
            throw IllegalStateException(failureMessage(device, error), error)
        }
    }

    private fun runEnsureSeeded(device: UiDevice) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        grantMediaReadPermissions(device)
        launchApp(device)
        val state = awaitHomeState(device)
        if (state == HomeState.SEEDED) {
            forceStopApp(device)
            return
        }
        ensureSeedMediaRows(instrumentation.context.applicationContext)
        openImportScreen(device)
        enterSeedMediaDirectory(device)
        selectSeedFolders(device)
        confirmImport(device)
        awaitSeededHomeOrThrow(device, IMPORT_TIMEOUT_MILLIS)
        forceStopApp(device)
    }

    /** 等待首页进入 Ready 且显示种子文件夹，供 measureRepeated 的 setupBlock 复用。 */
    fun awaitSeededHome(device: UiDevice, timeoutMillis: Long) {
        try {
            awaitSeededHomeOrThrow(device, timeoutMillis)
        } catch (error: Throwable) {
            throw IllegalStateException(failureMessage(device, error), error)
        }
    }

    private fun awaitSeededHomeOrThrow(device: UiDevice, timeoutMillis: Long) {
        val deadline = SystemClock.uptimeMillis() + timeoutMillis
        while (SystemClock.uptimeMillis() < deadline) {
            if (isSeededHomeVisible(device)) return
            SystemClock.sleep(POLL_INTERVAL_MILLIS)
        }
        error("首页未在 ${timeoutMillis}ms 内显示种子文件夹（包名 ${BenchmarkTarget.PACKAGE_NAME}）")
    }

    private fun grantMediaReadPermissions(device: UiDevice) {
        MEDIA_READ_PERMISSIONS.forEach { permission ->
            val output = device.executeShellCommand(
                "pm grant ${BenchmarkTarget.PACKAGE_NAME} $permission",
            )
            actionTrail += "pm grant $permission -> ${output.trim()}"
            check(!output.contains("Exception") && !output.contains("Error")) {
                "授予 $permission 失败：$output"
            }
        }
    }

    private fun launchApp(device: UiDevice) {
        device.executeShellCommand("am force-stop ${BenchmarkTarget.PACKAGE_NAME}")
        val output = device.executeShellCommand(
            "am start -W -n ${BenchmarkTarget.PACKAGE_NAME}/.MainActivity",
        )
        actionTrail += "am start -> ${output.trim().lineSequence().take(8).joinToString(" | ")}"
        check(!output.contains("Error")) { "启动被测应用失败：$output" }
    }

    private fun forceStopApp(device: UiDevice) {
        device.executeShellCommand("am force-stop ${BenchmarkTarget.PACKAGE_NAME}")
    }

    private fun awaitHomeState(device: UiDevice): HomeState {
        val deadline = SystemClock.uptimeMillis() + HOME_TIMEOUT_MILLIS
        while (SystemClock.uptimeMillis() < deadline) {
            if (isSeededHomeVisible(device)) return HomeState.SEEDED
            if (isHomeVisible(device) && EMPTY_HOME_TITLES.any { device.hasObject(By.textContains(it)) }) {
                return HomeState.EMPTY
            }
            SystemClock.sleep(POLL_INTERVAL_MILLIS)
        }
        error("首页未在 ${HOME_TIMEOUT_MILLIS}ms 内进入空库或已导入状态（包名 ${BenchmarkTarget.PACKAGE_NAME}）")
    }

    private fun isHomeVisible(device: UiDevice): Boolean =
        HOME_TITLE_TEXTS.any { device.hasObject(By.textContains(it)) }

    private fun isSeededHomeVisible(device: UiDevice): Boolean =
        isHomeVisible(device) && device.hasObject(By.textContains(BenchmarkTarget.SEED_FOLDER_PREFIX))

    private fun openImportScreen(device: UiDevice) {
        val button = awaitAnyDescriptionObject(device, IMPORT_BUTTON_DESCRIPTIONS, HOME_TIMEOUT_MILLIS)
            ?: error("首页未找到导入文件夹按钮")
        clickObject(device, button)
    }

    private fun enterSeedMediaDirectory(device: UiDevice) {
        // 上次失败可能把浏览路径持久化在 Music，已在种子目录时不再点击避免误触当前文件夹卡片。
        if (awaitDescriptionContains(device, BenchmarkTarget.SEED_FOLDER_PREFIX, ALREADY_INSIDE_TIMEOUT_MILLIS) != null) {
            return
        }
        val musicRow = awaitAnyTextObject(
            device,
            listOf(BenchmarkTarget.SEED_MEDIA_DIRECTORY),
            SCAN_TIMEOUT_MILLIS,
        ) ?: error("导入页未在 ${SCAN_TIMEOUT_MILLIS}ms 内扫描出 ${BenchmarkTarget.SEED_MEDIA_DIRECTORY} 目录")
        clickObject(device, musicRow)
        awaitDescriptionContains(device, BenchmarkTarget.SEED_FOLDER_PREFIX, SCAN_TIMEOUT_MILLIS)
            ?: error("进入 ${BenchmarkTarget.SEED_MEDIA_DIRECTORY} 后未找到种子文件夹")
    }

    private fun selectSeedFolders(device: UiDevice) {
        seedFolderNames().forEach { name ->
            val toggle = findSeedFolderToggle(device, name)
                ?: error("导入页未找到 $name 的选择框")
            if (toggle.isChecked) {
                actionTrail += "skip $name already checked"
                return@forEach
            }
            actionTrail += "select $name"
            clickObject(device, toggle)
            awaitChecked(device, name)
        }
    }

    private fun findSeedFolderToggle(device: UiDevice, name: String): UiObject2? {
        val selector = By.descContains(name)
        repeat(MAX_SCROLL_ATTEMPTS) {
            val label = device.findObject(selector)
            if (label != null) {
                val toggle = runCatching { checkableAncestor(label) }.getOrNull()
                if (toggle != null) return toggle
                error("$name 语义节点存在但未找到可勾选父节点：label=${describeNode(label)} parent=${describeNode(runCatching { label.parent }.getOrNull())}")
            }
            // 用 drag 而非 swipe：drag 抬手前停顿，不触发惯性 fling，避免跳过中间待选文件夹。
            device.drag(
                device.displayWidth / 2,
                (device.displayHeight * 0.62).toInt(),
                device.displayWidth / 2,
                (device.displayHeight * 0.34).toInt(),
                SCROLL_DRAG_STEPS,
            )
            SystemClock.sleep(SCROLL_SETTLE_MILLIS)
        }
        return null
    }

    /** Compose 的无障碍树把 contentDescription 放在子节点，checkable/checked 挂在父节点。 */
    private fun checkableAncestor(node: UiObject2): UiObject2? {
        if (node.isCheckable) return node
        val parent = node.parent ?: return null
        return parent.takeIf { it.isCheckable }
    }

    private fun awaitChecked(device: UiDevice, name: String) {
        val selector = By.descContains(name)
        val deadline = SystemClock.uptimeMillis() + CHECKED_TIMEOUT_MILLIS
        while (SystemClock.uptimeMillis() < deadline) {
            if (resolveToggle(device, selector)?.isChecked == true) return
            SystemClock.sleep(POLL_INTERVAL_MILLIS)
        }
        val label = device.findObject(selector)
        val toggle = runCatching { label?.let { checkableAncestor(it) } }.getOrNull()
        error(
            "$name 选择框点击后未进入选中态；label=${describeNode(label)} toggle=${describeNode(toggle)}",
        )
    }

    private fun resolveToggle(device: UiDevice, selector: BySelector): UiObject2? =
        runCatching {
            device.findObject(selector)?.let { checkableAncestor(it) }
        }.getOrNull()

    private fun describeNode(node: UiObject2?): String {
        if (node == null) return "null"
        return runCatching {
            "visibleBounds=${node.visibleBounds} center=${node.visibleCenter} " +
                "desc=${node.contentDescription} text=${node.text} " +
                "checkable=${node.isCheckable} checked=${node.isChecked} " +
                "clickable=${node.isClickable} enabled=${node.isEnabled}"
        }.getOrElse { "unavailable($it)" }
    }

    private fun confirmImport(device: UiDevice) {
        val button = awaitAnyTextObject(device, IMPORT_TO_LIBRARY_TEXTS, HOME_TIMEOUT_MILLIS)
            ?: error("导入页未找到导入到媒体库按钮")
        clickObject(device, button)
        awaitSeededHomeOrThrow(device, IMPORT_TIMEOUT_MILLIS)
    }

    private fun failureMessage(device: UiDevice, error: Throwable): String =
        "${error.message} || ${collectDiagnostics(device)}".take(MAX_DIAGNOSTICS_CHARS)

    private fun collectDiagnostics(device: UiDevice): String {
        val hierarchyXml = runCatching {
            val output = java.io.ByteArrayOutputStream()
            device.dumpWindowHierarchy(output)
            output.toString(Charsets.UTF_8.name())
        }.getOrElse { "dumpWindowHierarchy failed: $it" }
        runCatching {
            val dir = InstrumentationRegistry.getInstrumentation().context.getExternalMediaDirs()
                ?.firstOrNull { it != null }
            if (dir != null) {
                dir.mkdirs()
                java.io.File(dir, DIAGNOSTICS_FILE_NAME).writeText(hierarchyXml)
            }
        }
        return buildString {
            append("actions=[")
            append(actionTrail.joinToString(" ; "))
            append("] focus=[")
            append(shellMatch(device, "dumpsys window", listOf("mCurrentFocus", "mFocusedApp")))
            append("] resumed=[")
            append(
                shellMatch(
                    device,
                    "dumpsys activity activities",
                    listOf("ResumedActivity", "topResumedActivity"),
                ),
            )
            append("] power=[")
            append(shellMatch(device, "dumpsys power", listOf("mWakefulness=")))
            append("] hierarchy=[")
            append(summarizeHierarchy(hierarchyXml))
            append("]")
        }.replace('\n', ' ').replace('\r', ' ')
    }

    private fun summarizeHierarchy(xml: String): String = xml.lineSequence()
        .filter { it.contains("<node") }
        .joinToString(" ; ") { line ->
            val packageName = xmlAttr(line, "package").substringAfterLast('.')
            val className = xmlAttr(line, "class").substringAfterLast('.')
            "[$packageName.$className t=${xmlAttr(line, "text")} d=${xmlAttr(line, "content-desc")} " +
                "b=${xmlAttr(line, "bounds")} chk=${xmlAttr(line, "checkable")}/${xmlAttr(line, "checked")} " +
                "clk=${xmlAttr(line, "clickable")}]"
        }

    private fun xmlAttr(line: String, name: String): String =
        Regex("""\b${Regex.escape(name)}="([^"]*)"""").find(line)?.groupValues?.getOrNull(1).orEmpty()

    private fun shellMatch(device: UiDevice, command: String, needles: List<String>): String =
        runCatching {
            device.executeShellCommand(command)
                .lineSequence()
                .filter { line -> needles.any { needle -> line.contains(needle) } }
                .take(10)
                .joinToString(" | ")
        }.getOrElse { "failed: $it" }

    private fun awaitAnyTextObject(
        device: UiDevice,
        texts: List<String>,
        timeoutMillis: Long,
    ): UiObject2? {
        val deadline = SystemClock.uptimeMillis() + timeoutMillis
        while (SystemClock.uptimeMillis() < deadline) {
            texts.forEach { text ->
                device.findObject(By.textContains(text))?.let { return it }
            }
            SystemClock.sleep(POLL_INTERVAL_MILLIS)
        }
        return null
    }

    private fun awaitAnyDescriptionObject(
        device: UiDevice,
        descriptions: List<String>,
        timeoutMillis: Long,
    ): UiObject2? {
        val deadline = SystemClock.uptimeMillis() + timeoutMillis
        while (SystemClock.uptimeMillis() < deadline) {
            descriptions.forEach { description ->
                device.findObject(By.descContains(description))?.let { return it }
            }
            SystemClock.sleep(POLL_INTERVAL_MILLIS)
        }
        return null
    }

    private fun awaitDescriptionContains(
        device: UiDevice,
        descriptionFragment: String,
        timeoutMillis: Long,
    ): UiObject2? {
        val deadline = SystemClock.uptimeMillis() + timeoutMillis
        while (SystemClock.uptimeMillis() < deadline) {
            device.findObject(By.descContains(descriptionFragment))?.let { return it }
            SystemClock.sleep(POLL_INTERVAL_MILLIS)
        }
        return null
    }

    private fun clickObject(device: UiDevice, target: UiObject2) {
        val center = target.visibleCenter
        val description = describeNode(target)
        val clicked = device.click(center.x, center.y)
        actionTrail += "click $description at=(${center.x},${center.y}) result=$clicked"
        check(clicked) { "注入点击失败：${target.contentDescription ?: target.text}" }
    }

    private fun seedFolderNames(): List<String> = List(BenchmarkTarget.SEED_FOLDER_COUNT) { index ->
        "${BenchmarkTarget.SEED_FOLDER_PREFIX}${String.format(Locale.ROOT, "%02d", index + 1)}"
    }

    private fun ensureSeedMediaRows(context: Context) {
        val resolver = context.contentResolver
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
        val selectionArgs = arrayOf(
            "${BenchmarkTarget.SEED_MEDIA_DIRECTORY}/${BenchmarkTarget.SEED_FOLDER_PREFIX}%",
        )
        val existingCount = runCatching {
            resolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.MediaColumns._ID),
                selection,
                selectionArgs,
                null,
            )?.use { it.count } ?: 0
        }.getOrDefault(0)
        if (existingCount >= BenchmarkTarget.SEED_FOLDER_COUNT) return
        seedFolderNames().forEach { folderName ->
            val relativePath = "${BenchmarkTarget.SEED_MEDIA_DIRECTORY}/$folderName/"
            insertSeedAudio(context, relativePath, BenchmarkTarget.SEED_FILE_NAME)
        }
    }

    private fun insertSeedAudio(context: Context, relativePath: String, fileName: String) {
        val resolver = context.contentResolver
        val pendingValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "audio/x-wav")
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, pendingValues)
            ?: error("MediaStore 插入种子音频失败：$relativePath$fileName")
        try {
            val output = resolver.openOutputStream(uri)
                ?: error("无法打开 MediaStore 输出流：$relativePath$fileName")
            output.use { it.write(buildSilentWavBytes()) }
            val publishValues = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(uri, publishValues, null, null)
        } catch (error: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw error
        }
    }

    /** 生成 1 秒 8kHz 单声道 16bit 静音 WAV（44 字节头 + 16000 字节零采样）。 */
    private fun buildSilentWavBytes(): ByteArray {
        val buffer = ByteBuffer.allocate(44 + WAV_DATA_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray(Charsets.US_ASCII))
        buffer.putInt(36 + WAV_DATA_BYTES)
        buffer.put("WAVE".toByteArray(Charsets.US_ASCII))
        buffer.put("fmt ".toByteArray(Charsets.US_ASCII))
        buffer.putInt(16)
        buffer.putShort(1)
        buffer.putShort(1)
        buffer.putInt(WAV_SAMPLE_RATE)
        buffer.putInt(WAV_SAMPLE_RATE * 2)
        buffer.putShort(2)
        buffer.putShort(16)
        buffer.put("data".toByteArray(Charsets.US_ASCII))
        buffer.putInt(WAV_DATA_BYTES)
        return buffer.array()
    }
}
