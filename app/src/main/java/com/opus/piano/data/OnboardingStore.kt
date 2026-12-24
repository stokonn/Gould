package com.opus.piano.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray

/**
 * Versioned gate for the new multi-step onboarding. It is deliberately separate from the
 * historical `onboardingDone` flag and the GuidedTour fields:
 * - existing installations are marked complete before the UI is shown,
 * - a restored backup marks the gate complete so onboarding never starts unexpectedly,
 * - answers are saved progressively so process death resumes on the same step.
 */
data object OnboardingRules {
    const val VERSION = 1
    const val STEP_NAME = 0
    const val STEP_COMPOSERS = 1
    const val STEP_PERIOD = 2
    const val STEP_GOAL = 3
    const val STEP_COMPLETE = 4
    const val STEP_COUNT = 5

    const val STATUS_PENDING = "pending"
    const val STATUS_COMPLETED = "completed"
    const val STATUS_SKIPPED = "skipped"
}

data class OnboardingState(
    val resolved: Boolean = false,
    val gateVersion: Int = 0,
    val status: String = OnboardingRules.STATUS_PENDING,
    val step: Int = OnboardingRules.STEP_NAME,
    val name: String = "",
    val composers: List<String> = emptyList(),
    val period: String = "",
    val goalSessions: Int? = null,
    val goalMinutes: Int? = null,
    val goalConfigured: Boolean = false,
) {
    /** Only a current-version pending gate shows onboarding. */
    val needsOnboarding: Boolean
        get() = resolved && gateVersion >= OnboardingRules.VERSION && status == OnboardingRules.STATUS_PENDING
}

class OnboardingStore(
    context: Context,
    prefsName: String = "goldberg-onboarding",
) {
    private val prefs: SharedPreferences = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    private val gate = Mutex()
    private val mutable = MutableStateFlow(load())
    val state = mutable.asStateFlow()

    private fun load(): OnboardingState = OnboardingState(
        resolved = false,
        gateVersion = prefs.getInt(KEY_VERSION, 0),
        status = prefs.getString(KEY_STATUS, null) ?: OnboardingRules.STATUS_PENDING,
        step = prefs.getInt(KEY_STEP, 0).coerceIn(0, OnboardingRules.STEP_COMPLETE),
        name = prefs.getString(KEY_NAME, "") ?: "",
        composers = decodeComposers(prefs.getString(KEY_COMPOSERS, "") ?: ""),
        period = prefs.getString(KEY_PERIOD, "") ?: "",
        goalSessions = if (prefs.contains(KEY_GOAL_SESSIONS)) prefs.getInt(KEY_GOAL_SESSIONS, 0).takeIf { it in 1..7 } else null,
        goalMinutes = if (prefs.contains(KEY_GOAL_MINUTES)) prefs.getInt(KEY_GOAL_MINUTES, 0).takeIf { it > 0 } else null,
        goalConfigured = prefs.getBoolean(KEY_GOAL_CONFIGURED, false),
    )

    private fun persist(value: OnboardingState) {
        check(prefs.edit()
            .putInt(KEY_VERSION, value.gateVersion)
            .putString(KEY_STATUS, value.status)
            .putInt(KEY_STEP, value.step.coerceIn(0, OnboardingRules.STEP_COMPLETE))
            .putString(KEY_NAME, value.name)
            .putString(KEY_COMPOSERS, encodeComposers(value.composers))
            .putString(KEY_PERIOD, value.period)
            .apply {
                if (value.goalSessions != null) putInt(KEY_GOAL_SESSIONS, value.goalSessions) else remove(KEY_GOAL_SESSIONS)
                if (value.goalMinutes != null) putInt(KEY_GOAL_MINUTES, value.goalMinutes) else remove(KEY_GOAL_MINUTES)
                putBoolean(KEY_GOAL_CONFIGURED, value.goalConfigured)
            }
            .commit())
    }

    private fun publish(change: (OnboardingState) -> OnboardingState) {
        val next = change(mutable.value)
        persist(next)
        mutable.value = next
    }

    /**
     * Resolve the gate once per process before the UI decides whether to show onboarding.
     * A database with existing user data belongs to an existing user, so the new flow is never
     * forced after an update. A clean installation starts pending at step 0.
     */
    suspend fun resolve(database: OpusDatabase) = gate.withLock {
        val current = mutable.value
        if (current.resolved) return@withLock
        if (current.gateVersion >= OnboardingRules.VERSION) {
            // The gate itself may have been written by an earlier process; it is already resolved.
            val next = current.copy(resolved = true, status = current.status.ifBlank { OnboardingRules.STATUS_PENDING })
            persist(next)
            mutable.value = next
            return@withLock
        }
        val existing = existingUserData(database)
        val next = current.copy(
            resolved = true,
            gateVersion = OnboardingRules.VERSION,
            status = if (existing) OnboardingRules.STATUS_COMPLETED else OnboardingRules.STATUS_PENDING,
            step = if (existing) OnboardingRules.STEP_COMPLETE else OnboardingRules.STEP_NAME,
        )
        persist(next)
        mutable.value = next
    }

    private suspend fun existingUserData(database: OpusDatabase): Boolean {
        // A new installation has no local state row, profile row, repertoire or sessions.
        // Activity tables are not used: the Activity view model initializes them at startup.
        return runCatching {
            if (database.practiceDao().localNow() != null) return@runCatching true
            if (database.personalDao().getSettings() != null) return@runCatching true
            if (database.dao().allPieces().isNotEmpty()) return@runCatching true
            if (database.dao().allSessions().isNotEmpty()) return@runCatching true
            if (database.experienceDao().allUnlocks().isNotEmpty()) return@runCatching true
            if (database.journalEditsDao().allFavorites().isNotEmpty()) return@runCatching true
            false
        }.getOrDefault(true) // On any doubt, never force existing data through onboarding.
    }

    private fun encodeComposers(ids: List<String>): String {
        val array = JSONArray()
        ids.forEach { array.put(it) }
        return array.toString()
    }

    private fun decodeComposers(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { index -> array.optString(index) }
                .map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        }.getOrElse {
            // Backwards compatibility with the earlier comma-separated representation.
            raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        }
    }

    /** Progressive answer updates; each write is committed before the UI moves on. */
    fun setName(value: String) = publish { it.copy(name = value.take(80)) }

    fun setComposers(ids: List<String>) = publish { it.copy(composers = ids.map { id -> id.trim() }.filter { it.isNotEmpty() }.distinct()) }

    fun setPeriod(value: String) = publish { it.copy(period = value.trim()) }

    fun setGoal(sessions: Int?, minutes: Int?) = publish {
        it.copy(goalSessions = sessions?.takeIf { s -> s in 1..7 }, goalMinutes = minutes?.takeIf { m -> m > 0 }, goalConfigured = sessions != null)
    }

    fun setStep(step: Int) = publish { it.copy(step = step.coerceIn(0, OnboardingRules.STEP_COMPLETE)) }

    /** Completion marks the new gate and the legacy flag that suppresses the old auto-tour. */
    fun complete(skipped: Boolean = false) = publish {
        it.copy(
            resolved = true,
            gateVersion = OnboardingRules.VERSION,
            status = if (skipped) OnboardingRules.STATUS_SKIPPED else OnboardingRules.STATUS_COMPLETED,
            step = OnboardingRules.STEP_COMPLETE,
        )
    }

    /** Restoring a backup must never unexpectedly start onboarding. */
    fun markRestored() = publish {
        it.copy(
            resolved = true,
            gateVersion = OnboardingRules.VERSION,
            status = OnboardingRules.STATUS_COMPLETED,
            step = OnboardingRules.STEP_COMPLETE,
        )
    }

    companion object {
        const val KEY_VERSION = "gateVersion"
        const val KEY_STATUS = "status"
        const val KEY_STEP = "step"
        const val KEY_NAME = "name"
        const val KEY_COMPOSERS = "composers"
        const val KEY_PERIOD = "period"
        const val KEY_GOAL_SESSIONS = "goalSessions"
        const val KEY_GOAL_MINUTES = "goalMinutes"
        const val KEY_GOAL_CONFIGURED = "goalConfigured"
    }
}
