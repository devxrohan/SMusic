package com.devxrohan.smusic.utils

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.annotation.StyleRes
import com.devxrohan.smusic.MainActivity
import com.devxrohan.smusic.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class LauncherIcon(
    private val suffix: String,
    @StringRes val title: Int,
    @DrawableRes val preview: Int,
    @StyleRes val legacySplashTheme: Int,
) {
    Original("original", R.string.launcher_icon_original, R.drawable.smusic_logo, R.style.Theme_SMusic_Splash),
    RoseGlass("rose_glass", R.string.launcher_icon_rose_glass, R.mipmap.launcher_rose_glass_artwork, R.style.Theme_SMusic_Splash_RoseGlass),
    FrostGlass("frost_glass", R.string.launcher_icon_frost_glass, R.mipmap.launcher_frost_glass_artwork, R.style.Theme_SMusic_Splash_FrostGlass),
    ObsidianGlass("obsidian_glass", R.string.launcher_icon_obsidian_glass, R.mipmap.launcher_obsidian_glass_artwork, R.style.Theme_SMusic_Splash_ObsidianGlass),
    CyanNeon("cyan_neon", R.string.launcher_icon_cyan_neon, R.mipmap.launcher_cyan_neon_artwork, R.style.Theme_SMusic_Splash_CyanNeon),
    Ultraviolet("ultraviolet", R.string.launcher_icon_ultraviolet, R.mipmap.launcher_ultraviolet_artwork, R.style.Theme_SMusic_Splash_Ultraviolet),
    StudioSilver("studio_silver", R.string.launcher_icon_studio_silver, R.mipmap.launcher_studio_silver_artwork, R.style.Theme_SMusic_Splash_StudioSilver);

    private fun component(context: Context): ComponentName = component(context, suffix)

    fun apply(context: Context) {
        val manager = context.packageManager
        val enabled = PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        val disabled = PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        val keepRunning = PackageManager.DONT_KILL_APP
        val selected = component(context)
        val otherComponents = entries.filter { it != this }.map { it.component(context) } +
            retiredSuffixes.map { component(context, it) }
        if (Build.VERSION.SDK_INT >= 33) {
            manager.setComponentEnabledSettings(
                listOf(PackageManager.ComponentEnabledSetting(selected, enabled, keepRunning)) +
                    otherComponents.map { PackageManager.ComponentEnabledSetting(it, disabled, keepRunning) }
            )
        } else {
            manager.setComponentEnabledSetting(selected, enabled, keepRunning)
            otherComponents.forEach { manager.setComponentEnabledSetting(it, disabled, keepRunning) }
        }
        appliedIcon.value = this
    }

    companion object {
        private val retiredSuffixes = listOf("winter", "christmas", "summer", "autumn")

        private fun component(context: Context, suffix: String): ComponentName {
            val namespace = MainActivity::class.java.name.substringBeforeLast('.')
            return ComponentName(context.packageName, "$namespace.LauncherIcon_$suffix")
        }

        fun migrateRetiredSelection(context: Context) {
            val manager = context.packageManager
            val selectedRetired = retiredSuffixes.any {
                manager.getComponentEnabledSetting(component(context, it)) ==
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            }
            if (selectedRetired) current(context).apply(context)
        }

        private val appliedIcon = MutableStateFlow<LauncherIcon?>(null)
        val changes = appliedIcon.asStateFlow()

        fun current(context: Context): LauncherIcon {
            val manager = context.packageManager
            return entries.firstOrNull { icon ->
                manager.getComponentEnabledSetting(icon.component(context)) ==
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } ?: Original
        }
    }
}
