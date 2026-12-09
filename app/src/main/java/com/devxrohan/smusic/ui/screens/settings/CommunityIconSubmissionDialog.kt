package com.devxrohan.smusic.ui.screens.settings

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.devxrohan.smusic.ui.component.formTextFieldColors
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.decode.SvgDecoder
import coil.request.ImageRequest
import com.devxrohan.smusic.R
import com.devxrohan.smusic.ui.component.UrlTextField
import kotlinx.coroutines.delay

private val githubUsernamePattern = Regex("[A-Za-z0-9]+(?:-[A-Za-z0-9]+)*")
private val artworkExtensions = setOf("svg", "png", "webp", "jpg", "jpeg")

@Composable
internal fun CommunityIconSubmissionDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var title by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var artwork by rememberSaveable { mutableStateOf("") }
    val handle = username.trim().removePrefix("@")
    val validUsername = handle.length in 1..39 && githubUsernamePattern.matches(handle)
    val link = artwork.trim()
    val artworkUri = Uri.parse(link)
    val extension = artworkUri.lastPathSegment?.substringAfterLast('.', "")?.lowercase()
    val validLink = link.none { it.isWhitespace() } &&
        artworkUri.scheme.equals("https", ignoreCase = true) && !artworkUri.host.isNullOrBlank() &&
        artworkUri.userInfo == null && extension in artworkExtensions &&
        !(artworkUri.host.equals("github.com", ignoreCase = true) && "blob" in artworkUri.pathSegments)
    val canSubmit = title.isNotBlank() && validUsername && validLink
    val issueTitle = stringResource(R.string.launcher_submit_issue_title, title.trim())
    val issueBody = stringResource(R.string.launcher_submit_issue_body, title.trim(), "@$handle", link)
    val preview by produceState<ImageRequest?>(null, context, link, validLink, extension) {
        value = null
        if (validLink) {
            delay(450)
            value = ImageRequest.Builder(context)
                .data(link)
                .size(160)
                .apply { if (extension == "svg") decoderFactory(SvgDecoder.Factory()) }
                .build()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.launcher_submit_title)) },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.launcher_submit_help))
                OutlinedTextField(
                    shape = MaterialTheme.shapes.large,
                    colors = formTextFieldColors(),
                    value = title,
                    onValueChange = { title = it.take(80) },
                    label = { Text(stringResource(R.string.launcher_submit_name)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                OutlinedTextField(
                    shape = MaterialTheme.shapes.large,
                    colors = formTextFieldColors(),
                    value = username,
                    onValueChange = { username = it.take(40) },
                    label = { Text(stringResource(R.string.launcher_submit_username)) },
                    placeholder = { Text("@username") },
                    isError = username.isNotBlank() && !validUsername,
                    supportingText = if (username.isNotBlank() && !validUsername) {
                        { Text(stringResource(R.string.launcher_submit_username_error)) }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                UrlTextField(
                    value = artwork,
                    onValueChange = { artwork = it.take(512) },
                    label = { Text(stringResource(R.string.launcher_submit_link)) },
                    placeholder = stringResource(R.string.launcher_submit_link_placeholder),
                    isError = link.isNotEmpty() && !validLink,
                    supportingText = { Text(stringResource(R.string.launcher_submit_link_help)) },
                )
                preview?.let { request ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AsyncImage(
                            model = request,
                            contentDescription = null,
                            modifier = Modifier.size(52.dp).clip(MaterialTheme.shapes.small),
                            contentScale = ContentScale.Fit,
                        )
                        Text(stringResource(R.string.launcher_submit_preview), style = MaterialTheme.typography.labelMedium)
                    }
                }
                TextButton(enabled = canSubmit, onClick = {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText(issueTitle, "$issueTitle\n\n$issueBody"))
                    if (clipboard != null) {
                        Toast.makeText(context, R.string.launcher_submit_copied, Toast.LENGTH_SHORT).show()
                    }
                }) { Text(stringResource(R.string.launcher_submit_copy)) }
            }
        },
        confirmButton = {
            TextButton(enabled = canSubmit, onClick = {
                val url = Uri.parse("https://github.com/devxrohan/SMusic/issues/new").buildUpon()
                    .appendQueryParameter("title", issueTitle)
                    .appendQueryParameter("body", issueBody)
                    .build()
                try {
                    uriHandler.openUri(url.toString())
                } catch (_: IllegalArgumentException) {
                    Toast.makeText(context, R.string.launcher_submit_open_error, Toast.LENGTH_SHORT).show()
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, R.string.launcher_submit_open_error, Toast.LENGTH_SHORT).show()
                }
            }) { Text(stringResource(R.string.launcher_submit_open)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
