package app.simplewallet.core

/** Money tab › Documents: small helpers for the passport / licence list. The photos themselves never touch wallet.json. */
object Docs {
    /** The kinds you can pick, with their icon. The first three also name a new document if you leave the name empty. */
    val KINDS = listOf("passport" to "Passport", "licence" to "Driving licence", "id" to "ID card", "other" to "Other")

    /**
     * Expiry typed as month and year ("3/31", "03.2031", "03-2031") as "03/2031".
     * Blank gives "" (no expiry); anything that isn't a month and year gives null.
     */
    fun expiry(text: String): String? {
        val t = text.trim()
        if (t.isEmpty()) return ""
        val m = Regex("""^(\d{1,2})\s*[./\-]\s*(\d{2}|\d{4})$""").find(t) ?: return null
        val month = m.groupValues[1].toInt()
        if (month !in 1..12) return null
        val y = m.groupValues[2]
        val year = if (y.length == 2) 2000 + y.toInt() else y.toInt()
        if (year !in 1990..2100) return null
        return "%02d/%04d".format(month, year)
    }
}
