package fr.valtapp.stoppa.engine

import android.content.Context

/** Session de blocage manuel : normale (arrêtable) ou stricte (non arrêtable avant la fin). */
data class Session(
    val type: Int,
    val profileId: Long,
    val endAt: Long
) {
    val isActive: Boolean get() = type != NONE && endAt > System.currentTimeMillis()
    val isStrict: Boolean get() = type == STRICT && isActive
    val remainingMs: Long get() = (endAt - System.currentTimeMillis()).coerceAtLeast(0)

    companion object {
        const val NONE = 0
        const val NORMAL = 1
        const val STRICT = 2
    }
}

object Prefs {
    private const val FILE = "stoppa_prefs"
    private const val K_TYPE = "session_type"
    private const val K_PROFILE = "session_profile"
    private const val K_END = "session_end"
    private const val K_SELECTED = "selected_profile"

    private fun sp(c: Context) = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun session(c: Context): Session {
        val p = sp(c)
        return Session(p.getInt(K_TYPE, 0), p.getLong(K_PROFILE, 0), p.getLong(K_END, 0))
    }

    fun startSession(c: Context, profileId: Long, endAt: Long, strict: Boolean) {
        sp(c).edit()
            .putInt(K_TYPE, if (strict) Session.STRICT else Session.NORMAL)
            .putLong(K_PROFILE, profileId)
            .putLong(K_END, endAt)
            .apply()
    }

    fun stopSession(c: Context) {
        sp(c).edit().putInt(K_TYPE, 0).putLong(K_PROFILE, 0).putLong(K_END, 0).apply()
    }

    /**
     * Efface une session arrivée à échéance. Retourne true si une session stricte vient de se terminer.
     */
    fun clearExpired(c: Context): Boolean {
        val s = session(c)
        if (s.type == Session.NONE) return false
        if (s.endAt <= System.currentTimeMillis()) {
            val wasStrict = s.type == Session.STRICT
            stopSession(c)
            return wasStrict
        }
        return false
    }

    fun selectedProfile(c: Context): Long {
        val id = sp(c).getLong(K_SELECTED, 0)
        return id
    }

    fun setSelectedProfile(c: Context, id: Long) {
        sp(c).edit().putLong(K_SELECTED, id).apply()
    }

    fun isStrictActive(c: Context): Boolean = session(c).isStrict
}
