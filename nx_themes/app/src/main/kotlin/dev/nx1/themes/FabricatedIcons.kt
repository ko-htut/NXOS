package dev.nx1.themes

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.om.FabricatedOverlay
import android.content.om.OverlayIdentifier
import android.content.om.OverlayManager
import android.content.om.OverlayManagerTransaction
import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.File

/**
 * Theme packs as data, E1: system app icons from a pack's PNG files, with no APK or super update.
 *
 * A fabricated runtime resource overlay (FRRO) is created at run time, owned by NX Themes (which holds
 * CHANGE_OVERLAY_PACKAGES), and points a target app's icon resource at a PNG file. OverlayManagerService copies the
 * file into its own store, so the target never reads NX Themes' private data.
 *
 * Hidden pieces (NX Themes is platform-signed, so hidden API access is allowed): OverlayManagerTransaction.Builder,
 * which, unlike the public self-targeting transaction, may target other apps and can enable the overlay.
 */
object FabricatedIcons {
    private const val TAG = "NxFrro"

    /** FRRO name for a pack's icon of one app: one overlay per (pack, target). */
    fun overlayName(pack: String, target: String) = "nxpack_${pack}_" + target.replace('.', '_')

    /**
     * Registers (or replaces) and enables an FRRO that sets [resource] ("type/name", e.g. "mipmap/ic_launcher") of
     * [target] to [png] for each configuration in [configs] ("" is the default configuration).
     */
    /**
     * Where idmap2d may read the PNG from. SELinux lets idmap read apk_data_file and apk_tmp_file, but not an app's
     * private data (app_data_file: "avc: denied { read } … scontext=u:r:idmap").
     *  - ASSET: a PNG stored uncompressed in this APK (built-in packs);
     *  - SESSION: a PNG written into a PackageInstaller session and read back with openRead(), which is
     *    apk_tmp_file (packs installed as data). The session is abandoned once the overlay holds its own copy.
     */
    enum class Source { ASSET, SESSION }

    fun apply(c: Context, pack: String, target: String, resource: String, png: File, configs: List<String> = listOf(""),
              source: Source = Source.SESSION, asset: String? = null): String {
        val om = c.getSystemService(OverlayManager::class.java)
        val fo = FabricatedOverlay(overlayName(pack, target), target)
        // The public self-targeting transaction fills the owner in; this Builder path does not, and OMS rejects an
        // overlay whose owner is not the caller ("UID … does not own packageName").
        call(fo, "setOwningPackage", arrayOf(String::class.java), c.packageName)
        val cleanup = mutableListOf<() -> Unit>()
        configs.forEach { config ->
            when (source) {
                Source.ASSET -> {
                    val afd = c.assets.openFd(asset ?: error("asset path needed"))
                    // Not in the SDK stubs this app compiles against; present in the device framework.
                    call(fo, "setResourceValue", arrayOf(String::class.java, android.content.res.AssetFileDescriptor::class.java,
                        String::class.java), "$target:$resource", afd, config)
                    cleanup += { afd.close() }
                }
                Source.SESSION -> {
                    val pi = c.packageManager.packageInstaller
                    val id = pi.createSession(android.content.pm.PackageInstaller.SessionParams(
                        android.content.pm.PackageInstaller.SessionParams.MODE_FULL_INSTALL))
                    val session = pi.openSession(id)
                    session.openWrite("icon.png", 0, png.length()).use { out ->
                        png.inputStream().use { it.copyTo(out) }
                        session.fsync(out)
                    }
                    // openRead gives a FileInputStream on the session's apk_tmp_file; dup its descriptor for the overlay.
                    val stream = session.openRead("icon.png") as java.io.FileInputStream
                    val pfd = ParcelFileDescriptor.dup(stream.fd)
                    fo.setResourceValue("$target:$resource", pfd, config)
                    cleanup += { runCatching { pfd.close() }; runCatching { stream.close() }; runCatching { session.abandon() } }
                }
            }
        }
        try {
            val builder = builder()
            call(builder, "registerFabricatedOverlay", arrayOf(FabricatedOverlay::class.java), fo)
            call(builder, "setEnabled", arrayOf(OverlayIdentifier::class.java, Boolean::class.javaPrimitiveType!!), fo.identifier, true)
            val tx = builder.javaClass.getMethod("build").invoke(builder) as OverlayManagerTransaction
            om.commit(tx)
        } finally {
            cleanup.forEach { runCatching { it() } }
        }
        Log.i(TAG, "applied ${fo.identifier} -> $target:$resource $configs via $source")
        return fo.identifier.toString()
    }

    /**
     * Unregisters the pack's FRRO for [target]. The identifier is built directly: getOverlayInfosForTarget filters by
     * package visibility, and NX Themes cannot see most targets, so a lookup finds nothing.
     */
    fun remove(c: Context, pack: String, target: String): String {
        val om = c.getSystemService(OverlayManager::class.java)
        val id = OverlayIdentifier::class.java.getDeclaredConstructor(String::class.java, String::class.java)
            .apply { isAccessible = true }.newInstance(c.packageName, overlayName(pack, target))
        val builder = builder()
        call(builder, "unregisterFabricatedOverlay", arrayOf(OverlayIdentifier::class.java), id)
        om.commit(builder.javaClass.getMethod("build").invoke(builder) as OverlayManagerTransaction)
        Log.i(TAG, "removed $id")
        return id.toString()
    }

    private fun builder(): Any = Class.forName("android.content.om.OverlayManagerTransaction\$Builder").getConstructor().newInstance()

    private fun call(target: Any, name: String, types: Array<Class<*>>, vararg args: Any) {
        target.javaClass.getMethod(name, *types).invoke(target, *args)
    }
}

/**
 * Lab hook for E1, guarded by android.permission.DUMP so only adb shell (and the system) can send it:
 *   am broadcast -n dev.nx1.themes/.FrroLabReceiver -a dev.nx1.themes.FRRO_APPLY \
 *     --es target com.android.calculator2 --es res mipmap/ic_app_calculator --es asset frro_lab/calculator.png [--es config anydpi-v26]
 *   am broadcast -n dev.nx1.themes/.FrroLabReceiver -a dev.nx1.themes.FRRO_REMOVE --es target com.android.calculator2
 */
class FrroLabReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val target = intent.getStringExtra("target") ?: return
        val result = runCatching {
            when (intent.action) {
                "dev.nx1.themes.FRRO_APPLY" -> {
                    val asset = intent.getStringExtra("asset") ?: "frro_lab/calculator.png"
                    val png = File(c.cacheDir, asset.substringAfterLast('/'))
                    c.assets.open(asset).use { input -> png.outputStream().use { input.copyTo(it) } }
                    val configs = intent.getStringExtra("config")?.split(',') ?: listOf("")
                    val source = if (intent.getStringExtra("source") == "asset") FabricatedIcons.Source.ASSET else FabricatedIcons.Source.SESSION
                    "applied " + FabricatedIcons.apply(c, "lab", target, intent.getStringExtra("res") ?: return, png, configs, source, asset)
                }
                "dev.nx1.themes.FRRO_REMOVE" -> "removed " + FabricatedIcons.remove(c, "lab", target)
                // E2: --es target ringtone|notification|alarm --es asset e2_lab/ring.ogg [--ez set true]
                "dev.nx1.themes.SOUND_IMPORT" -> {
                    val kind = SoundPacks.Kind.valueOf(target.uppercase())
                    val asset = intent.getStringExtra("asset") ?: "e2_lab/ring.ogg"
                    val uri = c.assets.open(asset).use { input ->
                        if (intent.getBooleanExtra("set", true)) ImportedSounds.importAndSet(c, "lab", kind, "NX Lab", input)
                        else ImportedSounds.import(c, "lab", kind, "NX Lab", input)
                    }
                    "imported $uri"
                }
                "dev.nx1.themes.SOUND_REMOVE" -> "removed " + ImportedSounds.remove(c, "lab")
                // Sets a default sound back through RingtoneManager, so the system ringtone cache follows:
                // --es target ringtone --es uri content://media/internal/audio/media/231
                "dev.nx1.themes.SOUND_SET" -> {
                    val kind = SoundPacks.Kind.valueOf(target.uppercase())
                    val uri = android.net.Uri.parse(intent.getStringExtra("uri") ?: return)
                    android.media.RingtoneManager.setActualDefaultRingtoneUri(c, kind.type, uri)
                    "set $kind $uri"
                }
                // S8: --es target default|soft|classic|script|clean (same path as the font row in NX Themes)
                "dev.nx1.themes.FONT_SET" -> {
                    val r = ThemeStore.setFont(c, target)
                    "font $target ok=${r.localComplete} settings=${FontStyles.settingsOverlay(target)}"
                }
                else -> "unknown action"
            }
        }.getOrElse { e -> Log.e("NxFrro", "lab failed", e); "failed: ${e.javaClass.simpleName}: ${e.message}" }
        Log.i("NxFrro", result)
        resultData = result
    }
}
