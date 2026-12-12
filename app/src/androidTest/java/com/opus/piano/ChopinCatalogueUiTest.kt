package com.opus.piano

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.opus.piano.i18n.L
import com.opus.piano.ui.CatalogueWorkScreen
import com.opus.piano.ui.OpusTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Chopin profile reuses the shared curated Work detail: the same artwork slot, composer
 * identity, movement grid and states as Bach. This renders the exact screen the composer profile
 * and the Repertoire route open, and checks a multi-movement Chopin work end to end.
 */
@RunWith(AndroidJUnit4::class)
class ChopinCatalogueUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val workId = "chopin-preludes-op-28"
    private val workTitle = "24 Preludes, Op. 28"

    @Test fun chopinWorkDetailUsesTheSharedComponentAndFullMovementGrid() {
        compose.activity.setContent { OpusTheme("Light") { CatalogueWorkScreen(workId, back = {}) {} } }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(workTitle).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodesWithText(workTitle).onFirst().assertIsDisplayed()
        compose.onAllNodesWithText("Frédéric Chopin", substring = true).onFirst().assertIsDisplayed()
        compose.onAllNodesWithText("Op. 28", substring = true).onFirst().assertIsDisplayed()
        compose.onAllNodesWithText("Prelude no. 1 in C major").onFirst().performClick()
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText("Part 1 of 24", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodesWithText("Part 1 of 24", substring = true).onFirst().assertIsDisplayed()
        // The one duration control is free-form; the presets are shortcuts, not a fixed length.
        compose.onAllNodesWithText(L.s(R.string.bach_add_practice)).onFirst().performClick()
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(L.s(R.string.bach_practice_minutes)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(L.s(R.string.bach_practice_minutes)).assertIsDisplayed()
    }

    @Test fun longTitlesAndTwentyFourthPreludeRemainReachable() {
        compose.activity.setContent { OpusTheme("Nocturne") { CatalogueWorkScreen(workId, back = {}) {} } }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(workTitle).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Prelude no. 24 in D minor"))
        compose.onAllNodesWithText("Prelude no. 24 in D minor").onFirst().assertIsDisplayed()
    }
}
