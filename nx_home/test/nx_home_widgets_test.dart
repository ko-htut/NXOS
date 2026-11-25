import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:nx_home/launcher_platform.dart';
import 'package:nx_home/nx_home_widgets.dart';
import 'package:nx_home/nx_paper_note_clock.dart';

const _clock = ValueKey('nx-clock-widget');
const _wifi = ValueKey('nx-wifi-widget');
const _battery = ValueKey('nx-battery-widget');

void main() {
  for (final style in NxPaperClockStyle.values) {
    testWidgets(
      '${style.name} paper clock follows the theme and keeps its action',
      (tester) async {
        _configureView(tester, textScale: 1.5);
        final semantics = tester.ensureSemantics();
        var clockTaps = 0;
        final now = DateTime(2026, 11, 25, 18, 40);
        try {
          await _show(
            tester,
            now: now,
            status: DeviceStatus.fromMap({
              'themeId': style.name,
              'iconPack': 'nx',
            }),
            onClockTap: () => clockTaps++,
          );
          expect(
            tester
                .widget<NxPaperNoteClock>(find.byType(NxPaperNoteClock))
                .style,
            style,
          );
          expect(
            tester.getSemantics(find.byKey(_clock)).label,
            'Wednesday, 25 November, 18:40',
          );
          _expectTimeFits(tester, '18:40');
          await tester.tap(find.text('18:40'));
          expect(clockTaps, 1);

          await _show(
            tester,
            now: now.add(const Duration(minutes: 1)),
            status: DeviceStatus(themeId: 'nx', iconPack: style.name),
          );
          expect(find.byType(NxPaperNoteClock), findsNothing);
          expect(find.text('18:41'), findsOneWidget);
          expect(tester.takeException(), isNull);
        } finally {
          semantics.dispose();
        }
      },
    );
  }

  testWidgets('time, date and status update without treating unknown as zero', (
    tester,
  ) async {
    _configureView(tester);
    final semantics = tester.ensureSemantics();
    try {
      await _show(
        tester,
        now: DateTime(2026, 11, 30, 23, 59),
        status: const DeviceStatus(battery: 8, wifi: false),
      );
      expect(
        tester.getSemantics(find.byKey(_clock)).label,
        'Monday, 30 November, 23:59',
      );
      expect(tester.getSemantics(find.byKey(_wifi)).label, 'No Wi-Fi');
      expect(
        tester.getSemantics(find.byKey(_battery)).label,
        'Battery, 8 percent',
      );
      expect(find.text('8%'), findsOneWidget);

      await _show(
        tester,
        now: DateTime(2026, 12, 1),
        status: const DeviceStatus(battery: -1, wifi: true),
      );
      expect(
        tester.getSemantics(find.byKey(_clock)).label,
        'Tuesday, 1 December, 00:00',
      );
      expect(tester.getSemantics(find.byKey(_wifi)).label, 'Wi-Fi connected');
      expect(
        tester.getSemantics(find.byKey(_battery)).label,
        'Battery level unavailable',
      );
      expect(find.text('-1%'), findsNothing);
      expect(find.text('8%'), findsNothing);

      await _show(
        tester,
        now: DateTime(2026, 12, 1),
        status: const DeviceStatus(battery: 0, wifi: false),
      );
      expect(
        tester.getSemantics(find.byKey(_battery)).label,
        'Battery, 0 percent',
      );
      expect(find.text('0%'), findsOneWidget);
      expect(tester.takeException(), isNull);
    } finally {
      semantics.dispose();
    }
  });

  testWidgets('Clock and Wi-Fi expose separate accessible actions', (
    tester,
  ) async {
    _configureView(tester);
    final semantics = tester.ensureSemantics();
    var clockTaps = 0;
    var wifiTaps = 0;
    try {
      await _show(
        tester,
        now: DateTime(2026, 11, 16, 9, 7),
        status: const DeviceStatus(battery: 8, wifi: false),
        onClockTap: () => clockTaps++,
        onWifiTap: () => wifiTaps++,
      );
      final clockNode = tester.getSemantics(find.byKey(_clock));
      final wifiNode = tester.getSemantics(find.byKey(_wifi));
      final batteryNode = tester.getSemantics(find.byKey(_battery));
      expect(clockNode.getSemanticsData().flagsCollection.isButton, isTrue);
      expect(clockNode.getSemanticsData().hint, 'Open Clock');
      expect(wifiNode.getSemanticsData().flagsCollection.isButton, isTrue);
      expect(
        batteryNode.getSemanticsData().hasAction(SemanticsAction.tap),
        isFalse,
      );

      clockNode.owner!.performAction(clockNode.id, SemanticsAction.tap);
      await tester.pump();
      expect(clockTaps, 1);
      expect(wifiTaps, 0);

      wifiNode.owner!.performAction(wifiNode.id, SemanticsAction.tap);
      await tester.pump();
      expect(clockTaps, 1);
      expect(wifiTaps, 1);

      await _show(
        tester,
        now: DateTime(2026, 11, 16, 9, 7),
        status: const DeviceStatus(battery: 8, wifi: false),
      );
      final unavailableClock = tester.getSemantics(find.byKey(_clock));
      expect(
        unavailableClock.getSemanticsData().flagsCollection.isButton,
        isFalse,
      );
      expect(
        unavailableClock.getSemanticsData().hasAction(SemanticsAction.tap),
        isFalse,
      );
      expect(unavailableClock.label, 'Monday, 16 November, 09:07');
    } finally {
      semantics.dispose();
    }
  });

  for (final scale in [1.0, 1.5]) {
    testWidgets('compact cards remain readable and usable at ${scale}x text', (
      tester,
    ) async {
      _configureView(tester, textScale: scale);
      final semantics = tester.ensureSemantics();
      var wifiTaps = 0;
      try {
        await _show(
          tester,
          now: DateTime(2026, 9, 30, 23, 59),
          status: const DeviceStatus(battery: -1, wifi: false),
          onWifiTap: () => wifiTaps++,
          onClockTap: () {},
        );
        expect(
          MediaQuery.textScalerOf(tester.element(find.byKey(_clock))).scale(10),
          10 * scale,
        );
        expect(
          tester.getSemantics(find.byKey(_clock)).label,
          'Wednesday, 30 September, 23:59',
        );
        _expectTimeFits(tester, '23:59');
        await expectLater(tester, meetsGuideline(androidTapTargetGuideline));
        await tester.tap(find.byKey(_wifi));
        await tester.pump();
        expect(wifiTaps, 1);
        expect(tester.takeException(), isNull);
      } finally {
        semantics.dispose();
      }
    });
  }
}

void _expectTimeFits(WidgetTester tester, String time) {
  final paragraph = tester.renderObject<RenderParagraph>(find.text(time));
  final boxes = paragraph.getBoxesForSelection(
    TextSelection(baseOffset: 0, extentOffset: time.length),
  );
  expect(
    boxes.map((box) => box.top).toSet(),
    hasLength(1),
    reason: 'The complete time must stay on one line.',
  );
  expect(paragraph.didExceedMaxLines, isFalse);
  final card = tester.getRect(find.byKey(_clock));
  final textRight = paragraph.localToGlobal(Offset(paragraph.size.width, 0)).dx;
  for (final box in boxes) {
    final left = paragraph.localToGlobal(Offset(box.left, box.top)).dx;
    final right = paragraph.localToGlobal(Offset(box.right, box.bottom)).dx;
    expect(left, greaterThanOrEqualTo(card.left));
    expect(right, lessThanOrEqualTo(card.right));
    expect(
      right,
      lessThanOrEqualTo(textRight + 0.1),
      reason: 'The time must fit its text area rather than paint over the art.',
    );
  }
}

void _configureView(WidgetTester tester, {double textScale = 1}) {
  tester.view.devicePixelRatio = 1;
  tester.view.physicalSize = const Size(360, 779);
  tester.view.padding = const FakeViewPadding(top: 24, bottom: 24);
  tester.view.viewPadding = const FakeViewPadding(top: 24, bottom: 24);
  tester.platformDispatcher.textScaleFactorTestValue = textScale;
  addTearDown(() async {
    await tester.pumpWidget(const SizedBox.shrink());
    tester.view.resetPhysicalSize();
    tester.view.resetDevicePixelRatio();
    tester.view.resetPadding();
    tester.view.resetViewPadding();
    tester.platformDispatcher.clearTextScaleFactorTestValue();
  });
}

Future<void> _show(
  WidgetTester tester, {
  required DateTime now,
  required DeviceStatus status,
  VoidCallback? onClockTap,
  VoidCallback? onWifiTap,
}) async {
  await tester.pumpWidget(
    MaterialApp(
      home: Scaffold(
        body: SafeArea(
          minimum: const EdgeInsets.only(top: 64),
          child: SingleChildScrollView(
            padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 10),
            child: NxHomeWidgets(
              now: now,
              status: status,
              onClockTap: onClockTap,
              onWifiTap: onWifiTap ?? () {},
            ),
          ),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
}
