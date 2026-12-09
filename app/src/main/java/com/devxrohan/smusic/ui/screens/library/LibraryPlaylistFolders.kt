package com.devxrohan.smusic.ui.screens.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.devxrohan.smusic.ui.component.formTextFieldColors
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.stringPreferencesKey
import coil.compose.AsyncImage
import com.devxrohan.smusic.R
import com.devxrohan.smusic.db.entities.Playlist
import com.devxrohan.smusic.ui.component.appButtonShapes
import com.devxrohan.smusic.ui.component.containVerticalScroll
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal val PlaylistFoldersKey = stringPreferencesKey("library_playlist_folders")

internal data class PlaylistFolder(val id: String, val name: String, val members: Set<String>)

internal fun readPlaylistFolders(value: String): List<PlaylistFolder> = runCatching {
    val rows = JSONArray(value)
    List(rows.length()) { index ->
        val row = rows.getJSONObject(index)
        val members = row.getJSONArray("members")
        PlaylistFolder(row.getString("id"), row.getString("name"), List(members.length(), members::getString).toSet())
    }
}.getOrDefault(emptyList())

internal fun writePlaylistFolders(folders: List<PlaylistFolder>): String =
    JSONArray().apply {
        folders.forEach { folder ->
            put(JSONObject().put("id", folder.id).put("name", folder.name).put("members", JSONArray(folder.members.toList())))
        }
    }.toString()

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PlaylistFolderRow(
    folder: PlaylistFolder,
    playlists: List<Playlist>,
    modifier: Modifier = Modifier,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpen: () -> Unit,
) {
    var showMenu by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp)
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onLongClick = { showMenu = true },
                onClick = onOpen,
            ),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 70.dp).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlaylistFolderArtwork(playlists)
            val count = playlists.size
            Column(Modifier.weight(1f)) {
                Text(folder.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (count == 1) "1 playlist" else "$count playlists", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(painterResource(R.drawable.more_vert), "Folder options")
                }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("Edit folder") },
                        leadingIcon = { Icon(painterResource(R.drawable.edit), null) },
                        onClick = { showMenu = false; onEdit() },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete folder") },
                        leadingIcon = { Icon(painterResource(R.drawable.delete), null) },
                        onClick = { showMenu = false; onDelete() },
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistFolderArtwork(playlists: List<Playlist>) {
    val cover = playlists.firstNotNullOfOrNull { it.thumbnails.firstOrNull() }
    Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
        Icon(
            painterResource(R.drawable.playlist_folder),
            contentDescription = null,
            modifier = Modifier.fillMaxWidth().size(56.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        if (cover != null) {
            AsyncImage(
                model = cover,
                contentDescription = null,
                modifier = Modifier.align(Alignment.BottomEnd).size(24.dp)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentScale = ContentScale.Crop,
                error = painterResource(R.drawable.queue_music),
            )
        }
    }
}

@Composable
internal fun PlaylistFolderPicker(
    folders: List<PlaylistFolder>,
    playlistId: String,
    onDismiss: () -> Unit,
    onPick: (PlaylistFolder) -> Unit,
    onNewFolder: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to folder") },
        text = {
            if (folders.isEmpty()) {
                Text("Create a folder to group this playlist.")
            } else {
                LazyColumn(
                    Modifier.fillMaxWidth().heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(folders, key = { it.id }) { folder ->
                        val alreadyAdded = playlistId in folder.members
                        Surface(
                            onClick = { onPick(folder) },
                            enabled = !alreadyAdded,
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(painterResource(R.drawable.playlist_folder), null, tint = MaterialTheme.colorScheme.primary)
                                Column(Modifier.weight(1f)) {
                                    Text(folder.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    if (alreadyAdded) Text("Already added", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = { TextButton(onClick = onNewFolder) { Text("New folder") } },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PlaylistFolderEditor(
    folder: PlaylistFolder?,
    playlists: List<Playlist>,
    onDismiss: () -> Unit,
    onSave: (PlaylistFolder) -> Unit,
    onDelete: (() -> Unit)?,
    preselected: String? = null,
) {
    var name by rememberSaveable(folder?.id) { mutableStateOf(folder?.name.orEmpty()) }
    var members by rememberSaveable(folder?.id, preselected) {
        mutableStateOf(ArrayList(folder?.members ?: setOfNotNull(preselected)))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (folder == null) "New playlist folder" else "Edit playlist folder") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    shape = MaterialTheme.shapes.large,
                    colors = formTextFieldColors(),
                    value = name,
                    onValueChange = { name = it.take(64) },
                    label = { Text("Folder name") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Text("${members.size} selected", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                val rowHeight = (50 * LocalDensity.current.fontScale.coerceIn(1f, 2f)).dp
                LazyColumn(
                    Modifier.fillMaxWidth()
                        .heightIn(max = rowHeight * 5 + 16.dp)
                        .clip(MaterialTheme.shapes.large)
                        .containVerticalScroll(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(playlists, key = { it.id }) { playlist ->
                        val checked = playlist.id in members
                        Surface(
                            modifier = Modifier.clip(MaterialTheme.shapes.medium).toggleable(
                                value = checked,
                                role = Role.Checkbox,
                                onValueChange = { selected ->
                                    members = ArrayList(if (selected) members + playlist.id else members - playlist.id)
                                },
                            ),
                            color = if (checked) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().height(rowHeight).padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                val cover = playlist.thumbnails.firstOrNull()
                                if (cover == null) {
                                    Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                                        Icon(painterResource(R.drawable.queue_music), null)
                                    }
                                } else {
                                    AsyncImage(
                                        model = cover,
                                        contentDescription = null,
                                        modifier = Modifier.size(38.dp).clip(MaterialTheme.shapes.small),
                                        contentScale = ContentScale.Crop,
                                        error = painterResource(R.drawable.queue_music),
                                    )
                                }
                                Text(playlist.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Surface(
                                    modifier = Modifier.size(28.dp),
                                    shape = MaterialTheme.shapes.small,
                                    color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                                    contentColor = if (checked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            painterResource(if (checked) R.drawable.check else R.drawable.add),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                onDelete?.let { TextButton(onClick = it) { Text("Delete folder") } }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button(
                onClick = { onSave(PlaylistFolder(folder?.id ?: UUID.randomUUID().toString(), name.trim(), members.toSet())) },
                enabled = name.isNotBlank(),
                shapes = appButtonShapes(),
            ) { Text("Save folder") }
        },
    )
}
