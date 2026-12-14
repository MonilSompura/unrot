package app.unrot.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Which "Make it stick" steps the user has ticked as done. Kept on this phone only. */
object Checklist {
    private const val PREFS = "unrot_checklist"
    private const val KEY = "done"
    private lateinit var prefs: SharedPreferences
    private val _done = MutableStateFlow<Set<String>>(emptySet())

    val done: StateFlow<Set<String>> = _done.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _done.value = prefs.getStringSet(KEY, null).orEmpty().toSet()
    }

    @Synchronized
    fun setDone(id: String, done: Boolean) {
        val next = if (done) _done.value + id else _done.value - id
        if (next == _done.value) return
        prefs.edit { putStringSet(KEY, next) }
        _done.value = next
    }
}
