package com.opus.piano.ui

import com.opus.piano.i18n.L
import com.opus.piano.R
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.unit.dp

val Gold = Color(0xFFB28B54)
val Ivory = Color(0xFFF0E8DE)
object JournalSpace { val tiny=4.dp; val small=8.dp; val medium=16.dp; val page=20.dp; val large=28.dp; val touch=48.dp }
val LocalAppearance = androidx.compose.runtime.staticCompositionLocalOf { com.opus.piano.preferences.Appearance() }

/**
 * Semantic accents shared by every screen. They are deliberately separate from
 * [androidx.compose.material3.ColorScheme.primary]: primary carries the selected accent, while
 * these roles always mean the same thing:
 *
 * - [success] — a completed goal, a fulfilled condition, a saved state;
 * - [streak] — continuity (streaks, freezes, weekly continuity);
 * - [action] — primary actions and the currently selected important emphasis.
 *
 * [success] and [streak] are fixed so their meaning survives every theme. [action] follows the
 * active accent family (Gold, Olive, Rose, Slate): it is theme-dependent UI, so it must never stay
 * pink when another theme is selected. Each pair is legible in its own mode, so no screen has to
 * pick colours by hand.
 */
data class JournalSemantics(
    val success: Color,
    val successContainer: Color,
    val onSuccess: Color,
    val streak: Color,
    val streakContainer: Color,
    /** A genuinely missed day/week. Fixed red, never M3's pale pink error container. */
    val miss: Color,
    val action: Color,
    val onAction: Color,
    val actionContainer: Color,
    val onActionContainer: Color,
)

/** The action pair always comes from the selected accent family, never from a fixed pink. */
internal fun journalSemantics(dark: Boolean, appearance: com.opus.piano.preferences.Appearance): JournalSemantics {
    val accent = accentPalette(dark, appearance.accent)
    return if (dark) JournalSemantics(
        success = Color(0xFF7FC79B), successContainer = Color(0xFF1B3527), onSuccess = Color(0xFF08130D),
        streak = Color(0xFFE2A757), streakContainer = Color(0xFF35291A),
        miss = ActivityColors.miss,
        action = accent.primary, onAction = accent.onPrimary,
        actionContainer = accent.container, onActionContainer = accent.onContainer,
    ) else JournalSemantics(
        success = Color(0xFF2E6B46), successContainer = Color(0xFFDCEADF), onSuccess = Color.White,
        streak = Color(0xFF8A5A16), streakContainer = Color(0xFFF3E4C9),
        miss = ActivityColors.miss,
        action = accent.primary, onAction = accent.onPrimary,
        actionContainer = accent.container, onActionContainer = accent.onContainer,
    )
}
internal val JournalDarkSemantics = journalSemantics(true, com.opus.piano.preferences.Appearance())
internal val JournalLightSemantics = journalSemantics(false, com.opus.piano.preferences.Appearance())
val LocalJournalSemantics = androidx.compose.runtime.staticCompositionLocalOf { JournalDarkSemantics }

/**
 * The foreground that stays legible on an arbitrary filled surface (day tiles, chips). Uses the
 * actual luminance of the fill instead of assuming that a semantic container is always dark.
 */
fun readableOn(background: Color): Color =
    if (background.luminance() < 0.42f) Color(0xFFF7F3EC) else Color(0xFF1F1B17)
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun variableFamily(resource:Int)=FontFamily(*listOf(FontWeight.Normal,FontWeight.Medium,FontWeight.SemiBold,FontWeight.Bold).map { weight ->
    Font(resource,weight,variationSettings=FontVariation.Settings(FontVariation.weight(weight.weight)))
}.toTypedArray())
private val EditorialSerif=variableFamily(R.font.cormorant_garamond)
private val EditorialSans=variableFamily(R.font.inter)
private fun journalTypography(system: Boolean): Typography {
    val sans = if (system) FontFamily.Default else EditorialSans
    val serif = if (system) FontFamily.Default else EditorialSerif
    fun text(size: Int, height: Int, heading: Boolean = false, weight: FontWeight = FontWeight.Normal) =
        // Stage 7A round 3 (owner): includeFontPadding=false matches the Material 3 default.
        // The legacy font padding inflated text boxes with asymmetric extra leading (deep
        // descender space), which made visually centered rows/cards render top-biased on
        // real devices. Trimming the extra leading centers single-line labels and multi-line
        // blocks correctly without clipping glyphs or changing wrapping.
        TextStyle(fontFeatureSettings = "tnum", fontFamily = if (heading) serif else sans, fontSize = size.sp, lineHeight = height.sp, fontWeight = weight,
            platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false))
    return Typography(
        displayLarge = text(44, 52), displayMedium = text(38, 46), displaySmall = text(32, 40),
        headlineLarge = text(34, 38, true, FontWeight.Bold), headlineMedium = text(28, 32, true, FontWeight.SemiBold), headlineSmall = text(24, 32, true),
        titleLarge = text(22, 28, true, FontWeight.SemiBold), titleMedium = text(16, 22, weight = FontWeight.Medium), titleSmall = text(15, 22, weight = FontWeight.Medium),
        bodyLarge = text(15, 22), bodyMedium = text(14, 21), bodySmall = text(12, 18),
        labelLarge = text(14, 20, weight = FontWeight.Medium), labelMedium = text(12, 18, weight = FontWeight.Medium), labelSmall = text(11, 16, weight = FontWeight.Medium)
    )
}
@Composable fun OpusTheme(theme: String = "System", typography: String = "Editorial", appearance: com.opus.piano.preferences.Appearance = com.opus.piano.preferences.Appearance(), content: @Composable () -> Unit) {
    val dark=theme=="Dark" || (theme=="System" && androidx.compose.foundation.isSystemInDarkTheme())
    androidx.compose.runtime.CompositionLocalProvider(
        LocalAppearance provides appearance,
        LocalJournalSemantics provides androidx.compose.runtime.remember(dark, appearance.accent) { journalSemantics(dark, appearance) },
    ) {
        MaterialTheme(colorScheme=journalColors(dark, appearance),
            typography=androidx.compose.runtime.remember(typography) { journalTypography(typography=="System") },
            shapes=Shapes(small=androidx.compose.foundation.shape.RoundedCornerShape(12.dp),medium=androidx.compose.foundation.shape.RoundedCornerShape(if(appearance.cards=="Open") 0.dp else 14.dp),large=androidx.compose.foundation.shape.RoundedCornerShape(20.dp)),content=content)
    }
}

/** Decorative palettes stay centralized; never use these for ordinary screen text. */
object MusicalColors {
    val natural=Color(0xFFF3E7D2);val naturalPressed=Color(0xFFD2C0A3);val naturalInk=Color(0xFF27221E)
    val accidental=Color(0xFF25211E);val accidentalPressed=Color(0xFF62584D);val accidentalInk=Color(0xFFFFF7E9)
    val terminal=Color(0xFF211323);val terminalInk=Color(0xFFFFAFD7)
}

/** Fixed semantic colors keep Activity states recognizable in both Ivory and Nocturne. */
internal object ActivityColors {
    val training = Color(0xFF4F8A62)
    val dayOff = Color(0xFFB59C67)
    val miss = Color(0xFFB65C63)
}

/** Stage 7B owner-approved dark admin surface. Keep app-wide Ivory/Nocturne and
 * typography preferences intact; admin headings use the selected sans family. */
@Composable internal fun AdminTheme(content: @Composable () -> Unit) {
    val family = MaterialTheme.typography.bodyLarge.fontFamily
    val type = MaterialTheme.typography
    val adminType = type.copy(
        headlineLarge = type.headlineLarge.copy(fontFamily = family),
        headlineMedium = type.headlineMedium.copy(fontFamily = family),
        headlineSmall = type.headlineSmall.copy(fontFamily = family),
        titleLarge = type.titleLarge.copy(fontFamily = family),
    )
    val colors = adminColors()
    MaterialTheme(colorScheme = colors, typography = adminType) {
        Surface(modifier = androidx.compose.ui.Modifier.fillMaxSize(), color = colors.background, content = content)
    }
}
