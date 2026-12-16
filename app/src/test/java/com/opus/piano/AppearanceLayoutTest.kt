package com.opus.piano

import com.opus.piano.data.backup.PortablePreferences
import com.opus.piano.preferences.Appearance
import com.opus.piano.preferences.AppearanceRules
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AppearanceLayoutTest {
    @Test fun defaultsAreSensibleAndStable() {
        val a = Appearance()
        assertEquals(listOf("recent", "statistics"), a.homeSections)
        assertEquals(listOf("statistics", "activity", "badges", "frequent", "history"), a.profileSections)
        assertEquals(listOf("today", "streak"), a.metrics)
        assertTrue(a.hiddenHome.isEmpty())
        assertTrue(a.hiddenProfile.isEmpty())
        assertEquals(a, AppearanceRules.normalize(a))
    }

    @Test fun orderingChangesAndBoundsAreSafe() {
        val order = listOf("recent", "statistics")
        assertEquals(listOf("statistics", "recent"), AppearanceRules.move(order, "recent", 1))
        assertEquals(order, AppearanceRules.move(order, "recent", -1))
        assertEquals(order, AppearanceRules.move(order, "statistics", 1))
        assertEquals(order, AppearanceRules.move(order, "missing", 1))
    }

    @Test fun visibilityTogglesAndFiltersInStoredOrder() {
        val order = listOf("statistics", "recent")
        val hidden = AppearanceRules.toggleHidden(emptySet(), "recent", true)
        assertEquals(setOf("recent"), hidden)
        assertEquals(listOf("statistics"), AppearanceRules.visible(order, hidden))
        val shown = AppearanceRules.toggleHidden(hidden, "recent", false)
        assertTrue(shown.isEmpty())
        assertEquals(order, AppearanceRules.visible(order, shown))
    }

    @Test fun unknownIdsAreDroppedAndMissingOrNewSectionsAreAppended() {
        val a = AppearanceRules.normalize(
            Appearance(
                homeSections = listOf("recent", "future_section", "recent", "invalid"),
                hiddenHome = setOf("recent", "future_section", "ghost"),
                profileSections = listOf("history", "unknown"),
                hiddenProfile = setOf("history", "unknown"),
                metrics = listOf("bogus", "pieces", "pieces"),
            )
        )
        assertEquals(listOf("recent", "statistics"), a.homeSections)
        assertEquals(setOf("recent"), a.hiddenHome)
        assertEquals(listOf("history", "statistics", "activity", "badges", "frequent"), a.profileSections)
        assertEquals(setOf("history"), a.hiddenProfile)
        assertEquals(2, a.metrics.size)
        assertEquals(2, a.metrics.distinct().size)
        assertEquals("pieces", a.metrics.first())
        assertTrue(a.metrics.all { it in AppearanceRules.metrics })

        // A newly added allowed section is appended to an older stored order, never dropped.
        assertEquals(
            listOf("recent", "statistics", "weekly_goal"),
            AppearanceRules.order(listOf("recent"), listOf("recent", "statistics", "weekly_goal")),
        )
        assertEquals(listOf("recent", "statistics", "weekly_goal"), AppearanceRules.order(emptyList(), listOf("recent", "statistics", "weekly_goal")))
    }

    @Test fun metricSelectionReplacesOrSwapsWithoutDuplicates() {
        assertEquals(listOf("today", "week"), AppearanceRules.replaceMetric(listOf("today", "streak"), 1, "week"))
        assertEquals(listOf("streak", "today"), AppearanceRules.replaceMetric(listOf("today", "streak"), 0, "streak"))
        assertEquals(listOf("today", "streak"), AppearanceRules.replaceMetric(listOf("today", "streak"), 0, "bogus"))
        val a = AppearanceRules.normalize(Appearance(metrics = listOf("sessions", "pieces")))
        assertEquals(listOf("sessions", "pieces"), a.metrics)
    }

    @Test fun backupRoundTripsCustomLayoutAndMetrics() {
        val custom = AppearanceRules.normalize(
            Appearance(
                accent = "Rose",
                homeSections = listOf("statistics", "recent"),
                hiddenHome = setOf("statistics"),
                metrics = listOf("sessions", "pieces"),
                profileSections = listOf("history", "badges", "frequent", "activity", "statistics"),
                hiddenProfile = setOf("activity", "frequent"),
                unlockedThemes = setOf("Gold", "Rose"),
            )
        )
        val payload = JSONObject()
            .put("appearance", PortablePreferences.encode(custom))
            .put("locale", "cs")
            .put("previousMeteredConsent", false)
        assertEquals(custom, PortablePreferences.validate(payload))
        assertEquals(listOf("statistics", "recent"), PortablePreferences.validate(payload).homeSections)
        assertEquals(listOf("sessions", "pieces"), PortablePreferences.validate(payload).metrics)
        assertEquals(setOf("statistics"), PortablePreferences.validate(payload).hiddenHome)
        assertEquals(setOf("activity", "frequent"), PortablePreferences.validate(payload).hiddenProfile)
    }

    @Test fun legacyBackupWithoutUnlockedThemesStillValidates() {
        val legacy = JSONObject()
            .put("accent", "Gold")
            .put("cards", "Soft")
            .put("homeSections", JSONArray(listOf("recent", "statistics")))
            .put("hiddenHome", JSONArray(emptyList<String>()))
            .put("metrics", JSONArray(listOf("week", "streak")))
            .put("profileSections", JSONArray(listOf("badges", "statistics", "activity", "frequent", "history")))
            .put("hiddenProfile", JSONArray(listOf("history")))
            .put("density", "Compact")
            .put("sort", "Composer")
        val payload = JSONObject()
            .put("appearance", legacy)
            .put("locale", "en")
            .put("previousMeteredConsent", false)
        val restored = PortablePreferences.validate(payload)
        assertEquals(listOf("badges", "statistics", "activity", "frequent", "history"), restored.profileSections)
        assertEquals(setOf("history"), restored.hiddenProfile)
        assertEquals(listOf("week", "streak"), restored.metrics)
        assertEquals(setOf("Gold"), restored.unlockedThemes)
    }
}
