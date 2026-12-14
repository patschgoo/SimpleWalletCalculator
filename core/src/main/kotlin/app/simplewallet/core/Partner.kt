package app.simplewallet.core

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.LocalDate
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** What this phone last saw of one shared entry: a fingerprint of it and when it last changed (ms). */
data class Stamp(val hash: String, val ver: Long)

/** The partner's spending in a shared-budget category from an account that isn't shared (money back is negative). */
data class PartnerSpend(val date: LocalDate, val categoryId: String, val cents: Cents)

/**
 * Sharing with a partner's phone (14 Dec picks 12a C, 12b B, safety 1C 2A 3A 4A). Kept in the wallet; the secret
 * key is not: the app keeps it in Android Keystore, so a backup file never carries it.
 *
 * Accounts are shared one by one ([Account.shareId]); [cats] are categories whose spending both phones count
 * together in the budget.
 */
data class ShareState(
    /** This phone's id. */
    val me: String,
    /** The paired phone; null while the QR code waits to be scanned (the first packet that opens with the key sets it). */
    val partnerId: String? = null,
    val partnerName: String = "",
    /** The name the partner's phone shows for this one. */
    val myName: String = "",
    /** Shared budget: categories counted together. */
    val cats: Set<String> = emptySet(),
    val stamps: Map<String, Stamp> = emptyMap(),
    /** Entries deleted on either phone (id -> when), so the other phone deletes them too. */
    val gone: Map<String, Long> = emptyMap(),
    val budget: List<PartnerSpend> = emptyList(),
    val budgetAt: Long = 0,
    /** Newest packet time taken in from the partner. */
    val seen: Long = 0,
    val lastSync: Long = 0,
    /** Entries that came in or changed with the last sync. */
    val lastCount: Int = 0
)

object Partner {
    private val rnd = SecureRandom()
    const val MAGIC = "SWS1"
    private const val PAIR = "SWPAIR1"
    private const val AAD = "SimpleWallet share v1"

    /**
     * The 4 pictures both phones show after the QR code is scanned (pick 1C): from the key, so a different key
     * (someone else's code in between) shows different pictures.
     */
    val PICTURES: List<Pair<String, String>> = listOf(
        "🐻" to "Bear", "🍎" to "Apple", "☁️" to "Cloud", "🚲" to "Bike", "🐟" to "Fish", "🌙" to "Moon", "🎸" to "Guitar", "🌵" to "Cactus",
        "🦊" to "Fox", "⚓" to "Anchor", "🍋" to "Lemon", "🚀" to "Rocket", "🐢" to "Turtle", "🔑" to "Key", "🌻" to "Sunflower", "🎈" to "Balloon",
        "🐝" to "Bee", "🍄" to "Mushroom", "⛵" to "Boat", "🦉" to "Owl", "🍒" to "Cherries", "🔔" to "Bell", "🐧" to "Penguin", "🌈" to "Rainbow",
        "🥨" to "Pretzel", "🐘" to "Elephant", "⭐" to "Star", "🍕" to "Pizza", "🦋" to "Butterfly", "🎩" to "Hat", "🐙" to "Octopus", "🌲" to "Tree"
    )

    fun newId(): String = ByteArray(6).also { rnd.nextBytes(it) }.joinToString("") { "%02x".format(it) }
    fun newKey(): ByteArray = ByteArray(32).also { rnd.nextBytes(it) }

    fun pictures(key: ByteArray): List<Int> = MessageDigest.getInstance("SHA-256").digest(key).take(4).map { (it.toInt() and 0xff) % PICTURES.size }

    // ---------- pairing ----------

    /** Starts sharing on this phone; it shows the QR code and waits for the partner's first sync. */
    fun start(d: WalletData, myName: String): WalletData = d.copy(share = ShareState(me = newId(), myName = cleanName(myName)))

    /** What the QR code holds: this phone's id, the key and the name. */
    fun pairText(st: ShareState, key: ByteArray): String =
        listOf(PAIR, st.me, java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(key), st.myName.replace("|", " ")).joinToString("|")

    data class Pairing(val partnerId: String, val key: ByteArray, val name: String)

    fun parsePair(text: String): Pairing? {
        val p = text.trim().split("|")
        if (p.size < 3 || p[0] != PAIR || !Regex("[0-9a-f]{12}").matches(p[1])) return null
        val key = runCatching { java.util.Base64.getUrlDecoder().decode(p[2]) }.getOrNull()?.takeIf { it.size == 32 } ?: return null
        return Pairing(p[1], key, cleanName(p.getOrElse(3) { "" }))
    }

    /** The scanning phone: paired with [p] at once. */
    fun join(d: WalletData, p: Pairing, myName: String): WalletData =
        d.copy(share = ShareState(me = newId(), partnerId = p.partnerId, partnerName = p.name, myName = cleanName(myName)))

    fun cleanName(s: String): String = s.trim().replace(Regex("\\s+"), " ").take(30)

    /**
     * "Remove partner's phone" (pick 4A): sharing ends here; the app also forgets the key. Entries that came from
     * the partner stay as ordinary entries of this phone.
     */
    fun remove(d: WalletData): WalletData = d.copy(
        share = null,
        accounts = d.accounts.map { if (it.shareId != null) it.copy(shareId = null) else it },
        txs = d.txs.map { if (it.sid != null || it.ro) it.copy(sid = null, ro = false) else it }
    )

    fun setAccount(d: WalletData, accountId: String, on: Boolean): WalletData = d.copy(accounts = d.accounts.map {
        if (it.id != accountId) it else if (on) it.copy(shareId = it.shareId ?: newId()) else it.copy(shareId = null)
    })

    fun setCategory(d: WalletData, categoryId: String, on: Boolean): WalletData =
        d.share?.let { st -> d.copy(share = st.copy(cats = if (on) st.cats + categoryId else st.cats - categoryId)) } ?: d

    fun isPartners(d: WalletData, t: Tx): Boolean = t.sid != null && d.share?.let { !t.sid.startsWith(it.me + ":") } == true

    // ---------- what is shared ----------

    fun sidOf(st: ShareState, t: Tx): String = t.sid ?: "${st.me}:${t.id}"

    private fun effect(t: Tx, accountId: String): Cents = Ledger.effectOf(t, accountId)

    /** One entry as it travels (no version), or null when it isn't shared. */
    fun itemOf(d: WalletData, t: Tx, shareOf: Map<String, String>): JSONObject? {
        if (t.kind == TxKind.SAVE || t.kind == TxKind.GOAL) return null
        val a = shareOf[t.accountId]
        val b = t.toAccountId?.let { shareOf[it] }
        if (a == null && b == null) return null
        val full = !t.ro && ((a != null && t.kind in setOf(TxKind.OUT, TxKind.IN, TxKind.BILL)) || (t.kind == TxKind.MOVE && a != null && b != null))
        val o = JSONObject()
        if (full) {
            o.put("k", t.kind.name).put("amt", t.amountCents).put("acct", a)
            if (t.kind == TxKind.MOVE) o.put("to", b)
            val c = t.categoryId
            if (c != null) o.put("cat", c).put("catName", d.categories.firstOrNull { it.id == c }?.name ?: "")
        } else {
            // Anything else that changes a shared account's money arrives as a correction the partner can't change.
            val local = if (a != null) t.accountId else t.toAccountId!!
            val amt = effect(t, local)
            if (amt == 0L) return null
            o.put("k", TxKind.ADJ.name).put("amt", amt).put("acct", a ?: b).put("ro", true)
        }
        o.put("title", t.title).put("date", t.date.toString())
        if (t.memo.isNotBlank()) o.put("memo", t.memo)
        if (t.tags.isNotEmpty()) o.put("tags", JSONArray(t.tags))
        return o
    }

    private fun shareMap(d: WalletData): Map<String, String> = d.accounts.mapNotNull { a -> a.shareId?.let { a.id to it } }.toMap()

    fun items(d: WalletData): Map<String, JSONObject> {
        val st = d.share ?: return emptyMap()
        val m = shareMap(d)
        val out = LinkedHashMap<String, JSONObject>()
        for (t in d.txs) itemOf(d, t, m)?.let { out[sidOf(st, t)] = it }
        return out
    }

    fun hash(o: JSONObject): String =
        MessageDigest.getInstance("SHA-256").digest(o.toString().toByteArray()).take(10).joinToString("") { "%02x".format(it) }

    /** Notes what changed here since the last look: new or changed entries get a new version, deleted ones a tombstone. */
    fun refresh(d: WalletData, now: Long): WalletData {
        val st = d.share ?: return d
        val items = items(d)
        val stamps = HashMap(st.stamps)
        val gone = HashMap(st.gone)
        for ((sid, o) in items) {
            val h = hash(o)
            val s = stamps[sid]
            if (s == null || s.hash != h) stamps[sid] = Stamp(h, maxOf(now, (s?.ver ?: 0) + 1, (gone[sid] ?: 0) + 1))
            gone.remove(sid)
        }
        val here = d.txs.map { sidOf(st, it) }.toSet()
        for (sid in st.stamps.keys - items.keys) {
            stamps.remove(sid)
            // Deleted here: the partner deletes it too. Only no longer shared (account switched off): just forgotten.
            if (sid !in here) gone[sid] = maxOf(now, (st.stamps[sid]?.ver ?: 0) + 1)
        }
        val old = now - 400L * 24 * 3600 * 1000
        gone.entries.removeIf { it.value < old }
        return d.copy(share = st.copy(stamps = stamps, gone = gone))
    }

    // ---------- packets ----------

    /** Everything to send, after noting local changes: returns the wallet with new stamps and the packet text. */
    fun packet(d: WalletData, now: Long, today: LocalDate): Pair<WalletData, String> {
        val d1 = refresh(d, now)
        val st = d1.share ?: return d1 to ""
        val items = items(d1)
        val m = shareMap(d1)
        val o = JSONObject().put("v", 1).put("from", st.me).putOpt("to", st.partnerId).put("name", st.myName).put("time", now)
        o.put("accounts", JSONArray(d1.accounts.filter { it.shareId != null }.map { a ->
            JSONObject().put("sid", a.shareId).put("name", a.name).put("kind", a.kind.name).put("savings", a.savings.name).put("opening", a.openingCents).putOpt("cur", a.currency)
        }))
        o.put("items", JSONArray(items.map { (sid, it) -> JSONObject(it.toString()).put("sid", sid).put("ver", st.stamps[sid]?.ver ?: now) }))
        o.put("gone", JSONObject().also { g -> st.gone.forEach { (k, v) -> g.put(k, v) } })
        // Shared budget: spending in those categories from accounts that aren't shared (shared ones travel as entries).
        val from = today.minusDays(400)
        o.put("budget", JSONArray(d1.txs.filter { t ->
            t.accountId !in m && !t.date.isAfter(today) && !t.date.isBefore(from) && (t.categoryId ?: "other") in st.cats &&
                (t.kind == TxKind.OUT || (t.kind == TxKind.IN && MoneyIn.isBack(d1, t.categoryId)))
        }.map { t ->
            val c = t.categoryId ?: "other"
            JSONObject().put("date", t.date.toString()).put("cat", c).put("catName", d1.categories.firstOrNull { it.id == c }?.name ?: "")
                .put("amt", if (t.kind == TxKind.OUT) t.amountCents else -t.amountCents)
        }))
        o.put("cats", JSONArray(st.cats.toList()))
        return d1 to o.toString()
    }

    data class Result(val data: WalletData, val changed: Int, val error: String? = null)

    /** Takes in the partner's packet: the newer version of each entry wins, deletions too. */
    fun apply(d: WalletData, text: String, now: Long): Result {
        val st0 = d.share ?: return Result(d, 0, "not paired")
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return Result(d, 0, "unreadable")
        if (o.optInt("v") != 1) return Result(d, 0, "newer app")
        val from = o.optString("from")
        if (from == st0.me) return Result(d, 0, null)
        if (st0.partnerId != null && from != st0.partnerId) return Result(d, 0, "another phone")
        val to = if (o.has("to") && !o.isNull("to")) o.getString("to") else null
        if (to != null && to != st0.me) return Result(d, 0, "another phone")
        val time = o.optLong("time")

        var w = refresh(d, now)
        // Shared accounts: matched by their shared id; new ones are added here.
        val map = HashMap<String, String>()
        o.optJSONArray("accounts")?.let { arr ->
            for (i in 0 until arr.length()) {
                val a = arr.getJSONObject(i)
                val sid = a.optString("sid").takeIf { it.isNotEmpty() } ?: continue
                val local = w.accounts.firstOrNull { it.shareId == sid }
                if (local != null) { map[sid] = local.id; continue }
                val id = "a${w.nextId}"
                val kind = runCatching { AccountKind.valueOf(a.optString("kind")) }.getOrDefault(AccountKind.BANK)
                val savings = runCatching { SavingsMode.valueOf(a.optString("savings")) }.getOrDefault(SavingsMode.PART)
                val cur = if (a.has("cur") && !a.isNull("cur")) a.getString("cur").takeIf { Currency.known(it) && it != w.settings.currency } else null
                w = w.copy(nextId = w.nextId + 1, accounts = w.accounts + Account(id, a.optString("name").ifBlank { "Shared" }, kind, savings, openingCents = a.optLong("opening"), currency = cur, shareId = sid))
                map[sid] = id
            }
        }
        val shareOf = shareMap(w)
        var st = w.share!!
        val stamps = HashMap(st.stamps)
        val gone = HashMap(st.gone)
        var changed = 0

        fun findLocal(sid: String): Tx? =
            if (sid.startsWith(st.me + ":")) sid.substringAfter(':').toLongOrNull()?.let { id -> w.txs.firstOrNull { it.id == id && it.sid == null } }
            else w.txs.firstOrNull { it.sid == sid }

        fun catFor(item: JSONObject, kind: TxKind): String? {
            val c = item.optString("cat").takeIf { it.isNotEmpty() }
            val name = item.optString("catName")
            val cats = w.categories
            if (c != null && cats.any { it.id == c }) return c
            cats.firstOrNull { name.isNotBlank() && it.name.equals(name, true) }?.let { return it.id }
            return when (kind) { TxKind.OUT, TxKind.BILL -> "other"; else -> null }
        }

        o.optJSONArray("items")?.let { arr ->
            for (i in 0 until arr.length()) {
                val it = arr.getJSONObject(i)
                val sid = it.optString("sid").takeIf { s -> s.contains(':') } ?: continue
                val ver = it.optLong("ver")
                val localVer = maxOf(stamps[sid]?.ver ?: -1, gone[sid] ?: -1)
                if (ver <= localVer) continue
                val kind = runCatching { TxKind.valueOf(it.optString("k")) }.getOrNull() ?: continue
                if (kind !in setOf(TxKind.OUT, TxKind.IN, TxKind.BILL, TxKind.MOVE, TxKind.ADJ)) continue
                val acct = map[it.optString("acct")] ?: w.accounts.firstOrNull { a -> a.shareId == it.optString("acct") }?.id ?: continue
                val toAcct = if (kind == TxKind.MOVE) (map[it.optString("to")] ?: continue) else null
                val date = runCatching { LocalDate.parse(it.optString("date")) }.getOrNull() ?: continue
                val amt = it.optLong("amt")
                if (kind != TxKind.ADJ && amt <= 0) continue
                val tags = it.optJSONArray("tags")?.let { a -> (0 until a.length()).map { j -> a.optString(j) }.filter { s -> s.isNotBlank() } } ?: emptyList()
                val old = findLocal(sid)
                val own = sid.startsWith(st.me + ":")
                val base = old ?: Tx(0, kind, amt, "", acct, date)
                val tx = base.copy(
                    kind = kind, amountCents = amt, title = it.optString("title"), accountId = acct, toAccountId = toAcct, date = date,
                    categoryId = catFor(it, kind), memo = it.optString("memo"), tags = tags, ro = it.optBoolean("ro", false),
                    sid = if (own) null else sid,
                    fx = old?.fx?.takeIf { old.amountCents == amt && old.accountId == acct }, toFx = null,
                    bills = old?.bills?.takeIf { old.amountCents == amt && old.accountId == acct }
                )
                val saved: Tx
                if (old != null) { w = Ops.updateTx(w, tx); saved = w.txs.first { t -> t.id == tx.id } }
                else { val (w2, t2) = Ops.addTx(w, tx); w = w2; saved = t2 }
                itemOf(w, saved, shareOf)?.let { o2 -> stamps[sid] = Stamp(hash(o2), ver) }
                gone.remove(sid)
                changed++
            }
        }
        o.optJSONObject("gone")?.let { g ->
            for (sid in g.keys()) {
                val time2 = g.optLong(sid)
                if (time2 <= (stamps[sid]?.ver ?: -1)) continue
                findLocal(sid)?.let { t -> w = Ops.deleteTx(w, t.id); changed++ }
                stamps.remove(sid)
                gone[sid] = maxOf(gone[sid] ?: 0, time2)
            }
        }
        var budget = st.budget
        var budgetAt = st.budgetAt
        if (time > st.budgetAt) {
            budget = o.optJSONArray("budget")?.let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    val b = arr.getJSONObject(i)
                    val date = runCatching { LocalDate.parse(b.optString("date")) }.getOrNull() ?: return@mapNotNull null
                    val c = catFor(b, TxKind.OUT) ?: return@mapNotNull null
                    PartnerSpend(date, c, b.optLong("amt"))
                }
            } ?: emptyList()
            budgetAt = time
        }
        st = w.share!!.copy(
            partnerId = from, partnerName = cleanName(o.optString("name")).ifBlank { st.partnerName },
            stamps = stamps, gone = gone, budget = budget, budgetAt = budgetAt,
            seen = maxOf(st.seen, time), lastSync = now, lastCount = changed
        )
        return Result(w.copy(share = st), changed)
    }

    // ---------- the lock ----------

    /** Encrypts and signs a packet with the shared key (AES-GCM): without the key it can't be read or changed. */
    fun seal(key: ByteArray, text: String): ByteArray {
        val nonce = ByteArray(12).also { rnd.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        c.updateAAD(AAD.toByteArray())
        return MAGIC.toByteArray() + nonce + c.doFinal(text.toByteArray())
    }

    /** The packet's text, or null when it isn't from a phone with this key (or was changed on the way). */
    fun open(key: ByteArray, bytes: ByteArray): String? {
        val m = MAGIC.toByteArray()
        if (bytes.size < m.size + 12 + 16 || !bytes.copyOfRange(0, m.size).contentEquals(m)) return null
        return runCatching {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, bytes, m.size, 12))
            c.updateAAD(AAD.toByteArray())
            String(c.doFinal(bytes, m.size + 12, bytes.size - m.size - 12))
        }.getOrNull()
    }
}

/** [ShareState] in wallet.json. */
object ShareJson {
    fun write(s: ShareState): JSONObject = JSONObject().put("me", s.me).putOpt("partner", s.partnerId).put("partnerName", s.partnerName).put("myName", s.myName)
        .put("cats", JSONArray(s.cats.toList()))
        .put("stamps", JSONObject().also { o -> s.stamps.forEach { (k, v) -> o.put(k, JSONArray().put(v.hash).put(v.ver)) } })
        .put("gone", JSONObject().also { o -> s.gone.forEach { (k, v) -> o.put(k, v) } })
        .put("budget", JSONArray(s.budget.map { JSONArray().put(it.date.toString()).put(it.categoryId).put(it.cents) }))
        .put("budgetAt", s.budgetAt).put("seen", s.seen).put("lastSync", s.lastSync).put("lastCount", s.lastCount)

    fun read(o: JSONObject): ShareState {
        val me = o.getString("me")
        require(me.isNotBlank())
        val stamps = HashMap<String, Stamp>()
        o.optJSONObject("stamps")?.let { m -> m.keys().forEach { k -> m.optJSONArray(k)?.let { a -> stamps[k] = Stamp(a.optString(0), a.optLong(1)) } } }
        val gone = HashMap<String, Long>()
        o.optJSONObject("gone")?.let { m -> m.keys().forEach { k -> gone[k] = m.optLong(k) } }
        val budget = o.optJSONArray("budget")?.let { a ->
            (0 until a.length()).mapNotNull { i -> a.optJSONArray(i)?.let { b -> runCatching { PartnerSpend(LocalDate.parse(b.getString(0)), b.getString(1), b.getLong(2)) }.getOrNull() } }
        } ?: emptyList()
        return ShareState(
            me = me, partnerId = if (o.has("partner") && !o.isNull("partner")) o.getString("partner") else null,
            partnerName = o.optString("partnerName"), myName = o.optString("myName"),
            cats = o.optJSONArray("cats")?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() } ?: emptySet(),
            stamps = stamps, gone = gone, budget = budget, budgetAt = o.optLong("budgetAt"), seen = o.optLong("seen"),
            lastSync = o.optLong("lastSync"), lastCount = o.optInt("lastCount")
        )
    }
}
