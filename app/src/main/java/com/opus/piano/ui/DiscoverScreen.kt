package com.opus.piano.ui

import com.opus.piano.appContainer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opus.piano.R
import com.opus.piano.i18n.L
import com.opus.piano.data.catalogue.*
import com.opus.piano.data.catalogue.providers.SourceState
import kotlinx.coroutines.*

/** Catalogue sort is display ordering of the rows already loaded; paging order is unchanged. */
internal fun catalogueDisplayOrder(rows:List<CatalogueEntity>,descending:Boolean):List<CatalogueEntity> =
    rows.sortedWith(
        if(descending) compareByDescending<CatalogueEntity>{SearchText.normalize(it.title)}.thenBy {it.id}
        else compareBy<CatalogueEntity>({SearchText.normalize(it.title)},{it.id})
    )

internal fun artistWorkProjection(rows:List<CatalogueEntity>,workTypes:Map<String,String>,selectedType:String,descending:Boolean):List<CatalogueEntity> =
    rows.filter {selectedType=="All" || workTypes[it.id]==selectedType}.sortedWith(
        if(descending) compareByDescending<CatalogueEntity>{SearchText.normalize(it.title)}.thenBy {it.id}
        else compareBy<CatalogueEntity>({SearchText.normalize(it.title)},{it.id})
    )

/** Nav-entry memory only. Queries survive detail/Back and recreation, never process storage. */
internal class DiscoverSearchSession:androidx.lifecycle.ViewModel() {
    var query by mutableStateOf("")
}
private sealed interface DiscoverSearchUpdate {
    data class Landing(val page:CatalogueSearchPage):DiscoverSearchUpdate
    data class Results(val search:DiscoverSearch):DiscoverSearchUpdate
}
@Composable internal fun DiscoverScreen(open:(String)->Unit,openPiece:(Long)->Unit,openCatalogWork:(String)->Unit,library:LibraryState,repository:DiscoverRepository?=null,embedded:Boolean=false,modifier:Modifier=Modifier,
    /** Opens a catalogue composer profile by canonical id from a composition row's name. */
    composerPage:((String)->Unit)?=null,
    /** Library Catalogue tab: the header owns this selection so it stays independent of the
     *  Repertoire filter and survives switching tabs. Standalone Discover keeps its own copy. */
    embeddedSelection:CatalogueFilterSelection?=null,
    /** Filter values already loaded by the hosting Library header, when it supplies them. */
    embeddedFilters:DiscoverFilters?=null,
    /** Curated works stay on the shared CatalogueWorkScreen; generic works use DiscoverDetailScreen. */
    openCuratedWork:((String)->Unit)=openCatalogWork) {
    val app=LocalContext.current.appContainer
    val discover=repository ?: app.discover
    val catalogueLookup=rememberComposerCatalogues()
    val openEntity:(CatalogueEntity)->Unit={entity->
        if(entity.kind in setOf("work","arrangement") && catalogueLookup?.work(entity.id)!=null) openCuratedWork(entity.id)
        else open(entity.id)
    }
    // Raw catalogue queries are transient; exclude them from persisted saved state.
    val session:DiscoverSearchSession=androidx.lifecycle.viewmodel.compose.viewModel()
    val query=session.query
    var active by rememberSaveable {mutableStateOf(false)}
    // Settings consent enables debounced provider search. The transient query is never saved
    // across process death; screen restoration without a query cannot make a request.
    val catalogOnline by app.catalogOnline.enabled.collectAsState()
    // Stage 7A round 3: Discover header privacy popover state (browser site-info style).
    var privacyInfo by remember {mutableStateOf(false)}
    var category by rememberSaveable {mutableStateOf("all")}
    // The curated default order is the initial mode; explicit title sorting remains available and
    // the chosen mode survives navigation.
    var sortMode by rememberSaveable {mutableStateOf("curated")}
    // Multi-select filters; selections survive detail navigation and recreation.
    val ownedSelection = rememberSaveable(saver = CatalogueFilterSelectionSaver) { CatalogueFilterSelection() }
    val selection = embeddedSelection ?: ownedSelection
    val selectedArtists = selection.artists
    val selectedPeriods = selection.periods
    val selectedTypes = selection.types
    var availableFilters by remember {mutableStateOf(DiscoverFilters())}
    // A selected catalogue filter is a query in its own right (exactly what the standalone
    // header's filter does); clearing every filter returns to the unfiltered landing list.
    val effectiveActive = active || selection.isActive
    val filters = embeddedFilters ?: availableFilters
    var supportError by remember {mutableStateOf(false)}
    var supportRetry by remember {mutableIntStateOf(0)}
    var paging by remember {mutableStateOf(false)}
    var pageJob by remember {mutableStateOf<Job?>(null)}
    var searchEpoch by remember {mutableLongStateOf(0L)}
    val searchLifecycle=remember {DiscoverSearchLifecycle()}
    var limitReached by remember {mutableStateOf(false)}
    val filter=SearchFilter(category,artistIds=selectedArtists.toSet(),periods=selectedPeriods.toSet(),workTypes=selectedTypes.toSet())
    var rows by remember {mutableStateOf(emptyList<CatalogueEntity>())}
    var recent by remember {mutableStateOf(emptyList<CatalogueEntity>())}
    var workTypes by remember {mutableStateOf(emptyMap<String,String>())}
    var rowInfo by remember {mutableStateOf(emptyMap<String,CatalogueRowInfo>())}
    var recentTypes by remember {mutableStateOf(emptyMap<String,String>())}
    var sources by remember {mutableStateOf(emptyList<SearchSource>())}
    var candidates by remember {mutableStateOf(emptyList<CatalogueCandidate>())}
    var cursor by remember {mutableStateOf<String?>(null)}
    var loading by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf(false)}
    var revision by remember {mutableIntStateOf(0)}
    // Autocomplete is local-only, bounded and debounced. Obsolete queries are cancelled by the
    // LaunchedEffect key, so a late database result can never replace newer suggestions.
    var searchFocused by remember {mutableStateOf(false)}
    var suggestionsVisible by remember {mutableStateOf(false)}
    var suggestions by remember {mutableStateOf(emptyList<CatalogueEntity>())}
        var suggestionLoading by remember {mutableStateOf(false) }
    // A catalogue that cannot be opened must not look like a query with no matches.
    var suggestionsFailed by remember {mutableStateOf(false) }
    var catalogueFailed by remember {mutableStateOf(false) }
    var suggestionQuery by remember {mutableStateOf("")}
    val focusManager = LocalFocusManager.current
    var renderStartedAt by remember {mutableLongStateOf(0L)}
    var renderReported by remember {mutableStateOf(false)}
    var performanceSessionId by remember {mutableStateOf("startup")}
    var categorySwitchStartedAt by remember {mutableLongStateOf(0L)}
    val scope=rememberCoroutineScope()
    val language=LocalConfiguration.current.locales[0].language.let {if(it=="cs")"cs" else "en"}
    val searchKey=listOf(query,category,filter.bindingKey(),effectiveActive.toString(),catalogOnline.toString(),revision.toString(),language)
    val currentSearchKey by rememberUpdatedState(searchKey)
    val recentTitleStyle=MaterialTheme.typography.titleSmall
    val recentTitleMeasurer=androidx.compose.ui.text.rememberTextMeasurer()
    val recentTitleHeight=with(androidx.compose.ui.platform.LocalDensity.current) {
        val width=130.dp.roundToPx()
        recent.maxOfOrNull { entity ->
            recentTitleMeasurer.measure(shownTitle(entity.kind,entity.title),recentTitleStyle,
                constraints=androidx.compose.ui.unit.Constraints(maxWidth=width),maxLines=2,overflow=TextOverflow.Ellipsis).size.height
        }?.toDp() ?: 0.dp
    }
    LaunchedEffect(query,category,filter.bindingKey(),effectiveActive,catalogOnline,revision,language) {
        val sessionId=java.util.UUID.randomUUID().toString()
        val requestKey=searchKey
        val performanceContext=com.opus.piano.data.catalogue.CataloguePerformance.Context(sessionId,"local",category)
        searchLifecycle.run(
            onStart={request->
                performanceSessionId=sessionId
                renderStartedAt=com.opus.piano.data.catalogue.CataloguePerformance.start()
                renderReported=false
                pageJob?.cancel();searchEpoch=request;paging=false;limitReached=false;sources=emptyList();candidates=emptyList()
                error=false;catalogueFailed=false;loading=true;rows=emptyList();workTypes=emptyMap();rowInfo=emptyMap()
            },
            execute={emit->
                if(!effectiveActive)emit(DiscoverSearchUpdate.Landing(discover.landing(sessionId)))
                else discover.automaticSearch(query,filter,language,catalogOnline,sessionId).collect {result->
                    emit(DiscoverSearchUpdate.Results(result))
                }
            },
            onResult={_,update->if(currentSearchKey==requestKey)when(update) {
                is DiscoverSearchUpdate.Landing->{rows=update.page.items;workTypes=update.page.workTypes;rowInfo=update.page.rowInfo;cursor=null;sources=emptyList()}
                is DiscoverSearchUpdate.Results->{val result=update.search
                    rows=(rows+result.page.items).distinctBy {it.id}.take(500)
                    workTypes=workTypes+result.page.workTypes;rowInfo=rowInfo+result.page.rowInfo;cursor=result.continuation;sources=result.sources
                    candidates=result.candidates;limitReached=result.limitReached
                }
            }},
            onFailure={_,failure->if(currentSearchKey==requestKey){
                error=true
                // The local store reports an unusable catalogue as IllegalStateException and a
                // rejected request as IllegalArgumentException; only the former is a catalogue fault.
                catalogueFailed=failure is IllegalStateException
            }},
            onFinish={_->if(currentSearchKey==requestKey) {
                loading=false
                com.opus.piano.data.catalogue.CataloguePerformance.event(
                    "discover_search_completed","outcome=${if(error)"error" else if(rows.isEmpty())"empty" else "results"} result_count=${rows.size}",performanceContext
                )
            }}
        )
    }
    LaunchedEffect(query,searchFocused) {
        val requested=query.trim()
        if(!searchFocused || requested.length<2) {
            suggestions=emptyList();suggestionLoading=false;suggestionsFailed=false;suggestionQuery=requested;suggestionsVisible=false
            return@LaunchedEffect
        }
        suggestionQuery=requested;suggestionLoading=true;suggestionsFailed=false;suggestionsVisible=true
        delay(180)
        var failed=false
        // The repository caps this at three; the full catalogue stays reachable through search.
        val found=try {discover.suggestions(requested)} catch(e:CancellationException){throw e} catch(_:Exception){failed=true;emptyList()}
        if(query.trim()==requested) {
            suggestions=found;suggestionLoading=false;suggestionsFailed=failed;suggestionsVisible=true
        }
    }
    LaunchedEffect(searchFocused) {
        if(!searchFocused && suggestionsVisible) {
            // Short grace period so tapping a suggestion wins over the focus-loss handler.
            delay(250)
            if(!searchFocused) suggestionsVisible=false
        }
    }
    LaunchedEffect(discover,supportRetry) {
        val context=com.opus.piano.data.catalogue.CataloguePerformance.Context(performanceSessionId,"support",category)
        supportError=false
        try {
            if(embeddedFilters==null) availableFilters=discover.filters(context)
            val opened=com.opus.piano.data.catalogue.CataloguePerformance.measureSuspend("discover_history_load",context=context) {
                withContext(Dispatchers.IO){app.discoverHistory.entries().mapNotNull {id->(discover.detail(id) as? CatalogueAccess.Available)?.value}}
            }
            com.opus.piano.data.catalogue.CataloguePerformance.event("discover_history_results","outcome=ok result_count=${opened.size}",context)
            recent=opened.map {it.entity};recentTypes=opened.mapNotNull {detail->detail.workType?.let {detail.entity.id to it}}.toMap()
        } catch(e:CancellationException){throw e} catch(_:Exception){supportError=true}
    }
    LaunchedEffect(rows,loading,error,active,performanceSessionId,category) {
        if(renderStartedAt!=0L && !renderReported && (rows.isNotEmpty() || !loading)) {
            withFrameNanos { }
            val context=com.opus.piano.data.catalogue.CataloguePerformance.Context(
                performanceSessionId,if(sources.isEmpty())"local" else "local_online",category
            )
            com.opus.piano.data.catalogue.CataloguePerformance.finish(
                if(embedded)"library_catalogue_result_frame" else "discover_result_frame",
                renderStartedAt,"outcome=${if(error)"error" else if(rows.isEmpty())"empty" else "results"} result_count=${rows.size}",context
            )
            renderReported=true
            if(categorySwitchStartedAt!=0L) {
                com.opus.piano.data.catalogue.CataloguePerformance.finish(
                    "catalogue_category_switch_first_frame",categorySwitchStartedAt,
                    "outcome=${if(error)"error" else if(rows.isEmpty())"empty" else "results"} result_count=${rows.size}",context
                )
                categorySwitchStartedAt=0L
            }
        }
    }
    // "Available offline" shows only genuinely local content: the user's catalogue-linked
    // repertoire plus locally cached catalogue works. Stage 5 bundles ship no management UI yet,
    // so no bundle entries are shown (plan C6).
    val catalogSnapshot by app.catalogRepository.snapshot.collectAsState(com.opus.piano.data.CatalogSnapshot(emptyList(),emptyList()))
    val offlineRows=remember(library.pieces,catalogSnapshot) {
        val worksById=catalogSnapshot.works.associateBy {it.id}
        val composersById=catalogSnapshot.composers.associateBy {it.id}
        val linked=library.pieces.filter {it.catalogWorkId!=null && worksById.containsKey(it.catalogWorkId)}.distinctBy {it.catalogWorkId}.take(4)
        val linkedIds=linked.mapNotNull {it.catalogWorkId}.toSet()
        val cached=catalogSnapshot.works.filter {(it.popular||it.recommended) && it.id !in linkedIds}.take(maxOf(0,4-linked.size))
        linked.map {piece->OfflineRow(worksById[piece.catalogWorkId]?.title ?: piece.title,piece.composer,
            worksById[piece.catalogWorkId]?.catalogLabel.orEmpty(),piece.id,piece.catalogWorkId ?: "",composersById[worksById[piece.catalogWorkId]?.composerId])}+
            cached.map {work->OfflineRow(work.title,composersById[work.composerId]?.name.orEmpty(),work.catalogLabel,null,work.id,composersById[work.composerId])}
    }
    Column(modifier.fillMaxSize()) {
      Column(Modifier.fillMaxWidth().padding(horizontal=if(embedded)12.dp else 20.dp, vertical=if(embedded)8.dp else 12.dp),verticalArrangement=Arrangement.spacedBy(if(embedded)8.dp else 12.dp)) {
        if(!embedded) {
            // Stage 7A round 3 (owner): header row with the privacy affordance in the
            // upper-right, browser site-information style. The persistent privacy card
            // below the search field is removed; the same truthful disclosure opens as a
            // compact anchored popover that dismisses on outside tap or Back.
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(JournalSpace.small)) {
                Column(Modifier.weight(1f).padding(top=JournalSpace.tiny),verticalArrangement=Arrangement.spacedBy(JournalSpace.tiny)) {
                    Text(L.s(R.string.discover),style=MaterialTheme.typography.headlineLarge,modifier=Modifier.semantics {heading()})
                    Text(L.s(R.string.discover_explore),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // Unified Filter & Sort control lives at the very top, in the upper-right corner,
                // alongside the catalogue header (privacy affordance stays at the far right).
                CatalogueFilterRow(
                    periods=filters.periods,
                    selectedPeriods=selectedPeriods,
                    artists=filters.artists,
                    artistGroups=filters.artistGroups,
                    selectedArtists=selectedArtists,
                    types=filters.workTypes,
                    selectedTypes=selectedTypes,
                    sortMode=sortMode,
                    onSort={sortMode=it},
                    onPeriods={selection.periods=it},
                    onArtists={selection.artists=it},
                    onTypes={selection.types=it}
                ){searchEpoch=searchLifecycle.invalidate();active=true}
                Box {
                    IconButton(onClick={privacyInfo=true},modifier=Modifier.semantics {contentDescription=L.s(R.string.stage7a_privacy_info)}) {
                        Icon(Icons.Outlined.Lock,L.s(R.string.stage7a_privacy_info),tint=MaterialTheme.colorScheme.primary)
                    }
                    DropdownMenu(expanded=privacyInfo,onDismissRequest={privacyInfo=false}) {
                        DropdownMenuItem(text={Text(L.s(R.string.stage7a_privacy_notice),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)},
                            onClick={privacyInfo=false},leadingIcon={Icon(Icons.Outlined.Lock,null,tint=MaterialTheme.colorScheme.primary)})
                    }
                }
            }
        }
        EditorialSearchField(query,{searchEpoch=searchLifecycle.invalidate();session.query=it;active=true},
            modifier=Modifier.onFocusChanged { state -> searchFocused=state.isFocused },
            onSearch={suggestionsVisible=false;searchFocused=false;focusManager.clearFocus()})
        // Option A: a compact, local-only suggestion panel directly below the search field.
        if(suggestionsVisible && query.trim().length>=2) {
            SearchSuggestions(suggestions,suggestionLoading,suggestionsFailed){entity->
                suggestionsVisible=false;searchFocused=false;focusManager.clearFocus()
                searchEpoch=searchLifecycle.invalidate()
                session.query=entity.title
                active=true
                openEntity(entity)
            }
        }
        if(effectiveActive && !catalogOnline) {
            Text(L.s(R.string.stage7a_online_off_hint),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // Primary navigation: All / Works / Artists are three separate categories in one
        // horizontal row of equal segments. They are never a dropdown and never stacked, and the
        // equal segments stay visible and usable at narrow widths and large font scales.
        Row(Modifier.fillMaxWidth().selectableGroup().testTag("catalogue-primary-categories"),
            horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            listOf("all","works","artists").forEach { key ->
                val chosen=category==key
                Surface(
                    onClick={
                        if(category!=key)categorySwitchStartedAt=com.opus.piano.data.catalogue.CataloguePerformance.start()
                        searchEpoch=searchLifecycle.invalidate();category=key
                        if(key=="all" && query.isBlank()){selection.clear();active=false}
                        else active=true
                    },
                    modifier=Modifier.weight(1f).heightIn(min=44.dp)
                        .semantics { selected=chosen; role=Role.Tab },
                    shape=MaterialTheme.shapes.small,
                    color=if(chosen)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    border=BorderStroke(1.dp,if(chosen)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Box(Modifier.fillMaxWidth().padding(horizontal=4.dp,vertical=12.dp),contentAlignment=Alignment.Center) {
                        Text(categoryLabel(key),style=MaterialTheme.typography.labelLarge,
                            color=if(chosen)MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            textAlign=androidx.compose.ui.text.style.TextAlign.Center,maxLines=1,
                            overflow=TextOverflow.Ellipsis)
                    }
                }
            }
        }
      }
      LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(horizontal=if(embedded)12.dp else 20.dp,vertical=if(embedded)8.dp else 12.dp),verticalArrangement=Arrangement.spacedBy(if(embedded)8.dp else 12.dp)) {
        if(loading && rows.isEmpty())item {LinearProgressIndicator(Modifier.fillMaxWidth())}
        if(error)item {
            Text(L.s(if(catalogueFailed)R.string.discover_catalogue_unavailable else R.string.discover_error))
            TextButton({searchEpoch=searchLifecycle.invalidate();revision++}){Text(L.s(R.string.discover_retry))}
        }
        if(supportError)item {Text(L.s(R.string.discover_support_unavailable));TextButton({supportRetry++}){Text(L.s(R.string.discover_retry))}}
        val sourceFailure=sources.any {it.state !in setOf(SourceState.FRESH,SourceState.CACHED) || it.refreshState!=null}
        // Stage 7A (owner): never claim "no local content" on the landing screen while the
        // "Available offline" rows below show real local results — only a search with no
        // matches shows this.
        // Never claim "no matches" when the search itself failed: an unavailable catalogue,
        // provider or support read is reported above as an error with a retry instead.
        if(effectiveActive && rows.isEmpty() && !loading && !error && !supportError)item {Text(L.s(R.string.discover_empty))}
        // Curated mode keeps the query layer's order (curated composers, then relevance/title);
        // the title modes re-sort only the rows already loaded.
        val displayed=if(sortMode=="curated") rows else catalogueDisplayOrder(rows,sortMode=="za")
        items(displayed,key={it.id}) {entity->CatalogueRow(entity,workTypes[entity.id],rowInfo[entity.id],openComposer=composerPage){openEntity(entity)}}
        if(effectiveActive && catalogOnline && query.trim().length>=2) {
            if(loading)item {LinearProgressIndicator(Modifier.fillMaxWidth())}
            if(sourceFailure)item {
                val unavailableConnection=sources.any {it.error=="network_policy"}
                Text(L.s(if(unavailableConnection)R.string.discover_connection_unavailable else R.string.discover_source_warning),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(enabled=!loading,onClick={revision++}){Text(L.s(R.string.discover_retry))}
            }
            if(!loading && !sourceFailure && rows.isEmpty())item {Text(L.s(R.string.discover_no_additional_results),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        }
        val unresolved=candidates.filterNot {candidate->rows.any {it.id==candidate.id}}
        if(unresolved.isNotEmpty())item {EditorialSectionHeader(L.s(R.string.discover_results_to_check),L.s(R.string.discover_candidate))}
        items(unresolved,key={"candidate:"+it.id}) {candidate->
            CatalogueRow(CatalogueEntity(id=candidate.id,kind=candidate.kindHint,title=candidate.title,status="quarantined")){openEntity(CatalogueEntity(id=candidate.id,kind=candidate.kindHint,title=candidate.title,status="quarantined"))}
        }
        if(limitReached)item {Text(L.s(R.string.discover_refine_search))}
        if(cursor!=null)item {TextButton(enabled=!paging && !loading,onClick={
            val next=cursor ?: return@TextButton
            val requestedKey=searchKey;val requestedEpoch=searchEpoch;val requestedQuery=query;val requestedFilter=filter;val requestedOnline=catalogOnline && query.trim().length>=2
            paging=true
            pageJob=scope.launch {
                try {
                    val result=discover.continueSearch(requestedQuery,requestedFilter,language,requestedOnline,next)
                    val page=result.page
                    if(searchEpoch==requestedEpoch && currentSearchKey==requestedKey){rows=(rows+page.items).distinctBy {it.id};workTypes=workTypes+page.workTypes;rowInfo=rowInfo+page.rowInfo;cursor=result.continuation;candidates=(candidates+result.candidates).distinctBy {it.id};sources=result.sources;limitReached=result.limitReached}
                } catch(e:CancellationException){throw e}catch(_:Exception){if(searchEpoch==requestedEpoch && currentSearchKey==requestedKey){cursor=null;error=true}}
                finally {if(searchEpoch==requestedEpoch && currentSearchKey==requestedKey)paging=false}
            }
        }){Text(L.s(R.string.discover_more))}}
        if(!effectiveActive && recent.isNotEmpty()) {
            item {EditorialSectionHeader(L.s(R.string.stage7a_recently_viewed))}
            item {LazyRow(horizontalArrangement=Arrangement.spacedBy(JournalSpace.tiny),contentPadding=PaddingValues(horizontal=JournalSpace.small)) {
                items(recent,key={"recent:"+it.id}) {entity->
                    RecentCard(entity,recentTypes[entity.id],recentTitleHeight,{openEntity(entity)}) {scope.launch {withContext(Dispatchers.IO){app.discoverHistory.remove(entity.id)};recent=recent.filterNot {it.id==entity.id}}}
                }
            }}
        }
        if(!embedded && !effectiveActive && offlineRows.isNotEmpty()) {
            item {EditorialSectionHeader(L.s(R.string.stage7a_available_offline),L.s(R.string.stage7a_offline_subtitle))}
            items(offlineRows,key={"offline:"+(it.pieceId ?: it.workId)}) {row->
                OfflineRowCard(row) {if(row.pieceId!=null) openPiece(row.pieceId) else if(catalogueLookup?.work(row.workId)!=null) openCuratedWork(row.workId) else openCatalogWork(row.workId)}
            }
        }

      }
    }
}
/** Local-only autocomplete panel. Bounded rows, type label, compact loading and empty states. */
@Composable private fun SearchSuggestions(items:List<CatalogueEntity>,loading:Boolean,failed:Boolean=false,onSelect:(CatalogueEntity)->Unit) {
    Surface(shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surface,
        border=BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant),
        shadowElevation=2.dp,modifier=Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().heightIn(max=300.dp).verticalScroll(rememberScrollState())) {
            if(loading && items.isEmpty()) {
                LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
                Text(L.s(R.string.discover_suggestions_loading),Modifier.padding(horizontal=12.dp,vertical=10.dp),
                    style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            } else if(failed) {
                Text(L.s(R.string.discover_suggestions_unavailable),Modifier.padding(horizontal=12.dp,vertical=12.dp),
                    style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            } else if(items.isEmpty()) {
                Text(L.s(R.string.discover_suggestions_empty),Modifier.padding(horizontal=12.dp,vertical=12.dp),
                    style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items.forEachIndexed { index,entity->
                Row(Modifier.fillMaxWidth().clickable{onSelect(entity)}.padding(horizontal=12.dp,vertical=10.dp)
                    .heightIn(min=32.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    // Works carry their own licensed artwork here too; other kinds keep the
                    // category glyph so the panel stays compact.
                    if(entity.kind=="work") CompositionArtwork(entity.id,null,Modifier.size(40.dp),cornerRadius=8.dp,fallbackToComposer=false,description=entity.title)
                    else Icon(categoryIcon(entity.kind),null,Modifier.size(18.dp),tint=MaterialTheme.colorScheme.primary)
                    Text(shownTitle(entity.kind,entity.title),Modifier.weight(1f),style=MaterialTheme.typography.titleSmall,
                        maxLines=1,overflow=TextOverflow.Ellipsis)
                    Text(if(entity.kind=="artist")L.s(R.string.discover_composer) else kindLabel(entity.kind),
                        style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1)
                }
                if(index<items.lastIndex) HorizontalDivider(Modifier.padding(horizontal=12.dp),color=MaterialTheme.colorScheme.outlineVariant.copy(alpha=.5f))
            }
        }
    }
}

/**
 * Compact catalogue controls aligned to the upper-right: Sort and one compact Filter button that
 * opens a floating menu over the catalogue. Period, Composer and Type keep every existing option
 * and multi-select behaviour; the menu is bounded and scrolls, so it never becomes a full screen
 * or pushes the catalogue away on a narrow phone. Albums are not a catalogue filter any more
 * (album metadata in entity details is unaffected).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun CatalogueFilterRow(
    periods:List<String>,selectedPeriods:List<String>,
    artists:List<CatalogueEntity>,artistGroups:Map<String,List<String>>,selectedArtists:List<String>,
    types:List<String>,selectedTypes:List<String>,
    sortMode:String,onSort:(String)->Unit,
    onPeriods:(List<String>)->Unit,onArtists:(List<String>)->Unit,onTypes:(List<String>)->Unit,
    onChanged:()->Unit
) {
    FlowRow(Modifier, horizontalArrangement=Arrangement.spacedBy(6.dp,Alignment.End),
        verticalArrangement=Arrangement.spacedBy(6.dp),itemVerticalAlignment=Alignment.CenterVertically) {
        val sortOptions=listOf("curated" to R.string.artist_sort_curated,
            "az" to R.string.artist_sort_title_az,"za" to R.string.artist_sort_title_za)
        FilterCategory(L.s(R.string.msg_sort_adc4),0,Modifier.widthIn(min=116.dp),
            display=L.s(sortOptions.first {it.first==sortMode}.second)) { close->
            sortOptions.forEach {(mode,label)->
                DropdownMenuItem(text={Text(L.s(label))},
                    onClick={onSort(mode);close()},
                    leadingIcon={if(sortMode==mode)Icon(Icons.Outlined.Check,null) else null})
            }
        }
        FilterCategory(L.s(R.string.discover_filter),
            selectedPeriods.size+selectedArtists.size+selectedTypes.size,
            Modifier.widthIn(min=96.dp).testTag("catalogue-filter"),
                icon=Icons.Outlined.FilterList,
                enabled=periods.isNotEmpty() || artists.isNotEmpty() || types.isNotEmpty()) { close->
                CatalogueFilterMenu(periods,selectedPeriods,onPeriods,artists,artistGroups,selectedArtists,
                    onArtists,types,selectedTypes,onTypes,onChanged,close)
            }
    }
}

/**
 * The Filter menu shared by the standalone Discover header and the Library Catalogue tab, so both
 * surfaces offer exactly the same canonical period/composer/type options.
 */
@Composable private fun CatalogueFilterMenu(
    periods:List<String>,selectedPeriods:List<String>,onPeriods:(List<String>)->Unit,
    artists:List<CatalogueEntity>,artistGroups:Map<String,List<String>>,selectedArtists:List<String>,
    onArtists:(List<String>)->Unit,
    types:List<String>,selectedTypes:List<String>,onTypes:(List<String>)->Unit,
    onChanged:()->Unit,close:()->Unit
) {
    // The menu itself is height-bounded and scrollable; a nested scroll here would fight it on
    // short screens.
    Column(Modifier.widthIn(min=240.dp).testTag("catalogue-filter-menu")) {
        if(periods.isNotEmpty()) {
            FilterSectionHeader(L.s(R.string.discover_filter_period))
            FilterClearRow(selectedPeriods.isEmpty()){onPeriods(emptyList());close();onChanged()}
            periods.forEach {value->
                // Selecting a value applies it and dismisses the popover, as a menu selection
                // should; reopening shows the retained selection.
                DropdownMenuItem(text={Text(L.fixed(value))},
                    onClick={onPeriods(toggleSelection(selectedPeriods,value));onChanged();close()},
                    leadingIcon={Checkbox(checked=value in selectedPeriods,onCheckedChange=null)})
            }
        }
        // Short sections first: Composer carries the full 100-name index, so leaving it last
        // keeps Type reachable without scrolling through every composer.
        if(types.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(vertical=4.dp))
            FilterSectionHeader(L.s(R.string.discover_filter_type))
            FilterClearRow(selectedTypes.isEmpty()){onTypes(emptyList());close();onChanged()}
            types.forEach {value->
                DropdownMenuItem(text={Text(kindLabel(value))},
                    onClick={onTypes(toggleSelection(selectedTypes,value));onChanged();close()},
                    leadingIcon={Checkbox(checked=value in selectedTypes,onCheckedChange=null)})
            }
        }
        if(artists.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(vertical=4.dp))
            FilterSectionHeader(L.s(R.string.discover_filter_composer))
            FilterClearRow(selectedArtists.isEmpty()){onArtists(emptyList());close();onChanged()}
            artists.forEach {artist->
                // One label per displayed name; it selects every identity of that name.
                val ids=artistGroups[artist.id]?.takeIf {it.isNotEmpty()} ?: listOf(artist.id)
                val selected=ids.all {it in selectedArtists}
                DropdownMenuItem(text={Text(shownTitle("artist",artist.title),maxLines=1,overflow=TextOverflow.Ellipsis)},
                    onClick={onArtists(if(selected) selectedArtists.filterNot {it in ids} else (selectedArtists+ids).distinct());onChanged();close()},
                    leadingIcon={Checkbox(checked=selected,onCheckedChange=null)})
            }
        }
    }
}

/**
 * The Catalogue tab's own Filter control. It is rendered by the Library header only while the
 * Catalogue tab is active, reports its own selection count and never shares state with the
 * Repertoire Filter & Sort control.
 */
@Composable internal fun CatalogueFilterButton(filters:DiscoverFilters,selection:CatalogueFilterSelection) {
    FilterCategory(L.s(R.string.discover_filter),selection.count,
        Modifier.testTag("library-catalogue-filter"),
        icon=Icons.Outlined.FilterList,
        enabled=filters.periods.isNotEmpty() || filters.artists.isNotEmpty() || filters.workTypes.isNotEmpty()) { close->
        CatalogueFilterMenu(
            periods=filters.periods,selectedPeriods=selection.periods,onPeriods={selection.periods=it},
            artists=filters.artists,artistGroups=filters.artistGroups,selectedArtists=selection.artists,
            onArtists={selection.artists=it},
            types=filters.workTypes,selectedTypes=selection.types,onTypes={selection.types=it},
            onChanged={},close=close
        )
    }
}

@Composable private fun FilterSectionHeader(label:String) {
    Text(label,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary,
        modifier=Modifier.padding(start=12.dp,top=6.dp,bottom=2.dp))
}

@Composable private fun FilterClearRow(clear:Boolean,onClick:()->Unit) {
    DropdownMenuItem(text={Text(L.s(R.string.discover_filter_clear))},onClick=onClick,
        leadingIcon={if(clear)Icon(Icons.Outlined.Check,null) else null})
}

private fun toggleSelection(selected:List<String>,value:String):List<String> =
    if(value in selected) selected-value else selected+value

@Composable private fun FilterCategory(label:String,selectedCount:Int,modifier:Modifier=Modifier,
    display:String?=null,icon:androidx.compose.ui.graphics.vector.ImageVector?=null,
    enabled:Boolean=true,
    content:@Composable ColumnScope.(close:()->Unit)->Unit) {
    var expanded by remember {mutableStateOf(false) }
    Box(modifier) {
        // Always present in the header; it only opens once the catalogue's filter values exist.
        Surface(onClick={expanded=true},enabled=enabled,shape=MaterialTheme.shapes.small,
            color=if(selectedCount>0)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
            border=BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)) {
            // Compact by design: the control wraps its own content inside the right-aligned
            // filter strip instead of claiming a full row.
            Row(Modifier.heightIn(min=48.dp).padding(horizontal=10.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                icon?.let { Icon(it,null,Modifier.size(18.dp),tint=if(selectedCount>0)MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary) }
                Text(display?.let { "$label · $it" } ?: label,style=MaterialTheme.typography.labelLarge,
                    color=if(selectedCount>0)MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    maxLines=1,softWrap=false,overflow=TextOverflow.Ellipsis)
                if(selectedCount>0) Text(selectedCount.toString(),style=MaterialTheme.typography.labelSmall,
                    color=MaterialTheme.colorScheme.onPrimaryContainer,maxLines=1)
                Icon(Icons.Outlined.ExpandMore,null,Modifier.size(18.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        DropdownMenu(expanded,{expanded=false},modifier=Modifier.widthIn(min=220.dp).heightIn(max=380.dp)) {
            content { expanded=false }
        }
    }
}

/** One row of the "Available offline" section; pieceId links personal repertoire, workId a cached catalogue work. */
private class OfflineRow(val title:String,val composer:String,val meta:String,val pieceId:Long?,val workId:String,val composerRef:com.opus.piano.data.CatalogComposer?)
@Composable private fun OfflineRowCard(row:OfflineRow,onClick:()->Unit) {
    JournalCardSurface(onClick=onClick) {
        Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            ComposerPortrait(row.composerRef)
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Text(row.title,style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                if(row.composer.isNotBlank()) Text(row.composer,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
                if(row.meta.isNotBlank()) Text(row.meta,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            AvailabilityPill(online=false)
            Icon(Icons.Outlined.ChevronRight,null,Modifier.size(18.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
@Composable private fun RecentCard(entity:CatalogueEntity,workType:String?,titleHeight: androidx.compose.ui.unit.Dp,open:()->Unit,remove:()->Unit) {
    JournalCardSurface(onClick=open) {
        Column(Modifier.width(150.dp)) {
            Box(Modifier.fillMaxWidth().height(88.dp)) {
                Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.surfaceVariant) {Icon(categoryIcon(entity.kind),null,Modifier.fillMaxSize().padding(26.dp),tint=MaterialTheme.colorScheme.primary)}
                AvailabilityPill(online=false,modifier=Modifier.align(Alignment.BottomStart).padding(6.dp))
                IconButton(onClick=remove,modifier=Modifier.align(Alignment.TopEnd).size(32.dp)) {Icon(Icons.Outlined.Close,L.s(R.string.discover_remove),Modifier.size(16.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)}
            }
            Column(Modifier.padding(start=10.dp,end=10.dp,top=8.dp,bottom=10.dp),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Box(Modifier.fillMaxWidth().height(titleHeight),contentAlignment=Alignment.CenterStart) {
                    Text(shownTitle(entity.kind,entity.title),style=MaterialTheme.typography.titleSmall,maxLines=2,overflow=TextOverflow.Ellipsis)
                }
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(kindLabel(workType ?: entity.kind),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis)
                    Icon(Icons.Outlined.ChevronRight,null,Modifier.size(16.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
private fun composerYears(birth:String?,death:String?):String? {
    val born=birth?.take(4)?.takeIf { it.length==4 && it.all(Char::isDigit) } ?: return null
    val died=death?.take(4)?.takeIf { it.length==4 && it.all(Char::isDigit) }
    return if(died!=null)L.s(R.string.composer_years,born,died) else born
}
private fun categoryIcon(key:String)=when(key){"works","work","arrangement"->Icons.Outlined.MusicNote;"artists","artist"->Icons.Outlined.Person;"albums","album","release"->Icons.Outlined.Album;"collection"->Icons.Outlined.List;else->Icons.Outlined.LibraryMusic}
/**
 * One catalogue result row. The row opens its own entity; when [openComposer] is supplied, each
 * credited composer name inside the row is a separate link that opens that composer's profile by
 * canonical id. Names without a resolved id stay plain text, so nothing guesses identity.
 */
@Composable internal fun CatalogueRow(entity:CatalogueEntity,workType:String?=null,info:CatalogueRowInfo?=null,openComposer:((String)->Unit)?=null,onClick:()->Unit) {
    JournalCardSurface(onClick=onClick) {
        Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            if(entity.kind=="artist") BundledComposerAvatar(entity.id)
            // A composition row shows that composition's own artwork, keyed by its catalogue id.
            // The composer portrait is never substituted for work artwork in a list row.
            else if(entity.kind=="work" || entity.kind=="arrangement") CompositionArtwork(
                workId=entity.id,composerId=info?.composerIds?.firstOrNull(),
                modifier=Modifier.size(width=56.dp,height=44.dp),fallbackToComposer=false,description=entity.title
            )
            else Icon(categoryIcon(entity.kind),null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(20.dp))
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Text(shownTitle(entity.kind,entity.title),style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                val names=info?.composers.orEmpty()
                val ids=info?.composerIds.orEmpty()
                if(openComposer!=null && names.isNotEmpty() && ids.size==names.size) FlowRow {
                    names.forEachIndexed { index,name->
                        Text(name+(if(index<names.lastIndex) ", " else ""),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary,
                            modifier=Modifier.clickable(role=Role.Button,onClickLabel=L.s(R.string.composer_open_profile,name)){openComposer(ids[index])})
                    }
                } else if(names.isNotEmpty())Text(names.joinToString(", "),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary,maxLines=2,overflow=TextOverflow.Ellipsis)
                // Composer listings read "Romantic · 1810–1849": every row here is already a
                // composer, so the role word adds nothing. Person/group rows keep their type,
                // and the composer page header still names the role where it is meaningful.
                val period=info?.period?.takeIf{it.isNotBlank()}
                val years=composerYears(info?.birth,info?.death)
                val type=when {
                    period!=null || info?.artistType=="composer"->null
                    info?.artistType=="person"->L.s(R.string.discover_person)
                    info?.artistType=="group"->L.s(R.string.discover_group)
                    // Every row in this section is a composer; without a stored type there is no
                    // extra label worth showing.
                    entity.kind=="artist"->null
                    else->kindLabel(workType ?: entity.kind)
                }
                val metadata=listOfNotNull(type,period?.let(L::fixed),years)
                val metaText=if(metadata.size==3)L.s(R.string.composer_metadata,metadata[0],metadata[1],metadata[2]) else metadata.joinToString(" · ")
                // Source/provider labels stay in the detail's provenance section; the result row
                // shows only entity metadata so discovery reads as music, not as a data feed.
                Text(metaText,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            Icon(Icons.Outlined.ChevronRight,null,Modifier.size(18.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
@Composable internal fun DiscoverDetailScreen(id:String,back:()->Unit,open:(String)->Unit,openPiece:(Long)->Unit,profile:ProfileViewModel?=null,openWork:(String)->Unit={},openCollection:(String)->Unit={}) {
    val app=LocalContext.current.appContainer
    // Favorite composers are the same persisted favorites used by the catalogue and the library.
    val favoriteState=profile?.favoriteComposers?.collectAsStateWithLifecycle(emptyList())
    val favoriteComposers=favoriteState?.value.orEmpty()
    val scope=rememberCoroutineScope();val uri=LocalUriHandler.current
    val language=LocalConfiguration.current.locales[0].language.let {if(it=="cs")"cs" else "en"}
    // A curated catalogue replaces the generic work list only for the composer it belongs to.
    // Wait for the bundle before deciding, so a curated composer never flashes the generic
    // artist page or fetches a redundant generic works list. A failed bundle falls back to it.
    val catalogueLoad = rememberComposerCatalogueLoad()
    val catalogues = catalogueLoad.catalogues
    val curated = catalogues?.forComposer(id)
    val curatedWork = catalogues?.work(id)
    LaunchedEffect(curatedWork?.id) { curatedWork?.let { openWork(it.id) } }
    var supplementSources by remember {mutableStateOf(emptyList<SearchSource>())}
    var detail by remember(id){mutableStateOf<DiscoverDetail?>(null)}
    var loaded by remember(id){mutableStateOf(false)}
    var candidate by remember(id){mutableStateOf<CatalogueCandidate?>(null)}
    var adding by remember {mutableStateOf(false)}
    var selection by rememberSaveable(id){mutableStateOf(listOf<String>())}
    var separate by rememberSaveable(id){mutableStateOf(false)}
    var notice by remember {mutableStateOf<String?>(null)}
    var existingPiece by remember {mutableStateOf<Long?>(null)}
    var portraitSnapshot by remember(id){mutableStateOf<com.opus.piano.data.catalogue.CataloguePortraits.Snapshot?>(null)}
    var artistQuery by rememberSaveable(id){mutableStateOf("")}
    var artistWorks by remember(id){mutableStateOf<CatalogueSearchPage?>(null)}
    var artistWorksLoading by remember(id){mutableStateOf(false)}
    var artistWorksError by remember(id){mutableStateOf(false)}
    var artistRetry by remember(id){mutableIntStateOf(0)}
    var artistSort by rememberSaveable(id){mutableStateOf("Title A–Z")}
    var artistType by rememberSaveable(id){mutableStateOf("All")}
    val portrait=portraitSnapshot?.bitmap
    val portraitCredit=portraitSnapshot?.credits
    var creditsExpanded by rememberSaveable(id){mutableStateOf(false)}
    var biographyExpanded by rememberSaveable(id){mutableStateOf(false)}
    var expandedEvidence by rememberSaveable(id){mutableStateOf(listOf<Int>())}
    LaunchedEffect(id) {
        detail=(app.discover.detail(id) as? CatalogueAccess.Available)?.value;candidate=if(detail==null)app.discover.candidate(id) else null;loaded=true
        if(detail!=null){existingPiece=app.catalogueRepertoire.existingPiece(detail!!);val canonical=detail!!.entity.id;withContext(Dispatchers.IO){app.discoverHistory.opened(id)};portraitSnapshot=app.cataloguePortraits.snapshot(canonical)}
    }
    LaunchedEffect(id,detail?.entity?.kind,detail?.entity?.id,artistQuery,artistRetry,catalogueLoad.loading,curated?.composer?.id) {
        val artist=detail?.entity?.takeIf {it.kind=="artist"} ?: return@LaunchedEffect
        if(catalogueLoad.loading || curated!=null) {
            artistWorks=null;artistWorksError=false;artistWorksLoading=false
            return@LaunchedEffect
        }
        artistWorks=null;artistWorksError=false;artistWorksLoading=true
        try {artistWorks=app.discover.page(artistQuery,SearchFilter("works",artist.id),null)}
        catch(e:CancellationException){throw e}
        catch(_:Exception){artistWorksError=true}
        finally {artistWorksLoading=false}
    }
    val presentation by produceState<CataloguePresentation.Prepared?>(null,detail,language) {
        value=detail?.let {withContext(Dispatchers.Default){CataloguePresentation.prepare(it,language)}}
    }
    LazyColumn(contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item {TextButton(back){Text(L.s(R.string.discover_back))}}
        if(curatedWork!=null) { item {LinearProgressIndicator(Modifier.fillMaxWidth())}; return@LazyColumn }
        if(!loaded)item {LinearProgressIndicator(Modifier.fillMaxWidth())}
        val data=detail
        val biography=presentation?.biography
        if(loaded && data==null && candidate!=null)item {
            Text(candidate!!.title,style=MaterialTheme.typography.headlineLarge)
            Text(L.s(R.string.discover_candidate))
            Button(onClick={scope.launch {val resolved=app.discover.resolveCandidate(candidate!!);if(resolved!=null)open(resolved) else notice=L.s(R.string.discover_error)}}){Text(L.s(R.string.discover_verify_candidate))}
            notice?.let {Text(it)}
        }
        if(loaded && data==null && candidate==null)item {Text(L.s(R.string.discover_missing))}
        if(data!=null) {
            if(data.entity.kind=="artist") item {
                val artistId=data.entity.id
                val favorite=favoriteComposers.any {it.composerId==artistId}
                ComposerProfileHero(artistId,presentation?.title ?: data.entity.title,subtitle=null,favorite=favorite,
                    onToggleFavorite=profile?.let {p->{p.favoriteComposer(artistId,!favorite)}})
            }
            item {
                Column(verticalArrangement=Arrangement.spacedBy(JournalSpace.tiny)) {
                    // The work's own artwork, resolved by the work's catalogue id. No composer
                    // portrait is presented here as if it were this composition's cover.
                    if(data.entity.kind in setOf("work","arrangement")) CompositionArtwork(
                        workId=data.entity.id,
                        composerId=data.relationships.firstOrNull {it.first.type=="credit" && it.first.role=="composer"}?.second?.id,
                        modifier=Modifier.fillMaxWidth().heightIn(min=120.dp,max=220.dp),
                        fallbackToComposer=false,
                        description=presentation?.title ?: data.entity.title,
                        // Without real artwork the slot stays a small, honest placeholder.
                        placeholderHeight=96.dp,
                    )
                    // An artist's name is already the hero headline above; other kinds keep a title.
                    if(data.entity.kind!="artist") Text(shownTitle(data.entity.kind,presentation?.title ?: data.entity.title),style=MaterialTheme.typography.headlineMedium,modifier=Modifier.semantics {heading()})
                    // A MusicBrainz artist credited as the composer of a work is a composer even
                    // though the provider only types it as a person; the credit edge is evidence.
                    val creditedComposer=data.entity.kind=="artist" && data.relationships.any {it.first.type=="credit" && it.first.role=="composer" && it.first.toId==data.entity.id}
                    Text(if(creditedComposer || data.identities.any {it.provider=="openopus" && it.providerKind=="composer" && it.reviewState=="reviewed"})L.s(R.string.discover_composer) else kindLabel(data.workType ?: data.entity.kind),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    data.relationships.filter {it.first.type=="credit" && it.first.role=="composer" && it.first.fromId==data.entity.id}
                        .distinctBy {it.second.id}.forEach {(_,composer)->
                            JournalTextButton(onClick={open(composer.id)}) {Text(composer.title,style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.primary)}
                        }
                }
            }
            val artistLoading=data.entity.kind=="artist" && catalogueLoad.loading
            val genericArtist=data.entity.kind=="artist" && !catalogueLoad.loading && curated==null
            if(data.entity.kind!="artist" || genericArtist) {
                val essentials=presentation?.essentials.orEmpty()
                essentials.filter {it.field in setOf("description","subtitle")}.forEach {row->item {Text(row.value,style=MaterialTheme.typography.bodyMedium)}}
                // The provider's own "Source type: Person" is import bookkeeping, not musical
                // information, so a composer profile never shows it. The stored assertion is kept.
                val metadata=essentials.filterNot {it.field in setOf("description","subtitle")}
                    .filterNot {data.entity.kind=="artist" && it.field=="type"}
                if(metadata.isNotEmpty())item {EditorialMetadata(metadata.take(3).map {essentialValue(it) to fieldLabel(it.field)})}
            }

            if(data.entity.kind=="artist") when {
                artistLoading -> item {LinearProgressIndicator(Modifier.fillMaxWidth())}
                curated!=null -> composerCatalogueItems(curated, language, openWork, openCollection)
                else -> {
                item {EditorialSectionHeader(L.s(R.string.discover_artist_works),L.s(R.string.discover_artist_works_scope))}
                item {OutlinedTextField(artistQuery,{artistQuery=it.take(256)},Modifier.fillMaxWidth(),singleLine=true,
                    label={Text(L.s(R.string.msg_find_a_composition_bfc2))},trailingIcon={if(artistQuery.isNotEmpty())IconButton({artistQuery=""}){Icon(Icons.Outlined.Close,L.s(R.string.msg_clear_search_6730))}})}
                val types=artistWorks?.workTypes.orEmpty().values.filter {it.isNotBlank()}.distinct().sorted()
                if(types.isNotEmpty())item {Choice(L.s(R.string.discover_work_type),listOf("All") + types,artistType,translateOptions=false){artistType=it}}
                val sortOptions=listOf(L.s(R.string.artist_sort_title_az),L.s(R.string.artist_sort_title_za))
                item {Choice(L.s(R.string.msg_sort_adc4),sortOptions,sortOptions[if(artistSort=="za")1 else 0],translateOptions=false){artistSort=if(it==sortOptions[1])"za" else "az"}}
                item {TextButton(onClick={artistQuery="";artistType="All";artistSort="az"}){Text(L.s(R.string.artist_reset_filters))}}
                val matchingWorks=artistWorks?.let {artistWorkProjection(it.items,it.workTypes,artistType,artistSort=="za")}.orEmpty()
                if(artistWorksLoading && artistWorks==null)item {LinearProgressIndicator(Modifier.fillMaxWidth())}
                if(artistWorksError)item {Text(L.s(R.string.discover_error));TextButton({artistRetry++}){Text(L.s(R.string.discover_retry))}}
                if(!artistWorksLoading && !artistWorksError && matchingWorks.isEmpty())item {Text(L.s(R.string.discover_artist_works_empty),color=MaterialTheme.colorScheme.onSurfaceVariant)}
                items(matchingWorks,key={"artist-work:"+it.id}) {work->CatalogueRow(work,artistWorks?.workTypes?.get(work.id)){if(catalogues?.work(work.id)!=null)openWork(work.id) else open(work.id)}}
                artistWorks?.nextCursor?.let {nextCursor->item {JournalSecondaryButton(enabled=!artistWorksLoading,onClick={scope.launch {
                    val previous=artistWorks ?: return@launch;val requestedQuery=artistQuery;artistWorksLoading=true
                    try {val next=app.discover.page(requestedQuery,SearchFilter("works",data.entity.id),nextCursor);if(artistQuery==requestedQuery && detail?.entity?.id==data.entity.id)artistWorks=next.copy(items=(previous.items+next.items).distinctBy {it.id},workTypes=previous.workTypes+next.workTypes,rowInfo=previous.rowInfo+next.rowInfo)}
                    catch(e:CancellationException){throw e}catch(_:Exception){notice=L.s(R.string.discover_error)}finally{artistWorksLoading=false}
                }}){Text(L.s(R.string.discover_more_works))}}}
                }
            }

            if(presentation?.conflicts?.isNotEmpty()==true)item {Text(L.s(R.string.discover_conflict_notice))}
            if(data.entity.kind in setOf("work","arrangement") && data.identities.any {it.reviewState=="reviewed"}) {
                val parts=data.relationships.filter {it.first.type=="part" && it.first.toId==data.entity.id}
                if(parts.isNotEmpty()) {
                    item {Text(L.s(R.string.discover_parts_choice))}
                    items(parts,key={"select:"+it.first.id}) {(_,part)->Row {Checkbox(part.id in selection,{checked->selection=if(checked)selection+part.id else selection-part.id},modifier=Modifier.semantics {contentDescription=part.title});Text(part.title)}}
                    if(selection.isNotEmpty())item {Row {Checkbox(separate,{separate=it},modifier=Modifier.semantics {contentDescription=L.s(R.string.discover_separate)});Text(L.s(R.string.discover_separate))}}
                }
                item {JournalPrimaryButton(modifier=Modifier.fillMaxWidth().heightIn(min=52.dp),enabled=!adding,onClick={
                    val saved=existingPiece
                    if(saved!=null && selection.isEmpty())openPiece(saved) else {adding=true;scope.launch {
                    try {
                        val selected=selection.mapNotNull {partId->(app.discover.detail(partId) as? CatalogueAccess.Available)?.value}
                        check(selected.size==selection.size)
                        val added=app.catalogueRepertoire.add(data,selected,separate)
                        if(added.any {it.selectionConflict}){existingPiece=added.first {it.selectionConflict}.pieceId;notice=L.s(R.string.discover_selection_conflict)}
                        else if(added.size==1)openPiece(added.single().pieceId) else notice=L.s(R.string.discover_added)
                    }catch(e:CancellationException){throw e}catch(_:Exception){notice=L.s(R.string.discover_error)}finally{adding=false}
                }}}){Text(L.s(if(selection.isNotEmpty())R.string.discover_add_parts else if(existingPiece!=null)R.string.discover_open_existing else R.string.discover_add_work))}}
            }
            presentation?.listeningUrls.orEmpty().forEach {url->item {
                JournalSecondaryButton(onClick={uri.openUri(url)}){Text(L.s(R.string.discover_listen))}
            }}
            notice?.let {item {Text(it)}}
            if(notice!=null)existingPiece?.let {piece->item {TextButton({openPiece(piece)}){Text(L.s(R.string.discover_open_existing))}}}
            val related=data.relationships.distinctBy {Triple(it.first.type,it.first.role,it.second.id)}.filterNot {
                it.first.type=="credit" && it.first.role=="composer" && it.first.fromId==data.entity.id
            }.filterNot {data.entity.kind=="artist" && it.second.kind in setOf("work","arrangement")}
            related.groupBy {it.second.kind=="artist"}.forEach {(people,edges)->
                item {EditorialSectionHeader(L.s(if(people)R.string.discover_related_people else R.string.discover_related_music))}
                items(edges,key={"edge:"+it.first.id}) {(_,entity)->CatalogueRow(entity,data.workTypes[entity.id]){open(entity.id)}}
            }
            if((data.entity.kind!="artist" || genericArtist) && biography!=null) biography.let {row->item {
                EditorialSectionHeader(L.s(R.string.discover_field_biography))
                Text(presentation?.biographyText.orEmpty(),style=MaterialTheme.typography.bodyLarge,maxLines=if(biographyExpanded)Int.MAX_VALUE else 5,overflow=TextOverflow.Ellipsis)
                TextButton({biographyExpanded=!biographyExpanded}){Text(L.s(if(biographyExpanded)R.string.discover_show_less else R.string.discover_read_more))}
                Text(L.s(R.string.discover_document_language,CataloguePresentation.languageLabel(presentation?.biographyLanguage.orEmpty(),LocalConfiguration.current.locales[0],L.s(R.string.discover_language_unspecified))),style=MaterialTheme.typography.bodySmall)
                if(presentation?.biographyLanguage.orEmpty()!=language)Text(L.s(R.string.discover_biography_fallback),style=MaterialTheme.typography.bodySmall)
                Text(row.rights.attribution,style=MaterialTheme.typography.bodySmall)
                TextButton({uri.openUri(row.rights.licenseUrl)}){Text(L.s(R.string.discover_license))}
                val revision=presentation?.biographyRevisionUrl
                TextButton({uri.openUri(revision ?: row.source.sourceUrl)}){Text(L.s(R.string.discover_source_link))}
            }}
            portrait?.let {bitmap->item {Image(bitmap.asImageBitmap(),contentDescription=L.s(R.string.discover_portrait_description),modifier=Modifier.fillMaxWidth().heightIn(max=240.dp))}}
            if(portrait!=null && portraitCredit!=null)item {
                val credit=portraitCredit!!;val metadata=credit.getJSONObject("extmetadata")
                Text(credit.optString("displayAttribution"),style=MaterialTheme.typography.bodySmall)
                Text(L.s(R.string.discover_portrait_original),style=MaterialTheme.typography.bodySmall)
                TextButton({uri.openUri(credit.getString("descriptionurl"))}){Text(L.s(R.string.discover_source_link))}
                TextButton({uri.openUri(metadata.getJSONObject("LicenseUrl").getString("value"))}){Text(L.s(R.string.discover_license))}
            }
            if(!(data.entity.kind=="artist" && (curated!=null || artistLoading)) && data.assertions.any {it.assertion.field in setOf("wikipedia_title","commons_file")})item {
                TextButton(onClick={scope.launch {supplementSources=app.discover.supplement(data,language)
                    val canonical=data.entity.id
                    val metadata=app.discover.portraitMetadata(canonical)
                    if(metadata!=null)try {if(app.cataloguePortraits.download(canonical,metadata)){portraitSnapshot=app.cataloguePortraits.snapshot(canonical)}}catch(e:CancellationException){throw e}catch(_:Exception){notice=L.s(R.string.discover_portrait_unavailable)}
                    detail=(app.discover.detail(id) as? CatalogueAccess.Available)?.value}}){Text(L.s(R.string.discover_load_encyclopedia))}
            }
            items(supplementSources,key={"supplement:"+it.provider+":"+it.requestKind.orEmpty()}) {Text(it.provider+" · "+it.requestKind.orEmpty().substringAfter(':')+" · "+sourceLabel(it.state))}
            // A composer profile presents music, not its import provenance. Source rows,
            // licences and attribution stay stored for works and for catalogue auditing.
            if(data.entity.kind!="artist")item {EditorialDisclosure(L.s(R.string.discover_sources),creditsExpanded,{creditsExpanded=!creditsExpanded})}
            if(creditsExpanded && data.entity.kind!="artist") {
                val groups=presentation?.groups.orEmpty()
                items(groups.indices.toList(),key={"assertion-group:$it"}) {index->
                    val group=groups[index]
                    val expanded=index in expandedEvidence
                    JournalCardSurface {
                        Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                            Text(fieldLabel(group.field),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            val value=if(group.evidence.none {it.rights.reviewState=="approved"})L.s(R.string.discover_blocked) else when(group.field) {
                                "document_fallback_reason"->L.s(if(group.value.isBlank())R.string.discover_requested_language_available else R.string.discover_biography_fallback)
                                "adaptation"->L.s(R.string.discover_excerpt_notice)
                                "document_requested_language","language"->CataloguePresentation.languageLabel(group.value,LocalConfiguration.current.locales[0],L.s(R.string.discover_language_unspecified))
                                else->group.value
                            }
                            Text(value,style=MaterialTheme.typography.bodyMedium,maxLines=if(expanded)Int.MAX_VALUE else 3,overflow=TextOverflow.Ellipsis)
                            TextButton({expandedEvidence=if(expanded)expandedEvidence-index else expandedEvidence+index}) {
                                Text(L.s(R.string.discover_evidence_count,group.evidence.size))
                            }
                            if(expanded)group.evidence.forEach {row->
                                HorizontalDivider()
                                Text(providerLabel(row.source.provider)+" · "+CataloguePresentation.languageLabel(group.language,LocalConfiguration.current.locales[0],L.s(R.string.discover_language_unspecified)),style=MaterialTheme.typography.bodySmall)
                                Text(CataloguePresentation.retrievedLabel(row.source.retrievedAt,LocalConfiguration.current.locales[0]),style=MaterialTheme.typography.bodySmall)
                                Text(licenseLabel(row.rights.license)+" · "+row.rights.attribution,style=MaterialTheme.typography.bodySmall)
                                if(!row.assertion.selected)Text(L.s(R.string.discover_alternate),style=MaterialTheme.typography.bodySmall)
                                Text(fieldLabel("article_revision")+": "+row.source.revision,style=MaterialTheme.typography.bodySmall)
                                Text("SHA-256: "+row.source.payloadSha256,style=MaterialTheme.typography.bodySmall)
                                TextButton({uri.openUri(row.source.sourceUrl)}){Text(L.s(R.string.discover_source_link))}
                                TextButton({uri.openUri(row.rights.licenseUrl)}){Text(L.s(R.string.discover_license))}
                            }
                        }
                    }
                }
            }
            // Advanced catalogue tools are maintenance utilities, not ordinary navigation; they
            // were removed from the product UI. Catalogue validation and audit tooling stay in
            // scripts/, and no stored source, identity or correction data is deleted.
        }
    }
}
private fun categoryLabel(key:String)=L.s(when(key){"works"->R.string.discover_works;"artists"->R.string.discover_artists;"albums"->R.string.discover_albums;else->R.string.discover_all})
/** Legacy numeric/opaque fallbacks render as a localized unnamed label, never as an invented name. */
private fun shownTitle(kind:String,title:String)=if(CataloguePresentation.unnamed(kind,title))L.s(if(kind=="artist")R.string.discover_unnamed_artist else R.string.discover_unnamed_entry) else title
private fun fieldLabel(key:String)=L.s(when(key) {
    "title"->R.string.discover_field_title;"alias"->R.string.discover_field_alias;"preferred_name"->R.string.discover_field_name
    "biography"->R.string.discover_field_biography;"description"->R.string.discover_field_description
    "wikipedia_title"->R.string.discover_field_article;"commons_file","portrait_source"->R.string.discover_field_portrait
    "article_revision","wikidata_revision"->R.string.discover_field_revision;"article_revision_url"->R.string.discover_field_revision_link;"article_history"->R.string.discover_field_history
    "document_requested_language"->R.string.discover_field_requested_language;"document_fallback_reason"->R.string.discover_field_fallback;"adaptation"->R.string.discover_field_adaptation
    "identity_conflict"->R.string.discover_field_identity_conflict;"verified_musicbrainz_identity"->R.string.discover_field_musicbrainz
    "catalogue","catalogue_number"->R.string.discover_field_catalogue;"epoch"->R.string.discover_field_period;"genre"->R.string.discover_field_genre
    "birth"->R.string.discover_field_birth;"death"->R.string.discover_field_death;"durationMillis"->R.string.discover_field_duration
    "country"->R.string.discover_field_country;"date","first-release-date"->R.string.discover_field_date;"type","primary-type"->R.string.discover_field_type
    "sort-name"->R.string.discover_field_sort_name;"disambiguation"->R.string.discover_field_disambiguation;"listening_url"->R.string.discover_listen
    else->R.string.discover_field_evidence
})
private fun kindLabel(key:String)=L.s(when(key){"work","composition"->R.string.discover_work;"movement"->R.string.discover_movement;"part"->R.string.discover_part;"medley"->R.string.discover_medley;"mashup"->R.string.discover_mashup;"arrangement"->R.string.discover_arrangement;"artist"->R.string.discover_artist;"album"->R.string.discover_album;"release"->R.string.discover_release;"recording"->R.string.discover_recording;"collection"->R.string.discover_collection;else->R.string.discover_unknown_entity})
private fun relationLabel(key:String)=L.s(when(key){"part"->R.string.discover_part_relation;"credit"->R.string.discover_credit_relation;"performance"->R.string.discover_performance_relation;else->R.string.discover_related})
private fun sourceLabel(state:SourceState)=L.s(when(state){SourceState.FRESH->R.string.discover_fresh;SourceState.CACHED->R.string.discover_cached;SourceState.STALE->R.string.discover_stale;SourceState.RATE_LIMITED->R.string.discover_rate_limited;SourceState.BLOCKED_RIGHTS->R.string.discover_blocked;SourceState.MISSING->R.string.discover_missing;SourceState.INVALID->R.string.discover_invalid;else->R.string.discover_unavailable})

private fun sourceKindLabel(kind:String)=when(kind){"search"->L.s(R.string.discover_all);"release-group"->L.s(R.string.discover_albums);else->kindLabel(kind)}

private fun providerLabel(provider:String)=when(provider){"openopus"->"Open Opus";"musicbrainz"->"MusicBrainz";"wikidata"->"Wikidata";"wikipedia"->"Wikipedia";"commons"->"Wikimedia Commons";else->provider}
private fun licenseLabel(license:String)=when(license){"CC0-1.0"->L.s(R.string.discover_license_cc0);"CC-BY-SA-4.0"->L.s(R.string.discover_license_by_sa);"Public-domain-verified"->L.s(R.string.discover_license_public_domain);else->license}

/** Translate only controlled classification values, never names or user-entered text. */
private fun essentialValue(row:AssertionGroup)=if(row.field in setOf("genre","epoch"))L.fixed(row.value) else row.value
