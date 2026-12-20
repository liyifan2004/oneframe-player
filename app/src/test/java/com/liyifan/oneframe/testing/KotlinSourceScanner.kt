/*
[INPUT]: 依赖 Kotlin 标准库与 java.io.File；不依赖 Android 或 JUnit
[OUTPUT]: 导出 KotlinSourceScanner（resolveMainJavaDir、kotlinSources、relativePath、stripComments、maskNonCode、callBlocks、trailingLambdaBlocks、lineOf、hasNonEmptyContentDescription、hasSemanticsContentDescription、hasTopLevelNamedArgument、playerScreenLayoutSource、folderScreenSource、importScreenSource）与 CallBlock
[POS]: test/testing 的统一源码扫描基础设施。供 DesignSystemGateTest、AccessibilityGateTest 与扫描器自测复用；按词法识别字符串/字符字面量与嵌套块注释，避免正则跨字符串括号或注释误判。playerScreenLayoutSource 按固定顺序拼接播放页焦点/反馈/键盘事件/错误状态/文案/折叠控制状态文件与 PlayerScreenLayout 及其拆分出的视频表面、常驻标题、浮层宿主、控制层、音频层与键盘动作文件；folderScreenSource 与 importScreenSource 按固定顺序拼接目录页与导入页拆分文件，供结构门禁读取拆分后的同一套源码。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.testing

import java.io.File

data class CallBlock(val start: Int, val text: String)

object KotlinSourceScanner {
    private val PLAYER_SCREEN_LAYOUT_SOURCES: List<String> = listOf(
        "player/PlayerScreenFocusEffects.kt",
        "player/PlayerScreenFeedbackEffects.kt",
        "player/PlayerScreenKeyEventModifier.kt",
        "player/PlayerScreenErrorState.kt",
        "player/PlayerScreenChromeLabels.kt",
        "player/PlayerScreenTabletopControls.kt",
        "player/PlayerScreenLayout.kt",
        "player/PlayerVideoSurfaceLayer.kt",
        "player/PlayerPersistentChrome.kt",
        "player/PlayerOverlayLayers.kt",
        "player/PlayerScreenControlLayers.kt",
        "player/PlayerBottomChrome.kt",
        "player/PlayerScreenAudioLayer.kt",
        "player/PlayerScreenKeyboardActions.kt",
    )

    /** 拼接播放页拆分后的全部布局源码，供门禁按 `ui/player/PlayerScreenLayout.kt` 聚合读取。 */
    fun playerScreenLayoutSource(mainJavaDir: File, mask: Boolean = true): String = PLAYER_SCREEN_LAYOUT_SOURCES.joinToString("\n") { relative ->
        val file = File(mainJavaDir, "com/liyifan/oneframe/ui/$relative")
        if (!file.isFile) throw AssertionError("找不到源码：ui/$relative")
        val text = file.readText(Charsets.UTF_8)
        if (mask) maskNonCode(text) else text
    }

    private val FOLDER_SCREEN_SOURCES: List<String> = listOf(
        "folder/FolderUiActions.kt",
        "folder/FolderRoute.kt",
        "folder/FolderRouteModels.kt",
        "folder/FolderRouteBackDispatcher.kt",
        "folder/FolderRoutePlaylist.kt",
        "folder/FolderRouteFocusState.kt",
        "folder/FolderRouteSearchState.kt",
        "folder/FolderRouteActions.kt",
        "folder/FolderRouteDialogs.kt",
        "folder/FolderScreen.kt",
        "folder/FolderScreenModels.kt",
        "folder/FolderScreenState.kt",
        "folder/FolderScreenFocusEffects.kt",
        "folder/FolderScreenSupport.kt",
        "folder/FolderScreenScaffold.kt",
        "folder/FolderToolbarFilterPanel.kt",
        "folder/FolderScreenTopBar.kt",
        "folder/FolderScreenSearchBlock.kt",
        "folder/FolderScreenHeaders.kt",
        "folder/FolderScreenStates.kt",
        "folder/FolderScreenContent.kt",
        "folder/FolderScrollMemory.kt",
        "folder/FolderScreenTransitions.kt",
        "folder/FolderScreenPreviews.kt",
    )

    /** 拼接目录页拆分后的全部屏幕源码，供门禁按 `ui/folder/FolderScreen.kt` 聚合读取。 */
    fun folderScreenSource(mainJavaDir: File, mask: Boolean = true): String = FOLDER_SCREEN_SOURCES.joinToString("\n") { relative ->
        val file = File(mainJavaDir, "com/liyifan/oneframe/ui/$relative")
        if (!file.isFile) throw AssertionError("找不到源码：ui/$relative")
        val text = file.readText(Charsets.UTF_8)
        if (mask) maskNonCode(text) else text
    }

    private val IMPORT_SCREEN_SOURCES: List<String> = listOf(
        "importflow/ImportRoute.kt",
        "importflow/ImportRoutePermission.kt",
        "importflow/ImportPolicy.kt",
        "importflow/ImportModels.kt",
        "importflow/ImportPermissionContent.kt",
        "importflow/ImportContentStates.kt",
        "importflow/ImportContentState.kt",
        "importflow/ImportContentEffects.kt",
        "importflow/ImportScreen.kt",
        "importflow/ImportContentScaffold.kt",
        "importflow/ImportFolderBrowser.kt",
        "importflow/ImportDirectorySections.kt",
        "importflow/ImportSelectedFoldersSheet.kt",
    )

    /** 拼接导入页拆分后的全部屏幕源码，供门禁按 `ui/importflow/ImportScreen.kt` 聚合读取。 */
    fun importScreenSource(mainJavaDir: File, mask: Boolean = true): String = IMPORT_SCREEN_SOURCES.joinToString("\n") { relative ->
        val file = File(mainJavaDir, "com/liyifan/oneframe/ui/$relative")
        if (!file.isFile) throw AssertionError("找不到源码：ui/$relative")
        val text = file.readText(Charsets.UTF_8)
        if (mask) maskNonCode(text) else text
    }

    fun resolveMainJavaDir(workingDir: File): File {
        val candidates = buildList {
            add(File(workingDir, "src/main/java"))
            add(File(workingDir, "app/src/main/java"))
            var cursor: File? = workingDir
            while (cursor != null) {
                add(File(cursor, "src/main/java"))
                add(File(cursor, "app/src/main/java"))
                cursor = cursor.parentFile
            }
        }.distinct()
        return candidates.firstOrNull { it.isDirectory } ?: throw AssertionError(
            "找不到主源码目录。当前工作目录：${workingDir.absolutePath}",
        )
    }

    fun kotlinSources(mainJavaDir: File): List<File> = mainJavaDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    fun relativePath(file: File, mainJavaDir: File): String = file.relativeTo(mainJavaDir).invariantSeparatorsPath
        .removePrefix("com/liyifan/oneframe/")

    /**
     * 词法剥离注释：`//` 行注释与可嵌套 `/* ... */` 块注释替换为空格，保留换行以维持行号；
     * 字符串、原始字符串与字符字面量原样保留。
     */
    fun stripComments(source: String): String {
        val out = StringBuilder(source.length)
        var index = 0
        while (index < source.length) {
            val char = source[index]
            if (char == '/' && index + 1 < source.length && source[index + 1] == '/') {
                while (index < source.length && source[index] != '\n') {
                    out.append(' ')
                    index++
                }
                continue
            }
            if (char == '/' && index + 1 < source.length && source[index + 1] == '*') {
                var depth = 1
                out.append(' ').append(' ')
                index += 2
                while (index < source.length && depth > 0) {
                    if (source[index] == '/' && index + 1 < source.length && source[index + 1] == '*') {
                        depth++
                        out.append(' ').append(' ')
                        index += 2
                    } else if (source[index] == '*' && index + 1 < source.length && source[index + 1] == '/') {
                        depth--
                        out.append(' ').append(' ')
                        index += 2
                    } else {
                        out.append(if (source[index] == '\n') '\n' else ' ')
                        index++
                    }
                }
                continue
            }
            if (char == '"' &&
                index + 2 < source.length &&
                source[index + 1] == '"' &&
                source[index + 2] == '"'
            ) {
                val end = findRawStringEnd(source, index)
                out.append(source, index, end)
                index = end
                continue
            }
            if (char == '"') {
                val end = findStringEnd(source, index)
                out.append(source, index, end)
                index = end
                continue
            }
            if (char == '\'') {
                val end = findCharEnd(source, index)
                out.append(source, index, end)
                index = end
                continue
            }
            out.append(char)
            index++
        }
        return out.toString()
    }

    /**
     * 词法遮蔽非代码区域：注释、字符串正文与字符字面量替换为空格（换行保留），
     * 输出与输入等长，便于在遮蔽结果上定位标识符后用原始下标读取源码。
     */
    fun maskNonCode(source: String): String {
        val out = StringBuilder(source.length)
        var index = 0
        while (index < source.length) {
            val char = source[index]
            if (char == '/' && index + 1 < source.length && source[index + 1] == '/') {
                while (index < source.length && source[index] != '\n') {
                    out.append(' ')
                    index++
                }
                continue
            }
            if (char == '/' && index + 1 < source.length && source[index + 1] == '*') {
                var depth = 1
                out.append(' ').append(' ')
                index += 2
                while (index < source.length && depth > 0) {
                    if (source[index] == '/' && index + 1 < source.length && source[index + 1] == '*') {
                        depth++
                        out.append(' ').append(' ')
                        index += 2
                    } else if (source[index] == '*' && index + 1 < source.length && source[index + 1] == '/') {
                        depth--
                        out.append(' ').append(' ')
                        index += 2
                    } else {
                        out.append(if (source[index] == '\n') '\n' else ' ')
                        index++
                    }
                }
                continue
            }
            if (char == '"' &&
                index + 2 < source.length &&
                source[index + 1] == '"' &&
                source[index + 2] == '"'
            ) {
                val end = findRawStringEnd(source, index)
                for (cursor in index until end) {
                    out.append(if (source[cursor] == '\n') '\n' else ' ')
                }
                index = end
                continue
            }
            if (char == '"') {
                val end = findStringEnd(source, index)
                for (cursor in index until end) {
                    out.append(if (source[cursor] == '\n') '\n' else ' ')
                }
                index = end
                continue
            }
            if (char == '\'') {
                val end = findCharEnd(source, index)
                for (cursor in index until end) {
                    out.append(if (source[cursor] == '\n') '\n' else ' ')
                }
                index = end
                continue
            }
            out.append(char)
            index++
        }
        return out.toString()
    }

    private fun findRawStringEnd(source: String, start: Int): Int {
        var index = start + 3
        while (index < source.length) {
            if (source[index] == '$' && index + 1 < source.length && source[index + 1] == '{') {
                index = findTemplateExpressionEnd(source, index + 2)
                continue
            }
            if (source[index] == '"' &&
                index + 2 < source.length &&
                source[index + 1] == '"' &&
                source[index + 2] == '"'
            ) {
                return index + 3
            }
            index++
        }
        return source.length
    }

    private fun findStringEnd(source: String, start: Int): Int {
        var index = start + 1
        while (index < source.length) {
            val char = source[index]
            if (char == '\\' && index + 1 < source.length) {
                index += 2
                continue
            }
            if (char == '$' && index + 1 < source.length && source[index + 1] == '{') {
                index = findTemplateExpressionEnd(source, index + 2)
                continue
            }
            if (char == '"') return index + 1
            index++
        }
        return source.length
    }

    /** 跳过 `${ ... }` 模板表达式，正确处理其中嵌套字符串、字符字面量与注释的括号。 */
    private fun findTemplateExpressionEnd(source: String, start: Int): Int {
        var depth = 1
        var index = start
        while (index < source.length && depth > 0) {
            val char = source[index]
            if (char == '/' && index + 1 < source.length && source[index + 1] == '/') {
                while (index < source.length && source[index] != '\n') index++
                continue
            }
            if (char == '/' && index + 1 < source.length && source[index + 1] == '*') {
                var commentDepth = 1
                index += 2
                while (index < source.length && commentDepth > 0) {
                    if (source[index] == '/' && index + 1 < source.length && source[index + 1] == '*') {
                        commentDepth++
                        index += 2
                    } else if (source[index] == '*' && index + 1 < source.length && source[index + 1] == '/') {
                        commentDepth--
                        index += 2
                    } else {
                        index++
                    }
                }
                continue
            }
            if (char == '"' &&
                index + 2 < source.length &&
                source[index + 1] == '"' &&
                source[index + 2] == '"'
            ) {
                index = findRawStringEnd(source, index)
                continue
            }
            if (char == '"') {
                index = findStringEnd(source, index)
                continue
            }
            if (char == '\'') {
                index = findCharEnd(source, index)
                continue
            }
            if (char == '{') {
                depth++
            } else if (char == '}') {
                depth--
            }
            index++
        }
        return index
    }

    private fun findCharEnd(source: String, start: Int): Int {
        var index = start + 1
        while (index < source.length) {
            val char = source[index]
            if (char == '\\' && index + 1 < source.length) {
                index += 2
                continue
            }
            if (char == '\'') return index + 1
            if (char == '\n') return index
            index++
        }
        return source.length
    }

    /** 提取函数调用块（含括号参数与紧随的尾随 lambda），跳过 `fun` 声明本身。 */
    fun callBlocks(source: String, name: String): List<CallBlock> {
        val mask = maskNonCode(source)
        val regex = Regex("\\b${Regex.escape(name)}\\s*\\(")
        val result = ArrayList<CallBlock>()
        for (match in regex.findAll(mask)) {
            if (isDeclarationPrefix(mask, match.range.first)) continue
            var depth = 1
            var index = match.range.last + 1
            while (index < mask.length && depth > 0) {
                when (mask[index]) {
                    '(' -> depth++
                    ')' -> depth--
                }
                index++
            }
            var end = index
            var cursor = index
            while (cursor < mask.length && mask[cursor].isWhitespace()) cursor++
            if (cursor < mask.length && mask[cursor] == '{') {
                var braceDepth = 0
                while (cursor < mask.length) {
                    when (mask[cursor]) {
                        '{' -> braceDepth++
                        '}' -> {
                            braceDepth--
                            if (braceDepth == 0) {
                                cursor++
                                end = cursor
                                break
                            }
                        }
                    }
                    cursor++
                }
            }
            result += CallBlock(match.range.first, source.substring(match.range.first, end))
        }
        return result
    }

    /** 提取 `name { ... }` 形式的尾随 lambda 块（如 `semantics { ... }`）。 */
    fun trailingLambdaBlocks(source: String, name: String): List<CallBlock> {
        val mask = maskNonCode(source)
        val regex = Regex("\\b${Regex.escape(name)}\\s*\\{")
        val result = ArrayList<CallBlock>()
        for (match in regex.findAll(mask)) {
            if (isDeclarationPrefix(mask, match.range.first)) continue
            val braceStart = match.range.last
            var depth = 1
            var index = braceStart + 1
            while (index < mask.length && depth > 0) {
                when (mask[index]) {
                    '{' -> depth++
                    '}' -> depth--
                }
                index++
            }
            result += CallBlock(match.range.first, source.substring(match.range.first, index))
        }
        return result
    }

    private fun isDeclarationPrefix(mask: String, start: Int): Boolean {
        val prefix = mask.substring(0, start).trimEnd()
        if (prefix.isEmpty()) return false
        val lastWord = prefix.takeLastWhile { it.isLetterOrDigit() || it == '_' }
        return lastWord == "fun" || lastWord == "class"
    }

    fun lineOf(source: String, offset: Int): Int = source.take(offset).count { it == '\n' } + 1

    /** 判断调用块内是否存在非空 `contentDescription = ...` 赋值（排除 null、空字符串与空白字符串）。 */
    fun hasNonEmptyContentDescription(text: String): Boolean {
        val stripped = stripComments(text)
        val mask = maskNonCode(stripped)
        val regex = Regex("\\bcontentDescription\\s*=")
        for (match in regex.findAll(mask)) {
            if (isNonBlankValue(stripped, match.range.last + 1)) return true
        }
        return false
    }

    /** 判断调用块内是否存在 `semantics { ... }` 且其中声明了非空 contentDescription。 */
    fun hasSemanticsContentDescription(text: String): Boolean = trailingLambdaBlocks(text, "semantics").any { block ->
        val body = block.text.substringAfter('{', missingDelimiterValue = "")
        hasNonEmptyContentDescription(body)
    }

    private fun isNonBlankValue(stripped: String, rawStart: Int): Boolean {
        var index = rawStart
        while (index < stripped.length && stripped[index].isWhitespace()) index++
        if (index >= stripped.length) return false
        if (stripped.startsWith("null", index)) {
            val next = stripped.getOrNull(index + 4)
            if (next == null || !(next.isLetterOrDigit() || next == '_')) return false
        }
        if (stripped.startsWith("\"\"\"", index)) {
            val end = findRawStringEnd(stripped, index)
            val body = stripped.substring(index + 3, (end - 3).coerceAtLeast(index + 3))
            return body.isNotBlank()
        }
        if (stripped[index] == '"') {
            val end = findStringEnd(stripped, index)
            val body = stripped.substring(index + 1, (end - 1).coerceAtLeast(index + 1))
            return body.isNotBlank()
        }
        return true
    }

    /** 判断调用文本顶层是否存在名为 [name] 的命名实参（跳过嵌套括号/花括号与字符串）。 */
    fun hasTopLevelNamedArgument(callText: String, name: String): Boolean {
        val mask = maskNonCode(callText)
        val start = mask.indexOf('(')
        if (start < 0) return false
        var parenDepth = 0
        var braceDepth = 0
        var index = start
        while (index < mask.length) {
            when (mask[index]) {
                '(' -> parenDepth++
                ')' -> {
                    parenDepth--
                    if (parenDepth == 0) return false
                }
                '{' -> braceDepth++
                '}' -> braceDepth--
            }
            if (parenDepth == 1 && braceDepth == 0 && mask.startsWith(name, index)) {
                val before = mask.getOrNull(index - 1)
                val boundaryBefore = before == null || !(before.isLetterOrDigit() || before == '_')
                if (boundaryBefore) {
                    var cursor = index + name.length
                    while (cursor < mask.length && mask[cursor].isWhitespace()) cursor++
                    if (cursor < mask.length && mask[cursor] == '=') return true
                }
            }
            index++
        }
        return false
    }
}
