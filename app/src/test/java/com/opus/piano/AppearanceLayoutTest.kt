package com.opus.piano

import com.opus.piano.data.backup.PortablePreferences
import com.opus.piano.preferences.Appearance
import com.opus.piano.preferences.AppearanceRules
import com.opus.piano.preferences.CardHeight
import com.opus.piano.preferences.CardLayout
import com.opus.piano.preferences.CardWidth
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AppearanceLayoutTest {
    @Test fun defaultsAreSensibleAndStable() {
        val a = Appearance()
        assertEquals(listOf("recent", "statistics"), a.homeSections)
        assertEquals(listOf("statistics", "activity", "badges", "frequent", "history"), a.profileSections)
        assertEquals(listOf("practice_today", "practice_this_week"), a.metrics)
        assertEquals(listOf("total_practice", "repertoire_pieces"), a.profileMetrics)
        assertEquals(AppearanceRules.homeCardIds, a.homeLayout.map { it.id })
        assertEquals(AppearanceRules.profileCardIds, a.profileLayout.map { it.id })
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
        assertEquals("repertoire_pieces", a.metrics.first())
        assertTrue(a.metrics.all { it in AppearanceRules.metrics })
        // Removing the old sections leaves the still-supported greeting, goal and quote cards.
        assertEquals(listOf("greeting", "weekly_goal", "quote"), a.homeLayout.map { it.id })
        assertEquals(listOf("profile_header", "favorites"), a.profileLayout.map { it.id })

        // A newly added allowed section is appended to an older stored order, never dropped.
        assertEquals(
            listOf("recent", "statistics", "weekly_goal"),
            AppearanceRules.order(listOf("recent"), listOf("recent", "statistics", "weekly_goal")),
        )
        assertEquals(listOf("recent", "statistics", "weekly_goal"), AppearanceRules.order(emptyList(), listOf("recent", "statistics", "weekly_goal")))
    }

    @Test fun metricSelectionReplacesOrSwapsWithoutDuplicates() {
        assertEquals(listOf("practice_today", "practice_this_week"), AppearanceRules.replaceMetric(listOf("today", "daily_streak"), 1, "week"))
        assertEquals(listOf("daily_streak", "practice_today"), AppearanceRules.replaceMetric(listOf("today", "daily_streak"), 0, "streak"))
        assertEquals(listOf("practice_today", "daily_streak"), AppearanceRules.replaceMetric(listOf("today", "daily_streak"), 0, "bogus"))
        assertEquals(listOf("total_practice", "weekly_streak"), AppearanceRules.replaceProfileMetric(listOf("time", "streak"), 0, "total_practice"))
        val a = AppearanceRules.normalize(Appearance(metrics = listOf("sessions", "pieces")))
        assertEquals(listOf("practice_sessions", "repertoire_pieces"), a.metrics)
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
        assertEquals(listOf("practice_sessions", "repertoire_pieces"), PortablePreferences.validate(payload).metrics)
        assertEquals(setOf("statistics"), PortablePreferences.validate(payload).hiddenHome)
        assertEquals(setOf("activity", "frequent"), PortablePreferences.validate(payload).hiddenProfile)
    }

    @Test fun backupLayoutsRoundTripAndRejectInvalidCards() {
        val custom = AppearanceRules.normalize(Appearance(
            homeLayout = listOf(
                CardLayout("recent", CardWidth.FULL, CardHeight.TALL),
                CardLayout("statistics", CardWidth.HALF, CardHeight.COMPACT),
            ),
            profileLayout = listOf(
                CardLayout("profile_header", CardWidth.FULL, CardHeight.COMPACT),
                CardLayout("favorites", CardWidth.HALF, CardHeight.TALL),
            ),
            metrics = listOf("practice_sessions", "daily_streak"),
            profileMetrics = listOf("weekly_streak", "total_practice"),
        ))
        val encoded = PortablePreferences.encode(custom)
        assertTrue(encoded.has("homeLayout") && encoded.has("profileLayout"))
        val payload = JSONObject().put("appearance", encoded).put("locale", "en").put("previousMeteredConsent", false)
        val restored = PortablePreferences.validate(payload)
        assertEquals(custom.homeLayout, restored.homeLayout)
        assertEquals(custom.profileLayout, restored.profileLayout)
        assertEquals(listOf("practice_sessions", "daily_streak"), restored.metrics)
        assertEquals(listOf("weekly_streak", "total_practice"), restored.profileMetrics)

        fun mutate(block: (JSONObject) -> Unit) = JSONObject()
            .put("locale", "en").put("previousMeteredConsent", false)
            .put("appearance", JSONObject(encoded.toString()).also(block))
        val invalid = listOf<Pair<String, (JSONObject) -> Unit>>(
            "unknown card" to { appearance ->
                appearance.getJSONArray("homeLayout").getJSONObject(0).put("id", "ghost")
            },
            "duplicate card" to { appearance ->
                val rows = appearance.getJSONArray("homeLayout")
                rows.getJSONObject(1).put("id", rows.getJSONObject(0).getString("id"))
            },
            "bad width" to { appearance ->
                appearance.getJSONArray("homeLayout").getJSONObject(0).put("width", "WIDE")
            },
            "bad height" to { appearance ->
                appearance.getJSONArray("profileLayout").getJSONObject(0).put("minHeight", "HUGE")
            },
            "missing card field" to { appearance ->
                appearance.getJSONArray("homeLayout").getJSONObject(0).remove("minHeight")
            },
            "extra card field" to { appearance ->
                appearance.getJSONArray("homeLayout").getJSONObject(0).put("extra", 1)
            },
            "too many metrics" to { appearance ->
                appearance.put("metrics", JSONArray(listOf("practice_today", "practice_this_week", "daily_streak")))
            },
            "unknown metric" to { appearance ->
                appearance.put("metrics", JSONArray(listOf("practice_today", "unknown_metric")))
            },
        )
        invalid.forEach { (label, block) ->
            assertThrows(label, Throwable::class.java) { PortablePreferences.validate(mutate(block)) }
        }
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
        assertEquals(listOf("practice_this_week", "daily_streak"), restored.metrics)
        assertEquals(listOf("total_practice", "repertoire_pieces"), restored.profileMetrics)
        assertEquals(listOf("greeting", "recent", "statistics", "weekly_goal", "quote"), restored.homeLayout.map { it.id })
        assertEquals(listOf("profile_header", "badges", "statistics", "activity", "frequent", "favorites"), restored.profileLayout.map { it.id })
        assertEquals(setOf("Gold"), restored.unlockedThemes)
    }
}
