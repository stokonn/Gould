package com.opus.piano.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.opus.piano.R
import com.opus.piano.i18n.L
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Real 7-day practice chart. Zero days draw only a quiet baseline marker, never a practice bar.
 * Every day carries a localized date and duration for accessibility.
 */
@Composable
internal fun LastSevenDaysChart(
    durations: List<Long>,
    accent: Color,
    today: LocalDate,
    modifier: Modifier = Modifier,
) {
    if (durations.isEmpty() || durations.all { it <= 0L }) {
        Text(
            L.s(R.string.profile_last_seven_days_empty),
            modifier = modifier,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val max = durations.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    val dates = remember(today, durations.size) {
        (durations.size - 1 downTo 0).map { today.minusDays(it.toLong()) }
    }
    val dayFormatter = remember(L.locale) { DateTimeFormatter.ofPattern("EEEEE", L.locale) }
    val barArea = 96.dp
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        durations.forEachIndexed { index, millis ->
            val date = dates[index]
            val height = if (millis > 0L) (barArea * (millis.toFloat() / max.toFloat())).coerceAtLeast(4.dp) else 0.dp
            Column(
                Modifier.weight(1f).semantics(mergeDescendants = true) {
                    contentDescription = L.s(R.string.profile_chart_bar, formatDate(date), localizedPracticeTime(millis))
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.height(barArea).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    if (millis > 0L) {
                        Box(
                            Modifier.width(18.dp).height(height).background(
                                accent,
                                RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp),
                            ),
                        )
                    } else {
                        Box(
                            Modifier.width(18.dp).height(2.dp).background(
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f),
                                RoundedCornerShape(1.dp),
                            ),
                        )
                    }
                }
                Text(
                    dayFormatter.format(date),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}
