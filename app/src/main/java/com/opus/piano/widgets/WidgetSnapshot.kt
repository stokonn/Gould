package com.opus.piano.widgets

import android.content.Context
import androidx.room.withTransaction
import com.opus.piano.OpusApplication
import com.opus.piano.data.ActivityWeeklyGoal
import com.opus.piano.data.MovementSessionLink
import com.opus.piano.data.PracticeInsights
import com.opus.piano.data.PracticeLaunchTarget
import com.opus.piano.data.PracticeRepository
import com.opus.piano.data.PracticeSession
import com.opus.piano.data.ProfileSettings
import com.opus.piano.data.SessionPart
import com.opus.piano.data.catalogue.ComposerCatalogues
import com.opus.piano.data.catalogue.practiceMovements
import com.opus.piano.preferences.Appearance
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Disposable, non-sensitive display cache. Never a journal, audio or identity backup. */
data class WidgetSnapshot(
    val generatedAt: Long, val zone: String, val week: WidgetWeek, val year: WidgetYear,
    val practice: WidgetPractice, val theme: String, val typography: String,
    val accent: String, val cards: String,
    val today: WidgetDay? = null,
    val goal: WidgetGoal? = null,
    val continueTarget: WidgetContinue? = null,
) {
    val appearance get() = Appearance(accent = accent, cards = cards)
}

class WidgetSnapshotStore(context: Context) {
    private val prefs = context.getSharedPreferences("gould-widget-snapshot-v1", Context.MODE_PRIVATE)
    fun read(): WidgetSnapshot? = runCatching {
        val raw = prefs.getString("display", null) ?: return null
        require(raw.length <= 32 * 1024)
        val json = JSONObject(raw)
        fun integer(key: String): Long { val value = json.get(key); require(value is Int || value is Long); return (value as Number).toLong() }
        val version = integer("version").toInt()
        require(version in 2..3)
        val values = json.getJSONArray("days"); require(values.length() == 7)
        val monday = LocalDate.parse(json.getString("monday")); require(widgetMonday(monday) == monday)
        val count = integer("sessions"); require(count in 0..Int.MAX_VALUE.toLong())
        val week = WidgetWeek(monday, (0..6).map {
            val value = values.get(it); require(value is Int || value is Long); (value as Number).toLong()
        }, count.toInt()); week.total
        val yearValue = integer("year"); require(yearValue in 1..9999)
        val yearDays = json.getJSONArray("yearDays"); require(yearDays.length() == java.time.Year.of(yearValue.toInt()).length())
        val yearSessionCount = integer("yearSessions"); require(yearSessionCount in 0..Int.MAX_VALUE.toLong())
        val year = WidgetYear(yearValue.toInt(), (0 until yearDays.length()).map { index ->
            val value = yearDays.get(index); require(value is Int || value is Long); (value as Number).toLong()
        }, yearSessionCount.toInt())
        val mode = json.getString("practice"); require(mode in listOf("ready", "active", "draft", "review", "recovery"))
        val theme = json.getString("theme"); require(theme in listOf("System", "Light", "Dark"))
        val typography = json.getString("typography"); require(typography in listOf("Editorial", "System"))
        val accent = json.getString("accent"); require(accent in com.opus.piano.preferences.AppearanceRules.accents)
        val cards = com.opus.piano.preferences.AppearanceRules.canonicalCardStyle(json.getString("cards"))
            ?: com.opus.piano.preferences.AppearanceRules.DEFAULT_CARD_STYLE
        val zone = json.getString("zone"); ZoneId.of(zone)
        val created = integer("generated"); require(created > 0)
        require(json.get("title") is String && json.get("free") is Boolean)
        val practice = WidgetPractice(mode, json.getString("title").take(500), json.getBoolean("free"))
        val today = if (version >= 3) {
            val value = json.get("today")
            if (value == JSONObject.NULL) null else {
                require(value is JSONObject)
                val date = LocalDate.parse(value.getString("date"))
                require(widgetMonday(date) == monday)
                val millis = value.getLong("millis"); require(millis >= 0)
                val sessions = value.getInt("sessions"); require(sessions >= 0)
                WidgetDay(date, millis, sessions)
            }
        } else null
        val goal = if (version >= 3) {
            val value = json.get("goal")
            if (value == JSONObject.NULL) null else {
                require(value is JSONObject)
                val targetSessions = value.getInt("sessionsTarget"); require(targetSessions in 1..7)
                val targetMinutes = if (value.isNull("minutesTarget")) null else value.getInt("minutesTarget").also { require(it > 0) }
                val currentSessions = value.getInt("sessions"); require(currentSessions >= 0)
                val currentMinutes = value.getLong("minutes"); require(currentMinutes >= 0)
                val met = value.getBoolean("met")
                WidgetGoal(targetSessions, targetMinutes, currentSessions, currentMinutes, met)
            }
        } else null
        val continueTarget = if (version >= 3) {
            val value = json.get("continue")
            if (value == JSONObject.NULL) null else {
                require(value is JSONObject)
                val kind = value.getString("kind"); require(kind in setOf("piece", "movement"))
                val title = value.getString("title").take(500); require(title.isNotBlank())
                val subtitle = value.optString("subtitle", "").take(500)
                val pieceId = if (value.isNull("pieceId")) null else value.getLong("pieceId").also { require(it > 0) }
                val workId = value.optString("workId", "").takeIf { it.isNotBlank() }
                val movementId = value.optString("movementId", "").takeIf { it.isNotBlank() }
                val total = value.getLong("totalMillis"); require(total >= 0)
                val last = value.getLong("lastMillis"); require(last >= 0)
                if (kind == "piece") require(pieceId != null) else require(workId != null && movementId != null)
                WidgetContinue(kind, title, subtitle, pieceId, workId, movementId, total, last)
            }
        } else null
        WidgetSnapshot(created, zone, week, year, practice, theme, typography, accent, cards, today, goal, continueTarget)
    }.getOrNull()
    fun write(snapshot: WidgetSnapshot) {
        val today = snapshot.today?.let {
            JSONObject().put("date", it.date.toString()).put("millis", it.durationMillis).put("sessions", it.sessions)
        } ?: JSONObject.NULL
        val goal = snapshot.goal?.let {
            JSONObject().put("sessionsTarget", it.sessionsTarget)
                .put("minutesTarget", it.minutesTarget ?: JSONObject.NULL)
                .put("sessions", it.sessions)
                .put("minutes", it.minutes)
                .put("met", it.met)
        } ?: JSONObject.NULL
        val continueTarget = snapshot.continueTarget?.let {
            JSONObject().put("kind", it.kind).put("title", it.title).put("subtitle", it.subtitle)
                .put("pieceId", it.pieceId ?: JSONObject.NULL)
                .put("workId", it.workId ?: JSONObject.NULL)
                .put("movementId", it.movementId ?: JSONObject.NULL)
                .put("totalMillis", it.totalMillis).put("lastMillis", it.lastSessionMillis)
        } ?: JSONObject.NULL
        val raw = JSONObject().put("version", 3).put("generated", snapshot.generatedAt).put("zone", snapshot.zone)
            .put("monday", snapshot.week.monday.toString()).put("days", JSONArray(snapshot.week.credited))
            .put("sessions", snapshot.week.sessions).put("year", snapshot.year.year)
            .put("yearDays", JSONArray(snapshot.year.days)).put("yearSessions", snapshot.year.sessions)
            .put("practice", snapshot.practice.mode)
            .put("title", snapshot.practice.title).put("free", snapshot.practice.freePractice)
            .put("theme", snapshot.theme).put("typography", snapshot.typography).put("accent", snapshot.accent)
            .put("cards", com.opus.piano.preferences.AppearanceRules.canonicalCardStyle(snapshot.cards)
                ?: com.opus.piano.preferences.AppearanceRules.DEFAULT_CARD_STYLE)
            .put("today", today).put("goal", goal).put("continue", continueTarget)
        check(prefs.edit().putString("display", raw.toString()).commit())
    }
}

/** One persisted transaction, independent of the capture pipeline and expanded attribution. */
internal suspend fun loadWidgetSnapshot(app: com.opus.piano.AppContainer, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): WidgetSnapshot {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val monday = widgetMonday(today)
    val live = app.currentPracticeForWidgets()?.state?.value
    val appearance = app.appearance.current()
    // Catalogue assets are read-only reference data. A parse failure only makes movement
    // targets unavailable; the piece/ordinary practice history still resolves.
    val catalogues = runCatching { ComposerCatalogues.load(app.context) }.getOrNull()
    val resolvedMovements = mutableMapOf<Pair<String, String>, WidgetMovementInfo?>()
    fun movementInfo(workId: String, movementId: String): WidgetMovementInfo? =
        resolvedMovements.getOrPut(workId to movementId) {
            val catalogue = catalogues?.catalogueOfWork(workId) ?: return@getOrPut null
            val work = catalogue.work(workId) ?: return@getOrPut null
            val movement = work.practiceMovements.firstOrNull { it.id == movementId } ?: return@getOrPut null
            WidgetMovementInfo(movement.title, work.title, catalogue.composer.name)
        }
    return app.database.withTransaction {
        val dao = app.database.dao()
        val settings = app.database.personalDao().getSettings() ?: ProfileSettings()
        val sessions = app.database.practiceDao().widgetSessions(monday.toString(), monday.plusDays(6).toString(),
            monday.atStartOfDay(zone).toInstant().toEpochMilli(), monday.plusDays(7).atStartOfDay(zone).toInstant().toEpochMilli())
        val manualEntries = app.database.activityDao().allManualEntries()
        val yearStart = LocalDate.of(today.year, 1, 1)
        val yearEnd = LocalDate.of(today.year, 12, 31)
        val yearSessions = app.database.practiceDao().widgetSessions(yearStart.toString(), yearEnd.toString(),
            yearStart.atStartOfDay(zone).toInstant().toEpochMilli(), yearEnd.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
        val week = widgetWeek(sessions, today, zone, manualEntries)
        val day = widgetDay(sessions, today, zone, manualEntries)
        val goals = app.database.activityDao().allGoals()
        val allPieces = dao.allPieces()
        val allSessions: List<PracticeSession> = dao.allSessions()
        val parts: List<SessionPart> = app.database.personalDao().allParts()
        val links: List<MovementSessionLink> = app.database.movementDao().links()
        val raw = app.database.practiceDao().draft()
        val decoded = raw?.let { runCatching { PracticeRepository.decode(it.payload) } }
        val practice = widgetPractice(live, decoded?.getOrNull(), decoded?.isFailure == true)
        val continueTarget = if (practice.mode == "ready") {
            widgetContinueTarget(allPieces, allSessions, parts, links, ::movementInfo)
        } else null
        WidgetSnapshot(now, zone.id, week,
            widgetYear(yearSessions, today, zone, manualEntries), practice,
            settings.theme, settings.typography, appearance.accent, appearance.cards,
            today = day, goal = widgetGoal(goals, monday, week), continueTarget = continueTarget)
    }
}

/** Launch payload for one validated Continue target; never carries free-text state changes. */
internal fun WidgetContinue.toLaunchTarget(): PracticeLaunchTarget =
    if (kind == "piece") PracticeLaunchTarget(pieceId = pieceId)
    else PracticeLaunchTarget(workId = workId, movementId = movementId)
