package com.opus.piano.ui

import com.opus.piano.appContainer

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opus.piano.R
import com.opus.piano.i18n.L
import com.opus.piano.data.catalogue.*
import com.opus.piano.data.catalogue.providers.SourceState
import kotlinx.coroutines.*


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
    val filter=selection.searchFilter(category)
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
                    "discover_search_completed",catalogueOutcome(error,rows.size),performanceContext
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
                renderStartedAt,catalogueOutcome(error,rows.size),context
            )
            renderReported=true
            if(categorySwitchStartedAt!=0L) {
                com.opus.piano.data.catalogue.CataloguePerformance.finish(
                    "catalogue_category_switch_first_frame",categorySwitchStartedAt,
                    catalogueOutcome(error,rows.size),context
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
        val categoryTokens = journalCardTokens()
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
                    shape=categoryTokens.shape,
                    color=if(chosen)MaterialTheme.colorScheme.primaryContainer else categoryTokens.fill,
                    border=if(chosen)BorderStroke(1.dp,MaterialTheme.colorScheme.primary) else categoryTokens.border,
                    tonalElevation=0.dp,
                    shadowElevation=if(chosen)categoryTokens.shadowElevation else 0.dp,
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
      val clearance = if (embedded) LocalFloatingNavigationClearance.current else 0.dp
      LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(start=if(embedded)12.dp else 20.dp,top=if(embedded)8.dp else 12.dp,end=if(embedded)12.dp else 20.dp,bottom=(if(embedded)8.dp else 12.dp)+clearance),verticalArrangement=Arrangement.spacedBy(if(embedded)8.dp else 12.dp)) {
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
