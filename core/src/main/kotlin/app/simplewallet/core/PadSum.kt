package app.simplewallet.core

/**
 * The number pad with + and − (25 Dec pick 5B): what was typed is a little sum like "12,50+3,20−1". Numbers inside are
 * typed like everywhere ("," for the decimals); [total] is the amount as if it had been typed in one go.
 */
object PadSum {
    /** The keys + and − of the pad. Money.press's '-' stays "change the sign" of a correction. */
    const val PLUS = '+'
    const val MINUS = '−'
    private fun isOp(c: Char) = c == PLUS || c == MINUS

    /** One key: a digit, ',', '<' (delete), '0'+'0' as 'd' (00), '+', '−' or '=' (the sum becomes its total). */
    fun press(sum: String, key: Char): String = when (key) {
        PLUS, MINUS -> when {
            // Nothing typed yet: a sum can't start with + or −.
            sum.isEmpty() || sum == "-" -> sum
            isOp(sum.last()) -> sum.dropLast(1) + key
            else -> (if (sum.endsWith(',')) sum.dropLast(1) else sum) + key
        }
        '=' -> total(sum)
        '<' -> if (isSum(sum)) sum.dropLast(1) else Money.press(sum, key)
        'd' -> press(press(sum, '0'), '0')
        '-' -> if (isSum(sum)) sum else Money.press(sum, key)
        else -> { val i = sum.indexOfLast { isOp(it) }; sum.substring(0, i + 1) + Money.press(sum.substring(i + 1), key) }
    }

    /** Whether a + or − was typed. */
    fun isSum(sum: String): Boolean = sum.any { isOp(it) }

    /** The parts with their signs, in cents: "12,50+3,20" is 1250 and 320. An operator still waiting for its number is left out. */
    fun parts(sum: String): List<Cents> {
        val out = ArrayList<Cents>(); var sign = 1; val num = StringBuilder()
        fun end() { if (num.isNotEmpty()) Money.parse(num.toString())?.let { out += sign * it }; num.clear() }
        for (c in sum) if (isOp(c)) { end(); sign = if (c == PLUS) 1 else -1 } else num.append(c)
        end()
        return out
    }

    /** The typed amount: [sum] itself without + or −, else what it comes to. */
    fun total(sum: String): String {
        if (!isSum(sum)) return sum
        val t = parts(sum).sum()
        return if (t == 0L) "" else Money.toInput(t, signed = true)
    }
}
