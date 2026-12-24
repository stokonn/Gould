package com.opus.piano.ui

import com.opus.piano.i18n.L
import com.opus.piano.R
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opus.piano.data.*
import java.time.ZoneId

internal fun localDateTime(timestamp: Long): String = com.opus.piano.i18n.JournalFormatting.dateTime(timestamp,L.locale,ZoneId.systemDefault())

@Composable fun BadgesScreen(model: ExperienceViewModel, profile: ProfileViewModel) {
    val badges by model.badges.collectAsStateWithLifecycle()
    val settings by profile.settings.collectAsStateWithLifecycle()
    val busy by profile.busy.collectAsStateWithLifecycle()
    var manage by rememberSaveable { mutableStateOf(false) }
    if(manage) ShowcaseEditor(settings,badges,busy,profile) {manage=false}
    val error by model.error.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf("All") }
    var sort by rememberSaveable { mutableStateOf("Collection") }
    val unlocked = badges.count { it.unlocked }
    val matches = remember(badges, filter, sort) {
        val filtered = badges.filter { when (filter) { "Unlocked" -> it.unlocked; "Locked" -> !it.unlocked; "Practice" -> it.definition.category == BadgeCategory.PRACTICE; "Repertoire" -> it.definition.category == BadgeCategory.REPERTOIRE; "Composers" -> it.definition.category == BadgeCategory.COMPOSERS; else -> true } }
        when (sort) { "Rarity" -> filtered.sortedByDescending { it.definition.rarity.ordinal }; "Name" -> filtered.sortedBy { it.definition.localizedName }; "Recently unlocked" -> filtered.sortedByDescending { it.unlockedAt ?: Long.MIN_VALUE }; else -> filtered }
    }
    val clearance = LocalFloatingNavigationClearance.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 20.dp + clearance), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { TourAnchor("collection") { Heading(L.s(R.string.msg_the_permanent_collection_1719), L.s(R.string.msg_badges_2c57), L.s(R.string.msg_your_musical_achievements_496e)) } }
        error?.let { message -> item { CatalogFeedback(message) { model.retryEvaluation() } } }
        item {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SmallStatistic("$unlocked", "Unlocked")
                SmallStatistic("${AchievementRegistry.definitions.size}", "Available")
                SmallStatistic("${if (badges.isEmpty()) 0 else unlocked * 100 / badges.size}%", "Collection")
            }
        }
        if (badges.isEmpty() && error == null) item { EditorialSkeleton() }
        item { JournalTextButton(onClick={manage=true}) {Text(L.s(R.string.manage_showcase))} }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle(L.s(R.string.msg_the_collection_3e91))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("All", "Unlocked", "Locked", "Practice", "Repertoire", "Composers").forEach { label -> FilterChip(filter == label, onClick = { filter = label }, label = { Text(L.fixed(label)) }) } }
                Choice(L.s(R.string.msg_sort_adc4), listOf("Collection", "Name", "Rarity", "Recently unlocked"), sort) { sort = it }
            }
        }
        if (matches.isEmpty() && badges.isNotEmpty()) item { Panel { Text(L.s(R.string.msg_no_achievements_in_this_selection_yet_5a00), color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        items(matches, key = { it.definition.id }) { badge ->
            AchievementCard(badge)
        }
    }
}

/** One compact collapsed card for every achievement; tapping it reveals full details in place. */
@Composable internal fun AchievementCard(
    badge: BadgeProgress,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false,
) {
    var expanded by rememberSaveable(badge.definition.id) { mutableStateOf(initiallyExpanded) }
    val zone = ZoneId.systemDefault()
    val statusLine = achievementStatusLine(
        badge = badge,
        formatDate = { achievementDate(it, L.locale, zone) },
        earned = { L.s(R.string.msg_unlocked_localdate_badge_unlockedat_5f9a, it) },
        lockedProgress = badge.localizedProgressText,
    )
    val density = LocalDensity.current
    val titleHeight = with(density) { MaterialTheme.typography.titleMedium.lineHeight.toDp() * 2 }
    val statusHeight = with(density) { MaterialTheme.typography.bodySmall.lineHeight.toDp() }
    val notes = buildList {
        if (badge.definition.metric == AchievementMetric.STREAK) add(L.s(R.string.msg_progress_uses_your_longest_recorded_streak_m_0e50))
        if (badge.definition.category == BadgeCategory.COMPOSERS) add(L.s(R.string.msg_composer_identity_uses_catalogue_ids_or_exac_7961))
        if (badge.unlocked) add(L.s(R.string.msg_this_badge_remains_earned_when_repertoire_or_0722))
    }
    JournalCardSurface(
        onClick = { expanded = !expanded },
        modifier = modifier
            .fillMaxWidth()
            .testTag("achievement-card-${badge.definition.id}")
            .semantics { stateDescription = L.s(if (expanded) R.string.discover_expanded else R.string.discover_collapsed) },
    ) {
        Column(Modifier.fillMaxWidth()) {
            // One vertically centered hierarchy for earned and locked cards: artwork, rarity,
            // name, date or progress, and a compact progress bar when locked. Fixed text areas
            // keep every collapsed card at the same height regardless of title or date length.
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier.size(72.dp).testTag("achievement-artwork-${badge.definition.id}"),
                    contentAlignment = Alignment.Center,
                ) {
                    MedalArtwork(badge, Modifier.fillMaxSize())
                }
                AchievementRarityLabel(badge)
                Box(
                    modifier = Modifier.fillMaxWidth().height(titleHeight).testTag("achievement-title-${badge.definition.id}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        badge.definition.localizedName,
                        modifier = Modifier.fillMaxWidth().testTag("achievement-title-text-${badge.definition.id}"),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier.fillMaxWidth().height(statusHeight),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        statusLine,
                        modifier = Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // Reserved in both states so earned and locked collapsed cards keep one height.
                Box(
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!badge.unlocked) {
                        LinearProgressIndicator(
                            progress = { badge.fraction },
                            modifier = Modifier.fillMaxWidth(0.72f).height(3.dp).clip(RoundedCornerShape(2.dp))
                                .testTag("achievement-progress-${badge.definition.id}"),
                            trackColor = LocalJournalSemantics.current.controlTrack,
                        )
                    }
                }
            }
            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .65f))
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(badge.definition.localizedDescription, style = MaterialTheme.typography.bodyMedium)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                L.s(R.string.achievement_requirement_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(badge.definition.localizedRequirement, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            L.s(R.string.msg_current_recorded_progress_0454),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(badge.localizedProgressText, style = MaterialTheme.typography.bodyMedium)
                        LinearProgressIndicator(
                            progress = { badge.fraction },
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                            trackColor = LocalJournalSemantics.current.controlTrack,
                        )
                    }
                    if (badge.unlocked) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            AchievementStatusChip(L.s(R.string.msg_permanently_earned_4658))
                            Text(
                                L.s(
                                    R.string.msg_unlocked_localdatetime_badge_unlockedat_5e87,
                                    achievementDateTime(badge.unlockedAt!!, L.locale, zone),
                                    zone.id,
                                ),
                                modifier = Modifier.padding(top = 3.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (notes.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            notes.forEach { note ->
                                Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun AchievementRarityLabel(badge: BadgeProgress) {
    val unlocked = badge.unlocked
    Surface(
        shape = RoundedCornerShape(50),
        color = if (unlocked) MaterialTheme.colorScheme.primary.copy(alpha = .12f) else LocalJournalSemantics.current.controlTrack,
        contentColor = if (unlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Text(
            L.fixed(badge.definition.rarity.label),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp).testTag("achievement-rarity-${badge.definition.id}"),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable private fun AchievementStatusChip(label: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primary.copy(alpha = .14f),
        contentColor = MaterialTheme.colorScheme.primary,
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable fun BadgeDetailScreen(id: String, model: ExperienceViewModel, back: () -> Unit) {
    val badges by model.badges.collectAsStateWithLifecycle()
    val badge = badges.firstOrNull { it.definition.id == id }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp).padding(bottom = LocalFloatingNavigationClearance.current), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        CatalogBack(L.s(R.string.msg_the_badge_collection_2ae7), back)
        if (badge == null) { Text(if (badges.isEmpty()) L.s(R.string.msg_loading_achievement_789b) else L.s(R.string.msg_this_achievement_is_not_in_the_current_colle_a8c7)); return@Column }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { MedalArtwork(badge, Modifier.sizeIn(maxWidth = 224.dp, maxHeight = 224.dp).fillMaxWidth().aspectRatio(1f)) }
        Heading(L.fixed(badge.definition.rarity.label), badge.definition.localizedName, badge.definition.localizedDescription)
        Panel {
            Text(if (badge.unlocked) L.s(R.string.msg_permanently_earned_4658) else L.s(R.string.msg_to_unlock_6d3e), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text(badge.definition.localizedRequirement)
            if (badge.unlocked) {
                Text(
                    L.s(
                        R.string.msg_unlocked_localdatetime_badge_unlockedat_5e87,
                        achievementDateTime(badge.unlockedAt!!, L.locale, ZoneId.systemDefault()),
                        ZoneId.systemDefault().id,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(L.s(R.string.msg_current_recorded_progress_0454), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(badge.localizedProgressText)
            LinearProgressIndicator(progress = { badge.fraction }, modifier = Modifier.fillMaxWidth())
        }
        if (badge.definition.metric == AchievementMetric.STREAK) Text(L.s(R.string.msg_progress_uses_your_longest_recorded_streak_m_0e50), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (badge.definition.category == BadgeCategory.COMPOSERS) Text(L.s(R.string.msg_composer_identity_uses_catalogue_ids_or_exac_7961), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (badge.unlocked) Text(L.s(R.string.msg_this_badge_remains_earned_when_repertoire_or_0722), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
