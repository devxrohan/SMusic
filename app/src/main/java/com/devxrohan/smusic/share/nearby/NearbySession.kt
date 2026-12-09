package com.devxrohan.smusic.share.nearby

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.devxrohan.smusic.models.MediaMetadata
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

internal data class NearbyOffer(val item: NearbyItem, val audio: NearbyAudioInfo? = null) {
    fun toMessage(): JSONObject = message("offer").put("item", item.toJson()).apply {
        audio?.let { put("audio", JSONObject().put("name", it.name).put("size", it.size).put("trackCount", it.trackCount)) }
    }

    companion object {
        fun parse(json: JSONObject): NearbyOffer {
            val item = NearbyItem.parse(json.getJSONObject("item"))
            val audio = json.optJSONObject("audio")?.let {
                val trackCount = it.optInt("trackCount", 0)
                val limit = when (item.kind) {
                    NearbyKind.PLAYLIST -> {
                        require(trackCount in 1..MAX_TRACKS)
                        MAX_NEARBY_PLAYLIST_BYTES
                    }
                    NearbyKind.SONG, NearbyKind.FILE -> {
                        require(trackCount == 0)
                        MAX_NEARBY_AUDIO_BYTES
                    }
                    else -> error("Unsupported nearby file offer")
                }
                val bytes = it.getLong("size").also { size -> require(size in 1..limit) }
                NearbyAudioInfo(it.optString("name").take(160).ifBlank { item.title }, bytes, trackCount)
            }
            require(audio != null || item.link != null || item.tracks.isNotEmpty())
            return NearbyOffer(item, audio)
        }
    }
}

internal enum class NearbyStage(val label: String) {
    AVAILABLE("Available"), CONNECTING("Connecting"), VERIFY("Check the code"),
    WAITING("Waiting for acceptance"), OFFERED("Ready to receive"), TRANSFERRING("Transferring"),
    SAVING("Saving"), FINISHED("Complete"), FAILED("Transfer failed"), DECLINED("Declined"),
}

internal data class NearbyPeer(
    val name: String,
    val stage: NearbyStage,
    val digits: String? = null,
    val offer: NearbyOffer? = null,
    val progress: Int? = null,
)

internal data class NearbyReceipt(
    val endpoint: String,
    val offer: NearbyOffer,
    val file: ReceivedNearbyFile? = null,
    val offlineTracks: List<MediaMetadata> = emptyList(),
)

internal data class NearbyState(
    val scanning: Boolean = false,
    val message: String? = null,
    val peers: Map<String, NearbyPeer> = emptyMap(),
    val received: List<NearbyReceipt> = emptyList(),
)

/** Owns one foreground send or receive session. A file starts only after the receiver accepts its offer. */
internal class NearbySession(
    private val context: Context,
    private val storage: NearbyAudio,
    private val playlistStorage: NearbyPlaylistAudio,
    private val outgoing: NearbyOffer?,
    private val preparedAudio: PreparedNearbyAudio?,
) {
    private val client = Nearby.getConnectionsClient(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(NearbyState())
    val state = _state.asStateFlow()
    private val files = mutableMapOf<String, Payload>()
    private val receivedFiles = mutableMapOf<String, Payload>()
    private val completedIncoming = mutableMapOf<String, Long>()
    private val deadlines = mutableMapOf<String, Job>()
    private val lastProgress = mutableMapOf<String, Long>()
    private var started = false
    private var closed = false
    private val localName = Build.MODEL.take(45).ifBlank { "SMusic Android" }

    private val connections = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            val prior = state.value.peers[endpointId]
            if (closed || (outgoing != null && prior?.stage != NearbyStage.CONNECTING) ||
                (prior == null && state.value.peers.size >= MAX_PEERS)
            ) {
                client.rejectConnection(endpointId)
                return
            }
            val sender = outgoing != null
            setPeer(endpointId, NearbyPeer(info.endpointName.take(45),
                if (sender) NearbyStage.CONNECTING else NearbyStage.VERIFY, digits = info.authenticationDigits))
            if (sender) acceptTransport(endpointId)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            val peer = state.value.peers[endpointId] ?: return
            if (closed || peer.stage in finishedStages) return
            if (!result.status.isSuccess) {
                updateStage(endpointId, NearbyStage.FAILED)
                return
            }
            if (peer.stage == NearbyStage.CONNECTING) updateStage(endpointId, NearbyStage.WAITING)
            outgoing?.let { send(endpointId, it.toMessage()) }
        }

        override fun onDisconnected(endpointId: String) {
            files.remove(endpointId)?.close()
            val peer = state.value.peers[endpointId] ?: return
            if (outgoing == null && peer.stage == NearbyStage.SAVING) return
            receivedFiles.remove(endpointId)?.let(::discardIncomingFile)
            completedIncoming.remove(endpointId)
            if (!closed && peer.stage !in finishedStages) updateStage(endpointId, NearbyStage.FAILED)
        }
    }

    private val discovered = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            if (!closed && info.serviceId == SERVICE_ID && endpointId !in state.value.peers &&
                state.value.peers.size < MAX_PEERS
            ) setPeer(endpointId, NearbyPeer(info.endpointName.take(45), NearbyStage.AVAILABLE))
        }

        override fun onEndpointLost(endpointId: String) {
            _state.update { state ->
                if (state.peers[endpointId]?.stage == NearbyStage.AVAILABLE) state.copy(peers = state.peers - endpointId)
                else state
            }
        }
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            when (payload.type) {
                Payload.Type.BYTES -> {
                    val bytes = payload.asBytes()?.takeIf { it.size <= ConnectionsClient.MAX_BYTES_DATA_SIZE } ?: return
                    runCatching { JSONObject(bytes.toString(Charsets.UTF_8)) }.getOrNull()
                        ?.takeIf { it.optInt("version") == 1 }
                        ?.let { if (!closed) handleMessage(endpointId, it) }
                }
                Payload.Type.FILE -> {
                    val expected = state.value.peers[endpointId]?.takeIf { it.stage == NearbyStage.TRANSFERRING }?.offer?.audio
                    val announcedSize = payload.asFile()?.size
                    if (closed || outgoing != null || expected == null || announcedSize == null ||
                        announcedSize > 0 && announcedSize != expected.size ||
                        receivedFiles.containsKey(endpointId)
                    ) {
                        client.cancelPayload(payload.id)
                        discardIncomingFile(payload)
                        if (!closed && outgoing == null && expected != null) fail(endpointId)
                        return
                    }
                    receivedFiles[endpointId] = payload
                    finishIncoming(endpointId)
                }
                else -> {
                    client.cancelPayload(payload.id)
                    payload.close()
                }
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            val peer = state.value.peers[endpointId] ?: return
            if (closed || peer.stage != NearbyStage.TRANSFERRING) return
            val outgoingFile = files[endpointId]
            val expectedBytes = peer.offer?.audio?.size ?: outgoing?.audio?.size ?: return
            if (outgoingFile != null && outgoingFile.id != update.payloadId) return
            if (outgoing != null && outgoingFile == null) return
            val receivedFile = receivedFiles[endpointId]
            if (outgoing == null && receivedFile == null) {
                if (update.status == PayloadTransferUpdate.Status.SUCCESS && update.bytesTransferred == expectedBytes) {
                    completedIncoming[endpointId] = update.payloadId
                }
                return
            }
            if (receivedFile != null && receivedFile.id != update.payloadId) return
            when (update.status) {
                PayloadTransferUpdate.Status.IN_PROGRESS -> {
                    val percent = (update.bytesTransferred * 100 / expectedBytes).coerceIn(0, 100).toInt()
                    val now = SystemClock.elapsedRealtime()
                    if (peer.progress != percent || now - (lastProgress[endpointId] ?: 0L) >= 5_000) {
                        lastProgress[endpointId] = now
                        setPeer(endpointId, peer.copy(progress = percent))
                    }
                }
                PayloadTransferUpdate.Status.SUCCESS -> {
                    if (update.bytesTransferred != expectedBytes) {
                        fail(endpointId, "The received size did not match the offered file.")
                        send(endpointId, message("failed"))
                    } else if (outgoingFile != null) {
                        files.remove(endpointId)?.close()
                        updateStage(endpointId, NearbyStage.SAVING)
                    } else if (outgoing == null) {
                        completedIncoming[endpointId] = update.payloadId
                        finishIncoming(endpointId)
                    }
                }
                PayloadTransferUpdate.Status.CANCELED, PayloadTransferUpdate.Status.FAILURE -> {
                    fail(endpointId, "The file transfer stopped. Reconnect and try again.")
                }
            }
        }
    }

    fun start() {
        if (started || closed) return
        started = true
        _state.value = NearbyState(scanning = true)
        val task = if (outgoing == null) {
            client.startAdvertising(localName, SERVICE_ID, connections,
                AdvertisingOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build())
        } else {
            client.startDiscovery(SERVICE_ID, discovered,
                DiscoveryOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build())
        }
        task.addOnFailureListener {
            if (!closed) _state.update { it.copy(scanning = false, message = "Nearby sharing could not start. Check Bluetooth, Wi-Fi and permissions.") }
        }
        scope.launch {
            delay(120_000)
            stopDiscovery()
            _state.update { it.copy(scanning = false, message = "Nearby discovery ended. You can reopen this screen to start again.") }
        }
    }

    fun connect(endpointId: String) {
        val peer = state.value.peers[endpointId] ?: return
        if (closed || outgoing == null || peer.stage != NearbyStage.AVAILABLE) return
        updateStage(endpointId, NearbyStage.CONNECTING)
        client.requestConnection(localName, endpointId, connections).addOnFailureListener {
            if (!closed) updateStage(endpointId, NearbyStage.FAILED)
        }
    }

    fun verify(endpointId: String) {
        if (closed || state.value.peers[endpointId]?.stage != NearbyStage.VERIFY) return
        updateStage(endpointId, NearbyStage.CONNECTING)
        acceptTransport(endpointId)
    }

    private fun acceptTransport(endpointId: String) {
        client.acceptConnection(endpointId, payloads).addOnFailureListener {
            if (!closed) fail(endpointId)
        }
    }

    fun accept(endpointId: String) {
        if (closed || outgoing != null) return
        val offer = state.value.peers[endpointId]?.takeIf { it.stage == NearbyStage.OFFERED }?.offer ?: return
        if (offer.audio == null) {
            receipt(endpointId, offer)
        } else {
            updateStage(endpointId, NearbyStage.TRANSFERRING)
            send(endpointId, message("accept"))
        }
    }

    fun decline(endpointId: String) {
        val peer = state.value.peers[endpointId] ?: return
        if (closed) return
        if (peer.stage == NearbyStage.VERIFY) client.rejectConnection(endpointId)
        else if (peer.stage == NearbyStage.OFFERED) send(endpointId, message("decline"))
        else return
        updateStage(endpointId, NearbyStage.DECLINED)
    }

    private fun handleMessage(endpointId: String, json: JSONObject) {
        val peer = state.value.peers[endpointId] ?: return
        when (json.optString("type")) {
            "offer" -> if (outgoing == null && peer.stage in setOf(NearbyStage.WAITING, NearbyStage.CONNECTING)) {
                val parsed = runCatching { NearbyOffer.parse(json) }.getOrElse { fail(endpointId); return }
                setPeer(endpointId, peer.copy(stage = NearbyStage.OFFERED, offer = parsed))
            }
            "accept" -> if (peer.stage == NearbyStage.WAITING && outgoing?.audio != null) {
                val audio = preparedAudio ?: return
                val file = runCatching {
                    val descriptor = audio.openDescriptor(context)
                    try {
                        check(descriptor.statSize == audio.info.size) { "The source file has changed." }
                        Payload.fromFile(descriptor)
                    } catch (failure: Exception) {
                        descriptor.close()
                        throw failure
                    }
                }.getOrElse {
                    Log.w(TAG, "Could not create file payload: ${it.javaClass.simpleName}")
                    null
                }
                if (file == null) {
                    updateStage(endpointId, NearbyStage.FAILED)
                    send(endpointId, message("failed"))
                } else {
                    files[endpointId] = file
                    updateStage(endpointId, NearbyStage.TRANSFERRING)
                    client.sendPayload(endpointId, file).addOnFailureListener {
                        Log.w(TAG, "Could not send file payload: ${it.javaClass.simpleName}")
                        if (!closed) {
                            send(endpointId, message("failed"))
                            fail(endpointId, "The file could not be sent. Reconnect and try again.")
                        }
                    }
                }
            }
            "saved" -> if (outgoing != null && (peer.stage == NearbyStage.SAVING ||
                    (outgoing.audio == null && peer.stage == NearbyStage.WAITING) ||
                    (outgoing.audio != null && peer.stage == NearbyStage.TRANSFERRING))
            ) {
                files.remove(endpointId)?.close()
                updateStage(endpointId, NearbyStage.FINISHED)
            }
            "decline" -> if (outgoing != null && peer.stage == NearbyStage.WAITING) updateStage(endpointId, NearbyStage.DECLINED)
            "failed" -> if (peer.stage !in finishedStages) updateStage(endpointId, NearbyStage.FAILED)
        }
    }

    private fun finishIncoming(endpointId: String) {
        val payload = receivedFiles[endpointId] ?: return
        if (completedIncoming[endpointId] != payload.id) return
        val offer = state.value.peers[endpointId]?.offer ?: return
        val info = offer.audio ?: return
        val uri = incomingUri(payload)
        receivedFiles.remove(endpointId)
        completedIncoming.remove(endpointId)
        updateStage(endpointId, NearbyStage.SAVING)
        scope.launch {
            try {
                val source = checkNotNull(uri)
                if (info.trackCount > 0) {
                    receipt(endpointId, offer, offlineTracks = playlistStorage.receive(source, info))
                } else {
                    val saved = storage.saveReceived(source, info, offer.item.title, requireAudio = offer.item.kind == NearbyKind.SONG)
                    receipt(endpointId, offer, saved)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.w(TAG, "Could not save received payload: ${failure.javaClass.simpleName}")
                timber.log.Timber.w("Nearby save failed at %s", failure.stackTrace.firstOrNull {
                    it.className.startsWith("com.devxrohan.smusic.share.nearby.")
                }?.methodName ?: failure.javaClass.simpleName)
                updateStage(endpointId, NearbyStage.FAILED)
                _state.update { it.copy(message = "The file arrived but could not be saved. Check available storage and try again.") }
                send(endpointId, message("failed"))
            } finally {
                discardIncomingFile(payload)
            }
        }
    }

    private fun receipt(
        endpointId: String,
        offer: NearbyOffer,
        file: ReceivedNearbyFile? = null,
        offlineTracks: List<MediaMetadata> = emptyList(),
    ) {
        updateStage(endpointId, NearbyStage.FINISHED)
        _state.update { it.copy(received = it.received + NearbyReceipt(endpointId, offer, file, offlineTracks)) }
        send(endpointId, message("saved"))
    }

    private fun send(endpointId: String, value: JSONObject) {
        if (closed) return
        val data = value.toString().encodeToByteArray()
        if (data.size > ConnectionsClient.MAX_BYTES_DATA_SIZE) {
            updateStage(endpointId, NearbyStage.FAILED)
            return
        }
        client.sendPayload(endpointId, Payload.fromBytes(data)).addOnFailureListener {
            val peer = state.value.peers[endpointId]
            if (!closed && peer != null && peer.stage !in finishedStages) updateStage(endpointId, NearbyStage.FAILED)
        }
    }

    private fun incomingUri(payload: Payload): Uri? {
        val source = payload.asFile() ?: return null
        return source.asUri() ?: source.asJavaFile()?.let(Uri::fromFile)
    }

    private fun discardIncomingFile(payload: Payload) {
        val uri = incomingUri(payload)
        payload.close()
        if (uri?.scheme == "content") runCatching { context.contentResolver.delete(uri, null, null) }
        if (uri?.scheme == "file") uri.path?.let { runCatching { java.io.File(it).delete() } }
    }

    private fun setPeer(id: String, peer: NearbyPeer) {
        _state.update { it.copy(peers = it.peers + (id to peer)) }
        deadlines.remove(id)?.cancel()
        val timeout = when (peer.stage) {
            NearbyStage.CONNECTING, NearbyStage.VERIFY, NearbyStage.WAITING, NearbyStage.OFFERED -> 45_000L
            NearbyStage.TRANSFERRING -> 90_000L
            NearbyStage.SAVING -> if (outgoing != null) {
                val bytes = outgoing.audio?.size ?: 0L
                // The receiver may need to copy to shared storage after the transfer completes.
                240_000L + bytes / 4096L
            } else return
            else -> return
        }
        deadlines[id] = scope.launch {
            delay(timeout)
            deadlines.remove(id)
            fail(id, "The other phone stopped responding. Reconnect and try again.")
        }
    }

    private fun fail(id: String, reason: String? = null) {
        files.remove(id)?.let { payload -> client.cancelPayload(payload.id); payload.close() }
        receivedFiles.remove(id)?.let { payload -> client.cancelPayload(payload.id); discardIncomingFile(payload) }
        completedIncoming.remove(id)
        lastProgress.remove(id)
        updateStage(id, NearbyStage.FAILED)
        if (reason != null) _state.update { it.copy(message = reason) }
        client.disconnectFromEndpoint(id)
    }

    private fun updateStage(id: String, stage: NearbyStage) {
        val peer = state.value.peers[id] ?: return
        setPeer(id, peer.copy(stage = stage, digits = null, progress = null))
    }

    private fun stopDiscovery() {
        if (outgoing == null) client.stopAdvertising() else client.stopDiscovery()
    }

    fun close() {
        if (closed) return
        closed = true
        if (started) {
            stopDiscovery()
            client.stopAllEndpoints()
        }
        files.values.forEach { it.close() }
        files.clear()
        receivedFiles.values.forEach(::discardIncomingFile)
        receivedFiles.clear()
        completedIncoming.clear()
        lastProgress.clear()
        deadlines.clear()
        scope.cancel()
    }

    private companion object {
        const val SERVICE_ID = "com.devxrohan.smusic.nearby.v1"
        const val TAG = "SMusicNearby"
        const val MAX_PEERS = 8
        val finishedStages = setOf(NearbyStage.FINISHED, NearbyStage.DECLINED, NearbyStage.FAILED)
    }
}

private fun message(type: String) = JSONObject().put("version", 1).put("type", type)
