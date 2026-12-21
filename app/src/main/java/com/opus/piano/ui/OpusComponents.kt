package com.opus.piano.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.opus.piano.R
import com.opus.piano.data.*
import com.opus.piano.i18n.L
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Heading values are localized by callers when they are UI copy; catalogue/user values pass through unchanged. */
@Composable internal fun Heading(eyebrow: String, title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(L.fixed(eyebrow).uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable internal fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    JournalCard(modifier,content=content)
}
/**
 * Shared compact text layout for Home, repertoire and catalogue rows.
 *
 * When [composerId] and [openComposer] are both supplied the composer name becomes its own link:
 * it navigates by the stored catalogue identity and never opens the surrounding card. Rows that
 * only display a name keep the plain, non-interactive text.
 */
@Composable internal fun PieceRowContent(title: String, composer: String, metadata: String = "", modifier: Modifier = Modifier,
    composerId: String? = null, openComposer: ((String) -> Unit)? = null) {
    val composerLink = composerId?.takeIf { it.isNotBlank() }?.let { id -> openComposer?.let { open -> id to open } }
    Column(modifier, verticalArrangement=Arrangement.spacedBy(JournalSpace.tiny)) {
        Text(title,style=MaterialTheme.typography.titleMedium,maxLines=3,overflow=TextOverflow.Ellipsis)
        if (composer.isNotBlank() && composerLink != null) Text(composer,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.primary,
            modifier=Modifier.clickable(role=Role.Button,onClickLabel=L.s(R.string.composer_open_profile,composer)){composerLink.second(composerLink.first)})
        else if (composer.isNotBlank()) Text(composer,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if (metadata.isNotBlank()) Text(metadata,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable internal fun SectionTitle(title: String) { Text(title, style = MaterialTheme.typography.titleLarge) }
internal fun duration(millis: Long): String {
    val seconds = millis / 1000
    return "%02d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
}
@Composable internal fun SessionRow(session: PracticeSession, parts: List<SessionPart> = emptyList(), displayMillis: Long = session.durationMillis, untimed:Boolean=false) {
    var editNotes by remember { mutableStateOf(false) }
    if (editNotes) HistoricalReview(session, parts) { editNotes = false }
    val title = session.sessionTitle.ifBlank { if (parts.isNotEmpty()) parts.filter { it.durationMillis > 0 || it.notes.isNotBlank() }
        .joinToString(" · ") { it.displayTitle }.ifBlank { session.pieceTitle }
        else if (session.pieceId == null && session.pieceTitle == "Free practice") L.fixed("Free practice") else session.pieceTitle }
    JournalCardSurface(onClick = { editNotes = true }, modifier = Modifier.fillMaxWidth().semantics {
        contentDescription = L.s(R.string.msg_review_edit_session_notes_c195)
    }) {
        Row(Modifier.heightIn(min = 56.dp).padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Outlined.MusicNote, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(Instant.ofEpochMilli(session.completedAt).atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("d MMM · HH:mm").withLocale(L.locale)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(if(untimed) L.s(R.string.ui010_untimed_short) else duration(displayMillis), color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
            Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
@Composable internal fun Choice(label: String, options: List<String>, selected: String, translateOptions: Boolean = true, modifier: Modifier = Modifier, choose: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        JournalSecondaryButton(onClick = { expanded = true },modifier=modifier) { Text("${L.fixed(label)}: ${if(translateOptions || selected=="All") L.fixed(selected) else selected}", Modifier.weight(1f, fill = false), maxLines = 2, overflow = TextOverflow.Ellipsis); Icon(Icons.Outlined.ExpandMore, null) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option -> DropdownMenuItem(text = { Text(if(translateOptions || option=="All") L.fixed(option) else option, maxLines = 3, overflow = TextOverflow.Ellipsis) }, onClick = { choose(option); expanded = false }) }
        }
    }
}
@Composable internal fun PieceEditor(piece: Piece?, dismiss: () -> Unit, save: (Piece, (Boolean) -> Unit) -> Unit) {
    var title by rememberSaveable { mutableStateOf(piece?.title ?: "") }
    var composer by rememberSaveable { mutableStateOf(piece?.composer ?: "") }
    var notes by rememberSaveable { mutableStateOf(piece?.notes ?: "") }
    var difficulty by rememberSaveable { mutableStateOf(piece?.difficulty ?: Difficulty.INTERMEDIATE) }
    var status by rememberSaveable { mutableStateOf(piece?.status ?: LearningStatus.PLANNED) }
    var instrument by rememberSaveable { mutableStateOf(piece?.instrument.orEmpty()) }
    var genre by rememberSaveable { mutableStateOf(piece?.genre.orEmpty()) }
    var era by rememberSaveable { mutableStateOf(piece?.musicalEra.orEmpty()) }
    var metadataOpen by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = { if (!saving) dismiss() }) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(L.s(R.string.msg_your_repertoire_a31f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                SectionTitle(if (piece == null) L.s(R.string.msg_a_new_beginning_a8c8) else L.s(R.string.msg_refine_the_details_d143))
                OutlinedTextField(title, { title = it }, label = { Text(L.s(R.string.msg_title_9616)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(composer, { composer = it }, label = { Text(L.s(R.string.msg_composer_5cf5)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Choice(L.s(R.string.msg_difficulty_7945), Difficulty.entries.map { it.label }, difficulty.label) { label -> difficulty = Difficulty.entries.first { it.label == label } }
                Choice(L.s(R.string.msg_status_bae7), LearningStatus.entries.map { it.label }, status.label) { label -> status = LearningStatus.entries.first { it.label == label } }
                OutlinedTextField(notes, { notes = it }, label = { Text(L.s(R.string.msg_notes_optional_4d56)) }, minLines = 3, modifier = Modifier.fillMaxWidth())
                JournalTextButton(onClick = { metadataOpen = !metadataOpen }) { Text(if (metadataOpen) L.s(R.string.msg_hide_musical_metadata_2704) else L.s(R.string.msg_musical_metadata_optional_ff79)) }
                if (metadataOpen) {
                    OutlinedTextField(instrument, { instrument = it }, label = { Text(L.s(R.string.msg_instrument_f05f)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(genre, { genre = it }, label = { Text(L.s(R.string.msg_genre_2aa3)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(era, { era = it }, label = { Text(L.s(R.string.msg_musical_era_d3df)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                Text(L.s(R.string.msg_required_2d1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    JournalTextButton(onClick = dismiss, enabled = !saving) { Text(L.s(R.string.msg_cancel_77df)) }
                    JournalPrimaryButton(enabled = title.isNotBlank() && composer.isNotBlank() && !saving, onClick = {
                        saving = true
                        save(Piece(piece?.id ?: 0, title, composer, difficulty, status, notes, piece?.catalogWorkId, piece?.createdAt ?: 0, instrument.trim(), genre.trim(), era.trim())) { success ->
                            saving = false
                            if (success) dismiss()
                        }
                    }) { Text(L.s(R.string.msg_save_piece_bfeb)) }
                }
            }
        }
    }
}
