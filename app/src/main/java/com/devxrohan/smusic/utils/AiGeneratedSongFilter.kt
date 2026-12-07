package com.devxrohan.smusic.utils

import android.content.Context
import com.devxrohan.smusic.innertube.models.SongItem
import com.devxrohan.smusic.innertube.models.YTItem

private val explicitAiLabel = Regex(
    """(?:[\[(|–—]|(?:\s-\s))\s*(?:(?:ai[\s-]+(?:generated|cover|remix|version|vocals))|(?:(?:made|generated|created)\s+(?:with|by)\s+(?:suno(?:\s+ai)?|udio)))\b""",
    RegexOption.IGNORE_CASE,
)

private val aiCreatorCredit = Regex(
    """^(?:suno\s+ai|ai[\s-]+covers|ai[\s-]+generated\s+music)(?:\s+-\s+topic)?$""",
    RegexOption.IGNORE_CASE,
)

internal fun isLabeledAiGenerated(title: String, artistNames: List<String>): Boolean =
    explicitAiLabel.containsMatchIn(title) || artistNames.any { aiCreatorCredit.matches(it.trim()) }

internal fun <T : YTItem> List<T>.filterAiGeneratedSongs(enabled: Boolean): List<T> =
    if (!enabled) this else filterNot { item ->
        item is SongItem && isLabeledAiGenerated(item.title, item.artists.map { it.name })
    }

internal fun SongItem.toCommunityAiVideo() = CommunityAiChannels.Video(
    id, artists.flatMap { listOfNotNull(it.id, it.name) },
)

internal suspend fun <T : YTItem> List<T>.filterCommunityAiSongs(
    context: Context,
    enabled: Boolean,
    allowLookup: Boolean = true,
): List<T> {
    if (!enabled) return this
    val local = filterAiGeneratedSongs(true)
    val flagged = CommunityAiChannels.matches(context,
        local.filterIsInstance<SongItem>().map(SongItem::toCommunityAiVideo), allowLookup)
    return if (flagged.isEmpty()) local else local.filterNot { it is SongItem && it.id in flagged }
}
