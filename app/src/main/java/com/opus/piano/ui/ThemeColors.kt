package com.opus.piano.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Ivory/Nocturne palettes together with the Material 3 surface-container hierarchy.
 *
 * Menu, dialog, bottom-sheet and dropdown defaults in Material 3 do not use `surface`; they use
 * `surfaceContainer`/`surfaceContainerHigh`. A scheme that leaves those roles unset inherits the
 * Material 3 baseline violet containers (`#211F26` in dark, `#F3EDF7` in light), which is why
 * dialogs and selectors looked purple against this app's warm neutral surfaces. Every role below is
 * derived from the existing palette instead of a new colour family:
 *
 * - container levels interpolate `background` -> `surface` -> `surfaceVariant`
 * - `surfaceDim` is the app background, `surfaceBright` sits above `surfaceVariant`
 *
 * Kept free of Compose/Android runtime state so JVM tests can assert the roles without an emulator.
 */
internal val JournalDarkPalette = darkColorScheme(
    primary = Color(0xFFE9C58A), onPrimary = Color(0xFF211C15), background = Color(0xFF0B0D0E), onBackground = Color(0xFFF0E8DE),
    surface = Color(0xFF151819), onSurface = Color(0xFFF0E8DE), surfaceVariant = Color(0xFF242829), onSurfaceVariant = Color(0xFFBDBCB7),
    outline = Color(0xFF827C70), outlineVariant = Color(0xFF343938), primaryContainer = Color(0xFF393024), onPrimaryContainer = Color(0xFFF2E4CF),
    secondary = Color(0xFFE9C58A), secondaryContainer = Color(0xFF393024), onSecondaryContainer = Color(0xFFF2E4CF),
    // Nocturne surfaces: base #0B0D0E, cards #151819, variant #242829.
    surfaceDim = Color(0xFF0B0D0E), surfaceBright = Color(0xFF2E3334),
    surfaceContainerLowest = Color(0xFF0E1011), surfaceContainerLow = Color(0xFF111415),
    surfaceContainer = Color(0xFF171B1C), surfaceContainerHigh = Color(0xFF1E2223),
    surfaceContainerHighest = Color(0xFF262A2B)
)

internal val JournalLightPalette = lightColorScheme(
    primary = Color(0xFF825E2C), onPrimary = Color.White, background = Color(0xFFF5F1EA), onBackground = Color(0xFF27221E),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF27221E), surfaceVariant = Color(0xFFECE5D9), onSurfaceVariant = Color(0xFF716656),
    outline = Color(0xFF827665), outlineVariant = Color(0xFFE4DCD0), primaryContainer = Color(0xFFEFE1CC), onPrimaryContainer = Color(0xFF382918),
    secondary = Color(0xFF825E2C), secondaryContainer = Color(0xFFEFE1CC), onSecondaryContainer = Color(0xFF382918),
    // Ivory surfaces: base #F5F1EA, cards #FFFFFF, variant #ECE5D9.
    surfaceDim = Color(0xFFE9E3D9), surfaceBright = Color(0xFFFFFDF9),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFBF7F2),
    surfaceContainer = Color(0xFFF6F1E9), surfaceContainerHigh = Color(0xFFF0EAE0),
    surfaceContainerHighest = Color(0xFFEAE3D8)
)

/** Shared semantic palette for Compose and platform RemoteViews; no widget-only accent copies. */
internal fun journalColors(dark: Boolean, appearance: com.opus.piano.preferences.Appearance): ColorScheme {
    val base = if (dark) JournalDarkPalette else JournalLightPalette
    val accent = when (appearance.accent) {
        "Olive" -> if (dark) Color(0xFFB4BF95) else Color(0xFF516344)
        "Rose" -> if (dark) Color(0xFFD6A3AE) else Color(0xFF8C4D5B)
        "Slate" -> if (dark) Color(0xFFA6BACC) else Color(0xFF466179)
        else -> base.primary
    }
    return base.copy(primary = accent, secondary = accent, surface = if (appearance.cards == "Open") base.background else base.surface)
}

/**
 * Stage 7B owner-approved dark admin surface. Keep app-wide Ivory/Nocturne and typography
 * preferences intact; admin genuinely needs its own neutral greys, so its containers are derived
 * from those greys (#050505 base, #242424 cards, #171717 variant) rather than from Ivory/Nocturne.
 */
internal fun adminColors(): ColorScheme = darkColorScheme(
    background = Color(0xFF050505), onBackground = Color(0xFFF6F6F6),
    surface = Color(0xFF242424), onSurface = Color(0xFFF6F6F6),
    surfaceVariant = Color(0xFF171717), onSurfaceVariant = Color(0xFFA6A6A6),
    primary = Color(0xFFF6F6F6), onPrimary = Color(0xFF050505),
    primaryContainer = Color(0xFF292929), onPrimaryContainer = Color(0xFFF6F6F6),
    secondary = Color(0xFFF6F6F6), secondaryContainer = Color(0xFF292929),
    onSecondaryContainer = Color(0xFFF6F6F6), outline = Color(0xFF666666),
    outlineVariant = Color(0xFF292929), surfaceTint = Color.Transparent,
    surfaceDim = Color(0xFF050505), surfaceBright = Color(0xFF383838),
    surfaceContainerLowest = Color(0xFF0A0A0A), surfaceContainerLow = Color(0xFF111111),
    surfaceContainer = Color(0xFF1B1B1B), surfaceContainerHigh = Color(0xFF242424),
    surfaceContainerHighest = Color(0xFF2E2E2E)
)
