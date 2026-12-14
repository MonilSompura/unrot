package app.unrot.ui.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context

/**
 * The home-screen widget: reels today against the budget with a thin bar, the brain, and the
 * time left on Instagram Home and Explore. Tapping it opens Unrot.
 */
class UnrotWidget : AppWidgetProvider() {
    /** When the widget is placed, and every 30 minutes (updatePeriodMillis): this rolls it over to a new day. */
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetUpdater.update(context, appWidgetManager, appWidgetIds)
    }
}
