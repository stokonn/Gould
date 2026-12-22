package com.opus.piano.data.catalogue

import androidx.sqlite.db.SupportSQLiteDatabase
import java.text.Normalizer
import java.util.Locale
import java.util.UUID

/** SQLite guards apply even to direct DAO writes; repository transactions enforce graphs. */
internal object CatalogueValidation {
    val kinds = setOf("work", "arrangement", "artist", "album", "release", "recording", "collection")
    fun uuid(value: String) { require(UUID.fromString(value).toString() == value) { "Noncanonical UUID" } }
    /** Accepts either a canonical UUID (legacy personal/entity identifiers) or a Gould CID. */
    fun entityId(value: String) {
        if (GouldCatalogueStore.isCid(value)) return
        require(value.startsWith("gould:").not() && UUID.fromString(value).toString() == value) { "Noncanonical entity id" }
    }
    fun normalized(value: String): String {
        // Explicit transliteration for letters that NFD does not decompose (ð, þ, ı, İ).
        val pre = value
            .replace("þ", "th").replace("Þ", "Th")
            .replace('ð', 'd').replace('Ð', 'D')
            .replace('ı', 'i').replace('İ', 'I')
        return Normalizer.normalize(pre, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+"), " ").replace(Regex("([a-z])([0-9])"),"$1 $2").trim()
    }
    fun query(value: String): String = normalized(value.take(512)).split(' ').filter { it.isNotBlank() }.take(8).joinToString(" ") { "\"$it*\"" }

    /** Additive guards also apply to existing databases; no stored evidence is rewritten. */
    fun installEvidenceGuards(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE INDEX IF NOT EXISTS index_relationships_type_toId ON relationships(type, toKey)")
        listOf("assertions", "documents").forEach { table ->
            listOf("UPDATE", "DELETE").forEach { event ->
                db.execSQL("CREATE TRIGGER IF NOT EXISTS immutable_${table}_$event BEFORE $event ON $table BEGIN SELECT RAISE(ABORT,'Immutable catalogue evidence'); END")
            }
        }
    }

    fun install(db: SupportSQLiteDatabase) {
        var guardId = 0
        fun guard(table: String, condition: String) {
            val id = guardId++
            listOf("INSERT", "UPDATE").forEach { event ->
                db.execSQL("CREATE TRIGGER validate_${table}_${id}_$event BEFORE $event ON $table WHEN NOT COALESCE(($condition),0) BEGIN SELECT RAISE(ABORT,'Invalid catalogue $table'); END")
            }
        }
        guard("entities", "NEW.kind IN ('work','arrangement','artist','album','release','recording','collection') AND length(trim(NEW.title))>0 AND NEW.revision>0 AND NEW.status IN ('active','redirect','quarantined') AND length(NEW.id)=36")
        guard("works", "NEW.workType IN ('composition','movement','part','medley','mashup')")
        guard("artists", "NEW.artistType IN ('person','group','other') AND ((NEW.birth IS NULL AND NEW.birthPrecision IS NULL) OR (NEW.birth IS NOT NULL AND NEW.birthPrecision IN ('year','month','day'))) AND ((NEW.death IS NULL AND NEW.deathPrecision IS NULL) OR (NEW.death IS NOT NULL AND NEW.deathPrecision IN ('year','month','day')))")
        guard("albums", "NEW.albumType IN ('album','ep','single','soundtrack','unknown')")
        guard("recordings", "NEW.durationMillis IS NULL OR NEW.durationMillis>=0")
        guard("releases", "(NEW.date IS NULL AND NEW.datePrecision IS NULL) OR (NEW.date IS NOT NULL AND NEW.datePrecision IN ('year','month','day'))")
        guard("relationships", "NEW.position>=0 AND NEW.medium>0 AND NEW.fromKey<>NEW.toKey AND (" +
            "(NEW.type IN ('part','source') AND NEW.fromKey<>NEW.toKey) OR " +
            "(NEW.type='arrangement_source') OR " +
            "(NEW.type='credit' AND length(trim(NEW.role))>0) OR " +
            "(NEW.type='edition') OR " +
            "(NEW.type='track') OR " +
            "(NEW.type='performance') OR " +
            "(NEW.type='member'))")
        listOf("sources", "rights", "identity_revisions", "redirect_revisions", "relationships").forEach { table ->
            listOf("UPDATE", "DELETE").forEach { event -> db.execSQL("CREATE TRIGGER immutable_${table}_$event BEFORE $event ON $table BEGIN SELECT RAISE(ABORT,'Immutable catalogue evidence'); END") }
        }
        guard("external_identities", "length(trim(NEW.provider))>0 AND length(trim(NEW.providerKind))>0 AND length(trim(NEW.externalId))>0 AND length(trim(NEW.evidence))>0 AND NEW.revision>0 AND NEW.reviewState IN ('observed','reviewed','superseded') AND NEW.entityKey>0")
        guard("rights", "NEW.reviewState IN ('approved','blocked','unknown') AND (NEW.reviewState<>'approved' OR (length(trim(NEW.license))>0 AND NEW.license IN ('CC0-1.0','CC-BY-4.0','CC-BY-SA-4.0','CC-BY-3.0','CC-BY-SA-3.0','Public-domain-verified') AND length(trim(NEW.licenseUrl))>0 AND length(trim(NEW.attribution))>0))")
        guard("sources", "length(trim(NEW.provider))>0 AND length(trim(NEW.recordId))>0 AND length(trim(NEW.revision))>0 AND length(NEW.payloadSha256)=64 AND length(trim(NEW.sourceUrl))>0")
        guard("assertions", "NEW.selected=0 OR EXISTS(SELECT 1 FROM rights WHERE id=NEW.rightsId AND reviewState='approved')")
        guard("documents", "NEW.language IN ('cs','en') AND length(NEW.contentSha256)=64 AND length(trim(NEW.revision))>0 AND EXISTS(SELECT 1 FROM rights WHERE id=NEW.rightsId AND reviewState='approved') AND length(NEW.relativePath)>0 AND NEW.relativePath NOT LIKE '/%' AND instr(NEW.relativePath,'..')=0 AND instr(NEW.relativePath,char(92))=0 AND length(NEW.revisionUrl)>0 AND length(NEW.historyUrl)>0")
        guard("media", "NEW.bytes>=0 AND length(NEW.contentSha256)=64 AND EXISTS(SELECT 1 FROM rights WHERE id=NEW.rightsId AND reviewState='approved') AND length(NEW.relativePath)>0 AND NEW.relativePath NOT LIKE '/%' AND instr(NEW.relativePath,'..')=0 AND instr(NEW.relativePath,char(92))=0")
    }
}
