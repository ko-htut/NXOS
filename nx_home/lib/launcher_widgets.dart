import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/gestures.dart';
import 'package:flutter/services.dart';

import 'launcher_platform.dart' show maxHomePages;
import 'package:flutter/widgets.dart';

class LauncherWidgetOption {
  const LauncherWidgetOption({
    required this.provider,
    required this.label,
    required this.minWidth,
    required this.minHeight,
    this.canConfigure = false,
  });

  final String provider;
  final String label;

  /// Provider's default minimum width in logical pixels (Android dp).
  final int minWidth;

  /// Provider's default minimum height in logical pixels (Android dp).
  final int minHeight;
  final bool canConfigure;

  factory LauncherWidgetOption.fromMap(Map<Object?, Object?> map) {
    return LauncherWidgetOption(
      provider: map['provider']! as String,
      label: map['label']! as String,
      minWidth: (map['minWidth']! as num).toInt(),
      minHeight: (map['minHeight']! as num).toInt(),
      canConfigure: map['canConfigure'] == true,
    );
  }
}

class PlacedLauncherWidget {
  const PlacedLauncherWidget({
    required this.id,
    required this.provider,
    required this.label,
    required this.minWidth,
    required this.minHeight,
    this.canConfigure = false,
    this.available = true,
    this.page = 2,
    this.height = 0,
  });

  final int id;
  final String provider;
  final String label;
  final int minWidth;
  final int minHeight;
  final bool canConfigure;
  final bool available;

  /// Launcher page index. Existing widgets start on the third page.
  final int page;

  /// Height the user picked, in dp; 0 means the provider's minimum height.
  final int height;

  /// The height the card shows the widget at.
  double get displayHeight =>
      (height > 0 ? height : minHeight).clamp(48, 560).toDouble();

  factory PlacedLauncherWidget.fromMap(Map<Object?, Object?> map) {
    return PlacedLauncherWidget(
      id: (map['id']! as num).toInt(),
      provider: map['provider']! as String,
      label: map['label']! as String,
      minWidth: (map['minWidth']! as num).toInt(),
      minHeight: (map['minHeight']! as num).toInt(),
      canConfigure: map['canConfigure'] == true,
      available: map['available'] != false,
      page: (map['page'] as num?)?.toInt() ?? 2,
      height: (map['height'] as num?)?.toInt() ?? 0,
    );
  }
}

/// Ordinary Android widget hosting. Binding/configuration use Android's own UI.
class LauncherWidgets {
  const LauncherWidgets();

  static const _channel = MethodChannel('dev.nx1.home/widgets');
  static final _changes = StreamController<void>.broadcast();
  static bool _listening = false;

  static void _listen() {
    if (_listening) return;
    _listening = true;
    _channel.setMethodCallHandler((call) async {
      if (call.method == 'changed') _changes.add(null);
    });
  }

  Stream<void> get changes {
    _listen();
    return _changes.stream;
  }

  Future<List<LauncherWidgetOption>> available() async {
    _listen();
    final values = await _channel.invokeListMethod<Object?>('available');
    return (values ?? const <Object?>[])
        .map(
          (value) => LauncherWidgetOption.fromMap(
            (value! as Map).cast<Object?, Object?>(),
          ),
        )
        .toList(growable: false);
  }

  Future<List<PlacedLauncherWidget>> load() async {
    _listen();
    final values = await _channel.invokeListMethod<Object?>('load');
    return (values ?? const <Object?>[])
        .map(
          (value) => PlacedLauncherWidget.fromMap(
            (value! as Map).cast<Object?, Object?>(),
          ),
        )
        .toList(growable: false);
  }

  /// Returns null when the user cancels binding or initial configuration.
  Future<PlacedLauncherWidget?> add(
    LauncherWidgetOption option, {
    int page = 2,
  }) async {
    RangeError.checkValueInInterval(page, 0, maxHomePages - 1, 'page');
    _listen();
    final value = await _channel.invokeMapMethod<Object?, Object?>(
      'add',
      <String, Object>{'provider': option.provider, 'page': page},
    );
    return value == null ? null : PlacedLauncherWidget.fromMap(value);
  }

  Future<void> remove(int id) async {
    _listen();
    await _channel.invokeMethod<void>('remove', <String, Object>{'id': id});
  }

  /// Moves the existing binding before another widget on [page], or to its end.
  Future<void> move(int id, int page, {int? beforeId}) async {
    RangeError.checkValueInInterval(page, 0, maxHomePages - 1, 'page');
    _listen();
    await _channel.invokeMethod<void>('move', <String, Object>{
      'id': id,
      'page': page,
      'beforeId': ?beforeId,
    });
  }

  /// Stores the widget's height in dp (0 restores the provider's minimum).
  Future<void> resize(int id, int height) async {
    _listen();
    await _channel.invokeMethod<void>('resize', <String, Object>{
      'id': id,
      'height': height,
    });
  }

  Future<bool> reconfigure(int id) async {
    _listen();
    return await _channel.invokeMethod<bool>('reconfigure', <String, Object>{
          'id': id,
        }) ??
        false;
  }
}

/// A live AppWidgetHostView. Its parent must provide bounded width and height.
class LauncherWidgetView extends StatelessWidget {
  const LauncherWidgetView({super.key, required this.widgetId});

  final int widgetId;

  @override
  Widget build(BuildContext context) {
    if (kIsWeb || defaultTargetPlatform != TargetPlatform.android) {
      return const SizedBox.shrink();
    }
    return AndroidView(
      key: ValueKey(widgetId),
      viewType: 'dev.nx1.home/app_widget',
      creationParams: <String, Object>{'widgetId': widgetId},
      creationParamsCodec: const StandardMessageCodec(),
      // Widget taps and vertical collections remain native; horizontal paging
      // can still be handled by the launcher's parent PageView.
      gestureRecognizers: <Factory<OneSequenceGestureRecognizer>>{
        Factory<TapGestureRecognizer>(TapGestureRecognizer.new),
        Factory<VerticalDragGestureRecognizer>(
          VerticalDragGestureRecognizer.new,
        ),
      },
    );
  }
}
