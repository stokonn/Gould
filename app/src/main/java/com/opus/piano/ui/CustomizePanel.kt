package com.opus.piano.ui

import com.opus.piano.appContainer
import com.opus.piano.data.ProfileSettings
import com.opus.piano.i18n.L
import com.opus.piano.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.opus.piano.preferences.*

@Composable internal fun CustomizePanel(profile: ProfileViewModel, settings: ProfileSettings, busy: Boolean) {
    val a = LocalAppearance.current
    val store = LocalContext.current.appContainer.appearance
    var reset by remember { mutableStateOf(false) }
    val selectedId = AppearanceRules.canonicalAccent(a.accent) ?: ThemeCatalog.default.id
    val modeLabel = when (settings.theme) {
        "Light" -> L.fixed("Light")
        "Dark" -> L.fixed("Dark")
        else -> L.s(R.string.msg_follow_system_1b16)
    }
    JournalCard {
        CompactSection(L.s(R.string.theme_gallery_title))
        Text(L.s(R.string.theme_gallery_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ThemeCatalog.themes.forEach { theme ->
                val unlocked = theme.id in a.unlockedThemes
                ThemeOptionCard(
                    theme = theme,
                    selected = theme.id == selectedId,
                    unlocked = unlocked,
                    busy = busy,
                    mode = settings.theme,
                    typography = settings.typography,
                    appearance = a,
                    modeLabel = modeLabel,
                    onSelect = {
                        if (unlocked && !busy) store.edit { it.copy(accent = theme.id) }
                    },
                )
            }
        }
    }
    JournalCard {
        CompactSection(L.s(R.string.ui010_color_and_surfaces))
        Text(L.s(R.string.ui010_card_style_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Choice(
            L.s(R.string.msg_card_style_f910),
            listOf(AppearanceRules.CARD_ELEVATED, AppearanceRules.CARD_FLAT, AppearanceRules.CARD_OUTLINED),
            a.cards,
            modifier = Modifier.fillMaxWidth(),
        ) { value ->
            store.edit { it.copy(cards = AppearanceRules.canonicalCardStyle(value) ?: AppearanceRules.DEFAULT_CARD_STYLE) }
        }
        Text(L.s(R.string.ui010_card_style_preview), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // Show the sample on the page background so Flat remains visibly distinct from the parent panel.
        Box(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.background)
                .padding(10.dp),
        ) {
            JournalCardSurface(
                style = a.cards,
                modifier = Modifier.fillMaxWidth().semantics {
                    contentDescription = L.s(R.string.ui010_card_style_preview_accessibility, L.fixed(a.cards))
                },
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Outlined.MusicNote, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(L.s(R.string.theme_preview_title), style = MaterialTheme.typography.titleSmall)
                        Text(L.s(R.string.theme_preview_subtitle), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(L.s(R.string.theme_preview_practice), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
    JournalCard {
        CompactSection(L.s(R.string.ui010_repertoire_display))
        Choice(L.s(R.string.msg_density_f916), listOf("Compact", "Comfortable"), a.density, modifier = Modifier.fillMaxWidth()) { value ->
            store.edit { it.copy(density = value) }
        }
        Choice(L.s(R.string.msg_sort_adc4), AppearanceRules.sorts, a.sort, modifier = Modifier.fillMaxWidth()) { value ->
            store.edit { it.copy(sort = value) }
        }
    }
    JournalSecondaryButton(onClick = { reset = true }) { Text(L.s(R.string.msg_reset_appearance_6a59)) }
    if (reset) AlertDialog(
        onDismissRequest = { reset = false },
        title = { Text(L.s(R.string.msg_reset_appearance_fa24)) },
        text = { Text(L.s(R.string.msg_reset_visual_preferences_only_your_profile_p_cec0)) },
        confirmButton = { JournalTextButton(onClick = { profile.resetAppearance(); reset = false }) { Text(L.s(R.string.msg_reset_44c5)) } },
        dismissButton = { JournalTextButton(onClick = { reset = false }) { Text(L.s(R.string.msg_cancel_77df)) } },
    )
}

@Composable private fun ThemeOptionCard(
    theme: ThemeDefinition,
    selected: Boolean,
    unlocked: Boolean,
    busy: Boolean,
    mode: String,
    typography: String,
    appearance: Appearance,
    modeLabel: String,
    onSelect: () -> Unit,
) {
    val enabled = unlocked && !busy
    val tokens = journalCardTokens()
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else when (tokens.kind) {
        CardStyleKind.ELEVATED -> LocalJournalSemantics.current.divider
        CardStyleKind.OUTLINED -> MaterialTheme.colorScheme.outline
        CardStyleKind.FLAT -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val borderWidth = if (selected) 2.dp else when (tokens.kind) {
        CardStyleKind.ELEVATED -> 1.dp
        CardStyleKind.OUTLINED -> 1.5.dp
        CardStyleKind.FLAT -> 0.dp
    }
    val name = L.s(theme.nameRes)
    Surface(
        modifier = Modifier.fillMaxWidth()
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect),
        shape = tokens.shape,
        color = tokens.fill,
        border = if (borderWidth == 0.dp) null else BorderStroke(borderWidth, borderColor),
        shadowElevation = tokens.shadowElevation,
        tonalElevation = 0.dp,
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RadioButton(selected = selected, onClick = null, enabled = unlocked)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(name, style = MaterialTheme.typography.titleMedium)
                    Text(L.s(theme.descriptionRes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (selected) Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                else if (!unlocked) Icon(Icons.Outlined.Lock, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when {
                selected -> Text(L.s(R.string.theme_preview_selected), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                !unlocked -> {
                    val days = com.opus.piano.activity.domain.ActivityTheme.ofAccent(theme.id)?.requiredDays ?: 0
                    Text(L.s(R.string.theme_unlock_requirement, days), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            ThemePreview(theme, mode, typography, appearance, modeLabel)
        }
    }
}

/** Renders a live miniature with the candidate theme's real MaterialTheme/ColorScheme. */
@Composable private fun ThemePreview(theme: ThemeDefinition, mode: String, typography: String, appearance: Appearance, modeLabel: String) {
    val candidate = appearance.copy(accent = theme.id)
    OpusTheme(theme = mode, typography = typography, appearance = candidate) {
        val scheme = MaterialTheme.colorScheme
        val semantics = LocalJournalSemantics.current
        val name = L.s(theme.nameRes)
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(scheme.background)
                .semantics { contentDescription = L.s(R.string.theme_preview_accessibility, name, modeLabel) }
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(L.s(R.string.theme_preview_title), style = MaterialTheme.typography.titleSmall, color = scheme.onBackground)
                    Text(L.s(R.string.theme_preview_subtitle), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(scheme.primary))
                    Box(Modifier.size(12.dp).clip(CircleShape).background(scheme.secondary))
                    Box(Modifier.size(12.dp).clip(CircleShape).background(scheme.tertiary))
                }
            }
            JournalCard(padding = PaddingValues(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.MusicNote, null, Modifier.size(20.dp), tint = scheme.primary)
                    Column(Modifier.weight(1f)) {
                        Text(L.s(R.string.theme_preview_title), style = MaterialTheme.typography.titleSmall)
                        Text(L.s(R.string.theme_preview_subtitle), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                    Surface(shape = RoundedCornerShape(8.dp), color = semantics.action, contentColor = semantics.onAction) {
                        Text(L.s(R.string.theme_preview_practice), Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(shape = RoundedCornerShape(8.dp), color = semantics.selectedContainer, contentColor = semantics.onSelectedContainer) {
                        Text(L.s(R.string.theme_preview_selected), Modifier.padding(horizontal = 8.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall)
                    }
                    LinearProgressIndicator(
                        progress = { 0.62f },
                        modifier = Modifier.weight(1f).height(6.dp),
                        color = scheme.primary,
                        trackColor = semantics.controlTrack,
                    )
                    RadioButton(selected = true, onClick = null, modifier = Modifier.size(28.dp), colors = RadioButtonDefaults.colors(selectedColor = scheme.primary))
                }
            }
        }
    }
}
