package app.shilex.android.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameMoveTest {
    @Test fun parsesTapSwipeWaitAndFinish() {
        assertEquals(GameMove.Tap(500f, 250f, "pawn"), GameMove.parse("""{"action":"tap","x":500,"y":250,"why":"pawn"}"""))
        val swipe = GameMove.parse("""{"action":"swipe","x":100,"y":900,"x2":100,"y2":100,"ms":9999}""") as GameMove.Swipe
        assertEquals(1200L, swipe.ms)
        assertEquals(GameMove.Wait(2000, ""), GameMove.parse("""{"action":"wait","ms":2000}"""))
        assertEquals(GameMove.Finish("game over", true), GameMove.parse("""{"action":"finish","why":"game over","won":true}"""))
    }

    @Test fun clampsPointsAndStripsCodeFences() {
        val tap = GameMove.parse("```json\n{\"action\":\"tap\",\"x\":5000,\"y\":-4}\n```") as GameMove.Tap
        assertEquals(1000f, tap.x, 0f)
        assertEquals(0f, tap.y, 0f)
    }

    @Test fun garbageIsOnlyAShortWait() {
        assertTrue(GameMove.parse("sure, I will tap it") is GameMove.Wait)
        assertTrue(GameMove.parse("""{"action":"tap"}""") is GameMove.Wait)
        assertTrue(GameMove.parse("""{"action":"launch_missiles"}""") is GameMove.Wait)
    }

    @Test fun promptForbidsBuyingAndAds() {
        val p = GameMove.prompt("win", emptyList(), true)
        assertTrue("never buy" in p && "advert" in p)
    }
}
