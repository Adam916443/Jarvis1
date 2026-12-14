package app.shilex.android.game

import org.json.JSONObject

/** One thing Gemini wants done on the game's screen. Points are 0..1000 across the screen ([x] from the left, [y] from the top). */
sealed interface GameMove {
    val why: String

    data class Tap(val x: Float, val y: Float, override val why: String) : GameMove
    data class Swipe(val x: Float, val y: Float, val x2: Float, val y2: Float, val ms: Long, override val why: String) : GameMove
    data class Wait(val ms: Long, override val why: String) : GameMove

    /** The goal is reached or it can't go on; [why] says which. */
    data class Finish(override val why: String, val won: Boolean) : GameMove

    companion object {
        fun prompt(goal: String, history: List<String>, screenChanged: Boolean) = buildString {
            append("You are playing a game or using an app on an Android phone by looking at its screen and touching it. ")
            append("Goal from the user: \"").append(goal).append("\".\n")
            append("Look at the screenshot and give the ONE next move as JSON only, with these fields:\n")
            append("{\"action\":\"tap|swipe|wait|finish\",\"x\":0-1000,\"y\":0-1000,\"x2\":0-1000,\"y2\":0-1000,\"ms\":number,\"why\":\"five words\",\"won\":true|false}\n")
            append("x and y are across the screen: x from the left, y from the top, both 0 to 1000. swipe goes from (x,y) to (x2,y2). ")
            append("wait means nothing to do yet (animation, opponent's turn); ms is how long, up to 3000. ")
            append("finish when the goal is reached, the game is over, or you are stuck; set won.\n")
            append("Rules: never buy anything, never tap Install, Subscribe, Buy, Pay, Sign in or Allow. Never tap an advert; if one is showing, wait for its close (X) button. ")
            append("Decline offers and pop-ups with their close or No button. Don't type. One move per answer.\n")
            if (!screenChanged) append("Your last move did not change the screen: try something different.\n")
            if (history.isNotEmpty()) append("Your last moves: ").append(history.joinToString("; ")).append("\n")
        }

        /** Never throws: anything unreadable is a short wait, so a bad answer costs one step, not the game. */
        fun parse(text: String): GameMove {
            val o = runCatching { JSONObject(text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()) }.getOrNull()
                ?: return Wait(800, "unreadable answer")
            val why = o.optString("why").take(60)
            fun p(key: String) = o.optDouble(key, Double.NaN).takeIf { !it.isNaN() }?.toFloat()?.coerceIn(0f, 1000f)
            return when (o.optString("action").lowercase()) {
                "tap", "click" -> {
                    val x = p("x")
                    val y = p("y")
                    if (x == null || y == null) Wait(800, "no point given") else Tap(x, y, why)
                }
                "swipe", "drag" -> {
                    val x = p("x")
                    val y = p("y")
                    val x2 = p("x2")
                    val y2 = p("y2")
                    if (x == null || y == null || x2 == null || y2 == null) Wait(800, "no path given")
                    else Swipe(x, y, x2, y2, o.optLong("ms", 300).coerceIn(100, 1200), why)
                }
                "finish", "done", "stop" -> Finish(why.ifEmpty { "finished" }, o.optBoolean("won", false))
                else -> Wait(o.optLong("ms", 800).coerceIn(200, 3000), why)
            }
        }
    }
}
