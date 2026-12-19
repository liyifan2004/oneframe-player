/*
[INPUT]: 依赖 JUnit 4、java.io.File、javax.xml.parsers.DocumentBuilderFactory 与 test/testing/KotlinSourceScanner；读取主源码 domain/ 与 data/ 全部 Kotlin 源文件、app/src/main/res/values 与 values-en 全部 strings*.xml 与 data/AndroidUserFacingStrings.kt
[OUTPUT]: 导出 DomainI18nGateTest（domain/data 用户可见硬编码中文源码门禁（放行撤销载荷解析异常等内部诊断与仓库回退原因）、domain 键到中英资源存在性与类型一致性门禁、Android 资源映射与 domain 键 resourceName 一致性及安装接线门禁，3 个用例）
[POS]: test/i18n 的领域层 i18n 门禁测试。禁止 domain 与 data 新增面向用户的中文硬编码字面量（仅放行内部解析关键词、旧存储兼容键与内部日志/异常调用），并校验 DomainStringKey/DomainPluralKey 在 values 与 values-en 均有对应资源且 Android 映射完整同源。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.i18n

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class DomainI18nGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private data class StringLiteral(
        val start: Int,
        val content: String,
    )

    private data class DomainKey(
        val name: String,
        val resourceName: String,
    )

    private data class ResourceTables(
        val strings: Set<String>,
        val plurals: Set<String>,
    )

    @Test
    fun domain_and_data_have_no_user_facing_hardcoded_chinese() {
        val problems = mutableListOf<String>()
        val sources = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .filter { file ->
                val path = KotlinSourceScanner.relativePath(file, mainJavaDir)
                path.startsWith("domain/") || path.startsWith("data/")
            }
            .sortedBy { KotlinSourceScanner.relativePath(it, mainJavaDir) }
        for (file in sources) {
            val path = KotlinSourceScanner.relativePath(file, mainJavaDir)
            val raw = file.readText(Charsets.UTF_8)
            val stripped = KotlinSourceScanner.stripComments(raw)
            val internalRanges = internalDiagnosticCallRanges(path, stripped)
            val legacyRange = if (path == "domain/PlaybackTrackPolicy.kt") {
                legacyLanguageMapRange(stripped)
            } else {
                null
            }
            for (literal in collectStringLiterals(stripped)) {
                if (!CJK.containsMatchIn(literal.content)) continue
                if (internalRanges.any { literal.start in it }) continue
                if (legacyRange != null && literal.start in legacyRange) continue
                if (path == "data/undo/UndoRepository.kt" &&
                    literal.content == UNDO_FALLBACK_REASON
                ) {
                    continue
                }
                if (path == "domain/PlaybackErrorPolicy.kt" &&
                    literal.content in PLAYBACK_ERROR_MATCH_KEYWORDS
                ) {
                    continue
                }
                if (path == "domain/FileNameEllipsisPolicy.kt" &&
                    literal.content == EPISODE_TITLE_REGEX
                ) {
                    continue
                }
                val line = KotlinSourceScanner.lineOf(stripped, literal.start)
                problems += "$path:$line 仍含面向用户的中文字面量：${literal.content}"
            }
        }
        if (problems.isNotEmpty()) {
            fail("domain/data 存在未资源化的用户可见中文硬编码：\n" + problems.joinToString("\n"))
        }
    }

    @Test
    fun domain_string_keys_resolve_to_existing_resources_in_both_locales() {
        val keySource = readMainSource("domain/UserFacingStrings.kt")
        val (stringKeys, pluralKeys) = parseDomainKeys(keySource)
        assertTrue("DomainStringKey 不得为空", stringKeys.isNotEmpty())
        assertTrue("DomainPluralKey 不得为空", pluralKeys.isNotEmpty())
        val zh = loadResources("values")
        val en = loadResources("values-en")
        val problems = mutableListOf<String>()
        for (key in stringKeys) {
            if (key.resourceName !in zh.strings) {
                problems += "values 缺少字符串 ${key.resourceName}（${key.name}）"
            }
            if (key.resourceName !in en.strings) {
                problems += "values-en 缺少字符串 ${key.resourceName}（${key.name}）"
            }
        }
        for (key in pluralKeys) {
            if (key.resourceName !in zh.plurals) {
                problems += "values 缺少复数资源 ${key.resourceName}（${key.name}）"
            }
            if (key.resourceName !in en.plurals) {
                problems += "values-en 缺少复数资源 ${key.resourceName}（${key.name}）"
            }
        }
        val duplicateNames = (stringKeys + pluralKeys)
            .groupBy { it.resourceName }
            .filterValues { it.size > 1 }
            .keys
        if (duplicateNames.isNotEmpty()) {
            problems += "多个领域键共用资源名：${duplicateNames.sorted().joinToString(", ")}"
        }
        if (problems.isNotEmpty()) {
            fail("领域字符串资源缺失或中英不一致：\n" + problems.joinToString("\n"))
        }
    }

    @Test
    fun android_resource_mapping_matches_domain_keys_and_is_installed() {
        val keySource = readMainSource("domain/UserFacingStrings.kt")
        val (stringKeys, pluralKeys) = parseDomainKeys(keySource)
        val mappingSource = readMainSource("data/AndroidUserFacingStrings.kt")
        val mappedStrings = STRING_MAPPING.findAll(mappingSource)
            .associate { match -> match.groupValues[1] to match.groupValues[2] }
        val mappedPlurals = PLURAL_MAPPING.findAll(mappingSource)
            .associate { match -> match.groupValues[1] to match.groupValues[2] }
        val problems = mutableListOf<String>()
        val expectedStrings = stringKeys.associate { it.name to it.resourceName }
        val expectedPlurals = pluralKeys.associate { it.name to it.resourceName }
        for ((name, resourceName) in expectedStrings) {
            val mapped = mappedStrings[name]
            if (mapped == null) {
                problems += "DomainStringKey.$name 未在 AndroidUserFacingStrings 映射"
            } else if (mapped != resourceName) {
                problems += "DomainStringKey.$name 映射 R.string.$mapped 与键声明 $resourceName 不一致"
            }
        }
        for ((name, resourceName) in expectedPlurals) {
            val mapped = mappedPlurals[name]
            if (mapped == null) {
                problems += "DomainPluralKey.$name 未在 AndroidUserFacingStrings 映射"
            } else if (mapped != resourceName) {
                problems += "DomainPluralKey.$name 映射 R.plurals.$mapped 与键声明 $resourceName 不一致"
            }
        }
        val extraStrings = mappedStrings.keys - expectedStrings.keys
        if (extraStrings.isNotEmpty()) {
            problems += "AndroidUserFacingStrings 存在未声明的字符串键映射：${extraStrings.sorted().joinToString(", ")}"
        }
        val extraPlurals = mappedPlurals.keys - expectedPlurals.keys
        if (extraPlurals.isNotEmpty()) {
            problems += "AndroidUserFacingStrings 存在未声明的复数键映射：${extraPlurals.sorted().joinToString(", ")}"
        }
        val languageStore = KotlinSourceScanner.maskNonCode(readMainSource("data/AppLanguageStore.kt"))
        if (!languageStore.contains("AndroidUserFacingStrings.ensureInstalled(context)")) {
            problems += "AppLanguageStore.current 未调用 AndroidUserFacingStrings.ensureInstalled(context) 注入领域文案"
        }
        if (problems.isNotEmpty()) {
            fail("Android 领域文案映射或接线不完整：\n" + problems.joinToString("\n"))
        }
    }

    private fun readMainSource(relativePath: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == relativePath }
        .readText(Charsets.UTF_8)

    private fun parseDomainKeys(source: String): Pair<List<DomainKey>, List<DomainKey>> {
        val stringStart = source.indexOf("enum class DomainStringKey")
        val pluralStart = source.indexOf("enum class DomainPluralKey")
        assertTrue("未找到 DomainStringKey 枚举", stringStart >= 0)
        assertTrue("未找到 DomainPluralKey 枚举", pluralStart > stringStart)
        val stringBlock = source.substring(stringStart, pluralStart)
        val pluralBlock = source.substring(pluralStart)
        val stringKeys = KEY_ENTRY.findAll(stringBlock)
            .map { match -> DomainKey(match.groupValues[1], match.groupValues[2]) }
            .toList()
        val pluralKeys = KEY_ENTRY.findAll(pluralBlock)
            .map { match -> DomainKey(match.groupValues[1], match.groupValues[2]) }
            .toList()
        return stringKeys to pluralKeys
    }

    private fun loadResources(localeDir: String): ResourceTables {
        val resDir = resolveResDir()
        val dir = File(resDir, localeDir)
        val strings = mutableSetOf<String>()
        val plurals = mutableSetOf<String>()
        val files = dir.listFiles { file -> file.isFile && file.name.endsWith(".xml") }
            ?.sortedBy { it.name }
            ?: emptyList()
        assertTrue("资源目录缺少 XML：${dir.absolutePath}", files.isNotEmpty())
        for (file in files) {
            val root = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(file)
                .documentElement
            val nodes = root.childNodes
            for (index in 0 until nodes.length) {
                val node = nodes.item(index)
                if (node.nodeType != Node.ELEMENT_NODE) continue
                val element = node as Element
                val name = element.getAttribute("name")
                when (element.tagName) {
                    "string" -> strings += name
                    "plurals" -> plurals += name
                }
            }
        }
        return ResourceTables(strings = strings, plurals = plurals)
    }

    private fun resolveResDir(): File {
        val candidates = buildList {
            add(File(workingDir, "src/main/res"))
            add(File(workingDir, "app/src/main/res"))
            var cursor: File? = workingDir
            while (cursor != null) {
                add(File(cursor, "src/main/res"))
                add(File(cursor, "app/src/main/res"))
                cursor = cursor.parentFile
            }
        }.distinct()
        return candidates.firstOrNull { candidate ->
            File(candidate, "values").isDirectory && File(candidate, "values-en").isDirectory
        } ?: throw AssertionError("找不到资源目录：${workingDir.absolutePath}")
    }

    private fun internalDiagnosticCallRanges(path: String, strippedSource: String): List<IntRange> {
        val calls = if (path.startsWith("data/undo/")) {
            INTERNAL_DIAGNOSTIC_CALLS + UNDO_INTERNAL_DIAGNOSTIC_CALLS
        } else {
            INTERNAL_DIAGNOSTIC_CALLS
        }
        return calls.flatMap { callName ->
            KotlinSourceScanner.callBlocks(strippedSource, callName).map { block ->
                block.start until (block.start + block.text.length)
            }
        }
    }

    private fun legacyLanguageMapRange(strippedSource: String): IntRange? {
        val start = strippedSource.indexOf("LEGACY_LANGUAGE_NAMES")
        if (start < 0) return null
        val end = strippedSource.indexOf("\n    )", start)
        if (end < 0) return null
        return start..(end + 6)
    }

    private fun collectStringLiterals(source: String): List<StringLiteral> {
        val literals = ArrayList<StringLiteral>()
        var index = 0
        while (index < source.length) {
            val char = source[index]
            if (char == '\'') {
                index++
                while (index < source.length) {
                    val current = source[index]
                    if (current == '\\' && index + 1 < source.length) {
                        index += 2
                        continue
                    }
                    index++
                    if (current == '\'' || current == '\n') break
                }
                continue
            }
            if (char != '"') {
                index++
                continue
            }
            if (index + 2 < source.length && source[index + 1] == '"' && source[index + 2] == '"') {
                val contentStart = index + 3
                var cursor = contentStart
                var end = source.length
                while (cursor + 2 < source.length) {
                    if (source[cursor] == '"' && source[cursor + 1] == '"' && source[cursor + 2] == '"') {
                        end = cursor
                        cursor += 3
                        break
                    }
                    cursor++
                }
                literals += StringLiteral(index, source.substring(contentStart, end))
                index = if (end == source.length) source.length else end + 3
                continue
            }
            val contentStart = index + 1
            var cursor = contentStart
            var end = source.length
            while (cursor < source.length) {
                val current = source[cursor]
                if (current == '\\' && cursor + 1 < source.length) {
                    cursor += 2
                    continue
                }
                if (current == '"') {
                    end = cursor
                    cursor++
                    break
                }
                cursor++
            }
            literals += StringLiteral(index, source.substring(contentStart, end))
            index = cursor
        }
        return literals
    }

    private companion object {
        val CJK = Regex("[\u4e00-\u9fff]")
        val KEY_ENTRY = Regex("""^\s{4}([A-Z0-9_]+)\("([a-z0-9_]+)"\),?\s*$""", RegexOption.MULTILINE)
        val STRING_MAPPING = Regex("""DomainStringKey\.([A-Z0-9_]+)\s*->\s*R\.string\.([a-z0-9_]+)""")
        val PLURAL_MAPPING = Regex("""DomainPluralKey\.([A-Z0-9_]+)\s*->\s*R\.plurals\.([a-z0-9_]+)""")

        val INTERNAL_DIAGNOSTIC_CALLS = listOf(
            "AppLog.v",
            "AppLog.d",
            "AppLog.i",
            "AppLog.w",
            "AppLog.e",
            "AppLog.failure",
            "error",
            "check",
            "require",
            "requireNotNull",
            "checkNotNull",
            "preferences.getString",
            "preferences.putString",
            "preferences.removeAll",
            "preferences.edit",
        )

        /** 撤销载荷解析异常与恢复校验消息只写入内部诊断日志，不展示给用户。 */
        val UNDO_INTERNAL_DIAGNOSTIC_CALLS = listOf(
            "UndoPayloadFormatException",
            "requirePayload",
            "requireObject",
            "requireIdentifier",
        )

        /** 撤销仓库无异常消息时的内部回退原因；界面统一展示资源化 notice_undo_failed。 */
        const val UNDO_FALLBACK_REASON = "撤销失败"

        /** PlaybackErrorPolicy 用于匹配播放器原始异常文案的内部关键词，不展示给用户。 */
        val PLAYBACK_ERROR_MATCH_KEYWORDS = setOf(
            "文件不存在",
            "文件已被",
            "无法访问",
            "无权限",
            "无法解码",
            "不支持",
            "格式",
            "超时",
            "服务器",
            "网络",
            "连接",
            "读取",
        )

        /** FileNameEllipsisPolicy 识别「第 N 集/话/回」文件名的内部解析正则。 */
        const val EPISODE_TITLE_REGEX = """S\d{1,2}E\d{1,3}|第\d+[集话回]|EP?\d{1,3}"""
    }
}
