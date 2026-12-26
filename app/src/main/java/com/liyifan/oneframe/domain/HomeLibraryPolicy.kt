/*
[INPUT]: 依赖同包的 MediaType、NaturalOrder、NumeralOrder、MediaBrowsePolicy、MediaSortField、SortDirection、MediaSortKey 与 MediaTagPair，仅使用 Kotlin 标准库；依赖同包 UserFacingText/DomainStringKey（及 DomainPluralKey）读取本地化用户文案资源
[OUTPUT]: 导出 HomePlayedKey、HomeFavoriteKey、FavoriteFolderGroup、HomeSection、FavoritesFilter、FavoritesKey、FavoritesStats、FavoriteLocationGroup 与 HomeLibraryPolicy（首页区块顺序与可见性、空态判断、最近播放排序截断、收藏展示标签与按文件夹分组、收藏页类型筛选/标签过滤/统计/字段排序与按位置分组）
[POS]: domain 层的首页与收藏页纯规则。HomeViewModel 用 recentlyPlayedIds 生成最近播放列表，HomeScreen 用 visibleSections 决定区块与空态，收藏卡片用 favoriteMetaLabel 展示去重后的目录与类型；FavoritesViewModel 用 favoritesForTag、filterFavorites、favoritesStats 与 groupFavoritesByLocation 生成收藏页标签与类型叠加筛选、五种字段排序、计数与位置分组；无 Android 依赖，可直接单元测试。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

/** 最近播放排序所需的最小键；与 data 层实体解耦。 */
data class HomePlayedKey(
    val id: Long,
    val lastPlayedAt: Long?,
)

/** 收藏卡片展示所需的最小键；folderName 由调用方从导入文件夹映射。 */
data class HomeFavoriteKey(
    val id: Long,
    val folderId: Long,
    val folderName: String,
    val parentPath: String,
    val mediaType: MediaType,
)

/** 按导入文件夹归并的收藏条目组。 */
data class FavoriteFolderGroup(
    val folderId: Long,
    val folderName: String,
    val itemIds: List<Long>,
)

/** 收藏页筛选维度：全部、视频、音频。 */
enum class FavoritesFilter {
    ALL,
    VIDEO,
    AUDIO,
}

/** 收藏页排序、筛选与分组所需的最小键；folderName 由调用方从导入文件夹映射。 */
data class FavoritesKey(
    val id: Long,
    val folderId: Long,
    val folderName: String,
    val parentPath: String,
    val relativePath: String,
    val title: String,
    val mediaType: MediaType,
    val addedAt: Long = 0L,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val positionMs: Long = 0L,
)

/** 收藏页统计：总数、视频数与音频数。 */
data class FavoritesStats(
    val totalCount: Int,
    val videoCount: Int,
    val audioCount: Int,
)

/** 收藏页按文件夹内位置归并的条目组；同组共享 locationLabel。 */
data class FavoriteLocationGroup(
    val folderId: Long,
    val parentPath: String,
    val locationLabel: String,
    val itemIds: List<Long>,
)

/** 首页自上而下的内容区块。 */
enum class HomeSection {
    CONTINUE_HERO,
    RECENTLY_PLAYED,
    FAVORITES,
    FOLDERS,
}

object HomeLibraryPolicy {
    const val RECENT_PLAYED_LIMIT: Int = 10

    /** 首页区块自上而下的唯一顺序：继续观看、最近播放、我的收藏、已导入文件夹。 */
    val sectionOrder: List<HomeSection> = listOf(
        HomeSection.CONTINUE_HERO,
        HomeSection.RECENTLY_PLAYED,
        HomeSection.FAVORITES,
        HomeSection.FOLDERS,
    )

    /**
     * 最近播放条目 id 列表：过滤未播放条目，按 lastPlayedAt 倒序、id 倒序兜底，
     * 截断到 [limit]；limit 非正时返回空列表。
     */
    fun recentlyPlayedIds(
        items: List<HomePlayedKey>,
        limit: Int = RECENT_PLAYED_LIMIT,
    ): List<Long> {
        if (limit <= 0) return emptyList()
        return items
            .filter { it.lastPlayedAt != null }
            .sortedWith(
                compareByDescending<HomePlayedKey> { it.lastPlayedAt ?: Long.MIN_VALUE }
                    .thenByDescending { it.id },
            )
            .take(limit)
            .map { it.id }
    }

    /** 区块可见性：继续观看需有卡片，最近播放需非空，收藏需非空，文件夹需非空。 */
    fun isSectionVisible(
        section: HomeSection,
        hasContinueCard: Boolean,
        recentlyPlayedCount: Int,
        favoriteCount: Int,
        folderCount: Int,
    ): Boolean = when (section) {
        HomeSection.CONTINUE_HERO -> hasContinueCard
        HomeSection.RECENTLY_PLAYED -> recentlyPlayedCount > 0
        HomeSection.FAVORITES -> favoriteCount > 0
        HomeSection.FOLDERS -> folderCount > 0
    }

    /** 按 [sectionOrder] 返回当前可见区块。 */
    fun visibleSections(
        hasContinueCard: Boolean,
        recentlyPlayedCount: Int,
        favoriteCount: Int,
        folderCount: Int,
    ): List<HomeSection> = sectionOrder.filter { section ->
        isSectionVisible(
            section = section,
            hasContinueCard = hasContinueCard,
            recentlyPlayedCount = recentlyPlayedCount,
            favoriteCount = favoriteCount,
            folderCount = folderCount,
        )
    }

    /** 首页无任何可见区块时进入导入引导空态。 */
    fun isHomeEmpty(
        hasContinueCard: Boolean,
        recentlyPlayedCount: Int,
        favoriteCount: Int,
        folderCount: Int,
    ): Boolean = visibleSections(
        hasContinueCard = hasContinueCard,
        recentlyPlayedCount = recentlyPlayedCount,
        favoriteCount = favoriteCount,
        folderCount = folderCount,
    ).isEmpty()

    /** 收藏卡片所在目录标签：文件夹名优先，拼接相对目录并去掉与文件夹名重复的前缀；两者皆空回退本地化媒体库名。 */
    fun favoriteLocationLabel(folderName: String, parentPath: String): String {
        val folder = folderName.trim()
        val path = parentPath.trim().trim('/', '\\')
        return when {
            folder.isEmpty() && path.isEmpty() -> UserFacingText.string(DomainStringKey.MEDIA_LIBRARY)
            path.isEmpty() -> folder
            folder.isEmpty() -> path
            path.equals(folder, ignoreCase = true) -> folder
            path.startsWith("$folder/", ignoreCase = true) -> "$folder / ${path.substring(folder.length + 1)}"
            else -> "$folder / $path"
        }
    }

    fun favoriteTypeLabel(mediaType: MediaType): String = when (mediaType) {
        MediaType.VIDEO -> UserFacingText.string(DomainStringKey.FAVORITE_TYPE_VIDEO)
        MediaType.AUDIO -> UserFacingText.string(DomainStringKey.FAVORITE_TYPE_AUDIO)
    }

    /** 收藏卡片元信息：所在目录与媒体类型按 home_favorite_meta_format 资源拼接。 */
    fun favoriteMetaLabel(
        folderName: String,
        parentPath: String,
        mediaType: MediaType,
    ): String = UserFacingText.string(
        DomainStringKey.FAVORITE_META_FORMAT,
        favoriteLocationLabel(folderName, parentPath),
        favoriteTypeLabel(mediaType),
    )

    /** 按 folderId 分组，分组按首次出现顺序排列，组内保持输入顺序。 */
    fun groupFavoritesByFolder(favorites: List<HomeFavoriteKey>): List<FavoriteFolderGroup> {
        val itemIdsByFolder = LinkedHashMap<Long, MutableList<Long>>()
        val folderNames = LinkedHashMap<Long, String>()
        favorites.forEach { favorite ->
            itemIdsByFolder.getOrPut(favorite.folderId) { mutableListOf() }.add(favorite.id)
            folderNames.putIfAbsent(favorite.folderId, favorite.folderName)
        }
        return itemIdsByFolder.map { (folderId, itemIds) ->
            FavoriteFolderGroup(
                folderId = folderId,
                folderName = folderNames[folderId].orEmpty(),
                itemIds = itemIds,
            )
        }
    }

    /** 收藏项是否匹配筛选维度。 */
    fun favoriteMatchesFilter(mediaType: MediaType, filter: FavoritesFilter): Boolean = when (filter) {
        FavoritesFilter.ALL -> true
        FavoritesFilter.VIDEO -> mediaType == MediaType.VIDEO
        FavoritesFilter.AUDIO -> mediaType == MediaType.AUDIO
    }

    /** 收藏计数不受筛选影响。 */
    fun favoritesStats(favorites: List<FavoritesKey>): FavoritesStats = FavoritesStats(
        totalCount = favorites.size,
        videoCount = favorites.count { it.mediaType == MediaType.VIDEO },
        audioCount = favorites.count { it.mediaType == MediaType.AUDIO },
    )

    /** 标签筛选允许的媒体 id 集合；tagId 为 null 返回 null 表示不按标签筛选。 */
    fun favoritesForTag(pairs: List<MediaTagPair>, tagId: Long?): Set<Long>? = MediaBrowsePolicy.mediaIdsForTag(tagId, pairs)

    /**
     * 收藏稳定排序：先按文件夹名自然序、再按 parentPath 自然序固定位置分组顺序；
     * 组内复用 [MediaBrowsePolicy.compareMedia] 按 [sortField] 与 [sortDirection] 比较，
     * 名称字段以标题比较，主键相等时按标题自然序与 id 升序兜底。
     * 默认名称升序与旧版按文件夹、目录、标题、id 的顺序一致。
     */
    fun sortFavorites(
        favorites: List<FavoritesKey>,
        sortField: MediaSortField = MediaSortField.NAME,
        sortDirection: SortDirection = SortDirection.ASC,
    ): List<FavoritesKey> = favorites.sortedWith { first, second ->
        val groupComparator = if (sortField == MediaSortField.NATURAL_DIGITS) NumeralOrder else NaturalOrder
        var result = groupComparator.compare(first.folderName, second.folderName)
        if (result != 0) return@sortedWith result
        result = groupComparator.compare(first.parentPath, second.parentPath)
        if (result != 0) return@sortedWith result
        MediaBrowsePolicy.compareMedia(
            first = first.toSortKey(),
            second = second.toSortKey(),
            field = sortField,
            direction = sortDirection,
        )
    }

    /**
     * 先按类型筛选并与标签过滤叠加（tagId 为 null 时忽略 tagPairs），
     * 再按 [sortFavorites] 与排序字段、方向稳定排序。
     */
    fun filterFavorites(
        favorites: List<FavoritesKey>,
        filter: FavoritesFilter,
        tagId: Long? = null,
        tagPairs: List<MediaTagPair> = emptyList(),
        sortField: MediaSortField = MediaSortField.NAME,
        sortDirection: SortDirection = SortDirection.ASC,
    ): List<FavoritesKey> {
        val allowedMediaIds = favoritesForTag(tagPairs, tagId)
        return sortFavorites(
            favorites = favorites.filter { favorite ->
                favoriteMatchesFilter(favorite.mediaType, filter) &&
                    MediaBrowsePolicy.matchesTag(favorite.id, allowedMediaIds)
            },
            sortField = sortField,
            sortDirection = sortDirection,
        )
    }

    private fun FavoritesKey.toSortKey(): MediaSortKey = MediaSortKey(
        id = id,
        fileName = title,
        addedAt = addedAt,
        durationMs = durationMs,
        sizeBytes = sizeBytes,
        positionMs = positionMs,
    )

    /** 按 folderId 与 parentPath 归并位置分组，组与组内保持输入顺序。 */
    fun groupFavoritesByLocation(
        favorites: List<FavoritesKey>,
    ): List<FavoriteLocationGroup> {
        val groupKeyToIds = LinkedHashMap<Pair<Long, String>, MutableList<Long>>()
        val labels = LinkedHashMap<Pair<Long, String>, String>()
        favorites.forEach { favorite ->
            val key = favorite.folderId to favorite.parentPath
            groupKeyToIds.getOrPut(key) { mutableListOf() }.add(favorite.id)
            labels.putIfAbsent(
                key,
                favoriteLocationLabel(favorite.folderName, favorite.parentPath),
            )
        }
        return groupKeyToIds.map { (key, itemIds) ->
            FavoriteLocationGroup(
                folderId = key.first,
                parentPath = key.second,
                locationLabel = labels[key].orEmpty(),
                itemIds = itemIds,
            )
        }
    }
}
