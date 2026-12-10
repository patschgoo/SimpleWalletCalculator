package app.simplewallet.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class CatsTest {
    private val today = LocalDate.of(2026, 12, 10)
    private fun fresh() = WalletData.fresh(today)

    @Test fun picksOnRestOff() {
        val d = fresh()
        val spent = Cats.spent(d).map { it.id }
        assertTrue(listOf("car", "transport", "travel", "hobby", "pets", "groc", "other").all { it in spent })
        assertFalse("coffee" in spent); assertFalse("gifts" in spent)
        val rec = Cats.received(d).map { it.id }
        assertTrue(listOf("income", "in_side", "in_rent", "in_dep", "subs", "family", "ins", "other").all { it in rec })
        assertFalse("eat" in rec); assertFalse("in_win" in rec); assertFalse("groc" in rec)
        assertEquals("other", rec.last())
        // One-way: Tax back never for spending, Taxes paid never for received money.
        assertFalse(Cats.spent(d).any { it.id == "in_tax" } || Cats.spentOff(d).any { it.id == "in_tax" })
        assertFalse(Cats.received(d).any { it.id == "taxpaid" } || Cats.receivedOff(d).any { it.id == "taxpaid" })
        assertTrue(Cats.receivedOff(d).any { it.id == "eat" })
    }

    @Test fun switchesAndKeep() {
        var d = Cats.setOn(fresh(), "coffee", received = false, on = true)
        assertTrue(Cats.spent(d).any { it.id == "coffee" })
        d = Cats.setOn(d, "in_tax", received = false, on = true) // can't spend Tax back: nothing changes
        assertFalse(Cats.spent(d).any { it.id == "in_tax" })
        d = Cats.setOn(d, "other", received = false, on = false)
        assertTrue(Cats.spent(d).any { it.id == "other" })
        assertTrue(Cats.spent(fresh(), keep = "kids").any { it.id == "kids" })
        // Survives saving.
        val back = WalletJson.read(WalletJson.write(d), today)
        assertTrue(back.categories.first { it.id == "coffee" }.onSpent)
        assertFalse(back.categories.first { it.id == "eat" }.onReceived)
        assertTrue(back.categories.first { it.id == "gifts" }.spendOnly)
    }

    @Test fun guessesOnlySwitchedOn() {
        val d = fresh()
        assertEquals("eat", Recognition.guess("Starbucks", d.learned, Cats.guessIds(d, false))?.categoryId)
        val on = Cats.setOn(d, "coffee", false, true)
        assertEquals("coffee", Recognition.guess("Starbucks", on.learned, Cats.guessIds(on, false))?.categoryId)
        // Picking the off one once is remembered and guessed next time.
        val taught = Ops.learn(d, "Starbucks", "coffee")
        assertEquals("coffee", Recognition.guess("Starbucks", taught.learned, Cats.guessIds(taught, false))?.categoryId)
        assertEquals("in_side", MoneyIn.guessReceived(d, "Minijob Dezember")?.categoryId)
        assertEquals("in_dep", MoneyIn.guessReceived(d, "Kaution Wohnung")?.categoryId)
    }

    @Test fun oldDataGetsNewOnes() {
        val old = fresh().copy(categories = fresh().categories.filter { it.id in setOf("groc", "eat", "subs", "family", "other", "income", "in_tax") }
            .map { it.copy(onSpent = true, onReceived = true, name = if (it.id == "eat") "Essen" else it.name) })
        val j = org.json.JSONObject(WalletJson.write(old))
        j.getJSONObject("settings").remove("cats3")
        val d = WalletJson.read(j.toString(), today)
        val ids = d.categories.map { it.id }
        assertTrue(listOf("car", "coffee", "pets", "in_side", "in_win").all { it in ids })
        assertEquals("Essen", d.categories.first { it.id == "eat" }.name)
        assertFalse(d.categories.first { it.id == "eat" }.onReceived)
        assertTrue(d.categories.first { it.id == "subs" }.onReceived)
        assertTrue(ids.indexOf("coffee") == ids.indexOf("eat") + 1)
        assertTrue(ids.indexOf("other") < ids.indexOf("income"))
        assertTrue(ids.indexOf("in_side") == ids.indexOf("income") + 1)
    }
}
