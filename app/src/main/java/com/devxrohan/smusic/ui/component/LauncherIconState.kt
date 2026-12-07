package com.devxrohan.smusic.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.devxrohan.smusic.utils.LauncherIcon

@Composable
internal fun rememberLauncherIcon(): LauncherIcon {
    val context = LocalContext.current
    val initial = remember(context) { LauncherIcon.current(context) }
    return LauncherIcon.changes.collectAsStateWithLifecycle().value ?: initial
}
