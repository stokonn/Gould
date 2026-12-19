package com.opus.piano.ui

import com.opus.piano.data.AchievementEngine
import com.opus.piano.data.AchievementFacts
import com.opus.piano.data.AchievementMetric
import com.opus.piano.data.AchievementRegistry
import com.opus.piano.data.BadgeProgress
import com.opus.piano.data.BadgeRarity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

class AchievementCardsTest {
    private val definition = AchievementRegistry.definitions.first { it.id == "first_notes" }

    @Test fun earnedStatusUsesAcquisitionDateNotCurrentProgress() {
        val acquiredAt = Instant.parse("2026-05-20T12:00:00Z").toEpochMilli()
        val badge = BadgeProgress(definition, current = 0, unlockedAt = acquiredAt)
        var dateArguments = 0L
        val line = achievementStatusLine(
            badge = badge,
            formatDate = { dateArguments = it; "20 May 2026" },
            earned = { "Unlocked $it" },
            lockedProgress = "must not be shown",
        )
        assertEquals(acquiredAt, dateArguments)
        assertEquals("Unlocked 20 May 2026", line)
        assertTrue(badge.unlocked)
        assertEquals(0f, badge.fraction)
    }

    @Test fun lockedStatusUsesCurrentProgressAndNeverAnAcquisitionDate() {
        val lockedDefinition = AchievementRegistry.definitions.first { it.id == "dedicated_musician" }
        val badge = BadgeProgress(lockedDefinition, current = 4, unlockedAt = null)
        val line = achievementStatusLine(
            badge = badge,
            formatDate = { error("A locked card must not format an acquisition date") },
            earned = { error("A locked card must not show earned text") },
            lockedProgress = "sessions: 4 / 10",
        )
        assertEquals("sessions: 4 / 10", line)
        assertFalse(badge.unlocked)
        assertEquals(0.4f, badge.fraction, 0.0001f)
        assertEquals(10L, badge.definition.target)
    }

    @Test fun acquisitionDateFormattingFollowsEnglishAndCzechLocales() {
        val timestamp = Instant.parse("2026-12-18T12:00:00Z").toEpochMilli()
        val english = achievementDate(timestamp, Locale.ENGLISH, ZoneOffset.UTC)
        val czech = achievementDate(timestamp, Locale.forLanguageTag("cs-CZ"), ZoneOffset.UTC)
        assertTrue(english.contains("Dec 18, 2026"))
        assertTrue(czech.contains("18. 12. 2026"))
        assertNotEquals(english, czech)
    }

    @Test fun acquisitionDateTimeIsCompactAndFollowsBothLocales() {
        val timestamp = Instant.parse("2026-12-18T12:34:56Z").toEpochMilli()
        val english = achievementDateTime(timestamp, Locale.ENGLISH, ZoneOffset.UTC)
        val czech = achievementDateTime(timestamp, Locale.forLanguageTag("cs-CZ"), ZoneOffset.UTC)
        assertTrue(english.contains("Dec 18, 2026"))
        assertTrue(czech.contains("18. 12. 2026"))
        assertFalse("Seconds should not clutter the card date", english.contains(":56"))
        assertFalse("Seconds should not clutter the card date", czech.contains(":56"))
        assertNotEquals(english, czech)
    }

    @Test fun existingStateAndUnlockLogicStayUnchanged() {
        val unlockedAt = 1_700_000_000_000L
        val facts = AchievementFacts(mapOf(AchievementMetric.SESSIONS to 1L))
        val newlyEarned = AchievementEngine.newlyEarned(facts, emptyList(), unlockedAt)
        assertEquals(listOf("first_notes"), newlyEarned.map { it.achievementId })
        assertEquals(unlockedAt, newlyEarned.single().unlockedAt)

        val evaluatedWithNoSessions = AchievementEngine.evaluate(
            AchievementFacts(mapOf(AchievementMetric.SESSIONS to 0L)),
            newlyEarned,
        )
        val earned = evaluatedWithNoSessions.first { it.definition.id == "first_notes" }
        assertTrue(earned.unlocked)
        assertEquals(unlockedAt, earned.unlockedAt)
        assertEquals(0L, earned.current)
        assertEquals(definition.rarity, earned.definition.rarity)

        val locked = evaluatedWithNoSessions.first { it.definition.id == "dedicated_musician" }
        assertFalse(locked.unlocked)
        assertNull(locked.unlockedAt)
        assertEquals(0L, locked.current)
        assertEquals(BadgeRarity.COMMON, locked.definition.rarity)
    }

    @Test fun everyAchievementHasEnglishAndCzechCardText() {
        val root = File(System.getProperty("goldberg.projectRoot") ?: if (File("src/main/AndroidManifest.xml").isFile) ".." else ".")
        fun resources(language: String): Map<String, String> {
            val file = File(root, "app/src/main/res/$language/strings.xml")
            val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
            val nodes = document.getElementsByTagName("string")
            return buildMap {
                for (index in 0 until nodes.length) {
                    val element = nodes.item(index) as Element
                    put(element.getAttribute("name"), element.textContent)
                }
            }
        }
        val english = resources("values")
        val czech = resources("values-cs")
        AchievementRegistry.definitions.forEach { badge ->
            listOf("name", "description", "requirement", "unit").forEach { suffix ->
                val key = "badge_${badge.id}_$suffix"
                assertTrue("Missing English $key", !english[key].isNullOrBlank())
                assertTrue("Missing Czech $key", !czech[key].isNullOrBlank())
            }
        }
        assertEquals("First Notes", english.getValue("badge_first_notes_name"))
        assertEquals("První tóny", czech.getValue("badge_first_notes_name"))
        assertEquals("Expanded", english.getValue("discover_expanded"))
        assertEquals("Rozbaleno", czech.getValue("discover_expanded"))
        assertEquals("Collapsed", english.getValue("discover_collapsed"))
        assertEquals("Sbaleno", czech.getValue("discover_collapsed"))
    }

    @Test fun cardLabelsUseConciseLocalizedHierarchy() {
        val root = File(System.getProperty("goldberg.projectRoot") ?: if (File("src/main/AndroidManifest.xml").isFile) ".." else ".")
        fun resources(language: String): Map<String, String> {
            val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(root, "app/src/main/res/$language/strings.xml"))
            val nodes = document.getElementsByTagName("string")
            return buildMap {
                for (index in 0 until nodes.length) {
                    val element = nodes.item(index) as Element
                    put(element.getAttribute("name"), element.textContent)
                }
            }
        }
        val english = resources("values")
        val czech = resources("values-cs")
        assertEquals("Permanently unlocked", english.getValue("msg_permanently_earned_4658"))
        assertEquals("Trvale odemčeno", czech.getValue("msg_permanently_earned_4658"))
        assertEquals("Progress", english.getValue("msg_current_recorded_progress_0454"))
        assertEquals("Postup", czech.getValue("msg_current_recorded_progress_0454"))
        assertEquals("Requirement", english.getValue("achievement_requirement_label"))
        assertEquals("Podmínka", czech.getValue("achievement_requirement_label"))
        assertEquals("Earned %1\$s", english.getValue("msg_unlocked_localdate_badge_unlockedat_5f9a"))
        assertEquals("Earned %1\$s (%2\$s)", english.getValue("msg_unlocked_localdatetime_badge_unlockedat_5e87"))
        assertEquals("Získáno %1\$s (%2\$s)", czech.getValue("msg_unlocked_localdatetime_badge_unlockedat_5e87"))
        assertEquals("%3\$s: %1\$d/%2\$d", english.getValue("progress_fraction"))
        assertEquals("%3\$s: %1\$d/%2\$d", czech.getValue("progress_fraction"))
        assertEquals("Objevy", czech.getValue("badge_curious_pianist_unit"))
        assertEquals("Cvičení", czech.getValue("badge_first_notes_unit"))
        assertFalse(english.containsKey("msg_zoneid_systemdefault_id_first_verified_unloc_caf7"))
        assertFalse(czech.containsKey("msg_zoneid_systemdefault_id_first_verified_unloc_caf7"))
    }
}
