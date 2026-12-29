package com.opus.piano.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opus.piano.R
import com.opus.piano.appContainer
import com.opus.piano.data.catalogue.*
import com.opus.piano.data.catalogue.providers.SourceState
import com.opus.piano.i18n.L
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
                ComposerProfileHero(artistId,presentation?.title ?: data.entity.title,subtitle=composerProfileSubtitle(curated),favorite=favorite,
                    onToggleFavorite=profile?.let {p->{p.favoriteComposer(artistId,!favorite)}})
                ComposerPortraitCreditAction(artistId)
            }
            item {
                Column(verticalArrangement=Arrangement.spacedBy(JournalSpace.tiny)) {
                    // The work's own artwork, resolved by the work's catalogue id. No composer
                    // portrait is presented here as if it were this composition's cover.
                    if(data.entity.kind in setOf("work","arrangement")) {
                        val composerId = data.relationships.firstOrNull {it.first.type=="credit" && it.first.role=="composer"}?.second?.id
                        Column {
                            CompositionArtwork(
                                workId=data.entity.id,
                                composerId=composerId,
                                modifier=Modifier.fillMaxWidth().heightIn(min=120.dp,max=220.dp),
                                fallbackToComposer=true,
                                description=presentation?.title ?: data.entity.title,
                                placeholderHeight=96.dp,
                                maxSidePx=512,
                            )
                            WorkArtworkCreditAction(data.entity.id, composerId, true)
                        }
                    }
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
