/*
[INPUT]: 仅依赖 Kotlin 标准库（不依赖 Android）；资源名指向 res/values 与 res/values-en 的中英对称字符串键
[OUTPUT]: 导出 DomainStringKey、DomainPluralKey、UserFacingStrings 接口与 UserFacingText 注入点（install/resetForTest/string/plural）
[POS]: domain 层的用户可见文案注入点。规则代码只声明语义键与占位参数，不持有任何中文或英文文案；data.AndroidUserFacingStrings 在进程启动时注入按当前应用语言解析资源字符串的实现，JVM 单测注入测试实现。未注入时返回键名占位以暴露接线缺失。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

/** 领域层字符串资源键：resourceName 与 res/values 和 res/values-en 的 <string name> 一致。 */
enum class DomainStringKey(val resourceName: String) {
    FONT_SIZE_SMALL("settings_font_size_small"),
    FONT_SIZE_STANDARD("settings_font_size_standard"),
    FONT_SIZE_LARGE("settings_font_size_large"),
    FONT_SIZE_XLARGE("settings_font_size_xlarge"),
    ORIENTATION_AUTO("settings_orientation_auto"),
    ORIENTATION_LANDSCAPE("settings_orientation_landscape"),
    ORIENTATION_PORTRAIT("settings_orientation_portrait"),

    BACKUP_EMPTY("settings_backup_error_empty"),
    BACKUP_FILE_TOO_LARGE_FORMAT("settings_backup_error_file_too_large_format"),
    BACKUP_INVALID_JSON("settings_backup_detail_invalid_json"),
    BACKUP_FIELD_TYPE_ERROR_FORMAT("settings_backup_detail_field_type_format"),
    BACKUP_IS_LIBRARY_BACKUP("settings_backup_detail_is_library_backup"),
    BACKUP_UNSUPPORTED_SETTINGS_VERSION_FORMAT("settings_backup_detail_unsupported_version_format"),
    BACKUP_NOT_SETTINGS("settings_backup_detail_not_settings_backup"),
    BACKUP_INVALID_JSON_ROOT("library_backup_detail_invalid_json_root"),
    BACKUP_UNSUPPORTED_LIBRARY_VERSION_FORMAT("library_backup_detail_unsupported_version_format"),
    BACKUP_MISSING_ITEMS("library_backup_detail_missing_items"),
    BACKUP_FIELD_VALUE_INVALID_FORMAT("library_backup_detail_field_value_invalid_format"),
    BACKUP_ENTRY_NOT_OBJECT_FORMAT("library_backup_detail_entry_not_object_format"),
    BACKUP_ENTRY_MISSING_URI_FORMAT("library_backup_detail_entry_missing_uri_format"),
    BACKUP_ENTRY_EMPTY_URI_FORMAT("library_backup_detail_entry_empty_uri_format"),
    BACKUP_ENTRY_INVALID("library_backup_detail_entry_invalid"),

    EQ_PRESET_FLAT("player_eq_preset_flat"),
    EQ_PRESET_ROCK("player_eq_preset_rock"),
    EQ_PRESET_POP("player_eq_preset_pop"),
    EQ_PRESET_CLASSICAL("player_eq_preset_classical"),
    EQ_PRESET_BASS_BOOST("player_eq_preset_bass_boost"),
    EQ_PRESET_CUSTOM("player_eq_preset_custom"),

    UNTITLED_MEDIA("media_fallback_untitled"),
    SHARED_MEDIA("media_fallback_shared"),
    NETWORK_MEDIA("media_fallback_network"),
    UNTITLED_FOLDER("settings_stats_unnamed_folder"),
    INTERNAL_STORAGE("home_internal_storage"),
    MEDIA_LIBRARY("home_favorite_location_library"),
    ROOT_LOCATION("search_location_root"),
    UNKNOWN("player_media_info_unknown"),
    UNKNOWN_DURATION("player_time_unknown"),

    FOLDER_MISSING("home_rename_folder_missing"),
    FOLDER_RENAME_FAILED("home_rename_failed"),
    FOLDER_ALIAS_ERROR_EMPTY("folder_alias_error_empty"),
    FOLDER_ALIAS_ERROR_TOO_LONG_FORMAT("folder_alias_error_too_long"),
    FOLDER_ALIAS_ERROR_INVALID("folder_alias_error_invalid"),
    FOLDER_RENAMED_FORMAT("home_rename_success_format"),
    TITLE_ERROR_EMPTY("folder_rename_title_error_empty"),
    TITLE_ERROR_TOO_LONG_FORMAT("folder_rename_title_error_too_long"),
    TITLE_ERROR_INVALID("folder_rename_title_error_invalid"),
    TITLE_MEDIA_MISSING("folder_rename_title_error_media_missing"),
    TITLE_RENAME_FAILED("folder_rename_title_error_failed"),
    TITLE_RENAMED("folder_title_renamed"),

    UNWATCHED("folder_list_meta_unwatched"),
    ADDED_UNKNOWN("folder_list_meta_added_unknown"),
    ADDED_FORMAT("folder_list_meta_added_format"),
    SIZE_FORMAT("folder_list_meta_size_format"),
    PROGRESS_COMPLETE("folder_list_meta_watched"),
    PROGRESS_FORMAT("folder_list_meta_progress_format"),

    RESCAN_UP_TO_DATE("home_rescan_up_to_date"),
    RESCAN_NO_MEDIA("home_rescan_no_media"),
    RESCAN_FOLDER_MISSING("home_rescan_folder_missing"),
    RESCAN_FAILED("home_rescan_failed"),

    HISTORY_UNKNOWN_DATE("history_date_unknown"),
    HISTORY_TODAY("history_date_today"),
    HISTORY_YESTERDAY("history_date_yesterday"),
    HISTORY_MONTH_DAY_FORMAT("history_date_month_day_format"),
    HISTORY_FULL_DATE_FORMAT("history_date_full_date_format"),

    FAVORITE_TYPE_VIDEO("home_favorite_type_video"),
    FAVORITE_TYPE_AUDIO("home_favorite_type_audio"),
    FAVORITE_META_FORMAT("home_favorite_meta_format"),

    IMPORT_MARKER_EXACT("import_marker_imported"),
    IMPORT_MARKER_ANCESTOR("import_marker_ancestor_imported"),

    PLAYLIST_FILE_STEM("playlist_fallback_file_stem"),
    CAPTURE_FALLBACK_TITLE("player_capture_fallback_title"),

    SHARE_CHOOSER_TITLE("player_share_media_file"),
    OPEN_CHOOSER_TITLE("player_open_externally"),
    SHARE_FILE_SUBJECT_FORMAT("player_share_file_subject"),
    SHARE_POSITION_CHOOSER_TITLE("player_share_position"),
    SHARE_POSITION_BODY_FORMAT("player_share_position_body"),
    SHARE_POSITION_BODY_NO_LOCATION_FORMAT("player_share_position_body_no_location"),
    SHARE_POSITION_SUBJECT_FORMAT("player_share_position_subject"),

    DURATION_HOURS_FORMAT("player_duration_hours"),
    DURATION_MINUTES_FORMAT("player_duration_minutes"),
    DURATION_SECONDS_FORMAT("player_duration_seconds"),
    MEDIA_INFO_SEPARATOR("player_media_info_separator"),

    NETWORK_ERROR_EMPTY("home_network_error_empty"),
    NETWORK_ERROR_TOO_LONG("home_network_error_too_long"),
    NETWORK_ERROR_INVALID_FORMAT("home_network_error_invalid_format"),
    NETWORK_ERROR_INSECURE_SCHEME("home_network_error_insecure_scheme"),
    NETWORK_ERROR_UNSUPPORTED_SCHEME("home_network_error_unsupported_scheme"),
    NETWORK_ERROR_MISSING_HOST("home_network_error_missing_host"),

    PLAYBACK_ERROR_FILE_UNAVAILABLE("player_error_file_unavailable"),
    PLAYBACK_ERROR_UNSUPPORTED_FORMAT("player_error_unsupported_format"),
    PLAYBACK_ERROR_NETWORK_CONNECTION("player_error_network_connection"),
    PLAYBACK_ERROR_NETWORK_TIMEOUT("player_error_network_timeout"),
    PLAYBACK_ERROR_NETWORK_HTTP("player_error_network_http"),
    PLAYBACK_ERROR_READ_FAILED("player_error_read_failed"),
    PLAYBACK_ERROR_UNKNOWN("player_error_unknown"),

    REPEAT_OFF("player_repeat_off"),
    REPEAT_ALL("player_repeat_all"),
    REPEAT_ONE("player_repeat_one"),

    SUBTITLES_OFF("player_subtitles_off"),
    FOLLOW_DEFAULT("settings_language_follow_default"),
    LANGUAGE_ZH("player_language_zh"),
    LANGUAGE_YUE("player_language_yue"),
    LANGUAGE_EN("player_language_en"),
    LANGUAGE_JA("player_language_ja"),
    LANGUAGE_KO("player_language_ko"),
    LANGUAGE_FR("player_language_fr"),
    LANGUAGE_DE("player_language_de"),
    LANGUAGE_ES("player_language_es"),
    LANGUAGE_PT("player_language_pt"),
    LANGUAGE_RU("player_language_ru"),
    LANGUAGE_IT("player_language_it"),
    LANGUAGE_AR("player_language_ar"),
    LANGUAGE_TH("player_language_th"),
    LANGUAGE_VI("player_language_vi"),
    LANGUAGE_ID("player_language_id"),
    LANGUAGE_MS("player_language_ms"),
    LANGUAGE_HI("player_language_hi"),
    LANGUAGE_TR("player_language_tr"),
    LANGUAGE_NL("player_language_nl"),
    LANGUAGE_PL("player_language_pl"),
    LANGUAGE_SV("player_language_sv"),
    LANGUAGE_UK("player_language_uk"),
    TRACK_AUDIO_FORMAT("player_track_audio_format"),
    TRACK_SUBTITLE_FORMAT("player_track_subtitle_format"),
    TRACK_DUPLICATE_FORMAT("player_track_duplicate_format"),
    TRACK_FORCED_FLAG("player_track_forced_flag"),
    TRACK_DEFAULT_FLAG("player_track_default_flag"),
    CHANNEL_MONO("player_channel_mono"),
    CHANNEL_STEREO("player_channel_stereo"),
    CHANNEL_SURROUND_5_1("player_channel_surround_5_1"),
    CHANNEL_SURROUND_7_1("player_channel_surround_7_1"),

    EXTERNAL_SUBTITLE_FALLBACK("player_external_subtitle_fallback"),

    SUBTITLE_SIZE_SMALL("settings_subtitle_size_small"),
    SUBTITLE_SIZE_STANDARD("settings_subtitle_size_standard"),
    SUBTITLE_SIZE_LARGE("settings_subtitle_size_large"),
    SUBTITLE_SIZE_XLARGE("settings_subtitle_size_xlarge"),
    SUBTITLE_POSITION_LOW("settings_subtitle_position_low"),
    SUBTITLE_POSITION_STANDARD("settings_subtitle_position_standard"),
    SUBTITLE_POSITION_HIGH("settings_subtitle_position_high"),
    SUBTITLE_COLOR_WHITE("settings_subtitle_color_white"),
    SUBTITLE_COLOR_YELLOW("settings_subtitle_color_yellow"),
    SUBTITLE_COLOR_AMBER("settings_subtitle_color_amber"),
    SUBTITLE_COLOR_GREEN("settings_subtitle_color_green"),
    SUBTITLE_BACKGROUND_NONE("settings_subtitle_background_none"),
    SUBTITLE_BACKGROUND_OUTLINE("settings_subtitle_background_outline"),
    SUBTITLE_BACKGROUND_SEMI("settings_subtitle_background_semi"),
    SUBTITLE_BACKGROUND_SOLID("settings_subtitle_background_solid"),

    TAG_NAME_ERROR_EMPTY("tags_error_name_empty"),
    TAG_NAME_ERROR_TOO_LONG_FORMAT("tags_error_name_too_long"),
    TAG_NAME_ERROR_INVALID("tags_error_name_invalid"),
    TAG_MERGE_ERROR_SAME("tags_error_merge_same"),
    TAG_MERGE_ERROR_SOURCE_MISSING("tags_error_merge_source_missing"),
    TAG_MERGE_ERROR_TARGET_MISSING("tags_error_merge_target_missing"),
    TAG_MERGE_DESCRIPTION_FORMAT("tags_merge_description_format"),

    TILE_PLAY("tile_state_play"),
    TILE_PAUSE("tile_state_pause"),
    TILE_OPEN_APP("tile_state_open_app"),

    WIDGET_UNKNOWN_TITLE("widget_unknown_title"),
    WIDGET_UNKNOWN_DURATION("widget_unknown_duration"),
    WIDGET_EMPTY_TITLE("widget_continue_watching_empty_title"),
    WIDGET_EMPTY_SUBTITLE("widget_continue_watching_empty_subtitle"),
    WIDGET_PROGRESS_FORMAT("widget_progress_format"),
    WIDGET_UPDATED_JUST_NOW("widget_updated_just_now"),
    WIDGET_UPDATED_MINUTES_FORMAT("widget_updated_minutes_ago"),
    WIDGET_UPDATED_HOURS_FORMAT("widget_updated_hours_ago"),
    WIDGET_UPDATED_DAYS_FORMAT("widget_updated_days_ago"),
}

/** 领域层复数资源键：quantity 用于选择英文单复数形态，args 传入格式化参数。 */
enum class DomainPluralKey(val resourceName: String) {
    CHANNEL_COUNT("player_channel_count"),
    HOME_RESCAN_RESULT("home_rescan_result_format"),
}

/** 面向用户的领域文案提供者；Android 实现按当前应用语言读取资源，测试实现可按用例固定语言。 */
interface UserFacingStrings {
    /** 返回已按当前语言与 args 格式化的字符串。 */
    fun string(key: DomainStringKey, vararg args: Any): String

    /** 返回按当前语言与 quantity 选择形态并格式化的复数文案。 */
    fun plural(key: DomainPluralKey, quantity: Int, vararg args: Any): String
}

/** 全局轻量注入点；只保存常量引用，不依赖 Android，可由 data 层或测试安全替换。 */
object UserFacingText {
    private val UNINSTALLED = object : UserFacingStrings {
        override fun string(key: DomainStringKey, vararg args: Any): String = placeholder(key.name, args)

        override fun plural(key: DomainPluralKey, quantity: Int, vararg args: Any): String = placeholder("${key.name}[$quantity]", args)

        private fun placeholder(name: String, args: Array<out Any>): String = if (args.isEmpty()) name else "$name(${args.joinToString(",")})"
    }

    @Volatile
    private var provider: UserFacingStrings = UNINSTALLED

    /** 安装当前语言的文案提供者；data 层在语言存储首次读取时注入 Android 资源实现。 */
    fun install(provider: UserFacingStrings) {
        this.provider = provider
    }

    /** 测试结束恢复未注入状态，避免跨用例污染。 */
    fun resetForTest() {
        provider = UNINSTALLED
    }

    fun string(key: DomainStringKey, vararg args: Any): String = provider.string(key, *args)

    fun plural(key: DomainPluralKey, quantity: Int, vararg args: Any): String = provider.plural(key, quantity, *args)
}
