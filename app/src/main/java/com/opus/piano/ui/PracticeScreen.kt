package com.opus.piano.ui

import com.opus.piano.appContainer

import com.opus.piano.i18n.L
import com.opus.piano.R
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MusicNote
import com.opus.piano.practice.visibleQueue
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opus.piano.service.SmartPracticeService

@Composable internal fun PracticeScreen(library: LibraryState, model: OpusViewModel, profile: ProfileViewModel, motion: Boolean = true, previous: () -> Unit = {}) {
    val timer by model.timer.collectAsStateWithLifecycle()
    val recordingState by model.recordingState.collectAsStateWithLifecycle()
    val settings by profile.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val app=context.appContainer
    val completedId by model.practice.completedSession.collectAsStateWithLifecycle()
    val completedSession by produceState<com.opus.piano.data.PracticeSession?>(null,completedId) {
        value=completedId?.let {app.database.practiceDao().session(it)}
    }
    completedSession?.let {HistoricalReview(it,emptyList(),completion=true) {model.practice.dismissCompletion()}}
    val request by app.practiceRequest.collectAsStateWithLifecycle()
    val issue by model.practice.captureIssue.collectAsStateWithLifecycle()
    var smart by remember { mutableStateOf(timer.smart || settings.smartEnabled) }
    var privacy by remember { mutableStateOf(false) }
    var convert by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    var choose by remember { mutableStateOf(false) }
    var notesExpanded by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var metronomeExpanded by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var recordConsent by remember { mutableStateOf(false) }
    var permissionForRecording by remember { mutableStateOf(false) }
    var renameSession by remember { mutableStateOf(false) }
    var sessionName by remember(timer.sessionTitle) { mutableStateOf(timer.sessionTitle.ifBlank { L.s(R.string.studio_free_practice) }) }
    val failedRecovery by model.practice.recoveryFailed.collectAsStateWithLifecycle()
    val unsaved by model.practice.unsaved.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var exported by remember { mutableStateOf<ByteArray?>(null) }
    var fresh by remember { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            try {
                val raw = requireNotNull(model.practice.recoveryBytes())
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(raw) }
                }
                exported = raw
            } catch (c: kotlinx.coroutines.CancellationException) { throw c }
            catch (_: Exception) { model.practice.notice.value = L.s(R.string.practice_unsaved) }
        }
    }
    if (fresh) AlertDialog(onDismissRequest={fresh=false},title={Text(L.s(R.string.recovery_fresh))},text={Text(L.s(R.string.recovery_confirm))},
        confirmButton={JournalTextButton(onClick={exported?.let { model.practice.freshAfterExport(it) };fresh=false}) { Text(L.s(R.string.recovery_fresh)) }},
        dismissButton={JournalTextButton(onClick={fresh=false}) { Text(L.s(R.string.msg_cancel_77df)) }})
    fun startSmart() {
        SmartPracticeService.start(context)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.RECORD_AUDIO] == true || ContextCompat.checkSelfPermission(context,Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            if (permissionForRecording) { permissionForRecording = false; model.startRecording(context) }
            else startSmart()
        }
        else { model.practice.captureIssue.value="PermissionDenied";model.practice.notice.value = L.s(R.string.msg_microphone_permission_denied_manual_practice_bac5) }
    }
    fun start() {
        if (smart) privacy = true else model.practice.command { start(false) }
    }
    LaunchedEffect(request,timer.ready,failedRecovery) {
        if(request.isNotEmpty() && (timer.ready || failedRecovery)) {
            app.practiceRequest.value=""
            when {
                failedRecovery || timer.status == "Review" -> model.practice.notice.value=L.s(R.string.practice_request_unavailable)
                request=="choose" -> { expanded=true;choose=true }
                timer.token.isNotEmpty() -> model.practice.notice.value=L.s(R.string.pending_session)
                settings.smartEnabled -> { smart=true;privacy=true }
                else -> model.practice.command { start(false) }
            }
        }
    }
    if (timer.status == "Review") { PracticeReviewScreen(timer,model); return }
    val clearance = LocalFloatingNavigationClearance.current
    Scaffold(bottomBar={
        // Keep the three action buttons above the floating navigation panel. The shared clearance
        // already includes the navigation-bar inset, the pill height (including its labels) and a gap,
        // so it follows size and visibility changes on every screen size and orientation.
        Column(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=8.dp).padding(bottom = clearance),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            JournalPrimaryButton(onClick={
                if(timer.running) model.practice.command { pause() }
                else if(timer.token.isNotEmpty() && timer.smart!=smart) convert=true else start()
            },modifier=Modifier.fillMaxWidth().heightIn(min=52.dp),enabled=timer.ready && !timer.saving) { Text(if(timer.running) L.s(R.string.msg_pause_7819) else if(timer.token.isEmpty()) L.s(R.string.msg_start_practice_ae1b) else L.s(R.string.msg_resume_b3bd)) }
            if (recordingState.phase == com.opus.piano.audio.RecordingController.Phase.Recording) {
                JournalSecondaryButton(onClick={ model.stopRecording() },modifier=Modifier.fillMaxWidth()) { Text(L.s(R.string.msg_stop_recording)) }
            } else {
                JournalTextButton(onClick={ recordConsent = true },enabled=timer.ready && recordingState.phase != com.opus.piano.audio.RecordingController.Phase.Preparing && recordingState.phase != com.opus.piano.audio.RecordingController.Phase.Finalizing,modifier=Modifier.fillMaxWidth()) { Text(L.s(R.string.msg_record_audio)) }
            }
            JournalTextButton(onClick={
                model.finish()
            },enabled=timer.token.isNotEmpty() || timer.notes.isNotBlank() || timer.parts.any { it.notes.isNotBlank() },modifier=Modifier.fillMaxWidth()) { Text(L.s(R.string.msg_finish_review_04ae)) }
        }
    }) { padding ->
    Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).verticalScroll(rememberScrollState()).padding(20.dp).padding(bottom = clearance),verticalArrangement=Arrangement.spacedBy(20.dp)) {
        if (failedRecovery) {
            Text(L.s(R.string.recovery_failed))
            JournalPrimaryButton(onClick={model.practice.retryRecovery()}) { Text(L.s(R.string.practice_retry)) }
            JournalSecondaryButton(onClick={export.launch("Gould-recovery.json")}) { Text(L.s(R.string.recovery_export)) }
            if (exported != null) JournalTextButton(onClick={fresh=true}) { Text(L.s(R.string.recovery_fresh)) }
            return@Column
        }
        if(!timer.ready) { Text(L.s(R.string.msg_recovering_your_practice_e75c));return@Column }
        if (unsaved) {
            Text(L.s(R.string.practice_unsaved), color=MaterialTheme.colorScheme.error)
            JournalTextButton(onClick={model.practice.retryPersistence()}) { Text(L.s(R.string.practice_retry)) }
        }
        Box(Modifier.fillMaxWidth().heightIn(min=56.dp)) {
            Text(L.s(R.string.label_studio),Modifier.align(androidx.compose.ui.Alignment.Center),style=MaterialTheme.typography.titleLarge)
            IconButton(onClick={discard=true},enabled=timer.token.isNotEmpty() || timer.notes.isNotBlank() || timer.parts.any { it.notes.isNotBlank() } || timer.elapsed>0,modifier=Modifier.align(androidx.compose.ui.Alignment.CenterStart).semantics { contentDescription=L.s(R.string.msg_discard_session_38ed) }) { Icon(Icons.Outlined.DeleteOutline,null) }
            IconButton(onClick=previous,modifier=Modifier.align(androidx.compose.ui.Alignment.CenterEnd)) { Icon(Icons.Outlined.History,L.s(R.string.label_previous)) }
        }
        JournalCard {
            Column(Modifier.fillMaxWidth().padding(vertical=16.dp),horizontalAlignment=androidx.compose.ui.Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(12.dp)) {
        // The composition being practised is the card's context; the timer below is the action.
        val activePart=timer.parts.getOrNull(timer.active)
        Text(L.s(R.string.studio_selected_composition),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        JournalTextButton(onClick={sessionName=timer.sessionTitle.ifBlank { L.s(R.string.studio_free_practice) };renameSession=true}) {
            Text(activePart?.displayTitle?.takeIf{it.isNotBlank()} ?: timer.sessionTitle.ifBlank { L.s(R.string.studio_free_practice) },style=MaterialTheme.typography.headlineMedium)
            Icon(Icons.Outlined.ExpandMore,L.s(R.string.studio_rename_session))
        }
        if(activePart?.pieceId==null && !timer.movements.containsKey(timer.active)) Text(L.s(R.string.studio_free_practice_hint),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(timer.movements.containsKey(timer.active) && !activePart?.composer.isNullOrBlank()) Text(activePart.composer,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        Text(duration(timer.elapsed),style=MaterialTheme.typography.displayLarge,fontFamily=MaterialTheme.typography.bodyLarge.fontFamily)
        // One secondary metric at most: wall-elapsed duplicated the timer and is gone.
        if(timer.mode!="Manual") Text(L.s(R.string.msg_detected_active_duration_timer_detectedactiv_764f, (duration(timer.detectedActive))),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        ActivityIndicator(if(smart && issue.isNotEmpty()) issue else if(timer.running && timer.smart && timer.status!="Automatically paused") timer.signal else timer.status,timer.running && timer.smart,motion)
        if (recordingState.phase == com.opus.piano.audio.RecordingController.Phase.Recording) {
            val recordingInk=MaterialTheme.colorScheme.error
            Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                androidx.compose.foundation.Canvas(Modifier.size(8.dp)) { drawCircle(color=recordingInk) }
                Text(L.s(R.string.studio_recording_duration,duration(recordingState.durationMillis)),style=MaterialTheme.typography.bodySmall,color=recordingInk)
            }
        } else if (recordingState.phase == com.opus.piano.audio.RecordingController.Phase.Preparing) {
            Text(L.s(R.string.studio_recording_preparing),style=MaterialTheme.typography.bodySmall)
        } else if (recordingState.phase == com.opus.piano.audio.RecordingController.Phase.Recoverable) {
            Text(L.s(R.string.msg_recording_interrupted),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)
        } else if (recordingState.phase == com.opus.piano.audio.RecordingController.Phase.Saved) {
            Text(L.s(R.string.msg_recording_saved),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary)
        }
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
            Switch(smart,{ value -> if(!timer.running) { smart=value;profile.smartPreference(value) } },enabled=!timer.running,modifier=Modifier.semantics { contentDescription=L.s(R.string.studio_smart_practice) })
            Text(L.s(R.string.msg_smart_practice_experimental_34d8),Modifier.padding(start=12.dp))
        }
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=androidx.compose.ui.Alignment.Top) {
            // Every tool is labelled; an icon alone cannot explain what opens.
            @Composable fun Tool(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, selected: Boolean, click: () -> Unit) {
                Column(horizontalAlignment=androidx.compose.ui.Alignment.CenterHorizontally,modifier=Modifier.widthIn(min=72.dp)) {
                    IconButton(onClick=click,modifier=Modifier.size(56.dp).semantics { contentDescription=label; this.selected=selected }) {
                        Icon(icon,null,tint=if(selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(label,style=MaterialTheme.typography.labelSmall,maxLines=2,textAlign=androidx.compose.ui.text.style.TextAlign.Center,
                        color=if(selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Tool(Icons.Outlined.MusicNote,L.s(R.string.studio_metronome),metronomeExpanded) { metronomeExpanded=!metronomeExpanded }
            Tool(Icons.Outlined.EditNote,L.s(R.string.studio_session_notes),notesExpanded) { notesExpanded=!notesExpanded }
            Tool(Icons.Outlined.QueueMusic,L.s(R.string.studio_pieces_in_this_session),expanded) { expanded=!expanded }
        }
        StudioMetronome(app.metronome, metronomeExpanded)
        if (notesExpanded) {
            OutlinedTextField(value = timer.notes, onValueChange = model::sessionNotes,
                label = { Text(L.s(R.string.studio_session_notes)) }, modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 5)
            OutlinedTextField(value = timer.parts[timer.active].notes, onValueChange = { model.note(timer.active,it) },
                label = { Text(L.s(R.string.msg_piece_notes_for_this_session_3a65)) }, modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 5)
        }
        if (expanded) {
        Panel {
            Text(L.s(R.string.studio_pieces_in_this_session),style = MaterialTheme.typography.labelSmall)
            JournalSecondaryButton(onClick = { choose = true }) { Text(L.s(R.string.msg_select_add_piece_3abf)) }
            DropdownMenu(choose,{ choose = false }) {
                DropdownMenuItem(text = { Text(L.s(R.string.studio_free_practice)) },onClick = { model.select(null); choose = false })
                library.pieces.forEach { piece -> DropdownMenuItem(text = { Text("${piece.title} · ${piece.composer}") },onClick = { model.select(piece); choose = false }) }
            }
            val queue = timer.visibleQueue()
            if (timer.queueUndo != null) JournalTextButton(onClick = { model.undoQueue() }) { Text(L.s(R.string.studio_queue_undo)) }
            queue.forEachIndexed { position, i ->
                val p = timer.parts[i]
                Column {
                    JournalTextButton(onClick = { model.selectPart(i) }, Modifier.fillMaxWidth().semantics { selected = i == timer.active }) {
                        Text(L.s(R.string.msg_if_i_timer_active_else_p_title_duration_p_du_9c1d,
                            if (i == timer.active) "▶ " else "", p.displayTitle, duration(p.durationMillis)))
                        if (p.composer.isNotBlank()) Text(p.composer, style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        IconButton(onClick = { model.move(i,-1) }, enabled = position > 0) {
                            Icon(Icons.Outlined.ArrowUpward,L.s(R.string.studio_queue_up))
                        }
                        IconButton(onClick = { model.move(i,1) }, enabled = position < queue.lastIndex) {
                            Icon(Icons.Outlined.ArrowDownward,L.s(R.string.studio_queue_down))
                        }
                        if (p.pieceId != null || timer.movements.containsKey(i)) JournalTextButton(onClick = { model.remove(i) }) { Text(L.s(R.string.msg_remove_e963)) }
                    }
                }
            }

        }
        Text(L.s(R.string.msg_repertoire_notes_are_separate_session_notes_97f9))
        }
    }
    if(renameSession) AlertDialog(onDismissRequest={renameSession=false},title={Text(L.s(R.string.studio_rename_session))},text={OutlinedTextField(sessionName,{sessionName=it.take(120)},label={Text(L.s(R.string.studio_session_name))},singleLine=true)},confirmButton={JournalTextButton(onClick={model.renameSession(sessionName);renameSession=false}) {Text(L.s(R.string.studio_session_save))}},dismissButton={JournalTextButton(onClick={renameSession=false}) {Text(L.s(R.string.msg_cancel_77df))}})
    }
    if (privacy) AlertDialog(onDismissRequest = { privacy = false },title = { Text(L.s(R.string.msg_listen_during_practice_cc91)) },text = { Text(L.s(R.string.msg_goldberg_analyzes_ambient_microphone_sound_l_7f65),Modifier.heightIn(max=280.dp).verticalScroll(rememberScrollState())) },confirmButton = { JournalTextButton(onClick = {
        privacy = false
        val permissions = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) permissions += Manifest.permission.POST_NOTIFICATIONS
        permission.launch(permissions.toTypedArray())
    }) { Text(L.s(R.string.msg_enable_listening_d7de)) } },dismissButton = { JournalTextButton(onClick = { privacy = false }) { Text(L.s(R.string.msg_cancel_77df)) } })
    if (recordConsent) AlertDialog(onDismissRequest = { recordConsent = false },title = { Text(L.s(R.string.msg_record_audio)) },text = { Text(L.s(R.string.msg_recording_consent),Modifier.heightIn(max=280.dp).verticalScroll(rememberScrollState())) },confirmButton = { JournalTextButton(onClick = {
        recordConsent = false
        val permissions = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) permissions += Manifest.permission.POST_NOTIFICATIONS
        if (ContextCompat.checkSelfPermission(context,Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) model.startRecording(context)
        else { permissionForRecording = true; permission.launch(permissions.toTypedArray()) }
    }) { Text(L.s(R.string.msg_record_audio)) } },dismissButton = { JournalTextButton(onClick = { recordConsent = false }) { Text(L.s(R.string.msg_cancel_77df)) } })
    if (convert) AlertDialog(onDismissRequest = { convert = false },title = { Text(L.s(R.string.msg_change_timing_mode_38a6)) },text = { Text(L.s(R.string.msg_this_becomes_a_mixed_session_existing_credit_768a)) },confirmButton = { JournalTextButton(onClick = { convert = false; start() }) { Text(L.s(R.string.msg_convert_continue_2747)) } },dismissButton = { JournalTextButton(onClick = { convert = false }) { Text(L.s(R.string.msg_cancel_77df)) } })
    if (discard) AlertDialog(onDismissRequest = { discard = false },title = { Text(L.s(R.string.msg_discard_unfinished_practice_c660)) },text = { Text(L.s(R.string.msg_this_deletes_the_unfinished_draft_and_its_no_875d)) },confirmButton = { JournalTextButton(onClick = { model.reset(); discard = false }) { Text(L.s(R.string.msg_discard_36ff)) } },dismissButton = { JournalTextButton(onClick = { discard = false }) { Text(L.s(R.string.msg_keep_466f)) } })
}

@Composable private fun ActivityIndicator(status:String,active:Boolean,motion:Boolean) {
    val ink=MaterialTheme.colorScheme.primary
    val muted=MaterialTheme.colorScheme.onSurfaceVariant
    val playing=active && status=="Playing detected"
    val level by androidx.compose.animation.core.animateFloatAsState(if(playing) 1f else 0f,androidx.compose.animation.core.tween(if(motion) 180 else 0),label="Detection state")
    // A single dot plus a plain-language label replaces five decorative equaliser bars.
    val dot=when {
        !active -> muted
        status=="Playing detected" -> LocalJournalSemantics.current.success
        status=="Automatically paused" -> LocalJournalSemantics.current.streak
        else -> ink
    }
    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        androidx.compose.foundation.Canvas(Modifier.size(10.dp)) {
            drawCircle(color=dot.copy(alpha=.35f+.65f*level))
        }
        Text(statusLabelRes(status)?.let { L.s(it) } ?: status,style=MaterialTheme.typography.bodyMedium,color=if(active) MaterialTheme.colorScheme.onSurface else muted)
    }
}
internal fun statusLabelRes(status:String):Int?=when(status) {
    "PermissionDenied"->R.string.label_microphone_permission_denied
    "Unavailable"->R.string.label_microphone_unavailable
    "DetectionError"->R.string.label_detection_error
    "Automatically paused"->R.string.label_silence_automatically_paused
    "Ready"->R.string.label_ready
    "Practicing"->R.string.label_practicing
    "Listening"->R.string.label_listening
    "Playing detected"->R.string.label_playing_detected
    "Manually paused"->R.string.label_manually_paused
    "Interrupted"->R.string.label_interrupted
    "Review"->R.string.label_review
    "Silence"->R.string.label_silence
    "ManualPause"->R.string.label_manualpause
    "Interruption"->R.string.label_interruption
    "Running"->R.string.label_running
    "Paused"->R.string.label_paused
    else->null
}
