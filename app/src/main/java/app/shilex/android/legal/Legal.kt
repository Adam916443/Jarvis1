package app.shilex.android.legal

import android.content.Context
import app.shilex.android.Branding

/**
 * The Terms and Conditions shown on first run and under About. The text lives in
 * assets/legal/terms_en.md and terms_ar.md (one source, also handed to customers); the
 * {PLACEHOLDERS} are filled from the constants below.
 */
object Legal {
    /** Raise this when the Terms change: everyone is asked to accept the new version. */
    const val VERSION = 1
    const val DATE = "2026-12-23"

    /** Who sells this copy. Fill both in for the copy you sell; empty gives neutral wording. */
    const val SELLER_NAME = "Adam Youssry"
    const val CONTACT = "yousryadam17@gmail.com"

    const val SOURCE_URL = "https://github.com/Adam916443/Jarvis1"
    const val REFUND_DAYS = 14

    enum class Kind { Title, Heading, Paragraph }
    data class Block(val kind: Kind, val text: String)

    fun fill(raw: String, arabic: Boolean): String {
        val seller = SELLER_NAME.ifBlank { if (arabic) "البائع (الشخص أو الجهة التي باعتك هذه النسخة)" else "the Seller (the person or company that sold you this copy)" }
        val contact = CONTACT.ifBlank { if (arabic) "بيانات التواصل التي أُعطيت لك عند الشراء" else "the contact details you were given when you bought this copy" }
        return raw
            .replace("{VERSION}", VERSION.toString())
            .replace("{DATE}", DATE)
            .replace("{SELLER}", seller)
            .replace("{CONTACT}", contact)
            .replace("{SOURCE_URL}", SOURCE_URL)
            .replace("{REFUND_DAYS}", REFUND_DAYS.toString())
            .replace("{APP}", Branding.ASSISTANT_NAME)
    }

    fun parse(text: String): List<Block> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.map {
        when {
            it.startsWith("## ") -> Block(Kind.Heading, it.removePrefix("## "))
            it.startsWith("# ") -> Block(Kind.Title, it.removePrefix("# "))
            it.startsWith("- ") -> Block(Kind.Paragraph, "• " + it.removePrefix("- "))
            else -> Block(Kind.Paragraph, it)
        }
    }

    fun load(context: Context, arabic: Boolean): List<Block> {
        val file = if (arabic) "legal/terms_ar.md" else "legal/terms_en.md"
        val raw = runCatching { context.assets.open(file).bufferedReader(Charsets.UTF_8).use { it.readText() } }.getOrDefault("")
        return parse(fill(raw, arabic))
    }
}
