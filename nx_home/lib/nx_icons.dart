import 'dart:math' as math;
import 'dart:ui' as ui;
import 'package:flutter/material.dart';
import 'launcher_platform.dart';
import 'nx_bagan_icons.dart';
import 'nx_cypher_icons.dart';
import 'nx_erosensi_icons.dart';
import 'nx_luffy_icons.dart';
import 'nx_mandalay_icons.dart';
import 'nx_mowmow_layout.dart';
import 'nx_naruto_icons.dart';
import 'nx_panda_icons.dart';
import 'nx_rouge_icons.dart';
import 'nx_thirdparty_icons.dart';

/// The active icon pack from NX Themes' state provider (DeviceStatus.iconPack).
final nxIconPack = ValueNotifier<String>('nx');

/// A .nxtheme pack's own icons by kind (empty: draw the library pack). Kinds a pack leaves out are drawn by [nxIconPack].
final nxPackIcons = ValueNotifier<Map<String, ImageProvider>>(const {});
String? _packIconsKey;

/// Loads the applied data pack's icons when the pack (or its import) changes.
Future<void> nxSyncPackIcons(
  LauncherPlatform platform,
  DeviceStatus status,
) async {
  final key = status.homeIcons == null
      ? null
      : '${status.homeIcons}@${status.homeIconsStamp}';
  if (key == _packIconsKey) return;
  _packIconsKey = key;
  if (key == null) {
    nxPackIcons.value = const {};
    return;
  }
  try {
    final bytes = await platform.packIcons();
    if (_packIconsKey != key) return;
    nxPackIcons.value = {
      for (final e in bytes.entries) e.key: MemoryImage(e.value),
    };
  } catch (_) {
    _packIconsKey = null; // try again on the next status
  }
}

enum NxIconKind {
  phone,
  messaging,
  camera,
  settings,
  files,
  gallery,
  clock,
  calendar,
  contacts,
  search,
  browser,
  calculator,
  recorder,
  compass,
  remote,
  themes,
  generic,
}

@immutable
class NxIconSpec {
  const NxIconSpec(this.kind, {this.variant = 0});
  final NxIconKind kind;
  final int variant;
  @override
  bool operator ==(Object other) =>
      other is NxIconSpec && other.kind == kind && other.variant == variant;
  @override
  int get hashCode => Object.hash(kind, variant);
}

NxIconSpec nxIconForApp(LauncherApp app) {
  final package = app.packageName.toLowerCase();
  // Third-party apps with their own NX art (nx_thirdparty_icons.dart) are drawn through NxAppIcon's override.
  // They are kept out of the substring rules below, so KBZ Mobile Banking ("...android.phone.kbz...") is not
  // taken for the Phone app (dock, clock widget).
  if (nxThirdPartyKind(package) != null)
    return const NxIconSpec(NxIconKind.generic);
  bool matches(String value) => package.contains(value);
  // Remote-control apps (Mi Remote: com.duokan.phone.remotecontroller) carry "phone" in their package
  // but are not phones, so they are matched first.
  if (matches('remotecontrol')) return const NxIconSpec(NxIconKind.remote);
  if (matches('calculator')) return const NxIconSpec(NxIconKind.calculator);
  if (matches('soundrecorder') || matches('recorder')) {
    return const NxIconSpec(NxIconKind.recorder);
  }
  if (matches('compass')) return const NxIconSpec(NxIconKind.compass);
  if (matches('dev.nx1.themes') || matches('themepicker')) {
    return const NxIconSpec(NxIconKind.themes);
  }
  if (matches('dialer') || matches('phone')) {
    return const NxIconSpec(NxIconKind.phone);
  }
  if (matches('messaging') || matches('messages') || matches('mms')) {
    return const NxIconSpec(NxIconKind.messaging);
  }
  if (matches('camera')) return const NxIconSpec(NxIconKind.camera);
  if (matches('settings')) return const NxIconSpec(NxIconKind.settings);
  if (matches('documentsui') || matches('filemanager')) {
    return const NxIconSpec(NxIconKind.files);
  }
  if (matches('gallery') || matches('photos')) {
    return const NxIconSpec(NxIconKind.gallery);
  }
  if (matches('deskclock') || matches('clock')) {
    return const NxIconSpec(NxIconKind.clock);
  }
  if (matches('calendar')) return const NxIconSpec(NxIconKind.calendar);
  if (matches('contacts')) return const NxIconSpec(NxIconKind.contacts);
  if (matches('browser') || matches('webview')) {
    return const NxIconSpec(NxIconKind.browser);
  }
  if (matches('search')) {
    return const NxIconSpec(NxIconKind.search);
  }
  // Package identity, rather than a translated label, keeps a new app's look stable.
  var hash = 2166136261;
  for (final value in package.codeUnits) {
    hash = ((hash ^ value) * 16777619) & 0xffffffff;
  }
  return NxIconSpec(NxIconKind.generic, variant: hash % 6);
}

// Match the Android overlays for specialty apps outside the standard launcher
// classifications. Keep these overrides specific to their package names.
const _overlayIconKinds = {
  'com.android.inputmethod.latin': 'keyboard',
  'com.android.wallpaper': 'wallpaper',
  'com.android.wallpaper.livepicker': 'live_wallpaper',
  'com.android.stk': 'sim',
  'dev.nx1.home': 'mascot',
  'dev.nx1.quickstep': 'mascot_lavender',
};

class NxAppIcon extends StatelessWidget {
  const NxAppIcon({super.key, required this.app, this.size = 48});
  final LauncherApp app;
  final double size;
  @override
  Widget build(BuildContext context) => ExcludeSemantics(
    child: RepaintBoundary(
      child: ValueListenableBuilder<Map<String, ImageProvider>>(
        valueListenable: nxPackIcons,
        builder: (context, packIcons, _) {
          final spec = nxIconForApp(app);
          final override =
              _overlayIconKinds[app.packageName.toLowerCase()] ??
              nxThirdPartyKind(app.packageName);
          final image = packIcons[override ?? spec.kind.name];
          if (image != null) {
            return Image(
              image: image,
              width: size,
              height: size,
              filterQuality: FilterQuality.medium,
              gaplessPlayback: true,
            );
          }
          return ValueListenableBuilder<String>(
            valueListenable: nxIconPack,
            builder: (context, pack, _) => CustomPaint(
              size: Size.square(size),
              painter: NxIconPainter(
                spec,
                pack: pack,
                kindOverride: override,
                pixelRatio: MediaQuery.devicePixelRatioOf(context),
              ),
            ),
          );
        },
      ),
    ),
  );
}

/// Icon art rendered once to a bitmap at its on-screen pixel size, keyed by pack, art, size and pixel
/// ratio. Drawing a bitmap is one textured quad; the vector art is dozens of filled and stroked paths that
/// the GPU renderer would otherwise tessellate again on every frame Home or All apps is drawn.
final _iconRasters = <String, ui.Image>{};
String? _iconRasterPack;

/// An unframed, static vector family on a 64-unit canvas. No bitmap masks or blur.
class NxIconPainter extends CustomPainter {
  /// With [pixelRatio], the art is painted from a cached bitmap made at that ratio (see [_iconRasters]);
  /// without it, the vector art is painted directly.
  const NxIconPainter(
    this.spec, {
    this.pack = 'nx',
    this.kindOverride,
    this.pixelRatio,
  }) : quiet = false;

  /// An NX object drawn for the Mow Mow pack: her palette, her face instead of the NX face, no sparkles.
  const NxIconPainter._object(this.spec)
    : pack = 'mowmow',
      kindOverride = null,
      pixelRatio = null,
      quiet = true;
  final NxIconSpec spec;
  final String pack;
  final String? kindOverride;
  final double? pixelRatio;
  final bool quiet;

  /// Mow Mow icon pack (work/nx-home-icons/mowmow.py): every NX object becomes a little Mow Mow.
  bool get mow => pack == 'mowmow';

  String get artworkKind =>
      kindOverride ??
      (spec.kind == NxIconKind.generic
          ? 'generic_${spec.variant}'
          : spec.kind.name);

  static const cocoa = Color(0xFF5B3A2C);
  static const fur = Color(0xFFF6C69B);
  static const mowPink = Color(0xFFF3AFBF);
  static const nose = Color(0xFFE8808F);
  static const _mowMap = <int, int>{
    0xFF35594D: 0xFF5B3A2C,
    0xFFB9E4CF: 0xFFF6C69B,
    0xFFD9D1F1: 0xFFE3D3F2,
    0xFFF6D2B8: 0xFFFBE0C3,
    0xFFF1CAD8: 0xFFF3AFBF,
    0xFFC6E1EF: 0xFFCFE6F4,
    0xFFF5E6AD: 0xFFF9E3A4,
    0xFFFFFCF1: 0xFFFFF6EA,
    0xFF80B6A4: 0xFFDE9459,
    0xFF85BEA6: 0xFFDE9459,
    0xFFABD0DE: 0xFFB7D7EA,
    0xFF79ADAF: 0xFFC7A27E,
    0xFFCAD6CC: 0xFFE6CDB5,
  };

  Color _m(Color c) => mow ? Color(_mowMap[c.toARGB32()] ?? c.toARGB32()) : c;
  static const ink = Color(0xFF35594D);
  static const mint = Color(0xFFB9E4CF);
  static const lavender = Color(0xFFD9D1F1);
  static const peach = Color(0xFFF6D2B8);
  static const pink = Color(0xFFF1CAD8);
  static const sky = Color(0xFFC6E1EF);
  static const butter = Color(0xFFF5E6AD);
  static const cream = Color(0xFFFFFCF1);

  Paint _fill(Color color) => Paint()..color = _m(color);
  Paint _stroke([Color color = ink, double width = 2.1]) => Paint()
    ..color = _m(color)
    ..style = PaintingStyle.stroke
    ..strokeWidth = width
    ..strokeCap = StrokeCap.round
    ..strokeJoin = StrokeJoin.round;

  void _path(Canvas c, Path path, Color color, {bool outline = true}) {
    c.drawPath(path, _fill(color));
    if (outline) c.drawPath(path, _stroke());
  }

  void _round(
    Canvas c,
    Rect rect,
    double radius,
    Color color, {
    bool outline = true,
  }) {
    final shape = RRect.fromRectAndRadius(rect, Radius.circular(radius));
    c.drawRRect(shape, _fill(color));
    if (outline) c.drawRRect(shape, _stroke());
  }

  void _circle(
    Canvas c,
    Offset center,
    double radius,
    Color color, {
    bool outline = true,
  }) {
    c.drawCircle(center, radius, _fill(color));
    if (outline) c.drawCircle(center, radius, _stroke());
  }

  void _face(Canvas c, double x, double y, {double gap = 4.2}) {
    if (quiet) {
      _catFace(c, x, y, gap);
      return;
    }
    c.drawCircle(Offset(x - gap, y), 1.45, _fill(ink));
    c.drawCircle(Offset(x + gap, y), 1.45, _fill(ink));
    c.drawCircle(Offset(x - gap - 3.4, y + 3), 2, _fill(pink));
    c.drawCircle(Offset(x + gap + 3.4, y + 3), 2, _fill(pink));
    c.drawPath(
      Path()
        ..moveTo(x - 2.4, y + 3)
        ..quadraticBezierTo(x, y + 5.6, x + 2.4, y + 3),
      _stroke(ink, 1.6),
    );
  }

  void _spark(Canvas c, double x, double y, Color color, {double radius = 4}) {
    if (quiet) return;
    _path(
      c,
      Path()
        ..moveTo(x, y - radius)
        ..quadraticBezierTo(x + 1, y - 1, x + radius, y)
        ..quadraticBezierTo(x + 1, y + 1, x, y + radius)
        ..quadraticBezierTo(x - 1, y + 1, x - radius, y)
        ..quadraticBezierTo(x - 1, y - 1, x, y - radius)
        ..close(),
      color,
      outline: false,
    );
  }

  void _heart(Canvas c, double x, double y, double scale, Color color) {
    if (quiet) return;
    c.save();
    c.translate(x, y);
    c.scale(scale);
    _path(
      c,
      Path()
        ..moveTo(0, 5)
        ..cubicTo(-10, -1, -5, -8, 0, -3)
        ..cubicTo(5, -8, 10, -1, 0, 5)
        ..close(),
      color,
      outline: false,
    );
    c.restore();
  }

  @override
  void paint(Canvas canvas, Size size) {
    final ratio = pixelRatio;
    if (ratio == null || ratio <= 0 || size.isEmpty) {
      _paintArt(canvas, size);
      return;
    }
    final image = _raster(size, ratio);
    canvas.drawImageRect(
      image,
      Rect.fromLTWH(0, 0, image.width.toDouble(), image.height.toDouble()),
      Offset.zero & size,
      Paint()..filterQuality = FilterQuality.low,
    );
  }

  ui.Image _raster(Size size, double ratio) {
    if (_iconRasterPack != pack || _iconRasters.length > 400) {
      // One pack is on screen at a time; the old pack's bitmaps are freed with their last use.
      _iconRasters.clear();
      _iconRasterPack = pack;
    }
    final key = '$artworkKind|$quiet|${size.width}x${size.height}@$ratio';
    return _iconRasters.putIfAbsent(key, () {
      final width = math.max(1, (size.width * ratio).round());
      final height = math.max(1, (size.height * ratio).round());
      final recorder = ui.PictureRecorder();
      final canvas = Canvas(recorder)
        ..scale(width / size.width, height / size.height);
      _paintArt(canvas, size);
      final picture = recorder.endRecording();
      final image = picture.toImageSync(width, height);
      picture.dispose();
      return image;
    });
  }

  void _paintArt(Canvas canvas, Size size) {
    canvas.save();
    canvas.scale(size.width / 64, size.height / 64);
    final override = kindOverride;
    if (override != null && paintThirdPartyIcon(canvas, pack, override)) {
      canvas.restore();
      return;
    }
    switch (pack) {
      case 'naruto':
        paintNarutoIcon(canvas, artworkKind);
      case 'erosensi':
        paintErosensiIcon(canvas, artworkKind);
      case 'rouge':
        paintRougeIcon(canvas, artworkKind);
      case 'panda':
        paintPandaIcon(canvas, artworkKind);
      case 'mandalay':
        paintMandalayIcon(canvas, artworkKind);
      case 'bagan':
        paintBaganIcon(canvas, artworkKind);
      case 'luffy':
        paintLuffyIcon(canvas, artworkKind);
      case 'cypher':
        paintCypherIcon(canvas, artworkKind);
      case 'mowmow' when !quiet:
        _mowMow(canvas);
      default:
        drawKind(canvas);
    }
    canvas.restore();
  }

  // -- Mow Mow cat-object pack (same numbers as mowmow.py) ------------------------------------------------

  Paint _p(Color color) => Paint()..color = color;

  /// Mow Mow's face in place of the NX face: bright eyes, heart nose, "w" mouth, whiskers.
  void _catFace(Canvas c, double x, double y, double g) {
    for (final ex in [x - g, x + g]) {
      c.drawCircle(Offset(ex, y), 1.75, _p(cocoa));
      c.drawCircle(Offset(ex + .6, y - .6), .6, _p(Colors.white));
    }
    c.drawCircle(Offset(x - g - 3.6, y + 3.2), 2.1, _p(mowPink));
    c.drawCircle(Offset(x + g + 3.6, y + 3.2), 2.1, _p(mowPink));
    c.drawPath(
      Path()
        ..moveTo(x - 1.1, y + 1.4)
        ..lineTo(x + 1.1, y + 1.4)
        ..lineTo(x, y + 2.5)
        ..close(),
      _p(nose),
    );
    c.drawPath(
      Path()
        ..moveTo(x - 2.3, y + 3)
        ..quadraticBezierTo(x - 1.15, y + 4.6, x, y + 3)
        ..quadraticBezierTo(x + 1.15, y + 4.6, x + 2.3, y + 3),
      _stroke(cocoa, 1.3),
    );
    for (final (dy, ey) in [(2.2, 1.6), (3.6, 4.2)]) {
      c.drawLine(
        Offset(x - g - 5.4, y + dy),
        Offset(x - g - 9.4, y + ey),
        _stroke(cocoa, 1),
      );
      c.drawLine(
        Offset(x + g + 5.4, y + dy),
        Offset(x + g + 9.4, y + ey),
        _stroke(cocoa, 1),
      );
    }
  }

  void _ear(Canvas c, double cx, double top, int side, double k) {
    final tip = cx + side * 1.8 * k;
    final ear = Path()
      ..moveTo(cx - 6 * k, top + 2 * k)
      ..lineTo(tip - 1.6 * k, top - 8.5 * k)
      ..quadraticBezierTo(tip, top - 11 * k, tip + 1.6 * k, top - 8.5 * k)
      ..lineTo(cx + 6 * k, top + 2 * k)
      ..close();
    c.drawPath(ear, _p(fur));
    c.drawPath(ear, _stroke(cocoa));
    c.drawPath(
      Path()
        ..moveTo(cx - 3 * k, top + .5 * k)
        ..lineTo(tip, top - 5.8 * k)
        ..lineTo(cx + 3 * k, top + .5 * k)
        ..close(),
      _p(mowPink),
    );
  }

  /// The NX object becomes a little Mow Mow: tail and ears behind it, her face on it.
  void _mowMow(Canvas c) {
    final lay = mowMowLayout[spec.kind] ?? mowMowLayout[NxIconKind.generic]!;
    final bx = lay.tailX, by = lay.tailY;
    final tail = Path()
      ..moveTo(bx - 8, by - 5)
      ..cubicTo(bx + 4, by - 2, bx + 6, by - 14, bx - 1, by - 18);
    c.drawPath(tail, _stroke(cocoa, 5.8));
    c.drawPath(tail, _stroke(fur, 3.6));
    for (final e in lay.ears) {
      _ear(c, e.x, e.top, e.side, e.k);
    }
    c.save();
    c.translate(lay.tx, lay.ty);
    c.scale(lay.s);
    final object = NxIconPainter._object(spec);
    object.drawKind(c);
    final f = lay.face;
    if (f != null) object._catFace(c, f.x, f.y, f.gap);
    c.restore();
  }

  /// Draws [spec]'s NX object on a 64-unit canvas (palette and quiet mode applied by _fill/_stroke/_face).
  void drawKind(Canvas canvas) {
    switch (spec.kind) {
      case NxIconKind.phone:
        _phone(canvas);
      case NxIconKind.messaging:
        _messaging(canvas);
      case NxIconKind.camera:
        _camera(canvas);
      case NxIconKind.settings:
        _settings(canvas);
      case NxIconKind.files:
        _files(canvas);
      case NxIconKind.gallery:
        _gallery(canvas);
      case NxIconKind.clock:
        _clock(canvas);
      case NxIconKind.calendar:
        _calendar(canvas);
      case NxIconKind.contacts:
        _contacts(canvas);
      case NxIconKind.search:
        _search(canvas);
      case NxIconKind.browser:
        _browser(canvas);
      case NxIconKind.calculator:
        _calculator(canvas);
      case NxIconKind.recorder:
        _recorder(canvas);
      case NxIconKind.compass:
        _compass(canvas);
      case NxIconKind.remote:
        _remote(canvas);
      case NxIconKind.themes:
        _themes(canvas);
      case NxIconKind.generic:
        _generic(canvas);
    }
  }

  void _phone(Canvas c) {
    _path(
      c,
      Path()
        ..moveTo(18, 8)
        ..cubicTo(14, 5, 8, 9, 9, 16)
        ..cubicTo(11, 35, 29, 53, 47, 55)
        ..cubicTo(54, 56, 59, 50, 54, 45)
        ..lineTo(46, 38)
        ..quadraticBezierTo(42, 35, 39, 38)
        ..lineTo(35, 42)
        ..quadraticBezierTo(23, 37, 18, 25)
        ..lineTo(22, 21)
        ..quadraticBezierTo(25, 18, 22, 14)
        ..close(),
      mint,
    );
    c.drawPath(
      Path()
        ..moveTo(13, 14)
        ..quadraticBezierTo(12, 22, 19, 31),
      _stroke(cream, 2.5),
    );
    _heart(c, 46, 16, 1.05, pink);
    _spark(c, 56, 29, butter, radius: 3);
  }

  void _messaging(Canvas c) {
    _path(
      c,
      Path()
        ..moveTo(17, 10)
        ..lineTo(47, 10)
        ..quadraticBezierTo(57, 10, 57, 20)
        ..lineTo(57, 39)
        ..quadraticBezierTo(57, 49, 47, 49)
        ..lineTo(28, 49)
        ..lineTo(16, 57)
        ..lineTo(17, 48)
        ..quadraticBezierTo(7, 47, 7, 38)
        ..lineTo(7, 20)
        ..quadraticBezierTo(7, 10, 17, 10)
        ..close(),
      pink,
    );
    c.drawPath(
      Path()
        ..moveTo(16, 18)
        ..lineTo(39, 18),
      _stroke(cream, 2.8),
    );
    _face(c, 32, 32, gap: 6);
    _heart(c, 50, 8, .55, peach);
  }

  void _camera(Canvas c) {
    _round(c, const Rect.fromLTWH(7, 18, 50, 35), 10, lavender);
    _path(
      c,
      Path()
        ..moveTo(19, 18)
        ..lineTo(22, 10)
        ..lineTo(37, 10)
        ..lineTo(42, 18)
        ..close(),
      lavender,
    );
    _round(c, const Rect.fromLTWH(44, 13, 8, 5), 2, pink, outline: false);
    _circle(c, const Offset(31, 35), 13, cream);
    _circle(c, const Offset(31, 35), 8, sky, outline: false);
    _circle(c, const Offset(31, 35), 4.3, ink, outline: false);
    _circle(c, const Offset(28, 32), 2, Colors.white, outline: false);
    _circle(c, const Offset(48, 26), 2.2, butter, outline: false);
    c.drawPath(
      Path()
        ..moveTo(26, 49)
        ..quadraticBezierTo(31, 53, 36, 49),
      _stroke(ink, 1.7),
    );
    _spark(c, 56, 9, peach, radius: 3.4);
  }

  void _settings(Canvas c) {
    final points = List<Offset>.generate(32, (i) {
      final radius = i % 4 == 0 || i % 4 == 3 ? 26.0 : 21.5;
      final angle = i * math.pi / 16 - math.pi / 2;
      return Offset(
        32 + math.cos(angle) * radius,
        32 + math.sin(angle) * radius,
      );
    });
    final path = Path();
    final first = (points.last + points.first) / 2;
    path.moveTo(first.dx, first.dy);
    for (var i = 0; i < points.length; i++) {
      final next = (points[i] + points[(i + 1) % points.length]) / 2;
      path.quadraticBezierTo(points[i].dx, points[i].dy, next.dx, next.dy);
    }
    path.close();
    _path(c, path, mint);
    _circle(c, const Offset(32, 32), 13, cream);
    _face(c, 32, 31, gap: 4.5);
    _spark(c, 54, 11, butter, radius: 3.5);
  }

  void _files(Canvas c) {
    _path(
      c,
      Path()
        ..moveTo(7, 22)
        ..lineTo(7, 15)
        ..quadraticBezierTo(7, 10, 13, 10)
        ..lineTo(25, 10)
        ..lineTo(31, 17)
        ..lineTo(51, 17)
        ..quadraticBezierTo(57, 17, 57, 23)
        ..lineTo(57, 48)
        ..quadraticBezierTo(57, 54, 51, 54)
        ..lineTo(13, 54)
        ..quadraticBezierTo(7, 54, 7, 48)
        ..close(),
      peach,
    );
    _round(c, const Rect.fromLTWH(15, 18, 33, 25), 3, cream, outline: false);
    c.drawPath(
      Path()
        ..moveTo(22, 25)
        ..lineTo(40, 25)
        ..moveTo(22, 31)
        ..lineTo(35, 31),
      _stroke(const Color(0xFFCAD6CC), 2),
    );
    _path(
      c,
      Path()
        ..moveTo(5, 28)
        ..quadraticBezierTo(5, 24, 10, 24)
        ..lineTo(54, 24)
        ..quadraticBezierTo(59, 24, 58, 29)
        ..lineTo(55, 48)
        ..quadraticBezierTo(54, 54, 48, 54)
        ..lineTo(15, 54)
        ..quadraticBezierTo(9, 54, 8, 49)
        ..close(),
      butter,
    );
    _face(c, 32, 38, gap: 5);
  }

  void _gallery(Canvas c) {
    c.save();
    c.translate(32, 33);
    c.rotate(-.06);
    c.translate(-32, -33);
    _round(c, const Rect.fromLTWH(8, 9, 48, 47), 8, cream);
    _round(c, const Rect.fromLTWH(13, 14, 38, 29), 4, sky, outline: false);
    _circle(c, const Offset(41, 22), 5.2, butter, outline: false);
    _path(
      c,
      Path()
        ..moveTo(13, 40)
        ..lineTo(25, 25)
        ..quadraticBezierTo(27, 23, 29, 26)
        ..lineTo(39, 40)
        ..close(),
      mint,
      outline: false,
    );
    _path(
      c,
      Path()
        ..moveTo(28, 42)
        ..lineTo(40, 31)
        ..quadraticBezierTo(42, 29, 45, 32)
        ..lineTo(51, 40)
        ..lineTo(51, 43)
        ..lineTo(13, 43)
        ..close(),
      const Color(0xFF80B6A4),
      outline: false,
    );
    _face(c, 32, 49, gap: 4.5);
    c.restore();
    _spark(c, 56, 8, pink, radius: 3.6);
  }

  void _clock(Canvas c) {
    _round(c, const Rect.fromLTWH(17, 51, 8, 8), 3, peach);
    _round(c, const Rect.fromLTWH(40, 51, 8, 8), 3, peach);
    _circle(c, const Offset(32, 31), 24, peach);
    _circle(c, const Offset(32, 31), 18.5, cream);
    for (var i = 0; i < 4; i++) {
      final a = i * math.pi / 2;
      c.drawLine(
        Offset(32 + math.sin(a) * 14.6, 31 - math.cos(a) * 14.6),
        Offset(32 + math.sin(a) * 16, 31 - math.cos(a) * 16),
        _stroke(ink, 1.6),
      );
    }
    c.drawPath(
      Path()
        ..moveTo(32, 18)
        ..lineTo(32, 31)
        ..lineTo(40, 27),
      _stroke(ink, 2.5),
    );
    _circle(c, const Offset(32, 31), 2.2, mint, outline: false);
    _face(c, 32, 40, gap: 5);
    _spark(c, 56, 10, lavender, radius: 3.5);
  }

  void _calendar(Canvas c) {
    _round(c, const Rect.fromLTWH(10, 12, 44, 44), 8, cream);
    _path(
      c,
      Path()
        ..moveTo(10, 26)
        ..lineTo(10, 20)
        ..quadraticBezierTo(10, 12, 18, 12)
        ..lineTo(46, 12)
        ..quadraticBezierTo(54, 12, 54, 20)
        ..lineTo(54, 26)
        ..close(),
      pink,
    );
    c.drawLine(const Offset(10, 26), const Offset(54, 26), _stroke());
    for (final x in [22.0, 42.0]) {
      _round(c, Rect.fromLTWH(x - 2.3, 6, 4.6, 14), 2.3, lavender);
    }
    for (final x in [22.0, 32.0, 42.0]) {
      _round(c, Rect.fromLTWH(x - 2, 32, 4, 4), 1, mint, outline: false);
    }
    _face(c, 32, 45, gap: 5);
    _spark(c, 57, 37, butter, radius: 3.5);
  }

  void _contacts(Canvas c) {
    _round(c, const Rect.fromLTWH(10, 7, 42, 51), 9, sky);
    _round(c, const Rect.fromLTWH(48, 16, 8, 9), 3, pink);
    _round(c, const Rect.fromLTWH(48, 31, 8, 9), 3, butter);
    _round(
      c,
      const Rect.fromLTWH(14, 7, 5, 51),
      2,
      const Color(0xFFABD0DE),
      outline: false,
    );
    _circle(c, const Offset(33, 25), 9, cream);
    c.drawCircle(const Offset(30, 25), 1.15, _fill(ink));
    c.drawCircle(const Offset(36, 25), 1.15, _fill(ink));
    c.drawPath(
      Path()
        ..moveTo(31, 28)
        ..quadraticBezierTo(33, 30, 35, 28),
      _stroke(ink, 1.5),
    );
    _path(
      c,
      Path()
        ..moveTo(21, 47)
        ..lineTo(21, 44)
        ..cubicTo(21, 32, 45, 32, 45, 44)
        ..lineTo(45, 47)
        ..close(),
      mint,
    );
    _heart(c, 35, 43, .55, pink);
  }

  void _search(Canvas c) {
    c.save();
    c.translate(32, 32);
    c.rotate(-.12);
    c.translate(-32, -32);
    _path(
      c,
      Path()
        ..moveTo(39, 40)
        ..lineTo(46, 36)
        ..lineTo(58, 49)
        ..quadraticBezierTo(61, 53, 56, 57)
        ..quadraticBezierTo(53, 60, 50, 56)
        ..close(),
      peach,
    );
    _circle(c, const Offset(27, 26), 21, lavender);
    _circle(c, const Offset(27, 26), 15, cream);
    c.drawPath(
      Path()
        ..moveTo(18, 20)
        ..quadraticBezierTo(21, 15, 28, 16),
      _stroke(Colors.white, 2.7),
    );
    _face(c, 27, 27, gap: 4.5);
    c.restore();
    _spark(c, 54, 9, butter, radius: 4);
  }

  void _browser(Canvas c) {
    _circle(c, const Offset(31, 32), 24, sky);
    c.drawOval(
      const Rect.fromLTWH(20, 8, 22, 48),
      _stroke(const Color(0xFF79ADAF), 1.6),
    );
    c.drawPath(
      Path()
        ..moveTo(9, 23)
        ..quadraticBezierTo(31, 30, 53, 23)
        ..moveTo(9, 40)
        ..quadraticBezierTo(31, 33, 53, 40),
      _stroke(const Color(0xFF79ADAF), 1.6),
    );
    _round(c, const Rect.fromLTWH(20, 28, 22, 18), 8, cream, outline: false);
    _face(c, 31, 34, gap: 4);
    _spark(c, 55, 10, butter, radius: 5);
    _spark(c, 8, 51, pink, radius: 3);
  }

  void _calculator(Canvas c) {
    _round(c, const Rect.fromLTWH(13, 6, 38, 52), 10, butter);
    _round(c, const Rect.fromLTWH(18, 11, 28, 16), 5, cream);
    _face(c, 32, 18, gap: 4.2);
    const keys = [mint, lavender, pink, sky, mint, peach];
    for (var i = 0; i < keys.length; i++) {
      final x = 18.5 + (i % 3) * 10;
      final y = 31.5 + (i ~/ 3) * 11;
      _round(c, Rect.fromLTWH(x, y, 7, 7), 2.4, keys[i]);
    }
    _spark(c, 57, 9, mint, radius: 3.4);
  }

  void _recorder(Canvas c) {
    c.drawPath(
      Path()
        ..moveTo(14, 26)
        ..cubicTo(14, 49, 50, 49, 50, 26),
      _stroke(),
    );
    c.drawLine(const Offset(32, 44), const Offset(32, 53), _stroke());
    _round(c, const Rect.fromLTWH(21, 52, 22, 6), 3, mint);
    _round(c, const Rect.fromLTWH(21, 5, 22, 35), 11, pink);
    for (final y in [11.0, 15.0]) {
      c.drawLine(Offset(28, y), Offset(36, y), _stroke(ink, 1.4));
    }
    _face(c, 32, 25, gap: 3.6);
    _spark(c, 56, 12, sky, radius: 3.4);
    _heart(c, 9, 12, 0.45, peach);
  }

  void _compass(Canvas c) {
    _circle(c, const Offset(32, 32), 25, sky);
    _circle(c, const Offset(32, 32), 19, cream);
    for (final (x, y) in [(13.0, 32.0), (51.0, 32.0)]) {
      _circle(c, Offset(x, y), 1.6, ink, outline: false);
    }
    _path(
      c,
      Path()
        ..moveTo(32, 14)
        ..lineTo(37, 25)
        ..lineTo(27, 25)
        ..close(),
      pink,
    );
    _path(
      c,
      Path()
        ..moveTo(32, 50)
        ..lineTo(36, 41)
        ..lineTo(28, 41)
        ..close(),
      lavender,
    );
    _face(c, 32, 31, gap: 4.6);
    _spark(c, 57, 8, butter, radius: 3.4);
  }

  void _remote(Canvas c) {
    for (final r in [5.0, 9.5]) {
      c.drawArc(
        Rect.fromCircle(center: const Offset(42, 13), radius: r),
        -math.pi * 0.42,
        math.pi * 0.36,
        false,
        _stroke(ink, 1.8),
      );
    }
    _round(c, const Rect.fromLTWH(18, 9, 26, 50), 12, lavender);
    _round(c, const Rect.fromLTWH(27.5, 13, 7, 3.6), 1.8, ink, outline: false);
    _face(c, 31, 25, gap: 3.8);
    _circle(c, const Offset(31, 40), 7, cream);
    _circle(c, const Offset(31, 40), 2.4, mint, outline: false);
    _circle(c, const Offset(25.5, 52), 2.3, pink, outline: false);
    _circle(c, const Offset(36.5, 52), 2.3, sky, outline: false);
    _spark(c, 9, 14, peach, radius: 3.2);
  }

  void _themes(Canvas c) {
    _path(
      c,
      Path()
        ..moveTo(32, 8)
        ..cubicTo(47, 8, 58, 18, 58, 31)
        ..cubicTo(58, 40, 51, 44, 45, 42)
        ..cubicTo(40, 40.5, 37, 44, 39, 48)
        ..cubicTo(41, 53, 37, 57, 30, 57)
        ..cubicTo(16, 57, 6, 46, 6, 32)
        ..cubicTo(6, 18, 17, 8, 32, 8)
        ..close(),
      butter,
    );
    _circle(c, const Offset(20, 23), 4.2, pink);
    _circle(c, const Offset(33, 17), 4.2, mint);
    _circle(c, const Offset(46, 23), 4.2, lavender);
    _circle(c, const Offset(14.5, 36), 3.8, sky);
    _face(c, 28, 41, gap: 4);
    _spark(c, 58, 8, peach, radius: 3.4);
  }

  void _generic(Canvas c) {
    const colors = [mint, lavender, peach, pink, sky, butter];
    final color = colors[spec.variant % colors.length];
    _round(c, const Rect.fromLTWH(10, 14, 44, 42), 13, color);
    _path(
      c,
      Path()
        ..moveTo(31, 17)
        ..cubicTo(22, 18, 21, 8, 22, 6)
        ..cubicTo(33, 6, 36, 13, 31, 17)
        ..close(),
      mint,
    );
    _path(
      c,
      Path()
        ..moveTo(33, 16)
        ..cubicTo(33, 7, 43, 7, 47, 9)
        ..cubicTo(46, 18, 37, 21, 33, 16)
        ..close(),
      const Color(0xFF85BEA6),
    );
    _face(c, 32, 34, gap: 6);
    _spark(c, 55, 9, butter, radius: 3.4);
  }

  @override
  bool shouldRepaint(covariant NxIconPainter oldDelegate) =>
      oldDelegate.spec != spec ||
      oldDelegate.pack != pack ||
      oldDelegate.kindOverride != kindOverride ||
      oldDelegate.pixelRatio != pixelRatio;
}
