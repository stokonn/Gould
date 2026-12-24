package com.opus.piano

import android.content.Context
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Piano
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Piano
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.SavedStateHandle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.opus.piano.data.*
import com.opus.piano.data.backup.BackupFiles
import com.opus.piano.data.backup.BackupJson
import com.opus.piano.data.backup.PortablePreferences
import com.opus.piano.preferences.NavigationPreferences
import com.opus.piano.preferences.NavigationStore
import com.opus.piano.ui.*
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class RedesignFeaturesTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun items(): List<FloatingNavigationItem> = listOf(
        FloatingNavigationItem(Routes.OVERVIEW, "Home", NavigationIcon.Vector(Icons.Outlined.Home), NavigationIcon.Resource(R.drawable.ic_nav_home_filled)),
        FloatingNavigationItem(Routes.REPERTOIRE, "Library", NavigationIcon.Resource(R.drawable.ic_nav_library_outline), NavigationIcon.Resource(R.drawable.ic_nav_library_filled)),
        FloatingNavigationItem(Routes.ACTIVITY, "Activity", NavigationIcon.Vector(Icons.Outlined.CalendarMonth), NavigationIcon.Vector(Icons.Filled.CalendarMonth)),
        FloatingNavigationItem(Routes.PRACTICE, "Studio", NavigationIcon.Vector(Icons.Outlined.Piano), NavigationIcon.Vector(Icons.Filled.Piano)),
        FloatingNavigationItem(Routes.PROFILE, "Profile", NavigationIcon.Vector(Icons.Outlined.Person), NavigationIcon.Resource(R.drawable.ic_nav_profile_filled)),
    )

    @Test fun navigationStoreDefaultsOffAndBackupRoundTripsBothPreferences() = runBlocking {
        val name = "nav-test-${UUID.randomUUID()}"
        val store = NavigationStore(context, name)
        assertEquals(NavigationPreferences(false, true), store.state.value)
        store.setFloatingEnabled(true)
        store.setLabelsVisible(false)
        assertEquals(NavigationPreferences(true, false), NavigationStore(context, name).state.value)

        val namespace = "nav-backup-${UUID.randomUUID()}-"
        context.getSharedPreferences(namespace + "goldberg-navigation", 0).edit()
            .putBoolean(NavigationStore.KEY_ENABLED, true).putBoolean(NavigationStore.KEY_LABELS, false).commit()
        val preferences = PortablePreferences(context, namespace)
        val snapshot = preferences.snapshot()
        assertEquals(true, snapshot.getJSONObject("navigation").getBoolean("floatingEnabled"))
        assertEquals(false, snapshot.getJSONObject("navigation").getBoolean("labelsVisible"))

        // A legacy backup without navigation validates and restores safe defaults.
        val legacy = JSONObject(snapshot.toString()).apply { remove("navigation") }
        assertEquals(NavigationPreferences(false, true), PortablePreferences.validateNavigation(legacy))
        val targetNamespace = "nav-target-${UUID.randomUUID()}-"
        val target = PortablePreferences(context, targetNamespace)
        target.apply(legacy)
        assertEquals(false, context.getSharedPreferences(targetNamespace + "goldberg-navigation", 0)
            .getBoolean(NavigationStore.KEY_ENABLED, false))
        assertEquals(true, context.getSharedPreferences(targetNamespace + "goldberg-navigation", 0)
            .getBoolean(NavigationStore.KEY_LABELS, true))
        // New backup values restore exactly.
        target.apply(snapshot)
        assertEquals(true, context.getSharedPreferences(targetNamespace + "goldberg-navigation", 0)
            .getBoolean(NavigationStore.KEY_ENABLED, false))
        assertEquals(false, context.getSharedPreferences(targetNamespace + "goldberg-navigation", 0)
            .getBoolean(NavigationStore.KEY_LABELS, true))
    }

    @Test fun fullBackupRoundTripsNavigationPreferencesAndOldBackupKeepsDefaults() = runBlocking {
        val id = UUID.randomUUID().toString()
        val dir = File(context.cacheDir, "nav-backup-test-$id")
        fun open() = Room.inMemoryDatabaseBuilder(context, OpusDatabase::class.java)
            .addCallback(PersonalCatalogueBridge.callback)
            .addCallback(BackupState.callback)
            .build()
        val source = open()
        val target = open()
        try {
            val sourceNamespace = "nav-src-$id-"
            context.getSharedPreferences(sourceNamespace + "goldberg-navigation", 0).edit()
                .putBoolean(NavigationStore.KEY_ENABLED, true).putBoolean(NavigationStore.KEY_LABELS, false).commit()
            val repo = BackupRepository(context, source, PortablePreferences(context, sourceNamespace), BackupFiles(), dir)
            val raw = JSONObject(repo.export())
            val prefsData = raw.getJSONObject("sections").getJSONObject("preferences").getJSONObject("data")
            assertEquals(true, prefsData.getJSONObject("navigation").getBoolean("floatingEnabled"))
            assertEquals(false, prefsData.getJSONObject("navigation").getBoolean("labelsVisible"))

            val targetNamespace = "nav-dst-$id-"
            val targetRepo = BackupRepository(context, target, PortablePreferences(context, targetNamespace), BackupFiles(), dir)
            targetRepo.validate(raw.toString())
            targetRepo.restore(raw.toString())
            assertEquals(true, context.getSharedPreferences(targetNamespace + "goldberg-navigation", 0)
                .getBoolean(NavigationStore.KEY_ENABLED, false))
            assertEquals(false, context.getSharedPreferences(targetNamespace + "goldberg-navigation", 0)
                .getBoolean(NavigationStore.KEY_LABELS, true))

            // An older format-v10 backup without the optional navigation object restores safe defaults.
            val legacy = JSONObject(raw.toString())
            val sections = legacy.getJSONObject("sections")
            val prefSection = sections.getJSONObject("preferences")
            prefSection.getJSONObject("data").remove("navigation")
            prefSection.put("sha256", BackupJson.hash(prefSection.getJSONObject("data")))
            legacy.remove("sha256")
            legacy.put("sha256", BackupJson.hash(legacy))
            val legacyTarget = open()
            try {
                val legacyNamespace = "nav-legacy-$id-"
                val legacyRepo = BackupRepository(context, legacyTarget, PortablePreferences(context, legacyNamespace), BackupFiles(), dir)
                legacyRepo.validate(legacy.toString())
                legacyRepo.restore(legacy.toString())
                assertEquals(false, context.getSharedPreferences(legacyNamespace + "goldberg-navigation", 0)
                    .getBoolean(NavigationStore.KEY_ENABLED, true))
                assertEquals(true, context.getSharedPreferences(legacyNamespace + "goldberg-navigation", 0)
                    .getBoolean(NavigationStore.KEY_LABELS, false))
            } finally { legacyTarget.close() }
        } finally {
            source.close(); target.close(); dir.deleteRecursively()
        }
    }

    @Test fun floatingNavigationBarNavigatesAllFiveDestinationsAndHidesLabels() {
        lateinit var nav: androidx.navigation.NavHostController
        val labelsVisible = mutableStateOf(true)
        val selected = mutableStateOf(Routes.OVERVIEW)
        compose.activity.setContent {
            OpusTheme("Light") {
                val controller = rememberNavController()
                SideEffect { nav = controller }
                Box(Modifier.fillMaxSize()) {
                    NavHost(controller, startDestination = Routes.OVERVIEW) {
                        listOf(Routes.OVERVIEW, Routes.REPERTOIRE, Routes.ACTIVITY, Routes.PRACTICE, Routes.PROFILE).forEach { route ->
                            composable(route) { androidx.compose.material3.Text(route) }
                        }
                    }
                    FloatingNavigationBar(
                        items = items(),
                        selectedRoute = selected.value,
                        labelsVisible = labelsVisible.value,
                        onSelect = { route -> selected.value = route; controller.selectTopLevel(route) },
                    )
                }
            }
        }
        listOf(
            "Home" to Routes.OVERVIEW,
            "Library" to Routes.REPERTOIRE,
            "Activity" to Routes.ACTIVITY,
            "Studio" to Routes.PRACTICE,
            "Profile" to Routes.PROFILE,
        ).forEach { (label, route) ->
            compose.onNodeWithContentDescription(label).assertIsDisplayed().performClick()
            compose.waitForIdle()
            compose.runOnIdle {
                assertEquals(route, nav.currentDestination?.route)
                assertEquals(route, selected.value)
            }
            compose.onNodeWithText(label, useUnmergedTree = true).assertIsDisplayed()
        }
        // Hide labels: visible text disappears, accessibility names remain.
        compose.runOnIdle { labelsVisible.value = false }
        compose.waitForIdle()
        compose.onNodeWithText("Profile", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Profile").assertIsDisplayed()
        compose.onNodeWithContentDescription("Home").assertIsDisplayed()
    }

    @Test fun legacyNavigationFallbackRendersRepresentativeTab() {
        var selectedRoute = ""
        compose.activity.setContent {
            OpusTheme("Light") {
                JournalNavigationBar(
                    items = listOf(JournalNavigationItem(Routes.OVERVIEW, "Home", Icons.Outlined.Home)),
                    selectedRoute = Routes.OVERVIEW,
                    onSelect = { selectedRoute = it },
                )
            }
        }
        compose.onNodeWithContentDescription("Home").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(Routes.OVERVIEW, selectedRoute) }
    }

    @Test fun favoriteComposerMigrationCustomEntryAndBackupCompatibility() = runBlocking {
        val id = UUID.randomUUID().toString()
        val dir = File(context.cacheDir, "favorite-test-$id")
        fun open() = Room.databaseBuilder(context, OpusDatabase::class.java, "favorite-test-$id.db")
            .addCallback(PersonalCatalogueBridge.callback)
            .addCallback(BackupState.callback)
            .allowMainThreadQueries()
            .build()
        val source = open()
        val target = open()
        try {
            source.personalDao().saveSettings(ProfileSettings(username = "Test", favoriteArtist = "Bach"))
            FavoriteComposerStore.migrateLegacyFavoriteArtist(source) { name -> if (name == "Bach") "composer-bach" else null }
            assertEquals("", source.personalDao().getSettings()!!.favoriteArtist)
            assertEquals(listOf("composer-bach"), source.journalEditsDao().allFavorites().map { it.composerId })
            FavoriteComposerStore.addCustom(source, "Clara Schumann")
            val customId = FavoriteComposers.customId("Clara Schumann")!!
            assertTrue(source.journalEditsDao().allFavorites().map { it.composerId }.contains(customId))
            // Migration is idempotent and never duplicates entries.
            source.personalDao().saveSettings(source.personalDao().getSettings()!!.copy(favoriteArtist = "Bach"))
            FavoriteComposerStore.migrateLegacyFavoriteArtist(source) { name -> if (name == "Bach") "composer-bach" else null }
            assertEquals(2, source.journalEditsDao().allFavorites().size)

            val repo = BackupRepository(context, source, PortablePreferences(context, "favorite-backup-$id-"), BackupFiles(), dir)
            val exported = repo.export()
            val targetRepo = BackupRepository(context, target, PortablePreferences(context, "favorite-backup-target-$id-"), BackupFiles(), dir)
            targetRepo.validate(exported)
            targetRepo.restore(exported)
            assertEquals(setOf("composer-bach", customId), target.journalEditsDao().allFavorites().map { it.composerId }.toSet())
        } finally {
            source.close(); target.close()
            context.deleteDatabase("favorite-test-$id.db")
            dir.deleteRecursively()
        }
    }

    @Test fun onboardingGateResumesProgressSkipsExistingUsersAndRestoreMarksComplete() = runBlocking {
        val id = UUID.randomUUID().toString()
        val prefsName = "onboarding-test-$id"
        val db = Room.inMemoryDatabaseBuilder(context, OpusDatabase::class.java).build()
        try {
            // Clean installation: the versioned gate is pending at step 0.
            val fresh = OnboardingStore(context, prefsName)
            fresh.resolve(db)
            assertTrue(fresh.state.value.needsOnboarding)
            assertEquals(OnboardingRules.VERSION, fresh.state.value.gateVersion)

            // Progressive persistence resumes after process death.
            fresh.setName("Ada")
            fresh.setComposers(listOf("composer-bach", "custom:Clara Schumann"))
            fresh.setPeriod("Romantic")
            fresh.setStep(OnboardingRules.STEP_GOAL)
            val resumed = OnboardingStore(context, prefsName)
            resumed.resolve(db)
            assertEquals(OnboardingRules.STEP_GOAL, resumed.state.value.step)
            assertEquals("Ada", resumed.state.value.name)
            assertEquals(listOf("composer-bach", "custom:Clara Schumann"), resumed.state.value.composers)
            assertEquals("Romantic", resumed.state.value.period)
            assertTrue(resumed.state.value.needsOnboarding)
            resumed.setGoal(4, 120)
            resumed.complete()
            assertFalse(OnboardingStore(context, prefsName).also { it.resolve(db) }.state.value.needsOnboarding)

            // Existing user data completes the gate automatically: never forced after update.
            val existingPrefs = "onboarding-existing-$id"
            db.practiceDao().local(LocalAppState(onboardingDone = true))
            val existing = OnboardingStore(context, existingPrefs)
            existing.resolve(db)
            assertFalse(existing.state.value.needsOnboarding)
            assertEquals(OnboardingRules.STATUS_COMPLETED, existing.state.value.status)

            // Restoring a backup marks the gate complete even on a clean destination.
            val cleanDb = Room.inMemoryDatabaseBuilder(context, OpusDatabase::class.java).build()
            try {
                val restoredPrefs = "onboarding-restored-$id"
                val restored = OnboardingStore(context, restoredPrefs)
                restored.resolve(cleanDb)
                assertTrue(restored.state.value.needsOnboarding)
                restored.markRestored()
                assertFalse(restored.state.value.needsOnboarding)
                assertEquals(OnboardingRules.STATUS_COMPLETED, restored.state.value.status)
            } finally { cleanDb.close() }
        } finally { db.close() }
    }

    @Test fun onboardingUiPersistsAnswersSupportsCustomComposerAndFinishes() {
        val activity = compose.activity
        val app = activity.appContainer
        val profile = ProfileViewModel(activity.application, SavedStateHandle())
        val activityModel = ActivityViewModel(app.activityRepository)
        val store = OnboardingStore(context, "onboarding-ui-" + UUID.randomUUID())
        val cleanDb = Room.inMemoryDatabaseBuilder(context, OpusDatabase::class.java).build()
        runBlocking { store.resolve(cleanDb) }
        cleanDb.close()
        assertTrue(store.state.value.needsOnboarding)
        activity.setContent {
            OpusTheme("Light") {
                val state by store.state.collectAsState()
                OnboardingScreen(state, store, profile, activityModel)
            }
        }
        compose.onNodeWithText(activity.getString(R.string.onboarding_name_title)).assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextInput("Ada")
        compose.onNodeWithText(activity.getString(R.string.onboarding_next)).performClick()
        compose.waitUntil(10_000) { store.state.value.step == OnboardingRules.STEP_COMPOSERS }
        assertEquals("Ada", store.state.value.name)
        compose.onNodeWithText(activity.getString(R.string.onboarding_composers_title)).assertIsDisplayed()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Aaron Copland").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Aaron Copland").performClick()
        compose.waitUntil(10_000) { store.state.value.composers.any { it.startsWith("gould:composer:") } }
        compose.onAllNodes(hasSetTextAction()).onLast().performTextInput("Clara Schumann")
        compose.onNodeWithText(activity.getString(R.string.onboarding_composers_custom_add)).performClick()
        val customId = FavoriteComposers.customId("Clara Schumann")!!
        compose.waitUntil(10_000) { customId in store.state.value.composers }
        // Continue through period and goal using optional choices.
        compose.onNodeWithText(activity.getString(R.string.onboarding_next)).performClick()
        compose.waitUntil(10_000) { store.state.value.step == OnboardingRules.STEP_PERIOD }
        compose.onNodeWithText("Romantic").performClick()
        compose.onNodeWithText(activity.getString(R.string.onboarding_next)).performClick()
        compose.waitUntil(10_000) { store.state.value.step == OnboardingRules.STEP_GOAL }
        compose.onAllNodesWithText(activity.getString(R.string.onboarding_skip)).onLast().performClick()
        // Goal step has two Skip/Next controls; use its Next button instead by skipping directly is valid optional flow.
        compose.waitUntil(10_000) { store.state.value.step == OnboardingRules.STEP_COMPLETE }
        compose.onNodeWithText(activity.getString(R.string.onboarding_summary_name)).assertIsDisplayed()
        compose.onNodeWithText("Clara Schumann", substring = true).assertIsDisplayed()
        compose.onNodeWithText(activity.getString(R.string.onboarding_finish)).performClick()
        compose.waitUntil(10_000) { store.state.value.status == OnboardingRules.STATUS_COMPLETED }
        compose.waitUntil(10_000) {
            runBlocking { app.database.practiceDao().localNow()?.onboardingDone == true }
        }
    }

    @Test fun aboutScreenRemovesOldControlsAndLightbulbReplaysIntroduction() {
        val activity = compose.activity
        val app = activity.appContainer
        val profile = ProfileViewModel(activity.application, SavedStateHandle())
        val model = OpusViewModel(app.repository, SavedStateHandle(), app.practice, app.recording, activity.application)
        var replayed = false
        activity.setContent {
            OpusTheme("Light") {
                SettingsScreen(profile, model, onboarding = { replayed = true }, back = {}, openAppearance = {})
            }
        }
        val aboutLabel = compose.activity.getString(R.string.settings_about)
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(aboutLabel))
        compose.onNodeWithText(aboutLabel).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(compose.activity.getString(R.string.update_check)).assertDoesNotExist()
        compose.onNodeWithText(compose.activity.getString(R.string.update_note)).assertDoesNotExist()
        compose.onNodeWithText(compose.activity.getString(R.string.msg_revisit_introduction_caf0)).assertDoesNotExist()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.about_replay_intro)).assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertTrue(replayed)
        val version = activity.packageManager.getPackageInfo(activity.packageName, 0).versionName.orEmpty()
        compose.onNodeWithText(compose.activity.getString(R.string.ui101_version, version)).performScrollTo().assertIsDisplayed()
    }

    @Test fun settingsNavigationPageExposesExactFloatingSettingName() {
        val activity = compose.activity
        val app = activity.appContainer
        val profile = ProfileViewModel(activity.application, SavedStateHandle())
        val model = OpusViewModel(app.repository, SavedStateHandle(), app.practice, app.recording, activity.application)
        activity.setContent {
            OpusTheme("Light") {
                SettingsScreen(profile, model, onboarding = {}, back = {}, openAppearance = {})
            }
        }
        val navigationLabel = compose.activity.getString(R.string.settings_navigation)
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(navigationLabel))
        compose.onNodeWithText(navigationLabel).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Floating Navigation (Beta)").assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.navigation_show_labels)).assertIsDisplayed()
    }
}
