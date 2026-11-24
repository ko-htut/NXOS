import 'package:flutter/scheduler.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';

/// Where each visible app icon is on screen, so NX Quickstep can shrink a closing
/// app window into its icon (the "return to Home" animation).
///
/// Icons on the Home grid and in the dock are wrapped in [IconAnchor]; each one
/// records its global rect when painted. After a frame, [IconAnchors.report]
/// sends the icons of the current page plus the dock (in physical pixels) to the
/// Android side, which serves them to NX Quickstep through a content provider.
class IconAnchors {
  IconAnchors._();

  static const dockPage = -1;
  static const _channel = MethodChannel('nx_home/launcher');
  static final Map<String, Rect> _rects = {};
  static String _lastSent = '';

  static int _page = 0;
  static bool _visible = false;
  static Size _screen = Size.zero;
  static double _pixelRatio = 1;
  static bool _scheduled = false;

  static void _record(String packageName, int page, Rect rect) {
    _rects['$page|$packageName'] = rect;
    // Icons also move without a Home rebuild (a page scroll settling); report
    // again after any frame that repainted one.
    if (_scheduled) return;
    _scheduled = true;
    SchedulerBinding.instance.addPostFrameCallback((_) {
      _scheduled = false;
      _send();
    });
  }

  /// Sends the icons of [page] and the dock, or none when [visible] is false
  /// (drawer or a sheet covers Home). Only changes are sent.
  static void report({
    required int page,
    required bool visible,
    required Size screen,
    required double pixelRatio,
  }) {
    _page = page;
    _visible = visible;
    _screen = screen;
    _pixelRatio = pixelRatio;
    _send();
  }

  static void _send() {
    final page = _page;
    final screen = _screen;
    final pixelRatio = _pixelRatio;
    final out = <String, List<int>>{};
    if (_visible) {
      final screenRect = Offset.zero & screen;
      for (final entry in _rects.entries) {
        final split = entry.key.indexOf('|');
        final entryPage = int.parse(entry.key.substring(0, split));
        if (entryPage != page && entryPage != dockPage) continue;
        final rect = entry.value;
        if (!screenRect.contains(rect.center)) continue;
        final packageName = entry.key.substring(split + 1);
        // The current page wins over the dock when an app is in both.
        if (entryPage == dockPage && out.containsKey(packageName)) continue;
        out[packageName] = [
          (rect.left * pixelRatio).round(),
          (rect.top * pixelRatio).round(),
          (rect.right * pixelRatio).round(),
          (rect.bottom * pixelRatio).round(),
        ];
      }
    }
    final key = out.entries.map((e) => '${e.key}${e.value}').join(';');
    if (key == _lastSent) return;
    _lastSent = key;
    _channel
        .invokeMethod<void>('reportIconBounds', out)
        .catchError((Object _) {});
  }

  /// The icon's logical rect on the visible page or the dock, if it is on screen.
  static Rect? rectFor(String packageName) {
    if (!_visible) return null;
    return _rects['$_page|$packageName'] ?? _rects['$dockPage|$packageName'];
  }

  @visibleForTesting
  static void reset() {
    _rects.clear();
    _lastSent = '';
  }
}

/// Records the painted global rect of its child as the icon of [packageName].
class IconAnchor extends SingleChildRenderObjectWidget {
  const IconAnchor({
    super.key,
    required this.packageName,
    required this.page,
    required super.child,
  });

  final String packageName;
  final int page;

  @override
  RenderObject createRenderObject(BuildContext context) =>
      RenderIconAnchor(packageName, page);

  @override
  void updateRenderObject(BuildContext context, RenderIconAnchor renderObject) {
    renderObject
      ..packageName = packageName
      ..page = page;
  }
}

class RenderIconAnchor extends RenderProxyBox {
  RenderIconAnchor(this.packageName, this.page);

  String packageName;
  int page;

  @override
  void paint(PaintingContext context, Offset offset) {
    super.paint(context, offset);
    if (attached && hasSize) {
      IconAnchors._record(packageName, page, localToGlobal(Offset.zero) & size);
    }
  }
}
