package com.opus.piano.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.opus.piano.activity.domain.HeatmapDayState
import com.opus.piano.activity.domain.Intensity
import java.time.LocalDate

/**
 * One authoritative mapping from a heatmap cell state to its fill.
 *
 * The palette is passed in instead of read from `MaterialTheme` so the mapping stays a pure
 * function the JVM tests can pin: practiced days carry minute intensity in the active accent,
 * rest days stay amber, missed days stay red, and future or unclassified days stay neutral.
 * Intensity is blended against the page background (not drawn as a translucent overlay) so the
 * day number's ink always has a real luminance to contrast with.
 */
internal fun heatmapCellFill(
    state: HeatmapDayState,
    level: Intensity?,
    accent: Color,
    background: Color,
    surfaceVariant: Color,
    rest: Color,
    missed: Color,
): Color = when (state) {
    HeatmapDayState.FUTURE -> lerp(background, surfaceVariant, .20f)
    HeatmapDayState.EMPTY -> lerp(background, surfaceVariant, .38f)
    HeatmapDayState.REST -> rest
    HeatmapDayState.MISSED -> missed
    HeatmapDayState.PRACTICED -> intensityFill(level ?: Intensity.LOW, accent, background)
}

/** Practiced intensity: LOW/MEDIUM/HIGH relative to the busiest day of the displayed year. */
internal fun intensityFill(level: Intensity, accent: Color, background: Color): Color = when (level) {
    Intensity.NONE -> lerp(background, accent, .16f)
    Intensity.LOW -> lerp(background, accent, .30f)
    Intensity.MEDIUM -> lerp(background, accent, .62f)
    Intensity.HIGH -> lerp(background, accent, .95f)
}

/** Ink for a cell: readable on the filled pixel, quiet on neutral cells. */
internal fun heatmapCellInk(fill: Color, neutral: Boolean, onSurfaceVariant: Color): Color =
    if (neutral) onSurfaceVariant else readableOn(fill)

/** Day-of-month shown inside the cell; the date is never replaced by a colour-only code. */
internal fun heatmapDayNumber(epochDay: Long): Int = LocalDate.ofEpochDay(epochDay).dayOfMonth
