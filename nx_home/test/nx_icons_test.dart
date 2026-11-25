import 'dart:typed_data';
import 'dart:ui';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:nx_home/launcher_platform.dart';
import 'package:nx_home/nx_icons.dart';

const _installedApps = <(String, String, NxIconKind)>[
  ('com.android.calendar', 'Calendar', NxIconKind.calendar),
  ('com.android.camera2', 'Camera', NxIconKind.camera),
  ('com.android.deskclock', 'Clock', NxIconKind.clock),
  ('com.android.contacts', 'Contacts', NxIconKind.contacts),
  ('com.android.documentsui', 'Files', NxIconKind.files),
  ('com.android.gallery3d', 'Gallery', NxIconKind.gallery),
  ('com.android.messaging', 'Messaging', NxIconKind.messaging),
  ('com.android.dialer', 'Phone', NxIconKind.phone),
  ('com.android.quicksearchbox', 'Search', NxIconKind.search),
  ('com.android.settings', 'Settings', NxIconKind.settings),
  ('org.chromium.webview_shell', 'WebView Browser Tester', NxIconKind.browser),
  ('com.android.calculator2', 'Calculator', NxIconKind.calculator),
  ('com.android.soundrecorder', 'Sound Recorder', NxIconKind.recorder),
  ('com.wtwd.compass', 'Compass', NxIconKind.compass),
  ('com.duokan.phone.remotecontroller', 'Mi Remote', NxIconKind.remote),
  ('dev.nx1.themes', 'NX Themes', NxIconKind.themes),
];

const _specialtyOverlayKinds = {
  'com.android.inputmethod.latin': 'keyboard',
  'com.android.wallpaper': 'wallpaper',
  'com.android.wallpaper.livepicker': 'live_wallpaper',
  'com.android.stk': 'sim',
  'dev.nx1.home': 'mascot',
  'dev.nx1.quickstep': 'mascot_lavender',
};

LauncherApp _app(String packageName, String label) => LauncherApp(
  id: '$packageName/.LauncherActivity',
  packageName: packageName,
  label: label,
);

void main() {
  testWidgets('a .nxtheme pack icon replaces the painted icon; other kinds keep the pack painter', (tester) async {
    final platform = _PackPlatform({'phone': _png});
    const status = DeviceStatus(iconPack: 'nx', homeIcons: 'pack-sea', homeIconsStamp: 1);
    await nxSyncPackIcons(platform, status);
    await nxSyncPackIcons(platform, status); // same pack and stamp: no reload
    expect(platform.calls, 1);
    await tester.pumpWidget(Directionality(
      textDirection: TextDirection.ltr,
      child: Row(children: [
        NxAppIcon(app: _app('com.android.dialer', 'Phone')),
        NxAppIcon(app: _app('com.android.camera2', 'Camera')),
      ]),
    ));
    expect(find.byType(Image), findsOneWidget);
    expect(find.byType(CustomPaint), findsWidgets);

    // Re-imported pack (new stamp) reloads; no pack goes back to painting.
    await nxSyncPackIcons(platform, const DeviceStatus(homeIcons: 'pack-sea', homeIconsStamp: 2));
    expect(platform.calls, 2);
    await nxSyncPackIcons(platform, const DeviceStatus());
    await tester.pump();
    expect(find.byType(Image), findsNothing);
  });

  test(
    'the Mow Mow pack paints every kind and repaints when the pack changes',
    () {
      for (final kind in NxIconKind.values) {
        final recorder = PictureRecorder();
        NxIconPainter(
          NxIconSpec(kind),
          pack: 'mowmow',
        ).paint(Canvas(recorder), const Size.square(64));
        recorder.endRecording();
      }
      const spec = NxIconSpec(NxIconKind.phone);
      expect(
        const NxIconPainter(
          spec,
        ).shouldRepaint(const NxIconPainter(spec, pack: 'mowmow')),
        isTrue,
      );
    },
  );

  test('a remote-control app does not borrow the phone icon', () {
    final remote = nxIconForApp(
      _app('com.duokan.phone.remotecontroller', 'Mi Remote'),
    );
    expect(remote.kind, NxIconKind.remote);
    expect(
      nxIconForApp(_app('com.android.phone', 'Phone')).kind,
      NxIconKind.phone,
    );
  });

  test('the installed apps keep their recognisable package-specific icons', () {
    for (final (packageName, label, kind) in _installedApps) {
      expect(nxIconForApp(_app(packageName, label)).kind, kind, reason: label);
      expect(
        nxIconForApp(_app(packageName, 'Phone')).kind,
        kind,
        reason: '$packageName must not change icon when its label changes',
      );
    }
  });

  test(
    'unknown app looks stay stable across label and lookup-order changes',
    () {
      const packages = [
        'dev.unlisted.quasar',
        'dev.unlisted.nebula',
        'dev.unlisted.aurora',
      ];
      final initial = {
        for (final package in packages)
          package: nxIconForApp(_app(package, 'A new app')),
      };

      for (final package in packages.reversed) {
        expect(initial[package]!.kind, NxIconKind.generic);
        expect(nxIconForApp(_app(package, 'Phone')), initial[package]);
        expect(nxIconForApp(_app(package, 'Files')), initial[package]);
        expect(nxIconForApp(_app(package, 'အက်ပ်အသစ်')), initial[package]);
      }
    },
  );

  testWidgets('app icons switch packs at folder, menu, dock and home sizes', (
    tester,
  ) async {
    addTearDown(() => nxIconPack.value = 'nx');
    final apps = [
      for (final (packageName, label, _) in _installedApps)
        _app(packageName, label),
      for (final package in _specialtyOverlayKinds.keys) _app(package, 'App'),
      for (var i = 0; i < 8; i++) _app('dev.unlisted.test$i', 'A new app'),
    ];
    const sizes = [16.0, 32.0, 40.0, 42.0, 48.0];
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: Wrap(
            children: [
              for (final app in apps)
                for (final size in sizes)
                  NxAppIcon(
                    key: ValueKey('${app.packageName}-$size'),
                    app: app,
                    size: size,
                  ),
            ],
          ),
        ),
      ),
    );
    await tester.pump();

    for (final pack in [
      'nx',
      'naruto',
      'erosensi',
      'rouge',
      'panda',
      'mandalay',
      'bagan',
      'luffy',
      'cypher',
      'mowmow',
    ]) {
      nxIconPack.value = pack;
      await tester.pump();
      final genericKinds = <String>{};
      for (final app in apps) {
        final spec = nxIconForApp(app);
        final kind =
            _specialtyOverlayKinds[app.packageName] ??
            (spec.kind == NxIconKind.generic
                ? 'generic_${spec.variant}'
                : spec.kind.name);
        if (kind.startsWith('generic_')) genericKinds.add(kind);
        for (final size in sizes) {
          final icon = find.byKey(ValueKey('${app.packageName}-$size'));
          expect(tester.getSize(icon), Size.square(size));
          final paint = tester.widget<CustomPaint>(
            find.descendant(of: icon, matching: find.byType(CustomPaint)),
          );
          final painter = paint.painter! as NxIconPainter;
          expect(painter.spec, spec);
          expect(painter.pack, pack);
          expect(painter.artworkKind, kind);
          expect(painter.mow, pack == 'mowmow');
        }
      }
      expect(genericKinds, hasLength(6));
      expect(tester.takeException(), isNull);
    }
  });
}

// A 1x1 PNG, standing in for a .nxtheme pack icon.
final _png = Uint8List.fromList(const [
  137, 80, 78, 71, 13, 10, 26, 10, 0, 0, 0, 13, 73, 72, 68, 82, 0, 0, 0, 1, 0, 0, 0, 1, 8, 6, 0, 0, 0, 31, 21, 196,
  137, 0, 0, 0, 13, 73, 68, 65, 84, 120, 156, 99, 248, 207, 192, 240, 31, 0, 5, 0, 1, 255, 137, 153, 61, 29, 0, 0,
  0, 0, 73, 69, 78, 68, 174, 66, 96, 130,
]);


class _PackPlatform implements LauncherPlatform {
  _PackPlatform(this.icons);
  final Map<String, Uint8List> icons;
  int calls = 0;
  @override
  Future<Map<String, Uint8List>> packIcons() async {
    calls++;
    return icons;
  }

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

