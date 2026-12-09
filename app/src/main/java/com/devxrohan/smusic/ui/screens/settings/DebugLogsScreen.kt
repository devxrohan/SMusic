package com.devxrohan.smusic.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.devxrohan.smusic.BuildConfig
import com.devxrohan.smusic.R
import com.devxrohan.smusic.ui.component.SettingsPage
import com.devxrohan.smusic.ui.component.appButtonShapes
import com.devxrohan.smusic.ui.component.containVerticalScroll
import com.devxrohan.smusic.utils.CrashReportSnapshot
import com.devxrohan.smusic.utils.DiagnosticLogRedactor
import com.devxrohan.smusic.utils.GlobalLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DebugLogsScreen(navController: NavController, scrollBehavior: TopAppBarScrollBehavior) {
    val context = LocalContext.current
    val logs by GlobalLog.logs.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var crashReport by remember { mutableStateOf<String?>(null) }
    val version = "SMusic ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    val excerpt = remember(logs) {
        logs.takeLast(100).joinToString("\n") { entry ->
            DiagnosticLogRedactor.redact(GlobalLog.format(entry)).take(300)
        }
    }
    fun open(intent: Intent): Boolean =
        runCatching { context.startActivity(intent) }.onFailure {
            Toast.makeText(context, "No app could open this action.", Toast.LENGTH_SHORT).show()
        }.isSuccess

    crashReport?.let { snapshot ->
        DebugIssueDialog(
            version = version,
            crashReport = snapshot,
            onDismiss = { crashReport = null },
            onOpen = { if (open(it)) crashReport = null },
        )
    }
    SettingsPage("Debug logs", navController, scrollBehavior) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DebugLogPanel(excerpt, logs.size.coerceAtMost(100))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    enabled = excerpt.isNotEmpty(),
                    onClick = {
                        context.getSystemService(ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText("SMusic debug logs", "$version\n\n$excerpt"))
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    shapes = appButtonShapes(),
                ) { LogActionLabel(R.drawable.content_copy, "Copy") }
                FilledTonalButton(
                    enabled = excerpt.isNotEmpty(),
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, "$version\n\n$excerpt")
                        open(Intent.createChooser(send, "Share debug logs"))
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    shapes = appButtonShapes(),
                ) { LogActionLabel(R.drawable.share, "Share") }
                OutlinedButton(
                    enabled = logs.isNotEmpty(),
                    onClick = GlobalLog::clear,
                    modifier = Modifier.heightIn(min = 48.dp),
                    shapes = appButtonShapes(),
                ) { LogActionLabel(R.drawable.delete, "Clear") }
            }
            Button(
                onClick = {
                    scope.launch {
                        crashReport = withContext(Dispatchers.IO) { CrashReportSnapshot.read(context) }
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shapes = appButtonShapes(),
            ) { LogActionLabel(R.drawable.github, "Open GitHub issue") }
            Text(
                "Review logs before sharing. GitHub issues are public.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DebugLogPanel(excerpt: String, count: Int) {
    val panelHeight = (LocalConfiguration.current.screenHeightDp.dp * 0.57f).coerceIn(240.dp, 520.dp)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large,
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Recent activity", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Text(
                    if (count == 1) "1 entry" else "$count entries",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            if (excerpt.isEmpty()) {
                Text(
                    "No recent logs. Reproduce the issue, then return here.",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(Modifier.heightIn(max = panelHeight).containVerticalScroll().verticalScroll(rememberScrollState())) {
                    SelectionContainer {
                        Text(
                            excerpt,
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun LogActionLabel(icon: Int, label: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
        Text(label)
    }
}
