package fr.valtapp.stoppa.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Stockage local (SQLite) : profils, plannings, limites quotidiennes et historique des blocages.
 * Aucune donnée ne quitte le téléphone.
 */
class StoppaStore private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "stoppa.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE profiles(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                icon TEXT NOT NULL DEFAULT 'shield',
                site_mode TEXT NOT NULL DEFAULT 'blacklist',
                adult INTEGER NOT NULL DEFAULT 0,
                sites TEXT NOT NULL DEFAULT '',
                keywords TEXT NOT NULL DEFAULT '',
                apps TEXT NOT NULL DEFAULT ''
            )"""
        )
        db.execSQL(
            """CREATE TABLE schedules(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                profile_id INTEGER NOT NULL,
                enabled INTEGER NOT NULL DEFAULT 1,
                days_mask INTEGER NOT NULL DEFAULT 127,
                start_min INTEGER NOT NULL DEFAULT 0,
                end_min INTEGER NOT NULL DEFAULT 0,
                date_start TEXT,
                date_end TEXT,
                wifi_mode TEXT NOT NULL DEFAULT 'any',
                wifi_ssids TEXT NOT NULL DEFAULT ''
            )"""
        )
        db.execSQL(
            """CREATE TABLE limits(pkg TEXT PRIMARY KEY, minutes INTEGER NOT NULL DEFAULT 0, streak_min INTEGER NOT NULL DEFAULT 0, opens INTEGER NOT NULL DEFAULT 0)"""
        )
        db.execSQL(
            """CREATE TABLE events(id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, pkg TEXT NOT NULL, label TEXT NOT NULL, kind TEXT NOT NULL)"""
        )
        seed(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE limits ADD COLUMN streak_min INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE limits ADD COLUMN opens INTEGER NOT NULL DEFAULT 0")
        }
    }

    private fun seed(db: SQLiteDatabase) {
        insertProfile(
            db, Profile(name = "Travail", icon = "work"),
        )
        insertProfile(
            db, Profile(name = "Étude", icon = "study"),
        )
        insertProfile(
            db, Profile(name = "Nuit", icon = "moon", adultFilter = true),
        )
    }

    // ---------- Profils ----------

    fun getProfiles(): List<Profile> {
        val list = ArrayList<Profile>()
        readableDatabase.rawQuery("SELECT id, name, icon, site_mode, adult, sites, keywords, apps FROM profiles ORDER BY id", null).use { c ->
            while (c.moveToNext()) {
                list.add(
                    Profile(
                        id = c.getLong(0),
                        name = c.getString(1),
                        icon = c.getString(2),
                        siteMode = c.getString(3),
                        adultFilter = c.getInt(4) != 0,
                        sites = splitLines(c.getString(5)),
                        keywords = splitLines(c.getString(6)),
                        blockedApps = splitLines(c.getString(7)).toMutableSet()
                    )
                )
            }
        }
        return list
    }

    fun getProfile(id: Long): Profile? = getProfiles().firstOrNull { it.id == id }

    fun saveProfile(profile: Profile): Long {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("name", profile.name)
            put("icon", profile.icon)
            put("site_mode", profile.siteMode)
            put("adult", if (profile.adultFilter) 1 else 0)
            put("sites", profile.sites.joinToString("\n"))
            put("keywords", profile.keywords.joinToString("\n"))
            put("apps", profile.blockedApps.joinToString("\n"))
        }
        return if (profile.id == 0L) {
            db.insert("profiles", null, values)
        } else {
            db.update("profiles", values, "id=?", arrayOf(profile.id.toString()))
            profile.id
        }
    }

    private fun insertProfile(db: SQLiteDatabase, profile: Profile): Long {
        val values = ContentValues().apply {
            put("name", profile.name)
            put("icon", profile.icon)
            put("site_mode", profile.siteMode)
            put("adult", if (profile.adultFilter) 1 else 0)
            put("sites", profile.sites.joinToString("\n"))
            put("keywords", profile.keywords.joinToString("\n"))
            put("apps", profile.blockedApps.joinToString("\n"))
        }
        return db.insert("profiles", null, values)
    }

    fun deleteProfile(id: Long) {
        val db = writableDatabase
        db.delete("profiles", "id=?", arrayOf(id.toString()))
        db.delete("schedules", "profile_id=?", arrayOf(id.toString()))
    }

    // ---------- Plannings ----------

    fun getSchedules(): List<Schedule> {
        val list = ArrayList<Schedule>()
        readableDatabase.rawQuery(
            "SELECT id, name, profile_id, enabled, days_mask, start_min, end_min, date_start, date_end, wifi_mode, wifi_ssids FROM schedules ORDER BY id",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    Schedule(
                        id = c.getLong(0),
                        name = c.getString(1),
                        profileId = c.getLong(2),
                        enabled = c.getInt(3) != 0,
                        daysMask = c.getInt(4),
                        startMinute = c.getInt(5),
                        endMinute = c.getInt(6),
                        dateStart = c.getString(7),
                        dateEnd = c.getString(8),
                        wifiMode = c.getString(9),
                        wifiSsids = splitLines(c.getString(10))
                    )
                )
            }
        }
        return list
    }

    fun saveSchedule(s: Schedule): Long {
        val values = ContentValues().apply {
            put("name", s.name)
            put("profile_id", s.profileId)
            put("enabled", if (s.enabled) 1 else 0)
            put("days_mask", s.daysMask)
            put("start_min", s.startMinute)
            put("end_min", s.endMinute)
            put("date_start", s.dateStart)
            put("date_end", s.dateEnd)
            put("wifi_mode", s.wifiMode)
            put("wifi_ssids", s.wifiSsids.joinToString("\n"))
        }
        return if (s.id == 0L) {
            writableDatabase.insert("schedules", null, values)
        } else {
            writableDatabase.update("schedules", values, "id=?", arrayOf(s.id.toString()))
            s.id
        }
    }

    fun deleteSchedule(id: Long) {
        writableDatabase.delete("schedules", "id=?", arrayOf(id.toString()))
    }

    // ---------- Limites d'écran ----------

    fun getLimits(): Map<String, AppLimits> {
        val map = HashMap<String, AppLimits>()
        readableDatabase.rawQuery("SELECT pkg, minutes, streak_min, opens FROM limits", null).use { c ->
            while (c.moveToNext()) {
                val limit = AppLimits(c.getInt(1), c.getInt(2), c.getInt(3))
                if (limit.hasAny) map[c.getString(0)] = limit
            }
        }
        return map
    }

    fun setLimits(pkg: String, minutes: Int, streakMinutes: Int, opens: Int) {
        val db = writableDatabase
        if (minutes <= 0 && streakMinutes <= 0 && opens <= 0) {
            db.delete("limits", "pkg=?", arrayOf(pkg))
        } else {
            db.insertWithOnConflict(
                "limits", null,
                ContentValues().apply {
                    put("pkg", pkg)
                    put("minutes", minutes.coerceAtLeast(0))
                    put("streak_min", streakMinutes.coerceAtLeast(0))
                    put("opens", opens.coerceAtLeast(0))
                },
                SQLiteDatabase.CONFLICT_REPLACE
            )
        }
    }

    // ---------- Historique des blocages ----------

    private var lastLogPkg: String? = null
    private var lastLogAt = 0L

    @Synchronized
    fun logEvent(pkg: String, label: String, kind: String) {
        val now = System.currentTimeMillis()
        // Les deux services de Stoppa peuvent détecter le même blocage à quelques instants
        // d'intervalle : un seul événement est compté par blocage continu.
        if (pkg == lastLogPkg && now - lastLogAt in 0 until 2000L) return
        lastLogPkg = pkg
        lastLogAt = now
        val db = writableDatabase
        db.insert(
            "events", null,
            ContentValues().apply {
                put("ts", now)
                put("pkg", pkg)
                put("label", label)
                put("kind", kind)
            }
        )
        // Nettoyage : on garde 30 jours.
        db.delete("events", "ts<?", arrayOf((System.currentTimeMillis() - 30L * 86400000L).toString()))
    }

    fun countBlocksToday(): Int {
        val start = Formatters.startOfDay(System.currentTimeMillis())
        readableDatabase.rawQuery("SELECT COUNT(*) FROM events WHERE ts>=?", arrayOf(start.toString())).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun countBlocksSince(since: Long): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM events WHERE ts>=?", arrayOf(since.toString())).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun topBlockedSince(since: Long, limit: Int = 5): List<TopBlocked> {
        val list = ArrayList<TopBlocked>()
        readableDatabase.rawQuery(
            "SELECT label, COUNT(*) AS n FROM events WHERE ts>=? GROUP BY label ORDER BY n DESC LIMIT ?",
            arrayOf(since.toString(), limit.toString())
        ).use { c ->
            while (c.moveToNext()) list.add(TopBlocked(c.getString(0), c.getInt(1)))
        }
        return list
    }

    companion object {
        @Volatile
        private var instance: StoppaStore? = null

        fun get(context: Context): StoppaStore =
            instance ?: synchronized(this) {
                instance ?: StoppaStore(context).also { instance = it }
            }

        private fun splitLines(s: String?): MutableList<String> {
            if (s.isNullOrBlank()) return mutableListOf()
            return s.split("\n").map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
        }
    }
}

object Formatters {
    private val hm = SimpleDateFormat("HH:mm", Locale.FRANCE)
    private val dayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun startOfDay(now: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = now
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun dateKey(now: Long): String = dayKey.format(Date(now))

    fun timeHm(minuteOfDay: Int): String = String.format(Locale.FRANCE, "%02d:%02d", minuteOfDay / 60, minuteOfDay % 60)

    fun clock(ts: Long): String = hm.format(Date(ts))

    /** 1 h 23 min / 12 min / 45 s */
    fun duration(ms: Long): String {
        val totalSec = (ms / 1000).coerceAtLeast(0)
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return when {
            h > 0 -> "$h h ${String.format(Locale.FRANCE, "%02d", m)} min"
            m > 0 -> "$m min"
            else -> "$s s"
        }
    }

    /** 01:23:45 */
    fun countdown(ms: Long): String {
        val total = (ms / 1000).coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return String.format(Locale.FRANCE, "%02d:%02d:%02d", h, m, s)
    }

    fun dateFr(key: String?): String {
        if (key.isNullOrEmpty()) return ""
        return try {
            val d = dayKey.parse(key) ?: return key
            java.text.SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(d)
        } catch (e: Exception) {
            key
        }
    }
}
