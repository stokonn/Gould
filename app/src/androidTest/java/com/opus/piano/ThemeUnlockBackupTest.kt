package com.opus.piano

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.opus.piano.data.ActivityRepository
import com.opus.piano.data.OpusDatabase
import com.opus.piano.data.PersonalCatalogueBridge
import com.opus.piano.data.backup.PortablePreferences
import com.opus.piano.preferences.Appearance
import com.opus.piano.preferences.AppearanceRules
import com.opus.piano.preferences.AppearanceStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.UUID

/** Permanent theme ownership: earned once, kept forever, and carried by a portable backup. */
@RunWith(AndroidJUnit4::class)
class ThemeUnlockBackupTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val zone: ZoneId = ZoneId.systemDefault()
    private val today: LocalDate = LocalDate.parse("2026-11-18")
    private val thisMonday: LocalDate = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    private val opened = mutableListOf<OpusDatabase>()
    private val appearancePrefs get() = context.getSharedPreferences("goldberg-appearance", Context.MODE_PRIVATE)

    @After fun cleanup() {
        opened.forEach { runCatching { it.close() } }
        opened.clear()
    }

    private fun database(name: String) = Room.databaseBuilder(context, OpusDatabase::class.java, name)
        .addCallback(PersonalCatalogueBridge.callback).build().also { opened += it }

    /** Discrete namespace per run, trailing dash included like every other portable-prefs suite. */
    private fun namespaced(prefix: String) = "$prefix-${UUID.randomUUID()}-"

    /** Resolves the appearance file exactly the way production does, i.e. `namespace +
     *  "goldberg-appearance"` (see PortablePreferences), so a test can seed or read the same
     *  SharedPreferences file the repository reads and writes. */
    private fun appearancePrefsFor(namespace: String) =
        context.getSharedPreferences(namespace + "goldberg-appearance", Context.MODE_PRIVATE)

    /** Restores the real appearance prefs so the disposable install is left unchanged. */
    private fun <T> withPreservedAppearance(block: () -> T): T {
        val original = appearancePrefs.all.toMap()
        try {
            return block()
        } finally {
            appearancePrefs.edit().clear().apply()
            appearancePrefs.edit().apply { original.forEach { (key, value) -> putString(key, value as String?) } }.commit()
        }
    }

    private suspend fun awaitUnlocks(vararg accents: String) {
        repeat(50) {
            val unlocked = AppearanceRules.read(appearancePrefs).unlockedThemes
            if (accents.all { it in unlocked }) return
            delay(40)
        }
        throw AssertionError("Expected unlocked themes ${accents.toList()}")
    }

    @Test fun earnedThemesStayOwnedAfterTheStreakResets() = withPreservedAppearance {
        runBlocking {
            val store = AppearanceStore(context)
            store.recordStreakUnlocks(10)
            awaitUnlocks("Slate")
            assertEquals("Gold", AppearanceRules.read(appearancePrefs).accent)
            assertFalse("Rose needs 50 days", "Rose" in AppearanceRules.read(appearancePrefs).unlockedThemes)

            store.recordStreakUnlocks(30)
            awaitUnlocks("Slate", "Olive")

            // The streak drops back to three days; ownership is a durable fact, not the live run.
            store.recordStreakUnlocks(3)
            delay(120)
            val unlocked = AppearanceRules.read(appearancePrefs).unlockedThemes
            assertTrue(unlocked.containsAll(listOf("Gold", "Slate", "Olive")))
            assertFalse(unlocked.contains("Rose"))
        }
    }

    @Test fun portableBackupCarriesUnlockOwnershipIntoAnotherInstallation() {
        val sourceName = namespaced("theme-src")
        val targetName = namespaced("theme-dst")
        val sourcePrefs = appearancePrefsFor(sourceName)
        AppearanceRules.write(sourcePrefs, Appearance(accent = "Olive", unlockedThemes = setOf("Gold", "Slate", "Olive")))

        runBlocking {
            val document = PortablePreferences(context, namespace = sourceName).snapshot()
            val target = PortablePreferences(context, namespace = targetName)
            target.apply(document)
        }

        val restored = AppearanceRules.read(appearancePrefsFor(targetName))
        assertEquals(setOf("Gold", "Slate", "Olive"), restored.unlockedThemes)
        assertEquals("Olive", restored.accent)
    }

    @Test fun aSelectionWithoutAnOwnershipRecordIsGrandfathered() {
        val name = namespaced("theme-legacy")
        val prefs = appearancePrefsFor(name)
        prefs.edit().putString("accent", "Rose").commit() // Pre-Gould-1.0 install: no unlock record.

        val read = AppearanceRules.read(prefs)
        assertEquals("Rose", read.accent)
        assertTrue("A working selection is never taken away", "Rose" in read.unlockedThemes)
    }

    @Test fun repositoryPublishesTheSharedDayStreakForThemeOwnership() = runBlocking {
        val db = database("theme-streak-${UUID.randomUUID()}.db")
        val observed = mutableListOf<Int>()
        val repo = ActivityRepository(db, onDayStreak = { observed += it })
        repo.refresh(thisMonday, zone, now = 1)
        // Ten consecutive activity days: 2026-11-07 .. 2026-11-16 (this Monday), recorded under
        // the default Weekly Goal of 3 sessions that initialize() creates for 2026-11-16.
        repeat(10) { index ->
            val day = thisMonday.minusDays(9L).plusDays(index.toLong())
            db.activityDao().addManualEntry(
                com.opus.piano.data.ManualActivityEntry(UUID.randomUUID().toString(), day.toString(), zone.id, 20 * 60_000L, index.toLong() + 1),
            )
        }
        val snapshot = repo.refresh(today, zone, now = 2)
        // 2026-11-17 (Tuesday) carries no activity, but its week 11-16..11-22 is still open and
        // can still reach the goal of 3, so it is a credited Day Off rather than a break — the
        // owner-confirmed rule pinned by DayStreakAndThemesTest
        // (dayOffDoesNotInterruptAnAchievableOpenWeek credits exactly the same shape of day).
        // 10 activity days + 1 credited Day Off = 11; today (11-18) is not credited without
        // activity of its own.
        assertEquals(11, snapshot.dailyStreak)
        assertEquals("The shared streak is published for ownership", 11, observed.last())
    }
}
