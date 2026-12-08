package com.opus.piano

import com.opus.piano.activity.domain.FreezeState
import com.opus.piano.activity.domain.Week
import com.opus.piano.activity.domain.WeeklyStatistics
import com.opus.piano.activity.domain.WeekTotals
import com.opus.piano.activity.domain.WeeklyGoal
import com.opus.piano.data.ActivityRewardGrant
import com.opus.piano.data.ActivitySnapshot
import com.opus.piano.ui.ActivityUiState
import com.opus.piano.ui.rewardWeekKey
import com.opus.piano.ui.WeeklyCosmeticRewardState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * The Weekly Bonus card is anchored to the real current week. These tests use injectable dates so
 * rollover, an outdated snapshot and a claim from an earlier week are all deterministic.
 */
class WeeklyCosmeticRewardStateTest {
    /** Monday of the week these tests treat as "now". */
    private val monday = LocalDate.parse("2026-11-09")
    private val wednesday = monday.plusDays(2)
    private val grant = ActivityRewardGrant(monday.toString(), "cosmetic.test", "COSMETIC", 10L)

    /**
     * Regression: the Activity screen previewed "Golden Treble" for a week whose grant was
     * "Rose Lines". Week.monday is an epoch day, so the raw value was used as the seed instead of
     * the ISO Monday that grants are keyed by — the preview named a cosmetic it could never grant.
     */
    @Test fun rewardWeekKeyMatchesTheMondayGrantsAreKeyedBy() {
        assertEquals("2026-11-09", rewardWeekKey(monday.toEpochDay()))
        assertEquals(
            com.opus.piano.activity.domain.ActivityRewards.select(monday.toString(), com.opus.piano.activity.domain.ActivityCosmetics.all)?.id,
            com.opus.piano.activity.domain.ActivityRewards.select(rewardWeekKey(monday.toEpochDay()), com.opus.piano.activity.domain.ActivityCosmetics.all)?.id,
        )
        assertTrue(rewardWeekKey(monday.toEpochDay()) != monday.toEpochDay().toString())
    }

    private fun snapshot(weekMonday: LocalDate = monday, beta: Boolean = false) = ActivitySnapshot(
        firstUseDay = weekMonday,
        week = Week(weekMonday.toEpochDay(), "UTC", beta),
        goal = WeeklyGoal(monday.toEpochDay(), 3, null),
        days = emptyList(),
        totals = WeekTotals(0, 0),
        allTimeWorkouts = 0,
        allTimeMinutes = 0,
        currentWeeklyStreak = 0,
        longestWeeklyStreak = 0,
        freezes = FreezeState(),
        todayDurationMillis = 0,
        dailyStreak = 0,
        recentDailyDurationMillis = List(7) { 0L },
        allTimeDurationMillis = 0,
        weekly = WeeklyStatistics(0, 0, 0, 0, 0, 0),
    )

    @Test fun rewardStateWaitsForDatabaseObservationBeforeShowingLocked() {
        assertEquals(WeeklyCosmeticRewardState.Loading, ActivityUiState(snapshot = snapshot()).cosmeticRewardState(wednesday))
        assertEquals(
            WeeklyCosmeticRewardState.Locked,
            ActivityUiState(snapshot = snapshot(), rewardStateLoaded = true).cosmeticRewardState(wednesday),
        )
    }

    @Test fun pendingRewardMapsToClaimState() {
        val state = ActivityUiState(pendingReward = grant, rewardStateLoaded = true)
        assertEquals(WeeklyCosmeticRewardState.Claim(grant), state.cosmeticRewardState(wednesday))
    }

    @Test fun pendingRewardRemainsClaimableWithoutSnapshotAndTakesPrecedenceOverClaimedHistory() {
        val olderClaim = grant.copy(weekMonday = monday.minusWeeks(1).toString(), acknowledgedAt = 25L)
        val state = ActivityUiState(pendingReward = grant, claimedReward = olderClaim, rewardStateLoaded = true)
        assertEquals(WeeklyCosmeticRewardState.Claim(grant), state.cosmeticRewardState(wednesday))
        // An outstanding reward is history-independent: it stays claimable even when its own week
        // is no longer the current one.
        assertEquals(WeeklyCosmeticRewardState.Claim(grant), state.cosmeticRewardState(monday.plusWeeks(3)))
    }

    @Test fun persistedClaimMapsToClaimedStateOnlyForTheCurrentWeek() {
        val claimed = grant.copy(acknowledgedAt = 25L)
        val state = ActivityUiState(claimedReward = claimed, rewardStateLoaded = true)
        assertEquals(WeeklyCosmeticRewardState.Claimed(claimed), state.cosmeticRewardState(wednesday))
    }

    /**
     * The reported bug: after claiming a reward, the next week still showed "Reward claimed —
     * For week starting <last Monday>". A claim for the last closed week is not this week's slot.
     */
    @Test fun claimForTheMostRecentClosedWeekMapsToLockedOnRollover() {
        val nextWeek = monday.plusWeeks(1)
        val claimed = grant.copy(acknowledgedAt = 25L)
        val state = ActivityUiState(
            snapshot = snapshot(nextWeek),
            claimedReward = claimed,
            rewardStateLoaded = true,
        )
        assertEquals(WeeklyCosmeticRewardState.Locked, state.cosmeticRewardState(nextWeek.plusDays(1)))
    }

    /** Regression: a claim from an older week must not suppress this week's LOCKED state. */
    @Test fun claimFromAnOlderWeekMapsToLockedForTheCurrentRewardSlot() {
        val current = monday.plusWeeks(2)
        val olderClaim = grant.copy(acknowledgedAt = 25L)
        val state = ActivityUiState(
            snapshot = snapshot(current),
            claimedReward = olderClaim,
            rewardStateLoaded = true,
        )
        assertEquals(WeeklyCosmeticRewardState.Locked, state.cosmeticRewardState(current.plusDays(4)))
    }

    @Test fun nextWeekClaimDoesNotUnlockTheCurrentWeek() {
        val claimed = grant.copy(weekMonday = monday.plusWeeks(1).toString(), acknowledgedAt = 25L)
        val state = ActivityUiState(claimedReward = claimed, rewardStateLoaded = true)
        assertEquals(WeeklyCosmeticRewardState.Locked, state.cosmeticRewardState(wednesday))
    }

    /** A Beta Week can grant immediately, so a claim for this Monday remains claimed all week. */
    @Test fun claimForAnActiveBetaWeekMapsToClaimed() {
        val claimed = grant.copy(acknowledgedAt = 25L)
        val state = ActivityUiState(
            snapshot = snapshot(monday, beta = true),
            claimedReward = claimed,
            rewardStateLoaded = true,
        )
        assertEquals(WeeklyCosmeticRewardState.Claimed(claimed), state.cosmeticRewardState(monday))
        assertEquals(WeeklyCosmeticRewardState.Claimed(claimed), state.cosmeticRewardState(monday.plusDays(6)))
        // Sunday is still the same reward slot; the following Monday is a new one.
        assertEquals(WeeklyCosmeticRewardState.Locked, state.cosmeticRewardState(monday.plusDays(7)))
    }

    @Test fun olderClaimWithPendingRewardStillShowsClaim() {
        val current = monday.plusWeeks(2)
        val pending = grant.copy(weekMonday = monday.plusWeeks(1).toString())
        val olderClaim = grant.copy(acknowledgedAt = 25L)
        val state = ActivityUiState(
            snapshot = snapshot(current),
            pendingReward = pending,
            claimedReward = olderClaim,
            rewardStateLoaded = true,
        )
        assertEquals(WeeklyCosmeticRewardState.Claim(pending), state.cosmeticRewardState(current))
    }

    @Test fun currentWeekSnapshotHidesAFinishedWeek() {
        val state = ActivityUiState(snapshot = snapshot(monday), rewardStateLoaded = true)
        assertEquals(snapshot(monday), state.currentWeekSnapshot(wednesday))
        assertNull(state.currentWeekSnapshot(monday.plusWeeks(1)))
        // Sunday still belongs to the same week; Monday starts a new one.
        assertEquals(snapshot(monday), state.currentWeekSnapshot(monday.plusDays(6)))
        assertNull(state.currentWeekSnapshot(monday.plusDays(7)))
    }

    @Test fun currentWeekMondayCrossesTheYearBoundary() {
        val state = ActivityUiState()
        // Monday 2026-12-28 and Sunday 2027-01-03 are one week.
        assertEquals(LocalDate.parse("2026-12-28"), state.currentWeekMonday(LocalDate.parse("2027-01-03")))
        assertEquals(LocalDate.parse("2027-01-04"), state.currentWeekMonday(LocalDate.parse("2027-01-04")))
        assertTrue(state.currentWeekSnapshot(LocalDate.parse("2026-12-30")) == null)
    }
}
