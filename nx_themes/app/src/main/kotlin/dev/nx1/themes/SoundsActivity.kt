package dev.nx1.themes

import android.app.AlertDialog
import android.content.res.Resources
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import java.io.File

/**
 * Ringtones & vibration (NX Settings S6). With ringtone haptics on (NXIdentity 1.5), Settings hides its "Phone ringtone"
 * and "Notification sound" rows, and this build has nothing in their place; the NX Settings RRO adds a row in
 * Sound & vibration that opens this page.
 *
 * Ringtone, notification and alarm: every sound RingtoneManager lists (pack sounds first). Ring vibration: the
 * standard pattern, or a pack pattern from /product/media/audio/vibrations/nx, carried by the ringtone URI's
 * vibration_uri (see SoundPacks.withHaptics). Changing the ringtone keeps the chosen pattern and the other way round.
 */
class SoundsActivity : NxPage() {
    private var player: MediaPlayer? = null

    private val hapticsSupported by lazy {
        runCatching {
            val r = Resources.getSystem()
            r.getBoolean(r.getIdentifier("config_ringtoneVibrationSettingsSupported", "bool", "android"))
        }.getOrDefault(false)
    }

    override fun render() {
        header(getString(R.string.sounds_title))
        section(getString(R.string.sounds_section_sounds))
        val rows = SoundPacks.Kind.values().flatMap { kind ->
            listOf(row(getString(kind.label), currentTitle(kind)) { pickSound(kind) }, divider())
        }.dropLast(1)
        list.addView(card(*rows.toTypedArray()))
        if (hapticsSupported) {
            section(getString(R.string.sounds_section_vibration))
            list.addView(card(row(getString(R.string.sounds_ring_vibration), patternLabel(currentPattern())) { pickPattern() }))
        }
    }

    override fun onPause() {
        super.onPause()
        stop()
    }

    // -- Sounds -------------------------------------------------------------------------------------------------------

    private fun current(kind: SoundPacks.Kind): Uri? =
        runCatching { RingtoneManager.getActualDefaultRingtoneUri(this, kind.type) }.getOrNull()

    private fun title(uri: Uri?): String = uri?.let { u ->
        runCatching { RingtoneManager.getRingtone(this, u.buildUpon().clearQuery().build())?.getTitle(this) }.getOrNull()
    } ?: getString(R.string.sounds_none)

    private fun currentTitle(kind: SoundPacks.Kind) = title(current(kind))

    private data class Choice(val title: String, val uri: Uri, val pack: Boolean)

    /** Every sound of this kind; pack sounds (NX and data packs) first. */
    private fun choices(kind: SoundPacks.Kind): List<Choice> {
        val packUris = SoundPacks.ALL.mapNotNull { SoundPacks.uri(this, it, kind)?.lastPathSegment }.toSet()
        // A data pack's sound may reuse a built-in title; name its pack so the two can be told apart.
        val dataPacks = DataPacks.all(this).mapNotNull { p -> SoundPacks.uri(this, p.id, kind)?.lastPathSegment?.let { it to p.name } }.toMap()
        val manager = RingtoneManager(this).apply { setType(kind.type) }
        val out = mutableListOf<Choice>()
        runCatching {
            val cursor = manager.cursor
            while (cursor.moveToNext()) {
                val uri = manager.getRingtoneUri(cursor.position)
                val title = cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX)
                val pack = dataPacks[uri.lastPathSegment]
                out += Choice(if (pack != null) "$title · $pack" else title, uri, pack != null || uri.lastPathSegment in packUris)
            }
        }
        return out.sortedWith(compareBy({ !it.pack }, { it.title.lowercase() }))
    }

    private fun same(a: Uri?, b: Uri) = a != null && a.lastPathSegment == b.lastPathSegment &&
        a.authority?.substringAfter('@') == b.authority?.substringAfter('@')

    private fun pickSound(kind: SoundPacks.Kind) {
        val items = choices(kind)
        if (items.isEmpty()) return
        val now = current(kind)
        var picked = items.indexOfFirst { same(now, it.uri) }
        val labels = items.map { (if (it.pack) "♪ " else "") + it.title }.toTypedArray()
        AlertDialog.Builder(this).setTitle(kind.label)
            .setSingleChoiceItems(labels, picked) { _, which -> picked = which; play(items[which].uri, kind) }
            .setPositiveButton(R.string.sounds_use) { _, _ ->
                stop()
                if (picked < 0) return@setPositiveButton
                var uri = items[picked].uri
                // Keep the ring vibration pattern on the new ringtone.
                if (kind == SoundPacks.Kind.RINGTONE) now?.getQueryParameter("vibration_uri")?.let {
                    uri = uri.buildUpon().appendQueryParameter("vibration_uri", it).build()
                }
                runCatching { RingtoneManager.setActualDefaultRingtoneUri(this, kind.type, uri) }
                render()
            }
            .setNegativeButton(android.R.string.cancel) { _, _ -> stop() }
            .setOnCancelListener { stop() }
            .show()
    }

    private fun play(uri: Uri, kind: SoundPacks.Kind) {
        stop()
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(this@SoundsActivity, uri)
                setOnCompletionListener { stop() }
                prepare(); start()
            }
        }.getOrNull()
    }

    private fun stop() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        runCatching { getSystemService(Vibrator::class.java)?.cancel() }
    }

    // -- Ring vibration ---------------------------------------------------------------------------------------------

    private val patternDir = File("/product/media/audio/vibrations/nx")

    /** Pack ids with a pattern file, in pack order; null is the standard (system) vibration. */
    private fun patterns(): List<String?> = listOf<String?>(null) +
        SoundPacks.ALL.filter { File(patternDir, "$it.ahv").canRead() }

    private fun currentPattern(): String? = current(SoundPacks.Kind.RINGTONE)?.getQueryParameter("vibration_uri")
        ?.let { Uri.parse(it).lastPathSegment?.removeSuffix(".ahv") }

    private fun patternLabel(pack: String?) =
        if (pack == null) getString(R.string.sounds_vibration_standard) else IconPacks.label(this, pack)

    private fun pickPattern() {
        val items = patterns()
        var picked = items.indexOf(currentPattern()).coerceAtLeast(0)
        AlertDialog.Builder(this).setTitle(R.string.sounds_ring_vibration)
            .setSingleChoiceItems(items.map { patternLabel(it) }.toTypedArray(), picked) { _, which ->
                picked = which; preview(items[which])
            }
            .setPositiveButton(R.string.sounds_use) { _, _ ->
                stop()
                val ring = current(SoundPacks.Kind.RINGTONE) ?: return@setPositiveButton
                val base = ring.buildUpon().clearQuery().build()
                val pack = items[picked]
                val uri = if (pack == null) base else base.buildUpon()
                    .appendQueryParameter("vibration_uri", Uri.fromFile(File(patternDir, "$pack.ahv")).toString()).build()
                runCatching { RingtoneManager.setActualDefaultRingtoneUri(this, RingtoneManager.TYPE_RINGTONE, uri) }
                render()
            }
            .setNegativeButton(android.R.string.cancel) { _, _ -> stop() }
            .setOnCancelListener { stop() }
            .show()
    }

    /** Plays one cycle of a pattern (on/off timings from its .ahv waveform entries). */
    private fun preview(pack: String?) {
        stop()
        val timings = if (pack == null) longArrayOf(0, 1000, 1000) else {
            val xml = runCatching { File(patternDir, "$pack.ahv").readText() }.getOrNull() ?: return
            longArrayOf(0) + Regex("""durationMs="(\d+)"""").findAll(xml).map { it.groupValues[1].toLong() }.toList()
        }
        runCatching {
            getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createWaveform(timings, -1),
                VibrationAttributes.createForUsage(VibrationAttributes.USAGE_RINGTONE))
        }
    }
}
