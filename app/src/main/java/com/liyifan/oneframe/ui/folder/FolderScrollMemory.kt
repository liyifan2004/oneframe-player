/*
[INPUT]: 依赖 Compose runtime.saveable.Saver 与同包 FolderScrollEntry/FolderScrollRestore
[OUTPUT]: 导出 internal class FolderScrollMemory（按不含布局后缀的记忆键保存布局形态、惰性索引、偏移与首个可见媒体 id 锚点，提供 Saver）
[POS]: ui/folder 的目录页滚动记忆容器。FolderScreen 经 rememberSaveable 持有并随滚动写回；FolderScrollPolicyTest 直接构造验证编解码往返。不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.runtime.saveable.Saver

private const val ANCHOR_FIELD_INDEX = 3

/** 记忆每个「视图+目录路径」的滚动位置：布局形态、惰性索引与偏移，以及首个可见媒体 id 锚点。 */
internal class FolderScrollMemory(initial: Map<String, List<Any>> = emptyMap()) {
    private val entries: MutableMap<String, FolderScrollEntry> = LinkedHashMap()

    init {
        initial.forEach { (key, raw) ->
            decode(raw)?.let { entries[key] = it }
        }
    }

    operator fun get(key: String): FolderScrollEntry? = entries[key]

    fun put(key: String, layout: String, index: Int, offset: Int, anchorMediaId: Long?) {
        entries[key] = FolderScrollEntry(layout, index, offset, anchorMediaId)
    }

    fun snapshot(): Map<String, List<Any>> = entries.mapValues { (_, entry) -> encode(entry) }

    companion object {
        private const val NO_ANCHOR = Long.MIN_VALUE

        val Saver: Saver<FolderScrollMemory, Map<String, List<Any>>> = Saver(
            save = { it.snapshot() },
            restore = { FolderScrollMemory(it) },
        )

        private fun encode(entry: FolderScrollEntry): List<Any> = listOf(entry.layout, entry.index, entry.offset, entry.anchorMediaId ?: NO_ANCHOR)

        private fun decode(raw: List<Any>): FolderScrollEntry? {
            val layout = raw.getOrNull(0) as? String ?: return null
            val index = raw.getOrNull(1) as? Int ?: return null
            val offset = raw.getOrNull(2) as? Int ?: return null
            val anchor = (raw.getOrNull(ANCHOR_FIELD_INDEX) as? Long)?.takeIf { it != NO_ANCHOR }
            return FolderScrollEntry(layout, index, offset, anchor)
        }
    }
}
