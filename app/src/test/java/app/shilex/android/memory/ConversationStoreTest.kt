package app.shilex.android.memory

import app.shilex.android.assistant.Line
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ConversationStoreTest {
    private fun store(f: File) = ConversationStore(f, seal = { it.reversed() }, unseal = { it.reversed() })

    @Test
    fun savesAndRecapsInOrderAndOnDiskIsSealed() {
        val f = File.createTempFile("conv", ".sealed")
        val s = store(f)
        s.save(listOf(Line(0, true, "my mother is Heba"), Line(1, false, "Noted, Heba.")))
        assertEquals(listOf(true to "my mother is Heba", false to "Noted, Heba."), s.load())
        assertEquals("User: my mother is Heba\nJARVIS: Noted, Heba.", s.recap())
        assertTrue(!f.readText().contains("Heba")) // sealed form, not plain text
    }

    @Test
    fun keepsOnlyTheNewestWithinBudget() {
        val s = store(File.createTempFile("conv", ".sealed"))
        s.save((1..100).map { Line(it.toLong(), it % 2 == 0, "line $it " + "x".repeat(300)) })
        assertEquals(ConversationStore.MAX_LINES, s.load().size)
        val recap = s.recap()
        assertTrue(recap.length <= ConversationStore.RECAP_CHARS + 50)
        assertTrue(recap.trimEnd().lines().last().contains("line 100"))
    }

    @Test
    fun clearAndGarbageGiveEmpty() {
        val f = File.createTempFile("conv", ".sealed")
        val s = store(f)
        f.writeText("not sealed json")
        assertEquals(emptyList<Pair<Boolean, String>>(), s.load())
        s.save(listOf(Line(0, true, "hi")))
        s.clear()
        assertEquals("", s.recap())
    }
}
