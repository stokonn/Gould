package com.opus.piano.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.opus.piano.data.*
import com.opus.piano.activity.domain.ActivityCosmetic
import com.opus.piano.activity.domain.DayActivity
import com.opus.piano.activity.domain.weekRolloverRequired
import com.opus.piano.R
import com.opus.piano.i18n.L
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

data class ActivityUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val snapshot: ActivitySnapshot? = null,
    val year: Int = LocalDate.now().year,
    val yearDays: List<DayActivity> = emptyList(),
    val manualEntries: List<ManualActivityEntry> = emptyList(),
    val goalHistory: List<ActivityWeeklyGoal> = emptyList(),
    val owned: List<CosmeticOwnership> = emptyList(),
    val loadout: List<CosmeticLoadout> = emptyList(),
    val pendingReward: ActivityRewardGrant? = null,
    val claimedReward: ActivityRewardGrant? = null,
    val rewardStateLoaded: Boolean = false,
    /** Deterministic preview of the cosmetic this week's reward will grant; null once granted. */
    val upcomingReward: ActivityCosmetic? = null,
) {
    /**
     * The one week the Activity screen is allowed to present: the actual Monday of [today].
     * A snapshot for any other week is stale and must never drive the "current week" UI.
     * [today] is injectable so rollover behaviour is deterministic in tests.
     */
    fun currentWeekMonday(today: LocalDate = LocalDate.now()): LocalDate =
        today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** The snapshot only while it describes the actual current week; null for a stale week. */
    fun currentWeekSnapshot(today: LocalDate = LocalDate.now()): ActivitySnapshot? =
        snapshot?.takeIf { it.week.monday == currentWeekMonday(today).toEpochDay() }

    /**
     * The Weekly Bonus card always describes the reward slot of the actual current week.
     *
     * - A pending grant is a reward the user earned and has not claimed yet; it stays claimable
     *   wherever it sits in history, because dropping it would lose a real award.
     * - A claim only counts as this week's `Claimed` state when its stored week is the current
     *   Monday. A claim from any earlier week is history: it must not unlock (or relabel) the
     *   current week's slot, and its old "For week starting …" date must disappear on rollover.
     */
    fun cosmeticRewardState(today: LocalDate = LocalDate.now()): WeeklyCosmeticRewardState {
        if (!rewardStateLoaded) return WeeklyCosmeticRewardState.Loading
        pendingReward?.let { return WeeklyCosmeticRewardState.Claim(it) }
        val claimed = claimedReward
        val currentMonday = currentWeekMonday(today).toString()
        return if (claimed != null && claimed.weekMonday == currentMonday) {
            WeeklyCosmeticRewardState.Claimed(claimed)
        } else {
            WeeklyCosmeticRewardState.Locked
        }
    }
}

/**
 * The week key every reward lookup is keyed by: [com.opus.piano.activity.domain.Week.monday] is an
 * epoch day, while grants (and the deterministic preview) use the ISO date of that Monday.
 */
internal fun rewardWeekKey(mondayEpochDay: Long): String = LocalDate.ofEpochDay(mondayEpochDay).toString()

sealed interface WeeklyCosmeticRewardState {
    data object Loading : WeeklyCosmeticRewardState
    data object Locked : WeeklyCosmeticRewardState
    data class Claim(val reward: ActivityRewardGrant) : WeeklyCosmeticRewardState
    data class Claimed(val reward: ActivityRewardGrant) : WeeklyCosmeticRewardState
}

class ActivityViewModel(private val repository: ActivityRepository) : ViewModel() {
    private val _state = MutableStateFlow(ActivityUiState())
    val state = _state.asStateFlow()
    private var refreshJob: Job? = null
    init {
        viewModelScope.launch { repository.manualEntries.collect { _state.value = _state.value.copy(manualEntries = it) } }
        viewModelScope.launch { repository.goals.collect { _state.value = _state.value.copy(goalHistory = it) } }
        viewModelScope.launch { repository.ownedCosmetics.collect { _state.value = _state.value.copy(owned = it) } }
        viewModelScope.launch { repository.loadout.collect { _state.value = _state.value.copy(loadout = it) } }
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(repository.pendingReward, repository.claimedReward) { _, _ -> Unit }
                .collect {
                    // Room flows can invalidate the claimed and pending queries in
                    // separate emissions. Read both from one transaction so an old
                    // pending row cannot reappear after a successful claim.
                    val (pending, claimed) = repository.rewardState()
                    _state.value = _state.value.copy(
                        pendingReward = pending,
                        claimedReward = claimed,
                        rewardStateLoaded = true,
                    )
                }
        }
        viewModelScope.launch { repository.activityChanges().drop(1).collect { refresh() } }
        viewModelScope.launch {
            var dayAndZone = LocalDate.now() to ZoneId.systemDefault()
            while (true) {
                kotlinx.coroutines.delay(30_000)
                val current = LocalDate.now() to ZoneId.systemDefault()
                if (current != dayAndZone) { dayAndZone = current; refresh() }
            }
        }
        refresh()
    }

    fun selectYear(value: Int) {
        if (value !in 1..LocalDate.now().year) return
        _state.value = _state.value.copy(year = value)
        refresh()
    }

    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
        val previous = _state.value
        // A summary for a finished week is not a "current week" summary; never keep it (even if
        // this refresh fails) because every surface would then present the wrong week.
        val staleWeek = previous.snapshot?.week?.monday != _state.value.currentWeekMonday().toEpochDay()
        _state.value = previous.copy(loading = true, error = null, snapshot = if (staleWeek) null else previous.snapshot,
            upcomingReward = if (staleWeek) null else previous.upcomingReward)
        try {
            val today = LocalDate.now()
            val zone = ZoneId.systemDefault()
            val summary = repository.refresh(today, zone)
            val dates = repository.yearActivity(_state.value.year, today, zone)
            // A locked reward names the exact cosmetic it will grant, resolved with the same
            // reserved set and deterministic selection as grantReward (preview never persists).
            // Week.monday is an epoch day, and grants are keyed by the ISO date, so passing the
            // raw Long string seeded the preview with a different key and named the wrong cosmetic.
            val upcoming = repository.upcomingReward(rewardWeekKey(summary.week.monday))
            _state.value = _state.value.copy(loading = false, snapshot = summary, yearDays = dates, error = null, upcomingReward = upcoming)
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { _state.value = _state.value.copy(loading = false, error = L.s(R.string.activity_load_failed)) }
        }
    }

    /** Rollover guard for Issue #55. A snapshot is only re-read when its week is no longer
     *  today's week, so foreground resume and the screen's date tick can cheaply guarantee that
     *  a completed week is never still presented after Monday — without depending solely on the
     *  background 30-second watcher or forcing a refresh on every resume. */
    fun revalidate(today: LocalDate = LocalDate.now()) {
        val snapshot = _state.value.snapshot ?: return
        if (weekRolloverRequired(snapshot.week.monday, today.toEpochDay())) {
            // The finished week's summary can no longer describe "this week". Drop it before the
            // refresh so a slow or failing refresh cannot leave the old week on screen, and keep
            // the day/year history that is not week-scoped.
            _state.value = _state.value.copy(snapshot = null, loading = true, upcomingReward = null)
            refresh()
        }
    }

    fun changeGoals(sessions: Int, minutes: Int?) = viewModelScope.launch {
        try { repository.changeGoals(sessions, minutes) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { _state.value = _state.value.copy(error = userMessage(error, R.string.activity_goal_save_failed)) }
        refresh()
    }

    /** Onboarding writes through the same ActivityRepository business rules as Activity. */
    fun onboardingGoal(sessions: Int, minutes: Int?, onSaved: () -> Unit, onFailed: () -> Unit = {}) = viewModelScope.launch {
        try {
            repository.changeGoals(sessions, minutes)
            onSaved()
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) {
            _state.value = _state.value.copy(error = userMessage(error, R.string.activity_goal_save_failed))
            onFailed()
        }
        refresh()
    }

    fun addManual(day: LocalDate, minutes: Int) = viewModelScope.launch {
        try {
            repository.addManualActivity(day, minutes)
        }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { _state.value = _state.value.copy(error = userMessage(error, R.string.activity_add_failed)) }
    }

    fun deleteManual(id: String) = viewModelScope.launch {
        try { repository.deleteManualActivity(id) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { _state.value = _state.value.copy(error = userMessage(error, R.string.activity_delete_failed)) }
    }

    fun updateManual(id: String, day: LocalDate, minutes: Int) = viewModelScope.launch {
        try { repository.updateManualActivity(id, day, minutes) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { _state.value = _state.value.copy(error = userMessage(error, R.string.activity_add_failed)) }
    }

    fun equip(category: String, id: String?) = viewModelScope.launch {
        try { repository.changeLoadout(category, id) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { _state.value = _state.value.copy(error = userMessage(error, R.string.activity_cosmetic_action_failed)) }
    }

    suspend fun claimReward(weekMonday: String): Boolean = try {
        repository.claimReward(weekMonday).also { claimed ->
            if (claimed) {
                val (pending, latestClaimed) = repository.rewardState()
                _state.value = _state.value.copy(
                    pendingReward = pending,
                    claimedReward = latestClaimed,
                    rewardStateLoaded = true,
                )
                refresh()
            }
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        _state.value = _state.value.copy(error = L.s(R.string.activity_reward_claim_failed))
        false
    }

    fun clearError() { _state.value = _state.value.copy(error = null) }

    private fun userMessage(error: Exception, fallback: Int): String = when (error.message) {
        "Enter a duration from 1 to 1,440 minutes." -> L.s(R.string.activity_duration_invalid)
        "Activity can only be added today or up to two days ago." -> L.s(R.string.activity_date_past_only)
        else -> L.s(fallback)
    }
}
