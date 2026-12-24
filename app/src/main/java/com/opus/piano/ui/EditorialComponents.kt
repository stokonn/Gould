package com.opus.piano.ui

import com.opus.piano.i18n.L
import com.opus.piano.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.opus.piano.data.compactPracticeTime

/** Delay prevents flashing a placeholder for immediately available local content. No animation. */
@Composable internal fun EditorialSkeleton() {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(180); visible = true }
    if (visible) Column(Modifier.fillMaxWidth().semantics { contentDescription = L.s(R.string.msg_loading_saved_content_47e0) }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(.55f, 1f, .8f).forEach { fraction ->
            Spacer(Modifier.fillMaxWidth(fraction).height(22.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = .07f), MaterialTheme.shapes.small))
        }
    }
}

/** Editorial serif section title with an optional "See all" affordance (Stage 7A). */
@Composable internal fun EditorialSectionHeader(title: String, subtitle: String = "", actionLabel: String? = null, action: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (actionLabel != null) JournalTextButton(onClick = action, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
            Text(actionLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Outlined.ChevronRight, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

/** Local/Online availability pill. Truthful labels only: "Local" means the content is on this device. */
@Composable internal fun AvailabilityPill(online: Boolean, modifier: Modifier = Modifier) {
    val tint = MaterialTheme.colorScheme.primary
    Surface(modifier = modifier, shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface, contentColor = tint) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(if (online) Icons.Outlined.Language else Icons.Outlined.PhoneAndroid, null, Modifier.size(13.dp), tint = tint)
            Text(L.s(if (online) R.string.stage7a_online else R.string.stage7a_local), style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
        }
    }
}

/** One search field style for editorial destinations, following the active card tokens. */
@Composable internal fun EditorialSearchField(query: String, change: (String) -> Unit, modifier: Modifier = Modifier, onSearch: (() -> Unit)? = null) {
    val tokens = journalCardTokens()
    val placeholder = L.s(R.string.stage7a_search_placeholder)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = tokens.shape,
        color = tokens.fill,
        border = tokens.border,
        tonalElevation = 0.dp,
        shadowElevation = tokens.shadowElevation,
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Outlined.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                androidx.compose.foundation.text.BasicTextField(
                    value = query,
                    onValueChange = change,
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = placeholder },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        imeAction = if (onSearch != null) androidx.compose.ui.text.input.ImeAction.Search else androidx.compose.ui.text.input.ImeAction.Default,
                    ),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { onSearch?.invoke() }),
                )
            }
        }
    }
}

/** Shared Library/Discover metadata card; stacks for narrow screens and large type. */
@Composable internal fun EditorialMetadata(cells:List<Pair<String,String>>) {
    if(cells.isEmpty())return
    JournalCardSurface {
        BoxWithConstraints {
            val stacked=maxWidth<340.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale>1.15f
            @Composable fun Cell(value:String,label:String,modifier:Modifier) {
                Column(modifier.padding(horizontal=12.dp,vertical=JournalSpace.small),verticalArrangement=Arrangement.spacedBy(JournalSpace.tiny)) {
                    Text(label,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value,style=MaterialTheme.typography.bodyMedium)
                }
            }
            if(stacked)Column(Modifier.fillMaxWidth()) {
                cells.forEachIndexed {index,(value,label)->
                    if(index>0)HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                    Cell(value,label,Modifier.fillMaxWidth())
                }
            } else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                cells.forEachIndexed {index,(value,label)->
                    if(index>0)VerticalDivider(Modifier.padding(vertical=10.dp),color=MaterialTheme.colorScheme.outlineVariant)
                    Cell(value,label,Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable internal fun EditorialDisclosure(title:String,expanded:Boolean,toggle:()->Unit) {
    JournalCardSurface(onClick=toggle,
        modifier=Modifier.fillMaxWidth().semantics {stateDescription=L.s(if(expanded)R.string.discover_expanded else R.string.discover_collapsed)}) {
        Row(Modifier.padding(12.dp).heightIn(min=24.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(title,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
            Icon(if(expanded)Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,null)
        }
    }
}
