package com.opus.piano

import android.app.Application
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import com.opus.piano.data.*

class OpusApplication : Application(), ContainerOwner {
    override val container by lazy { AppContainer(this) }
    override fun onCreate() {
        super.onCreate()
        // Stop any legacy periodic admin sync restored by WorkManager on upgrade.
        runCatching {
            androidx.work.WorkManager.getInstance(this).cancelUniqueWork("goldberg-admin-queue-check")
            getSystemService(android.app.NotificationManager::class.java).cancel(701)
        }
        com.opus.piano.i18n.L.initialize(this)
        com.opus.piano.widgets.WidgetRefresh.observe(this, container)
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            runCatching { gouldCatalogue.ensureInstalledBlocking() }
            runCatching { BackupRepository(this@OpusApplication, database).replayPendingPreferences() }
            runCatching { container.migrateFavoriteComposers() }
            runCatching { container.onboarding.resolve(database) }
            // Guarded consistently with every other startup step: a preference or
            // resources failure must never crash the process during onCreate.
            runCatching { portablePreferences.restoreDesiredLocale() }
            runCatching { com.opus.piano.i18n.L.refresh() }
            runCatching { com.opus.piano.reminders.ReminderScheduler(this@OpusApplication).schedule() }
            // Stage 5: restore durable bundle state after process death (D5.1/D5.3/D7).
            // File + WorkManager metadata only; never touches the journal or recovery data.
            runCatching { bundleScheduler.reconcileAfterRestart() }
            // Recording: metadata reconciliation only; never capture or automatic publication.
            runCatching { recording.reconcile() }
        }
    }
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        com.opus.piano.i18n.L.refresh()
        com.opus.piano.widgets.WidgetRefresh.request(this)
    }
    // Device-local contribution drafts only: no endpoint, networking or startup job is configured.
    // The on-disk root keeps its historical "community-v1" name so existing draft files stay readable.
    val drafts by lazy {
        val root=java.io.File(noBackupFilesDir,"community-v1")
        com.opus.piano.data.drafts.LocalDraftRepository(
            com.opus.piano.data.drafts.DraftStore(java.io.File(root,"drafts")),
            com.opus.piano.data.drafts.LocalDraftCredentials(this),
            cache=com.opus.piano.data.drafts.OverlayCache(java.io.File(root,"public-overlay.json")))
    }
    val portablePreferences by lazy { com.opus.piano.data.backup.PortablePreferences(this,live=true) }
    val identity get() = container.identity
    val media get() = container.media
    // Stage 7A: persisted online-catalogue toggle (default OFF); online search stays explicit.
    val catalogOnline by lazy { com.opus.piano.preferences.CatalogPreferences(this) }
    val quotes by lazy { com.opus.piano.data.DailyQuotes(this) }
    val appearance get() = container.appearance
    val navigation get() = container.navigation
    val practiceRequest get() = container.practiceRequest
    val openPractice get() = container.openPractice
    val database get() = container.database
    /** Canonical Gould Catalogue 2.0 store; installed and validated from the bundled v3 package. */
    val gouldCatalogue by lazy { com.opus.piano.data.catalogue.GouldCatalogueStore(this) }
    val catalogueStorage by lazy { com.opus.piano.data.catalogue.CatalogueStorage(this) }
    val discover by lazy { com.opus.piano.data.catalogue.DiscoverRepository(gouldCatalogue) }
    val cataloguePortraits by lazy { com.opus.piano.data.catalogue.CataloguePortraits(java.io.File(cacheDir,"catalogue-stage4/portraits"),reserveBytes={catalogueStorage.requiredReserve()},intake=catalogueStorage.intake) { media.allowed() } }
    /** Licensed 128px composer avatars bundled in assets; never part of the catalogue database. */
    val bundledPortraits by lazy { com.opus.piano.data.catalogue.BundledPortraits(assets) }
    /** Licensed rectangular composition artwork bundled in assets; empty until artwork is curated. */
    val bundledArtwork by lazy { com.opus.piano.data.catalogue.BundledCompositionArtwork(assets) }
    // Stage 5 offline bundles (D5.1 file store, D5.3 WorkManager, D7 budgets/consent).
    // Lazy on purpose: nothing in journal/recovery/startup paths ever touches these.
    // Downloaded bundles keep their own 256 MiB ceiling (D7). The pinned offline
    // catalogue has a separate 8 GiB budget and is not evictable, so counting its
    // database bytes against the bundle ceiling would permanently refuse every
    // download once the bundled catalogue exceeds 256 MiB (as it does since 0.15).
    // Only disposable catalogue media shares the bundle ceiling here.
    val bundleStore by lazy { com.opus.piano.data.offline.BundleStore(java.io.File(filesDir,"offline-bundles"),java.io.File(cacheDir,"offline-bundles/staging"),reserveBytes={catalogueStorage.requiredReserve()},otherUsedBytes={catalogueStorage.usage().mediaBytes}) }
    val bundleJobs by lazy { com.opus.piano.data.offline.BundleJobStore(com.opus.piano.data.offline.AndroidBundleJobPreferences(this)) }
    private val androidBundleNetwork by lazy { com.opus.piano.data.offline.AndroidBundleNetwork(this) }
    val bundleNetwork by lazy { com.opus.piano.data.offline.BundleNetwork { (container.testHooks.bundleNetwork ?: androidBundleNetwork).facts() } }
    val bundleScheduler by lazy { com.opus.piano.data.offline.BundleScheduler(androidx.work.WorkManager.getInstance(this),bundleJobs,bundleStore,bundleNetwork) }
    val bundleRunner by lazy { com.opus.piano.data.offline.BundleJobRunner(bundleStore,bundleJobs,bundleNetwork,java.io.File(cacheDir,"offline-bundles/staging"),connect={ url -> container.testHooks.bundleConnect?.invoke(url) ?: (url.openConnection() as java.net.HttpURLConnection) }) }
    val discoverHistory by lazy { com.opus.piano.data.catalogue.DiscoverHistory(this) }
    val catalogueRepertoire by lazy {
        com.opus.piano.data.catalogue.CatalogueRepertoire(database) { value, kind ->
            gouldCatalogue.resolveAliases(value, kind)
        }
    }
    val practiceRepository get() = container.practiceRepository
    val practice get() = container.practice
    fun currentPracticeForWidgets() = container.currentPracticeForWidgets()
    val localPlayback by lazy { com.opus.piano.audio.LocalPlaybackController(this, LocalRecordingRepository(database, java.io.File(filesDir,"recordings"))) {
        recording.state.value.phase !in setOf(com.opus.piano.audio.RecordingController.Phase.Preparing,com.opus.piano.audio.RecordingController.Phase.Recording) &&
            !(practice.state.value.running && practice.state.value.smart) && !com.opus.piano.service.SmartPracticeService.captureActive.value
    } }
    val metronome by lazy { com.opus.piano.audio.MetronomeController(this) }
    val recording get() = container.recording
    val achievements get() = container.achievements
    val activityRepository get() = container.activityRepository
    val recordings get() = container.recordings
    val repository get() = container.repository
    val catalogRepository get() = container.catalogRepository
}
