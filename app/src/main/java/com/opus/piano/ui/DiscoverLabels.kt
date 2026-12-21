package com.opus.piano.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Person
import com.opus.piano.R
import com.opus.piano.data.catalogue.AssertionGroup
import com.opus.piano.data.catalogue.CataloguePresentation
import com.opus.piano.data.catalogue.providers.SourceState
import com.opus.piano.i18n.L

/** Display labels and formatting shared by the catalogue list and detail surfaces. */

internal fun composerYears(birth:String?,death:String?):String? {
    val born=birth?.take(4)?.takeIf { it.length==4 && it.all(Char::isDigit) } ?: return null
    val died=death?.take(4)?.takeIf { it.length==4 && it.all(Char::isDigit) }
    return if(died!=null)L.s(R.string.composer_years,born,died) else born
}
internal fun categoryIcon(key:String)=when(key){"works","work","arrangement"->Icons.Outlined.MusicNote;"artists","artist"->Icons.Outlined.Person;"albums","album","release"->Icons.Outlined.Album;"collection"->Icons.Outlined.List;else->Icons.Outlined.LibraryMusic}

internal fun categoryLabel(key:String)=L.s(when(key){"works"->R.string.discover_works;"artists"->R.string.discover_artists;"albums"->R.string.discover_albums;else->R.string.discover_all})
/** Legacy numeric/opaque fallbacks render as a localized unnamed label, never as an invented name. */
internal fun shownTitle(kind:String,title:String)=if(CataloguePresentation.unnamed(kind,title))L.s(if(kind=="artist")R.string.discover_unnamed_artist else R.string.discover_unnamed_entry) else title
internal fun fieldLabel(key:String)=L.s(when(key) {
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
internal fun kindLabel(key:String)=L.s(when(key){"work","composition"->R.string.discover_work;"movement"->R.string.discover_movement;"part"->R.string.discover_part;"medley"->R.string.discover_medley;"mashup"->R.string.discover_mashup;"arrangement"->R.string.discover_arrangement;"artist"->R.string.discover_artist;"album"->R.string.discover_album;"release"->R.string.discover_release;"recording"->R.string.discover_recording;"collection"->R.string.discover_collection;else->R.string.discover_unknown_entity})
internal fun sourceLabel(state:SourceState)=L.s(when(state){SourceState.FRESH->R.string.discover_fresh;SourceState.CACHED->R.string.discover_cached;SourceState.STALE->R.string.discover_stale;SourceState.RATE_LIMITED->R.string.discover_rate_limited;SourceState.BLOCKED_RIGHTS->R.string.discover_blocked;SourceState.MISSING->R.string.discover_missing;SourceState.INVALID->R.string.discover_invalid;else->R.string.discover_unavailable})
internal fun providerLabel(provider:String)=when(provider){"openopus"->"Open Opus";"musicbrainz"->"MusicBrainz";"wikidata"->"Wikidata";"wikipedia"->"Wikipedia";"commons"->"Wikimedia Commons";else->provider}
internal fun licenseLabel(license:String)=when(license){"CC0-1.0"->L.s(R.string.discover_license_cc0);"CC-BY-SA-4.0"->L.s(R.string.discover_license_by_sa);"Public-domain-verified"->L.s(R.string.discover_license_public_domain);else->license}

/** Translate only controlled classification values, never names or user-entered text. */
internal fun essentialValue(row:AssertionGroup)=if(row.field in setOf("genre","epoch"))L.fixed(row.value) else row.value
