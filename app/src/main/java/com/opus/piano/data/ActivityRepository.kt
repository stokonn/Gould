package com.opus.piano.data

import androidx.room.RoomDatabase
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.opus.piano.activity.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.UUID

data class ActivitySnapshot(
    val firstUseDay: LocalDate,
    val week: Week,
    val goal: WeeklyGoal,
    val days: List<DayActivity>,
    val totals: WeekTotals,
    val allTimeWorkouts: Int,
    val allTimeMinutes: Long,
    val currentWeeklyStreak: Int,
    val longestWeeklyStreak: Int,
    val freezes: FreezeState,
    val todayDurationMillis: Long,
    val dailyStreak: Int,
    val recentDailyDurationMillis: List<Long>,
    val allTimeDurationMillis: Long,
    val weekly: WeeklyStatistics,
)

/** Android/Room adapter for the platform-free weekly rules. [onDayStreak] receives the single
 *  derived Day streak so permanent theme ownership can be recorded outside the database. */
class ActivityRepository(
    private val db: OpusDatabase,
    private val onDayStreak: ((Int) -> Unit)? = null,
    /** Optional so the repository stays usable in isolated fixtures; production passes the
     *  application AchievementStore so goal/rest-day changes persist unlocks promptly. */
    private val achievements: AchievementStore? = null,
) {
    private val refreshMutex = Mutex()
    val goals: Flow<List<ActivityWeeklyGoal>> get() = db.activityDao().goals()
    val manualEntries: Flow<List<ManualActivityEntry>> get() = db.activityDao().manualEntries()
    val ownedCosmetics: Flow<List<CosmeticOwnership>> get() = db.activityDao().ownedCosmetics()
    val loadout: Flow<List<CosmeticLoadout>> get() = db.activityDao().loadout()
    val pendingReward: Flow<ActivityRewardGrant?> get() = db.activityDao().pendingReward()
    val claimedReward: Flow<ActivityRewardGrant?> get() = db.activityDao().latestClaimedReward()
    val practiceSessions: Flow<List<PracticeSession>> get() = db.dao().observeSessions()
    companion object {
        /** Removes retired cosmetic identifiers from local data and legacy backups. */
        fun sanitizeRemovedCosmetics(sql: SupportSQLiteDatabase) {
            val valid = ActivityCosmetics.all
            val ids = valid.map { it.id }
            val idPlaceholders = ids.joinToString(",") { "?" }
            sql.execSQL("DELETE FROM cosmetic_ownership WHERE cosmeticId NOT IN ($idPlaceholders)", ids.toTypedArray())
            val pairs = valid.joinToString(" OR ") { "(category=? AND cosmeticId=?)" }
            val pairArgs = valid.flatMap { listOf(it.category.name, it.id) }.toTypedArray()
            sql.execSQL("DELETE FROM cosmetic_loadout WHERE NOT ($pairs) OR cosmeticId NOT IN (SELECT cosmeticId FROM cosmetic_ownership)", pairArgs)
            sql.execSQL("UPDATE activity_reward_grants SET result='COLLECTION_COMPLETE', cosmeticId=NULL, acknowledgedAt=CASE WHEN acknowledgedAt>0 THEN acknowledgedAt ELSE MAX(grantedAt,1) END WHERE result='COSMETIC' AND (cosmeticId IS NULL OR cosmeticId NOT IN ($idPlaceholders))", ids.toTypedArray())
        }

        val cleanupCallback = object : RoomDatabase.Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) = sanitizeRemovedCosmetics(db)
        }
    }

    fun activityChanges(): Flow<Pair<List<PracticeSession>, List<ManualActivityEntry>>> =
        kotlinx.coroutines.flow.combine(practiceSessions, manualEntries) { sessions, manual -> sessions to manual }

    suspend fun rewardState(): Pair<ActivityRewardGrant?, ActivityRewardGrant?> = db.withTransaction {
        val dao = db.activityDao()
        dao.currentPendingReward() to dao.currentClaimedReward()
    }

    suspend fun initialize(today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault(), now: Long = System.currentTimeMillis()): ActivitySettings = db.withTransaction {
        val dao = db.activityDao()
        dao.initialize(ActivitySettings(firstUseDay = today.toString(), firstUseZoneId = zone.id))
        val settings = checkNotNull(dao.settings())
        val firstUse = LocalDate.parse(settings.firstUseDay)
        val firstMonday = monday(firstUse)
        if (dao.goal(firstMonday.toString()) == null) dao.saveGoal(ActivityWeeklyGoal(firstMonday.toString(), 3, null))
        ensureWeekRows(settings, today, zone, now)
        settings
    }

    /** Serial write path for startup/week creation and idempotent reward evaluation. */
    suspend fun refresh(today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault(), now: Long = System.currentTimeMillis()): ActivitySnapshot = refreshMutex.withLock {
        val settings = initialize(today, zone, now)
        val firstUse = LocalDate.parse(settings.firstUseDay)
        val goals = db.activityDao().allGoals().map { WeeklyGoal(LocalDate.parse(it.effectiveMonday).toEpochDay(), it.requiredSessions, it.minutesGoal) }
        evaluateRewards(firstUse, monday(today), goals, workouts(today, zone.id), now)
        // A Day Off can complete a streak award on a day with no new session, so the daily/weekly
        // refresh (and every manual-activity change that triggers it) must persist achievements.
        achievements?.evaluate()
        snapshot(today, zone, now)
    }

    suspend fun changeGoals(sessions: Int, minutes: Int?, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()) {
        require(sessions in 1..7 && (minutes == null || minutes > 0))
        initialize(today, zone)
        val effective = nextGoalMonday(today)
        db.activityDao().saveGoal(ActivityWeeklyGoal(effective.toString(), sessions, minutes))
    }

    suspend fun addManualActivity(day: LocalDate, minutes: Int, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault(), now: Long = System.currentTimeMillis()): String {
        require(minutes in 1..1440) { "Enter a duration from 1 to 1,440 minutes." }
        val settings = initialize(today, zone)
        require(day.toEpochDay() in manualActivityDates(today.toEpochDay())) {
            "Activity can only be added today or up to two days ago."
        }
        val id = UUID.randomUUID().toString()
        db.activityDao().addManualEntry(ManualActivityEntry(id, day.toString(), zone.id, minutes * 60_000L, now))
        return id
    }

    suspend fun deleteManualActivity(id: String) {
        require(db.activityDao().deleteManualEntry(id) == 1) { "Manual activity entry no longer exists." }
    }

    /** Edits an existing manual entry in place: duration always, day only within the
     *  usual three-day window or when it keeps its own stored day, so historical
     *  entries stay editable without ever moving them outside their recorded week. */
    suspend fun updateManualActivity(id: String, day: LocalDate, minutes: Int, today: LocalDate = LocalDate.now()): Boolean {
        require(minutes in 1..1440) { "Enter a duration from 1 to 1,440 minutes." }
        val existing = checkNotNull(db.activityDao().manualEntry(id)) { "Manual activity entry no longer exists." }
        require(manualActivityEditDayAllowed(existing.activityDay, day.toString(), today)) {
            "Activity can only be added today or up to two days ago."
        }
        return db.activityDao().updateManualEntry(id, day.toString(), existing.zoneId, minutes * 60_000L) == 1
    }

    suspend fun snapshot(today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault(), now: Long = System.currentTimeMillis()): ActivitySnapshot = withContext(Dispatchers.Default) {
        val settings = checkNotNull(db.activityDao().settings()) { "Activity must be initialized before reading its snapshot." }
        val firstUse = LocalDate.parse(settings.firstUseDay)
        val monday = monday(today)
        val weekRecord = checkNotNull(db.activityDao().week(monday.toString()))
        val week = Week(monday.toEpochDay(), weekRecord.zoneId, weekRecord.beta)
        val goals = db.activityDao().allGoals().map { WeeklyGoal(LocalDate.parse(it.effectiveMonday).toEpochDay(), it.requiredSessions, it.minutesGoal) }
        val betaWeeks = db.activityDao().weeks().asSequence().filter { it.beta }
            .mapTo(mutableSetOf()) { LocalDate.parse(it.monday).toEpochDay() }
        val workouts = workouts(today, weekRecord.zoneId)
        val overview = activityOverview(today.toEpochDay(), weekRecord.zoneId, goals, workouts, week.beta)
        val goal = overview.goal
        val totals = overview.totals
        val daily = overview.days
        val closed = evaluateHistory(firstUse, monday, settings, goals, workouts)
        val state = closed.lastOrNull()?.streak ?: FreezeState()
        val currentMet = overview.goalMet
        val visibleStreak = state.currentStreak + if (currentMet) 1 else 0
        val uniqueWorkouts = workouts.distinctBy { it.sourceId }
        // One shared Day streak for Home, Profile, Activity, theme unlocks and restored history.
        val dailyStreak = dayStreak(today.toEpochDay(), uniqueWorkouts, goals, betaWeeks)
        onDayStreak?.invoke(dailyStreak)
        ActivitySnapshot(firstUse, week, goal, daily, totals, uniqueWorkouts.size,
            uniqueWorkouts.fold(0L) { total, item -> saturatingAdd(total, item.durationMillis) } / 60_000L,
            visibleStreak, maxOf(state.longestStreak, visibleStreak), state.copy(currentStreak = visibleStreak, longestStreak = maxOf(state.longestStreak, visibleStreak)),
            uniqueWorkouts.filter { it.epochDay == today.toEpochDay() }.fold(0L) { total, item -> saturatingAdd(total, item.durationMillis) },
            dailyStreak,
            (6 downTo 0).map { offset -> uniqueWorkouts.filter { it.epochDay == today.minusDays(offset.toLong()).toEpochDay() }.fold(0L) { total, item -> saturatingAdd(total, item.durationMillis) } },
            uniqueWorkouts.fold(0L) { total, item -> saturatingAdd(total, item.durationMillis) },
            weeklyStatistics(today.toEpochDay(), uniqueWorkouts))
    }

    suspend fun yearActivity(year: Int, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): List<DayActivity> = withContext(Dispatchers.Default) {
        require(year in 1..today.year)
        val settings = checkNotNull(db.activityDao().settings()) { "Activity must be initialized before reading its history." }
        val firstUse = LocalDate.parse(settings.firstUseDay)
        val first = LocalDate.of(year, 1, 1)
        val last = minOf(LocalDate.of(year, 12, 31), today)
        if (last < first) return@withContext emptyList()
        val goals = db.activityDao().allGoals().map { WeeklyGoal(LocalDate.parse(it.effectiveMonday).toEpochDay(), it.requiredSessions, it.minutesGoal) }
        val weeks = db.activityDao().weeks().associateBy { it.monday }
        val allWorkouts = workouts(today, zone.id)
        val result = mutableListOf<DayActivity>()
        // Preserve visible legacy practice history before Activity activation without
        // assigning retroactive Day Off/Miss labels to time before weekly goals existed.
        allWorkouts.asSequence().filter { LocalDate.ofEpochDay(it.epochDay) < firstUse }
            .groupBy { it.epochDay }.forEach { (day, rows) ->
                if (LocalDate.ofEpochDay(day).year == year) result += DayActivity(day, rows.size,
                    rows.fold(0L) { total, row -> saturatingAdd(total, row.durationMillis) } / 60_000L, DayKind.TRAINING)
            }
        var monday = first.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val endMonday = last.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        while (monday <= endMonday) {
            val stored = weeks[monday.toString()]
            val beta = stored?.beta ?: (monday(firstUse) == monday && firstUse.dayOfWeek != DayOfWeek.MONDAY)
            val week = Week(monday.toEpochDay(), stored?.zoneId ?: settings.firstUseZoneId, beta)
            val goal = activeGoal(goals, week.monday)
            result += classifyWeek(week, goal, allWorkouts, last.toEpochDay()).filter { epoch ->
                val date = LocalDate.ofEpochDay(epoch.epochDay)
                date >= firstUse && date.year == year
            }
            monday = monday.plusWeeks(1)
        }
        result
    }

    /**
     * The cosmetic the current (or given) week will grant once its goal is reached, or null when
     * the week already carries a grant or the collection is complete.
     *
     * This is a preview only: it mirrors [grantReward]'s reserved set and deterministic
     * [ActivityRewards.select] call so the locked card can name the real reward. Nothing is
     * persisted here, and a preview never creates a grant.
     */
    suspend fun upcomingReward(weekMonday: String): ActivityCosmetic? = withContext(Dispatchers.IO) {
        val dao = db.activityDao()
        if (dao.grant(weekMonday) != null) return@withContext null
        val reserved = buildSet {
            dao.allOwnedCosmetics().forEach { add(it.cosmeticId) }
            dao.grants().mapNotNullTo(this) { it.cosmeticId }
        }
        ActivityRewards.select(weekMonday, ActivityCosmetics.all.filterNot { it.id in reserved })
    }

    suspend fun changeLoadout(category: String, cosmeticId: String?) {
        require(category in ActivityCosmetics.all.map { it.category.name }.toSet())
        if (cosmeticId == null) db.activityDao().clearLoadout(category)
        else {
            val cosmetic = ActivityCosmetics.byId[cosmeticId]
            require(cosmetic != null && cosmetic.category.name == category) { "Cosmetic is not available." }
            require(db.activityDao().owns(cosmeticId)) { "Cosmetic is not owned." }
            db.activityDao().equip(CosmeticLoadout(category, cosmeticId))
        }
    }

    /** Claim is one durable transaction: ownership and the claimed timestamp either both
     * commit or neither does. Calling it again for an already-claimed week is a no-op. */
    suspend fun claimReward(weekMonday: String, now: Long = System.currentTimeMillis()): Boolean = db.withTransaction {
        val dao = db.activityDao()
        val reward = dao.grant(weekMonday) ?: return@withTransaction false
        if (!ActivityRewards.claimable(reward.cosmeticId, reward.result, reward.acknowledgedAt)) return@withTransaction false
        val cosmeticId = checkNotNull(reward.cosmeticId) { "Claimable rewards always carry a cosmetic." }
        // A retired cosmetic can never be granted or returned to the collection.
        if (cosmeticId !in ActivityCosmetics.byId) {
            dao.retireRemovedReward(weekMonday, now)
            return@withTransaction false
        }

        // Older 0.14 builds granted ownership automatically. Treat such rows as claimed
        // during upgrade instead of offering the same cosmetic a second time.
        if (dao.owns(cosmeticId)) {
            dao.acknowledgeReward(weekMonday, now)
            return@withTransaction false
        }
        check(dao.own(CosmeticOwnership(cosmeticId, now, weekMonday)) != -1L) {
            "Cosmetic ownership already exists."
        }
        check(dao.acknowledgeReward(weekMonday, now) == 1) { "Reward is no longer claimable." }
        true
    }

    private suspend fun evaluateRewards(firstUse: LocalDate, currentMonday: LocalDate, goals: List<WeeklyGoal>, workouts: List<Workout>, now: Long) {
        var monday = monday(firstUse)
        while (monday <= currentMonday) {
            val record = db.activityDao().week(monday.toString())
            val beta = record?.beta ?: (monday == monday(firstUse) && firstUse.dayOfWeek != DayOfWeek.MONDAY)
            val week = Week(monday.toEpochDay(), record?.zoneId ?: "UTC", beta)
            val goal = activeGoal(goals, week.monday)
            // Cosmetics unlock as soon as their week's goal is met, including the still-open
            // current week, so the final qualifying practice event makes the reward claimable
            // without waiting for Monday. Streak evaluation still treats Beta as neutral in
            // weekSuccess/evaluateHistory; reward timing no longer depends on either.
            if (ActivityRewards.goalReached(week, goal, workouts)) grantReward(monday, now)
            monday = monday.plusWeeks(1)
        }
    }

    private suspend fun grantReward(monday: LocalDate, now: Long) = db.withTransaction {
        val dao = db.activityDao()
        val key = monday.toString()
        if (dao.grant(key) != null) return@withTransaction
        val reserved = buildSet {
            dao.allOwnedCosmetics().forEach { add(it.cosmeticId) }
            dao.grants().mapNotNullTo(this) { it.cosmeticId }
        }
        val available = ActivityCosmetics.all.filterNot { it.id in reserved }
        val selected = ActivityRewards.select(key, available)
        if (selected == null) {
            dao.grant(ActivityRewardGrant(key, null, REWARD_RESULT_COLLECTION_COMPLETE, now, acknowledgedAt = now))
            return@withTransaction
        }
        check(dao.grant(ActivityRewardGrant(key, selected.id, REWARD_RESULT_COSMETIC, now)) != -1L) { "Reward grant already exists." }
    }

    private suspend fun workouts(today: LocalDate, currentZone: String): List<Workout> =
        activityWorkouts(db.dao().allSessions(), db.activityDao().allManualEntries(), today, currentZone)

    private suspend fun evaluateHistory(firstUse: LocalDate, currentMonday: LocalDate, settings: ActivitySettings, goals: List<WeeklyGoal>, workouts: List<Workout>): List<WeekOutcome> {
        var start = monday(firstUse)
        val pairs = mutableListOf<Pair<Week, Boolean?>>()
        while (start < currentMonday) {
            val record = db.activityDao().week(start.toString())
            val stableZone = record?.zoneId ?: settings.firstUseZoneId
            val beta = record?.beta ?: (firstUse.dayOfWeek != DayOfWeek.MONDAY && start == monday(firstUse))
            val week = Week(start.toEpochDay(), stableZone, beta)
            val goal = activeGoal(goals, week.monday)
            val result = weekSuccess(week, goal, workouts, week.sunday)
            pairs += week to result
            start = start.plusWeeks(1)
        }
        return evaluateWeeks(FreezeState(), pairs)
    }

    private suspend fun ensureWeekRows(settings: ActivitySettings, today: LocalDate, currentZone: ZoneId, now: Long) {
        var start = monday(LocalDate.parse(settings.firstUseDay))
        val end = monday(today)
        var inheritedZone = settings.firstUseZoneId
        while (start <= end) {
            val prior = db.activityDao().week(start.toString())
            if (prior != null) inheritedZone = prior.zoneId
            else {
                val isCurrent = start == end
                val first = start == monday(LocalDate.parse(settings.firstUseDay))
                val beta = first && LocalDate.parse(settings.firstUseDay).dayOfWeek != DayOfWeek.MONDAY
                val record = ActivityWeekRecord(start.toString(), if (isCurrent) currentZone.id else inheritedZone, beta, now)
                db.activityDao().observeWeek(record)
                inheritedZone = record.zoneId
            }
            start = start.plusWeeks(1)
        }
    }

    private fun monday(day: LocalDate) = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    private fun nextGoalMonday(day: LocalDate) = day.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
}
