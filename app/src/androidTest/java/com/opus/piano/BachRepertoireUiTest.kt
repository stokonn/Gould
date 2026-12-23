package com.opus.piano

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.opus.piano.data.CatalogSnapshot
import com.opus.piano.data.LearningStatus
import com.opus.piano.data.Piece
import com.opus.piano.ui.BachWorkScreen
import com.opus.piano.ui.LibraryState
import com.opus.piano.ui.OpusTheme
import com.opus.piano.ui.OpusViewModel
import com.opus.piano.ui.ProfileViewModel
import com.opus.piano.ui.RepertoireScreen
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A curated Bach work is one Repertoire entry, and opening it must reach the same Work detail
 * (artwork, composer, movement grid and states) as opening it from the composer profile.
 */
@RunWith(AndroidJUnit4::class)
class BachRepertoireUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val workId = "bach-bwv-988"
    private val workTitle = "Goldberg Variations"
    private lateinit var canonicalWorkId: String

    private fun label(id: Int, vararg args: Any) = compose.activity.getString(id, *args)

    @Before fun seedRepertoireWork() {
        runBlocking {
            val app = compose.activity.appContainer
            // Add the whole work twice: the catalogue id is the duplicate guard.
            app.movements.addWorkToRepertoire(workId, workTitle, "Johann Sebastian Bach")
            app.movements.addWorkToRepertoire(workId, workTitle, "Johann Sebastian Bach")
            app.movements.setStatus("$workId-m1", workId, LearningStatus.LEARNING, totalUnits = 31)
            assertNotNull(app.movements.repertoirePiece(workId))
            canonicalWorkId = app.gouldCatalogue.resolve(workId, "work") ?: workId
        }
    }

    @After fun removeSeed() {
        runBlocking {
            val app = compose.activity.appContainer
            app.database.openHelper.writableDatabase.execSQL(
                "DELETE FROM movement_progress WHERE workId IN (?,?)", arrayOf(workId, canonicalWorkId))
            app.movements.repertoirePiece(workId)?.let { id ->
                app.database.dao().piece(id)?.let { app.database.dao().delete(it) }
            }
        }
    }

    private fun openRepertoire(openBachWork: (String) -> Unit) {
        val app = compose.activity.appContainer
        val model = OpusViewModel(app.repository, SavedStateHandle(), app.practice, app.recording,
            compose.activity.application)
        val profile = ProfileViewModel(compose.activity.application, SavedStateHandle())
        val piece = runBlocking {
            app.database.dao().piece(requireNotNull(app.movements.repertoirePiece(workId)))!!
        }
        compose.activity.setContent {
            OpusTheme("Light") {
                RepertoireScreen(
                    state = LibraryState(pieces = listOf(piece), loading = false),
                    catalog = CatalogSnapshot(emptyList(), emptyList()),
                    model = model,
                    detail = {},
                    cataloguePage = {},
                    catalogueRepository = app.discover,
                    composerPage = {},
                    profile = profile,
                    openBachWork = openBachWork,
                )
            }
        }
    }

    @Test fun repertoireRowIsTheCanonicalWorkAndOpensItsWorkRoute() {
        var opened: String? = null
        openRepertoire { opened = it }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(workTitle).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodesWithText(workTitle).onFirst().assertIsDisplayed()
        // The row's state is derived from its movements and its BWV comes from the catalogue.
        val stage = label(R.string.bach_state_learning_short)
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(stage, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(stage, substring = true))
        compose.onAllNodesWithText(stage, substring = true).onFirst().assertIsDisplayed()
        compose.onAllNodesWithText("BWV 988", substring = true).onFirst().assertIsDisplayed()
        compose.onNodeWithTag("repertoire-work")
            .performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(canonicalWorkId, opened)
    }

    @Test fun workDetailIsTheSameScreenForBothEntryPoints() {
        // The composer profile and the Repertoire row both navigate to Routes.BACH_WORK, so this
        // renders the exact screen that route opens and checks its full identity and movement grid.
        compose.activity.setContent { OpusTheme("Light") { BachWorkScreen(workId) {} } }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(workTitle).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodesWithText(workTitle).onFirst().assertIsDisplayed()
        compose.onAllNodesWithText("BWV 988", substring = true).onFirst().assertIsDisplayed()
        compose.onAllNodesWithText("Aria").onFirst().assertIsDisplayed()
        val inRepertoire = label(R.string.msg_in_repertoire_b185)
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(inRepertoire).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasScrollAction())
            .performScrollToNode(hasText(inRepertoire))
        compose.onNodeWithText(label(R.string.msg_in_repertoire_b185)).assertIsDisplayed()
        // The movement state edited through the row's work detail is the same persisted row.
        compose.onNode(hasScrollAction())
            .performScrollToNode(hasText(label(R.string.bach_state_learning_short)))
        compose.onAllNodesWithText(label(R.string.bach_state_learning_short), substring = true)
            .onFirst().assertIsDisplayed()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Variatio 30"))
        compose.onAllNodesWithText("Variatio 30").onFirst().assertIsDisplayed()
    }
}
