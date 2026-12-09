package com.devxrohan.smusic.ui.screens.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.devxrohan.smusic.ui.component.formTextFieldColors
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.devxrohan.smusic.R
import com.devxrohan.smusic.ui.component.appButtonShapes
import com.devxrohan.smusic.ui.component.containVerticalScroll

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DebugIssueDialog(
    version: String,
    crashReport: String,
    onDismiss: () -> Unit,
    onOpen: (Intent) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var steps by rememberSaveable { mutableStateOf("") }
    var includeCrash by rememberSaveable { mutableStateOf(crashReport.isNotEmpty()) }
    val issueUrl = Uri.parse("https://github.com/devxrohan/SMusic/issues/new").buildUpon()
        .appendQueryParameter("title", title.trim())
        .appendQueryParameter("body", buildString {
            appendLine("**App version**")
            appendLine(version)
            appendLine()
            appendLine("**What happened?**")
            appendLine(description.trim())
            if (steps.isNotBlank()) {
                appendLine()
                appendLine("**Steps to reproduce**")
                appendLine(steps.trim())
            }
            if (includeCrash && crashReport.isNotEmpty()) {
                appendLine()
                appendLine("**Latest crash**")
                appendLine("```text")
                appendLine(crashReport)
                appendLine("```")
            }
        })
        .build()
    val reportFits = issueUrl.toString().length <= 7_500

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Report a bug") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Review what will appear in your public GitHub issue.")
                OutlinedTextField(
                    shape = MaterialTheme.shapes.large,
                    colors = formTextFieldColors(),
                    value = title,
                    onValueChange = { title = it.take(80) },
                    label = { Text("Issue title") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                OutlinedTextField(
                    shape = MaterialTheme.shapes.large,
                    colors = formTextFieldColors(),
                    value = description,
                    onValueChange = { description = it.take(360) },
                    label = { Text("What happened?") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 4,
                )
                OutlinedTextField(
                    shape = MaterialTheme.shapes.large,
                    colors = formTextFieldColors(),
                    value = steps,
                    onValueChange = { steps = it.take(360) },
                    label = { Text("Steps to reproduce (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 4,
                )
                if (crashReport.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = includeCrash, onCheckedChange = { includeCrash = it })
                                Text("Include latest crash", style = MaterialTheme.typography.labelLarge)
                            }
                            if (includeCrash) {
                                Column(Modifier.heightIn(max = 124.dp).containVerticalScroll().verticalScroll(rememberScrollState())) {
                                    SelectionContainer {
                                        Text(
                                            crashReport,
                                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Text("No crash recorded yet.", style = MaterialTheme.typography.bodySmall)
                }
                if (!reportFits) {
                    Text("Shorten the report to continue.", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button(
                onClick = { onOpen(Intent(Intent.ACTION_VIEW, issueUrl)) },
                enabled = title.isNotBlank() && description.isNotBlank() && reportFits,
                shapes = appButtonShapes(),
            ) { LogActionLabel(R.drawable.github, "Continue to GitHub") }
        },
    )
}
