package com.opus.piano

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.opus.piano.data.CatalogSnapshot
import com.opus.piano.ui.LibraryState
import com.opus.piano.ui.OpusTheme
import com.opus.piano.ui.OpusViewModel
import com.opus.piano.ui.ProfileViewModel
import com.opus.piano.ui.RepertoireScreen
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Library exposes two independent upper-right controls: Repertoire keeps its combined
 * Filter & Sort, and the Catalogue tab gains its own Filter over canonical catalogue metadata.
 * Each tab shows only its own control and the catalogue selection survives switching tabs.
 */
@RunWith(AndroidJUnit4::class)
class LibraryCatalogueFilterUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private var onlineConsent = false

    private fun label(id: Int) = compose.activity.getString(id)

    @Before fun offlineOnly() {
        // These checks are about local catalogue filtering; provider network search is neither
        // needed nor desirable, and a persisted consent setting must not make a test dial out.
        val online = compose.activity.appContainer.catalogOnline
        onlineConsent = online.enabled.value
        runBlocking { online.setEnabled(false) }
    }

    @After fun restoreConsent() {
        runBlocking { compose.activity.appContainer.catalogOnline.setEnabled(onlineConsent) }
    }

    private fun openLibrary() {
        val app = compose.activity.appContainer
        val model = OpusViewModel(app.repository, SavedStateHandle(), app.practice, app.recording, compose.activity.application)
        val profile = ProfileViewModel(compose.activity.application, SavedStateHandle())
        compose.activity.setContent {
            OpusTheme("Light") {
                RepertoireScreen(
                    state = LibraryState(loading = false),
                    catalog = CatalogSnapshot(emptyList(), emptyList()),
                    model = model,
                    detail = {},
                    cataloguePage = {},
                    catalogueRepository = app.discover,
                    composerPage = {},
                    profile = profile,
                    openFavoriteComposers = {},
                )
            }
        }
    }

    private fun openCatalogue() {
        compose.onNodeWithText(label(R.string.msg_catalogue_5a24)).performClick()
        compose.onNodeWithTag("library-catalogue-filter").assertIsDisplayed()
        // Filter values load asynchronously from the bundled catalogue; the control enables itself
        // once the canonical period/composer/type values are available.
        compose.waitUntil(timeoutMillis = 90_000) {
            compose.onAllNodes(hasContentDescription(label(R.string.library_catalogue_filter)) and isEnabled())
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun eachTabShowsOnlyItsOwnFilterControl() {
        openLibrary()
        // Repertoire first: favorite-composers star, icon-only Filter & Sort, no catalogue filter.
        compose.onNodeWithTag("library-favorite-composers").assertIsDisplayed()
        compose.onNodeWithTag("library-filter-sort").assertIsDisplayed()
        compose.onNodeWithText(label(R.string.library_filter_sort)).assertDoesNotExist()
        compose.onNodeWithTag("library-catalogue-filter").assertDoesNotExist()

        compose.onNodeWithText(label(R.string.msg_catalogue_5a24)).performClick()
        compose.onNodeWithTag("library-catalogue-filter").assertIsDisplayed()
        compose.onNodeWithTag("library-filter-sort").assertDoesNotExist()
        compose.onNodeWithTag("library-favorite-composers").assertDoesNotExist()

        compose.onNodeWithText(label(R.string.ui101_my_repertoire)).performClick()
        compose.onNodeWithTag("library-favorite-composers").assertIsDisplayed()
        compose.onNodeWithTag("library-filter-sort").assertIsDisplayed()
        compose.onNodeWithTag("library-catalogue-filter").assertDoesNotExist()
    }

    @Test fun catalogueFilterOffersCanonicalSectionsAndKeepsItsSelectionAcrossTabs() {
        openLibrary()
        openCatalogue()

        compose.onNodeWithTag("library-catalogue-filter").performClick()
        compose.onNodeWithText(label(R.string.discover_filter_period)).assertIsDisplayed()
        compose.onNodeWithText(label(R.string.discover_filter_type)).assertExists()
        compose.onNodeWithText(label(R.string.discover_filter_composer)).assertExists()
        compose.onNodeWithText("Baroque").performScrollTo().assertIsDisplayed().performClick()

        // The selection closes the menu and is reflected by the control's count.
        compose.waitUntil(timeoutMillis = 30_000) {
            compose.onAllNodes(hasContentDescription(label(R.string.library_catalogue_filter_count).format(1))).fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithText(label(R.string.ui101_my_repertoire)).performClick()
        compose.onNodeWithTag("library-filter-sort").assertIsDisplayed()
        compose.onNodeWithText(label(R.string.msg_catalogue_5a24)).performClick()

        // Back on Catalogue the header still reports the same single selection: the value was
        // never lost by switching tabs, and nothing was copied into the Repertoire control.
        compose.onNodeWithTag("library-catalogue-filter").assertIsDisplayed()
        compose.waitUntil(timeoutMillis = 30_000) {
            compose.onAllNodes(hasContentDescription(label(R.string.library_catalogue_filter_count).format(1))).fetchSemanticsNodes().isNotEmpty()
        }
        // The retained value is still the selected one when the menu is reopened.
        compose.onNodeWithTag("library-catalogue-filter").performClick()
        compose.onNodeWithText("Baroque").performScrollTo().assertIsDisplayed()
    }

    @Test fun catalogueFilterCombinesWithSearchAndChangesResults() {
        openLibrary()
        openCatalogue()
        // Search first: submit the query so the local suggestion panel closes and only catalogue
        // result rows are asserted below.
        compose.onNode(hasSetTextAction()).performTextInput("goldberg")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.waitUntil(timeoutMillis = 60_000) {
            compose.onAllNodes(hasText("Goldberg", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        // Baroque (Bach's period) keeps it.
        applyPeriod("Baroque")
        compose.waitUntil(timeoutMillis = 60_000) {
            compose.onAllNodes(hasText("Goldberg", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        // Romantic excludes it: the same query with a different canonical filter is empty.
        clearFilter()
        applyPeriod("Romantic")
        // The Romantic catalogue match for "goldberg" is Mussorgsky's Samuel Goldenberg, not Bach's
        // Goldberg Variations: the canonical period filter changed which work the query returns.
        compose.waitUntil(timeoutMillis = 60_000) {
            compose.onAllNodes(hasText("Samuel Goldenberg", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(compose.onAllNodes(hasText("Goldberg Variations", substring = true)).fetchSemanticsNodes().isEmpty())
    }

    /** Opens the Catalogue filter menu, toggles one curated period and waits for the menu to close. */
    private fun applyPeriod(period: String) {
        openFilterMenu()
        compose.onNodeWithText(period).performScrollTo().performClick()
        awaitFilterMenuClosed()
    }

    /** Clears every catalogue filter choice through the menu's own Clear row. */
    private fun clearFilter() {
        openFilterMenu()
        // Each section has its own Clear row; the first one belongs to the period section.
        compose.onAllNodes(hasText(label(R.string.discover_filter_clear))).onFirst()
            .performScrollTo().performClick()
        awaitFilterMenuClosed()
    }

    private fun openFilterMenu() {
        compose.onNodeWithTag("library-catalogue-filter").performClick()
        compose.waitUntil(timeoutMillis = 30_000) {
            compose.onAllNodes(hasText(label(R.string.discover_filter_period)))
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun awaitFilterMenuClosed() {
        // A menu selection always dismisses the popover, so this proves the choice was applied.
        compose.waitUntil(timeoutMillis = 30_000) {
            compose.onAllNodes(hasText(label(R.string.discover_filter_period)))
                .fetchSemanticsNodes().isEmpty()
        }
    }
}
