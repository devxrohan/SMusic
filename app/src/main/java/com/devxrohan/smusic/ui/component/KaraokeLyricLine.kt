package com.devxrohan.smusic.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.devxrohan.smusic.lyrics.WordTimestamp
import kotlin.math.roundToLong

@Composable
internal fun LyricsLineV2(
    words: List<WordTimestamp>,
    isPast: Boolean,
    position: State<Long>,
    textColor: Color,
    inactiveAlpha: Float,
    baseFontSize: Float,
    isLineAllBackground: Boolean,
    textAlign: TextAlign,
    lyricsFontFamily: FontFamily?,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
) {
    val (backing, lead) = remember(words) { words.partition { it.isBackground } }
    Column(modifier.fillMaxWidth()) {
        val primary = lead.ifEmpty { backing }
        KaraokeVoice(primary, position, isPast, textColor, inactiveAlpha,
            if (isLineAllBackground) baseFontSize * 0.82f else baseFontSize,
            textAlign, lyricsFontFamily, singleLine)
        if (lead.isNotEmpty() && backing.isNotEmpty() && !singleLine) {
            Spacer(Modifier.height(4.dp))
            KaraokeVoice(backing, position, isPast, textColor.copy(alpha = 0.75f), inactiveAlpha,
                baseFontSize * 0.65f, textAlign, lyricsFontFamily, false)
        }
    }
}

private data class TimedRun(val start: Int, val end: Int, val word: WordTimestamp) {
    val startMs = (word.startTime * 1_000).roundToLong()
    val endMs = (word.endTime * 1_000).roundToLong().coerceAtLeast(startMs + 1)
    val parts = word.syllables.map {
        val begin = (it.startTime * 1_000).roundToLong()
        TimedPart(begin, (it.endTime * 1_000).roundToLong().coerceAtLeast(begin + 1),
            (start + it.startChar).coerceIn(start, end), (start + it.endChar).coerceIn(start, end))
    }

    fun revealedAt(position: Long): Float {
        if (parts.isEmpty()) return start + (end - start) * (position - startMs).toFloat() / (endMs - startMs)
        for (part in parts) {
            if (position < part.begin) return part.from.toFloat()
            if (position < part.end) {
                val fraction = (position - part.begin).toFloat() / (part.end - part.begin)
                return part.from + fraction * (part.to - part.from)
            }
        }
        return end.toFloat()
    }
}

private data class TimedPart(val begin: Long, val end: Long, val from: Int, val to: Int)

private fun List<TimedRun>.revealedChars(position: Long, length: Int): Float {
    for ((index, run) in withIndex()) {
        if (position < run.startMs) return run.start.toFloat()
        if (position < run.endMs) return run.revealedAt(position)
        val next = getOrNull(index + 1)
        if (next != null && position < next.startMs) {
            val fraction = (position - run.endMs).toFloat() / (next.startMs - run.endMs)
            return run.end + fraction * (next.start - run.end)
        }
    }
    return length.toFloat()
}

@Composable
private fun KaraokeVoice(
    words: List<WordTimestamp>,
    position: State<Long>,
    isPast: Boolean,
    color: Color,
    inactiveAlpha: Float,
    fontSize: Float,
    alignment: TextAlign,
    font: FontFamily?,
    singleLine: Boolean,
) {
    val (text, runs) = remember(words, singleLine) {
        val runs = mutableListOf<TimedRun>()
        val text = buildString {
            for (word in words) {
                if (word.text == "\n" && !singleLine) {
                    if (isNotEmpty() && last() != '\n') append('\n')
                    continue
                }
                val token = word.text.trim()
                if (token.isEmpty()) continue
                if (isNotEmpty() && !last().isWhitespace()) append(' ')
                val start = length
                append(token)
                runs += TimedRun(start, length, word)
            }
        }
        text to runs
    }
    if (runs.isEmpty()) return
    val first = remember(runs) { runs.minOf { it.startMs } }
    val last = remember(runs) { runs.maxOf { it.endMs } }
    val spans = remember(runs) {
        runs.flatMap { run ->
            if (run.parts.isEmpty()) listOf(run.start until run.end)
            else run.parts.map { it.from until it.to }.filterNot { it.isEmpty() }
        }
    }
    val phase by remember(position, first, last) {
        derivedStateOf(structuralEqualityPolicy()) {
            when {
                position.value < first -> 0
                position.value >= last -> 2
                else -> 1
            }
        }
    }
    var layout by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
    val faint = color.copy(alpha = color.alpha * inactiveAlpha)
    val typography = MaterialTheme.typography.headlineMedium
    val style = typography.copy(fontSize = fontSize.sp, lineHeight = (fontSize * 1.35f).sp,
        fontWeight = FontWeight.SemiBold, fontFamily = font ?: typography.fontFamily)
    val ink = LocalLyricsInk.current
    val maxLines = if (singleLine) 1 else Int.MAX_VALUE
    val overflow = if (singleLine) TextOverflow.Ellipsis else TextOverflow.Clip
    Box(Modifier.fillMaxWidth().lyricsInk(ink)) {
        Text(text, color = if (phase == 2 || (isPast && phase == 0)) color else faint,
            style = style, textAlign = alignment, maxLines = maxLines, overflow = overflow,
            modifier = Modifier.fillMaxWidth())
        if (phase == 1) {
            Text(text, color = color, style = style, textAlign = alignment,
                maxLines = maxLines, overflow = overflow, onTextLayout = { layout = it },
                modifier = Modifier.fillMaxWidth().clearAndSetSemantics { }
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        layout?.let { sweepTo(it, runs.revealedChars(position.value, text.length), spans, feather = true) }
                    })
        }
    }
}
