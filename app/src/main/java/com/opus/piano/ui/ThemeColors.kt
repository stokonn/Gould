package com.opus.piano.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.opus.piano.R
import com.opus.piano.preferences.Appearance
import com.opus.piano.preferences.AppearanceRules

/**
 * The complete accent family for one selectable theme.
 *
 * Every theme owns a primary, secondary and tertiary family per mode. `journalColors()` copies
 * each family onto the matching Material 3 roles (and their containers), so a screen can never
 * inherit the Material 3 baseline pink/violet roles.
 */
internal data class AccentPalette(
    val primary: Color,
    val onPrimary: Color,
    val container: Color,
    val onContainer: Color,
)

/**
 * A complete mode palette owned by one theme. This is intentionally more than an accent: the
 * background, card/surface ramp, borders, controls, selected/disabled states, dialogs and
 * navigation surfaces all belong to the theme, so Forest/Midnight/Burgundy read as distinct rooms
 * rather than recoloured buttons on the Nocturne ramp.
 */
internal data class ThemePalette(
    val background: Color,
    val onBackground: Color,
    val surface: Color,
    val onSurface: Color,
    val surfaceVariant: Color,
    val onSurfaceVariant: Color,
    val elevatedSurface: Color,
    val cardSurface: Color,
    val outline: Color,
    val outlineVariant: Color,
    val divider: Color,
    val primary: AccentPalette,
    val secondary: AccentPalette,
    val tertiary: AccentPalette,
    val control: Color,
    val onControl: Color,
    val controlTrack: Color,
    val selectedContainer: Color,
    val onSelectedContainer: Color,
    val disabledContent: Color,
    val disabledContainer: Color,
    val dialogSurface: Color,
    val navigationSurface: Color,
    val surfaceDim: Color,
    val surfaceBright: Color,
    val surfaceContainerLowest: Color,
    val surfaceContainerLow: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val surfaceContainerHighest: Color,
    val inverseSurface: Color,
    val inverseOnSurface: Color,
    val inversePrimary: Color,
    val scrim: Color,
    val scrimSoft: Color,
    val scrimStrong: Color,
    val onScrim: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
)

internal data class ThemeDefinition(
    /** Permanent storage id retained for saved preferences and backup compatibility. */
    val id: String,
    val nameRes: Int,
    val descriptionRes: Int,
    val dark: ThemePalette,
    val light: ThemePalette,
) {
    fun palette(isDark: Boolean): ThemePalette = if (isDark) dark else light
}

private data class ThemeBase(
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val outline: Color,
    val text: Color,
    val muted: Color,
    val primary: Color,
    val onPrimary: Color,
    val secondary: Color,
    val tertiary: Color,
    val primaryContainer: AccentPalette? = null,
)

private fun blend(from: Color, to: Color, fraction: Float): Color {
    val f = fraction.coerceIn(0f, 1f)
    return Color(
        red = from.red + (to.red - from.red) * f,
        green = from.green + (to.green - from.green) * f,
        blue = from.blue + (to.blue - from.blue) * f,
        alpha = from.alpha + (to.alpha - from.alpha) * f,
    )
}

/** Builds the full role set from a theme's own base values. Nothing is shared with another theme. */
private fun fullPalette(dark: Boolean, base: ThemeBase): ThemePalette {
    val containerMix = if (dark) 0.20f else 0.18f
    val primary = base.primaryContainer
        ?: AccentPalette(base.primary, base.onPrimary, blend(base.surfaceVariant, base.primary, containerMix), base.text)
    val onSecondary = if (dark) base.background else Color.White
    val onTertiary = if (dark) base.background else Color.White
    val secondary = AccentPalette(
        base.secondary, onSecondary,
        blend(base.surfaceVariant, base.secondary, containerMix), base.text,
    )
    val tertiary = AccentPalette(
        base.tertiary, onTertiary,
        blend(base.surfaceVariant, base.tertiary, containerMix), base.text,
    )
    val outlineVariant = blend(base.outline, base.text, 0.08f)
    val disabledContent = blend(base.muted, base.background, 0.18f)
    val disabledContainer = blend(base.surfaceVariant, base.surface, 0.25f)

    val dim: Color
    val bright: Color
    val lowest: Color
    val low: Color
    val container: Color
    val high: Color
    val highest = base.surfaceVariant
    if (dark) {
        dim = base.background
        lowest = blend(base.background, base.surface, 0.35f)
        low = blend(base.background, base.surface, 0.65f)
        container = blend(base.surface, base.surfaceVariant, 0.25f)
        high = blend(base.surface, base.surfaceVariant, 0.60f)
        bright = blend(base.surfaceVariant, base.text, 0.12f)
    } else {
        dim = blend(base.surfaceVariant, base.outline, 0.12f)
        lowest = base.surface
        low = blend(base.background, base.surface, 0.68f)
        container = blend(base.background, base.surface, 0.48f)
        high = blend(base.background, base.surface, 0.28f)
        bright = blend(base.surface, base.outline, 0.05f)
    }

    return ThemePalette(
        background = base.background,
        onBackground = base.text,
        surface = base.surface,
        onSurface = base.text,
        surfaceVariant = base.surfaceVariant,
        onSurfaceVariant = base.muted,
        elevatedSurface = high,
        cardSurface = base.surface,
        outline = base.outline,
        outlineVariant = outlineVariant,
        divider = outlineVariant,
        primary = primary,
        secondary = secondary,
        tertiary = tertiary,
        control = primary.primary,
        onControl = primary.onPrimary,
        controlTrack = outlineVariant,
        selectedContainer = primary.container,
        onSelectedContainer = primary.onContainer,
        disabledContent = disabledContent,
        disabledContainer = disabledContainer,
        dialogSurface = high,
        navigationSurface = low,
        surfaceDim = dim,
        surfaceBright = bright,
        surfaceContainerLowest = lowest,
        surfaceContainerLow = low,
        surfaceContainer = container,
        surfaceContainerHigh = high,
        surfaceContainerHighest = highest,
        inverseSurface = base.text,
        inverseOnSurface = base.surface,
        inversePrimary = primary.container,
        scrim = Color(0xFF000000),
        scrimSoft = Color(0x4D000000),
        scrimStrong = Color(0xC0000000),
        onScrim = Color.White,
        // Semantic error roles are fixed across themes; they never take on an accent tint.
        error = if (dark) Color(0xFFF2A7AC) else Color(0xFF9C3A43),
        onError = if (dark) Color(0xFF3B0A0D) else Color.White,
        errorContainer = if (dark) Color(0xFF5B2227) else Color(0xFFFFDADB),
        onErrorContainer = if (dark) Color(0xFFFFDADD) else Color(0xFF41090D),
    )
}

private val NocturneDarkBase = ThemeBase(
    background = Color(0xFF0B0D0E), surface = Color(0xFF151819), surfaceVariant = Color(0xFF242829),
    outline = Color(0xFF827C70), text = Color(0xFFF0E8DE), muted = Color(0xFFBDBCB7),
    primary = Color(0xFFE9C58A), onPrimary = Color(0xFF211C15),
    secondary = Color(0xFFC9A46A), tertiary = Color(0xFFA6BACC),
    primaryContainer = AccentPalette(Color(0xFFE9C58A), Color(0xFF211C15), Color(0xFF393024), Color(0xFFF2E4CF)),
)
private val NocturneLightBase = ThemeBase(
    background = Color(0xFFF5F1EA), surface = Color(0xFFFFFFFF), surfaceVariant = Color(0xFFECE5D9),
    outline = Color(0xFF827665), text = Color(0xFF27221E), muted = Color(0xFF6D6252),
    primary = Color(0xFF825E2C), onPrimary = Color.White,
    secondary = Color(0xFF6E5127), tertiary = Color(0xFF4E6274),
    primaryContainer = AccentPalette(Color(0xFF825E2C), Color.White, Color(0xFFEFE1CC), Color(0xFF382918)),
)

private val ForestDarkBase = ThemeBase(
    background = Color(0xFF0A100C), surface = Color(0xFF111814), surfaceVariant = Color(0xFF1B241D),
    outline = Color(0xFF6E7F6F), text = Color(0xFFE8EFE4), muted = Color(0xFFAAB9A4),
    primary = Color(0xFFA9C08F), onPrimary = Color(0xFF0E160F),
    secondary = Color(0xFF7F9A6C), tertiary = Color(0xFFC9A85F),
)
private val ForestLightBase = ThemeBase(
    background = Color(0xFFF1F4EC), surface = Color(0xFFFAFCF7), surfaceVariant = Color(0xFFE3E9DA),
    outline = Color(0xFF71805F), text = Color(0xFF1C2318), muted = Color(0xFF5F6B57),
    primary = Color(0xFF3F5731), onPrimary = Color.White,
    secondary = Color(0xFF556E44), tertiary = Color(0xFF7E5416),
)

private val MidnightDarkBase = ThemeBase(
    background = Color(0xFF070C14), surface = Color(0xFF0F1622), surfaceVariant = Color(0xFF1A2433),
    outline = Color(0xFF5F7186), text = Color(0xFFE6EEF8), muted = Color(0xFFA8B8C9),
    primary = Color(0xFF9EC1E8), onPrimary = Color(0xFF071019),
    secondary = Color(0xFF6E93BC), tertiary = Color(0xFFC9A05C),
)
private val MidnightLightBase = ThemeBase(
    background = Color(0xFFF2F5FA), surface = Color(0xFFF9FBFE), surfaceVariant = Color(0xFFE2E9F2),
    outline = Color(0xFF6B7F94), text = Color(0xFF131A22), muted = Color(0xFF5A6875),
    primary = Color(0xFF2E5479), onPrimary = Color.White,
    secondary = Color(0xFF3F6388), tertiary = Color(0xFF8A5A2A),
)

private val BurgundyDarkBase = ThemeBase(
    background = Color(0xFF120B0D), surface = Color(0xFF1A1114), surfaceVariant = Color(0xFF261A1F),
    outline = Color(0xFF7E6469), text = Color(0xFFF3E7E8), muted = Color(0xFFC0A9AD),
    primary = Color(0xFFD9A6AE), onPrimary = Color(0xFF1D0E12),
    secondary = Color(0xFFB07B85), tertiary = Color(0xFFC9A05C),
)
private val BurgundyLightBase = ThemeBase(
    background = Color(0xFFF8F0F0), surface = Color(0xFFFEFAFA), surfaceVariant = Color(0xFFEEDDDF),
    outline = Color(0xFF86666C), text = Color(0xFF23161A), muted = Color(0xFF6F5A5E),
    primary = Color(0xFF6E2C3A), onPrimary = Color.White,
    secondary = Color(0xFF8A4250), tertiary = Color(0xFF7E5416),
)

/**
 * The four selectable themes. Stored ids remain Gold/Olive/Rose/Slate so existing preferences and
 * backups keep importing unchanged; their identities are now Nocturne Ivory, Forest Practice,
 * Burgundy Salon and Midnight Conservatoire respectively. `AppearanceRules.canonicalAccent` also
 * accepts the descriptive aliases for forward/backward safety.
 */
internal object ThemeCatalog {
    val themes: List<ThemeDefinition> = listOf(
        ThemeDefinition("Gold", R.string.theme_nocturne_ivory, R.string.theme_nocturne_ivory_desc,
            fullPalette(true, NocturneDarkBase), fullPalette(false, NocturneLightBase)),
        ThemeDefinition("Olive", R.string.theme_forest_practice, R.string.theme_forest_practice_desc,
            fullPalette(true, ForestDarkBase), fullPalette(false, ForestLightBase)),
        ThemeDefinition("Slate", R.string.theme_midnight_conservatoire, R.string.theme_midnight_conservatoire_desc,
            fullPalette(true, MidnightDarkBase), fullPalette(false, MidnightLightBase)),
        ThemeDefinition("Rose", R.string.theme_burgundy_salon, R.string.theme_burgundy_salon_desc,
            fullPalette(true, BurgundyDarkBase), fullPalette(false, BurgundyLightBase)),
    )
    val default: ThemeDefinition = themes.first()

    fun definition(accent: String?): ThemeDefinition {
        val canonical = AppearanceRules.canonicalAccent(accent.orEmpty()) ?: return default
        return themes.firstOrNull { it.id == canonical } ?: default
    }

    fun palette(dark: Boolean, accent: String?): ThemePalette = definition(accent).palette(dark)
}

/** Accepts any stored accent/alias; unknown values fall back to Nocturne Ivory (Gold). */
internal fun accentPalette(dark: Boolean, accent: String): AccentPalette =
    ThemeCatalog.palette(dark, accent).primary

internal fun secondaryAccentPalette(dark: Boolean, accent: String): AccentPalette =
    ThemeCatalog.palette(dark, accent).secondary

internal fun tertiaryAccentPalette(dark: Boolean, accent: String): AccentPalette =
    ThemeCatalog.palette(dark, accent).tertiary

internal fun themePalette(dark: Boolean, accent: String): ThemePalette =
    ThemeCatalog.palette(dark, accent)

/**
 * Shared semantic palette for Compose and platform RemoteViews; no widget-only accent copies.
 *
 * Every accent family and every surface role comes from the selected [ThemeDefinition]. All
 * Material 3 surface-container roles are explicit, so dialogs, menus, sheets and navigation never
 * fall back to the baseline violet. Semantic success/streak/miss values stay theme-independent.
 */
internal fun journalColors(dark: Boolean, appearance: Appearance): ColorScheme {
    val palette = ThemeCatalog.palette(dark, appearance.accent)
    return if (dark) darkColorScheme(
        primary = palette.primary.primary, onPrimary = palette.primary.onPrimary,
        primaryContainer = palette.primary.container, onPrimaryContainer = palette.primary.onContainer,
        secondary = palette.secondary.primary, onSecondary = palette.secondary.onPrimary,
        secondaryContainer = palette.secondary.container, onSecondaryContainer = palette.secondary.onContainer,
        tertiary = palette.tertiary.primary, onTertiary = palette.tertiary.onPrimary,
        tertiaryContainer = palette.tertiary.container, onTertiaryContainer = palette.tertiary.onContainer,
        background = palette.background, onBackground = palette.onBackground,
        surface = palette.cardSurface, onSurface = palette.onSurface,
        surfaceVariant = palette.surfaceVariant, onSurfaceVariant = palette.onSurfaceVariant,
        surfaceTint = palette.control, inverseSurface = palette.inverseSurface,
        inverseOnSurface = palette.inverseOnSurface, inversePrimary = palette.inversePrimary,
        error = palette.error, onError = palette.onError,
        errorContainer = palette.errorContainer, onErrorContainer = palette.onErrorContainer,
        outline = palette.outline, outlineVariant = palette.outlineVariant, scrim = palette.scrim,
        surfaceDim = palette.surfaceDim, surfaceBright = palette.surfaceBright,
        surfaceContainerLowest = palette.surfaceContainerLowest,
        surfaceContainerLow = palette.surfaceContainerLow,
        surfaceContainer = palette.surfaceContainer,
        surfaceContainerHigh = palette.surfaceContainerHigh,
        surfaceContainerHighest = palette.surfaceContainerHighest,
    ) else lightColorScheme(
        primary = palette.primary.primary, onPrimary = palette.primary.onPrimary,
        primaryContainer = palette.primary.container, onPrimaryContainer = palette.primary.onContainer,
        secondary = palette.secondary.primary, onSecondary = palette.secondary.onPrimary,
        secondaryContainer = palette.secondary.container, onSecondaryContainer = palette.secondary.onContainer,
        tertiary = palette.tertiary.primary, onTertiary = palette.tertiary.onPrimary,
        tertiaryContainer = palette.tertiary.container, onTertiaryContainer = palette.tertiary.onContainer,
        background = palette.background, onBackground = palette.onBackground,
        surface = palette.cardSurface, onSurface = palette.onSurface,
        surfaceVariant = palette.surfaceVariant, onSurfaceVariant = palette.onSurfaceVariant,
        surfaceTint = palette.control, inverseSurface = palette.inverseSurface,
        inverseOnSurface = palette.inverseOnSurface, inversePrimary = palette.inversePrimary,
        error = palette.error, onError = palette.onError,
        errorContainer = palette.errorContainer, onErrorContainer = palette.onErrorContainer,
        outline = palette.outline, outlineVariant = palette.outlineVariant, scrim = palette.scrim,
        surfaceDim = palette.surfaceDim, surfaceBright = palette.surfaceBright,
        surfaceContainerLowest = palette.surfaceContainerLowest,
        surfaceContainerLow = palette.surfaceContainerLow,
        surfaceContainer = palette.surfaceContainer,
        surfaceContainerHigh = palette.surfaceContainerHigh,
        surfaceContainerHighest = palette.surfaceContainerHighest,
    )
}

/**
 * Stage 7B owner-approved dark admin surface. Keep app-wide themes and typography intact; admin
 * genuinely needs its own neutral greys, so its containers come from those greys rather than any
 * selectable theme.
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
