package com.opus.piano.ui

import com.opus.piano.appContainer

import com.opus.piano.i18n.L
import com.opus.piano.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.opus.piano.data.*
import com.opus.piano.data.catalogue.DiscoverRepository
import com.opus.piano.data.catalogue.practiceMovements

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun RepertoireScreen(state: LibraryState, catalog: CatalogSnapshot, model: OpusViewModel, detail: (Long) -> Unit, cataloguePage:(String)->Unit, catalogueRepository: DiscoverRepository? = null, composerPage: ((String)->Unit)? = null, profile: ProfileViewModel? = null, openBachWork: (String) -> Unit = {}, openFavoriteComposers: (() -> Unit)? = null) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val appearance=LocalAppearance.current
    val store=(androidx.compose.ui.platform.LocalContext.current.appContainer).appearance
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editor by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Piece?>(null) }
    val sort=appearance.sort
    // One filter value, kept across rotation/dialogs; sorting stays the persisted preference.
    var stageFilter by rememberSaveable { mutableStateOf<String?>(null) }
    // The Catalogue tab owns a separate selection: its period/composer/type choices never mix
    // with the Repertoire sort/practice stage, and survive switching between the two tabs.
    val catalogueSelection = rememberSaveable(saver = CatalogueFilterSelectionSaver) { CatalogueFilterSelection() }
    val works = remember(catalog.works) { catalog.works.associateBy { it.id } }
    // Favorite composers are the same persisted favorites used by the catalogue and the profile;
    // portraits and names resolve against the bundled catalogue by canonical artist id.
    val favoritesState = profile?.favoriteComposers?.collectAsStateWithLifecycle(emptyList())
    val favoriteComposers = favoritesState?.value.orEmpty()
    val app = androidx.compose.ui.platform.LocalContext.current.appContainer
    val catalogueFilters by produceState(com.opus.piano.data.catalogue.DiscoverFilters()) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { app.discover.filters() }.getOrDefault(com.opus.piano.data.catalogue.DiscoverFilters())
        }
    }
    val catalogueArtists = catalogueFilters.artists
    // Saved pieces link to their catalogue work through the identity evidence; that id resolves
    // the piece's own artwork without ever falling back to the composer's portrait.
    val linkedWorkIds by produceState(emptyMap<Long,String>(), state.pieces.map { it.id }) {
        value = if (state.pieces.isEmpty()) emptyMap() else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { app.catalogueRepertoire.catalogueWorkIds(state.pieces.map { it.id }) }.getOrDefault(emptyMap())
        }
    }
    // Curated works (Bach, Chopin, and any later composer sharing the same asset schema) are
    // Repertoire entries too. Their row is the canonical Work: state and practice time are
    // derived from its movements, and opening it goes to the one Work detail screen used by the
    // composer profile — never a second, parallel detail.
    val catalogues = rememberComposerCatalogues()
    val movementProgress by app.movements.allProgress().collectAsStateWithLifecycle(emptyList())
    val workTotals by app.movements.workPracticeTotals().collectAsStateWithLifecycle(emptyList())
    val workTotalsById = remember(workTotals) { workTotals.associateBy { it.workId } }
    val curatedWorksByPiece = remember(state.pieces, catalogues) {
        state.pieces.mapNotNull { piece -> catalogues?.work(piece.catalogWorkId.orEmpty())?.let { piece.id to it } }.toMap()
    }
    val statusesByWork = remember(movementProgress) { movementProgress.groupBy { it.workId } }
    val curatedWorkStages = remember(curatedWorksByPiece, statusesByWork) {
        curatedWorksByPiece.mapValues { (_, work) ->
            val units = work.practiceMovements
            val states = statusesByWork[work.id].orEmpty()
                .filter { row -> units.any { it.id == row.movementId } }.map { it.status }
            com.opus.piano.data.catalogue.overallWorkState(units.size, states)
        }
    }
    val lastPractice = state.summary.lastPractice
    val practiceTotals = state.summary.practiceTotals
    // Work entries take their practice recency from their movement sessions, so
    // "Recently practiced" orders them like every other repertoire entry.
    val effectiveLastPractice = remember(lastPractice, curatedWorksByPiece, workTotalsById) {
        lastPractice + curatedWorksByPiece.entries.mapNotNull { (pieceId, work) ->
            workTotalsById[work.id]?.lastCompletedAt?.let { pieceId to it }
        }.toMap()
    }
    val pieces = remember(state.pieces, sort, effectiveLastPractice, stageFilter, curatedWorkStages) {
        PracticeInsights.sorted(state.pieces, sort, effectiveLastPractice)
            .filter { piece ->
                val stage = curatedWorkStages[piece.id] ?: piece.status
                stageFilter == null || stage.name == stageFilter
            }
    }
    Column(Modifier.fillMaxSize()) {
        LibraryHeader(showActions=true) {
            // Repertoire actions are icon-only: the favorite-composers star on the left and the
            // Filter & Sort funnel at the rightmost position. Catalogue keeps its own filter.
            if(selectedTab==0) {
                openFavoriteComposers?.let { openFavorites ->
                    IconButton(onClick=openFavorites, modifier=Modifier.testTag("library-favorite-composers")) {
                        Icon(Icons.Outlined.StarBorder,L.s(R.string.ui010_favorite_composers),tint=MaterialTheme.colorScheme.primary)
                    }
                }
                LibraryFilterSort(
                    sort=sort,
                    stage=stageFilter,
                    onSort={option->store.edit {it.copy(sort=option)}},
                    onStage={stageFilter=it},
                )
            } else CatalogueFilterButton(catalogueFilters, catalogueSelection)
        }
        PrimaryTabRow(selectedTabIndex=selectedTab,modifier=Modifier.fillMaxWidth(),
            containerColor=MaterialTheme.colorScheme.background,contentColor=MaterialTheme.colorScheme.primary) {
            listOf(L.s(R.string.ui101_my_repertoire),L.s(R.string.msg_catalogue_5a24)).forEachIndexed { index,label ->
                Tab(selectedTab==index,onClick={selectedTab=index},modifier=Modifier.heightIn(min=64.dp),
                    text={Text(label,textAlign=androidx.compose.ui.text.style.TextAlign.Center,maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,modifier=Modifier.fillMaxWidth())})
            }
        }
        if(selectedTab==1) DiscoverScreen({cataloguePage(it)},{detail(it)},{cataloguePage(it)},state,repository=catalogueRepository,embedded=true,modifier=Modifier.weight(1f),composerPage=composerPage,
            embeddedSelection=catalogueSelection, embeddedFilters=catalogueFilters, openCuratedWork=openBachWork)
        else LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        // Original Repertoire composer section: canonical catalogue artists in saved favourite
        // order, always placed above the works list. It is independent of the star gallery, which
        // is a separate favourite-only view; this row keeps its own empty guard and navigation.
        if (composerPage != null && profile != null) item(key = "favorite-composers") {
            CatalogueFavoriteComposerRow(catalogueArtists, favoriteComposers, composerPage,
                modifier = Modifier.testTag("repertoire-composer-section")) { id, selected -> profile.favoriteComposer(id, selected) }
        }
        if (state.loading) item { EditorialSkeleton() }
        if (!state.loading && pieces.isEmpty()) item {
            Panel {
                if (state.pieces.isEmpty()) {
                    Icon(Icons.Outlined.LibraryMusic,null,tint=MaterialTheme.colorScheme.primary)
                    SectionTitle(L.s(R.string.library_repertoire_empty_title))
                    Text(L.s(R.string.library_repertoire_empty_body),color=MaterialTheme.colorScheme.onSurfaceVariant)
                    JournalPrimaryButton(onClick={selectedTab=1}){Text(L.s(R.string.library_browse_catalogue))}
                } else {
                    // A filtered-out repertoire is not an empty repertoire; say so and keep the
                    // filter control (not a "browse catalogue" call) as the way back.
                    SectionTitle(L.s(R.string.library_repertoire_empty_title))
                    Text(L.s(R.string.library_filter_empty),color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(pieces, key = { it.id }) { piece ->
            // A curated work is one Repertoire entry: the canonical Work, its own artwork, its
            // movement-derived state and its movement practice time.
            val work = curatedWorksByPiece[piece.id]
            val workCatalogue = work?.let { catalogues?.catalogueOfWork(it.id) }
            val stageStatus = work?.let { curatedWorkStages[piece.id] } ?: piece.status
            val rowTitle = work?.title ?: piece.title
            val rowComposer = workCatalogue?.composer?.name ?: piece.composer
            val rowTotal = work?.let { workTotalsById[it.id]?.total } ?: practiceTotals[piece.id]
            JournalCardSurface(modifier = Modifier.animateItem().then(if (work != null) Modifier.testTag("repertoire-work") else Modifier), onClick = { if (work != null) openBachWork(work.id) else detail(piece.id) }) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = if(appearance.density=="Compact") 8.dp else 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        // A saved composition shows its own licensed artwork (resolved by the work's
                        // catalogue id) or the neutral music placeholder — never the composer's portrait.
                        CompositionArtwork(work?.artworkWorkId ?: linkedWorkIds[piece.id] ?: piece.catalogWorkId,
                            null,
                            Modifier.size(width=44.dp,height=54.dp),fallbackToComposer=false,description=rowTitle)
                        PieceRowContent(rowTitle,rowComposer,
                            (work?.catalogLabel ?: works[piece.catalogWorkId]?.catalogLabel)?.takeIf { it.isNotBlank() && !catalogText(rowTitle).contains(catalogText(it)) }.orEmpty(),
                            Modifier.weight(1f),
                            composerId=workCatalogue?.composer?.id ?: works[linkedWorkIds[piece.id] ?: piece.catalogWorkId]?.composerId,
                            openComposer=composerPage)
                        Box {
                            var expanded by remember { mutableStateOf(false) }
                            IconButton(onClick = { expanded = true }) { Icon(Icons.Outlined.MoreVert, L.s(R.string.msg_actions_for_piece_title_311c, rowTitle)) }
                            DropdownMenu(expanded, { expanded = false }) {
                                // A canonical work entry is not renamed: its identity is the catalogue Work.
                                if (work == null) DropdownMenuItem(text = { Text(L.s(R.string.msg_edit_5301)) }, onClick = { expanded = false; editingId = piece.id; editor = true })
                                DropdownMenuItem(text = { Text(L.s(R.string.msg_delete_f6fd)) }, onClick = { expanded = false; deleting = piece })
                            }
                        }
                    }
                    // Progress is a named stage out of four, not an unexplained percentage bar.
                    val stage = learningStage(stageStatus)
                    val stages = LearningStatus.entries.size
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            L.s(R.string.library_stage_progress, stage, stages, L.fixed(stageStatus.label)),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        rowTotal?.let {
                            Text(L.quantity(R.plurals.minutes_count, it / 60000), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().semantics {
                            contentDescription = L.s(R.string.library_stage_progress, stage, stages, L.fixed(stageStatus.label))
                        },
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        repeat(stages) { index ->
                            Box(
                                Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(
                                    if (index < stage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = .15f),
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
    }
    if (editor) PieceEditor(state.pieces.firstOrNull { it.id == editingId }, { editor = false }, model::save)
    deleting?.let { p -> AlertDialog(onDismissRequest = { deleting = null }, title = { Text(L.s(R.string.msg_delete_piece_1c9a)) }, text = { Text(L.s(R.string.msg_remove_p_title_your_completed_practice_histo_32b9, (p.title))) }, confirmButton = { JournalTextButton(onClick = { model.delete(p); deleting = null }) { Text(L.s(R.string.msg_delete_f6fd)) } }, dismissButton = { JournalTextButton(onClick = { deleting = null }) { Text(L.s(R.string.msg_keep_piece_c264)) } }) }
}

/**
 * The single Filter & Sort affordance of the Library header, in the established upper-right slot.
 * Sort keeps the four persisted preferences; the filter narrows the saved repertoire by its
 * practice stage. Both sections stay in one menu so the header never grows a second control.
 */
@Composable internal fun LibraryFilterSort(
    sort: String,
    stage: String?,
    onSort: (String) -> Unit,
    onStage: (String?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick={open=true},modifier=Modifier.testTag("library-filter-sort")) {
            Icon(Icons.Outlined.FilterAlt,L.s(R.string.library_filter_sort),tint=MaterialTheme.colorScheme.primary)
        }
        DropdownMenu(open,{open=false}) {
            Text(L.s(R.string.msg_sort_adc4),style=MaterialTheme.typography.labelSmall,
                color=MaterialTheme.colorScheme.primary,
                modifier=Modifier.padding(start=12.dp,top=6.dp,bottom=2.dp))
            listOf("Alphabetical","Composer","Recently added","Recently practiced").forEach { option ->
                DropdownMenuItem(text={Text(L.fixed(option))},onClick={onSort(option);open=false},
                    leadingIcon={if(sort==option) Icon(Icons.Outlined.Check,null)})
            }
            HorizontalDivider(Modifier.padding(vertical=4.dp))
            Text(L.s(R.string.library_filter_stage),style=MaterialTheme.typography.labelSmall,
                color=MaterialTheme.colorScheme.primary,
                modifier=Modifier.padding(start=12.dp,top=6.dp,bottom=2.dp))
            DropdownMenuItem(text={Text(L.s(R.string.library_filter_all))},onClick={onStage(null);open=false},
                leadingIcon={if(stage==null) Icon(Icons.Outlined.Check,null)})
            LearningStatus.entries.forEach { status ->
                DropdownMenuItem(text={Text(L.fixed(status.label))},onClick={onStage(status.name);open=false},
                    leadingIcon={if(stage==status.name) Icon(Icons.Outlined.Check,null)})
            }
        }
    }
}

@Composable internal fun LibraryHeader(showActions:Boolean,actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal=20.dp).padding(top=12.dp,bottom=4.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(JournalSpace.small)) {
        Text(L.s(R.string.stage7a_library_title),style=MaterialTheme.typography.headlineLarge,
            modifier=Modifier.weight(1f).semantics { heading() })
        if(showActions) actions()
    }
}
