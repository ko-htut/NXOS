package dev.nx1.themes

import android.content.ContentUris
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import java.io.File

/**
 * Pack sounds: a ringtone, a notification sound, an alarm and five UI sounds (lock, unlock, charging, wireless
 * charging, low battery) for every pack.
 *
 * The files ship in the system image (work/nx-sounds/make_pack_sounds.py, copied by build_nx_system.py):
 *   /product/media/audio/{ringtones,notifications,alarms}/NXP_<pack>_{ring,notify,alarm}.ogg  (MediaStore indexes them)
 *   /product/media/audio/ui/nx/<pack>/<Name>.ogg                                              (Settings.Global paths)
 * NX itself uses the original NX sounds (NX Hello, NX Pop, NX Morning and /product/media/audio/ui).
 *
 * Ringtone, notification and alarm are set with RingtoneManager (WRITE_SETTINGS). The UI sounds are Settings.Global
 * paths (WRITE_SECURE_SETTINGS): charging and low battery are read each time they play; SystemUI loads the lock and
 * unlock sounds when it starts, so those change after a restart.
 */
object SoundPacks {
    const val KEEP = "keep"
    val ALL = listOf(IconPacks.NX, IconPacks.MOWMOW, IconPacks.NARUTO, IconPacks.EROSENSI, IconPacks.ROUGE,
        IconPacks.PANDA, IconPacks.MANDALAY, IconPacks.BAGAN, IconPacks.LUFFY, IconPacks.CYPHER)

    enum class Kind(val type: Int, val label: Int) {
        RINGTONE(RingtoneManager.TYPE_RINGTONE, R.string.sound_ringtone),
        NOTIFICATION(RingtoneManager.TYPE_NOTIFICATION, R.string.sound_notification),
        ALARM(RingtoneManager.TYPE_ALARM, R.string.sound_alarm),
    }

    /** Settings.Global keys (some are @hide constants) and the file name each one points at. */
    private val UI = listOf(
        "lock_sound" to "Lock", "unlock_sound" to "Unlock", "charging_started_sound" to "ChargingStarted",
        "wireless_charging_started_sound" to "WirelessChargingStarted", "low_battery_sound" to "LowBattery",
    )
    private const val UI_ROOT = "/product/media/audio/ui"
    private const val PREFS = "nx_sound_pack"
    private const val KEY = "pack"

    fun file(pack: String, kind: Kind): String = if (pack == IconPacks.NX) when (kind) {
        Kind.RINGTONE -> "NX_Hello.ogg"
        Kind.NOTIFICATION -> "NX_Pop.ogg"
        Kind.ALARM -> "NX_Morning.ogg"
    } else "NXP_${pack}_" + when (kind) {
        Kind.RINGTONE -> "ring"
        Kind.NOTIFICATION -> "notify"
        Kind.ALARM -> "alarm"
    } + ".ogg"

    private fun uiDir(pack: String) = if (pack == IconPacks.NX) UI_ROOT else "$UI_ROOT/nx/$pack"

    /** UI sounds come from the image; a data pack names the library pack it uses (or none). */
    private fun uiDir(c: Context, pack: String): String? =
        if (DataPacks.isData(pack)) DataPacks.uiSounds(c, pack)?.let { uiDir(it) } else uiDir(pack)

    fun label(c: Context, pack: String) = when {
        pack == KEEP -> c.getString(R.string.sound_keep)
        DataPacks.isData(pack) -> ThemeStore.find(c, pack)?.name ?: pack
        else -> IconPacks.label(c, pack)
    }

    /** The media item for a sound file: the system copy (internal volume), or a copy in shared storage. */
    fun uri(c: Context, pack: String, kind: Kind): Uri? {
        if (DataPacks.isData(pack)) return ImportedSounds.find(c, pack, kind)
        val name = file(pack, kind)
        for (volume in listOf(MediaStore.Audio.Media.INTERNAL_CONTENT_URI, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)) {
            runCatching {
                c.contentResolver.query(volume, arrayOf(MediaStore.Audio.Media._ID),
                    "${MediaStore.Audio.Media.DISPLAY_NAME} = ?", arrayOf(name), null)?.use { cur ->
                    if (cur.moveToFirst()) return ContentUris.withAppendedId(volume, cur.getLong(0))
                }
            }
        }
        return null
    }

    /** Whether this image has the pack's sounds (an older image has only the NX ones). */
    fun available(c: Context, pack: String) = pack != KEEP &&
        (uri(c, pack, Kind.RINGTONE) != null || DataPacks.isData(pack) && DataPacks.uiSounds(c, pack) != null)

    data class ApplyResult(val applied: Int, val total: Int) {
        val complete get() = applied == total
    }

    /** Sets the pack's ringtone, notification and alarm sounds and its UI sounds. */
    /**
     * Pack haptics: the ringtone URI carries `vibration_uri` (work/nx-sounds/make_pack_haptics.py), which Ringtone
     * plays and repeats while the phone rings, and Telecom then skips its own vibration. Only when the image has the
     * pattern file and the framework allows ringtone vibration (NXIdentity sets config_ringtoneVibrationSettingsSupported);
     * otherwise the plain URI keeps Telecom's normal vibration.
     */
    private fun withHaptics(c: Context, base: Uri, pack: String): Uri {
        val style = if (DataPacks.isData(pack)) DataPacks.haptics(c, pack) ?: return base else pack
        val path = "/product/media/audio/vibrations/nx/$style.ahv"
        val supported = runCatching {
            val r = android.content.res.Resources.getSystem()
            r.getBoolean(r.getIdentifier("config_ringtoneVibrationSettingsSupported", "bool", "android"))
        }.getOrDefault(false)
        if (!supported || !File(path).canRead()) return base
        return base.buildUpon().appendQueryParameter("vibration_uri", Uri.fromFile(File(path)).toString()).build()
    }

    fun apply(c: Context, pack: String): ApplyResult {
        if (pack == KEEP) return ApplyResult(0, 0)
        var applied = 0
        Kind.values().forEach { kind ->
            val base = uri(c, pack, kind) ?: return@forEach
            val u = if (kind == Kind.RINGTONE) withHaptics(c, base, pack) else base
            if (runCatching { RingtoneManager.setActualDefaultRingtoneUri(c, kind.type, u); true }.getOrDefault(false)) applied++
        }
        val dir = uiDir(c, pack)
        UI.forEach { (key, name) ->
            val path = "$dir/$name.ogg"
            if (dir != null && File(path).exists() &&
                runCatching { Settings.Global.putString(c.contentResolver, key, path) }.getOrDefault(false)) applied++
        }
        if (applied > 0) c.getSharedPreferences(PREFS, 0).edit().putString(KEY, pack).apply()
        // A data pack may carry only some sounds, or no UI sound style; count what it has.
        val total = if (!DataPacks.isData(pack)) Kind.values().size + UI.size
            else Kind.values().count { uri(c, pack, it) != null } + if (dir != null) UI.size else 0
        return ApplyResult(applied, total)
    }

    /** The pack whose ringtone is set now (or the last pack applied when the ringtone is something else). */
    fun current(c: Context): String {
        val ring = runCatching { RingtoneManager.getActualDefaultRingtoneUri(c, RingtoneManager.TYPE_RINGTONE) }.getOrNull()
        val name = ring?.let { u ->
            runCatching {
                c.contentResolver.query(u, arrayOf(MediaStore.Audio.Media.DISPLAY_NAME), null, null, null)?.use {
                    if (it.moveToFirst()) it.getString(0) else null
                }
            }.getOrNull()
        }
        ALL.firstOrNull { file(it, Kind.RINGTONE) == name }?.let { return it }
        return DataPacks.all(c).firstOrNull { ImportedSounds.displayName(it.id, Kind.RINGTONE) == name }?.id ?: KEEP
    }

    // -- Snapshot for "Restore previous look" -----------------------------------------------------------------------

    fun snapshot(c: Context) = org.json.JSONObject().apply {
        Kind.values().forEach { k ->
            put(k.name, runCatching { RingtoneManager.getActualDefaultRingtoneUri(c, k.type)?.toString() }.getOrNull() ?: "")
        }
        UI.forEach { (key, _) -> put(key, Settings.Global.getString(c.contentResolver, key) ?: "") }
    }

    fun restore(c: Context, o: org.json.JSONObject) {
        Kind.values().forEach { k ->
            val s = o.optString(k.name)
            if (s.isNotEmpty()) runCatching { RingtoneManager.setActualDefaultRingtoneUri(c, k.type, Uri.parse(s)) }
        }
        UI.forEach { (key, _) ->
            val s = o.optString(key)
            if (s.isNotEmpty()) runCatching { Settings.Global.putString(c.contentResolver, key, s) }
        }
    }

    // -- Preview ------------------------------------------------------------------------------------------------------

    private var player: MediaPlayer? = null

    /** Plays a pack sound on the media stream; playing again (or another sound) stops the last one. */
    fun play(c: Context, pack: String, kind: Kind): Boolean {
        stop()
        val u = uri(c, pack, kind) ?: return false
        return runCatching {
            player = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(c, u)
                setOnCompletionListener { stop() }
                prepare()
                start()
            }
            true
        }.getOrDefault(false)
    }

    fun stop() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
    }
}
