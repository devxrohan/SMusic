package com.devxrohan.smusic.innertube.utils

/** Only send a delegated channel ID when the request already carries authenticated credentials. */
internal fun playbackPageId(sapisid: String?, pageId: String?): String? =
    pageId?.takeIf { !sapisid.isNullOrBlank() && it.length in 1..32 && it.all { digit -> digit in '0'..'9' } }
