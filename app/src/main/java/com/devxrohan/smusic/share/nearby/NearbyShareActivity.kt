package com.devxrohan.smusic.share.nearby

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.devxrohan.smusic.MainActivity
import com.devxrohan.smusic.constants.AppFont
import com.devxrohan.smusic.constants.AppFontKey
import com.devxrohan.smusic.constants.DarkModeKey
import com.devxrohan.smusic.constants.ThemePresetKey
import com.devxrohan.smusic.db.MusicDatabase
import com.devxrohan.smusic.innertube.YouTube
import com.devxrohan.smusic.innertube.utils.completed
import com.devxrohan.smusic.models.MediaMetadata
import com.devxrohan.smusic.models.toMediaMetadata
import com.devxrohan.smusic.playback.DownloadUtil
import com.devxrohan.smusic.playback.MusicService
import com.devxrohan.smusic.ui.component.ArtworkThemeRefreshKey
import com.devxrohan.smusic.ui.screens.settings.DarkMode
import com.devxrohan.smusic.ui.theme.SMusicTheme
import com.devxrohan.smusic.ui.theme.ThemePresets
import com.devxrohan.smusic.ui.theme.rememberArtworkTheme
import com.devxrohan.smusic.utils.rememberEnumPreference
import com.devxrohan.smusic.utils.rememberPreference
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject

@AndroidEntryPoint
class NearbyShareActivity : ComponentActivity() {
    @Inject lateinit var downloads: DownloadUtil
    @Inject lateinit var database: MusicDatabase

    private lateinit var audio: NearbyAudio
    private lateinit var playlistAudio: NearbyPlaylistAudio
    private var playlistSource = emptyList<NearbyTrack>()
    private var item: NearbyItem? by mutableStateOf(null)
    private var launchError: String? = null
    private var prepared: PreparedNearbyAudio? by mutableStateOf(null)
    private var session: NearbySession? by mutableStateOf(null)
    private var preparing by mutableStateOf(false)
    private var creatingLink by mutableStateOf(false)
    private var notice: String? by mutableStateOf(null)
    private var downloadedUnavailable by mutableStateOf(false)
    private var lastState by mutableStateOf(NearbyState())
    private var savedPlaylists by mutableStateOf(setOf<String>())
    private val savingPlaylists = mutableSetOf<String>()

    private val permissionRequest = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (nearbyPermissions().all(::isGranted)) checkRadios()
        else notice = "Allow nearby device permissions to start sharing."
    }
    private val enableBluetooth = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (bluetoothEnabled()) checkRadios()
        else notice = "Turn on Bluetooth to find nearby devices."
    }
    private val enableWifi = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (wifiEnabled()) checkRadios()
        else notice = "Turn on Wi-Fi to share files and playlists nearby."
    }

    private val filePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) prepareAudio(uri)
    }
    private val documentPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) prepareDocument(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        audio = NearbyAudio(this, downloads)
        playlistAudio = NearbyPlaylistAudio(this, audio)
        playlistSource = runCatching {
            val tracks = JSONArray(intent.getStringExtra(NearbyShare.PLAYLIST_TRACKS) ?: "[]")
            require(tracks.length() <= MAX_TRACKS)
            List(tracks.length()) { index ->
                val row = tracks.getJSONObject(index)
                NearbyTrack(
                    row.getString("id"), row.getString("title"), row.optString("artist"),
                    row.optInt("duration", -1), shareArtwork(row.optString("artwork")),
                )
            }
        }.getOrDefault(emptyList())
        val payload = intent.getStringExtra(NearbyShare.ITEM)
        item = payload?.let { runCatching { NearbyItem.parse(JSONObject(it)) }.getOrNull() }
        if (intent.getBooleanExtra(NearbyShare.SEND_FILE, false)) item = NearbyItem(NearbyKind.FILE, "Send a file")
        if (payload != null && item == null) launchError = "This item could not be shared."
        if (item?.kind == NearbyKind.SONG &&
            intent.getStringExtra(NearbyShare.LOCAL_AUDIO_ID)?.let(Uri::parse)?.scheme in setOf("content", "file")
        ) {
            prepareAudio()
        }
        setContent {
            val activeSession = session
            val state = activeSession?.state?.collectAsStateWithLifecycle()?.value ?: lastState
            val keepAwake = activeSession != null && (state.scanning || state.peers.values.any {
                it.stage !in setOf(NearbyStage.AVAILABLE, NearbyStage.FINISHED, NearbyStage.FAILED, NearbyStage.DECLINED)
            })
            SideEffect {
                if (keepAwake) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            val activeTrack = MusicService.instance?.currentMediaMetadata?.collectAsStateWithLifecycle()?.value
            val darkMode by rememberEnumPreference(DarkModeKey, DarkMode.AUTO)
            val fontKey by rememberPreference(AppFontKey, AppFont.APPLE.key)
            val preset by rememberPreference(ThemePresetKey, ThemePresets.SMUSIC_DEFAULT.id)
            val refresh by rememberPreference(ArtworkThemeRefreshKey, 0)
            val themeColor = rememberArtworkTheme(activeTrack?.thumbnailUrl, preset == ThemePresets.SMUSIC_DEFAULT.id, refresh)
            SMusicTheme(
                darkTheme = if (darkMode == DarkMode.AUTO) isSystemInDarkTheme() else darkMode == DarkMode.ON,
                appFont = AppFont.fromKey(fontKey),
                themePresetId = preset,
                themeColor = themeColor,
                artworkPaletteAvailable = activeTrack != null,
            ) {
                NearbyShareScreen(
                    item = item,
                    state = state,
                    active = activeSession != null,
                    preparing = preparing,
                    creatingLink = creatingLink,
                    prepared = prepared?.info,
                    downloadUnavailable = downloadedUnavailable,
                    notice = launchError ?: notice,
                    canStart = launchError == null,
                    savedPlaylists = savedPlaylists,
                    onBack = ::finish,
                    onShareLink = ::shareLink,
                    onFindDownload = { prepareAudio() },
                    canIncludePlaylistAudio = playlistSource.isNotEmpty() || item?.let { it.kind == NearbyKind.PLAYLIST && it.id != null } == true,
                    onIncludePlaylistAudio = ::togglePlaylistAudio,
                    onPickAudio = {
                        if (item?.kind == NearbyKind.FILE) documentPicker.launch(arrayOf("*/*"))
                        else filePicker.launch(arrayOf("audio/*"))
                    },
                    onStart = ::requestStart,
                    onStop = ::stopSession,
                    onConnect = { activeSession?.connect(it) },
                    onVerify = { activeSession?.verify(it) },
                    onAccept = { activeSession?.accept(it) },
                    onDecline = { activeSession?.decline(it) },
                    onOpen = ::openReceipt,
                )
            }
        }
    }

    private fun shareLink() {
        val outgoing = item ?: return
        if (creatingLink) return
        creatingLink = true
        notice = null
        lifecycleScope.launch {
            try {
                val link = SMusicShareLink.createShare(this@NearbyShareActivity, outgoing)
                val send = Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TITLE, "${outgoing.title} · SMusic")
                    .putExtra(Intent.EXTRA_TEXT, link.toString())
                startActivity(Intent.createChooser(send, null))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: OnlineShareCoolingDown) {
                // The share button displays the remaining wait.
            } catch (_: PlaylistVerificationUnavailable) {
                notice = "This installation could not be verified for online sharing. You can still use Nearby."
            } catch (_: Exception) {
                notice = "Could not create an online link. Check your connection and try again."
            } finally {
                creatingLink = false
            }
        }
    }

    private fun prepareAudio(uri: Uri? = null) {
        val song = item ?: return
        if (preparing || session != null || song.kind != NearbyKind.SONG) return
        preparing = true
        notice = null
        lifecycleScope.launch {
            try {
                val file = if (uri == null) audio.prepare(intent.getStringExtra(NearbyShare.LOCAL_AUDIO_ID), song.title)
                else audio.prepareFile(uri, song.title)
                downloadedUnavailable = file == null
                if (file != null) {
                    prepared?.file?.delete()
                    prepared = file
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                downloadedUnavailable = true
                notice = "This audio file could not be prepared. Check its format and available storage."
            } finally {
                preparing = false
            }
        }
    }

    private fun prepareDocument(uri: Uri) {
        if (preparing || session != null || item?.kind != NearbyKind.FILE) return
        preparing = true
        notice = null
        lifecycleScope.launch {
            try {
                val document = audio.prepareDocument(uri)
                prepared?.file?.delete()
                prepared = document
                item = NearbyItem(NearbyKind.FILE, document.info.name)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                notice = "Could not prepare the file. Choose a readable file up to 8 GiB and check available storage."
            } finally {
                preparing = false
            }
        }
    }

    private fun togglePlaylistAudio() {
        val playlist = item?.takeIf { it.kind == NearbyKind.PLAYLIST } ?: return
        if (preparing || session != null) return
        if (prepared != null) {
            prepared?.file?.delete()
            prepared = null
            notice = null
            return
        }
        preparing = true
        notice = null
        lifecycleScope.launch {
            try {
                val tracks = if (playlist.id == null) playlistSource else withContext(Dispatchers.IO) {
                    val local = database.playlistByBrowseId(playlist.id).first()
                        ?.let { database.playlistSongs(it.id).first().map { row -> row.song.toMediaMetadata() } }
                        .orEmpty()
                    val complete = if (local.isNotEmpty()) local else YouTube.playlist(playlist.id).completed()
                        .getOrThrow().songs.map { it.toMediaMetadata() }
                    complete.map { it.toNearbyPlaylistTrack() }
                }
                require(tracks.size in 1..MAX_TRACKS) { "Send a playlist with 1–250 songs." }
                prepared = playlistAudio.prepare(playlist.title, tracks)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                notice = failure.message?.takeIf { it.startsWith("Download every song") || it.startsWith("This playlist") || it.startsWith("Send a playlist") }
                    ?: "Could not prepare the playlist. Download every song before sharing the audio."
            } finally {
                preparing = false
            }
        }
    }

    private fun MediaMetadata.toNearbyPlaylistTrack() = NearbyTrack(
        id, title, artists.joinToString { it.name }, duration, shareArtwork(thumbnailUrl),
    )

    private fun isGranted(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun nearbyPermissions() = buildList {
        if (Build.VERSION.SDK_INT >= 31) {
            add(Manifest.permission.BLUETOOTH_CONNECT)
            add(Manifest.permission.BLUETOOTH_SCAN)
            add(Manifest.permission.BLUETOOTH_ADVERTISE)
        }
        if (Build.VERSION.SDK_INT < 33) {
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (item == null || prepared != null) add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.NEARBY_WIFI_DEVICES)
        if (item == null && Build.VERSION.SDK_INT < 29) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }

    private fun requestStart() {
        if (session != null || launchError != null || preparing) return
        val missing = nearbyPermissions().filterNot(::isGranted)
        if (missing.isEmpty()) checkRadios() else permissionRequest.launch(missing.toTypedArray())
    }

    private fun bluetoothEnabled() = getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true

    private fun wifiEnabled() = applicationContext.getSystemService(WifiManager::class.java)?.isWifiEnabled == true

    private fun checkRadios() {
        if (session != null || isFinishing) return
        when {
            !bluetoothEnabled() -> runCatching { enableBluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
                .onFailure { notice = "Turn on Bluetooth in your phone settings, then try again." }
            !wifiEnabled() -> runCatching {
                val action = if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
                enableWifi.launch(Intent(action))
            }.onFailure { notice = "Turn on Wi-Fi in your phone settings, then try again." }
            else -> startSession()
        }
    }

    private fun startSession() {
        if (session != null || isFinishing) return
        if (GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(this) != ConnectionResult.SUCCESS) {
            notice = "Nearby sharing needs Google Play services on this device."
            return
        }
        val outgoing = item?.let { NearbyOffer(it, prepared?.info) }
        if (outgoing != null && outgoing.audio == null && outgoing.item.link == null && outgoing.item.tracks.isEmpty()) {
            notice = "Choose a saved audio file to continue."
            return
        }
        notice = null
        lastState = NearbyState(received = lastState.received)
        session = NearbySession(applicationContext, audio, playlistAudio, outgoing, prepared).also(NearbySession::start)
    }

    private fun stopSession() {
        val active = session ?: return
        lastState = NearbyState(received = active.state.value.received, message = "Nearby session ended.")
        active.close()
        session = null
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun openReceipt(receipt: NearbyReceipt) {
        val url = receipt.offer.item.link
        val file = receipt.file
        when {
            receipt.offlineTracks.isNotEmpty() -> savePlaylist(receipt)
            file?.playableAudio == true -> openInApp(file.uri, "audio/*")
            url != null -> openInApp(url)
            receipt.offer.item.tracks.isNotEmpty() -> savePlaylist(receipt)
        }
    }

    private fun savePlaylist(receipt: NearbyReceipt) {
        if (receipt.endpoint in savedPlaylists || !savingPlaylists.add(receipt.endpoint)) return
        lifecycleScope.launch {
            try {
                val item = receipt.offer.item
                val tracks = receipt.offlineTracks.ifEmpty { item.tracks.map(NearbyTrack::metadata) }
                val playlistId = database.saveSharedPlaylist(item.title, tracks)
                savedPlaylists = savedPlaylists + receipt.endpoint
                startActivity(Intent(this@NearbyShareActivity, MainActivity::class.java)
                    .putExtra("navigate_to", "local_playlist/$playlistId")
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                finish()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Toast.makeText(this@NearbyShareActivity, "Could not save playlist", Toast.LENGTH_SHORT).show()
            } finally {
                savingPlaylists.remove(receipt.endpoint)
            }
        }
    }

    private fun openInApp(uri: Uri, mime: String? = null) {
        val view = Intent(this, MainActivity::class.java).setAction(Intent.ACTION_VIEW)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (mime == null) view.data = uri else view.setDataAndType(uri, mime)
        startActivity(view)
        finish()
    }

    override fun onStop() {
        stopSession()
        super.onStop()
    }

    override fun onDestroy() {
        prepared?.file?.delete()
        super.onDestroy()
    }
}
