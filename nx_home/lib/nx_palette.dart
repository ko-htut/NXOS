import 'package:flutter/material.dart';

/// NX Home colours that follow the system theme (NX Themes in the NX1 hub).
///
/// NX green keeps the original hand-picked NX Home colours. Any other theme comes from
/// Monet (system_accent1/2/3, system_neutral1) through `getStatus`'s `palette` list:
///   [accent, background, clockPaper, batteryPaper, wifiPaper, field, ink]
@immutable
class NxPaletteData {
  const NxPaletteData({
    required this.accent,
    required this.background,
    required this.clockPaper,
    required this.batteryPaper,
    required this.wifiPaper,
    required this.field,
    required this.ink,
  });

  final Color accent;
  final Color background;
  final Color clockPaper;
  final Color batteryPaper;
  final Color wifiPaper;
  final Color field;

  /// Text and strokes on the Home widget cards.
  final Color ink;

  static const nx = NxPaletteData(
    accent: Color(0xFF216B48),
    background: Color(0xFFF4F6F5),
    clockPaper: Color(0xFFE4F1E7),
    batteryPaper: Color(0xFFFBEEE2),
    wifiPaper: Color(0xFFF0ECF9),
    field: Color(0xFFE7EFEA),
    ink: Color(0xFF35594D),
  );

  /// `null` or a short list means "NX green": keep [nx].
  static NxPaletteData fromList(List<Object?>? values) {
    if (values == null || values.length < 7) return nx;
    Color at(int i) => Color((values[i] as int) | 0xFF000000);
    return NxPaletteData(
      accent: at(0),
      background: at(1),
      clockPaper: at(2),
      batteryPaper: at(3),
      wifiPaper: at(4),
      field: at(5),
      ink: at(6),
    );
  }

  @override
  bool operator ==(Object other) =>
      other is NxPaletteData &&
      other.accent == accent &&
      other.background == background &&
      other.clockPaper == clockPaper &&
      other.batteryPaper == batteryPaper &&
      other.wifiPaper == wifiPaper &&
      other.field == field &&
      other.ink == ink;

  @override
  int get hashCode => Object.hash(
    accent,
    background,
    clockPaper,
    batteryPaper,
    wifiPaper,
    field,
    ink,
  );
}

final nxPalette = ValueNotifier<NxPaletteData>(NxPaletteData.nx);
