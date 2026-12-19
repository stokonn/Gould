package com.opus.piano

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.opus.piano.data.AchievementRegistry
import com.opus.piano.data.BadgeProgress
import com.opus.piano.i18n.L
import com.opus.piano.ui.AchievementCard
import com.opus.piano.ui.OpusTheme
import com.opus.piano.ui.achievementDate
import com.opus.piano.ui.achievementDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class AchievementCardsUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun localizationContext(language: String): Context =
        compose.activity.createConfigurationContext(Configuration(compose.activity.resources.configuration).apply {
            setLocales(LocaleList.forLanguageTags(language))
        })

    private fun cardState(context: Context, expanded: Boolean): SemanticsMatcher =
        SemanticsMatcher.expectValue(
            SemanticsProperties.StateDescription,
            context.getString(if (expanded) R.string.discover_expanded else R.string.discover_collapsed),
        )

    @Test fun collapsedEarnedCardHidesDetailsAndExpandsInPlace() {
        val english = localizationContext("en")
        L.refresh("en")
        val definition = AchievementRegistry.definitions.first { it.id == "first_notes" }
        val unlockedAt = Instant.parse("2026-05-20T12:00:00Z").toEpochMilli()
        val badge = BadgeProgress(definition, current = definition.target, unlockedAt = unlockedAt)
        val zone = ZoneId.systemDefault()
        val description = english.getString(R.string.badge_first_notes_description)
        val requirement = english.getString(R.string.badge_first_notes_requirement)
        val requirementLabel = english.getString(R.string.achievement_requirement_label)
        val progressLabel = english.getString(R.string.msg_current_recorded_progress_0454)
        val permanentChip = english.getString(R.string.msg_permanently_earned_4658)
        val status = english.getString(
            R.string.msg_unlocked_localdate_badge_unlockedat_5f9a,
            achievementDate(unlockedAt, L.locale, zone),
        )
        val timestamp = english.getString(
            R.string.msg_unlocked_localdatetime_badge_unlockedat_5e87,
            achievementDateTime(unlockedAt, L.locale, zone),
            zone.id,
        )
        try {
            compose.activity.setContent { OpusTheme("Light") { AchievementCard(badge) } }

            compose.onNodeWithText(status).assertIsDisplayed()
            compose.onNodeWithText(english.getString(R.string.label_common)).assertIsDisplayed()
            compose.onNodeWithTag("achievement-card-first_notes").assert(cardState(english, false))
            compose.onAllNodesWithTag("achievement-progress-first_notes").assertCountEquals(0)
            compose.onNodeWithText(description).assertDoesNotExist()
            compose.onNodeWithText(requirement).assertDoesNotExist()
            compose.onNodeWithText(requirementLabel).assertDoesNotExist()
            compose.onNodeWithText(progressLabel).assertDoesNotExist()
            compose.onNodeWithText(permanentChip).assertDoesNotExist()

            compose.onNodeWithTag("achievement-card-first_notes").performClick()
            compose.waitForIdle()

            compose.onNodeWithTag("achievement-card-first_notes").assert(cardState(english, true))
            compose.onNodeWithText(description).assertIsDisplayed()
            compose.onNodeWithText(requirementLabel).assertIsDisplayed()
            compose.onNodeWithText(requirement).assertIsDisplayed()
            compose.onNodeWithText(progressLabel).assertIsDisplayed()
            compose.onNodeWithText(permanentChip).assertIsDisplayed()
            compose.onNodeWithText(timestamp).assertIsDisplayed()
        } finally {
            L.clearOverride()
        }
    }

    @Test fun collapsedLockedCardShowsProgressBarAndExpandsDetails() {
        val english = localizationContext("en")
        L.refresh("en")
        val definition = AchievementRegistry.definitions.first { it.id == "dedicated_musician" }
        val badge = BadgeProgress(definition, current = 3, unlockedAt = null)
        val description = english.getString(R.string.badge_dedicated_musician_description)
        val requirement = english.getString(R.string.badge_dedicated_musician_requirement)
        val requirementLabel = english.getString(R.string.achievement_requirement_label)
        val progressLabel = english.getString(R.string.msg_current_recorded_progress_0454)
        val progress = english.getString(R.string.progress_fraction, 3, 10, "Sessions")
        try {
            compose.activity.setContent { OpusTheme("Light") { AchievementCard(badge) } }

            compose.onNodeWithText(progress).assertIsDisplayed()
            compose.onNodeWithTag("achievement-progress-dedicated_musician").assertExists()
            compose.onNodeWithText(description).assertDoesNotExist()
            compose.onNodeWithText(requirement).assertDoesNotExist()
            compose.onNodeWithText(requirementLabel).assertDoesNotExist()

            compose.onNodeWithTag("achievement-card-dedicated_musician").performClick()
            compose.waitForIdle()

            compose.onNodeWithTag("achievement-card-dedicated_musician").assert(cardState(english, true))
            compose.onNodeWithText(description).assertIsDisplayed()
            compose.onNodeWithText(requirementLabel).assertIsDisplayed()
            compose.onNodeWithText(requirement).assertIsDisplayed()
            compose.onNodeWithText(progressLabel).assertIsDisplayed()
            compose.onAllNodesWithText(progress).assertCountEquals(2)
            compose.onNodeWithText(english.getString(R.string.msg_permanently_earned_4658)).assertDoesNotExist()
        } finally {
            L.clearOverride()
        }
    }

    @Test fun earnedAndLockedCardsShareOneCollapsedCardHeight() {
        L.refresh("en")
        val definitions = listOf("first_notes", "dedicated_musician", "chopin_enthusiast")
            .map { id -> AchievementRegistry.definitions.first { it.id == id } }
        val badges = listOf(
            BadgeProgress(definitions[0], current = 1, unlockedAt = Instant.parse("2026-05-20T12:00:00Z").toEpochMilli()),
            BadgeProgress(definitions[1], current = 4, unlockedAt = null),
            BadgeProgress(definitions[2], current = 1, unlockedAt = null),
        )
        try {
            compose.activity.setContent {
                OpusTheme("Light") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        badges.forEach { badge -> AchievementCard(badge, Modifier.fillMaxWidth()) }
                    }
                }
            }
            compose.waitForIdle()
            val heights = badges.map { badge ->
                compose.onNodeWithTag("achievement-card-${badge.definition.id}")
                    .fetchSemanticsNode().boundsInRoot.height
            }
            assertEquals(1, heights.distinct().size)
            assertTrue(heights.single() > 0f)
            badges.forEach { badge ->
                compose.onNodeWithTag("achievement-card-${badge.definition.id}").assertExists()
            }
        } finally {
            L.clearOverride()
        }
    }

    @Test fun achievementTitlesStayCenteredAcrossTheWholeCard() {
        L.refresh("en")
        val entries = listOf(
            "first_notes" to BadgeProgress(
                AchievementRegistry.definitions.first { it.id == "first_notes" },
                current = 1,
                unlockedAt = Instant.parse("2026-05-20T12:00:00Z").toEpochMilli(),
            ),
            "dedicated_musician" to BadgeProgress(
                AchievementRegistry.definitions.first { it.id == "dedicated_musician" },
                current = 4,
                unlockedAt = null,
            ),
            "first_movement_ready" to BadgeProgress(
                AchievementRegistry.definitions.first { it.id == "first_movement_ready" },
                current = 0,
                unlockedAt = null,
            ),
            "chopin_enthusiast" to BadgeProgress(
                AchievementRegistry.definitions.first { it.id == "chopin_enthusiast" },
                current = 1,
                unlockedAt = null,
            ),
        )
        try {
            compose.activity.setContent {
                OpusTheme("Light") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        entries.forEach { (_, badge) -> AchievementCard(badge, Modifier.fillMaxWidth()) }
                    }
                }
            }
            compose.waitForIdle()
            entries.forEach { (id, _) ->
                val card = compose.onNodeWithTag("achievement-card-$id").fetchSemanticsNode().boundsInRoot
                val title = compose.onNodeWithTag("achievement-title-$id").fetchSemanticsNode().boundsInRoot
                val titleText = compose.onNodeWithTag("achievement-title-text-$id").fetchSemanticsNode().boundsInRoot
                assertEquals(card.center.x, title.center.x, 1f)
                assertEquals(card.center.x, titleText.center.x, 1f)
                assertTrue(title.left >= card.left && title.right <= card.right)
                assertTrue(titleText.left >= card.left && titleText.right <= card.right)
                assertTrue("Title must fit in two lines", titleText.height <= title.height + 2f)
            }
        } finally {
            L.clearOverride()
        }
    }

    @Test fun achievementCardsRenderCzechText() {
        val czech = localizationContext("cs")
        L.refresh("cs")
        val definition = AchievementRegistry.definitions.first { it.id == "first_notes" }
        val badge = BadgeProgress(definition, current = 0, unlockedAt = null)
        val description = czech.getString(R.string.badge_first_notes_description)
        val requirementLabel = czech.getString(R.string.achievement_requirement_label)
        val progressLabel = czech.getString(R.string.msg_current_recorded_progress_0454)
        val progress = czech.getString(
            R.string.progress_fraction,
            badge.current,
            badge.definition.target,
            czech.getString(R.string.badge_first_notes_unit),
        )
        try {
            compose.activity.setContent { OpusTheme("Light") { AchievementCard(badge) } }
            compose.onNodeWithText("První tóny").assertIsDisplayed()
            compose.onNodeWithText(progress).assertIsDisplayed()
            compose.onNodeWithText(description).assertDoesNotExist()
            compose.onNodeWithTag("achievement-card-first_notes").assert(cardState(czech, false))
            compose.onNodeWithTag("achievement-card-first_notes").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("achievement-card-first_notes").assert(cardState(czech, true))
            compose.onNodeWithText(description).assertIsDisplayed()
            compose.onNodeWithText(requirementLabel).assertIsDisplayed()
            compose.onNodeWithText(progressLabel).assertIsDisplayed()
            compose.onAllNodesWithText(progress).assertCountEquals(2)
        } finally {
            L.clearOverride()
        }
    }

    @Test fun earnedCzechCardShowsCompactPermanentChipAndDate() {
        val czech = localizationContext("cs")
        L.refresh("cs")
        val definition = AchievementRegistry.definitions.first { it.id == "first_notes" }
        val unlockedAt = Instant.parse("2026-05-20T12:00:00Z").toEpochMilli()
        val badge = BadgeProgress(definition, current = definition.target, unlockedAt = unlockedAt)
        val zone = ZoneId.systemDefault()
        val timestamp = czech.getString(
            R.string.msg_unlocked_localdatetime_badge_unlockedat_5e87,
            achievementDateTime(unlockedAt, L.locale, zone),
            zone.id,
        )
        try {
            compose.activity.setContent { OpusTheme("Light") { AchievementCard(badge) } }
            compose.onNodeWithTag("achievement-card-first_notes").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("Trvale odemčeno").assertIsDisplayed()
            compose.onNodeWithText("Podmínka").assertIsDisplayed()
            compose.onNodeWithText("Postup").assertIsDisplayed()
            compose.onNodeWithText(timestamp).assertIsDisplayed()
        } finally {
            L.clearOverride()
        }
    }
}
