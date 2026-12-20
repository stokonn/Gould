package com.opus.piano

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.opus.piano.data.CatalogSnapshot
import com.opus.piano.data.FavoriteComposer
import com.opus.piano.ui.FavoriteComposersScreen
import com.opus.piano.ui.LibraryState
import com.opus.piano.ui.OpusTheme
import com.opus.piano.ui.OpusViewModel
import com.opus.piano.ui.ProfileViewModel
import com.opus.piano.ui.RepertoireScreen
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Regression coverage for the original main-Repertoire composer section above the works list and
 * for the separate favourite-only gallery opened by the star. Both read the same persisted
 * favourite-composer rows and canonical catalogue artist IDs.
 */
@RunWith(AndroidJUnit4::class)
class RepertoireComposerSectionUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val bachId = "24f1766e-9635-4d58-a4d4-9413f9f98a4c"
    private val mozartId = "b972f589-fb0e-474e-b64a-803b0364fa75"
    private val beethovenId = "1f9df192-a621-4f54-8850-2c5373b7eac9"
    private var originalFavorites: List<FavoriteComposer> = emptyList()

    private fun label(id: Int) = compose.activity.getString(id)

    @Before fun seedFavourites() {
        val dao = compose.activity.appContainer.database.journalEditsDao()
        originalFavorites = runBlocking { dao.allFavorites() }
        runBlocking {
            listOf(bachId, mozartId, beethovenId).forEach { dao.removeFavorite(it) }
            dao.insertFavorite(FavoriteComposer(bachId, 1L))
            dao.insertFavorite(FavoriteComposer(mozartId, 2L))
        }
    }

    @After fun restoreFavourites() {
        val dao = compose.activity.appContainer.database.journalEditsDao()
        runBlocking {
            listOf(bachId, mozartId, beethovenId).forEach { dao.removeFavorite(it) }
            originalFavorites.forEach { dao.insertFavorite(it) }
        }
    }

    private fun openLibrary(openComposer: (String) -> Unit) {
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
                    composerPage = openComposer,
                    profile = profile,
                    openFavoriteComposers = {},
                )
            }
        }
    }

    @Test fun mainRepertoireKeepsComposerSectionAboveWorksAndOpensComposer() {
        var opened: String? = null
        openLibrary { opened = it }
        compose.waitUntil(timeoutMillis = 90_000) {
            compose.onAllNodesWithTag("repertoire-composer-section").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("repertoire-composer-section").assertIsDisplayed()
        compose.onNodeWithText("Johann Sebastian Bach").assertIsDisplayed()
        compose.onNodeWithText("Wolfgang Amadeus Mozart").assertIsDisplayed()
        compose.onNodeWithText("Ludwig van Beethoven").assertDoesNotExist()

        // The composer section stays above the works list, not inside or after it.
        val section = compose.onNodeWithTag("repertoire-composer-section").fetchSemanticsNode()
        val works = compose.onNodeWithText(label(R.string.library_repertoire_empty_title)).fetchSemanticsNode()
        assertTrue("Composer section must be above the works list", section.boundsInRoot.bottom <= works.boundsInRoot.top + 1f)

        compose.onNodeWithText("Johann Sebastian Bach").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { opened == bachId }
        assertEquals(bachId, opened)
    }

    @Test fun starGalleryShowsOnlyFavouritesAndOpensComposer() {
        val profile = ProfileViewModel(compose.activity.application, SavedStateHandle())
        var opened: String? = null
        compose.activity.setContent {
            OpusTheme("Light") {
                FavoriteComposersScreen(
                    favoritesFlow = profile.favoriteComposers,
                    back = {},
                    openComposer = { opened = it },
                )
            }
        }
        compose.waitUntil(timeoutMillis = 90_000) {
            compose.onAllNodesWithTag("favorite-composers-grid").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("favorite-composer-$bachId").assertIsDisplayed()
        compose.onNodeWithTag("favorite-composer-$mozartId").assertIsDisplayed()
        compose.onNodeWithTag("favorite-composer-$beethovenId").assertDoesNotExist()

        compose.onNodeWithTag("favorite-composer-$bachId").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { opened == bachId }
        assertEquals(bachId, opened)
    }
}
