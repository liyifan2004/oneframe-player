/*
[INPUT]: 依赖 android.content.Context、androidx.annotation.StringRes 与 PluralsRes、R.string 与 R.plurals 资源、util.withAppLocale() 与 domain（UserFacingStrings、UserFacingText、DomainStringKey、DomainPluralKey）
[OUTPUT]: 导出 AndroidUserFacingStrings.ensureInstalled(context)：把按当前应用语言读取字符串资源的 ContextUserFacingStrings 注入 domain.UserFacingText，重复调用幂等；string/plural 每次调用经 withAppLocale() 读取最新应用语言
[POS]: data 层的领域文案注入实现与资源映射唯一入口。AppLanguageStore.current 在进程首次读取当前语言时调用 ensureInstalled，使 domain 纯规则文案随当前语言资源解析；键到资源 id 映射与 domain 键 resourceName 一致并由 i18n 门禁校验。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.DomainPluralKey
import com.liyifan.oneframe.domain.DomainStringKey
import com.liyifan.oneframe.domain.UserFacingStrings
import com.liyifan.oneframe.domain.UserFacingText
import com.liyifan.oneframe.util.withAppLocale

/** 领域文案的 Android 资源实现；每次解析都经 withAppLocale() 取得当前应用语言资源。 */
private class ContextUserFacingStrings(
    private val context: Context,
) : UserFacingStrings {
    override fun string(key: DomainStringKey, vararg args: Any): String {
        val localizedContext = context.withAppLocale()
        val resourceId = stringResourceId(key)
        return if (args.isEmpty()) {
            localizedContext.getString(resourceId)
        } else {
            localizedContext.getString(resourceId, *args)
        }
    }

    override fun plural(key: DomainPluralKey, quantity: Int, vararg args: Any): String {
        val localizedContext = context.withAppLocale()
        val resourceId = pluralResourceId(key)
        return localizedContext.resources.getQuantityString(resourceId, quantity, *args)
    }
}

/** 进程级注入入口：AppLanguageStore.current 首次以基础 Context 调用时注册资源实现。 */
object AndroidUserFacingStrings {
    private val lock = Any()

    @Volatile
    private var installedContext: Context? = null

    /** 幂等注入 Android 资源实现；仅保存首个 Context 引用，不在注入时读取资源或语言。 */
    fun ensureInstalled(context: Context) {
        if (installedContext != null) return
        synchronized(lock) {
            if (installedContext != null) return
            installedContext = context
            UserFacingText.install(ContextUserFacingStrings(context))
        }
    }

    /** 测试隔离：清空已注入 Context 并恢复 domain 未注入状态。 */
    internal fun resetForTest() {
        synchronized(lock) {
            installedContext = null
            UserFacingText.resetForTest()
        }
    }
}

@StringRes
private fun stringResourceId(key: DomainStringKey): Int = when (key) {
    DomainStringKey.FONT_SIZE_SMALL -> R.string.settings_font_size_small
    DomainStringKey.FONT_SIZE_STANDARD -> R.string.settings_font_size_standard
    DomainStringKey.FONT_SIZE_LARGE -> R.string.settings_font_size_large
    DomainStringKey.FONT_SIZE_XLARGE -> R.string.settings_font_size_xlarge
    DomainStringKey.ORIENTATION_AUTO -> R.string.settings_orientation_auto
    DomainStringKey.ORIENTATION_LANDSCAPE -> R.string.settings_orientation_landscape
    DomainStringKey.ORIENTATION_PORTRAIT -> R.string.settings_orientation_portrait
    DomainStringKey.BACKUP_EMPTY -> R.string.settings_backup_error_empty
    DomainStringKey.BACKUP_FILE_TOO_LARGE_FORMAT -> R.string.settings_backup_error_file_too_large_format
    DomainStringKey.BACKUP_INVALID_JSON -> R.string.settings_backup_detail_invalid_json
    DomainStringKey.BACKUP_FIELD_TYPE_ERROR_FORMAT -> R.string.settings_backup_detail_field_type_format
    DomainStringKey.BACKUP_IS_LIBRARY_BACKUP -> R.string.settings_backup_detail_is_library_backup
    DomainStringKey.BACKUP_UNSUPPORTED_SETTINGS_VERSION_FORMAT -> R.string.settings_backup_detail_unsupported_version_format
    DomainStringKey.BACKUP_NOT_SETTINGS -> R.string.settings_backup_detail_not_settings_backup
    DomainStringKey.BACKUP_INVALID_JSON_ROOT -> R.string.library_backup_detail_invalid_json_root
    DomainStringKey.BACKUP_UNSUPPORTED_LIBRARY_VERSION_FORMAT -> R.string.library_backup_detail_unsupported_version_format
    DomainStringKey.BACKUP_MISSING_ITEMS -> R.string.library_backup_detail_missing_items
    DomainStringKey.BACKUP_FIELD_VALUE_INVALID_FORMAT -> R.string.library_backup_detail_field_value_invalid_format
    DomainStringKey.BACKUP_ENTRY_NOT_OBJECT_FORMAT -> R.string.library_backup_detail_entry_not_object_format
    DomainStringKey.BACKUP_ENTRY_MISSING_URI_FORMAT -> R.string.library_backup_detail_entry_missing_uri_format
    DomainStringKey.BACKUP_ENTRY_EMPTY_URI_FORMAT -> R.string.library_backup_detail_entry_empty_uri_format
    DomainStringKey.BACKUP_ENTRY_INVALID -> R.string.library_backup_detail_entry_invalid
    DomainStringKey.EQ_PRESET_FLAT -> R.string.player_eq_preset_flat
    DomainStringKey.EQ_PRESET_ROCK -> R.string.player_eq_preset_rock
    DomainStringKey.EQ_PRESET_POP -> R.string.player_eq_preset_pop
    DomainStringKey.EQ_PRESET_CLASSICAL -> R.string.player_eq_preset_classical
    DomainStringKey.EQ_PRESET_BASS_BOOST -> R.string.player_eq_preset_bass_boost
    DomainStringKey.EQ_PRESET_CUSTOM -> R.string.player_eq_preset_custom
    DomainStringKey.UNTITLED_MEDIA -> R.string.media_fallback_untitled
    DomainStringKey.SHARED_MEDIA -> R.string.media_fallback_shared
    DomainStringKey.NETWORK_MEDIA -> R.string.media_fallback_network
    DomainStringKey.UNTITLED_FOLDER -> R.string.settings_stats_unnamed_folder
    DomainStringKey.INTERNAL_STORAGE -> R.string.home_internal_storage
    DomainStringKey.MEDIA_LIBRARY -> R.string.home_favorite_location_library
    DomainStringKey.ROOT_LOCATION -> R.string.search_location_root
    DomainStringKey.UNKNOWN -> R.string.player_media_info_unknown
    DomainStringKey.UNKNOWN_DURATION -> R.string.player_time_unknown
    DomainStringKey.FOLDER_MISSING -> R.string.home_rename_folder_missing
    DomainStringKey.FOLDER_RENAME_FAILED -> R.string.home_rename_failed
    DomainStringKey.FOLDER_ALIAS_ERROR_EMPTY -> R.string.folder_alias_error_empty
    DomainStringKey.FOLDER_ALIAS_ERROR_TOO_LONG_FORMAT -> R.string.folder_alias_error_too_long
    DomainStringKey.FOLDER_ALIAS_ERROR_INVALID -> R.string.folder_alias_error_invalid
    DomainStringKey.FOLDER_RENAMED_FORMAT -> R.string.home_rename_success_format
    DomainStringKey.TITLE_ERROR_EMPTY -> R.string.folder_rename_title_error_empty
    DomainStringKey.TITLE_ERROR_TOO_LONG_FORMAT -> R.string.folder_rename_title_error_too_long
    DomainStringKey.TITLE_ERROR_INVALID -> R.string.folder_rename_title_error_invalid
    DomainStringKey.TITLE_MEDIA_MISSING -> R.string.folder_rename_title_error_media_missing
    DomainStringKey.TITLE_RENAME_FAILED -> R.string.folder_rename_title_error_failed
    DomainStringKey.TITLE_RENAMED -> R.string.folder_title_renamed
    DomainStringKey.UNWATCHED -> R.string.folder_list_meta_unwatched
    DomainStringKey.ADDED_UNKNOWN -> R.string.folder_list_meta_added_unknown
    DomainStringKey.ADDED_FORMAT -> R.string.folder_list_meta_added_format
    DomainStringKey.SIZE_FORMAT -> R.string.folder_list_meta_size_format
    DomainStringKey.PROGRESS_COMPLETE -> R.string.folder_list_meta_watched
    DomainStringKey.PROGRESS_FORMAT -> R.string.folder_list_meta_progress_format
    DomainStringKey.RESCAN_UP_TO_DATE -> R.string.home_rescan_up_to_date
    DomainStringKey.RESCAN_NO_MEDIA -> R.string.home_rescan_no_media
    DomainStringKey.RESCAN_FOLDER_MISSING -> R.string.home_rescan_folder_missing
    DomainStringKey.RESCAN_FAILED -> R.string.home_rescan_failed
    DomainStringKey.HISTORY_UNKNOWN_DATE -> R.string.history_date_unknown
    DomainStringKey.HISTORY_TODAY -> R.string.history_date_today
    DomainStringKey.HISTORY_YESTERDAY -> R.string.history_date_yesterday
    DomainStringKey.HISTORY_MONTH_DAY_FORMAT -> R.string.history_date_month_day_format
    DomainStringKey.HISTORY_FULL_DATE_FORMAT -> R.string.history_date_full_date_format
    DomainStringKey.FAVORITE_TYPE_VIDEO -> R.string.home_favorite_type_video
    DomainStringKey.FAVORITE_TYPE_AUDIO -> R.string.home_favorite_type_audio
    DomainStringKey.FAVORITE_META_FORMAT -> R.string.home_favorite_meta_format
    DomainStringKey.IMPORT_MARKER_EXACT -> R.string.import_marker_imported
    DomainStringKey.IMPORT_MARKER_ANCESTOR -> R.string.import_marker_ancestor_imported
    DomainStringKey.PLAYLIST_FILE_STEM -> R.string.playlist_fallback_file_stem
    DomainStringKey.CAPTURE_FALLBACK_TITLE -> R.string.player_capture_fallback_title
    DomainStringKey.SHARE_CHOOSER_TITLE -> R.string.player_share_media_file
    DomainStringKey.OPEN_CHOOSER_TITLE -> R.string.player_open_externally
    DomainStringKey.SHARE_FILE_SUBJECT_FORMAT -> R.string.player_share_file_subject
    DomainStringKey.SHARE_POSITION_CHOOSER_TITLE -> R.string.player_share_position
    DomainStringKey.SHARE_POSITION_BODY_FORMAT -> R.string.player_share_position_body
    DomainStringKey.SHARE_POSITION_BODY_NO_LOCATION_FORMAT -> R.string.player_share_position_body_no_location
    DomainStringKey.SHARE_POSITION_SUBJECT_FORMAT -> R.string.player_share_position_subject
    DomainStringKey.DURATION_HOURS_FORMAT -> R.string.player_duration_hours
    DomainStringKey.DURATION_MINUTES_FORMAT -> R.string.player_duration_minutes
    DomainStringKey.DURATION_SECONDS_FORMAT -> R.string.player_duration_seconds
    DomainStringKey.MEDIA_INFO_SEPARATOR -> R.string.player_media_info_separator
    DomainStringKey.NETWORK_ERROR_EMPTY -> R.string.home_network_error_empty
    DomainStringKey.NETWORK_ERROR_TOO_LONG -> R.string.home_network_error_too_long
    DomainStringKey.NETWORK_ERROR_INVALID_FORMAT -> R.string.home_network_error_invalid_format
    DomainStringKey.NETWORK_ERROR_INSECURE_SCHEME -> R.string.home_network_error_insecure_scheme
    DomainStringKey.NETWORK_ERROR_UNSUPPORTED_SCHEME -> R.string.home_network_error_unsupported_scheme
    DomainStringKey.NETWORK_ERROR_MISSING_HOST -> R.string.home_network_error_missing_host
    DomainStringKey.PLAYBACK_ERROR_FILE_UNAVAILABLE -> R.string.player_error_file_unavailable
    DomainStringKey.PLAYBACK_ERROR_UNSUPPORTED_FORMAT -> R.string.player_error_unsupported_format
    DomainStringKey.PLAYBACK_ERROR_NETWORK_CONNECTION -> R.string.player_error_network_connection
    DomainStringKey.PLAYBACK_ERROR_NETWORK_TIMEOUT -> R.string.player_error_network_timeout
    DomainStringKey.PLAYBACK_ERROR_NETWORK_HTTP -> R.string.player_error_network_http
    DomainStringKey.PLAYBACK_ERROR_READ_FAILED -> R.string.player_error_read_failed
    DomainStringKey.PLAYBACK_ERROR_UNKNOWN -> R.string.player_error_unknown
    DomainStringKey.REPEAT_OFF -> R.string.player_repeat_off
    DomainStringKey.REPEAT_ALL -> R.string.player_repeat_all
    DomainStringKey.REPEAT_ONE -> R.string.player_repeat_one
    DomainStringKey.SUBTITLES_OFF -> R.string.player_subtitles_off
    DomainStringKey.FOLLOW_DEFAULT -> R.string.settings_language_follow_default
    DomainStringKey.LANGUAGE_ZH -> R.string.player_language_zh
    DomainStringKey.LANGUAGE_YUE -> R.string.player_language_yue
    DomainStringKey.LANGUAGE_EN -> R.string.player_language_en
    DomainStringKey.LANGUAGE_JA -> R.string.player_language_ja
    DomainStringKey.LANGUAGE_KO -> R.string.player_language_ko
    DomainStringKey.LANGUAGE_FR -> R.string.player_language_fr
    DomainStringKey.LANGUAGE_DE -> R.string.player_language_de
    DomainStringKey.LANGUAGE_ES -> R.string.player_language_es
    DomainStringKey.LANGUAGE_PT -> R.string.player_language_pt
    DomainStringKey.LANGUAGE_RU -> R.string.player_language_ru
    DomainStringKey.LANGUAGE_IT -> R.string.player_language_it
    DomainStringKey.LANGUAGE_AR -> R.string.player_language_ar
    DomainStringKey.LANGUAGE_TH -> R.string.player_language_th
    DomainStringKey.LANGUAGE_VI -> R.string.player_language_vi
    DomainStringKey.LANGUAGE_ID -> R.string.player_language_id
    DomainStringKey.LANGUAGE_MS -> R.string.player_language_ms
    DomainStringKey.LANGUAGE_HI -> R.string.player_language_hi
    DomainStringKey.LANGUAGE_TR -> R.string.player_language_tr
    DomainStringKey.LANGUAGE_NL -> R.string.player_language_nl
    DomainStringKey.LANGUAGE_PL -> R.string.player_language_pl
    DomainStringKey.LANGUAGE_SV -> R.string.player_language_sv
    DomainStringKey.LANGUAGE_UK -> R.string.player_language_uk
    DomainStringKey.TRACK_AUDIO_FORMAT -> R.string.player_track_audio_format
    DomainStringKey.TRACK_SUBTITLE_FORMAT -> R.string.player_track_subtitle_format
    DomainStringKey.TRACK_DUPLICATE_FORMAT -> R.string.player_track_duplicate_format
    DomainStringKey.TRACK_FORCED_FLAG -> R.string.player_track_forced_flag
    DomainStringKey.TRACK_DEFAULT_FLAG -> R.string.player_track_default_flag
    DomainStringKey.CHANNEL_MONO -> R.string.player_channel_mono
    DomainStringKey.CHANNEL_STEREO -> R.string.player_channel_stereo
    DomainStringKey.CHANNEL_SURROUND_5_1 -> R.string.player_channel_surround_5_1
    DomainStringKey.CHANNEL_SURROUND_7_1 -> R.string.player_channel_surround_7_1
    DomainStringKey.EXTERNAL_SUBTITLE_FALLBACK -> R.string.player_external_subtitle_fallback
    DomainStringKey.SUBTITLE_SIZE_SMALL -> R.string.settings_subtitle_size_small
    DomainStringKey.SUBTITLE_SIZE_STANDARD -> R.string.settings_subtitle_size_standard
    DomainStringKey.SUBTITLE_SIZE_LARGE -> R.string.settings_subtitle_size_large
    DomainStringKey.SUBTITLE_SIZE_XLARGE -> R.string.settings_subtitle_size_xlarge
    DomainStringKey.SUBTITLE_POSITION_LOW -> R.string.settings_subtitle_position_low
    DomainStringKey.SUBTITLE_POSITION_STANDARD -> R.string.settings_subtitle_position_standard
    DomainStringKey.SUBTITLE_POSITION_HIGH -> R.string.settings_subtitle_position_high
    DomainStringKey.SUBTITLE_COLOR_WHITE -> R.string.settings_subtitle_color_white
    DomainStringKey.SUBTITLE_COLOR_YELLOW -> R.string.settings_subtitle_color_yellow
    DomainStringKey.SUBTITLE_COLOR_AMBER -> R.string.settings_subtitle_color_amber
    DomainStringKey.SUBTITLE_COLOR_GREEN -> R.string.settings_subtitle_color_green
    DomainStringKey.SUBTITLE_BACKGROUND_NONE -> R.string.settings_subtitle_background_none
    DomainStringKey.SUBTITLE_BACKGROUND_OUTLINE -> R.string.settings_subtitle_background_outline
    DomainStringKey.SUBTITLE_BACKGROUND_SEMI -> R.string.settings_subtitle_background_semi
    DomainStringKey.SUBTITLE_BACKGROUND_SOLID -> R.string.settings_subtitle_background_solid
    DomainStringKey.TAG_NAME_ERROR_EMPTY -> R.string.tags_error_name_empty
    DomainStringKey.TAG_NAME_ERROR_TOO_LONG_FORMAT -> R.string.tags_error_name_too_long
    DomainStringKey.TAG_NAME_ERROR_INVALID -> R.string.tags_error_name_invalid
    DomainStringKey.TAG_MERGE_ERROR_SAME -> R.string.tags_error_merge_same
    DomainStringKey.TAG_MERGE_ERROR_SOURCE_MISSING -> R.string.tags_error_merge_source_missing
    DomainStringKey.TAG_MERGE_ERROR_TARGET_MISSING -> R.string.tags_error_merge_target_missing
    DomainStringKey.TAG_MERGE_DESCRIPTION_FORMAT -> R.string.tags_merge_description_format
    DomainStringKey.TILE_PLAY -> R.string.tile_state_play
    DomainStringKey.TILE_PAUSE -> R.string.tile_state_pause
    DomainStringKey.TILE_OPEN_APP -> R.string.tile_state_open_app
    DomainStringKey.WIDGET_UNKNOWN_TITLE -> R.string.widget_unknown_title
    DomainStringKey.WIDGET_UNKNOWN_DURATION -> R.string.widget_unknown_duration
    DomainStringKey.WIDGET_EMPTY_TITLE -> R.string.widget_continue_watching_empty_title
    DomainStringKey.WIDGET_EMPTY_SUBTITLE -> R.string.widget_continue_watching_empty_subtitle
    DomainStringKey.WIDGET_PROGRESS_FORMAT -> R.string.widget_progress_format
    DomainStringKey.WIDGET_UPDATED_JUST_NOW -> R.string.widget_updated_just_now
    DomainStringKey.WIDGET_UPDATED_MINUTES_FORMAT -> R.string.widget_updated_minutes_ago
    DomainStringKey.WIDGET_UPDATED_HOURS_FORMAT -> R.string.widget_updated_hours_ago
    DomainStringKey.WIDGET_UPDATED_DAYS_FORMAT -> R.string.widget_updated_days_ago
}

@PluralsRes
private fun pluralResourceId(key: DomainPluralKey): Int = when (key) {
    DomainPluralKey.CHANNEL_COUNT -> R.plurals.player_channel_count
    DomainPluralKey.HOME_RESCAN_RESULT -> R.plurals.home_rescan_result_format
}
