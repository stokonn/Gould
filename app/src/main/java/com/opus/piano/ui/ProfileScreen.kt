package com.opus.piano.ui

import com.opus.piano.appContainer

import com.opus.piano.i18n.L
import com.opus.piano.R
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opus.piano.activity.domain.ActivityCosmetics
import com.opus.piano.data.*
import com.opus.piano.preferences.AppearanceRules
import com.opus.piano.preferences.CardLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.*

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun ProfileScreen(
    state: LibraryState,
    badges: List<BadgeProgress>,
    profile: ProfileViewModel,
    settingsAction: () -> Unit,
    allBadges: () -> Unit,
    history: () -> Unit,
    badgeDetail: (String) -> Unit,
    customizeCosmetics: (() -> Unit)? = null,
    activity: ActivityViewModel? = null,
    layoutOverride: List<CardLayout>? = null,
    previewMode: Boolean = false,
) {
    val settings by profile.settings.collectAsStateWithLifecycle()
    val cosmeticState by activity?.state?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(ActivityUiState()) }
    val equipped = cosmeticState.loadout.associate { it.category to ActivityCosmetics.byId[it.cosmeticId] }
    val busy by profile.busy.collectAsStateWithLifecycle()
    val googleAccount by profile.googleAccount.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val app = context.appContainer
    val metered by app.media.cellular.collectAsStateWithLifecycle()
    LaunchedEffect(googleAccount, metered) { if (!previewMode && googleAccount != null) profile.refreshGooglePhoto() }
    var showcaseEdit by rememberSaveable { mutableStateOf(false) }
    val avatar by produceState<android.graphics.Bitmap?>(null, settings.avatar) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                val bytes = android.util.Base64.decode(settings.avatar, android.util.Base64.DEFAULT)
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()
        }
    }
    val catalog by app.catalogRepository.snapshot.collectAsStateWithLifecycle(CatalogSnapshot(emptyList(), emptyList()))
    val favorites by profile.favoriteComposers.collectAsStateWithLifecycle()
    val catalogueArtists by produceState<List<com.opus.piano.data.catalogue.CatalogueEntity>>(emptyList(), favorites) {
        value = withContext(Dispatchers.IO) {
            runCatching { app.discover.filters().artists }.getOrDefault(emptyList())
        }
    }
    val favoriteEntries: List<Triple<String?, String, Boolean>> = buildList {
        favorites.forEach { fav ->
            val catalogue = catalogueArtists.firstOrNull { it.id == fav.composerId }
            if (catalogue != null) add(Triple(catalogue.id, catalogue.title, false))
            else if (com.opus.piano.data.FavoriteComposers.isCustom(fav.composerId)) add(Triple(null, com.opus.piano.data.FavoriteComposers.customName(fav.composerId), true))
            else add(Triple(null, L.s(R.string.favorite_composers_unavailable_name), false))
        }
        if (isEmpty() && settings.favoriteArtist.isNotBlank()) {
            val legacyName = settings.favoriteArtist
            val resolved = catalogueArtists.firstOrNull { catalogText(it.title) == catalogText(legacyName) }
            add(Triple(resolved?.id, resolved?.title ?: legacyName, false))
        }
    }
    val showcased = settings.badgeIds.mapNotNull { id -> badges.firstOrNull { it.definition.id == id && it.unlocked } }.take(5)
    val fontScale = LocalDensity.current.fontScale
    val appearance = LocalAppearance.current
    val layout = layoutOverride ?: AppearanceRules.profileLayout(appearance)
    val statisticIds = AppearanceRules.profileStatistics(appearance)
    JournalViewport(spacing = 12.dp) {
        TourAnchor("profile") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                EditorialHeader(L.s(R.string.settings_profile), actions = {
                    IconButton(onClick = allBadges, enabled = !previewMode) {
                        Icon(Icons.Outlined.EmojiEvents, L.s(R.string.msg_badges_2c57), tint = MaterialTheme.colorScheme.primary)
                    }
                    customizeCosmetics?.let { action ->
                        IconButton(onClick = action, enabled = !previewMode) {
                            Icon(Icons.Outlined.CollectionsBookmark, L.s(R.string.activity_view_collection), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    IconButton(onClick = settingsAction, enabled = !previewMode) {
                        Icon(Icons.Outlined.Settings, L.s(R.string.settings_title), tint = MaterialTheme.colorScheme.primary)
                    }
                })
                if (layout.isEmpty()) {
                    JournalSubtleCard { Text(L.s(R.string.appearance_layout_empty_profile), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                CollageLayout(layout) { card, cardModifier ->
                    Box(cardModifier) {
                        when (card.id) {
                            // Badges are identity, so their default position stays above the statistics.
                            "profile_header" -> {
                                val profileTokens = journalCardTokens()
                                val avatarCosmetic = equipped["AVATAR"]
                                val frameCosmetic = equipped["FRAME"]
                                val backgroundCosmetic = equipped["BACKGROUND"]
                                val avatarColor = avatarCosmetic?.let { androidx.compose.ui.graphics.Color(it.color.toInt()) } ?: MaterialTheme.colorScheme.primary
                                val frameColor = frameCosmetic?.let { androidx.compose.ui.graphics.Color(it.color.toInt()) }
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = profileTokens.shape,
                                    color = profileTokens.fill,
                                    border = profileTokens.border,
                                    tonalElevation = 0.dp,
                                    shadowElevation = profileTokens.shadowElevation,
                                ) {
                                    Box(Modifier.fillMaxWidth()) {
                                        backgroundCosmetic?.let { background ->
                                            val tint = androidx.compose.ui.graphics.Color(background.color.toInt())
                                            Box(Modifier.matchParentSize().background(
                                                androidx.compose.ui.graphics.Brush.linearGradient(
                                                    listOf(tint.copy(alpha = .42f), tint.copy(alpha = .16f), tint.copy(alpha = .04f)),
                                                ),
                                            ))
                                        }
                                        Row(Modifier.fillMaxWidth().padding(PaddingValues(horizontal = 16.dp, vertical = 14.dp)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                            Box(Modifier.size(108.dp), contentAlignment = Alignment.Center) {
                                                Surface(
                                                    modifier = Modifier.size(104.dp),
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = .1f),
                                                    border = androidx.compose.foundation.BorderStroke(
                                                        if (frameCosmetic != null) 4.dp else 2.dp,
                                                        frameColor ?: MaterialTheme.colorScheme.primary.copy(alpha = .35f),
                                                    ),
                                                ) {
                                                    if (avatar != null) Image(avatar!!.asImageBitmap(), L.s(R.string.msg_profile_avatar_1671), contentScale = ContentScale.Crop)
                                                    else if (avatarCosmetic != null) {
                                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                            Text(cosmeticEmblem(avatarCosmetic), style = MaterialTheme.typography.headlineLarge, color = avatarColor)
                                                        }
                                                    } else {
                                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                            Icon(Icons.Outlined.Person, L.s(R.string.msg_default_avatar_400b), Modifier.padding(24.dp), tint = MaterialTheme.colorScheme.primary)
                                                        }
                                                    }
                                                }
                                                if (avatar != null && avatarCosmetic != null) {
                                                    Surface(
                                                        modifier = Modifier.align(Alignment.BottomEnd).size(36.dp),
                                                        shape = CircleShape,
                                                        color = MaterialTheme.colorScheme.surface,
                                                        border = androidx.compose.foundation.BorderStroke(2.dp, avatarColor),
                                                        tonalElevation = 2.dp,
                                                        shadowElevation = 2.dp,
                                                    ) {
                                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                            Text(cosmeticEmblem(avatarCosmetic), style = MaterialTheme.typography.titleMedium, color = avatarColor)
                                                        }
                                                    }
                                                }
                                            }
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text(settings.username.takeUnless { it.isBlank() || it == "Musician" } ?: L.s(R.string.ui010_pianist), style = MaterialTheme.typography.headlineLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                                Text(settings.biography.ifBlank { L.s(R.string.ui010_add_bio) }, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.Start, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                if (googleAccount == null) JournalTextButton(enabled = !busy && !previewMode, onClick = { profile.googleSignIn(context) }, contentPadding = PaddingValues(0.dp)) {
                                                    Text(L.s(R.string.google_sign_in), style = MaterialTheme.typography.labelMedium)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            "badges" -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.weight(1f)) { CompactSection(L.s(R.string.msg_badge_showcase_6868)) }
                                    IconButton(onClick = { showcaseEdit = true }, enabled = !previewMode) {
                                        Icon(Icons.Outlined.Add, L.s(R.string.msg_badge_showcase_6868))
                                    }
                                }
                                if (showcased.isEmpty()) Text(L.s(R.string.showcase_collection_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                else Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    showcased.forEach { badge ->
                                        Surface(
                                            onClick = { if (!previewMode) badgeDetail(badge.definition.id) },
                                            enabled = !previewMode,
                                            modifier = Modifier.size(84.dp).semantics { contentDescription = badge.definition.localizedName + " · " + localDateTime(badge.unlockedAt ?: 0) },
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surface,
                                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .35f)),
                                        ) { MedalArtwork(badge, Modifier.padding(5.dp)) }
                                    }
                                }
                            }
                            "statistics" -> {
                                val today = LocalDate.now()
                                JournalCard {
                                    Text(L.s(R.string.profile_glance_title), style = MaterialTheme.typography.titleMedium)
                                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                        statisticIds.forEachIndexed { index, id ->
                                            if (index > 0) VerticalDivider(
                                                Modifier.fillMaxHeight().padding(vertical = 4.dp),
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f),
                                            )
                                            Column(
                                                Modifier.weight(1f).semantics(mergeDescendants = true) {},
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Text(PracticeStatistics.label(id), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                JournalNumberText(PracticeStatistics.displayValue(id, state, cosmeticState, today), style = MaterialTheme.typography.titleLarge, maxLines = 2)
                                            }
                                        }
                                    }
                                }
                            }
                            "activity" -> {
                                val today = LocalDate.now()
                                val zone = ZoneId.systemDefault()
                                val recent = remember(state.sessions, cosmeticState.manualEntries, today) {
                                    PracticeInsights.unifiedRecentDays(state.sessions, cosmeticState.manualEntries, today, zone, 7)
                                }
                                val graphAccent = equipped["GRAPH"]?.let { androidx.compose.ui.graphics.Color(it.color.toInt()) } ?: MaterialTheme.colorScheme.primary
                                JournalCard {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Outlined.Insights, null, Modifier.size(18.dp), tint = graphAccent)
                                        Text(L.s(R.string.profile_last_seven_days), style = MaterialTheme.typography.titleSmall)
                                    }
                                    LastSevenDaysChart(durations = recent, accent = graphAccent, today = today)
                                }
                            }
                            "frequent" -> {
                                val top = state.pieces.mapNotNull { piece -> state.summary.practiceTotals[piece.id]?.takeIf { it > 0 }?.let { piece to it } }
                                    .sortedWith(compareByDescending<Pair<Piece, Long>> { it.second }.thenBy { it.first.title }).take(3)
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CompactSection(L.s(R.string.msg_most_practiced_1b36))
                                    JournalCard {
                                        if (top.isEmpty()) Text(L.s(R.string.profile_most_practiced_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        else top.forEachIndexed { index, (piece, millis) ->
                                            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .4f))
                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(piece.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                    if (piece.composer.isNotBlank()) Text(piece.composer, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                                Text(localizedPracticeTime(millis), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                    }
                                }
                            }
                            "history" -> JournalCard(Modifier.then(
                                if (previewMode) Modifier else Modifier.clickable(role = Role.Button, onClick = history),
                            )) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Icon(Icons.Outlined.History, null, tint = MaterialTheme.colorScheme.primary)
                                    Column(Modifier.weight(1f)) {
                                        Text(L.s(R.string.msg_session_history_d7e9), style = MaterialTheme.typography.titleSmall)
                                        Text(L.s(R.string.profile_practice_sessions), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Icon(Icons.Outlined.ChevronRight, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                            "favorites" -> Column(verticalArrangement = Arrangement.spacedBy(JournalSpace.tiny)) {
                                CompactSection(L.s(R.string.ui010_favorite_composers))
                                JournalCard {
                                    if (favoriteEntries.isEmpty()) {
                                        Text(L.s(R.string.ui010_select_artist), style = MaterialTheme.typography.titleMedium)
                                    } else {
                                        favoriteEntries.forEachIndexed { index, (artistId, name, isCustom) ->
                                            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .35f))
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                if (artistId != null) ArtistPortrait(artistId, name, Modifier.size(width = 48.dp, height = 58.dp), creditsOnClick = !previewMode)
                                                else Icon(Icons.Outlined.Person, name, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text(name, style = MaterialTheme.typography.titleMedium)
                                                    if (isCustom) {
                                                        Text(L.s(R.string.favorite_composers_custom_badge), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (settings.favoritePiece.isNotBlank() || settings.favoriteEra.isNotBlank()) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .4f))
                                    }
                                    if (settings.favoritePiece.isNotBlank()) FavoriteWorksSummary(settings.favoritePiece)
                                    if (settings.favoriteEra.isNotBlank()) Text(L.s(R.string.favorite_era) + " · " + favoritePeriodLabel(settings.favoriteEra), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showcaseEdit && !previewMode) ShowcaseEditor(settings, badges, busy, profile) { showcaseEdit = false }
}

@Composable internal fun ArtistAutocomplete(value: String, change: (String) -> Unit, enabled: Boolean = true) {
    val app = androidx.compose.ui.platform.LocalContext.current.appContainer
    var expanded by remember { mutableStateOf(false) }
    var artists by remember { mutableStateOf(emptyList<com.opus.piano.data.catalogue.CatalogueEntity>()) }
    LaunchedEffect(Unit) {
        artists = withContext(Dispatchers.IO) {
            runCatching { app.discover.filters().artists }.getOrDefault(emptyList())
        }
    }
    val matches = remember(value, artists) { com.opus.piano.data.catalogue.catalogueArtistSuggestions(artists, value) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value, { change(it.take(120)); expanded = true }, label = { Text(L.s(R.string.favorite_artist)) }, leadingIcon = { Icon(Icons.Outlined.Search, null) }, modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = enabled)
        if (enabled && expanded && value.isNotBlank()) {
            if (matches.isEmpty()) Text(L.s(R.string.ui010_local_no_match), style = MaterialTheme.typography.bodySmall)
            else Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
                matches.forEach { composer ->
                    Surface(onClick = { change(composer.title); expanded = false }, color = MaterialTheme.colorScheme.surface) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ArtistPortrait(composer.id, composer.title); Text(composer.title, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable internal fun ShowcaseEditor(settings: ProfileSettings, badges: List<BadgeProgress>, busy: Boolean, profile: ProfileViewModel, dismiss: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text(L.s(R.string.msg_edit_showcase_settings_badgeids_size_5_872e, (settings.badgeIds.size))) }, text = {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(settings.badgeIds, key = { "selected:$it" }) { id ->
                val index = settings.badgeIds.indexOf(id)
                Column {
                    Text(badges.firstOrNull { it.definition.id == id }?.definition?.localizedName ?: id)
                    Row {
                        IconButton(enabled = index > 0 && !busy, onClick = { val ids = settings.badgeIds.toMutableList(); java.util.Collections.swap(ids, index, index - 1); profile.showcase(ids) }) { Icon(Icons.Outlined.ArrowUpward, L.s(R.string.msg_move_badge_earlier_ba86)) }
                        IconButton(enabled = index < settings.badgeIds.lastIndex && !busy, onClick = { val ids = settings.badgeIds.toMutableList(); java.util.Collections.swap(ids, index, index + 1); profile.showcase(ids) }) { Icon(Icons.Outlined.ArrowDownward, L.s(R.string.msg_move_badge_later_aa77)) }
                        IconButton(enabled = !busy, onClick = { profile.showcase(settings.badgeIds - id) }) { Icon(Icons.Outlined.Close, L.s(R.string.msg_remove_badge_from_showcase_e306)) }
                    }
                }
            }
            items(badges.filter { it.unlocked && it.definition.id !in settings.badgeIds }, key = { it.definition.id }) { badge ->
                JournalSecondaryButton(onClick = { profile.showcase(settings.badgeIds + badge.definition.id) }, enabled = !busy && settings.badgeIds.size < 5) { Text(L.s(R.string.msg_add_badge_definition_name_ca2c, (badge.definition.localizedName))) }
            }
            if (badges.none { it.unlocked }) item { Text(L.s(R.string.msg_your_earned_badges_will_be_available_here_af_2f62)) }
        }
    }, confirmButton = { JournalTextButton(onClick = dismiss) { Text(L.s(R.string.msg_done_e9b4)) } })
}

@Composable private fun FavoriteWorksSummary(storedValue: String) {
    val app = androidx.compose.ui.platform.LocalContext.current.appContainer
    val ids = remember(storedValue) { FavoriteWorks.decode(storedValue) }
    val legacy = remember(storedValue) { FavoriteWorks.legacyText(storedValue) }
    val titles by produceState<List<String>>(emptyList(), ids) {
        value = if (ids.isEmpty()) emptyList() else withContext(Dispatchers.IO) {
            ids.map { id ->
                val detail = runCatching { app.discover.detail(id) }.getOrNull()
                (detail as? com.opus.piano.data.catalogue.CatalogueAccess.Available)?.value?.entity?.title
                    ?: L.s(R.string.favorite_works_unavailable)
            }
        }
    }
    if (legacy != null) {
        Text(L.s(R.string.favorite_piece) + " · " + legacy, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (ids.isNotEmpty()) {
        Text(L.s(R.string.favorite_works) + " · " + titles.ifEmpty { ids }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun weekSummary(sessions: Int, minutes: Long, activeDays: Int): String = L.s(
    R.string.profile_week_line,
    L.quantity(R.plurals.sessions_count, sessions),
    minutes,
    L.quantity(R.plurals.profile_active_days, activeDays),
)
