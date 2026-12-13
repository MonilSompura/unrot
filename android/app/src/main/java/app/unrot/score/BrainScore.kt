package app.unrot.score

import kotlin.math.roundToInt

/** Today's "brain health": starts at 100 each day and loses half a point per reel. */
object BrainScore {
    enum class Stage(val emoji: String, val label: String) {
        FRESH("🧠", "Fresh"),
        OKAY("🙂", "Okay"),
        FOGGY("😵‍💫", "Foggy"),
        ROTTING("🫠", "Rotting"),
        GONE("💀", "Gone"),
    }

    fun health(reelsToday: Int): Int = (100 - reelsToday * 0.5).roundToInt().coerceIn(0, 100)

    fun stage(health: Int): Stage = when {
        health >= 90 -> Stage.FRESH
        health >= 65 -> Stage.OKAY
        health >= 40 -> Stage.FOGGY
        health >= 15 -> Stage.ROTTING
        else -> Stage.GONE
    }
}
