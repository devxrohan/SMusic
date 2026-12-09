package com.devxrohan.smusic.ui.screens.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.devxrohan.smusic.R
import com.devxrohan.smusic.share.nearby.NearbyShare
import com.devxrohan.smusic.ui.component.appButtonShapes
import com.devxrohan.smusic.ui.utils.bottomSafeArea

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LibraryDropScreen() {
    val context = LocalContext.current
    Box(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp + bottomSafeArea()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            DropHero()
            BoxWithConstraints {
                if (maxWidth < 300.dp || LocalDensity.current.fontScale >= 1.4f) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DropButton("Send file", R.drawable.arrow_upward, { NearbyShare.sendFile(context) }, Modifier.fillMaxWidth())
                        DropButton("Receive", R.drawable.arrow_downward, { NearbyShare.receive(context) }, Modifier.fillMaxWidth())
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DropButton("Send file", R.drawable.arrow_upward, { NearbyShare.sendFile(context) }, Modifier.weight(1f))
                        DropButton("Receive", R.drawable.arrow_downward, { NearbyShare.receive(context) }, Modifier.weight(1f))
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("How to share", style = MaterialTheme.typography.titleMedium)
                DropTip(R.drawable.ic_bluetooth, "Get both phones ready", "Turn on Wi-Fi and Bluetooth on both devices.")
                DropTip(R.drawable.library_music, "Send from your library", "Open Share on a song or playlist. Include offline audio if it’s downloaded.")
                DropTip(R.drawable.download, "Accept on the other phone", "Tap Receive, match the code, then accept the transfer.")
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DropHero() {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
    ) {
        Column(
            Modifier.padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = MaterialShapes.Cookie6Sided.toShape(),
                color = colors.primary,
                contentColor = colors.onPrimary,
            ) {
                Icon(painterResource(R.drawable.share), null, Modifier.padding(22.dp).size(36.dp))
            }
            Text("Share between phones", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text("Songs, playlists and files go directly to the other device.", style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center)
        }
    }
}

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
private fun DropButton(title: String, icon: Int, onClick: () -> Unit, modifier: Modifier) {
    Button(onClick = onClick, shapes = appButtonShapes(height = 54.dp), modifier = modifier.heightIn(min = 54.dp)) {
        Icon(painterResource(icon), null, Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(title)
    }
}

@Composable
private fun DropTip(icon: Int, title: String, body: String) {
    val colors = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = MaterialTheme.shapes.medium, color = colors.secondaryContainer, contentColor = colors.onSecondaryContainer) {
            Icon(painterResource(icon), null, Modifier.padding(10.dp).size(22.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
    }
}
