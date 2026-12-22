package com.opus.piano

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.opus.piano.data.ActivityRepository
import com.opus.piano.data.BackupRepository
import com.opus.piano.data.ManualActivityEntry
import com.opus.piano.data.OpusDatabase
import com.opus.piano.data.PersonalCatalogueBridge
import com.opus.piano.data.PracticeSession
import com.opus.piano.data.backup.BackupJson
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.UUID

/** Weekly streaks are derived from journal history and the Activity origin, never stored as a
 *  counter, so a backup must carry the history plus the origin that decides which weeks are
 *  evaluated. These cases reproduce the reported "weekly streak missing after restore":
 *  export → clear application data → import. */
@RunWith(AndroidJUnit4::class)
class WeeklyStreakRestoreTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val zone: ZoneId = ZoneId.systemDefault()

    /** Fixed mid-week "today" keeps every week boundary deterministic. */
    private val today: LocalDate = LocalDate.parse("2026-11-18")
    private val thisMonday: LocalDate = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    private val opened = mutableListOf<OpusDatabase>()
    private val scratch = File(context.cacheDir, "streak-restore-${UUID.randomUUID()}")

    private fun database(name: String) = Room.databaseBuilder(context, OpusDatabase::class.java, name)
        .addCallback(PersonalCatalogueBridge.callback).build().also { opened += it }

    @After fun cleanup() {
        opened.forEach { runCatching { it.close() } }
        opened.clear()
        scratch.deleteRecursively()
    }

    private fun monday(weeksAgo: Long): LocalDate = thisMonday.minusWeeks(weeksAgo)

    /** Three recorded days per week is the default weekly goal. */
    private suspend fun recordWeek(db: OpusDatabase, monday: LocalDate, minutes: Int = 20) {
        repeat(3) { index ->
            db.activityDao().addManualEntry(
                ManualActivityEntry(
                    UUID.randomUUID().toString(), monday.plusDays(index.toLong()).toString(), zone.id,
                    minutes * 60_000L, index.toLong() + 1,
                ),
            )
        }
    }

    private fun practice(day: LocalDate, minutes: Long = 15): PracticeSession {
        val instant = day.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        return PracticeSession(
            pieceId = null, pieceTitle = "Restored fixture", startedAt = instant - minutes * 60_000,
            completedAt = instant, durationMillis = minutes * 60_000, practiceDay = day.toString(), practiceZone = zone.id,
        )
    }

    private suspend fun export(db: OpusDatabase): String =
        BackupRepository(context, db, storageDirectory = File(scratch, "source")).export()

    /** Restoring replaces the journal; the target is opened as a cleared installation would be,
     *  which lets startup initialize Activity with "today" before the import runs. */
    private suspend fun importInto(target: OpusDatabase, raw: String) {
        BackupRepository(context, target, storageDirectory = File(scratch, "target")).restore(raw)
    }

    private fun clearedInstallation(): OpusDatabase =
        database("streak-target-${UUID.randomUUID()}.db")

    private suspend fun streak(db: OpusDatabase): Int = ActivityRepository(db).refresh(today, zone, now = 900).currentWeeklyStreak

    @Test fun exportClearDataImportRestoresWeeklyStreak() = runBlocking {
        val source = database("streak-source-${UUID.randomUUID()}.db")
        ActivityRepository(source).refresh(monday(3), zone, now = 1)
        recordWeek(source, monday(3)); recordWeek(source, monday(2)); recordWeek(source, monday(1)); recordWeek(source, thisMonday)
        assertEquals(4, streak(source))

        val raw = export(source)

        // Clear application data: startup recreates Activity with today's origin and no history.
        val target = clearedInstallation()
        ActivityRepository(target).refresh(today, zone, now = 2)
        assertEquals(0, streak(target))
        importInto(target, raw)

        assertEquals("Weekly streak must survive export → clear data → import", 4, streak(target))
        assertEquals(12, target.activityDao().allManualEntries().size)
        // Home and Profile both read this one derived snapshot; an independent read must agree.
        assertEquals(4, ActivityRepository(target).refresh(today, zone, now = 901).currentWeeklyStreak)
        assertEquals(4, ActivityRepository(target).snapshot(today, zone, now = 902).currentWeeklyStreak)
    }

    @Test fun previousCompletedWeeksAreRestoredWithoutTheCurrentWeek() = runBlocking {
        val source = database("streak-closed-${UUID.randomUUID()}.db")
        ActivityRepository(source).refresh(monday(3), zone, now = 1)
        recordWeek(source, monday(3)); recordWeek(source, monday(2)); recordWeek(source, monday(1))
        assertEquals("Three closed weeks and nothing recorded today", 3, streak(source))

        val raw = export(source)
        val target = clearedInstallation()
        ActivityRepository(target).refresh(today, zone, now = 2)
        importInto(target, raw)
        assertEquals(3, streak(target))
    }

    @Test fun interruptedStreakIsRestoredAsInterrupted() = runBlocking {
        val source = database("streak-gap-${UUID.randomUUID()}.db")
        ActivityRepository(source).refresh(monday(4), zone, now = 1)
        // Two weeks, two idle weeks (one freeze is absorbed, the second resets), then a resumed
        // week and the current week met: only the run after the gap counts.
        recordWeek(source, monday(5)); recordWeek(source, monday(4)); recordWeek(source, monday(1)); recordWeek(source, thisMonday)
        assertEquals("The idle weeks break the run", 2, streak(source))

        val raw = export(source)
        val target = clearedInstallation()
        ActivityRepository(target).refresh(today, zone, now = 2)
        importInto(target, raw)
        assertEquals(2, streak(target))
    }

    @Test fun sundayAndMondayBelongToDifferentWeeksAfterRestore() = runBlocking {
        val source = database("streak-boundary-${UUID.randomUUID()}.db")
        ActivityRepository(source).refresh(monday(2), zone, now = 1)
        // The week is only complete if its Sunday stays inside it; moving Sunday into the current
        // week would leave two days behind and reset the run.
        listOf(thisMonday.minusDays(7), thisMonday.minusDays(6), thisMonday.minusDays(1)).forEach { day ->
            source.activityDao().addManualEntry(ManualActivityEntry(UUID.randomUUID().toString(), day.toString(), zone.id, 20 * 60_000L, 1))
        }
        assertEquals("Monday, Tuesday and Sunday are one week", 1, streak(source))

        val raw = export(source)
        val target = clearedInstallation()
        ActivityRepository(target).refresh(today, zone, now = 2)
        importInto(target, raw)
        assertEquals(1, streak(target))
        assertEquals(3, target.activityDao().allManualEntries().size)
        assertTrue(target.activityDao().allManualEntries().any { it.activityDay == thisMonday.minusDays(1).toString() })
    }

    @Test fun backupWithoutActivitySectionDerivesStreakFromRestoredPractice() = runBlocking {
        val source = database("streak-legacy-${UUID.randomUUID()}.db")
        ActivityRepository(source).refresh(monday(3), zone, now = 1)
        // Formats written before Activity existed carry practice but no activity section. The
        // first partial week is neutral (beta), so only the two complete weeks count.
        val days = listOf(monday(3).plusDays(2)) + listOf(monday(2), monday(2).plusDays(2), monday(2).plusDays(4)) +
            listOf(monday(1), monday(1).plusDays(2), monday(1).plusDays(4))
        days.forEach { source.dao().insert(practice(it)) }
        assertEquals(2, streak(source))

        val document = JSONObject(export(source))
        val sections = document.getJSONObject("sections")
        sections.remove("activity")
        // Movements arrived with version 10, so a real version 6 document cannot carry them.
        sections.remove("movements")
        // Tour state arrived with version 8, so a real version 6 document cannot carry it.
        val preferences = sections.getJSONObject("preferences")
        val portable = preferences.getJSONObject("data")
        val local = portable.getJSONObject("local")
        listOf("tourVersion", "tourCompleted", "tourSkipped", "tourSeenSteps").forEach { local.remove(it) }
        preferences.put("sha256", BackupJson.hash(portable))
        document.put("version", 6); document.put("journalSchema", 11)
        document.remove("sha256"); document.put("sha256", BackupJson.hash(document))

        val target = clearedInstallation()
        ActivityRepository(target).refresh(today, zone, now = 2)
        val before = target.activityDao().settings()!!.firstUseDay
        importInto(target, document.toString())
        assertEquals(7, target.dao().allSessions().size)
        assertEquals(
            "Activity origin must follow restored practice, not the import day",
            monday(3).plusDays(2).toString(), target.activityDao().settings()!!.firstUseDay,
        )
        assertEquals(before, today.toString())
        assertEquals(2, streak(target))
    }

    @Test fun importIntoInstallationWithExistingHistoryKeepsItAndResumesStreak() = runBlocking {
        val source = database("streak-merge-src-${UUID.randomUUID()}.db")
        ActivityRepository(source).refresh(monday(3), zone, now = 1)
        recordWeek(source, monday(3)); recordWeek(source, monday(2)); recordWeek(source, monday(1))

        // The destination already practised for a while before the import.
        val target = clearedInstallation()
        ActivityRepository(target).refresh(monday(1), zone, now = 2)
        val destinationEntry = ManualActivityEntry(UUID.randomUUID().toString(), thisMonday.toString(), zone.id, 20 * 60_000L, 5)
        target.activityDao().addManualEntry(destinationEntry)
        target.activityDao().addManualEntry(destinationEntry.copy(id = UUID.randomUUID().toString(), activityDay = thisMonday.plusDays(1).toString()))
        target.activityDao().addManualEntry(destinationEntry.copy(id = UUID.randomUUID().toString(), activityDay = thisMonday.plusDays(2).toString()))

        importInto(target, export(source))

        assertNotNull("Destination practice is never deleted by a restore", target.activityDao().manualEntry(destinationEntry.id))
        assertEquals(12, target.activityDao().allManualEntries().size)
        assertEquals(4, streak(target))
    }

    @Test fun repeatedImportNeitherDuplicatesActivityNorChangesTheStreak() = runBlocking {
        val source = database("streak-repeat-${UUID.randomUUID()}.db")
        ActivityRepository(source).refresh(monday(3), zone, now = 1)
        recordWeek(source, monday(3)); recordWeek(source, monday(2)); recordWeek(source, monday(1)); recordWeek(source, thisMonday)
        val raw = export(source)

        val target = clearedInstallation()
        ActivityRepository(target).refresh(today, zone, now = 2)
        importInto(target, raw)
        val firstStreak = streak(target)
        val firstCount = target.activityDao().allManualEntries().size
        val firstWeekCount = target.activityDao().weeks().size

        importInto(target, raw)
        assertEquals(firstCount, target.activityDao().allManualEntries().size)
        assertEquals(firstWeekCount, target.activityDao().weeks().size)
        assertEquals(firstStreak, streak(target))
        assertEquals(4, streak(target))
    }
}
