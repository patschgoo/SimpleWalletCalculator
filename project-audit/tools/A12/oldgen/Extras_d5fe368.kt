package app.simplewallet.core
object A12Extras { fun apply(d: WalletData): WalletData = d.copy(settings = d.settings.copy(limitCountsRecurring = true)) }
