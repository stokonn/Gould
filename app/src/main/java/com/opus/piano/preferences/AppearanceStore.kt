package com.opus.piano.preferences

import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Semantic width for a content card in the responsive collage layout. */
enum class CardWidth(val storage: String, val weight: Int) {
    FULL("FULL", 12),
    TWO_THIRDS("TWO_THIRDS", 8),
    HALF("HALF", 6),
    THIRD("THIRD", 4);

    companion object {
        fun from(value: String?): CardWidth? = entries.firstOrNull { it.storage == value }
    }
}

/** Minimum height only: content is never clipped to satisfy a layout choice. */
enum class CardHeight(val storage: String, val minDp: Int) {
    COMPACT("COMPACT", 72),
    REGULAR("REGULAR", 140),
    TALL("TALL", 220);

    companion object {
        fun from(value: String?): CardHeight? = entries.firstOrNull { it.storage == value }
    }
}

data class CardLayout(
    val id: String,
    val width: CardWidth = CardWidth.FULL,
    val minHeight: CardHeight = CardHeight.REGULAR,
)

private val DEFAULT_HOME_LAYOUT = listOf(
    CardLayout("greeting", CardWidth.FULL, CardHeight.COMPACT),
    CardLayout("recent", CardWidth.FULL, CardHeight.REGULAR),
    CardLayout("statistics", CardWidth.FULL, CardHeight.COMPACT),
    CardLayout("weekly_goal", CardWidth.FULL, CardHeight.REGULAR),
    CardLayout("quote", CardWidth.FULL, CardHeight.COMPACT),
)

private val DEFAULT_PROFILE_LAYOUT = listOf(
    CardLayout("profile_header", CardWidth.FULL, CardHeight.TALL),
    CardLayout("statistics", CardWidth.FULL, CardHeight.COMPACT),
    CardLayout("activity", CardWidth.FULL, CardHeight.REGULAR),
    CardLayout("badges", CardWidth.FULL, CardHeight.REGULAR),
    CardLayout("frequent", CardWidth.FULL, CardHeight.REGULAR),
    CardLayout("history", CardWidth.FULL, CardHeight.COMPACT),
    CardLayout("favorites", CardWidth.FULL, CardHeight.REGULAR),
)

/** Presentation-only state: cannot clear Room, journal notes, identity or notification consent. */
data class Appearance(
    val accent: String = "Gold", val cards: String = "Soft",
    val homeSections: List<String> = listOf("recent", "statistics"), val hiddenHome: Set<String> = emptySet(),
    /** Canonical Home statistic ids. Legacy ids are mapped on read and validation. */
    val metrics: List<String> = listOf("practice_today", "practice_this_week"),
    /** Canonical Profile statistic ids. Legacy ids are mapped on read and validation. */
    val profileMetrics: List<String> = listOf("total_practice", "repertoire_pieces"),
    val profileSections: List<String> = listOf("statistics", "activity", "badges", "frequent", "history"), val hiddenProfile: Set<String> = emptySet(),
    val density: String = "Comfortable", val sort: String = "Recently practiced",
    /** Permanent theme ownership. Nocturne Ivory (stored as Gold) is always present; earned themes are never removed. */
    val unlockedThemes: Set<String> = setOf("Gold"),
    /** Ordered visible Home cards. An absent card is removed and offered in the available-cards tray. */
    val homeLayout: List<CardLayout> = DEFAULT_HOME_LAYOUT,
    /** Ordered visible Profile cards. Structural chrome is not a card. */
    val profileLayout: List<CardLayout> = DEFAULT_PROFILE_LAYOUT,
)

object AppearanceRules {
    // Legacy section ids stay readable for older backups and direct Appearance construction.
    val home = listOf("recent", "statistics")
    val profile = listOf("statistics", "activity", "badges", "frequent", "history")

    /** Central content-card registry. Every listed card is removable and restorable. */
    val homeCardIds = listOf("greeting", "recent", "statistics", "weekly_goal", "quote")
    val profileCardIds = listOf("profile_header", "statistics", "activity", "badges", "frequent", "history", "favorites")

    val statistics = listOf(
        "practice_today", "practice_this_week", "practice_this_month", "total_practice",
        "repertoire_pieces", "practice_sessions", "weekly_streak", "daily_streak",
    )
    val defaultHomeStatistics = listOf("practice_today", "practice_this_week")
    val defaultProfileStatistics = listOf("total_practice", "repertoire_pieces")
    /** Kept as aliases for existing callers; all entries are canonical ids. */
    val metrics = statistics
    val metricsChoices = statistics
    val defaultMetrics = defaultHomeStatistics
    val profileMetrics = statistics
    val defaultProfileMetrics = defaultProfileStatistics

    /** Stable storage ids. Old theme names are replaced by the four new definitions in ThemeCatalog. */
    val accents = listOf("Gold", "Olive", "Rose", "Slate")
    /** Permanent card-style ids; display names are Elevated, Outlined and Flat. */
    const val CARD_ELEVATED = "Soft"
    const val CARD_OUTLINED = "Outline"
    const val CARD_FLAT = "Open"
    val cardStyles = listOf(CARD_ELEVATED, CARD_OUTLINED, CARD_FLAT)
    const val DEFAULT_CARD_STYLE = CARD_ELEVATED

    private val legacyHomeStatistics = mapOf(
        "today" to "practice_today", "week" to "practice_this_week", "month" to "practice_this_month",
        "streak" to "daily_streak", "sessions" to "practice_sessions", "pieces" to "repertoire_pieces",
    )
    private val legacyProfileStatistics = mapOf(
        "time" to "total_practice", "pieces" to "repertoire_pieces", "sessions" to "practice_sessions",
        "streak" to "weekly_streak", "daily_streak" to "daily_streak",
    )

    private val themeAliases = mapOf(
        "Gold" to "Gold", "Nocturne Ivory" to "Gold", "NocturneIvory" to "Gold", "nocturne_ivory" to "Gold",
        "Olive" to "Olive", "Forest Practice" to "Olive", "ForestPractice" to "Olive", "forest_practice" to "Olive",
        "Slate" to "Slate", "Midnight Conservatoire" to "Slate", "MidnightConservatoire" to "Slate", "midnight_conservatoire" to "Slate",
        "Rose" to "Rose", "Burgundy Salon" to "Rose", "BurgundySalon" to "Rose", "burgundy_salon" to "Rose",
    )
    private val aliasesByKey = themeAliases.entries.associate { it.key.lowercase() to it.value }
    fun canonicalAccent(raw: String): String? = aliasesByKey[raw.trim().lowercase()]

    private val cardStyleAliases = mapOf(
        "soft" to CARD_ELEVATED, "elevated" to CARD_ELEVATED, "vystouple" to CARD_ELEVATED, "vystouplé" to CARD_ELEVATED,
        "outline" to CARD_OUTLINED, "outlined" to CARD_OUTLINED, "obrysovy" to CARD_OUTLINED,
        "obrysový" to CARD_OUTLINED, "obrysové" to CARD_OUTLINED,
        "open" to CARD_FLAT, "flat" to CARD_FLAT, "ploche" to CARD_FLAT, "ploché" to CARD_FLAT,
    )
    fun canonicalCardStyle(raw: String): String? = cardStyleAliases[raw.trim().lowercase()]
    val sorts = listOf("Recently practiced", "Alphabetical", "Composer", "Recently added")

    fun defaultHomeLayout(): List<CardLayout> = DEFAULT_HOME_LAYOUT
    fun defaultProfileLayout(): List<CardLayout> = DEFAULT_PROFILE_LAYOUT

    fun canonicalHomeStatistic(raw: String): String? = canonicalStatistic(raw, legacyHomeStatistics)
    fun canonicalProfileStatistic(raw: String): String? = canonicalStatistic(raw, legacyProfileStatistics)
    private fun canonicalStatistic(raw: String, legacy: Map<String, String>): String? {
        val id = raw.trim()
        return when {
            id in statistics -> id
            else -> legacy[id]
        }
    }
    fun canonicalHomeStatistics(raw: List<String>): List<String> = normalizeStatistics(raw, profile = false)
    fun canonicalProfileStatistics(raw: List<String>): List<String> = normalizeStatistics(raw, profile = true)
    private fun normalizeStatistics(raw: List<String>, profile: Boolean): List<String> {
        val mapper: (String) -> String? = if (profile) ::canonicalProfileStatistic else ::canonicalHomeStatistic
        val defaults = if (profile) defaultProfileStatistics else defaultHomeStatistics
        val kept = (raw.mapNotNull(mapper).filter { it in statistics }.distinct() + defaults).distinct().take(2)
        return kept
    }

    /** Legacy section storage maps into the new card registry without losing the user's old order. */
    fun legacyHomeLayout(order: List<String>, hidden: Set<String>): List<CardLayout> {
        val visibleLegacy = order.filter { it in home && it !in hidden }.distinct()
        val ids = buildList {
            add("greeting")
            addAll(visibleLegacy)
            add("weekly_goal")
            add("quote")
        }
        val defaults = defaultHomeLayout().associateBy { it.id }
        return ids.map { defaults[it] ?: CardLayout(it) }
    }
    fun legacyProfileLayout(order: List<String>, hidden: Set<String>): List<CardLayout> {
        val visibleLegacy = order.filter { it in profile && it !in hidden }.distinct()
        val ids = buildList {
            add("profile_header")
            addAll(visibleLegacy)
            add("favorites")
        }
        val defaults = defaultProfileLayout().associateBy { it.id }
        return ids.map { defaults[it] ?: CardLayout(it) }
    }

    /** Effective runtime layout: direct test/legacy values with non-default old visibility win. */
    fun homeLayout(a: Appearance): List<CardLayout> =
        if (a.homeLayout == defaultHomeLayout() && (a.homeSections != home || a.hiddenHome.isNotEmpty()))
            normalizeLayout(legacyHomeLayout(a.homeSections, a.hiddenHome), homeCardIds, defaultHomeLayout())
        else normalizeLayout(a.homeLayout, homeCardIds, defaultHomeLayout())

    fun profileLayout(a: Appearance): List<CardLayout> =
        if (a.profileLayout == defaultProfileLayout() && (a.profileSections != profile || a.hiddenProfile.isNotEmpty()))
            normalizeLayout(legacyProfileLayout(a.profileSections, a.hiddenProfile), profileCardIds, defaultProfileLayout())
        else normalizeLayout(a.profileLayout, profileCardIds, defaultProfileLayout())

    fun homeStatistics(a: Appearance): List<String> = canonicalHomeStatistics(a.metrics)
    fun profileStatistics(a: Appearance): List<String> = canonicalProfileStatistics(a.profileMetrics)

    fun normalizeLayout(raw: List<CardLayout>, allowed: List<String>, defaults: List<CardLayout>): List<CardLayout> {
        val fallback = defaults.associateBy { it.id }
        val seen = mutableSetOf<String>()
        return raw.filter { it.id in allowed && seen.add(it.id) }
            .map { card -> card.copy(width = card.width, minHeight = card.minHeight) }
    }

    fun encodeLayout(layout: List<CardLayout>): String =
        layout.joinToString(";") { "${it.id},${it.width.storage},${it.minHeight.storage}" }
    fun decodeLayout(raw: String?): List<CardLayout>? {
        if (raw == null) return null
        if (raw.isBlank()) return emptyList()
        return raw.split(';').mapNotNull { part ->
            val values = part.split(',')
            if (values.size != 3) return@mapNotNull null
            val id = values[0].takeIf { it.isNotBlank() } ?: return@mapNotNull null
            CardLayout(id, CardWidth.from(values[1]) ?: return@mapNotNull null, CardHeight.from(values[2]) ?: return@mapNotNull null)
        }
    }

    fun read(prefs: android.content.SharedPreferences): Appearance {
        fun list(key: String, default: List<String>) = prefs.getString(key, null)?.split(',') ?: default
        val d = Appearance()
        val storedAccent = canonicalAccent(prefs.getString("accent", d.accent)!!) ?: d.accent
        val storedUnlocked = prefs.getString("unlockedThemes", null)?.split(',')
            ?.filter { it.isNotBlank() }?.mapNotNull(::canonicalAccent)?.toSet()
            ?: (setOf("Gold") + storedAccent)
        val legacyHomeSections = list("home", d.homeSections)
        val legacyHiddenHome = list("homeHidden", emptyList()).toSet()
        val legacyProfileSections = list("profile", d.profileSections)
        val legacyHiddenProfile = list("profileHidden", emptyList()).toSet()
        val storedHomeLayout = decodeLayout(prefs.getString("homeLayout", null))
        val storedProfileLayout = decodeLayout(prefs.getString("profileLayout", null))
        return normalize(d.copy(
            accent = storedAccent, cards = prefs.getString("cards", d.cards)!!,
            homeSections = legacyHomeSections, hiddenHome = legacyHiddenHome,
            metrics = canonicalHomeStatistics(list("metrics", d.metrics)),
            profileMetrics = canonicalProfileStatistics(list("profileMetrics", d.profileMetrics)),
            profileSections = legacyProfileSections, hiddenProfile = legacyHiddenProfile,
            density = prefs.getString("density", d.density)!!, sort = prefs.getString("sort", d.sort)!!,
            unlockedThemes = storedUnlocked,
            homeLayout = storedHomeLayout?.let { normalizeLayout(it, homeCardIds, defaultHomeLayout()) }
                ?: legacyHomeLayout(legacyHomeSections, legacyHiddenHome),
            profileLayout = storedProfileLayout?.let { normalizeLayout(it, profileCardIds, defaultProfileLayout()) }
                ?: legacyProfileLayout(legacyProfileSections, legacyHiddenProfile),
        ))
    }

    fun write(prefs: android.content.SharedPreferences, a: Appearance) {
        val cards = canonicalCardStyle(a.cards) ?: DEFAULT_CARD_STYLE
        val homeStats = homeStatistics(a)
        val profileStats = profileStatistics(a)
        val homeLayout = homeLayout(a)
        val profileLayout = profileLayout(a)
        check(prefs.edit()
            .putString("accent", a.accent).putString("cards", cards)
            .putString("home", a.homeSections.joinToString(","))
            .putString("homeHidden", a.hiddenHome.joinToString(","))
            .putString("metrics", homeStats.joinToString(","))
            .putString("profileMetrics", profileStats.joinToString(","))
            .putString("profile", a.profileSections.joinToString(","))
            .putString("profileHidden", a.hiddenProfile.joinToString(","))
            .putString("homeLayout", encodeLayout(homeLayout))
            .putString("profileLayout", encodeLayout(profileLayout))
            .putString("density", a.density).putString("sort", a.sort)
            .putString("unlockedThemes", a.unlockedThemes.sorted().joinToString(",")).commit())
    }

    fun order(raw: List<String>, allowed: List<String>) = (raw.filter { it in allowed }.distinct() + allowed).distinct()

    fun normalize(a: Appearance): Appearance {
        val unlocked = (a.unlockedThemes.mapNotNull(::canonicalAccent) + "Gold").filter { it in accents }.toSet()
        val accent = canonicalAccent(a.accent) ?: "Gold"
        val normalizedHomeLayout = homeLayout(a)
        val normalizedProfileLayout = profileLayout(a)
        return a.copy(
            accent = accent.takeIf { it in unlocked } ?: "Gold",
            cards = canonicalCardStyle(a.cards) ?: DEFAULT_CARD_STYLE,
            homeSections = order(a.homeSections, home),
            hiddenHome = a.hiddenHome.intersect(home.toSet()),
            metrics = homeStatistics(a),
            profileMetrics = profileStatistics(a),
            profileSections = order(a.profileSections, profile),
            hiddenProfile = a.hiddenProfile.intersect(profile.toSet()),
            density = a.density.takeIf { it in listOf("Compact", "Comfortable") } ?: "Comfortable",
            sort = a.sort.takeIf { it in sorts } ?: "Recently practiced",
            unlockedThemes = unlocked,
            homeLayout = normalizedHomeLayout,
            profileLayout = normalizedProfileLayout,
        )
    }

    fun move(order: List<String>, id: String, delta: Int): List<String> {
        val index = order.indexOf(id); val target = index + delta
        return if (index < 0 || target !in order.indices) order else order.toMutableList().apply { java.util.Collections.swap(this, index, target) }
    }

    fun moveCard(layout: List<CardLayout>, id: String, delta: Int): List<CardLayout> {
        val index = layout.indexOfFirst { it.id == id }; val target = index + delta
        return if (index < 0 || target !in layout.indices) layout
        else layout.toMutableList().apply { java.util.Collections.swap(this, index, target) }
    }

    fun visible(order: List<String>, hidden: Set<String>): List<String> = order.filterNot { it in hidden }
    fun toggleHidden(hidden: Set<String>, id: String, hide: Boolean): Set<String> =
        if (hide) hidden + id else hidden - id

    /** Replaces one of the two statistic slots without ever producing duplicates or unknown ids. */
    fun replaceMetric(current: List<String>, index: Int, value: String): List<String> =
        replaceStatistic(current, index, value, profile = false)
    fun replaceProfileMetric(current: List<String>, index: Int, value: String): List<String> =
        replaceStatistic(current, index, value, profile = true)
    private fun replaceStatistic(current: List<String>, index: Int, value: String, profile: Boolean): List<String> {
        val mapper: (String) -> String? = if (profile) ::canonicalProfileStatistic else ::canonicalHomeStatistic
        val defaults = if (profile) defaultProfileStatistics else defaultHomeStatistics
        val canonicalCurrent = (current.mapNotNull(mapper).filter { it in statistics }.distinct() + defaults).distinct().take(2).toMutableList()
        val canonicalValue = mapper(value)?.takeIf { it in statistics }
        if (canonicalValue == null || index !in 0..1) return canonicalCurrent
        val other = if (index == 0) 1 else 0
        if (canonicalCurrent[other] == canonicalValue) {
            val previous = canonicalCurrent[index]; canonicalCurrent[index] = canonicalValue; canonicalCurrent[other] = previous
        } else canonicalCurrent[index] = canonicalValue
        return canonicalCurrent.distinct().take(2)
    }
}

class AppearanceStore(context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gate = Mutex()
    private val generation = java.util.concurrent.atomic.AtomicLong()
    private val prefs = context.getSharedPreferences("goldberg-appearance", Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow(Appearance())
    val state = mutable.asStateFlow()
    suspend fun current(): Appearance { loaded.await(); return state.value }
    private val loaded = scope.async { gate.withLock {
        mutable.value = AppearanceRules.read(prefs)
    } }
    fun edit(change: (Appearance) -> Appearance) {
        val expected = generation.get(); scope.launch {
            loaded.await(); gate.withLock {
                if (expected != generation.get()) return@withLock
                val a = AppearanceRules.normalize(change(mutable.value))
                AppearanceRules.write(prefs, a)
                mutable.value = a
            }
        }
    }
    /** Save a Home/Profile draft. Returns failure so the caller keeps the draft instead of losing it. */
    suspend fun persist(change: (Appearance) -> Appearance): Result<Appearance> {
        loaded.await()
        return gate.withLock {
            runCatching {
                generation.incrementAndGet()
                val a = AppearanceRules.normalize(change(mutable.value))
                AppearanceRules.write(prefs, a)
                mutable.value = a
                a
            }
        }
    }
    /** Permanent ownership is never taken away by a restore: an imported set is unioned in, so
     *  restoring an older backup that predates theme unlocks keeps every earned theme. */
    suspend fun restore(a: Appearance) {
        generation.incrementAndGet(); loaded.await(); gate.withLock {
            val merged = AppearanceRules.normalize(a.copy(unlockedThemes = a.unlockedThemes + mutable.value.unlockedThemes))
            com.opus.piano.data.backup.PortablePreferences.writeAppearance(prefs, merged)
            mutable.value = merged
        }
    }
    /** Records the themes earned by the shared Day streak. Called from the single activity
     *  projection, so theme ownership always follows the same streak the UI shows. */
    fun recordStreakUnlocks(streakDays: Int) {
        if (streakDays <= 0) return
        scope.launch { loaded.await(); gate.withLock {
            val earned = com.opus.piano.activity.domain.newlyUnlockedThemes(mutable.value.unlockedThemes, streakDays)
            if (earned.isEmpty()) return@withLock
            val a = AppearanceRules.normalize(mutable.value.copy(unlockedThemes = mutable.value.unlockedThemes + earned))
            AppearanceRules.write(prefs, a)
            mutable.value = a
        } }
    }
    /** Reset visual preferences without revoking earned themes or touching any journal/profile data. */
    fun reset() = edit { current -> Appearance().copy(unlockedThemes = current.unlockedThemes) }
}
