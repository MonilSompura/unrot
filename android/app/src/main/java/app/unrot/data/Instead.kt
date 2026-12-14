package app.unrot.data

/**
 * What to do instead of scrolling. Shared by the "instead" features: the if-then plan shown at
 * the urge, the need-matched menu, the reach-out card, offline blocks and the weekly review.
 *
 * Evidence (docs/research.md, section 6): if-then plans that name a replacement work (Gollwitzer &
 * Sheeran 2006, d=.65; "if X then not Y" backfires, Adriaanse 2011). Scrolling tracks boredom,
 * stress, loneliness and procrastination, so the menu starts from the need.
 */
enum class Need(val label: String) {
    BORED("Bored"),
    STRESSED("Stressed"),
    LONELY("Lonely"),
    AVOIDING("Avoiding something"),
}

/** One short thing to do instead. [minutes] is a typical length, used for "time won back". */
data class InsteadIdea(
    val id: String,
    val label: String,
    val minutes: Int,
    val needs: Set<Need>,
    /** One line on why it helps, shown small in the menu. */
    val why: String,
)

object InsteadIdeas {
    val all: List<InsteadIdea> = listOf(
        InsteadIdea("walk", "Take a 10-minute walk", 10, setOf(Need.BORED, Need.STRESSED), "A short walk lifts mood."),
        InsteadIdea("breathe", "Breathe slowly for 5 minutes", 5, setOf(Need.STRESSED), "Slow breathing with long exhales calms you down."),
        InsteadIdea("message", "Send someone a one-line hello", 2, setOf(Need.LONELY), "People enjoy hearing from you more than you'd guess."),
        InsteadIdea("start", "Do 2 minutes of what you're avoiding", 2, setOf(Need.AVOIDING), "Starting is the hard part; 2 minutes is enough."),
        InsteadIdea("stretch", "Stretch for 3 minutes", 3, setOf(Need.BORED, Need.STRESSED), "Tiny breaks give energy back."),
        InsteadIdea("outside", "Step outside for 5 minutes", 5, setOf(Need.BORED, Need.STRESSED, Need.LONELY), "Daylight and air reset your attention."),
        InsteadIdea("read", "Read 10 pages", 10, setOf(Need.BORED), "A story holds attention without the switching."),
        InsteadIdea("water", "Drink a glass of water", 1, setOf(Need.BORED, Need.AVOIDING), "An easy win that breaks the loop."),
    )

    fun byId(id: String?): InsteadIdea? = all.firstOrNull { it.id == id }

    fun forNeed(need: Need): List<InsteadIdea> = all.filter { need in it.needs }
}

/**
 * The user's if-then plan: "When I feel the urge to scroll, I will <action>". [custom] overrides
 * the idea's label; the [ideaId] still sets the typical minutes.
 */
data class InsteadPlan(val ideaId: String = "walk", val custom: String? = null) {
    val idea: InsteadIdea get() = InsteadIdeas.byId(ideaId) ?: InsteadIdeas.all.first()
    val action: String get() = custom?.takeIf { it.isNotBlank() }?.trim() ?: idea.label.replaceFirstChar { it.lowercase() }
    val sentence: String get() = "When I feel the urge to scroll, I will ${action.removeSuffix(".")}."
}

/** A favourite person to reach out to (picked by the user; nothing is read from contacts). */
data class Contact(val name: String, val phone: String)

/** One day of things done instead. */
data class InsteadDay(val date: String, val byIdea: Map<String, Int>, val minutes: Int) {
    val count: Int get() = byIdea.values.sum()
}

/** Pure helpers for the prefs keys, so they're testable without Android. */
object InsteadKeys {
    const val COUNT = "instead|"
    const val MINUTES = "insteadmin|"

    fun countKey(date: String, ideaId: String) = "$COUNT$date|$ideaId"
    fun minutesKey(date: String) = "$MINUTES$date"

    fun day(all: Map<String, *>, date: String): InsteadDay {
        val prefix = "$COUNT$date|"
        val byIdea = all.filterKeys { it.startsWith(prefix) }
            .mapNotNull { (k, v) -> (v as? Int)?.let { k.removePrefix(prefix) to it } }
            .toMap()
        return InsteadDay(date, byIdea, (all[minutesKey(date)] as? Int) ?: 0)
    }
}
