import 'nx_icon_anchor.dart';
import 'dart:async';
import 'dart:convert';
import 'dart:ui' as ui;
import 'package:flutter/material.dart';
import 'package:flutter/physics.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/scheduler.dart';
import 'package:flutter/services.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'home_grid.dart';
import 'launcher_platform.dart';
import 'launcher_widgets.dart';
import 'nx_folder.dart';
import 'nx_icons.dart';
import 'nx_strings.dart';
import 'nx_home_widgets.dart';
import 'nx_widget_page.dart';
import 'nx_palette.dart';

Color get _bg => nxPalette.value.background;
const _panel = Color(0xFFFFFFFF);
Color get _mint => nxPalette.value.accent;
Color get _field => nxPalette.value.field;
const _muted = Color(0xFF65756B);
const _dockSlots = 4;
const _maxFolderMembers = 256;

/// Marks a Home item (shortcut, folder, NX card, widget, glance) so a double-tap on it is not "empty space".
class _HomeItemTag {
  const _HomeItemTag();
}

const _homeItemTag = _HomeItemTag();

sealed class _HomeDrag {
  const _HomeDrag(this.page);
  final int page;
}

final class _AppDrag extends _HomeDrag {
  const _AppDrag(super.page, this.app);
  final LauncherApp app;
}

final class _FolderDrag extends _HomeDrag {
  const _FolderDrag(super.page, this.folder);
  final LauncherFolder folder;
}

final class _WidgetDrag extends _HomeDrag {
  _WidgetDrag(this.widget) : super(widget.page);
  final PlacedLauncherWidget widget;
}

/// An app dragged out of All apps; it has no source page yet.
final class _DrawerAppDrag extends _HomeDrag {
  const _DrawerAppDrag(this.app) : super(-1);
  final LauncherApp app;
}

final class _NxCardDrag extends _HomeDrag {
  const _NxCardDrag(super.page, this.card);
  final NxHomeCard card;
}

class _HomePage extends StatefulWidget {
  const _HomePage({required this.dragSource, required this.child});

  final bool dragSource;
  final Widget child;

  @override
  State<_HomePage> createState() => _HomePageState();
}

class _HomePageState extends State<_HomePage>
    with AutomaticKeepAliveClientMixin<_HomePage> {
  @override
  bool get wantKeepAlive => widget.dragSource;

  @override
  void didUpdateWidget(_HomePage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.dragSource != widget.dragSource) updateKeepAlive();
  }

  @override
  Widget build(BuildContext context) {
    super.build(context);
    return widget.child;
  }
}

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  SystemChrome.setSystemUIOverlayStyle(
    const SystemUiOverlayStyle(
      statusBarColor: Colors.transparent,
      statusBarIconBrightness: Brightness.dark,
      systemNavigationBarColor: Colors.transparent,
      systemNavigationBarIconBrightness: Brightness.dark,
    ),
  );
  runApp(const NxHomeApp());
}

class NxHomeApp extends StatelessWidget {
  const NxHomeApp({super.key, this.platform, this.widgetPlatform, this.now});
  final LauncherPlatform? platform;
  final LauncherWidgets? widgetPlatform;
  final DateTime Function()? now;
  @override
  Widget build(BuildContext context) => ValueListenableBuilder<NxPaletteData>(
    valueListenable: nxPalette,
    builder: (context, _, _) => _app(),
  );

  Widget _app() => MaterialApp(
    title: 'NX Home',
    debugShowCheckedModeBanner: false,
    localizationsDelegates: GlobalMaterialLocalizations.delegates,
    supportedLocales: NxStrings.supportedLocales,
    theme: ThemeData(
      useMaterial3: true,
      brightness: Brightness.light,
      scaffoldBackgroundColor: _bg,
      colorScheme:
          ColorScheme.fromSeed(
            seedColor: _mint,
            brightness: Brightness.light,
            surface: _panel,
          ).copyWith(
            primary: _mint,
            onPrimary: Colors.white,
            onSurface: const Color(0xFF18251E),
          ),
      bottomSheetTheme: BottomSheetThemeData(
        backgroundColor: _panel,
        showDragHandle: true,
      ),
    ),
    home: LauncherScreen(
      platform: platform ?? AndroidLauncherPlatform(),
      widgetPlatform:
          widgetPlatform ?? (platform == null ? LauncherWidgets() : null),
      now: now ?? DateTime.now,
    ),
  );
}

class LauncherScreen extends StatefulWidget {
  const LauncherScreen({
    super.key,
    required this.platform,
    this.widgetPlatform,
    required this.now,
  });
  final LauncherPlatform platform;
  final LauncherWidgets? widgetPlatform;
  final DateTime Function() now;
  @override
  State<LauncherScreen> createState() => _LauncherScreenState();
}

class _LauncherScreenState extends State<LauncherScreen>
    with TickerProviderStateMixin {
  final _search = TextEditingController();
  final _searchFocus = FocusNode();
  final _pages = PageController();
  final _pageViewport = GlobalKey();
  final _itemPositions = <(int, Object), GlobalKey>{};
  List<LauncherApp> _apps = [];
  LauncherPreferences _prefs = const LauncherPreferences();
  DeviceStatus _status = const DeviceStatus();
  Timer? _clockTimer;
  Timer? _statusTimer;
  Timer? _edgeTimer;
  StreamSubscription<void>? _widgetChanges;
  bool _loading = true;
  bool _savingLayout = false;
  bool _widgetsBusy = false;
  bool _widgetsFailed = false;
  List<PlacedLauncherWidget> _placedWidgets = const [];
  int _widgetRead = 0;
  bool _drawer = false;
  int _page = 0;
  int _edge = 0;
  bool _turning = false;
  _HomeDrag? _drag;
  String? _groupTarget;
  Offset? _dragPosition;
  double _dragDistance = 0;
  double _upwardOverscroll = 0;

  /// NX drawer motion (0.19.4): 0 = Home, 1 = All apps. A swipe moves it with the finger and a spring
  /// settles it with the release velocity. The drawer slides as one retained layer (its icons are cached
  /// bitmaps, see NxIconPainter). Home fades and settles back as one snapshot image ([_HomeMotionPainter]):
  /// drawn live, its blurred label shadows and clock would be rendered again on every frame.
  late final AnimationController _drawerAnim = AnimationController(vsync: this)
    ..addListener(_syncDrawerMotion);
  final _homeSnapshot = SnapshotController();
  late final _homeMotionPainter = _HomeMotionPainter(_drawerAnim);

  /// What Home showed when [_homeSnapshot] was taken, and what it shows now ([_homeKeyOf]).
  Object? _homeSnapshotKey;
  Object? _homeKey;

  /// Paints Home once, unseen under the open drawer, so a stale snapshot is retaken before it is needed.
  bool _homeRefresh = false;
  final _barOverDrawer = ValueNotifier<bool>(false);
  bool _drawerTracking = false;
  double _drawerHeight = 600;
  bool _refreshing = false;
  String? _error;
  late final AnimationController _wakeReveal;

  /// Text in the app's language, refreshed when the locale changes.
  NxStrings _s = const NxStrings(false);

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _s = NxStrings.of(context);
  }

  @override
  void initState() {
    super.initState();
    _wakeReveal = AnimationController(
      vsync: this,
      duration: const Duration(milliseconds: 340),
      value: 1,
    );
    widget.platform.setEventHandler(_event);
    _widgetChanges = widget.widgetPlatform?.changes.listen((_) {
      if (!_widgetsBusy) _refreshWidgets();
    });
    _load();
    _refreshWidgets();
    _refreshBadges();
    _scheduleClockTick();
    _statusTimer = Timer.periodic(
      const Duration(minutes: 1),
      (_) => _refreshStatus(),
    );
  }

  @override
  void dispose() {
    _clockTimer?.cancel();
    _statusTimer?.cancel();
    _edgeTimer?.cancel();
    _widgetChanges?.cancel();
    _search.dispose();
    _searchFocus.dispose();
    _pages.dispose();
    _wakeReveal.dispose();
    _homeMotionPainter.dispose();
    _drawerAnim.dispose();
    _homeSnapshot.dispose();
    _barOverDrawer.dispose();
    widget.platform.setEventHandler(null);
    super.dispose();
  }

  void _scheduleClockTick() {
    _clockTimer?.cancel();
    final now = widget.now();
    final elapsed = Duration(
      seconds: now.second,
      milliseconds: now.millisecond,
      microseconds: now.microsecond,
    );
    _clockTimer = Timer(const Duration(minutes: 1) - elapsed, () {
      if (!mounted) return;
      setState(() {});
      _scheduleClockTick();
    });
  }

  void _event(String event) {
    if (!mounted) return;
    if (event.startsWith('packageAdded:') ||
        event.startsWith('packagesChanged')) {
      final added = event.startsWith('packageAdded:')
          ? event.substring('packageAdded:'.length)
          : null;
      if (!_loading) _refreshApps(addedPackage: added);
      return;
    }
    if (event == 'badgesChanged') {
      _refreshBadges();
      return;
    }
    if (event == 'visible') {
      // Only a redraw is needed here; 'resumed' still does the full refresh.
      SchedulerBinding.instance.scheduleForcedFrame();
      return;
    }
    if (event == 'homePressed') _home(firstPage: true);
    if (event == 'resumed') setState(() {});
    // NX Home renders into a transparent TextureView. After a swipe home WM recreates that surface, and
    // Flutter only draws when something marks the tree dirty, so the home stayed blank (wallpaper only)
    // until the next touch. Force a frame whenever the window becomes visible again.
    if (event == 'resumed' || event == 'homePressed') {
      SchedulerBinding.instance.scheduleForcedFrame();
    }
    if (event == 'unlocked') {
      if (!_loading &&
          !_drawer &&
          (ModalRoute.of(context)?.isCurrent ?? false) &&
          !MediaQuery.disableAnimationsOf(context)) {
        _wakeReveal.forward(from: 0);
      } else {
        _wakeReveal.value = 1;
      }
    }
    _scheduleClockTick();
    if (!_loading) {
      _refreshStatus();
      _refreshApps();
      _refreshBadges();
    }
  }

  Future<void> _load() async {
    try {
      final results = await Future.wait<Object>([
        widget.platform.loadApps(),
        widget.platform.loadPreferences(),
        widget.platform.status(),
      ]);
      final apps = results[0] as List<LauncherApp>;
      apps.sort(
        (a, b) => a.label.toLowerCase().compareTo(b.label.toLowerCase()),
      );
      var prefs = results[1] as LauncherPreferences;
      if (!prefs.configured) {
        final dock = <String>[];
        for (final fragments in [
          ['dialer'],
          ['messaging', 'mms'],
          ['browser', 'chrome', 'jelly'],
          ['camera'],
        ]) {
          final matches = apps.where(
            (a) =>
                fragments.any(a.packageName.contains) && !dock.contains(a.id),
          );
          dock.add(matches.isEmpty ? '' : matches.first.id);
        }
        final favourites = <String>[];
        for (final fragment in [
          'settings',
          'documentsui',
          'gallery',
          'deskclock',
          'calculator',
          'calendar',
          'contacts',
        ]) {
          final matches = apps.where(
            (a) =>
                a.packageName.contains(fragment) &&
                !favourites.contains(a.id) &&
                !dock.contains(a.id),
          );
          if (matches.isNotEmpty) favourites.add(matches.first.id);
        }
        for (final app in apps) {
          if (favourites.length >= 6) break;
          if (!dock.contains(app.id) &&
              !favourites.contains(app.id) &&
              !app.label.toLowerCase().contains('tester') &&
              !app.packageName.contains('quicksearchbox')) {
            favourites.add(app.id);
          }
        }
        prefs = prefs.copyWith(
          pages: [favourites.take(6).toList(), [], []],
          dock: dock,
          homeColumns: 4,
          configured: true,
        );
        await widget.platform.savePreferences(prefs);
      }
      if (mounted) {
        final status = results[2] as DeviceStatus;
        nxIconPack.value = status.iconPack;
        nxSyncPackIcons(widget.platform, status);
        setState(() {
          _apps = apps;
          _prefs = prefs;
          _status = status;
          _loading = false;
          _error = null;
        });
      }
    } catch (_) {
      if (mounted) {
        setState(() {
          _loading = false;
          _error = _s.appsNotLoaded;
        });
      }
    }
  }

  Future<void> _refreshStatus() async {
    try {
      final value = await widget.platform.status();
      if (mounted) setState(() => _status = value);
      nxPalette.value = NxPaletteData.fromList(value.palette);
      nxIconPack.value = value.iconPack;
      nxSyncPackIcons(widget.platform, value);
    } catch (_) {
      /* Keep the last known status while Android resumes. */
    }
  }

  Future<void> _refreshApps({String? addedPackage}) async {
    if (_refreshing) {
      if (addedPackage != null) _pendingAdded.add(addedPackage);
      return;
    }
    _refreshing = true;
    try {
      final apps = await widget.platform.loadApps();
      apps.sort(
        (a, b) => a.label.toLowerCase().compareTo(b.label.toLowerCase()),
      );
      if (mounted) setState(() => _apps = apps);
      final added = {?addedPackage, ..._pendingAdded};
      _pendingAdded.clear();
      if (mounted && added.isNotEmpty && _prefs.addNewApps) {
        _placeNewApps(apps.where((a) => added.contains(a.packageName)));
      }
    } catch (_) {
      /* A transient package error must not empty the desktop. */
    } finally {
      _refreshing = false;
    }
  }

  final _pendingAdded = <String>{};
  NotificationBadges _badges = const NotificationBadges();

  Future<void> _refreshBadges() async {
    try {
      final value = await widget.platform.badges();
      if (mounted) setState(() => _badges = value);
    } catch (_) {
      /* Dots are optional; keep the last known state. */
    }
  }

  bool _isPlaced(String id) =>
      _homePageOf(id) != null ||
      _prefs.dock.contains(id) ||
      _prefs.folders.any((folder) => folder.apps.contains(id));

  /// Icon rows each home screen can show without scrolling, measured when the
  /// screen was last laid out.
  final _fitRows = <int, int>{};

  /// Icon rows on a screen with nothing above them but the date line.
  int? _screenRows;

  bool _reflowScheduled = false;

  /// Rows available for icons on [page]. Uses the measured value when the page
  /// has been laid out, otherwise estimates from what sits above the icons.
  int _rowsFor(int page) {
    final measured = _fitRows[page];
    if (measured != null) return measured;
    var rows = _screenRows ?? 5;
    final cards = page < _prefs.homeCards.length
        ? _prefs.homeCards[page]
        : const <NxHomeCard>[];
    if (cards.contains(NxHomeCard.clock)) rows -= 2;
    if (cards.any((c) => c != NxHomeCard.clock)) rows -= 1;
    rows -= 2 * _placedWidgets.where((w) => w.page == page).length;
    return rows.clamp(0, maxGridRows);
  }

  /// Puts [id] on the first screen from [start] with room, wrapping around, and
  /// opens a new screen when every screen is full. Returns the page used.
  int? _placeOnFreeScreen(
    List<List<String>> pages,
    String id, {
    int start = 0,
  }) {
    for (var offset = 0; offset < pages.length; offset++) {
      final page = (start + offset) % pages.length;
      final next = placeInFirstFree(pages[page], id, _columns, _rowsFor(page));
      if (next != null) {
        pages[page] = next;
        return page;
      }
    }
    if (pages.length >= maxHomePages) return null;
    pages.add([id]);
    return pages.length - 1;
  }

  void _scheduleReflow() {
    if (_reflowScheduled) return;
    _reflowScheduled = true;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _reflowScheduled = false;
      _reflowOverflow();
    });
  }

  /// A screen whose icons no longer fit (cards or widgets were added above them,
  /// or an older NX Home put too many there) keeps the rows that fit; the rest
  /// move to the next screen with room, like Launcher3 never letting a home
  /// screen scroll.
  void _reflowOverflow() {
    if (!mounted || _drag != null || _savingLayout || _loading) return;
    // The keyboard (app search) shrinks the screen for a moment; that is not a
    // reason to move icons (it moved 8 icons off the first screen once).
    if (MediaQuery.viewInsetsOf(context).bottom > 0) return;
    final pages = _copyPages();
    final moved = <String>[];
    for (var page = 0; page < pages.length; page++) {
      final fit = _fitRows[page];
      if (fit == null) continue;
      final (keep, overflow) = splitOverflow(pages[page], _columns, fit);
      if (overflow.isEmpty) continue;
      pages[page] = keep;
      for (final id in overflow) {
        if (_placeOnFreeScreen(pages, id, start: page + 1) == null) {
          return; // No screen has room; leave the layout as it is.
        }
        moved.add(id);
      }
    }
    if (moved.isEmpty) return;
    _savePages(pages);
    _message(_s.iconsMoved(moved.length));
  }

  /// Launcher3's "Add app icons to Home screen": a newly installed app lands
  /// in the first free slot, starting from the first home screen, and a new
  /// screen opens when the others are full.
  void _placeNewApps(Iterable<LauncherApp> apps) {
    final pages = _copyPages();
    final placed = <LauncherApp>[];
    for (final app in apps) {
      if (_isPlaced(app.id)) continue;
      if (_placeOnFreeScreen(pages, app.id) != null) placed.add(app);
    }
    if (placed.isEmpty) return;
    _savePages(pages);
  }

  Future<void> _save(LauncherPreferences value) async {
    if (_savingLayout) return;
    _savingLayout = true;
    try {
      await widget.platform.savePreferences(value);
      if (mounted) {
        setState(() {
          _prefs = value;
          _itemPositions.removeWhere(
            (key, _) => switch (key.$2) {
              String id => !_pageEntries(key.$1).contains(id),
              NxHomeCard card => !_prefs.homeCards[key.$1].contains(card),
              _ => false,
            },
          );
        });
      }
    } catch (_) {
      _message(_s.layoutNotSavedRetry);
    } finally {
      _savingLayout = false;
    }
  }

  Future<void> _refreshWidgets() async {
    final platform = widget.widgetPlatform;
    if (platform == null) return;
    final read = ++_widgetRead;
    try {
      final widgets = await platform.load();
      if (!mounted || read != _widgetRead) return;
      setState(() {
        _placedWidgets = widgets;
        _widgetsFailed = false;
        _itemPositions.removeWhere(
          (key, _) =>
              key.$2 is int &&
              !widgets.any((item) => item.id == key.$2 && item.page == key.$1),
        );
      });
    } catch (_) {
      if (mounted && read == _widgetRead) {
        setState(() => _widgetsFailed = true);
      }
    }
  }

  Future<void> _editWidgets(
    Future<void> Function(LauncherWidgets platform) edit,
  ) async {
    final platform = widget.widgetPlatform;
    if (platform == null || _widgetsBusy) return;
    setState(() => _widgetsBusy = true);
    try {
      await edit(platform);
      if (mounted) await _refreshWidgets();
    } catch (_) {
      _message(_s.widgetNotUpdated);
    } finally {
      if (mounted) setState(() => _widgetsBusy = false);
    }
  }

  Future<void> _addWidget(int page) => _editWidgets((platform) async {
    final options = await platform.available();
    if (!mounted) return;
    if (options.isEmpty) {
      _message(_s.noWidgets);
      return;
    }
    final option = await showNxWidgetPicker(context, options);
    if (option != null && mounted) await platform.add(option, page: page);
  });

  void _message(String text) {
    if (!mounted) return;
    ScaffoldMessenger.of(context).hideCurrentSnackBar();
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(text)));
  }

  Future<void> _launch(LauncherApp app) async {
    FocusManager.instance.primaryFocus?.unfocus();
    try {
      await widget.platform.launch(app);
    } catch (_) {
      _message('${app.label} could not be opened.');
    }
  }

  Future<void> _action(Future<void> Function() action) async {
    try {
      await action();
    } catch (_) {
      _message(_s.screenNotOpened);
    }
  }

  /// [velocity]: see [_settleDrawer].
  void _home({bool firstPage = false, double velocity = 0}) {
    _endDrag();
    FocusManager.instance.primaryFocus?.unfocus();
    _search.clear();
    Navigator.of(context).popUntil((route) => route.isFirst);
    if (!mounted) return;
    _settleDrawer(false, velocity: velocity);
    if (firstPage && _pages.hasClients) _pages.jumpToPage(0);
  }

  // Critically damped: no bounce, and the release velocity carries straight into the settle.
  static final _drawerSpring = SpringDescription.withDampingRatio(
    mass: 1,
    stiffness: 600,
  );

  /// Moves the drawer to Home (false) or All apps (true). [velocity] is in drawer heights per second,
  /// positive towards All apps. State that only matters once it has stopped is rebuilt then, so the
  /// motion never starts with a full rebuild of Home and the drawer.
  void _settleDrawer(bool open, {double velocity = 0}) {
    _drawerTracking = false;
    _drawer = open;
    final target = open ? 1.0 : 0.0;
    final from = _drawerAnim.value;
    if (from == target) {
      _drawerAnim.stop();
      _syncDrawerMotion();
      setState(() {});
      return;
    }
    if (MediaQuery.disableAnimationsOf(context)) {
      _drawerAnim.value = target;
      setState(() {});
      return;
    }
    // A velocity above distance * omega would overshoot and then bounce back off the clamp.
    final omega = 24.5; // sqrt(stiffness / mass)
    final cap = (target - from).abs() * omega;
    final v = velocity.clamp(-cap, cap);
    final simulation = SpringSimulation(
      _drawerSpring,
      from,
      target,
      v,
      // Stop exactly on Home or All apps, so the covered view goes offstage.
      snapToEnd: true,
      tolerance: const Tolerance(distance: 0.002, velocity: 0.05),
    );
    // The ticker's first frame is at elapsed 0, which repeats the position the finger left: start one
    // frame in, so a fling carries on without a still frame at release.
    final ahead = _AheadSimulation(simulation, 1 / 60);
    (open ? _drawerAnim.animateWith(ahead) : _drawerAnim.animateBackWith(ahead))
        .whenCompleteOrCancel(() {
          if (!mounted || _drawerTracking || _drawerAnim.isAnimating) return;
          _syncDrawerMotion();
          setState(() {});
        });
  }

  /// A finger takes the drawer (from Home, the dock, the drawer handle or the top of the app list).
  bool _drawerDragStart() {
    if (_drag != null || _loading || _error != null) return false;
    _drawerAnim.stop();
    _drawerTracking = true;
    _syncDrawerMotion();
    return true;
  }

  /// [dy] is the finger's movement in logical pixels, positive downwards.
  void _drawerDragUpdate(double dy) {
    if (!_drawerTracking) return;
    _drawerAnim.value = (_drawerAnim.value - dy / _drawerHeight).clamp(
      0.0,
      1.0,
    );
  }

  /// [velocityY] is the release velocity in logical pixels per second, positive downwards.
  void _drawerDragEnd(double velocityY) {
    if (!_drawerTracking) return;
    final v = -velocityY / _drawerHeight;
    // A fling decides by its direction; a slow release by how far the drawer came from where it started
    // (_drawer still holds that state while the finger moves it).
    final t = _drawerAnim.value;
    final open = velocityY.abs() > 350 ? v > 0 : (_drawer ? t > 0.8 : t > 0.2);
    if (open) {
      if (!_drawer) _search.clear();
      _settleDrawer(true, velocity: v);
    } else {
      // Closing resets the drawer the way Back does.
      _home(velocity: v);
    }
  }

  void _syncDrawerMotion() {
    final t = _drawerAnim.value;
    final moving = (_drawerTracking || _drawerAnim.isAnimating) && t > 0;
    // Home's snapshot is kept while All apps covers it, so closing starts without rendering Home again:
    // after Home was hidden, its blurred label shadows take ~30 ms to redraw on the NX1 (Impeller, Mali-G52).
    final keep = !_drawerDragOut && (moving || t >= 1);
    if (keep && !_homeSnapshot.allowSnapshotting) _homeSnapshotKey = _homeKey;
    _homeSnapshot.allowSnapshotting = keep;
    // Dark status bar icons once the light drawer is under them.
    _barOverDrawer.value = !_drawerDragOut && t > 0.9;
  }

  /// What Home shows, so a snapshot kept under All apps is retaken when Home changes behind it.
  Object _homeKeyOf(BuildContext context) {
    final now = widget.now();
    return Object.hashAll([
      _page,
      _prefs,
      _apps,
      _badges,
      _status,
      _placedWidgets,
      _widgetsBusy,
      _widgetsFailed,
      _savingLayout,
      _drag,
      _hoverCell,
      _groupTarget,
      _edge,
      _s,
      nxIconPack.value,
      nxPackIcons.value,
      now.hour,
      now.minute,
      MediaQuery.sizeOf(context),
      MediaQuery.textScalerOf(context),
    ]);
  }

  void _checkHomeSnapshot(BuildContext context) {
    final key = _homeKeyOf(context);
    _homeKey = key;
    if (!_homeSnapshot.allowSnapshotting || key == _homeSnapshotKey) return;
    _homeSnapshotKey = key;
    _homeSnapshot.clear();
    if (_drawerAnim.value >= 1 && !_homeRefresh) {
      _homeRefresh = true;
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (!mounted) return;
        setState(() => _homeRefresh = false);
      });
    }
  }

  double get _tileHeight =>
      66 + MediaQuery.textScalerOf(context).scale(12) * 1.5;

  // NX OS 1.2: double-tap an empty spot on Home to lock. Raw pointer events, so taps on icons are never
  // delayed by a double-tap recognizer; a tap that lands on a Home item does not count.
  Offset? _tapStart;
  Duration _tapStartTime = Duration.zero;
  Offset? _lastTap;
  Duration _lastTapTime = Duration.zero;
  int _tapPointers = 0;

  void _tapDown(PointerDownEvent e) {
    _tapPointers++;
    _tapStart = _tapPointers == 1 ? e.position : null;
    _tapStartTime = e.timeStamp;
  }

  void _tapUp(PointerUpEvent e) {
    _tapPointers = (_tapPointers - 1).clamp(0, 10);
    final start = _tapStart;
    _tapStart = null;
    if (start == null || _drawer || _drag != null) return;
    final isTap =
        (e.position - start).distance < 18 &&
        e.timeStamp - _tapStartTime < const Duration(milliseconds: 250);
    if (!isTap || _onHomeItem(e.position)) {
      _lastTap = null;
      return;
    }
    final last = _lastTap;
    if (last != null &&
        e.timeStamp - _lastTapTime < const Duration(milliseconds: 320) &&
        (e.position - last).distance < 60) {
      _lastTap = null;
      widget.platform.doubleTapHome();
      return;
    }
    _lastTap = e.position;
    _lastTapTime = e.timeStamp;
  }

  bool _onHomeItem(Offset position) {
    final result = HitTestResult();
    WidgetsBinding.instance.hitTestInView(
      result,
      position,
      View.of(context).viewId,
    );
    return result.path.any(
      (entry) =>
          entry.target is RenderMetaData &&
          (entry.target as RenderMetaData).metaData is _HomeItemTag,
    );
  }

  void _allApps({bool focusSearch = false}) {
    if (_drawer || _drag != null) return;
    _search.clear();
    // A small start velocity, so a tap opens with the same quick lift as a swipe.
    _settleDrawer(true, velocity: 3);
    // The drawer stays mounted (pre-built), so autofocus no longer fires: focus the search field directly.
    if (focusSearch) _searchFocus.requestFocus();
  }

  Future<void> _showPage(int page) async {
    if (!_pages.hasClients) return;
    if (MediaQuery.disableAnimationsOf(context)) {
      _pages.jumpToPage(page);
      return;
    }
    await _pages.animateToPage(
      page,
      duration: const Duration(milliseconds: 240),
      curve: Curves.easeOutCubic,
    );
  }

  int get _pageCount => _prefs.pageCount;

  int get _columns => _prefs.homeColumns;

  /// While something is dragged, an extra empty screen waits past the last one
  /// so the item can start a new home screen, like Launcher3.
  int get _pageSlots =>
      _pageCount +
      ((_drag != null || _savingLayout) && _pageCount < maxHomePages ? 1 : 0);

  List<String> _pageEntries(int page) =>
      _prefs.pages.elementAtOrNull(page) ?? const [];

  List<List<String>> _copyPages({int? ensure}) => [
    for (final page in _prefs.pages) [...page],
    if (ensure != null)
      for (var i = _pageCount; i <= ensure; i++) <String>[],
  ];

  /// Saves the home layout. Like Launcher3, a home screen that ends up with
  /// no icons, cards or widgets is removed (the first screen always stays).
  Future<void> _savePages(
    List<List<String>> pages, {
    List<LauncherFolder>? folders,
    List<List<NxHomeCard>>? homeCards,
  }) async {
    final cells = [for (final page in pages) normalizePage(page, _columns)];
    final cards = _fitCards(homeCards ?? _prefs.homeCards, cells.length);
    var shift = 0;
    for (var i = cells.length - 1; i > 0; i--) {
      // Widget pages are stored by index, so never close a gap below one.
      final widgetsAtOrAfter = _placedWidgets.any((w) => w.page >= i);
      if (cells[i].isEmpty && cards[i].isEmpty && !widgetsAtOrAfter) {
        cells.removeAt(i);
        cards.removeAt(i);
        if (i < _page) shift++;
      }
    }
    final target = (_page - shift).clamp(0, cells.length - 1);
    await _save(
      _prefs.copyWith(pages: cells, folders: folders, homeCards: cards),
    );
    if (mounted && _prefs.pageCount == cells.length && target != _page) {
      _page = target;
      if (_pages.hasClients) _pages.jumpToPage(target);
    }
  }

  static List<List<NxHomeCard>> _fitCards(
    List<List<NxHomeCard>> cards,
    int count,
  ) => [
    for (var i = 0; i < count; i++)
      i < cards.length ? [...cards[i]] : <NxHomeCard>[],
  ];

  LauncherFolder? _folder(String id) =>
      _prefs.folders.where((folder) => folder.id == id).firstOrNull;

  Rect? _bounds(GlobalKey? key) {
    final box = key?.currentContext?.findRenderObject();
    if (box is! RenderBox || !box.attached || !box.hasSize) return null;
    return box.localToGlobal(Offset.zero) & box.size;
  }

  T? _itemAt<T extends Object>(int page, Iterable<T> ids, Offset position) =>
      ids.where((id) {
        return _bounds(_itemPositions[(page, id)])?.contains(position) ?? false;
      }).firstOrNull;

  String? _groupingTarget(_HomeDrag drag, int page, Offset position) {
    if (drag is! _AppDrag) return null;
    final id = _itemAt(page, _pageEntries(page), position);
    if (id == null || id == drag.app.id) return null;
    final bounds = _bounds(_itemPositions[(page, id)]);
    if (bounds == null || !bounds.deflate(10).contains(position)) return null;
    return id;
  }

  void _startDrag(_HomeDrag drag) {
    setState(() {
      _drag = drag;
      _dragDistance = 0;
      _dragPosition = null;
    });
  }

  bool _drawerDragOut = false;

  void _trackDrag(DragUpdateDetails details) {
    final drag = _drag;
    if (drag == null) return;
    _dragPosition = details.globalPosition;
    _dragDistance += details.delta.distance;
    if (drag is _DrawerAppDrag && !_drawerDragOut && _dragDistance > 14) {
      // Like Launcher3, All apps fades away so the icon can be placed on Home.
      FocusManager.instance.primaryFocus?.unfocus();
      setState(() => _drawerDragOut = true);
    }
    final group = _groupingTarget(drag, _page, details.globalPosition);
    if (group != _groupTarget) setState(() => _groupTarget = group);
    final cell =
        drag is _AppDrag || drag is _FolderDrag || drag is _DrawerAppDrag
        ? _cellAt(_page, details.globalPosition)
        : null;
    final hover = cell == null ? null : (_page, cell);
    if (hover != _hoverCell) setState(() => _hoverCell = hover);
    _armEdgeTurn();
  }

  void _armEdgeTurn() {
    final area = _bounds(_pageViewport);
    final position = _dragPosition;
    var direction = 0;
    if (area != null && position != null && area.contains(position)) {
      if (position.dx < area.left + 38 && _page > 0) direction = -1;
      if (position.dx > area.right - 38 && _page < _pageSlots - 1) {
        direction = 1;
      }
    }
    if (_edge != direction) {
      _edgeTimer?.cancel();
      _edgeTimer = null;
      setState(() => _edge = direction);
    }
    if (direction == 0 || _edgeTimer != null || _turning) return;
    _edgeTimer = Timer(const Duration(milliseconds: 420), () async {
      _edgeTimer = null;
      if (!mounted || _drag == null) return;
      _turning = true;
      await _showPage(_page + direction);
      _turning = false;
      if (mounted && _drag != null) _armEdgeTurn();
    });
  }

  void _endDrag() {
    _edgeTimer?.cancel();
    _edgeTimer = null;
    if (!mounted || _drag == null) return;
    if (_drawerDragOut) {
      // The drawer already faded away while the icon was dragged: it closes without motion.
      _drawerAnim.stop();
      _drawerAnim.value = 0;
    }
    setState(() {
      if (_drawerDragOut) {
        _drawer = false;
        _drawerDragOut = false;
        _search.clear();
      }
      _drag = null;
      _dragPosition = null;
      _groupTarget = null;
      _hoverCell = null;
      _edge = 0;
    });
  }

  void _acceptDrag(DragTargetDetails<_HomeDrag> details) {
    final drag = details.data;
    final position = details.offset;
    if (!identical(drag, _drag) ||
        !(_bounds(_pageViewport)?.contains(position) ?? false)) {
      return;
    }
    final destination = _page;
    if (_dragDistance < 6 && drag.page == destination) {
      scheduleMicrotask(() {
        if (!mounted) return;
        if (drag is _AppDrag) _appMenu(drag.app);
        if (drag is _FolderDrag) _folderMenu(drag.folder);
      });
      return;
    }
    switch (drag) {
      case _AppDrag(:final page, :final app):
        final group = _groupingTarget(drag, destination, position);
        if (group == null) {
          _moveShortcut(app.id, page, destination, position);
        } else {
          _groupApp(app.id, page, destination, group);
        }
      case _FolderDrag(:final page, :final folder):
        _moveShortcut(folder.id, page, destination, position);
      case _DrawerAppDrag(:final app):
        _moveShortcut(app.id, null, destination, position);
      case _NxCardDrag(:final page, :final card):
        _moveNxCard(card, page, destination, position);
      case _WidgetDrag(widget: final placed):
        final ids = _placedWidgets
            .where((item) => item.page == destination)
            .map((item) => item.id);
        final before = _itemAt(destination, ids, position);
        final newPage = destination >= _pageCount;
        _editWidgets((platform) async {
          await platform.move(placed.id, destination, beforeId: before);
          if (newPage) {
            await _refreshWidgets();
            await _savePages(_copyPages(ensure: destination));
          }
        });
    }
  }

  void _moveNxCard(
    NxHomeCard card,
    int source,
    int destination,
    Offset position,
  ) {
    final count = destination >= _pageCount ? destination + 1 : _pageCount;
    final pages = _fitCards(_prefs.homeCards, count);
    final target = pages[destination];
    final before = _itemAt(destination, target, position);
    if (source == destination && before == card) return;
    if (!pages[source].remove(card)) return;
    final index = before == null ? -1 : target.indexOf(before);
    target.insert(index < 0 ? target.length : index, card);
    _savePages(_copyPages(ensure: count - 1), homeCards: pages);
  }

  /// Launcher3's drag targets: drop on Remove to take an item off Home, or on
  /// Uninstall to hand the app to Android's uninstall confirmation.
  Widget _dropBar() {
    final drag = _drag;
    final canRemove =
        drag is _AppDrag || drag is _FolderDrag || drag is _WidgetDrag;
    final app = switch (drag) {
      _AppDrag(:final app) => app,
      _DrawerAppDrag(:final app) => app,
      _ => null,
    };
    Widget target({
      required Key key,
      required IconData icon,
      required String label,
      required bool enabled,
      required void Function(_HomeDrag drag) onDrop,
    }) => Expanded(
      child: DragTarget<_HomeDrag>(
        key: key,
        onWillAcceptWithDetails: (details) =>
            enabled && identical(details.data, _drag),
        onAcceptWithDetails: (details) => onDrop(details.data),
        builder: (context, candidates, _) {
          final hovering = candidates.isNotEmpty;
          return AnimatedContainer(
            duration: const Duration(milliseconds: 120),
            height: 56,
            margin: const EdgeInsets.symmetric(horizontal: 6),
            decoration: BoxDecoration(
              color: hovering
                  ? const Color(0xFFE5677D).withValues(alpha: 0.9)
                  : Colors.black.withValues(alpha: enabled ? 0.32 : 0.12),
              borderRadius: BorderRadius.circular(28),
            ),
            child: Opacity(
              opacity: enabled ? 1 : 0.4,
              child: Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  Icon(icon, color: Colors.white, size: 20),
                  const SizedBox(width: 8),
                  Text(
                    label,
                    style: const TextStyle(
                      color: Colors.white,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ],
              ),
            ),
          );
        },
      ),
    );
    return Padding(
      padding: const EdgeInsets.fromLTRB(10, 4, 10, 0),
      child: Row(
        children: [
          target(
            key: const ValueKey('drop-remove'),
            icon: Icons.close_rounded,
            label: _s.remove,
            enabled: canRemove,
            onDrop: _removeDragged,
          ),
          target(
            key: const ValueKey('drop-uninstall'),
            icon: Icons.delete_outline_rounded,
            label: _s.uninstall,
            enabled: app != null,
            onDrop: (_) {
              if (app != null) _action(() => widget.platform.uninstall(app));
            },
          ),
        ],
      ),
    );
  }

  void _removeDragged(_HomeDrag drag) {
    switch (drag) {
      case _AppDrag(:final page, :final app):
        final pages = _copyPages();
        if (!pages[page].contains(app.id)) return;
        pages[page] = clearCell(pages[page], app.id, _columns);
        _savePages(pages);
      case _FolderDrag(:final page, :final folder):
        final pages = _copyPages();
        if (!pages[page].contains(folder.id)) return;
        pages[page] = clearCell(pages[page], folder.id, _columns);
        _savePages(
          pages,
          folders: _prefs.folders.where((f) => f.id != folder.id).toList(),
        );
        _message(_s.folderRemoved(folder.name));
      case _WidgetDrag(widget: final placed):
        _editWidgets((platform) => platform.remove(placed.id));
      case _DrawerAppDrag() || _NxCardDrag():
        break;
    }
  }

  /// Rows drawn on each page's icon block: (virtual rows above, total rows).
  final _blockRows = <int, (int, int)>{};
  final _blockKeys = <int, GlobalKey>{};

  /// The cell under [position] in [page]'s drawn block, counted from its
  /// top-left, or null outside the block.
  int? _cellAt(int page, Offset position) {
    final rect = _bounds(_blockKeys[page]);
    final rows = _blockRows[page];
    if (rect == null || rows == null || !rect.contains(position)) return null;
    final column = ((position.dx - rect.left) / (rect.width / _columns))
        .floor()
        .clamp(0, _columns - 1);
    final row = ((position.dy - rect.top) / (rect.height / rows.$2))
        .floor()
        .clamp(0, rows.$2 - 1);
    return row * _columns + column;
  }

  /// Moves an app or folder into the cell under [position]. A null [source]
  /// means it came from All apps. Its old cell is left empty, so the other
  /// icons keep their places.
  void _moveShortcut(String id, int? source, int destination, Offset position) {
    final pages = _copyPages(ensure: destination);
    for (var page = 0; page < pages.length; page++) {
      if (page == source || source == null) {
        pages[page] = [
          for (final cell in pages[page]) cell == id ? emptyCell : cell,
        ];
      }
    }
    final cell = _cellAt(destination, position);
    final virtual = _blockRows[destination]?.$1 ?? 0;
    final target = pages[destination];
    final next = cell == null
        ? placeInFirstFree(target, id, _columns, _rowsFor(destination))
        : dropInCell(
            target,
            id,
            cell,
            virtual,
            _columns,
            _rowsFor(destination),
          );
    if (next == null) {
      _message(_s.pageFull);
      return;
    }
    pages[destination] = next;
    _savePages(pages);
  }

  void _groupApp(String appId, int source, int destination, String targetId) {
    final pages = _copyPages();
    final folders = [..._prefs.folders];
    final index = folders.indexWhere((folder) => folder.id == targetId);
    if (!pages[source].contains(appId)) return;
    pages[source] = [
      for (final cell in pages[source]) cell == appId ? emptyCell : cell,
    ];
    if (index >= 0) {
      final folder = folders[index];
      if (folder.apps.contains(appId)) {
        _message(_s.alreadyInFolder);
        return;
      }
      if (folder.apps.length >= _maxFolderMembers) {
        _message(_s.folderFull);
        return;
      }
      folders[index] = LauncherFolder(
        id: folder.id,
        name: folder.name,
        apps: [...folder.apps, appId],
      );
    } else {
      final slot = pages[destination].indexOf(targetId);
      if (slot < 0 || _app(targetId) == null) return;
      var next = 1;
      while (_folder('folder:$next') != null) {
        next++;
      }
      final folder = LauncherFolder(
        id: 'folder:$next',
        name: _s.folder,
        apps: [targetId, appId],
      );
      folders.add(folder);
      pages[destination][slot] = folder.id;
    }
    _savePages(pages, folders: folders);
  }

  bool _homeScroll(ScrollNotification notification) {
    if (_drag != null) return false;
    // Swiping up past the end of a home screen pulls All apps up with the
    // finger, even when that screen's cards and widgets make it scroll.
    if (notification.metrics.axis != Axis.vertical) return false;
    if (notification is ScrollStartNotification) _upwardOverscroll = 0;
    if (notification is OverscrollNotification &&
        notification.dragDetails != null) {
      if (_drawerTracking) {
        _drawerDragUpdate(-notification.overscroll);
      } else if (!_drawer) {
        _upwardOverscroll += notification.overscroll;
        // A little slop, so a page that ends exactly at the edge does not twitch the drawer.
        if (_upwardOverscroll > 8 && _drawerDragStart()) {
          _drawerDragUpdate(-(_upwardOverscroll - 8));
        }
      }
    }
    if (notification is ScrollEndNotification) {
      _upwardOverscroll = 0;
      if (_drawerTracking) {
        _drawerDragEnd(
          notification.dragDetails?.velocity.pixelsPerSecond.dy ?? 0,
        );
      }
    }
    return false;
  }

  LauncherApp? _app(String id) {
    for (final app in _apps) {
      if (app.id == id) return app;
    }
    return null;
  }

  Color get _workspaceInk =>
      _status.darkWallpaperText ? const Color(0xFF18251E) : Colors.white;

  TextStyle get _workspaceLabel => TextStyle(
    color: _workspaceInk,
    fontWeight: FontWeight.w600,
    shadows: [
      Shadow(
        color: _status.darkWallpaperText
            ? const Color(0x88FFFFFF)
            : const Color(0xB8000000),
        offset: const Offset(0, 1),
        blurRadius: 4,
      ),
    ],
  );

  SystemUiOverlayStyle _barStyle(bool overDrawer) {
    final lightSurface = overDrawer || _loading || _error != null;
    final style = lightSurface || _status.darkWallpaperText
        ? SystemUiOverlayStyle.dark
        : SystemUiOverlayStyle.light;
    return style.copyWith(
      statusBarColor: Colors.transparent,
      systemNavigationBarColor: Colors.transparent,
      systemStatusBarContrastEnforced: false,
      systemNavigationBarContrastEnforced: false,
    );
  }

  @override
  Widget build(BuildContext context) {
    _scheduleIconReport(context);
    _checkHomeSnapshot(context);
    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, result) {
        if (didPop) return;
        if (_drawer) {
          _home();
        } else if (_page != 0) {
          _showPage(0);
        }
      },
      child: ValueListenableBuilder<bool>(
        valueListenable: _barOverDrawer,
        builder: (context, overDrawer, child) =>
            AnnotatedRegion<SystemUiOverlayStyle>(
              value: _barStyle(overDrawer),
              child: child!,
            ),
        child: Scaffold(
          // The keyboard (All apps search) must not resize Home and the drawer: a resize would throw away
          // Home's kept snapshot and relayout Home on every frame of the keyboard animation. The app list
          // pads itself for the keyboard instead.
          resizeToAvoidBottomInset: false,
          backgroundColor: _loading || _error != null
              ? _bg
              : Colors.transparent,
          body: Stack(
            fit: StackFit.expand,
            children: [
              if (!_loading && _error == null) _wallpaperContrast(),
              SafeArea(
                // Generic ROMs can report a smaller inset than the NX1 cutout.
                minimum: const EdgeInsets.only(top: 64),
                child: _loading
                    ? const Center(child: CircularProgressIndicator())
                    : _error != null
                    ? Center(
                        child: Column(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            Text(_error!),
                            const SizedBox(height: 16),
                            FilledButton(
                              onPressed: _load,
                              child: Text(_s.tryAgain),
                            ),
                          ],
                        ),
                      )
                    // NX drawer motion: the drawer rises a little and fades in over Home (and back out);
                    // Home stays mounted underneath so its pages keep their state.
                    : _drawerMotion(_wakeHomeView(), _drawerView()),
              ),
            ],
          ),
        ),
      ),
    );
  }

  /// NX drawer motion. The drawer is pre-built and kept mounted offstage while closed, so opening it starts
  /// on its first frame instead of stalling to build the grid. Both views are built once per state change;
  /// a motion frame only moves the drawer's retained layer and redraws Home's snapshot.
  Widget _drawerMotion(Widget home, Widget drawer) {
    return LayoutBuilder(
      builder: (context, constraints) {
        _drawerHeight = constraints.maxHeight.isFinite
            ? constraints.maxHeight.clamp(200.0, double.infinity)
            : 600;
        return AnimatedBuilder(
          animation: _drawerAnim,
          builder: (context, _) {
            final t = _drawerAnim.value.clamp(0.0, 1.0);
            final covered = t >= 1 && !_drawerDragOut;
            return Stack(
              fit: StackFit.expand,
              children: [
                Offstage(
                  offstage: covered && !_homeRefresh,
                  child: ExcludeSemantics(
                    excluding: covered,
                    child: IgnorePointer(
                      ignoring: _drawer && !_drawerDragOut,
                      child: SnapshotWidget(
                        controller: _homeSnapshot,
                        // Home widgets are platform views: with one on screen Home moves live instead.
                        mode: SnapshotMode.permissive,
                        autoresize: true,
                        painter: _homeMotionPainter,
                        child: home,
                      ),
                    ),
                  ),
                ),
                Offstage(
                  offstage: t <= 0,
                  child: TickerMode(
                    enabled: t > 0,
                    child: IgnorePointer(
                      ignoring: _drawerDragOut || !_drawer,
                      child: AnimatedOpacity(
                        opacity: _drawerDragOut ? 0 : 1,
                        duration: const Duration(milliseconds: 150),
                        // Slides up from the bottom edge as one sheet; the boundary keeps its layer, so a
                        // frame only moves it.
                        child: Transform.translate(
                          offset: Offset(0, (1 - t) * _drawerHeight),
                          child: RepaintBoundary(child: drawer),
                        ),
                      ),
                    ),
                  ),
                ),
              ],
            );
          },
        );
      },
    );
  }

  /// Tells NX Quickstep where the visible icons are (its "back into the icon"
  /// Home animation). Only changes are sent.
  void _scheduleIconReport(BuildContext context) {
    final media = MediaQuery.of(context);
    final covered = !(ModalRoute.of(context)?.isCurrent ?? true);
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      IconAnchors.report(
        page: _page,
        visible: !_drawer && !covered,
        screen: media.size,
        pixelRatio: media.devicePixelRatio,
      );
    });
  }

  Widget _wallpaperContrast() {
    final tint = _status.darkWallpaperText ? Colors.white : Colors.black;
    return IgnorePointer(
      child: DecoratedBox(
        decoration: BoxDecoration(
          gradient: LinearGradient(
            begin: Alignment.topCenter,
            end: Alignment.bottomCenter,
            stops: const [0, 0.07, 0.22, 0.55, 1],
            colors: [
              tint.withValues(alpha: 0.50),
              tint.withValues(alpha: 0.40),
              Colors.transparent,
              Colors.transparent,
              tint.withValues(alpha: 0.28),
            ],
          ),
        ),
      ),
    );
  }

  Widget _wakeHomeView() {
    final reduceMotion = MediaQuery.disableAnimationsOf(context);
    return AnimatedBuilder(
      animation: _wakeReveal,
      child: _homeView(),
      builder: (context, child) {
        final value = reduceMotion
            ? 1.0
            : Curves.easeOutCubic.transform(_wakeReveal.value);
        return Transform.translate(
          key: const ValueKey('nx-wake-reveal'),
          offset: Offset(0, (1 - value) * 8),
          child: Opacity(opacity: 0.94 + value * 0.06, child: child),
        );
      },
    );
  }

  Widget _homeView() {
    final columns = _prefs.homeColumns;
    return Column(
      children: [
        Expanded(
          child: DragTarget<_HomeDrag>(
            key: _pageViewport,
            hitTestBehavior: HitTestBehavior.opaque,
            onAcceptWithDetails: _acceptDrag,
            builder: (context, _, _) => Stack(
              fit: StackFit.expand,
              children: [
                Listener(
                  behavior: HitTestBehavior.translucent,
                  onPointerDown: _tapDown,
                  onPointerUp: _tapUp,
                  child: GestureDetector(
                    behavior: HitTestBehavior.translucent,
                    onLongPress: _customize,
                    child: NotificationListener<ScrollNotification>(
                      onNotification: _homeScroll,
                      child: PageView(
                        key: const ValueKey('home-pages'),
                        controller: _pages,
                        onPageChanged: (page) => setState(() {
                          _page = page;
                          _groupTarget = null;
                        }),
                        children: [
                          for (var page = 0; page < _pageSlots; page++)
                            _HomePage(
                              // Flutter stops delivering drag updates once the
                              // source page is disposed during an edge turn.
                              dragSource: _drag?.page == page,
                              child: _workspacePage(page, columns),
                            ),
                        ],
                      ),
                    ),
                  ),
                ),
                if (_edge != 0)
                  Positioned(
                    left: _edge < 0 ? 0 : null,
                    right: _edge > 0 ? 0 : null,
                    top: 0,
                    bottom: 0,
                    child: IgnorePointer(
                      child: ColoredBox(
                        color: _mint.withValues(alpha: 0.14),
                        child: SizedBox(
                          width: 30,
                          child: Center(
                            child: Icon(
                              _edge < 0
                                  ? Icons.chevron_left_rounded
                                  : Icons.chevron_right_rounded,
                              color: _mint,
                            ),
                          ),
                        ),
                      ),
                    ),
                  ),
                if (_drag != null &&
                    (_drag is! _DrawerAppDrag || _drawerDragOut))
                  Positioned(top: 0, left: 0, right: 0, child: _dropBar()),
              ],
            ),
          ),
        ),
        GestureDetector(
          key: const ValueKey('home-dock-gestures'),
          behavior: HitTestBehavior.opaque,
          // All apps follows the finger up from the dock and settles with the release velocity.
          onVerticalDragStart: (_) {
            if (!_drawer) _drawerDragStart();
          },
          onVerticalDragUpdate: (details) =>
              _drawerDragUpdate(details.primaryDelta ?? 0),
          onVerticalDragEnd: (details) =>
              _drawerDragEnd(details.primaryVelocity ?? 0),
          onVerticalDragCancel: () => _drawerDragEnd(0),
          child: Column(children: [_pageIndicators(), _dock()]),
        ),
      ],
    );
  }

  Widget _pageIndicators() => Row(
    mainAxisAlignment: MainAxisAlignment.center,
    children: [
      for (final (index, label) in [
        for (var i = 0; i < _pageSlots; i++) _s.homeScreen(i + 1),
      ].indexed)
        Semantics(
          key: ValueKey('workspace-page-indicator-$index'),
          button: true,
          selected: _page == index,
          child: InkWell(
            onTap: () => _showPage(index),
            customBorder: const CircleBorder(),
            child: Tooltip(
              message: label,
              child: SizedBox(
                width: 42,
                height: 30,
                child: Center(
                  child: Container(
                    width: _page == index ? 11 : 5,
                    height: 6,
                    decoration: BoxDecoration(
                      color: _workspaceInk.withValues(
                        alpha: _page == index ? 1 : .48,
                      ),
                      borderRadius: BorderRadius.circular(4),
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
    ],
  );

  Widget _workspacePage(int page, int columns) {
    final entries = _pageEntries(page);
    final cards = page < _prefs.homeCards.length
        ? _prefs.homeCards[page]
        : const <NxHomeCard>[];
    final extent = _workspaceTileExtent(columns);
    const spacing = 4.0;
    const blockPadding = 6.0; // 2 above, 4 below the icon block
    final used = gridRows(entries.length, columns);
    return CustomScrollView(
      key: PageStorageKey(
        page == 0 ? 'primary-home-content' : 'workspace-page-$page',
      ),
      physics: const AlwaysScrollableScrollPhysics(
        parent: ClampingScrollPhysics(),
      ),
      slivers: [
        if (page == 0) SliverToBoxAdapter(child: _glance()),
        if (cards.isNotEmpty) _nxCards(page),
        ..._widgetSlivers(page),
        if (page == 2 && _widgetsFailed)
          SliverToBoxAdapter(
            child: Center(
              child: FilledButton.tonal(
                onPressed: _refreshWidgets,
                child: Text(_s.retryWidgets),
              ),
            ),
          ),
        SliverLayoutBuilder(
          builder: (_, constraints) {
            final viewport = constraints.viewportMainAxisExtent;
            final free =
                viewport - constraints.precedingScrollExtent - blockPadding;
            final fit = ((free + spacing) / (extent + spacing)).floor();
            final virtual = (fit - used)
                .clamp(0, (maxGridRows - used).clamp(0, maxGridRows))
                .toInt();
            final rows = used + virtual;
            _blockRows[page] = (virtual, rows);
            // Measure only at full height: with the keyboard up the viewport is
            // short, and icons that fit would look like overflow.
            if (MediaQuery.viewInsetsOf(context).bottom == 0) {
              _fitRows[page] = fit.clamp(0, maxGridRows).toInt();
              if (cards.isEmpty && !_placedWidgets.any((w) => w.page == page)) {
                _screenRows = fit.clamp(1, maxGridRows).toInt();
              }
              if (used > fit && page < _pageCount) _scheduleReflow();
            }
            final block = rows == 0
                ? 0.0
                : rows * extent + (rows - 1) * spacing + blockPadding;
            final spacer =
                (viewport - constraints.precedingScrollExtent - block)
                    .clamp(0.0, viewport)
                    .toDouble();
            return SliverToBoxAdapter(
              child: Column(
                children: [
                  SizedBox(height: spacer),
                  if (rows > 0)
                    Padding(
                      padding: const EdgeInsets.fromLTRB(16, 2, 16, 4),
                      child: KeyedSubtree(
                        key: _blockKeys.putIfAbsent(page, GlobalKey.new),
                        child: Column(
                          children: [
                            for (var row = 0; row < rows; row++) ...[
                              if (row > 0) const SizedBox(height: spacing),
                              SizedBox(
                                height: extent,
                                child: Row(
                                  children: [
                                    for (var col = 0; col < columns; col++)
                                      Expanded(
                                        child: _cell(
                                          page,
                                          entries,
                                          row * columns + col,
                                          virtual,
                                          columns,
                                        ),
                                      ),
                                  ],
                                ),
                              ),
                            ],
                          ],
                        ),
                      ),
                    ),
                ],
              ),
            );
          },
        ),
      ],
    );
  }

  (int, int)? _hoverCell;

  /// One grid cell. [cell] counts from the top-left of the drawn block; the
  /// first [virtual] rows are empty rows above the stored ones.
  Widget _cell(
    int page,
    List<String> entries,
    int cell,
    int virtual,
    int columns,
  ) {
    final index = cell - virtual * columns;
    final id = index >= 0 && index < entries.length ? entries[index] : null;
    final hovered = _drag != null && _hoverCell == (page, cell);
    Widget child = const SizedBox.expand();
    final folder = id == null ? null : _folder(id);
    final app = id == null ? null : _app(id);
    if (folder != null) {
      child = _draggable(
        key: ValueKey('home-folder-$page-${folder.id}'),
        itemId: folder.id,
        data: _FolderDrag(page, folder),
        label: folder.name,
        icon: Icon(Icons.folder_rounded, color: _mint),
        child: NxFolderTile(
          name: folder.name,
          apps: _folderApps(folder),
          large: columns == 3,
          labelStyle: _workspaceLabel,
          onOpen: () => _openFolder(folder),
          onActions: () => _folderMenu(folder),
        ),
      );
    } else if (app != null) {
      child = _draggable(
        key: ValueKey('home-app-$page-${app.id}'),
        itemId: app.id,
        data: _AppDrag(page, app),
        label: app.label,
        icon: _icon(app, size: 32, padded: false),
        child: _tile(
          app,
          large: columns == 3,
          draggable: true,
          anchorPage: page,
        ),
      );
    }
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 2),
      child: hovered && app == null && folder == null
          ? DecoratedBox(
              key: ValueKey('drop-cell-$page-$cell'),
              decoration: BoxDecoration(
                color: Colors.white.withValues(alpha: 0.16),
                border: Border.all(color: Colors.white.withValues(alpha: 0.6)),
                borderRadius: BorderRadius.circular(18),
              ),
              child: child,
            )
          : child,
    );
  }

  Widget _nxCards(int page) {
    final clock = _apps
        .where((app) => nxIconForApp(app).kind == NxIconKind.clock)
        .firstOrNull;
    return SliverPadding(
      padding: const EdgeInsets.fromLTRB(20, 8, 20, 8),
      sliver: SliverToBoxAdapter(
        child: NxHomeWidgets(
          now: widget.now(),
          status: _status,
          cards: page < _prefs.homeCards.length
              ? _prefs.homeCards[page]
              : const [],
          wrapCard: (card, child) {
            final (label, icon) = switch (card) {
              NxHomeCard.clock => (_s.clock, Icons.schedule_rounded),
              NxHomeCard.wifi => (_s.wifi, Icons.wifi_rounded),
              NxHomeCard.battery => (_s.battery, Icons.battery_std_rounded),
            };
            return _draggable(
              key: ValueKey('nx-card-${card.name}'),
              itemId: card,
              data: _NxCardDrag(page, card),
              label: label,
              icon: Icon(icon, color: _mint),
              child: child,
            );
          },
          onWifiTap: () => _action(widget.platform.openWifiSettings),
          onClockTap: clock == null ? null : () => _launch(clock),
        ),
      ),
    );
  }

  double _workspaceTileExtent(int columns) =>
      columns == 3 ? _tileHeight + 10 : _tileHeight;

  Iterable<Widget> _widgetSlivers(int page) {
    final widgets = _placedWidgets.where((item) => item.page == page).toList();
    if (widgets.isEmpty) return const [];
    return [
      SliverPadding(
        padding: const EdgeInsets.fromLTRB(16, 4, 16, 14),
        sliver: SliverList.builder(
          itemCount: widgets.length,
          itemBuilder: (_, index) {
            final placed = widgets[index];
            return _draggable(
              key: ValueKey('home-widget-${placed.id}'),
              itemId: placed.id,
              data: _WidgetDrag(placed),
              label: placed.label,
              icon: Icon(Icons.widgets_outlined, color: _mint),
              child: NxWidgetCard(
                placed: placed,
                onRemove: _widgetsBusy
                    ? null
                    : () => _editWidgets(
                        (platform) => platform.remove(placed.id),
                      ),
                onResize: _widgetsBusy
                    ? null
                    : () async {
                        final height = await showNxWidgetResize(
                          context,
                          placed,
                        );
                        if (height == null || !mounted) return;
                        await _editWidgets(
                          (platform) => platform.resize(placed.id, height),
                        );
                      },
                onConfigure: placed.canConfigure && !_widgetsBusy
                    ? () => _editWidgets((platform) async {
                        await platform.reconfigure(placed.id);
                      })
                    : null,
              ),
            );
          },
        ),
      ),
    ];
  }

  Widget _draggable({
    required Key key,
    required Object itemId,
    required _HomeDrag data,
    required String label,
    required Widget icon,
    required Widget child,
  }) => KeyedSubtree(
    key: _itemPositions.putIfAbsent((data.page, itemId), GlobalKey.new),
    child: MetaData(
      metaData: _homeItemTag,
      child: LongPressDraggable<_HomeDrag>(
        key: key,
        data: data,
        dragAnchorStrategy: pointerDragAnchorStrategy,
        maxSimultaneousDrags: _drag == null && !_savingLayout && !_widgetsBusy
            ? 1
            : 0,
        onDragStarted: () => _startDrag(data),
        onDragUpdate: _trackDrag,
        onDragCompleted: _endDrag,
        onDraggableCanceled: (_, _) => _endDrag(),
        feedback: FractionalTranslation(
          translation: const Offset(-0.5, -1.2),
          child: Material(
            elevation: 5,
            color: _panel,
            borderRadius: BorderRadius.circular(18),
            child: SizedBox(
              width: 110,
              child: Padding(
                padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 6),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    icon,
                    Text(label, maxLines: 1, overflow: TextOverflow.ellipsis),
                  ],
                ),
              ),
            ),
          ),
        ),
        child: data.page == _page && itemId == _groupTarget
            ? DecoratedBox(
                decoration: BoxDecoration(
                  color: _mint.withValues(alpha: 0.12),
                  borderRadius: BorderRadius.circular(18),
                ),
                child: child,
              )
            : child,
      ),
    ),
  );

  /// Pixel-style "At a glance" line: date plus battery, top of screen 1.
  Widget _glance() => MetaData(metaData: _homeItemTag, child: _glanceLine());

  Widget _glanceLine() {
    final now = widget.now();
    final date = _s.shortDate(now);
    final battery = _status.battery;
    final style = _workspaceLabel;
    return Padding(
      key: const ValueKey('home-glance'),
      padding: const EdgeInsets.fromLTRB(24, 18, 24, 8),
      child: Semantics(
        container: true,
        label: battery >= 0 ? _s.batteryPercent(date, battery) : date,
        excludeSemantics: true,
        child: Row(
          children: [
            Flexible(
              // Myanmar dates are longer; shrink to fit instead of cutting off.
              child: FittedBox(
                fit: BoxFit.scaleDown,
                alignment: Alignment.centerLeft,
                child: Text(
                  date,
                  maxLines: 1,
                  style: style.copyWith(
                    fontSize: _s.my ? 19 : 22,
                    height: _s.my ? 1.5 : null,
                    fontWeight: FontWeight.w500,
                  ),
                ),
              ),
            ),
            if (battery >= 0) ...[
              const SizedBox(width: 12),
              Icon(
                battery > 20
                    ? Icons.battery_std_rounded
                    : Icons.battery_alert_rounded,
                size: 18,
                color: _workspaceInk,
                shadows: style.shadows,
              ),
              const SizedBox(width: 2),
              Text(
                _s.n('$battery%'),
                style: style.copyWith(
                  fontSize: 15,
                  fontWeight: FontWeight.w500,
                ),
              ),
            ],
          ],
        ),
      ),
    );
  }

  Widget _dock() => Padding(
    padding: const EdgeInsets.fromLTRB(12, 2, 12, 6),
    child: Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        Row(
          children: [
            for (var slot = 0; slot < _dockSlots; slot++)
              Expanded(child: _dockShortcut(slot)),
          ],
        ),
        const SizedBox(height: 6),
        _searchPill(),
      ],
    ),
  );

  /// The home search bar opens All apps with the keyboard ready, like the
  /// Pixel launcher's hotseat search. Swiping up anywhere also opens it.
  Widget _searchPill() => Semantics(
    button: true,
    label: _s.allApps,
    hint: _s.searchApps,
    excludeSemantics: true,
    child: Material(
      color: Colors.white.withValues(alpha: 0.86),
      shape: const StadiumBorder(),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        key: const ValueKey('all-apps'),
        onTap: () => _allApps(focusSearch: true),
        child: SizedBox(
          height: 46,
          child: Row(
            children: [
              const SizedBox(width: 16),
              Icon(Icons.search_rounded, color: _mint, size: 22),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  _s.searchApps,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: const TextStyle(color: _muted, fontSize: 15),
                ),
              ),
              Tooltip(
                message: _s.allApps,
                child: InkResponse(
                  onTap: _allApps,
                  radius: 22,
                  child: Padding(
                    padding: const EdgeInsets.symmetric(horizontal: 14),
                    child: Icon(Icons.apps_rounded, color: _mint, size: 22),
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    ),
  );

  Widget _dockShortcut(int slot) {
    final app = slot < _prefs.dock.length ? _app(_prefs.dock[slot]) : null;
    return Semantics(
      button: true,
      label: app?.label ?? _s.chooseDockApp,
      child: InkWell(
        onTap: app == null ? null : () => _launch(app),
        onLongPress: app == null ? null : () => _appMenu(app),
        borderRadius: BorderRadius.circular(18),
        child: SizedBox(
          height: 60,
          child: Center(
            child: app == null
                ? const SizedBox.shrink()
                : IconAnchor(
                    packageName: app.packageName,
                    page: IconAnchors.dockPage,
                    child: _icon(app, size: 46, padded: false),
                  ),
          ),
        ),
      ),
    );
  }

  Widget _drawerView() {
    final query = _search.text.trim().toLowerCase();
    final apps = _apps
        .where((a) => a.label.toLowerCase().contains(query))
        .toList();
    return Semantics(
      container: true,
      explicitChildNodes: true,
      label: _s.allApps,
      child: DecoratedBox(
        decoration: BoxDecoration(
          color: _bg.withValues(alpha: 0.96),
          borderRadius: const BorderRadius.vertical(top: Radius.circular(28)),
        ),
        child: Column(
          children: [
            // Pull the handle or header down to return Home, like Launcher3.
            GestureDetector(
              key: const ValueKey('drawer-handle'),
              behavior: HitTestBehavior.opaque,
              // The drawer follows the finger back down and settles with the release velocity.
              onVerticalDragStart: (_) {
                if (_drawer) _drawerDragStart();
              },
              onVerticalDragUpdate: (details) =>
                  _drawerDragUpdate(details.primaryDelta ?? 0),
              onVerticalDragEnd: (details) =>
                  _drawerDragEnd(details.primaryVelocity ?? 0),
              onVerticalDragCancel: () => _drawerDragEnd(0),
              child: Column(
                children: [
                  const SizedBox(height: 8),
                  Container(
                    width: 36,
                    height: 4,
                    decoration: BoxDecoration(
                      color: _muted.withValues(alpha: 0.4),
                      borderRadius: BorderRadius.circular(2),
                    ),
                  ),
                  Padding(
                    padding: const EdgeInsets.fromLTRB(16, 10, 16, 10),
                    child: TextField(
                      key: const ValueKey('app-search'),
                      controller: _search,
                      focusNode: _searchFocus,
                      textInputAction: TextInputAction.search,
                      onChanged: (_) => setState(() {}),
                      onSubmitted: (_) {
                        if (apps.length == 1) _launch(apps.single);
                      },
                      decoration: InputDecoration(
                        hintText: _s.searchApps,
                        prefixIcon: const Icon(Icons.search_rounded),
                        suffixIcon: query.isEmpty
                            ? null
                            : IconButton(
                                tooltip: _s.clearSearch,
                                onPressed: () {
                                  _search.clear();
                                  setState(() {});
                                },
                                icon: const Icon(Icons.close_rounded),
                              ),
                        filled: true,
                        fillColor: _field,
                        enabledBorder: OutlineInputBorder(
                          borderRadius: BorderRadius.circular(26),
                          borderSide: BorderSide.none,
                        ),
                        focusedBorder: OutlineInputBorder(
                          borderRadius: BorderRadius.circular(26),
                          borderSide: BorderSide(color: _mint),
                        ),
                      ),
                    ),
                  ),
                ],
              ),
            ),
            Expanded(
              child: apps.isEmpty
                  ? _empty(_s.noAppsFound, _s.tryAnotherName)
                  : NotificationListener<ScrollNotification>(
                      // Pulling down at the top of the list moves the drawer down with the finger.
                      onNotification: (n) {
                        if (n.metrics.axis != Axis.vertical) return false;
                        if (n is OverscrollNotification &&
                            n.dragDetails != null) {
                          if (!_drawerTracking && _drawer && n.overscroll < 0) {
                            _drawerDragStart();
                          }
                          if (_drawerTracking) {
                            _drawerDragUpdate(-n.overscroll);
                          }
                        }
                        if (n is ScrollEndNotification && _drawerTracking) {
                          _drawerDragEnd(
                            n.dragDetails?.velocity.pixelsPerSecond.dy ?? 0,
                          );
                        }
                        return false;
                      },
                      child: NotificationListener<OverscrollIndicatorNotification>(
                        // No stretch at the top: the whole drawer moves there instead.
                        onNotification: (n) {
                          if (n.leading) n.disallowIndicator();
                          return false;
                        },
                        child: GridView.builder(
                          padding: EdgeInsets.fromLTRB(
                            12,
                            4,
                            12,
                            16 + MediaQuery.viewInsetsOf(context).bottom,
                          ),
                          itemCount: apps.length,
                          gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                            crossAxisCount:
                                MediaQuery.sizeOf(context).width < 330 ? 4 : 5,
                            // Myanmar app names get a second line in All apps.
                            mainAxisExtent: _tileHeight + (_s.my ? 22 : 0),
                            crossAxisSpacing: 2,
                            mainAxisSpacing: 8,
                          ),
                          itemBuilder: (_, index) => _drawerTile(apps[index]),
                        ),
                      ),
                    ),
            ),
          ],
        ),
      ),
    );
  }

  /// Long-press opens the app menu; long-press and move places it on Home.
  Widget _drawerTile(LauncherApp app) {
    final data = _DrawerAppDrag(app);
    return LongPressDraggable<_HomeDrag>(
      key: ValueKey('drawer-app-${app.id}'),
      data: data,
      dragAnchorStrategy: pointerDragAnchorStrategy,
      maxSimultaneousDrags: _drag == null && !_savingLayout ? 1 : 0,
      onDragStarted: () => _startDrag(data),
      onDragUpdate: _trackDrag,
      onDragCompleted: _endDrag,
      onDraggableCanceled: (_, _) {
        final tapped = _dragDistance < 6;
        _endDrag();
        if (tapped) _appMenu(app);
      },
      feedback: FractionalTranslation(
        translation: const Offset(-0.5, -0.9),
        child: Material(
          type: MaterialType.transparency,
          child: _icon(app, size: 54, padded: false),
        ),
      ),
      childWhenDragging: Opacity(opacity: 0.35, child: _tile(app)),
      child: _tile(
        app,
        draggable: true,
        workspace: false,
        labelLines: _s.my ? 2 : 1,
      ),
    );
  }

  Widget _tile(
    LauncherApp app, {
    bool large = false,
    bool draggable = false,
    bool? workspace,
    int labelLines = 1,
    int? anchorPage,
  }) => Semantics(
    button: true,
    label: _badges.packages.contains(app.packageName)
        ? _s.hasNotifications(app.label)
        : app.label,
    excludeSemantics: true,
    onTap: () => _launch(app),
    onLongPress: () => _appMenu(app),
    child: InkWell(
      onTap: () => _launch(app),
      onLongPress: draggable ? null : () => _appMenu(app),
      borderRadius: BorderRadius.circular(18),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 2, vertical: 4),
        child: Column(
          children: [
            if (anchorPage == null)
              _icon(app, size: large ? 50 : 44)
            else
              IconAnchor(
                packageName: app.packageName,
                page: anchorPage,
                child: _icon(app, size: large ? 50 : 44),
              ),
            const SizedBox(height: 4),
            Text(
              app.label,
              maxLines: labelLines,
              overflow: TextOverflow.ellipsis,
              textAlign: TextAlign.center,
              style:
                  ((workspace ?? draggable)
                          ? _workspaceLabel
                          : const TextStyle())
                      .copyWith(fontSize: large ? 13 : 12, height: 1.2),
            ),
          ],
        ),
      ),
    ),
  );

  Widget _icon(LauncherApp app, {double size = 42, bool padded = true}) {
    final icon = NxAppIcon(app: app, size: size);
    final dot = size * 0.26;
    return SizedBox(
      width: size + (padded ? 10 : 0),
      height: size + (padded ? 10 : 0),
      child: Center(
        child: !_badges.packages.contains(app.packageName)
            ? icon
            : Stack(
                clipBehavior: Clip.none,
                children: [
                  icon,
                  Positioned(
                    key: ValueKey('badge-${app.id}'),
                    top: -dot * 0.15,
                    right: -dot * 0.15,
                    child: Container(
                      width: dot,
                      height: dot,
                      decoration: BoxDecoration(
                        color: const Color(0xFFE5677D),
                        shape: BoxShape.circle,
                        border: Border.all(color: Colors.white, width: 1.5),
                      ),
                    ),
                  ),
                ],
              ),
      ),
    );
  }

  Widget _empty(String title, String message) => Center(
    child: Padding(
      padding: const EdgeInsets.all(24),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(Icons.apps_rounded, color: _mint, size: 30),
          const SizedBox(height: 14),
          Text(
            title,
            textAlign: TextAlign.center,
            style: const TextStyle(fontSize: 17),
          ),
          const SizedBox(height: 8),
          Text(
            message,
            textAlign: TextAlign.center,
            style: const TextStyle(color: _muted, fontSize: 13),
          ),
        ],
      ),
    ),
  );

  List<LauncherApp> _folderApps(LauncherFolder folder) =>
      folder.apps.map(_app).whereType<LauncherApp>().toList();

  void _openFolder(LauncherFolder folder) {
    showNxFolder(
      context,
      name: folder.name,
      columns: _prefs.homeColumns,
      apps: _folderApps(folder),
      onLaunch: _launch,
      onRemove: (app) => _moveOutOfFolder(folder.id, app.id),
      onRename: () => _renameFolder(folder),
    );
  }

  void _folderMenu(LauncherFolder folder) {
    showModalBottomSheet<void>(
      context: context,
      useSafeArea: true,
      builder: (sheet) => SafeArea(
        top: false,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            ListTile(
              title: Text(_s.renameFolder),
              leading: const Icon(Icons.edit_outlined),
              onTap: () {
                Navigator.pop(sheet);
                _renameFolder(folder);
              },
            ),
            ListTile(
              title: Text(_s.ungroupFolder),
              leading: const Icon(Icons.folder_open_outlined),
              onTap: () {
                Navigator.pop(sheet);
                _ungroupFolder(folder.id);
              },
            ),
          ],
        ),
      ),
    );
  }

  Future<void> _renameFolder(LauncherFolder folder) async {
    var name = folder.name;
    final renamed = await showDialog<String>(
      context: context,
      builder: (dialog) => AlertDialog(
        scrollable: true,
        title: Text(_s.renameFolder),
        content: TextFormField(
          key: const ValueKey('folder-name'),
          initialValue: name,
          autofocus: true,
          maxLength: 40,
          textInputAction: TextInputAction.done,
          onChanged: (value) => name = value,
          onFieldSubmitted: (value) => Navigator.pop(dialog, value.trim()),
          decoration: InputDecoration(labelText: _s.folderName),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialog),
            child: Text(_s.cancel),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(dialog, name.trim()),
            child: Text(_s.save),
          ),
        ],
      ),
    );
    if (!mounted || renamed == null || renamed == folder.name) return;
    if (renamed.isEmpty) {
      _message(_s.enterFolderName);
      return;
    }
    await _save(
      _prefs.copyWith(
        folders: [
          for (final current in _prefs.folders)
            if (current.id == folder.id)
              LauncherFolder(id: current.id, name: renamed, apps: current.apps)
            else
              current,
        ],
      ),
    );
  }

  void _moveOutOfFolder(String folderId, String appId) {
    final folder = _folder(folderId);
    if (folder == null || !folder.apps.contains(appId)) return;
    final pages = _copyPages();
    final page = pages
        .where((entries) => entries.contains(folderId))
        .firstOrNull;
    if (page == null) return;
    final remaining = folder.apps.where((id) => id != appId).toList();
    final slot = page.indexOf(folderId);
    final folders = _prefs.folders
        .where((item) => item.id != folderId)
        .toList();
    if (remaining.length >= 2) {
      folders.add(
        LauncherFolder(id: folderId, name: folder.name, apps: remaining),
      );
      if (!page.contains(appId)) page.insert(slot + 1, appId);
    } else {
      page.removeAt(slot);
      page.insertAll(
        slot,
        [...remaining, appId].where((id) => !page.contains(id)).toList(),
      );
    }
    _saveFolderEdit(pages, page, folders);
  }

  void _ungroupFolder(String folderId) {
    final folder = _folder(folderId);
    if (folder == null) return;
    final pages = _copyPages();
    final page = pages
        .where((entries) => entries.contains(folderId))
        .firstOrNull;
    if (page == null) return;
    final slot = page.indexOf(folderId);
    page.removeAt(slot);
    page.insertAll(
      slot,
      folder.apps.where((id) => !page.contains(id)).toList(),
    );
    _saveFolderEdit(
      pages,
      page,
      _prefs.folders.where((item) => item.id != folderId).toList(),
    );
  }

  void _saveFolderEdit(
    List<List<String>> pages,
    List<String> page,
    List<LauncherFolder> folders,
  ) {
    final index = pages.indexWhere((p) => identical(p, page));
    final rows = index < 0 ? maxGridRows : _rowsFor(index);
    if (!fitsGrid(normalizePage(page, _columns), _columns, rows)) {
      _message(_s.pageFull);
      return;
    }
    _savePages(pages, folders: folders);
  }

  int? _homePageOf(String id) {
    for (var page = 0; page < _pageCount; page++) {
      if (_pageEntries(page).contains(id)) return page;
    }
    return null;
  }

  /// Adds an app to the home screen currently behind the drawer, or the next
  /// screen with room, the way Launcher3 places an app dragged from All apps.
  void _addToHome(LauncherApp app) {
    final pages = _copyPages();
    final page = _placeOnFreeScreen(
      pages,
      app.id,
      start: _page.clamp(0, pages.length - 1),
    );
    if (page == null) {
      _message(_s.screensFull);
      return;
    }
    _savePages(pages);
    _message(_s.addedToHome(app.label, page + 1));
  }

  void _removeFromHome(String id) {
    _savePages([
      for (final page in _copyPages()) clearCell(page, id, _columns),
    ]);
  }

  void _appMenu(LauncherApp app) {
    FocusManager.instance.primaryFocus?.unfocus();
    final homePage = _homePageOf(app.id);
    final inDock = _prefs.dock.contains(app.id);
    Widget action(
      IconData icon,
      String label,
      VoidCallback onTap, {
      Key? key,
    }) => ListTile(
      key: key,
      leading: Icon(icon, color: _mint),
      title: Text(label),
      onTap: onTap,
    );
    showModalBottomSheet<void>(
      context: context,
      useSafeArea: true,
      isScrollControlled: true,
      builder: (sheet) => SingleChildScrollView(
        padding: const EdgeInsets.fromLTRB(8, 0, 8, 20),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            ListTile(
              leading: _icon(app, size: 32),
              title: Text(
                app.label,
                style: const TextStyle(fontWeight: FontWeight.w600),
              ),
            ),
            FutureBuilder<List<AppShortcut>>(
              future: widget.platform
                  .shortcuts(app)
                  .timeout(const Duration(seconds: 2))
                  .catchError((_) => const <AppShortcut>[]),
              builder: (_, snapshot) {
                final shortcuts = snapshot.data ?? const <AppShortcut>[];
                if (shortcuts.isEmpty) return const SizedBox.shrink();
                return Column(
                  key: const ValueKey('app-shortcuts'),
                  children: [
                    const Divider(height: 1),
                    for (final shortcut in shortcuts)
                      ListTile(
                        leading: SizedBox.square(
                          dimension: 28,
                          child: shortcut.icon == null
                              ? Icon(Icons.bolt_rounded, color: _mint)
                              : Image.memory(
                                  shortcut.icon!,
                                  gaplessPlayback: true,
                                ),
                        ),
                        title: Text(shortcut.label),
                        onTap: () {
                          Navigator.pop(sheet);
                          _action(
                            () => widget.platform.launchShortcut(app, shortcut),
                          );
                        },
                      ),
                  ],
                );
              },
            ),
            const Divider(height: 1),
            if (homePage == null)
              action(Icons.add_to_home_screen_rounded, _s.addToHome, () {
                Navigator.pop(sheet);
                _addToHome(app);
              })
            else
              action(
                Icons.remove_circle_outline_rounded,
                _s.removeFromHome,
                () {
                  Navigator.pop(sheet);
                  _removeFromHome(app.id);
                },
              ),
            if (inDock)
              action(
                Icons.remove_circle_outline_rounded,
                _s.removeFromDock,
                () {
                  Navigator.pop(sheet);
                  _save(
                    _prefs.copyWith(
                      dock: _prefs.dock
                          .map((id) => id == app.id ? '' : id)
                          .toList(),
                    ),
                  );
                },
              )
            else
              action(Icons.dock_rounded, _s.addToDock, () {
                Navigator.pop(sheet);
                _chooseDock(app);
              }),
            action(Icons.info_outline_rounded, _s.appInfo, () {
              Navigator.pop(sheet);
              _action(() => widget.platform.openAppInfo(app));
            }),
            action(Icons.delete_outline_rounded, _s.uninstall, () {
              Navigator.pop(sheet);
              _action(() => widget.platform.uninstall(app));
            }),
          ],
        ),
      ),
    );
  }

  void _chooseDock(LauncherApp app) {
    showModalBottomSheet<void>(
      context: context,
      useSafeArea: true,
      builder: (sheet) => Padding(
        padding: const EdgeInsets.fromLTRB(8, 0, 8, 20),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Padding(
              padding: const EdgeInsets.all(16),
              child: Text(
                _s.placeInDock(app.label),
                style: const TextStyle(
                  fontSize: 18,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ),
            for (var index = 0; index < _dockSlots; index++)
              ListTile(
                leading: Text(
                  '${index + 1}',
                  style: TextStyle(color: _mint, fontSize: 18),
                ),
                title: Text(
                  index < _prefs.dock.length
                      ? _app(_prefs.dock[index])?.label ?? _s.emptySlot
                      : _s.emptySlot,
                ),
                onTap: () {
                  Navigator.pop(sheet);
                  final dock = List<String>.generate(
                    _dockSlots,
                    (i) => i < _prefs.dock.length ? _prefs.dock[i] : '',
                  );
                  for (var i = 0; i < dock.length; i++) {
                    if (dock[i] == app.id) dock[i] = '';
                  }
                  dock[index] = app.id;
                  _save(_prefs.copyWith(dock: dock));
                },
              ),
          ],
        ),
      ),
    );
  }

  /// Long-pressing empty home space shows the Launcher3 trio first:
  /// Wallpaper & style, Widgets and Home settings.
  void _customize() {
    Widget shortcut(IconData icon, String label, VoidCallback onTap) =>
        Expanded(
          child: InkWell(
            onTap: onTap,
            borderRadius: BorderRadius.circular(18),
            child: Padding(
              padding: const EdgeInsets.symmetric(vertical: 12),
              child: Column(
                children: [
                  CircleAvatar(
                    radius: 24,
                    backgroundColor: _field,
                    child: Icon(icon, color: _mint),
                  ),
                  const SizedBox(height: 8),
                  Text(
                    label,
                    textAlign: TextAlign.center,
                    style: const TextStyle(fontSize: 13),
                  ),
                ],
              ),
            ),
          ),
        );
    showModalBottomSheet<void>(
      context: context,
      useSafeArea: true,
      isScrollControlled: true,
      builder: (sheet) => StatefulBuilder(
        builder: (context, update) => SingleChildScrollView(
          child: Padding(
            padding: const EdgeInsets.fromLTRB(20, 0, 20, 24),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    shortcut(Icons.wallpaper_rounded, _s.wallpaperStyle, () {
                      Navigator.pop(sheet);
                      _action(widget.platform.openWallpaperPicker);
                    }),
                    shortcut(Icons.widgets_outlined, _s.widgets, () {
                      Navigator.pop(sheet);
                      _addWidget(_page);
                    }),
                    shortcut(Icons.tune_rounded, _s.homeSettings, () {
                      Navigator.pop(sheet);
                      _action(widget.platform.openHomeSettings);
                    }),
                  ],
                ),
                const SizedBox(height: 12),
                const Divider(height: 1),
                const SizedBox(height: 16),
                Text(
                  _s.homeScreenGrid,
                  style: const TextStyle(color: _muted, fontSize: 13),
                ),
                const SizedBox(height: 8),
                Wrap(
                  spacing: 10,
                  children: [
                    for (final columns in [4, 3])
                      ChoiceChip(
                        label: Text(columns == 4 ? _s.grid4 : _s.grid3),
                        selected: _prefs.homeColumns == columns,
                        onSelected: (_) async {
                          await _save(_prefs.copyWith(homeColumns: columns));
                          if (context.mounted) update(() {});
                        },
                      ),
                  ],
                ),
                const SizedBox(height: 8),
                SwitchListTile(
                  key: const ValueKey('add-new-apps'),
                  contentPadding: EdgeInsets.zero,
                  secondary: const Icon(Icons.add_to_home_screen_rounded),
                  title: Text(_s.addNewApps),
                  value: _prefs.addNewApps,
                  onChanged: (value) async {
                    await _save(_prefs.copyWith(addNewApps: value));
                    if (context.mounted) update(() {});
                  },
                ),
                ListTile(
                  key: const ValueKey('backup-layout'),
                  contentPadding: EdgeInsets.zero,
                  leading: const Icon(Icons.save_alt_rounded),
                  title: Text(_s.backupLayout),
                  onTap: () {
                    Navigator.pop(sheet);
                    _backupLayout();
                  },
                ),
                ListTile(
                  key: const ValueKey('restore-layout'),
                  contentPadding: EdgeInsets.zero,
                  leading: const Icon(Icons.restore_rounded),
                  title: Text(_s.restoreLayout),
                  onTap: () {
                    Navigator.pop(sheet);
                    _restoreLayout();
                  },
                ),
                ListTile(
                  key: const ValueKey('language'),
                  contentPadding: EdgeInsets.zero,
                  leading: const Icon(Icons.translate_rounded),
                  title: Text(_s.language),
                  subtitle: Text(_s.languageValue),
                  onTap: () {
                    Navigator.pop(sheet);
                    _action(widget.platform.openLanguageSettings);
                  },
                ),
                ListTile(
                  key: const ValueKey('notification-dots'),
                  contentPadding: EdgeInsets.zero,
                  leading: const Icon(Icons.circle_notifications_outlined),
                  title: Text(_s.notificationDots),
                  subtitle: Text(_badges.enabled ? _s.on : _s.dotsOff),
                  onTap: () {
                    Navigator.pop(sheet);
                    _action(widget.platform.openNotificationAccess);
                  },
                ),
                ListTile(
                  contentPadding: EdgeInsets.zero,
                  leading: const Icon(Icons.lock_outline_rounded),
                  title: Text(_s.lockScreen),
                  subtitle: Text(_s.lockScreenHint),
                  onTap: () {
                    Navigator.pop(sheet);
                    _applyLockWallpaper();
                  },
                ),
                ListTile(
                  contentPadding: EdgeInsets.zero,
                  leading: const Icon(Icons.settings_outlined),
                  title: Text(_s.androidSettings),
                  onTap: () {
                    Navigator.pop(sheet);
                    _action(widget.platform.openSettings);
                  },
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }

  Future<void> _backupLayout() async {
    try {
      final saved = await widget.platform.exportLayout(
        const JsonEncoder.withIndent('  ').convert(_prefs.toBackup()),
      );
      if (saved) _message(_s.layoutSaved);
    } catch (_) {
      _message(_s.layoutNotSaved);
    }
  }

  Future<void> _restoreLayout() async {
    try {
      final text = await widget.platform.importLayout();
      if (text == null || !mounted) return;
      Object? decoded;
      try {
        decoded = jsonDecode(text);
      } on FormatException {
        decoded = null;
      }
      final restored = LauncherPreferences.fromBackup(decoded);
      if (restored == null) {
        _message(_s.notALayout);
        return;
      }
      await _save(restored);
      if (!mounted) return;
      if (_pages.hasClients) _pages.jumpToPage(0);
      setState(() => _page = 0);
      _message(_s.layoutRestored);
    } catch (_) {
      _message(_s.layoutNotRestored);
    }
  }

  Future<void> _applyLockWallpaper() async {
    try {
      await widget.platform.applyCuteLockWallpaper();
      if (mounted) {
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(SnackBar(content: Text(_s.lockApplied)));
      }
    } catch (_) {
      if (mounted) {
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(SnackBar(content: Text(_s.lockFailed)));
      }
    }
  }
}

/// Paints Home for the NX drawer motion from its snapshot image (or, when Home shows a platform view and
/// cannot be snapshotted, from its live layers): Home fades out and settles back a little as All apps rises.
/// Opacity is the image paint's alpha, so a motion frame needs no offscreen layer.
class _HomeMotionPainter extends SnapshotPainter {
  _HomeMotionPainter(this.motion) {
    motion.addListener(notifyListeners);
  }

  final Animation<double> motion;

  double get _t => motion.value.clamp(0.0, 1.0);

  /// Home is gone by the time the drawer covers 70 % of the screen.
  double get _opacity => (1 - _t / 0.7).clamp(0.0, 1.0);

  double get _scale => 1 - 0.06 * _t;

  @override
  void paintSnapshot(
    PaintingContext context,
    Offset offset,
    Size size,
    ui.Image image,
    Size sourceSize,
    double pixelRatio,
  ) {
    final opacity = _opacity;
    if (opacity <= 0) return;
    context.canvas.drawImageRect(
      image,
      Offset.zero & sourceSize,
      Rect.fromCenter(
        center: (offset & size).center,
        width: size.width * _scale,
        height: size.height * _scale,
      ),
      Paint()
        ..filterQuality = FilterQuality.low
        ..color = Color.fromRGBO(0, 0, 0, opacity),
    );
  }

  @override
  void paint(
    PaintingContext context,
    Offset offset,
    Size size,
    PaintingContextCallback painter,
  ) {
    final t = _t;
    if (t <= 0) {
      painter(context, offset);
      return;
    }
    final opacity = _opacity;
    if (opacity <= 0) return;
    final center = size.center(offset);
    final scale = _scale;
    final transform = Matrix4.identity()
      ..translateByDouble(center.dx, center.dy, 0, 1)
      ..scaleByDouble(scale, scale, 1, 1)
      ..translateByDouble(-center.dx, -center.dy, 0, 1);
    context.pushOpacity(
      offset,
      (opacity * 255).round(),
      (context, offset) =>
          context.pushTransform(true, offset, transform, painter),
    );
  }

  @override
  void dispose() {
    motion.removeListener(notifyListeners);
    super.dispose();
  }

  @override
  bool shouldRepaint(covariant _HomeMotionPainter oldPainter) =>
      oldPainter.motion != motion;
}

/// [inner], [ahead] seconds in.
class _AheadSimulation extends Simulation {
  _AheadSimulation(this.inner, this.ahead) : super(tolerance: inner.tolerance);

  final Simulation inner;
  final double ahead;

  @override
  double x(double time) => inner.x(time + ahead);

  @override
  double dx(double time) => inner.dx(time + ahead);

  @override
  bool isDone(double time) => inner.isDone(time + ahead);
}
