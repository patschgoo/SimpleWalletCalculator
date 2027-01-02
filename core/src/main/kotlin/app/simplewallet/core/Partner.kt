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
    val lastCount: Int = 0,
    /** Accounts this phone stopped sharing (shared id -> when), so the partner drops its copy (audit 4 pick 1A). */
    val left: Map<String, Long> = emptyMap(),
    /** What the partner holds back in each shared account (shared id -> set aside + goal money on their phone; pick 7A). */
    val held: Map<String, Long> = emptyMap(),
    /** After a restore: nothing is sent as new or deleted until the partner's packet was taken in (pick 3A). */
    val paused: Boolean = false,
    /** The partner of the sharing this one continues (re-pairing, pick 2A); a first packet from another phone starts fresh. */
    val prev: String? = null,
    /**
     * Shared entries a restored copy doesn't have (a backup without history bakes them into the balances): they are
     * never sent as deleted and not taken in again unless the partner changes them (audit DATA-001).
     */
    val quiet: Set<String> = emptySet(),
    /** Shared goals (pick 6B): versions of their name, target, date and colour, and the ones deleted or unshared. */
    val goalStamps: Map<String, Stamp> = emptyMap(),
    val goalsGone: Map<String, Long> = emptyMap(),
    /** What the last sync brought (19 Dec pick 8A): entries new here, entries changed, and how many were deleted. */
    val lastNew: List<Long> = emptyList(),
    val lastChanged: List<Long> = emptyList(),
    val lastGone: Int = 0,
    /** Payments the partner's phone still expects in shared accounts (25 Dec pick 46A), as of the last sync. */
    val ahead: List<PartnerAhead> = emptyList()
)

/** One payment ahead in the shared account [accountSid], planned or recurring on the partner's phone; only seen here. */
data class PartnerAhead(val accountSid: String, val name: String, val date: LocalDate, val cents: Cents, val income: Boolean)

object Partner {
    private val rnd = SecureRandom()
    const val MAGIC = "SWS1"
    /** [Result.error] when the partner's main currency is another one; its code follows. */
    const val OTHER_MAIN = "other main:"
    private const val DAY = 24L * 3600 * 1000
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

    /**
     * Starts sharing on this phone; it shows the QR code and waits for the partner's first sync. A sharing removed
     * before is continued (same phone id, versions and shared accounts), so pairing again duplicates nothing.
     */
    fun start(d: WalletData, myName: String): WalletData {
        val past = d.pastShare
        val st = if (past == null) ShareState(me = newId(), myName = cleanName(myName))
        else ShareState(me = past.me, myName = cleanName(myName), partnerName = past.partnerName, cats = past.cats, stamps = past.stamps, gone = past.gone, prev = past.partnerId)
        return d.copy(share = st, pastShare = null)
    }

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

    /**
     * The scanning phone: paired with [p] at once. Pairing again with the same phone continues the old sharing
     * (pick 2A: the joint account is reconnected, not copied); another phone starts fresh.
     */
    fun join(d: WalletData, p: Pairing, myName: String): WalletData {
        val past = d.pastShare
        if (past != null && past.partnerId == p.partnerId)
            return d.copy(pastShare = null, share = ShareState(me = past.me, partnerId = p.partnerId, partnerName = p.name.ifBlank { past.partnerName },
                myName = cleanName(myName), cats = past.cats, stamps = past.stamps, gone = past.gone, prev = past.partnerId))
        return forget(d).copy(share = ShareState(me = past?.me ?: newId(), partnerId = p.partnerId, partnerName = p.name, myName = cleanName(myName)))
    }

    /** Accounts that will be shared again when pairing continues an old sharing. */
    fun reconnectable(d: WalletData): List<Account> = d.accounts.filter { it.shareId != null && !it.archived }

    /** Drops every trace of an earlier sharing: accounts and entries become plain ones of this phone. */
    private fun forget(d: WalletData): WalletData = d.copy(
        pastShare = null,
        accounts = d.accounts.map { if (it.shareId != null || it.fromPartner) it.copy(shareId = null, fromPartner = false) else it },
        txs = d.txs.map { if (it.sid != null || it.ro) it.copy(sid = null, ro = false) else it },
        goals = d.goals.map { if (it.sid != null) it.copy(sid = null, partnerCents = 0) else it }
    )

    fun cleanName(s: String): String = s.trim().replace(Regex("\\s+"), " ").take(30)

    /**
     * "Remove partner's phone" (pick 4A): sharing ends here; the app also forgets the key. Entries that came from
     * the partner stay as ordinary entries of this phone.
     */
    fun remove(d: WalletData): WalletData {
        val st = d.share ?: return d
        // The ids stay (as [WalletData.pastShare]), so pairing again with the same partner reconnects instead of copying.
        return d.copy(
            share = null,
            pastShare = st.copy(partnerId = st.partnerId ?: st.prev, paused = false, left = emptyMap(), held = emptyMap(), budget = emptyList(), ahead = emptyList()),
            txs = d.txs.map { if (it.ro) it.copy(ro = false) else it },
            // Shared goals stay as this phone's own; only the partner's part is no longer known.
            goals = d.goals.map { if (it.partnerCents != 0L) it.copy(partnerCents = 0) else it }
        )
    }

    /**
     * Shares an account or stops sharing it. Stopping (pick 1A) tells the partner's phone to drop its copy; the
     * entries here stay as they are and are no longer sent.
     */
    fun setAccount(d: WalletData, accountId: String, on: Boolean): WalletData {
        val a = d.accounts.firstOrNull { it.id == accountId } ?: return d
        val st = d.share
        if (on) {
            val sid = a.shareId ?: newId()
            return d.copy(accounts = d.accounts.map { if (it.id == accountId) it.copy(shareId = sid) else it },
                share = st?.copy(left = st.left - sid))
        }
        val sid = a.shareId ?: return d
        val d1 = d.copy(accounts = d.accounts.map { if (it.id == accountId) it.copy(shareId = null) else it })
        if (st == null) return d1
        // Its entries are forgotten here (no deletion is sent); the partner drops the account as a whole.
        val before = items(d).keys
        val after = items(d1).keys
        val dropped = before - after
        return d1.copy(share = st.copy(left = st.left + (sid to System.currentTimeMillis()), stamps = st.stamps - dropped))
    }

    fun setCategory(d: WalletData, categoryId: String, on: Boolean): WalletData =
        d.share?.let { st -> d.copy(share = st.copy(cats = if (on) st.cats + categoryId else st.cats - categoryId)) } ?: d

    /**
     * After a backup or safety copy was put back while paired (pick 3A): sharing pauses until the partner's packet
     * was taken in, so nothing missing from the copy is deleted on the partner's phone, and new entries get ids the
     * partner has never seen (audit DATA-001, DATA-002).
     */
    fun afterRestore(d: WalletData): WalletData {
        val st = d.share ?: return d
        val own = (st.stamps.keys + st.gone.keys).filter { it.startsWith(st.me + ":") }.mapNotNull { it.substringAfter(':').toLongOrNull() }.maxOrNull() ?: 0
        val quiet = st.quiet + (st.stamps.keys - items(d).keys)
        return d.copy(share = st.copy(paused = true, quiet = quiet), nextId = maxOf(d.nextId, own + 1000))
    }

    /** What the partner holds back in this (shared) account on their phone: set aside + goal money (pick 7A). */
    fun heldByPartner(d: WalletData, a: Account): Cents = a.shareId?.let { d.share?.held?.get(it) } ?: 0

    /** How far ahead payments travel. */
    private const val AHEAD_DAYS = 62L

    /** What this phone still expects in its shared accounts: recurring and planned payments and income, no moves. */
    fun aheadHere(l: Ledger, today: LocalDate): List<PartnerAhead> {
        val sids = shareMap(l.data)
        if (sids.isEmpty()) return emptyList()
        val until = today.plusDays(AHEAD_DAYS)
        val out = ArrayList<PartnerAhead>()
        for (r in l.data.recurring) {
            val sid = sids[r.accountId] ?: continue
            if (r.isMove) continue
            for (day in Life.dates(r).takeWhile { !it.isAfter(until) }.take(70)) out += PartnerAhead(sid, r.name, maxOf(day, today), l.mainAmount(Life.on(r, day)), r.income)
        }
        for (p in l.openPlanned) {
            val sid = sids[p.accountId] ?: continue
            if (p.date == null || p.date.isAfter(until) || p.kind == TxKind.MOVE) continue
            out += PartnerAhead(sid, p.name, maxOf(p.date, today), p.amountCents, false)
        }
        return out.sortedWith(compareBy({ it.date }, { it.name.lowercase() })).take(200)
    }

    /** The partner's payments ahead in accounts still shared, from today on, with the account here. */
    fun ahead(d: WalletData, today: LocalDate): List<Pair<PartnerAhead, Account>> = d.share?.ahead.orEmpty().filter { !it.date.isBefore(today) }
        .mapNotNull { a -> d.accounts.firstOrNull { it.shareId == a.accountSid }?.let { a to it } }

    fun isPartners(d: WalletData, t: Tx): Boolean = t.sid != null && d.share?.let { !t.sid.startsWith(it.me + ":") } == true

    // ---------- what is shared ----------

    fun sidOf(st: ShareState, t: Tx): String = t.sid ?: "${st.me}:${t.id}"

    private fun effect(t: Tx, accountId: String): Cents = Ledger.effectOf(t, accountId)

    /** One entry as it travels (no version), or null when it isn't shared. */
    fun itemOf(d: WalletData, t: Tx, shareOf: Map<String, String>): JSONObject? {
        if (t.kind == TxKind.SAVE || t.kind == TxKind.GOAL || t.sourceId == Ops.BEFORE) return null
        val a = shareOf[t.accountId]
        val b = t.toAccountId?.let { shareOf[it] }
        if (a == null && b == null) return null
        val full = !t.ro && ((a != null && t.kind in setOf(TxKind.OUT, TxKind.IN, TxKind.BILL)) || (t.kind == TxKind.MOVE && a != null && b != null))
        val o = JSONObject()
        if (full) {
            o.put("k", t.kind.name).put("amt", t.amountCents).put("acct", a)
            // An account kept in another currency: its own amount travels too, so both copies agree (audit DATA-012).
            val cur = d.accounts.firstOrNull { it.id == t.accountId }?.currency?.takeIf { it != d.settings.currency }
            if (cur != null && t.fx?.code == cur && t.kind != TxKind.MOVE) o.put("native", t.fx.cents).put("cur", cur)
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
        // Paid for several people: both phones count the same part as spending.
        if (full && t.kind == TxKind.OUT && t.shares.isNotEmpty()) o.put("shares", JSONArray(t.shares.map { JSONObject().put("name", it.name).put("amt", it.amountCents) }))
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
        if (st.paused) return d
        val items = items(d)
        val stamps = HashMap(st.stamps)
        val gone = HashMap(st.gone)
        for ((sid, o) in items) {
            val h = hash(o)
            val s = stamps[sid]
            if (s == null || s.hash != h) stamps[sid] = Stamp(h, maxOf(now, (s?.ver ?: 0) + 1, (gone[sid] ?: 0) + 1))
            gone.remove(sid)
        }
        for (sid in st.stamps.keys - items.keys) {
            if (sid in st.quiet) continue
            stamps.remove(sid)
            // Deleted here, or moved out of the shared accounts: the partner deletes its copy too (else the next
            // sync would move it back). An account switched off drops its stamps in [setAccount] and isn't seen here.
            gone[sid] = maxOf(now, (st.stamps[sid]?.ver ?: 0) + 1)
        }
        val old = now - 400L * 24 * 3600 * 1000
        gone.entries.removeIf { it.value < old }
        return refreshGoals(d.copy(share = st.copy(stamps = stamps, gone = gone, quiet = st.quiet.filter { it in stamps && it !in items }.toSet())), now)
    }

    // ---------- shared goals (audit 4 pick 6B) ----------

    /** What both phones keep the same of a shared goal; the money each put in stays on its own phone. */
    fun goalMeta(g: Goal): JSONObject = JSONObject().put("name", g.name).put("target", g.targetCents).putOpt("by", g.by?.toString())
        .put("color", g.color).put("monthly", g.monthly).put("done", g.done)

    /** A goal can be "with Anna" while paired, if it holds its own money (not a savings account's balance). */
    fun canShareGoal(d: WalletData, g: Goal): Boolean = d.share != null && Goals.holdsMoney(g)

    /** Marks a goal as shared or only this phone's; unsharing tells the partner's phone to drop its copy. */
    fun setGoalShared(d: WalletData, goalId: String, on: Boolean): WalletData =
        d.copy(goals = d.goals.map { g ->
            if (g.id != goalId) g
            else if (on) (if (canShareGoal(d, g)) g.copy(sid = g.sid ?: newId()) else g)
            else g.copy(sid = null, partnerCents = 0)
        })

    private fun refreshGoals(d: WalletData, now: Long): WalletData {
        val st = d.share ?: return d
        if (st.paused) return d
        val mine = d.goals.filter { it.sid != null }.associateBy { it.sid!! }
        val stamps = HashMap(st.goalStamps)
        val gone = HashMap(st.goalsGone)
        for ((sid, g) in mine) {
            val h = hash(goalMeta(g))
            val s = stamps[sid]
            if (s == null || s.hash != h) stamps[sid] = Stamp(h, maxOf(now, (s?.ver ?: 0) + 1, (gone[sid] ?: 0) + 1))
            gone.remove(sid)
        }
        for (sid in st.goalStamps.keys - mine.keys) {
            stamps.remove(sid)
            gone[sid] = maxOf(now, (st.goalStamps[sid]?.ver ?: 0) + 1)
        }
        val old = now - 400L * 24 * 3600 * 1000
        gone.entries.removeIf { it.value < old }
        return d.copy(share = st.copy(goalStamps = stamps, goalsGone = gone))
    }

    /** The partner's shared goals: new ones appear here, newer names/targets win, their part is noted, gone ones go. */
    private fun applyGoals(d: WalletData, o: JSONObject, now: Long): Pair<WalletData, Int> {
        var w = d
        var changed = 0
        val st = w.share ?: return w to 0
        val stamps = HashMap(st.goalStamps)
        val gone = HashMap(st.goalsGone)
        o.optJSONObject("goalsGone")?.let { g ->
            for (sid in g.keys()) {
                val t = minOf(g.optLong(sid), now)
                if (t < (stamps[sid]?.ver ?: 0)) continue
                w.goals.firstOrNull { it.sid == sid }?.let { local -> w = Goals.delete(w, local.id); changed++ }
                stamps.remove(sid)
                gone[sid] = maxOf(gone[sid] ?: 0, t)
            }
        }
        val arr = o.optJSONArray("goals")
        if (arr != null) for (i in 0 until arr.length()) {
            val g = arr.optJSONObject(i) ?: continue
            val sid = g.optString("sid").takeIf { it.isNotBlank() } ?: continue
            val ver = minOf(g.optLong("ver"), now)
            if ((gone[sid] ?: -1) >= ver) continue
            val local = w.goals.firstOrNull { it.sid == sid }
            val newer = local == null || ver > (stamps[sid]?.ver ?: 0)
            var ng = local ?: Goal("g${w.nextId}", "", 0, sid = sid).also { w = w.copy(nextId = w.nextId + 1) }
            if (newer) ng = ng.copy(
                name = g.optString("name").trim().take(60).ifBlank { ng.name.ifBlank { "Goal" } },
                targetCents = g.optLong("target").coerceAtLeast(0),
                by = g.optString("by").takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                color = g.optLong("color", ng.color), monthly = g.optBoolean("monthly"), done = g.optBoolean("done")
            )
            ng = ng.copy(partnerCents = g.optLong("have").coerceAtLeast(0))
            if (local == null) { w = w.copy(goals = w.goals + ng); changed++ }
            else if (ng != local) { w = if (ng.monthly != local.monthly) Goals.update(w, ng) else w.copy(goals = w.goals.map { if (it.id == local.id) ng else it }); if (newer) changed++ }
            if (newer) stamps[sid] = Stamp(hash(goalMeta(ng)), ver)
        }
        return w.copy(share = w.share!!.copy(goalStamps = stamps, goalsGone = gone)) to changed
    }

    // ---------- packets ----------

    /** Everything to send, after noting local changes: returns the wallet with new stamps and the packet text. */
    fun packet(d: WalletData, now: Long, today: LocalDate): Pair<WalletData, String> {
        val d1 = refresh(d, now)
        val st = d1.share ?: return d1 to ""
        val items = items(d1)
        val m = shareMap(d1)
        val o = JSONObject().put("v", 1).put("from", st.me).putOpt("to", st.partnerId).put("name", st.myName).put("time", now).put("main", d1.settings.currency)
        val l = Ledger(d1, today)
        o.put("accounts", JSONArray(d1.accounts.filter { it.shareId != null }.map { a ->
            // What this phone holds back in it (set aside + goal money), so the partner doesn't see it as free (pick 7A).
            val held = if (a.savings == SavingsMode.WHOLE) 0L else l.savingsOf(a.id)
            JSONObject().put("sid", a.shareId).put("name", a.name).put("kind", a.kind.name).put("savings", a.savings.name).put("opening", a.openingCents).putOpt("cur", a.currency)
                .put("held", held)
        }))
        // While paused after a restore nothing counts as newer than what the partner has.
        o.put("items", JSONArray(items.map { (sid, it) -> JSONObject(it.toString()).put("sid", sid).put("ver", st.stamps[sid]?.ver ?: if (st.paused) 0 else now) }))
        o.put("left", JSONObject().also { g -> st.left.forEach { (k, v) -> g.put(k, v) } })
        o.put("gone", JSONObject().also { g -> st.gone.forEach { (k, v) -> g.put(k, v) } })
        // Shared budget: spending in those categories from accounts that aren't shared (shared ones travel as entries).
        val from = today.minusDays(400)
        o.put("budget", JSONArray(d1.txs.filter { t ->
            t.accountId !in m && !l.outside(t) && !t.date.isAfter(today) && !t.date.isBefore(from) && (t.categoryId ?: "other") in st.cats &&
                (t.kind == TxKind.OUT || (t.kind == TxKind.IN && MoneyIn.isBack(d1, t.categoryId)))
        }.map { t ->
            val c = t.categoryId ?: "other"
            JSONObject().put("date", t.date.toString()).put("cat", c).put("catName", d1.categories.firstOrNull { it.id == c }?.name ?: "")
                .put("amt", if (t.kind == TxKind.OUT) t.myCents else -t.amountCents)
        }))
        o.put("cats", JSONArray(st.cats.toList()))
        o.put("ahead", JSONArray(aheadHere(l, today).map { JSONObject().put("acct", it.accountSid).put("name", it.name).put("date", it.date.toString()).put("amt", it.cents).put("in", it.income) }))
        // Shared goals (pick 6B): each phone sends what it put in; names and targets travel with their version.
        o.put("goals", JSONArray(d1.goals.filter { it.sid != null }.map { g ->
            goalMeta(g).put("sid", g.sid).put("ver", st.goalStamps[g.sid]?.ver ?: if (st.paused) 0 else now).put("have", Goals.ownProgress(l, g))
        }))
        o.put("goalsGone", JSONObject().also { g -> st.goalsGone.forEach { (k, v) -> g.put(k, v) } })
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
        // Amounts travel in the main currency: euros must never be taken in as dollars (25 Dec repair).
        val main = o.optString("main")
        if (main.isNotEmpty() && main != d.settings.currency) return Result(d, 0, OTHER_MAIN + main)
        // A phone whose clock runs ahead must not freeze anything here (audit SEC-006).
        val time = minOf(o.optLong("time"), now)

        var w = refresh(d, now)
        // A first packet from another phone than the one an old sharing was with: that old sharing's versions don't apply.
        if (st0.partnerId == null && st0.prev != null && from != st0.prev) w = w.copy(share = w.share!!.copy(stamps = emptyMap(), gone = emptyMap(), prev = null))
        // Accounts the partner stopped sharing (pick 1A): a copy made here goes, with its entries, unless this phone
        // added entries of its own to it; an account of this phone just stops being shared and keeps everything.
        val leftNow = HashMap<String, Long>()
        o.optJSONObject("left")?.let { g ->
            for (sid in g.keys()) {
                leftNow[sid] = g.optLong(sid)
                val a = w.accounts.firstOrNull { it.shareId == sid } ?: continue
                val st1 = w.share!!
                val inIt = w.txs.filter { it.accountId == a.id || it.toAccountId == a.id }
                val partners = inIt.filter { it.sid != null && !it.sid.startsWith(st1.me + ":") }
                val dropStamps = inIt.map { sidOf(st1, it) }.toSet()
                val used = w.recurring.any { a.id in listOf(it.accountId, it.saveTo, it.moveTo, it.depotId) && !Life.isOver(it) } || w.planned.any { !it.done && (it.accountId == a.id || it.draft?.toAccountId == a.id) } ||
                    w.owed.any { !it.done && it.accountId == a.id } || w.goals.any { it.accountId == a.id } || w.accounts.any { it.payFromId == a.id } || w.settings.defaultAccountId == a.id
                // Something of this phone still uses it: it stays as a plain account, so nothing points to an account that is gone.
                if (a.fromPartner && inIt.size == partners.size && !used) {
                    var w2 = w
                    for (t in partners) w2 = Ops.deleteTx(w2, t.id)
                    w = w2.copy(accounts = w2.accounts.filter { it.id != a.id })
                } else {
                    w = w.copy(accounts = w.accounts.map { if (it.id == a.id) it.copy(shareId = null, fromPartner = false) else it },
                        txs = w.txs.map { if (it in partners) it.copy(sid = null, ro = false) else it })
                }
                w = w.copy(share = w.share!!.copy(stamps = w.share!!.stamps - dropStamps, held = w.share!!.held - sid))
            }
        }
        val heldNow = HashMap(w.share!!.held)
        // Shared accounts: matched by their shared id; new ones are added here.
        val map = HashMap<String, String>()
        o.optJSONArray("accounts")?.let { arr ->
            for (i in 0 until arr.length()) {
                val a = arr.getJSONObject(i)
                val sid = a.optString("sid").takeIf { it.isNotEmpty() } ?: continue
                // One this phone stopped sharing is never made again from the partner's copy (audit SEC-001).
                if (sid in w.share!!.left || sid in leftNow) continue
                heldNow[sid] = a.optLong("held").coerceAtLeast(0)
                val local = w.accounts.firstOrNull { it.shareId == sid }
                if (local != null) { map[sid] = local.id; continue }
                val id = "a${w.nextId}"
                val kind = runCatching { AccountKind.valueOf(a.optString("kind")) }.getOrDefault(AccountKind.BANK)
                val savings = runCatching { SavingsMode.valueOf(a.optString("savings")) }.getOrDefault(SavingsMode.PART)
                val cur = if (a.has("cur") && !a.isNull("cur")) a.getString("cur").takeIf { Currency.known(it) && it != w.settings.currency } else null
                w = w.copy(nextId = w.nextId + 1, accounts = w.accounts + Account(id, a.optString("name").ifBlank { "Shared" }, kind, savings, openingCents = a.optLong("opening"), currency = cur, shareId = sid, fromPartner = true))
                map[sid] = id
            }
        }
        val shareOf = shareMap(w)
        var st = w.share!!
        val stamps = HashMap(st.stamps)
        val gone = HashMap(st.gone)
        var changed = 0
        val newIds = ArrayList<Long>()
        val changedIds = ArrayList<Long>()
        var goneN = 0

        fun findLocal(sid: String): Tx? =
            if (sid.startsWith(st.me + ":")) sid.substringAfter(':').toLongOrNull()?.let { id -> w.txs.firstOrNull { it.id == id && it.sid == null } }
            else w.txs.firstOrNull { it.sid == sid }

        /** An own entry may only be changed by the partner while it is in a shared account (audit SEC-001, DATA-002). */
        fun shared(t: Tx): Boolean = t.accountId in shareOf || (t.toAccountId != null && t.toAccountId in shareOf)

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
                if (ver < localVer) continue
                // Same version on both phones (e.g. after a clock fix): the phone with the smaller id wins on both (DATA-005).
                if (ver == localVer && (gone[sid] == ver || st.me < from || stamps[sid]?.hash == hash(JSONObject(it.toString()).apply { remove("sid"); remove("ver") }))) continue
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
                if (own && old != null && !shared(old)) continue
                val base = old ?: Tx(0, kind, amt, "", acct, date)
                // Kept in another currency: book the partner's own amount in it (DATA-012).
                val nat = if (it.has("native") && w.accounts.firstOrNull { a -> a.id == acct }?.currency == it.optString("cur")) Ops.nativeTx(w, kind, it.optLong("native"), "", acct, date) else null
                val tx0 = base.copy(
                    kind = kind, amountCents = amt, title = it.optString("title"), accountId = acct, toAccountId = toAcct, date = date,
                    categoryId = catFor(it, kind), memo = it.optString("memo"), tags = tags, ro = it.optBoolean("ro", false),
                    sid = if (own) null else sid,
                    fx = old?.fx?.takeIf { old.amountCents == amt && old.accountId == acct }, toFx = null,
                    bills = old?.bills?.takeIf { old.amountCents == amt && old.accountId == acct },
                    shares = if (kind != TxKind.OUT) base.shares else it.optJSONArray("shares")?.let { a -> (0 until a.length()).mapNotNull { j -> a.optJSONObject(j)?.let { s -> Share(s.optString("name"), s.optLong("amt").coerceAtLeast(0)) } } } ?: emptyList()
                )
                val tx = if (nat?.fx != null) tx0.copy(amountCents = nat.amountCents, fx = nat.fx) else tx0
                var saved: Tx
                if (old != null) { w = Ops.updateTx(w, tx); saved = w.txs.first { t -> t.id == tx.id }; changedIds += saved.id }
                else { val (w2, t2) = Ops.addTx(w, tx); w = w2; saved = t2; newIds += saved.id }
                // Counted cash (pick 8A): the partner's entry gets a bills guess to check on Home, so the count never drifts silently.
                if (saved.bills == null) Cash.guessFor(w, saved)?.let { b -> w = Ops.setBills(w, saved.id, b); saved = w.txs.first { t -> t.id == saved.id } }
                itemOf(w, saved, shareOf)?.let { o2 -> stamps[sid] = Stamp(hash(o2), ver) }
                gone.remove(sid)
                changed++
            }
        }
        val quietNow = st.quiet.filter { q -> q in stamps && w.txs.none { t -> sidOf(st, t) == q } }.toSet()
        o.optJSONObject("gone")?.let { g ->
            for (sid in g.keys()) {
                val time2 = g.optLong(sid)
                if (time2 <= (stamps[sid]?.ver ?: -1)) continue
                val t0 = findLocal(sid)
                // A correction this phone sends as read-only can't be deleted over there (audit LOGIC-101): send it again.
                if (t0 != null && sid.startsWith(st.me + ":") && itemOf(w, t0, shareOf)?.optBoolean("ro") == true) {
                    stamps[sid] = Stamp(stamps[sid]?.hash ?: "", maxOf(now, time2 + 1)); continue
                }
                if (t0 != null && sid.startsWith(st.me + ":") && !shared(t0)) continue
                t0?.let { t -> w = Ops.deleteTx(w, t.id); changed++; goneN++ }
                stamps.remove(sid)
                gone[sid] = maxOf(gone[sid] ?: 0, time2)
            }
        }
        var budget = st.budget
        var budgetAt = st.budgetAt
        var ahead = st.ahead
        if (time > st.budgetAt || st.budgetAt > now) {
            budget = o.optJSONArray("budget")?.let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    val b = arr.getJSONObject(i)
                    val date = runCatching { LocalDate.parse(b.optString("date")) }.getOrNull() ?: return@mapNotNull null
                    val c = catFor(b, TxKind.OUT) ?: return@mapNotNull null
                    PartnerSpend(date, c, b.optLong("amt"))
                }
            } ?: emptyList()
            budgetAt = time
            ahead = o.optJSONArray("ahead")?.let(ShareJson::readAhead) ?: emptyList()
        }
        val (wg, goalChanges) = applyGoals(w, o, now)
        w = wg
        changed += goalChanges
        st = w.share!!.copy(
            partnerId = from, partnerName = cleanName(o.optString("name")).ifBlank { st.partnerName },
            stamps = stamps, gone = gone, budget = budget, budgetAt = budgetAt, ahead = ahead,
            seen = maxOf(st.seen, time), lastSync = now, lastCount = changed,
            lastNew = newIds.filter { id -> w.txs.any { it.id == id } }, lastChanged = changedIds.filter { id -> id !in newIds && w.txs.any { it.id == id } }.distinct(), lastGone = goneN,
            held = heldNow.filterKeys { k -> w.accounts.any { it.shareId == k } }, paused = false, quiet = quietNow.filter { it in stamps }.toSet(),
            left = st.left.filterValues { v -> v > now - 400L * 24 * 3600 * 1000 }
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
        .put("left", JSONObject().also { o -> s.left.forEach { (k, v) -> o.put(k, v) } })
        .put("held", JSONObject().also { o -> s.held.forEach { (k, v) -> o.put(k, v) } })
        .put("paused", s.paused).putOpt("prev", s.prev).put("quiet", JSONArray(s.quiet.toList()))
        .put("goalStamps", JSONObject().also { o -> s.goalStamps.forEach { (k, v) -> o.put(k, JSONArray().put(v.hash).put(v.ver)) } })
        .put("goalsGone", JSONObject().also { o -> s.goalsGone.forEach { (k, v) -> o.put(k, v) } })
        .put("lastNew", JSONArray(s.lastNew)).put("lastChanged", JSONArray(s.lastChanged)).put("lastGone", s.lastGone)
        .put("ahead", JSONArray(s.ahead.map { JSONObject().put("acct", it.accountSid).put("name", it.name).put("date", it.date.toString()).put("amt", it.cents).put("in", it.income) }))

    fun read(o: JSONObject): ShareState {
        val me = o.getString("me")
        require(me.isNotBlank())
        val stamps = HashMap<String, Stamp>()
        o.optJSONObject("stamps")?.let { m -> m.keys().forEach { k -> m.optJSONArray(k)?.let { a -> stamps[k] = Stamp(a.optString(0), a.optLong(1)) } } }
        val gone = HashMap<String, Long>()
        o.optJSONObject("gone")?.let { m -> m.keys().forEach { k -> gone[k] = m.optLong(k) } }
        val goalStamps = HashMap<String, Stamp>()
        o.optJSONObject("goalStamps")?.let { m -> m.keys().forEach { k -> m.optJSONArray(k)?.let { a -> goalStamps[k] = Stamp(a.optString(0), a.optLong(1)) } } }
        val budget = o.optJSONArray("budget")?.let { a ->
            (0 until a.length()).mapNotNull { i -> a.optJSONArray(i)?.let { b -> runCatching { PartnerSpend(LocalDate.parse(b.getString(0)), b.getString(1), b.getLong(2)) }.getOrNull() } }
        } ?: emptyList()
        return ShareState(
            me = me, partnerId = if (o.has("partner") && !o.isNull("partner")) o.getString("partner") else null,
            partnerName = o.optString("partnerName"), myName = o.optString("myName"),
            cats = o.optJSONArray("cats")?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() } ?: emptySet(),
            stamps = stamps, gone = gone, budget = budget, budgetAt = o.optLong("budgetAt"), seen = o.optLong("seen"),
            lastSync = o.optLong("lastSync"), lastCount = o.optInt("lastCount"),
            left = longs(o.optJSONObject("left")), held = longs(o.optJSONObject("held")), paused = o.optBoolean("paused", false),
            prev = if (o.has("prev") && !o.isNull("prev")) o.getString("prev") else null,
            quiet = o.optJSONArray("quiet")?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() } ?: emptySet(),
            goalStamps = goalStamps, goalsGone = longs(o.optJSONObject("goalsGone")),
            lastNew = ids(o.optJSONArray("lastNew")), lastChanged = ids(o.optJSONArray("lastChanged")), lastGone = o.optInt("lastGone"),
            ahead = o.optJSONArray("ahead")?.let(::readAhead) ?: emptyList()
        )
    }

    internal fun readAhead(a: JSONArray): List<PartnerAhead> = (0 until minOf(a.length(), 500)).mapNotNull { i ->
        a.optJSONObject(i)?.let { x -> runCatching { PartnerAhead(x.getString("acct"), x.optString("name").take(80), LocalDate.parse(x.getString("date")), x.getLong("amt").coerceAtLeast(0), x.optBoolean("in")) }.getOrNull() }
    }

    private fun ids(a: JSONArray?): List<Long> = a?.let { (0 until it.length()).map { i -> it.optLong(i) } } ?: emptyList()

    private fun longs(m: JSONObject?): Map<String, Long> {
        val out = HashMap<String, Long>()
        m?.keys()?.forEach { k -> out[k] = m.optLong(k) }
        return out
    }
}
