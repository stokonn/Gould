package com.opus.piano.ui

import com.opus.piano.appContainer

import com.opus.piano.i18n.L
import com.opus.piano.R
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.*
import com.opus.piano.data.*
import com.opus.piano.data.catalogue.ComposerCatalogues
import com.opus.piano.data.catalogue.practiceMovements
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.*
import java.time.format.DateTimeFormatter

private enum class Destination(val label: String, val icon: ImageVector) {
    OVERVIEW("Home", Icons.Outlined.Home), HOME("Profile", Icons.Outlined.Person), REPERTOIRE("Library", Icons.Outlined.LibraryMusic),
    ACTIVITY("Activity", Icons.Outlined.CalendarMonth), PRACTICE("Studio", Icons.Outlined.Piano);

    fun route(): String = when (this) {
        OVERVIEW -> Routes.OVERVIEW
        HOME -> Routes.PROFILE
        REPERTOIRE -> Routes.REPERTOIRE
        ACTIVITY -> Routes.ACTIVITY
        PRACTICE -> Routes.PRACTICE
    }
}

private fun Destination.floatingItem(): FloatingNavigationItem {
    val outline: NavigationIcon
    val filled: NavigationIcon
    when (this) {
        Destination.OVERVIEW -> { outline = NavigationIcon.Vector(Icons.Outlined.Home); filled = NavigationIcon.Resource(R.drawable.ic_nav_home_filled) }
        Destination.HOME -> { outline = NavigationIcon.Vector(Icons.Outlined.Person); filled = NavigationIcon.Resource(R.drawable.ic_nav_profile_filled) }
        Destination.REPERTOIRE -> { outline = NavigationIcon.Resource(R.drawable.ic_nav_library_outline); filled = NavigationIcon.Resource(R.drawable.ic_nav_library_filled) }
        Destination.ACTIVITY -> { outline = NavigationIcon.Vector(Icons.Outlined.CalendarMonth); filled = NavigationIcon.Vector(Icons.Filled.CalendarMonth) }
        Destination.PRACTICE -> { outline = NavigationIcon.Vector(Icons.Outlined.Piano); filled = NavigationIcon.Vector(Icons.Filled.Piano) }
    }
    return FloatingNavigationItem(route(), label, outline, filled)
}
@Composable fun OpusApp(model: OpusViewModel, catalog: CatalogViewModel, experience: ExperienceViewModel, profile: ProfileViewModel, activity: ActivityViewModel) {
    ProfileEditor(profile)
    val context = LocalContext.current
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val motionScale by produceState(1f, context) {
        val resolver = context.contentResolver
        val observer = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                value = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
            }
        }
        value = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        awaitDispose { resolver.unregisterContentObserver(observer) }
    }
    val appearance = LocalAppearance.current
    val navigationPreferences by context.appContainer.navigation.state.collectAsStateWithLifecycle()
    val onboardingState by context.appContainer.onboarding.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { context.appContainer.onboarding.resolve(context.appContainer.database) }
    if (!onboardingState.resolved) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        return
    }
    if (onboardingState.needsOnboarding) {
        OnboardingScreen(onboardingState, context.appContainer.onboarding, profile, activity)
        return
    }
    val library by model.library.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route ?: Routes.PROFILE
    var fullyDrawn by remember { mutableStateOf(false) }
    LaunchedEffect(library.loading) {
        if (!library.loading && !fullyDrawn) { (context as? android.app.Activity)?.reportFullyDrawn(); fullyDrawn = true }
    }
    val appContainer = context.appContainer
    val openPractice by appContainer.openPractice.collectAsStateWithLifecycle()
    val openActivity by appContainer.openActivity.collectAsStateWithLifecycle()
    val openPracticeTarget by appContainer.openPracticeTarget.collectAsStateWithLifecycle()
    val timerState by model.timer.collectAsStateWithLifecycle()
    val recoveryFailed by model.practice.recoveryFailed.collectAsStateWithLifecycle()
    LaunchedEffect(openActivity) {
        if (openActivity > 0) {
            nav.selectTopLevel(Routes.ACTIVITY)
            appContainer.openActivity.compareAndSet(openActivity, 0L)
        }
    }
    LaunchedEffect(openPractice, openPracticeTarget, timerState.ready, recoveryFailed, library.loading) {
        if (openPractice <= 0 || !(timerState.ready || recoveryFailed)) return@LaunchedEffect
        val target = openPracticeTarget
        // A saved piece needs the local library before it can be selected; activity widgets and
        // movement targets never wait for it.
        if (target?.pieceId != null && library.loading) return@LaunchedEffect
        nav.selectTopLevel(Routes.PRACTICE)
        if (target != null && !recoveryFailed) {
            val piece = target.pieceId?.let { id -> library.pieces.firstOrNull { it.id == id } }
            if (piece != null) {
                model.practice.command {
                    if (state.value.token.isEmpty()) select(piece)
                    else notice.value = L.s(R.string.pending_session)
                }
            } else if (target.isMovement) {
                val lookup = withContext(Dispatchers.IO) {
                    runCatching {
                        val catalogues = ComposerCatalogues.load(context.applicationContext)
                        val work = catalogues.work(target.workId.orEmpty()) ?: return@runCatching null
                        val catalogue = catalogues.catalogueOfWork(work.id) ?: return@runCatching null
                        val movement = catalogues.movement(work.id, target.movementId.orEmpty()) ?: return@runCatching null
                        listOf(work.title, movement.title, catalogue.composer.name, work.id, movement.id)
                    }.getOrNull()
                }
                if (lookup != null) {
                    model.practice.command {
                        if (state.value.token.isEmpty()) queueMovement(lookup[3], lookup[0],
                            lookup[4], lookup[1], lookup[2])
                        else notice.value = L.s(R.string.pending_session)
                    }
                } else model.practice.notice.value = L.s(R.string.widget_continue_unavailable)
            } else model.practice.notice.value = L.s(R.string.widget_continue_unavailable)
        }
        // One-shot navigation: rotation/font/locale recreation must not replay
        // an old widget tap over the destination the user selected afterward.
        appContainer.openPracticeTarget.value = null
        appContainer.openPractice.compareAndSet(openPractice, 0L)
    }
    val local by profile.local.collectAsStateWithLifecycle()
    var replay by remember { mutableStateOf(false) }
    val tourAnchors = remember { TourAnchorRegistry() }
    val tourViewModel: TourViewModel = viewModel()
    val experienceNotice by experience.notice.collectAsStateWithLifecycle()
    val catalogData by catalog.snapshot.collectAsStateWithLifecycle()
    val badges by experience.badges.collectAsStateWithLifecycle()
    val profileNotice by profile.notice.collectAsStateWithLifecycle()
    var knownUnlocks by remember { mutableStateOf<Set<String>?>(null) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(profileNotice) { profileNotice?.let { snackbar.showSnackbar(it); profile.notice.value = null } }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); model.dismissMessage() } }
    LaunchedEffect(experienceNotice) { experienceNotice?.let { snackbar.showSnackbar(it); experience.dismissNotice() } }
    // Durable unlock popup: one themed popup per new award; deferred during active play/capture.
    val app = context.appContainer
    val pendingNotices by app.database.studioDao().pendingNotices().collectAsStateWithLifecycle(initialValue = emptyList())
    val recState by model.recordingState.collectAsStateWithLifecycle()
    val profileDraft by profile.editDraft.collectAsStateWithLifecycle()
    val captureActive = timerState.running || recState.phase in setOf(com.opus.piano.audio.RecordingController.Phase.Preparing, com.opus.piano.audio.RecordingController.Phase.Recording, com.opus.piano.audio.RecordingController.Phase.Finalizing)
    var shownNotice by remember { mutableStateOf<com.opus.piano.data.BadgeNotice?>(null) }
    val popupScope = rememberCoroutineScope()
    fun acknowledge(notice: com.opus.piano.data.BadgeNotice) { popupScope.launch {
        try { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.database.studioDao().acknowledge(notice.achievementId,System.currentTimeMillis()) } }
        catch (c: kotlinx.coroutines.CancellationException) { throw c }
        catch (_: Exception) { model.practice.notice.value = L.s(R.string.studio_badge_dismiss_retry) }
    } }
    LaunchedEffect(pendingNotices, captureActive, profileDraft) {
        if (shownNotice == null && !captureActive && profileDraft == null) shownNotice = pendingNotices.firstOrNull()
    }
    shownNotice?.let { notice ->
        val badge = badges.firstOrNull { it.definition.id == notice.achievementId }
        if (badge != null && !captureActive && profileDraft == null) {
            AlertDialog(onDismissRequest = { shownNotice = null; acknowledge(notice) }, icon = { MedalArtwork(badge, Modifier.size(80.dp)) },
                title = { Text(badge.definition.localizedName) },
                text = { Text("${L.fixed(badge.definition.rarity.label)} · ${badge.definition.localizedDescription}") },
                confirmButton = { JournalTextButton(onClick = { shownNotice = null; acknowledge(notice); nav.navigate("badge/${notice.achievementId}") }) { Text(L.s(R.string.msg_view_badge)) } },
                dismissButton = { JournalTextButton(onClick = { shownNotice = null; acknowledge(notice) }) { Text(L.s(R.string.msg_dismiss_11a3)) } })
        }
    }
    // Issue #55: a completed week must never stay on screen after Monday. Re-read the weekly
    // snapshot whenever the app returns to the foreground, so rollover does not depend solely on
    // the in-process background watcher surviving process caching or Doze.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, activity) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) activity.revalidate()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // Apply keyboard avoidance once, before measuring navigation and child screens.
    val destinations = listOf(Destination.OVERVIEW, Destination.REPERTOIRE, Destination.ACTIVITY, Destination.PRACTICE, Destination.HOME)
    val selected = (if (current == SETTINGS_ROUTE) selectedTab(nav.previousBackStackEntry?.destination?.route ?: PROFILE_ROUTE) else selectedTab(current))
    val select: (String) -> Unit = { route ->
        focus.clearFocus()
        keyboard?.hide()
        nav.selectTopLevel(route)
    }
    val floatingItems = destinations.map { destination ->
        val label = if (destination == Destination.ACTIVITY) L.s(R.string.activity_title) else L.fixed(destination.label)
        destination.floatingItem().copy(label = label)
    }
    val legacyItems = destinations.map { destination ->
        JournalNavigationItem(destination.name,
            if (destination == Destination.ACTIVITY) L.s(R.string.activity_title) else L.fixed(destination.label), destination.icon)
    }
    val navigationClearance = if (navigationPreferences.floatingEnabled) floatingNavigationClearance(navigationPreferences.labelsVisible) else 0.dp
    Scaffold(
        modifier = Modifier.imePadding(),
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = if (navigationPreferences.floatingEnabled) WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal) else WindowInsets.safeDrawing,
        bottomBar = {
            if (!navigationPreferences.floatingEnabled) {
                JournalNavigationBar(
                    items = legacyItems,
                    selectedRoute = selected,
                    onSelect = select,
                )
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
          Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            CompositionLocalProvider(LocalTourAnchorRegistry provides tourAnchors, LocalFloatingNavigationClearance provides navigationClearance) {
              NavHost(navController = nav, startDestination = Routes.OVERVIEW, modifier = Modifier.widthIn(max = 840.dp).fillMaxSize(),
                enterTransition = { fadeIn(tween(if (motionScale == 0f) 0 else 220)) }, exitTransition = { fadeOut(tween(if (motionScale == 0f) 0 else 150)) }) {
                composable(Routes.OVERVIEW) {
                    val settings by profile.settings.collectAsStateWithLifecycle()
                    BalancedHome(
                        library = library,
                        name = settings.username,
                        startPractice = { piece ->
                            // Same one-entry practice path the composition screen uses: select unless
                            // a session is already open, then land on Studio.
                            model.practice.command {
                                if (state.value.token.isEmpty()) select(piece)
                                else notice.value = L.s(R.string.pending_session)
                            }
                            nav.navigate(Routes.PRACTICE) { launchSingleTop = true }
                        },
                        startMovement = { workId, workTitle, movementId, movementTitle, composer ->
                            // Movement practice opens the queued movement in Studio without starting
                            // capture. An open draft is never modified silently.
                            model.practice.command {
                                if (state.value.token.isEmpty()) queueMovement(workId, workTitle, movementId, movementTitle, composer)
                                else notice.value = L.s(R.string.pending_session)
                            }
                            nav.navigate(Routes.PRACTICE) { launchSingleTop = true }
                        },
                        history = { nav.navigate(Routes.HISTORY) },
                        browseRepertoire = { nav.selectTopLevel(Routes.REPERTOIRE) },
                        activity = activity,
                    )
                }
                composable(Routes.SETTINGS) { SettingsScreen(profile, model, { replay = true }, back = { nav.popBackStack() }, openAppearance = { nav.navigate(Routes.APPEARANCE) }, openProfileCustomization = { nav.navigate("appearance/section/profile") }) }
                composable(Routes.APPEARANCE) { AppearanceScreen(profile, activity, back = { nav.popBackStack() }, library = library, badges = badges) }
                composable(Routes.APPEARANCE_SECTION) { route -> AppearanceScreen(profile, activity, back = { nav.popBackStack() }, initialSection = route.arguments?.getString("section").orEmpty(), library = library, badges = badges) }
                composable(Routes.PROFILE) {
                    ProfileScreen(library, badges, profile, { nav.navigate(SETTINGS_ROUTE) }, { nav.navigate("BADGES") }, { nav.navigate("history") }, badgeDetail = { nav.navigate("badge/$it") }, customizeCosmetics = { nav.navigate("COSMETICS") }, activity = activity)
                }
                composable(Routes.REPERTOIRE) {
                    RepertoireScreen(library,catalogData,model,{nav.navigate("piece/$it")},{nav.navigate("discover/entity/$it")},composerPage={nav.navigate("discover/entity/$it")},profile=profile,openBachWork={nav.navigate("bach/work/$it")},openFavoriteComposers={nav.navigate(Routes.FAVORITE_COMPOSERS)})
                }
                composable(Routes.FAVORITE_COMPOSERS) {
                    FavoriteComposersScreen(profile.favoriteComposers, back={nav.popBackStack()}, openComposer={nav.navigate("discover/entity/$it")})
                }
                composable(Routes.ACTIVITY) { ActivityScreen(activity) { nav.navigate(Routes.COSMETICS) } }
                composable(Routes.COSMETICS) { AppearanceScreen(profile, activity, back = { nav.popBackStack() }, initialSection = "cosmetics", library = library, badges = badges) }
                composable(Routes.DISCOVER_ENTITY) { route -> DiscoverDetailScreen(route.arguments?.getString("id").orEmpty(), {nav.popBackStack()}, {nav.navigate("discover/entity/$it")}, {nav.navigate("piece/$it")}, profile=profile, openWork={nav.navigate("bach/work/$it")}, openCollection={nav.navigate("bach/collection/$it")}) }
                // One curated Work detail and one collection screen serve every composer.
                composable(Routes.BACH_WORK) { route -> CatalogueWorkScreen(route.arguments?.getString("id").orEmpty(), {nav.popBackStack()}, {nav.selectTopLevel(Routes.PRACTICE)}, openComposer = { nav.navigate("discover/entity/$it") }) }
                composable(Routes.BACH_COLLECTION) { route -> CatalogueCollectionScreen(route.arguments?.getString("id").orEmpty(), {nav.popBackStack()}, {nav.navigate("bach/work/$it")}) }
                composable(Routes.PIECE) { route ->
                    CompositionScreen(route.arguments?.getString("id")?.toLongOrNull() ?: -1L, library, catalog, model, { nav.popBackStack() }, { nav.navigate("discover/entity/$it") }, { id, source -> if (source != null) nav.navigate("history/catalog/${android.net.Uri.encode(source)}") else if (id != null) nav.navigate("history/piece/$id") }) { piece ->
                        model.practice.command {
                            if (state.value.token.isEmpty()) select(piece) else notice.value=L.s(R.string.pending_session)
                        }
                        nav.navigate(Routes.PRACTICE) { launchSingleTop = true }
                    }
                }
                composable(Routes.RECORDINGS) { route ->
                    val key = route.arguments?.getString("key").orEmpty()
                    val title = if (key.startsWith("catalog:")) catalogData.works.firstOrNull { it.id == key.substringAfter(':') }?.title else library.pieces.firstOrNull { it.id.toString() == key.substringAfter(':') }?.title
                    RecordingsScreen(key, title ?: L.s(R.string.reference_shelf), experience) { nav.popBackStack() }
                }
                composable(Routes.HISTORY) { UnifiedActivityHistoryScreen({ nav.popBackStack() }, activity) }
                composable(Routes.PREVIOUS) { PreviousScreen({ nav.popBackStack() }) }
                composable(Routes.HISTORY_PIECE) { e -> PracticeHistoryScreen({ nav.popBackStack() }, e.arguments?.getString("id")?.toLongOrNull()) }
                composable(Routes.HISTORY_CATALOG) { e -> PracticeHistoryScreen({ nav.popBackStack() }, catalogId=e.arguments?.getString("id")) }
                composable(Routes.BADGE) { route -> BadgeDetailScreen(route.arguments?.getString("id").orEmpty(), experience) { nav.popBackStack() } }
                composable(Routes.PRACTICE) { PracticeScreen(library, model, profile, motionScale != 0f, { nav.navigate(Routes.PREVIOUS) }) }
                composable(Routes.BADGES) { BadgesScreen(experience, profile) }
              }
            }
          }
          if (navigationPreferences.floatingEnabled) {
              Box(Modifier.align(Alignment.BottomCenter)) {
                  FloatingNavigationBar(
                      items = floatingItems,
                      selectedRoute = selected,
                      labelsVisible = navigationPreferences.labelsVisible,
                      onSelect = select,
                  )
              }
          }
          // The new versioned onboarding owns first-run guidance. Its completion or skip must
          // never auto-start the legacy GuidedTour; replay from About (replay=true) still works.
          val autoTourSuppressed = onboardingState.gateVersion >= OnboardingRules.VERSION &&
              (onboardingState.status == OnboardingRules.STATUS_COMPLETED || onboardingState.status == OnboardingRules.STATUS_SKIPPED)
          if (local != null && (replay || (!autoTourSuppressed && (!local!!.onboardingDone ||
                  (local!!.tourVersion > 0 && !local!!.tourCompleted && !local!!.tourSkipped))))) {
              CompositionLocalProvider(LocalTourAnchorRegistry provides tourAnchors) {
                  GuidedTourHost(
                      state = local!!,
                      tour = tourViewModel,
                      registry = tourAnchors,
                      replay = replay,
                      persist = profile::persistTour,
                      navigate = { route ->
                          if (route in setOf(Routes.OVERVIEW, Routes.ACTIVITY, Routes.PROFILE, Routes.REPERTOIRE, Routes.PRACTICE)) nav.selectTopLevel(route)
                          else nav.navigate(route) { launchSingleTop = true }
                      },
                      done = { replay = false },
                  )
              }
          }
        }
    }
}
