/*
[INPUT]: 依赖 JUnit 4；依赖主源码 domain.HomeLibraryPolicy、HomeSection、HomePlayedKey、HomeFavoriteKey、FavoritesKey、FavoritesFilter、FavoriteLocationGroup、MediaType、MediaTagPair、MediaSortField、SortDirection
[OUTPUT]: 导出 HomeLibraryPolicyTest（首页区块顺序与可见性、空态、最近播放排序截断、收藏标签与分组、收藏页筛选/标签/统计/排序/位置分组规则测试）
[POS]: domain 层首页与收藏页纯规则的单元测试。覆盖区块顺序、可见区块过滤、空态判断、最近播放倒序与截断、同时间戳 id 兜底、收藏目录/类型标签与按文件夹分组、收藏类型筛选与标签过滤叠加、类型计数、五种字段升降序稳定排序与按位置分组。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import com.liyifan.oneframe.testing.DomainStringsTestRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HomeLibraryPolicyTest {
    @get:Rule
    val domainStringsRule = DomainStringsTestRule()

    @Test
    fun section_order_places_favorites_between_recently_played_and_folders() {
        assertEquals(
            listOf(
                HomeSection.CONTINUE_HERO,
                HomeSection.RECENTLY_PLAYED,
                HomeSection.FAVORITES,
                HomeSection.FOLDERS,
            ),
            HomeLibraryPolicy.sectionOrder,
        )
    }

    @Test
    fun visible_sections_skips_empty_blocks_and_keeps_order() {
        val sections = HomeLibraryPolicy.visibleSections(
            hasContinueCard = false,
            recentlyPlayedCount = 2,
            favoriteCount = 3,
            folderCount = 0,
        )
        assertEquals(
            listOf(HomeSection.RECENTLY_PLAYED, HomeSection.FAVORITES),
            sections,
        )
    }

    @Test
    fun visible_sections_shows_only_continue_hero_when_rest_empty() {
        val sections = HomeLibraryPolicy.visibleSections(
            hasContinueCard = true,
            recentlyPlayedCount = 0,
            favoriteCount = 0,
            folderCount = 0,
        )
        assertEquals(listOf(HomeSection.CONTINUE_HERO), sections)
    }

    @Test
    fun home_is_empty_when_all_sections_hidden() {
        assertTrue(
            HomeLibraryPolicy.isHomeEmpty(
                hasContinueCard = false,
                recentlyPlayedCount = 0,
                favoriteCount = 0,
                folderCount = 0,
            ),
        )
    }

    @Test
    fun home_is_not_empty_when_only_favorites_exist() {
        assertFalse(
            HomeLibraryPolicy.isHomeEmpty(
                hasContinueCard = false,
                recentlyPlayedCount = 0,
                favoriteCount = 1,
                folderCount = 0,
            ),
        )
    }

    @Test
    fun recently_played_ids_filter_sort_desc_and_truncate() {
        val keys = listOf(
            HomePlayedKey(id = 1L, lastPlayedAt = 100L),
            HomePlayedKey(id = 2L, lastPlayedAt = null),
            HomePlayedKey(id = 3L, lastPlayedAt = 300L),
            HomePlayedKey(id = 4L, lastPlayedAt = 200L),
        )
        assertEquals(
            listOf(3L, 4L),
            HomeLibraryPolicy.recentlyPlayedIds(keys, limit = 2),
        )
    }

    @Test
    fun recently_played_ids_use_full_order_when_limit_exceeds_count() {
        val keys = listOf(
            HomePlayedKey(id = 1L, lastPlayedAt = 100L),
            HomePlayedKey(id = 2L, lastPlayedAt = 300L),
            HomePlayedKey(id = 3L, lastPlayedAt = null),
            HomePlayedKey(id = 4L, lastPlayedAt = 200L),
        )
        assertEquals(
            listOf(2L, 4L, 1L),
            HomeLibraryPolicy.recentlyPlayedIds(keys),
        )
    }

    @Test
    fun recently_played_ids_break_timestamp_ties_by_id_descending() {
        val keys = listOf(
            HomePlayedKey(id = 7L, lastPlayedAt = 500L),
            HomePlayedKey(id = 9L, lastPlayedAt = 500L),
            HomePlayedKey(id = 2L, lastPlayedAt = 500L),
        )
        assertEquals(
            listOf(9L, 7L, 2L),
            HomeLibraryPolicy.recentlyPlayedIds(keys),
        )
    }

    @Test
    fun recently_played_ids_return_empty_for_non_positive_limit() {
        val keys = listOf(HomePlayedKey(id = 1L, lastPlayedAt = 100L))
        assertTrue(HomeLibraryPolicy.recentlyPlayedIds(keys, limit = 0).isEmpty())
        assertTrue(HomeLibraryPolicy.recentlyPlayedIds(keys, limit = -1).isEmpty())
    }

    @Test
    fun favorite_meta_label_combines_deduped_location_and_media_type() {
        assertEquals(
            "电影 / Season1 · 视频",
            HomeLibraryPolicy.favoriteMetaLabel(
                folderName = "电影",
                parentPath = "/Season1/",
                mediaType = MediaType.VIDEO,
            ),
        )
        assertEquals(
            "音乐 · 音频",
            HomeLibraryPolicy.favoriteMetaLabel(
                folderName = "音乐",
                parentPath = "",
                mediaType = MediaType.AUDIO,
            ),
        )
        assertEquals(
            "音乐现场 · 音频",
            HomeLibraryPolicy.favoriteMetaLabel(
                folderName = "音乐现场",
                parentPath = "音乐现场",
                mediaType = MediaType.AUDIO,
            ),
        )
        assertEquals(
            "电影收藏 / 原声带 · 视频",
            HomeLibraryPolicy.favoriteMetaLabel(
                folderName = "电影收藏",
                parentPath = "/电影收藏/原声带/",
                mediaType = MediaType.VIDEO,
            ),
        )
    }

    @Test
    fun favorite_location_label_handles_blank_inputs() {
        assertEquals("媒体库", HomeLibraryPolicy.favoriteLocationLabel("", ""))
        assertEquals("电影", HomeLibraryPolicy.favoriteLocationLabel("电影", "   "))
        assertEquals("Season1", HomeLibraryPolicy.favoriteLocationLabel("", "Season1"))
        assertEquals("电影 / Season1/Extras", HomeLibraryPolicy.favoriteLocationLabel("电影", "/Season1/Extras/"))
        assertEquals("音乐现场", HomeLibraryPolicy.favoriteLocationLabel("音乐现场", "音乐现场"))
        assertEquals("电影收藏 / 原声带", HomeLibraryPolicy.favoriteLocationLabel("电影收藏", "电影收藏/原声带"))
    }

    @Test
    fun group_favorites_by_folder_preserves_first_seen_order_and_item_order() {
        val favorites = listOf(
            HomeFavoriteKey(11L, 2L, "音乐", "", MediaType.AUDIO),
            HomeFavoriteKey(12L, 1L, "电影", "Season1", MediaType.VIDEO),
            HomeFavoriteKey(13L, 2L, "音乐", "Live", MediaType.AUDIO),
        )
        val groups = HomeLibraryPolicy.groupFavoritesByFolder(favorites)
        assertEquals(2, groups.size)
        assertEquals(FavoriteFolderGroup(2L, "音乐", listOf(11L, 13L)), groups[0])
        assertEquals(FavoriteFolderGroup(1L, "电影", listOf(12L)), groups[1])
    }

    @Test
    fun favorites_stats_count_total_video_and_audio() {
        val favorites = listOf(
            favoriteKey(id = 1L, title = "A", mediaType = MediaType.VIDEO),
            favoriteKey(id = 2L, title = "B", mediaType = MediaType.AUDIO),
            favoriteKey(id = 3L, title = "C", mediaType = MediaType.VIDEO),
        )
        assertEquals(
            FavoritesStats(totalCount = 3, videoCount = 2, audioCount = 1),
            HomeLibraryPolicy.favoritesStats(favorites),
        )
        assertEquals(
            FavoritesStats(totalCount = 0, videoCount = 0, audioCount = 0),
            HomeLibraryPolicy.favoritesStats(emptyList()),
        )
    }

    @Test
    fun favorite_filter_matches_media_type() {
        assertTrue(HomeLibraryPolicy.favoriteMatchesFilter(MediaType.VIDEO, FavoritesFilter.ALL))
        assertTrue(HomeLibraryPolicy.favoriteMatchesFilter(MediaType.AUDIO, FavoritesFilter.ALL))
        assertTrue(HomeLibraryPolicy.favoriteMatchesFilter(MediaType.VIDEO, FavoritesFilter.VIDEO))
        assertFalse(HomeLibraryPolicy.favoriteMatchesFilter(MediaType.AUDIO, FavoritesFilter.VIDEO))
        assertTrue(HomeLibraryPolicy.favoriteMatchesFilter(MediaType.AUDIO, FavoritesFilter.AUDIO))
        assertFalse(HomeLibraryPolicy.favoriteMatchesFilter(MediaType.VIDEO, FavoritesFilter.AUDIO))
    }

    @Test
    fun sort_favorites_orders_by_folder_then_path_then_natural_title_then_id() {
        val favorites = listOf(
            favoriteKey(id = 5L, folderName = "音乐", title = "Track 10"),
            favoriteKey(id = 4L, folderName = "音乐", title = "Track 2"),
            favoriteKey(id = 3L, folderName = "电影", parentPath = "Season2", title = "A"),
            favoriteKey(id = 2L, folderName = "电影", parentPath = "Season1", title = "B"),
            favoriteKey(id = 1L, folderName = "电影", parentPath = "Season1", title = "B"),
        )
        val sorted = HomeLibraryPolicy.sortFavorites(favorites)
        assertEquals(
            listOf(1L, 2L, 3L, 4L, 5L),
            sorted.map { it.id },
        )
    }

    @Test
    fun filter_favorites_applies_filter_and_preserves_stable_order() {
        val favorites = listOf(
            favoriteKey(id = 1L, folderName = "音乐", title = "B", mediaType = MediaType.AUDIO),
            favoriteKey(id = 2L, folderName = "音乐", title = "A", mediaType = MediaType.AUDIO),
            favoriteKey(id = 3L, folderName = "电影", title = "C", mediaType = MediaType.VIDEO),
        )
        assertEquals(
            listOf(3L),
            HomeLibraryPolicy.filterFavorites(favorites, FavoritesFilter.VIDEO).map { it.id },
        )
        assertEquals(
            listOf(2L, 1L),
            HomeLibraryPolicy.filterFavorites(favorites, FavoritesFilter.AUDIO).map { it.id },
        )
        assertEquals(
            listOf(3L, 2L, 1L),
            HomeLibraryPolicy.filterFavorites(favorites, FavoritesFilter.ALL).map { it.id },
        )
    }

    @Test
    fun group_favorites_by_location_merges_same_folder_and_parent_path() {
        val favorites = listOf(
            favoriteKey(id = 1L, folderName = "电影", parentPath = "Season1", title = "A"),
            favoriteKey(id = 2L, folderName = "电影", parentPath = "Season2", title = "B"),
            favoriteKey(id = 3L, folderName = "电影", parentPath = "Season1", title = "C"),
            favoriteKey(id = 4L, folderName = "", parentPath = "", title = "D"),
        )
        val groups = HomeLibraryPolicy.groupFavoritesByLocation(favorites)
        assertEquals(
            listOf(
                FavoriteLocationGroup(1L, "Season1", "电影 / Season1", listOf(1L, 3L)),
                FavoriteLocationGroup(1L, "Season2", "电影 / Season2", listOf(2L)),
                FavoriteLocationGroup(1L, "", "媒体库", listOf(4L)),
            ),
            groups,
        )
    }

    @Test
    fun favorites_for_tag_returns_null_for_null_tag_and_matches_pairs() {
        val pairs = listOf(
            MediaTagPair(mediaId = 1L, tagId = 10L),
            MediaTagPair(mediaId = 2L, tagId = 10L),
            MediaTagPair(mediaId = 2L, tagId = 10L),
            MediaTagPair(mediaId = 3L, tagId = 20L),
        )
        assertNull(HomeLibraryPolicy.favoritesForTag(pairs, tagId = null))
        assertEquals(setOf(1L, 2L), HomeLibraryPolicy.favoritesForTag(pairs, 10L))
        assertEquals(emptySet<Long>(), HomeLibraryPolicy.favoritesForTag(pairs, 99L))
        assertNull(HomeLibraryPolicy.favoritesForTag(emptyList(), tagId = null))
        assertEquals(emptySet<Long>(), HomeLibraryPolicy.favoritesForTag(emptyList(), 10L))
    }

    @Test
    fun filter_favorites_by_tag_combines_with_media_type_filter() {
        val favorites = listOf(
            favoriteKey(id = 1L, title = "A", mediaType = MediaType.VIDEO),
            favoriteKey(id = 2L, title = "B", mediaType = MediaType.AUDIO),
            favoriteKey(id = 3L, title = "C", mediaType = MediaType.VIDEO),
            favoriteKey(id = 4L, title = "D", mediaType = MediaType.AUDIO),
        )
        val pairs = listOf(
            MediaTagPair(mediaId = 1L, tagId = 10L),
            MediaTagPair(mediaId = 2L, tagId = 10L),
            MediaTagPair(mediaId = 2L, tagId = 20L),
            MediaTagPair(mediaId = 4L, tagId = 20L),
        )
        assertEquals(
            listOf(1L, 2L),
            HomeLibraryPolicy.filterFavorites(
                favorites = favorites,
                filter = FavoritesFilter.ALL,
                tagId = 10L,
                tagPairs = pairs,
            ).map { it.id },
        )
        assertEquals(
            listOf(1L),
            HomeLibraryPolicy.filterFavorites(
                favorites = favorites,
                filter = FavoritesFilter.VIDEO,
                tagId = 10L,
                tagPairs = pairs,
            ).map { it.id },
        )
        assertEquals(
            listOf(2L, 4L),
            HomeLibraryPolicy.filterFavorites(
                favorites = favorites,
                filter = FavoritesFilter.AUDIO,
                tagId = 20L,
                tagPairs = pairs,
            ).map { it.id },
        )
        assertTrue(
            HomeLibraryPolicy.filterFavorites(
                favorites = favorites,
                filter = FavoritesFilter.VIDEO,
                tagId = 20L,
                tagPairs = pairs,
            ).isEmpty(),
        )
    }

    @Test
    fun filter_favorites_tag_handles_null_missing_tag_and_empty_pairs() {
        val favorites = listOf(
            favoriteKey(id = 1L, title = "A"),
            favoriteKey(id = 2L, title = "B"),
        )
        val pairs = listOf(MediaTagPair(mediaId = 1L, tagId = 10L))
        assertEquals(
            listOf(1L, 2L),
            HomeLibraryPolicy.filterFavorites(
                favorites = favorites,
                filter = FavoritesFilter.ALL,
                tagId = null,
                tagPairs = pairs,
            ).map { it.id },
        )
        assertTrue(
            HomeLibraryPolicy.filterFavorites(
                favorites = favorites,
                filter = FavoritesFilter.ALL,
                tagId = 99L,
                tagPairs = pairs,
            ).isEmpty(),
        )
        assertTrue(
            HomeLibraryPolicy.filterFavorites(
                favorites = favorites,
                filter = FavoritesFilter.ALL,
                tagId = 10L,
                tagPairs = emptyList(),
            ).isEmpty(),
        )
    }

    @Test
    fun filter_favorites_with_tag_sorts_after_filtering() {
        val favorites = listOf(
            favoriteKey(id = 1L, title = "A", mediaType = MediaType.VIDEO, durationMs = 100L),
            favoriteKey(id = 2L, title = "B", mediaType = MediaType.AUDIO, durationMs = 400L),
            favoriteKey(id = 3L, title = "C", mediaType = MediaType.VIDEO, durationMs = 300L),
            favoriteKey(id = 4L, title = "D", mediaType = MediaType.AUDIO, durationMs = 200L),
        )
        val pairs = listOf(
            MediaTagPair(mediaId = 1L, tagId = 10L),
            MediaTagPair(mediaId = 2L, tagId = 10L),
            MediaTagPair(mediaId = 3L, tagId = 10L),
            MediaTagPair(mediaId = 4L, tagId = 20L),
        )
        assertEquals(
            listOf(3L, 1L),
            HomeLibraryPolicy.filterFavorites(
                favorites = favorites,
                filter = FavoritesFilter.VIDEO,
                tagId = 10L,
                tagPairs = pairs,
                sortField = MediaSortField.DURATION,
                sortDirection = SortDirection.DESC,
            ).map { it.id },
        )
    }

    @Test
    fun sort_favorites_defaults_to_name_ascending_matching_legacy_order() {
        val favorites = listOf(
            favoriteKey(id = 5L, folderName = "音乐", title = "Track 10"),
            favoriteKey(id = 4L, folderName = "音乐", title = "Track 2"),
            favoriteKey(id = 3L, folderName = "电影", parentPath = "Season2", title = "A"),
            favoriteKey(id = 2L, folderName = "电影", parentPath = "Season1", title = "B"),
            favoriteKey(id = 1L, folderName = "电影", parentPath = "Season1", title = "B"),
        )
        assertEquals(
            listOf(1L, 2L, 3L, 4L, 5L),
            HomeLibraryPolicy.sortFavorites(favorites).map { it.id },
        )
        assertEquals(
            listOf(1L, 2L, 3L, 4L, 5L),
            HomeLibraryPolicy.sortFavorites(
                favorites = favorites,
                sortField = MediaSortField.NAME,
                sortDirection = SortDirection.ASC,
            ).map { it.id },
        )
    }

    @Test
    fun sort_favorites_name_field_uses_natural_order_within_same_location() {
        val favorites = listOf(
            favoriteKey(id = 1L, title = "Ep10"),
            favoriteKey(id = 2L, title = "Ep2"),
            favoriteKey(id = 3L, title = "Ep1"),
        )
        assertEquals(
            listOf(3L, 2L, 1L),
            HomeLibraryPolicy.sortFavorites(
                favorites = favorites,
                sortField = MediaSortField.NAME,
                sortDirection = SortDirection.ASC,
            ).map { it.id },
        )
        assertEquals(
            listOf(1L, 2L, 3L),
            HomeLibraryPolicy.sortFavorites(
                favorites = favorites,
                sortField = MediaSortField.NAME,
                sortDirection = SortDirection.DESC,
            ).map { it.id },
        )
    }

    @Test
    fun sort_favorites_by_added_at_duration_and_size_supports_both_directions() {
        val added = listOf(
            favoriteKey(id = 1L, title = "A", addedAt = 200L),
            favoriteKey(id = 2L, title = "B", addedAt = 100L),
            favoriteKey(id = 3L, title = "C", addedAt = 300L),
        )
        assertEquals(
            listOf(2L, 1L, 3L),
            HomeLibraryPolicy.sortFavorites(added, MediaSortField.ADDED_AT, SortDirection.ASC).map { it.id },
        )
        assertEquals(
            listOf(3L, 1L, 2L),
            HomeLibraryPolicy.sortFavorites(added, MediaSortField.ADDED_AT, SortDirection.DESC).map { it.id },
        )
        val duration = listOf(
            favoriteKey(id = 1L, title = "A", durationMs = 3_000L),
            favoriteKey(id = 2L, title = "B", durationMs = 1_000L),
            favoriteKey(id = 3L, title = "C", durationMs = 2_000L),
        )
        assertEquals(
            listOf(2L, 3L, 1L),
            HomeLibraryPolicy.sortFavorites(duration, MediaSortField.DURATION, SortDirection.ASC).map { it.id },
        )
        assertEquals(
            listOf(1L, 3L, 2L),
            HomeLibraryPolicy.sortFavorites(duration, MediaSortField.DURATION, SortDirection.DESC).map { it.id },
        )
        val size = listOf(
            favoriteKey(id = 1L, title = "A", sizeBytes = 500L),
            favoriteKey(id = 2L, title = "B", sizeBytes = 100L),
            favoriteKey(id = 3L, title = "C", sizeBytes = 900L),
        )
        assertEquals(
            listOf(2L, 1L, 3L),
            HomeLibraryPolicy.sortFavorites(size, MediaSortField.SIZE, SortDirection.ASC).map { it.id },
        )
        assertEquals(
            listOf(3L, 1L, 2L),
            HomeLibraryPolicy.sortFavorites(size, MediaSortField.SIZE, SortDirection.DESC).map { it.id },
        )
    }

    @Test
    fun sort_favorites_by_progress_uses_normalized_ratio() {
        val favorites = listOf(
            favoriteKey(id = 1L, title = "A", durationMs = 100_000L, positionMs = 50_000L),
            favoriteKey(id = 2L, title = "B", durationMs = 10_000L, positionMs = 1_000L),
            favoriteKey(id = 3L, title = "C", durationMs = 1_000L, positionMs = 900L),
            favoriteKey(id = 4L, title = "D", durationMs = 0L, positionMs = 0L),
        )
        assertEquals(
            listOf(4L, 2L, 1L, 3L),
            HomeLibraryPolicy.sortFavorites(favorites, MediaSortField.PROGRESS, SortDirection.ASC).map { it.id },
        )
        assertEquals(
            listOf(3L, 1L, 2L, 4L),
            HomeLibraryPolicy.sortFavorites(favorites, MediaSortField.PROGRESS, SortDirection.DESC).map { it.id },
        )
    }

    @Test
    fun sort_favorites_ties_break_by_name_natural_then_id_in_both_directions() {
        val favorites = listOf(
            favoriteKey(id = 9L, title = "same", durationMs = 500L),
            favoriteKey(id = 3L, title = "same", durationMs = 500L),
            favoriteKey(id = 5L, title = "A", durationMs = 500L),
        )
        assertEquals(
            listOf(5L, 3L, 9L),
            HomeLibraryPolicy.sortFavorites(favorites, MediaSortField.DURATION, SortDirection.ASC).map { it.id },
        )
        assertEquals(
            listOf(5L, 3L, 9L),
            HomeLibraryPolicy.sortFavorites(favorites, MediaSortField.DURATION, SortDirection.DESC).map { it.id },
        )
    }

    @Test
    fun group_favorites_by_location_keeps_group_order_and_sorts_entries_by_field() {
        val favorites = listOf(
            favoriteKey(
                id = 1L,
                folderId = 2L,
                folderName = "音乐",
                parentPath = "Live",
                title = "Slow",
                durationMs = 100L,
            ),
            favoriteKey(
                id = 2L,
                folderId = 2L,
                folderName = "音乐",
                parentPath = "Live",
                title = "Fast",
                durationMs = 300L,
            ),
            favoriteKey(
                id = 3L,
                folderId = 1L,
                folderName = "电影",
                parentPath = "Season2",
                title = "B",
                durationMs = 200L,
            ),
            favoriteKey(
                id = 4L,
                folderId = 1L,
                folderName = "电影",
                parentPath = "Season1",
                title = "A",
                durationMs = 400L,
            ),
        )
        val sorted = HomeLibraryPolicy.filterFavorites(
            favorites = favorites,
            filter = FavoritesFilter.ALL,
            sortField = MediaSortField.DURATION,
            sortDirection = SortDirection.DESC,
        )
        val groups = HomeLibraryPolicy.groupFavoritesByLocation(sorted)
        assertEquals(
            listOf("电影 / Season1", "电影 / Season2", "音乐 / Live"),
            groups.map { it.locationLabel },
        )
        assertEquals(listOf(4L), groups[0].itemIds)
        assertEquals(listOf(3L), groups[1].itemIds)
        assertEquals(listOf(2L, 1L), groups[2].itemIds)
    }

    @Test
    fun empty_favorites_filter_and_sort_returns_empty() {
        assertTrue(
            HomeLibraryPolicy.filterFavorites(
                favorites = emptyList(),
                filter = FavoritesFilter.ALL,
            ).isEmpty(),
        )
        assertTrue(
            HomeLibraryPolicy.sortFavorites(
                favorites = emptyList(),
                sortField = MediaSortField.DURATION,
                sortDirection = SortDirection.DESC,
            ).isEmpty(),
        )
        assertTrue(
            HomeLibraryPolicy.filterFavorites(
                favorites = emptyList(),
                filter = FavoritesFilter.VIDEO,
                tagId = 10L,
                tagPairs = listOf(MediaTagPair(mediaId = 1L, tagId = 10L)),
            ).isEmpty(),
        )
    }

    private fun favoriteKey(
        id: Long,
        folderId: Long = 1L,
        folderName: String = "电影",
        parentPath: String = "",
        relativePath: String = "$id.mp4",
        title: String = "Title $id",
        mediaType: MediaType = MediaType.VIDEO,
        addedAt: Long = 0L,
        durationMs: Long = 0L,
        sizeBytes: Long = 0L,
        positionMs: Long = 0L,
    ): FavoritesKey = FavoritesKey(
        id = id,
        folderId = folderId,
        folderName = folderName,
        parentPath = parentPath,
        relativePath = relativePath,
        title = title,
        mediaType = mediaType,
        addedAt = addedAt,
        durationMs = durationMs,
        sizeBytes = sizeBytes,
        positionMs = positionMs,
    )
}
