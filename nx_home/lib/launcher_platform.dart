import 'package:flutter/services.dart';

class LauncherApp {
  const LauncherApp({
    required this.id,
    required this.packageName,
    required this.label,
    this.icon,
  });
  final String id;
  final String packageName;
  final String label;
  final Uint8List? icon;
  factory LauncherApp.fromMap(Map<Object?, Object?> m) => LauncherApp(
    id: m['id'] as String,
    packageName: m['packageName'] as String,
    label: m['label'] as String,
    icon: m['icon'] as Uint8List?,
  );
}

/// A shortcut an app publishes (dynamic or manifest), shown on long-press.
class AppShortcut {
  const AppShortcut({required this.id, required this.label, this.icon});
  final String id;
  final String label;
  final Uint8List? icon;
  factory AppShortcut.fromMap(Map<Object?, Object?> m) => AppShortcut(
    id: m['id'] as String,
    label: m['label'] as String,
    icon: m['icon'] as Uint8List?,
  );
}

/// Packages with notification dots, and whether Notification access is on.
class NotificationBadges {
  const NotificationBadges({this.enabled = false, this.packages = const {}});
  final bool enabled;
  final Set<String> packages;
  factory NotificationBadges.fromMap(Map<Object?, Object?> m) =>
      NotificationBadges(
        enabled: m['enabled'] == true,
        packages: {...(m['packages'] as List? ?? const []).cast<String>()},
      );
}

class LauncherFolder {
  const LauncherFolder({
    required this.id,
    required this.name,
    required this.apps,
  });

  final String id;
  final String name;
  final List<String> apps;

  Map<String, Object> toMap() => {'id': id, 'name': name, 'apps': apps};

  factory LauncherFolder.fromMap(Map<Object?, Object?> map) => LauncherFolder(
    id: map['id'] as String,
    name: map['name'] as String,
    apps: List<String>.from(map['apps'] as List),
  );
}

enum NxHomeCard { clock, wifi, battery }

const _defaultHomeCards = <List<NxHomeCard>>[[], [], NxHomeCard.values];

/// Most home screens a user can create, like Launcher3's practical limit.
const maxHomePages = 7;

/// An empty cell on a home screen; pages are cell lists in reading order,
/// bottom-anchored above the dock.
const emptyCell = '';

class LauncherPreferences {
  /// [pages] is the home layout. The legacy [favorites], [secondPage] and
  /// [thirdPage] lists describe pages 1–3 when [pages] is not given.
  const LauncherPreferences({
    List<String> favorites = const [],
    List<String> secondPage = const [],
    List<String> thirdPage = const [],
    List<List<String>>? pages,
    this.folders = const [],
    this.dock = const [],
    List<List<NxHomeCard>> homeCards = _defaultHomeCards,
    this.homeColumns = 4,
    this.addNewApps = true,
    this.configured = false,
  }) : _p0 = favorites,
       _p1 = secondPage,
       _p2 = thirdPage,
       _pages = pages,
       _homeCards = homeCards;

  final List<String> _p0;
  final List<String> _p1;
  final List<String> _p2;
  final List<List<String>>? _pages;
  final List<List<NxHomeCard>> _homeCards;
  final List<LauncherFolder> folders;
  final List<String> dock;
  final int homeColumns;
  final bool addNewApps;
  final bool configured;

  List<List<String>> get pages {
    final pages = _pages;
    if (pages != null && pages.isNotEmpty) return pages;
    return [_p0, _p1, _p2];
  }

  int get pageCount => pages.length;

  static List<String> _filled(List<String>? page) => [
    for (final id in page ?? const <String>[])
      if (id != emptyCell) id,
  ];

  /// The occupied entries of pages 1–3, in reading order.
  List<String> get favorites => _filled(pages.elementAtOrNull(0));
  List<String> get secondPage => _filled(pages.elementAtOrNull(1));
  List<String> get thirdPage => _filled(pages.elementAtOrNull(2));

  /// One NX card list per page. Cards from removed pages move to the last page.
  List<List<NxHomeCard>> get homeCards {
    final count = pageCount;
    if (_homeCards.length == count) return _homeCards;
    final fitted = [
      for (var i = 0; i < count; i++)
        i < _homeCards.length ? [..._homeCards[i]] : <NxHomeCard>[],
    ];
    for (var i = count; i < _homeCards.length; i++) {
      fitted.last.addAll(_homeCards[i]);
    }
    return fitted;
  }

  LauncherPreferences copyWith({
    List<List<String>>? pages,
    List<LauncherFolder>? folders,
    List<String>? dock,
    List<List<NxHomeCard>>? homeCards,
    int? homeColumns,
    bool? addNewApps,
    bool? configured,
  }) => LauncherPreferences(
    pages: pages ?? this.pages,
    folders: folders ?? this.folders,
    dock: dock ?? this.dock,
    homeCards: homeCards ?? _homeCards,
    homeColumns: homeColumns ?? this.homeColumns,
    addNewApps: addNewApps ?? this.addNewApps,
    configured: configured ?? this.configured,
  );
  Map<String, Object> toMap() => {
    'pages': pages,
    'folders': folders.map((folder) => folder.toMap()).toList(),
    'dock': dock,
    'homeCards': [
      for (final page in homeCards) [for (final card in page) card.name],
    ],
    'homeColumns': homeColumns,
    'addNewApps': addNewApps,
    'configured': configured,
  };

  /// A portable backup of the home layout (screens, folders, dock, cards and
  /// settings), tagged so a restore can reject unrelated JSON files.
  Map<String, Object> toBackup() => {'nxHomeLayout': 1, ...toMap()};

  /// Parses [toBackup] output; null when it is not an NX Home layout.
  static LauncherPreferences? fromBackup(Object? decoded) {
    if (decoded is! Map || decoded['nxHomeLayout'] != 1) return null;
    final pages = decoded['pages'];
    if (pages is! List || pages.isEmpty || pages.any((p) => p is! List)) {
      return null;
    }
    try {
      return LauncherPreferences.fromMap(
        decoded.cast<Object?, Object?>(),
      ).copyWith(configured: true);
    } catch (_) {
      return null;
    }
  }

  factory LauncherPreferences.fromMap(Map<Object?, Object?> m) {
    final rawPages = m['pages'];
    final pages = rawPages is List && rawPages.isNotEmpty
        ? [
            for (final page in rawPages.take(maxHomePages))
              List<String>.from(page as List),
          ]
        : null;
    return LauncherPreferences(
      favorites: List<String>.from(m['favorites'] as List? ?? const []),
      secondPage: List<String>.from(m['secondPage'] as List? ?? const []),
      thirdPage: List<String>.from(m['thirdPage'] as List? ?? const []),
      pages: pages,
      folders: (m['folders'] as List? ?? const [])
          .map((value) => LauncherFolder.fromMap((value as Map).cast()))
          .toList(),
      dock: List<String>.from(m['dock'] as List? ?? const []),
      homeCards: _readHomeCards(m['homeCards']),
      homeColumns: m['homeColumns'] == 3 ? 3 : 4,
      addNewApps: m['addNewApps'] != false,
      configured: m['configured'] == true,
    );
  }

  static List<List<NxHomeCard>> _readHomeCards(Object? raw) {
    if (raw is! List || raw.isEmpty || raw.length > maxHomePages) {
      return _defaultHomeCards;
    }
    final seen = <NxHomeCard>{};
    final pages = <List<NxHomeCard>>[];
    for (final row in raw) {
      if (row is! List) return _defaultHomeCards;
      final page = <NxHomeCard>[];
      for (final name in row) {
        final card = NxHomeCard.values
            .where((card) => card.name == name)
            .firstOrNull;
        if (card == null || !seen.add(card)) return _defaultHomeCards;
        page.add(card);
      }
      pages.add(page);
    }
    return seen.length == NxHomeCard.values.length ? pages : _defaultHomeCards;
  }
}

class DeviceStatus {
  const DeviceStatus({
    this.battery = -1,
    this.wifi = false,
    this.isDefaultHome = false,
    this.darkWallpaperText = false,
    this.palette,
    this.iconPack = 'nx',
    this.themeId,
    this.homeIcons,
    this.homeIconsStamp = 0,
  });
  final int battery;
  final bool wifi;
  final bool isDefaultHome;
  final bool darkWallpaperText;

  /// Monet colours for non-NX themes (see nx_palette.dart); null keeps NX green.
  final List<Object?>? palette;

  /// Icon pack chosen in NX Themes. This can differ from the theme's own pack.
  final String iconPack;
  final String? themeId;

  /// A .nxtheme pack whose own PNG icons NX Home draws, and a stamp that changes when it is imported again.
  final String? homeIcons;
  final int homeIconsStamp;
  factory DeviceStatus.fromMap(Map<Object?, Object?> m) => DeviceStatus(
    battery: m['battery'] as int? ?? -1,
    wifi: m['wifi'] == true,
    isDefaultHome: m['isDefaultHome'] == true,
    darkWallpaperText: m['darkWallpaperText'] == true,
    palette: m['palette'] as List<Object?>?,
    iconPack: m['iconPack'] as String? ?? 'nx',
    themeId: m['themeId'] as String?,
    homeIcons: m['homeIcons'] as String?,
    homeIconsStamp: m['homeIconsStamp'] as int? ?? 0,
  );
}

abstract class LauncherPlatform {
  Future<List<LauncherApp>> loadApps();
  Future<LauncherPreferences> loadPreferences();
  Future<void> savePreferences(LauncherPreferences preferences);
  Future<DeviceStatus> status();

  /// The applied .nxtheme pack's icons as PNG bytes by kind (NxIconKind name or overlay kind).
  Future<Map<String, Uint8List>> packIcons();

  /// [zoomed]: NX Home already grew the icon into a card, so Android opens the app with no window animation.
  Future<void> launch(LauncherApp app, {bool zoomed = false});
  Future<void> openSettings();

  /// NX OS 1.2: a double-tap on empty Home; NX Quickstep locks the phone when the gesture is on.
  Future<void> doubleTapHome();
  Future<void> openWifiSettings();
  Future<void> requestHomeRole();
  Future<void> openHomeSettings();
  Future<void> applyCuteLockWallpaper();
  Future<void> openAppInfo(LauncherApp app);
  Future<void> uninstall(LauncherApp app);
  Future<void> openWallpaperPicker();

  /// Android's per-app language screen for NX Home.
  Future<void> openLanguageSettings();
  Future<List<AppShortcut>> shortcuts(LauncherApp app);
  Future<void> launchShortcut(LauncherApp app, AppShortcut shortcut);
  Future<NotificationBadges> badges();
  Future<void> openNotificationAccess();

  /// Saves [json] to a file the user picks; false when they cancel.
  Future<bool> exportLayout(String json);

  /// Reads a file the user picks; null when they cancel.
  Future<String?> importLayout();

  /// Events are plain names, or `name:packageName` for package changes.
  void setEventHandler(void Function(String event)? handler);
}

class AndroidLauncherPlatform implements LauncherPlatform {
  static const _channel = MethodChannel('nx_home/launcher');
  @override
  Future<List<LauncherApp>> loadApps() async {
    final values = await _channel.invokeListMethod<Object?>('getApps');
    return (values ?? const [])
        .map((v) => LauncherApp.fromMap(Map<Object?, Object?>.from(v! as Map)))
        .toList();
  }

  @override
  Future<LauncherPreferences> loadPreferences() async =>
      LauncherPreferences.fromMap(
        await _channel.invokeMapMethod<Object?, Object?>('getPreferences') ??
            {},
      );
  @override
  Future<void> savePreferences(LauncherPreferences preferences) =>
      _channel.invokeMethod<void>('savePreferences', preferences.toMap());
  @override
  Future<DeviceStatus> status() async => DeviceStatus.fromMap(
    await _channel.invokeMapMethod<Object?, Object?>('getStatus') ?? {},
  );
  @override
  Future<Map<String, Uint8List>> packIcons() async {
    final m = await _channel.invokeMapMethod<String, Uint8List>('getPackIcons');
    return m ?? const {};
  }

  @override
  Future<void> launch(LauncherApp app, {bool zoomed = false}) => _channel
      .invokeMethod<void>('launchApp', {'id': app.id, 'zoomed': zoomed});
  @override
  Future<void> openSettings() => _channel.invokeMethod<void>('openSettings');
  @override
  Future<void> doubleTapHome() => _channel.invokeMethod<void>('doubleTapHome');
  @override
  Future<void> openWifiSettings() =>
      _channel.invokeMethod<void>('openWifiSettings');
  @override
  Future<void> requestHomeRole() =>
      _channel.invokeMethod<void>('requestHomeRole');
  @override
  Future<void> openHomeSettings() =>
      _channel.invokeMethod<void>('openHomeSettings');
  @override
  Future<void> applyCuteLockWallpaper() =>
      _channel.invokeMethod<void>('applyCuteLockWallpaper');
  @override
  Future<void> openAppInfo(LauncherApp app) =>
      _channel.invokeMethod<void>('openAppInfo', {'id': app.id});
  @override
  Future<void> uninstall(LauncherApp app) =>
      _channel.invokeMethod<void>('uninstallApp', {'id': app.id});
  @override
  Future<void> openWallpaperPicker() =>
      _channel.invokeMethod<void>('openWallpaperPicker');
  @override
  Future<void> openLanguageSettings() =>
      _channel.invokeMethod<void>('openLanguageSettings');
  @override
  Future<List<AppShortcut>> shortcuts(LauncherApp app) async {
    final values = await _channel.invokeListMethod<Object?>('getShortcuts', {
      'id': app.id,
    });
    return (values ?? const [])
        .map((v) => AppShortcut.fromMap(Map<Object?, Object?>.from(v! as Map)))
        .toList();
  }

  @override
  Future<void> launchShortcut(LauncherApp app, AppShortcut shortcut) =>
      _channel.invokeMethod<void>('launchShortcut', {
        'id': app.id,
        'shortcutId': shortcut.id,
      });
  @override
  Future<NotificationBadges> badges() async => NotificationBadges.fromMap(
    await _channel.invokeMapMethod<Object?, Object?>('getBadges') ?? {},
  );
  @override
  Future<bool> exportLayout(String json) async =>
      await _channel.invokeMethod<bool>('exportLayout', {'json': json}) ??
      false;
  @override
  Future<String?> importLayout() =>
      _channel.invokeMethod<String>('importLayout');
  @override
  Future<void> openNotificationAccess() =>
      _channel.invokeMethod<void>('openNotificationAccess');
  @override
  void setEventHandler(void Function(String event)? handler) =>
      _channel.setMethodCallHandler(
        handler == null
            ? null
            : (call) async {
                final args = call.arguments;
                final package = args is Map ? args['packageName'] : null;
                handler(
                  package is String ? '${call.method}:$package' : call.method,
                );
              },
      );
}
