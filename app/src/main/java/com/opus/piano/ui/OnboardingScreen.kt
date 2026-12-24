package com.opus.piano.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opus.piano.appContainer
import com.opus.piano.data.FavoriteComposers
import com.opus.piano.data.FavoritePeriods
import com.opus.piano.data.OnboardingRules
import com.opus.piano.data.OnboardingState
import com.opus.piano.data.OnboardingStore
import com.opus.piano.data.catalogue.CatalogueEntity
import com.opus.piano.data.catalogue.catalogueArtistSuggestions
import com.opus.piano.data.catalogText
import com.opus.piano.i18n.L
import com.opus.piano.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Multi-step onboarding: one question per screen, progressive persistence, optional steps and a
 * completion summary. Existing users and restored backups never enter this flow because the
 * versioned [OnboardingStore] gate is resolved before the UI renders.
 */
@Composable
internal fun OnboardingScreen(
    state: OnboardingState,
    store: OnboardingStore,
    profile: ProfileViewModel,
    activity: ActivityViewModel,
) {
    val context = LocalContext.current
    val app = context.appContainer
    val favorites by profile.favoriteComposers.collectAsStateWithLifecycle()
    var artists by remember { mutableStateOf(emptyList<CatalogueEntity>()) }
    var periods by remember { mutableStateOf(FavoritePeriods.options(emptyList())) }
    var catalogueLoaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val loadedArtists = withContext(Dispatchers.IO) { runCatching { app.discover.filters().artists }.getOrDefault(emptyList()) }
        val loadedPeriods = withContext(Dispatchers.IO) { runCatching { app.discover.filters().periods }.getOrDefault(emptyList()) }
        artists = loadedArtists
        periods = FavoritePeriods.options(loadedPeriods)
        catalogueLoaded = true
    }
    val step = state.step.coerceIn(0, OnboardingRules.STEP_COMPLETE)
    BackHandler(enabled = step > 0) {
        store.setStep(step - 1)
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 20.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                if (step > 0) {
                    IconButton(onClick = { store.setStep(step - 1) }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, L.s(R.string.onboarding_back))
                    }
                } else Spacer(Modifier.size(48.dp))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(L.s(R.string.app_name), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                }
                if (step < OnboardingRules.STEP_COMPLETE) {
                    JournalTextButton(onClick = {
                        store.complete(skipped = true)
                        profile.finishOnboarding()
                    }) { Text(L.s(R.string.onboarding_skip)) }
                } else Spacer(Modifier.size(48.dp))
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (step + 1).toFloat() / OnboardingRules.STEP_COUNT },
                modifier = Modifier.fillMaxWidth().height(4.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = LocalJournalSemantics.current.controlTrack,
            )
            Spacer(Modifier.height(12.dp))
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val forward = targetState >= initialState
                    val enter = slideInHorizontally(tween(260)) { full -> if (forward) full / 3 else -full / 3 } + fadeIn(tween(200))
                    val exit = slideOutHorizontally(tween(220)) { full -> if (forward) -full / 3 else full / 3 } + fadeOut(tween(140))
                    enter togetherWith exit
                },
                modifier = Modifier.fillMaxWidth().weight(1f),
                label = "onboardingStep",
            ) { current ->
                when (current) {
                    OnboardingRules.STEP_NAME -> OnboardingNameStep(state, store, profile)
                    OnboardingRules.STEP_COMPOSERS -> OnboardingComposersStep(
                        state = state, store = store, profile = profile,
                        artists = artists, catalogueLoaded = catalogueLoaded,
                    )
                    OnboardingRules.STEP_PERIOD -> OnboardingPeriodStep(state, store, profile, periods, catalogueLoaded)
                    OnboardingRules.STEP_GOAL -> OnboardingGoalStep(state, store, activity)
                    else -> OnboardingCompleteStep(state)
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (step in 0..2) {
                    JournalPrimaryButton(onClick = {
                        when (step) {
                            OnboardingRules.STEP_NAME -> {
                                if (state.name.isNotBlank()) profile.onboardingName(state.name)
                                store.setStep(OnboardingRules.STEP_COMPOSERS)
                            }
                            OnboardingRules.STEP_COMPOSERS -> store.setStep(OnboardingRules.STEP_PERIOD)
                            OnboardingRules.STEP_PERIOD -> store.setStep(OnboardingRules.STEP_GOAL)
                        }
                    }, modifier = Modifier.weight(1f)) { Text(L.s(R.string.onboarding_next)) }
                }
                if (step == OnboardingRules.STEP_COMPLETE) {
                    JournalPrimaryButton(onClick = {
                        profile.finishOnboarding()
                        store.complete(skipped = false)
                    }, modifier = Modifier.weight(1f)) { Text(L.s(R.string.onboarding_finish)) }
                }
            }
        }
    }
}

@Composable
private fun StepHeading(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun OnboardingNameStep(state: OnboardingState, store: OnboardingStore, profile: ProfileViewModel) {
    var name by rememberSaveable { mutableStateOf(state.name) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        StepHeading(L.s(R.string.onboarding_name_title), L.s(R.string.onboarding_name_body))
        OutlinedTextField(
            name,
            { value ->
                val clean = value.take(80)
                name = clean
                store.setName(clean)
            },
            label = { Text(L.s(R.string.onboarding_name_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun OnboardingComposersStep(
    state: OnboardingState,
    store: OnboardingStore,
    profile: ProfileViewModel,
    artists: List<CatalogueEntity>,
    catalogueLoaded: Boolean,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var customName by rememberSaveable { mutableStateOf("") }
    val selected = remember(state.composers) { state.composers.toMutableSet() }
    // Keep any already-saved favorites selected when this screen opens (a resumed flow).
    LaunchedEffect(Unit) {
        val merged = (state.composers + profile.favoriteComposers.value.map { it.composerId }).distinct()
        if (merged.size != state.composers.size) store.setComposers(merged)
    }
    val matches = remember(artists, query) {
        if (query.isBlank()) artists.sortedWith(compareBy({ catalogText(it.title) }, { it.id })).distinctBy { it.id }
        else catalogueArtistSuggestions(artists, query, 12)
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        StepHeading(L.s(R.string.onboarding_composers_title), L.s(R.string.onboarding_composers_body))
        OutlinedTextField(
            query, { query = it.take(80) },
            label = { Text(L.s(R.string.favorite_composers_search)) },
            leadingIcon = { Icon(Icons.Outlined.Search, null) },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        if (!catalogueLoaded) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(L.s(R.string.onboarding_composers_loading), style = MaterialTheme.typography.bodySmall)
            }
        } else if (matches.isEmpty()) {
            Text(L.s(R.string.onboarding_composers_empty), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(matches, key = { it.id }) { artist ->
                    val isSelected = artist.id in selected || artist.id in state.composers
                    SelectionCard(
                        title = artist.title,
                        selected = isSelected,
                        onClick = {
                            val nextSelected = !isSelected
                            if (nextSelected) selected += artist.id else selected -= artist.id
                            store.setComposers(selected.toList())
                            profile.favoriteComposer(artist.id, nextSelected)
                        },
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                customName, { customName = it.take(FavoriteComposers.MAX_CUSTOM_NAME) },
                label = { Text(L.s(R.string.onboarding_composers_custom_label)) },
                singleLine = true, modifier = Modifier.weight(1f),
            )
            JournalSecondaryButton(
                enabled = customName.isNotBlank(),
                onClick = {
                    val id = FavoriteComposers.customId(customName)
                    if (id != null) {
                        profile.favoriteComposerCustom(customName)
                        selected += id
                        store.setComposers(selected.toList())
                        customName = ""
                    }
                },
            ) { Text(L.s(R.string.onboarding_composers_custom_add)) }
        }
    }
}

@Composable
private fun OnboardingPeriodStep(
    state: OnboardingState,
    store: OnboardingStore,
    profile: ProfileViewModel,
    periods: List<String>,
    catalogueLoaded: Boolean,
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StepHeading(L.s(R.string.onboarding_period_title), L.s(R.string.onboarding_period_body))
        if (!catalogueLoaded) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(L.s(R.string.favorite_era_loading), style = MaterialTheme.typography.bodySmall)
            }
        } else {
            LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(periods, key = { it }) { period ->
                    val isSelected = state.period == period
                    SelectionCard(
                        title = favoritePeriodLabel(period),
                        selected = isSelected,
                        onClick = {
                            // Selecting an existing value never clears it; skipping leaves it as is.
                            store.setPeriod(period)
                            profile.onboardingPeriod(period)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingGoalStep(state: OnboardingState, store: OnboardingStore, activity: ActivityViewModel) {
    var sessions by rememberSaveable { mutableIntStateOf(state.goalSessions ?: 3) }
    var minutesText by rememberSaveable { mutableStateOf(state.goalMinutes?.toString().orEmpty()) }
    var minutesInvalid by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        StepHeading(L.s(R.string.onboarding_goal_title), L.s(R.string.onboarding_goal_body))
        Text(L.s(R.string.onboarding_goal_sessions_label), style = MaterialTheme.typography.titleSmall)
        Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (1..7).toList().chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { value ->
                        val isSelected = value == sessions
                        Surface(
                            modifier = Modifier.weight(1f).heightIn(min = 56.dp)
                                .selectable(selected = isSelected, role = Role.RadioButton, onClick = { sessions = value }),
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) LocalJournalSemantics.current.selectedContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(if (isSelected) 2.dp else 1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Box(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
                                Text(L.quantityFormat(R.plurals.onboarding_goal_sessions, value, value),
                                    style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            }
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f).height(56.dp))
                }
            }
        }
        OutlinedTextField(
            minutesText,
            { minutesText = it.filter(Char::isDigit).take(10); minutesInvalid = false },
            label = { Text(L.s(R.string.onboarding_goal_minutes_label)) },
            singleLine = true,
            isError = minutesInvalid,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        if (minutesInvalid) Text(L.s(R.string.activity_goal_minutes_invalid), color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall)
        Text(L.s(R.string.onboarding_goal_effective), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            JournalSecondaryButton(onClick = {
                store.setStep(OnboardingRules.STEP_COMPLETE)
            }, enabled = !saving, modifier = Modifier.weight(1f)) { Text(L.s(R.string.onboarding_skip)) }
            JournalPrimaryButton(onClick = {
                val minutes = minutesText.trim().toIntOrNull()
                if (minutesText.isNotBlank() && (minutes == null || minutes <= 0)) { minutesInvalid = true; return@JournalPrimaryButton }
                saving = true
                activity.onboardingGoal(sessions, minutes, onSaved = {
                    store.setGoal(sessions, minutes)
                    store.setStep(OnboardingRules.STEP_COMPLETE)
                    saving = false
                }, onFailed = { saving = false })
            }, enabled = !saving, modifier = Modifier.weight(1f)) { Text(L.s(R.string.onboarding_next)) }
        }
        if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}

@Composable
private fun OnboardingCompleteStep(state: OnboardingState) {
    val app = LocalContext.current.appContainer
    var artists by remember { mutableStateOf(emptyList<CatalogueEntity>()) }
    LaunchedEffect(Unit) {
        artists = withContext(Dispatchers.IO) { runCatching { app.discover.filters().artists }.getOrDefault(emptyList()) }
    }
    val displayName = state.name.trim().ifBlank { L.s(R.string.ui010_pianist) }
    val composerNames = state.composers.map { id ->
        if (FavoriteComposers.isCustom(id)) FavoriteComposers.customName(id)
        else artists.firstOrNull { it.id == id }?.title ?: L.s(R.string.favorite_composers_unavailable_name)
    }
    val periodLabel = if (state.period.isBlank()) L.s(R.string.onboarding_summary_none) else favoritePeriodLabel(state.period)
    val goalLabel = if (state.goalConfigured && state.goalSessions != null) {
        buildString {
            append(L.quantityFormat(R.plurals.onboarding_goal_sessions, state.goalSessions, state.goalSessions))
            state.goalMinutes?.let { append(" · "); append(L.s(R.string.onboarding_goal_minutes_value, it)) }
        }
    } else L.s(R.string.onboarding_summary_none)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Outlined.Check, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Text(
            if (state.name.isBlank()) L.s(R.string.onboarding_complete_title_anonymous) else L.s(R.string.onboarding_complete_title, displayName),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Text(L.s(R.string.onboarding_complete_body), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        JournalCard {
            SummaryLine(L.s(R.string.onboarding_summary_name), displayName)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .4f))
            SummaryLine(L.s(R.string.onboarding_summary_composers),
                composerNames.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: L.s(R.string.onboarding_summary_none))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .4f))
            SummaryLine(L.s(R.string.onboarding_summary_period), periodLabel)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .4f))
            SummaryLine(L.s(R.string.onboarding_summary_goal), goalLabel)
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun SelectionCard(
    title: String,
    subtitle: String? = null,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .selectable(selected = selected, role = Role.Checkbox, onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) LocalJournalSemantics.current.selectedContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(if (selected) 2.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                if (selected) Icons.Outlined.Check else Icons.Outlined.Add,
                if (selected) L.s(R.string.onboarding_selected) else L.s(R.string.favorite_composers_add),
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (selected) Icon(Icons.Outlined.Person, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        }
    }
}
