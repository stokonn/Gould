package com.opus.piano.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.opus.piano.appContainer
import kotlinx.coroutines.launch

abstract class PracticeWidget : AppWidgetProvider() {
    /** Which provider this is, so a resize can re-render it with its own layout. */
    protected abstract val kind: WidgetKind

    private fun refresh(context: Context, resizedId: Int? = null, options: Bundle? = null) {
        // Install an explicit safe tap immediately. The framework's XML-only initial
        // view can otherwise fall back to the app's Home launcher intent while the
        // verified snapshot is loading. No file/database access in this fast path.
        runCatching { WidgetRenderer.renderAll(context, null) }
        val pending = goAsync()
        WidgetRefresh.scope.launch {
            try {
                com.opus.piano.i18n.L.refresh()
                val snapshot = WidgetSnapshotStore(context).read()
                WidgetRenderer.renderAll(context, snapshot)
                // Content must adapt to the dimensions the launcher actually gave this instance,
                // not only to the representative sizes used during the resize gesture.
                if (resizedId != null && options != null) {
                    WidgetRenderer.renderInstance(context, resizedId, kind, snapshot, options)
                }
                WidgetRefresh.observe(context.applicationContext, context.appContainer)
                WidgetRefresh.request(context)
            } catch (_: Exception) {
                // Keep the previous display if a host rejects an update; retry off the receiver.
                runCatching { WidgetRefresh.request(context) }
            } finally { pending.finish() }
        }
    }
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        refresh(context, id, options)
    override fun onEnabled(context: Context) = refresh(context)
    override fun onDisabled(context: Context) = WidgetRefresh.disabled(context)
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
                Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
                Intent.ACTION_LOCALE_CHANGED)) refresh(context)
    }
}

class QuickPracticeWidget : PracticeWidget() {
    override val kind get() = WidgetKind.CONTINUE
}
class TodayPracticeWidget : PracticeWidget() {
    override val kind get() = WidgetKind.TODAY
}
class WeeklyActivityWidget : PracticeWidget() {
    override val kind get() = WidgetKind.WEEKLY
}
