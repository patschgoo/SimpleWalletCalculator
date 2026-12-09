package app.simplewallet.core

/** The pay apps added on the Money tab: a list of package names, in the order their Pay buttons show. */
object PayApps {
    /** Adds [pkg] at the end; an app already added stays where it is. */
    fun add(list: List<String>, pkg: String): List<String> = if (pkg.isBlank() || pkg in list) list else list + pkg

    fun remove(list: List<String>, pkg: String): List<String> = list - pkg

    /** The new order after dragging the app at [from] to [to]. */
    fun move(list: List<String>, from: Int, to: Int): List<String> {
        if (from !in list.indices || to !in list.indices || from == to) return list
        return list.toMutableList().apply { add(to, removeAt(from)) }
    }

    /** Pay apps first, in the order Android lists them most often wanted; others after, by name. */
    fun sortFound(found: List<Pair<String, String>>, preferred: List<String>): List<Pair<String, String>> =
        found.distinctBy { it.first }.sortedWith(compareBy({ preferred.indexOf(it.first).let { i -> if (i < 0) Int.MAX_VALUE else i } }, { it.second.lowercase() }))
}
