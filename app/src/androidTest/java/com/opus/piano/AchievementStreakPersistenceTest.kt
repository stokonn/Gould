package com.opus.piano

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.opus.piano.data.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Device-level persistence evidence for the 0.19 streak repair. It verifies the real
 * `badge_unlocks` rows (not just a helper return value) across a database restart and after a
 * contributing session is deleted. Executed only when instrumentation is available; compilation
 * alone is not an execution result.
 */
@RunWith(AndroidJUnit4::class)
class AchievementStreakPersistenceTest {
    private val utc = ZoneId.of("UTC")
    private val firstMonday = LocalDate.of(2026, 1, 5)

    private fun open(context: android.content.Context, name: String) =
        Room.databaseBuilder(context, OpusDatabase::class.java, name)
            .addMigrations(*OpusDatabase.ALL_MIGRATIONS)
            .build()

    private suspend fun session(db: OpusDatabase, day: LocalDate, duration: Long = 60_000): Long {
        val completed = day.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        return db.dao().insert(
            PracticeSession(
                pieceId = null, pieceTitle = "Fixture", startedAt = completed - duration,
                completedAt = completed, durationMillis = duration,
                practiceDay = day.toString(), practiceZone = "UTC",
            )
        )
    }

    /** 4 complete 3-session weeks plus Monday/Tuesday of the fifth = a 30-day credited streak. */
    private suspend fun thirtyDaySessions(db: OpusDatabase): List<Long> {
        val ids = mutableListOf<Long>()
        repeat(4) { week ->
            repeat(3) { day -> ids += session(db, firstMonday.plusDays(week * 7L + day.toLong())) }
        }
        ids += session(db, firstMonday.plusDays(28))
        ids += session(db, firstMonday.plusDays(29))
        return ids
    }

    @Test fun dayOffStreakAwardPersistsAcrossRestartAndSessionDeletion() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "opus-achievement-streak-${System.nanoTime()}.db"
        val today = firstMonday.plusDays(29)
        val now = today.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        var db = open(context, name)
        try {
            db.activityDao().saveGoal(ActivityWeeklyGoal(firstMonday.toString(), 3, null))
            val ids = thirtyDaySessions(db)
            val store = AchievementStore(db, { now }, { utc })
            store.evaluate()

            val firstUnlocks = db.experienceDao().allUnlocks()
            assertTrue(firstUnlocks.any { it.achievementId == "month_streak" })
            assertEquals(
                firstUnlocks.first { it.achievementId == "month_streak" }.unlockedAt,
                db.openHelper.readableDatabase.query(
                    "SELECT unlockedAt FROM badge_notices WHERE achievementId='month_streak'"
                ).use { if (it.moveToFirst()) it.getLong(0) else 0L },
            )
            val badge = store.badges.first().first { it.definition.id == "month_streak" }
            assertTrue(badge.unlocked)
            assertTrue("30 credited days are more than the 12 practice sessions", badge.current >= 30)

            db.close()
            db = open(context, name)

            // Reopening the same database is the restart boundary: the award is a stored fact.
            val reopened = AchievementStore(db, { now + 86_400_000L }, { utc })
            reopened.evaluate()
            assertEquals(
                firstUnlocks.first { it.achievementId == "month_streak" }.unlockedAt,
                db.experienceDao().allUnlocks().first { it.achievementId == "month_streak" }.unlockedAt,
            )

            // Deleting one contributing session lowers progress but never revokes the award.
            db.dao().deleteSession(ids.first())
            reopened.evaluate()
            val afterDelete = reopened.badges.first().first { it.definition.id == "month_streak" }
            assertTrue(afterDelete.unlocked)
            assertTrue("Progress is recalculated from remaining history", afterDelete.current < badge.current)
            assertTrue(db.experienceDao().allUnlocks().any { it.achievementId == "month_streak" })
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun persistedWeeklyGoalDecidesWhetherDayOffDaysCompleteTheWeekAward() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "opus-achievement-goal-${System.nanoTime()}.db"
        val db = open(context, name)
        try {
            repeat(3) { day -> session(db, firstMonday.plusDays(day.toLong())) }
            // The following Monday closes the week, so no "still achievable" credit applies.
            val now = firstMonday.plusDays(7).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
            val store = AchievementStore(db, { now }, { utc })

            db.activityDao().saveGoal(ActivityWeeklyGoal(firstMonday.toString(), 7, null))
            store.evaluate()
            assertFalse(db.experienceDao().allUnlocks().any { it.achievementId == "week_streak" })

            db.activityDao().saveGoal(ActivityWeeklyGoal(firstMonday.toString(), 3, null))
            store.evaluate()
            assertTrue(db.experienceDao().allUnlocks().any { it.achievementId == "week_streak" })
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }
}
