package com.opus.piano

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.opus.piano.data.JournalSummary
import com.opus.piano.data.LearningStatus
import com.opus.piano.data.Piece
import com.opus.piano.i18n.L
import com.opus.piano.ui.ActivityViewModel
import com.opus.piano.ui.BalancedHome
import com.opus.piano.ui.LibraryFilterSort
import com.opus.piano.ui.LibraryState
import com.opus.piano.ui.OpusTheme
import com.opus.piano.ui.ProfileScreen
import com.opus.piano.ui.ProfileViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Behavioural checks for the corrected Library header and Home layout. They assert semantics and
 * selection wiring, not pixels: the theme/property colours are pinned by [ThemeAccentTest].
 */
@RunWith(AndroidJUnit4::class)
class LibraryHomeNavigationUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun label(id: Int) = compose.activity.getString(id)

    @Test fun filterAndSortLivesInTheHeaderAndKeepsEveryOptionWorking() {
        var sort: String? = null
        var stage: String? = "unset"
        compose.activity.setContent {
            OpusTheme("Light") {
                LibraryFilterSort(sort = "Recently practiced", stage = null,
                    onSort = { sort = it }, onStage = { stage = it })
            }
        }
        // One combined control, present in the header rather than below a search field.
        compose.onNodeWithTag("library-filter-sort").assertIsDisplayed()

        compose.onNodeWithTag("library-filter-sort").performClick()
        compose.onNodeWithText(label(R.string.msg_sort_adc4)).assertIsDisplayed()
        compose.onNodeWithText(label(R.string.library_filter_stage)).assertIsDisplayed()
        listOf(R.string.label_alphabetical, R.string.label_composer,
            R.string.label_recently_added, R.string.label_recently_practiced).forEach {
            compose.onNodeWithText(label(it)).assertIsDisplayed()
        }
        compose.onNodeWithText(label(R.string.library_filter_all)).assertIsDisplayed()
        LearningStatus.entries.forEach {
            compose.onNodeWithText(L.fixed(it.label)).assertIsDisplayed()
        }

        compose.onNodeWithText(label(R.string.label_alphabetical)).performClick()
        assertEquals("Alphabetical", sort)

        compose.onNodeWithTag("library-filter-sort").performClick()
        compose.onNodeWithText(L.fixed(LearningStatus.READY.label)).performClick()
        assertEquals(LearningStatus.READY.name, stage)

        compose.onNodeWithTag("library-filter-sort").performClick()
        compose.onNodeWithText(label(R.string.library_filter_all)).performClick()
        assertNull(stage)
    }

    @Test fun homeHasNoSettingsGearAndContinuePracticingStillStartsThePiece() {
        val piece = Piece(id = 1, title = "Nocturne", composer = "Chopin")
        val library = LibraryState(
            pieces = listOf(piece),
            loading = false,
            summary = JournalSummary(practiceTotals = mapOf(1L to 3_600_000L),
                lastPractice = mapOf(1L to System.currentTimeMillis())),
        )
        val activity = ActivityViewModel(compose.activity.appContainer.activityRepository)
        var started: Piece? = null
        compose.activity.setContent {
            OpusTheme("Light") {
                BalancedHome(library, "Test", { started = it }, {}, {},
                    activity = activity)
            }
        }
        compose.onNodeWithContentDescription(label(R.string.msg_settings_c7f7)).assertDoesNotExist()
        compose.onNodeWithText(label(R.string.home_continue_action)).assertIsDisplayed().performClick()
        assertEquals("Nocturne", started?.title)
    }

    @Test fun settingsStaysReachableFromTheProfileHeader() {
        val profile = ProfileViewModel(compose.activity.application, SavedStateHandle())
        var settingsOpened = false
        compose.activity.setContent {
            OpusTheme("Light") {
                ProfileScreen(LibraryState(), emptyList(), profile,
                    settingsAction = { settingsOpened = true },
                    allBadges = {}, history = {}, badgeDetail = {})
            }
        }
        compose.onNodeWithContentDescription(L.fixed("Settings")).assertIsDisplayed().performClick()
        assertTrue(settingsOpened)
    }
}
