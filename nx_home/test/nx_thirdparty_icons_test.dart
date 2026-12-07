import 'dart:ui' as ui;

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:nx_home/launcher_platform.dart';
import 'package:nx_home/nx_icons.dart';
import 'package:nx_home/nx_thirdparty_icons.dart';

const _packs = ['nx', 'mowmow', 'naruto', 'erosensi', 'rouge', 'panda', 'mandalay', 'bagan', 'luffy', 'cypher'];

LauncherApp _app(String packageName) =>
    LauncherApp(id: '$packageName/.Main', packageName: packageName, label: 'App');

/// RGBA pixels of [painter] at 48 x 48.
Future<Uint8List> _pixels(CustomPainter painter) async {
  final recorder = ui.PictureRecorder();
  painter.paint(Canvas(recorder), const Size.square(48));
  final image = await recorder.endRecording().toImage(48, 48);
  final data = await image.toByteData();
  return data!.buffer.asUint8List();
}

void main() {
  test('inventory packages map to their kinds, and the substring rules no longer catch them', () {
    expect(nxThirdPartyKind('com.facebook.katana'), 'facebook');
    expect(nxThirdPartyKind('COM.VIBER.VOIP'), 'viber');
    expect(nxThirdPartyKind('com.shopee.mm'), 'shopee');
    expect(nxThirdPartyKind('th.co.truemoney.wallet'), 'truemoney');
    expect(nxThirdPartyKind('dev.unlisted.app'), isNull);
    // "...android.phone.kbz..." used to be drawn as the Phone app.
    const kbz = 'com.ofss.fcdb.mobile.android.phone.kbz.launcher';
    expect(nxThirdPartyKind(kbz), 'kbz_mbanking');
    expect(nxIconForApp(_app(kbz)).kind, NxIconKind.generic);
    expect(nxIconForApp(_app('com.android.dialer')).kind, NxIconKind.phone);
  });

  testWidgets('NxAppIcon hands a third-party app its own kind in every pack', (tester) async {
    addTearDown(() => nxIconPack.value = 'nx');
    await tester.pumpWidget(Directionality(
      textDirection: TextDirection.ltr,
      child: NxAppIcon(app: _app('com.kbzbank.kpaycustomer')),
    ));
    for (final pack in _packs) {
      nxIconPack.value = pack;
      await tester.pump();
      final painter = tester.widget<CustomPaint>(find.byType(CustomPaint)).painter! as NxIconPainter;
      expect(painter.kindOverride, 'kbzpay');
      expect(painter.pack, pack);
    }
    expect(tester.takeException(), isNull);
  });

  test('every pack draws every third-party kind, each unlike the others and unlike the generic tiles', () async {
    final kinds = {...nxThirdPartyKinds.values, 'shopee'}.toList()..sort();
    for (final pack in _packs) {
      final seen = <String, String>{};
      Future<void> add(String name, CustomPainter painter) async {
        final key = _key(await _pixels(painter));
        expect(seen[key], isNull, reason: '$pack: $name looks the same as ${seen[key]}');
        seen[key] = name;
      }

      // The generic tiles are not checked against each other (Cypher's generic_0 and generic_4 already match).
      for (var variant = 0; variant < 6; variant++) {
        final painter = NxIconPainter(NxIconSpec(NxIconKind.generic, variant: variant), pack: pack);
        seen.putIfAbsent(_key(await _pixels(painter)), () => 'generic_$variant');
      }
      for (final kind in kinds) {
        expect(paintThirdPartyIcon(Canvas(ui.PictureRecorder()), pack, kind), isTrue, reason: '$pack/$kind');
        await add(kind, NxIconPainter(const NxIconSpec(NxIconKind.generic), pack: pack, kindOverride: kind));
      }
    }
  });
}

String _key(Uint8List pixels) => String.fromCharCodes(pixels);
