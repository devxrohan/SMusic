package com.devxrohan.smusic.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.getSystemService
import com.devxrohan.smusic.constants.LowDataModeKey

fun Context.isLowDataModeActive(): Boolean =
    isLowDataModeActive(
        kotlinx.coroutines.runBlocking {
            dataStore.getSuspend(LowDataModeKey, false)
        }
    )

fun Context.isLowDataModeActive(enabled: Boolean): Boolean {
    return enabled && getSystemService<ConnectivityManager>()?.usesMobileAudioProfile() == true
}

internal fun ConnectivityManager.usesMobileAudioProfile(): Boolean {
    val network = activeNetwork ?: return false
    return isActiveNetworkMetered ||
        getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
}

internal const val LOW_DATA_STREAM_SUFFIX = "@data-saver"
internal const val REFETCH_STREAM_SUFFIX = "@refetch"

@Composable
fun rememberLowDataModeActive(): Boolean {
    val enabled by rememberPreference(LowDataModeKey, false)
    return rememberLowDataModeActive(enabled)
}

@Composable
fun rememberLowDataModeActive(enabled: Boolean): Boolean {
    val context = LocalContext.current
    var active by remember(context, enabled) {
        mutableStateOf(context.isLowDataModeActive(enabled))
    }

    DisposableEffect(context, enabled) {
        val connectivityManager = context.getSystemService<ConnectivityManager>()
        if (connectivityManager == null || !enabled) {
            active = false
            return@DisposableEffect onDispose {}
        }

        val callback =
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    active = context.isLowDataModeActive(enabled)
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities,
                ) {
                    active = context.isLowDataModeActive(enabled)
                }

                override fun onLost(network: Network) {
                    active = context.isLowDataModeActive(enabled)
                }
            }

        active = context.isLowDataModeActive(enabled)
        val request =
            NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()

        runCatching {
            connectivityManager.registerNetworkCallback(request, callback)
        }.onFailure {
            active = context.isLowDataModeActive(enabled)
        }

        onDispose {
            runCatching {
                connectivityManager.unregisterNetworkCallback(callback)
            }
        }
    }

    return active
}
