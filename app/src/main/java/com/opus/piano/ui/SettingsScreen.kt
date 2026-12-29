package com.opus.piano.ui

import com.opus.piano.appContainer

import com.opus.piano.i18n.L
import com.opus.piano.R
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Piano
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewmodel.compose.viewModel

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class,ExperimentalLayoutApi::class)
@Composable internal fun SettingsScreen(profile: ProfileViewModel, model: OpusViewModel, onboarding: () -> Unit, back: () -> Unit, openAppearance: () -> Unit, openProfileCustomization: (() -> Unit)? = null) {
    var page by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    androidx.activity.compose.BackHandler(page.isNotEmpty()) { page="" }
    val context = androidx.compose.ui.platform.LocalContext.current
    val updateModel: UpdateViewModel = viewModel(factory = viewModelFactory {
        initializer { UpdateViewModel(context.applicationContext as android.app.Application) }
    })
    val updateState by updateModel.state.collectAsStateWithLifecycle()
    val local by profile.local.collectAsStateWithLifecycle()
    val app=context.appContainer
    val scope=rememberCoroutineScope()
    val restoreState by profile.restoreState.collectAsStateWithLifecycle()
    val metered by app.media.cellular.collectAsStateWithLifecycle()
    var replaceIdentity by remember {mutableStateOf<String?>(null)}
    var tux by remember {mutableStateOf(false)}
    var legal by remember { mutableStateOf(false) }
    var secret by remember { mutableStateOf(false) }
    val sessionCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let { uri -> profile.csv(uri,false) } }
    val partCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let { uri -> profile.csv(uri,true) } }
    val draftExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(com.opus.piano.data.drafts.DraftArchive.MIME_TYPE)) { uri ->
        if(uri!=null) scope.launch { try { val bytes=app.drafts.exportDraftArchive(); kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { requireNotNull(context.contentResolver.openOutputStream(uri,"wt")).use { it.write(bytes) } } } catch (c: kotlinx.coroutines.CancellationException) { throw c } catch (_: Exception) { profile.notice.value=L.s(R.string.draft_archive_export_failed) } }
    }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) local?.let { profile.reminder(true,it.reminderHour,it.reminderMinute) }
        else profile.notice.value = L.s(R.string.msg_notifications_are_blocked_enable_them_in_and_a3dd)
    }
    val settings by profile.settings.collectAsStateWithLifecycle()
    val busy by profile.busy.collectAsStateWithLifecycle()
    val googleAccount by profile.googleAccount.collectAsStateWithLifecycle()
    val preview by profile.preview.collectAsStateWithLifecycle()
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(profile::export) }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(profile::inspect) }
    val usage by profile.cacheUsage.collectAsStateWithLifecycle()
    var discoverHistoryOn by remember { mutableStateOf(app.discoverHistory.enabled) }
    val navigationPrefs by app.navigation.state.collectAsStateWithLifecycle()
    val tapScope = rememberCoroutineScope()
    val versionTap = remember(tapScope) {
        AboutVersionTap(
            scope = tapScope,
            onUpdateCheck = { updateModel.check() },
            isPracticeRunning = { model.timer.value.running },
            onPracticeWarning = { profile.notice.value = L.s(R.string.msg_pause_practice_before_opening_bach_s_secret_9404) },
            onEasterEgg = { secret = true; profile.curious() },
        )
    }
    DisposableEffect(versionTap) { onDispose { versionTap.cancel() } }
    LaunchedEffect(Unit) { profile.measureCache() }
    replaceIdentity?.let {kind -> AlertDialog(onDismissRequest={replaceIdentity=null},title={Text(L.s(if(kind=="name") R.string.ui010_google_name else R.string.ui010_google_photo))},text={Text(L.s(R.string.ui010_identity_confirm))},confirmButton={JournalTextButton(onClick={if(kind=="name") profile.useGoogleName() else profile.replaceGooglePhoto();replaceIdentity=null}) {Text(L.s(R.string.ui010_apply))}},dismissButton={JournalTextButton(onClick={replaceIdentity=null}) {Text(L.s(R.string.ui010_keep_local))}})}
    val clearance = LocalFloatingNavigationClearance.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 20.dp + clearance), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                item {
            if (page.isEmpty()) TourAnchor("settings") { CatalogBack(L.s(R.string.settings_title)) { back() } }
            else if (page == "About") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { CatalogBack(page) { page = "" } }
                    IconButton(onClick = onboarding) {
                        Icon(Icons.Outlined.Lightbulb, L.s(R.string.about_replay_intro), tint = MaterialTheme.colorScheme.primary.copy(alpha = .78f))
                    }
                }
            } else CatalogBack(page) { page="" }
        }
        if(page.isEmpty()) {
            listOf(
                R.string.google_account to listOf("Google"),
                R.string.settings_personalization to listOf("Profile"),
                R.string.settings_appearance to listOf("Appearance & Customize","Navigation","Language"),
                R.string.studio_smart_practice to listOf("Smart Practice","Reminders"),
                R.string.ui010_data_storage to listOf("Data & Storage","Privacy & Permissions"),
                R.string.ui010_about_app to listOf("About")
            ).forEach { (heading,names) -> item {
                Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    CompactSection(L.s(heading))
                    JournalCard(padding=PaddingValues(0.dp), verticalSpacing=0.dp) {
                        names.forEachIndexed {i,name->
                            val title=when(name){"Google"->L.s(R.string.google_account);"Profile"->L.s(R.string.settings_profile);"Appearance & Customize"->L.s(R.string.settings_appearance_row);"Navigation"->L.s(R.string.settings_navigation);"Language"->L.s(R.string.settings_language);"Smart Practice"->L.s(R.string.studio_smart_practice);"Reminders"->L.s(R.string.msg_practice_reminder_d5b9);"Data & Storage"->L.s(R.string.ui010_data_storage);"Privacy & Permissions"->L.s(R.string.settings_privacy_permissions);"About"->L.s(R.string.settings_about);else->L.fixed(name)}
                            val subtitle=when(name){
                                "Google"->L.s(R.string.settings_google_detail)
                                "Profile"->L.s(R.string.settings_profile_detail)
                                "Appearance & Customize"->L.s(R.string.settings_appearance_detail)
                                "Navigation"->L.s(R.string.settings_navigation_detail)
                                "Smart Practice"->L.s(R.string.settings_smart_detail)
                                "Data & Storage"->L.s(R.string.settings_data_detail)
                                "Privacy & Permissions"->L.s(R.string.settings_privacy_detail)
                                "About"->L.s(R.string.settings_about_detail)
                                else->""
                            }
                            SettingsRow(title,subtitle,action={when(name){"Appearance & Customize"->openAppearance();"Profile"->(openProfileCustomization?.invoke() ?: profile.beginProfileEdit());else->page=name}},trailing={Text("›",color=MaterialTheme.colorScheme.primary)},leading={
                                Icon(when(name){
                                    "Google"->Icons.Outlined.Person
                                    "Profile"->Icons.Outlined.Person
                                    "Appearance & Customize"->Icons.Outlined.Settings
                                    "Navigation"->Icons.Outlined.LibraryMusic
                                    "Language"->Icons.Outlined.Language
                                    "Smart Practice"->Icons.Outlined.Piano
                                    "Reminders"->Icons.Outlined.Notifications
                                    "Data & Storage"->Icons.Outlined.Folder
                                    "Privacy & Permissions"->Icons.Outlined.Lock
                                    "About"->Icons.Outlined.Explore
                                    else->Icons.Outlined.Settings
                                }, null, Modifier.size(22.dp))
                            })
                            if(i<names.lastIndex) HorizontalDivider(Modifier.padding(horizontal=14.dp),color=MaterialTheme.colorScheme.outlineVariant.copy(alpha=.5f))
                        }
                    }
                }
            }}
        }
        when(page) {
            "Navigation" -> item { Panel {
                SectionTitle(L.s(R.string.settings_navigation))
                SettingsRow(
                    L.s(R.string.floating_navigation_title),
                    L.s(R.string.floating_navigation_detail),
                    action = { app.navigation.setFloatingEnabled(!navigationPrefs.floatingEnabled) },
                    trailing = { Switch(navigationPrefs.floatingEnabled, { app.navigation.setFloatingEnabled(it) }, modifier = Modifier.semantics { contentDescription = L.s(R.string.floating_navigation_title) }) },
                )
                SettingsRow(
                    L.s(R.string.navigation_show_labels),
                    L.s(R.string.navigation_show_labels_detail),
                    action = { app.navigation.setLabelsVisible(!navigationPrefs.labelsVisible) },
                    trailing = { Switch(navigationPrefs.labelsVisible, { app.navigation.setLabelsVisible(it) }, modifier = Modifier.semantics { contentDescription = L.s(R.string.navigation_show_labels) }) },
                )
            } }
            "Google" -> item {
                Panel {
                    SectionTitle(L.s(R.string.google_account))
                    Column(verticalArrangement=Arrangement.spacedBy(16.dp)) {
                        Text(L.s(R.string.google_identity_only),style=MaterialTheme.typography.bodyMedium)
                        if(googleAccount == null) JournalPrimaryButton(enabled=!busy,onClick={profile.googleSignIn(context)}) {Text(L.s(R.string.google_sign_in))}
                        else {
                            Text(googleAccount.orEmpty(),style=MaterialTheme.typography.bodyMedium)
                            Text(L.s(R.string.ui010_identity_explanation),style=MaterialTheme.typography.bodySmall)
                            JournalSecondaryButton(enabled=!busy,onClick={replaceIdentity="name"}) {Text(L.s(R.string.ui010_google_name))}
                            JournalSecondaryButton(enabled=!busy,onClick={replaceIdentity="photo"}) {Text(L.s(R.string.ui010_google_photo))}
                            Text(L.s(R.string.ui010_photo_consent),style=MaterialTheme.typography.bodySmall)
                            JournalSecondaryButton(enabled=!busy,onClick=profile::googleSignOut) {Text(L.s(R.string.google_sign_out))}
                        }
                    }
                }
            }

            "Language" -> item { Panel {
                SectionTitle(L.s(R.string.settings_language))
                val current=androidx.appcompat.app.AppCompatDelegate.getApplicationLocales().toLanguageTags()
                listOf("" to L.s(R.string.msg_follow_system_1b16),"cs" to L.s(R.string.msg_e_tina_a56c),"en" to L.s(R.string.msg_english_649d)).forEach { (tag,label) ->
                    JournalTextButton(onClick={scope.launch {app.portablePreferences.selectLocale(tag)}}) { RadioButton(current==tag,null);Text(L.fixed(label)) }
                }
            } }
            "Smart Practice" -> item { Panel {
                SectionTitle(L.s(R.string.studio_smart_practice))
                Row { Switch(settings.smartEnabled,profile::smartPreference,modifier=Modifier.semantics { contentDescription=L.s(R.string.studio_smart_practice) });Text(L.s(R.string.msg_enable_smart_practice_eae0),Modifier.padding(12.dp)) }
                var sensitivity by remember(settings.sensitivity) { mutableFloatStateOf(settings.sensitivity.toFloat()) }
                Text(L.s(R.string.msg_sensitivity_sensitivity_toint_cd78, (sensitivity.toInt())))
                Slider(sensitivity,{sensitivity=it},onValueChangeFinished={profile.smartSettings(sensitivity.toInt(),settings.pauseSeconds)},valueRange=0f..100f,colors=journalSliderColors())
                Choice(L.s(R.string.msg_auto_pause_35c6),(2..30).map { L.s(R.string.msg_it_seconds_cde9, (it)) },L.s(R.string.msg_settings_pauseseconds_seconds_5d01, (settings.pauseSeconds))) { profile.smartSettings(settings.sensitivity,it.substringBefore(' ').toInt()) }
                Text(L.s(R.string.msg_experimental_piano_like_activity_detection_r_19fb))
            } }
            "Reminders" -> {
        item { Panel {
            SectionTitle(L.s(R.string.msg_practice_reminder_d5b9))
            val value = local
            if (value != null) {
                Text(L.s(R.string.msg_around_02d_02d_daily_android_may_delay_deliv_c459).format(value.reminderHour,value.reminderMinute))
                Switch(value.reminderEnabled,{ enabled ->
                    if (enabled && android.os.Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(context,android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) notifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    else profile.reminder(enabled,value.reminderHour,value.reminderMinute)
                },enabled = !busy,modifier=Modifier.semantics { contentDescription=L.fixed("Reminders") })
                JournalSecondaryButton(onClick = { android.app.TimePickerDialog(context,{ _,h,m -> profile.reminder(value.reminderEnabled,h,m) },value.reminderHour,value.reminderMinute,true).show() }) { Text(L.s(R.string.msg_choose_time_c3ee)) }
            }
        } }
            }
            "Data & Storage" -> {
        item {
            Panel {
                SectionTitle(L.s(R.string.downloaded_content))
                SettingsRow(L.s(R.string.mobile_media),L.s(R.string.mobile_media_description),action={scope.launch(kotlinx.coroutines.Dispatchers.IO) {app.media.consent(!metered)}},trailing={Switch(metered,{value->scope.launch(kotlinx.coroutines.Dispatchers.IO) {app.media.consent(value)}},modifier=Modifier.semantics {contentDescription=L.s(R.string.mobile_media)})})
                // Stage 7A (owner): the "Include online catalogue results" preference moved here
                // from Discover; persisted, default OFF. Online searches still only run when the
                // user explicitly starts them in Discover.
                val onlineCatalogue by app.catalogOnline.enabled.collectAsStateWithLifecycle()
                SettingsRow(L.s(R.string.stage7a_online_catalogue_setting),L.s(R.string.stage7a_online_catalogue_setting_detail),action={app.catalogOnline.setEnabled(!onlineCatalogue)},trailing={Switch(onlineCatalogue,{app.catalogOnline.setEnabled(it)},modifier=Modifier.semantics {contentDescription=L.s(R.string.stage7a_online_catalogue_setting)})})
            }
        }

        item { Panel {
            SectionTitle(L.s(R.string.discover_history))
            SettingsRow(L.s(R.string.discover_history),action={discoverHistoryOn=!discoverHistoryOn;scope.launch {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){app.discoverHistory.enabled(discoverHistoryOn)}
            }},trailing={Switch(discoverHistoryOn,{value->discoverHistoryOn=value;scope.launch {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){app.discoverHistory.enabled(value)}
            }},modifier=Modifier.semantics {contentDescription=L.s(R.string.discover_history)})})
            Text(L.s(R.string.stage7a_recently_viewed),style=MaterialTheme.typography.bodySmall)
            if(discoverHistoryOn) JournalSecondaryButton(onClick={scope.launch {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){app.discoverHistory.clear()}
            }}) {Text(L.s(R.string.discover_clear_history))}
        } }
        item { Panel {
            SectionTitle(L.s(R.string.settings_cache_management))
            Text(usage?.let { L.s(R.string.msg_disposable_downloads_1f_mib_0ce1).format(it / 1048576.0) } ?: L.s(R.string.msg_measuring_downloaded_cache_2599))
            Text(L.s(R.string.msg_clearing_removes_downloaded_images_and_respo_ebd8), style = MaterialTheme.typography.bodySmall)
            JournalSecondaryButton(onClick = profile::clearCache, enabled = !busy) { Text(L.s(R.string.msg_clear_cache_5221)) }
        } }
        item { Panel {
            SectionTitle(L.s(R.string.draft_archive_title))
            Text(L.s(R.string.draft_archive_description),style=MaterialTheme.typography.bodySmall)
            JournalSecondaryButton(onClick={draftExport.launch("Gould-draft-archive.json")},enabled=!busy) { Text(L.s(R.string.draft_archive_export)) }
        } }
        item { Panel {
            SectionTitle(L.s(R.string.settings_backup_restore))
            Text(L.s(R.string.studio_backup_audio_excluded),style=MaterialTheme.typography.bodySmall)
            Text(L.s(R.string.settings_restore_warning))
            JournalPrimaryButton(onClick = { export.launch("Gould-backup.json") }, enabled = !busy) { Text(L.s(R.string.settings_export_backup)) }
            JournalSecondaryButton(onClick = { restore.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, enabled = !busy) { Text(L.s(R.string.settings_import_backup)) }
            MediaBackupControls()
            Text(L.s(R.string.backup_v5_note))
            if(restoreState?.status=="pending") {
                Text(L.s(R.string.backup_v5_pending))
                JournalSecondaryButton(onClick=profile::retryRestoreSettings,enabled=!busy){Text(L.s(R.string.backup_v5_retry))}
            }
            Text(L.s(R.string.settings_export_unencrypted), style = MaterialTheme.typography.bodySmall)
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        } }
        item { Panel {
            SectionTitle(L.s(R.string.settings_statistics_export))
            Text(L.s(R.string.msg_separate_utf_8_reports_prevent_repeated_sess_ce91))
            JournalSecondaryButton(onClick = { sessionCsv.launch("Gould-sessions.csv") }, enabled = !busy) { Text(L.s(R.string.msg_export_sessions_csv_688a)) }
            JournalSecondaryButton(onClick = { partCsv.launch("Gould-pieces.csv") }, enabled = !busy) { Text(L.s(R.string.msg_export_piece_times_csv_bfc9)) }
        } }
            }
            "Privacy & Permissions" -> item { Panel {
                Text(L.s(R.string.google_identity_only),style=MaterialTheme.typography.bodySmall)
                SectionTitle(L.s(R.string.settings_privacy_permissions))
                val mic=androidx.core.content.ContextCompat.checkSelfPermission(context,android.Manifest.permission.RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_GRANTED
                val notificationsAllowed=androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
                Text(if(mic) L.s(R.string.msg_microphone_permission_granted_e72e) else L.s(R.string.msg_microphone_permission_not_granted_4124))
                Text(if(notificationsAllowed) L.s(R.string.msg_notifications_allowed_53e3) else L.s(R.string.msg_notifications_blocked_5ba8))
                Text(L.s(R.string.msg_permission_is_requested_only_when_needed_mic_95eb))
                JournalTextButton(onClick={context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:${context.packageName}")))}) { Text(L.s(R.string.msg_open_android_settings_610e)) }
                JournalTextButton(onClick={legal=true}) { Text(L.s(R.string.msg_privacy_licenses_2fee)) }
            } }
            "About" -> {
        item { Column(Modifier.fillMaxWidth(),horizontalAlignment=androidx.compose.ui.Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(16.dp)) {
            val icon by produceState<android.graphics.Bitmap?>(null) {value=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                context.packageManager.getApplicationIcon(context.packageName).toBitmap(192,192)
            }}
            icon?.let {Image(it.asImageBitmap(),L.s(R.string.goldberg_logo),Modifier.size(136.dp).combinedClickable(onClick={},onLongClick={tux=true}))}
            Text(L.s(R.string.app_name),style=MaterialTheme.typography.headlineLarge)
            val versionName = remember { context.packageManager.getPackageInfo(context.packageName,0).versionName.orEmpty() }
            // The version text is the only manual update-check control. A single tap checks after
            // 1.5 s; seven taps in that window cancel the check and open the Harpsichord.
            Text(
                L.s(R.string.ui101_version, versionName),
                modifier = Modifier
                    .clickable(role = Role.Button, onClickLabel = L.s(R.string.about_version_action_label)) {
                        versionTap.onTap(android.os.SystemClock.elapsedRealtime())
                    }
                    .semantics { contentDescription = L.s(R.string.about_version_action, versionName) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleMedium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Column(Modifier.fillMaxWidth(),horizontalAlignment=androidx.compose.ui.Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) {
                when (val state = updateState) {
                    UpdateUiState.Idle, UpdateUiState.Loading -> Unit
                    is UpdateUiState.UpToDate -> Text(L.s(R.string.update_up_to_date, state.version),style=MaterialTheme.typography.bodySmall,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                    is UpdateUiState.Available -> {
                        Text(L.s(R.string.update_available_title, state.update.releaseTag),style=MaterialTheme.typography.titleMedium,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                        Text(L.s(R.string.update_available_body, state.update.installedVersion, state.update.releaseTag),style=MaterialTheme.typography.bodySmall,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                        val uri=androidx.compose.ui.platform.LocalUriHandler.current
                        JournalSecondaryButton(onClick={runCatching { uri.openUri(state.update.releaseUrl) }}) { Text(L.s(R.string.update_view_release)) }
                    }
                    UpdateUiState.Offline -> Text(L.s(R.string.update_offline),style=MaterialTheme.typography.bodySmall,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                    UpdateUiState.Error -> Text(L.s(R.string.update_error),style=MaterialTheme.typography.bodySmall,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            Text(L.s(R.string.ui010_home_support),style=MaterialTheme.typography.titleLarge,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
            val uri=androidx.compose.ui.platform.LocalUriHandler.current
            Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                JournalCardButton(onClick={try {uri.openUri(AboutLinks.GITHUB)} catch(_:android.content.ActivityNotFoundException) {}}) {
                    Icon(Icons.Outlined.OpenInNew,null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(22.dp))
                    Text("GitHub",Modifier.weight(1f),style=MaterialTheme.typography.titleSmall)
                    Icon(Icons.Outlined.ChevronRight,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                JournalCardButton(onClick={try {uri.openUri(AboutLinks.KO_FI)} catch(_:android.content.ActivityNotFoundException) {}}) {
                    Icon(Icons.Outlined.FavoriteBorder,null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(22.dp))
                    Text(L.s(R.string.about_support_ko_fi),Modifier.weight(1f),style=MaterialTheme.typography.titleSmall)
                    Icon(Icons.Outlined.ChevronRight,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                JournalCardButton(onClick={legal=true}) {
                    Icon(Icons.Outlined.Lock,null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(22.dp))
                    Text(L.s(R.string.msg_privacy_licenses_2fee),Modifier.weight(1f),style=MaterialTheme.typography.titleSmall)
                    Icon(Icons.Outlined.ChevronRight,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text("created by stokonn with love <3",style=MaterialTheme.typography.bodySmall)

        } }            }
        }
    }
    if (tux) TuxScreen {tux=false}
    if (legal) LegalScreen { legal=false }
    if (secret) HarpsichordScreen { secret=false }
    preview?.let { summary ->
        val timer by model.timer.collectAsStateWithLifecycle()
        AlertDialog(onDismissRequest = profile::cancelRestore, title = { Text(L.s(R.string.msg_replace_this_device_s_journal_ff1d)) }, text = { Text(L.s(R.string.msg_summary_n_nall_current_saved_data_will_be_re_4d42, (summary), (if (timer.elapsed > 0 || timer.running) L.fixed(" You have an unfinished session.") else ""))) },
            confirmButton = { JournalTextButton(enabled = !busy && !timer.saving, onClick = { profile.restore() }) { Text(L.s(R.string.msg_replace_restore_4066)) } },
            dismissButton = { JournalTextButton(enabled = !busy, onClick = profile::cancelRestore) { Text(L.s(R.string.msg_cancel_77df)) } })
    }
}
