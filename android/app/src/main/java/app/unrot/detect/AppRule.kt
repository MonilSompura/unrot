package app.unrot.detect

import org.json.JSONArray
import org.json.JSONObject

/**
 * A bottom tab with its own daily time limit (e.g. Instagram Home). [surface] is the key used
 * for its time and limit: "<package>/<key>".
 */
data class TimedTab(
    val pkg: String,
    val key: String,
    val label: String,
    val tabIds: List<String>,
    val defaultMinutes: Int,
) {
    val surface: String get() = "$pkg/$key"
}

/** How to find the short-video feed in one app. Loaded from assets/parser_ids.json. */
data class AppRule(
    val pkg: String,
    val label: String,
    val feedIds: List<String>,
    val idHints: List<String>,
    /** Bottom tabs that open a reels feed (always blocked over budget). */
    val reelTabIds: List<String> = emptyList(),
    /** Bottom tabs with their own daily timer, e.g. Instagram Home and Explore. */
    val timedTabs: List<TimedTab> = emptyList(),
) {
    /** "Instagram" from "Instagram Reels". */
    val appName: String get() = label.substringBefore(' ')
}

object ParserConfig {
    const val ASSET = "parser_ids.json"

    fun parse(json: String): List<AppRule> {
        val apps = JSONObject(json).getJSONArray("apps")
        return (0 until apps.length()).map { i ->
            val app = apps.getJSONObject(i)
            AppRule(
                pkg = app.getString("package"),
                label = app.getString("label"),
                feedIds = app.optJSONArray("feedIds").strings(),
                idHints = app.optJSONArray("idHints").strings(),
                reelTabIds = app.optJSONArray("reelTabIds").strings(),
                timedTabs = app.optJSONArray("timedTabs").timedTabs(app.getString("package")),
            )
        }
    }

    private fun JSONArray?.timedTabs(pkg: String): List<TimedTab> =
        if (this == null) {
            emptyList()
        } else {
            (0 until length()).map { i ->
                val t = getJSONObject(i)
                TimedTab(
                    pkg = pkg,
                    key = t.getString("key"),
                    label = t.getString("label"),
                    tabIds = t.optJSONArray("tabIds").strings(),
                    defaultMinutes = t.optInt("defaultMinutes", 15),
                )
            }
        }

    private fun JSONArray?.strings(): List<String> =
        if (this == null) emptyList() else (0 until length()).map { getString(it) }
}
