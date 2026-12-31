package com.opus.piano.data

import android.content.Context
import android.util.Base64
import androidx.room.Room
import androidx.room.withTransaction
import com.opus.piano.OpusApplication
import com.opus.piano.activity.domain.ActivityCosmetics
import com.opus.piano.activity.domain.WeeklyGoal
import com.opus.piano.activity.domain.mergedGoals
import com.opus.piano.data.backup.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** v8 personal journal/Activity/tour state; formats v1–v7 remain readable. Audio bytes are separate. */
class BackupRepository(
    private val context:Context,private val db:OpusDatabase,
    private val preferences:PortablePreferences=PortablePreferences(context,live=(context.applicationContext as? OpusApplication)?.database===db),
    private val files:BackupFiles=BackupFiles(),private val storageDirectory:File=File(context.filesDir,"personal-backups"),private val phase:(String)->Unit={}, private val audioDirectory:File=File(context.filesDir,"recordings")
) {
    companion object {
        const val MAX_BYTES=BackupJson.MAX_BYTES
        val tables=HistoricalBackup.tables
        val journalTables=tables.filterNot {it in setOf("catalog_cache","practice_recovery_archives")}
        val identityTables=listOf("personal_catalogue_identities","personal_catalogue_anchors","personal_catalogue_state")
        val activityTables=listOf("activity_settings","activity_weekly_goals","activity_weeks","manual_activity_entries","cosmetic_ownership","activity_reward_grants","cosmetic_loadout")
        private val gate=Mutex()
    }
    private val directory get()=storageDirectory
    private val legacy get()=HistoricalBackup(context,db)
    suspend fun exportLegacy():String=legacy.export()
    private class Budget {var chars=0L;var nodes=0L
        fun add(chars:Int,nodes:Int){this.chars+=chars;this.nodes+=nodes;require(this.chars<=MAX_BYTES && this.nodes<=500000){"Backup exceeds safe resource limits; nothing was truncated"}}
    }
    private fun rows(table:String,budget:Budget=Budget()):JSONArray {
        val array=JSONArray()
        db.openHelper.readableDatabase.query("SELECT * FROM `$table` ORDER BY rowid").use {c->
            while(c.moveToNext()) {
                require(array.length()<100000){"Too many backup records; nothing was truncated"}
                array.put(JSONObject().apply {c.columnNames.forEachIndexed {i,key->
                    val value:Any=when(c.getType(i)){android.database.Cursor.FIELD_TYPE_NULL->JSONObject.NULL;android.database.Cursor.FIELD_TYPE_INTEGER->c.getLong(i);else->c.getString(i)}
                    budget.add(if(value is String)value.length else 0,1)
                    put(key,value)
                }})
            }
        };return array
    }
    private fun rawRows(table:String,budget:Budget=Budget()):JSONArray {
        val a=JSONArray()
        db.openHelper.readableDatabase.query("SELECT id,updatedAt${if(table=="practice_recovery_archives") ",archivedAt" else ""} FROM `$table` ORDER BY id").use {c->
            while(c.moveToNext()) {
                val id=c.getLong(0);val raw=BackupState.rawPayload(db,table,id);budget.add((raw.size.toLong()*4/3).toInt(),6)
                a.put(JSONObject().put("id",id).put("updatedAt",c.getLong(1)).put("rawBase64",Base64.encodeToString(raw,Base64.NO_WRAP)).put("sha256",BackupState.sha(raw)).apply {if(table=="practice_recovery_archives")put("archivedAt",c.getLong(2))})
            }
        };return a
    }
    private fun evidenceRows(budget:Budget):JSONArray {
        val a=JSONArray()
        db.openHelper.readableDatabase.query("SELECT id,payloadSha256,updatedAt,archivedAt,origin,classification,completionToken,rowid FROM recovery_evidence ORDER BY id").use {c->while(c.moveToNext()){
            val raw=BackupState.rawPayload(db,"recovery_evidence",c.getLong(7),"rawBytes","rowid");budget.add((raw.size.toLong()*4/3).toInt(),9)
            a.put(JSONObject().put("id",c.getString(0)).put("sha256",c.getString(1)).put("updatedAt",c.getLong(2)).put("archivedAt",c.getLong(3)).put("origin",c.getString(4)).put("classification",c.getString(5)).put("completionToken",if(c.isNull(6))JSONObject.NULL else c.getString(6)).put("rawBase64",Base64.encodeToString(raw,Base64.NO_WRAP)))
        }};return a
    }
    private suspend fun document():JSONObject=db.withTransaction {
        PersonalCatalogueBridge.install(db.openHelper.writableDatabase);BackupState.install(db.openHelper.writableDatabase)
        val budget=Budget()
        val local=db.practiceDao().localNow() ?: LocalAppState()
        fun section(data:JSONObject)=JSONObject().put("version",1).put("data",data).put("sha256",BackupJson.hash(data))
        val root=JSONObject().put("format","goldberg-backup").put("version",11).put("journalSchema",15).put("createdAt",System.currentTimeMillis())
        val journal=JSONObject();journalTables.forEach {journal.put(it,rows(it,budget))};canonicalTimingQuality(journal)
        val identities=JSONObject();identityTables.forEach {identities.put(it,rows(it,budget))}
        val pending=db.backupStateDao().state()?.takeIf{it.status=="pending"}
        val desired=pending?.let{BackupJson.parse(it.preferencesJson).also{o->require(BackupJson.hash(o)==it.preferencesSha256)}} ?: preferences.snapshot()
        val settings=desired.put("local",JSONObject().put("onboardingDone",local.onboardingDone).put("reminderEnabled",local.reminderEnabled).put("reminderHour",local.reminderHour).put("reminderMinute",local.reminderMinute)
            .put("tourVersion",local.tourVersion).put("tourCompleted",local.tourCompleted).put("tourSkipped",local.tourSkipped).put("tourSeenSteps",local.tourSeenSteps))
        root.put("sections",JSONObject().put("journal",section(journal)).put("identities",section(identities)).put("preferences",section(settings))
            .put("recovery",section(JSONObject().put("drafts",rawRows("practice_drafts",budget)).put("archives",rawRows("practice_recovery_archives",budget)).put("evidence",evidenceRows(budget)).put("completions",rows("practice_completion_evidence",budget)))))
        root.getJSONObject("sections").put("studio",section(StudioBackup.document {rows(it,budget)}))
        val activity=JSONObject();activityTables.forEach {activity.put(it,rows(it,budget))}
        root.getJSONObject("sections").put("activity",section(activity))
        // Movement progress and movement-session links are user data too; they are stored
        // separately from sessions (the link is an association, never a copy of the session).
        val movements=JSONObject().put("movement_progress",rows("movement_progress",budget))
            .put("movement_session_links",rows("movement_session_links",budget))
        root.getJSONObject("sections").put("movements",section(movements))
        root.put("sha256",BackupJson.hash(root));root
    }
    suspend fun export():String=withContext(Dispatchers.IO) {
        val document=document();BackupJson.encodedSize(document)
        java.io.ByteArrayOutputStream().use {out->BackupJson.write(document,out);out.toString("UTF-8")}
    }
    suspend fun exportTo(file:File):File=withContext(Dispatchers.IO){files.publish(file,document())}
    suspend fun exportSnapshot():File=exportTo(File(directory,"export-${UUID.randomUUID()}.json"))
    suspend fun receive(input:java.io.InputStream):File=withContext(Dispatchers.IO){files.receive(File(directory,"input-${UUID.randomUUID()}.json"),input)}
    private fun sections(root:JSONObject):Map<String,JSONObject> {
        BackupJson.keys(root,setOf("format","version","journalSchema","createdAt","sections","sha256"))
        require(root.getString("format")=="goldberg-backup" && ((root.integer("version")==5L && root.integer("journalSchema")==10L) || (root.integer("version")==6L && root.integer("journalSchema")==11L) || (root.integer("version")==7L && root.integer("journalSchema")==12L) || (root.integer("version")==8L && root.integer("journalSchema")==13L) || (root.integer("version")==9L && root.integer("journalSchema")==14L) || (root.integer("version")==10L && root.integer("journalSchema")==15L) || (root.integer("version")==11L && root.integer("journalSchema")==15L)) && root.integer("createdAt")>0)
        val expected=root.getString("sha256");root.remove("sha256")
        try {require(BackupJson.hash(root)==expected){"Backup integrity mismatch"}} finally {root.put("sha256",expected)}
        val sections=root.getJSONObject("sections");BackupJson.keys(sections,setOf("journal","identities","preferences","recovery") + (if(root.integer("version")>=6L)setOf("studio") else emptySet()) + (if(root.integer("version")>=7L)setOf("activity") else emptySet()) + (if(root.integer("version")>=10L)setOf("movements") else emptySet()))
        return sections.keys().asSequence().associateWith {key->
            val section=sections.getJSONObject(key);BackupJson.keys(section,setOf("version","sha256","data"));require(section.integer("version")==1L)
            section.getJSONObject("data").also {require(BackupJson.hash(it)==section.getString("sha256")){"Backup section integrity mismatch"}}
        }
    }
    private fun withSessionTitles(journal:JSONObject, addMissing:Boolean):JSONObject = JSONObject(journal.toString()).apply {
        if(addMissing) getJSONArray("sessions").objects().forEach { if(!it.has("sessionTitle")) it.put("sessionTitle", "") }
        canonicalTimingQuality(this)
    }
    /** Movement sessions written before the timing quality was corrected stored "Manual" with no
     *  measured timing, which is the journal's "Legacy" contract. Accept those backups and
     *  export the canonical value; rows with real timing data are left for strict validation. */
    private fun canonicalTimingQuality(journal:JSONObject) {
        val sessions=journal.optJSONArray("sessions") ?: return
        val intervals=journal.optJSONArray("session_intervals") ?: JSONArray()
        val measured=mutableSetOf<Long>()
        intervals.objects().forEach { row -> if(!row.isNull("sessionId")) measured+=row.integer("sessionId") }
        sessions.objects().forEach { session ->
            if(session.optString("timingQuality")!="Manual") return@forEach
            val legacyShape=session.optString("practiceMode")=="Manual" && session.isNull("elapsedMillis") &&
                session.isNull("detectedActiveMillis") && session.integer("id") !in measured
            if(legacyShape) session.put("timingQuality","Legacy")
        }
    }
    /** Validate and normalize movement links on a copy; the verified backup payload is never mutated.
     *  Pre-schema-16 backups have one session-level link per session without durationMillis; that
     *  link's credited time is the session duration, exactly as before. */
    private fun normalizedMovementLinks(movements:JSONObject, journal:JSONObject):JSONArray {
        val links=movements.getJSONArray("movement_session_links")
        val sessionDurations= mutableMapOf<Long,Long>()
        val sessions=journal.getJSONArray("sessions")
        for(i in 0 until sessions.length()) {val session=sessions.getJSONObject(i);sessionDurations[session.integer("id")]=session.integer("durationMillis")}
        val linked=mutableSetOf<String>();val normalized=JSONArray()
        for(i in 0 until links.length()) {val row=links.getJSONObject(i)
            val sessionId=row.integer("sessionId")
            val duration=if(row.has("durationMillis"))row.integer("durationMillis") else sessionDurations[sessionId] ?: 0L
            require(duration>=0 && row.getString("movementId").isNotBlank() && row.getString("workId").isNotBlank())
            require(linked.add("$sessionId:${row.getString("movementId")}") && sessionId in sessionDurations)
            normalized.put(JSONObject(row.toString()).put("durationMillis",duration))
        }
        return normalized
    }
    private fun raw(row:JSONObject):ByteArray {
        val encoded=row.getString("rawBase64");require(encoded.length<=MAX_BYTES)
        val decoded=Base64.decode(encoded,Base64.NO_WRAP)
        require(Base64.encodeToString(decoded,Base64.NO_WRAP)==encoded && BackupState.sha(decoded)==row.getString("sha256")){"Recovery byte integrity mismatch"}
        require(row.integer("updatedAt")>=0);return decoded
    }
    private fun insertRows(target:OpusDatabase,table:String,array:JSONArray,ignore:Boolean=false) {
        val sql=target.openHelper.writableDatabase
        val columns=sql.query("PRAGMA table_info(`$table`)").use {c->buildList {while(c.moveToNext())add(Triple(c.getString(1),c.getString(2),c.getInt(3)==1))}}
        require(array.length()<=100000)
        for(i in 0 until array.length()) {
            val row=array.getJSONObject(i);BackupJson.keys(row,columns.map{it.first}.toSet())
            val values=columns.map<Triple<String,String,Boolean>,Any?> {(key,type,required)->val v=row.get(key);when {v===JSONObject.NULL->{require(!required);null};type=="INTEGER"->{require(v is Long || v is Int);(v as Number).toLong()};else->{require(v is String);v}}}.toTypedArray()
            sql.execSQL("INSERT ${if(ignore)"OR IGNORE " else ""}INTO `$table` (${columns.joinToString {"`${it.first}`"}}) VALUES (${columns.joinToString {"?"}})",values)
        }
    }
    /** Weekly streaks are derived, not stored: every closed week is evaluated from the journal
     *  origin (`activity_settings.firstUseDay`) forward. Startup initializes that row with
     *  "today" before an import can run, and the activity rows were restored with
     *  INSERT OR IGNORE, so the imported origin was silently dropped and every week before the
     *  restore day became invisible — the reported "weekly streak missing after restore".
     *  Keep the earliest origin: imported history is evaluated again, and an installation that
     *  already practised never has its own history re-dated. The zone follows the origin that
     *  wins, because it is only metadata for weeks that have no immutable week record. */
    private suspend fun restoreActivityOrigin(sql:androidx.sqlite.db.SupportSQLiteDatabase, imported:JSONArray) {
        if(imported.length()==0)return
        val row=imported.getJSONObject(0)
        val day=java.time.LocalDate.parse(row.getString("firstUseDay"))
        val existing=db.activityDao().settings()
        when {
            existing==null -> sql.execSQL("INSERT OR REPLACE INTO activity_settings(id,firstUseDay,firstUseZoneId) VALUES(1,?,?)",arrayOf(row.getString("firstUseDay"),row.getString("firstUseZoneId")))
            day < java.time.LocalDate.parse(existing.firstUseDay) -> sql.execSQL("UPDATE activity_settings SET firstUseDay=?,firstUseZoneId=? WHERE id=1",arrayOf(row.getString("firstUseDay"),row.getString("firstUseZoneId")))
            else -> Unit // The destination origin is earlier or identical; keep its zone and history.
        }
        settleBetaWeek(sql,db.activityDao().settings())
    }
    /** The Weekly Goal is the user's own setting and must survive a restore. Activity rows are
     *  written with INSERT OR IGNORE so destination history is never duplicated or deleted, but
     *  that also dropped the imported goal whenever the destination already owned a row for the
     *  same Monday (a cleared installation always initializes one with the default). Here an
     *  explicitly imported goal wins for its own effective Monday, goals for other weeks are
     *  retained, and a backup without any goal row changes nothing (no reset to a default). */
    private suspend fun restoreActivityGoals(imported:JSONArray) {
        if(imported.length()==0)return
        val parsed=(0 until imported.length()).map { index->
            val row=imported.getJSONObject(index)
            val monday=java.time.LocalDate.parse(row.getString("effectiveMonday"))
            require(monday.dayOfWeek==java.time.DayOfWeek.MONDAY)
            WeeklyGoal(monday.toEpochDay(),row.integer("requiredSessions").toInt(),if(row.isNull("minutesGoal"))null else row.integer("minutesGoal").toInt())
        }
        val destination=db.activityDao().allGoals().map {
            WeeklyGoal(java.time.LocalDate.parse(it.effectiveMonday).toEpochDay(),it.requiredSessions,it.minutesGoal)
        }
        mergedGoals(destination,parsed).forEach { goal->
            db.activityDao().saveGoal(ActivityWeeklyGoal(java.time.LocalDate.ofEpochDay(goal.effectiveMonday).toString(),goal.sessions,goal.minutes))
        }
    }
    /** Only the week Activity actually started in can be a Beta Week. A cleared installation
     *  records its startup week as Beta, and INSERT OR IGNORE kept that flag when the import
     *  supplied older weeks, so the current week stayed neutral and its goal never counted
     *  towards the streak. Clearing a flag is metadata only: no entries, sessions or weeks are
     *  removed, and destination zones stay untouched. */
    private fun settleBetaWeek(sql:androidx.sqlite.db.SupportSQLiteDatabase, settings:ActivitySettings?) {
        val firstUse=settings?.let { runCatching { java.time.LocalDate.parse(it.firstUseDay) }.getOrNull() } ?: return
        val betaMonday=if(firstUse.dayOfWeek==java.time.DayOfWeek.MONDAY)null else firstUse.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)).toString()
        sql.execSQL("UPDATE activity_weeks SET beta=0 WHERE beta<>0 AND monday IS NOT ?",arrayOf(betaMonday))
    }
    /** Anchors the origin to the earliest restored practice day after import of a backup that
     *  predates Activity, so the derived weekly streak reflects the restored history instead of
     *  starting at the day the data was imported. */
    private suspend fun anchorActivityOrigin(sql:androidx.sqlite.db.SupportSQLiteDatabase) {
        val settings=db.activityDao().settings() ?: return
        val recorded=sql.query("SELECT MIN(practiceDay) FROM sessions WHERE practiceDay IS NOT NULL AND practiceDay<>''").use { if(it.moveToFirst()&&!it.isNull(0))it.getString(0) else null }
        val oldest=runCatching { recorded?.let { java.time.LocalDate.parse(it) } }.getOrNull()
            // Rows written before practiceDay existed still carry their completion instant.
            ?: sql.query("SELECT MIN(completedAt) FROM sessions WHERE completedAt>0").use { if(it.moveToFirst()&&!it.isNull(0))it.getLong(0) else null }
                ?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate() }
            ?: return
        if(oldest < java.time.LocalDate.parse(settings.firstUseDay)) sql.execSQL("UPDATE activity_settings SET firstUseDay=? WHERE id=1",arrayOf(oldest.toString()))
        settleBetaWeek(sql,db.activityDao().settings())
    }
    private suspend fun validateActivityRows(target:OpusDatabase) {
        fun date(value:String):java.time.LocalDate = java.time.LocalDate.parse(value).also { require(it.toString()==value) }
        fun zone(value:String) { require(java.time.ZoneId.of(value).id==value) }
        val dao=target.activityDao()
        val settings=dao.settings()
        require(settings==null || settings.id==1)
        settings?.let { date(it.firstUseDay);zone(it.firstUseZoneId) }
        dao.allGoals().forEach { goal ->
            require(date(goal.effectiveMonday).dayOfWeek==java.time.DayOfWeek.MONDAY)
            require(goal.requiredSessions in 1..7 && (goal.minutesGoal==null || goal.minutesGoal>0))
        }
        dao.weeks().forEach { week -> require(date(week.monday).dayOfWeek==java.time.DayOfWeek.MONDAY && week.firstObservedAt>0);zone(week.zoneId) }
        dao.allManualEntries().forEach { entry ->
            require(java.util.UUID.fromString(entry.id).toString()==entry.id)
            date(entry.activityDay);zone(entry.zoneId)
            require(entry.durationMillis in 60_000L..86_400_000L && entry.durationMillis%60_000L==0L && entry.createdAt>0)
        }
        val owned=dao.allOwnedCosmetics().associateBy { it.cosmeticId }
        require(owned.values.all { it.cosmeticId in ActivityCosmetics.byId && it.earnedAt>0 && (it.sourceWeekMonday==null || date(it.sourceWeekMonday).dayOfWeek==java.time.DayOfWeek.MONDAY) })
        dao.grants().forEach { grant ->
            require(date(grant.weekMonday).dayOfWeek==java.time.DayOfWeek.MONDAY && grant.grantedAt>0 && grant.acknowledgedAt>=0)
            // Claiming is what creates ownership, so only a claimed grant must have it. Requiring
            // it unconditionally rejected a backup while an earned reward was still unclaimed,
            // which made that export permanently impossible to import.
            if(grant.result=="COSMETIC") {
                require(grant.cosmeticId in ActivityCosmetics.byId)
                if(grant.acknowledgedAt>0) require(grant.cosmeticId?.let(owned::get)?.sourceWeekMonday==grant.weekMonday)
            } else require(grant.result=="COLLECTION_COMPLETE" && grant.cosmeticId==null)
        }
        dao.allLoadout().forEach { equipped -> require(equipped.category in ActivityCosmetics.all.map{it.category.name}.toSet() && equipped.cosmeticId in owned && ActivityCosmetics.byId[equipped.cosmeticId]?.category?.name==equipped.category) }
    }
    private fun insertRecovery(target:OpusDatabase,recovery:JSONObject,includeDraft:Boolean=true) {
        val sql=target.openHelper.writableDatabase
        for(table in listOf("drafts","archives")) {
            val array=recovery.getJSONArray(table)
            for(i in 0 until array.length()) {
                val row=array.getJSONObject(i);val bytes=raw(row)
                if(table=="drafts" && includeDraft) sql.execSQL("INSERT INTO practice_drafts VALUES(1,CAST(? AS TEXT),?)",arrayOf(bytes,row.integer("updatedAt")))
                if(table=="archives") sql.execSQL("INSERT INTO practice_recovery_archives(id,payload,updatedAt,archivedAt) VALUES(?,CAST(? AS TEXT),?,?)",arrayOf(row.integer("id"),bytes,row.integer("updatedAt"),row.integer("archivedAt")))
            }
        }
    }
    private suspend fun validate(root:JSONObject):String {
        if(root.integer("version") !in setOf(5L,6L,7L,8L,9L,10L,11L))return legacy.validate(root.toString())
        val s=sections(root);val settings=s.getValue("preferences")
        BackupJson.keys(settings,setOf("appearance","locale","previousMeteredConsent","local") + if(settings.has("navigation"))setOf("navigation") else emptySet())
        // Format 11 always writes both explicit layouts. Older backups may omit them and receive
        // the legacy-derived/default layout in PortablePreferences.validate.
        if (root.integer("version") >= 11L) {
            val appearance = settings.getJSONObject("appearance")
            require(appearance.has("homeLayout") && appearance.has("profileLayout")) { "Backup v11 requires layouts" }
        }
        val portable=JSONObject(settings.toString()).apply{remove("local")};PortablePreferences.validate(portable);PortablePreferences.validateNavigation(portable)
        val local=settings.getJSONObject("local");BackupJson.keys(local,setOf("onboardingDone","reminderEnabled","reminderHour","reminderMinute") + if(root.integer("version")>=8L)setOf("tourVersion","tourCompleted","tourSkipped","tourSeenSteps") else emptySet())
        require(local.get("onboardingDone") is Boolean && local.get("reminderEnabled") is Boolean && local.integer("reminderHour") in 0..23 && local.integer("reminderMinute") in 0..59)
        if(root.integer("version")>=8L) {
            val version=local.integer("tourVersion")
            val completed=local.get("tourCompleted") as? Boolean ?: error("Invalid tour completion state")
            val skipped=local.get("tourSkipped") as? Boolean ?: error("Invalid tour skip state")
            val seen=local.getString("tourSeenSteps").split(',').filter(String::isNotEmpty)
            require(version in 0..1 && local.getString("tourSeenSteps").length<=256 && seen.size<=TourRules.stepIds.size && seen.distinct()==seen && seen.all { it in TourRules.stepIds })
            require(!completed || seen.containsAll(TourRules.stepIds))
            require(!(completed && skipped) && (version != 0L || (!completed && !skipped && seen.isEmpty())))
        }
        val journal=s.getValue("journal");BackupJson.keys(journal,journalTables.toSet())
        // Reuse all historical semantic checks, without passing raw recovery bytes through strings.
        val legacyTables=withSessionTitles(journal, root.integer("version") < 9L).put("catalog_cache",JSONArray()).put("practice_recovery_archives",JSONArray())
        val summary=legacy.validateTables(legacyTables)
        val identities=s.getValue("identities");BackupJson.keys(identities,identityTables.toSet())
        val recovery=s.getValue("recovery");BackupJson.keys(recovery,setOf("drafts","archives","evidence","completions"))
        val drafts=recovery.getJSONArray("drafts");require(drafts.length()<=1)
        for(i in 0 until drafts.length()){val row=drafts.getJSONObject(i);BackupJson.keys(row,setOf("id","updatedAt","rawBase64","sha256"));require(row.integer("id")==1L);raw(row)}
        val archives=recovery.getJSONArray("archives");for(i in 0 until archives.length()){val row=archives.getJSONObject(i);BackupJson.keys(row,setOf("id","updatedAt","archivedAt","rawBase64","sha256"));require(row.integer("id")>0 && row.integer("archivedAt")>0);raw(row)}
        val evidence=recovery.getJSONArray("evidence");val ids=mutableSetOf<String>()
        for(i in 0 until evidence.length()) {val row=evidence.getJSONObject(i);BackupJson.keys(row,setOf("id","rawBase64","sha256","updatedAt","archivedAt","origin","classification","completionToken"));require(ids.add(row.getString("id")) && row.getString("id").matches(Regex("[a-f0-9]{64}")) && row.integer("archivedAt")>0 && row.getString("origin").isNotBlank() && row.getString("classification").isNotBlank());raw(row);require(row.isNull("completionToken") || row.getString("completionToken").length in 1..256)}
        val movements=s["movements"]
        val normalizedLinks=movements?.let { data->
            BackupJson.keys(data,setOf("movement_progress","movement_session_links"))
            val progress=data.getJSONArray("movement_progress");val seen=mutableSetOf<String>()
            for(i in 0 until progress.length()) {val row=progress.getJSONObject(i)
                require(seen.add(row.getString("movementId")) && row.getString("movementId").isNotBlank() && row.getString("workId").isNotBlank() && row.integer("updatedAt")>=0)
                require(row.getString("status") in LearningStatus.entries.map{it.name})}
            normalizedMovementLinks(data,journal)
        }
        val stage=Room.inMemoryDatabaseBuilder(context,OpusDatabase::class.java).build()
        try {
            stage.withTransaction {
                legacy.insert(stage,legacyTables)
                for(table in identityTables)insertRows(stage,table,identities.getJSONArray(table))
                insertRows(stage,"practice_completion_evidence",recovery.getJSONArray("completions"))
                insertRecovery(stage,recovery)
                s["studio"]?.let {studio->val data=StudioBackup.tables(studio);StudioSchema.tables.forEach {table->insertRows(stage,table,data.getJSONArray(table))}}
                s["activity"]?.let {activity->val sanitized=ActivityBackupSanitizer.sanitize(activity);activityTables.forEach {table->insertRows(stage,table,sanitized.getJSONArray(table))};validateActivityRows(stage)}
                movements?.let {data->insertRows(stage,"movement_progress",data.getJSONArray("movement_progress"));insertRows(stage,"movement_session_links",requireNotNull(normalizedLinks))}
            }
            if(s.containsKey("studio")) StudioBackup.validate(stage)
            val uuids=mutableSetOf<String>()
            stage.openHelper.readableDatabase.query("SELECT canonicalId,kind,provider,identityKey FROM personal_catalogue_identities").use {c->while(c.moveToNext()){
                require(UUID.fromString(c.getString(0)).toString()==c.getString(0) && uuids.add(c.getString(0)))
                require(c.getString(1) in setOf("work","arrangement","artist","album","release","recording","collection") && c.getString(2).matches(Regex("[a-z][a-z0-9-]{0,31}")) && c.getString(3).length in 1..1024)
            }}
            stage.openHelper.readableDatabase.query("SELECT a.role,i.kind FROM personal_catalogue_anchors a JOIN personal_catalogue_identities i ON i.identityKey=a.identityKey").use {c->while(c.moveToNext()){val role=c.getString(0);val kind=c.getString(1);require(if(role=="work")kind in setOf("work","arrangement") else role==kind)}}
            for((table,type,key) in listOf(Triple("pieces","piece","CAST(id AS TEXT)"),Triple("sessions","session","CAST(id AS TEXT)"),Triple("session_parts","part","CAST(id AS TEXT)"),Triple("session_piece_links","link","CAST(sessionId AS TEXT)||':'||pieceId"),Triple("favorite_composers","favorite","composerId"),Triple("saved_recordings","recording","CAST(id AS TEXT)"))) {
                val role=if(type=="favorite")"artist" else "work"
                stage.openHelper.readableDatabase.query("SELECT $key FROM $table").use{c->while(c.moveToNext()) {
                    val value=c.getString(0)
                    // A custom composer has no catalogue identity anchor by design.
                    if(type=="favorite" && FavoriteComposers.isCustom(value)) continue
                    require(stage.personalCatalogueDao().anchors(type,value).any{it.role==role})
                }}
            }
            val state=identities.getJSONArray("personal_catalogue_state");require(state.length()==1 && state.getJSONObject(0).integer("id")==1L)
            require(UUID.fromString(state.getJSONObject(0).getString("scope")).toString()==state.getJSONObject(0).getString("scope"))
            stage.openHelper.readableDatabase.query("SELECT ownerType,ownerId,role FROM personal_catalogue_anchors").use {c->while(c.moveToNext()){
                require(c.getString(0) in setOf("piece","session","part","link","favorite","recording") && c.getString(1).isNotBlank() && c.getString(2) in setOf("work","artist","arrangement","album","release","recording","collection"))
            }}
            stage.openHelper.readableDatabase.query("SELECT token,durationMillis FROM practice_completion_evidence").use {c->while(c.moveToNext())require(c.getString(0).length in 1..256 && c.getLong(1)>=0)}
            stage.dao().allSessions().forEach {session->session.completionToken?.let {token->require(token.length in 1..256 && stage.backupStateDao().completed(token).any{it.durationMillis==session.durationMillis})}}
            stage.openHelper.readableDatabase.query("PRAGMA foreign_key_check").use {require(!it.moveToFirst())}
        } finally {stage.close()}
        return summary
    }
    suspend fun validate(raw:String):String=withContext(Dispatchers.IO){validate(BackupJson.parse(raw))}
    suspend fun validate(file:File):String=withContext(Dispatchers.IO){validate(BackupJson.parse(file))}
    suspend fun restore(raw:String) { val file=receive(raw.byteInputStream(Charsets.UTF_8));restore(file) }
    suspend fun restore(file:File)=restoreRoot(withContext(Dispatchers.IO){BackupJson.parse(file)})
    private suspend fun restoreRoot(root:JSONObject)=withContext(Dispatchers.IO){gate.withLock {
        var currentPhase="validation"
        var transactionStarted=false
        var transactionCommitted=false
        try {
        validate(root);phase("validated")
        currentPhase="destination availability"
        require(db.studioDao().allAudio().none { it.state in setOf("Preparing","Recording","Finalizing","Deleting") }) { "Stop recording and finish pending deletion before restore" }
        require(db.backupStateDao().state()?.status!="pending"){"Journal already restored; finish pending settings before another import"}
        // Immutable complete destination snapshot precedes replacement, including unknown bytes.
        currentPhase="destination recovery snapshot"
        val previous=exportSnapshot();phase("destination_preserved")
        val source=files.publish(File(directory,"import-${BackupJson.hash(root)}.json"),root)
        val sourceHash=BackupJson.hash(root)
        val isStructured=root.integer("version") in setOf(5L,6L,7L,8L,9L,10L,11L)
        val sections=if(isStructured)sections(root) else emptyMap()
        currentPhase="database transaction: destination retention"
        transactionStarted=true
        db.withTransaction {
            val sql=db.openHelper.writableDatabase
            val originalUnlocks=db.experienceDao().allUnlocks()
            val oldDraft=BackupState.rawDraft(db)
            val oldArchives=rawRows("practice_recovery_archives")
            val oldLocal=db.practiceDao().localNow() ?: LocalAppState()
            val oldIdentityContext=JSONObject();identityTables.forEach{oldIdentityContext.put(it,rows(it))}
            val oldScope=sql.query("SELECT scope FROM personal_catalogue_state WHERE id=1").use{c->if(c.moveToFirst())c.getString(0) else "legacy"}
            oldDraft?.let{BackupState.preserve(db,it.first,it.second,"destination:$oldScope","replaced_destination")}
            if(oldDraft!=null || oldArchives.length()>0 || oldIdentityContext.getJSONArray("personal_catalogue_identities").length()>0) BackupState.preserve(db,oldIdentityContext.toString().toByteArray(Charsets.UTF_8),0,"destination-context:$oldScope","identity_context")
            PersonalCatalogueBridge.suspendCapture(sql)
            sql.execSQL("DELETE FROM personal_catalogue_anchors");if(isStructured)sql.execSQL("DELETE FROM personal_catalogue_identities");sql.execSQL("DELETE FROM personal_catalogue_state")
            sql.execSQL("DELETE FROM movement_session_links");sql.execSQL("DELETE FROM movement_progress")
            tables.asReversed().forEach {sql.execSQL("DELETE FROM `$it`")};sql.execSQL("DELETE FROM practice_drafts")
            if(isStructured) {
                currentPhase="database transaction: journal"
                val journal=withSessionTitles(sections.getValue("journal"), root.integer("version") < 9L).put("catalog_cache",JSONArray()).put("practice_recovery_archives",JSONArray())
                legacy.insert(db,journal)
                currentPhase="database transaction: personal identities"
                for(table in identityTables)insertRows(db,table,sections.getValue("identities").getJSONArray(table))
                currentPhase="database transaction: activity"
                sections["activity"]?.let { activity ->
                    val sanitized=ActivityBackupSanitizer.sanitize(activity)
                    activityTables.forEach { table ->
                        val values=sanitized.getJSONArray(table)
                        for(index in 0 until values.length()) insertRows(db,table,JSONArray().put(values.getJSONObject(index)),ignore=true)
                    }
                    restoreActivityOrigin(sql,sanitized.getJSONArray("activity_settings"))
                    restoreActivityGoals(sanitized.getJSONArray("activity_weekly_goals"))
                }
                currentPhase="database transaction: recovery"
                val recovery=sections.getValue("recovery")
                for(i in 0 until recovery.getJSONArray("completions").length()) {
                    val row=recovery.getJSONArray("completions").getJSONObject(i);db.backupStateDao().completed(CompletionEvidence(row.getString("token"),row.integer("durationMillis")))
                }
                insertRecovery(db,recovery)
                currentPhase="database transaction: movements"
                sections["movements"]?.let {movements->
                    insertRows(db,"movement_progress",movements.getJSONArray("movement_progress"))
                    insertRows(db,"movement_session_links",normalizedMovementLinks(movements,sections.getValue("journal")))
                }
                for(i in 0 until recovery.getJSONArray("evidence").length()) {
                    val row=recovery.getJSONArray("evidence").getJSONObject(i)
                    var evidence=RecoveryEvidence(row.getString("id"),raw(row),row.getString("sha256"),row.integer("updatedAt"),row.integer("archivedAt"),row.getString("origin"),row.getString("classification"),if(row.isNull("completionToken"))null else row.getString("completionToken"))
                    // Metadata and chunked payload avoid CursorWindow failures for large evidence.
                    val existing=sql.query("SELECT rowid,payloadSha256,updatedAt,archivedAt,origin,classification,completionToken FROM recovery_evidence WHERE id=?",arrayOf(evidence.id)).use {c->
                        if(!c.moveToFirst()) null else RecoveryEvidence(evidence.id,BackupState.rawPayload(db,"recovery_evidence",c.getLong(0),"rawBytes","rowid"),c.getString(1),c.getLong(2),c.getLong(3),c.getString(4),c.getString(5),if(c.isNull(6))null else c.getString(6))
                    }
                    if(existing!=null && (!existing.rawBytes.contentEquals(evidence.rawBytes) || existing.updatedAt!=evidence.updatedAt || existing.archivedAt!=evidence.archivedAt || existing.origin!=evidence.origin || existing.classification!=evidence.classification || existing.completionToken!=evidence.completionToken)) {
                        evidence=evidence.copy(id=BackupState.sha((row.toString()+evidence.id).toByteArray()),origin="conflicting-id:${evidence.id}:${evidence.origin}")
                    }
                    db.backupStateDao().evidence(evidence)
                }
                val settings=sections.getValue("preferences");val local=settings.getJSONObject("local")
                val tour=if(root.integer("version")>=8L) oldLocal.copy(tourVersion=local.getInt("tourVersion"),tourCompleted=local.getBoolean("tourCompleted"),tourSkipped=local.getBoolean("tourSkipped"),tourSeenSteps=local.getString("tourSeenSteps")) else oldLocal
                db.practiceDao().local(tour.copy(onboardingDone=local.getBoolean("onboardingDone"),reminderEnabled=local.getBoolean("reminderEnabled"),reminderHour=local.getInt("reminderHour"),reminderMinute=local.getInt("reminderMinute"),generation=Math.addExact(oldLocal.generation,1),lastReminderDay=""))
                val portable=JSONObject(settings.toString()).apply{remove("local")};val json=portable.toString()
                db.backupStateDao().state(BackupRestoreState(generation=UUID.randomUUID().toString(),preferencesJson=json,preferencesSha256=BackupJson.hash(portable),status="pending",sourceSha256=sourceHash,previousSnapshot=previous.name))
            } else {
                currentPhase="database transaction: historical journal"
                legacy.insert(db,legacy.parse(root.toString()))
                sql.execSQL("INSERT INTO personal_catalogue_state VALUES(1,?)",arrayOf(UUID.randomUUID().toString()))
            }
            // Also sanitize destination rows so an older local profile cannot keep a retired symbol.
            ActivityRepository.sanitizeRemovedCosmetics(sql)
            // Journal formats written before Activity existed carry no history origin.
            if(!sections.containsKey("activity")) anchorActivityOrigin(sql)
            db.experienceDao().unlock(originalUnlocks) // Permanent awards survive restoring an older journal.
            currentPhase="database transaction: studio records"
            if(root.integer("version")>=6L) StudioBackup.merge(db,sections.getValue("studio"),audioDirectory)
            // Old imported awards are history; an absent notice never means a fresh unlock.
            db.openHelper.writableDatabase.execSQL("INSERT OR IGNORE INTO badge_notices SELECT achievementId,unlockedAt,unlockedAt FROM badge_unlocks")
            // Destination archives remain alongside imported archives; retain original IDs in evidence.
            for(i in 0 until oldArchives.length()) {
                val row=oldArchives.getJSONObject(i);val raw=raw(row)
                BackupState.preserve(db,raw,row.integer("updatedAt"),"destination-archive:${row.integer("id")}:${row.integer("archivedAt")}","retained_archive")
                sql.execSQL("INSERT INTO practice_recovery_archives(payload,updatedAt,archivedAt) SELECT CAST(? AS TEXT),?,? WHERE NOT EXISTS(SELECT 1 FROM practice_recovery_archives WHERE CAST(payload AS BLOB)=? AND updatedAt=? AND archivedAt=?)",arrayOf(raw,row.integer("updatedAt"),row.integer("archivedAt"),raw,row.integer("updatedAt"),row.integer("archivedAt")))
            }
            BackupState.rawDraft(db)?.let {(raw,updated)->
                val decoded=runCatching{PracticeRepository.decode(raw.toString(Charsets.UTF_8))}.getOrNull()
                val completions=decoded?.let{db.backupStateDao().completed(it.token)}.orEmpty()
                val conflict=decoded!=null && completions.any{it.durationMillis!=decoded.elapsed}
                val classification=when {decoded==null->"unreadable";conflict->"token_conflict";completions.isNotEmpty()->"already_completed";else->"imported_paused"}
                BackupState.preserve(db,raw,updated,"import:${BackupJson.hash(root)}",classification,decoded?.token)
                if(classification=="already_completed")db.practiceDao().clearDraft()
            }
            PersonalCatalogueBridge.install(sql);BackupState.install(sql);PersonalCatalogueBridge.reserveRestoredOwnerIds(sql)
            currentPhase="database transaction: commit"
            phase("before_commit")
        }
        transactionCommitted=true
        currentPhase="post-commit invalidation and preference replay"
        db.invalidationTracker.refreshAsync();phase("after_commit")
        replayUnlocked()
        } catch(error:Exception) {
            android.util.Log.e("BackupRestore", "Restore failed at $currentPhase; transactionStarted=$transactionStarted; transactionCommitted=$transactionCommitted", error)
            throw error
        }
    }}
    suspend fun replayPendingPreferences()=withContext(Dispatchers.IO){gate.withLock {replayUnlocked()}}
    private suspend fun replayUnlocked() {
        val state=db.backupStateDao().state() ?: return
        if(state.status!="pending")return
        val settings=BackupJson.parse(state.preferencesJson);require(BackupJson.hash(settings)==state.preferencesSha256)
        phase("before_preferences");preferences.apply(settings);phase("after_preferences")
        db.withTransaction {check(db.backupStateDao().state()?.generation==state.generation);db.backupStateDao().state(state.copy(status="applied"));phase("before_ack")}
        phase("applied")
    }
}
