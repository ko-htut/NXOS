import 'dart:typed_data';
import 'dart:async';
import 'dart:ui' show SemanticsAction;

import 'package:flutter/gestures.dart' show kLongPressTimeout;
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:nx_home/launcher_platform.dart';
import 'package:nx_home/launcher_widgets.dart';
import 'package:nx_home/main.dart';
import 'package:nx_home/nx_home_widgets.dart';
import 'package:nx_home/nx_icons.dart';
import 'package:nx_home/nx_strings.dart';

const _apps = <LauncherApp>[
  LauncherApp(
    id: 'com.example.camera/.CameraActivity',
    packageName: 'com.example.camera',
    label: 'Camera',
  ),
  LauncherApp(
    id: 'com.example.calendar/.CalendarActivity',
    packageName: 'com.example.calendar',
    label: 'Calendar',
  ),
  LauncherApp(
    id: 'com.example.camera/.ToolsActivity',
    packageName: 'com.example.camera',
    label: 'Camera Tools',
  ),
  LauncherApp(
    id: 'com.example.browser/.BrowserActivity',
    packageName: 'com.example.browser',
    label: 'Browser',
  ),
];

const _allApps = ValueKey('all-apps');
const _search = ValueKey('app-search');
const _homePages = ValueKey('home-pages');
const _homeContent = PageStorageKey<String>('primary-home-content');
const _dockGestures = ValueKey('home-dock-gestures');

void main() {
  testWidgets('the selected icon pack is used on the first Home load', (
    tester,
  ) async {
    addTearDown(() => nxIconPack.value = 'nx');
    final platform = _FakeLauncherPlatform()
      ..iconPack = 'naruto'
      ..preferences = LauncherPreferences(
        favorites: [_apps[0].id],
        dock: [_apps[3].id],
        configured: true,
      );
    await _mount(tester, platform);

    NxIconPainter cameraPainter() => tester
        .widgetList<CustomPaint>(
          find.descendant(
            of: _homeApp(0, _apps[0]),
            matching: find.byType(CustomPaint),
          ),
        )
        .map((widget) => widget.painter)
        .whereType<NxIconPainter>()
        .single;

    expect(cameraPainter().pack, 'naruto');
    expect(cameraPainter().artworkKind, 'camera');
    platform.iconPack = 'mowmow';
    platform.emit('iconPackChanged');
    await tester.pumpAndSettle();
    expect(cameraPainter().pack, 'mowmow');
  });

  testWidgets('unlock reveal runs once and respects reduced motion', (
    tester,
  ) async {
    final platform = _FakeLauncherPlatform();
    await _mount(tester, platform);
    double homeOffset() => tester
        .widget<Transform>(
          // Home sits offstage under the open drawer (0.17.5 drawer motion).
          find.byKey(const ValueKey('nx-wake-reveal'), skipOffstage: false),
        )
        .transform
        .getTranslation()
        .y;

    expect(homeOffset(), 0);
    platform.emit('unlocked');
    await tester.pump();
    expect(homeOffset(), greaterThan(0));
    await tester.pump(const Duration(milliseconds: 400));
    expect(homeOffset(), 0);

    await tester.tap(find.byKey(_allApps));
    await tester.pumpAndSettle();
    platform.emit('homePressed');
    await tester.pump();
    expect(homeOffset(), 0);

    tester.platformDispatcher.accessibilityFeaturesTestValue =
        const FakeAccessibilityFeatures(disableAnimations: true);
    addTearDown(tester.platformDispatcher.clearAccessibilityFeaturesTestValue);
    await tester.pump();
    platform.emit('unlocked');
    await tester.pump();
    expect(homeOffset(), 0);
    expect(platform.savedPreferences, isEmpty);
    expect(tester.takeException(), isNull);
  });

  testWidgets('double-tap on empty Home asks to lock; on an item it does not', (
    tester,
  ) async {
    final platform = _FakeLauncherPlatform();
    await _mount(tester, platform);
    final pages = tester.getRect(find.byKey(_homePages));
    // Bottom of the page area, above the dock: empty on the default layout.
    final empty = Offset(pages.center.dx, pages.bottom - 12);
    await tester.tapAt(empty);
    await tester.pump(const Duration(milliseconds: 120));
    await tester.tapAt(empty);
    await tester.pump(const Duration(milliseconds: 400));
    expect(platform.doubleTaps, 1);

    await _showWidgetsPage(tester);
    final item = find.byKey(const ValueKey('nx-wifi-widget'));
    final at = tester.getCenter(item);
    await tester.tapAt(at);
    await tester.pump(const Duration(milliseconds: 120));
    await tester.tapAt(at);
    await tester.pump(const Duration(milliseconds: 400));
    expect(platform.doubleTaps, 1);
    expect(tester.takeException(), isNull);
  });

  testWidgets(
    'search filters apps and launches the exact activity on a small screen',
    (tester) async {
      final platform = _FakeLauncherPlatform();
      await _mount(tester, platform);

      await tester.tap(find.byKey(_allApps));
      await tester.pumpAndSettle();
      await tester.enterText(find.byKey(_search), 'tOoLs');
      tester.view.viewInsets = const FakeViewPadding(bottom: 280);
      await tester.pumpAndSettle();

      expect(find.text('Camera Tools'), findsOneWidget);
      expect(find.text('Camera'), findsNothing);
      expect(find.text('Calendar'), findsNothing);
      expect(find.text('Browser'), findsNothing);
      expect(tester.takeException(), isNull);

      await tester.tap(find.text('Camera Tools'));
      await tester.pumpAndSettle();

      expect(platform.launched.map((app) => app.id), [_apps[2].id]);
      expect(platform.launched.single.packageName, _apps[0].packageName);
    },
  );

  testWidgets('an intentionally empty home stays empty after remount', (
    tester,
  ) async {
    final platform = _FakeLauncherPlatform();
    await _mount(tester, platform);
    expect(find.text('Camera'), findsNothing);

    await _remount(tester, platform);

    expect(platform.preferences.configured, isTrue);
    expect(platform.preferences.favorites, isEmpty);
    expect(platform.savedPreferences.every((p) => p.favorites.isEmpty), isTrue);
    expect(find.text('Camera'), findsNothing);
  });

  testWidgets('adding and removing a favourite survives app remounts', (
    tester,
  ) async {
    final platform = _FakeLauncherPlatform();
    await _mount(tester, platform);
    await tester.tap(find.byKey(_allApps));
    await tester.pumpAndSettle();
    await tester.longPress(find.text('Camera'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Add to Home'));
    await tester.pumpAndSettle();

    expect(platform.savedPreferences.last.favorites, [_apps[0].id]);
    await _remount(tester, platform);
    expect(find.text('Camera'), findsOneWidget);

    await tester.longPress(find.text('Camera'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Remove from Home'));
    await tester.pumpAndSettle();

    expect(platform.savedPreferences.last.favorites, isEmpty);
    expect(platform.savedPreferences.last.configured, isTrue);
    await _remount(tester, platform);
    expect(find.text('Camera'), findsNothing);
    expect(platform.preferences.favorites, isEmpty);
  });

  testWidgets('the system Home event closes all apps and clears its search', (
    tester,
  ) async {
    final platform = _FakeLauncherPlatform();
    await _mount(tester, platform);
    await tester.tap(find.byKey(_allApps));
    await tester.pumpAndSettle();
    await tester.enterText(find.byKey(_search), 'Tools');
    await tester.pumpAndSettle();
    expect(find.text('Browser'), findsNothing);
    final searchController = tester
        .widget<TextField>(find.byKey(_search))
        .controller!;

    platform.emit('homePressed');
    await tester.pumpAndSettle();
    expect(find.byKey(_search), findsNothing);
    expect(searchController.text, isEmpty);

    await tester.tap(find.byKey(_allApps));
    await tester.pumpAndSettle();
    expect(
      tester.widget<TextField>(find.byKey(_search)).controller!.text,
      isEmpty,
    );
    expect(find.text('Browser'), findsOneWidget);
    expect(platform.launched, isEmpty);

    await tester.pumpWidget(const SizedBox.shrink());
    await tester.pump();
    expect(platform.hasEventHandler, isFalse);
  });

  testWidgets('horizontal Home, Apps and Widgets pages keep the dock fixed', (
    tester,
  ) async {
    final platform = _FakeLauncherPlatform()
      ..preferences = LauncherPreferences(
        favorites: [_apps[0].id],
        secondPage: [_apps[1].id],
        dock: [_apps[3].id],
        configured: true,
      );
    await _mount(tester, platform);
    final dock = tester.getRect(find.byKey(_allApps));
    _expectWorkspacePage(tester, 0);
    expect(find.text('NX HOME'), findsNothing);
    expect(find.text('FAVOURITES'), findsNothing);
    expect(find.byType(NxHomeWidgets), findsNothing);
    expect(
      tester.getCenter(_homeApp(0, _apps[0])).dy,
      greaterThan(tester.getCenter(find.byKey(_homePages)).dy),
    );

    await tester.drag(find.byKey(_homePages), const Offset(-270, 0));
    await tester.pumpAndSettle();
    _expectWorkspacePage(tester, 1);
    expect(find.text('Calendar').hitTestable(), findsOneWidget);
    expect(tester.getRect(find.byKey(_allApps)), dock);
    expect(find.byKey(_search), findsNothing);

    await tester.drag(find.byKey(_homePages), const Offset(-270, 0));
    await tester.pumpAndSettle();
    _expectWorkspacePage(tester, 2);
    expect(tester.getRect(find.byKey(_allApps)), dock);
    expect(find.byKey(_search), findsNothing);

    await tester.drag(find.byKey(_homePages), const Offset(270, 0));
    await tester.pumpAndSettle();
    _expectWorkspacePage(tester, 1);
    await tester.drag(find.byKey(_homePages), const Offset(270, 0));
    await tester.pumpAndSettle();
    _expectWorkspacePage(tester, 0);
    expect(tester.getRect(find.byKey(_allApps)), dock);
    expect(platform.launched, isEmpty);
    expect(platform.savedPreferences, isEmpty);
    expect(tester.takeException(), isNull);
  });

  testWidgets(
    'dock swipe opens the drawer, Back closes it and Home resets it',
    (tester) async {
      final platform = _FakeLauncherPlatform();
      await _mount(tester, platform);
      await tester.drag(find.byKey(_homePages), const Offset(-270, 0));
      await tester.pumpAndSettle();
      _expectWorkspacePage(tester, 1);

      await tester.drag(find.byKey(_dockGestures), const Offset(0, -220));
      await tester.pumpAndSettle();
      expect(find.byKey(_search), findsOneWidget);
      await tester.binding.handlePopRoute();
      await tester.pumpAndSettle();
      expect(find.byKey(_search), findsNothing);
      _expectWorkspacePage(tester, 1);

      await tester.drag(find.byKey(_dockGestures), const Offset(0, -220));
      await tester.pumpAndSettle();
      await tester.enterText(find.byKey(_search), 'Tools');
      platform.emit('homePressed');
      await tester.pumpAndSettle();
      _expectWorkspacePage(tester, 0);
      expect(find.byKey(_search), findsNothing);
      await tester.tap(find.byKey(_allApps));
      await tester.pumpAndSettle();
      expect(
        tester.widget<TextField>(find.byKey(_search)).controller!.text,
        isEmpty,
      );
      expect(find.text('Browser'), findsOneWidget);
      expect(platform.launched, isEmpty);
      expect(platform.savedPreferences, isEmpty);
      expect(tester.takeException(), isNull);
    },
  );

  for (final columns in [3, 4]) {
    testWidgets(
      'Add to Home uses the visible screen with a $columns-column home',
      (tester) async {
        final platform = _FakeLauncherPlatform()
          ..preferences = LauncherPreferences(
            favorites: [_apps[1].id],
            dock: [_apps[3].id],
            homeColumns: columns,
            configured: true,
          );
        await _mount(tester, platform);
        await tester.drag(find.byKey(_homePages), const Offset(-270, 0));
        await tester.pumpAndSettle();
        await tester.tap(find.byKey(_allApps));
        await tester.pumpAndSettle();
        await tester.longPress(find.text('Camera'));
        await tester.pumpAndSettle();
        await tester.tap(find.text('Add to Home'));
        await tester.pumpAndSettle();
        expect(platform.savedPreferences.last.secondPage, [_apps[0].id]);

        await _remount(tester, platform);
        expect(find.text('Calendar').hitTestable(), findsOneWidget);
        expect(find.text('Camera').hitTestable(), findsNothing);
        expect(platform.preferences.favorites, [_apps[1].id]);
        expect(platform.preferences.dock, [_apps[3].id]);
        expect(platform.preferences.homeColumns, columns);
        expect(platform.preferences.configured, isTrue);
        expect(platform.preferences.secondPage, [_apps[0].id]);

        await tester.drag(find.byKey(_homePages), const Offset(-270, 0));
        await tester.pumpAndSettle();
        _expectWorkspacePage(tester, 1);
        await tester.tap(find.text('Camera').hitTestable());
        await tester.pumpAndSettle();
        expect(platform.launched.single.id, _apps[0].id);
        expect(tester.takeException(), isNull);
      },
    );
  }

  testWidgets('an upward swipe opens the drawer when Home content fits', (
    tester,
  ) async {
    final platform = _FakeLauncherPlatform()
      ..preferences = LauncherPreferences(
        favorites: [_apps[0].id],
        configured: true,
      );
    await _mount(tester, platform);
    final homeScrollable = find.descendant(
      of: find.byKey(_homeContent),
      matching: find.byType(Scrollable),
    );
    expect(
      tester.state<ScrollableState>(homeScrollable).position.maxScrollExtent,
      0,
      reason:
          'This fixture must fit before testing the background drawer gesture.',
    );
    await tester.drag(find.byKey(_homeContent), const Offset(0, -220));
    await tester.pumpAndSettle();
    expect(find.byKey(_search), findsOneWidget);
    expect(platform.launched, isEmpty);
    expect(platform.savedPreferences, isEmpty);
    expect(tester.takeException(), isNull);
  });

  testWidgets(
    'an icon moves across all three pages without losing other pins',
    (tester) async {
      final platform = _FakeLauncherPlatform()
        ..preferences = LauncherPreferences(
          favorites: [_apps[0].id, _apps[1].id],
          secondPage: [_apps[2].id],
          thirdPage: [_apps[3].id],
          configured: true,
        );
      await _mount(tester, platform);
      await _dragAcrossPage(tester, _homeApp(0, _apps[0]), 1);
      _expectWorkspacePage(tester, 1);
      expect(platform.preferences.favorites, [_apps[1].id]);
      expect(
        platform.preferences.secondPage,
        containsAll([_apps[0].id, _apps[2].id]),
      );
      expect(platform.preferences.thirdPage, [_apps[3].id]);

      await _dragAcrossPage(tester, _homeApp(1, _apps[0]), 1);
      _expectWorkspacePage(tester, 2);
      expect(platform.preferences.favorites, [_apps[1].id]);
      expect(platform.preferences.secondPage, [_apps[2].id]);
      expect(
        platform.preferences.thirdPage,
        containsAll([_apps[0].id, _apps[3].id]),
      );
      expect(
        platform.preferences.thirdPage.where((id) => id == _apps[0].id),
        hasLength(1),
      );
      expect(platform.preferences.dock, isEmpty);
      expect(platform.savedPreferences, hasLength(2));

      await _remount(tester, platform);
      expect(_homeApp(0, _apps[1]).hitTestable(), findsOneWidget);
      expect(_homeApp(0, _apps[0]), findsNothing);
      await tester.tap(find.byTooltip('Home screen 3'));
      await tester.pumpAndSettle();
      expect(_homeApp(2, _apps[0]).hitTestable(), findsOneWidget);
      expect(_homeApp(2, _apps[3]).hitTestable(), findsOneWidget);
      expect(platform.launched, isEmpty);
      expect(tester.takeException(), isNull);
    },
  );

  for (final cancel in [false, true]) {
    testWidgets(
      'an icon drop ${cancel ? 'canceled' : 'outside Home'} keeps its layout',
      (tester) async {
        final platform = _FakeLauncherPlatform()
          ..preferences = LauncherPreferences(
            favorites: [_apps[0].id, _apps[1].id],
            secondPage: [_apps[2].id],
            thirdPage: [_apps[3].id],
            configured: true,
          );
        await _mount(tester, platform);
        final gesture = await tester.startGesture(
          tester.getCenter(_homeApp(0, _apps[0])),
        );
        await tester.pump(kLongPressTimeout + const Duration(milliseconds: 50));
        await gesture.moveTo(
          cancel
              ? tester.getCenter(find.byKey(_homePages))
              : tester.getCenter(find.byKey(_dockGestures)),
        );
        await tester.pump();
        if (cancel) {
          await gesture.cancel();
        } else {
          await gesture.up();
        }
        await tester.pumpAndSettle();
        expect(platform.preferences.favorites, [_apps[0].id, _apps[1].id]);
        expect(platform.preferences.secondPage, [_apps[2].id]);
        expect(platform.preferences.thirdPage, [_apps[3].id]);
        expect(platform.savedPreferences, isEmpty);
        expect(platform.launched, isEmpty);
        expect(_homeApp(0, _apps[0]).hitTestable(), findsOneWidget);
        expect(tester.takeException(), isNull);
      },
    );
  }

  testWidgets(
    'a hosted widget moves to other pages with its identity retained',
    (tester) async {
      final platform = _FakeLauncherPlatform();
      final widgets = _FakeLauncherWidgets([
        const PlacedLauncherWidget(
          id: 101,
          provider: 'com.example.widgets/.Clock',
          label: 'Test clock',
          minWidth: 120,
          minHeight: 80,
          available: false,
        ),
        const PlacedLauncherWidget(
          id: 102,
          provider: 'com.example.widgets/.Weather',
          label: 'Other widget',
          minWidth: 120,
          minHeight: 80,
          available: false,
        ),
      ]);
      await _mount(tester, platform, widgetPlatform: widgets);
      await tester.tap(find.byTooltip('Home screen 3'));
      await tester.pumpAndSettle();
      final clock = find.byKey(const ValueKey('home-widget-101'));
      await _dragAcrossPage(tester, clock, -1);
      _expectWorkspacePage(tester, 1);
      expect(widgets.placed.singleWhere((item) => item.id == 101).page, 1);
      expect(widgets.placed.singleWhere((item) => item.id == 102).page, 2);

      await _dragAcrossPage(tester, clock, -1);
      _expectWorkspacePage(tester, 0);
      expect(widgets.moves, [(101, 1), (101, 0)]);
      expect(widgets.placed.map((item) => item.id).toSet(), {101, 102});
      expect(widgets.placed.singleWhere((item) => item.id == 102).page, 2);
      await _remount(tester, platform, widgetPlatform: widgets);
      expect(clock.hitTestable(), findsOneWidget);
      expect(find.text('Test clock').hitTestable(), findsOneWidget);
      expect(
        widgets.placed.singleWhere((item) => item.id == 101).provider,
        'com.example.widgets/.Clock',
      );
      expect(platform.savedPreferences, isEmpty);
      expect(platform.launched, isEmpty);
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'centre drops create and populate a folder that survives remount',
    (tester) async {
      final platform = _FakeLauncherPlatform()
        ..preferences = LauncherPreferences(
          favorites: _apps.map((app) => app.id).toList(),
          configured: true,
        );
      await _mount(tester, platform);

      await _dropAt(
        tester,
        _homeApp(0, _apps[0]),
        tester.getCenter(_homeApp(0, _apps[1])),
      );
      final folder = platform.preferences.folders.single;
      expect(folder.apps, [_apps[1].id, _apps[0].id]);
      expect(platform.preferences.favorites, [
        folder.id,
        _apps[2].id,
        _apps[3].id,
      ]);
      final tile = find.byKey(ValueKey('home-folder-0-${folder.id}'));

      await _dropAt(tester, _homeApp(0, _apps[2]), tester.getCenter(tile));
      expect(platform.preferences.folders.single.apps, [
        _apps[1].id,
        _apps[0].id,
        _apps[2].id,
      ]);
      expect(platform.preferences.favorites, [folder.id, _apps[3].id]);

      await tester.tap(tile);
      await tester.pumpAndSettle();
      expect(find.text('Camera Tools').hitTestable(), findsOneWidget);
      await tester.tap(find.byTooltip('Rename folder'));
      await tester.pumpAndSettle();
      await tester.enterText(
        find.byKey(const ValueKey('folder-name')),
        'Daily',
      );
      await tester.tap(find.text('Save'));
      await tester.pumpAndSettle();

      await _remount(tester, platform);
      expect(find.text('Daily').hitTestable(), findsOneWidget);
      await tester.tap(tile);
      await tester.pumpAndSettle();
      await tester.tap(find.text('Calendar').hitTestable());
      await tester.pumpAndSettle();
      expect(platform.launched.single.id, _apps[1].id);

      await tester.longPress(tile);
      await tester.pumpAndSettle();
      await tester.tap(find.text('Ungroup folder'));
      await tester.pumpAndSettle();
      expect(platform.preferences.folders, isEmpty);
      expect(platform.preferences.favorites, [
        _apps[1].id,
        _apps[0].id,
        _apps[2].id,
        _apps[3].id,
      ]);
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'edge drops reorder and canceled grouping leaves shortcuts alone',
    (tester) async {
      final platform = _FakeLauncherPlatform()
        ..preferences = LauncherPreferences(
          favorites: [_apps[0].id, _apps[1].id, _apps[3].id],
          configured: true,
        );
      await _mount(tester, platform);

      final calendar = tester.getRect(_homeApp(0, _apps[1]));
      await _dropAt(
        tester,
        _homeApp(0, _apps[3]),
        Offset(calendar.left + 3, calendar.center.dy),
      );
      final order = [_apps[0].id, _apps[3].id, _apps[1].id];
      expect(platform.preferences.favorites, order);
      expect(platform.preferences.folders, isEmpty);

      await _dropAt(
        tester,
        _homeApp(0, _apps[0]),
        tester.getCenter(_homeApp(0, _apps[1])),
        cancel: true,
      );
      expect(platform.preferences.favorites, order);
      expect(platform.preferences.folders, isEmpty);
      expect(platform.savedPreferences, hasLength(1));
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets('large text keeps a full home and app search usable', (
    tester,
  ) async {
    final apps = List.generate(
      16,
      (index) => LauncherApp(
        id: 'com.example.app$index/.MainActivity',
        packageName: 'com.example.app$index',
        label: 'Favourite application ${index + 1}',
      ),
    );
    final platform = _FakeLauncherPlatform(apps: apps)
      ..preferences = LauncherPreferences(
        favorites: apps.map((app) => app.id).toList(),
        dock: apps.take(3).map((app) => app.id).toList(),
        configured: true,
      );
    tester.platformDispatcher.textScaleFactorTestValue = 1.5;
    addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
    await _mount(tester, platform);
    final initialDockButton = tester.getRect(find.byKey(_allApps));

    expect(
      MediaQuery.textScalerOf(tester.element(find.byKey(_allApps))).scale(12),
      18,
    );
    final homeScrollable = find.descendant(
      of: find.byKey(_homeContent),
      matching: find.byType(Scrollable),
    );
    expect(homeScrollable, findsOneWidget);
    await tester.scrollUntilVisible(
      find.text(apps.last.label),
      180,
      scrollable: homeScrollable,
    );
    await tester.pumpAndSettle();
    expect(tester.getRect(find.byKey(_allApps)), initialDockButton);
    expect(tester.takeException(), isNull);

    await tester.tap(find.byKey(_allApps));
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
    await tester.enterText(find.byKey(_search), 'application 16');
    tester.view.viewInsets = const FakeViewPadding(bottom: 280);
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);

    await tester.tap(find.text(apps.last.label));
    await tester.pumpAndSettle();
    expect(platform.launched.single.id, apps.last.id);
  });

  testWidgets(
    'home and drawer respect cutout fallback without double padding',
    (tester) async {
      final platform = _FakeLauncherPlatform();
      await _mount(tester, platform);

      void reportTopInset(double top) {
        tester.view.padding = FakeViewPadding(top: top, bottom: 24);
        tester.view.viewPadding = FakeViewPadding(top: top, bottom: 24);
      }

      reportTopInset(24);
      await _showWidgetsPage(tester);
      final fallbackHomeTop = tester.getTopLeft(find.byType(NxHomeWidgets)).dy;
      expect(fallbackHomeTop, greaterThanOrEqualTo(64));

      await tester.tap(find.byKey(_allApps));
      await tester.pumpAndSettle();
      final fallbackDrawerTop = tester.getTopLeft(find.byKey(_search)).dy;
      expect(fallbackDrawerTop, greaterThanOrEqualTo(64));

      platform.emit('homePressed');
      reportTopInset(90);
      await tester.pumpAndSettle();
      await _showWidgetsPage(tester);
      final realInsetHomeTop = tester.getTopLeft(find.byType(NxHomeWidgets)).dy;
      expect(realInsetHomeTop - fallbackHomeTop, closeTo(26, 0.01));

      await tester.tap(find.byKey(_allApps));
      await tester.pumpAndSettle();
      final realInsetDrawerTop = tester.getTopLeft(find.byKey(_search)).dy;
      expect(realInsetDrawerTop - fallbackDrawerTop, closeTo(26, 0.01));
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets('cute icons retain app actions across home, dock and drawer', (
    tester,
  ) async {
    const camera = LauncherApp(
      id: 'com.android.camera2/.CameraActivity',
      packageName: 'com.android.camera2',
      label: 'Camera',
    );
    const phone = LauncherApp(
      id: 'com.android.dialer/.MainActivity',
      packageName: 'com.android.dialer',
      label: 'Phone',
    );
    const browser = LauncherApp(
      id: 'org.chromium.webview_shell/.WebViewBrowserActivity',
      packageName: 'org.chromium.webview_shell',
      label: 'WebView Browser Tester',
    );
    const unknown = LauncherApp(
      id: 'dev.unlisted.quasar/.MainActivity',
      packageName: 'dev.unlisted.quasar',
      label: '星のノート とても長いアプリケーション名',
    );
    final platform =
        _FakeLauncherPlatform(apps: [camera, phone, browser, unknown])
          ..preferences = LauncherPreferences(
            favorites: [camera.id, unknown.id],
            dock: [phone.id],
            configured: true,
          );
    final semantics = tester.ensureSemantics();
    try {
      tester.platformDispatcher.textScaleFactorTestValue = 1.5;
      addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
      await _mount(tester, platform);

      Finder iconFor(LauncherApp app) => find.byWidgetPredicate(
        (widget) => widget is NxAppIcon && widget.app.id == app.id,
      );
      expect(iconFor(camera), findsOneWidget);
      expect(iconFor(phone), findsOneWidget);
      final cameraNode = tester.getSemantics(find.bySemanticsLabel('Camera'));
      expect(
        cameraNode.getSemanticsData().hasAction(SemanticsAction.tap),
        isTrue,
      );
      expect(
        cameraNode.getSemanticsData().hasAction(SemanticsAction.longPress),
        isTrue,
      );
      cameraNode.owner!.performAction(cameraNode.id, SemanticsAction.tap);
      await tester.pumpAndSettle();
      expect(platform.launched.single.id, camera.id);

      cameraNode.owner!.performAction(cameraNode.id, SemanticsAction.longPress);
      await tester.pumpAndSettle();
      expect(find.text('Remove from Home'), findsOneWidget);
      platform.emit('homePressed');
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(_allApps));
      await tester.pumpAndSettle();
      expect(iconFor(browser), findsOneWidget);
      await tester.enterText(find.byKey(_search), '星のノート');
      tester.view.viewInsets = const FakeViewPadding(bottom: 280);
      await tester.pumpAndSettle();
      expect(iconFor(unknown), findsOneWidget);
      expect(tester.takeException(), isNull);
      await tester.tap(find.text(unknown.label));
      await tester.pumpAndSettle();
      expect(platform.launched.last.id, unknown.id);
    } finally {
      semantics.dispose();
    }
  });

  testWidgets('NX cards move between screens and an emptied screen closes', (
    tester,
  ) async {
    final platform = _FakeLauncherPlatform();
    final clock = find.byKey(const ValueKey('nx-card-clock'));
    final wifi = find.byKey(const ValueKey('nx-card-wifi'));
    final battery = find.byKey(const ValueKey('nx-card-battery'));
    await _mount(tester, platform);
    await _showWidgetsPage(tester);

    await _dragAcrossPage(tester, clock, -1);
    _expectWorkspacePage(tester, 1);
    expect(clock, findsOneWidget);
    expect(platform.preferences.homeCards, [
      [],
      [NxHomeCard.clock],
      [NxHomeCard.wifi, NxHomeCard.battery],
    ]);

    // Screen 2 is left with nothing on it, so it closes like in Launcher3.
    await _dragAcrossPage(tester, clock, -1);
    _expectWorkspacePage(tester, 0);
    expect(platform.preferences.pageCount, 2);
    expect(platform.preferences.homeCards, [
      [NxHomeCard.clock],
      [NxHomeCard.wifi, NxHomeCard.battery],
    ]);
    expect(find.byTooltip('Home screen 3'), findsNothing);

    await _remount(tester, platform);
    _expectWorkspacePage(tester, 0);
    expect(clock, findsOneWidget);
    await tester.tap(find.byTooltip('Home screen 2'));
    await tester.pumpAndSettle();
    expect(wifi, findsOneWidget);
    expect(battery, findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('home cards open the installed Clock and Wi-Fi settings', (
    tester,
  ) async {
    const clock = LauncherApp(
      id: 'com.android.deskclock/.DeskClock',
      packageName: 'com.android.deskclock',
      label: 'Clock',
    );
    final platform = _FakeLauncherPlatform(apps: [clock]);
    await _mount(tester, platform);
    await _showWidgetsPage(tester);
    expect(find.byType(NxHomeWidgets), findsOneWidget);

    await tester.tap(find.byKey(const ValueKey('nx-clock-widget')));
    await tester.pumpAndSettle();
    expect(platform.launched.single.id, clock.id);
    expect(platform.wifiSettingsRequests, 0);

    await tester.tap(find.byKey(const ValueKey('nx-wifi-widget')));
    await tester.pumpAndSettle();
    expect(platform.wifiSettingsRequests, 1);
    expect(platform.launched, hasLength(1));
  });

  testWidgets(
    'home clock follows minute boundaries and realigns after resume',
    (tester) async {
      var now = DateTime(2026, 11, 16, 14, 30, 59, 750);
      final platform = _FakeLauncherPlatform();
      await _mount(tester, platform, now: () => now);
      await _showWidgetsPage(tester);
      expect(find.text('14:30'), findsOneWidget);

      now = DateTime(2026, 11, 16, 14, 31);
      await tester.pump(const Duration(milliseconds: 250));
      expect(find.text('14:31'), findsOneWidget);
      expect(find.text('14:30'), findsNothing);

      now = DateTime(2026, 11, 16, 16, 42, 13);
      platform.emit('resumed');
      await tester.pump();
      expect(find.text('16:42'), findsOneWidget);

      now = DateTime(2026, 11, 16, 16, 43);
      await tester.pump(const Duration(seconds: 47));
      expect(find.text('16:43'), findsOneWidget);
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets('launcher menus offer app info, uninstall and wallpaper', (
    tester,
  ) async {
    final platform = _FakeLauncherPlatform()
      ..preferences = LauncherPreferences(
        favorites: [_apps[0].id],
        dock: [_apps[3].id, '', '', _apps[1].id],
        configured: true,
      );
    await _mount(tester, platform, now: () => DateTime(2026, 11, 23, 9));

    expect(find.byKey(const ValueKey('home-glance')), findsOneWidget);
    expect(find.text('Mon, Nov 23'), findsOneWidget);
    expect(find.bySemanticsLabel('Calendar'), findsOneWidget);

    await tester.longPress(find.text('Camera'));
    await tester.pumpAndSettle();
    expect(find.text('Remove from Home'), findsOneWidget);
    await tester.tap(find.text('App info'));
    await tester.pumpAndSettle();
    expect(platform.appInfoRequests.single.id, _apps[0].id);

    await tester.longPress(find.text('Camera'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Uninstall'));
    await tester.pumpAndSettle();
    expect(platform.uninstallRequests.single.id, _apps[0].id);

    await tester.longPress(find.byKey(_homePages));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Wallpaper & style'));
    await tester.pumpAndSettle();
    expect(platform.wallpaperPickerRequests, 1);
    expect(platform.savedPreferences, isEmpty);
    expect(tester.takeException(), isNull);
  });

  testWidgets('the 4th dock slot can be filled from the app menu', (
    tester,
  ) async {
    final platform = _FakeLauncherPlatform()
      ..preferences = LauncherPreferences(
        dock: [_apps[3].id],
        configured: true,
      );
    await _mount(tester, platform);
    await tester.tap(find.byKey(_allApps));
    await tester.pumpAndSettle();
    await tester.longPress(find.text('Camera'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Add to dock'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('4'));
    await tester.pumpAndSettle();
    expect(platform.savedPreferences.last.dock, [
      _apps[3].id,
      '',
      '',
      _apps[0].id,
    ]);
  });

  testWidgets('app shortcuts appear in the long-press menu and open', (
    tester,
  ) async {
    final platform = _FakeLauncherPlatform()
      ..preferences = LauncherPreferences(
        favorites: [_apps[0].id],
        configured: true,
      )
      ..shortcutsByApp[_apps[0].id] = const [
        AppShortcut(id: 'selfie', label: 'Take a selfie'),
        AppShortcut(id: 'video', label: 'Record video'),
      ];
    await _mount(tester, platform);
    await tester.longPress(find.text('Camera'));
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey('app-shortcuts')), findsOneWidget);
    expect(find.text('Record video'), findsOneWidget);
    await tester.tap(find.text('Take a selfie'));
    await tester.pumpAndSettle();
    expect(platform.launchedShortcuts, ['${_apps[0].id}#selfie']);
    expect(find.text('Record video'), findsNothing);
  });

  testWidgets('an app dragged out of All apps lands on the home screen', (
    tester,
  ) async {
    final platform = _FakeLauncherPlatform()
      ..preferences = LauncherPreferences(
        favorites: [_apps[1].id],
        configured: true,
      );
    await _mount(tester, platform);
    await tester.tap(find.byKey(_allApps));
    await tester.pumpAndSettle();
    final start = tester.getCenter(find.text('Browser'));
    final gesture = await tester.startGesture(start);
    await tester.pump(kLongPressTimeout + const Duration(milliseconds: 50));
    for (var i = 1; i <= 6; i++) {
      await gesture.moveTo(start + Offset(0, 10.0 * i));
      await tester.pump(const Duration(milliseconds: 16));
    }
    expect(find.byKey(_search).hitTestable(), findsNothing);
    await gesture.moveTo(tester.getCenter(find.byKey(_homePages)));
    await tester.pump(const Duration(milliseconds: 16));
    await gesture.up();
    await tester.pumpAndSettle();

    expect(find.byKey(_search), findsNothing);
    expect(platform.savedPreferences.last.favorites, contains(_apps[3].id));
    expect(platform.savedPreferences.last.favorites, contains(_apps[1].id));
    expect(tester.takeException(), isNull);
  });

  for (final enabled in [true, false]) {
    testWidgets('a newly installed app is ${enabled ? '' : 'not '}placed', (
      tester,
    ) async {
      const notes = LauncherApp(
        id: 'com.example.notes/.NotesActivity',
        packageName: 'com.example.notes',
        label: 'Notes',
      );
      final apps = [..._apps];
      final platform = _FakeLauncherPlatform(apps: apps)
        ..preferences = LauncherPreferences(
          favorites: [_apps[1].id],
          addNewApps: enabled,
          configured: true,
        );
      await _mount(tester, platform);
      apps.add(notes);
      platform.emit('packageAdded:${notes.packageName}');
      await tester.pumpAndSettle();
      if (enabled) {
        expect(platform.savedPreferences.last.favorites, [
          _apps[1].id,
          notes.id,
        ]);
        expect(find.text('Notes').hitTestable(), findsOneWidget);
      } else {
        expect(platform.savedPreferences, isEmpty);
        expect(find.text('Notes').hitTestable(), findsNothing);
      }
    });
  }

  for (final target in ['drop-remove', 'drop-uninstall']) {
    testWidgets('dragging a home icon onto $target acts on it', (tester) async {
      final platform = _FakeLauncherPlatform()
        ..preferences = LauncherPreferences(
          favorites: [_apps[0].id, _apps[1].id],
          configured: true,
        );
      await _mount(tester, platform);
      final start = tester.getCenter(find.text('Camera'));
      final gesture = await tester.startGesture(start);
      await tester.pump(kLongPressTimeout + const Duration(milliseconds: 50));
      await gesture.moveTo(start + const Offset(0, -20));
      await tester.pump(const Duration(milliseconds: 16));
      final bar = find.byKey(ValueKey(target));
      expect(bar, findsOneWidget);
      await gesture.moveTo(tester.getCenter(bar));
      await tester.pump(const Duration(milliseconds: 16));
      await gesture.up();
      await tester.pumpAndSettle();

      expect(bar, findsNothing);
      if (target == 'drop-remove') {
        expect(platform.savedPreferences.last.favorites, [_apps[1].id]);
        expect(platform.uninstallRequests, isEmpty);
      } else {
        expect(platform.uninstallRequests.single.id, _apps[0].id);
        expect(platform.savedPreferences, isEmpty);
      }
      expect(tester.takeException(), isNull);
    });
  }

  testWidgets('notification dots follow the listener and open access', (
    tester,
  ) async {
    final platform = _FakeLauncherPlatform()
      ..preferences = LauncherPreferences(
        favorites: [_apps[0].id, _apps[1].id],
        configured: true,
      )
      ..notificationBadges = NotificationBadges(
        enabled: true,
        packages: {_apps[0].packageName},
      );
    await _mount(tester, platform);
    expect(find.byKey(ValueKey('badge-${_apps[0].id}')), findsOneWidget);
    expect(find.byKey(ValueKey('badge-${_apps[1].id}')), findsNothing);
    expect(find.bySemanticsLabel('Camera, has notifications'), findsOneWidget);

    platform.notificationBadges = const NotificationBadges(enabled: true);
    platform.emit('badgesChanged');
    await tester.pumpAndSettle();
    expect(find.byKey(ValueKey('badge-${_apps[0].id}')), findsNothing);

    await tester.longPress(find.byKey(_homePages));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('notification-dots')));
    await tester.pumpAndSettle();
    expect(platform.notificationAccessRequests, 1);
  });

  testWidgets('an icon dropped in an empty row above keeps the gap', (
    tester,
  ) async {
    final platform = _FakeLauncherPlatform()
      ..preferences = LauncherPreferences(
        favorites: [_apps[0].id, _apps[1].id],
        configured: true,
      );
    await _mount(tester, platform);
    final camera = _homeApp(0, _apps[0]);
    final start = tester.getCenter(camera);
    final rowHeight =
        tester.getCenter(_homeApp(0, _apps[0])).dy -
        tester.getTopLeft(_homeApp(0, _apps[0])).dy;
    final gesture = await tester.startGesture(start);
    await tester.pump(kLongPressTimeout + const Duration(milliseconds: 50));
    final target = start - Offset(0, rowHeight * 2 + 30);
    for (var i = 1; i <= 8; i++) {
      await gesture.moveTo(Offset.lerp(start, target, i / 8)!);
      await tester.pump(const Duration(milliseconds: 16));
    }
    await gesture.up();
    await tester.pumpAndSettle();

    final page = platform.savedPreferences.last.pages.first;
    expect(page.first, _apps[0].id);
    expect(page.sublist(1, 4), [emptyCell, emptyCell, emptyCell]);
    expect(page.last, _apps[1].id);
    expect(page.indexOf(_apps[1].id) % 4, 1);
    expect(tester.getCenter(camera).dy, lessThan(start.dy));
    expect(tester.takeException(), isNull);
  });

  testWidgets('dragging past the last screen creates a new home screen', (
    tester,
  ) async {
    final platform = _FakeLauncherPlatform()
      ..preferences = LauncherPreferences(
        favorites: [_apps[0].id, _apps[1].id],
        configured: true,
      );
    await _mount(tester, platform);
    await tester.tap(find.byTooltip('Home screen 3'));
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('Home screen 1'));
    await tester.pumpAndSettle();
    final gesture = await tester.startGesture(
      tester.getCenter(_homeApp(0, _apps[0])),
    );
    await tester.pump(kLongPressTimeout + const Duration(milliseconds: 50));
    final viewport = tester.getRect(find.byKey(_homePages));
    for (var turn = 0; turn < 3; turn++) {
      await gesture.moveTo(Offset(viewport.right - 10, viewport.center.dy));
      await tester.pump(const Duration(milliseconds: 450));
      await gesture.moveTo(Offset(viewport.right - 60, viewport.center.dy));
      await tester.pump(const Duration(milliseconds: 300));
    }
    expect(find.byTooltip('Home screen 4'), findsOneWidget);
    _expectWorkspacePage(tester, 3);
    await gesture.moveTo(viewport.center);
    await tester.pump(const Duration(milliseconds: 100));
    await gesture.up();
    await tester.pumpAndSettle();

    final saved = platform.savedPreferences.last;
    expect(saved.pageCount, 3);
    // Screen 2 was empty and closed; the icon stays in the cell it was
    // dropped in on the new screen.
    expect(saved.pages.last.where((id) => id != emptyCell), [_apps[0].id]);
    expect(saved.favorites, [_apps[1].id]);
    _expectWorkspacePage(tester, 2);
    expect(find.byTooltip('Home screen 4'), findsNothing);
    expect(tester.takeException(), isNull);
  });

  List<LauncherApp> manyApps(int count) => List.generate(
    count,
    (index) => LauncherApp(
      id: 'com.example.app$index/.MainActivity',
      packageName: 'com.example.app$index',
      label: 'App $index',
    ),
  );

  testWidgets('icons that no longer fit move to the next screen', (
    tester,
  ) async {
    final apps = manyApps(20);
    final platform = _FakeLauncherPlatform(apps: apps)
      ..preferences = LauncherPreferences(
        favorites: apps.map((app) => app.id).toList(),
        homeCards: const [NxHomeCard.values, [], []],
        configured: true,
      );
    await _mount(tester, platform);
    await tester.pumpAndSettle();

    final saved = platform.savedPreferences.last;
    final first = saved.pages.first.where((id) => id != emptyCell).toList();
    expect(first.length, lessThan(20));
    expect(first, apps.take(first.length).map((a) => a.id).toList());
    final everywhere = [
      for (final page in saved.pages)
        for (final id in page)
          if (id != emptyCell) id,
    ];
    expect(everywhere.toSet(), apps.map((a) => a.id).toSet());
    expect(everywhere.length, apps.length);
    // The first screen no longer scrolls.
    final scrollable = tester.state<ScrollableState>(
      find
          .descendant(
            of: find.byKey(_homeContent),
            matching: find.byType(Scrollable),
          )
          .first,
    );
    expect(scrollable.position.maxScrollExtent, lessThan(1));
    expect(tester.takeException(), isNull);
  });

  testWidgets('Add to Home opens a new screen when the others are full', (
    tester,
  ) async {
    final apps = manyApps(80);
    final platform = _FakeLauncherPlatform(apps: apps);
    await _mount(tester, platform);
    // Fill every screen through the app menu until a new one appears.
    var added = 0;
    for (final app in apps) {
      await tester.tap(find.byKey(_allApps));
      await tester.pumpAndSettle();
      await tester.enterText(find.byKey(_search), app.label);
      await tester.pumpAndSettle();
      await tester.longPress(find.text(app.label).last);
      await tester.pumpAndSettle();
      await tester.tap(find.text('Add to Home'));
      await tester.pumpAndSettle();
      platform.emit('homePressed');
      ScaffoldMessenger.of(
        tester.element(find.byType(Scaffold).first),
      ).removeCurrentSnackBar();
      await tester.pumpAndSettle();
      added++;
      if (platform.preferences.pageCount > 3) break;
    }
    final prefs = platform.preferences;
    expect(prefs.pageCount, 4);
    expect(prefs.pages.last.where((id) => id != emptyCell), [
      apps[added - 1].id,
    ]);
    expect(tester.takeException(), isNull);
  });

  testWidgets('a hosted widget can be made taller from its menu', (
    tester,
  ) async {
    final platform = _FakeLauncherPlatform();
    final widgets = _FakeLauncherWidgets([
      const PlacedLauncherWidget(
        id: 101,
        provider: 'com.example.widgets/.Clock',
        label: 'Test clock',
        minWidth: 120,
        minHeight: 80,
      ),
    ]);
    await _mount(tester, platform, widgetPlatform: widgets);
    await tester.tap(find.byTooltip('Home screen 3'));
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('Manage Test clock widget'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Resize widget'));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('widget-size-Tall')));
    await tester.pumpAndSettle();
    expect(widgets.resizes, [(101, 120)]);
    expect(widgets.placed.single.displayHeight, 120);
    expect(tester.takeException(), isNull);
  });

  testWidgets('a home layout backup restores screens, dock and folders', (
    tester,
  ) async {
    final platform = _FakeLauncherPlatform()
      ..preferences = LauncherPreferences(
        favorites: [_apps[0].id],
        secondPage: [_apps[1].id],
        dock: [_apps[3].id],
        configured: true,
      );
    await _mount(tester, platform);
    await tester.longPress(find.byKey(_homePages));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('backup-layout')));
    await tester.pumpAndSettle();
    final backup = platform.exportedLayout!;
    expect(backup, contains('"nxHomeLayout": 1'));

    // Change the layout, then restore the backup.
    platform.preferences = LauncherPreferences(
      favorites: [_apps[2].id],
      configured: true,
    );
    await _remount(tester, platform);
    platform.layoutToImport = backup;
    await tester.longPress(find.byKey(_homePages));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('restore-layout')));
    await tester.pumpAndSettle();
    final restored = platform.savedPreferences.last;
    expect(restored.favorites, [_apps[0].id]);
    expect(restored.secondPage, [_apps[1].id]);
    expect(restored.dock, [_apps[3].id]);

    platform.layoutToImport = '{"hello": 1}';
    await tester.longPress(find.byKey(_homePages));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('restore-layout')));
    for (var i = 0; i < 20; i++) {
      await tester.pump(const Duration(milliseconds: 100));
    }
    expect(find.text("That file isn't an NX Home layout."), findsOneWidget);
    expect(platform.savedPreferences.last.favorites, [_apps[0].id]);
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
  });

  testWidgets('NX Home follows a Myanmar app language', (tester) async {
    tester.platformDispatcher.localesTestValue = const [Locale('my')];
    addTearDown(tester.platformDispatcher.clearLocalesTestValue);
    final platform = _FakeLauncherPlatform()
      ..preferences = LauncherPreferences(
        favorites: [_apps[0].id],
        configured: true,
      );
    await _mount(tester, platform, now: () => DateTime(2026, 11, 23, 9));

    expect(find.text('အက်ပ်များ ရှာရန်'), findsOneWidget);
    expect(find.text('တနင်္လာ၊ နိုဝင်ဘာ ၂၃'), findsOneWidget);
    expect(find.byTooltip('ပင်မစခရင် ၁'), findsOneWidget);

    await tester.longPress(find.text('Camera'));
    await tester.pumpAndSettle();
    expect(find.text('ပင်မစခရင်မှ ဖယ်ရန်'), findsOneWidget);
    expect(find.text('အက်ပ် အချက်အလက်'), findsOneWidget);
    await tester.tapAt(const Offset(10, 10));
    await tester.pumpAndSettle();

    await tester.longPress(find.byKey(_homePages));
    await tester.pumpAndSettle();
    expect(find.text('ဘာသာစကား'), findsOneWidget);
    await tester.tap(find.byKey(const ValueKey('language')));
    await tester.pumpAndSettle();
    expect(platform.languageSettingsRequests, 1);
    expect(tester.takeException(), isNull);
  });

  test('Myanmar digits and dates', () {
    const my = NxStrings(true);
    const en = NxStrings(false);
    expect(my.n('100%'), '၁၀၀%');
    expect(my.time(DateTime(2026, 1, 1, 22, 9)), '၂၂:၀၉');
    expect(en.shortDate(DateTime(2026, 11, 23)), 'Mon, Nov 23');
    expect(my.dayMonth(DateTime(2026, 11, 23)), 'နိုဝင်ဘာ ၂၃');
  });
}

void _expectWorkspacePage(WidgetTester tester, int index) {
  final indicator = find.byKey(ValueKey('workspace-page-indicator-$index'));
  expect(tester.widget<Semantics>(indicator).properties.selected, isTrue);
}

Future<void> _showWidgetsPage(WidgetTester tester) async {
  await tester.tap(find.byTooltip('Home screen 3'));
  await tester.pumpAndSettle();
  _expectWorkspacePage(tester, 2);
}

Future<void> _mount(
  WidgetTester tester,
  _FakeLauncherPlatform platform, {
  DateTime Function()? now,
  LauncherWidgets? widgetPlatform,
}) async {
  tester.view.devicePixelRatio = 1;
  tester.view.physicalSize = const Size(360, 779);
  tester.view.padding = const FakeViewPadding(top: 28, bottom: 24);
  tester.view.viewPadding = const FakeViewPadding(top: 28, bottom: 24);
  addTearDown(() async {
    await tester.pumpWidget(const SizedBox.shrink());
    tester.view.resetPhysicalSize();
    tester.view.resetDevicePixelRatio();
    tester.view.resetPadding();
    tester.view.resetViewPadding();
    tester.view.resetViewInsets();
  });
  await _pumpApp(tester, platform, now: now, widgetPlatform: widgetPlatform);
}

Future<void> _remount(
  WidgetTester tester,
  _FakeLauncherPlatform platform, {
  LauncherWidgets? widgetPlatform,
}) async {
  await tester.pumpWidget(const SizedBox.shrink());
  await tester.pump();
  await _pumpApp(tester, platform, widgetPlatform: widgetPlatform);
}

Future<void> _pumpApp(
  WidgetTester tester,
  _FakeLauncherPlatform platform, {
  DateTime Function()? now,
  LauncherWidgets? widgetPlatform,
}) async {
  await tester.pumpWidget(
    NxHomeApp(
      platform: platform,
      widgetPlatform: widgetPlatform,
      now: now ?? () => DateTime(2026, 11, 16, 14, 30),
    ),
  );
  await tester.pumpAndSettle();
}

class _FakeLauncherPlatform implements LauncherPlatform {
  _FakeLauncherPlatform({this.apps = _apps});

  final List<LauncherApp> apps;
  LauncherPreferences preferences = const LauncherPreferences(configured: true);
  String iconPack = 'nx';
  final savedPreferences = <LauncherPreferences>[];
  final launched = <LauncherApp>[];
  int wifiSettingsRequests = 0;
  void Function(String)? _eventHandler;
  bool get hasEventHandler => _eventHandler != null;

  static LauncherPreferences _snapshot(LauncherPreferences value) =>
      LauncherPreferences(
        pages: [for (final page in value.pages) List.of(page)],
        folders: value.folders
            .map((folder) => LauncherFolder.fromMap(folder.toMap()))
            .toList(),
        dock: List.of(value.dock),
        homeCards: [for (final page in value.homeCards) List.of(page)],
        homeColumns: value.homeColumns,
        addNewApps: value.addNewApps,
        configured: value.configured,
      );

  void emit(String event) => _eventHandler?.call(event);

  @override
  Future<List<LauncherApp>> loadApps() async => List.of(apps);

  @override
  Future<LauncherPreferences> loadPreferences() async => _snapshot(preferences);

  @override
  Future<void> savePreferences(LauncherPreferences value) async {
    preferences = _snapshot(value);
    savedPreferences.add(_snapshot(value));
  }

  @override
  Future<DeviceStatus> status() async => DeviceStatus(
    battery: 100,
    wifi: true,
    isDefaultHome: true,
    iconPack: iconPack,
  );

  @override
  Future<Map<String, Uint8List>> packIcons() async => const {};

  @override
  Future<void> launch(LauncherApp app, {bool zoomed = false}) async =>
      launched.add(app);

  @override
  void setEventHandler(void Function(String event)? handler) =>
      _eventHandler = handler;

  @override
  Future<void> openSettings() async {}
  int doubleTaps = 0;
  @override
  Future<void> doubleTapHome() async => doubleTaps++;

  @override
  Future<void> openWifiSettings() async => wifiSettingsRequests++;

  @override
  Future<void> requestHomeRole() async {}

  @override
  Future<void> openHomeSettings() async {}

  @override
  Future<void> applyCuteLockWallpaper() async {}

  final appInfoRequests = <LauncherApp>[];
  final uninstallRequests = <LauncherApp>[];
  var wallpaperPickerRequests = 0;

  @override
  Future<void> openAppInfo(LauncherApp app) async => appInfoRequests.add(app);

  @override
  Future<void> uninstall(LauncherApp app) async => uninstallRequests.add(app);

  @override
  Future<void> openWallpaperPicker() async => wallpaperPickerRequests++;

  var languageSettingsRequests = 0;

  @override
  Future<void> openLanguageSettings() async => languageSettingsRequests++;

  final shortcutsByApp = <String, List<AppShortcut>>{};
  final launchedShortcuts = <String>[];

  @override
  Future<List<AppShortcut>> shortcuts(LauncherApp app) async =>
      shortcutsByApp[app.id] ?? const [];

  @override
  Future<void> launchShortcut(LauncherApp app, AppShortcut shortcut) async =>
      launchedShortcuts.add('${app.id}#${shortcut.id}');

  NotificationBadges notificationBadges = const NotificationBadges();
  var notificationAccessRequests = 0;

  @override
  Future<NotificationBadges> badges() async => notificationBadges;

  @override
  Future<void> openNotificationAccess() async => notificationAccessRequests++;

  String? exportedLayout;
  String? layoutToImport;

  @override
  Future<bool> exportLayout(String json) async {
    exportedLayout = json;
    return true;
  }

  @override
  Future<String?> importLayout() async => layoutToImport;
}

Finder _homeApp(int page, LauncherApp app) =>
    find.byKey(ValueKey('home-app-$page-${app.id}'));

Future<void> _dropAt(
  WidgetTester tester,
  Finder source,
  Offset target, {
  bool cancel = false,
}) async {
  final gesture = await tester.startGesture(tester.getCenter(source));
  await tester.pump(kLongPressTimeout + const Duration(milliseconds: 50));
  await gesture.moveTo(target);
  await tester.pump();
  if (cancel) {
    await gesture.cancel();
  } else {
    await gesture.up();
  }
  await tester.pumpAndSettle();
}

Future<void> _dragAcrossPage(
  WidgetTester tester,
  Finder source,
  int direction,
) async {
  final viewport = tester.getRect(find.byKey(_homePages));
  final gesture = await tester.startGesture(tester.getCenter(source));
  await tester.pump(kLongPressTimeout + const Duration(milliseconds: 50));
  await gesture.moveTo(
    Offset(
      direction > 0 ? viewport.right - 10 : viewport.left + 10,
      viewport.center.dy,
    ),
  );
  await tester.pump(const Duration(milliseconds: 450));
  await gesture.moveTo(viewport.center);
  await tester.pump(const Duration(milliseconds: 300));
  await gesture.up();
  await tester.pumpAndSettle();
}

class _FakeLauncherWidgets extends LauncherWidgets {
  _FakeLauncherWidgets(List<PlacedLauncherWidget> values)
    : placed = List.of(values);

  final List<PlacedLauncherWidget> placed;
  final moves = <(int, int)>[];

  @override
  Stream<void> get changes => const Stream<void>.empty();

  @override
  Future<List<PlacedLauncherWidget>> load() async => List.of(placed);

  final resizes = <(int, int)>[];

  @override
  Future<void> resize(int id, int height) async {
    resizes.add((id, height));
    final index = placed.indexWhere((item) => item.id == id);
    final old = placed[index];
    placed[index] = PlacedLauncherWidget(
      id: old.id,
      provider: old.provider,
      label: old.label,
      minWidth: old.minWidth,
      minHeight: old.minHeight,
      canConfigure: old.canConfigure,
      available: old.available,
      page: old.page,
      height: height,
    );
  }

  @override
  Future<void> move(int id, int page, {int? beforeId}) async {
    if (beforeId == id) return;
    final original = placed.singleWhere((item) => item.id == id);
    placed.removeWhere((item) => item.id == id);
    final moved = PlacedLauncherWidget(
      id: original.id,
      provider: original.provider,
      label: original.label,
      minWidth: original.minWidth,
      minHeight: original.minHeight,
      canConfigure: original.canConfigure,
      available: original.available,
      page: page,
    );
    final index = placed.indexWhere((item) => item.id == beforeId);
    placed.insert(index < 0 ? placed.length : index, moved);
    moves.add((id, page));
  }
}
