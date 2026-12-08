package app.simplewallet

import android.content.Context

/**
 * How each switchable view was last left (Budget List/Chart/Calendar, Day/Month/Year, …), kept in the app's own
 * preferences so it lasts after closing the app but never goes into backups. Whether it is used is up to
 * Settings › Screens (see [app.simplewallet.core.Views]).
 */
class ViewMemory(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("views", Context.MODE_PRIVATE)

    fun get(id: String): Int? = if (prefs.contains(id)) prefs.getInt(id, 0) else null
    fun set(id: String, v: Int) { if (get(id) != v) prefs.edit().putInt(id, v).apply() }

    fun getSet(id: String): Set<String>? = prefs.getStringSet(id, null)?.toSet()
    fun setSet(id: String, v: Set<String>) { prefs.edit().putStringSet(id, v.toSet()).apply() }
}
