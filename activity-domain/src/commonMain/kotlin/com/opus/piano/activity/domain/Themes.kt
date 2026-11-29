package com.opus.piano.activity.domain

/**
 * Owner-confirmed accent themes and their permanent unlock thresholds.
 *
 * Gold is always available. The thresholds are a Day streak (see [dayStreak]), so a completed
 * week of seven credited days moves the user seven days towards the next theme. Ownership is a
 * durable fact, never derived from the live streak alone: [newlyUnlocked] is unioned into the
 * persisted set so breaking a streak never re-locks an earned theme.
 */
enum class ActivityTheme(val accent: String, val requiredDays: Int) {
    GOLD("Gold", 0),
    SLATE("Slate", 10),
    OLIVE("Olive", 30),
    ROSE("Rose", 50),
    ;

    fun unlockedAt(streakDays: Int): Boolean = streakDays >= requiredDays

    companion object {
        val default: ActivityTheme = GOLD
        fun ofAccent(accent: String): ActivityTheme? = entries.firstOrNull { it.accent == accent }
        /** Days still required for a theme, or null when it is already unlocked. */
        fun remainingDays(accent: String, streakDays: Int, persistedUnlocked: Set<String>): Int? {
            val theme = ofAccent(accent) ?: return null
            if (accent in persistedUnlocked) return null
            return (theme.requiredDays - streakDays).coerceAtLeast(1)
        }
    }
}

/** The durable theme set implied by a streak value. */
fun unlockedThemes(streakDays: Int): Set<ActivityTheme> =
    ActivityTheme.entries.filterTo(mutableSetOf()) { it.unlockedAt(streakDays) }

/** Newly earned accents, so callers can persist ownership without ever removing a theme. */
fun newlyUnlockedThemes(persistedUnlocked: Set<String>, streakDays: Int): Set<String> =
    unlockedThemes(streakDays).map { it.accent }.filterTo(mutableSetOf()) { it !in persistedUnlocked }

/** A theme can be selected only when its ownership was persisted. */
fun themeSelectable(accent: String, persistedUnlocked: Set<String>): Boolean = accent in persistedUnlocked
