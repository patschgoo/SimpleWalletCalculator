package app.simplewallet.core

/**
 * What doesn't come along to a new phone (25 Dec picks 115 A, 116 A): Android keeps it out of backups on purpose.
 * The wallet notes which of these were in use and on which phone, so another phone can say what is left to do.
 */
object NewPhone {
    const val DOCS = "docs"
    const val LOCK = "lock"
    const val BANK = "bank"
    const val WIDGETS = "widgets"
    const val FOLDER = "folder"
    const val PARTNER = "partner"
    /** "Lock backups with a password": has its own question. */
    const val BACKUPS = "backups"

    /** Everything, in the order it is shown. */
    val ALL = listOf(DOCS, LOCK, BANK, WIDGETS, FOLDER, PARTNER)

    /** [phone] is this phone's own mark, [has] what is in use on it now. A file from another phone turns what that one had into a list to do. */
    fun check(s: Settings, phone: String, has: Set<String>): Settings = when (s.phone) {
        phone -> s.copy(phoneHad = has, toMove = s.toMove - has)
        // From before this was noted: nothing is known about the other phone.
        "" -> s.copy(phone = phone, phoneHad = has, toMove = emptySet())
        else -> s.copy(phone = phone, phoneHad = has, toMove = (s.phoneHad + s.toMove) - has)
    }

    fun todo(s: Settings): List<String> = ALL.filter { it in s.toMove }

    /** Done, or not wanted here. */
    fun drop(d: WalletData, what: Collection<String>): WalletData = d.copy(settings = d.settings.copy(toMove = d.settings.toMove - what.toSet()))
}
