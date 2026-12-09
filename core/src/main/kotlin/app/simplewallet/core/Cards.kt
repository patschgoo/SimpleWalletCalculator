package app.simplewallet.core

/**
 * A loyalty or member card (Lidl Plus, Payback, gym…). Only the number and how it is drawn are kept;
 * it never counts in any total. [format] is a barcode format name, see [Cards.FORMATS].
 */
data class LoyaltyCard(
    val id: String,
    val name: String,
    val number: String,
    val format: String = Cards.CODE_128,
    val color: Long = 0xFF0284C7
)

object Cards {
    const val QR = "QR_CODE"
    const val CODE_128 = "CODE_128"
    const val EAN_13 = "EAN_13"
    const val EAN_8 = "EAN_8"

    /** Every format a card can be drawn in (the names of the barcode library's formats). */
    val FORMATS = listOf(QR, CODE_128, EAN_13, EAN_8, "UPC_A", "UPC_E", "CODE_39", "CODE_93", "CODABAR", "ITF", "PDF_417", "AZTEC", "DATA_MATRIX")

    /** Colours offered for a card's tile. */
    val COLORS = listOf(0xFF0284C7, 0xFF1D4ED8, 0xFFDC2626, 0xFFEA580C, 0xFF16A34A, 0xFF7C3AED, 0xFFDB2777, 0xFF15171A)

    /** Is [format] one of [FORMATS]? Anything else is drawn as Code 128. */
    fun known(format: String?): Boolean = format != null && format in FORMATS

    /** A typed number: EAN-13 / EAN-8 when it is one (right length and check digit), else Code 128. */
    fun guessFormat(number: String): String {
        val n = number.trim()
        return when {
            n.length == 13 && n.all { it.isDigit() } && eanOk(n) -> EAN_13
            n.length == 8 && n.all { it.isDigit() } && eanOk(n) -> EAN_8
            else -> CODE_128
        }
    }

    /** EAN check digit: weights 1/3 from the right, the sum must end in 0. */
    fun eanOk(n: String): Boolean {
        if (n.isEmpty() || !n.all { it.isDigit() }) return false
        var sum = 0
        n.reversed().forEachIndexed { i, c -> sum += (c - '0') * (if (i % 2 == 0) 1 else 3) }
        return sum % 10 == 0
    }

    /** Can [number] be drawn in [format]? (EAN/UPC need digits of the right length; QR and Code 128 take any text.) */
    fun fits(number: String, format: String): Boolean {
        val n = number.trim()
        if (n.isEmpty()) return false
        val digits = n.all { it.isDigit() }
        return when (format) {
            EAN_13 -> digits && (n.length == 12 || (n.length == 13 && eanOk(n)))
            EAN_8 -> digits && (n.length == 7 || (n.length == 8 && eanOk(n)))
            "UPC_A" -> digits && (n.length == 11 || n.length == 12)
            "UPC_E" -> digits && (n.length == 7 || n.length == 8)
            "ITF" -> digits && n.length % 2 == 0
            CODE_128, "CODE_39", "CODE_93", "CODABAR" -> n.all { it.code in 32..126 }
            else -> true
        }
    }

    /** "4006381234567" → "4006 3812 3456 7", easier to read out at the till. */
    fun spaced(number: String): String =
        if (number.length > 6 && number.all { it.isDigit() }) number.chunked(4).joinToString(" ") else number

    fun add(d: WalletData, name: String, number: String, format: String, color: Long): WalletData {
        val id = d.nextId
        val n = number.trim()
        val f = if (known(format) && fits(n, format)) format else guessFormat(n)
        return d.copy(nextId = id + 1, cards = d.cards + LoyaltyCard("l$id", name.trim(), n, f, color))
    }

    fun edit(d: WalletData, id: String, name: String, number: String, format: String, color: Long): WalletData {
        val n = number.trim()
        val f = if (known(format) && fits(n, format)) format else guessFormat(n)
        return d.copy(cards = d.cards.map { if (it.id == id) it.copy(name = name.trim(), number = n, format = f, color = color) else it })
    }

    fun delete(d: WalletData, id: String): WalletData = d.copy(cards = d.cards.filter { it.id != id })

    /** Moves a card one place up (-1) or down (+1) in the list. */
    fun move(d: WalletData, id: String, by: Int): WalletData {
        val i = d.cards.indexOfFirst { it.id == id }
        val j = i + by
        if (i < 0 || j !in d.cards.indices) return d
        val l = d.cards.toMutableList()
        l.add(j, l.removeAt(i))
        return d.copy(cards = l)
    }
}
