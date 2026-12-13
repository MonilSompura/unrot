package app.unrot.detect

import org.json.JSONArray
import org.json.JSONObject

/** A saved screen, used to find view IDs and as a replay fixture in unit tests. */
data class ScreenDump(
    val pkg: String?,
    val screenW: Int,
    val screenH: Int,
    val savedAt: String,
    val root: SnapNode,
)

object SnapJson {
    fun encode(dump: ScreenDump): String = JSONObject()
        .put("package", dump.pkg ?: JSONObject.NULL)
        .put("screen", JSONArray().put(dump.screenW).put(dump.screenH))
        .put("savedAt", dump.savedAt)
        .put("root", encodeNode(dump.root))
        .toString(1)

    fun decode(text: String): ScreenDump {
        val o = JSONObject(text)
        val screen = o.getJSONArray("screen")
        return ScreenDump(
            pkg = o.optStringOrNull("package"),
            screenW = screen.getInt(0),
            screenH = screen.getInt(1),
            savedAt = o.optString("savedAt"),
            root = decodeNode(o.getJSONObject("root")),
        )
    }

    private fun encodeNode(n: SnapNode): JSONObject = JSONObject().apply {
        n.viewId?.let { put("id", it) }
        n.className?.let { put("cls", it) }
        n.text?.let { put("text", it) }
        n.desc?.let { put("desc", it) }
        put("b", JSONArray().put(n.bounds.left).put(n.bounds.top).put(n.bounds.right).put(n.bounds.bottom))
        put("v", n.visible)
        if (n.selected) put("sel", true)
        if (n.scrollable) put("s", true)
        if (n.children.isNotEmpty()) put("kids", JSONArray().apply { n.children.forEach { put(encodeNode(it)) } })
    }

    private fun decodeNode(o: JSONObject): SnapNode {
        val b = o.getJSONArray("b")
        val kids = o.optJSONArray("kids")
        return SnapNode(
            viewId = o.optStringOrNull("id"),
            className = o.optStringOrNull("cls"),
            text = o.optStringOrNull("text"),
            desc = o.optStringOrNull("desc"),
            bounds = Bounds(b.getInt(0), b.getInt(1), b.getInt(2), b.getInt(3)),
            visible = o.optBoolean("v", true),
            selected = o.optBoolean("sel", false),
            scrollable = o.optBoolean("s", false),
            children = if (kids == null) emptyList() else (0 until kids.length()).map { decodeNode(kids.getJSONObject(it)) },
        )
    }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (has(key) && !isNull(key)) getString(key) else null
}
