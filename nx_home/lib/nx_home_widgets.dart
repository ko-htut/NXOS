import 'dart:math' as math;
import 'package:flutter/material.dart';
import 'launcher_platform.dart';
import 'nx_icons.dart';
import 'nx_paper_note_clock.dart';
import 'nx_strings.dart';
import 'nx_palette.dart';

Color get _ink => nxPalette.value.ink;
const _muted = Color(0xFF526A5E);
Color get _mintPaper => nxPalette.value.clockPaper;
Color get _lavenderPaper => nxPalette.value.wifiPaper;
Color get _peachPaper => nxPalette.value.batteryPaper;
TextStyle get _timeStyle => TextStyle(
  color: _ink,
  fontSize: 48,
  height: 1.12,
  fontWeight: FontWeight.w700,
  letterSpacing: -1.7,
  fontFeatures: [FontFeature.tabularFigures()],
);

/// Compact, local widgets for the NX1 Home. Decorative artwork never carries
/// status: the text and battery fill always use the values reported by Android.
class NxHomeWidgets extends StatelessWidget {
  const NxHomeWidgets({
    super.key,
    required this.now,
    required this.status,
    required this.onWifiTap,
    this.onClockTap,
    this.cards = NxHomeCard.values,
    this.wrapCard,
  });

  final DateTime now;
  final DeviceStatus status;
  final VoidCallback onWifiTap;
  final VoidCallback? onClockTap;
  final List<NxHomeCard> cards;
  final Widget Function(NxHomeCard, Widget)? wrapCard;

  @override
  Widget build(BuildContext context) {
    final rows = <Widget>[];
    for (var index = 0; index < cards.length; index++) {
      if (index > 0) rows.add(const SizedBox(height: 10));
      final card = cards[index];
      final first = _buildCard(context, card);
      if (card != NxHomeCard.clock &&
          index + 1 < cards.length &&
          cards[index + 1] != NxHomeCard.clock) {
        final second = _buildCard(context, cards[++index]);
        rows.add(
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Expanded(child: first),
              const SizedBox(width: 10),
              Expanded(child: second),
            ],
          ),
        );
      } else {
        rows.add(first);
      }
    }
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: rows,
    );
  }

  Widget _buildCard(BuildContext context, NxHomeCard card) {
    final s = NxStrings.of(context);
    final child = switch (card) {
      NxHomeCard.clock => _clock(context),
      NxHomeCard.wifi => _statusCard(
        key: const ValueKey('nx-wifi-widget'),
        semantics: status.wifi ? s.wifiConnected : s.noWifi,
        title: s.wifiTitle,
        value: status.wifi ? s.connected : s.noWifi,
        hint: s.openWifiSettings,
        color: _lavenderPaper,
        painter: _StatusPainter(wifi: status.wifi),
        onTap: onWifiTap,
      ),
      NxHomeCard.battery => _statusCard(
        key: const ValueKey('nx-battery-widget'),
        semantics: _batteryKnown
            ? s.batteryLevel(status.battery)
            : s.batteryUnknown,
        title: s.batteryTitle,
        value: _batteryKnown ? s.n('${status.battery}%') : s.unavailable,
        color: _peachPaper,
        painter: _StatusPainter(battery: status.battery),
      ),
    };
    return wrapCard?.call(card, child) ?? child;
  }

  bool get _batteryKnown => status.battery >= 0 && status.battery <= 100;

  Widget _clock(BuildContext context) {
    final s = NxStrings.of(context);
    final weekday = s.weekday(now);
    final date = s.dayMonth(now);
    final time = s.time(now);
    final paperStyle = switch (status.themeId) {
      'erosensi' => NxPaperClockStyle.erosensi,
      'mandalay' => NxPaperClockStyle.mandalay,
      'bagan' => NxPaperClockStyle.bagan,
      'luffy' => NxPaperClockStyle.luffy,
      'cypher' => NxPaperClockStyle.cypher,
      _ => null,
    };
    return Semantics(
      key: const ValueKey('nx-clock-widget'),
      label: '$weekday, $date, $time',
      hint: onClockTap == null ? null : s.openClock,
      button: onClockTap != null,
      excludeSemantics: true,
      onTap: onClockTap,
      child: paperStyle != null
          ? NxPaperNoteClock(
              time: time,
              date: date,
              myanmar: s.my,
              style: paperStyle,
              onTap: onClockTap,
            )
          : _pastelClock(weekday, date, time, s.my),
    );
  }

  Widget _pastelClock(String weekday, String date, String time, bool myanmar) {
    // Myanmar digits are taller: give them more line height and no tightening.
    final timeStyle = myanmar
        ? _timeStyle.copyWith(fontSize: 42, height: 1.5, letterSpacing: 0)
        : _timeStyle;
    return Material(
      color: _mintPaper,
      borderRadius: BorderRadius.circular(27),
      child: InkWell(
        onTap: onClockTap,
        borderRadius: BorderRadius.circular(27),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 18, vertical: 14),
          child: LayoutBuilder(
            builder: (context, box) {
              // Measure the actual font before letting decoration take space.
              final textScaler = MediaQuery.textScalerOf(context);
              final measurement = TextPainter(
                text: TextSpan(
                  text: time,
                  style: DefaultTextStyle.of(context).style.merge(timeStyle),
                ),
                textDirection: Directionality.of(context),
                textScaler: textScaler,
                maxLines: 1,
              )..layout();
              final timeWidth = measurement.width;
              measurement.dispose();
              final buddy =
                  box.maxWidth >= 260 &&
                  textScaler.scale(12) <= 15 &&
                  timeWidth + 76 <= box.maxWidth;
              return Row(
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          myanmar ? weekday : weekday.toUpperCase(),
                          style: TextStyle(
                            color: _muted,
                            fontSize: myanmar ? 12 : 10,
                            fontWeight: FontWeight.w700,
                            letterSpacing: myanmar ? 0 : 1.8,
                          ),
                        ),
                        const SizedBox(height: 4),
                        FittedBox(
                          fit: BoxFit.scaleDown,
                          alignment: Alignment.centerLeft,
                          child: Text(
                            time,
                            maxLines: 1,
                            softWrap: false,
                            style: timeStyle,
                          ),
                        ),
                        SizedBox(height: myanmar ? 6 : 3),
                        Text(
                          date,
                          style: const TextStyle(
                            color: _muted,
                            fontSize: 12,
                            fontWeight: FontWeight.w500,
                          ),
                        ),
                      ],
                    ),
                  ),
                  if (buddy) ...[
                    const SizedBox(width: 4),
                    ExcludeSemantics(
                      child: Transform.rotate(
                        angle: -.075,
                        child: const RepaintBoundary(
                          child: CustomPaint(
                            size: Size.square(72),
                            painter: NxIconPainter(
                              NxIconSpec(NxIconKind.generic),
                            ),
                          ),
                        ),
                      ),
                    ),
                  ],
                ],
              );
            },
          ),
        ),
      ),
    );
  }

  Widget _statusCard({
    required Key key,
    required String semantics,
    required String title,
    required String value,
    required Color color,
    required _StatusPainter painter,
    String? hint,
    VoidCallback? onTap,
  }) => Semantics(
    key: key,
    label: semantics,
    hint: onTap == null ? null : hint,
    button: onTap != null,
    excludeSemantics: true,
    onTap: onTap,
    child: Material(
      color: color,
      borderRadius: BorderRadius.circular(21),
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(21),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 11, vertical: 12),
          child: LayoutBuilder(
            builder: (context, box) {
              final stack =
                  box.maxWidth < 112 ||
                  MediaQuery.textScalerOf(context).scale(12) > 15;
              final art = ExcludeSemantics(
                child: RepaintBoundary(
                  child: CustomPaint(
                    size: const Size.square(36),
                    painter: painter,
                  ),
                ),
              );
              final words = Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    title,
                    style: const TextStyle(
                      color: _muted,
                      fontSize: 9,
                      fontWeight: FontWeight.w700,
                      letterSpacing: 1.1,
                    ),
                  ),
                  const SizedBox(height: 4),
                  // One line in every language; longer text shrinks instead of wrapping.
                  FittedBox(
                    fit: BoxFit.scaleDown,
                    alignment: Alignment.centerLeft,
                    child: Text(
                      value,
                      maxLines: 1,
                      style: TextStyle(
                        color: _ink,
                        fontSize: 12,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ),
                ],
              );
              return stack
                  ? Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [art, const SizedBox(height: 6), words],
                    )
                  : Row(
                      children: [
                        art,
                        const SizedBox(width: 7),
                        Expanded(child: words),
                      ],
                    );
            },
          ),
        ),
      ),
    ),
  );
}

class _StatusPainter extends CustomPainter {
  _StatusPainter({this.wifi, this.battery}) : ink = _ink;
  final bool? wifi;
  final int? battery;

  /// Captured so a theme change repaints the glyph.
  final Color ink;

  @override
  void paint(Canvas canvas, Size size) {
    canvas.save();
    canvas.scale(size.width / 40, size.height / 40);
    final outline = Paint()
      ..color = _ink
      ..style = PaintingStyle.stroke
      ..strokeWidth = 1.8
      ..strokeCap = StrokeCap.round
      ..strokeJoin = StrokeJoin.round;
    Paint fill(Color color) => Paint()..color = color;
    if (wifi != null) {
      canvas.drawCircle(const Offset(20, 22), 15, fill(NxIconPainter.lavender));
      final signal = wifi! ? _ink : _muted;
      for (final radius in [13.0, 8.0]) {
        canvas.drawArc(
          Rect.fromCircle(center: const Offset(20, 27), radius: radius),
          -math.pi * .77,
          math.pi * .54,
          false,
          outline..color = signal,
        );
      }
      canvas.drawCircle(const Offset(20, 26), 2, fill(signal));
      if (!wifi!) {
        canvas.drawLine(const Offset(9, 11), const Offset(31, 31), outline);
      }
      _face(canvas, 20, 33, outline..color = _ink);
    } else {
      final known = battery != null && battery! >= 0 && battery! <= 100;
      final level = known ? battery! / 100 : 0.0;
      final shell = RRect.fromRectAndRadius(
        const Rect.fromLTWH(3, 10, 31, 23),
        const Radius.circular(6),
      );
      canvas.drawRRect(shell, fill(NxIconPainter.cream));
      if (level > 0) {
        canvas.save();
        canvas.clipRRect(
          RRect.fromRectAndRadius(
            const Rect.fromLTWH(6, 13, 25, 17),
            const Radius.circular(3),
          ),
        );
        canvas.drawRect(
          Rect.fromLTWH(6, 13, 25 * level, 17),
          fill(battery! <= 15 ? NxIconPainter.peach : NxIconPainter.mint),
        );
        canvas.restore();
      }
      canvas.drawRRect(shell, outline);
      canvas.drawRRect(
        RRect.fromRectAndRadius(
          const Rect.fromLTWH(35, 17, 3, 9),
          const Radius.circular(1.5),
        ),
        fill(_ink),
      );
      if (known) {
        _face(canvas, 18, 21, outline);
      } else {
        canvas.drawLine(const Offset(14, 21), const Offset(23, 21), outline);
      }
    }
    canvas.restore();
  }

  void _face(Canvas canvas, double x, double y, Paint outline) {
    final eye = Paint()..color = _ink;
    canvas.drawCircle(Offset(x - 4, y), 1.05, eye);
    canvas.drawCircle(Offset(x + 4, y), 1.05, eye);
    canvas.drawPath(
      Path()
        ..moveTo(x - 1.8, y + 2.5)
        ..quadraticBezierTo(x, y + 4.2, x + 1.8, y + 2.5),
      outline..strokeWidth = 1.3,
    );
  }

  @override
  bool shouldRepaint(covariant _StatusPainter oldDelegate) =>
      oldDelegate.wifi != wifi ||
      oldDelegate.battery != battery ||
      oldDelegate.ink != ink;
}
