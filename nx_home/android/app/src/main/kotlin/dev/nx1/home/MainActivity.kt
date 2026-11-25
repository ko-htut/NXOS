package dev.nx1.home

import android.app.ActivityOptions
import android.app.role.RoleManager
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Process
import android.os.UserHandle
import java.io.ByteArrayOutputStream
import android.content.pm.ResolveInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.graphics.BitmapFactory
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.android.FlutterActivityLaunchConfigs.BackgroundMode
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import org.json.JSONArray
import org.json.JSONObject
import java.text.Collator
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : FlutterActivity() {
    private val workers = Executors.newFixedThreadPool(2)
    private val preferenceWorker = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var channel: MethodChannel? = null
    private var widgetController: LauncherWidgetController? = null
    private var wallpaperColorsListener: WallpaperManager.OnColorsChangedListener? = null
    private var unlockReceiverRegistered = false
    private var resumedForTheme = false
    private var pendingUnlockUntil = 0L
    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_USER_PRESENT) {
                Log.i("NXHomeTheme", "userPresent received")
                pendingUnlockUntil = SystemClock.elapsedRealtime() + 1500
                deliverUnlockIfReady()
            }
        }
    }
    private val preferences by lazy { getSharedPreferences("nx_home", MODE_PRIVATE) }

    override fun getBackgroundMode(): BackgroundMode = BackgroundMode.transparent

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        channel = MethodChannel(flutterEngine.dartExecutor.binaryMessenger, CHANNEL).also {
            it.setMethodCallHandler(::handleCall)
        }
        widgetController = LauncherWidgetController(this, flutterEngine)
        registerPackageCallback()
        NxNotificationListener.onChange = { channel?.invokeMethod("badgesChanged", null) }
        // NX Themes notifies here when the icon pack or theme changes; Dart then refreshes the status.
        runCatching { contentResolver.registerContentObserver(NX_THEMES_STATE, false, themesObserver) }
        if (!unlockReceiverRegistered) {
            val filter = IntentFilter(Intent.ACTION_USER_PRESENT)
            if (Build.VERSION.SDK_INT >= 33) {
                // USER_PRESENT is a protected system action sent by SystemUI's own UID.
                registerReceiver(unlockReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(unlockReceiver, filter)
            }
            unlockReceiverRegistered = true
        }
    }

    private fun handleCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "getApps" -> background(result, "GET_APPS_FAILED") { getApps() }
            "getPreferences" -> background(result, "PREFERENCES_FAILED", preferenceWorker) { getPreferences() }
            "savePreferences" -> background(result, "PREFERENCES_FAILED", preferenceWorker) {
                savePreferences(call.arguments)
            }
            "getStatus" -> background(result, "STATUS_FAILED") { getStatus() }
            "getPackIcons" -> background(result, "PACK_ICONS_FAILED") { getPackIcons() }
            "applyCuteLockWallpaper" -> background(result, "WALLPAPER_FAILED") {
                applyCuteLockWallpaper()
            }
            "launchApp" -> launchApp(call, result)
            "openSettings" -> openSystemScreen(Settings.ACTION_SETTINGS, result)
            // NX OS 1.2: NX Quickstep decides (gesture on/off) and locks the phone.
            "doubleTapHome" -> {
                runCatching {
                    contentResolver.call(android.net.Uri.parse("content://dev.nx1.quickstep.actions"), "doubleTapHome", null, null)
                }
                result.success(null)
            }
            "openWifiSettings" -> openSystemScreen(Settings.ACTION_WIFI_SETTINGS, result)
            "openHomeSettings" -> openSystemScreen(Settings.ACTION_HOME_SETTINGS, result)
            "requestHomeRole" -> requestHomeRole(result)
            "exportLayout" -> exportLayout(call, result)
            "importLayout" -> importLayout(result)
            "reportIconBounds" -> {
                IconBounds.set(call.arguments as? Map<*, *>)
                result.success(null)
            }
            "openAppInfo" -> openForPackage(call, result, Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            "uninstallApp" -> openForPackage(call, result, Intent.ACTION_DELETE)
            "openWallpaperPicker" -> openWallpaperPicker(result)
            "openLanguageSettings" -> try {
                startActivity(
                    Intent(Settings.ACTION_APP_LOCALE_SETTINGS, android.net.Uri.fromParts("package", packageName, null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                result.success(true)
            } catch (e: Exception) {
                result.error("SETTINGS_UNAVAILABLE", e.message ?: "Cannot open language settings", null)
            }
            "getShortcuts" -> background(result, "SHORTCUTS_FAILED") {
                getShortcuts(call.argument<Any>("id"))
            }
            "launchShortcut" -> launchShortcut(call, result)
            "getBadges" -> result.success(badges())
            "openNotificationAccess" -> openNotificationAccess(result)
            else -> result.notImplemented()
        }
    }

    private fun background(
        result: MethodChannel.Result,
        code: String,
        executor: ExecutorService = workers,
        work: () -> Any?,
    ) {
        executor.execute {
            try {
                val value = work()
                onMain { result.success(value) }
            } catch (e: IllegalArgumentException) {
                onMain { result.error("INVALID_ARGUMENT", e.message, null) }
            } catch (e: Exception) {
                onMain { result.error(code, e.message ?: "Android operation failed", null) }
            }
        }
    }

    private fun onMain(work: () -> Unit) {
        mainHandler.post { if (!isDestroyed) work() }
    }

    private fun launcherActivities(): List<ResolveInfo> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(intent, 0).filter {
            val info = it.activityInfo
            info != null && info.exported && info.enabled && info.applicationInfo.enabled &&
                info.packageName != packageName
        }
    }

    private fun getApps(): List<Map<String, Any>> {
        val seen = HashSet<String>()
        val apps = launcherActivities().mapNotNull { resolved ->
            val info = resolved.activityInfo
            val component = ComponentName(info.packageName, info.name)
            val id = component.flattenToString()
            if (!seen.add(id)) return@mapNotNull null
            mapOf(
                "id" to id,
                "packageName" to info.packageName,
                "label" to (LABEL_OVERRIDES[info.packageName]?.let(::getString)
                    ?: try { resolved.loadLabel(packageManager).toString() }
                    catch (_: Exception) { info.packageName }),
            )
        }
        val collator = Collator.getInstance()
        return apps.sortedWith { a, b ->
            val order = collator.compare(a["label"] as String, b["label"] as String)
            if (order != 0) order else (a["id"] as String).compareTo(b["id"] as String)
        }
    }

    private fun canonicalComponent(value: Any?): ComponentName {
        require(value is String && value.length in 3..512) { "A launcher component id is required" }
        val component = ComponentName.unflattenFromString(value)
        require(component != null && component.packageName.isNotBlank() &&
            component.className.isNotBlank() && component.flattenToString() == value) {
            "Invalid launcher component id"
        }
        require(component.packageName != packageName) { "NX Home cannot launch itself" }
        return component
    }

    private fun launchApp(call: MethodCall, result: MethodChannel.Result) {
        workers.execute {
            try {
                val component = canonicalComponent(call.argument<Any>("id"))
                val allowed = launcherActivities().any {
                    val info = it.activityInfo
                    ComponentName(info.packageName, info.name) == component
                }
                require(allowed) { "App is no longer an enabled exported launcher activity" }
                onMain {
                    try {
                        val intent = Intent(Intent.ACTION_MAIN)
                            .addCategory(Intent.CATEGORY_LAUNCHER)
                            .setComponent(component)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                        startActivity(intent, launchOptions(component.packageName, call.argument<Boolean>("zoomed") == true))
                        result.success(true)
                    } catch (e: Exception) {
                        result.error("LAUNCH_FAILED", e.message ?: "Cannot open app", null)
                    }
                }
            } catch (e: IllegalArgumentException) {
                onMain { result.error("INVALID_ARGUMENT", e.message, null) }
            } catch (e: Exception) {
                onMain { result.error("LAUNCH_FAILED", e.message ?: "Cannot open app", null) }
            }
        }
    }

    /**
     * Launch options: an icon splash instead of a blank white window while the app starts. (Shell ignores
     * ActivityOptions scale-up for plain launches; an icon-to-window motion needs a remote transition.)
     */
    private fun launchOptions(packageName: String, zoomed: Boolean): Bundle? = runCatching {
        // zoomed is reserved for an NX-drawn launch motion; Shell's default open transition is used for now.
        val options = if (zoomed) ActivityOptions.makeCustomAnimation(this, 0, 0) else ActivityOptions.makeBasic()
        if (Build.VERSION.SDK_INT >= 33) options.setSplashScreenStyle(android.window.SplashScreen.SPLASH_SCREEN_STYLE_ICON)
        options.toBundle()
    }.getOrNull()

    private fun readIds(key: String): List<String> = try {
        val values = JSONArray(preferences.getString(key, "[]"))
        (0 until values.length()).map { values.getString(it) }
    } catch (_: Exception) {
        emptyList()
    }

    private data class HomeFolder(val id: String, val name: String, val apps: List<String>) {
        fun toWire(): Map<String, Any> = mapOf("id" to id, "name" to name, "apps" to apps)
        fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name)
            .put("apps", JSONArray(apps))
    }

    private fun readFolders(): List<HomeFolder> = try {
        val folders = JSONArray(preferences.getString("folders", "[]"))
        (0 until folders.length()).mapNotNull { index ->
            val row = folders.optJSONObject(index) ?: return@mapNotNull null
            val id = row.optString("id")
            val name = row.optString("name").trim()
            val apps = row.optJSONArray("apps") ?: return@mapNotNull null
            val members = (0 until apps.length()).map { apps.optString(it) }
            if (!FOLDER_ID.matches(id) || name.isEmpty() || members.size < 2) {
                return@mapNotNull null
            }
            HomeFolder(id, name, members)
        }.distinctBy { it.id }
    } catch (_: Exception) {
        emptyList()
    }

    private fun readHomeCards(pageCount: Int = DEFAULT_HOME_CARDS.size): List<List<String>> {
        val stored = preferences.getString("homeCards", null) ?: return fitCards(DEFAULT_HOME_CARDS, pageCount)
        return try {
            val pages = JSONArray(stored)
            validateHomeCards((0 until pages.length()).map { index ->
                val page = pages.getJSONArray(index)
                (0 until page.length()).map { page.get(it) }
            }, pageCount)
        } catch (_: Exception) {
            fitCards(DEFAULT_HOME_CARDS, pageCount)
        }
    }

    /** One card list per page; cards past the last page move onto it. */
    private fun fitCards(cards: List<List<String>>, count: Int): List<List<String>> {
        val out = (0 until count).map { cards.getOrNull(it)?.toMutableList() ?: mutableListOf() }
        cards.drop(count).forEach { out.last().addAll(it) }
        return out
    }

    /** The stored home pages, or the legacy three lists before free placement. */
    private fun readPages(): List<List<String>> {
        val stored = preferences.getString("pages", null)
            ?: return listOf(readIds("favorites"), readIds("secondPage"), readIds("thirdPage"))
        return try {
            val rows = JSONArray(stored)
            (0 until rows.length()).map { index ->
                val page = rows.getJSONArray(index)
                (0 until page.length()).map { page.getString(it) }
            }.take(MAX_PAGES).ifEmpty { listOf(emptyList()) }
        } catch (_: Exception) {
            listOf(readIds("favorites"), readIds("secondPage"), readIds("thirdPage"))
        }
    }

    private fun validateHomeCards(value: Any?, pageCount: Int): List<List<String>> {
        require(value is List<*> && value.size == pageCount) {
            "Expected one NX card list per Home page"
        }
        val pages = value.map { page ->
            require(page is List<*>) { "Invalid NX card list" }
            page.map { card ->
                require(card is String && card in HOME_CARD_IDS) { "Invalid NX card ID" }
                card
            }
        }
        val placed = pages.flatten()
        require(placed.size == HOME_CARD_IDS.size && placed.toSet() == HOME_CARD_IDS.toSet()) {
            "Each NX card needs exactly one Home placement"
        }
        return pages
    }

    private fun getPreferences(): Map<String, Any> {
        val folders = readFolders().associateBy { it.id }
        val placed = mutableSetOf<String>()
        val pages = readPages().map { page ->
            page.map { entry ->
                if (entry.startsWith(FOLDER_PREFIX) && !(entry in folders && placed.add(entry))) "" else entry
            }
        }
        return mapOf(
            "pages" to pages,
            "folders" to folders.values.filter { it.id in placed }.map { it.toWire() },
            "dock" to readIds("dock"),
            "homeCards" to readHomeCards(pages.size),
            "homeColumns" to preferences.getInt("homeColumns", 4),
            "addNewApps" to preferences.getBoolean("addNewApps", true),
            "configured" to preferences.getBoolean("configured", false),
        )
    }

    private fun validateFolders(value: Any?): List<HomeFolder> {
        require(value is List<*> && value.size <= 48) { "Expected up to 48 Home folders" }
        val folders = value.map { row ->
            require(row is Map<*, *>) { "Invalid folder record" }
            val id = row["id"]
            require(id is String && FOLDER_ID.matches(id)) { "Invalid folder ID" }
            val name = (row["name"] as? String)?.trim()
            // Flutter limits the visible name to 40 grapheme clusters.
            require(name != null && name.length in 1..256) { "Invalid folder name" }
            val members = row["apps"]
            require(members is List<*> && members.size in 2..256) {
                "A folder must contain at least two launchable components"
            }
            val ids = members.map { canonicalComponent(it).flattenToString() }
            require(ids.size == ids.toSet().size) { "Folder members must be unique" }
            HomeFolder(id, name, ids)
        }
        require(folders.size == folders.map { it.id }.toSet().size) { "Folder IDs must be unique" }
        return folders
    }

    /** One page of cells: "" is an empty cell; each app or folder at most once. */
    private fun workspaceCells(value: Any?, folders: Set<String>, folderEntries: MutableSet<String>): List<String> {
        require(value is List<*> && value.size <= MAX_CELLS) { "A Home page can hold at most $MAX_CELLS cells" }
        val seen = mutableSetOf<String>()
        return value.map { entry ->
            when {
                entry == "" -> ""
                entry is String && entry.startsWith(FOLDER_PREFIX) -> {
                    require(entry in folders && folderEntries.add(entry)) { "Invalid folder placement" }
                    entry
                }
                else -> canonicalComponent(entry).flattenToString().also {
                    require(seen.add(it)) { "An app can appear once per Home page" }
                }
            }
        }
    }

    private fun dockIds(value: Any?): List<String> {
        require(value is List<*> && value.size <= DOCK_SLOTS) { "dock must contain up to $DOCK_SLOTS slots" }
        val ids = value.map {
            require(it is String) { "Each dock slot must be a launcher id or an empty string" }
            if (it.isEmpty()) "" else canonicalComponent(it).flattenToString()
        }
        val populated = ids.filter { it.isNotEmpty() }
        require(populated.size == populated.distinct().size) { "Dock apps must occupy unique slots" }
        return ids
    }

    private fun savePreferences(arguments: Any?): Boolean {
        require(arguments is Map<*, *>) { "Preferences are required" }
        val folders = validateFolders(arguments["folders"] ?: emptyList<Any>())
        val folderIds = folders.map { it.id }.toSet()
        val rawPages = arguments["pages"]
        require(rawPages is List<*> && rawPages.size in 1..MAX_PAGES) { "Expected 1 to $MAX_PAGES Home pages" }
        val folderEntries = mutableSetOf<String>()
        val pages = rawPages.map { workspaceCells(it, folderIds, folderEntries) }
        require(folderEntries == folderIds) { "Each folder needs exactly one Home placement" }
        val dock = dockIds(arguments["dock"])
        val homeCards = arguments["homeCards"]?.let { validateHomeCards(it, pages.size) }
            ?: readHomeCards(pages.size)
        val columns = arguments["homeColumns"]
        require(columns is Int && columns in 3..4) { "homeColumns must be 3 or 4" }
        check(preferences.edit()
            .putString("pages", JSONArray(pages.map { JSONArray(it) }).toString())
            .putString("folders", JSONArray(folders.map { it.toJson() }).toString())
            .putString("dock", JSONArray(dock).toString())
            .putString("homeCards", JSONArray(homeCards.map { JSONArray(it) }).toString())
            .putInt("homeColumns", columns)
            .putBoolean("addNewApps", arguments["addNewApps"] as? Boolean ?: true)
            .putBoolean("configured", true)
            .commit()) { "Could not save preferences" }
        return true
    }

    private fun isDefaultHome(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roles = getSystemService(RoleManager::class.java)
            if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME)) {
                return roles.isRoleHeld(RoleManager.ROLE_HOME)
            }
        }
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName == packageName
    }

    private fun getStatus(): Map<String, Any> {
        val battery = getSystemService(BatteryManager::class.java)
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val connectivity = getSystemService(ConnectivityManager::class.java)
        val capabilities = connectivity?.activeNetwork?.let { connectivity.getNetworkCapabilities(it) }
        val (iconPack, themeId) = activeTheme()
        val (homeIcons, homeIconsStamp) = activeHomeIcons()
        return mapOf(
            "homeIconsStamp" to homeIconsStamp,
            "battery" to if (battery in 0..100) battery else -1,
            "wifi" to (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true),
            "isDefaultHome" to isDefaultHome(),
            "darkWallpaperText" to wallpaperSupportsDarkText(),
            "iconPack" to iconPack,
        ) + (themeId?.let { mapOf("themeId" to it) } ?: emptyMap()) +
            (homeIcons?.let { mapOf("homeIcons" to it) } ?: emptyMap()) +
            (themePalette()?.let { mapOf("palette" to it) } ?: emptyMap())
    }

    /**
     * Monet colours for NX Home when a non-NX theme is chosen in NX Themes (NX1 hub).
     * NX green returns null so NX Home keeps its original hand-picked colours.
     * Order: accent, background, clockPaper, batteryPaper, wifiPaper, field, ink.
     */
    private fun themePalette(): List<Int>? {
        val json = runCatching {
            org.json.JSONObject(Settings.Secure.getString(contentResolver, "theme_customization_overlay_packages") ?: "{}")
        }.getOrNull() ?: return null
        val preset = json.optString("android.theme.customization.color_source") == "preset"
        val seed = json.optString("android.theme.customization.system_palette")
        if (json.length() == 0 || (preset && seed.equals("FF216B48", ignoreCase = true))) return null
        if (Build.VERSION.SDK_INT < 31) return null
        return listOf(
            android.R.color.system_accent1_600, android.R.color.system_neutral1_10,
            android.R.color.system_accent1_100, android.R.color.system_accent3_100,
            android.R.color.system_accent2_100, android.R.color.system_accent1_50,
            android.R.color.system_accent1_800,
        ).map { getColor(it) }
    }

    private fun wallpaperSupportsDarkText(): Boolean {
        if (Build.VERSION.SDK_INT < 27) return false
        return runCatching {
            val colors = getSystemService(WallpaperManager::class.java)
                ?.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                ?: return false
            if (Build.VERSION.SDK_INT >= 31) {
                colors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0
            } else {
                colors.primaryColor.luminance() > 0.65f
            }
        }.getOrDefault(false)
    }

    private fun openSystemScreen(action: String, result: MethodChannel.Result) {
        try {
            startActivity(Intent(action))
            result.success(true)
        } catch (e: Exception) {
            result.error("SETTINGS_UNAVAILABLE", e.message ?: "Cannot open settings", null)
        }
    }

    private fun openForPackage(call: MethodCall, result: MethodChannel.Result, action: String) {
        try {
            val component = canonicalComponent(call.argument<Any>("id"))
            val intent = Intent(action, android.net.Uri.fromParts("package", component.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            result.success(true)
        } catch (e: IllegalArgumentException) {
            result.error("INVALID_ARGUMENT", e.message, null)
        } catch (e: Exception) {
            result.error("SCREEN_UNAVAILABLE", e.message ?: "Cannot open that screen", null)
        }
    }

    private val launcherApps by lazy { getSystemService(LauncherApps::class.java) }

    /** Shortcuts the app publishes for this activity, as Launcher3 shows on long-press. */
    private fun getShortcuts(id: Any?): List<Map<String, Any>> {
        val component = canonicalComponent(id)
        val apps = launcherApps ?: return emptyList()
        if (!apps.hasShortcutHostPermission()) return emptyList()
        val query = LauncherApps.ShortcutQuery()
            .setPackage(component.packageName)
            .setActivity(component)
            .setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST,
            )
        val shortcuts = apps.getShortcuts(query, Process.myUserHandle()) ?: return emptyList()
        return shortcuts
            .filter { it.isEnabled }
            .sortedWith(compareBy<ShortcutInfo>({ !it.isDeclaredInManifest }, { it.rank }))
            .take(MAX_SHORTCUTS)
            .map { info ->
                val row = mutableMapOf<String, Any>(
                    "id" to info.id,
                    "label" to (info.shortLabel ?: info.longLabel ?: info.id).toString(),
                )
                shortcutIcon(apps, info)?.let { row["icon"] = it }
                row
            }
    }

    private fun shortcutIcon(apps: LauncherApps, info: ShortcutInfo): ByteArray? = runCatching {
        val drawable = apps.getShortcutIconDrawable(info, resources.displayMetrics.densityDpi)
            ?: return null
        val size = 96
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(Canvas(bitmap))
        ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        }
    }.getOrNull()

    private fun launchShortcut(call: MethodCall, result: MethodChannel.Result) {
        try {
            val component = canonicalComponent(call.argument<Any>("id"))
            val shortcutId = call.argument<Any>("shortcutId")
            require(shortcutId is String && shortcutId.length in 1..512) { "A shortcut id is required" }
            val apps = launcherApps ?: error("Shortcuts are unavailable")
            check(apps.hasShortcutHostPermission()) { "NX Home must be the default Home app" }
            apps.startShortcut(component.packageName, shortcutId, null, null, Process.myUserHandle())
            result.success(true)
        } catch (e: IllegalArgumentException) {
            result.error("INVALID_ARGUMENT", e.message, null)
        } catch (e: Exception) {
            result.error("SHORTCUT_FAILED", e.message ?: "Cannot open shortcut", null)
        }
    }

    private val listenerComponent by lazy { ComponentName(this, NxNotificationListener::class.java) }

    private fun notificationAccessGranted(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == listenerComponent }
    }

    private fun badges(): Map<String, Any> {
        val granted = notificationAccessGranted()
        return mapOf(
            "enabled" to granted,
            "packages" to if (granted) NxNotificationListener.badged.toList() else emptyList(),
        )
    }

    private fun openNotificationAccess(result: MethodChannel.Result) {
        val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, listenerComponent.flattenToString())
        try {
            startActivity(detail)
            result.success(true)
        } catch (_: Exception) {
            openSystemScreen(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, result)
        }
    }

    private var packageCallback: LauncherApps.Callback? = null

    /** Tells Flutter when apps are installed, removed or changed so Home stays current. */
    private fun registerPackageCallback() {
        if (packageCallback != null) return
        val apps = launcherApps ?: return
        val callback = object : LauncherApps.Callback() {
            private fun notify(event: String, packageName: String?) {
                if (packageName != null) channel?.invokeMethod(event, mapOf("packageName" to packageName))
            }
            override fun onPackageAdded(packageName: String?, user: UserHandle?) =
                notify("packageAdded", packageName)
            override fun onPackageRemoved(packageName: String?, user: UserHandle?) =
                notify("packagesChanged", packageName)
            override fun onPackageChanged(packageName: String?, user: UserHandle?) =
                notify("packagesChanged", packageName)
            override fun onPackagesAvailable(names: Array<out String>?, user: UserHandle?, replacing: Boolean) =
                notify("packagesChanged", names?.firstOrNull())
            override fun onPackagesUnavailable(names: Array<out String>?, user: UserHandle?, replacing: Boolean) =
                notify("packagesChanged", names?.firstOrNull())
        }
        apps.registerCallback(callback, mainHandler)
        packageCallback = callback
    }

    private fun openWallpaperPicker(result: MethodChannel.Result) {
        try {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Wallpaper & style"))
            result.success(true)
        } catch (e: Exception) {
            result.error("WALLPAPER_UNAVAILABLE", e.message ?: "Cannot open wallpapers", null)
        }
    }

    private fun applyCuteLockWallpaper(): Map<String, Int> {
        val manager = getSystemService(WallpaperManager::class.java)
            ?: error("Wallpaper service is unavailable")
        check(manager.isWallpaperSupported && manager.isSetWallpaperAllowed) {
            "Wallpaper changes are unavailable on this device"
        }
        val homeBefore = manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM)
        val lockBefore = manager.getWallpaperId(WallpaperManager.FLAG_LOCK)
        val bitmap = assets.open("flutter_assets/assets/nx-lock-wallpaper.png").use {
            BitmapFactory.decodeStream(it) ?: error("NX wallpaper could not be decoded")
        }
        val appliedId = try {
            manager.setBitmap(bitmap, null, false, WallpaperManager.FLAG_LOCK)
        } finally {
            bitmap.recycle()
        }
        check(appliedId > 0) { "Android did not apply the lock wallpaper" }
        val homeAfter = manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM)
        val lockAfter = manager.getWallpaperId(WallpaperManager.FLAG_LOCK)
        Log.i("NXHomeTheme", "lockWallpaper applied=$appliedId home=$homeBefore->$homeAfter lock=$lockBefore->$lockAfter")
        return mapOf("wallpaperId" to appliedId, "homeBefore" to homeBefore,
            "homeAfter" to homeAfter, "lockBefore" to lockBefore, "lockAfter" to lockAfter)
    }

    private fun requestHomeRole(result: MethodChannel.Result) {
        try {
            if (isDefaultHome()) {
                result.success(true)
                return
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roles = getSystemService(RoleManager::class.java)
                if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    startActivity(roles.createRequestRoleIntent(RoleManager.ROLE_HOME))
                    result.success(true)
                    return
                }
            }
            openSystemScreen(Settings.ACTION_HOME_SETTINGS, result)
        } catch (e: Exception) {
            result.error("HOME_ROLE_UNAVAILABLE", e.message ?: "Cannot choose home app", null)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            channel?.invokeMethod("homePressed", null)
        }
    }

    override fun onStart() {
        super.onStart()
        widgetController?.onStart()
        // The surface is new after a swipe home: ask Dart for a frame right away (see main.dart 'visible').
        channel?.invokeMethod("visible", null)
        if (Build.VERSION.SDK_INT >= 27 && wallpaperColorsListener == null) {
            val manager = getSystemService(WallpaperManager::class.java)
            if (manager != null) {
                val listener = WallpaperManager.OnColorsChangedListener { _, changed ->
                    if (changed and WallpaperManager.FLAG_SYSTEM != 0) {
                        channel?.invokeMethod("wallpaperChanged", null)
                    }
                }
                runCatching { manager.addOnColorsChangedListener(listener, mainHandler) }
                    .onSuccess { wallpaperColorsListener = listener }
            }
        }
    }

    override fun onStop() {
        widgetController?.onStop()
        if (Build.VERSION.SDK_INT >= 27) {
            wallpaperColorsListener?.let { listener ->
                runCatching {
                    getSystemService(WallpaperManager::class.java)
                        ?.removeOnColorsChangedListener(listener)
                }
            }
            wallpaperColorsListener = null
        }
        super.onStop()
    }

    @Deprecated("Android widget binding uses the standard Activity result flow")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_EXPORT_LAYOUT || requestCode == REQUEST_IMPORT_LAYOUT) {
            finishLayoutDocument(requestCode, if (resultCode == RESULT_OK) data?.data else null)
            return
        }
        widgetController?.onActivityResult(requestCode, resultCode, data)
    }

    // ---- Home layout backup / restore through the system file picker ----------------------

    private var layoutResult: MethodChannel.Result? = null
    private var layoutExport: String? = null

    private fun exportLayout(call: MethodCall, result: MethodChannel.Result) {
        val json = call.argument<String>("json")
        if (json == null || json.length > MAX_LAYOUT_BYTES) {
            result.error("INVALID_ARGUMENT", "A layout document is required", null)
            return
        }
        if (layoutResult != null) {
            result.error("BUSY", "Another layout file is being chosen", null)
            return
        }
        layoutResult = result
        layoutExport = json
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/json")
            .putExtra(Intent.EXTRA_TITLE, "nx-home-layout.json")
        startLayoutPicker(intent, REQUEST_EXPORT_LAYOUT)
    }

    private fun importLayout(result: MethodChannel.Result) {
        if (layoutResult != null) {
            result.error("BUSY", "Another layout file is being chosen", null)
            return
        }
        layoutResult = result
        layoutExport = null
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain", "application/octet-stream"))
        startLayoutPicker(intent, REQUEST_IMPORT_LAYOUT)
    }

    private fun startLayoutPicker(intent: Intent, requestCode: Int) {
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, requestCode)
        } catch (e: Exception) {
            layoutResult?.error("PICKER_UNAVAILABLE", e.message ?: "No file picker", null)
            layoutResult = null
            layoutExport = null
        }
    }

    /** Writes or reads the chosen document off the main thread; null [uri] means cancelled. */
    private fun finishLayoutDocument(requestCode: Int, uri: android.net.Uri?) {
        val result = layoutResult ?: return
        val export = layoutExport
        layoutResult = null
        layoutExport = null
        if (uri == null) {
            result.success(null)
            return
        }
        background(result, "LAYOUT_FILE_FAILED", preferenceWorker) {
            if (requestCode == REQUEST_EXPORT_LAYOUT) {
                contentResolver.openOutputStream(uri, "wt")!!.use { it.write(export!!.toByteArray()) }
                true
            } else {
                contentResolver.openInputStream(uri)!!.use { input ->
                    val bytes = input.readNBytes(MAX_LAYOUT_BYTES + 1)
                    require(bytes.size <= MAX_LAYOUT_BYTES) { "That file is too large to be a layout" }
                    String(bytes, Charsets.UTF_8)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        widgetController?.onResume()
        resumedForTheme = true
        channel?.invokeMethod("resumed", null)
        mainHandler.post { deliverUnlockIfReady() }
    }

    override fun onPause() {
        resumedForTheme = false
        // Home is about to be covered: keep a screenshot for NX Quickstep's swipe-home backdrop.
        HomeSnapshot.capture(this, workers)
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) channel?.invokeMethod("visible", null)
        if (hasFocus) deliverUnlockIfReady()
    }

    private fun deliverUnlockIfReady() {
        if (pendingUnlockUntil == 0L) return
        if (SystemClock.elapsedRealtime() > pendingUnlockUntil) {
            pendingUnlockUntil = 0L
        } else if (resumedForTheme && hasWindowFocus() && channel != null) {
            pendingUnlockUntil = 0L
            Log.i("NXHomeTheme", "userPresent: NX Home reveal")
            channel?.invokeMethod("unlocked", null)
        }
    }

    override fun cleanUpFlutterEngine(flutterEngine: FlutterEngine) {
        widgetController?.close()
        widgetController = null
        channel?.setMethodCallHandler(null)
        channel = null
        super.cleanUpFlutterEngine(flutterEngine)
    }

    private val themesObserver = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            channel?.invokeMethod("iconPackChanged", null)
        }
    }

    /** A .nxtheme pack's own icons (NX Themes 2.9+): the pack id and a stamp that changes when it is re-imported. */
    private fun activeHomeIcons(): Pair<String?, Long> = runCatching {
        contentResolver.query(NX_THEMES_STATE, null, null, null, null)?.use { cursor ->
            val column = cursor.getColumnIndex("homeIcons")
            if (!cursor.moveToFirst() || column < 0 || cursor.isNull(column)) return@use null
            cursor.getString(column) to cursor.getLong(cursor.getColumnIndexOrThrow("homeIconsStamp"))
        }
    }.getOrNull() ?: (null to 0L)

    /** The pack's PNG icons by kind, read from NX Themes' state provider (kinds the pack lacks are left out). */
    private fun getPackIcons(): Map<String, ByteArray> = PACK_ICON_KINDS.mapNotNull { kind ->
        runCatching {
            contentResolver.openInputStream(NX_THEMES_STATE.buildUpon().appendPath("icon").appendPath(kind).build())
                ?.use { kind to it.readBytes() }
        }.getOrNull()
    }.toMap()

    /** Read both values from the same provider row, including support for an older icon-only provider. */
    private fun activeTheme(): Pair<String, String?> = runCatching {
        contentResolver.query(NX_THEMES_STATE, null, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val pack = cursor.getString(cursor.getColumnIndexOrThrow("iconPack")) ?: "nx"
            val themeColumn = cursor.getColumnIndex("themeId")
            val id = if (themeColumn >= 0) cursor.getString(themeColumn) else null
            pack to id
        }
    }.getOrNull() ?: ("nx" to null)

    override fun onDestroy() {
        runCatching { contentResolver.unregisterContentObserver(themesObserver) }
        NxNotificationListener.onChange = null
        packageCallback?.let { launcherApps?.unregisterCallback(it) }
        packageCallback = null
        widgetController?.close()
        widgetController = null
        if (unlockReceiverRegistered) {
            unregisterReceiver(unlockReceiver)
            unlockReceiverRegistered = false
        }
        workers.shutdownNow()
        preferenceWorker.shutdownNow()
        super.onDestroy()
    }

    companion object {
        private val NX_THEMES_STATE: android.net.Uri = android.net.Uri.parse("content://dev.nx1.themes.state")
        /** Same list as DataPacks.ICON_KINDS in NX Themes. */
        private val PACK_ICON_KINDS = listOf("phone", "messaging", "camera", "settings", "files", "gallery", "clock",
            "calendar", "contacts", "search", "browser", "calculator", "recorder", "compass", "remote", "themes", "generic",
            "keyboard", "wallpaper", "live_wallpaper", "sim")
        /** Apps whose own launcher label is broken, by package. */
        private val LABEL_OVERRIDES = mapOf("com.wtwd.compass" to R.string.label_compass)

        private const val CHANNEL = "nx_home/launcher"
        private const val FOLDER_PREFIX = "folder:"
        private const val DOCK_SLOTS = 4
        private const val MAX_SHORTCUTS = 4
        const val MAX_PAGES = 7
        private const val MAX_LAYOUT_BYTES = 256 * 1024
        private const val REQUEST_EXPORT_LAYOUT = 0x4e58
        private const val REQUEST_IMPORT_LAYOUT = 0x4e59
        private const val MAX_CELLS = 24
        private val FOLDER_ID = Regex("folder:[0-9]+")
        private val HOME_CARD_IDS = listOf("clock", "wifi", "battery")
        private val DEFAULT_HOME_CARDS = listOf(emptyList(), emptyList(), HOME_CARD_IDS)
    }
}
