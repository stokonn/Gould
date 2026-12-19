package com.opus.piano.ui

import com.opus.piano.data.BadgeProgress
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

internal fun achievementDate(timestamp: Long, locale: Locale, zone: ZoneId): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).withZone(zone).format(Instant.ofEpochMilli(timestamp))

internal fun achievementDateTime(timestamp: Long, locale: Locale, zone: ZoneId): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale).withZone(zone).format(Instant.ofEpochMilli(timestamp))

/** Earned cards show the acquisition date; locked cards show current progress. */
internal fun achievementStatusLine(
    badge: BadgeProgress,
    formatDate: (Long) -> String,
    earned: (String) -> String,
    lockedProgress: String,
): String = if (badge.unlocked) earned(formatDate(badge.unlockedAt!!)) else lockedProgress
