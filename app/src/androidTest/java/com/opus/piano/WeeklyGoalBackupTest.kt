package com.opus.piano

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.opus.piano.data.ActivityRepository
import com.opus.piano.data.ActivityWeeklyGoal
import com.opus.piano.data.BackupRepository
import com.opus.piano.data.ManualActivityEntry
import com.opus.piano.data.OpusDatabase
import com.opus.piano.data.PersonalCatalogueBridge
import com.opus.piano.data.backup.BackupJson
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.UUID

/** The user's Weekly Goal is a personal setting that must survive export → import. These cases
 *  pin the confirmed precedence: a goal explicitly present in the backup wins for its own
 *  effective Monday, destination goals for other weeks are retained, and a backup that predates
 *  weekly goals never resets the destination to the default. */
@RunWith(AndroidJUnit4::class)
class WeeklyGoalBackupTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val zone: ZoneId = ZoneId.systemDefault()
    private val today: LocalDate = LocalDate.parse("2026-11-18")
    private val thisMonday: LocalDate = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    private val opened = mutableListOf<OpusDatabase>()
    private val scratch = File(context.cacheDir, "goal-restore-${UUID.randomUUID()}")

    private fun database(name: String) = Room.databaseBuilder(context, OpusDatabase::class.java, name)
        .addCallback(PersonalCatalogueBridge.callback).build().also { opened += it }

    @After fun cleanup() {
        opened.forEach { runCatching { it.close() } }
        opened.clear()
        scratch.deleteRecursively()
    }

    private suspend fun export(db: OpusDatabase): String =
        BackupRepository(context, db, storageDirectory = File(scratch, "source")).export()

    private suspend fun importInto(target: OpusDatabase, raw: String) {
        BackupRepository(context, target, storageDirectory = File(scratch, "target")).restore(raw)
    }

    private fun entry(day: LocalDate, id: String = UUID.randomUUID().toString()) =
        ManualActivityEntry(id, day.toString(), zone.id, 20 * 60_000L, 1)

    @Test fun freshRestoreKeepsTheExportedWeeklyGoal() = runBlocking {
        val source = database("goal-source-${UUID.randomUUID()}.db")
        ActivityRepository(source).refresh(thisMonday, zone, now = 1)
        source.activityDao().saveGoal(ActivityWeeklyGoal(thisMonday.toString(), 5, 40))
        val exported = ActivityRepository(source).refresh(today, zone, now = 2)
        assertEquals(5, exported.goal.sessions)
        assertEquals(40, exported.goal.minutes)

        val raw = export(source)

        // A cleared installation initializes the current Monday with the default goal of 3.
        val target = database("goal-target-${UUID.randomUUID()}.db")
        val before = ActivityRepository(target).refresh(today, zone, now = 3)
        assertEquals("Destination starts from the default goal", 3, before.goal.sessions)

        importInto(target, raw)

        val restored = ActivityRepository(target).refresh(today, zone, now = 4)
        assertEquals(5, restored.goal.sessions)
        assertEquals(40, restored.goal.minutes)
        assertEquals(
            listOf(ActivityWeeklyGoal(thisMonday.toString(), 5, 40)),
            target.activityDao().allGoals(),
        )
    }

    @Test fun importedGoalWinsWhileUnrelatedDestinationHistoryStaysIntact() = runBlocking {
        val source = database("goal-merge-src-${UUID.randomUUID()}.db")
        ActivityRepository(source).refresh(thisMonday, zone, now = 1)
        source.activityDao().saveGoal(ActivityWeeklyGoal(thisMonday.toString(), 5, null))

        val target = database("goal-merge-dst-${UUID.randomUUID()}.db")
        ActivityRepository(target).refresh(today, zone, now = 2)
        target.activityDao().saveGoal(ActivityWeeklyGoal(thisMonday.toString(), 6, null))
        val preserved = entry(today.minusDays(1))
        target.activityDao().addManualEntry(preserved)

        importInto(target, export(source))

        assertEquals(5, ActivityRepository(target).refresh(today, zone, now = 3).goal.sessions)
        assertEquals("Destination activity rows are never deleted by a restore", preserved, target.activityDao().manualEntry(preserved.id))
    }

    @Test fun olderBackupWithoutActivitySectionNeverResetsTheGoal() = runBlocking {
        val source = database("goal-legacy-${UUID.randomUUID()}.db")
        ActivityRepository(source).refresh(thisMonday, zone, now = 1)
        val document = JSONObject(export(source))
        val sections = document.getJSONObject("sections")
        sections.remove("activity")
        // A genuine v6 backup predates movements (v10); remove the newer section so the
        // synthetic legacy document has the exact contracted shape for version 6.
        sections.remove("movements")
        val preferences = sections.getJSONObject("preferences")
        val portable = preferences.getJSONObject("data")
        val local = portable.getJSONObject("local")
        listOf("tourVersion", "tourCompleted", "tourSkipped", "tourSeenSteps").forEach { local.remove(it) }
        preferences.put("sha256", BackupJson.hash(portable))
        document.put("version", 6)
        document.put("journalSchema", 11)
        document.remove("sha256")
        document.put("sha256", BackupJson.hash(document))

        val target = database("goal-legacy-dst-${UUID.randomUUID()}.db")
        ActivityRepository(target).refresh(today, zone, now = 2)
        target.activityDao().saveGoal(ActivityWeeklyGoal(thisMonday.toString(), 4, 25))

        importInto(target, document.toString())

        val after = ActivityRepository(target).refresh(today, zone, now = 3)
        assertEquals("An absent goal is not an instruction to reset", 4, after.goal.sessions)
        assertEquals(25, after.goal.minutes)
    }

    @Test fun unsupportedGoalValueIsRejectedBeforeAnyWrite() = runBlocking {
        val source = database("goal-invalid-${UUID.randomUUID()}.db")
        ActivityRepository(source).refresh(thisMonday, zone, now = 1)
        val document = JSONObject(export(source))
        val data = document.getJSONObject("sections").getJSONObject("activity").getJSONObject("data")
        val goals = data.getJSONArray("activity_weekly_goals")
        goals.getJSONObject(0).put("requiredSessions", 9)
        val section = document.getJSONObject("sections").getJSONObject("activity")
        section.put("sha256", BackupJson.hash(data))
        document.remove("sha256")
        document.put("sha256", BackupJson.hash(document))

        val target = database("goal-invalid-dst-${UUID.randomUUID()}.db")
        ActivityRepository(target).refresh(today, zone, now = 2)
        var rejected = false
        try {
            BackupRepository(context, target, storageDirectory = File(scratch, "invalid")).validate(document.toString())
        } catch (_: IllegalArgumentException) {
            rejected = true
        }
        assertTrue("A goal outside 1..7 must be rejected", rejected)
        assertEquals(3, ActivityRepository(target).refresh(today, zone, now = 3).goal.sessions)
    }

    @Test fun repeatedImportKeepsOneGoalRowPerWeek() = runBlocking {
        val source = database("goal-repeat-${UUID.randomUUID()}.db")
        ActivityRepository(source).refresh(thisMonday, zone, now = 1)
        source.activityDao().saveGoal(ActivityWeeklyGoal(thisMonday.toString(), 2, null))
        val raw = export(source)

        val target = database("goal-repeat-dst-${UUID.randomUUID()}.db")
        ActivityRepository(target).refresh(today, zone, now = 2)
        importInto(target, raw)
        val first = target.activityDao().allGoals()
        importInto(target, raw)
        assertEquals(first, target.activityDao().allGoals())
        assertEquals(2, ActivityRepository(target).refresh(today, zone, now = 3).goal.sessions)
    }
}
