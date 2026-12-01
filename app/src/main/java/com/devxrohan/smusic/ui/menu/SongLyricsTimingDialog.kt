package com.devxrohan.smusic.ui.menu

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.devxrohan.smusic.lyrics.MAX_SONG_OFFSET_MS
import com.devxrohan.smusic.lyrics.saveSongLyricsAdjustment
import com.devxrohan.smusic.lyrics.songLyricsAdjustment
import com.devxrohan.smusic.models.MediaMetadata
import com.devxrohan.smusic.ui.component.DottedSlider
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
internal fun SongLyricsTimingDialog(track: MediaMetadata, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saved = songLyricsAdjustment(track.id)
    var draft by rememberSaveable(track.id) { mutableStateOf<Float?>(null) }
    var saving by remember(track.id) { mutableStateOf(false) }
    var saveError by remember(track.id) { mutableStateOf(false) }
    val adjustment = draft ?: saved
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Sync this song") },
        text = {
            Column {
                Text(track.title)
                Text("Positive values delay lyrics. This adjustment is added to your global offset.")
                Text("%+d ms".format(adjustment.roundToInt()))
                DottedSlider(adjustment, { draft = it }, enabled = !saving,
                    valueRange = -MAX_SONG_OFFSET_MS..MAX_SONG_OFFSET_MS, steps = 99)
                TextButton(onClick = { draft = 0f }, enabled = !saving) { Text("Reset") }
                if (saveError) Text("Could not save lyrics timing. Try again.")
            }
        },
        confirmButton = {
            TextButton(enabled = !saving, onClick = {
                saving = true
                saveError = false
                scope.launch {
                    try {
                        saveSongLyricsAdjustment(context, track.id, adjustment)
                        onDismiss()
                    } catch (_: java.io.IOException) {
                        saveError = true
                    } finally {
                        saving = false
                    }
                }
            }) { Text(if (saving) "Saving…" else "Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancel") } },
    )
}
