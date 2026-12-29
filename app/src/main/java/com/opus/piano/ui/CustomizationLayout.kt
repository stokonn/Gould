package com.opus.piano.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.opus.piano.preferences.CardLayout
import com.opus.piano.preferences.CardWidth

/**
 * One responsive collage layout for the production Home/Profile screens and their real preview.
 *
 * Widths are fractions of a 12-unit row. FULL always starts a new row. On a narrow screen or at a
 * large font scale every card is promoted to FULL so content is never squeezed or clipped.
 * Heights are minimums only; a card grows with its real content.
 */
@Composable
internal fun CollageLayout(
    layout: List<CardLayout>,
    modifier: Modifier = Modifier,
    content: @Composable (CardLayout, Modifier) -> Unit,
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier) {
        val narrow = maxWidth < 360.dp || fontScale > 1.3f
        val rows = rememberRows(layout, narrow)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    row.forEach { card ->
                        val effective = if (narrow) card.copy(width = CardWidth.FULL) else card
                        Box(
                            Modifier.weight(effective.width.weight.toFloat())
                                .heightIn(min = effective.minHeight.minDp.dp),
                        ) {
                            content(effective, Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }
}

private fun packRows(layout: List<CardLayout>, forceFull: Boolean): List<List<CardLayout>> {
    if (forceFull) return layout.map { listOf(it) }
    val rows = mutableListOf<MutableList<CardLayout>>()
    var used = 0
    layout.forEach { card ->
        val weight = card.width.weight
        if (rows.isEmpty() || card.width == CardWidth.FULL || used + weight > 12) {
            rows.add(mutableListOf(card))
            used = weight
        } else {
            rows.last().add(card)
            used += weight
        }
    }
    return rows
}

// Remember the packed rows so drag/resize work does not repack unchanged layouts.
@Composable
private fun rememberRows(layout: List<CardLayout>, forceFull: Boolean): List<List<CardLayout>> =
    androidx.compose.runtime.remember(layout, forceFull) { packRows(layout, forceFull) }
