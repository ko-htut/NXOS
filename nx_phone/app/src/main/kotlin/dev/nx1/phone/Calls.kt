package dev.nx1.phone

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract.PhoneLookup
import android.telecom.TelecomManager
import android.util.Log

/** One call log entry. [type] is CallLog.Calls.*_TYPE. */
data class LogEntry(val number: String, val name: String?, val type: Int, val date: Long, val duration: Long)

/** Pure helpers (unit-tested). */
object Keys {
    /** Letters under each dialpad key. */
    val LETTERS = mapOf('2' to "ABC", '3' to "DEF", '4' to "GHI", '5' to "JKL", '6' to "MNO", '7' to "PQRS", '8' to "TUV", '9' to "WXYZ", '0' to "+")

    /** What may be dialled: digits, * # + and pause/wait (, ;). */
    fun clean(s: String) = s.filter { it.isDigit() || it in "*#+,;" }

    /** "1:05" / "1:02:03" for a call length in seconds. */
    fun duration(seconds: Long): String {
        val h = seconds / 3600; val m = seconds % 3600 / 60; val s = seconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}

/** Call log, contact names and placing calls. */
object Calls {
    fun can(c: Context, permission: String) = c.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    fun isDefault(c: Context) = c.getSystemService(TelecomManager::class.java)?.defaultDialerPackage == c.packageName

    fun log(c: Context, limit: Int = 200): List<LogEntry> {
        if (!can(c, Manifest.permission.READ_CALL_LOG)) return emptyList()
        val out = mutableListOf<LogEntry>()
        // The limit goes in the "limit" parameter: the call log provider's strict SQL rejects "LIMIT" in the sort order,
        // which left Recents empty.
        val uri = CallLog.Calls.CONTENT_URI.buildUpon().appendQueryParameter(CallLog.Calls.LIMIT_PARAM_KEY, limit.toString()).build()
        runCatching {
            c.contentResolver.query(uri, arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE,
                CallLog.Calls.DATE, CallLog.Calls.DURATION), null, null, "${CallLog.Calls.DATE} DESC")?.use { cur ->
                while (cur.moveToNext()) out += LogEntry(cur.getString(0) ?: "", cur.getString(1), cur.getInt(2), cur.getLong(3), cur.getLong(4))
            }
        }.onFailure { Log.w("NxPhone", "call log", it) }
        return out
    }

    private val names = HashMap<String, String?>()

    fun name(c: Context, number: String): String? {
        if (number.isBlank() || !can(c, Manifest.permission.READ_CONTACTS)) return null
        return names.getOrPut(number) {
            runCatching {
                c.contentResolver.query(Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)), arrayOf(PhoneLookup.DISPLAY_NAME),
                    null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
            }.getOrNull()
        }
    }

    /**
     * Calls [number] through Telecom (with CALL_PHONE). While NX Phone is not the default phone app, the default
     * app's in-call screen shows the call.
     */
    fun place(c: Context, number: String): Boolean {
        val n = Keys.clean(number)
        if (n.isEmpty() || !can(c, Manifest.permission.CALL_PHONE)) return false
        return runCatching { c.getSystemService(TelecomManager::class.java).placeCall(Uri.fromParts("tel", n, null), null); true }.getOrDefault(false)
    }
}
