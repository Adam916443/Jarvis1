package app.shilex.android.legal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LegalTest {
    private fun text(name: String) = File("src/main/assets/legal/$name").readText(Charsets.UTF_8)

    @Test
    fun bothLanguagesHaveTheSameTwentySections() {
        val en = Legal.parse(Legal.fill(text("terms_en.md"), false))
        val ar = Legal.parse(Legal.fill(text("terms_ar.md"), true))
        assertEquals(20, en.count { it.kind == Legal.Kind.Heading })
        assertEquals(20, ar.count { it.kind == Legal.Kind.Heading })
        assertEquals(1, en.count { it.kind == Legal.Kind.Title })
    }

    @Test
    fun noPlaceholderIsLeftAndGplIsStated() {
        for ((file, arabic) in listOf("terms_en.md" to false, "terms_ar.md" to true)) {
            val filled = Legal.fill(text(file), arabic)
            assertFalse("$file still has a {PLACEHOLDER}", Regex("""\{[A-Z_]+\}""").containsMatchIn(filled))
            assertTrue(file, filled.contains("GPL"))
            assertTrue(file, filled.contains(Legal.SOURCE_URL))
        }
    }

    @Test
    fun parseHandlesBulletsAndBlankLines() {
        val blocks = Legal.parse("# T\n\n## H\n- a\ntext\n")
        assertEquals(listOf(Legal.Kind.Title, Legal.Kind.Heading, Legal.Kind.Paragraph, Legal.Kind.Paragraph), blocks.map { it.kind })
        assertEquals("• a", blocks[2].text)
    }
}
