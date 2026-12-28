/*
[INPUT]: 依赖 JUnit 4、主源码 ui.player（QueueOrderCodec、QueueOrderIdentity、QueueSortPreference、sortSiblingQueue、applyQueueOrder、SharedPreferencesQueueOrderStorage、QueueDragState、resolveQueueAutoScrollIntent、QUEUE_DRAG_LIFT_SCALE）与 data（AppPreferences、PreferenceFile、PreferenceEditor、MediaItemEntity）、domain（MediaSortField、SortDirection、MediaType）
[OUTPUT]: 导出 QueueOrderStoreTest（顺序编解码往返与损坏拒绝、队列标识分隔符无歧义且随来源筛选变化、保存顺序合并丢弃缺失并稳定追加新条目、SharedPreferences 存储跨实例重启保留与清除且写入走同步 commit、兄弟队列沿用持久化目录排序偏好并还原目录队列标识、拖动状态槽位补偿与回弹、边缘自动滚动倾向 8 个用例）
[POS]: test/ui/player 的队列顺序持久化纯规则与拖动状态单测；锁定 F-35 手动顺序存储格式与合并语义，以及 F-34 拖动位移补偿与自动滚动判定。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.data.AppPreferences
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.PreferenceEditor
import com.liyifan.oneframe.data.PreferenceFile
import com.liyifan.oneframe.domain.MediaSortField
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.SortDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueOrderStoreTest {
    private class FakeEditor(private val file: FakePreferenceFile) : PreferenceEditor {
        private val pending = linkedMapOf<String, Any?>()
        private val removals = mutableSetOf<String>()
        private var clearRequested = false

        override fun putString(key: String, value: String): PreferenceEditor = apply {
            pending[key] = value
        }

        override fun putBoolean(key: String, value: Boolean): PreferenceEditor = apply {
            pending[key] = value
        }

        override fun putLong(key: String, value: Long): PreferenceEditor = apply {
            pending[key] = value
        }

        override fun putInt(key: String, value: Int): PreferenceEditor = apply {
            pending[key] = value
        }

        override fun putFloat(key: String, value: Float): PreferenceEditor = apply {
            pending[key] = value
        }

        override fun putStringSet(key: String, value: Set<String>): PreferenceEditor = apply {
            pending[key] = value
        }

        override fun remove(key: String): PreferenceEditor = apply {
            removals += key
        }

        override fun clear(): PreferenceEditor = apply {
            clearRequested = true
        }

        override fun apply() {
            file.applyCalls += 1
            commit()
        }

        override fun commit(): Boolean {
            file.commitCalls += 1
            if (clearRequested) file.values.clear()
            removals.forEach { file.values.remove(it) }
            file.values.putAll(pending)
            return true
        }
    }

    private class FakePreferenceFile(initial: Map<String, Any?> = emptyMap()) : PreferenceFile {
        val values: MutableMap<String, Any?> = initial.toMutableMap()
        var applyCalls: Int = 0
        var commitCalls: Int = 0

        override fun getString(key: String, defaultValue: String?): String? = values[key] as? String ?: defaultValue

        override fun getBoolean(key: String, defaultValue: Boolean): Boolean = values[key] as? Boolean ?: defaultValue

        override fun getLong(key: String, defaultValue: Long): Long = values[key] as? Long ?: defaultValue

        override fun getInt(key: String, defaultValue: Int): Int = values[key] as? Int ?: defaultValue

        override fun getFloat(key: String, defaultValue: Float): Float = values[key] as? Float ?: defaultValue

        override fun contains(key: String): Boolean = values.containsKey(key)

        override fun all(): Map<String, Any?> = values.toMap()

        override fun edit(): PreferenceEditor = FakeEditor(this)
    }

    private fun storage(file: FakePreferenceFile): SharedPreferencesQueueOrderStorage = SharedPreferencesQueueOrderStorage(
        AppPreferences(fileProvider = { file }, tag = "QueueOrderStoreTest"),
    )

    @Test
    fun codec_round_trips_and_rejects_corrupt_values() {
        assertEquals("v1:3,1,2", QueueOrderCodec.encode(listOf(3L, 1L, 2L)))
        assertNull(QueueOrderCodec.encode(emptyList()))
        assertEquals(listOf(3L, 1L, 2L), QueueOrderCodec.decode("v1:3,1,2"))
        assertEquals("重复 id 保留首次出现", listOf(3L, 1L, 2L), QueueOrderCodec.decode("v1:3,1,3,2"))
        assertNull(QueueOrderCodec.decode(null))
        assertNull(QueueOrderCodec.decode("3,1,2"))
        assertNull(QueueOrderCodec.decode("v1:"))
        assertNull(QueueOrderCodec.decode("v1:3,bad,2"))
    }

    @Test
    fun identity_is_stable_for_same_source_and_filters() {
        val base = QueueOrderIdentity.folder(
            QueueOrderFolderScope(
                folderId = 1L,
                relativePath = "Season 1",
                searchQuery = "  ep ",
                searchRecursive = false,
                playbackFilter = "ALL",
                mediaTypeFilter = "VIDEO",
                onlyFavorites = false,
                selectedTagId = null,
                sortField = "NAME",
                sortDirection = "ASC",
            ),
        )
        val trimmed = QueueOrderIdentity.folder(
            QueueOrderFolderScope(
                folderId = 1L,
                relativePath = "Season 1",
                searchQuery = "ep",
                searchRecursive = false,
                playbackFilter = "ALL",
                mediaTypeFilter = "VIDEO",
                onlyFavorites = false,
                selectedTagId = null,
                sortField = "NAME",
                sortDirection = "ASC",
            ),
        )
        assertEquals("同一来源与筛选条件得到同一标识（搜索词去除首尾空白）", base, trimmed)
    }

    @Test
    fun identity_changes_with_source_filters_and_selection() {
        val base = QueueOrderIdentity.folder(
            QueueOrderFolderScope(
                folderId = 1L,
                relativePath = "Season 1",
                searchQuery = "ep",
                searchRecursive = false,
                playbackFilter = "ALL",
                mediaTypeFilter = "VIDEO",
                onlyFavorites = false,
                selectedTagId = null,
                sortField = "NAME",
                sortDirection = "ASC",
            ),
        )
        val filtered = QueueOrderIdentity.folder(
            QueueOrderFolderScope(
                folderId = 1L,
                relativePath = "Season 1",
                searchQuery = "ep",
                searchRecursive = false,
                playbackFilter = "UNPLAYED",
                mediaTypeFilter = "VIDEO",
                onlyFavorites = false,
                selectedTagId = null,
                sortField = "NAME",
                sortDirection = "ASC",
            ),
        )
        assertNotEquals("筛选条件变化生成不同标识", base, filtered)
        assertNotEquals(base, QueueOrderIdentity.sibling(1L, "Season 1", "VIDEO"))
        assertNotEquals(
            "长度前缀编码避免分隔符歧义",
            QueueOrderIdentity.favorites("a|b", null, "NAME", "ASC"),
            QueueOrderIdentity.favorites("a", null, "b", "ASC"),
        )
        assertNotEquals(
            QueueOrderIdentity.favoritesSelection("ALL", null, "NAME", "ASC", listOf(1L, 2L)),
            QueueOrderIdentity.favoritesSelection("ALL", null, "NAME", "ASC", listOf(1L, 3L)),
        )
        assertEquals(
            "所选条目集合顺序无关",
            QueueOrderIdentity.favoritesSelection("ALL", null, "NAME", "ASC", listOf(2L, 1L)),
            QueueOrderIdentity.favoritesSelection("ALL", null, "NAME", "ASC", listOf(1L, 2L)),
        )
        assertNotEquals(
            QueueOrderIdentity.history("ALL", null),
            QueueOrderIdentity.history("ALL", 5L),
        )
        assertNotEquals(
            QueueOrderIdentity.search(QueueOrderSearchScope("a", "ALL", false, null, "NAME", "ASC")),
            QueueOrderIdentity.search(QueueOrderSearchScope("a", "ALL", true, null, "NAME", "ASC")),
        )
        assertNotEquals(
            QueueOrderIdentity.playlist(1L, "A"),
            QueueOrderIdentity.playlist(1L, "B"),
        )
    }

    @Test
    fun saved_order_keeps_present_items_and_appends_new_items_stably() {
        val items = listOf(10L, 20L, 30L, 40L, 50L)
        assertEquals(
            "按保存顺序排列，缺失 99 丢弃，新条目 40/50 按原顺序追加在末尾",
            listOf(30L, 10L, 20L, 40L, 50L),
            applyQueueOrder(listOf(30L, 99L, 10L, 20L), items) { it },
        )
        assertEquals(
            "保存顺序有重复 id 时仅取首次",
            listOf(20L, 10L, 30L),
            applyQueueOrder(listOf(20L, 20L, 10L), listOf(10L, 20L, 30L)) { it },
        )
        assertEquals(
            "无保存顺序时原样返回",
            items,
            applyQueueOrder(null, items) { it },
        )
        assertEquals(
            "空保存顺序时原样返回",
            items,
            applyQueueOrder(emptyList(), items) { it },
        )
    }

    @Test
    fun shared_preferences_storage_survives_new_instance_and_clears() {
        val file = FakePreferenceFile()
        val first = storage(file)
        assertNull(first.load("folder|A"))

        first.save("folder|A", listOf(3L, 1L, 2L))
        first.save("folder|B", listOf(9L, 8L))
        val second = storage(file)
        assertEquals("新存储实例读取到同一后端写入的顺序", listOf(3L, 1L, 2L), second.load("folder|A"))
        assertEquals(listOf(9L, 8L), second.load("folder|B"))
        assertTrue(
            "偏好键使用 SHA-256 摘要而非原始队列标识",
            file.values.keys.none { it.contains("folder") } &&
                file.values.keys.any { it == "order:" + SharedPreferencesQueueOrderStorage.sha256Hex("folder|A") },
        )

        second.clear("folder|A")
        assertNull(first.load("folder|A"))
        assertEquals("清除一个队列不影响其他队列", listOf(9L, 8L), first.load("folder|B"))
        first.save("folder|C", emptyList())
        assertNull("空顺序不写入", first.load("folder|C"))
    }

    @Test
    fun drag_state_follows_finger_and_compensates_slot_shifts() {
        val state = QueueDragState()
        state.start(itemId = 5L, slotOffsetY = 100f, itemHeight = 60f)
        assertTrue(state.isDraggingActive)
        assertEquals(130f, state.draggedCenterY, 0.001f)

        state.moveBy(40f)
        assertEquals("跟手位移等于手指累计位移", 40f, state.dragOffsetY, 0.001f)
        assertEquals(170f, state.draggedCenterY, 0.001f)

        state.onSlotOffsetChanged(160f)
        assertEquals("槽位下移 60 时位移补偿为 -20，视觉位置不变", -20f, state.dragOffsetY, 0.001f)
        assertEquals("视觉中心保持跟手位置", 170f, state.draggedCenterY, 0.001f)

        state.beginSettle()
        assertTrue(state.isSettling)
        assertTrue(!state.isDraggingActive)
        state.moveBy(50f)
        state.onSlotOffsetChanged(0f)
        assertEquals("回弹期间忽略手指与槽位变化", -20f, state.dragOffsetY, 0.001f)
        state.setSettledOffset(-5f)
        assertEquals(-5f, state.dragOffsetY, 0.001f)
        state.finishSettle()
        assertNull(state.draggingItemId)
        assertEquals(0f, state.dragOffsetY, 0.001f)

        state.start(itemId = 6L, slotOffsetY = 0f, itemHeight = 40f)
        state.reset()
        assertNull(state.draggingItemId)
        assertEquals(0f, state.dragOffsetY, 0.001f)
        assertEquals(1.04f, QUEUE_DRAG_LIFT_SCALE, 0f)
    }

    @Test
    fun auto_scroll_intent_rises_near_edges() {
        val window = QueueAutoScrollWindow(0f, 600f, 48f, canScrollBackward = true, canScrollForward = true)
        assertEquals(
            "靠近上边缘且可向上滚动时返回负向最大倾向",
            -1f,
            resolveQueueAutoScrollIntent(draggedCenterY = 0f, window = window),
            0.001f,
        )
        assertEquals(
            "靠近下边缘且可向下滚动时返回正向倾向",
            0.5f,
            resolveQueueAutoScrollIntent(draggedCenterY = 576f, window = window),
            0.001f,
        )
        assertEquals("中部不滚动", 0f, resolveQueueAutoScrollIntent(draggedCenterY = 300f, window = window), 0f)
    }

    @Test
    fun queue_order_storage_writes_use_synchronous_commit() {
        val file = FakePreferenceFile()
        val storage = storage(file)
        storage.save("folder|A", listOf(2L, 1L))
        storage.clear("folder|A")
        assertEquals("保存与清除均走 commit 同步落盘，杀进程不丢顺序", 2, file.commitCalls)
        assertEquals("队列顺序写入不使用异步 apply", 0, file.applyCalls)
    }

    @Test
    fun sibling_queue_uses_persisted_folder_sort_preference() {
        fun item(id: Long, fileName: String) = MediaItemEntity(
            id = id,
            folderId = 1L,
            uri = "file:///test/$fileName",
            title = fileName.substringBeforeLast('.'),
            fileName = fileName,
            mediaType = MediaType.VIDEO,
            durationMs = 60_000L,
            sizeBytes = 1024L,
            relativePath = fileName,
            parentPath = "",
            addedAt = 0L,
        )
        val items = listOf(
            item(1L, "第一集.mp4"),
            item(2L, "第三集.mp4"),
            item(3L, "第二集.mp4"),
            item(4L, "第十集.mp4"),
        )
        assertEquals(
            "目录持久化自然排序（数字）按数值顺序返回，不回落名称排序",
            listOf(1L, 3L, 2L, 4L),
            sortSiblingQueue(items, QueueSortPreference(MediaSortField.NATURAL_DIGITS, SortDirection.ASC)).map { it.id },
        )
        assertEquals(
            "排序方向沿用持久化偏好",
            listOf(4L, 2L, 3L, 1L),
            sortSiblingQueue(items, QueueSortPreference(MediaSortField.NATURAL_DIGITS, SortDirection.DESC)).map { it.id },
        )
        assertEquals(
            "默认名称排序保持旧行为",
            listOf(1L, 2L, 3L, 4L),
            sortSiblingQueue(items, QueueSortPreference(MediaSortField.NAME, SortDirection.ASC)).map { it.id },
        )
        val folderItem = item(3L, "第二集.mp4").copy(parentPath = "Season 1/")
        val preference = QueueSortPreference(MediaSortField.NATURAL_DIGITS, SortDirection.DESC)
        val folderKey = QueueOrderIdentity.folder(
            QueueOrderFolderScope(
                folderId = 1L,
                relativePath = "Season 1",
                searchQuery = "",
                searchRecursive = false,
                playbackFilter = "ALL",
                mediaTypeFilter = "ALL",
                onlyFavorites = false,
                selectedTagId = null,
                sortField = MediaSortField.NATURAL_DIGITS.name,
                sortDirection = SortDirection.DESC.name,
            ),
        )
        assertEquals(
            "继续播放入口还原的目录队列标识与目录页同一排序下一致",
            folderKey,
            QueueOrderIdentity.siblingFolderQueueKey(folderItem, preference),
        )
    }

    @Test
    fun auto_scroll_intent_respects_scroll_bounds_and_invalid_window() {
        val window = QueueAutoScrollWindow(0f, 600f, 48f, canScrollBackward = true, canScrollForward = true)
        assertEquals(
            "到顶不可向上滚动时不滚动",
            0f,
            resolveQueueAutoScrollIntent(10f, window.copy(canScrollBackward = false)),
            0f,
        )
        assertEquals(
            "到底不可向下滚动时不滚动",
            0f,
            resolveQueueAutoScrollIntent(590f, window.copy(canScrollForward = false)),
            0f,
        )
        assertEquals(
            "视口窄于两倍边缘区时不滚动",
            0f,
            resolveQueueAutoScrollIntent(40f, QueueAutoScrollWindow(0f, 80f, 48f, true, true)),
            0f,
        )
        assertEquals(
            "非法边缘宽度返回不滚动",
            0f,
            resolveQueueAutoScrollIntent(10f, window.copy(edgePx = 0f)),
            0f,
        )
    }
}
