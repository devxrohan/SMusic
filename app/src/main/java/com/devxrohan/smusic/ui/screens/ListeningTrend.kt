package com.devxrohan.smusic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
internal fun ListeningTrend(days: List<Long>) {
    val previous = days.take(7).sum()
    val recent = days.takeLast(7).sum()
    val peak = days.maxOrNull()?.coerceAtLeast(1) ?: return
    val colors = MaterialTheme.colorScheme
    val today = LocalDate.now()
    val dateFormat = DateTimeFormatter.ofPattern("MMM d")
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Daily listening", style = MaterialTheme.typography.titleLarge)
        Text(
            "Last 7 days · ${minutesLabel(recent)}   |   Previous 7 days · ${minutesLabel(previous)}",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth().height(72.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            days.forEachIndexed { index, duration ->
                val date = today.minusDays((days.lastIndex - index).toLong()).format(dateFormat)
                Box(
                    Modifier.weight(1f)
                        .height((72f * (duration.toFloat() / peak)).coerceAtLeast(2f).dp)
                        .background(
                            if (index >= 7) colors.primary else colors.secondaryContainer,
                            RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
                        )
                        .semantics { contentDescription = "$date, ${minutesLabel(duration)}" },
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(today.minusDays(13).format(dateFormat), style = MaterialTheme.typography.labelSmall)
            Text("Today", style = MaterialTheme.typography.labelSmall)
        }
    }
}

private fun minutesLabel(duration: Long): String {
    if (duration in 1..59_999) return "<1 min"
    val minutes = duration / 60_000
    return if (minutes < 60) "$minutes min" else "${minutes / 60}h ${minutes % 60}m"
}
