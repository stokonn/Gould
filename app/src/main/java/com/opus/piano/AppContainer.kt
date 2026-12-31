package com.opus.piano

import androidx.room.Room
import android.content.Context
import com.opus.piano.data.ActivityRepository
import com.opus.piano.data.OpusDatabase
import com.opus.piano.data.AchievementStore
import com.opus.piano.data.OpusRepository
import com.opus.piano.data.PracticeRepository
import com.opus.piano.data.CatalogRepository
import com.opus.piano.data.RecordingRepository
import com.opus.piano.data.catalogue.practiceMovements
import com.opus.piano.identity.GoogleIdentity
import com.opus.piano.preferences.AppearanceStore
import com.opus.piano.preferences.MediaPreferences

/** Lazy application service graph for core persisted state and repositories. */
internal class AppTestHooks {
    var bundleNetwork: com.opus.piano.data.offline.BundleNetwork? = null
    var bundleConnect: ((java.net.URL) -> java.net.HttpURLConnection)? = null
}

class AppContainer internal constructor(private val app: OpusApplication, internal val testHooks: AppTestHooks = AppTestHooks()) {
    val context: Context get() = app
    val practiceRequest = kotlinx.coroutines.flow.MutableStateFlow("")
    val openPractice = kotlinx.coroutines.flow.MutableStateFlow(0L)
    val openActivity = kotlinx.coroutines.flow.MutableStateFlow(0L)
    val openPracticeTarget = kotlinx.coroutines.flow.MutableStateFlow<com.opus.piano.data.PracticeLaunchTarget?>(null)
    val database by lazy {
        Room.databaseBuilder(app, OpusDatabase::class.java, "opus.db")
            .addMigrations(*OpusDatabase.ALL_MIGRATIONS)
            .addCallback(com.opus.piano.data.PersonalCatalogueBridge.callback)
            .addCallback(com.opus.piano.data.BackupState.callback)
            .addCallback(ActivityRepository.cleanupCallback)
            .build()
    }
    val identity by lazy { GoogleIdentity(app, database) }
    val media by lazy { MediaPreferences(app) }
    val appearance by lazy { AppearanceStore(app) }
    val navigation by lazy { com.opus.piano.preferences.NavigationStore(app) }
    val onboarding by lazy { com.opus.piano.data.OnboardingStore(app) }
    /** Idempotent legacy-value migration into the unified favorite composer table. */
    suspend fun migrateFavoriteComposers() {
        runCatching {
            com.opus.piano.data.FavoriteComposerStore.migrateLegacyFavoriteArtist(database) { name ->
                runCatching {
                    com.opus.piano.data.catalogue.resolveCatalogueArtist(name, discover.filters().artists)?.id
                }.getOrNull()
            }
        }
    }
    /** Canonical Gould Catalogue 2.0 store shared with [OpusApplication]. */
    val gouldCatalogue get() = app.gouldCatalogue

    /** Read-only curated movement totals keyed by CID and every verified legacy work id. */
    private val curatedMovementTotals by lazy {
        runCatching {
            val catalogues = com.opus.piano.data.catalogue.ComposerCatalogues.load(app)
            val snapshot = catalogues.catalogueSnapshot
            val totals = HashMap<String, Int>()
            catalogues.all.flatMap { it.works }.forEach { work ->
                val count = work.practiceMovements.size
                totals[work.id] = count
                snapshot?.resolve(work.id, "work")?.let { cid ->
                    snapshot.legacyByCid[cid].orEmpty().forEach { totals[it] = count }
                }
            }
            totals
        }.getOrDefault(emptyMap())
    }
    val achievements by lazy { AchievementStore(database, workMovementTotals = { curatedMovementTotals }) }
    /// Theme ownership is recorded from the one shared Day streak the Activity projection derives.
    val activityRepository by lazy { ActivityRepository(database, onDayStreak = { streak -> appearance.recordStreakUnlocks(streak) }, achievements = achievements) }
    val repository by lazy { OpusRepository(database, achievements) }
    val movements by lazy {
        com.opus.piano.data.MovementRepository(database, repository) { value, kind ->
            gouldCatalogue.resolveAliases(value, kind)
        }
    }
    val recordings by lazy { RecordingRepository(database) }
    val catalogRepository by lazy { CatalogRepository(database, app.filesDir) }
    val practiceRepository by lazy { PracticeRepository(database, repository) }
    val recording by lazy { com.opus.piano.audio.RecordingController(com.opus.piano.data.LocalRecordingRepository(database, java.io.File(app.filesDir, "recordings"))) }
    private val practiceDelegate = lazy {
        com.opus.piano.practice.PracticeCoordinator(practiceRepository).also { coordinator ->
            suspend fun audioMetadata(block: suspend () -> Unit) {
                try { block() }
                catch (c: kotlinx.coroutines.CancellationException) { throw c }
                catch (_: Exception) {
                    recording.interrupt("AssociationStorage")
                    coordinator.notice.value = com.opus.piano.i18n.L.s(com.opus.piano.R.string.msg_recording_interrupted)
                }
            }
            coordinator.finishRecording = { recording.stop() }
            coordinator.selectionChanged = { part -> audioMetadata { recording.associate(part) } }
            coordinator.sessionStarted = { token -> audioMetadata { recording.linkSession(token) } }
            com.opus.piano.widgets.WidgetRefresh.watchPractice(this@AppContainer, coordinator)
        }
    }
    val practice by practiceDelegate
    fun currentPracticeForWidgets(): com.opus.piano.practice.PracticeCoordinator? = if (practiceDelegate.isInitialized()) practice else null

    // Transitional adapters keep older services lazy while callers move onto this graph.
    val drafts get() = app.drafts
    val portablePreferences get() = app.portablePreferences
    val catalogOnline get() = app.catalogOnline
    val quotes get() = app.quotes
    val catalogueStorage get() = app.catalogueStorage
    val discover get() = app.discover
    val cataloguePortraits get() = app.cataloguePortraits
    val bundledPortraits get() = app.bundledPortraits
    val bundledArtwork get() = app.bundledArtwork
    val bundleStore get() = app.bundleStore
    val bundleJobs get() = app.bundleJobs
    val bundleNetwork get() = app.bundleNetwork
    val bundleScheduler get() = app.bundleScheduler
    val bundleRunner get() = app.bundleRunner
    val discoverHistory get() = app.discoverHistory
    val catalogueRepertoire get() = app.catalogueRepertoire
    val localPlayback get() = app.localPlayback
    val metronome get() = app.metronome
}

/** Android component boundary: depend on the graph contract instead of the concrete Application. */
interface ContainerOwner { val container: AppContainer }

val Context.appContainer: AppContainer
    get() = (applicationContext as ContainerOwner).container
