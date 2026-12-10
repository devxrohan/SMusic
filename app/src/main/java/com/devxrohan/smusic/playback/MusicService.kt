@file:Suppress("DEPRECATION")
@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.devxrohan.smusic.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.database.SQLException
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.media.audiofx.Equalizer
import android.media.audiofx.BassBoost
import android.media.audiofx.Virtualizer
import android.media.audiofx.PresetReverb
import android.media.audiofx.LoudnessEnhancer
import android.net.ConnectivityManager
import android.os.Binder
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.Player.EVENT_POSITION_DISCONTINUITY
import androidx.media3.common.Player.EVENT_TIMELINE_CHANGED
import androidx.media3.common.Player.REPEAT_MODE_ALL
import androidx.media3.common.Player.REPEAT_MODE_OFF
import androidx.media3.common.Player.REPEAT_MODE_ONE
import androidx.media3.common.Player.STATE_IDLE
import androidx.media3.common.Timeline
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.analytics.PlaybackStats
import androidx.media3.exoplayer.analytics.PlaybackStatsListener
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.devxrohan.smusic.innertube.YouTube
import com.devxrohan.smusic.innertube.models.SongItem
import com.devxrohan.smusic.innertube.models.WatchEndpoint
import com.devxrohan.smusic.jossredconnect.JossRedClient
import com.devxrohan.smusic.MainActivity
import com.devxrohan.smusic.R
import com.devxrohan.smusic.constants.LyricsCacheEngineVersionKey
import com.devxrohan.smusic.constants.AudioNormalizationKey
import com.devxrohan.smusic.constants.AudioFxAndDjEnabledKey
import com.devxrohan.smusic.constants.BypassAllAudioEffectsKey
import com.devxrohan.smusic.constants.AudioBoostEnabledKey
import com.devxrohan.smusic.constants.AudioBoostPercentKey
import com.devxrohan.smusic.constants.EchoEnabledKey
import com.devxrohan.smusic.constants.EchoDelayMsKey
import com.devxrohan.smusic.constants.EchoFeedbackKey
import com.devxrohan.smusic.constants.EchoWetMixKey
import com.devxrohan.smusic.constants.EchoPingPongKey
import com.devxrohan.smusic.constants.DjFilterSweepKey
import com.devxrohan.smusic.constants.DjFlangerEnabledKey
import com.devxrohan.smusic.constants.DjFlangerRateKey
import com.devxrohan.smusic.constants.DjFlangerDepthKey
import com.devxrohan.smusic.constants.DjSaturationKey
import com.devxrohan.smusic.constants.DjTurntableLinkedKey
import com.devxrohan.smusic.constants.DjTempoSpeedKey
import com.devxrohan.smusic.constants.DjPitchKey
import com.devxrohan.smusic.constants.EightDEnabledKey
import com.devxrohan.smusic.constants.SpatialSoundEnabledKey
import com.devxrohan.smusic.constants.DjBassCutHzKey
import com.devxrohan.smusic.constants.DjWowDepthKey
import com.devxrohan.smusic.constants.DjVinylNoiseLevelKey
import com.devxrohan.smusic.constants.DjPumpDepthKey
import com.devxrohan.smusic.constants.DjBassShelfGainKey
import com.devxrohan.smusic.constants.EightDLevelKey
import com.devxrohan.smusic.constants.AudioQuality
import com.devxrohan.smusic.constants.AudioQualityKey
import com.devxrohan.smusic.constants.AutoLoadMoreKey
import com.devxrohan.smusic.constants.AutoMixBetaKey
import com.devxrohan.smusic.constants.AutoSkipNextOnErrorKey
import com.devxrohan.smusic.constants.DisableLoadMoreWhenRepeatAllKey
import com.devxrohan.smusic.constants.EqualizerEnabledKey
import com.devxrohan.smusic.constants.CrossfadeDurationKey
import com.devxrohan.smusic.constants.AudioStudioBassKey
import com.devxrohan.smusic.constants.AudioStudioVirtualizerKey
import com.devxrohan.smusic.constants.AudioStudioReverbKey
import com.devxrohan.smusic.constants.AudioStudioEnabledKey
import com.devxrohan.smusic.constants.HideExplicitKey
import com.devxrohan.smusic.constants.LowDataModeKey
import com.devxrohan.smusic.constants.SponsorBlockEnabledKey
import com.devxrohan.smusic.constants.HistoryDuration
import com.devxrohan.smusic.constants.MediaSessionConstants.CommandToggleLike
import com.devxrohan.smusic.constants.MediaSessionConstants.CommandToggleRepeatMode
import com.devxrohan.smusic.constants.MediaSessionConstants.CommandToggleShuffle
import com.devxrohan.smusic.constants.PauseListenHistoryKey
import com.devxrohan.smusic.constants.PermanentShuffleKey
import com.devxrohan.smusic.constants.PersistentQueueKey
import com.devxrohan.smusic.constants.PlayerVolumeKey
import com.devxrohan.smusic.constants.RepeatModeKey
import com.devxrohan.smusic.constants.SimilarContent
import com.devxrohan.smusic.constants.SkipSilenceKey
import com.devxrohan.smusic.constants.StopMusicOnTaskClearKey
import com.devxrohan.smusic.db.MusicDatabase
import com.devxrohan.smusic.db.entities.Event
import com.devxrohan.smusic.db.entities.FormatEntity
import com.devxrohan.smusic.db.entities.LyricsEntity
import com.devxrohan.smusic.db.entities.RelatedSongMap
import com.devxrohan.smusic.di.DownloadCache
import com.devxrohan.smusic.di.PlayerCache
import com.devxrohan.smusic.extensions.SilentHandler
import com.devxrohan.smusic.extensions.collect
import com.devxrohan.smusic.extensions.collectLatest
import com.devxrohan.smusic.extensions.currentMetadata
import com.devxrohan.smusic.extensions.findNextMediaItemById
import com.devxrohan.smusic.extensions.mediaItems
import com.devxrohan.smusic.extensions.metadata
import com.devxrohan.smusic.extensions.toMediaItem
import com.devxrohan.smusic.extensions.toQueue
import com.devxrohan.smusic.lyrics.LyricsHelper
import com.devxrohan.smusic.models.PersistPlayerState
import com.devxrohan.smusic.models.PersistQueue
import com.devxrohan.smusic.models.MediaMetadata
import com.devxrohan.smusic.models.toMediaMetadata
import com.devxrohan.smusic.playback.queues.EmptyQueue
import com.devxrohan.smusic.playback.queues.ListQueue
import com.devxrohan.smusic.playback.queues.Queue
import com.devxrohan.smusic.playback.queues.YouTubeQueue
import com.devxrohan.smusic.playback.queues.filterExplicit
import com.devxrohan.smusic.utils.CoilBitmapLoader
import com.devxrohan.smusic.utils.NetworkConnectivityObserver
import com.devxrohan.smusic.utils.YTPlayerUtils
import com.devxrohan.smusic.utils.isYouTubeAccountWriteBackAllowed
import com.devxrohan.smusic.utils.isLowDataModeActive
import com.devxrohan.smusic.utils.usesMobileAudioProfile
import com.devxrohan.smusic.utils.LOW_DATA_STREAM_SUFFIX
import com.devxrohan.smusic.utils.REFETCH_STREAM_SUFFIX
import com.devxrohan.smusic.utils.refetchTrackMetadata
import com.devxrohan.smusic.utils.dataStore
import com.devxrohan.smusic.utils.enumPreference
import com.devxrohan.smusic.utils.get
import com.devxrohan.smusic.utils.getSuspend
import com.devxrohan.smusic.utils.initializeCache
import com.devxrohan.smusic.utils.reportException
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@AndroidEntryPoint
class MusicService :
    MediaLibraryService(),
    Player.Listener,
    PlaybackStatsListener.Callback {
    @Inject
    lateinit var database: MusicDatabase

    @Inject
    lateinit var pulseEngine: com.devxrohan.smusic.pulse.PulseEngine

    @Inject
    lateinit var lyricsHelper: LyricsHelper

    // Fetch lyrics once per media item and share the cached result with all lyrics views.
    private val lyricsFetchInFlight = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Deferred<Unit>>()

    private val lyricsCacheVersionMutex = Mutex()

    private suspend fun ensureLyricsCacheVersion() = lyricsCacheVersionMutex.withLock {
        val version = dataStore.data.first()[LyricsCacheEngineVersionKey] ?: 0
        if (version < 3) {
            database.withTransaction { clearLyricsCache() }
            dataStore.edit { it[LyricsCacheEngineVersionKey] = 3 }
        }
    }

    suspend fun ensureLyricsFetched(mediaMetadata: com.devxrohan.smusic.models.MediaMetadata) {
        ensureLyricsCacheVersion()
        fetchLyricsOnce(mediaMetadata)
    }

    /** Fetches a specifically requested provider without reusing the automatic provider-selection result. */
    suspend fun refetchLyrics(
        mediaMetadata: com.devxrohan.smusic.models.MediaMetadata,
        provider: com.devxrohan.smusic.constants.PreferredLyricsProvider? = null,
    ) {
        ensureLyricsCacheVersion()
        fetchLyricsOnce(mediaMetadata, provider, force = true)
    }

    private suspend fun fetchLyricsOnce(
        mediaMetadata: com.devxrohan.smusic.models.MediaMetadata,
        provider: com.devxrohan.smusic.constants.PreferredLyricsProvider? = null,
        force: Boolean = false,
    ) {
        val id = mediaMetadata.id
        val deferred = lyricsFetchInFlight.compute(id) { _, existing ->
            if (!force && existing != null) return@compute existing
            scope.async(start = CoroutineStart.LAZY) {
                try {
                    if (force) {
                        existing?.join()
                    } else if (database.getLyrics(id) != null) {
                        return@async
                    }
                    val lyrics = try {
                        lyricsHelper.getLyrics(mediaMetadata, provider)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                    val entry = LyricsEntity(id, lyrics?.takeUnless(String::isBlank) ?: LyricsEntity.LYRICS_NOT_FOUND)
                    database.withTransaction { upsert(entry) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    Timber.tag(TAG).w(failure, "Could not cache lyrics")
                }
            }
        } ?: return
        deferred.invokeOnCompletion { lyricsFetchInFlight.remove(id, deferred) }
        deferred.await()
    }

    @Inject
    lateinit var mediaLibrarySessionCallback: MediaLibrarySessionCallback

    @Inject
    lateinit var spotifyArtworkAccount: com.devxrohan.smusic.spotify.SpotifyLibraryRepository

    @Inject
    lateinit var spotifyArtworkWebSession: com.devxrohan.smusic.spotify.SpotifyWebSession

    private lateinit var audioManager: AudioManager
    private var audioFocusRequest: Any? = null
    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        handleAudioFocusChange(focusChange)
    }
    private var lastAudioFocusState = AudioManager.AUDIOFOCUS_NONE
    private var wasPlayingBeforeAudioFocusLoss = false
    private var hasAudioFocus = false
    private var audioFocusRegistered = false
    private var applyingFocusPause = false

    // A failed media command must not cancel the session's other lifecycle jobs.
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val binder = MusicBinder()
    private var hasBoundClients = false
    private var hasCalledStartForeground = false
    private var shuttingDown = false

    private lateinit var connectivityManager: ConnectivityManager
    lateinit var connectivityObserver: NetworkConnectivityObserver
    val waitingForNetworkConnection = MutableStateFlow(false)
    private val isNetworkConnected = MutableStateFlow(false)

    private val audioQuality by enumPreference(
        this,
        AudioQualityKey,
        com.devxrohan.smusic.constants.AudioQuality.AUTO
    )

    private var currentQueue: Queue = EmptyQueue
    internal val playlistShuffle by lazy { PlaylistShuffleStore(this) }
    private var currentShuffleTrack: String? = null
    var queueTitle: String? = null

    val currentMediaMetadata = MutableStateFlow<com.devxrohan.smusic.models.MediaMetadata?>(null)
    private val currentSong =
        currentMediaMetadata
            .flatMapLatest { mediaMetadata ->
                database.song(mediaMetadata?.id)
            }.stateIn(scope, SharingStarted.Lazily, null)
    private val currentFormat =
        currentMediaMetadata.flatMapLatest { mediaMetadata ->
            database.format(mediaMetadata?.id)
        }

    val playerVolume = MutableStateFlow(1f)

    lateinit var sleepTimer: SleepTimer

    @Inject
    @PlayerCache
    lateinit var playerCache: SimpleCache

    @Inject
    @DownloadCache
    lateinit var downloadCache: SimpleCache

    lateinit var player: ExoPlayer
    private lateinit var mediaSession: MediaLibrarySession

    private var isAudioEffectSessionOpened = false
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var loudnessEnhancerSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var queuePageLoadInProgress = false
    private val queueHeardIds = linkedSetOf<String>()
    private val queueHeardRecordings = linkedSetOf<String>()
    private var queueLoadGeneration = 0L
    private var queueLoadJob: kotlinx.coroutines.Job? = null
    private val playbackSessionStore by lazy { PlaybackSessionStore(filesDir) }
    private var equalizer: Equalizer? = null
    private var equalizerSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var presetReverb: PresetReverb? = null
    private var studioSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    val equalizerState = MutableStateFlow(EqualizerUiState())
    val audioStudioState = MutableStateFlow(AudioStudioUiState())
    var spatialAudioProcessor = SpatialAudioProcessor()
    var eightDAudioProcessor = EightDAudioProcessor()
    var djAudioProcessor = DjAudioProcessor()
    val echoEnabled = MutableStateFlow(false)
    val echoDelayMs = MutableStateFlow(280)
    val echoFeedback = MutableStateFlow(0.40f)
    val echoWetMix = MutableStateFlow(0.0f)
    val echoPingPong = MutableStateFlow(false)
    val djFilterSweep = MutableStateFlow(0.0f)
    val djFlangerEnabled = MutableStateFlow(false)
    val djFlangerRate = MutableStateFlow(0.5f)
    val djFlangerDepth = MutableStateFlow(0.0f)
    val djSaturation = MutableStateFlow(0.0f)
    val djTempoSpeed = MutableStateFlow(1.0f)
    val djPitch = MutableStateFlow(1.0f)
    val djTurntableLinked = MutableStateFlow(false)
    val eightDEnabled = MutableStateFlow(false)
    val eightDLevel = MutableStateFlow(8)
    val spatialSoundEnabled = MutableStateFlow(false)
    val djBassCutHz = MutableStateFlow(0f)
    val djWowDepth = MutableStateFlow(0f)
    val djVinylNoiseLevel = MutableStateFlow(0f)
    val djPumpDepth = MutableStateFlow(0f)
    val djBassShelfGain = MutableStateFlow(0f)
    val audioFxAndDjEnabled = MutableStateFlow(false)
    val bypassAllAudioEffects = MutableStateFlow(false)
    val audioBoostEnabled = MutableStateFlow(false)
    val audioBoostPercent = MutableStateFlow(100)
    val visualizerManager by lazy { AudioVisualizerManager(scope) }
    private var audioBoostEnhancer: LoudnessEnhancer? = null
    private var audioBoostSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private lateinit var overlapCrossfade: OverlapCrossfade
    internal val activeAudioFormat = MutableStateFlow<FormatEntity?>(null)

    private val sponsorSegmentSkipper by lazy { SponsorSegmentSkipper(scope) }
    internal val sponsorTimeline get() = sponsorSegmentSkipper.timeline

    private fun updateSponsorSegments(reschedule: Boolean = false) {
        if (!::player.isInitialized) return
        val allowed = dataStore.get(SponsorBlockEnabledKey, true) &&
            !isLowDataModeActive(dataStore.get(LowDataModeKey, false))
        sponsorSegmentSkipper.update(player, allowed, reschedule)
    }

    private lateinit var musicOnlyQueue: MusicOnlyQueueController
    private val preferredRecordings by lazy { PreferredRecordingStore(this) }
    private val musicOnlyResolver by lazy {
        MusicOnlyResolver(preferredRecordings::isExplicitChoice) { id -> downloadCache.isCached(id, 0, 1) }
    }
    private var lastPlaybackSpeed = 1.0f
    private val discordPlaybackRevision = MutableStateFlow(0L)

    val automixItems = MutableStateFlow<List<MediaItem>>(emptyList())

    private var consecutivePlaybackErr = 0

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onCreate() {
        super.onCreate()
        instance = this
        // Populate the preference cache before restoring service state and configuring audio
        // processors.
        runBlocking { dataStore.initializeCache() }
        playerVolume.value = dataStore.get(PlayerVolumeKey, 1f).coerceIn(0f, 1f)
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider(
                this,
                { NOTIFICATION_ID },
                CHANNEL_ID,
                R.string.music_player
            )
                .apply {
                    setSmallIcon(R.mipmap.ic_launcher_monochrome)
                },
        )
        val sharedMediaSources = DefaultMediaSourceFactory(createDataSourceFactory())
        player =
            ExoPlayer
                .Builder(this)
                .setMediaSourceFactory(sharedMediaSources)
                .setRenderersFactory(createRenderersFactory())
                .experimentalSetDynamicSchedulingEnabled(true)
                .setHandleAudioBecomingNoisy(true)
                .setWakeMode(C.WAKE_MODE_NETWORK)
                .setAudioAttributes(
                    AudioAttributes
                        .Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    false,
                ).setSeekBackIncrementMs(5000)
                .setSeekForwardIncrementMs(5000)
                .build()
                .apply {
                    addListener(this@MusicService)
                    sleepTimer = SleepTimer(scope, this)
                    addListener(sleepTimer)
                    addAnalyticsListener(PlaybackStatsListener(false, this@MusicService))
                }
        var preparedEffects: CrossfadeRenderersFactory? = null
        overlapCrossfade = OverlapCrossfade(player, scope,
            createDeck = {
                val renderers = CrossfadeRenderersFactory(this, djAudioProcessor, spatialAudioProcessor, eightDAudioProcessor)
                preparedEffects = renderers
                ExoPlayer.Builder(this).setMediaSourceFactory(sharedMediaSources)
                    .setRenderersFactory(renderers)
                    .experimentalSetDynamicSchedulingEnabled(true)
                    .setWakeMode(C.WAKE_MODE_NETWORK)
                    .setAudioAttributes(player.audioAttributes, false).setHandleAudioBecomingNoisy(true).build().apply {
                        setAudioSessionId(player.audioSessionId)
                        skipSilenceEnabled = player.skipSilenceEnabled
                        addAnalyticsListener(PlaybackStatsListener(false, this@MusicService))
                    }
            },
            seconds = { if (dataStore.get(com.devxrohan.smusic.constants.CrossfadeEnabledKey, false)) dataStore.get(CrossfadeDurationKey, 6).coerceIn(1, 12) else 0 },
            volume = { playerVolume.value },
            allowed = { hasAudioFocus && !sleepTimer.isActive },
            skipSilence = { dataStore.get(SkipSilenceKey, false) },
            promote = { previous, incoming ->
                previous.removeListener(this)
                previous.removeListener(sleepTimer)
                musicOnlyQueue.close()
                player = incoming
                preparedEffects?.let {
                    djAudioProcessor = it.tailDj
                    spatialAudioProcessor = it.tailSpatial
                    eightDAudioProcessor = it.tailOrbit
                }
                preparedEffects = null
                sleepTimer.player = incoming
                incoming.addListener(sleepTimer)
                incoming.addListener(this)
                mediaSession.setPlayer(incoming)
                PlayerConnection.instance?.takeIf { it.service === this }?.onPlayerPromoted(previous)
                musicOnlyQueue = MusicOnlyQueueController(incoming, scope,
                    enabled = { dataStore.get(com.devxrohan.smusic.constants.PreferMusicOnlyKey, false) },
                    resolver = musicOnlyResolver, canReplaceCurrent = { queueLoadJob?.isActive != true })
                incoming.addListener(musicOnlyQueue)
                musicOnlyQueue.refresh()
                onMediaItemTransition(incoming.currentMediaItem, Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
                onTracksChanged(incoming.currentTracks)
                previous.release()
                updateSponsorSegments()
            },
        )
        player.addListener(overlapCrossfade)
        scope.launch {
            dataStore.data.map { prefs ->
                (prefs[SponsorBlockEnabledKey] ?: true) to (prefs[LowDataModeKey] ?: false)
            }.distinctUntilChanged().collect { (enabled, lowData) ->
                sponsorSegmentSkipper.update(
                    player, enabled && !isLowDataModeActive(lowData),
                )
            }
        }
        musicOnlyQueue = MusicOnlyQueueController(player, scope,
            enabled = { dataStore.get(com.devxrohan.smusic.constants.PreferMusicOnlyKey, false) }, resolver = musicOnlyResolver, canReplaceCurrent = { queueLoadJob?.isActive != true })
        player.addListener(musicOnlyQueue)
        loadAudioFxPreferences()

        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        setupAudioFocus()

        mediaLibrarySessionCallback.apply {
            toggleLike = ::toggleLike
            toggleLibrary = ::toggleLibrary
            resumePlayback = ::resumeSavedPlayback
            onPlaybackCommand = { stop ->
                clearInterruptedPlayback()
                if (stop) {
                    saveQueueToDisk()
                    scope.launch { stopForegroundAndSelf(saveSession = false) }
                }
            }
        }
        mediaSession =
            MediaLibrarySession
                .Builder(this, player, mediaLibrarySessionCallback)
                .setSessionActivity(
                    PendingIntent.getActivity(
                        this,
                        101,
                        Intent(this, MainActivity::class.java).setAction("com.devxrohan.smusic.OPEN_PLAYER"),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    ),
                ).setBitmapLoader(CoilBitmapLoader(this, scope))
                .build()
        player.repeatMode = dataStore.get(RepeatModeKey, REPEAT_MODE_OFF)

        addSession(mediaSession)

        connectivityManager = getSystemService()!!
        connectivityObserver = NetworkConnectivityObserver(this)

        // Observar conectividad de red
        scope.launch {
            connectivityObserver.networkStatus.collect { isConnected ->
                isNetworkConnected.value = isConnected
                if (isConnected && waitingForNetworkConnection.value) {
                    // Reintentar reproducción cuando vuelve la conexión
                    waitingForNetworkConnection.value = false
                    if (player.currentMediaItem != null && player.playWhenReady) {
                        player.prepare()
                        player.play()
                    }
                }
            }
        }

        playerVolume.collectLatest(scope) {
            overlapCrossfade.abort()
            player.volume = it
        }
        dataStore.data.map { (if (it[com.devxrohan.smusic.constants.CrossfadeEnabledKey] == true) it[CrossfadeDurationKey] ?: 6 else 0) to (it[com.devxrohan.smusic.constants.PreferMusicOnlyKey] ?: false) }
            .distinctUntilChanged().collect(scope) {
                overlapCrossfade.refresh()
                musicOnlyQueue.refresh()
            }

        playerVolume.debounce(1000).collect(scope) { volume ->
            dataStore.edit { settings ->
                settings[PlayerVolumeKey] = volume
            }
        }

        dataStore.data.map { it[AutoMixBetaKey] ?: true }
            .distinctUntilChanged()
            .collect(scope) { enabled ->
                if (!enabled) automixItems.value = emptyList()
            }

        currentSong.debounce(1000).collect(scope) { song ->
            updateNotification()
        }

        dataStore.data
            .map { it[com.devxrohan.smusic.constants.DiscordTokenKey] to (it[com.devxrohan.smusic.constants.EnableDiscordRPCKey] ?: true) }
            .distinctUntilChanged()
            .collectLatest(scope) { (token, enabled) ->
                if (token.isNullOrEmpty() || !enabled) return@collectLatest
                val rpc = com.devxrohan.smusic.utils.DiscordRPC(this, token)
                val details = dataStore.data
                    .map { it[com.devxrohan.smusic.constants.DiscordUseDetailsKey] ?: false }
                    .distinctUntilChanged()
                try {
                    combine(discordPlaybackRevision, details) { _, useDetails -> useDetails }
                        .collectLatest { useDetails ->
                            // Coalesce player events and cancel stale artwork lookups.
                            delay(250)
                            val active = player
                            val track = active.currentMetadata
                            if (track != null && active.playWhenReady && active.playbackState == Player.STATE_READY) {
                                rpc.updateSong(track, active.currentPosition, active.playbackParameters.speed, useDetails)
                            } else if (rpc.isRpcRunning()) {
                                rpc.stopActivity()
                            }
                        }
                } finally {
                    rpc.closeRPC()
                }
            }

        // Start the shared lyrics request when playback changes, before a lyrics view subscribes.
        currentMediaMetadata
            .distinctUntilChangedBy { it?.id }
            .collectLatest(scope) { mediaMetadata ->
                if (mediaMetadata != null) ensureLyricsFetched(mediaMetadata)
            }

        dataStore.data
            .map { it[SkipSilenceKey] ?: false }
            .distinctUntilChanged()
            .collect(scope) {
                overlapCrossfade.refreshSilenceGate()
            }

        combine(
            currentFormat,
            dataStore.data
                .map { it[AudioNormalizationKey] ?: true }
                .distinctUntilChanged(),
        ) { format, normalizeAudio ->
            format to normalizeAudio
        }.collectLatest(scope) { (format, normalizeAudio) ->
            setupLoudnessEnhancer()
        }

        if (dataStore.get(PersistentQueueKey, true)) {
            val restoreGeneration = queueLoadGeneration
            scope.launch(SilentHandler) {
                val session = withContext(Dispatchers.IO) {
                    runCatching { playbackSessionStore.read() }.onFailure { reportException(it) }.getOrNull()
                        ?: runCatching {
                            fun readLegacy(name: String): Any = filesDir.resolve(name).let { file ->
                                require(file.length() <= 16L * 1024 * 1024)
                                ObjectInputStream(file.inputStream()).use { it.readObject() }
                            }
                            val queue = readLegacy(PERSISTENT_QUEUE_FILE) as PersistQueue
                            val automix = runCatching { readLegacy(PERSISTENT_AUTOMIX_FILE) as PersistQueue }.getOrDefault(PersistQueue("automix", emptyList(), 0, 0))
                            val state = runCatching { readLegacy(PERSISTENT_PLAYER_STATE_FILE) as PersistPlayerState }
                                .getOrDefault(PersistPlayerState(false, Player.REPEAT_MODE_OFF, false, 1f, queue.position, queue.mediaItemIndex, STATE_IDLE))
                            PlaybackSessionStore.Session(queue, automix, state)
                        }.getOrNull()
                }
                if (!mediaButtonResuming && restoreGeneration == queueLoadGeneration && session != null &&
                    player.mediaItemCount == 0 && session.queue.items.isNotEmpty()) {
                    val saved = session.queue
                    val savedIndex = saved.mediaItemIndex.coerceIn(0, saved.items.lastIndex)
                    val available = saved.items.filterNot { it.id.startsWith("addon:") }
                    if (available.isEmpty()) return@launch
                    val restoredIndex = saved.items.take(savedIndex)
                        .count { !it.id.startsWith("addon:") }.coerceAtMost(available.lastIndex)
                    val restoredPosition =
                        if (saved.items[savedIndex].id.startsWith("addon:")) 0L else saved.position.coerceAtLeast(0)
                    val restored = saved.copy(items = available, mediaItemIndex = restoredIndex, position = restoredPosition)
                    automixItems.value = session.automix.items.filterNot { it.id.startsWith("addon:") }
                        .map { it.toMediaItem() }
                    val restoredQueue = if (session.entries.isNotEmpty() || session.shufflePlaylistId != null) {
                        val items = saved.items.mapIndexedNotNull { index, track ->
                            if (track.id.startsWith("addon:")) return@mapIndexedNotNull null
                            val entry = session.entries.getOrNull(index)
                            track.toMediaItem().restoreQueueFlags(entry?.manual == true, entry?.shuffleTrack)
                        }
                        val list = ListQueue(saved.title, items, restoredIndex, restoredPosition)
                        session.shufflePlaylistId?.let { PlaylistShuffleQueue(it, list) } ?: list
                    } else restored.toQueue()
                    playQueue(restoredQueue, playWhenReady = false, onLoaded = {
                        player.repeatMode = session.state.repeatMode.takeIf { it in 0..2 } ?: 0
                        player.shuffleModeEnabled = session.state.shuffleModeEnabled && session.shufflePlaylistId == null
                        if (player.shuffleModeEnabled && available.size == saved.items.size &&
                            session.shuffleOrder.size == player.mediaItemCount && session.shuffleOrder.isNotEmpty()
                        ) {
                            player.setShuffleOrder(DefaultShuffleOrder(session.shuffleOrder.toIntArray(), System.currentTimeMillis()))
                        }
                        playerVolume.value = session.state.volume.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
                        player.volume = playerVolume.value
                    })
                }
            }
        }

    }

    private fun setupAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            setupAudioFocusRequestOreo()
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun setupAudioFocusRequestOreo() {
        audioFocusRequest = android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setOnAudioFocusChangeListener(audioFocusChangeListener)
            .build()
    }

    private fun handleAudioFocusChange(focusChange: Int) {
        if (shuttingDown || !audioFocusRegistered) return
        if (focusChange != AudioManager.AUDIOFOCUS_GAIN && ::overlapCrossfade.isInitialized) overlapCrossfade.abort()
        when (focusChange) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasAudioFocus = true

                resumeInterruptedPlayback()

                player.volume = playerVolume.value

                lastAudioFocusState = focusChange
            }

            AudioManager.AUDIOFOCUS_LOSS -> {
                hasAudioFocus = false
                wasPlayingBeforeAudioFocusLoss = false

                if (player.playWhenReady) {
                    player.pause()
                }

                abandonAudioFocus()

                lastAudioFocusState = focusChange
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                hasAudioFocus = false
                if (player.playWhenReady) {
                    wasPlayingBeforeAudioFocusLoss = true
                    pausedIdleStopJob?.cancel()
                    pausedIdleStopJob = null
                    applyingFocusPause = true
                    try {
                        player.pause()
                    } finally {
                        applyingFocusPause = false
                    }
                }

                lastAudioFocusState = focusChange
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                hasAudioFocus = false
                if (player.isPlaying) {
                    player.volume = (playerVolume.value * 0.2f)
                }

                lastAudioFocusState = focusChange
            }

            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT -> {
                hasAudioFocus = true

                resumeInterruptedPlayback()

                player.volume = playerVolume.value

                lastAudioFocusState = focusChange
            }

            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK -> {
                hasAudioFocus = true

                player.volume = playerVolume.value

                lastAudioFocusState = focusChange
            }
        }
    }

    private fun resumeInterruptedPlayback() {
        if (!wasPlayingBeforeAudioFocusLoss) return
        wasPlayingBeforeAudioFocusLoss = false
        if (hasResumablePlayback()) player.play()
        else schedulePausedStopIfIdle()
    }

    private fun clearInterruptedPlayback() {
        if (!wasPlayingBeforeAudioFocusLoss) return
        wasPlayingBeforeAudioFocusLoss = false
        if (!player.playWhenReady) {
            abandonAudioFocus()
            schedulePausedStopIfIdle()
        }
    }

    private fun requestAudioFocus(): Boolean {
        if (hasAudioFocus) return true

        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            (audioFocusRequest as? android.media.AudioFocusRequest)?.let { request ->
                audioManager.requestAudioFocus(request)
            } ?: AudioManager.AUDIOFOCUS_REQUEST_FAILED
        } else {
            audioManager.requestAudioFocus(
                audioFocusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            )
        }

        hasAudioFocus = (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        if (hasAudioFocus) audioFocusRegistered = true
        return hasAudioFocus
    }

    private fun abandonAudioFocus() {
        if (audioFocusRegistered) {
            audioFocusRegistered = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                (audioFocusRequest as? android.media.AudioFocusRequest)?.let { request ->
                    audioManager.abandonAudioFocusRequest(request)
                }
            } else {
                audioManager.abandonAudioFocus(audioFocusChangeListener)
            }
        }
        hasAudioFocus = false
    }

    fun hasAudioFocusForPlayback(): Boolean {
        return hasAudioFocus
    }

    private fun waitOnNetworkError() {
        waitingForNetworkConnection.value = true
    }

    private fun skipOnError() {
        /** Advance past playback errors within the retry budget; require user action after repeated failures. */
        consecutivePlaybackErr += 2
        val nextWindowIndex = player.nextMediaItemIndex

        if (consecutivePlaybackErr <= MAX_CONSECUTIVE_ERR && nextWindowIndex != C.INDEX_UNSET) {
            player.seekTo(nextWindowIndex, C.TIME_UNSET)
            player.prepare()
            player.play()
            return
        }

        player.pause()
        consecutivePlaybackErr = 0
    }

    private fun stopOnError() {
        player.pause()
    }

    private fun updateNotification() {
        if (shuttingDown) return
        mediaSession.setCustomLayout(
            listOf(
                CommandButton
                    .Builder()
                    .setDisplayName(
                        getString(
                            if (currentSong.value?.song?.liked ==
                                true
                            ) {
                                R.string.action_remove_like
                            } else {
                                R.string.action_like
                            },
                        ),
                    )
                    .setIconResId(if (currentSong.value?.song?.liked == true) R.drawable.favorite else R.drawable.favorite_border)
                    .setSessionCommand(CommandToggleLike)
                    .setEnabled(currentSong.value != null)
                    .build(),
                CommandButton
                    .Builder()
                    .setDisplayName(
                        getString(
                            when (player.repeatMode) {
                                REPEAT_MODE_OFF -> R.string.repeat_mode_off
                                REPEAT_MODE_ONE -> R.string.repeat_mode_one
                                REPEAT_MODE_ALL -> R.string.repeat_mode_all
                                else -> throw IllegalStateException()
                            },
                        ),
                    ).setIconResId(
                        when (player.repeatMode) {
                            REPEAT_MODE_OFF -> R.drawable.repeat
                            REPEAT_MODE_ONE -> R.drawable.repeat_one_on
                            REPEAT_MODE_ALL -> R.drawable.repeat_on
                            else -> throw IllegalStateException()
                        },
                    ).setSessionCommand(CommandToggleRepeatMode)
                    .build(),
                CommandButton
                    .Builder()
                    .setDisplayName(getString(if (player.shuffleModeEnabled) R.string.action_shuffle_off else R.string.action_shuffle_on))
                    .setIconResId(if (player.shuffleModeEnabled) R.drawable.shuffle_on else R.drawable.shuffle)
                    .setSessionCommand(CommandToggleShuffle)
                    .build(),
            ),
        )
    }

    private val relatedTrackRequests = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private suspend fun recoverSong(
        mediaId: String,
        playbackData: YTPlayerUtils.PlaybackData? = null
    ) {
        val song = database.song(mediaId).first()
        val mediaMetadata = withContext(Dispatchers.Main) {
            player.findNextMediaItemById(mediaId)?.metadata
        } ?: return
        val duration = song?.song?.duration?.takeIf { it != -1 }
            ?: mediaMetadata.duration.takeIf { it != -1 }
            ?: (playbackData?.videoDetails ?: YTPlayerUtils.playerResponseForMetadata(mediaId)
                .getOrNull()?.videoDetails)?.lengthSeconds?.toInt()
            ?: -1
        database.query {
            if (song == null) insert(mediaMetadata.copy(duration = duration))
            else if (song.song.duration == -1) update(song.song.copy(duration = duration))
        }
        if (!relatedTrackRequests.add(mediaId)) return
        try {
            if (database.hasRelatedSongs(mediaId)) return
            val relatedEndpoint =
                YouTube.next(WatchEndpoint(videoId = mediaId)).getOrNull()?.relatedEndpoint
                    ?: return
            val relatedPage = YouTube.related(relatedEndpoint).getOrNull() ?: return
            database.withTransaction {
                relatedPage.songs.forEach { item ->
                    val track = item.toMediaMetadata()
                    insert(track)
                    insert(RelatedSongMap(songId = mediaId, relatedSongId = track.id))
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Timber.tag(TAG).w(failure, "Could not cache related tracks")
        } finally {
            relatedTrackRequests.remove(mediaId)
        }
    }

    private var queueSelectionJob: Job? = null
    private var manualRecordingTransition: String? = null

    fun chooseCurrentRecording(originalId: String, track: MediaMetadata): Boolean {
        val active = player
        val original = active.currentMediaItem ?: return false
        if (original.mediaId != originalId || queueLoadJob?.isActive == true) return false
        queueSelectionJob?.cancel()
        val index = active.currentMediaItemIndex
        val shouldPlay = active.playWhenReady
        preferredRecordings.remember(originalId, track)
        manualRecordingTransition = track.id
        active.replaceMediaItem(index, track.toMediaItem().retainQueueExtras(original))
        active.seekToDefaultPosition(index)
        active.prepare()
        active.playWhenReady = shouldPlay
        return true
    }

    private fun preferredRecording(item: MediaItem): MediaItem {
        if (!preferredRecordings.hasPreference(item.mediaId)) return item
        val scheme = item.localConfiguration?.uri?.scheme
        if (scheme == "file" || scheme == "content" || downloadCache.isCached(item.mediaId, 0, 1)) return item
        return preferredRecordings.resolve(item, dataStore.get(HideExplicitKey, false))
    }

    fun playQueuedItem(index: Int) {
        if (index !in 0 until player.mediaItemCount) return
        queueSelectionJob?.cancel()
        val active = player
        val original = active.getMediaItemAt(index)
        queueSelectionJob = scope.launch {
            val key = com.devxrohan.smusic.constants.PreferMusicOnlyKey
            val preferred = preferredRecording(original)
            val answer = if (preferred === original && dataStore.get(key, false)) musicOnlyResolver.resolve(original) else preferred
            if (player !== active || index >= active.mediaItemCount) return@launch
            val queued = active.getMediaItemAt(index)
            if (queued !== original && queued.mediaId != answer.mediaId) return@launch
            if (queued === original && answer.mediaId != original.mediaId &&
                (preferred !== original || dataStore.get(key, false))) {
                active.replaceMediaItem(index, answer)
            }
            active.seekToDefaultPosition(index)
            active.play()
        }
    }

    fun playQueue(
        queue: Queue,
        playWhenReady: Boolean = true,
        onLoaded: (() -> Unit)? = null,
    ) {
        val radioSeed = (queue as? YouTubeQueue)?.radioSeed
        var effectiveQueue = if (radioSeed != null)
            com.devxrohan.smusic.playback.queues.PulseRadioQueue(radioSeed, pulseEngine, database, dataStore) else queue
        queueSelectionJob?.cancel()
        queueLoadJob?.cancel()
        pendingResumeShuffleOrder = null
        val loadGeneration = ++queueLoadGeneration
        queueHeardIds.clear()
        queueHeardRecordings.clear()
        queuePageLoadInProgress = false
        currentQueue = effectiveQueue
        currentShuffleTrack = null
        queueTitle = null
        val isPermanentShuffle = dataStore.get(PermanentShuffleKey, false)
        player.shuffleModeEnabled = isPermanentShuffle && queue !is PlaylistShuffleQueue
        if (queue is PlaylistShuffleQueue) player.repeatMode = Player.REPEAT_MODE_OFF
        val selectionSeed = (queue as? YouTubeQueue)?.selectionSeed ?: effectiveQueue.preloadItem
        val selectedItem = selectionSeed?.toMediaItem()
        val preferredSeed = selectedItem?.let(::preferredRecording)?.takeIf { it !== selectedItem }
        val selectedVideo = selectedItem?.takeIf {
            preferredSeed == null &&
            dataStore.get(com.devxrohan.smusic.constants.PreferMusicOnlyKey, false) && musicOnlyResolver.canResolve(it)
        }
        val usePreload = selectedVideo != null || preferredSeed != null || effectiveQueue.preloadItem != null
        if (selectedVideo != null) {
            player.stop()
            player.setMediaItem(selectedVideo)
            player.playWhenReady = playWhenReady
        }
        if (usePreload && selectedVideo == null) {
            player.setMediaItem(preferredSeed ?: preferredRecording(effectiveQueue.preloadItem!!.toMediaItem()))
            player.prepare()
            player.playWhenReady = playWhenReady
        }
        queueLoadJob = scope.launch(SilentHandler) {
            if (selectionSeed != null && selectedVideo != null) {
                val audioSeed = musicOnlyResolver.resolve(selectedVideo).metadata
                if (loadGeneration != queueLoadGeneration) return@launch
                val selected = audioSeed?.takeIf {
                    dataStore.get(com.devxrohan.smusic.constants.PreferMusicOnlyKey, false)
                } ?: selectionSeed
                if (selected.id != selectionSeed.id) player.setMediaItem(selected.toMediaItem())
                player.prepare()
                if (radioSeed != null && audioSeed != null && audioSeed.id != selectionSeed.id &&
                    dataStore.get(com.devxrohan.smusic.constants.PreferMusicOnlyKey, false)) {
                    effectiveQueue = com.devxrohan.smusic.playback.queues.PulseRadioQueue(audioSeed, pulseEngine, database, dataStore)
                    currentQueue = effectiveQueue
                }
            }
            var initialStatus =
                withContext(Dispatchers.IO) {
                    effectiveQueue.getInitialStatus().filterExplicit(dataStore.get(HideExplicitKey, false))
                }
            if (!usePreload && initialStatus.position == 0L) {
                initialStatus = initialStatus.copy(items = initialStatus.items.map(::preferredRecording))
            }
            if (!usePreload && dataStore.get(com.devxrohan.smusic.constants.PreferMusicOnlyKey, false) && initialStatus.items.isNotEmpty() && initialStatus.position == 0L) {
                val index = initialStatus.mediaItemIndex.coerceIn(initialStatus.items.indices)
                val original = initialStatus.items[index]
                val resolved = musicOnlyResolver.resolve(original)
                if (resolved.mediaId != original.mediaId && dataStore.get(com.devxrohan.smusic.constants.PreferMusicOnlyKey, false))
                    initialStatus = initialStatus.copy(items = initialStatus.items.toMutableList().apply { set(index, resolved) })
            }
            if (loadGeneration != queueLoadGeneration || currentQueue !== effectiveQueue) return@launch
            if (usePreload && player.playbackState == STATE_IDLE) return@launch
            if (initialStatus.title != null) {
                queueTitle = initialStatus.title
            }
            if (initialStatus.items.isEmpty()) return@launch
            if (usePreload) {
                val currentId = player.currentMediaItem?.mediaId
                val seedIndex = initialStatus.items.indexOfFirst { it.mediaId == currentId }.takeIf { it >= 0 }
                    ?: initialStatus.items.indexOfFirst { it.mediaId == selectionSeed?.id }
                player.addMediaItems(
                    0,
                    initialStatus.items.subList(0, seedIndex.coerceAtLeast(0)).map(::preferredRecording)
                )
                player.addMediaItems(
                    initialStatus.items.subList(
                        seedIndex + 1,
                        initialStatus.items.size
                    ).map(::preferredRecording)
                )
            } else {
                player.setMediaItems(
                    initialStatus.items,
                    if (initialStatus.mediaItemIndex >
                        0
                    ) {
                        initialStatus.mediaItemIndex
                    } else {
                        0
                    },
                    initialStatus.position,
                )
                player.prepare()
                player.playWhenReady = playWhenReady
            }
            if (isPermanentShuffle) {
                refreshShuffleOrderIfNeeded()
            }
            if (loadGeneration == queueLoadGeneration && currentQueue === effectiveQueue) onLoaded?.invoke()
        }
    }

    fun startRadioSeamlessly() {
        val currentMediaMetadata = player.currentMetadata ?: return

        // Guardar canción actual
        val currentSong = player.currentMediaItem

        // Remover otras canciones de la cola
        if (player.currentMediaItemIndex > 0) {
            player.removeMediaItems(0, player.currentMediaItemIndex)
        }
        if (player.currentMediaItemIndex < player.mediaItemCount - 1) {
            player.removeMediaItems(player.currentMediaItemIndex + 1, player.mediaItemCount)
        }

        val generation = ++queueLoadGeneration
        queuePageLoadInProgress = false
        queueLoadJob?.cancel()
        queueHeardIds.clear()
        queueHeardRecordings.clear()
        queueHeardIds.add(currentMediaMetadata.id)
        val radioQueue = com.devxrohan.smusic.playback.queues.PulseRadioQueue(currentMediaMetadata, pulseEngine, database, dataStore)
        currentQueue = radioQueue
        scope.launch(SilentHandler) {
            val initialStatus = radioQueue.getInitialStatus()
            if (generation != queueLoadGeneration || currentQueue !== radioQueue) return@launch
            if (initialStatus.title != null) queueTitle = initialStatus.title
            val occupied = if (dataStore.get(com.devxrohan.smusic.constants.AvoidQueueRepeatsKey, true)) queueHeardIds else emptySet()
            val continuation = com.devxrohan.smusic.playback.queues.QueueContinuationPolicy.unseen(
                initialStatus.items.filter { it.mediaId != currentMediaMetadata.id }, occupied) { it.mediaId }
            player.addMediaItems(continuation)
        }
    }

    fun getAutomixAlbum(albumId: String) {
        scope.launch(SilentHandler) {
            YouTube
                .album(albumId)
                .onSuccess {
                    getAutomix(it.album.playlistId)
                }
        }
    }

    fun getAutomix(playlistId: String) {
        if (dataStore.get(AutoMixBetaKey, true) && dataStore[SimilarContent] == true &&
            !(dataStore.get(DisableLoadMoreWhenRepeatAllKey, false) && player.repeatMode == REPEAT_MODE_ALL)) {
            scope.launch(SilentHandler) {
                YouTube
                    .next(WatchEndpoint(playlistId = playlistId))
                    .onSuccess {
                        YouTube
                            .next(WatchEndpoint(playlistId = it.endpoint.playlistId))
                            .onSuccess {
                                val mixItems = it.items.map { song -> song.toMediaItem() }
                                automixItems.value = mixItems
                                // Pulse AutoMix: reorder by taste/session continuity; falls back to the original list.
                                val seedMetadata = player.currentMediaItem?.metadata
                                scope.launch(Dispatchers.IO) {
                                    val ranked = pulseEngine.rankForRadio(
                                        items = mixItems,
                                        idOf = { mi -> mi.mediaId },
                                        artistIdsOf = { mi -> mi.metadata?.artists?.mapNotNull { a -> a.id }.orEmpty() },
                                        seedId = seedMetadata?.id,
                                        seedArtistIds = seedMetadata?.artists?.mapNotNull { a -> a.id }.orEmpty(),
                                    )
                                    if (ranked !== mixItems) automixItems.value = ranked
                                }
                            }
                    }
            }
        }
    }

    fun addToQueueAutomix(
        item: MediaItem,
        position: Int,
    ) {
        automixItems.value =
            automixItems.value.toMutableList().apply {
                removeAt(position)
            }
        addToQueue(listOf(item))
    }

    fun playNextAutomix(
        item: MediaItem,
        position: Int,
    ) {
        automixItems.value =
            automixItems.value.toMutableList().apply {
                removeAt(position)
            }
        playNext(listOf(item))
    }

    fun clearAutomix() {
        automixItems.value = emptyList()
    }

    internal fun filterPlaylistShuffleItems(items: List<MediaItem>) =
        items.filterExplicit(dataStore.get(HideExplicitKey, false))

    fun playNext(items: List<MediaItem>) = insertUpcoming(items, appendManual = false)

    fun addToQueue(items: List<MediaItem>) = insertUpcoming(items, appendManual = true)

    private fun insertUpcoming(items: List<MediaItem>, appendManual: Boolean) {
        if (items.isEmpty()) return
        val entries = items.map(MediaItem::asManualQueueEntry)
        if (player.mediaItemCount == 0 || player.playbackState == STATE_IDLE) {
            playQueue(ListQueue(items = entries), playWhenReady = !appendManual || player.playWhenReady)
            return
        }

        val timeline = player.currentTimeline
        val shuffled = player.shuffleModeEnabled
        val playbackOrder = timeline.playbackOrder(shuffled)
        val current = player.currentMediaItemIndex
        val orderIndex = playbackOrder.indexOf(current)
        if (orderIndex == -1) return
        val next = orderIndex + 1
        val anchor = if (appendManual) {
            playbackOrder.drop(next).takeWhile { player.getMediaItemAt(it).isManualQueueEntry }.size + next
        } else next
        val insertIndex = when {
            !shuffled -> anchor
            !appendManual -> current + 1
            else -> (current + 1 until player.mediaItemCount)
                .firstOrNull { !player.getMediaItemAt(it).isManualQueueEntry } ?: player.mediaItemCount
        }

        player.addMediaItems(insertIndex, entries)
        if (shuffled) {
            val newOrder = playbackOrder.map { if (it >= insertIndex) it + entries.size else it }.toMutableList()
            newOrder.addAll(anchor, (insertIndex until insertIndex + entries.size).toList())
            player.setShuffleOrder(DefaultShuffleOrder(newOrder.toIntArray(), System.currentTimeMillis()))
        }
        if (player.playbackState == Player.STATE_ENDED) player.prepare()
    }

    private fun toggleLibrary() {
        database.query {
            currentSong.value?.let {
                update(it.song.toggleLibrary())
            }
        }
    }

    fun toggleLike() {
        database.query {
            currentSong.value?.let {
                update(it.song.toggleLike())
                // Pulse: an explicit like is a strong positive (an unlike just clears it).
                val likedNow = !it.song.liked
                scope.launch(Dispatchers.IO) { pulseEngine.onFavorite(it, likedNow) }
            }
        }
    }

    private fun setupLoudnessEnhancer() {
        val audioSessionId = player.audioSessionId

        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId <= 0) {
            Log.w(TAG, "setupLoudnessEnhancer: invalid audioSessionId ($audioSessionId), cannot create effect yet")
            return
        }

        // The effect belongs to an audio session. Recreate it whenever ExoPlayer moves to a
        // different session; otherwise normalization silently stops working after transitions.
        if (loudnessEnhancer == null || loudnessEnhancerSessionId != audioSessionId) {
            releaseLoudnessEnhancer()
            try {
                loudnessEnhancer = LoudnessEnhancer(audioSessionId)
                loudnessEnhancerSessionId = audioSessionId
                Log.d(TAG, "LoudnessEnhancer created for sessionId=$audioSessionId")
            } catch (e: Exception) {
                reportException(e)
                loudnessEnhancer = null
                loudnessEnhancerSessionId = C.AUDIO_SESSION_ID_UNSET
                return
            }
        }

        scope.launch {
            try {
                val currentMediaId = withContext(Dispatchers.Main) {
                    player.currentMediaItem?.mediaId
                }

                val normalizeAudio = withContext(Dispatchers.IO) {
                    dataStore.data.map { it[AudioNormalizationKey] ?: true }.first()
                }

                if (normalizeAudio && currentMediaId != null) {
                    val format = withContext(Dispatchers.IO) {
                        database.format(currentMediaId).first()
                    }

                    val loudnessDb = format?.loudnessDb

                    withContext(Dispatchers.Main) {
                        if (loudnessDb != null) {
                            // YouTube loudnessDb is the measured track loudness. Normalize toward
                            // a practical -14 LUFS-like target instead of boosting every negative value.
                            val targetGain = ((-14.0 - loudnessDb) * 100.0).toInt()
                            val clampedGain = targetGain.coerceIn(MIN_GAIN_MB, MAX_GAIN_MB)
                            try {
                                loudnessEnhancer?.setTargetGain(clampedGain)
                                loudnessEnhancer?.enabled = true
                                Log.d(TAG, "LoudnessEnhancer gain applied: $clampedGain mB")
                            } catch (e: Exception) {
                                reportException(e)
                                releaseLoudnessEnhancer()
                            }
                        } else {
                            loudnessEnhancer?.enabled = false
                            Log.w(TAG, "setupLoudnessEnhancer: loudnessDb is null, enhancer disabled")
                        }
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        loudnessEnhancer?.enabled = false
                        Log.d(TAG, "setupLoudnessEnhancer: normalization disabled or mediaId unavailable")
                    }
                }
            } catch (e: Exception) {
                reportException(e)
                releaseLoudnessEnhancer()
            }
        }
    }

    private fun releaseLoudnessEnhancer() {
        try {
            loudnessEnhancer?.release()
            Log.d(TAG, "LoudnessEnhancer released")
        } catch (e: Exception) {
            reportException(e)
            Log.e(TAG, "Error releasing LoudnessEnhancer: ${e.message}")
        } finally {
            loudnessEnhancer = null
            loudnessEnhancerSessionId = C.AUDIO_SESSION_ID_UNSET
        }
    }

    private fun loadAudioFxPreferences() {
        scope.launch {
            runCatching {
                val p = dataStore.data.first()
                bypassAllAudioEffects.value = p[BypassAllAudioEffectsKey] ?: false
                audioFxAndDjEnabled.value = p[AudioFxAndDjEnabledKey] ?: false
                audioBoostEnabled.value = p[AudioBoostEnabledKey] ?: false
                audioBoostPercent.value = (p[AudioBoostPercentKey] ?: 100).coerceIn(100, 200)
                echoEnabled.value = p[EchoEnabledKey] ?: false
                echoDelayMs.value = (p[EchoDelayMsKey] ?: 280).coerceIn(20, 1000)
                echoFeedback.value = (p[EchoFeedbackKey] ?: .40f).coerceIn(0f, .85f)
                echoWetMix.value = (p[EchoWetMixKey] ?: 0f).coerceIn(0f, 1f)
                echoPingPong.value = p[EchoPingPongKey] ?: false
                djFilterSweep.value = (p[DjFilterSweepKey] ?: 0f).coerceIn(-1f, 1f)
                djFlangerEnabled.value = p[DjFlangerEnabledKey] ?: false
                djFlangerRate.value = (p[DjFlangerRateKey] ?: .5f).coerceIn(.1f, 4f)
                djFlangerDepth.value = (p[DjFlangerDepthKey] ?: 0f).coerceIn(0f, 1f)
                djSaturation.value = (p[DjSaturationKey] ?: 0f).coerceIn(0f, 1f)
                djTempoSpeed.value = (p[DjTempoSpeedKey] ?: 1f).coerceIn(.5f, 2f)
                djPitch.value = (p[DjPitchKey] ?: 1f).coerceIn(.5f, 2f)
                djTurntableLinked.value = p[DjTurntableLinkedKey] ?: false
                eightDEnabled.value = p[EightDEnabledKey] ?: false
                eightDLevel.value = (p[EightDLevelKey] ?: 8).coerceIn(1, 16)
                spatialSoundEnabled.value = p[SpatialSoundEnabledKey] ?: false
                djBassCutHz.value = p[DjBassCutHzKey] ?: 0f
                djWowDepth.value = p[DjWowDepthKey] ?: 0f
                djVinylNoiseLevel.value = p[DjVinylNoiseLevelKey] ?: 0f
                djPumpDepth.value = p[DjPumpDepthKey] ?: 0f
                djBassShelfGain.value = p[DjBassShelfGainKey] ?: 0f
                syncDjProcessor()
                applyAudioFxEnableState()
                // Restore player tempo and pitch alongside processor state when selecting a preset.
                if (::player.isInitialized && audioFxAndDjEnabled.value && !bypassAllAudioEffects.value) {
                    runCatching {
                        player.playbackParameters = androidx.media3.common.PlaybackParameters(
                            djTempoSpeed.value,
                            djPitch.value
                        )
                    }
                }
            }
        }
    }

    private fun syncDjProcessor() {
        djAudioProcessor.echoEnabled = echoEnabled.value
        djAudioProcessor.echoDelayMs = echoDelayMs.value
        djAudioProcessor.echoFeedback = echoFeedback.value
        djAudioProcessor.echoWetMix = echoWetMix.value
        djAudioProcessor.echoPingPong = echoPingPong.value
        djAudioProcessor.filterSweep = djFilterSweep.value
        djAudioProcessor.flangerEnabled = djFlangerEnabled.value
        djAudioProcessor.flangerRate = djFlangerRate.value
        djAudioProcessor.flangerDepth = djFlangerDepth.value
        djAudioProcessor.saturation = djSaturation.value
        djAudioProcessor.enabled = audioFxAndDjEnabled.value && !bypassAllAudioEffects.value
        djAudioProcessor.bypass = bypassAllAudioEffects.value
        spatialAudioProcessor.bypass = bypassAllAudioEffects.value
        eightDAudioProcessor.bypass = bypassAllAudioEffects.value
        eightDAudioProcessor.level = eightDLevel.value
        eightDAudioProcessor.enabled = audioFxAndDjEnabled.value && !bypassAllAudioEffects.value && eightDEnabled.value
        spatialAudioProcessor.enabled = audioFxAndDjEnabled.value && !bypassAllAudioEffects.value && spatialSoundEnabled.value
        djAudioProcessor.bassCutHz = djBassCutHz.value
        djAudioProcessor.wowDepth = djWowDepth.value
        djAudioProcessor.vinylNoiseLevel = djVinylNoiseLevel.value
        djAudioProcessor.pumpDepth = djPumpDepth.value
        djAudioProcessor.bassShelfGain = djBassShelfGain.value
    }

    private fun applyAudioFxEnableState() {
        syncDjProcessor()
        if (bypassAllAudioEffects.value) {
            djAudioProcessor.resetFx()
            spatialAudioProcessor.enabled = false
            eightDAudioProcessor.enabled = false
            runCatching { equalizer?.enabled = false }
            equalizerState.value = equalizerState.value.copy(enabled = false)
            runCatching { player.playbackParameters = androidx.media3.common.PlaybackParameters.DEFAULT }
            djTempoSpeed.value = 1f
            djPitch.value = 1f
            djTurntableLinked.value = false
            audioBoostEnabled.value = false
            runCatching { audioBoostEnhancer?.enabled = false }
        } else {
            applyAudioBoost()
            runCatching {
                val eqEnabled = dataStore.get(EqualizerEnabledKey, false)
                equalizer?.enabled = eqEnabled
                equalizerState.value = equalizerState.value.copy(enabled = eqEnabled)
            }
        }
    }

    fun ensureVisualizer() {
        visualizerManager.isPlaying = player.isPlaying
        visualizerManager.start(player.audioSessionId)
    }

    fun setAudioBoostEnabled(enabled: Boolean) {
        if (bypassAllAudioEffects.value && enabled) return
        audioBoostEnabled.value = enabled
        applyAudioBoost()
        scope.launch { dataStore.edit { it[AudioBoostEnabledKey] = enabled } }
    }

    fun setAudioBoostPercent(percent: Int) {
        val value = percent.coerceIn(100, 200)
        audioBoostPercent.value = value
        applyAudioBoost()
        scope.launch { dataStore.edit { it[AudioBoostPercentKey] = value } }
    }

    private fun applyAudioBoost() {
        if (!::player.isInitialized) return
        val session = player.audioSessionId
        if (session <= 0 || session == C.AUDIO_SESSION_ID_UNSET) return
        runCatching {
            if (audioBoostEnhancer == null || audioBoostSessionId != session) {
                runCatching { audioBoostEnhancer?.release() }
                audioBoostEnhancer = LoudnessEnhancer(session)
                audioBoostSessionId = session
            }
            val enabled = audioBoostEnabled.value && !bypassAllAudioEffects.value && audioBoostPercent.value > 100
            audioBoostEnhancer?.setTargetGain(((audioBoostPercent.value - 100) * 100).coerceIn(0, 10000))
            audioBoostEnhancer?.enabled = enabled
        }.onFailure { Timber.w(it, "Could not apply Audio FX master boost") }
    }

    private fun persistFx(block: suspend androidx.datastore.preferences.core.MutablePreferences.() -> Unit) {
        scope.launch { dataStore.edit { block(it) } }
    }

    fun setEchoEnabled(v: Boolean) { echoEnabled.value=v; djAudioProcessor.echoEnabled=v; persistFx { this[EchoEnabledKey]=v } }
    fun setEchoDelayMs(v: Int) { val x=v.coerceIn(20,1000); echoDelayMs.value=x; djAudioProcessor.echoDelayMs=x; persistFx { this[EchoDelayMsKey]=x } }
    fun setEchoFeedback(v: Float) { val x=v.coerceIn(0f,.85f); echoFeedback.value=x; djAudioProcessor.echoFeedback=x; persistFx { this[EchoFeedbackKey]=x } }
    fun setEchoWetMix(v: Float) { val x=v.coerceIn(0f,1f); echoWetMix.value=x; djAudioProcessor.echoWetMix=x; persistFx { this[EchoWetMixKey]=x } }
    fun setEchoPingPong(v: Boolean) { echoPingPong.value=v; djAudioProcessor.echoPingPong=v; persistFx { this[EchoPingPongKey]=v } }
    fun setDjFilterSweep(v: Float) { val x=v.coerceIn(-1f,1f); djFilterSweep.value=x; djAudioProcessor.filterSweep=x; persistFx { this[DjFilterSweepKey]=x } }
    fun setDjFlangerEnabled(v: Boolean) { djFlangerEnabled.value=v; djAudioProcessor.flangerEnabled=v; persistFx { this[DjFlangerEnabledKey]=v } }
    fun setDjFlangerRate(v: Float) { val x=v.coerceIn(.1f,4f); djFlangerRate.value=x; djAudioProcessor.flangerRate=x; persistFx { this[DjFlangerRateKey]=x } }
    fun setDjFlangerDepth(v: Float) { val x=v.coerceIn(0f,1f); djFlangerDepth.value=x; djAudioProcessor.flangerDepth=x; persistFx { this[DjFlangerDepthKey]=x } }
    fun setDjSaturation(v: Float) { val x=v.coerceIn(0f,1f); djSaturation.value=x; djAudioProcessor.saturation=x; persistFx { this[DjSaturationKey]=x } }
    fun setDjTempoAndPitch(speed: Float, pitch: Float) {
        val sp=speed.coerceIn(.5f,2f); val pi=pitch.coerceIn(.5f,2f)
        djTempoSpeed.value=sp; djPitch.value=pi
        if (::player.isInitialized && !bypassAllAudioEffects.value) player.playbackParameters=androidx.media3.common.PlaybackParameters(sp,pi)
        persistFx { this[DjTempoSpeedKey]=sp; this[DjPitchKey]=pi }
    }
    fun setDjTurntableLinked(v: Boolean) { djTurntableLinked.value=v; if(v) setDjTempoAndPitch(djTempoSpeed.value,djTempoSpeed.value); persistFx { this[DjTurntableLinkedKey]=v } }
    fun setEightDEnabled(v: Boolean) {
        eightDEnabled.value = v
        eightDAudioProcessor.enabled = v && audioFxAndDjEnabled.value && !bypassAllAudioEffects.value
        persistFx { this[EightDEnabledKey] = v }
    }
    fun setEightDLevel(v: Int) {
        val x = v.coerceIn(1, 16)
        eightDLevel.value = x
        eightDAudioProcessor.level = x
        persistFx { this[EightDLevelKey] = x }
    }
    fun setSpatialSoundEnabled(v: Boolean) {
        spatialSoundEnabled.value = v
        spatialAudioProcessor.enabled = v && audioFxAndDjEnabled.value && !bypassAllAudioEffects.value
        persistFx { this[SpatialSoundEnabledKey] = v }
    }
    fun setDjBassCutHz(v: Float) {
        djBassCutHz.value = v
        djAudioProcessor.bassCutHz = v
        persistFx { this[DjBassCutHzKey] = v }
    }
    fun setDjWowDepth(v: Float) {
        djWowDepth.value = v
        djAudioProcessor.wowDepth = v
        persistFx { this[DjWowDepthKey] = v }
    }
    fun setDjVinylNoiseLevel(v: Float) {
        djVinylNoiseLevel.value = v
        djAudioProcessor.vinylNoiseLevel = v
        persistFx { this[DjVinylNoiseLevelKey] = v }
    }
    fun setDjPumpDepth(v: Float) {
        djPumpDepth.value = v
        djAudioProcessor.pumpDepth = v
        persistFx { this[DjPumpDepthKey] = v }
    }
    fun setDjBassShelfGain(v: Float) {
        djBassShelfGain.value = v
        djAudioProcessor.bassShelfGain = v
        persistFx { this[DjBassShelfGainKey] = v }
    }
    fun setAudioFxAndDjEnabled(v: Boolean) {
        audioFxAndDjEnabled.value=v
        djAudioProcessor.enabled=v && !bypassAllAudioEffects.value
        eightDAudioProcessor.enabled = v && !bypassAllAudioEffects.value && eightDEnabled.value
        spatialAudioProcessor.enabled = v && !bypassAllAudioEffects.value && spatialSoundEnabled.value
        if(!v) resetAudioFx()
        persistFx { this[AudioFxAndDjEnabledKey]=v }
    }
    fun setBypassAllAudioEffects(v: Boolean) { bypassAllAudioEffects.value=v; applyAudioFxEnableState(); persistFx { this[BypassAllAudioEffectsKey]=v } }
    fun resetDjFx() {
        setEchoEnabled(false); setEchoDelayMs(280); setEchoFeedback(.40f); setEchoWetMix(0f); setEchoPingPong(false)
        setDjFilterSweep(0f); setDjFlangerEnabled(false); setDjFlangerRate(.5f); setDjFlangerDepth(0f); setDjSaturation(0f)
        setDjTurntableLinked(false); setDjTempoAndPitch(1f,1f); setEightDEnabled(false); setEightDLevel(8); setSpatialSoundEnabled(false)
        setDjBassCutHz(0f); setDjWowDepth(0f); setDjVinylNoiseLevel(0f); setDjPumpDepth(0f); setDjBassShelfGain(0f)
        djAudioProcessor.resetFx()
        // Keep the master FX state synchronized after resetting the processor.
        djAudioProcessor.enabled = audioFxAndDjEnabled.value && !bypassAllAudioEffects.value
        setAudioStudioBass(0)
    }
    fun applyDjPreset(preset: DjPreset) {
        if (bypassAllAudioEffects.value) return
        // Same reasoning as resetDjFx() above -- state sync only.
        djAudioProcessor.enabled = audioFxAndDjEnabled.value && !bypassAllAudioEffects.value
        // Disable the independent native BassBoost before applying an in-chain bass preset.
        setAudioStudioBass(0)
        when (preset) {
            DjPreset.DEFAULT -> resetDjFx()
            // Use in-chain bass gain so saturation and the peak limiter can constrain the boosted
            // signal.
            DjPreset.CLUB_BOOTH -> { setEchoEnabled(true); setEchoDelayMs(180); setEchoFeedback(.24f); setEchoWetMix(.28f); setEchoPingPong(true); setDjFilterSweep(-.15f); setDjSaturation(.08f); setAudioBoostPercent(100); setAudioBoostEnabled(false); setDjBassShelfGain(.12f); setDjPumpDepth(.12f); setDjTempoAndPitch(1f,1f); setEightDEnabled(false); setSpatialSoundEnabled(false); setDjBassCutHz(0f); setDjWowDepth(0f); setDjVinylNoiseLevel(0f) }
            // Keep echo wet gain below the dry vocal to avoid a doubled voice on short delays.
            DjPreset.SLOWED_REVERB -> { setEchoEnabled(true); setEchoDelayMs(380); setEchoFeedback(.42f); setEchoWetMix(.25f); setEchoPingPong(true); setDjFilterSweep(-.25f); setDjSaturation(.06f); setDjTurntableLinked(true); setDjTempoAndPitch(.85f,.85f); setEightDEnabled(false); setSpatialSoundEnabled(false); setDjBassCutHz(0f); setDjWowDepth(0f); setDjVinylNoiseLevel(0f); setDjPumpDepth(0f); setDjBassShelfGain(0f) }
            DjPreset.NIGHTCORE -> { setEchoEnabled(false); setDjFilterSweep(.20f); setDjSaturation(.04f); setDjTurntableLinked(true); setDjTempoAndPitch(1.25f,1.25f); setEightDEnabled(false); setSpatialSoundEnabled(false); setDjBassCutHz(0f); setDjWowDepth(0f); setDjVinylNoiseLevel(0f); setDjPumpDepth(0f); setDjBassShelfGain(0f) }
            // Keep preset gain within the limiter headroom while preserving its bass and filter
            // balance.
            DjPreset.BASS_BOMB -> { setEchoEnabled(false); setDjFilterSweep(-.20f); setDjSaturation(.08f); setAudioBoostPercent(100); setAudioBoostEnabled(false); setDjBassShelfGain(.18f); setDjTempoAndPitch(1f,1f); setEightDEnabled(false); setSpatialSoundEnabled(false); setDjBassCutHz(0f); setDjWowDepth(0f); setDjVinylNoiseLevel(0f); setDjPumpDepth(0f) }
            // Apply both low- and high-frequency cuts with wow and noise for the lo-fi preset.
            DjPreset.LOFI_VINYL -> { setEchoEnabled(true); setEchoDelayMs(120); setEchoFeedback(.22f); setEchoWetMix(.26f); setEchoPingPong(false); setDjFilterSweep(-.55f); setDjSaturation(.08f); setDjFlangerEnabled(false); setDjTempoAndPitch(.95f,.95f); setEightDEnabled(false); setSpatialSoundEnabled(false); setDjBassCutHz(125f); setDjWowDepth(.045f); setDjVinylNoiseLevel(.035f); setDjPumpDepth(0f); setDjBassShelfGain(0f) }
            DjPreset.SPACE_ECHO -> { setEchoEnabled(true); setEchoDelayMs(450); setEchoFeedback(.65f); setEchoWetMix(.60f); setEchoPingPong(true); setDjFilterSweep(0f); setDjFlangerEnabled(true); setDjFlangerRate(.4f); setDjFlangerDepth(.35f); setDjSaturation(.10f); setDjTempoAndPitch(1f,1f); setEightDEnabled(false); setSpatialSoundEnabled(false); setDjBassCutHz(0f); setDjWowDepth(0f); setDjVinylNoiseLevel(0f); setDjPumpDepth(0f); setDjBassShelfGain(0f) }
            DjPreset.EIGHT_D -> { setEchoEnabled(false); setDjFilterSweep(0f); setDjFlangerEnabled(false); setDjSaturation(0f); setDjTurntableLinked(false); setDjTempoAndPitch(1f,1f); setEightDLevel(8); setEightDEnabled(true); setSpatialSoundEnabled(false); setDjBassCutHz(0f); setDjWowDepth(0f); setDjVinylNoiseLevel(0f); setDjPumpDepth(0f); setDjBassShelfGain(0f) }
            DjPreset.SPATIAL_SOUND -> { setEchoEnabled(false); setDjFilterSweep(0f); setDjFlangerEnabled(false); setDjSaturation(0f); setDjTurntableLinked(false); setDjTempoAndPitch(1f,1f); setEightDEnabled(false); setSpatialSoundEnabled(true); setDjBassCutHz(0f); setDjWowDepth(0f); setDjVinylNoiseLevel(0f); setDjPumpDepth(0f); setDjBassShelfGain(0f) }
        }
    }
    fun resetAudioFx() { setAudioBoostPercent(100); setAudioBoostEnabled(false); resetEqualizer(); resetDjFx(); djAudioProcessor.enabled=false; eightDAudioProcessor.enabled=false; spatialAudioProcessor.enabled=false }

    fun ensureAudioStudioEffects() = setupAudioStudioEffects()

    private fun setupAudioStudioEffects() {
        val sessionId = player.audioSessionId
        if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId <= 0) {
            audioStudioState.value = audioStudioState.value.copy(available = false)
            return
        }
        if (studioSessionId == sessionId && (bassBoost != null || virtualizer != null || presetReverb != null)) return
        releaseAudioStudioEffects()
        val enabled = dataStore.get(AudioStudioEnabledKey, false)
        val bass = dataStore.get(AudioStudioBassKey, 0).coerceIn(0, 1000)
        val space = dataStore.get(AudioStudioVirtualizerKey, 0).coerceIn(0, 1000)
        val reverb = dataStore.get(AudioStudioReverbKey, 0).coerceIn(0, 12)
        var bassSupported = false
        var spaceSupported = false
        var reverbSupported = false
        try {
            bassBoost = BassBoost(0, sessionId).also {
                bassSupported = it.strengthSupported
                if (bassSupported) it.setStrength(bass.toShort())
                it.enabled = enabled && bassSupported && bass > 0
            }
        } catch (e: Exception) { reportException(e); bassBoost = null }
        try {
            virtualizer = Virtualizer(0, sessionId).also {
                spaceSupported = it.strengthSupported
                if (spaceSupported) it.setStrength(space.toShort())
                it.enabled = enabled && spaceSupported && space > 0
            }
        } catch (e: Exception) { reportException(e); virtualizer = null }
        try {
            presetReverb = PresetReverb(0, sessionId).also {
                it.preset = reverb.toShort()
                reverbSupported = true
                it.enabled = enabled && reverb > 0
            }
        } catch (e: Exception) { reportException(e); presetReverb = null }
        studioSessionId = sessionId
        audioStudioState.value = AudioStudioUiState(
            available = bassBoost != null || virtualizer != null || presetReverb != null,
            enabled = enabled,
            bassStrength = bass,
            spaceStrength = space,
            reverbPreset = reverb,
            bassSupported = bassSupported,
            spaceSupported = spaceSupported,
            reverbSupported = reverbSupported,
        )
    }

    fun setAudioStudioEnabled(enabled: Boolean) {
        setupAudioStudioEffects()
        runCatching {
            bassBoost?.enabled = enabled && audioStudioState.value.bassSupported && audioStudioState.value.bassStrength > 0
            virtualizer?.enabled = enabled && audioStudioState.value.spaceSupported && audioStudioState.value.spaceStrength > 0
            presetReverb?.enabled = enabled && audioStudioState.value.reverbSupported && audioStudioState.value.reverbPreset > 0
        }.onFailure(::reportException)
        audioStudioState.value = audioStudioState.value.copy(enabled = enabled)
        scope.launch { dataStore.edit { it[AudioStudioEnabledKey] = enabled } }
    }

    fun setAudioStudioBass(strength: Int) {
        setupAudioStudioEffects()
        val value = strength.coerceIn(0, 1000)
        runCatching {
            bassBoost?.setStrength(value.toShort())
            bassBoost?.enabled = audioStudioState.value.enabled && value > 0
        }.onFailure(::reportException)
        audioStudioState.value = audioStudioState.value.copy(bassStrength = value)
        scope.launch { dataStore.edit { it[AudioStudioBassKey] = value } }
    }

    fun setAudioStudioSpace(strength: Int) {
        setupAudioStudioEffects()
        val value = strength.coerceIn(0, 1000)
        runCatching {
            virtualizer?.setStrength(value.toShort())
            virtualizer?.enabled = audioStudioState.value.enabled && value > 0
        }.onFailure(::reportException)
        audioStudioState.value = audioStudioState.value.copy(spaceStrength = value)
        scope.launch { dataStore.edit { it[AudioStudioVirtualizerKey] = value } }
    }

    fun setAudioStudioReverb(preset: Int) {
        setupAudioStudioEffects()
        val value = preset.coerceIn(0, 12)
        runCatching {
            presetReverb?.preset = value.toShort()
            presetReverb?.enabled = audioStudioState.value.enabled && value > 0
        }.onFailure(::reportException)
        audioStudioState.value = audioStudioState.value.copy(reverbPreset = value)
        scope.launch { dataStore.edit { it[AudioStudioReverbKey] = value } }
    }

    private fun releaseAudioStudioEffects() {
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        runCatching { presetReverb?.release() }
        bassBoost = null
        virtualizer = null
        presetReverb = null
        studioSessionId = C.AUDIO_SESSION_ID_UNSET
    }

    private fun equalizerBandKey(index: Int) = intPreferencesKey("equalizerBand$index")

    fun ensureEqualizer() {
        setupEqualizer()
    }

    private fun setupEqualizer() {
        val audioSessionId = player.audioSessionId
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId <= 0) {
            equalizerState.value = equalizerState.value.copy(isAvailable = false)
            return
        }

        if (equalizer != null && equalizerSessionId == audioSessionId) {
            return
        }

        releaseEqualizer()

        try {
            val newEqualizer = Equalizer(0, audioSessionId)
            val range = newEqualizer.bandLevelRange
            val enabled = dataStore.get(EqualizerEnabledKey, false)
            val bandLevels =
                (0 until newEqualizer.numberOfBands).map { index ->
                    dataStore
                        .get(equalizerBandKey(index), 0)
                        .coerceIn(range[0].toInt(), range[1].toInt())
                        .toShort()
                        .also { level ->
                            newEqualizer.setBandLevel(index.toShort(), level)
                        }
                }
            val frequencies =
                (0 until newEqualizer.numberOfBands).map { index ->
                    newEqualizer.getCenterFreq(index.toShort())
                }

            newEqualizer.enabled = enabled
            equalizer = newEqualizer
            equalizerSessionId = audioSessionId
            equalizerState.value =
                EqualizerUiState(
                    isAvailable = true,
                    enabled = enabled,
                    bandLevels = bandLevels,
                    centerFrequencies = frequencies,
                    minBandLevel = range[0],
                    maxBandLevel = range[1],
                )
        } catch (e: Exception) {
            reportException(e)
            equalizerState.value = EqualizerUiState(isAvailable = false)
        }
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        setupEqualizer()
        try {
            equalizer?.enabled = enabled
            equalizerState.value = equalizerState.value.copy(enabled = enabled)
            scope.launch {
                dataStore.edit { settings ->
                    settings[EqualizerEnabledKey] = enabled
                }
            }
        } catch (e: Exception) {
            reportException(e)
        }
    }

    fun setEqualizerBandLevel(
        index: Int,
        level: Short,
    ) {
        setupEqualizer()
        val state = equalizerState.value
        if (index !in state.bandLevels.indices) return

        val clampedLevel =
            level
                .coerceIn(state.minBandLevel, state.maxBandLevel)
        try {
            equalizer?.setBandLevel(index.toShort(), clampedLevel)
            equalizerState.value =
                state.copy(
                    bandLevels =
                        state.bandLevels.toMutableList().also {
                            it[index] = clampedLevel
                        },
                )
            scope.launch {
                dataStore.edit { settings ->
                    settings[equalizerBandKey(index)] = clampedLevel.toInt()
                }
            }
        } catch (e: Exception) {
            reportException(e)
        }
    }

    fun resetEqualizer() {
        setupEqualizer()
        equalizerState.value.bandLevels.indices.forEach { index ->
            setEqualizerBandLevel(index, 0)
        }
    }

    private fun releaseEqualizer() {
        try {
            equalizer?.release()
        } catch (e: Exception) {
            reportException(e)
        } finally {
            equalizer = null
            equalizerSessionId = C.AUDIO_SESSION_ID_UNSET
        }
    }

    private fun openAudioEffectSession() {
        if (isAudioEffectSessionOpened) return
        isAudioEffectSessionOpened = true
        setupLoudnessEnhancer()
        setupEqualizer()
        sendBroadcast(
            Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, player.audioSessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            },
        )
    }

    private fun closeAudioEffectSession() {
        if (!isAudioEffectSessionOpened) return
        isAudioEffectSessionOpened = false
        releaseLoudnessEnhancer()
        sendBroadcast(
            Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, player.audioSessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
            },
        )
    }

    private fun refreshShuffleOrderIfNeeded() {
        if (!player.shuffleModeEnabled || player.mediaItemCount <= 1) return
        val currentIdx = player.currentMediaItemIndex
        if (currentIdx !in 0 until player.mediaItemCount) return
        val pending = player.currentTimeline.playbackOrder(true)
            .dropWhile { it != currentIdx }.drop(1)
            .filter { player.getMediaItemAt(it).isManualQueueEntry }
        val manualIndices = pending.toSet()
        val rest = (0 until player.mediaItemCount).filter { it != currentIdx && it !in manualIndices }.shuffled()
        val order = listOf(currentIdx) + pending + rest
        player.setShuffleOrder(DefaultShuffleOrder(order.toIntArray(), System.currentTimeMillis()))
    }

    override fun onMediaItemTransition(
        mediaItem: MediaItem?,
        reason: Int,
    ) {
        val isManualRecordingChange = manualRecordingTransition != null &&
            mediaItem?.mediaId == manualRecordingTransition
        if (mediaItem != null) manualRecordingTransition = null
        (currentQueue as? PlaylistShuffleQueue)?.let { queue ->
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                currentShuffleTrack?.let { playlistShuffle.markPlayed(queue.playlistId, it) }
            }
            currentShuffleTrack = mediaItem?.shuffleTrackId
        }
        if (activeAudioFormat.value?.id != mediaItem?.mediaId) activeAudioFormat.value = null
        currentMediaMetadata.value = mediaItem?.metadata
        discordPlaybackRevision.value++
        mediaItem?.mediaId?.takeIf { it.isNotBlank() }?.let {
            queueHeardIds.add(it)
            if (queueHeardIds.size > 2048) queueHeardIds.remove(queueHeardIds.first())
        }
        mediaItem?.metadata?.let { track ->
            com.devxrohan.smusic.playback.queues.QueueContinuationPolicy.recordingKey(track)?.let { key ->
                queueHeardRecordings.add(key)
                if (queueHeardRecordings.size > 2048) queueHeardRecordings.remove(queueHeardRecordings.first())
            }
        }
        lastPlaybackSpeed = -1.0f // forzar actualización de canción

        setupLoudnessEnhancer()
        setupEqualizer()
        setupAudioStudioEffects()
        // Resetear errores consecutivos cuando hay transición exitosa
        consecutivePlaybackErr = 0

        // Pulse-aware auto pagination. Keep the old setting, but make it reliable: load before the
        // last few items, guard against concurrent requests, and allow Pulse queues to synthesize
        // seed-aware similar content when the provider's short page is exhausted.
        if (!isManualRecordingChange && dataStore.get(AutoLoadMoreKey, true) &&
            reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT &&
            player.mediaItemCount - player.currentMediaItemIndex <= 8 &&
            currentQueue.hasNextPage() &&
            !(dataStore.get(DisableLoadMoreWhenRepeatAllKey, false) && player.repeatMode == REPEAT_MODE_ALL) &&
            !queuePageLoadInProgress
        ) {
            queuePageLoadInProgress = true
            val pageQueue = currentQueue
            val pageGeneration = queueLoadGeneration
            scope.launch(SilentHandler) {
                try {
                    repeat(3) {
                        val page = pageQueue.nextPage().filterExplicit(dataStore.get(HideExplicitKey, false))
                            .map(::preferredRecording)
                        if (pageGeneration != queueLoadGeneration || currentQueue !== pageQueue || player.playbackState == STATE_IDLE) return@launch
                        val occupied = if (dataStore.get(com.devxrohan.smusic.constants.AvoidQueueRepeatsKey, true))
                            queueHeardIds + (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }
                            else emptySet()
                        fun recording(item: MediaItem): String? = item.metadata?.let {
                            com.devxrohan.smusic.playback.queues.QueueContinuationPolicy.recordingKey(it)
                        }
                        val occupiedRecordings = if (dataStore.get(com.devxrohan.smusic.constants.AvoidQueueRepeatsKey, true))
                            queueHeardRecordings + (0 until player.mediaItemCount).mapNotNull { recording(player.getMediaItemAt(it)) }
                            else emptySet()
                        val mediaItems = com.devxrohan.smusic.playback.queues.QueueContinuationPolicy.unseen(
                            page, occupied, occupiedRecordings, ::recording) { it.mediaId }
                        if (mediaItems.isNotEmpty()) {
                            player.addMediaItems(mediaItems)
                            refreshShuffleOrderIfNeeded()
                            return@launch
                        }
                        if (!pageQueue.hasNextPage()) return@launch
                    }
                } finally {
                    if (pageGeneration == queueLoadGeneration) queuePageLoadInProgress = false
                }
            }
        }

        // Guardar estado cuando cambia el item de medios
        scheduleQueueSave()
    }

    override fun onPlaybackStateChanged(
        @Player.State playbackState: Int,
    ) {
        // Guardar estado cuando cambia el estado de reproducción
        if (playbackState != Player.STATE_BUFFERING) scheduleQueueSave()

        // Cuando termina la reproducción, ocultar notificación si la cola está vacía
        if (playbackState == Player.STATE_ENDED) {
            (currentQueue as? PlaylistShuffleQueue)?.let { queue ->
                currentShuffleTrack?.let { playlistShuffle.markPlayed(queue.playlistId, it) }
            }
            scope.launch {
                delay(1000)
                if (!player.isPlaying && player.mediaItemCount == 0) {
                    // Limpiar metadata para forzar actualización de notificación
                    currentMediaMetadata.value = null
                }
            }
        }
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (shuttingDown) return
        if (!applyingFocusPause) clearInterruptedPlayback()
        if (!playWhenReady) scheduleQueueSave()
        if (playWhenReady) {
            setupLoudnessEnhancer()
            setupEqualizer()
        }

        // Actualizar notificación cuando cambia el estado de reproducción
        scope.launch {
            delay(300)
            updateNotification()
        }
    }

    private var pausedIdleStopJob: kotlinx.coroutines.Job? = null

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onEvents(
        player: Player,
        events: Player.Events,
    ) {
        if (shuttingDown) return
        if (player === this.player && events.contains(Player.EVENT_TIMELINE_CHANGED)) {
            pendingResumeShuffleOrder?.takeIf { it.size == this.player.mediaItemCount }?.let { order ->
                pendingResumeShuffleOrder = null
                this.player.setShuffleOrder(DefaultShuffleOrder(order.toIntArray(), System.currentTimeMillis()))
            }
        }
        if (player === this.player && events.containsAny(
                Player.EVENT_IS_PLAYING_CHANGED,
                Player.EVENT_PLAY_WHEN_READY_CHANGED,
                Player.EVENT_MEDIA_ITEM_TRANSITION,
                Player.EVENT_POSITION_DISCONTINUITY,
                Player.EVENT_PLAYBACK_PARAMETERS_CHANGED,
            )
        ) {
            updateSponsorSegments(events.containsAny(
                Player.EVENT_MEDIA_ITEM_TRANSITION,
                Player.EVENT_POSITION_DISCONTINUITY,
                Player.EVENT_PLAYBACK_PARAMETERS_CHANGED,
            ))
        }
        if (player === this.player && events.containsAny(
                Player.EVENT_PLAYBACK_STATE_CHANGED,
                Player.EVENT_PLAY_WHEN_READY_CHANGED,
                Player.EVENT_PLAYBACK_PARAMETERS_CHANGED,
                Player.EVENT_POSITION_DISCONTINUITY,
            )
        ) {
            discordPlaybackRevision.value++
        }
        if (events.containsAny(
                Player.EVENT_PLAYBACK_STATE_CHANGED,
                Player.EVENT_PLAY_WHEN_READY_CHANGED
            )
        ) {
            if (player.playWhenReady) {
                // Preserve playback intent across transient buffering and retry states.
                val focusGranted = requestAudioFocus()
                if (focusGranted) {
                    openAudioEffectSession()
                }
                pausedIdleStopJob?.cancel()
                pausedIdleStopJob = null
            } else {
                closeAudioEffectSession()
                if (!wasPlayingBeforeAudioFocusLoss) abandonAudioFocus()
                schedulePausedStopIfIdle()
            }
        }

        if (events.containsAny(EVENT_TIMELINE_CHANGED, EVENT_POSITION_DISCONTINUITY)) {
            currentMediaMetadata.value = player.currentMetadata
            // Forzar actualización de notificación para asegurar que la imagen se cargue
            scope.launch {
                delay(200)
                updateNotification()
            }
        }
    }

    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
        updateNotification()
        if (shuffleModeEnabled) {
            refreshShuffleOrderIfNeeded()
        }

        // Guardar estado cuando cambia el modo aleatorio
        scheduleQueueSave()
    }

    override fun onRepeatModeChanged(repeatMode: Int) {
        updateNotification()
        scope.launch {
            dataStore.edit { settings ->
                settings[RepeatModeKey] = repeatMode
            }
        }

        // Guardar estado cuando cambia el modo de repetición
        scheduleQueueSave()
    }

    override fun onPlayerError(error: PlaybackException) {
        super.onPlayerError(error)

        Log.e(TAG, "Player error: ${error.errorCodeName}, message: ${error.message}", error)

        // If the underlying cause is a 403 from the CDN, the cached stream
        // URL for this media item is now known-bad — drop it so the next
        // playback attempt re-resolves a fresh one instead of reusing it.
        run {
            var cause: Throwable? = error
            while (cause != null) {
                if (cause is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException && cause.responseCode == 403) {
                    player.currentMediaItem?.mediaId?.let { YTPlayerUtils.invalidateCachedStreamUrls(it) }
                    break
                }
                cause = cause.cause
            }
        }

        val isConnectionError = (error.cause?.cause is PlaybackException) &&
                (error.cause?.cause as PlaybackException).errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED

        if (!isNetworkConnected.value || isConnectionError) {
            waitOnNetworkError()
            return
        }

        if (dataStore.get(AutoSkipNextOnErrorKey, false)) {
            skipOnError()
        } else {
            stopOnError()
        }
    }

    // Reuse clients instead of rebuilding connection pools for each stream resolution.
    // Keep the YouTube proxy client separate from direct-source reachability probes so
    // optional providers (JioSaavn/JossRed) retain their existing network behavior.
    private val playbackHttpClient: OkHttpClient by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        OkHttpClient.Builder()
            .proxy(YouTube.proxy)
            .build()
    }

    private val streamProbeHttpClient: OkHttpClient by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        OkHttpClient.Builder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(2, TimeUnit.SECONDS)
            .callTimeout(4, TimeUnit.SECONDS)
            .build()
    }

    private fun createCacheDataSource(): CacheDataSource.Factory =
        CacheDataSource
            .Factory()
            .setCache(downloadCache)
            .setUpstreamDataSourceFactory(
                CacheDataSource
                    .Factory()
                    .setCache(playerCache)
                    .setUpstreamDataSourceFactory(
                        DefaultDataSource.Factory(
                            this,
                            OkHttpDataSource.Factory(playbackHttpClient),
                        ),
                    ),
            ).setCacheWriteDataSinkFactory(null)
            .setFlags(FLAG_IGNORE_CACHE_ON_ERROR)

    private data class CachedSongUrl(val url: String, val expiresAt: Long, val contentLength: Long?)
    private val songUrlCache = java.util.concurrent.ConcurrentHashMap<String, CachedSongUrl>()
    private val refetchMutex = Mutex()

    internal suspend fun refetchCurrentTrack(id: String): Boolean = scope.async {
        refetchMutex.withLock {
            if (connectivityManager.activeNetwork == null) return@withLock false
            val active = player
            val original = active.currentMediaItem?.takeIf { it.mediaId == id } ?: return@withLock false
            val requested = original.metadata ?: return@withLock false
            if (!Regex("[A-Za-z0-9_-]{11}").matches(id) ||
                original.localConfiguration?.uri?.toString() != id
            ) return@withLock false
            val metadata = withContext(Dispatchers.IO) {
                kotlinx.coroutines.withTimeoutOrNull(10_000) {
                    val exact = database.refetchTrackMetadata(id)?.takeIf {
                        MusicVersionMatch.losslessTitle(it.title) == MusicVersionMatch.losslessTitle(requested.title)
                    }
                    val preferredQuality = if (this@MusicService.isLowDataModeActive()) AudioQuality.LOW else audioQuality
                    suspend fun playable(candidate: MediaMetadata): Boolean {
                        YTPlayerUtils.invalidateCachedStreamUrls(candidate.id)
                        return kotlinx.coroutines.withTimeoutOrNull(3_000) {
                            YTPlayerUtils.playerResponseForPlayback(
                                candidate.id, audioQuality = preferredQuality, connectivityManager = connectivityManager,
                            ).isSuccess
                        } == true
                    }
                    val title = MusicVersionMatch.losslessTitle(requested.title)
                    val artist = requested.artists.firstOrNull()?.name ?: return@withTimeoutOrNull null
                    val candidates = YouTube.search("$title $artist", YouTube.SearchFilter.FILTER_SONG)
                        .getOrNull()?.items.orEmpty().filterIsInstance<com.devxrohan.smusic.innertube.models.SongItem>()
                        .map { it.toMediaMetadata() }
                    val originalMatch = candidates.firstOrNull { it.id == id &&
                        MusicVersionMatch.losslessTitle(it.title) == title }
                    if (exact != null || originalMatch != null) {
                        if (playable(requested)) return@withTimeoutOrNull exact ?: originalMatch
                    }
                    candidates
                        .filter { candidate ->
                            candidate.id != id &&
                                (requested.album == null || candidate.album?.id == requested.album.id) &&
                                MusicVersionMatch.sameRecording(
                                    requested.title, requested.artists.map { it.name }, requested.duration,
                                    candidate.title, candidate.artists.map { it.name }, candidate.duration,
                                )
                        }.minByOrNull { kotlin.math.abs(it.duration - requested.duration) }
                        ?.takeIf { playable(it) }
                }
            } ?: return@withLock false
            if (player !== active || active.currentMediaItem !== original) return@withLock false
            val index = active.currentMediaItemIndex
            val position = if (active.playbackState == Player.STATE_ENDED) 0L else active.currentPosition.coerceAtLeast(0L)
            val resume = active.playWhenReady
            val newKey = metadata.id + REFETCH_STREAM_SUFFIX
            withContext(Dispatchers.IO) {
                for (key in listOf(newKey, newKey + LOW_DATA_STREAM_SUFFIX)) {
                    songUrlCache.remove(key)
                    runCatching { playerCache.removeResource(key) }
                        .onFailure { Timber.w(it, "Unable to clear temporary stream cache") }
                }
            }
            if (player !== active || active.currentMediaItem !== original) return@withLock false
            val refreshed = metadata.copy(musicVideoType = metadata.musicVideoType ?: requested.musicVideoType)
            val replacement = refreshed.toMediaItem().buildUpon().setCustomCacheKey(newKey).build()
            active.replaceMediaItem(index, replacement)
            active.seekTo(index, position)
            active.prepare()
            active.playWhenReady = resume
            true
        }
    }.await()

    private fun createDataSourceFactory(): DataSource.Factory {
        fun DataSpec.withStreamUrl(url: String, contentLength: Long?): DataSpec {
            val resolved = withUri(url.toUri())
            if (resolved.length != C.LENGTH_UNSET.toLong()) return resolved

            val remainingLength =
                contentLength
                    ?.takeIf { it > resolved.position }
                    ?.let { it - resolved.position }
                    ?: C.LENGTH_UNSET.toLong()

            return if (remainingLength != C.LENGTH_UNSET.toLong()) {
                resolved.buildUpon()
                    .setLength(remainingLength)
                    .build()
            } else {
                resolved
            }
        }

        val activeDataSaver = android.util.LruCache<String, Boolean>(128)
        return ResolvingDataSource.Factory(createCacheDataSource()) { incomingSpec ->
            val dataSpec = incomingSpec
            if (dataSpec.uri.scheme == "content" || dataSpec.uri.scheme == "file") {
                return@Factory dataSpec
            }

            val playbackKey = dataSpec.key ?: error("No media id")
            val mediaId = playbackKey.removeSuffix(REFETCH_STREAM_SUFFIX)

            if (playbackKey == mediaId &&
                downloadCache.isCached(mediaId, dataSpec.position, dataSpec.length.takeIf { it >= 0 } ?: 1L)) {
                scope.launch(Dispatchers.IO) { recoverSong(mediaId) }
                return@Factory dataSpec
            }

            // Range loads must use the rendition selected at the start of the media item.
            val saverCacheKey = playbackKey + LOW_DATA_STREAM_SUFFIX
            val dataSaver = activeDataSaver.get(playbackKey).takeIf { dataSpec.position > 0 }
                ?: (this@MusicService.isLowDataModeActive() ||
                    (!isNetworkConnected.value &&
                        !playerCache.isCached(playbackKey, dataSpec.position, CHUNK_LENGTH) &&
                        playerCache.isCached(saverCacheKey, dataSpec.position, CHUNK_LENGTH)))
                    .also { activeDataSaver.put(playbackKey, it) }
            val streamKey = if (dataSaver) saverCacheKey else playbackKey
            val streamSpec = if (dataSaver) dataSpec.buildUpon().setKey(streamKey).build() else dataSpec
            if (playerCache.isCached(streamKey, streamSpec.position, CHUNK_LENGTH)) {
                scope.launch(Dispatchers.IO) { recoverSong(mediaId) }
                return@Factory streamSpec
            }

            songUrlCache[streamKey]?.takeIf { it.expiresAt > System.currentTimeMillis() }?.let {
                scope.launch(Dispatchers.IO) { recoverSong(mediaId) }
                return@Factory streamSpec.withStreamUrl(it.url, it.contentLength)
            }

            if (mediaId.startsWith("JS:")) {
                try {
                    val streamUrl = kotlinx.coroutines.runBlocking(Dispatchers.IO) {
                        com.devxrohan.smusic.jiosaavn.JioSaavnApi.getStreamUrl(mediaId, preferLowerQuality = dataSaver)
                    }
                    if (streamUrl != null) {
                        songUrlCache[streamKey] = CachedSongUrl(
                            url = streamUrl,
                            expiresAt = System.currentTimeMillis() + 3600000L,
                            contentLength = null,
                        )
                        scope.launch(Dispatchers.IO) { recoverSong(mediaId) }
                        return@Factory streamSpec.withUri(streamUrl.toUri())
                    } else {
                        throw androidx.media3.common.PlaybackException(
                            "JioSaavn Stream URL not found",
                            null,
                            androidx.media3.common.PlaybackException.ERROR_CODE_REMOTE_ERROR
                        )
                    }
                } catch (e: Exception) {
                    throw androidx.media3.common.PlaybackException(
                        "JioSaavn API error: ${e.message}",
                        e,
                        androidx.media3.common.PlaybackException.ERROR_CODE_REMOTE_ERROR
                    )
                }
            }

            // Try a reliable JioSaavn catalogue match when enabled; otherwise retain YouTube playback.
            val preferSaavn = dataStore.get(
                com.devxrohan.smusic.constants.PrioritizeJioSaavn320Key,
                false,
            )
            if (playbackKey == mediaId && !dataSaver && preferSaavn) {
                runCatching {
                    val localSong = database.getSongById(mediaId)
                    if (localSong != null) {
                        val artistName = localSong.artists.joinToString(" ") { it.name }
                        val query = "${localSong.title} $artistName".trim()
                        val candidates = runBlocking(Dispatchers.IO) {
                            com.devxrohan.smusic.jiosaavn.JioSaavnApi.searchSongs(query).getOrDefault(emptyList())
                        }
                        val artists = localSong.artists.map { it.name }
                        val match = candidates.filter { candidate ->
                            MusicVersionMatch.sameRecording(
                                localSong.title, artists, localSong.song.duration,
                                candidate.title, candidate.artists.map { it.name }, candidate.duration ?: -1,
                            )
                        }.minByOrNull { kotlin.math.abs((it.duration ?: 0) - localSong.song.duration) }
                        val saavnUrl = match?.let { candidate ->
                            runBlocking(Dispatchers.IO) { com.devxrohan.smusic.jiosaavn.JioSaavnApi.getStreamUrl(candidate.id) }
                        }
                        if (!saavnUrl.isNullOrBlank()) {
                            val streamReachable = runCatching {
                                streamProbeHttpClient
                                    .newCall(Request.Builder().url(saavnUrl).head().build())
                                    .execute()
                                    .use { it.isSuccessful }
                            }.getOrDefault(false)
                            if (streamReachable) {
                                Timber.i("Using reachable JioSaavn-priority stream for $mediaId; YouTube remains fallback")
                                songUrlCache[streamKey] = CachedSongUrl(
                                    url = saavnUrl,
                                    expiresAt = System.currentTimeMillis() + 20 * 60 * 1000L,
                                    contentLength = null,
                                )
                                scope.launch(Dispatchers.IO) { recoverSong(mediaId) }
                                return@Factory streamSpec.withUri(saavnUrl.toUri())
                            }
                            Timber.w("JioSaavn returned an unreachable stream for $mediaId; continuing with YouTube")
                        }
                    }
                }.onFailure { Timber.w(it, "JioSaavn priority lookup failed; continuing with YouTube") }
            }

            // YouTube remains the fallback/source of truth when JioSaavn cannot resolve the track.
            val ytLogTag = "YouTube"
            try {
                val mobileNetwork = connectivityManager.usesMobileAudioProfile()
                val networkQuality = if (mobileNetwork) {
                    com.devxrohan.smusic.constants.MobileAudioQualityKey
                } else {
                    com.devxrohan.smusic.constants.WifiAudioQualityKey
                }
                val configuredQuality = dataStore.get(networkQuality, "")
                val effectiveAudioQuality = if (dataSaver) {
                    AudioQuality.LOW
                } else {
                    AudioQuality.entries.firstOrNull { it.name == configuredQuality } ?: audioQuality
                }
                val playbackData = runBlocking(Dispatchers.IO) {
                    YTPlayerUtils.playerResponseForPlayback(
                        mediaId,
                        audioQuality = effectiveAudioQuality,
                        connectivityManager = connectivityManager,
                        networkMetered = mobileNetwork,
                    )
                }.getOrElse { throwable ->
                    when (throwable) {
                        is PlaybackException -> throw throwable

                        is ConnectException, is UnknownHostException -> {
                            throw PlaybackException(
                                getString(R.string.error_no_internet),
                                throwable,
                                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
                            )
                        }

                        is SocketTimeoutException -> {
                            throw PlaybackException(
                                getString(R.string.error_timeout),
                                throwable,
                                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
                            )
                        }

                        else -> throw PlaybackException(
                            getString(R.string.error_unknown),
                            throwable,
                            PlaybackException.ERROR_CODE_REMOTE_ERROR
                        )
                    }
                }

                val format = playbackData.format

                // A stream can omit its byte count and codec while still reporting an audio format.
                val contentLength = format.contentLength
                val mimeType = format.mimeType.substringBefore(';')
                val codecs = Regex("codecs\\s*=\\s*\"?([^;\"]+)\"?", RegexOption.IGNORE_CASE)
                    .find(format.mimeType)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                if (mimeType.isNotBlank()) {
                    runCatching {
                        database.query {
                            upsert(
                                FormatEntity(
                                    id = mediaId,
                                    itag = format.itag,
                                    mimeType = mimeType,
                                    codecs = codecs,
                                    bitrate = format.bitrate,
                                    sampleRate = format.audioSampleRate,
                                    contentLength = contentLength ?: -1L,
                                    loudnessDb = playbackData.audioConfig?.loudnessDb,
                                    playbackUrl = playbackData.streamUrl
                                )
                            )
                        }
                    }.onFailure { Timber.tag(ytLogTag).w(it, "Skipping incomplete YouTube format cache metadata") }
                }
                scope.launch(Dispatchers.IO) { recoverSong(mediaId, playbackData) }

                val streamUrl = playbackData.streamUrl

                songUrlCache[streamKey] = CachedSongUrl(
                    url = streamUrl,
                    expiresAt = System.currentTimeMillis() + (playbackData.streamExpiresInSeconds * 1000L),
                    contentLength = format.contentLength,
                )
                return@Factory streamSpec.withStreamUrl(streamUrl, format.contentLength)
            } catch (e: Exception) {
                Timber.tag(ytLogTag).e(e, "YouTube playback error, trying JossRed as fallback")

                // Verificar si la fuente alternativa está habilitada
                val useAlternativeSource = dataStore.get(
                    booleanPreferencesKey("JossRedMultimedia"),
                    false,
                )

                // Si la fuente alternativa está deshabilitada, relanzar la excepción
                if (dataSaver || !useAlternativeSource) {
                    throw e
                }

                // Fuente alternativa: JossRed (fallback)
                val JRlogTag = "JossRed"
                try {
                    val alternativeUrl = runCatching {
                        runBlocking(Dispatchers.IO) {
                            withTimeout(5000) {
                                JossRedClient.getStreamingUrl(mediaId)
                            }
                        }
                    }.getOrNull()

                    if (alternativeUrl != null) {
                        // Keep the existing reachability check, but reuse its connection pool.
                        val request = Request.Builder()
                            .url(alternativeUrl)
                            .head()
                            .build()

                        try {
                            val response = streamProbeHttpClient.newCall(request).execute()
                            response.use {
                                if (it.isSuccessful) {
                                    Timber.tag(JRlogTag)
                                        .i("Using JossRed URL as fallback: $alternativeUrl")
                                    scope.launch(Dispatchers.IO) { recoverSong(mediaId) }
                                    return@Factory streamSpec.withUri(alternativeUrl.toUri())
                                } else {
                                    Timber.tag(JRlogTag)
                                        .w("JossRed URL unreachable (HTTP ${it.code}), throwing original error")
                                    throw e
                                }
                            }
                        } catch (jrException: Exception) {
                            Timber.tag(JRlogTag).e(
                                jrException,
                                "Error verifying JossRed URL, throwing original error"
                            )
                            throw e
                        }
                    } else {
                        throw e
                    }
                } catch (jrException: Exception) {
                    when (jrException) {
                        is JossRedClient.JossRedException -> {
                            Timber.tag(JRlogTag)
                                .w("JossRed error: ${jrException.message}, throwing original error")
                        }

                        is TimeoutCancellationException -> {
                            Timber.tag(JRlogTag).w("JossRed timeout, throwing original error")
                        }

                        else -> {
                            Timber.tag(JRlogTag)
                                .e(jrException, "JossRed error, throwing original error")
                        }
                    }
                    throw e
                }
            }
        }
    }

    private fun createRenderersFactory() =
        object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ) = DefaultAudioSink
                .Builder(this@MusicService)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessorChain(
                    DefaultAudioSink.DefaultAudioProcessorChain(
                        arrayOf(djAudioProcessor, spatialAudioProcessor, eightDAudioProcessor),
                        SilenceSkippingAudioProcessor(2_000_000, 20_000, 256),
                        SonicAudioProcessor(),
                    ),
                ).build()
        }

    override fun onTracksChanged(tracks: Tracks) {
        val item = player.currentMediaItem ?: return
        val id = item.mediaId
        for (group in tracks.groups) {
            if (group.type != C.TRACK_TYPE_AUDIO) continue
            for (index in 0 until group.length) {
                if (!group.isTrackSelected(index)) continue
                val format = group.getTrackFormat(index)
                val mime = format.sampleMimeType ?: continue
                val info = FormatEntity(
                    id = id, itag = 0, mimeType = mime, codecs = format.codecs.orEmpty(),
                    bitrate = format.bitrate, sampleRate = format.sampleRate.takeIf { it > 0 },
                    contentLength = -1L, loudnessDb = null, playbackUrl = null,
                )
                activeAudioFormat.value = info
                return
            }
        }
    }

    private var periodicQueueSaveJob: Job? = null

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        periodicQueueSaveJob?.cancel()
        periodicQueueSaveJob = if (isPlaying) scope.launch {
            while (isActive) {
                delay(30.seconds)
                if (dataStore.get(PersistentQueueKey, true)) saveQueueToDisk()
            }
        } else null
        visualizerManager.isPlaying = isPlaying
        if (isPlaying && ::player.isInitialized) {
            visualizerManager.start(player.audioSessionId)
            if (activeAudioFormat.value?.id != player.currentMediaItem?.mediaId) onTracksChanged(player.currentTracks)
        }

        // Resynchronize native audio effects with the current audio session before applying a preset.
        if (isPlaying && ::player.isInitialized && audioFxAndDjEnabled.value && !bypassAllAudioEffects.value) {
            djAudioProcessor.resetState()
            eightDAudioProcessor.resetState()
        }
    }

    override fun onPlaybackStatsReady(
        eventTime: AnalyticsListener.EventTime,
        playbackStats: PlaybackStats,
    ) {
        val mediaItem =
            eventTime.timeline.getWindow(eventTime.windowIndex, Timeline.Window()).mediaItem

        // Pulse learns from every finished playback (including early skips), but honours "pause listen history".
        if (playbackStats.totalPlayTimeMs > 0 && !dataStore.get(PauseListenHistoryKey, false)) {
            val pulseSongId = mediaItem.mediaId
            val pulsePlayTime = playbackStats.totalPlayTimeMs
            scope.launch(Dispatchers.IO) { pulseEngine.onPlaybackFinished(pulseSongId, pulsePlayTime) }
        }

        if (playbackStats.totalPlayTimeMs >= (
                    dataStore[HistoryDuration]?.times(1000f)
                        ?: 30000f
                    ) &&
            !dataStore.get(PauseListenHistoryKey, false)
        ) {
            database.query {
                incrementTotalPlayTime(mediaItem.mediaId, playbackStats.totalPlayTimeMs)
                try {
                    insert(
                        Event(
                            songId = mediaItem.mediaId,
                            timestamp = LocalDateTime.now(),
                            playTime = playbackStats.totalPlayTimeMs,
                        ),
                    )
                } catch (_: SQLException) {
                }
            }
            val PauseRemoteListenHistoryKey = booleanPreferencesKey("pauseRemoteListenHistory")
            // Remote YouTube history is account-only. Guest playback continues to
            // populate SMusic's local history but never writes to an anonymous session.
            if (!dataStore.get(PauseRemoteListenHistoryKey, false)) {
                scope.launch(Dispatchers.IO) {
                    if (!isYouTubeAccountWriteBackAllowed()) return@launch
                    val signatureTimestamp = YTPlayerUtils.signatureTimestampForHistory(mediaItem.mediaId)
                    val playbackUrl = YTPlayerUtils.playerResponseForMetadata(
                        mediaItem.mediaId,
                        null,
                        signatureTimestamp = signatureTimestamp,
                        setLogin = true,
                    ).getOrNull()?.playbackTracking?.videostatsPlaybackUrl?.baseUrl
                    // Recheck the account immediately before sending the history ping.
                    if (playbackUrl != null && isYouTubeAccountWriteBackAllowed()) {
                        YouTube.registerPlayback(null, playbackUrl)
                            .onFailure { reportException(it) }
                    }
                }
            }
        }
    }

    private var queueSaveJob: Job? = null

    private fun scheduleQueueSave() {
        if (!dataStore.get(PersistentQueueKey, true)) return
        queueSaveJob?.cancel()
        queueSaveJob = scope.launch {
            delay(500)
            saveQueueToDisk()
        }
    }

    private fun saveQueueToDisk() {
        if (!dataStore.get(PersistentQueueKey, true) || (player.playbackState == STATE_IDLE && player.mediaItemCount == 0)) {
            playbackSessionStore.enqueue(null, ::reportException)
            filesDir.resolve(PERSISTENT_AUTOMIX_FILE).delete()
            filesDir.resolve(PERSISTENT_QUEUE_FILE).delete()
            filesDir.resolve(PERSISTENT_PLAYER_STATE_FILE).delete()
            return
        }

        try {
            val retained = player.mediaItems.mapIndexedNotNull { index, item ->
                item.metadata?.let { Triple(index, item, it) }
            }
            val retainedItems = retained.map { it.third }
            if (retainedItems.isEmpty()) return // A temporarily unresolved queue must not erase the last good session.
            val retainedIndex = retained.indexOfFirst { it.first == player.currentMediaItemIndex }.coerceAtLeast(0)
            val persistQueue =
                PersistQueue(
                    title = queueTitle,
                    items = retainedItems,
                    mediaItemIndex = retainedIndex,
                    position = if (player.currentPosition >= 0) player.currentPosition else 0,
                )
            val persistAutomix =
                PersistQueue(
                    title = "automix",
                    items = automixItems.value.mapNotNull { it.metadata },
                    mediaItemIndex = 0,
                    position = 0,
                )

            // Guardar estado del reproductor
            val playerState = PersistPlayerState(
                repeatMode = player.repeatMode,
                shuffleModeEnabled = player.shuffleModeEnabled,
                volume = playerVolume.value,
                currentMediaItemIndex = retainedIndex,
                currentPosition = if (player.currentPosition >= 0) player.currentPosition else 0,
                playWhenReady = player.playWhenReady, // Estado de reproducción (si está listo para reproducir)
                playbackState = player.playbackState // Estado actual del reproductor
            )

            val entries = retained.map { (_, item) ->
                PlaybackSessionStore.Entry(item.isManualQueueEntry, item.shuffleTrackId)
            }.takeIf { rows -> rows.any { it.manual || it.shuffleTrack != null } }.orEmpty()
            val order = if (player.shuffleModeEnabled) {
                val savedIndexByPlayerIndex = retained.mapIndexed { index, row -> row.first to index }.toMap()
                player.currentTimeline.playbackOrder(true).mapNotNull(savedIndexByPlayerIndex::get)
                    .takeIf { it.size == retained.size }.orEmpty()
            } else emptyList()
            playbackSessionStore.enqueue(PlaybackSessionStore.Session(
                persistQueue, persistAutomix, playerState, (currentQueue as? PlaylistShuffleQueue)?.playlistId, entries, order,
            ), ::reportException)
        } catch (e: Exception) {
            Log.e(TAG, "Error in saveQueueToDisk", e)
            reportException(e)
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onDestroy() {
        if (instance === this) instance = null
        // Cancel service jobs before teardown so queue-save timers cannot outlive playback.
        sponsorSegmentSkipper.stop()
        scope.cancel()
        if (!shuttingDown && dataStore.get(PersistentQueueKey, true)) {
            saveQueueToDisk()
        }
        abandonAudioFocus()
        releaseLoudnessEnhancer()
        releaseEqualizer()
        releaseAudioStudioEffects()
        runCatching { audioBoostEnhancer?.release() }
        audioBoostEnhancer = null
        audioBoostSessionId = C.AUDIO_SESSION_ID_UNSET
        runCatching { visualizerManager.stop() }
        if (::overlapCrossfade.isInitialized) overlapCrossfade.close()
        if (::musicOnlyQueue.isInitialized) musicOnlyQueue.close()
        if (!shuttingDown) releaseMediaSession()
        player.removeListener(this)
        player.removeListener(sleepTimer)
        player.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): android.os.IBinder {
        val sessionBinder = super.onBind(intent)
        if (sessionBinder != null) return sessionBinder
        hasBoundClients = true
        pausedIdleStopJob?.cancel()
        pausedIdleStopJob = null
        return binder
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (intent?.action == null) {
            hasBoundClients = false
            schedulePausedStopIfIdle()
        }
        return super.onUnbind(intent)
    }

    override fun onRebind(intent: Intent?) {
        if (intent?.action == null) {
            hasBoundClients = true
            pausedIdleStopJob?.cancel()
            pausedIdleStopJob = null
        }
        super.onRebind(intent)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (shuttingDown) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (intent?.action == Intent.ACTION_MEDIA_BUTTON && (!hasCalledStartForeground || !player.playWhenReady)) {
            mediaButtonResuming = true
            putMediaButtonStartInForeground()
            scope.launch {
                delay(8.seconds)
                if (mediaButtonResuming && (!player.playWhenReady || player.mediaItemCount == 0)) {
                    mediaButtonResuming = false
                    if (hasBoundClients) {
                        stopForeground(STOP_FOREGROUND_DETACH)
                        hasCalledStartForeground = false
                        updateNotification()
                    } else stopForegroundAndSelf()
                }
            }
        }
        super.onStartCommand(intent, flags, startId)
        // Prevent service restarts after an intentional shutdown.
        return START_NOT_STICKY
    }

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        if (shuttingDown) return
        runCatching {
            super.onUpdateNotification(session, startInForegroundRequired)
            if (startInForegroundRequired) {
                hasCalledStartForeground = true
                if (player.mediaItemCount > 0 && player.playWhenReady) mediaButtonResuming = false
            }
        }
            .onFailure { reportException(it) }
    }

    private var mediaButtonResuming = false
    private var pendingResumeShuffleOrder: List<Int>? = null

    private fun putMediaButtonStartInForeground() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(android.app.NotificationChannel(
                CHANNEL_ID, getString(R.string.music_player), android.app.NotificationManager.IMPORTANCE_LOW,
            ))
        }
        val notification = androidx.core.app.NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_monochrome)
            .setContentTitle(getString(R.string.music_player))
            .setContentText("Resuming playback…")
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .build()
        runCatching {
            androidx.core.app.ServiceCompat.startForeground(
                this, NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
            hasCalledStartForeground = true
        }.onFailure(::reportException)
    }

    private fun resumeSavedPlayback(): com.google.common.util.concurrent.ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
        scope.future {
            mediaButtonResuming = true
            check(dataStore.get(PersistentQueueKey, true)) { "Queue persistence is turned off" }
            val generation = queueLoadGeneration
            val session = withContext(Dispatchers.IO) { playbackSessionStore.read() }
                ?: error("No saved playback session")
            if (generation != queueLoadGeneration || player.mediaItemCount != 0) {
                throw CancellationException("Playback changed while restoring the saved session")
            }
            val saved = session.queue
            val indices = saved.items.indices.filterNot { saved.items[it].id.startsWith("addon:") }
            check(indices.isNotEmpty()) { "No playable saved items" }
            val savedIndex = saved.mediaItemIndex.coerceIn(saved.items.indices)
            val index = indices.count { it < savedIndex }.coerceAtMost(indices.lastIndex)
            val position = if (indices[index] == savedIndex) saved.position.coerceAtLeast(0) else 0L
            val items = indices.map { entryIndex ->
                val entry = session.entries.getOrNull(entryIndex)
                saved.items[entryIndex].toMediaItem().restoreQueueFlags(entry?.manual == true, entry?.shuffleTrack)
            }
            val queue = ListQueue(saved.title, items, index, position)
            currentQueue = session.shufflePlaylistId?.let { PlaylistShuffleQueue(it, queue) } ?: queue
            queueTitle = saved.title
            player.repeatMode = session.state.repeatMode.takeIf { it in 0..2 } ?: REPEAT_MODE_OFF
            player.shuffleModeEnabled = session.state.shuffleModeEnabled && session.shufflePlaylistId == null
            pendingResumeShuffleOrder = session.shuffleOrder.takeIf {
                player.shuffleModeEnabled && indices.size == saved.items.size && it.size == items.size
            }
            automixItems.value = session.automix.items.filterNot { it.id.startsWith("addon:") }.map { it.toMediaItem() }
            playerVolume.value = session.state.volume.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
            player.volume = playerVolume.value
            MediaSession.MediaItemsWithStartPosition(items, index, position)
        }

    private fun hasResumablePlayback(): Boolean {
        val state = player.playbackState
        return player.mediaItemCount > 0 &&
            player.currentMediaItem != null &&
            state != Player.STATE_IDLE &&
            state != Player.STATE_ENDED
    }

    /** Save the listening position, then release the session and its notification. */
    private fun stopForegroundAndSelf(saveSession: Boolean = true) {
        if (shuttingDown) return
        shuttingDown = true
        wasPlayingBeforeAudioFocusLoss = false
        pausedIdleStopJob?.cancel()
        pausedIdleStopJob = null
        if (saveSession && dataStore.get(PersistentQueueKey, true)) saveQueueToDisk()
        scope.cancel()
        runCatching {
            player.pause()
            player.stop()
        }
        abandonAudioFocus()
        releaseMediaSession()
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
        hasCalledStartForeground = false
        stopSelf()
    }

    private fun releaseMediaSession() {
        mediaLibrarySessionCallback.close()
        removeSession(mediaSession)
        mediaSession.release()
    }

    /** Stop after the idle grace period only when no UI client is bound. */
    private fun schedulePausedStopIfIdle() {
        if (shuttingDown || hasBoundClients || wasPlayingBeforeAudioFocusLoss) return
        if (hasResumablePlayback() && player.playWhenReady) return

        if (pausedIdleStopJob?.isActive == true) return
        pausedIdleStopJob = scope.launch {
            delay(5.seconds)
            pausedIdleStopJob = null
            if (hasBoundClients || wasPlayingBeforeAudioFocusLoss) return@launch
            if (hasResumablePlayback() && player.playWhenReady) return@launch
            stopForegroundAndSelf()
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val stopOnTaskClear = dataStore.get(StopMusicOnTaskClearKey, false)
        when {
            !stopOnTaskClear && hasResumablePlayback() && player.playWhenReady -> overlapCrossfade.refresh()
            else -> stopForegroundAndSelf()
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaSession.takeUnless { shuttingDown }

    inner class MusicBinder : Binder() {
        val service: MusicService
            get() = this@MusicService
    }

    companion object {
        @Volatile
        var instance: MusicService? = null
            private set

        const val ROOT = "root"
        const val SONG = "song"
        const val ARTIST = "artist"
        const val ALBUM = "album"
        const val PLAYLIST = "playlist"
        const val HISTORY = "history"

        const val CHANNEL_ID = "music_channel_01"
        const val NOTIFICATION_ID = 888
        const val PERSISTENT_PLAYER_STATE_FILE = "persistent_player_state.data"
        const val MAX_CONSECUTIVE_ERR = 5
        const val CHUNK_LENGTH = 512 * 1024L
        const val PERSISTENT_QUEUE_FILE = "persistent_queue.data"
        const val PERSISTENT_AUTOMIX_FILE = "persistent_automix.data"

        // Constants for audio normalization
        private const val MAX_GAIN_MB = 800 // Maximum gain in millibels (8 dB)
        private const val MIN_GAIN_MB = -800 // Minimum gain in millibels (-8 dB)

        private const val TAG = "MusicService"
    }
}
