package app.simplewallet.core

import java.time.LocalDate

/** All money is stored in euro cents to avoid floating point errors. */
typealias Cents = Long

enum class TxKind {
    /** Spending. Counts against the monthly limit. */
    OUT,
    /** Income. */
    IN,
    /** Between two of your accounts. Never spending. */
    MOVE,
    /** Money lent to someone. Leaves the account, but is not spending. */
    LEND,
    /** A lent amount coming back. */
    REPAY,
    /** Setting money aside inside an account (amount may be negative = taken out). No balance effect. */
    SAVE,
    /** Balance correction (signed). */
    ADJ,
    /** A recurring or planned payment. Leaves the account, but is not part of the spending limit. */
    BILL,
    /**
     * Money put into a goal ([Tx.sourceId] = the goal's id), signed: positive leaves the account and is then only
     * in the goal (not in any balance or the total), negative comes back. Not spending.
     */
    GOAL,
    /**
     * A buy or sale of shares in a depot ([Tx.trade]), signed: positive is money into the depot's cash (a sale,
     * after fee and tax), negative money out of it (a buy, with its fee). Neither spending nor money in; its fee
     * and tax count as spending (Fees & bank, Taxes paid).
     */
    TRADE
}

/** How an account counts towards savings. */
enum class SavingsMode {
    /** Everyday account with an optional saved part set aside inside it. */
    PART,
    /** The whole account is savings. */
    WHOLE,
    /** Never counts as savings (e.g. a depot). */
    NONE
}

enum class AccountKind {
    BANK, CASH, DEPOT,
    /** A credit card: its balance is 0 or below (what you owe) and it is paid off from [Account.payFromId]. */
    CARD
}

data class Stock(
    val id: String,
    val name: String,
    val shares: Double,
    val priceCents: Cents,
    /** Online quote symbol, e.g. "MSF.DE" (Yahoo Finance). Null for a stock you only price yourself. */
    val symbol: String? = null,
    /** Where that listing trades, e.g. "XETRA". */
    val exchange: String? = null,
    /** When the price last came from online (local "2026-12-10T08:00"); null once you type your own. */
    val priceAt: String? = null,
    /** The price at [priceAt] was typed by you; the next online price (a newer one) replaces it. */
    val priceTyped: Boolean = false,
    /** What you paid for the shares you hold now, fees included (average cost); 0 = not known, so no gain is shown. */
    val costCents: Cents = 0,
    /**
     * Last year's dividends from online (15 Dec pick 2A): what one share paid last time in the depot's currency,
     * before tax ([divPerShare], 0 = pays none or unknown), on which day ([divLast], the ex-day) and how many months
     * apart the payments are ([divEvery], 0 = unknown).
     */
    val divPerShare: Cents = 0,
    val divLast: java.time.LocalDate? = null,
    val divEvery: Int = 0,
    /** A coin (15 Dec crypto picks), not a share: amounts up to 8 decimals, its short name in [ticker] ("BTC"). */
    val coin: Boolean = false,
    val ticker: String? = null,
    /** Change over the last 24 hours in percent, from online (pick 4A); null = not known. */
    val change24: Double? = null,
    /** Price alerts (pick 14A) in the account's currency: tell me once the price is at or above / at or below; 0 = off. */
    val alertAbove: Cents = 0,
    val alertBelow: Cents = 0,
    /** The exact price in cents when it isn't a whole cent (a coin at 0,1249 €); used only while it rounds to [priceCents]. */
    val priceFine: Double? = null
) {
    /** The price in cents, with the parts of a cent when they are known. */
    val price: Double get() = priceFine?.takeIf { it.isFinite() && it > 0 && Math.round(it) == priceCents } ?: priceCents.toDouble()
    val valueCents: Cents get() = Math.round(shares * price)
}

data class Account(
    val id: String,
    val name: String,
    val kind: AccountKind = AccountKind.BANK,
    val savings: SavingsMode = SavingsMode.PART,
    /** Balance before the first transaction. For a depot this is the cash in the depot. */
    val openingCents: Cents = 0,
    /** Saved part at the start (for PART accounts). */
    val openingSavedCents: Cents = 0,
    val stocks: List<Stock> = emptyList(),
    val showOnHome: Boolean = true,
    /** Archived: hidden from lists and pickers, history kept (only empty accounts). */
    val archived: Boolean = false,
    /** Locked accounts are not for spending: they never count towards what you can spend (except in travel mode). */
    val locked: Boolean = savings == SavingsMode.WHOLE || kind == AccountKind.DEPOT,
    /** For a card: the account that pays it off. */
    val payFromId: String? = null,
    /** For a card: day of the month it is paid off in full by itself (0 = only by hand). */
    val payDay: Int = 0,
    /** For a card: the last month (yyyy-MM) it was paid off by itself. */
    val paidMonth: String? = null,
    /** For cash: how many of each bill and coin (value in cents -> count), in the "to spend" and "saved" pockets. */
    val cashSpend: Map<Int, Int> = emptyMap(),
    val cashSaved: Map<Int, Int> = emptyMap(),
    /** When the cash was last counted (counting is optional; spending on + doesn't change the counts). */
    val cashCountedOn: LocalDate? = null,
    /** For cash: Count my cash starts from the last count (true) or from 0 every time (false). */
    val cashKeepCount: Boolean = true,
    /**
     * The currency this account is kept in, null = the main currency. Its opening amounts, saved part, cash
     * counts and stock prices are in this currency; totals convert it with the saved rate.
     */
    val currency: String? = null,
    /** Fee in percent the bank or card adds to payments in another currency (e.g. 1.75). */
    val feePercent: Double = 0.0,
    /** Shared with the partner's phone (pick 12b B): the same id on both phones; null = only on this phone. */
    val shareId: String? = null,
    /** Made on this phone by a partner sync (a copy of the partner's account), not by this phone. */
    val fromPartner: Boolean = false,
    /** For cash: the app fixed the count by guessing after a change it couldn't follow (audit 4 pick 18B); a count clears it. */
    val cashGuessed: Boolean = false,
    /** For a depot: the yearly tax-free allowance (Sparerpauschbetrag, pick 5A) in the main currency; null = 1.000 € in euros, 0 = off. */
    val allowanceCents: Cents? = null,
    /** For cash: Later on Home's "Count your cash?" card (pick 9A) hides it until this day. */
    val cashNudgeAfter: LocalDate? = null,
    /**
     * A crypto account (15 Dec pick 1C): a depot whose holdings are coins, with Send, Swap and Reward. [coinsOnly]
     * (pick 2B) is your own wallet: coins only, no euro part shown.
     */
    val crypto: Boolean = false,
    val coinsOnly: Boolean = false,
    /** For cash: "Never ask for this cash" (25 Dec pick 61 A): neither which bills nor to count it, until it is counted. */
    val neverCount: Boolean = false,
    /** Last time the balance was the bank's (25 Dec pick 60 A), and whether Home asks once a month. */
    val matchedOn: LocalDate? = null,
    val askMatch: Boolean = true,
    /** For a card paid off by itself: the day its statement ends (25 Dec pick 65 A); 0 = everything is taken. See [CardBill]. */
    val statementDay: Int = 0,
    /** "Counts to my total" is off (25 Dec pick 68 A): not your money, so in no total, budget or free money. */
    val notMine: Boolean = false
) {
    /** True once the cash has been counted bill by bill. */
    val cashCounted: Boolean get() = cashSpend.isNotEmpty() || cashSaved.isNotEmpty()
    val icon: String
        get() = when {
            kind == AccountKind.CASH -> "cash"
            crypto -> "coin"
            kind == AccountKind.DEPOT -> "trend"
            kind == AccountKind.CARD -> "card"
            savings == SavingsMode.WHOLE -> "piggy"
            else -> "card"
        }
}

data class Category(
    val id: String,
    val name: String,
    val color: Long,
    val icon: String,
    val limitCents: Cents = 0,
    /** A money-in category (Salary, Tax back, Gift…): for received money, never spending. */
    val isIncome: Boolean = false,
    /** For a money-in category: counts as income (Salary, Benefits); the others are "other money in". */
    val asIncome: Boolean = false,
    /** Only for spending (Gifts given, Taxes paid): never offered for received money. Money-in ones are only for received money. */
    val spendOnly: Boolean = false,
    /** Shown on + when spending. Off only hides it there: old entries, Budget and Chart keep it. */
    val onSpent: Boolean = true,
    /** Shown on + when receiving. */
    val onReceived: Boolean = true,
    /** "Keep what's left for next month" (25 Dec pick 55 A): on since this budget month (yyyy-MM); null = off. */
    val keepSince: String? = null
)

/**
 * An amount in another currency: [cents] of [code] (a yen counts as 100, like everywhere), and the rate used,
 * as how much of [code] one unit of the main currency bought (1 € = 1,08 $ -> 1.08).
 */
data class Fx(val code: String, val cents: Cents, val rate: Double, /** Card fee added on top, in the main currency (part of the entry's amount). */ val feeCents: Cents = 0)

data class Tx(
    val id: Long,
    val kind: TxKind,
    /** Positive for every kind except ADJ and SAVE, which are signed. */
    val amountCents: Cents,
    val title: String,
    val accountId: String,
    val date: LocalDate,
    val categoryId: String? = null,
    val toAccountId: String? = null,
    /** Link to the owed entry, planned payment or recurring payment this came from. */
    val sourceId: String? = null,
    /**
     * Paid or received in another currency (or touching an account kept in one): the amount there and the rate.
     * [amountCents] is always the value in the main currency. For a move, it is the amount on the side whose
     * account is in [Fx.code].
     */
    val fx: Fx? = null,
    /** A move touching two other currencies: the amount in the one [fx] doesn't cover. */
    val toFx: Fx? = null,
    /** Cash only: the bills and coins this entry moved ([Cash.applyBills]); null = not tracked (older entries, banks). */
    val bills: CashBills? = null,
    /** A buy or sale ([TxKind.TRADE]), or the stock a dividend ([TxKind.IN]) came from. */
    val trade: Trade? = null,
    /** A note of your own, shown under the name (14 Dec pick 1B). */
    val memo: String = "",
    /** Tags across categories, e.g. "Italien 2027" (pick 6A). */
    val tags: List<String> = emptyList(),
    /** A receipt photo: a file name in the app's receipts folder (pick 2A). */
    val photo: String? = null,
    /** Reminders set on the receipt (25 Dec pick 120 A). */
    val care: Care? = null,
    /** Parts of one payment split over categories share this id (pick 15A): the id of the first part. */
    val group: Long? = null,
    /** A refund ([TxKind.IN] money back): the id of the purchase it came back for (14 Dec pick 3A). */
    val refundOf: Long? = null,
    /** An entry that came from the partner's phone (pick 12): its id there ("<phone>:<id>"); null = made here. */
    val sid: String? = null,
    /** From the partner, shown but not changeable here (e.g. their move to an account that isn't shared). */
    val ro: Boolean = false,
    /** A shared payment (a bill, or a spending paid for several people, pick 41A): who pays which part of it, kept with the entry so later changes never move the past. */
    val shares: List<Share> = emptyList(),
    /** "Count in my budget" is off (25 Dec pick 69 A): it leaves the account, but not your limit. */
    val noBudget: Boolean = false
) {
    /** What this payment cost you: the amount less everyone else's part. */
    val myCents: Cents get() = if (shares.isEmpty()) amountCents else kotlin.math.max(0, amountCents - shares.sumOf { it.amountCents })
}

/**
 * One trade of a stock in a depot. [shares] is signed (+ bought, − sold; 0 for a dividend). [priceCents] is the price
 * per share, [feeCents] and [taxCents] what the broker took, and [costCents] the buy cost that left with the sold
 * shares (to put back if the sale is deleted). All in the depot's own currency.
 */
data class Trade(
    val stockId: String,
    val shares: Double = 0.0,
    val priceCents: Cents = 0,
    val feeCents: Cents = 0,
    val taxCents: Cents = 0,
    val costCents: Cents = 0,
    /** A split (15 Dec pick 4A): each old share became this many (e.g. 4.0); [shares] are the shares it added. 0 = no split. */
    val split: Double = 0.0,
    /**
     * Coins (15 Dec crypto picks): what kind of coin move this is: "send" (to your own account, [link] is the arriving
     * entry), "recv", "gift" (sent to someone else, [valueCents] counts as spending), "swap" / "swapin" (pick 8A),
     * "reward" (staking, pick 9A). Null = a plain buy or sale.
     */
    val move: String? = null,
    /** What coins that arrive cost (a send's or swap's coins), for the gain; 0 = use the entry's amount. */
    val costIn: Cents = 0,
    /** What coins that left were worth (swap, gift), for the gain and the tax year. */
    val valueCents: Cents = 0,
    /** A fee paid in coins (pick 6A); its worth is in [feeCents]. */
    val feeCoins: Double = 0.0,
    /** The entry that belongs to this one (send ↔ recv, swap ↔ swapin, reward money ↔ reward coins); deleting one deletes both. */
    val link: Long = 0
)

/** How sure the app is about an entry's bills: you picked them, it guessed them (check on Home), or none yet. */
enum class BillsMark { OK, GUESS, NONE }

/** Settings › When the app guesses bills: ask right away (a short pop-up), only show them on Home, or trust the guess. */
enum class GuessMode { ASK, HOME, TRUST }

/** How coins get their prices: AUTO (on opening the app, at most every 15 minutes, and each morning), TAP (only ↻), OFF (typed, never online). */
enum class CryptoMode { AUTO, TAP, OFF }

/**
 * The bills and coins of one cash entry, as counts per piece (in cents). [paid] is what went the entry's way (out
 * for spending, in for money received), [change] what came back the other way (the change you got at the till).
 */
data class CashBills(val paid: Map<Int, Int> = emptyMap(), val change: Map<Int, Int> = emptyMap(), val mark: BillsMark = BillsMark.OK) {
    val missing: Boolean get() = mark != BillsMark.OK
}

enum class RepeatUnit { WEEK, MONTH, YEAR }

data class Recurring(
    val id: String,
    val name: String,
    val amountCents: Cents,
    val every: Int,
    val unit: RepeatUnit,
    val nextDate: LocalDate,
    val accountId: String,
    val color: Long,
    val note: String = "",
    val startDate: LocalDate = nextDate,
    /** Money coming in (e.g. a paycheck) instead of a payment. */
    val income: Boolean = false,
    /** For income: how much of each payment goes to savings, and where to. */
    val saveCents: Cents = 0,
    val saveTo: String? = null,
    /** Billed in another currency: [amountCents] is in it and is converted at the rate of the day it is paid. */
    val currency: String? = null,
    /** Paused: the next date it had before pausing (null = not paused). Payments in the pause are not booked. */
    val pausedNext: LocalDate? = null,
    /** Its category: a spending one for a payment, a money-in one for money coming in. Null = none picked. */
    val categoryId: String? = null,
    /** A payment shared with others (Spotify Family): each person's part becomes money they owe you each time it's paid. */
    val shares: List<Share> = emptyList(),
    /**
     * "Ask me first": a due payment is not booked by itself; it waits on Home ("Did it arrive?") until you say
     * it did (see [AskFirst]). New money in starts with it on, payments with it off.
     */
    val ask: Boolean = false,
    /** "Not yet" was tapped: Home doesn't ask again before this day. */
    val askAgain: LocalDate? = null,
    /** A savings plan (Sparplan): each time, the money moves to [depotId] and buys this stock at its latest price. */
    val stockId: String? = null,
    val depotId: String? = null,
    /** For a savings plan: the broker's fee per run in the depot's currency (pick 7A); it goes to Fees & bank. */
    val planFeeCents: Cents = 0,
    /** Contract (14 Dec pick 9B): when the minimum term ends (null = no contract), the notice period, and how long it runs on if not cancelled. */
    val contractEnd: LocalDate? = null,
    val notice: Int = 0,
    val noticeUnit: RepeatUnit = RepeatUnit.MONTH,
    val renewMonths: Int = 12,
    /** The last day it can be booked on: the end of the month you picked (22 Dec pick 1C/2A). Null = no end. See [Life]. */
    val endDate: LocalDate? = null,
    /** The heads-up on Home was put away with OK for this end date. */
    val endSeen: LocalDate? = null,
    /** A pause from this day (may be later), up to [pauseUntil]; null there = until you restart it (pick 4A). */
    val pauseFrom: LocalDate? = null,
    val pauseUntil: LocalDate? = null,
    /** "Add new" on an ending one (pick 8A): the one it comes after; it counts per month only from its first month. */
    val follows: String? = null,
    /** Goal id -> amount, waiting until the one it follows has ended (see [Life.handOver]). */
    val takeGoals: Map<String, Cents> = emptyMap(),
    /** "New amount later" (25 Dec pick 28B): from this day on it is [laterCents]; what was booked before stays as it was. */
    val laterFrom: LocalDate? = null,
    val laterCents: Cents = 0,
    /** Free trial (pick 33A): free up to and including this day; [nextDate] is the first day that costs. */
    val freeUntil: LocalDate? = null,
    /** A standing move between your own accounts (pick 35A): goes to this account and is never spending. */
    val moveTo: String? = null
) {
    val isMove: Boolean get() = moveTo != null
}

/** One person's part of a shared recurring payment. */
data class Share(val name: String, val amountCents: Cents)

/** A one-time payment you plan to make (e.g. "Something for Papa"). */
data class Planned(
    val id: String,
    val name: String,
    val amountCents: Cents,
    val date: LocalDate? = null,
    val accountId: String,
    val done: Boolean = false,
    /** Set for a planned purchase: paying it books spending in this category instead of a bill. */
    val categoryId: String? = null,
    /** Once a part was paid: the whole amount it started with; [amountCents] is then what is still open. 0 = never part paid. */
    val totalCents: Cents = 0,
    /**
     * The entry it becomes when it's done, as typed on + (25 Dec pick 7A): kind (spending, a move, money lent), note,
     * tags, receipt and foreign amount. Its name, amount, account, day and category are the ones above. Null = a plain one.
     */
    val draft: Tx? = null,
    /** The other parts of a split payment: category and amount. */
    val split: List<Pair<String, Cents>> = emptyList(),
    /**
     * Whether its money is held back until it's paid (30 Dec pick 1B); null = as usual: yes with a date, no without one
     * ([Ledger.held]). Held back means from the month of its date on, or at once without a date.
     */
    val hold: Boolean? = null,
    /** Without a date: since when, and when you last said it's still planned ([NoDate]). */
    val since: LocalDate? = null,
    val asked: LocalDate? = null
) {
    /** What it is once done: spending, a move between your accounts or money lent. */
    val kind: TxKind get() = draft?.kind ?: if (categoryId == null) TxKind.BILL else TxKind.OUT
}

/** Money someone owes you, or money you expect (tax refund). */
data class Owed(
    val id: String,
    val name: String,
    val amountCents: Cents,
    val accountId: String,
    /** True when it comes from lending: paying back is not income. */
    val lent: Boolean,
    val note: String = "",
    val since: LocalDate,
    val done: Boolean = false,
    /** When you expect to get it; null = no set date. */
    val expected: LocalDate? = null,
    /** Its category when it arrives: a spending one for a refund, a money-in one (Tax back…) otherwise. */
    val refundCat: String? = null,
    /** A part of a shared payment: the payment's entry. */
    val txId: Long? = null,
    /** Lent in another currency: that much comes back, whatever the rate does meanwhile. */
    val fx: Fx? = null,
    /** An expected refund: the purchase it is for. */
    val refundOf: Long? = null,
    /** Expected money typed on +: its note, tags and receipt, kept for the entry it becomes ([Planned.draft]). */
    val draft: Tx? = null,
    /** A deposit you paid and get back (25 Dec pick 14A); [note] says who has it. Always [lent] too. */
    val deposit: Boolean = false,
    /** Lent until [expected] (pick 45A): the day Home already told you about. */
    val lateSeen: LocalDate? = null
)

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class HomeShows { BOTH, TOTAL, ACCOUNTS }
enum class Rounding { EXACT, EURO, TEN, HUNDRED }

/** Look choices in Settings. The first entry of each is the default. */
enum class ComingStyle { TILES, COMPACT, DATES }
enum class RecurringTotalStyle { TILES, SPLIT, DAYS30 }
enum class MoneySummaryStyle { TILES, SPLIT }
enum class MoneyListStyle { BUTTONS, TICK }

/** The "paid" / "got it" button in a planned payment or money owed: amount in brackets, or a second line saying what happens. */
enum class PaidStyle { BRACKETS, TWO_LINES }

/** How category icons are drawn: solid shapes in the category colour, or 3D pictures on a tile in that colour. */
enum class CatIconStyle { SOLID, PICTURE }

/** How an entry paid in another currency shows in lists: both amounts, or the main one with a small currency badge. */
enum class FxStyle { BOTH, BADGE }

/** Which currency a new entry on + starts in: main, the shown one ("Show amounts in"), the last one picked, or [Settings.plusFixed]. */
enum class PlusStart { MAIN, SHOWN, LAST, FIXED }

/** Colour for over budget, and for balances below 0 and card debt (each chosen in Settings). */
enum class WarnColor { PLAIN, GREY, RED }

/** App language. */
/** App languages (15 Dec pick 13A added ES, FR, IT, PL, PT, TR). */
enum class Lang { EN, DE, ES, FR, IT, PL, PT, TR }
/** Colour of money coming in and going out. */
enum class InColor { PLAIN, GREY, GREEN }
/** Colour of amounts made by a goal: white (plain text), grey, or a colour ([Settings.goalAmtColor]). */
enum class GoalAmtColor { PLAIN, GREY, COLOR }
/** Default goal amount colour: golden yellow. 0 means each goal's own colour. */
const val GOAL_GOLD: Long = 0xFFFBBF24L
enum class OutColor { PLAIN, GREY, RED }

/** Default colour of the recurring part of the Budget bar: purple. */
const val BAR_REC_DEFAULT: Long = 0xFF7C3AEDL

/** How the monthly budget is worked out. */
enum class LimitMode {
    /** A fixed amount you may spend each month. */
    SPEND,
    /** An amount of all your money you never want to go below; what you may spend is the rest. */
    KEEP
}

data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val accent: String = "cobalt",
    /** Your own accent colour (accent = "custom"): shade 0-360 and brightness 0-1. */
    val accentHue: Float = 140f,
    val accentBright: Float = 0.5f,
    val hideAmounts: Boolean = false,
    val recognise: Boolean = true,
    val homeShows: HomeShows = HomeShows.BOTH,
    /** Categories: most used first on + and in pickers (25 Dec pick 86 B); [catsFixed] = the ones dragged to a place, they stay there. */
    val catsByUse: Boolean = false,
    val catsFixed: Set<String> = emptySet(),
    /** The parts of Home in your order, and the ones switched off; empty and null = as built in ([HomeParts]). */
    val homeOrder: List<String> = emptyList(),
    val homeOff: Set<String>? = null,
    val showOwed: Boolean = true,
    /** Home: the small "money in goals" line under the total. */
    val homeGoals: Boolean = true,
    /** Rows made by a goal show their amount white, grey, or in a colour (Settings › Colours › Goal amounts). */
    val goalAmounts: GoalAmtColor = GoalAmtColor.GREY,
    /** The colour for [GoalAmtColor.COLOR]: golden by default, your own pick, or 0 = each goal's own colour. */
    val goalAmtColor: Long = GOAL_GOLD,
    val roundSmall: Rounding = Rounding.EXACT,
    val roundBig: Rounding = Rounding.EXACT,
    val limitMode: LimitMode = LimitMode.SPEND,
    val monthlyLimitCents: Cents = 100_000,
    /** "Spend up to" only: recurring payments of the month (paid and still due) also come off what is left (on by default since 14 Dec pick 1B). */
    val limitCountsRecurring: Boolean = true,
    /** Only in backup files: the app lock was on when the file was made, so a new phone can say that it is off there. */
    val lockWas: Boolean = false,
    /** The phone this wallet was last open on, what was in use there that no backup holds, and what a new phone still has to set up ([NewPhone]). */
    val phone: String = "",
    val phoneHad: Set<String> = emptySet(),
    val toMove: Set<String> = emptySet(),
    /** Counting recurring was turned on by the 14 Dec update: Budget asks once whether to raise the limit (pick 2A). */
    val limitRecAsk: Boolean = false,
    /** Budget card bar: the colour of the recurring part and of the everyday part (0 = grey). Settings › Customise › Colours. */
    val barRecColor: Long = BAR_REC_DEFAULT,
    val barSpentColor: Long = 0L,
    /** For [LimitMode.KEEP]: the least amount of money you want to keep in total. */
    val keepCents: Cents = 0,
    /** False until the first-start setup (accounts and limit) is done. */
    val setupDone: Boolean = true,
    val savingsGoalCents: Cents = 0,
    /** Travel mode: savings and locked accounts count as spendable. */
    val travelMode: Boolean = false,
    /** Savings when travel mode was turned on, to tell how much the trip used. */
    val travelSavingsStart: Cents = 0,
    /** Optional budget for the whole trip (0 = none) and the day travel mode was turned on. */
    /** Trip budget, in the trip currency (main currency when there is none). */
    val travelBudgetCents: Cents = 0,
    /** Travel mode › Trip budget switch (off by default). */
    val tripBudgetOn: Boolean = false,
    val travelStartDate: java.time.LocalDate? = null,
    /**
     * The set-aside money this trip uses ([Trip.sources] keys, picked when the trip starts). Null = a trip started
     * before this choice existed: all savings count, goal money stays (the old rule).
     */
    val tripUses: List<String>? = null,
    /** The trip's last day, if you gave one (25 Dec pick 77 A): Home asks then whether you're back. And its name. */
    val tripUntil: java.time.LocalDate? = null,
    val tripName: String = "",
    /** Where a month's rest goes by itself (pick 75 B): a goal's id, [MonthRest.SAVE], or null = ask. */
    val restTo: String? = null,
    /** The last split of received money, offered again next time. */
    val lastSaveCents: Cents = 0,
    val lastSaveTo: String? = null,
    /** + opens on the type you used last (Spent, Received, Move, Lent) instead of always Spent. */
    val plusRemembers: Boolean = false,
    /** Home shows a card while cash entries have no bills yet or guessed ones to check. */
    val cashBillsCard: Boolean = true,
    /** What happens when the app guesses the bills of a cash entry (pick 4A). */
    val guessMode: GuessMode = GuessMode.ASK,
    /** No longer used: + always logs spending. Kept so older files still read and write the same. */
    val plusFollowsPage: Boolean = true,
    /** Recurring payments and income are listed in the Budget tab instead of on their own page. */
    val recurringInBudget: Boolean = false,
    /** Settings › Screens: remember how you left each view, or start fresh from defaults (see [Views]). */
    val views: ViewPrefs = ViewPrefs(),
    val lastKind: TxKind = TxKind.OUT,
    /** Account used by default for new entries. */
    val defaultAccountId: String = "k1",
    val comingStyle: ComingStyle = ComingStyle.TILES,
    val recurringTotalStyle: RecurringTotalStyle = RecurringTotalStyle.TILES,
    val moneySummaryStyle: MoneySummaryStyle = MoneySummaryStyle.TILES,
    val moneyListStyle: MoneyListStyle = MoneyListStyle.BUTTONS,
    /** Recent shows the account under each amount. */
    val recentAccount: Boolean = false,
    /** Account / category icons on chips in their own colour instead of grey. */
    val colorAcctIcons: Boolean = false,
    val colorCatIcons: Boolean = false,
    /** Settings › Look › Category icons. */
    val catIconStyle: CatIconStyle = CatIconStyle.SOLID,
    /** Home-screen widgets on a see-through card, the wallpaper showing behind (14 Dec polish pick 3A). */
    val widgetClear: Boolean = false,
    val inColor: InColor = InColor.GREEN,
    val outColor: OutColor = OutColor.RED,
    val paidStyle: PaidStyle = PaidStyle.TWO_LINES,
    /** Currency code shown with every amount, see [Currency]. */
    val currency: String = "EUR",
    val language: Lang = Lang.EN,
    /** Rates for spending in other currencies: code -> how much of it one unit of the main currency buys. */
    val rates: Map<String, Double> = emptyMap(),
    /** The other currency last used on +, offered first next time. */
    val lastForeign: String? = null,
    /** New entries on + start in this; cash accounts and moves always use their accounts' currency. */
    val plusStart: PlusStart = PlusStart.SHOWN,
    /** The currency for [PlusStart.FIXED] (set in Settings or by holding the sign on +). */
    val plusFixed: String? = null,
    /** The currency last picked by hand on + (main included), for [PlusStart.LAST]. */
    val lastPicked: String? = null,
    /** Lets + take amounts in the other [currencies] you switched on. */
    val multiCurrency: Boolean = false,
    val currencies: Set<String> = emptySet(),
    /** Fetches today's rates for [currencies] when online; [ratesDate] is the day they are from. */
    val liveRates: Boolean = false,
    /** Coin prices (15 Dec pick 3 note): by themselves, only when you tap ↻, or typed by you; null = by themselves with Live data on, else on tap. */
    val cryptoMode: CryptoMode? = null,
    val ratesDate: String? = null,
    /** When rates were last fetched, as local date-time "2026-12-08T11:32". */
    val ratesFetched: String? = null,
    /** Off: backups leave out the history of single entries (privacy), see [Backup]. */
    val backupHistory: Boolean = true,
    /** Without history: still keep this month's entries (so the budget keeps what you spent). */
    val backupMonth: Boolean = true,
    /** Receipt photos go into backup files (audit 4 pick 19A); off keeps them only on this phone. */
    val backupReceipts: Boolean = true,
    /** Safety copies kept inside the app: on/off, every N days (1, 7, 30), how many to keep, and what goes in (0 all, 1 this month, 2 balances). */
    val safetyOn: Boolean = true,
    val safetyEvery: Int = 7,
    val safetyKeep: Int = 7,
    val safetyScope: Int = 0,
    /** Remind to make a real backup (file to Downloads, Drive, mail) after this many days without one; 0 = off. */
    val backupRemind: Int = 30,
    /** When a backup file was last made, as local date-time. */
    val lastBackupAt: String? = null,
    /**
     * "Back up by itself": a backup file once a week into a folder you picked ([autoBackupUri], a document tree
     * the app may write to; [autoBackupFolder] its name to show). How it went is kept on the phone, not here.
     */
    val autoBackupOn: Boolean = false,
    val autoBackupUri: String? = null,
    val autoBackupFolder: String? = null,
    /** "Check my data": problems (see [HealthIssue.key]) put off with "Not now" on Home. */
    val healthIgnored: Set<String> = emptySet(),
    /** Other currencies also for recurring payments, money lent and moves (each can be turned off). */
    val fxRecurring: Boolean = false,
    val fxLent: Boolean = false,
    val fxMove: Boolean = false,
    /** Travel mode's currency: + opens in it while travel mode is on. Null = none. */
    val tripCurrency: String? = null,
    val fxStyle: FxStyle = FxStyle.BOTH,
    /** Rates typed by hand: code -> when ("2026-12-08T12:58"). Live rates replace them unless [pinnedRates] keeps them. */
    val ratesTyped: Map<String, String> = emptyMap(),
    val pinnedRates: Set<String> = emptySet(),
    /** + asks about a rate older than this many months (typed, or fetched while live data is off); 0 = never. */
    val rateOldMonths: Int = 1,
    /** Quick buttons next to the main currency in Settings (a list of its own, apart from [currencies] on +). */
    val quickCurrencies: Set<String> = emptySet(),
    val overColor: WarnColor = WarnColor.RED,
    val minusColor: WarnColor = WarnColor.RED,
    /** Currency calculator: quick buttons on the Travel card and Home (both off by default), price list open, last picked currencies. */
    /** Show amounts in another currency (display only, at the saved rate); null = the main currency. */
    val showIn: String? = null,
    /** With [showIn] set, the + sheet compares with that currency (rate row, Add amount) instead of the main one. */
    val plusFollowsShown: Boolean = true,
    /** An entry for a later day books itself on that day; false: the app asks first (25 Dec pick 8A, remembers the last choice). */
    val laterAuto: Boolean = false,
    /** Names never to suggest for Recurring ("Never ask for Netflix", 25 Dec pick 9A+B), see [Typed]. */
    val noRecAsk: Set<String> = emptySet(),
    /** + sheet: the "More" row (currency, note, date, accounts, split) stays open once opened. */
    val plusMoreOpen: Boolean = false,
    /** The three-card tour after setup was shown (or skipped). Existing wallets without it count as seen. */
    val tourSeen: Boolean = false,
    /** How dates show: "dmy" 08.12., "mdy" 12/08, "name" 8 Dec; null follows the language (German dmy, English name). */
    val dateStyle: String? = null,
    /**
     * Where the user lives, as an ISO code ("DE", "FR", "US"); null = not known yet (filled from the phone on the
     * next start). Country rules such as the German tax helpers only show for their country (15 Dec pick 1A).
     */
    val country: String? = null,
    /** How numbers are written: "de" 1.240,50 · "en" 1,240.50 · "space" 1 240,50 (pick 5C); null = like the phone. */
    val numStyle: String? = null,
    /** First day of the week: "mon" or "sun" (pick 7B); null = like the phone. */
    val weekStart: String? = null,
    /** 24-hour clock (15:40) or 12-hour (3:40 PM) (pick 7B); null = like the phone. */
    val clock24: Boolean? = null,
    val calcTravel: Boolean = false,
    val calcHome: Boolean = false,
    val calcList: Boolean = false,
    val calcFrom: String? = null,
    val calcTo: String? = null,
    /** A notification before each payment (on by default), how many days early (0, 1 or 3), and for money you expect too. */
    val remindOn: Boolean = true,
    val remindDays: Int = 1,
    val remindIncome: Boolean = false,
    /** When the reminders come, in minutes after midnight (25 Dec pick 37A). */
    val remindAt: Int = 540,
    /** "Later" on the "an account won't cover a bill" card (pick 39A): "account|bill day|asks again on", newest last. */
    val shortLater: List<String> = emptyList(),
    /** Money tab › "Pay & cards": Pay buttons that open your tap-to-pay apps, and your loyalty cards (off by default). */
    val payCards: Boolean = false,
    /** Money tab › Documents: passport / licence photos, encrypted and kept only on this phone (13 Dec picks). Off by default. */
    val documents: Boolean = false,
    /** The pay apps added on the Money tab (package names), in the order their Pay buttons show. */
    val payApps: List<String> = emptyList(),
    /** Settings › Look › Style: the ready-made look picked (Calm is the default look), or Custom. See [LookStyles]. */
    val lookStyle: LookStyle = LookStyle.CALM,
    /** Budget warnings (Settings › Reminders): a note at 80 % and/or 100 % of the month's limit (0 both, 80, 100), and for category limits. */
    val budgetWarnOn: Boolean = true,
    val budgetWarnAt: Int = 0,
    val budgetWarnCats: Boolean = false,
    /** Budget month start (14 Dec pick 5B): 1 = calendar month, 2-28 = that day; see [BudgetPeriod]. */
    val monthStart: Int = 1,
    /** The month starts when the recurring salary is booked (follows it when it comes a few days early). */
    val monthStartPay: Boolean = false,
    /** Pure black background in dark mode (pick 17A). */
    val blackTheme: Boolean = false,
    /** Payments from banking app notifications wait on Home to be added (pick 11A); needs notification access. */
    val bankNotifs: Boolean = false
)

/**
 * A goal. Three kinds:
 * - Something to buy (no [accountId], not [monthly]): Put in moves money out of an account into the goal (GOAL
 *   entries); it is only in the goal until Spent. [potCents] is money from before goals held their own money
 *   (still in the accounts).
 * - Every month ([monthly]): filled by Put in the same way. Once reached (or with Move to keeping) the money goes
 *   back into keeping (the saved part) of [accountId], or of the accounts it came from; [keptCents] is what was
 *   kept in [keptMonth], and the goal asks only for the rest until the month ends.
 * - Savings account ([accountId], not [monthly]): progress is that account's savings; Put in moves money there.
 */
data class Goal(
    val id: String,
    val name: String,
    val targetCents: Cents,
    val by: LocalDate? = null,
    val accountId: String? = null,
    val potCents: Cents = 0,
    val color: Long = 0xFFF472B6,
    /**
     * "Save every month": counts what was saved this month and starts again each month. With [accountId] it
     * counts how much that account grew this month instead.
     */
    val monthly: Boolean = false,
    /** Monthly goal on an everyday + savings account: once reached, the target is set aside there so it can't be spent. */
    val protect: Boolean = false,
    /** Month ("2026-12") this goal's target was set aside by protect; it isn't set aside again that month. */
    val protectedMonth: String? = null,
    /** Every month goal: what was moved into keeping in [keptMonth]. */
    val keptCents: Cents = 0,
    val keptMonth: String? = null,
    /** Finished (a savings account goal) or bought (a buy goal): shown under Done goals. */
    val done: Boolean = false,
    /** Put in this much by itself whenever income arrives (0 = off), from [payFrom] (null = where the income arrives). */
    val payCents: Cents = 0,
    val payFrom: String? = null,
    /** Which income fills it: a recurring income's id, or null for any income. */
    val payIncome: String? = null,
    /** Only income entries with an id from here on fill it (set when payday filling is switched on). */
    val paySince: Long = 0,
    /** Every month goal: once full, it goes into keeping by itself. Savings account goal: once reached, it finishes by itself. */
    val autoKeep: Boolean = false,
    /** Shared with the partner ("with Anna", audit 4 pick 6B): the id both phones know it by; null = only this phone. */
    val sid: String? = null,
    /** A shared goal: what the partner has put in on their phone (counts towards it, but is their money). */
    val partnerCents: Cents = 0,
    /** Puts money aside for this recurring bill (25 Dec pick 34A): a part every month, used when the bill is booked. */
    val billId: String? = null,
    /** The budget month ("2026-12") it last put something in, and how much that month. */
    val billMonth: String? = null,
    val billPut: Cents = 0
)

/**
 * A starred spend on + (14 Dec pick 14C): one tap fills the name, category and account. [amountCents] is a fixed
 * price (e.g. Deutschlandticket 58 €) that fills the amount too; null when the price changes each time.
 */
data class Favourite(val name: String, val categoryId: String? = null, val accountId: String? = null, val amountCents: Cents? = null)

data class WalletData(
    val accounts: List<Account>,
    val categories: List<Category>,
    val txs: List<Tx> = emptyList(),
    val recurring: List<Recurring> = emptyList(),
    val planned: List<Planned> = emptyList(),
    val owed: List<Owed> = emptyList(),
    val settings: Settings = Settings(),
    /** Keys of hidden items: "t:<txId>", "o:<owedId>", "p:<plannedId>". Hidden items still count. */
    val hidden: Set<String> = emptySet(),
    /** Words the user corrected: normalised text -> category id. */
    val learned: Map<String, String> = emptyMap(),
    /**
     * Received entries and recurring money that got a category when money-in categories came (tx id or recurring
     * id -> the category before, "" = none), for Undo. Empty once undone or dismissed.
     */
    val inSorted: Map<String, String> = emptyMap(),
    /** The last month the user saw; used for the month wrap-up card. Format yyyy-MM. */
    val lastSeenMonth: String? = null,
    val nextId: Long = 1,
    /** Named savings goals (Money › Goals). */
    val goals: List<Goal> = emptyList(),
    /** Loyalty and member cards (Money › Pay & cards), shown as a barcode or QR code at the till. */
    val cards: List<LoyaltyCard> = emptyList(),
    /** Starred spending on + (14 Dec pick 14C), newest first. */
    val favs: List<Favourite> = emptyList(),
    /** Sharing with a partner's phone (pick 12); null = not paired. */
    val share: ShareState? = null,
    /** The last sharing that was removed: pairing again with the same partner reconnects to it (audit 4 pick 2A). */
    val pastShare: ShareState? = null,
    /** Limits of earlier months, kept when one was changed (25 Dec pick 54 A), see [Limits]. */
    val oldLimits: List<OldLimits> = emptyList(),
    /** The month bar counts from here on (28 Dec), see [Fresh]. */
    val freshStart: FreshStart? = null,
    /** What the user made of a name in a bank file or message (25 Dec pick 63 A): bank name -> [BankRule]. */
    val bankRules: Map<String, BankRule> = emptyMap(),
    /** Money you pay back (25 Dec pick 66 A) and things you own (pick 70 A): in your net worth only. */
    val loans: List<Loan> = emptyList(),
    val things: List<Thing> = emptyList(),
    /** Trips that are over (25 Dec pick 78 A), newest first. */
    val trips: List<PastTrip> = emptyList(),
    /** What last month's rest was put into by itself, until you tap OK (pick 75 B). */
    val restDone: RestDone? = null,
    /** Deleted in the last 30 days (pick 109 B), newest first: not counted anywhere. */
    val trash: List<Trashed> = emptyList()
) {
    companion object {
        fun fresh(today: LocalDate): WalletData = WalletData(
            accounts = Defaults.accounts,
            categories = Defaults.categories,
            settings = Settings(setupDone = false),
            lastSeenMonth = MonthKey.of(today)
        )
    }
}

object Defaults {
    val accounts = listOf(
        Account("k1", "Konto 1", AccountKind.BANK, SavingsMode.PART),
        Account("k2", "Konto 2", AccountKind.BANK, SavingsMode.WHOLE),
        Account("k3", "Konto 3", AccountKind.BANK, SavingsMode.WHOLE),
        Account("cash", "Cash 1", AccountKind.CASH, SavingsMode.PART),
        Account("tr", "Stocks 1", AccountKind.DEPOT, SavingsMode.NONE)
    )
    /**
     * Every built-in spending category. Ones you didn't pick start switched off (Settings › Categories),
     * and most only show on Spent: switch "Received" on to use one for money back.
     */
    val spending = listOf(
        Category("groc", "Groceries", 0xFF16A34A, "bag", 0, onReceived = false),
        Category("eat", "Eating out", 0xFFEA580C, "utensils", 0, onReceived = false),
        Category("coffee", "Coffee & snacks", 0xFF92400E, "coffee", 0, onSpent = false, onReceived = false),
        Category("fuel", "Fuel", 0xFF0284C7, "fuel", 0, onReceived = false),
        Category("car", "Car", 0xFF475569, "car", 0, onReceived = false),
        Category("transport", "Transport", 0xFF0891B2, "bus", 0, onReceived = false),
        Category("travel", "Travel", 0xFF0EA5E9, "plane", 0, onReceived = false),
        Category("shop", "Shopping", 0xFF7C3AED, "cart", 0, onReceived = false),
        Category("clothes", "Clothes", 0xFFDB2777, "shirt", 0, onReceived = false),
        Category("drug", "Drugstore", 0xFF14B8A6, "drop", 0, onSpent = false, onReceived = false),
        Category("beauty", "Hair & beauty", 0xFFC026D3, "scissors", 0, onSpent = false, onReceived = false),
        Category("games", "Games", 0xFF4F46E5, "gamepad", 0, onReceived = false),
        Category("hobby", "Hobbies & fun", 0xFFF59E0B, "music", 0, onReceived = false),
        Category("sport", "Sport & fitness", 0xFF22C55E, "dumbbell", 0, onSpent = false, onReceived = false),
        Category("edu", "Education", 0xFF6366F1, "book", 0, onSpent = false, onReceived = false),
        Category("subs", "Subscriptions", 0xFF0D9488, "repeat", 0),
        Category("family", "Family & friends", 0xFFE11D48, "heart", 0),
        Category("kids", "Kids", 0xFFF472B6, "smile", 0, onSpent = false, onReceived = false),
        Category("pets", "Pets", 0xFFB45309, "paw", 0, onReceived = false),
        Category("gifts", "Gifts given", 0xFFBE185D, "gift", 0, spendOnly = true, onSpent = false, onReceived = false),
        Category("donate", "Donations", 0xFFDC2626, "sparkle", 0, spendOnly = true, onSpent = false, onReceived = false),
        Category("home", "Home", 0xFFA16207, "home", 0, onReceived = false),
        Category("health", "Health", 0xFF059669, "health", 0, onReceived = false),
        Category("ins", "Insurance", 0xFF2563EB, "shield", 0),
        Category("tel", "Phone & internet", 0xFF65A30D, "phone", 0, onReceived = false),
        Category("fees", "Fees & bank", 0xFF64748B, "percent", 0, onSpent = false, onReceived = false),
        Category("taxpaid", "Taxes paid", 0xFF0369A1, "receipt", 0, spendOnly = true, onSpent = false, onReceived = false),
        Category("other", "Other", 0xFF64748B, "grid", 0)
    )
    val categories = spending + MoneyIn.categories
}

object MonthKey {
    fun of(d: LocalDate): String = String.format(java.util.Locale.ROOT, "%04d-%02d", d.year, d.monthValue)
    /** The budget month [date] belongs to (month start on payday, audit 4 pick 12B). */
    fun budget(w: WalletData, date: LocalDate): String = BudgetPeriod(w).monthOf(date).toString()
}
