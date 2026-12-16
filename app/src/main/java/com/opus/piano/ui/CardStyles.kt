package com.opus.piano.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.opus.piano.preferences.AppearanceRules

/**
 * User-facing card styles with permanent storage ids.
 *
 * `Soft`, `Outline` and `Open` remain canonical in preferences, backups and widget snapshots so
 * older Gould builds keep reading new data. Their visual identities are Elevated, Outlined and
 * Flat respectively.
 */
internal enum class CardStyleKind(val storedId: String) {
    ELEVATED(AppearanceRules.CARD_ELEVATED),
    OUTLINED(AppearanceRules.CARD_OUTLINED),
    FLAT(AppearanceRules.CARD_FLAT),
}

/**
 * Resolved container treatment for one card style. These values are consumed only by card
 * components; they never mutate the global MaterialTheme color scheme or shape scale.
 */
internal data class JournalCardTokens(
    val kind: CardStyleKind,
    val fill: Color,
    val border: BorderStroke?,
    val shape: Shape,
    val shadowElevation: Dp,
    val verticalSpacing: Dp,
    val subtleBorder: BorderStroke?,
    val subtleShadowElevation: Dp,
)

internal fun cardStyleKind(raw: String): CardStyleKind =
    when (AppearanceRules.canonicalCardStyle(raw)) {
        AppearanceRules.CARD_OUTLINED -> CardStyleKind.OUTLINED
        AppearanceRules.CARD_FLAT -> CardStyleKind.FLAT
        else -> CardStyleKind.ELEVATED
    }

/** Pure token recipe so every theme/mode/style combination is testable without a device. */
internal fun cardStyleTokens(rawStyle: String, dark: Boolean, palette: ThemePalette): JournalCardTokens {
    val kind = cardStyleKind(rawStyle)
    val radius = 14.dp
    val shape = RoundedCornerShape(radius)
    return when (kind) {
        CardStyleKind.ELEVATED -> JournalCardTokens(
            kind = kind,
            // Dark tonal lift makes the raised panel legible without relying on a shadow alone.
            fill = if (dark) palette.elevatedSurface else palette.cardSurface,
            border = BorderStroke(1.dp, palette.divider),
            shape = shape,
            shadowElevation = 2.dp,
            verticalSpacing = 10.dp,
            subtleBorder = null,
            subtleShadowElevation = 2.dp,
        )
        CardStyleKind.FLAT -> JournalCardTokens(
            kind = kind,
            fill = palette.cardSurface,
            border = null,
            shape = shape,
            shadowElevation = 0.dp,
            // A borderless panel gets slightly more breathing room to keep grouping calm.
            verticalSpacing = 12.dp,
            subtleBorder = null,
            subtleShadowElevation = 0.dp,
        )
        CardStyleKind.OUTLINED -> JournalCardTokens(
            kind = kind,
            fill = palette.background,
            border = BorderStroke(1.5.dp, palette.outline),
            shape = shape,
            shadowElevation = 0.dp,
            verticalSpacing = 10.dp,
            subtleBorder = BorderStroke(1.dp, palette.outline),
            subtleShadowElevation = 0.dp,
        )
    }
}

@Composable
internal fun journalCardTokens(style: String = LocalAppearance.current.cards): JournalCardTokens {
    val dark = MaterialTheme.colorScheme.background.luminance() < .5f
    val palette = themePalette(dark, LocalAppearance.current.accent)
    return cardStyleTokens(style, dark, palette)
}
