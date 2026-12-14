package app.unrot.ui.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context

/**
 * The home-screen widget: reels today against the budget with a thin bar, the brain, and the
 * time left on Instagram Home and Explore. Tapping it opens Unrot. Not exported: updates come
 * from the system and from Unrot's own new-day alarm ([WidgetUpdater]).
 */
class UnrotWidget : AppWidgetProvider() {
    /** When the widget is placed, every 30 minutes (updatePeriodMillis), and just after midnight (the alarm). */
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetUpdater.update(context, appWidgetManager, appWidgetIds)
    }

    /** The last widget was removed. */
    override fun onDisabled(context: Context) {
        WidgetUpdater.cancelNewDay(context)
    }
}
