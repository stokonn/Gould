package com.opus.piano.preferences

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Floating navigation is opt-in. Existing navigation stays the default. */
data class NavigationPreferences(
    val floatingEnabled: Boolean = false,
    val labelsVisible: Boolean = true,
)

/**
 * Presentation-only preference store. It never clears the journal, profile or backups.
 * A separate preference file keeps the legacy appearance backup contract untouched.
 */
class NavigationStore(
    context: Context,
    prefsName: String = "goldberg-navigation",
) {
    private val prefs: SharedPreferences = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow(read(prefs))
    val state = mutable.asStateFlow()

    fun setFloatingEnabled(value: Boolean) = update { it.copy(floatingEnabled = value) }

    fun setLabelsVisible(value: Boolean) = update { it.copy(labelsVisible = value) }

    private fun update(change: (NavigationPreferences) -> NavigationPreferences) {
        val next = change(mutable.value)
        check(prefs.edit()
            .putBoolean(KEY_ENABLED, next.floatingEnabled)
            .putBoolean(KEY_LABELS, next.labelsVisible)
            .commit())
        mutable.value = next
    }

    /** Backup restore writes the validated pair and publishes it to every screen. */
    fun restore(value: NavigationPreferences) {
        check(prefs.edit()
            .putBoolean(KEY_ENABLED, value.floatingEnabled)
            .putBoolean(KEY_LABELS, value.labelsVisible)
            .commit())
        mutable.value = value
    }

    companion object {
        const val KEY_ENABLED = "floatingEnabled"
        const val KEY_LABELS = "labelsVisible"

        fun read(prefs: SharedPreferences): NavigationPreferences = NavigationPreferences(
            floatingEnabled = prefs.getBoolean(KEY_ENABLED, false),
            labelsVisible = prefs.getBoolean(KEY_LABELS, true),
        )

        fun write(prefs: SharedPreferences, value: NavigationPreferences) {
            check(prefs.edit()
                .putBoolean(KEY_ENABLED, value.floatingEnabled)
                .putBoolean(KEY_LABELS, value.labelsVisible)
                .commit())
        }
    }
}
