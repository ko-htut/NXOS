package dev.nx1.themes

import android.os.Handler
import android.os.Looper

/**
 * What an apply did, part by part, so the page can show it as a sheet (NX Themes 2.15, plan A1).
 * [retry] holds only the parts that failed; [action] is a one-time follow-up for the page (the Bagan live picker).
 */
data class ApplyReport(
    val key: String,
    val title: String,
    val parts: List<Part> = emptyList(),
    val retry: ThemeStore.Parts? = null,
    val action: String? = null,
    val at: Long = System.currentTimeMillis(),
) {
    enum class State { OK, PARTIAL, FAILED, SKIPPED }
    data class Part(val label: String, val state: State, val detail: String? = null)

    val fresh: Boolean get() = System.currentTimeMillis() - at < 10 * 60_000L

    companion object { const val ACTION_BAGAN_PICKER = "bagan_picker" }
}

/**
 * Apply work and its result, held by the process instead of the page. A palette or font change recreates the activity
 * while the apply is still running, so a result kept in the page that started it was lost (and the new page showed an
 * enabled Apply button mid-apply). Pages call [listen] in onResume and [unlisten] in onPause; [run] posts to whichever
 * page is showing when the work ends.
 */
object ApplyState {
    @Volatile var running: String? = null
        private set
    @Volatile var report: ApplyReport? = null
        private set

    private val main = Handler(Looper.getMainLooper())
    private var owner: Any? = null
    private var listener: (() -> Unit)? = null

    fun listen(page: Any, onChange: () -> Unit) { owner = page; listener = onChange }

    fun unlisten(page: Any) { if (owner === page) { owner = null; listener = null } }

    val busy: Boolean get() = running != null

    /** The fresh report for [key] (or for keys starting with [key] when [prefix] is set). */
    fun reportFor(key: String, prefix: Boolean = false): ApplyReport? =
        report?.takeIf { it.fresh && (if (prefix) it.key.startsWith(key) else it.key == key) }

    fun dismiss(key: String? = null) { if (key == null || report?.key == key) report = null }

    /** Takes the report's one-time action for [key], if any. */
    fun takeAction(key: String): String? {
        val r = report ?: return null
        if (r.key != key || r.action == null) return null
        report = r.copy(action = null)
        return r.action
    }

    /** Runs [job] off the main thread unless another apply is running. Returns false when it did not start. */
    fun run(key: String, failText: String, job: () -> ApplyReport): Boolean {
        synchronized(this) {
            if (running != null) return false
            running = key
        }
        report = null
        changed()
        Thread {
            val r = runCatching(job).getOrElse {
                android.util.Log.w("NxThemes", "apply $key failed", it)
                ApplyReport(key, failText)
            }
            report = r
            running = null
            changed()
        }.start()
        return true
    }

    private fun changed() = main.post { listener?.invoke() }
}
