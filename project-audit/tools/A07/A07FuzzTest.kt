package app.simplewallet.core

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/** A07: does untrusted input (bank CSV, partner packet content, pairing text) throw instead of being refused? */
class A07FuzzTest {
    private val today = LocalDate.of(2026, 12, 14)
    private val r = Random(42)
    private val alphabet = ";,\"\n\r\t0123456789.-+€EURabcDatumBetragVerwendungszweck  äöü=\\"

    private fun junk(n: Int) = (1..n).map { alphabet[r.nextInt(alphabet.length)] }.joinToString("")

    @Test fun bankCsvFuzz() {
        val crashes = HashMap<String, Int>()
        val header = "Buchungstag;Wertstellung;Verwendungszweck;Betrag;Währung\n"
        repeat(20000) {
            val t = if (r.nextBoolean()) header + junk(r.nextInt(400)) else junk(r.nextInt(400))
            try { BankCsv.parse(t) } catch (e: Throwable) { crashes.merge(e.javaClass.simpleName + ": " + (e.message ?: "").take(80), 1, Int::plus) }
        }
        println("BankCsv.parse crashes: $crashes")
    }

    @Test fun pairTextFuzz() {
        val crashes = HashMap<String, Int>()
        repeat(20000) {
            val t = "SWPAIR1|" + junk(12) + "|" + junk(r.nextInt(60)) + "|" + junk(r.nextInt(40))
            try { Partner.parsePair(t) } catch (e: Throwable) { crashes.merge(e.javaClass.simpleName, 1, Int::plus) }
        }
        println("parsePair crashes: $crashes")
    }

    /** Packet fields of the wrong type (as a newer/buggy partner app might send) after the key check passed. */
    @Test fun packetShapeFuzz() {
        val key = Partner.newKey()
        var paul = Partner.setAccount(Partner.start(WalletData.fresh(today), "Paul"), "k1", true)
        paul = Ops.addTx(paul, Tx(0, TxKind.OUT, 3420, "Rewe", "k1", today, "groc")).first
        val anna = Partner.join(WalletData.fresh(today), Partner.parsePair(Partner.pairText(paul.share!!, key))!!, "Anna")
        val (_, pkt) = Partner.packet(paul, 5_000_000L, today)
        val values = listOf<Any>(JSONObject.NULL, "x", 1, -1, Long.MAX_VALUE, JSONArray(), JSONObject(), true, "2026-13-45", "k1")
        val crashes = HashMap<String, Int>()
        fun mutate(o: JSONObject) {
            val keys = o.keys().asSequence().toList()
            if (keys.isEmpty()) return
            val k = keys[r.nextInt(keys.size)]
            val v = o.get(k)
            when {
                v is JSONObject && r.nextBoolean() -> mutate(v)
                v is JSONArray && v.length() > 0 && r.nextBoolean() -> (v.opt(r.nextInt(v.length())) as? JSONObject)?.let { mutate(it) } ?: o.put(k, values[r.nextInt(values.size)])
                else -> o.put(k, values[r.nextInt(values.size)])
            }
        }
        repeat(5000) {
            val o = JSONObject(pkt)
            repeat(1 + r.nextInt(3)) { mutate(o) }
            try { Partner.apply(anna, o.toString(), 6_000_000L) } catch (e: Throwable) { crashes.merge(e.javaClass.simpleName + ": " + (e.message ?: "").take(90), 1, Int::plus) }
        }
        println("Partner.apply crashes on malformed (but authentic) packets: $crashes")
    }
}
