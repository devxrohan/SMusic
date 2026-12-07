package com.devxrohan.smusic.ui.screens.settings

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.devxrohan.smusic.R
import com.devxrohan.smusic.ui.component.AppIconButton
import com.devxrohan.smusic.ui.component.PreferenceEntry
import com.devxrohan.smusic.ui.component.rememberLauncherIcon
import com.devxrohan.smusic.ui.utils.bottomSafeArea
import com.devxrohan.smusic.utils.LauncherIcon
import com.devxrohan.smusic.utils.LauncherPhotoShortcut
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun LauncherIconPreference(navController: NavController) {
    val current = rememberLauncherIcon()
    PreferenceEntry(
        title = { Text(stringResource(R.string.launcher_icon)) },
        description = stringResource(current.title),
        icon = { LauncherArtwork(current, 28.dp) },
        onClick = { navController.navigate("settings/appearance/app-icon") },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LauncherIconScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var submitting by rememberSaveable { mutableStateOf(false) }
    val current = rememberLauncherIcon()
    var selection by rememberSaveable { mutableStateOf(current) }
    val supportsShortcuts = remember(context) { LauncherPhotoShortcut.isSupported(context) }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var loading by remember { mutableStateOf(false) }
    fun shortcutError() {
        Toast.makeText(context, R.string.launcher_icon_error, Toast.LENGTH_SHORT).show()
    }
    fun addShortcut(bitmap: Bitmap) {
        if (runCatching { LauncherPhotoShortcut.request(context, bitmap) }.getOrDefault(false)) {
            photo = null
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.launcher_icon)) },
                navigationIcon = {
                    AppIconButton(onClick = { navController.navigateUp() }) {
                        Icon(painterResource(R.drawable.arrow_back), stringResource(R.string.back))
                    }
                },
            )
        },
    ) { insets ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(130.dp),
            modifier = Modifier.fillMaxSize().padding(insets).selectableGroup(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp + bottomSafeArea()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LauncherArtwork(selection, 88.dp)
                        Text(stringResource(selection.title), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(R.string.launcher_icon_help),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            enabled = selection != current,
                            onClick = {
                                runCatching { selection.apply(context) }.onFailure {
                                    selection = LauncherIcon.current(context)
                                    Toast.makeText(context, R.string.launcher_icon_apply_error, Toast.LENGTH_SHORT).show()
                                }
                            },
                        ) {
                            Text(stringResource(if (selection == current) R.string.launcher_icon_active else R.string.launcher_icon_apply))
                        }
                    }
                }
            }
            items(LauncherIcon.entries, key = LauncherIcon::name) { icon ->
                val isSelected = icon == selection
                FilledTonalButton(
                    onClick = { selection = icon },
                    modifier = Modifier.fillMaxWidth().semantics { selected = isSelected },
                    shape = MaterialTheme.shapes.medium,
                    colors = if (isSelected) {
                        ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    } else {
                        ButtonDefaults.filledTonalButtonColors()
                    },
                    contentPadding = PaddingValues(vertical = 12.dp, horizontal = 8.dp),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        LauncherArtwork(icon, 52.dp)
                        Text(stringResource(icon.title), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !loading && supportsShortcuts,
                        onClick = {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    ) { Text(stringResource(R.string.launcher_icon_photo)) }
                    if (!supportsShortcuts) {
                        Text(stringResource(R.string.launcher_icon_unsupported), style = MaterialTheme.typography.bodySmall)
                    }
                    FilledTonalButton(
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !loading,
                        onClick = { submitting = true },
                    ) { Text(stringResource(R.string.launcher_submit_title)) }
                }
            }
        }
    }

    if (submitting) CommunityIconSubmissionDialog(onDismiss = { submitting = false })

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
                Button(onClick = { addShortcut(bitmap) }) { Text(stringResource(R.string.launcher_icon_add_shortcut)) }
            },
            dismissButton = { TextButton(onClick = { photo = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}


@Composable
private fun LauncherArtwork(icon: LauncherIcon, size: Dp) {
    Image(
        painter = painterResource(icon.preview),
        contentDescription = null,
        modifier = Modifier.size(size).clip(MaterialTheme.shapes.small)
            .background(if (icon == LauncherIcon.Original) Color.Black else Color.Transparent)
            .graphicsLayer {
                // Show the 72 dp viewport inside the 108 dp adaptive artwork.
                val viewportScale = if (icon == LauncherIcon.Original) 1f else 1.5f
                scaleX = viewportScale
                scaleY = viewportScale
            },
        contentScale = ContentScale.Fit,
    )
}
