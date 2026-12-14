package app.shilex.android.tools

import app.shilex.android.game.GamePlayer
import org.json.JSONObject

/** "Open Chess and play it": the phone looks at the game and plays by touch (game/GamePlayer). */
object GameTools {
    fun all(): List<PhoneTool> = listOf(Play, Stop)

    private object Play : PhoneTool {
        override val name = "play_game"

        override fun declaration() = Schema.function(
            name,
            "Plays the game or program that is open in front right now, by looking at the screen and touching it, one move every few seconds. " +
                "Open the app first with open_app. Only for slow or turn-based games (chess, 2048, puzzles, cards, quizzes, idle games); " +
                "fast action games are too quick for it. It never buys anything. The conversation ends after you answer.",
            Schema.string("goal", "What to achieve, e.g. \"win this chess game as white\" or \"reach 2048\" or \"just play\".", required = true),
            Schema.integer("minutes", "How long to play at most, 1 to 30. Default 10."),
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val goal = args.text("goal").ifEmpty { "play it well" }
            val minutes = if (args.has("minutes")) args.optInt("minutes", 10) else 10
            val problem = GamePlayer.start(host.context, host.http, goal, minutes)
            if (problem != null) return Results.failed("cant_play", problem)
            host.endSessionSoon()
            return Results.done(
                "Playing now for up to ${minutes.coerceIn(1, 30)} minutes. Say ONE short line: you're playing, the Stop button is on screen, and you'll tell them how it went. " +
                    "Be honest that it moves about every 3 seconds.",
            )
        }
    }

    private object Stop : PhoneTool {
        override val name = "game_stop"

        override fun declaration() = Schema.function(name, "Stops the game being played. Use when the user says stop while a game is on.")

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            if (!GamePlayer.active) return Results.done("No game is being played.")
            GamePlayer.stop("You stopped it.")
            return Results.done("Stopped the game.")
        }
    }
}
