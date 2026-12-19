package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 19 Dec picks 1A-9A: more words in 8 languages, shop beats dish, word ends, typos, matched word, learned names inside text. */
class RecognitionMoreTest {
    private val ids = Defaults.categories.filter { !it.isIncome && it.onSpent }.map { it.id }.toSet()
    private fun cat(t: String, learned: Map<String, String> = emptyMap()) = Recognition.guess(t, learned, ids)?.categoryId

    @Test fun dishesAreEatingOut() {
        for (t in listOf("Ramen", "Schnitzel", "Tacos", "Lahmacun", "Pierogi", "Paella", "Pho", "Käsespätzle", "Gözleme", "Street food", "Fast food", "Aperol Spritz"))
            assertEquals(t, "eat", cat(t))
    }

    @Test fun mealWordsInAllLanguages() {
        for (t in listOf("Pranzo", "Almuerzo", "Déjeuner", "Obiad", "Almoço", "Yemek", "Kahvaltı", "Mittagessen", "Lunch", "Trattoria"))
            assertEquals(t, "eat", cat(t))
    }

    @Test fun otherCategoriesGetWordsToo() {
        assertEquals("health", cat("Ibuprofen"))
        assertEquals("groc", cat("Leche y pan"))
        assertEquals("clothes", cat("Zapatos"))
        assertEquals("home", cat("Alquiler diciembre"))
        assertEquals("ins", cat("Hausratversicherung"))
        assertEquals("transport", cat("Biglietto autobus"))
    }

    @Test fun plainFoodStaysGroceries() {
        assertEquals("groc", cat("Food"))
        assertEquals("groc", cat("Tiefkühlpizza"))
    }

    @Test fun shopBeatsDish() {
        assertEquals("groc", cat("Pizza Lidl"))
        assertEquals("groc", cat("Lidl Pizza"))
        assertEquals("eat", cat("Pizza Luigi"))
        assertEquals("eat", cat("Pizza Hut"))
        assertEquals("groc", cat("Brot Rewe"))
    }

    @Test fun wordEndsCount() {
        assertEquals("eat", cat("Hähnchendöner"))
        assertEquals("eat", cat("Kinderpizza"))
        assertEquals("eat", cat("Dönerteller"))
        assertEquals("groc", cat("Rindfleisch"))
    }

    @Test fun oneLetterTyposForLongWords() {
        val g = Recognition.guess("Mcdonals", emptyMap(), ids)!!
        assertEquals("eat", g.categoryId)
        assertTrue(g.typo)
        assertEquals("mcdonalds", g.word)
        assertEquals("eat", cat("Restaurnat"))
        assertEquals(null, cat("Piza")) // short words must match exactly
        assertTrue(Recognition.oneOff("restaurnat", "restaurant"))
        assertTrue(Recognition.oneOff("mcdonals", "mcdonalds"))
        assertTrue(Recognition.oneOff("pizzeriaa", "pizzeria"))
        assertFalse(Recognition.oneOff("garten", "garage"))
    }

    @Test fun hintShowsTheWordAsTyped() {
        assertEquals("Ramen", Recognition.guess("Ramen Bar Tokyo", emptyMap(), ids)?.word)
        assertEquals("Hähnchendöner", Recognition.guess("Hähnchendöner", emptyMap(), ids)?.word)
        assertEquals("Pizza Hut", Recognition.guess("Pizza Hut Mitte", emptyMap(), ids)?.word)
        assertEquals("Lidl", Recognition.guess("Pizza Lidl", emptyMap(), ids)?.word)
    }

    @Test fun learnedNameFoundInsideLongerText() {
        val learned = mapOf("bella napoli" to "eat")
        val g = Recognition.guess("Bella Napoli Sonntag", learned, ids)!!
        assertEquals("eat", g.categoryId)
        assertTrue(g.learned)
        assertEquals(null, cat("Bella Hair", learned).takeIf { it == "eat" })
    }

    @Test fun moneyInInAllLanguages() {
        val inIds = Defaults.categories.filter { it.isIncome }.map { it.id }.toSet()
        assertEquals("income", Recognition.guessIn("Salario diciembre", emptyMap(), inIds)?.categoryId)
        assertEquals("income", Recognition.guessIn("Wynagrodzenie", emptyMap(), inIds)?.categoryId)
        assertEquals("income", Recognition.guessIn("Maaş", emptyMap(), inIds)?.categoryId)
        assertTrue(Recognition.isRefund("Reembolso Zara"))
        assertTrue(Recognition.isRefund("Remboursement Fnac"))
    }

    @Test fun usualCategoriesFillUp() {
        val d = WalletData.fresh(java.time.LocalDate.of(2026, 12, 19))
        assertEquals(listOf("groc", "eat", "shop"), Cats.usual(d, java.time.LocalDate.of(2026, 12, 19)).map { it.id })
    }

    @Test fun knowsManyMoreWords() {
        assertTrue(Recognition.size.toString(), Recognition.size > 2300)
    }
}
