package dev.nx1.status;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.telephony.ServiceState;
import android.telephony.SignalStrength;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.util.AttributeSet;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** CP3A status-bar host. Uses existing SystemUI permissions and actual SDK data.
 * No exported component, new permission, synthetic radio state or global blacklist.
 */
public final class NxStatusView extends View {
    private static final String TAG = "NXStatus";
    private final Handler main = new Handler(Looper.getMainLooper());
    private final NxStatusDrawable glyph = new NxStatusDrawable(new NxStatusState(
            -1, false, false, 0, false, false, false, 0, false));
    private final Set<String> ownedSlots = new HashSet<>();
    private ExecutorService reader;
    private boolean attached, receiverRegistered, reading, ready, darkBound;
    private boolean hideMobile, hideBattery;
    private int generation;
    private int readId;
    private long lastGoodRead;
    private ArrayList<Rect> darkAreas;
    private int dispatchedTint = Color.WHITE;
    private Object darkDispatcher, darkReceiver;
    private Method removeDarkReceiver;
    private ViewGroup iconContainer;
    private View hiddenBattery;
    private int priorBatteryVisibility, tint = Color.WHITE;
    private String lastLog = "";
    private NxStatusState snapshot;

    public NxStatusView(Context context) { this(context, null); }
    public NxStatusView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setVisibility(GONE);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setClickable(false);
        glyph.setCallback(this);
    }

    private final BroadcastReceiver changed = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { refreshSoon(); }
    };
    private final ConnectivityManager.NetworkCallback networkChanged =
            new ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(Network n) { refreshSoon(); }
                @Override public void onLost(Network n) { refreshSoon(); }
                @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities c) {
                    refreshSoon();
                }
            };
    private ConnectivityManager connectivity;
    private boolean networkRegistered;
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            refreshSoon();
            if (ready && SystemClock.elapsedRealtime() - lastGoodRead > 20000) {
                failOpen("stale service snapshot", new IllegalStateException());
            }
            if (attached) main.postDelayed(this, 10000);
        }
    };
    private final ViewTreeObserver.OnPreDrawListener beforeDraw = () -> {
        try {
            if (attached && ready) {
                if (!featureEnabled()) {
                    ready = false; setVisibility(GONE); restoreNativeSlots(); return true;
                }
                if (darkBound) resolveDarkTint();
                updateNativeSlots();
                updateTuner();
                publishCompose();
            }
        } catch (Throwable error) { failOpen("slot binding", error); }
        return true;
    };

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        generation++;
        ready = reading = false;
        snapshot = null;
        iconContainer = null;
        darkAreas = null;
        attached = true;
        restoreTuner();
        reader = Executors.newSingleThreadExecutor();
        getViewTreeObserver().addOnPreDrawListener(beforeDraw);
        try {
            IntentFilter f = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            f.addAction(WifiManager.RSSI_CHANGED_ACTION);
            f.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
            f.addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
            f.addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED);
            f.addAction("android.intent.action.SIM_STATE_CHANGED");
            f.addAction("android.intent.action.ACTION_DEFAULT_DATA_SUBSCRIPTION_CHANGED");
            f.addAction("android.hardware.usb.action.USB_PORT_COMPLIANCE_CHANGED");
            getContext().registerReceiver(changed, f, Context.RECEIVER_EXPORTED);
            receiverRegistered = true;
            connectivity = getContext().getSystemService(ConnectivityManager.class);
            if (connectivity != null) {
                connectivity.registerDefaultNetworkCallback(networkChanged);
                networkRegistered = true;
            }
        } catch (Throwable error) { logFailure("event subscription", error); }
        bindDarkReceiver();
        main.post(poll);
        Log.i(TAG, "host attached; actual service inputs pending");
    }

    @Override protected void onDetachedFromWindow() {
        attached = false;
        generation++;
        ready = reading = false;
        main.removeCallbacks(poll);
        main.removeCallbacks(readNow);
        if (getViewTreeObserver().isAlive()) getViewTreeObserver().removeOnPreDrawListener(beforeDraw);
        restoreNativeSlots();
        try { if (receiverRegistered) getContext().unregisterReceiver(changed); }
        catch (Throwable ignored) { }
        try { if (networkRegistered) connectivity.unregisterNetworkCallback(networkChanged); }
        catch (Throwable ignored) { }
        try { if (darkBound) removeDarkReceiver.invoke(darkDispatcher, darkReceiver); }
        catch (Throwable ignored) { }
        receiverRegistered = networkRegistered = darkBound = false;
        darkDispatcher = darkReceiver = null;
        iconContainer = null;
        snapshot = null;
        if (reader != null) reader.shutdownNow();
        super.onDetachedFromWindow();
    }

    private void refreshSoon() {
        main.post(() -> {
            if (!attached) return;
            main.removeCallbacks(readNow);
            main.postDelayed(readNow, 100);
        });
    }
    private final Runnable readNow = () -> {
        if (!attached || reading || reader == null || reader.isShutdown()) return;
        if (!featureEnabled()) {
            ready = false; setVisibility(GONE); restoreNativeSlots(); return;
        }
        reading = true;
        final int taskGeneration = generation;
        final int taskId = ++readId;
        final long started = SystemClock.elapsedRealtime();
        main.postDelayed(() -> {
            if (attached && generation == taskGeneration && readId == taskId && reading) {
                failOpen("service read timeout", new IllegalStateException());
            }
        }, 5000);
        reader.execute(() -> {
            try {
                Reading r = readServices();
                main.post(() -> {
                    if (!attached || generation != taskGeneration) return;
                    reading = false;
                    if (SystemClock.elapsedRealtime() - started > 5000) {
                        failOpen("late service snapshot", new IllegalStateException());
                    } else apply(r);
                });
            } catch (Throwable error) {
                main.post(() -> {
                    if (!attached || generation != taskGeneration) return;
                    reading = false; failOpen("service read", error);
                });
            }
        });
    };

    private static final class Reading {
        final NxStatusState state;
        final boolean mobileSafe, batterySafe;
        Reading(NxStatusState state, boolean mobileSafe, boolean batterySafe) {
            this.state = state; this.mobileSafe = mobileSafe; this.batterySafe = batterySafe;
        }
    }

    @SuppressWarnings("deprecation")
    private Reading readServices() {
        Context c = getContext();
        Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b == null) throw new IllegalStateException("Battery source unavailable");
        int raw = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        int battery = raw >= 0 && scale > 0 ? Math.min(100, Math.round(raw * 100f / scale)) : -1;
        int batteryStatus = b.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN);
        boolean plugged = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        boolean incompatible = b.getIntExtra("invalid_charger", 0) != 0;
        boolean nativeUsbPolicyKnown = !plugged;
        if (plugged) {
            try {
                boolean warning = ((Boolean) Class.forName("com.android.settingslib.Utils")
                        .getMethod("containsIncompatibleChargers", Context.class, String.class)
                        .invoke(null, c, TAG)).booleanValue();
                incompatible |= warning;
                nativeUsbPolicyKnown = true;
            } catch (Throwable unavailable) { nativeUsbPolicyKnown = false; }
        }
        boolean charging = !incompatible && (batteryStatus == BatteryManager.BATTERY_STATUS_CHARGING
                || (batteryStatus == BatteryManager.BATTERY_STATUS_FULL && plugged));

        ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
        if (cm == null) throw new IllegalStateException("Wi-Fi source unavailable");
        boolean connected = false, validated = false, wifiKnown = false;
        Network active = cm.getActiveNetwork();
        NetworkCapabilities selectedWifi = null, onlyWifi = null;
        int wifiCount = 0;
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities caps = cm.getNetworkCapabilities(n);
            if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                wifiCount++;
                onlyWifi = caps;
                if (n.equals(active)) selectedWifi = caps;
            }
        }
        if (selectedWifi == null && wifiCount == 1) selectedWifi = onlyWifi;
        if (wifiCount > 1 && selectedWifi == null) throw new IllegalStateException("Wi-Fi selection unresolved");
        connected = selectedWifi != null;
        int wifiLevel = 0;
        if (connected) {
            validated = selectedWifi.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
            WifiInfo info = selectedWifi.getTransportInfo() instanceof WifiInfo
                    ? (WifiInfo) selectedWifi.getTransportInfo() : null;
            if (info != null && info.getRssi() > -127 && info.getRssi() < 0) {
                wifiLevel = Math.min(4, Math.max(0, WifiManager.calculateSignalLevel(info.getRssi(), 5)));
                wifiKnown = true;
            }
        }

        boolean hasTelephony = c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY);
        TelephonyManager tm = c.getSystemService(TelephonyManager.class);
        if (hasTelephony && tm == null) throw new IllegalStateException("Telephony unavailable");
        int simState = tm == null ? TelephonyManager.SIM_STATE_ABSENT : tm.getSimState();
        if (hasTelephony && simState == TelephonyManager.SIM_STATE_UNKNOWN) {
            throw new IllegalStateException("SIM presence not yet resolved");
        }
        boolean simPresent = hasTelephony && simState != TelephonyManager.SIM_STATE_ABSENT;
        int simLevel = 0;
        boolean simKnown = false, mobileSafe = false, roaming = false;
        String dataType = null;
        if (simPresent && tm != null) {
            try {
                int sub = SubscriptionManager.getDefaultDataSubscriptionId();
                TelephonyManager selected = SubscriptionManager.isValidSubscriptionId(sub)
                        ? tm.createForSubscriptionId(sub) : tm;
                ServiceState service = selected.getServiceState();
                SignalStrength signal = selected.getSignalStrength();
                simKnown = service != null && service.getState() == ServiceState.STATE_IN_SERVICE
                        && signal != null;
                simLevel = simKnown ? Math.min(4, Math.max(0, signal.getLevel())) : 0;
                SubscriptionManager subscriptions = c.getSystemService(SubscriptionManager.class);
                roaming = service != null && service.getRoaming();
                // Roaming is drawn on the NX glyph ("R"), so it no longer needs the native icon.
                if (!connected) dataType = dataLabel(cm, selected);
                mobileSafe = simKnown && subscriptions != null
                        && subscriptions.getActiveSubscriptionInfoCount() == 1
                        && Settings.Global.getInt(c.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) == 0;
            } catch (SecurityException unavailable) { simKnown = false; simLevel = 0; }
        } else mobileSafe = !simPresent;
        PowerManager power = c.getSystemService(PowerManager.class);
        int health = b.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN);
        // Low levels stay on the NX ring: it turns peach/red itself (NxStatusDrawable.levelColor).
        boolean batterySafe = battery >= 0 && !incompatible && nativeUsbPolicyKnown
                && b.getBooleanExtra(BatteryManager.EXTRA_PRESENT, false)
                && b.getIntExtra("android.os.extra.CHARGING_STATUS", 1) != 4
                && health == BatteryManager.BATTERY_HEALTH_GOOD
                && power != null && !power.isPowerSaveMode();
        return new Reading(new NxStatusState(battery, charging, connected, wifiLevel,
                connected && validated, connected && wifiKnown, simPresent, simLevel, simKnown,
                roaming, dataType),
                mobileSafe, batterySafe);
    }

    private void apply(Reading r) {
        if (!featureEnabled()) { ready = false; setVisibility(GONE); restoreNativeSlots(); return; }
        if (!darkBound) bindDarkReceiver();
        if (!darkBound) { failOpen("native tint unavailable", new IllegalStateException()); return; }
        lastGoodRead = SystemClock.elapsedRealtime();
        ready = true; hideMobile = r.mobileSafe; hideBattery = r.batterySafe;
        if (!r.state.equals(snapshot)) {
            snapshot = r.state;
            glyph.setStatus(snapshot);
            setContentDescription(description(snapshot));
            String summary = "battery=" + snapshot.batteryPercent + " charging=" + snapshot.charging
                    + " wifi=" + snapshot.wifiConnected + "/" + snapshot.wifiLevel
                    + " wifiKnown=" + snapshot.wifiSignalKnown + " validated=" + snapshot.wifiValidated
                    + " sim=" + snapshot.simPresent + "/" + snapshot.simLevel + " simKnown=" + snapshot.signalKnown
                    + " roaming=" + snapshot.roaming + " data=" + snapshot.dataType;
            if (!summary.equals(lastLog)) { Log.i(TAG, summary); lastLog = summary; }
        }
        setVisibility(VISIBLE);
        publishCompose();
        invalidate();
    }

    /** Short network label while mobile data is the active transport; null otherwise. */
    @SuppressWarnings("deprecation")
    private static String dataLabel(ConnectivityManager cm, TelephonyManager tm) {
        Network active = cm.getActiveNetwork();
        NetworkCapabilities caps = active == null ? null : cm.getNetworkCapabilities(active);
        if (caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return null;
        int type;
        try { type = tm.getDataNetworkType(); } catch (SecurityException e) { return null; }
        switch (type) {
            case TelephonyManager.NETWORK_TYPE_NR: return "5G";
            case TelephonyManager.NETWORK_TYPE_LTE:
            case TelephonyManager.NETWORK_TYPE_IWLAN: return "4G";
            case TelephonyManager.NETWORK_TYPE_UMTS: case TelephonyManager.NETWORK_TYPE_HSDPA:
            case TelephonyManager.NETWORK_TYPE_HSUPA: case TelephonyManager.NETWORK_TYPE_HSPA:
            case TelephonyManager.NETWORK_TYPE_HSPAP: case TelephonyManager.NETWORK_TYPE_TD_SCDMA:
            case TelephonyManager.NETWORK_TYPE_EVDO_0: case TelephonyManager.NETWORK_TYPE_EVDO_A:
            case TelephonyManager.NETWORK_TYPE_EVDO_B: case TelephonyManager.NETWORK_TYPE_EHRPD: return "3G";
            case TelephonyManager.NETWORK_TYPE_EDGE: return "E";
            case TelephonyManager.NETWORK_TYPE_GPRS: case TelephonyManager.NETWORK_TYPE_GSM: return "G";
            default: return null;
        }
    }

    private String description(NxStatusState s) {
        return (s.batteryPercent < 0 ? "Battery level unavailable" : "Battery " + s.batteryPercent + " percent")
                + (s.charging ? ", charging" : "")
                + (s.wifiConnected ? (s.wifiSignalKnown ? "; Wi-Fi " + s.wifiLevel + " of 4" : "; Wi-Fi strength unavailable")
                + (s.wifiValidated ? "" : ", no validated Internet") : "; Wi-Fi disconnected")
                + (!s.simPresent ? "; no SIM" : s.signalKnown ? "; cellular " + s.simLevel + " of 4" : "; cellular strength unavailable")
                + (s.roaming ? ", roaming" : "") + (s.dataType != null ? ", mobile data " + s.dataType : "");
    }

    private void updateNativeSlots() throws Exception {
        if (iconContainer == null) {
            int id = getResources().getIdentifier("statusIcons", "id", "com.android.systemui");
            View v = getRootView().findViewById(id);
            if (v instanceof ViewGroup) iconContainer = (ViewGroup) v;
        }
        if (iconContainer == null) return;
        Set<String> slots = new HashSet<>();
        for (int i = 0; i < iconContainer.getChildCount(); i++) {
            try {
                View child = iconContainer.getChildAt(i);
                String slot = (String) child.getClass().getMethod("getSlot").invoke(child);
                slots.add(slot);
            } catch (ReflectiveOperationException ignored) { continue; }
        }
        for (String slot : new String[]{"wifi", "mobile", "stacked_mobile", "battery"}) {
            boolean hide = ready && slots.contains(slot) && (slot.equals("wifi")
                    ? (!snapshot.wifiConnected || snapshot.wifiSignalKnown)
                    : (slot.equals("battery") ? hideBattery : hideMobile));
            if (hide && !ownedSlots.contains(slot)) {
                Field ignored = iconContainer.getClass().getField("mIgnoredSlots");
                Object existing = ignored.get(iconContainer);
                if (existing instanceof Set && ((Set<?>) existing).contains(slot)) continue;
                iconContainer.getClass().getMethod("addIgnoredSlot", String.class).invoke(iconContainer, slot);
                ownedSlots.add(slot);
                Log.i(TAG, "owns native slot " + slot);
            } else if (!hide && ownedSlots.remove(slot)) {
                iconContainer.getClass().getMethod("removeIgnoredSlot", String.class).invoke(iconContainer, slot);
            }
        }
        // The native battery may be a dedicated sibling, not a status-icon slot.
        if (hideBattery && hiddenBattery == null) {
            int id = getResources().getIdentifier("battery", "id", "com.android.systemui");
            View batteryView = id == 0 ? null : getRootView().findViewById(id);
            if (batteryView != null && batteryView.getVisibility() == VISIBLE
                    && batteryView != this && batteryView != iconContainer
                    && !isAncestor(batteryView, iconContainer)) {
                hiddenBattery = batteryView;
                priorBatteryVisibility = batteryView.getVisibility();
                batteryView.setVisibility(GONE);
                Log.i(TAG, "owns dedicated battery view");
            }
        } else if (!hideBattery && hiddenBattery != null) {
            if (hiddenBattery.getVisibility() == GONE) hiddenBattery.setVisibility(priorBatteryVisibility);
            hiddenBattery = null;
        }
    }

    private static boolean isAncestor(View maybeParent, View child) {
        for (android.view.ViewParent p = child.getParent(); p instanceof View; p = p.getParent()) {
            if (p == maybeParent) return true;
        }
        return false;
    }

    private void restoreNativeSlots() {
        restoreTuner();
        NxComposeState.publish(this, 0);
        if (iconContainer != null) for (String slot : new HashSet<>(ownedSlots)) {
            try { iconContainer.getClass().getMethod("removeIgnoredSlot", String.class).invoke(iconContainer, slot); }
            catch (Throwable ignored) { }
        }
        ownedSlots.clear();
        if (hiddenBattery != null) {
            if (hiddenBattery.getVisibility() == GONE) hiddenBattery.setVisibility(priorBatteryVisibility);
            hiddenBattery = null;
        }
    }

    /** The native battery bridge also checks live ownership at the actual call site. */
    public boolean canReplaceNativeBattery() {
        return attached && ready && hideBattery && featureEnabled() && isShown()
                && getWindowVisibility() == VISIBLE
                && SystemClock.elapsedRealtime() - lastGoodRead <= 20000;
    }

    private void publishCompose() {
        NxComposeState.publish(this, canReplaceNativeBattery() ? NxComposeState.BATTERY : 0);
    }

    private static final String TUNER_ORIGINAL = "nx_status_tuner_original";
    private static final String TUNER_OWNED = "nx_status_tuner_owned";

    private String secure(String key) {
        return Settings.Secure.getString(getContext().getContentResolver(), key);
    }
    private void putSecure(String key, String value) {
        if (!Settings.Secure.putString(getContext().getContentResolver(), key, value)) {
            throw new IllegalStateException("Native tuner write failed");
        }
    }
    private String nativeDefaults() {
        int id = getResources().getIdentifier("config_statusBarIconsToExclude", "array", "com.android.systemui");
        if (id == 0) throw new IllegalStateException("Native icon defaults unavailable");
        return String.join(",", getResources().getStringArray(id));
    }
    private static Set<String> tokens(String raw) {
        Set<String> result = new LinkedHashSet<>();
        if (raw != null) for (String item : raw.split(",")) if (!item.isEmpty()) result.add(item);
        return result;
    }
    private String effective(String raw) { return raw == null ? nativeDefaults() : raw; }

    private void commitTuner(NxTunerPlan.Plan plan, String oldOriginal, String oldOwned) {
        String original = plan.originalJournal != null ? plan.originalJournal : oldOriginal;
        Set<String> transition = tokens(oldOwned); transition.addAll(tokens(plan.ownedJournal));
        // Only these represented signal slots can ever enter our durable journal.
        transition.retainAll(java.util.Arrays.asList("wifi", "mobile", "stacked_mobile"));
        if (original != null) putSecure(TUNER_ORIGINAL, original);
        if (!transition.isEmpty()) putSecure(TUNER_OWNED, String.join(",", transition));
        String value = plannedTunerValue(plan, original);
        // Release journal ownership only AFTER the actual native setting commits.
        putSecure("icon_blacklist", value);
        putSecure(TUNER_OWNED, plan.ownedJournal);
        putSecure(TUNER_ORIGINAL, plan.originalJournal);
    }

    private String plannedTunerValue(NxTunerPlan.Plan plan, String original) {
        return plan.ownedJournal == null && NxTunerPlan.NULL_ORIGINAL.equals(original)
                && tokens(plan.value).equals(tokens(nativeDefaults())) ? null : plan.value;
    }

    private void updateTuner() {
        if (!attached || !ready || !isShown() || !featureEnabled()) { restoreTuner(); return; }
        Set<String> requested = new HashSet<>();
        if (!snapshot.wifiConnected || snapshot.wifiSignalKnown) requested.add("wifi");
        if (hideMobile) { requested.add("mobile"); requested.add("stacked_mobile"); }
        String current = secure("icon_blacklist"), original = secure(TUNER_ORIGINAL), owned = secure(TUNER_OWNED);
        if (current == null && original == null) original = NxTunerPlan.NULL_ORIGINAL;
        NxTunerPlan.Plan plan = NxTunerPlan.update(effective(current), original, owned, requested);
        String next = plannedTunerValue(plan, original);
        if (!java.util.Objects.equals(current, next) || !java.util.Objects.equals(owned, plan.ownedJournal)) {
            commitTuner(plan, original, owned);
        }
    }

    private void restoreTuner() {
        try {
            String original = secure(TUNER_ORIGINAL), owned = secure(TUNER_OWNED);
            if (original == null && owned == null) return;
            String raw = secure("icon_blacklist");
            NxTunerPlan.Plan plan = NxTunerPlan.restore(effective(raw), original, owned);
            commitTuner(plan, original, owned);
        } catch (Throwable error) { logFailure("native tuner restore", error); }
    }

    @Override protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        // This callback can run from View's constructor before our fields initialize.
        if (main != null && attached) main.post(() -> {
            if (!attached) return;
            if (!isShown()) restoreTuner();
            publishCompose();
        });
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (main != null && attached) main.post(() -> {
            if (!attached) return;
            if (visibility != VISIBLE) restoreTuner();
            publishCompose();
        });
    }

    private void bindDarkReceiver() {
        try {
            final int boundGeneration = generation;
            Class<?> dependency = Class.forName("com.android.systemui.Dependency");
            Object instance = dependency.getField("sDependency").get(null);
            Object lazy = dependency.getField("mDarkIconDispatcher").get(instance);
            darkDispatcher = Class.forName("dagger.Lazy").getMethod("get").invoke(lazy);
            Class<?> receiver = Class.forName("com.android.systemui.plugins.DarkIconDispatcher$DarkReceiver");
            darkReceiver = Proxy.newProxyInstance(receiver.getClassLoader(), new Class<?>[]{receiver}, (proxy, method, args) -> {
                if (method.getName().equals("hashCode")) return System.identityHashCode(proxy);
                if (method.getName().equals("equals")) return proxy == args[0];
                if (method.getName().equals("toString")) return "NxStatusDarkReceiver";
                if (!attached || generation != boundGeneration) return null;
                if (method.getName().equals("onDarkChanged") || method.getName().equals("onDarkChangedWithContrast")) {
                    @SuppressWarnings("unchecked") ArrayList<Rect> areas = (ArrayList<Rect>) args[0];
                    darkAreas = areas == null ? null : new ArrayList<>(areas);
                    dispatchedTint = ((Number) args[method.getName().equals("onDarkChanged") ? 2 : 1]).intValue();
                    resolveDarkTint();
                }
                return null;
            });
            Method add = darkDispatcher.getClass().getMethod("addDarkReceiver", receiver);
            removeDarkReceiver = darkDispatcher.getClass().getMethod("removeDarkReceiver", receiver);
            add.invoke(darkDispatcher, darkReceiver);
            darkBound = true;
            Log.i(TAG, "native dark-area tint bound");
        } catch (Throwable error) { logFailure("dark receiver unavailable", error); }
    }

    private boolean inTintArea(ArrayList<Rect> areas) {
        if (areas == null || areas.isEmpty()) return true;
        int[] position = new int[2]; getLocationOnScreen(position);
        for (Rect r : areas) {
            if (r.isEmpty()) return true;
            int width = Math.max(0, Math.min(position[0] + getWidth(), r.right) - Math.max(position[0], r.left));
            if (r.top <= 0 && width > getWidth() / 2) return true;
        }
        return false;
    }

    private void resolveDarkTint() {
        if (getWidth() > 0) setResolvedTint(inTintArea(darkAreas) ? dispatchedTint : Color.WHITE);
    }
    private void setResolvedTint(int color) {
        if (tint != color) { tint = color; glyph.setColor(color); invalidate(); }
    }
    private void failOpen(String operation, Throwable error) {
        ready = false; setVisibility(GONE); restoreNativeSlots(); logFailure(operation, error);
    }
    private static void logFailure(String operation, Throwable error) {
        Log.w(TAG, operation + ": " + error.getClass().getSimpleName());
    }
    private boolean featureEnabled() {
        try {
            return Settings.Secure.getInt(getContext().getContentResolver(),
                    "nx_combined_status_enabled", 1) != 0;
        } catch (Throwable unavailable) { return false; }
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (ready) {
            int size = Math.min(Math.round(32 * getResources().getDisplayMetrics().density), Math.min(getWidth(), getHeight()));
            int left = (getWidth() - size) / 2, top = (getHeight() - size) / 2;
            glyph.setBounds(left, top, left + size, top + size); glyph.draw(canvas);
        }
    }
    @Override protected boolean verifyDrawable(android.graphics.drawable.Drawable who) {
        return who == glyph || super.verifyDrawable(who);
    }
}
