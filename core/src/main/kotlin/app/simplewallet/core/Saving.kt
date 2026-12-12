package app.simplewallet.core

/**
 * Free vs. set aside. Every account has two parts: free (to spend) and set aside. Goals are named slices of the
 * set-aside part (GOAL entries, see [Goals]), so goal money always stays in its account and in the total.
 * An account is either Everyday (free + an optional set-aside part, [SavingsMode.PART], counts for spending) or
 * Savings (all of it set aside, [SavingsMode.WHOLE], not for spending). [Account.locked] always follows that
 * switch, so the two can't contradict each other. A depot keeps its own rule (not for spending).
 */
object Saving {
    /** The account is a Savings account: all of it is set aside and none of it is for spending. */
    fun isSavings(a: Account): Boolean = a.savings == SavingsMode.WHOLE

    /** The one switch Everyday | Savings of a bank account. */
    fun setSavings(d: WalletData, accountId: String, savings: Boolean): WalletData {
        val a = d.accounts.firstOrNull { it.id == accountId && it.kind == AccountKind.BANK } ?: return d
        val mode = if (savings) SavingsMode.WHOLE else SavingsMode.PART
        if (a.savings == mode && a.locked == savings) return d
        return Ops.updateAccount(d, a.copy(savings = mode, locked = savings))
    }

    /**
     * Brings older data to one switch per account (run on every load; changes nothing once done):
     * - a bank account was "Partly / All savings" plus a separate "Counts for spending" lock. The lock decided
     *   what you could spend, so it wins: locked = Savings, unlocked = Everyday.
     * - cash keeps its pockets (Spending / Savings / Both); only the lock follows them (Savings = locked).
     * Goal money needs no change here: GOAL entries no longer take money out of a balance, so money that older
     * versions moved out of an account into a goal is back in that account, set aside for the goal.
     */
    fun migrate(d: WalletData): WalletData {
        val accounts = d.accounts.map { a ->
            when (a.kind) {
                AccountKind.BANK -> {
                    val savings = a.locked
                    val mode = if (savings) SavingsMode.WHOLE else SavingsMode.PART
                    if (a.savings == mode) a else a.copy(savings = mode)
                }
                AccountKind.CASH -> {
                    val locked = a.savings == SavingsMode.WHOLE
                    if (a.locked == locked) a else a.copy(locked = locked)
                }
                else -> a
            }
        }
        return if (accounts == d.accounts) d else d.copy(accounts = accounts)
    }
}
