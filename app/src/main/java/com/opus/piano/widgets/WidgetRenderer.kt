package com.opus.piano.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.text.SpannableString
import android.text.Spanned
import android.text.style.TypefaceSpan
import android.util.SizeF
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import com.opus.piano.MainActivity
import com.opus.piano.R
import com.opus.piano.i18n.L
import com.opus.piano.ui.journalColors
import com.opus.piano.ui.localizedPracticeTime
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

enum class WidgetKind { CONTINUE, TODAY, WEEKLY }

object WidgetRenderer {
    /** Builds the explicit widget intent; no intent carries a capture or resume instruction. */
    internal fun widgetIntent(
        context: Context,
        kind: String,
        id: Int,
        destination: String = "studio",
        target: WidgetContinue? = null,
    ): Intent = Intent(context, MainActivity::class.java)
        .setData(Uri.parse("gould-widget://$destination/$kind/$id"))
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        .apply {
            putExtra("widgetDestination", destination)
            if (destination == "studio") {
                putExtra("practice", true)
                if (target != null) {
                    if (target.kind == "piece") putExtra("widgetPieceId", target.pieceId)
                    else {
                        putExtra("widgetWorkId", target.workId)
                        putExtra("widgetMovementId", target.movementId)
                    }
                }
            }
        }

    internal fun openIntent(
        context: Context,
        kind: String,
        id: Int,
        destination: String = "studio",
        target: WidgetContinue? = null,
    ): PendingIntent {
        val intent = widgetIntent(context, kind, id, destination, target)
        return PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun renderAll(context: Context, snapshot: WidgetSnapshot?, forceStale: Boolean = false) {
        val manager = AppWidgetManager.getInstance(context)
        listOf(
            QuickPracticeWidget::class.java to WidgetKind.CONTINUE,
            TodayPracticeWidget::class.java to WidgetKind.TODAY,
            WeeklyActivityWidget::class.java to WidgetKind.WEEKLY,
        ).forEach { (type, kind) ->
            manager.getAppWidgetIds(ComponentName(context, type)).forEach { id ->
                val options = manager.getAppWidgetOptions(id)
                val views = if (Build.VERSION.SDK_INT >= 31) {
                    // The launcher selects the largest supplied size that still fits the real
                    // widget, so the map must contain an entry at (or just under) the actual
                    // dimensions. A fixed table only ever matched the small layout. Entries are
                    // generated from the instance's own reported sizes, which change on resize.
                    val candidates = linkedMapOf<SizeF, RemoteViews>()
                    fun offer(width: Float, height: Float) {
                        if (width < 40f || height < 40f) return
                        val size = SizeF(width, height)
                        if (candidates.containsKey(size)) return
                        candidates[size] = view(context, snapshot, kind, id, width, height, forceStale)
                    }
                    widgetSizes(options)?.forEach { size ->
                        // A hair under the reported size guarantees the entry "fits".
                        offer(size.width - 1f, size.height - 1f)
                    }
                    // Unambiguous fallbacks for the first frame or an unexpected host size.
                    if (kind == WidgetKind.CONTINUE) { offer(48f, 48f); offer(150f, 60f) }
                    else { offer(110f, 70f); offer(250f, 150f) }
                    RemoteViews(candidates)
                } else {
                    val landscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                    val width = options.getInt(if (landscape) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 140)
                    val height = options.getInt(if (landscape) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 140)
                    view(context, snapshot, kind, id, width.toFloat(), height.toFloat(), forceStale)
                }
                manager.updateAppWidget(id, views)
            }
        }
    }

    /**
     * Re-render one instance at the exact size the launcher resized it to. The size map above
     * covers the resize gesture; this makes the resting widget match its real dimensions instead
     * of the nearest representative size.
     */
    fun renderInstance(context: Context, id: Int, kind: WidgetKind, snapshot: WidgetSnapshot?, options: android.os.Bundle, forceStale: Boolean = false) {
        val landscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val reported = widgetSizes(options).orEmpty()
        val picked = if (landscape) reported.maxByOrNull { it.width } ?: reported.firstOrNull()
            else reported.minByOrNull { it.width } ?: reported.firstOrNull()
        val width = picked?.width ?: options.getInt(if (landscape) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).toFloat()
        val height = picked?.height ?: options.getInt(if (landscape) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0).toFloat()
        if (width < 40f || height < 40f) return
        AppWidgetManager.getInstance(context).updateAppWidget(id, view(context, snapshot, kind, id, width, height, forceStale))
    }

    /** Every size (in dp) the host reports for this instance, for the current and other orientations. */
    private fun widgetSizes(options: android.os.Bundle): List<SizeF>? =
        options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
            ?.filter { it.width >= 40f && it.height >= 40f }
            ?.distinctBy { it.width to it.height }
            ?.takeIf { it.isNotEmpty() }

    /** Source-compatible helper for tests and callers that only distinguish quick versus weekly. */
    internal fun view(context: Context, snapshot: WidgetSnapshot?, quick: Boolean, id: Int, width: Float, height: Float, forceStale: Boolean = false): RemoteViews =
        view(context, snapshot, if (quick) WidgetKind.CONTINUE else WidgetKind.WEEKLY, id, width, height, forceStale)

    internal fun view(context: Context, snapshot: WidgetSnapshot?, kind: WidgetKind, id: Int, width: Float, height: Float, forceStale: Boolean = false): RemoteViews {
        val wideWeekly = kind == WidgetKind.WEEKLY && weeklyWidgetLayout(width, height, context.resources.configuration.fontScale) == WeeklyWidgetLayout.WIDE
        val layout = when (kind) {
            WidgetKind.CONTINUE -> R.layout.widget_quick_practice
            WidgetKind.TODAY -> R.layout.widget_today_practice
            WidgetKind.WEEKLY -> if (wideWeekly) R.layout.widget_annual_activity_wide else R.layout.widget_weekly_activity
        }
        val views = RemoteViews(context.packageName, layout)
        val dark = when (snapshot?.theme) {
            "Dark" -> true
            "Light" -> false
            else -> context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        }
        val colors = journalColors(dark, snapshot?.appearance ?: com.opus.piano.preferences.Appearance())
        views.setInt(R.id.widget_background, "setColorFilter", colors.surface.toArgb())
        val navigationTarget = if (kind == WidgetKind.CONTINUE && snapshot?.practice?.mode == "ready") snapshot.continueTarget else null
        val destination = if (kind == WidgetKind.CONTINUE) "studio" else "activity"
        val intentKind = when (kind) {
            WidgetKind.CONTINUE -> "quick"
            WidgetKind.TODAY -> "today"
            WidgetKind.WEEKLY -> "week"
        }
        views.setOnClickPendingIntent(R.id.widget_root, openIntent(context, intentKind, id, destination, navigationTarget))
        fun text(view: Int, value: String, primary: Boolean = false) {
            val rendered: CharSequence = if (snapshot?.typography == "System") SpannableString(value).apply {
                setSpan(TypefaceSpan("sans-serif"), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else value
            views.setTextViewText(view, rendered)
            views.setTextColor(view, (if (primary) colors.onSurface else colors.onSurfaceVariant).toArgb())
        }
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val todayDate = LocalDate.now(zone)
        val stale = snapshot != null && (forceStale || widgetSnapshotStale(snapshot.generatedAt, now, snapshot.week.monday, todayDate, snapshot.zone, zone))
        val last = snapshot?.let {
            DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(L.locale)
                .format(Instant.ofEpochMilli(it.generatedAt).atZone(zone))
        }
        val status = if (last == null) L.s(R.string.widget_unavailable)
            else L.s(if (stale) R.string.widget_stale else R.string.widget_verified, last)
        val font = context.resources.configuration.fontScale
        val density = context.resources.displayMetrics.density
        when (kind) {
            WidgetKind.CONTINUE -> {
                val compact = width < 96f
                val titleOnly = !compact && font >= 1.5f && width < 180f
                val showStatus = height >= 100f * font && !titleOnly && !compact
                val practice = snapshot?.practice
                val live = practice?.takeIf { it.mode != "ready" }
                val target = snapshot?.continueTarget
                val title: String
                val contextText: String
                val detail: String
                when {
                    live != null -> {
                        val state = L.s(when (live.mode) {
                            "active" -> R.string.widget_active
                            "draft" -> R.string.widget_draft
                            "review" -> R.string.widget_review
                            "recovery" -> R.string.widget_recovery
                            else -> R.string.widget_ready
                        })
                        title = if (live.freePractice) L.s(R.string.studio_free_practice) else live.title
                        contextText = state
                        detail = state
                    }
                    target != null -> {
                        title = target.title
                        contextText = listOf(L.s(R.string.widget_continue_label), target.subtitle)
                            .filter { it.isNotBlank() }.joinToString(" · ")
                        detail = L.s(R.string.widget_continue_details,
                            localizedPracticeTime(target.lastSessionMillis), localizedPracticeTime(target.totalMillis))
                    }
                    snapshot != null -> {
                        title = L.s(R.string.widget_ready)
                        contextText = L.s(R.string.widget_continue_empty_body)
                        detail = contextText
                    }
                    else -> {
                        title = L.s(R.string.widget_unavailable)
                        contextText = ""
                        detail = ""
                    }
                }
                text(R.id.widget_title, title, true)
                views.setTextViewTextSize(R.id.widget_title, TypedValue.COMPLEX_UNIT_SP, if (titleOnly) 13f else 15f)
                text(R.id.widget_context, contextText)
                text(R.id.widget_status, status)
                text(R.id.widget_compact_status, if (stale || snapshot == null) "!" else "")
                views.setViewVisibility(R.id.widget_text, if (compact) View.GONE else View.VISIBLE)
                views.setViewVisibility(R.id.widget_logo, if (titleOnly) View.GONE else View.VISIBLE)
                views.setViewVisibility(R.id.widget_context, if (height < 70f * font || titleOnly) View.GONE else View.VISIBLE)
                views.setViewVisibility(R.id.widget_status, if (showStatus) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.widget_compact_status, if (!showStatus && (stale || snapshot == null)) View.VISIBLE else View.GONE)
                if (compact) {
                    val padding = (4 * density).toInt()
                    views.setViewPadding(R.id.widget_content, padding, padding, padding, padding)
                }
                views.setInt(R.id.widget_content, "setGravity", if (compact) Gravity.CENTER else Gravity.CENTER_VERTICAL)
                views.setContentDescription(R.id.widget_root,
                    L.s(R.string.widget_accessibility, title, detail.ifBlank { contextText }, status))
            }
            WidgetKind.TODAY -> {
                val compact = height < 125f || width < 150f
                val tiny = height < 90f || width < 115f
                val day = widgetCurrentDay(snapshot?.today, todayDate)
                val currentMonday = snapshot?.week?.monday?.let { widgetCurrentMonday(it, todayDate) }
                val total = day?.durationMillis
                val value = total?.let { millis ->
                    if (compact && millis >= 3_600_000) L.s(R.string.widget_hours_short,
                        NumberFormat.getNumberInstance(L.locale).apply { maximumFractionDigits = 1 }.format(millis / 3_600_000.0))
                    else localizedPracticeTime(millis)
                } ?: "—"
                val contextText = when {
                    day == null -> L.s(R.string.widget_unavailable)
                    day.sessions == 0 -> L.s(R.string.widget_today_empty)
                    else -> L.quantity(R.plurals.sessions_count, day.sessions)
                }
                val goal = snapshot?.goal?.takeIf { currentMonday != null }
                val details = goal?.let(::goalLabel).orEmpty()
                text(R.id.widget_title, L.s(R.string.widget_today_title), true)
                text(R.id.widget_value, value, true)
                text(R.id.widget_context, contextText)
                text(R.id.widget_details, details)
                text(R.id.widget_status, status)
                views.setTextViewTextSize(R.id.widget_value, TypedValue.COMPLEX_UNIT_SP, if (compact) 18f else 24f)
                views.setViewVisibility(R.id.widget_title, if (compact) View.GONE else View.VISIBLE)
                views.setViewVisibility(R.id.widget_value, if (tiny && height < 60f) View.GONE else View.VISIBLE)
                views.setViewVisibility(R.id.widget_context, View.VISIBLE)
                views.setViewVisibility(R.id.widget_details, if (!compact && details.isNotBlank()) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.widget_status, if (!compact && height >= 150f) View.VISIBLE else View.GONE)
                if (compact) {
                    val padding = (4 * density).toInt()
                    views.setViewPadding(R.id.widget_content, padding, padding, padding, padding)
                }
                val body = listOf(contextText, details).filter { it.isNotBlank() }.joinToString(". ")
                views.setContentDescription(R.id.widget_root,
                    L.s(R.string.widget_accessibility_activity, "${L.s(R.string.widget_today_title)} $value", body, status))
            }
            WidgetKind.WEEKLY -> if (wideWeekly) {
                // Annual calendar branch: replaces the weekly activity section in the larger widget.
                // A cached snapshot from another year is never presented as "this year".
                val year = widgetCurrentYear(snapshot?.year, todayDate)
                val compact = height < 150f || width < 170f
                val tiny = height < 110f || width < 140f
                val goal = snapshot?.goal?.takeIf { widgetCurrentMonday(snapshot.week.monday, todayDate) != null }
                text(R.id.widget_title, L.s(R.string.widget_year_title))
                text(R.id.widget_value, if (year == null) "—" else localizedPracticeTime(year.total), true)
                text(R.id.widget_context, year?.year?.toString().orEmpty())
                text(R.id.widget_status, status)
                val yearDetails = if (year == null) "" else L.s(R.string.widget_details,
                    L.quantity(R.plurals.sessions_count, year.sessions), L.quantity(R.plurals.days_count, year.practicedDays))
                text(R.id.widget_details, listOfNotNull(yearDetails.takeIf { it.isNotBlank() }, goal?.let(::goalLabel)).joinToString("\n"))
                views.setTextViewTextSize(R.id.widget_value, TypedValue.COMPLEX_UNIT_SP, if (compact) 16f else 20f)
                views.setViewVisibility(R.id.widget_details, if (compact) View.GONE else View.VISIBLE)
                views.setViewVisibility(R.id.widget_title, if (compact) View.GONE else View.VISIBLE)
                views.setViewVisibility(R.id.widget_value, if (tiny) View.GONE else View.VISIBLE)
                views.setViewVisibility(R.id.widget_context, View.VISIBLE)
                views.setViewVisibility(R.id.widget_status, if (compact) View.GONE else View.VISIBLE)
                val padding = if (compact) 4f else 10f
                views.setViewPadding(R.id.widget_content, (padding * density).toInt(), (padding * density).toInt(),
                    (padding * density).toInt(), (padding * density).toInt())
                // The calendar gets the space that the text rows and the status line do not use.
                val headerDp = if (compact) 18f * font.coerceAtMost(2f) else 22f * font.coerceAtMost(2f)
                val detailsDp = if (compact) 0f else 16f * font.coerceAtMost(2f)
                val availableWidth = (width - padding * 2f).coerceAtLeast(24f)
                val availableHeight = (height - padding * 2f - headerDp - detailsDp - 30f).coerceAtLeast(24f)
                val calendarLayout = annualCalendarLayout(availableWidth, availableHeight, font, widgetYearWeeks(todayDate.year))
                val showCalendar = year != null && availableHeight >= 28f
                views.setViewVisibility(R.id.widget_heatmap, if (showCalendar) View.VISIBLE else View.GONE)
                if (showCalendar) {
                    views.setImageViewBitmap(R.id.widget_heatmap,
                        annualCalendar(context, year!!, todayDate,
                            colors.primary.toArgb(), colors.outlineVariant.toArgb(), colors.onSurfaceVariant.toArgb(), calendarLayout))
                }
                val dayText = year?.let { y ->
                    "${y.year} · ${localizedPracticeTime(y.total)} · ${L.quantity(R.plurals.days_count, y.practicedDays)}"
                }.orEmpty()
                views.setContentDescription(R.id.widget_root, L.s(R.string.widget_accessibility_activity,
                    "${L.s(R.string.widget_year_title)} ${year?.year ?: "—"}. $dayText", goal?.let(::goalLabel).orEmpty(), status))
            } else {
                val currentMonday = snapshot?.week?.monday?.let { widgetCurrentMonday(it, todayDate) }
                val goal = snapshot?.goal?.takeIf { currentMonday != null }
                val showHeatmap = snapshot != null && height >= 60f && width >= 120f
                val expanded = weeklyWidgetLayout(width, height, font) == WeeklyWidgetLayout.WIDE
                val compact = height < 140f || width < 150f
                val tiny = height < 100f || width < 130f
                // Never present a finished week as the current one. The stored snapshot still feeds
                // the stale status line, but its date and totals are withheld until a refresh lands.
                val shownTotal = if (currentMonday != null) snapshot?.week?.total else null
                val value = shownTotal?.let { total ->
                    if (compact && total >= 3_600_000) L.s(R.string.widget_hours_short,
                        NumberFormat.getNumberInstance(L.locale).apply { maximumFractionDigits = 1 }.format(total / 3_600_000.0))
                    else localizedPracticeTime(total)
                } ?: "—"
                val week = currentMonday?.let { L.s(R.string.widget_week_of,
                    DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(L.locale).format(it)) }
                    ?: L.s(R.string.widget_unavailable)
                val compactWeek = currentMonday?.let {
                    L.s(R.string.widget_week_range,
                        DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(L.locale).format(it),
                        DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(L.locale).format(it.plusDays(6)))
                } ?: L.s(R.string.widget_unavailable)
                text(R.id.widget_title, L.s(R.string.widget_weekly_title))
                text(R.id.widget_value, value, true)
                text(R.id.widget_context, if (compact) compactWeek else week)
                text(R.id.widget_status, status)
                val baseDetails = if (currentMonday == null) "" else snapshot?.let { L.s(R.string.widget_details,
                    L.quantity(R.plurals.sessions_count, it.week.sessions), L.quantity(R.plurals.days_count, it.week.practicedDays)) }.orEmpty()
                text(R.id.widget_details, listOfNotNull(baseDetails.takeIf { it.isNotBlank() }, goal?.let(::goalLabel)).joinToString("\n"))
                views.setTextViewTextSize(R.id.widget_value, TypedValue.COMPLEX_UNIT_SP, if (compact) 16f else 24f)
                views.setViewVisibility(R.id.widget_heatmap, if (showHeatmap) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.widget_details, if (expanded) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.widget_title, if (compact) View.GONE else View.VISIBLE)
                views.setViewVisibility(R.id.widget_value, if (tiny) View.GONE else View.VISIBLE)
                views.setViewVisibility(R.id.widget_context, View.VISIBLE)
                views.setViewVisibility(R.id.widget_status, if (compact) View.GONE else View.VISIBLE)
                if (compact) {
                    val padding = (4 * density).toInt()
                    views.setViewPadding(R.id.widget_content, padding, padding, padding, padding)
                }
                if (showHeatmap) {
                    val chartWidth = if (expanded) (width - 20f) * (1.2f / 2.2f) else width - if (compact) 8f else 20f
                    val chartHeight = widgetHeatmapHeight(height, font, expanded)
                    val labels = widgetHeatmapLabelsVisible(chartWidth, chartHeight)
                    views.setImageViewBitmap(R.id.widget_heatmap,
                        heatmap(context, snapshot!!.week, chartWidth, chartHeight,
                            colors.primary.toArgb(), colors.outlineVariant.toArgb(), colors.onSurfaceVariant.toArgb(), labels))
                }
                val days = snapshot?.week?.credited?.mapIndexed { index, millis ->
                    val day = snapshot.week.monday.plusDays(index.toLong()).dayOfWeek.getDisplayName(TextStyle.FULL, L.locale)
                    "$day ${localizedPracticeTime(millis)}"
                }?.joinToString(". ").orEmpty()
                views.setContentDescription(R.id.widget_root, L.s(R.string.widget_accessibility_activity,
                    "${L.s(R.string.widget_weekly_title)} $value. $week", listOf(days, goal?.let(::goalLabel).orEmpty()).filter { it.isNotBlank() }.joinToString(". "), status))
            }
        }
        return views
    }

    private fun goalLabel(goal: WidgetGoal): String = when {
        goal.met -> L.s(R.string.widget_goal_met)
        goal.minutesTarget != null -> L.s(R.string.widget_goal_minutes,
            goal.sessions, goal.sessionsTarget, goal.minutes, goal.minutesTarget.toLong())
        else -> L.s(R.string.widget_goal_sessions, goal.sessions, goal.sessionsTarget)
    }

    private fun heatmap(context: Context, week: WidgetWeek, widthDp: Float, heightDp: Float, accent: Int, baseline: Int, labelColor: Int, labels: Boolean): Bitmap {
        val density = context.resources.displayMetrics.density
        val width = (widthDp.coerceIn(80f, 500f) * density).toInt()
        val height = (heightDp.coerceAtLeast(24f) * density).toInt()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val fontScale = context.resources.configuration.fontScale.coerceAtMost(2f)
        paint.typeface = ResourcesCompat.getFont(context, R.font.inter)
        paint.textSize = (if (widthDp >= 175f) 9f else 7f) * density * fontScale
        paint.textAlign = Paint.Align.CENTER
        val labelHeight = if (labels) paint.fontMetrics.bottom - paint.fontMetrics.top else 0f
        val gridHeight = height - labelHeight - if (labels) 4 * density else 0f
        val max = week.credited.maxOrNull()?.coerceAtLeast(1) ?: 1L
        val slot = width / 7f
        val cellSize = widgetHeatmapCellSize(slot, gridHeight)
        val cellWidth = cellSize.width.coerceAtLeast(2 * density)
        val cellHeight = cellSize.height.coerceAtLeast(2 * density)
        week.credited.forEachIndexed { index, value ->
            val x = slot * (index + .5f)
            val fraction = widgetIntensityBucket(value, max) / 4f
            paint.color = blend(baseline, accent, fraction)
            val top = (gridHeight - cellHeight) / 2f
            canvas.drawRoundRect(x - cellWidth / 2f, top, x + cellWidth / 2f, top + cellHeight, 3 * density, 3 * density, paint)
            if (labels) {
                paint.color = labelColor
                val label = widgetDayLabel(week.monday.plusDays(index.toLong()).dayOfWeek
                    .getDisplayName(TextStyle.SHORT_STANDALONE, L.locale), widthDp / 7f)
                canvas.drawText(label, x, height - paint.fontMetrics.bottom, paint)
            }
        }
        return bitmap
    }

    /**
     * Draws the annual grid inside [layout]. The bitmap is exactly the space the grid uses, so the
     * ImageView never has to stretch cells; square cells stay square at every widget size.
     */
    private fun annualCalendar(
        context: Context, year: WidgetYear, today: LocalDate,
        accent: Int, baseline: Int, labelColor: Int, layout: AnnualCalendarLayout,
    ): Bitmap {
        val density = context.resources.displayMetrics.density
        val fontScale = context.resources.configuration.fontScale.coerceAtMost(2f)
        val width = (layout.usedWidth * density).toInt().coerceAtLeast(1)
        val height = (layout.usedHeight * density).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.typeface = ResourcesCompat.getFont(context, R.font.inter)
        val gap = layout.gap * density
        val cellWidth = layout.cellWidth * density
        val cellHeight = layout.cellHeight * density
        val left = layout.weekdayLabelWidth * density
        val topMonth = layout.monthLabelHeight * density
        val weeks = widgetYearWeeks(year.year)
        val firstMonday = widgetMonday(LocalDate.of(year.year, 1, 1))
        val max = year.days.maxOrNull()?.coerceAtLeast(1L) ?: 1L
        // Month labels, drawn once per month at the week containing its first day, only where the
        // neighbour labels would not collide.
        if (layout.showMonthLabels) {
            paint.textSize = (10f * fontScale * density).coerceAtLeast(8f * density)
            paint.textAlign = Paint.Align.LEFT
            paint.color = labelColor
            var lastLabelX = -1000f
            for (month in 1..12) {
                val date = LocalDate.of(year.year, month, 1)
                val col = java.time.temporal.ChronoUnit.DAYS.between(firstMonday, date).toInt() / 7
                val x = left + col * (cellWidth + gap)
                val minimumSpacing = (2.4f * paint.textSize) + 4f * density
                if (x - lastLabelX >= minimumSpacing) {
                    val label = date.month.getDisplayName(java.time.format.TextStyle.SHORT, L.locale)
                    canvas.drawText(label, x, topMonth - 2f * density, paint)
                    lastLabelX = x
                }
            }
        }
        // Weekday labels on the left for Mon/Wed/Fri, centred on their rows.
        if (layout.showWeekdayLabels) {
            paint.textSize = (9f * fontScale * density).coerceAtLeast(8f * density)
            paint.textAlign = Paint.Align.CENTER
            paint.color = labelColor
            val fm = paint.fontMetrics
            listOf(0 to java.time.DayOfWeek.MONDAY, 2 to java.time.DayOfWeek.WEDNESDAY, 4 to java.time.DayOfWeek.FRIDAY).forEach { (row, dow) ->
                val label = dow.getDisplayName(java.time.format.TextStyle.SHORT_STANDALONE, L.locale)
                val x = left / 2f
                val y = topMonth + row * (cellHeight + gap) + cellHeight / 2f - (fm.ascent + fm.descent) / 2f
                canvas.drawText(label.take(2), x, y, paint)
            }
        }
        // Day cells, week columns from Monday of the week containing 1 January.
        for (dayOfYear in 1..year.days.size) {
            val date = LocalDate.ofYearDay(year.year, dayOfYear)
            val offsetDays = java.time.temporal.ChronoUnit.DAYS.between(firstMonday, date).toInt()
            val col = offsetDays / 7
            val row = offsetDays % 7
            if (col < 0 || col >= weeks) continue
            val x = left + col * (cellWidth + gap)
            val y = topMonth + row * (cellHeight + gap)
            val value = year.days[dayOfYear - 1]
            val fraction = widgetIntensityBucket(value, max) / 4f
            paint.color = if (date.isAfter(today)) baseline else blend(baseline, accent, fraction)
            val radius = minOf(2f * density, cellWidth / 3f, cellHeight / 3f)
            canvas.drawRoundRect(x, y, x + cellWidth, y + cellHeight, radius, radius, paint)
        }
        return bitmap
    }

    private fun blend(start: Int, end: Int, fraction: Float): Int {
        val f = fraction.coerceIn(0f, 1f)
        fun channel(shift: Int) = (((start ushr shift) and 0xff) * (1f - f) + ((end ushr shift) and 0xff) * f).toInt()
        return android.graphics.Color.argb(channel(24), channel(16), channel(8), channel(0))
    }
}
