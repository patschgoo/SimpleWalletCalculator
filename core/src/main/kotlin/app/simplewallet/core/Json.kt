package app.simplewallet.core

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Saves and loads the whole wallet as one JSON document. Unknown or missing fields fall back to defaults. */
object WalletJson {
    const val VERSION = 1

    fun write(d: WalletData): String {
        val o = JSONObject()
        o.put("version", VERSION)
        o.put("nextId", d.nextId)
        d.lastSeenMonth?.let { o.put("lastSeenMonth", it) }
        o.put("accounts", JSONArray(d.accounts.map { a ->
            JSONObject().put("id", a.id).put("name", a.name).put("kind", a.kind.name).put("savings", a.savings.name)
                .put("opening", a.openingCents).put("openingSaved", a.openingSavedCents).put("showOnHome", a.showOnHome).put("archived", a.archived)
                .put("locked", a.locked).putOpt("payFrom", a.payFromId).put("payDay", a.payDay).putOpt("paidMonth", a.paidMonth)
                .putOpt("noCount", if (a.neverCount) true else null).putOpt("matched", a.matchedOn?.toString()).putOpt("askMatch", if (a.askMatch) null else false)
                .putOpt("stmt", a.statementDay.takeIf { it > 0 }).putOpt("notMine", if (a.notMine) true else null)
                .put("cashSpend", Cash.toJson(a.cashSpend)).put("cashSaved", Cash.toJson(a.cashSaved)).putOpt("countedOn", a.cashCountedOn?.toString()).put("keepCount", a.cashKeepCount).putOpt("cur", a.currency).put("fee", if (a.feePercent.isFinite()) a.feePercent else 0.0).putOpt("shareId", a.shareId).put("fromPartner", a.fromPartner).put("cashGuessed", a.cashGuessed).putOpt("allowance", a.allowanceCents).putOpt("nudgeAfter", a.cashNudgeAfter?.toString()).put("crypto", a.crypto).put("coinsOnly", a.coinsOnly)
                .put("stocks", JSONArray(a.stocks.map { s ->
                    JSONObject().put("id", s.id).put("name", s.name).put("shares", if (s.shares.isFinite()) s.shares else 0.0).put("price", s.priceCents)
                        .putOpt("sym", s.symbol).putOpt("exch", s.exchange).putOpt("priceAt", s.priceAt).put("typed", s.priceTyped).put("cost", s.costCents)
                        .put("divPs", s.divPerShare).putOpt("divLast", s.divLast?.toString()).put("divEvery", s.divEvery)
                        .put("coin", s.coin).putOpt("ticker", s.ticker).putOpt("ch24", s.change24?.takeIf { it.isFinite() }).put("alertUp", s.alertAbove).put("alertDown", s.alertBelow).putOpt("fine", s.priceFine?.takeIf { it.isFinite() })
                }))
        }))
        o.put("categories", JSONArray(d.categories.map { c ->
            JSONObject().put("id", c.id).put("name", c.name).put("color", c.color).put("icon", c.icon)
                .put("limit", c.limitCents).put("income", c.isIncome).put("asIncome", c.asIncome)
                .put("spendOnly", c.spendOnly).put("onS", c.onSpent).put("onR", c.onReceived).putOpt("keepSince", c.keepSince)
        }))
        fun txJson(t: Tx): JSONObject =
            JSONObject().put("id", t.id).put("kind", t.kind.name).put("amt", t.amountCents).put("title", t.title)
                .put("acct", t.accountId).put("date", t.date.toString())
                .putOpt("cat", t.categoryId).putOpt("to", t.toAccountId).putOpt("src", t.sourceId)
                .putOpt("fx", t.fx?.takeIf { it.rate > 0 && it.rate.isFinite() }?.let { JSONObject().put("code", it.code).put("amt", it.cents).put("rate", it.rate).put("fee", it.feeCents) })
                .putOpt("toFx", t.toFx?.takeIf { it.rate > 0 && it.rate.isFinite() }?.let { JSONObject().put("code", it.code).put("amt", it.cents).put("rate", it.rate) })
                .putOpt("bills", t.bills?.let { b -> JSONObject().put("paid", Cash.toJson(b.paid)).put("change", Cash.toJson(b.change)).put("mark", b.mark.name) })
                .putOpt("trade", t.trade?.let { r -> JSONObject().put("stock", r.stockId).put("shares", if (r.shares.isFinite()) r.shares else 0.0).put("price", r.priceCents).put("fee", r.feeCents).put("tax", r.taxCents).put("cost", r.costCents).put("split", if (r.split.isFinite()) r.split else 0.0)
                    .putOpt("move", r.move).put("costIn", r.costIn).put("value", r.valueCents).put("feeCoins", if (r.feeCoins.isFinite()) r.feeCoins else 0.0).put("link", r.link) })
                .putOpt("memo", t.memo.takeIf { it.isNotBlank() })
                .putOpt("tags", t.tags.takeIf { it.isNotEmpty() }?.let { JSONArray(it) })
                .putOpt("photo", t.photo).putOpt("care", t.care?.takeIf { it.any }?.let { c -> JSONObject().putOpt("return", c.returnBy?.toString()).putOpt("warranty", c.warrantyBy?.toString()).putOpt("remind", c.remindBy?.toString()) }).putOpt("group", t.group)
                .putOpt("refundOf", t.refundOf).putOpt("sid", t.sid).putOpt("ro", if (t.ro) true else null).putOpt("noBudget", if (t.noBudget) true else null)
                .putOpt("shares", t.shares.takeIf { it.isNotEmpty() }?.let { JSONArray(it.map { s -> JSONObject().put("name", s.name).put("amt", s.amountCents) }) })
        o.put("txs", JSONArray(d.txs.map { txJson(it) }))
        // Payments carry their own shares (25 Dec); files without this mark get them once from the recurring payment.
        o.put("txShares", true)
        fun recurringJson(r: Recurring): JSONObject =
            JSONObject().put("id", r.id).put("name", r.name).put("amt", r.amountCents).put("every", r.every)
                .put("unit", r.unit.name).put("next", r.nextDate.toString()).put("acct", r.accountId)
                .put("color", r.color).put("note", r.note).put("start", r.startDate.toString())
                .put("income", r.income).put("save", r.saveCents).putOpt("saveTo", r.saveTo).putOpt("cur", r.currency).putOpt("pausedNext", r.pausedNext?.toString()).putOpt("cat", r.categoryId)
                .put("shares", JSONArray(r.shares.map { JSONObject().put("name", it.name).put("amt", it.amountCents) }))
                .put("ask", r.ask).putOpt("askAgain", r.askAgain?.toString()).putOpt("stock", r.stockId).putOpt("depot", r.depotId).put("planFee", r.planFeeCents)
                .apply { r.contractEnd?.let { put("cEnd", it.toString()).put("notice", r.notice).put("noticeUnit", r.noticeUnit.name).put("renew", r.renewMonths) } }
                .putOpt("end", r.endDate?.toString()).putOpt("endSeen", r.endSeen?.toString()).putOpt("pauseFrom", r.pauseFrom?.toString()).putOpt("pauseUntil", r.pauseUntil?.toString())
                .putOpt("follows", r.follows).putOpt("takeGoals", r.takeGoals.takeIf { it.isNotEmpty() }?.let { m -> JSONObject().apply { m.forEach { (k, v) -> put(k, v) } } })
                .apply { r.laterFrom?.let { put("laterFrom", it.toString()).put("laterAmt", r.laterCents) } }.putOpt("free", r.freeUntil?.toString()).putOpt("moveTo", r.moveTo)
        o.put("recurring", JSONArray(d.recurring.map { recurringJson(it) }))
        fun plannedJson(p: Planned): JSONObject =
            JSONObject().put("id", p.id).put("name", p.name).put("amt", p.amountCents).putOpt("date", p.date?.toString())
                .put("acct", p.accountId).put("done", p.done).putOpt("cat", p.categoryId).putOpt("total", p.totalCents.takeIf { it > 0 })
                .putOpt("draft", p.draft?.let { txJson(it) }).putOpt("hold", p.hold).putOpt("since", p.since?.toString()).putOpt("asked", p.asked?.toString())
                .putOpt("split", p.split.takeIf { it.isNotEmpty() }?.let { JSONArray(it.map { (c, a) -> JSONObject().put("cat", c).put("amt", a) }) })
        o.put("planned", JSONArray(d.planned.map { plannedJson(it) }))
        o.put("goals", JSONArray(d.goals.map { g ->
            JSONObject().put("id", g.id).put("name", g.name).put("target", g.targetCents).putOpt("by", g.by?.toString())
                .putOpt("acct", g.accountId).put("pot", g.potCents).put("color", g.color).put("monthly", g.monthly).put("protect", g.protect).putOpt("protectedMonth", g.protectedMonth).put("kept", g.keptCents).putOpt("keptMonth", g.keptMonth).put("done", g.done).put("pay", g.payCents).putOpt("payFrom", g.payFrom).putOpt("payIncome", g.payIncome).put("paySince", g.paySince).put("autoKeep", g.autoKeep).putOpt("bill", g.billId).putOpt("billMonth", g.billMonth).put("billPut", g.billPut).putOpt("sid", g.sid).put("partnerHave", g.partnerCents)
        }))
        o.put("cards", JSONArray(d.cards.map { k ->
            JSONObject().put("id", k.id).put("name", k.name).put("number", k.number).put("format", k.format).put("color", k.color)
        }))
        d.share?.let { o.put("share", ShareJson.write(it)) }
        d.pastShare?.let { o.put("pastShare", ShareJson.write(it)) }
        d.freshStart?.let { o.put("freshStart", JSONObject().put("date", it.date.toString()).put("last", it.lastId)) }
        if (d.oldLimits.isNotEmpty()) o.put("oldLimits", JSONArray(d.oldLimits.map { l ->
            JSONObject().put("until", l.until.toString()).put("limit", l.monthlyCents).put("mode", l.mode.name).put("keep", l.keepCents).put("rec", l.countsRecurring)
                .put("cats", JSONObject().also { j -> l.cats.forEach { (id, c) -> j.put(id, c) } })
        }))
        if (d.bankRules.isNotEmpty()) o.put("bankRules", JSONObject().also { j ->
            d.bankRules.forEach { (k, r) -> j.put(k, JSONObject().put("name", r.name).putOpt("cat", r.categoryId).putOpt("move", r.moveTo)) }
        })
        if (d.loans.isNotEmpty()) o.put("loans", JSONArray(d.loans.map { x ->
            JSONObject().put("id", x.id).put("name", x.name).put("total", x.totalCents).put("open", x.openCents).put("after", x.afterId).put("rate", if (x.rate.isFinite()) x.rate else 0.0).putOpt("rec", x.recId).put("icon", x.icon)
        }))
        if (d.things.isNotEmpty()) o.put("things", JSONArray(d.things.map { x ->
            JSONObject().put("id", x.id).put("name", x.name).put("value", x.valueCents).put("on", x.valuedOn.toString()).put("icon", x.icon)
        }))
        if (d.trips.isNotEmpty()) o.put("trips", JSONArray(d.trips.map { x ->
            JSONObject().put("id", x.id).put("name", x.name).put("from", x.from.toString()).put("to", x.to.toString()).put("cents", x.cents)
                .put("parts", JSONArray(x.parts.map { (c, a) -> JSONObject().put("cat", c).put("cents", a) }))
        }))
        d.restDone?.let { r -> o.put("restDone", JSONObject().put("month", r.month).put("cents", r.cents).put("to", r.to).put("txs", JSONArray(r.txIds))) }
        o.put("favs", JSONArray(d.favs.map { v ->
            JSONObject().put("name", v.name).putOpt("cat", v.categoryId).putOpt("acct", v.accountId).putOpt("amt", v.amountCents)
        }))
        fun owedJson(w: Owed): JSONObject =
            JSONObject().put("id", w.id).put("name", w.name).put("amt", w.amountCents).put("acct", w.accountId)
                .put("lent", w.lent).put("note", w.note).put("since", w.since.toString()).put("done", w.done)
                .putOpt("expected", w.expected?.toString()).putOpt("refundCat", w.refundCat).putOpt("tx", w.txId).putOpt("refundOf", w.refundOf).putOpt("deposit", if (w.deposit) true else null).putOpt("lateSeen", w.lateSeen?.toString()).putOpt("draft", w.draft?.let { txJson(it) })
                .putOpt("fx", w.fx?.takeIf { it.rate > 0 && it.rate.isFinite() }?.let { JSONObject().put("code", it.code).put("amt", it.cents).put("rate", it.rate) })
        o.put("owed", JSONArray(d.owed.map { owedJson(it) }))
        if (d.trash.isNotEmpty()) o.put("trash", JSONArray(d.trash.map { x ->
            JSONObject().put("on", x.on.toString()).put("txs", JSONArray(x.txs.map { txJson(it) })).put("planned", JSONArray(x.planned.map { plannedJson(it) }))
                .put("owed", JSONArray(x.owed.map { owedJson(it) })).put("recurring", JSONArray(x.recurring.map { recurringJson(it) })).put("refunds", JSONArray(x.refunds)).put("parts", JSONArray(x.parts))
        }))
        val s = d.settings
        o.put("settings", JSONObject().put("theme", s.theme.name).put("accent", s.accent).put("accentHue", s.accentHue.toDouble()).put("accentBright", s.accentBright.toDouble()).put("hide", s.hideAmounts)
            .put("recognise", s.recognise).put("homeShows", s.homeShows.name).put("catsByUse", s.catsByUse).put("catsFixed", JSONArray(s.catsFixed.sorted())).put("homeOrder", JSONArray(s.homeOrder)).put("homeOff", s.homeOff?.let { JSONArray(it.sorted()) }).put("showOwed", s.showOwed).put("homeGoals", s.homeGoals).put("goalAmts", s.goalAmounts == GoalAmtColor.COLOR).put("goalAmts2", s.goalAmounts.name).put("goalAmtColor", s.goalAmtColor)
            .put("roundSmall", s.roundSmall.name).put("roundBig", s.roundBig.name).put("limit", s.monthlyLimitCents).put("limitRec", s.limitCountsRecurring).put("limitRec2", s.limitCountsRecurring).put("lockWas", s.lockWas).put("phone", s.phone).put("phoneHad", JSONArray(s.phoneHad.sorted())).put("toMove", JSONArray(s.toMove.sorted())).put("laterAuto", s.laterAuto).put("noRecAsk", JSONArray(s.noRecAsk.toList())).put("limitRecAsk", s.limitRecAsk).put("barRec", s.barRecColor).put("barSpent", s.barSpentColor)
            .put("limitMode", s.limitMode.name).put("keep", s.keepCents).put("setupDone", s.setupDone)
            .put("plusRemembers2", s.plusRemembers).put("cashBillsCard", s.cashBillsCard).put("guessMode", s.guessMode.name).put("plusFollowsPage", s.plusFollowsPage).put("recurringInBudget", s.recurringInBudget)
            .put("views", JSONObject().put("remember", s.views.remember).put("pins", JSONArray(s.views.pins.sorted())).put("defaults", JSONObject(s.views.defaults))).put("lastKind", s.lastKind.name)
            .put("travel", s.travelMode).put("travelStart", s.travelSavingsStart).put("tripBudget", s.travelBudgetCents).put("tripBudgetOn", s.tripBudgetOn).putOpt("tripStart", s.travelStartDate?.toString()).putOpt("tripUntil", s.tripUntil?.toString()).put("tripName", s.tripName).putOpt("restTo", s.restTo).putOpt("tripUses", s.tripUses?.let { JSONArray(it) }).put("lastSave", s.lastSaveCents).putOpt("lastSaveTo", s.lastSaveTo)
            .put("goal", s.savingsGoalCents).put("defaultAcct", s.defaultAccountId)
            .put("monthStart", s.monthStart).put("monthStartPay", s.monthStartPay).put("black", s.blackTheme).put("bankNotifs", s.bankNotifs)
            .put("comingStyle", s.comingStyle.name).put("recTotal", s.recurringTotalStyle.name).put("moneySummary", s.moneySummaryStyle.name)
            .put("moneyList", s.moneyListStyle.name).put("recentAccount", s.recentAccount).put("colorAcctIcons", s.colorAcctIcons).put("colorCatIcons", s.colorCatIcons).put("catIconStyle", s.catIconStyle.name).put("widgetClear", s.widgetClear).put("inColor", s.inColor.name).put("outColor", s.outColor.name)
            .put("paidStyle", s.paidStyle.name).put("currency", s.currency).put("language", s.language.name)
            .put("rates", JSONObject().also { o -> s.rates.forEach { (k, v) -> if (v > 0 && v.isFinite()) o.put(k, v) } }).put("lastForeign", s.lastForeign ?: JSONObject.NULL).put("plusStart", s.plusStart.name).putOpt("plusFixed", s.plusFixed).putOpt("lastPicked", s.lastPicked)
            .put("multiCurrency", s.multiCurrency).put("currencies", JSONArray(s.currencies.sorted())).put("liveRates", s.liveRates).putOpt("cryptoMode", s.cryptoMode?.name).put("ratesDate", s.ratesDate ?: JSONObject.NULL).put("ratesFetched", s.ratesFetched ?: JSONObject.NULL).put("backupHistory", s.backupHistory).put("backupMonth", s.backupMonth).put("backupReceipts", s.backupReceipts).put("safetyOn", s.safetyOn).put("safetyEvery", s.safetyEvery).put("safetyKeep", s.safetyKeep).put("safetyScope", s.safetyScope).put("backupRemind", s.backupRemind).putOpt("lastBackupAt", s.lastBackupAt)
            .put("fxRecurring", s.fxRecurring).put("fxLent", s.fxLent).put("fxMove", s.fxMove).putOpt("tripCurrency", s.tripCurrency).put("fxStyle", s.fxStyle.name)
            .put("ratesTyped", JSONObject(s.ratesTyped as Map<*, *>)).put("pinnedRates", JSONArray(s.pinnedRates.sorted())).put("rateOldMonths", s.rateOldMonths)
            .put("quickCurrencies", JSONArray(s.quickCurrencies.sorted())).put("overColor", s.overColor.name).put("minusColor", s.minusColor.name)
            .putOpt("showIn", s.showIn).put("plusFollowsShown", s.plusFollowsShown).put("plusMoreOpen", s.plusMoreOpen).put("tourSeen", s.tourSeen).putOpt("dateStyle", s.dateStyle).putOpt("country", s.country).putOpt("numStyle", s.numStyle).putOpt("weekStart", s.weekStart).putOpt("clock24", s.clock24).put("calcTravel", s.calcTravel).put("calcHome", s.calcHome).put("calcList", s.calcList).putOpt("calcFrom", s.calcFrom).putOpt("calcTo", s.calcTo)
            .put("remindOn", s.remindOn).put("remindDays", s.remindDays).put("remindIncome", s.remindIncome).put("remindAt", s.remindAt).put("shortLater", JSONArray(s.shortLater)).put("payCards", s.payCards).put("documents", s.documents).put("moneyIn", true).put("moneyIn2", true).put("cats3", true)
            .put("payApps", JSONArray(s.payApps)).put("look", s.lookStyle.name)
            .put("warnOn", s.budgetWarnOn).put("warnAt", s.budgetWarnAt).put("warnCats", s.budgetWarnCats)
            .put("abOn", s.autoBackupOn).putOpt("abUri", s.autoBackupUri).putOpt("abName", s.autoBackupFolder).put("healthNot", JSONArray(s.healthIgnored.sorted())))
        o.put("hidden", JSONArray(d.hidden.toList()))
        o.put("learned", JSONObject(d.learned as Map<*, *>))
        o.put("inSorted", JSONObject(d.inSorted as Map<*, *>))
        return o.toString()
    }

    /** What was read, and how many entries had to be skipped because they could not be understood. */
    data class Report(val data: WalletData, val skipped: Int)

    /** True if the text looks like a SimpleWallet backup (used before replacing everything with it). */
    fun looksLikeBackup(text: String): Boolean = try {
        val o = JSONObject(text)
        o.has("version") && o.has("accounts") && o.optJSONArray("accounts") != null
    } catch (_: Exception) { false }

    private class Counter { var skipped = 0 }

    private inline fun <T> JSONArray?.list(c: Counter, f: (JSONObject) -> T?): List<T> {
        if (this == null) return emptyList()
        val out = ArrayList<T>()
        for (i in 0 until length()) {
            val o = optJSONObject(i)
            if (o == null) { c.skipped++; continue }
            try { val v = f(o); if (v != null) out.add(v) else c.skipped++ } catch (_: Exception) { c.skipped++ }
        }
        return out
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default

    private fun JSONObject.str(k: String): String? = if (has(k) && !isNull(k)) getString(k) else null

    fun read(text: String, today: LocalDate): WalletData = readReport(text, today).data

    fun readReport(text: String, today: LocalDate): Report {
        val o = JSONObject(text)
        val c = Counter()
        // A missing main section is damage too (read as empty or defaults, which would change your money).
        if (o.optJSONArray("accounts") == null) c.skipped++
        if (o.optJSONArray("txs") == null) c.skipped++
        if (o.optJSONObject("settings") == null) c.skipped++
        val accounts = o.optJSONArray("accounts").list(c) { a ->
            Account(
                id = a.getString("id"), name = a.getString("name"),
                kind = enumOr(a.str("kind"), AccountKind.BANK), savings = enumOr(a.str("savings"), SavingsMode.PART),
                // An opening amount that isn't a number skips the account (counted), instead of reading it as 0.
                openingCents = if (a.has("opening")) a.getLong("opening") else { c.skipped++; 0L },
                openingSavedCents = if (a.has("openingSaved") && !a.isNull("openingSaved")) a.getLong("openingSaved") else 0L,
                showOnHome = a.optBoolean("showOnHome", true), archived = a.optBoolean("archived", false),
                payFromId = a.str("payFrom"), payDay = a.optInt("payDay", 0).coerceIn(0, 31), paidMonth = a.str("paidMonth"),
                cashSpend = Cash.fromJson(a.optJSONObject("cashSpend")), cashSaved = Cash.fromJson(a.optJSONObject("cashSaved")), cashCountedOn = a.str("countedOn")?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                cashKeepCount = a.optBoolean("keepCount", true), cashGuessed = a.optBoolean("cashGuessed", false),
                currency = a.str("cur")?.takeIf { Currency.known(it) },
                feePercent = a.optDouble("fee", 0.0).takeIf { it.isFinite() }?.coerceIn(0.0, 20.0) ?: 0.0,
                shareId = a.str("shareId"), fromPartner = a.optBoolean("fromPartner", false),
                neverCount = a.optBoolean("noCount", false), matchedOn = a.str("matched")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }, askMatch = a.optBoolean("askMatch", true),
                statementDay = a.optInt("stmt", 0).coerceIn(0, 31), notMine = a.optBoolean("notMine", false),
                cashNudgeAfter = a.str("nudgeAfter")?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                crypto = a.optBoolean("crypto", false), coinsOnly = a.optBoolean("coinsOnly", false),
                allowanceCents = if (a.has("allowance") && !a.isNull("allowance")) a.optLong("allowance").coerceAtLeast(0) else null,
                stocks = a.optJSONArray("stocks").list(c) { s -> Stock(s.getString("id"), s.getString("name"), s.optDouble("shares", 0.0).takeIf { it.isFinite() } ?: 0.0, s.optLong("price"), s.str("sym"), s.str("exch"), s.str("priceAt"), s.optBoolean("typed", false), s.optLong("cost").coerceAtLeast(0),
                    s.optLong("divPs").coerceAtLeast(0), s.str("divLast")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }, s.optInt("divEvery", 0).coerceIn(0, 12),
                    coin = s.optBoolean("coin", false), ticker = s.str("ticker"), change24 = if (s.has("ch24") && !s.isNull("ch24")) s.optDouble("ch24").takeIf { it.isFinite() } else null,
                    alertAbove = s.optLong("alertUp").coerceAtLeast(0), alertBelow = s.optLong("alertDown").coerceAtLeast(0),
                    priceFine = if (s.has("fine")) s.optDouble("fine").takeIf { it.isFinite() && it > 0 } else null) }
            ).let { acc -> if (a.has("locked")) acc.copy(locked = a.optBoolean("locked")) else acc }
        }.ifEmpty { Defaults.accounts }
        val categories = o.optJSONArray("categories").list(c) { c ->
            Category(c.getString("id"), c.getString("name"), c.getLong("color"), c.optString("icon", "grid"), c.optLong("limit"), c.optBoolean("income"), c.optBoolean("asIncome", c.getString("id") == MoneyIn.SALARY),
                spendOnly = c.optBoolean("spendOnly", false), onSpent = c.optBoolean("onS", true), onReceived = c.optBoolean("onR", true), keepSince = c.str("keepSince")?.takeIf { runCatching { java.time.YearMonth.parse(it) }.isSuccess })
                // The built-in "Family" is now "Family & friends" (only if it was never renamed).
                .let { cat -> if (cat.id == "family" && cat.name == "Family") cat.copy(name = "Family & friends") else cat }
        }.ifEmpty { Defaults.categories }
        // Dates far outside any real use are treated as broken entries and skipped.
        fun day(text: String): LocalDate = LocalDate.parse(text).also { require(it.year in 1900..2200) }
        fun sharesOf(a: JSONArray?): List<Share> = a?.let { (0 until it.length()).mapNotNull { i -> it.optJSONObject(i)?.let { s -> Share(s.optString("name"), s.optLong("amt").coerceAtLeast(0)).takeIf { x -> x.name.isNotBlank() && x.amountCents > 0 } } } } ?: emptyList()
        fun fxOf(f: JSONObject?): Fx? = f?.let {
            val code = it.str("code"); val rate = it.optDouble("rate", 0.0)
            if (code != null && Currency.known(code) && rate > 0 && rate.isFinite()) Fx(code, it.optLong("amt"), rate, it.optLong("fee").coerceAtLeast(0)) else null
        }
        fun readTx(t: JSONObject): Tx =
            Tx(
                id = t.getLong("id"), kind = TxKind.valueOf(t.getString("kind")), amountCents = t.getLong("amt"),
                title = t.optString("title"), accountId = t.getString("acct"), date = day(t.getString("date")),
                categoryId = t.str("cat"), toAccountId = t.str("to"), sourceId = t.str("src"),
                fx = fxOf(t.optJSONObject("fx")), toFx = fxOf(t.optJSONObject("toFx")),
                bills = t.optJSONObject("bills")?.let { b -> CashBills(Cash.fromJson(b.optJSONObject("paid")), Cash.fromJson(b.optJSONObject("change")), enumOr(b.str("mark"), BillsMark.OK)) },
                trade = t.optJSONObject("trade")?.let { r -> r.str("stock")?.let { sid -> Trade(sid, r.optDouble("shares", 0.0).takeIf { it.isFinite() } ?: 0.0, r.optLong("price"), r.optLong("fee").coerceAtLeast(0), r.optLong("tax").coerceAtLeast(0), r.optLong("cost").coerceAtLeast(0), r.optDouble("split", 0.0).takeIf { it.isFinite() && it > 0 } ?: 0.0,
                    move = r.str("move"), costIn = r.optLong("costIn").coerceAtLeast(0), valueCents = r.optLong("value").coerceAtLeast(0), feeCoins = r.optDouble("feeCoins", 0.0).takeIf { it.isFinite() && it > 0 } ?: 0.0, link = r.optLong("link", 0)) } },
                memo = t.optString("memo", ""),
                tags = t.optJSONArray("tags")?.let { a -> (0 until a.length()).mapNotNull { i -> a.optString(i, "").trim().takeIf { it.isNotEmpty() } }.distinct() } ?: emptyList(),
                photo = t.str("photo")?.takeIf { Tags.safeFile(it) },
                care = t.optJSONObject("care")?.let { c ->
                    fun day(k: String) = c.str(k)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    Care(day("return"), day("warranty"), day("remind")).takeIf { it.any }
                },
                group = if (t.has("group") && !t.isNull("group")) t.optLong("group") else null,
                refundOf = if (t.has("refundOf")) t.optLong("refundOf") else null,
                sid = t.str("sid"), ro = t.optBoolean("ro", false), noBudget = t.optBoolean("noBudget", false), shares = sharesOf(t.optJSONArray("shares"))
            )
        /** The entry a planned payment or expected money becomes; a broken one is left out, the item itself stays. */
        fun draftOf(x: JSONObject?): Tx? = x?.let { runCatching { readTx(it) }.getOrNull() }
        val txs0 = o.optJSONArray("txs").list(c) { readTx(it) }
        fun optDay(s: String?): LocalDate? = s?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        fun readRecurring(r: JSONObject): Recurring {
            val next = day(r.getString("next"))
            return Recurring(
                r.getString("id"), r.getString("name"), r.getLong("amt"), r.optInt("every", 1).coerceIn(1, 1200),
                enumOr(r.str("unit"), RepeatUnit.MONTH), next, r.getString("acct"), r.optLong("color", 0xFF3447D4),
                r.optString("note"), r.str("start")?.let { day(it) } ?: next,
                income = r.optBoolean("income"), saveCents = r.optLong("save").coerceAtLeast(0), saveTo = r.str("saveTo"),
                currency = r.str("cur")?.takeIf { Currency.known(it) },
                pausedNext = r.str("pausedNext")?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                categoryId = r.str("cat"),
                shares = sharesOf(r.optJSONArray("shares")),
                // Saved before "Ask me first": money in starts with it on, payments with it off.
                ask = r.optBoolean("ask", r.optBoolean("income")),
                askAgain = r.str("askAgain")?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                stockId = r.str("stock"), depotId = r.str("depot"), planFeeCents = r.optLong("planFee").coerceAtLeast(0),
                contractEnd = r.str("cEnd")?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                notice = r.optInt("notice", 0).coerceIn(0, 24),
                noticeUnit = enumOr(r.str("noticeUnit"), RepeatUnit.MONTH).let { if (it == RepeatUnit.YEAR) RepeatUnit.MONTH else it },
                renewMonths = r.optInt("renew", 12).coerceIn(1, 60),
                endDate = optDay(r.str("end")), endSeen = optDay(r.str("endSeen")), pauseFrom = optDay(r.str("pauseFrom")), pauseUntil = optDay(r.str("pauseUntil")),
                follows = r.str("follows"),
                takeGoals = r.optJSONObject("takeGoals")?.let { m -> m.keys().asSequence().associateWith { m.optLong(it).coerceAtLeast(0) } } ?: emptyMap(),
                laterFrom = optDay(r.str("laterFrom")).takeIf { r.optLong("laterAmt") > 0 }, laterCents = r.optLong("laterAmt").coerceAtLeast(0),
                freeUntil = optDay(r.str("free")), moveTo = r.str("moveTo")
            )
        }
        val recurring = o.optJSONArray("recurring").list(c) { readRecurring(it) }
        // Saved before payments kept their own shares: they get today's once, which is what every month showed until now.
        val txs = if (o.optBoolean("txShares", false)) txs0 else recurring.associateBy { it.id }.let { recs ->
            txs0.map { t -> if (t.kind == TxKind.BILL && t.shares.isEmpty()) recs[t.sourceId]?.shares?.takeIf { it.isNotEmpty() }?.let { t.copy(shares = it) } ?: t else t }
        }
        fun readPlanned(p: JSONObject): Planned =
            Planned(p.getString("id"), p.getString("name"), p.getLong("amt"), p.str("date")?.let { day(it) }, p.getString("acct"), p.optBoolean("done"), p.str("cat"), p.optLong("total").coerceAtLeast(0),
                draft = draftOf(p.optJSONObject("draft")),
                split = p.optJSONArray("split")?.let { a -> (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { s -> s.str("cat")?.let { c -> (c to s.optLong("amt")).takeIf { x -> x.second > 0 } } } } } ?: emptyList(),
                hold = if (p.has("hold")) p.optBoolean("hold", true) else null,
                since = p.str("since")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }, asked = p.str("asked")?.let { runCatching { LocalDate.parse(it) }.getOrNull() })
        val planned = o.optJSONArray("planned").list(c) { readPlanned(it) }
        val goals = o.optJSONArray("goals").list(c) { g ->
            Goal(g.getString("id"), g.getString("name"), g.getLong("target").coerceAtLeast(0), g.str("by")?.let { day(it) }, g.str("acct"),
                g.optLong("pot").coerceAtLeast(0), g.optLong("color", 0xFFF472B6), g.optBoolean("monthly"), g.optBoolean("protect"), g.str("protectedMonth"), g.optLong("kept").coerceAtLeast(0), g.str("keptMonth"), g.optBoolean("done"), g.optLong("pay").coerceAtLeast(0), g.str("payFrom"), g.str("payIncome"), g.optLong("paySince"), g.optBoolean("autoKeep"), g.str("sid"), g.optLong("partnerHave").coerceAtLeast(0),
                billId = g.str("bill"), billMonth = g.str("billMonth"), billPut = g.optLong("billPut").coerceAtLeast(0))
        }
        fun readOwed(w: JSONObject): Owed =
            Owed(w.getString("id"), w.getString("name"), w.getLong("amt"), w.getString("acct"), w.optBoolean("lent"), w.optString("note"),
                w.str("since")?.let { day(it) } ?: today, w.optBoolean("done"), w.str("expected")?.let { day(it) }, w.str("refundCat"),
                txId = if (w.has("tx")) w.optLong("tx") else null, fx = fxOf(w.optJSONObject("fx")), refundOf = if (w.has("refundOf")) w.optLong("refundOf") else null, draft = draftOf(w.optJSONObject("draft")), deposit = w.optBoolean("deposit"), lateSeen = optDay(w.str("lateSeen")))
        val owed = o.optJSONArray("owed").list(c) { readOwed(it) }
        val cards = o.optJSONArray("cards").list(c) { k ->
            val number = k.getString("number").trim()
            require(number.isNotEmpty())
            LoyaltyCard(k.getString("id"), k.optString("name"), number,
                k.str("format")?.takeIf { Cards.known(it) && Cards.fits(number, it) } ?: Cards.guessFormat(number), k.optLong("color", 0xFF0284C7))
        }.distinctBy { it.id }
        val favs = o.optJSONArray("favs").list(c) { v ->
            val name = v.getString("name").trim()
            require(name.isNotEmpty())
            Favourite(name, v.str("cat"), v.str("acct"), if (v.has("amt")) v.getLong("amt").takeIf { it > 0 } else null)
        }.distinctBy { it.name.lowercase() }
        val so = o.optJSONObject("settings") ?: JSONObject()
        val def = Settings()
        val settings = Settings(
            theme = enumOr(so.str("theme"), def.theme), accent = so.optString("accent", def.accent), accentHue = so.optDouble("accentHue", def.accentHue.toDouble()).toFloat().coerceIn(0f, 360f), accentBright = so.optDouble("accentBright", def.accentBright.toDouble()).toFloat().coerceIn(0f, 1f),
            hideAmounts = so.optBoolean("hide", def.hideAmounts), recognise = so.optBoolean("recognise", def.recognise),
            monthStart = so.optInt("monthStart", 1).coerceIn(1, 31), monthStartPay = so.optBoolean("monthStartPay", false),
            blackTheme = so.optBoolean("black", false), bankNotifs = so.optBoolean("bankNotifs", false),
            homeShows = enumOr(so.str("homeShows"), def.homeShows), homeOrder = so.optJSONArray("homeOrder")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
            catsByUse = so.optBoolean("catsByUse", false), catsFixed = so.optJSONArray("catsFixed")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet(),
            homeOff = so.optJSONArray("homeOff")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }, showOwed = so.optBoolean("showOwed", def.showOwed), homeGoals = so.optBoolean("homeGoals", def.homeGoals), goalAmounts = so.str("goalAmts2")?.let { enumOr(it, def.goalAmounts) } ?: (if (so.optBoolean("goalAmts", false)) GoalAmtColor.COLOR else def.goalAmounts), goalAmtColor = if (so.has("goalAmts2")) so.optLong("goalAmtColor", def.goalAmtColor) else if (so.optBoolean("goalAmts", false)) 0L else def.goalAmtColor,
            roundSmall = enumOr(so.str("roundSmall"), def.roundSmall), roundBig = enumOr(so.str("roundBig"), def.roundBig),
            monthlyLimitCents = so.optLong("limit", def.monthlyLimitCents), // Files from before 14 Dec (no "limitRec2"): counting is turned on once; if it was off, Budget asks about the limit.
            lockWas = so.optBoolean("lockWas", false), phone = so.str("phone") ?: "",
            phoneHad = so.optJSONArray("phoneHad")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet(), toMove = so.optJSONArray("toMove")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet(), laterAuto = so.optBoolean("laterAuto", false), noRecAsk = so.optJSONArray("noRecAsk").let { a -> if (a == null) emptySet() else (0 until a.length()).map { a.optString(it) }.filter { it.isNotEmpty() }.toSet() },
            limitCountsRecurring = if (so.has("limitRec2")) so.optBoolean("limitRec2", def.limitCountsRecurring) else true,
            limitRecAsk = if (so.has("limitRec2")) so.optBoolean("limitRecAsk", false) else so.has("limitRec") && !so.optBoolean("limitRec", false),
            barRecColor = so.optLong("barRec", def.barRecColor), barSpentColor = so.optLong("barSpent", def.barSpentColor),
            limitMode = enumOr(so.str("limitMode"), def.limitMode), keepCents = so.optLong("keep", def.keepCents),
            setupDone = so.optBoolean("setupDone", true),
            // A new key: the first version of this switch was on by default, now it starts off.
            plusRemembers = so.optBoolean("plusRemembers2", false),
            cashBillsCard = so.optBoolean("cashBillsCard", true), guessMode = enumOr(so.str("guessMode"), GuessMode.ASK),
            plusFollowsPage = so.optBoolean("plusFollowsPage", true), recurringInBudget = so.optBoolean("recurringInBudget", false),
            views = so.optJSONObject("views")?.let { v -> ViewPrefs(
                remember = v.optBoolean("remember", false),
                pins = v.optJSONArray("pins")?.let { a -> (0 until a.length()).mapNotNull { a.optString(it).takeIf { k -> k in Views.ALL } }.toSet() } ?: emptySet(),
                defaults = v.optJSONObject("defaults")?.let { o -> o.keys().asSequence().filter { it in Views.ALL }.mapNotNull { k -> o.optInt(k, -1).takeIf { it in Views.defaultChoices(k) }?.let { k to it } }.toMap() } ?: emptyMap(),
            ) } ?: ViewPrefs(),
            lastKind = enumOr<TxKind>(so.str("lastKind"), TxKind.OUT).takeIf { it in listOf(TxKind.OUT, TxKind.IN, TxKind.MOVE, TxKind.LEND) } ?: TxKind.OUT,
            comingStyle = enumOr(so.str("comingStyle"), def.comingStyle), recurringTotalStyle = enumOr(so.str("recTotal"), def.recurringTotalStyle),
            moneySummaryStyle = enumOr(so.str("moneySummary"), def.moneySummaryStyle), moneyListStyle = enumOr(so.str("moneyList"), def.moneyListStyle),
            recentAccount = so.optBoolean("recentAccount", false), colorAcctIcons = so.optBoolean("colorAcctIcons", false), colorCatIcons = so.optBoolean("colorCatIcons", false), catIconStyle = enumOr(so.str("catIconStyle"), def.catIconStyle), widgetClear = so.optBoolean("widgetClear", false), inColor = if (so.str("inColor") == "BLUE") InColor.GREY else enumOr(so.str("inColor"), def.inColor), outColor = enumOr(so.str("outColor"), def.outColor),
            paidStyle = enumOr(so.str("paidStyle"), def.paidStyle), currency = so.str("currency") ?: def.currency, language = enumOr(so.str("language"), def.language),
            rates = so.optJSONObject("rates")?.let { o -> o.keys().asSequence().mapNotNull { k -> o.optDouble(k, 0.0).takeIf { it > 0 && it.isFinite() }?.let { k to it } }.toMap() } ?: emptyMap(),
            lastForeign = so.str("lastForeign"),
            plusStart = enumOr(so.str("plusStart"), def.plusStart), plusFixed = so.str("plusFixed")?.takeIf { Currency.known(it) }, lastPicked = so.str("lastPicked")?.takeIf { Currency.known(it) },
            multiCurrency = so.optBoolean("multiCurrency", false), liveRates = so.optBoolean("liveRates", false), cryptoMode = so.str("cryptoMode")?.let { m -> CryptoMode.values().firstOrNull { it.name == m } }, ratesDate = so.str("ratesDate"), ratesFetched = so.str("ratesFetched"), backupHistory = so.optBoolean("backupHistory", true), backupMonth = so.optBoolean("backupMonth", true), backupReceipts = so.optBoolean("backupReceipts", true), safetyOn = so.optBoolean("safetyOn", true), safetyEvery = so.optInt("safetyEvery", 7).takeIf { it in listOf(1, 7, 30) } ?: 7, safetyKeep = so.optInt("safetyKeep", 7).coerceIn(1, 60), safetyScope = so.optInt("safetyScope", 0).coerceIn(0, 2), backupRemind = so.optInt("backupRemind", 30).takeIf { it in listOf(0, 7, 30) } ?: 30, lastBackupAt = so.str("lastBackupAt"),
            fxRecurring = so.optBoolean("fxRecurring", false), fxLent = so.optBoolean("fxLent", false), fxMove = so.optBoolean("fxMove", false),
            ratesTyped = so.optJSONObject("ratesTyped")?.let { o -> o.keys().asSequence().mapNotNull { k -> o.optString(k).takeIf { it.isNotEmpty() }?.let { k to it } }.toMap() } ?: emptyMap(),
            rateOldMonths = so.optInt("rateOldMonths", 1).takeIf { it in listOf(0, 1, 3) } ?: 1,
            pinnedRates = so.optJSONArray("pinnedRates")?.let { a -> (0 until a.length()).mapNotNull { a.optString(it).takeIf { s -> s.isNotEmpty() } }.toSet() } ?: emptySet(),
            quickCurrencies = so.optJSONArray("quickCurrencies")?.let { a -> (0 until a.length()).mapNotNull { a.optString(it).takeIf { s -> Currency.known(s) } }.toSet() } ?: emptySet(),
            overColor = enumOr(so.str("overColor"), def.overColor), minusColor = enumOr(so.str("minusColor"), def.minusColor),
            showIn = so.str("showIn")?.takeIf { Currency.known(it) }, plusFollowsShown = so.optBoolean("plusFollowsShown", true), plusMoreOpen = so.optBoolean("plusMoreOpen", false), tourSeen = so.optBoolean("tourSeen", true), dateStyle = so.str("dateStyle")?.takeIf { it in listOf("dmy", "mdy", "name") }, country = so.str("country")?.uppercase()?.takeIf { it.length == 2 }, numStyle = so.str("numStyle")?.takeIf { it in Region.STYLES }, weekStart = so.str("weekStart")?.takeIf { it == "mon" || it == "sun" }, clock24 = if (so.has("clock24") && !so.isNull("clock24")) so.optBoolean("clock24") else null, calcTravel = so.optBoolean("calcTravel", false), calcHome = so.optBoolean("calcHome", false), calcList = so.optBoolean("calcList", false),
            calcFrom = so.str("calcFrom")?.takeIf { Currency.known(it) }, calcTo = so.str("calcTo")?.takeIf { Currency.known(it) },
            remindOn = so.optBoolean("remindOn", true), remindDays = so.optInt("remindDays", 1).takeIf { it in listOf(0, 1, 3) } ?: 1, remindIncome = so.optBoolean("remindIncome", false), remindAt = so.optInt("remindAt", 540).coerceIn(0, 1439),
            shortLater = so.optJSONArray("shortLater")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList(), payCards = so.optBoolean("payCards", false), documents = so.optBoolean("documents", false),
            payApps = so.optJSONArray("payApps")?.let { a -> (0 until a.length()).mapNotNull { a.optString(it).takeIf { s -> s.isNotEmpty() } }.distinct() } ?: emptyList(),
            budgetWarnOn = so.optBoolean("warnOn", true), budgetWarnAt = so.optInt("warnAt", 0).takeIf { it in listOf(0, 80, 100) } ?: 0, budgetWarnCats = so.optBoolean("warnCats", false),
            autoBackupOn = so.optBoolean("abOn", false), autoBackupUri = so.str("abUri"), autoBackupFolder = so.str("abName"),
            healthIgnored = so.optJSONArray("healthNot")?.let { a -> (0 until a.length()).mapNotNull { a.optString(it).takeIf { s -> s.isNotEmpty() } }.toSet() } ?: emptySet(),
            tripCurrency = so.str("tripCurrency")?.takeIf { Currency.known(it) }, fxStyle = enumOr(so.str("fxStyle"), def.fxStyle),
            currencies = so.optJSONArray("currencies")?.let { a -> (0 until a.length()).mapNotNull { a.optString(it).takeIf { s -> s.isNotEmpty() } }.toSet() } ?: emptySet(),
            travelMode = so.optBoolean("travel", false), travelSavingsStart = so.optLong("travelStart"),
            travelBudgetCents = so.optLong("tripBudget").coerceAtLeast(0), tripBudgetOn = so.optBoolean("tripBudgetOn", so.optLong("tripBudget") > 0), travelStartDate = so.str("tripStart")?.let { runCatching { day(it) }.getOrNull() },
            tripUntil = so.str("tripUntil")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }, tripName = so.optString("tripName"), restTo = so.str("restTo"),
            tripUses = so.optJSONArray("tripUses")?.let { a -> (0 until a.length()).mapNotNull { a.optString(it).takeIf { s -> s.isNotEmpty() } } },
            lastSaveCents = so.optLong("lastSave"), lastSaveTo = so.str("lastSaveTo"), savingsGoalCents = so.optLong("goal", def.savingsGoalCents),
            defaultAccountId = so.optString("defaultAcct", def.defaultAccountId).takeIf { id -> accounts.any { it.id == id } } ?: accounts.first().id
        ).let { st ->
            // Settings › Look › Style: the picked style while its settings are all in place; older files get the style they match.
            val look = so.str("look")?.let { n -> LookStyle.entries.firstOrNull { it.name == n } }
            st.copy(lookStyle = if (look != null) LookStyles.current(st.copy(lookStyle = look)) else LookStyles.matching(st))
        }
        val hidden = HashSet<String>()
        o.optJSONArray("hidden")?.let { for (i in 0 until it.length()) it.opt(i)?.let { v -> hidden.add(v.toString()) } }
        val learned = HashMap<String, String>()
        o.optJSONObject("learned")?.let { lo -> lo.keys().forEach { k -> lo.opt(k)?.let { v -> learned[k] = v.toString() } } }
        val uniqueTxs = txs.distinctBy { it.id }
        c.skipped += txs.size - uniqueTxs.size
        // Every id ("12", "o13", "p14", "r15", "s16", "a17", "c18") comes from the same counter.
        val loans = o.optJSONArray("loans").list(c) { x ->
            Loan(x.getString("id"), x.optString("name"), x.optLong("total").coerceAtLeast(0), x.getLong("open").coerceAtLeast(0), x.optLong("after"),
                x.optDouble("rate", 0.0).takeIf { it.isFinite() }?.coerceIn(0.0, 100.0) ?: 0.0, x.str("rec"), x.optString("icon", "bank"))
        }.distinctBy { it.id }
        val things = o.optJSONArray("things").list(c) { x ->
            Thing(x.getString("id"), x.optString("name"), x.getLong("value").coerceAtLeast(0), day(x.getString("on")), x.optString("icon", "tag"))
        }.distinctBy { it.id }
        val trips = o.optJSONArray("trips").list(c) { x ->
            PastTrip(x.getString("id"), x.optString("name"), day(x.getString("from")), day(x.getString("to")), x.getLong("cents").coerceAtLeast(0),
                x.optJSONArray("parts").list(c) { p -> p.getString("cat") to p.getLong("cents") })
        }.distinctBy { it.id }
        val numbers = uniqueTxs.map { it.id } +
            (owed.map { it.id } + planned.map { it.id } + goals.map { it.id } + cards.map { it.id } + recurring.map { it.id } + accounts.map { it.id } +
                categories.map { it.id } + loans.map { it.id } + things.map { it.id } + trips.map { it.id } + accounts.flatMap { a -> a.stocks.map { it.id } })
                .mapNotNull { it.drop(1).toLongOrNull() }
        val maxId = (numbers + 0L).max()
        val data = WalletData(
            accounts, categories, uniqueTxs, recurring, planned, owed, settings, hidden, learned,
            lastSeenMonth = o.str("lastSeenMonth") ?: MonthKey.of(today),
            nextId = maxOf(o.optLong("nextId", 1), maxId + 1),
            goals = goals,
            cards = cards,
            favs = favs,
            loans = loans, things = things, trips = trips,
            trash = Counter().let { tc -> o.optJSONArray("trash").list(tc) { x ->
                Trashed(day(x.getString("on")), x.optJSONArray("txs").list(tc) { readTx(it) }, x.optJSONArray("planned").list(tc) { readPlanned(it) }, x.optJSONArray("owed").list(tc) { readOwed(it) },
                    x.optJSONArray("recurring").list(tc) { readRecurring(it) }, x.optJSONArray("refunds")?.let { a -> (0 until a.length()).map { a.optLong(it) } } ?: emptyList(),
                    x.optJSONArray("parts")?.let { a -> (0 until a.length()).map { a.optLong(it) } } ?: emptyList())
            } },
            restDone = o.optJSONObject("restDone")?.let { r -> RestDone(r.optString("month"), r.optLong("cents"), r.optString("to"), r.optJSONArray("txs")?.let { a -> (0 until a.length()).map { a.optLong(it) } } ?: emptyList()) },
            bankRules = o.optJSONObject("bankRules")?.let { m -> m.keys().asSequence().mapNotNull { k -> m.optJSONObject(k)?.let { r -> k to BankRule(r.optString("name"), r.str("cat"), r.str("move")) } }.toMap() } ?: emptyMap(),
            freshStart = o.optJSONObject("freshStart")?.let { f -> runCatching { FreshStart(java.time.LocalDate.parse(f.getString("date")), f.optLong("last")) }.getOrNull() },
            oldLimits = o.optJSONArray("oldLimits").list(c) { l ->
                OldLimits(java.time.YearMonth.parse(l.getString("until")), l.optLong("limit").coerceAtLeast(0),
                    l.optJSONObject("cats")?.let { j -> j.keys().asSequence().associateWith { k -> j.optLong(k) }.filterValues { it > 0 } } ?: emptyMap(),
                    enumOr(l.str("mode"), LimitMode.SPEND), l.optLong("keep"), l.optBoolean("rec", true))
            }.distinctBy { it.until }.sortedBy { it.until },
            share = o.optJSONObject("share")?.let { runCatching { ShareJson.read(it) }.getOrNull() },
            pastShare = o.optJSONObject("pastShare")?.let { runCatching { ShareJson.read(it) }.getOrNull() },
            inSorted = o.optJSONObject("inSorted")?.let { m -> m.keys().asSequence().associateWith { k -> m.optString(k) } } ?: emptyMap()
        )
        // Data from before money-in categories: add them and sort older received money once.
        // Then the simpler list (10 Dec): Cashback & bonus and Other money in go, Salary is Income again.
        val sorted = when {
            !so.optBoolean("moneyIn", false) -> MoneyIn.migrate(data)
            !so.optBoolean("moneyIn2", false) -> MoneyIn.simplify(data)
            else -> data
        }.let { if (so.optBoolean("cats3", false)) it else Cats.migrate(it) }
        // Entries of deleted goals that mark no money any more go (13 Dec, 3 A).
        return Report(Goals.dropLeftovers(Saving.migrate(Goals.migrateMonthly(sorted))), c.skipped)
    }
}
