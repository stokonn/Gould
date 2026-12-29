package com.opus.piano

import com.opus.piano.data.FavoriteComposers
import com.opus.piano.data.OnboardingRules
import com.opus.piano.data.OnboardingState
import com.opus.piano.data.StatisticLayout
import com.opus.piano.data.backup.PortablePreferences
import com.opus.piano.preferences.Appearance
import com.opus.piano.preferences.NavigationPreferences
import com.opus.piano.ui.AboutVersionTap
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RedesignReadinessTest {
    @Test fun statisticsAcceptDailyStreakAndResetUsesValidDefaults() {
        assertTrue(StatisticLayout.valid("time,pieces,sessions,streak"))
        assertTrue(StatisticLayout.valid("time,pieces,sessions,streak,daily_streak"))
        assertFalse(StatisticLayout.valid("time,pieces,sessions,streak,daily_streak,daily_streak"))
        assertFalse(StatisticLayout.valid("time,pieces,sessions,streak,unknown"))
        assertFalse(StatisticLayout.valid(""))
        assertEquals(StatisticLayout.defaults.joinToString(","), "time,pieces,sessions,streak")
        assertTrue(StatisticLayout.valid(StatisticLayout.defaults.joinToString(",")))
        // Legacy order without daily stays valid and contains no unsupported identifier.
        val normalized = StatisticLayout.normalize(listOf("daily_streak", "streak", "time", "unknown"))
        assertTrue(normalized.contains("daily_streak"))
        assertTrue(StatisticLayout.valid(normalized.joinToString(",")))
        assertTrue(StatisticLayout.validIds(listOf("time", "pieces")))
    }

    @Test fun legacyBackupWithoutNavigationUsesSafeDefaultsAndNewBackupRoundTrips() {
        val legacy = JSONObject()
            .put("appearance", PortablePreferences.encode(Appearance()))
            .put("locale", "en")
            .put("previousMeteredConsent", false)
        assertEquals(Appearance(), PortablePreferences.validate(legacy))
        assertEquals(NavigationPreferences(false, true), PortablePreferences.validateNavigation(legacy))

        val expected = NavigationPreferences(floatingEnabled = true, labelsVisible = false)
        val payload = JSONObject(legacy.toString())
            .put("navigation", PortablePreferences.encodeNavigation(expected))
        assertEquals(expected, PortablePreferences.validateNavigation(payload))
        assertEquals(Appearance(), PortablePreferences.validate(payload))
    }

    @Test fun malformedNavigationBackupIsRejected() {
        val base = JSONObject()
            .put("appearance", PortablePreferences.encode(Appearance()))
            .put("locale", "en")
            .put("previousMeteredConsent", false)
        listOf(
            JSONObject().put("floatingEnabled", "yes").put("labelsVisible", true),
            JSONObject().put("floatingEnabled", true),
            JSONObject().put("floatingEnabled", true).put("labelsVisible", true).put("extra", 1),
        ).forEach { bad ->
            val payload = JSONObject(base.toString()).put("navigation", bad)
            assertThrows(Throwable::class.java) { PortablePreferences.validateNavigation(payload) }
            assertThrows(Throwable::class.java) { PortablePreferences.validate(payload) }
        }
    }

    @Test fun appearanceBackupWithoutProfileMetricsKeepsExistingDisplayDefaults() {
        val a = Appearance()
        val appearance = PortablePreferences.encode(a).apply { remove("profileMetrics") }
        val payload = JSONObject().put("appearance", appearance).put("locale", "cs").put("previousMeteredConsent", false)
        val restored = PortablePreferences.validate(payload)
        assertEquals(listOf("total_practice", "repertoire_pieces"), restored.profileMetrics)
        assertEquals(a, restored)
    }

    @Test fun customFavoriteComposerIdRoundTripsAndStaysSeparateFromCatalogueIds() {
        assertTrue(FavoriteComposers.isCustom("custom:Clara Schumann"))
        assertEquals("Clara Schumann", FavoriteComposers.customName(FavoriteComposers.customId("  Clara   Schumann ")!!))
        assertNull(FavoriteComposers.customId("   "))
        assertFalse(FavoriteComposers.isCustom("87"))
        assertTrue(FavoriteComposers.validId(FavoriteComposers.customId("x".repeat(120))!!))
    }

    @Test fun onboardingGateShowsOnlyForCurrentVersionPendingState() {
        assertFalse(OnboardingState(resolved = false, gateVersion = 1, status = OnboardingRules.STATUS_PENDING).needsOnboarding)
        assertTrue(OnboardingState(resolved = true, gateVersion = 1, status = OnboardingRules.STATUS_PENDING).needsOnboarding)
        assertFalse(OnboardingState(resolved = true, gateVersion = 0, status = OnboardingRules.STATUS_PENDING).needsOnboarding)
        assertFalse(OnboardingState(resolved = true, gateVersion = 1, status = OnboardingRules.STATUS_COMPLETED).needsOnboarding)
        assertFalse(OnboardingState(resolved = true, gateVersion = 1, status = OnboardingRules.STATUS_SKIPPED).needsOnboarding)
    }

    @Test fun singleVersionTapChecksOnceAfterDelay() = runTest {
        var checks = 0
        val tap = AboutVersionTap(
            scope = this,
            onUpdateCheck = { checks++ },
            isPracticeRunning = { false },
            onPracticeWarning = {},
            onEasterEgg = {},
        )
        tap.onTap(now = 0)
        advanceTimeBy(1499)
        runCurrent()
        assertEquals(0, checks)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(1, checks)
        advanceTimeBy(5000)
        runCurrent()
        assertEquals(1, checks)
    }

    @Test fun sevenTapsCancelPendingUpdateCheckAndOpenEasterEgg() = runTest {
        var checks = 0
        var egg = 0
        val tap = AboutVersionTap(
            scope = this,
            onUpdateCheck = { checks++ },
            isPracticeRunning = { false },
            onPracticeWarning = {},
            onEasterEgg = { egg++ },
        )
        (0..6).forEach { index -> tap.onTap(now = index * 100L) }
        advanceTimeBy(5000)
        runCurrent()
        assertEquals(0, checks)
        assertEquals(1, egg)
    }

    @Test fun sevenTapsDuringPracticeShowWarningAndNeverOpenEasterEgg() = runTest {
        var checks = 0
        var egg = 0
        var warning = 0
        val tap = AboutVersionTap(
            scope = this,
            onUpdateCheck = { checks++ },
            isPracticeRunning = { true },
            onPracticeWarning = { warning++ },
            onEasterEgg = { egg++ },
        )
        (0..6).forEach { index -> tap.onTap(now = index * 100L) }
        advanceTimeBy(5000)
        runCurrent()
        assertEquals(0, checks)
        assertEquals(1, warning)
        assertEquals(0, egg)
    }

    private fun <T : Throwable> assertThrows(type: Class<T>, block: () -> Unit) {
        try { block() } catch (t: Throwable) { if (type.isInstance(t)) return; throw t }
        fail("Expected ${type.simpleName}")
    }
}
