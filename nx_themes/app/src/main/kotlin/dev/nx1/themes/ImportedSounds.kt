package dev.nx1.themes

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.RingtoneManager
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import java.io.InputStream

/**
 * Theme packs as data, E2: a pack's ringtone, notification and alarm sounds from the pack file, with no super update.
 *
 * The ogg goes into shared storage through MediaStore (Ringtones/, Notifications/, Alarms/ under "NX/<pack>"), owned
 * by NX Themes, so no storage permission is needed. RingtoneManager.setActualDefaultRingtoneUri then copies it into
 * the system ringtone cache (system_server may write ringtone_file), which is what Telecom and the notification
 * service play from.
 *
 * Imported items are named "NXD_<pack>_<kind>.ogg" so they never clash with the image's NXP_ files.
 */
object ImportedSounds {
    private const val TAG = "NxSounds"

    private fun folder(kind: SoundPacks.Kind) = when (kind) {
        SoundPacks.Kind.RINGTONE -> "Ringtones"
        SoundPacks.Kind.NOTIFICATION -> "Notifications"
        SoundPacks.Kind.ALARM -> "Alarms"
    }

    private fun flag(kind: SoundPacks.Kind) = when (kind) {
        SoundPacks.Kind.RINGTONE -> MediaStore.Audio.Media.IS_RINGTONE
        SoundPacks.Kind.NOTIFICATION -> MediaStore.Audio.Media.IS_NOTIFICATION
        SoundPacks.Kind.ALARM -> MediaStore.Audio.Media.IS_ALARM
    }

    fun displayName(pack: String, kind: SoundPacks.Kind) =
        "NXD_${pack}_" + kind.name.lowercase() + ".ogg"

    private val volume: Uri get() = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    /** The media item this app imported for (pack, kind), if any. */
    fun find(c: Context, pack: String, kind: SoundPacks.Kind): Uri? = runCatching {
        c.contentResolver.query(volume, arrayOf(MediaStore.Audio.Media._ID),
            "${MediaStore.Audio.Media.DISPLAY_NAME} = ?", arrayOf(displayName(pack, kind)), null)?.use { cur ->
            if (cur.moveToFirst()) ContentUris.withAppendedId(volume, cur.getLong(0)) else null
        }
    }.getOrNull()

    /**
     * Writes [data] as the pack's sound of [kind] (replacing an earlier import) and returns its media URI. The item is
     * pending while it is written, so the media scanner and other apps never see half a file.
     */
    fun import(c: Context, pack: String, kind: SoundPacks.Kind, title: String, data: InputStream): Uri {
        // Updating a pack replaces its media item; if that item is the default now, move the default to the new one
        // (keeping query parameters such as vibration_uri), so the setting never points at a deleted item.
        val old = find(c, pack, kind)
        val current = runCatching { RingtoneManager.getActualDefaultRingtoneUri(c, kind.type) }.getOrNull()
        val wasDefault = old != null && current != null && current.authority?.substringAfter('@') == old.authority &&
            current.lastPathSegment == old.lastPathSegment
        old?.let { c.contentResolver.delete(it, null, null) }
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, displayName(pack, kind))
            put(MediaStore.Audio.Media.TITLE, title)
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/ogg")
            put(MediaStore.Audio.Media.RELATIVE_PATH, "${folder(kind)}/NX/$pack/")
            put(flag(kind), 1)
            put(MediaStore.Audio.Media.IS_MUSIC, 0)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val uri = c.contentResolver.insert(volume, values) ?: error("MediaStore insert failed")
        try {
            c.contentResolver.openOutputStream(uri, "w")!!.use { out -> data.copyTo(out) }
            c.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            c.contentResolver.delete(uri, null, null)
            throw e
        }
        Log.i(TAG, "imported $uri as ${displayName(pack, kind)}")
        if (wasDefault) {
            val moved = uri.buildUpon().encodedQuery(current!!.encodedQuery).build()
            runCatching { RingtoneManager.setActualDefaultRingtoneUri(c, kind.type, moved) }
            Log.i(TAG, "default $kind moved to $moved")
        }
        return uri
    }

    /** Imports and sets the default sound of [kind]; returns the URI now set. */
    fun importAndSet(c: Context, pack: String, kind: SoundPacks.Kind, title: String, data: InputStream): Uri {
        val uri = import(c, pack, kind, title, data)
        RingtoneManager.setActualDefaultRingtoneUri(c, kind.type, uri)
        return uri
    }

    /** Deletes the pack's imported sounds (when a data pack is removed). The defaults that pointed at them are left to the caller. */
    fun remove(c: Context, pack: String): Int = SoundPacks.Kind.values().sumOf { kind ->
        val n = find(c, pack, kind)?.let { c.contentResolver.delete(it, null, null) } ?: 0
        // MediaStore leaves the folders; remove them when empty (File.delete only removes an empty directory).
        val nx = java.io.File(android.os.Environment.getExternalStorageDirectory(), "${folder(kind)}/NX")
        runCatching { java.io.File(nx, pack).delete(); nx.delete() }
        n
    }
}
