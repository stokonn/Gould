package com.opus.piano.ui

import com.opus.piano.R
import com.opus.piano.appContainer
import com.opus.piano.data.BadgeProgress
import com.opus.piano.data.ProfileSettings
import com.opus.piano.i18n.L
import com.opus.piano.preferences.AppearanceRules
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

private val SCREEN_DRAFT_SAVER = listSaver<ScreenDraft, String>(
    save = { listOf(it.encode()) },
    restore = { it.firstOrNull()?.let(ScreenDraft::decode) },
)

private data class CustomizationSection(val id: String, val label: String)

/** One central customization destination: Home, Profile, Themes and colours, Card style, Typography, Cosmetics. */
@Composable internal fun AppearanceScreen(
    profile: ProfileViewModel,
    activity: ActivityViewModel,
    back: () -> Unit,
    initialSection: String = "home",
    library: LibraryState = LibraryState(),
    badges: List<BadgeProgress> = emptyList(),
) {
    val context = LocalContext.current
    val store = context.appContainer.appearance
    val appearance = LocalAppearance.current
    val settings by profile.settings.collectAsStateWithLifecycle()
    val busy by profile.busy.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val sections = remember {
        listOf(
            CustomizationSection("home", L.s(R.string.customization_section_home)),
            CustomizationSection("profile", L.s(R.string.customization_section_profile)),
            CustomizationSection("themes", L.s(R.string.customization_section_themes)),
            CustomizationSection("cards", L.s(R.string.customization_section_card_style)),
            CustomizationSection("typography", L.s(R.string.msg_typography_f4be)),
            CustomizationSection("cosmetics", L.s(R.string.appearance_tab_cosmetics)),
        )
    }
    var section by rememberSaveable { mutableStateOf(initialSection.takeIf { id -> sections.any { it.id == id } } ?: "home") }
    val savedHome = draftFor(appearance, false)
    val savedProfile = draftFor(appearance, true)
    var homeDraft by rememberSaveable(stateSaver = SCREEN_DRAFT_SAVER) { mutableStateOf(savedHome) }
    var profileDraft by rememberSaveable(stateSaver = SCREEN_DRAFT_SAVER) { mutableStateOf(savedProfile) }
    var unsavedAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var showcaseEdit by remember { mutableStateOf(false) }
    val draftSection = section == "home" || section == "profile"

    fun currentDraft(): ScreenDraft = if (section == "profile") profileDraft else homeDraft
    fun isDirty(): Boolean = when (section) {
        "home" -> homeDraft != savedHome
        "profile" -> profileDraft != savedProfile
        else -> false
    }
    fun resetDraft(target: String) {
        if (target == "home") homeDraft = draftFor(appearance, false)
        if (target == "profile") profileDraft = draftFor(appearance, true)
    }
    fun saveActive(after: () -> Unit = {}) {
        if (!draftSection) { after(); return }
        val screen = section
        val draft = currentDraft()
        scope.launch {
            val result = store.persist { current ->
                if (screen == "profile") current.copy(
                    profileLayout = draft.layout,
                    profileMetrics = draft.statistics,
                    profileSections = AppearanceRules.profile,
                    hiddenProfile = emptySet(),
                ) else current.copy(
                    homeLayout = draft.layout,
                    metrics = draft.statistics,
                    homeSections = AppearanceRules.home,
                    hiddenHome = emptySet(),
                )
            }
            result.onSuccess { saved ->
                if (screen == "profile") profileDraft = draftFor(saved, true) else homeDraft = draftFor(saved, false)
                after()
            }.onFailure {
                error = L.s(R.string.customization_save_failed)
            }
        }
    }
    fun requestLeave(action: () -> Unit) {
        if (isDirty()) unsavedAction = action else action()
    }
    fun switchSection(target: String) {
        if (target == section) return
        requestLeave {
            section = target
            resetDraft(target)
        }
    }
    BackHandler { requestLeave { back() } }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (draftSection) {
                IconButton(onClick = { requestLeave { back() } }) {
                    Icon(Icons.Outlined.Close, L.s(R.string.msg_cancel_77df))
                }
            } else {
                IconButton(onClick = back) {
                    Icon(Icons.Outlined.ArrowBack, L.s(R.string.discover_back))
                }
            }
            Text(L.s(R.string.customization_title), Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge, maxLines = 1)
            if (draftSection) {
                JournalTextButton(onClick = { saveActive() }, enabled = isDirty()) {
                    Text(L.s(R.string.msg_save_efc0))
                }
            }
        }
        ScrollableTabRow(
            selectedTabIndex = sections.indexOfFirst { it.id == section }.coerceAtLeast(0),
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.primary,
            edgePadding = JournalSpace.small,
        ) {
            sections.forEach { item ->
                Tab(
                    selected = section == item.id,
                    onClick = { switchSection(item.id) },
                    text = { Text(item.label, maxLines = 1) },
                )
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when (section) {
                "home" -> CollageEditor(
                    profileScreen = false,
                    draft = homeDraft,
                    onDraftChange = { homeDraft = it },
                    saved = savedHome,
                    preview = { draft ->
                        CompositionLocalProvider(LocalAppearance provides appearance.copy(homeLayout = draft.layout, metrics = draft.statistics)) {
                            BalancedHome(
                                library = library,
                                name = settings.username,
                                startPractice = {}, history = {}, browseRepertoire = {},
                                activity = activity,
                                layoutOverride = draft.layout,
                                previewMode = true,
                            )
                        }
                    },
                )
                "profile" -> CollageEditor(
                    profileScreen = true,
                    draft = profileDraft,
                    onDraftChange = { profileDraft = it },
                    saved = savedProfile,
                    preview = { draft ->
                        CompositionLocalProvider(LocalAppearance provides appearance.copy(profileLayout = draft.layout, profileMetrics = draft.statistics)) {
                            ProfileScreen(
                                state = library, badges = badges, profile = profile,
                                settingsAction = {}, allBadges = {}, history = {}, badgeDetail = {},
                                activity = activity,
                                layoutOverride = draft.layout,
                                previewMode = true,
                            )
                        }
                    },
                    extraSettings = {
                        JournalCard {
                            CompactSection(L.s(R.string.customization_profile_details_title))
                            Text(L.s(R.string.customization_profile_details_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            JournalSecondaryButton(onClick = { profile.beginProfileEdit() }, enabled = !busy) {
                                Text(L.s(R.string.msg_edit_profile_cd28))
                            }
                        }
                        JournalCard {
                            CompactSection(L.s(R.string.ui010_favorite_composers))
                            Text(L.s(R.string.customization_immediate_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FavoriteComposersSettingsEditor(profile, enabled = !busy)
                        }
                        JournalCard {
                            CompactSection(L.s(R.string.msg_badge_showcase_6868))
                            Text(L.s(R.string.customization_immediate_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            JournalSecondaryButton(onClick = { showcaseEdit = true }, enabled = !busy) {
                                Text(L.s(R.string.customization_edit_showcase))
                            }
                        }
                    },
                )
                "themes" -> ThemesTab(profile, settings, busy)
                "cards" -> CardStyleTab(settings, busy)
                "typography" -> TypographyTab(profile, settings, busy)
                "cosmetics" -> CosmeticCollectionContent(activity)
            }
        }
    }
    if (showcaseEdit) ShowcaseEditor(settings, badges, busy, profile) { showcaseEdit = false }
    unsavedAction?.let { after ->
        AlertDialog(
            onDismissRequest = { unsavedAction = null },
            title = { Text(L.s(R.string.customization_unsaved_title)) },
            text = { Text(L.s(R.string.customization_unsaved_message)) },
            confirmButton = {
                JournalPrimaryButton(onClick = {
                    val action = after
                    unsavedAction = null
                    saveActive(action)
                }) { Text(L.s(R.string.msg_save_efc0)) }
            },
            dismissButton = {
                Column {
                    JournalTextButton(onClick = {
                        val action = after
                        unsavedAction = null
                        resetDraft(section)
                        action()
                    }) { Text(L.s(R.string.profile_edit_discard)) }
                    JournalTextButton(onClick = { unsavedAction = null }) { Text(L.s(R.string.profile_edit_keep)) }
                }
            },
        )
    }
    error?.let { message ->
        AlertDialog(
            onDismissRequest = { error = null },
            title = { Text(L.s(R.string.msg_operation_failed_please_retry_e_message_orem_bb69, "")) },
            text = { Text(message) },
            confirmButton = { JournalTextButton(onClick = { error = null }) { Text(L.s(R.string.msg_close_bbfa)) } },
        )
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

@Composable private fun CardStyleTab(settings: ProfileSettings, busy: Boolean) {
    val a = LocalAppearance.current
    val store = LocalContext.current.appContainer.appearance
    val clearance = LocalFloatingNavigationClearance.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(JournalSpace.page).padding(bottom = clearance),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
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
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.background).padding(10.dp),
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
