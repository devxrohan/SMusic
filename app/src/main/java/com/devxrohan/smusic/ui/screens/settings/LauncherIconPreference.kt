package com.devxrohan.smusic.ui.screens.settings

import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.devxrohan.smusic.R
import com.devxrohan.smusic.ui.component.PreferenceEntry
import com.devxrohan.smusic.utils.LauncherPhotoShortcut
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SeasonalIcon(val filename: String, @StringRes val title: Int) {
    Winter("winter", R.string.launcher_icon_winter),
    Christmas("christmas", R.string.launcher_icon_christmas),
    Summer("summer", R.string.launcher_icon_summer),
    Autumn("autumn", R.string.launcher_icon_autumn);

    fun request(context: Context): ImageRequest = ImageRequest.Builder(context)
        .data("https://raw.githubusercontent.com/devxrohan/SMusic/main/docs/app-icons/$filename.webp")
        .size(192)
        .allowHardware(false)
        .build()
}

@Composable
internal fun LauncherIconPreference() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by rememberSaveable { mutableStateOf(false) }
    var selection by rememberSaveable { mutableStateOf<SeasonalIcon?>(null) }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var loading by remember { mutableStateOf(false) }
    fun shortcutError() {
        Toast.makeText(context, R.string.launcher_icon_error, Toast.LENGTH_SHORT).show()
    }
    fun addShortcut(bitmap: Bitmap) {
        if (runCatching { LauncherPhotoShortcut.request(context, bitmap) }.getOrDefault(false)) {
            open = false
            photo = null
            selection = null
        } else {
            shortcutError()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            loading = true
            try {
                photo = withContext(Dispatchers.IO) { LauncherPhotoShortcut.readPhoto(context, uri) }
            } catch (_: java.io.IOException) {
                photo = null
            } catch (_: IllegalArgumentException) {
                photo = null
            } catch (_: SecurityException) {
                photo = null
            } finally {
                loading = false
            }
            if (photo == null) shortcutError()
        }
    }

    PreferenceEntry(
        title = { Text(stringResource(R.string.launcher_icon)) },
        description = stringResource(R.string.launcher_icon_description),
        icon = { Icon(painterResource(R.drawable.palette), contentDescription = null) },
        onClick = {
            if (LauncherPhotoShortcut.isSupported(context)) {
                open = true
            } else {
                Toast.makeText(context, R.string.launcher_icon_unsupported, Toast.LENGTH_SHORT).show()
            }
        },
    )

    val chosen = selection
    if (open && photo == null) {
        AlertDialog(
            onDismissRequest = { if (!loading) { open = false; selection = null } },
            title = { Text(stringResource(R.string.launcher_icon)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.launcher_icon_help))
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(94.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 268.dp).selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(SeasonalIcon.entries, key = SeasonalIcon::name) { icon ->
                            val request = remember(context, icon) { icon.request(context) }
                            val selected = icon == chosen
                            Column(
                                modifier = Modifier.clip(MaterialTheme.shapes.medium)
                                    .background(if (selected) MaterialTheme.colorScheme.secondaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainerHighest)
                                    .selectable(selected, enabled = !loading, role = Role.RadioButton) { selection = icon }
                                    .padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                AsyncImage(
                                    model = request,
                                    contentDescription = null,
                                    placeholder = painterResource(R.mipmap.ic_launcher_foreground),
                                    error = painterResource(R.mipmap.ic_launcher_foreground),
                                    modifier = Modifier.size(58.dp).clip(MaterialTheme.shapes.small),
                                    contentScale = ContentScale.Fit,
                                )
                                Text(stringResource(icon.title), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    TextButton(enabled = !loading, onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Text(stringResource(R.string.launcher_icon_photo)) }
                }
            },
            confirmButton = {
                TextButton(enabled = chosen != null && !loading, onClick = {
                    if (chosen != null) scope.launch {
                        loading = true
                        try {
                            val result = context.imageLoader.execute(chosen.request(context)) as? SuccessResult
                            val downloaded = result?.drawable?.toBitmap(192, 192, Bitmap.Config.ARGB_8888)
                            if (downloaded == null) shortcutError() else addShortcut(downloaded)
                        } finally {
                            loading = false
                        }
                    }
                }) {
                    Text(stringResource(if (loading) R.string.launcher_icon_loading else R.string.launcher_icon_add_shortcut))
                }
            },
            dismissButton = {
                TextButton(enabled = !loading, onClick = { open = false; selection = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    photo?.let { bitmap ->
        AlertDialog(
            onDismissRequest = { photo = null },
            title = { Text(stringResource(R.string.launcher_icon_photo)) },
            text = {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Image(bitmap.asImageBitmap(), contentDescription = null, modifier = Modifier.size(88.dp)
                        .clip(MaterialTheme.shapes.medium))
                }
            },
            confirmButton = {
                TextButton(onClick = { addShortcut(bitmap) }) { Text(stringResource(R.string.launcher_icon_add_shortcut)) }
            },
            dismissButton = { TextButton(onClick = { photo = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
