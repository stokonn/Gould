package com.opus.piano

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.opus.piano.preferences.Appearance
import com.opus.piano.ui.ActivityViewModel
import com.opus.piano.ui.AppearanceScreen
import com.opus.piano.ui.BalancedHome
import com.opus.piano.ui.LibraryState
import com.opus.piano.ui.OpusTheme
import com.opus.piano.ui.ProfileScreen
import com.opus.piano.ui.ProfileViewModel
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Home/Profile layout rendering with customized persisted Appearance values. */
@RunWith(AndroidJUnit4::class)
class AppearanceLayoutUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun label(id: Int) = compose.activity.getString(id)

    @Test fun homeUsesSelectedMetricsAndStoredSectionOrder() {
        val activity = ActivityViewModel(compose.activity.appContainer.activityRepository)
        compose.activity.setContent {
            OpusTheme("Light", appearance = Appearance(
                homeSections = listOf("statistics", "recent"),
                metrics = listOf("pieces", "sessions"),
            )) {
                BalancedHome(LibraryState(), "Test", {}, {}, {}, activity)
            }
        }
        compose.onNodeWithText(label(R.string.profile_repertoire_pieces)).assertIsDisplayed()
        compose.onNodeWithText(label(R.string.profile_practice_sessions)).assertIsDisplayed()
        compose.onNodeWithText(label(R.string.label_today)).assertDoesNotExist()
        compose.onNodeWithText(label(R.string.home_browse_repertoire)).assertIsDisplayed()
    }

    @Test fun themeGalleryShowsAllFourCompleteThemes() {
        val activity = compose.activity
        val profile = ProfileViewModel(activity.application, SavedStateHandle())
        val activityVm = ActivityViewModel(activity.appContainer.activityRepository)
        activity.setContent {
            OpusTheme("Light", appearance = Appearance(
                accent = "Gold",
                unlockedThemes = setOf("Gold", "Olive", "Slate", "Rose"),
            )) {
                AppearanceScreen(profile, activityVm) {}
            }
        }
        listOf(
            R.string.theme_nocturne_ivory,
            R.string.theme_forest_practice,
            R.string.theme_midnight_conservatoire,
            R.string.theme_burgundy_salon,
        ).forEach { compose.onNodeWithText(label(it)).assertExists() }
        assertTrue(compose.onAllNodesWithText(label(R.string.theme_preview_selected)).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun homeShowsEmptyStateWhenAllSectionsAreHidden() {
        val activity = ActivityViewModel(compose.activity.appContainer.activityRepository)
        compose.activity.setContent {
            OpusTheme("Light", appearance = Appearance(hiddenHome = setOf("recent", "statistics"))) {
                BalancedHome(LibraryState(), "Test", {}, {}, {}, activity)
            }
        }
        compose.onNodeWithText(label(R.string.appearance_layout_empty_home)).assertIsDisplayed()
        compose.onNodeWithText(label(R.string.home_continue_action)).assertDoesNotExist()
    }

    @Test fun profileRespectsHiddenSectionsAndKeepsHistoryReachable() {
        var historyOpened = false
        val profile = ProfileViewModel(compose.activity.application, SavedStateHandle())
        compose.activity.setContent {
            OpusTheme("Light", appearance = Appearance(
                profileSections = listOf("history", "statistics", "activity", "badges", "frequent"),
                hiddenProfile = setOf("statistics", "activity", "badges", "frequent"),
            )) {
                ProfileScreen(LibraryState(), emptyList(), profile,
                    settingsAction = {}, allBadges = {}, history = { historyOpened = true }, badgeDetail = {})
            }
        }
        compose.onNodeWithText(label(R.string.msg_session_history_d7e9)).assertIsDisplayed()
        compose.onNodeWithText(label(R.string.msg_badge_showcase_6868)).assertDoesNotExist()
    }
}
