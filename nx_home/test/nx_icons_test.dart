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

LauncherApp _app(String packageName, String label) => LauncherApp(
  id: '$packageName/.LauncherActivity',
  packageName: packageName,
  label: label,
);

void main() {
  test('the Mow Mow pack paints every kind and repaints when the pack changes', () {
    for (final kind in NxIconKind.values) {
      final recorder = PictureRecorder();
      NxIconPainter(NxIconSpec(kind), mow: true)
          .paint(Canvas(recorder), const Size.square(64));
      recorder.endRecording();
    }
    const spec = NxIconSpec(NxIconKind.phone);
    expect(
      const NxIconPainter(spec).shouldRepaint(const NxIconPainter(spec, mow: true)),
      isTrue,
    );
  });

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

  testWidgets('all app icons paint at menu, dock and home sizes', (
    tester,
  ) async {
    final apps = [
      for (final (packageName, label, _) in _installedApps)
        _app(packageName, label),
      _app('dev.unlisted.quasar', 'A new app'),
    ];
    const sizes = [32.0, 40.0, 42.0, 48.0];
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

    for (final app in apps) {
      for (final size in sizes) {
        final icon = find.byKey(ValueKey('${app.packageName}-$size'));
        expect(tester.getSize(icon), Size.square(size));
        final paint = tester.widget<CustomPaint>(
          find.descendant(of: icon, matching: find.byType(CustomPaint)),
        );
        expect((paint.painter! as NxIconPainter).spec, nxIconForApp(app));
      }
    }
    expect(tester.takeException(), isNull);
  });
}
