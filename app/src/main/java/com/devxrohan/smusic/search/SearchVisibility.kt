package com.devxrohan.smusic.search

import android.content.Context
import com.devxrohan.smusic.constants.HideAiGeneratedSongsKey
import com.devxrohan.smusic.constants.HideExplicitKey
import com.devxrohan.smusic.constants.HideVideoKey
import com.devxrohan.smusic.innertube.models.YTItem
import com.devxrohan.smusic.innertube.models.filterExplicit
import com.devxrohan.smusic.innertube.models.filterVideo
import com.devxrohan.smusic.utils.dataStore
import com.devxrohan.smusic.utils.filterCommunityAiSongs
import com.devxrohan.smusic.utils.getSuspend

internal suspend fun <T : YTItem> List<T>.visibleSearchItems(
    context: Context,
    allowAiLookup: Boolean = true,
): List<T> = filterExplicit(context.dataStore.getSuspend(HideExplicitKey, false))
    .filterVideo(context.dataStore.getSuspend(HideVideoKey, false))
    .filterCommunityAiSongs(context, context.dataStore.getSuspend(HideAiGeneratedSongsKey, true),
        allowLookup = allowAiLookup)
