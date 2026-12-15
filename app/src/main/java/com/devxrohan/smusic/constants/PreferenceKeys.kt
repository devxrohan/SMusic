package com.devxrohan.smusic.constants

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.time.LocalDateTime
import java.time.ZoneOffset

val PulseMatchLanguageKey = booleanPreferencesKey("pulseMatchLanguage")
val TouchHapticsStrengthKey = intPreferencesKey("touchHapticsStrength")
val TouchHapticsEnabledKey = booleanPreferencesKey("touchHapticsEnabled")

val CustomizationProfilesKey = stringPreferencesKey("customizationProfilesV1")

val DarkModeKey = stringPreferencesKey("darkMode")

val UserNameKey = stringPreferencesKey("user_name")

val SlimNavBarKey = booleanPreferencesKey("slimNavBar")
val ShowGalaxySliderKey = booleanPreferencesKey("showGalaxySlider")

val GridItemsSizeKey = stringPreferencesKey("gridItemSize")
val SliderStyleKey = stringPreferencesKey("sliderStyle")
val PlayerScreenStyleKey = stringPreferencesKey("playerScreenStyle")
val FullscreenPlayerKey = booleanPreferencesKey("fullscreenPlayer")
val LyricsScreenStyleKey = stringPreferencesKey("lyricsScreenStyle")
val HideVideoKey = booleanPreferencesKey("hideVideo")

val ColourfullPlayerColorKey = intPreferencesKey("colourfullPlayerColor")

enum class SliderStyle {
    DEFAULT,
    SQUIGGLY,
    SLIM,
}

enum class LyricsScreenStyle {
    LYRICS_2,
    CLASSIC,
}

enum class PlayerScreenStyle {
    PAPER,
    CLASSIC,
    MODERN,
    SPOTIFY,
    LIQUID,
    CLOUDGLOW,
    FROST,
    FOLD,
    GROOVE,
    POPSY,
    MINIMAL,
    COLOURFULL,
    APPLE,
    GALAXY,
    IOS_STYLED
}

const val SYSTEM_DEFAULT = "SYSTEM_DEFAULT"
val ContentLanguageKey = stringPreferencesKey("contentLanguage")
val ContentCountryKey = stringPreferencesKey("contentCountry")
val EnableKugouKey = booleanPreferencesKey("enableKugou")
val EnableLrcLibKey = booleanPreferencesKey("enableLrclib")
val EnableLrcRedKey = booleanPreferencesKey("enableLrcRed")
val EnableBiniLyricsKey = booleanPreferencesKey("enableBiniLyrics")
val EnableGeniusLyricsKey = booleanPreferencesKey("enableGeniusLyrics")
val EnableMusixmatchLyricsKey = booleanPreferencesKey("enableMusixmatchLyrics")
val EnableSimpMusicLyricsKey = booleanPreferencesKey("enableSimpMusic")
val EnableUnisonLyricsKey = booleanPreferencesKey("enableUnison")
val EnableYouLyLyricsKey = booleanPreferencesKey("enableYouLy")
val EnableMegalobizLyricsKey = booleanPreferencesKey("enableMegalobiz")
val EnablePaxsenixLyricsKey = booleanPreferencesKey("enablePaxsenix")
val PaxsenixLyricsApiKey = stringPreferencesKey("paxsenixLyricsApiKey")
val EnablePortatoLyricsKey = booleanPreferencesKey("enablePortato")
val EnableBetterLyricsKey = booleanPreferencesKey("enableBetterLyrics")
val EnableYouTubeSubtitleLyricsKey = booleanPreferencesKey("enableYouTubeSubtitles")
val EnableYouTubeMusicLyricsKey = booleanPreferencesKey("enableYouTubeMusicLyrics")
val MusicProviderKey = stringPreferencesKey("musicProvider")
val HideExplicitKey = booleanPreferencesKey("hideExplicit")
val HideAiGeneratedSongsKey = booleanPreferencesKey("hideAiGeneratedSongs")
val SponsorBlockEnabledKey = booleanPreferencesKey("sponsorBlockEnabled")
val LastNewReleaseCheckKey = longPreferencesKey("last_new_release_check")
val SkippedUpdateVersionCodeKey = intPreferencesKey("skipped_update_version_code")
val EnableUpdateNotificationKey = booleanPreferencesKey("enable_update_notification")
/** Opt-in channel for GitHub pre-releases. Disabled by default to keep stable-only updates. */
val BetaUpdatesKey = booleanPreferencesKey("beta_updates_enabled")
val LastNotifiedVersionKey = stringPreferencesKey("last_notified_version")
val LastUpdateCheckKey = longPreferencesKey("last_update_check")
/** "Later" on the update popup: the popup stays hidden until this epoch-millis time has passed. */
val UpdateSnoozeUntilKey = longPreferencesKey("update_snooze_until")
/** JSON of the newest known-but-not-installed update. Drives the bell badge and the persistent notification. */
val PendingUpdateJsonKey = stringPreferencesKey("pending_update_json")
/** When the persistent update notification was last (re)posted. */
/** Last time the background pipeline actually asked GitHub for a release (GitHub API allows only 60 anonymous requests/hour per IP). */
val LastUpdateFetchKey = longPreferencesKey("last_update_fetch")
/** Version whose "update available" the user has seen (swiped the notification, opened the bell, or opened the update page). Hides the bell badge. */
val SeenUpdateVersionKey = stringPreferencesKey("seen_update_version")
/** Announcements delivered by Firebase push (kept apart so the Worker refresh does not wipe them). */
val PushAnnouncementsKey = stringPreferencesKey("push_announcements")
/** The one-time notification permission prompt for installs that predate the onboarding gate has been shown. */
val NotificationPermissionAskedKey = booleanPreferencesKey("notification_permission_asked")
val UpdateNotifiedAtKey = longPreferencesKey("update_notified_at")
val AnnouncementsCacheKey = stringPreferencesKey("announcements_cache_json")
val SeenAnnouncementIdsKey = stringPreferencesKey("seen_announcement_ids")
val minPlaybackDurKey = intPreferencesKey("minPlaybackDur")
val ProxyEnabledKey = booleanPreferencesKey("proxyEnabled")
val UseRotatingProxyKey = booleanPreferencesKey("useRotatingProxy")
val LowDataModeKey = booleanPreferencesKey("lowDataMode")
val DisableAnimationsKey = booleanPreferencesKey("disableAnimations")
val OnboardingCompletedKey = booleanPreferencesKey("onboardingCompleted")
/** Records that the one-time install/onboarding migration has been evaluated. */
val OnboardingDetectionInitializedKey = booleanPreferencesKey("onboarding_detection_initialized")
val ProxyUrlKey = stringPreferencesKey("proxyUrl")
val ProxyTypeKey = stringPreferencesKey("proxyType")
val YtmSyncKey = booleanPreferencesKey("ytmSync")

val AudioQualityKey = stringPreferencesKey("audioQuality")
val WifiAudioQualityKey = stringPreferencesKey("wifiAudioQuality")
val MobileAudioQualityKey = stringPreferencesKey("mobileAudioQuality")

val SpotifyCanvasKey = booleanPreferencesKey("animatedArtwork")
// Independent quality preference for offline downloads; does not alter streaming quality.
val DownloadQualityKey = stringPreferencesKey("downloadQuality")

enum class DownloadQuality {
    LOW,
    MEDIUM,
    HIGH,
}

enum class AudioQuality {
    AUTO,
    HIGH,
    MAX,
    LOW,
}

val PersistentQueueKey = booleanPreferencesKey("persistentQueue")
val PermanentShuffleKey = booleanPreferencesKey("permanentShuffle")
val SkipSilenceKey = booleanPreferencesKey("skipSilence")
val AudioNormalizationKey = booleanPreferencesKey("audioNormalization")
val AutoLoadMoreKey = booleanPreferencesKey("autoLoadMore")
val AvoidQueueRepeatsKey = booleanPreferencesKey("avoid_recommendation_queue_repeats")
val SimilarContent = booleanPreferencesKey("similarContent")
val AutoSkipNextOnErrorKey = booleanPreferencesKey("autoSkipNextOnError")
val StopMusicOnTaskClearKey = booleanPreferencesKey("stopMusicOnTaskClear")

val MaxImageCacheSizeKey = intPreferencesKey("maxImageCacheSize")
val MaxSongCacheSizeKey = intPreferencesKey("maxSongCacheSize")

val DisableLoadMoreWhenRepeatAllKey = booleanPreferencesKey("disableLoadMoreWhenRepeatAll")
val AudioOffload = booleanPreferencesKey("audioOffload")

val RotateBackgroundKey = booleanPreferencesKey("rotate_background")

val PauseListenHistoryKey = booleanPreferencesKey("pauseListenHistory")
val PauseSearchHistoryKey = booleanPreferencesKey("pauseSearchHistory")
val DisableScreenshotKey = booleanPreferencesKey("disableScreenshot")

val ChipSortTypeKey = stringPreferencesKey("chipSortType")
val SongSortTypeKey = stringPreferencesKey("songSortType")
val SongSortDescendingKey = booleanPreferencesKey("songSortDescending")
val PlaylistSongSortTypeKey = stringPreferencesKey("playlistSongSortType")
val PlaylistSongSortDescendingKey = booleanPreferencesKey("playlistSongSortDescending")
val AutoPlaylistSongSortTypeKey = stringPreferencesKey("autoPlaylistSongSortType")
val AutoPlaylistSongSortDescendingKey = booleanPreferencesKey("autoPlaylistSongSortDescending")
val ArtistSortTypeKey = stringPreferencesKey("artistSortType")
val ArtistSortDescendingKey = booleanPreferencesKey("artistSortDescending")
val AlbumSortTypeKey = stringPreferencesKey("albumSortType")
val AlbumSortDescendingKey = booleanPreferencesKey("albumSortDescending")
val PlaylistSortTypeKey = stringPreferencesKey("playlistSortType")
val PlaylistSortDescendingKey = booleanPreferencesKey("playlistSortDescending")
val ArtistSongSortTypeKey = stringPreferencesKey("artistSongSortType")
val ArtistSongSortDescendingKey = booleanPreferencesKey("artistSongSortDescending")
val MixSortTypeKey = stringPreferencesKey("mixSortType")
val MixSortDescendingKey = booleanPreferencesKey("mixSortDescending")

val SongFilterKey = stringPreferencesKey("songFilter")
val ArtistFilterKey = stringPreferencesKey("artistFilter")
val AlbumFilterKey = stringPreferencesKey("albumFilter")

val LyricsScrollKey = booleanPreferencesKey("lyricsScrollKey")
val LyricsTextSizeKey = floatPreferencesKey("lyricsTextSizeKey")
val LyricsLineSpacingKey = floatPreferencesKey("lyricsLineSpacingKey")
val LyricsRomanizeJapaneseKey = booleanPreferencesKey("lyricsRomanizeJapaneseKey")
val LyricsRomanizeKoreanKey = booleanPreferencesKey("lyricsRomanizeKoreanKey")
val AppFontKey = stringPreferencesKey("appFont")
val ThemePresetKey = stringPreferencesKey("themePreset")
val NavBarScaleKey = floatPreferencesKey("navBarScale")
val NavBarStyleKey = stringPreferencesKey("navBarStyle")
val HomeHeaderStyleKey = stringPreferencesKey("homeHeaderStyle")
val QuickPicksCardWidthKey = floatPreferencesKey("quickPicksCardWidth")
val QuickPicksCardHeightKey = floatPreferencesKey("quickPicksCardHeight")

enum class HomeHeaderStyle { SMUSIC, NONE }

enum class NavBarStyle {
    FLOATING,
    WITHOUT_FLOATING
}

val ArtistViewTypeKey = stringPreferencesKey("artistViewType")
val AlbumViewTypeKey = stringPreferencesKey("albumViewType")
val PlaylistViewTypeKey = stringPreferencesKey("playlistViewType")

val PlaylistEditLockKey = booleanPreferencesKey("playlistEditLock")
val QuickPicksKey = stringPreferencesKey("discover")
val PreferredLyricsProviderKey = stringPreferencesKey("lyricsProvider")
val LyricsCacheEngineVersionKey = intPreferencesKey("lyricsCacheEngineVersion")
val QueueEditLockKey = booleanPreferencesKey("queueEditLock")

val LyricFontSizeKey = intPreferencesKey("lyricFontSize")
val fullScreenLyricsKey = booleanPreferencesKey("fullScreenLyrics")
val EnableNewLyricsScreenKey = booleanPreferencesKey("enable_new_lyrics_screen")

val PlayPauseButtonShapeKey = stringPreferencesKey("playPauseButtonShape")
const val DefaultPlayPauseButtonShape = "Circle"
val SmallButtonsShapeKey = stringPreferencesKey("smallButtonsShape")
const val DefaultSmallButtonsShape = "Circle"

val MiniPlayerThumbnailShapeKey = stringPreferencesKey("miniPlayerThumbnailShape")
const val DefaultMiniPlayerThumbnailShape = "Circle"

enum class LibraryViewType {
    LIST,
    GRID,
    ;

    fun toggle() =
        when (this) {
            LIST -> GRID
            GRID -> LIST
        }
}

enum class SongFilter {
    LIBRARY,
    LIKED,
    DOWNLOADED
}

enum class ArtistFilter {
    LIBRARY,
    LIKED
}

enum class AlbumFilter {
    LIBRARY,
    LIKED
}

enum class SongSortType {
    CREATE_DATE,
    NAME,
    ARTIST,
    PLAY_TIME,
}

enum class PlaylistSongSortType {
    CUSTOM,
    CREATE_DATE,
    NAME,
    ARTIST,
    PLAY_TIME,
}

enum class AutoPlaylistSongSortType {
    CREATE_DATE,
    NAME,
    ARTIST,
    PLAY_TIME,
}

enum class ArtistSortType {
    CREATE_DATE,
    NAME,
    SONG_COUNT,
    PLAY_TIME,
}

enum class ArtistSongSortType {
    CREATE_DATE,
    NAME,
    PLAY_TIME,
}

enum class AlbumSortType {
    CREATE_DATE,
    NAME,
    ARTIST,
    YEAR,
    SONG_COUNT,
    LENGTH,
    PLAY_TIME,
}

enum class PlaylistSortType {
    NAME,
    SONG_COUNT,
    LAST_UPDATED,
}

enum class MixSortType {
    CREATE_DATE,
    NAME,
    LAST_UPDATED,
}

enum class GridItemSize {
    SMALL,
    BIG,
}

enum class MyTopFilter {
    ALL_TIME,
    DAY,
    WEEK,
    MONTH,
    YEAR,
    ;

    fun toTimeMillis(): Long =
        when (this) {
            DAY ->
                LocalDateTime
                    .now()
                    .minusDays(1)
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli()

            WEEK ->
                LocalDateTime
                    .now()
                    .minusWeeks(1)
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli()

            MONTH ->
                LocalDateTime
                    .now()
                    .minusMonths(1)
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli()

            YEAR ->
                LocalDateTime
                    .now()
                    .minusMonths(12)
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli()

            ALL_TIME -> 0
        }
}

enum class QuickPicks {
    QUICK_PICKS,
    LAST_LISTEN,
}

enum class PreferredLyricsProvider {
    LRC_RED,
    LRCLIB,
    KUGOU,
    SIMP_MUSIC,
    YOUTUBE_SUBTITLES,
    PAXSENIX,
    UNISON,
    BETTER_LYRICS,
    PORTATO,
    YOULY,
    MEGALOBIZ,
    YOUTUBE_MUSIC,
}

enum class PlayerBackgroundStyle {
    DEFAULT,
    GRADIENT,
    BLUR,
    FLUID,
}

enum class PlayerButtonsStyle {
    DEFAULT,
    PRIMARY,
    TERTIARY
}

val TopSize = stringPreferencesKey("topSize")
val HistoryDuration = floatPreferencesKey("historyDuration")

val PlayerBackgroundStyleKey = stringPreferencesKey("playerBackgroundStyle")

/** Classic player only: fills the whole screen with the song cover, blurred behind the header and controls. */
val ShowLyricsKey = booleanPreferencesKey("showLyrics")
val TranslateLyricsKey = booleanPreferencesKey("translateLyrics")

val PlayerVolumeKey = floatPreferencesKey("playerVolume")
val EqualizerEnabledKey = booleanPreferencesKey("equalizerEnabled")
val RepeatModeKey = intPreferencesKey("repeatMode")
val PlayerButtonsStyleKey = stringPreferencesKey("player_buttons_style")

val SearchSourceKey = stringPreferencesKey("searchSource")
val SwipeThumbnailKey = booleanPreferencesKey("swipeThumbnail")

enum class SearchSource {
    LOCAL,
    ONLINE,
    ;

    fun toggle() =
        when (this) {
            LOCAL -> ONLINE
            ONLINE -> LOCAL
        }
}

val VisitorDataKey = stringPreferencesKey("visitorData")
val DataSyncIdKey = stringPreferencesKey("dataSyncId")
val YouTubeDelegatedPageIdKey = stringPreferencesKey("youtube_delegated_page_id")
val AccountPhotoUrlKey = stringPreferencesKey("account_photo_url")
val InnerTubeCookieKey = stringPreferencesKey("innerTubeCookie")
/** Deprecated: the Guest/YouTube split was removed (one unified profile). Kept only so old installs can clean it up. */
val AccountModeKey = stringPreferencesKey("accountMode")
val AccountNameKey = stringPreferencesKey("accountName")
val AccountEmailKey = stringPreferencesKey("accountEmail")
val AccountChannelHandleKey = stringPreferencesKey("accountChannelHandle")
// Device-local profile used while browsing in Guest mode.
val GuestProfileNameKey = stringPreferencesKey("guest_profile_name")
val GuestProfilePhotoPathKey = stringPreferencesKey("guest_profile_photo_path")
val UseLoginForBrowse = booleanPreferencesKey("useLoginForBrowse")


// Use the stored Discord account token only for the authenticated Rich Presence Gateway session.
val DiscordTokenKey = stringPreferencesKey("discordToken")
val DiscordInfoDismissedKey = booleanPreferencesKey("discordInfoDismissed")
val DiscordUsernameKey = stringPreferencesKey("discordUsername")
val DiscordNameKey = stringPreferencesKey("discordName")
val EnableDiscordRPCKey = booleanPreferencesKey("discordRPCEnable")
val DiscordUseDetailsKey = booleanPreferencesKey("discordUseDetails")

// --- AI integration ---
// No AI provider API key is bundled — the person supplies their own (OpenRouter, Claude, or any
// OpenAI-compatible endpoint), exactly as SMusic requires. Nothing fabricated here.
val AiProviderKey = stringPreferencesKey("aiProvider")
val OpenRouterApiKey = stringPreferencesKey("openRouterApiKey")
val OpenRouterBaseUrlKey = stringPreferencesKey("openRouterBaseUrl")
val OpenRouterModelKey = stringPreferencesKey("openRouterModel")
val DeeplApiKey = stringPreferencesKey("deeplApiKey")
val EnableAiTranslationKey = booleanPreferencesKey("enableAiTranslation")

// Voice assistant preferences
val EnableVoiceAssistantKey = booleanPreferencesKey("enable_voice_assistant")
val VoiceAssistantAutoStartOnBootKey = booleanPreferencesKey("voice_auto_start_boot")
val VoiceAssistantDirectCommandsKey = booleanPreferencesKey("voice_direct_commands")
val VoiceAssistantTtsFeedbackKey = booleanPreferencesKey("voice_tts_feedback")
val DisableBlurKey = booleanPreferencesKey("disableBlur")

val LanguageCodeToName =
    mapOf(
        "af" to "Afrikaans",
        "az" to "Azərbaycan",
        "id" to "Bahasa Indonesia",
        "ms" to "Bahasa Malaysia",
        "ca" to "Català",
        "cs" to "Čeština",
        "da" to "Dansk",
        "de" to "Deutsch",
        "et" to "Eesti",
        "en-GB" to "English (UK)",
        "en" to "English (US)",
        "es" to "Español (España)",
        "es-419" to "Español (Latinoamérica)",
        "eu" to "Euskara",
        "fil" to "Filipino",
        "fr" to "Français",
        "fr-CA" to "Français (Canada)",
        "gl" to "Galego",
        "hr" to "Hrvatski",
        "zu" to "IsiZulu",
        "is" to "Íslenska",
        "it" to "Italiano",
        "sw" to "Kiswahili",
        "lt" to "Lietuvių",
        "hu" to "Magyar",
        "nl" to "Nederlands",
        "no" to "Norsk",
        "or" to "Odia",
        "uz" to "O'zbe",
        "pl" to "Polski",
        "pt-PT" to "Português",
        "pt" to "Português (Brasil)",
        "ro" to "Română",
        "sq" to "Shqip",
        "sk" to "Slovenčina",
        "sl" to "Slovenščina",
        "fi" to "Suomi",
        "sv" to "Svenska",
        "bo" to "Tibetan བོད་སྐད།",
        "vi" to "Tiếng Việt",
        "tr" to "Türkçe",
        "bg" to "Български",
        "ky" to "Кыргызча",
        "kk" to "Қазақ Тілі",
        "mk" to "Македонски",
        "mn" to "Монгол",
        "ru" to "Русский",
        "sr" to "Српски",
        "uk" to "Українська",
        "el" to "Ελληνικά",
        "hy" to "Հայերեն",
        "iw" to "עברית",
        "ur" to "اردو",
        "ar" to "العربية",
        "fa" to "فارسی",
        "ne" to "नेपाली",
        "mr" to "मराठी",
        "hi" to "हिन्दी",
        "bn" to "বাংলা",
        "pa" to "ਪੰਜਾਬੀ",
        "gu" to "ગુજરાતી",
        "ta" to "தமிழ்",
        "te" to "తెలుగు",
        "kn" to "ಕನ್ನಡ",
        "ml" to "മലയാളം",
        "si" to "සිංහල",
        "th" to "ภาษาไทย",
        "lo" to "ລາວ",
        "my" to "ဗမာ",
        "ka" to "ქართული",
        "am" to "አማርኛ",
        "km" to "ខ្មែរ",
        "zh-CN" to "中文 (简体)",
        "zh-TW" to "中文 (繁體)",
        "zh-HK" to "中文 (香港)",
        "ja" to "日本語",
        "ko" to "한국어",
    )

val CountryCodeToName =
    mapOf(
        "DZ" to "Algeria", "AR" to "Argentina", "AU" to "Australia", "AT" to "Austria",
        "AZ" to "Azerbaijan", "BH" to "Bahrain", "BD" to "Bangladesh", "BY" to "Belarus",
        "BE" to "Belgium", "BO" to "Bolivia", "BA" to "Bosnia and Herzegovina", "BR" to "Brazil",
        "BG" to "Bulgaria", "KH" to "Cambodia", "CA" to "Canada", "CL" to "Chile",
        "HK" to "Hong Kong", "CO" to "Colombia", "CR" to "Costa Rica", "HR" to "Croatia",
        "CY" to "Cyprus", "CZ" to "Czech Republic", "DK" to "Denmark", "DO" to "Dominican Republic",
        "EC" to "Ecuador", "EG" to "Egypt", "SV" to "El Salvador", "EE" to "Estonia",
        "FI" to "Finland", "FR" to "France", "GE" to "Georgia", "DE" to "Germany",
        "GH" to "Ghana", "GR" to "Greece", "GT" to "Guatemala", "HN" to "Honduras",
        "HU" to "Hungary", "IS" to "Iceland", "IN" to "India", "ID" to "Indonesia",
        "IQ" to "Iraq", "IE" to "Ireland", "IL" to "Israel", "IT" to "Italy",
        "JM" to "Jamaica", "JP" to "Japan", "JO" to "Jordan", "KZ" to "Kazakhstan",
        "KE" to "Kenya", "KR" to "South Korea", "KW" to "Kuwait", "LA" to "Lao",
        "LV" to "Latvia", "LB" to "Lebanon", "LY" to "Libya", "LI" to "Liechtenstein",
        "LT" to "Lithuania", "LU" to "Luxembourg", "MK" to "Macedonia", "MY" to "Malaysia",
        "MT" to "Malta", "MX" to "Mexico", "ME" to "Montenegro", "MA" to "Morocco",
        "NP" to "Nepal", "NL" to "Netherlands", "NZ" to "New Zealand", "NI" to "Nicaragua",
        "NG" to "Nigeria", "NO" to "Norway", "OM" to "Oman", "PK" to "Pakistan",
        "PA" to "Panama", "PG" to "Papua New Guinea", "PY" to "Paraguay", "PE" to "Peru",
        "PH" to "Philippines", "PL" to "Poland", "PT" to "Portugal", "PR" to "Puerto Rico",
        "QA" to "Qatar", "RO" to "Romania", "RU" to "Russian Federation", "SA" to "Saudi Arabia",
        "SN" to "Senegal", "RS" to "Serbia", "SG" to "Singapore", "SK" to "Slovakia",
        "SI" to "Slovenia", "ZA" to "South Africa", "ES" to "Spain", "LK" to "Sri Lanka",
        "SE" to "Sweden", "CH" to "Switzerland", "TW" to "Taiwan", "TZ" to "Tanzania",
        "TH" to "Thailand", "TN" to "Tunisia", "TR" to "Turkey", "UG" to "Uganda",
        "UA" to "Ukraine", "AE" to "United Arab Emirates", "GB" to "United Kingdom",
        "US" to "United States", "UY" to "Uruguay", "VE" to "Venezuela (Bolivarian Republic)",
        "VN" to "Vietnam", "YE" to "Yemen", "ZW" to "Zimbabwe",
    )

/** Fade duration at track boundaries; 0 disables the transition fade. */
val CrossfadeDurationKey = intPreferencesKey("crossfadeDurationSeconds")
val AudioStudioBassKey = intPreferencesKey("audioStudioBassStrength")
val AudioStudioVirtualizerKey = intPreferencesKey("audioStudioVirtualizerStrength")
val AudioStudioReverbKey = intPreferencesKey("audioStudioReverbPreset")
val AudioStudioEnabledKey = booleanPreferencesKey("audioStudioEnabled")
val AiListeningNotificationsKey = booleanPreferencesKey("aiListeningNotifications")
val AutoMixBetaKey = booleanPreferencesKey("autoMixBetaEnabled")

// Full AI provider and lyrics-translation settings.

val TranslateLanguageKey = stringPreferencesKey("translateLanguage")
val TranslateModeKey = stringPreferencesKey("translateMode")
val CustomPromptKey = stringPreferencesKey("customPrompt")
val AutoTranslateKey = booleanPreferencesKey("autoTranslate")
val ReplaceOriginalLyricsWithTranslationKey = booleanPreferencesKey("replaceOriginalLyricsWithTranslation")
val DeeplFormalityKey = stringPreferencesKey("deeplFormality")
val AiRecommendationsKey = booleanPreferencesKey("aiRecommendations")
val AiTranslationLanguages = linkedMapOf(
    "auto" to "Auto (Hindi \u21c4 English)",
    "hi-Latn" to "Hinglish (Hindi in English)",
    "en" to "English (US)", "en-GB" to "English (UK)", "hi" to "Hindi",
    "es" to "Spanish", "fr" to "French", "de" to "German", "ja" to "Japanese",
    "ko" to "Korean", "zh" to "Chinese", "ar" to "Arabic", "ru" to "Russian",
    "pt" to "Portuguese", "it" to "Italian", "tr" to "Turkish", "ur" to "Urdu",
    "pa" to "Punjabi", "bn" to "Bengali", "mr" to "Marathi", "gu" to "Gujarati",
    "ta" to "Tamil", "te" to "Telugu", "kn" to "Kannada", "ml" to "Malayalam",
    "id" to "Indonesian", "ms" to "Malay", "vi" to "Vietnamese", "th" to "Thai",
    "pl" to "Polish", "nl" to "Dutch", "sv" to "Swedish", "no" to "Norwegian",
    "da" to "Danish", "fi" to "Finnish", "el" to "Greek", "he" to "Hebrew",
    "fa" to "Persian", "ro" to "Romanian", "hu" to "Hungarian", "cs" to "Czech",
    "sk" to "Slovak", "uk" to "Ukrainian", "bg" to "Bulgarian", "hr" to "Croatian",
    "sr" to "Serbian", "sl" to "Slovenian", "et" to "Estonian", "lv" to "Latvian",
    "lt" to "Lithuanian", "fil" to "Filipino", "sw" to "Swahili", "af" to "Afrikaans"
)

/** Prefer a matching JioSaavn high-quality stream for YouTube catalog tracks; fall back to YouTube when unavailable. */
val PrioritizeJioSaavn320Key = booleanPreferencesKey("prioritizeJioSaavn320")

// Audio FX & DJ Studio preferences (kept separate from device DSP and normalization).
val BypassAllAudioEffectsKey = booleanPreferencesKey("bypass_all_audio_effects")
val AudioFxAndDjEnabledKey = booleanPreferencesKey("audio_fx_and_dj_enabled")
val AudioBoostEnabledKey = booleanPreferencesKey("audio_boost_enabled")
val AudioBoostPercentKey = intPreferencesKey("audio_boost_percent")
val EchoEnabledKey = booleanPreferencesKey("echo_enabled")
val EchoDelayMsKey = intPreferencesKey("echo_delay_ms")
val EchoFeedbackKey = floatPreferencesKey("echo_feedback")
val EchoWetMixKey = floatPreferencesKey("echo_wet_mix")
val EchoPingPongKey = booleanPreferencesKey("echo_ping_pong")
val DjFilterSweepKey = floatPreferencesKey("dj_filter_sweep")
val DjFlangerEnabledKey = booleanPreferencesKey("dj_flanger_enabled")
val DjFlangerRateKey = floatPreferencesKey("dj_flanger_rate")
val DjFlangerDepthKey = floatPreferencesKey("dj_flanger_depth")
val DjSaturationKey = floatPreferencesKey("dj_saturation")
val DjTurntableLinkedKey = booleanPreferencesKey("dj_turntable_linked")
val DjTempoSpeedKey = floatPreferencesKey("dj_tempo_speed")
val DjPitchKey = floatPreferencesKey("dj_pitch")
val EightDEnabledKey = booleanPreferencesKey("eight_d_enabled")
val EightDLevelKey = intPreferencesKey("eight_d_level")
val SpatialSoundEnabledKey = booleanPreferencesKey("spatial_sound_enabled")
val DjBassCutHzKey = floatPreferencesKey("dj_bass_cut_hz")
val DjWowDepthKey = floatPreferencesKey("dj_wow_depth")
val DjVinylNoiseLevelKey = floatPreferencesKey("dj_vinyl_noise_level")
val DjPumpDepthKey = floatPreferencesKey("dj_pump_depth")
val DjBassShelfGainKey = floatPreferencesKey("dj_bass_shelf_gain")

val MiniPlayerProgressKey = booleanPreferencesKey("miniPlayerProgress")
val MiniPlayerSwipeKey = booleanPreferencesKey("miniPlayerSwipe")

val HomeQuickPicksVisibleKey = booleanPreferencesKey("homeQuickPicksVisible")
val HomeKeepListeningVisibleKey = booleanPreferencesKey("homeKeepListeningVisible")
val HomeYoutubePicksVisibleKey = booleanPreferencesKey("homeYoutubePicksVisible")

val HomeRecommendationsVisibleKey = booleanPreferencesKey("homeRecommendationsVisible")
val HomeDiscoverVisibleKey = booleanPreferencesKey("homeDiscoverVisible")
val HomeAccountShelvesVisibleKey = booleanPreferencesKey("homeAccountShelvesVisible")
val HomeForgottenFavoritesVisibleKey = booleanPreferencesKey("homeForgottenFavoritesVisible")

val LyricsAlignmentKey = stringPreferencesKey("lyricsAlignment")

/** Positive values delay lyric highlights; negative values show them earlier. */
val LyricsOffsetMsKey = floatPreferencesKey("lyricsOffsetMs")

val RecognitionHistoryKey = stringPreferencesKey("recognitionHistoryV1")


val HomeVisibleItemsKey = stringPreferencesKey("homeVisibleItems")

val HomeSectionPriorityKey = stringPreferencesKey("homeSectionPriority")

val PauseRecognitionHistoryKey = booleanPreferencesKey("pauseRecognitionHistory")
val MiniPlayerProgressPositionKey = stringPreferencesKey("miniPlayerProgressPosition")
val LyricsColorStyleKey = stringPreferencesKey("lyricsColorStyle")
val LyricsColorPrimaryKey = stringPreferencesKey("lyricsColorPrimary")
val LyricsColorSecondaryKey = stringPreferencesKey("lyricsColorSecondary")

val ProfileBeatMotionKey = booleanPreferencesKey("profileBeatMotion")

val HomeSpeedDialVisibleKey = booleanPreferencesKey("homeSpeedDialVisible")
val AppTextScaleKey = floatPreferencesKey("appTextScale")

val PreferMusicOnlyKey = booleanPreferencesKey("preferMusicOnlyVersion")

val CrossfadeEnabledKey = booleanPreferencesKey("crossfadeEnabled")
