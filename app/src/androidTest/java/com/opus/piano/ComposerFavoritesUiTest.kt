package com.opus.piano

import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.opus.piano.data.CatalogComposer
import com.opus.piano.data.catalogue.CatalogueEntity
import com.opus.piano.data.catalogue.CatalogueRowInfo
import com.opus.piano.data.CatalogSnapshot
import com.opus.piano.data.CatalogWork
import com.opus.piano.data.FavoriteComposer
import com.opus.piano.ui.CatalogueFavoriteComposerRow
import com.opus.piano.ui.CatalogueRow
import com.opus.piano.ui.ComposerFavoriteButton
import com.opus.piano.ui.FavoriteComposerStrip
import com.opus.piano.ui.OpusTheme
import com.opus.piano.ui.WorkCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Semantics tests for the composer entry points: a composition card keeps opening the composition
 * while its composer name is its own target, and the favorite-composer star and shortcut row stay
 * bound to the canonical catalogue id. They assert behaviour, not pixels.
 */
@RunWith(AndroidJUnit4::class)
class ComposerFavoritesUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComposeTestHostActivity>()

    private fun label(id: Int) = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        .targetContext.getString(id)
    private fun favoriteLabel(id: Int) = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        .targetContext.getString(id, beethoven.name)

    private val beethoven = CatalogComposer("composer-beethoven", "Ludwig van Beethoven", "1770-12-17", "1827-03-26", "Classical")
    private val sonata = CatalogWork("work-1", "composer-beethoven", "Piano Sonata No. 14")

    @Test fun composerNameOnCompositionCardOpensThatComposer() {
        var openedWork: String? = null
        var openedComposer: String? = null
        compose.setContent {
            OpusTheme("Light") {
                WorkCard(sonata, beethoven, false, false, { openedWork = sonata.id }, add = {}, composerPage = { openedComposer = it })
            }
        }
        compose.onNodeWithText(beethoven.name).performClick()
        assertEquals("composer-beethoven", openedComposer)
        assertNull("The composition must not open from the composer name.", openedWork)
    }

    @Test fun compositionCardStillOpensTheComposition() {
        var openedWork: String? = null
        var openedComposer: String? = null
        compose.setContent {
            OpusTheme("Light") {
                WorkCard(sonata, beethoven, false, false, { openedWork = sonata.id }, add = {}, composerPage = { openedComposer = it })
            }
        }
        // Tap the card body itself, away from the composer sub-target and the add button.
        compose.onNode(hasText(sonata.title) and hasClickAction())
            .performTouchInput { click(androidx.compose.ui.geometry.Offset(12f, 12f)) }
        assertEquals("work-1", openedWork)
        assertNull("The composer must not open from the composition title.", openedComposer)
    }

    @Test fun compositionWithoutComposerKeepsOnlyTheCompositionAction() {
        var openedWork: String? = null
        var openedComposer: String? = null
        val orphan = CatalogWork("work-2", "", "Anonymous Air")
        compose.setContent {
            OpusTheme("Light") {
                WorkCard(orphan, null, false, false, { openedWork = orphan.id }, add = {}, composerPage = { openedComposer = it })
            }
        }
        compose.onNodeWithText(orphan.title, useUnmergedTree = true).performClick()
        assertEquals("work-2", openedWork)
        assertNull(openedComposer)
    }

    @Test fun catalogueRowComposerNameOpensThatComposerById() {
        var openedEntity: String? = null
        var openedComposer: String? = null
        val entity = CatalogueEntity(id = "work-9", kind = "work", title = "Symphony No. 5")
        val info = CatalogueRowInfo(artistType = "person", composers = listOf(beethoven.name), composerIds = listOf(beethoven.id))
        compose.setContent {
            OpusTheme("Light") {
                CatalogueRow(entity, info = info, openComposer = { openedComposer = it }) { openedEntity = entity.id }
            }
        }
        compose.onNodeWithText(beethoven.name, useUnmergedTree = true).performClick()
        assertEquals("composer-beethoven", openedComposer)
        assertNull("The composition row must not open from the composer name.", openedEntity)
    }

    @Test fun catalogueRowComposerWithoutIdentityIsNotALink() {
        val entity = CatalogueEntity(id = "work-10", kind = "work", title = "Symphony No. 6")
        val info = CatalogueRowInfo(artistType = "person", composers = listOf("Unresolved Composer"))
        compose.setContent {
            OpusTheme("Light") { CatalogueRow(entity, info = info, openComposer = { }) { } }
        }
        compose.onNodeWithText("Unresolved Composer", useUnmergedTree = true).assertHasNoClickAction()
    }

    @Test fun starRequestsTheFavoriteUsingTheComposerId() {
        var toggled: Pair<String, Boolean>? = null
        compose.setContent {
            OpusTheme("Light") { ComposerFavoriteButton(beethoven, false, { id, selected -> toggled = id to selected }) }
        }
        compose.onNodeWithContentDescription(favoriteLabel(R.string.composer_favorite_add)).performClick()
        assertEquals("composer-beethoven" to true, toggled)
    }

    @Test fun filledStarOffersRemovalOfTheFavorite() {
        var toggled: Pair<String, Boolean>? = null
        compose.setContent {
            OpusTheme("Light") { ComposerFavoriteButton(beethoven, true, { id, selected -> toggled = id to selected }) }
        }
        compose.onNodeWithContentDescription(favoriteLabel(R.string.composer_favorite_remove)).performClick()
        assertEquals("composer-beethoven" to false, toggled)
    }

    @Test fun favoriteComposerStripListsAndOpensFavorites() {
        var openedComposer: String? = null
        val snapshot = CatalogSnapshot(listOf(beethoven), listOf(sonata))
        val favorites = listOf(FavoriteComposer("composer-beethoven", 1L))
        compose.setContent {
            OpusTheme("Light") { FavoriteComposerStrip(snapshot, favorites, { openedComposer = it }, { _, _ -> }) }
        }
        compose.onNodeWithText(label(R.string.ui010_favorite_composers)).assertExists()
        compose.onNodeWithText(beethoven.name, useUnmergedTree = true).performClick()
        assertEquals("composer-beethoven", openedComposer)
    }

    @Test fun favoriteComposerCardOpensTheProfileFromItsPortrait() {
        var openedComposer: String? = null
        val artists = listOf(CatalogueEntity(id = beethoven.id, kind = "artist", title = beethoven.name))
        val favorites = listOf(FavoriteComposer(beethoven.id, 1L))
        compose.setContent {
            OpusTheme("Light") {
                CatalogueFavoriteComposerRow(artists, favorites, { openedComposer = it }, { _, _ -> })
            }
        }
        // Tap inside the portrait: the card, not a portrait-credits dialog, must handle it.
        compose.onNode(hasText(beethoven.name) and hasClickAction())
            .performTouchInput { click(androidx.compose.ui.geometry.Offset(16f, 16f)) }
        assertEquals("composer-beethoven", openedComposer)
    }

    @Test fun favoriteComposerStripIsAbsentWithoutFavorites() {
        compose.setContent {
            OpusTheme("Dark") { FavoriteComposerStrip(CatalogSnapshot(emptyList(), emptyList()), emptyList(), {}, { _, _ -> }) }
        }
        compose.onNodeWithText(label(R.string.ui010_favorite_composers)).assertDoesNotExist()
    }
}
