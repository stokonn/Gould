package com.opus.piano.ui

import com.opus.piano.i18n.L
import com.opus.piano.R
import com.opus.piano.data.ProfileSettings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** One central Appearance destination: Themes, Layout (Home/Profile/Metrics), Typography, Cosmetics. */
@Composable internal fun AppearanceScreen(profile: ProfileViewModel, activity: ActivityViewModel, back: () -> Unit) {
    val settings by profile.settings.collectAsStateWithLifecycle()
    val busy by profile.busy.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(onBack = back)
    Column(Modifier.fillMaxSize()) {
        CatalogBack(L.s(R.string.settings_appearance)) { back() }
        ScrollableTabRow(
            tab,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.primary,
            edgePadding = JournalSpace.small,
        ) {
            Tab(tab == 0, onClick = { tab = 0 }, text = { Text(L.s(R.string.appearance_tab_themes)) })
            Tab(tab == 1, onClick = { tab = 1 }, text = { Text(L.s(R.string.appearance_tab_layout)) })
            Tab(tab == 2, onClick = { tab = 2 }, text = { Text(L.s(R.string.msg_typography_f4be)) })
            Tab(tab == 3, onClick = { tab = 3 }, text = { Text(L.s(R.string.appearance_tab_cosmetics)) })
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when (tab) {
                0 -> ThemesTab(profile, settings, busy)
                1 -> AppearanceLayoutTab(profile)
                2 -> TypographyTab(profile, settings, busy)
                3 -> CosmeticCollectionContent(activity)
            }
        }
    }
}

@Composable private fun ThemesTab(profile: ProfileViewModel, settings: ProfileSettings, busy: Boolean) {
    val clearance = LocalFloatingNavigationClearance.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(JournalSpace.page).padding(bottom = clearance),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Panel {
            SectionTitle(L.s(R.string.settings_theme))
            listOf("System", "Light", "Dark").forEach { theme ->
                Surface(
                    modifier = Modifier.semantics { selected = settings.theme == theme; role = Role.RadioButton },
                    onClick = { if (!busy) profile.theme(theme) },
                    enabled = !busy,
                ) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(settings.theme == theme, null)
                        Spacer(Modifier.width(12.dp))
                        Text(if (theme == "System") L.s(R.string.msg_follow_system_1b16) else L.fixed(theme))
                    }
                }
            }
            Text(L.s(R.string.msg_text_size_and_motion_follow_android_accessib_8163), style = MaterialTheme.typography.bodySmall)
        }
        CustomizePanel(profile, settings, busy)
    }
}

@Composable private fun TypographyTab(profile: ProfileViewModel, settings: ProfileSettings, busy: Boolean) {
    val clearance = LocalFloatingNavigationClearance.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(JournalSpace.page).padding(bottom = clearance),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Panel {
            SectionTitle(L.s(R.string.msg_typography_f4be))
            listOf("Editorial" to L.s(R.string.msg_goldberg_typography_6730), "System" to L.s(R.string.msg_system_font_53af)).forEach { (id, label) ->
                Surface(
                    onClick = { profile.typography(id) },
                    enabled = !busy,
                    modifier = Modifier.semantics { selected = settings.typography == id; role = Role.RadioButton },
                ) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(settings.typography == id, null)
                        Spacer(Modifier.width(12.dp))
                        Text(L.fixed(label))
                    }
                }
            }
            Text(L.s(R.string.msg_cormorant_garamond_headings_with_inter_text_21da), style = MaterialTheme.typography.bodySmall)
        }
    }
}
