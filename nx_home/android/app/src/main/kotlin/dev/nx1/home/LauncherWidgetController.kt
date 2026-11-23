package dev.nx1.home

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import io.flutter.plugin.common.StandardMessageCodec
import io.flutter.plugin.platform.PlatformView
import io.flutter.plugin.platform.PlatformViewFactory
import org.json.JSONArray
import org.json.JSONObject
import java.text.Collator
import kotlin.math.ceil

/** One ordinary AppWidgetHost, with IDs independent of the launcher's shortcuts. */
class LauncherWidgetController(private val activity: Activity, engine: FlutterEngine) {
    private val manager = AppWidgetManager.getInstance(activity)
    private val preferences = activity.getSharedPreferences("nx_home_widgets", Context.MODE_PRIVATE)
    private val channel = MethodChannel(engine.dartExecutor.binaryMessenger, CHANNEL)
    private val views = mutableMapOf<Int, AppWidgetHostView>()
    private var listening = false
    private var closed = false
    private var pendingReply: MethodChannel.Result? = null
    private val host = object : AppWidgetHost(activity, HOST_ID) {
        override fun onProvidersChanged() {
            super.onProvidersChanged()
            changed()
        }

        override fun onProviderChanged(id: Int, info: AppWidgetProviderInfo) {
            super.onProviderChanged(id, info)
            changed()
        }

        override fun onAppWidgetRemoved(id: Int) {
            if (closed) return
            views.remove(id)?.let { (it.parent as? ViewGroup)?.removeView(it) }
            runCatching { saveRecords(records().filterNot { it.id == id }) }
                .onFailure { Log.w(TAG, "Could not reconcile a removed widget", it) }
            changed()
        }

        override fun onCreateView(context: Context, id: Int, info: AppWidgetProviderInfo): AppWidgetHostView {
            return SizedWidgetHostView(context)
        }

        fun releaseViews() = clearViews()
    }

    init {
        channel.setMethodCallHandler(::handleCall)
        check(engine.platformViewsController.registry.registerViewFactory(VIEW_TYPE,
            object : PlatformViewFactory(StandardMessageCodec.INSTANCE) {
                override fun create(context: Context, viewId: Int, args: Any?): PlatformView {
                    val id = ((args as? Map<*, *>)?.get("widgetId") as? Number)?.toInt()
                        ?: throw IllegalArgumentException("A placed widget ID is required")
                    return widgetView(context, id)
                }
            })) { "Widget view factory is already registered" }
    }

    private data class Record(
        val id: Int, val provider: String, val label: String, val minWidth: Int, val minHeight: Int,
        val page: Int = 2,
        /** User-chosen height in dp; 0 means the provider's minimum height. */
        val height: Int = 0,
    ) {
        fun unavailable(): Map<String, Any> = mapOf("id" to id, "provider" to provider,
            "label" to label, "minWidth" to minWidth, "minHeight" to minHeight,
            "available" to false, "canConfigure" to false, "page" to page, "height" to height)
    }

    private data class Pending(val id: Int, val provider: String, val reconfigure: Boolean,
        val stage: String, val requestCode: Int, val page: Int = 2)

    private fun records(): List<Record> = try {
        val json = JSONArray(preferences.getString("placed", "[]"))
        (0 until json.length()).mapNotNull { index ->
            val item = json.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optInt("id", -1)
            val provider = item.optString("provider")
            if (id <= 0 || ComponentName.unflattenFromString(provider) == null) null else Record(
                id, provider, item.optString("label", provider),
                item.optInt("minWidth", 1).coerceAtLeast(1),
                item.optInt("minHeight", 1).coerceAtLeast(1),
                item.optInt("page", 2).takeIf { it in 0 until MainActivity.MAX_PAGES } ?: 2,
                item.optInt("height", 0).takeIf { it == 0 || it in MIN_HEIGHT_DP..MAX_HEIGHT_DP } ?: 0)
        }.distinctBy { it.id }
    } catch (_: Exception) { emptyList() }

    private fun saveRecords(items: List<Record>) {
        val json = JSONArray()
        items.forEach { item -> json.put(JSONObject().put("id", item.id)
            .put("provider", item.provider).put("label", item.label)
            .put("minWidth", item.minWidth).put("minHeight", item.minHeight)
            .put("page", item.page).put("height", item.height)) }
        check(preferences.edit().putString("placed", json.toString()).commit()) {
            "Could not save widgets"
        }
    }

    private fun pending(): Pending? {
        val id = preferences.getInt("pendingId", -1)
        val provider = preferences.getString("pendingProvider", null) ?: return null
        if (id <= 0) return null
        return Pending(id, provider, preferences.getBoolean("pendingReconfigure", false),
            preferences.getString("pendingStage", "bind") ?: "bind",
            preferences.getInt("pendingRequest", 0),
            preferences.getInt("pendingPage", 2).takeIf { it in 0 until MainActivity.MAX_PAGES } ?: 2)
    }

    private fun savePending(value: Pending) {
        check(preferences.edit().putInt("pendingId", value.id)
            .putString("pendingProvider", value.provider)
            .putBoolean("pendingReconfigure", value.reconfigure)
            .putString("pendingStage", value.stage).putInt("pendingRequest", value.requestCode)
            .putInt("pendingPage", value.page)
            .commit()) { "Could not save widget setup" }
    }

    private fun clearPending() {
        check(preferences.edit().remove("pendingId").remove("pendingProvider")
            .remove("pendingReconfigure").remove("pendingStage").remove("pendingRequest")
            .remove("pendingPage")
            .commit()) { "Could not finish widget setup" }
    }

    private fun nextRequestCode(): Int {
        val value = preferences.getInt("nextRequest", REQUEST_FIRST)
            .coerceIn(REQUEST_FIRST, REQUEST_LAST)
        check(preferences.edit().putInt("nextRequest",
            if (value == REQUEST_LAST) REQUEST_FIRST else value + 1).commit())
        return value
    }

    private fun handleCall(call: MethodCall, reply: MethodChannel.Result) {
        try {
            when (call.method) {
                "available" -> reply.success(availableProviders().map { metadata(it) })
                "load" -> reply.success(load())
                "add" -> add(call.argument<String>("provider"),
                    widgetPage(call.argument<Any>("page") ?: 2), reply)
                "remove" -> {
                    remove(requiredId(call))
                    reply.success(null)
                }
                "move" -> {
                    val page = widgetPage(call.argument<Any>("page"))
                    val rawBefore = call.argument<Any>("beforeId")
                    val beforeId = (rawBefore as? Number)?.toInt()
                    require(rawBefore == null || (rawBefore is Number && beforeId != null && beforeId > 0 &&
                        rawBefore.toDouble() == beforeId.toDouble())) {
                        "A valid destination widget ID is required"
                    }
                    move(requiredId(call), page, beforeId)
                    reply.success(null)
                }
                "reconfigure" -> reconfigure(requiredId(call), reply)
                "resize" -> {
                    val height = (call.argument<Any>("height") as? Number)?.toInt()
                    require(height != null && (height == 0 || height in MIN_HEIGHT_DP..MAX_HEIGHT_DP)) {
                        "Widget height must be 0 or $MIN_HEIGHT_DP-$MAX_HEIGHT_DP dp"
                    }
                    resize(requiredId(call), height)
                    reply.success(null)
                }
                else -> reply.notImplemented()
            }
        } catch (error: IllegalArgumentException) {
            reply.error("INVALID_WIDGET", error.message, null)
        } catch (error: Exception) {
            reply.error("WIDGET_FAILED", error.message ?: "Android widget operation failed", null)
        }
    }

    private fun widgetPage(value: Any?): Int {
        val page = (value as? Number)?.toInt()
        require(value is Number && page != null && page in 0 until MainActivity.MAX_PAGES &&
            value.toDouble() == page.toDouble()) {
            "Widget page must be an integer from 0 to ${MainActivity.MAX_PAGES - 1}"
        }
        return page
    }

    private fun requiredId(call: MethodCall): Int {
        val id = call.argument<Number>("id")?.toInt() ?: -1
        require(id > 0) { "A placed widget ID is required" }
        return id
    }

    private fun enabled(info: AppWidgetProviderInfo): Boolean = try {
        val receiver = activity.packageManager.getReceiverInfo(info.provider, 0)
        receiver.enabled && receiver.applicationInfo.enabled
    } catch (_: Exception) { false }

    private fun availableProviders(): List<AppWidgetProviderInfo> {
        val collator = Collator.getInstance()
        return manager.installedProviders.filter { info ->
            info.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 &&
                enabled(info) && (Build.VERSION.SDK_INT < 28 ||
                    info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER == 0)
        }.sortedWith { first, second ->
            val order = collator.compare(label(first), label(second))
            if (order != 0) order else first.provider.flattenToString()
                .compareTo(second.provider.flattenToString())
        }
    }

    private fun label(info: AppWidgetProviderInfo): String = try {
        info.loadLabel(activity.packageManager).toString()
    } catch (_: Exception) { info.provider.packageName }

    private fun canConfigure(info: AppWidgetProviderInfo): Boolean =
        info.configure != null && Build.VERSION.SDK_INT >= 28 &&
            info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0

    private fun metadata(info: AppWidgetProviderInfo, id: Int? = null, page: Int = 2): Map<String, Any> {
        val density = activity.resources.displayMetrics.density
        val padding = AppWidgetHostView.getDefaultPaddingForWidget(activity, info.provider, null)
        return linkedMapOf<String, Any>("provider" to info.provider.flattenToString(),
            "label" to label(info),
            "minWidth" to ceil((info.minWidth + padding.left + padding.right) / density).toInt().coerceAtLeast(1),
            "minHeight" to ceil((info.minHeight + padding.top + padding.bottom) / density).toInt().coerceAtLeast(1),
            "canConfigure" to canConfigure(info), "available" to enabled(info)
        ).apply { if (id != null) { put("id", id); put("page", page) } }
    }

    private fun record(id: Int, info: AppWidgetProviderInfo): Record {
        val values = metadata(info, id)
        return Record(id, values["provider"] as String, values["label"] as String,
            values["minWidth"] as Int, values["minHeight"] as Int)
    }

    private fun options(info: AppWidgetProviderInfo): Bundle {
        val density = activity.resources.displayMetrics.density
        val width = ceil(info.minWidth / density).toInt().coerceAtLeast(1)
        val height = ceil(info.minHeight / density).toInt().coerceAtLeast(1)
        return Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY, AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, width)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height)
        }
    }

    private fun load(): List<Map<String, Any>> {
        val owned = host.appWidgetIds.toSet()
        val saved = records()
        val retained = saved.filter { it.id in owned }
        if (retained.size != saved.size) saveRecords(retained)
        val keep = retained.map { it.id }.toSet() + listOfNotNull(pending()?.id)
        // Reclaim only this host's orphan IDs, e.g. a process death during allocation.
        (owned - keep).forEach { deleteId(it) }
        return retained.map { item ->
            manager.getAppWidgetInfo(item.id)
                ?.let { metadata(it, item.id, item.page) + ("height" to item.height) }
                ?: item.unavailable()
        }
    }

    private fun ensureNoSetup() {
        check(pendingReply == null) { "Finish the current widget setup first" }
        // A previous process may have died while another app was configuring.
        pending()?.let { abandoned ->
            if (!abandoned.reconfigure) deleteId(abandoned.id)
            clearPending()
        }
    }

    private fun add(provider: String?, page: Int, reply: MethodChannel.Result) {
        ensureNoSetup()
        val info = availableProviders().firstOrNull { it.provider.flattenToString() == provider }
            ?: throw IllegalArgumentException("Widget provider is no longer available")
        val id = host.allocateAppWidgetId()
        check(id > 0) { "Android could not allocate a widget" }
        pendingReply = reply
        try {
            val value = Pending(id, info.provider.flattenToString(), false,
                "bind", nextRequestCode(), page)
            savePending(value)
            val allowed = try { manager.bindAppWidgetIdIfAllowed(id, info.provider, options(info)) }
                catch (_: SecurityException) { false }
            if (allowed) configureOrFinish(value, info) else {
                @Suppress("DEPRECATION")
                activity.startActivityForResult(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_OPTIONS, options(info))
                }, value.requestCode)
            }
        } catch (error: Exception) {
            deleteId(id)
            failSetup(error)
        }
    }

    private fun configureOrFinish(value: Pending, info: AppWidgetProviderInfo) {
        val optional = Build.VERSION.SDK_INT >= 31 && canConfigure(info) &&
            info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        if (info.configure == null || optional) {
            finishAdded(value, info)
        } else {
            val configuring = value.copy(stage = "configure", requestCode = nextRequestCode())
            savePending(configuring)
            host.startAppWidgetConfigureActivityForResult(activity, value.id, 0,
                configuring.requestCode, null)
        }
    }

    private fun finishAdded(value: Pending, info: AppWidgetProviderInfo) {
        saveRecords(records().filterNot { it.id == value.id } +
            record(value.id, info).copy(page = value.page))
        clearPending()
        val reply = pendingReply
        pendingReply = null
        reply?.success(metadata(info, value.id, value.page))
        changed()
    }

    private fun reconfigure(id: Int, reply: MethodChannel.Result) {
        ensureNoSetup()
        require(records().any { it.id == id }) { "Widget is not placed in NX Home" }
        val info = manager.getAppWidgetInfo(id)
            ?: throw IllegalArgumentException("Widget provider is unavailable")
        require(canConfigure(info)) { "This widget does not support reconfiguration" }
        val value = Pending(id, info.provider.flattenToString(), true, "configure", nextRequestCode())
        savePending(value)
        pendingReply = reply
        try {
            host.startAppWidgetConfigureActivityForResult(activity, id, 0, value.requestCode, null)
        } catch (error: Exception) { failSetup(error) }
    }

    fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?): Boolean {
        if (requestCode !in REQUEST_FIRST..REQUEST_LAST) return false
        val value = pending() ?: return true
        if (requestCode != value.requestCode) return true
        try {
            val returned = data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, value.id) ?: value.id
            check(returned == value.id) { "Android returned a different widget ID" }
            if (resultCode != Activity.RESULT_OK) {
                if (!value.reconfigure) deleteId(value.id)
                clearPending()
                val reply = pendingReply
                pendingReply = null
                reply?.success(if (value.reconfigure) false else null)
                changed()
                return true
            }
            val info = manager.getAppWidgetInfo(value.id)
                ?: throw IllegalStateException("Widget was not bound by Android")
            check(info.provider.flattenToString() == value.provider) { "Widget provider changed during setup" }
            if (value.reconfigure) {
                clearPending()
                val reply = pendingReply
                pendingReply = null
                reply?.success(true)
                changed()
            } else if (value.stage == "bind") configureOrFinish(value, info)
            else finishAdded(value, info)
        } catch (error: Exception) { failSetup(error) }
        return true
    }

    private fun failSetup(error: Exception) {
        val value = pending()
        if (value != null && !value.reconfigure) deleteId(value.id)
        runCatching { clearPending() }
        val reply = pendingReply
        pendingReply = null
        reply?.error("WIDGET_SETUP_FAILED", error.message ?: "Widget setup could not finish", null)
        changed()
    }

    private fun remove(id: Int) {
        val saved = records()
        require(saved.any { it.id == id }) { "Widget is not placed in NX Home" }
        check(pending()?.id != id) { "Finish widget configuration first" }
        saveRecords(saved.filterNot { it.id == id })
        deleteId(id)
        changed()
    }

    private fun resize(id: Int, height: Int) {
        val items = records()
        require(items.any { it.id == id }) { "Unknown widget" }
        saveRecords(items.map { if (it.id == id) it.copy(height = height) else it })
        changed()
    }

    private fun move(id: Int, page: Int, beforeId: Int?) {
        require(page in 0 until MainActivity.MAX_PAGES) { "Widget page is out of range" }
        val saved = records()
        val source = saved.firstOrNull { it.id == id }
            ?: throw IllegalArgumentException("Widget is not placed in NX Home")
        if (beforeId == id) return
        if (beforeId != null) {
            val target = saved.firstOrNull { it.id == beforeId }
                ?: throw IllegalArgumentException("Destination widget is not placed in NX Home")
            require(target.page == page) { "Destination widget is on a different page" }
        }
        val updated = saved.filterNot { it.id == id }.toMutableList()
        val position = if (beforeId != null) updated.indexOfFirst { it.id == beforeId } else {
            val lastOnPage = updated.indexOfLast { it.page == page }
            if (lastOnPage >= 0) lastOnPage + 1 else {
                updated.indexOfFirst { it.page > page }.takeIf { it >= 0 } ?: updated.size
            }
        }
        updated.add(position, source.copy(page = page))
        if (updated == saved) return
        // Placement and order share one commit. The Android binding and live view
        // remain owned by the same widget ID throughout the move.
        saveRecords(updated)
        changed()
    }

    private fun deleteId(id: Int) {
        views.remove(id)?.let { (it.parent as? ViewGroup)?.removeView(it) }
        runCatching { host.deleteAppWidgetId(id) }
            .onFailure { Log.w(TAG, "Could not release widget ID", it) }
    }

    fun onStart() {
        if (!listening && !closed) {
            runCatching { host.startListening(); listening = true }
                .onFailure { Log.w(TAG, "Widget service is unavailable", it) }
        }
    }

    fun onStop() {
        if (listening) {
            listening = false
            runCatching { host.stopListening() }
                .onFailure { Log.w(TAG, "Widget service stopped", it) }
        }
    }

    fun onResume() {
        // Results are delivered before onResume. Unfinished setup from a dead
        // process is canceled, rather than exposing a half-configured widget.
        if (pendingReply == null && pending() != null) {
            runCatching { ensureNoSetup(); changed() }
                .onFailure { Log.w(TAG, "Could not clear interrupted widget setup", it) }
        }
    }

    fun close() {
        if (closed) return
        onStop()
        closed = true
        channel.setMethodCallHandler(null)
        runCatching { pendingReply?.error("WIDGET_INTERRUPTED", "Widget setup was interrupted", null) }
        pendingReply = null
        host.releaseViews()
        views.clear()
        // IDs and durable pending state belong to the host, not this Activity.
    }

    private fun changed() {
        if (!closed) channel.invokeMethod("changed", null)
    }

    private fun widgetView(context: Context, id: Int): PlatformView {
        val frame = FrameLayout(context)
        // A provider removal can race Flutter's asynchronous view creation.
        // Stale IDs render a placeholder and are never queried or hosted.
        val info = if (records().any { it.id == id }) manager.getAppWidgetInfo(id) else null
        val content: View = if (info == null || !enabled(info)) {
            TextView(context).apply { text = "Widget is unavailable" }
        } else views.getOrPut(id) { host.createView(activity, id, info) }
        (content.parent as? ViewGroup)?.removeView(content)
        frame.addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT))
        return object : PlatformView {
            override fun getView(): View = frame
            override fun dispose() { frame.removeAllViews() }
        }
    }

    private class SizedWidgetHostView(context: Context) : AppWidgetHostView(context) {
        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            if (w <= 0 || h <= 0 || (w == oldw && h == oldh)) return
            post {
                if (!isAttachedToWindow) return@post
                val density = resources.displayMetrics.density
                val widthDp = w / density
                val heightDp = h / density
                runCatching {
                    val options = Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY,
                        AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN) }
                    if (Build.VERSION.SDK_INT >= 31) {
                        updateAppWidgetSize(options, listOf(SizeF(widthDp, heightDp)))
                    } else {
                        @Suppress("DEPRECATION")
                        updateAppWidgetSize(options, widthDp.toInt(), heightDp.toInt(),
                            widthDp.toInt(), heightDp.toInt())
                    }
                }.onFailure { Log.w(TAG, "Could not update widget size", it) }
            }
        }
    }

    companion object {
        const val MIN_HEIGHT_DP = 48
        const val MAX_HEIGHT_DP = 560
        private const val TAG = "NXHomeWidgets"
        private const val CHANNEL = "dev.nx1.home/widgets"
        private const val VIEW_TYPE = "dev.nx1.home/app_widget"
        private const val HOST_ID = 0x4e5801
        private const val REQUEST_FIRST = 0x5a00
        private const val REQUEST_LAST = 0x5aff
    }
}
