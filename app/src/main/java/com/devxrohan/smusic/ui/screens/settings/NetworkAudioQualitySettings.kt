package com.devxrohan.smusic.ui.screens.settings

import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.devxrohan.smusic.ui.component.EnumListPreference
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.devxrohan.smusic.R
import com.devxrohan.smusic.constants.AudioQuality
import com.devxrohan.smusic.constants.AudioQualityKey
import com.devxrohan.smusic.constants.DownloadQuality
import com.devxrohan.smusic.constants.DownloadQualityKey
import com.devxrohan.smusic.constants.MobileAudioQualityKey
import com.devxrohan.smusic.constants.WifiAudioQualityKey
import com.devxrohan.smusic.utils.rememberEnumPreference

@Composable
internal fun NetworkAudioQualitySettings() {
    val (legacyQuality) = rememberEnumPreference(AudioQualityKey, AudioQuality.AUTO)
    val profiles = listOf("Wi-Fi audio quality" to WifiAudioQualityKey, "Mobile data audio quality" to MobileAudioQualityKey)
    for ((title, key) in profiles) {
        val (quality, update) = rememberEnumPreference(key, legacyQuality)
        EnumListPreference(
            title = { Text(title) },
            icon = { Icon(painterResource(R.drawable.graphic_eq), null) },
            selectedValue = quality,
            onValueSelected = update,
            valueText = {
                stringResource(when (it) {
                    AudioQuality.AUTO -> R.string.audio_quality_auto
                    AudioQuality.MAX -> R.string.audio_quality_max
                    AudioQuality.HIGH -> R.string.audio_quality_high
                    AudioQuality.LOW -> R.string.audio_quality_low
                })
            },
        )
    }
    val (downloadQuality, updateDownloadQuality) = rememberEnumPreference(DownloadQualityKey, DownloadQuality.HIGH)
    EnumListPreference(
        title = { Text("Download quality") },
        icon = { Icon(painterResource(R.drawable.graphic_eq), null) },
        selectedValue = downloadQuality,
        onValueSelected = updateDownloadQuality,
        valueText = { qualityName(it.name) },
    )
}

private fun qualityName(name: String): String = name.lowercase().replaceFirstChar { it.uppercase() }
