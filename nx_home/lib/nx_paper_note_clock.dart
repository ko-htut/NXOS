import 'dart:math' as math;

import 'package:flutter/material.dart';

const _plum = Color(0xFF2D264C);

enum NxPaperClockStyle { erosensi, mandalay, bagan, luffy, cypher }

/// Theme-specific paper faces for the existing NX Clock card.
class NxPaperNoteClock extends StatelessWidget {
  const NxPaperNoteClock({
    super.key,
    required this.time,
    required this.date,
    required this.myanmar,
    required this.style,
    this.onTap,
  });

  final String time;
  final String date;
  final bool myanmar;
  final NxPaperClockStyle style;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    final (painter, timeInk, dateInk) = switch (style) {
      NxPaperClockStyle.erosensi => (
        const _PaperNotePainter(),
        _plum,
        const Color(0xFF675369),
      ),
      NxPaperClockStyle.mandalay => (
        const _MandalayPaperPainter(),
        const Color(0xFF72301F),
        const Color(0xFF234147),
      ),
      NxPaperClockStyle.bagan => (
        const _BaganPaperPainter(),
        const Color(0xFF492719),
        const Color(0xFF64412B),
      ),
      NxPaperClockStyle.luffy => (
        const _LuffyMapPainter(),
        const Color(0xFF3A2414),
        const Color(0xFF9E2A22),
      ),
      NxPaperClockStyle.cypher => (
        const _CypherTerminalPainter(),
        const Color(0xFF39FF88),
        const Color(0xFFB6FF3B),
      ),
    };
    final isNote = style == NxPaperClockStyle.erosensi;
    return Center(
      child: SizedBox(
        width: 250,
        child: CustomPaint(
          painter: painter,
          child: Material(
            color: Colors.transparent,
            child: InkWell(
              onTap: onTap,
              borderRadius: BorderRadius.circular(14),
              child: Padding(
                padding: isNote
                    ? const EdgeInsets.fromLTRB(24, 23, 24, 24)
                    : const EdgeInsets.fromLTRB(34, 13, 34, 12),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    FittedBox(
                      fit: BoxFit.scaleDown,
                      child: Text(
                        time,
                        maxLines: 1,
                        softWrap: false,
                        style: TextStyle(
                          color: timeInk,
                          fontFamily: myanmar
                              ? null
                              : (isNote
                                    ? 'cursive'
                                    : (style == NxPaperClockStyle.cypher
                                          ? 'monospace'
                                          : 'serif')),
                          fontSize: myanmar ? 42 : 51,
                          height: myanmar ? 1.5 : 1.14,
                          fontStyle: isNote && !myanmar
                              ? FontStyle.italic
                              : FontStyle.normal,
                          fontWeight: FontWeight.w600,
                          fontFeatures: const [FontFeature.tabularFigures()],
                        ),
                      ),
                    ),
                    Text(
                      date,
                      textAlign: TextAlign.center,
                      style: TextStyle(
                        color: dateInk,
                        fontSize: 12,
                        fontWeight: FontWeight.w500,
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}

/// Nuclear Cypher: a black terminal card with a phosphor border, window dots,
/// a "> " prompt and a cursor block.
class _CypherTerminalPainter extends CustomPainter {
  const _CypherTerminalPainter();

  @override
  void paint(Canvas canvas, Size size) {
    final paper = (Offset.zero & size).deflate(2);
    final card = RRect.fromRectAndRadius(paper, const Radius.circular(8));
    canvas.drawRRect(card, Paint()..color = const Color(0xF0070B09));
    final paint = Paint()
      ..style = PaintingStyle.stroke
      ..strokeWidth = 1.6
      ..color = const Color(0xFF39FF88);
    canvas.drawRRect(card, paint);
    // Scanlines.
    final scan = Paint()..color = const Color(0x0F39FF88);
    for (var y = paper.top + 3; y < paper.bottom; y += 4) {
      canvas.drawRect(Rect.fromLTWH(paper.left, y, paper.width, 1), scan);
    }
    // Window dots in the top-left corner.
    const dots = [Color(0xFFFF4D6A), Color(0xFFFFB000), Color(0xFF39FF88)];
    for (var i = 0; i < dots.length; i++) {
      canvas.drawCircle(
        Offset(paper.left + 12 + i * 9, paper.top + 10),
        2.6,
        Paint()..color = dots[i],
      );
    }
    // "> " prompt on the left of the time and a cursor block on the right.
    final prompt = Path()
      ..moveTo(paper.left + 12, paper.center.dy - 14)
      ..lineTo(paper.left + 21, paper.center.dy - 6)
      ..lineTo(paper.left + 12, paper.center.dy + 2);
    canvas.drawPath(
      prompt,
      paint
        ..strokeWidth = 2.4
        ..strokeCap = StrokeCap.square
        ..color = const Color(0xFFB6FF3B),
    );
    canvas.drawRect(
      Rect.fromLTWH(paper.right - 20, paper.center.dy - 16, 8, 18),
      Paint()..color = const Color(0xFF39FF88),
    );
  }

  @override
  bool shouldRepaint(covariant _CypherTerminalPainter oldDelegate) => false;
}

/// Luffy: a sea-chart parchment with a rope border, a dashed route and a red X.
class _LuffyMapPainter extends CustomPainter {
  const _LuffyMapPainter();

  @override
  void paint(Canvas canvas, Size size) {
    final paper = (Offset.zero & size).deflate(3);
    final card = RRect.fromRectAndRadius(paper, const Radius.circular(10));
    final paint = Paint()
      ..shader = const LinearGradient(
        begin: Alignment.topLeft,
        end: Alignment.bottomRight,
        colors: [Color(0xFFFFF3DA), Color(0xFFF2DDB0)],
      ).createShader(paper);
    canvas.drawRRect(card, paint);
    paint
      ..shader = null
      ..style = PaintingStyle.stroke
      ..strokeWidth = 3
      ..color = const Color(0xFFC38F2C);
    canvas.drawRRect(card, paint);
    // Rope twist: short diagonal ticks over the border.
    paint
      ..strokeWidth = 1.1
      ..strokeCap = StrokeCap.round
      ..color = const Color(0xFF8A6A3E);
    final rope = Path();
    for (var x = paper.left + 12; x < paper.right - 10; x += 6) {
      rope
        ..moveTo(x, paper.top - 1.4)
        ..lineTo(x + 3, paper.top + 1.4)
        ..moveTo(x, paper.bottom - 1.4)
        ..lineTo(x + 3, paper.bottom + 1.4);
    }
    canvas.drawPath(rope, paint);
    // Dashed route to the X in the bottom-right corner.
    paint
      ..strokeWidth = 1.3
      ..color = const Color(0xFF8A6A3E);
    final route = Path()
      ..moveTo(paper.right - 62, paper.bottom - 9)
      ..quadraticBezierTo(
        paper.right - 46,
        paper.bottom - 24,
        paper.right - 30,
        paper.bottom - 16,
      );
    for (final metric in route.computeMetrics()) {
      for (var d = 0.0; d < metric.length; d += 6) {
        canvas.drawPath(metric.extractPath(d, d + 3), paint);
      }
    }
    paint
      ..strokeWidth = 2.4
      ..color = const Color(0xFFC8362C);
    final x = Offset(paper.right - 20, paper.bottom - 18);
    canvas.drawLine(x + const Offset(-5, -5), x + const Offset(5, 5), paint);
    canvas.drawLine(x + const Offset(5, -5), x + const Offset(-5, 5), paint);
    // Compass sparkle in the top-left corner.
    final c = Offset(paper.left + 18, paper.top + 17);
    final star = Path()
      ..moveTo(c.dx, c.dy - 7)
      ..quadraticBezierTo(c.dx + 1, c.dy - 1, c.dx + 7, c.dy)
      ..quadraticBezierTo(c.dx + 1, c.dy + 1, c.dx, c.dy + 7)
      ..quadraticBezierTo(c.dx - 1, c.dy + 1, c.dx - 7, c.dy)
      ..quadraticBezierTo(c.dx - 1, c.dy - 1, c.dx, c.dy - 7)
      ..close();
    canvas.drawPath(
      star,
      Paint()..color = const Color(0xFF1F6FA3).withValues(alpha: .75),
    );
  }

  @override
  bool shouldRepaint(covariant _LuffyMapPainter oldDelegate) => false;
}

class _BaganPaperPainter extends CustomPainter {
  const _BaganPaperPainter();

  @override
  void paint(Canvas canvas, Size size) {
    final paper = (Offset.zero & size).deflate(3);
    final panel = Path()
      ..moveTo(paper.left + 11, paper.top)
      ..lineTo(paper.right - 11, paper.top)
      ..lineTo(paper.right - 11, paper.top + 4)
      ..lineTo(paper.right - 5, paper.top + 4)
      ..lineTo(paper.right - 5, paper.top + 9)
      ..lineTo(paper.right, paper.top + 9)
      ..lineTo(paper.right, paper.bottom - 9)
      ..lineTo(paper.right - 5, paper.bottom - 9)
      ..lineTo(paper.right - 5, paper.bottom - 4)
      ..lineTo(paper.right - 11, paper.bottom - 4)
      ..lineTo(paper.right - 11, paper.bottom)
      ..lineTo(paper.left + 11, paper.bottom)
      ..lineTo(paper.left + 11, paper.bottom - 4)
      ..lineTo(paper.left + 5, paper.bottom - 4)
      ..lineTo(paper.left + 5, paper.bottom - 9)
      ..lineTo(paper.left, paper.bottom - 9)
      ..lineTo(paper.left, paper.top + 9)
      ..lineTo(paper.left + 5, paper.top + 9)
      ..lineTo(paper.left + 5, paper.top + 4)
      ..lineTo(paper.left + 11, paper.top + 4)
      ..close();
    final paint = Paint()
      ..shader = const LinearGradient(
        begin: Alignment.topLeft,
        end: Alignment.bottomRight,
        colors: [Color(0xFFFCF0DB), Color(0xFFF5E8D0)],
      ).createShader(paper);
    canvas.drawShadow(panel, const Color(0x70492719), 2, false);
    canvas.drawPath(panel, paint);
    paint
      ..shader = null
      ..color = const Color(0xFFB78A5B)
      ..style = PaintingStyle.stroke
      ..strokeWidth = 1;
    canvas.drawPath(panel, paint);

    // Mirror the same brickwork at each corner, clear of the clock figures.
    const bricks = [
      Rect.fromLTWH(12, 0, 8, 5),
      Rect.fromLTWH(5, 0, 6, 5),
      Rect.fromLTWH(0, 5.5, 10, 5),
      Rect.fromLTWH(0, 11, 6, 5),
      Rect.fromLTWH(0, 16.5, 4, 4),
    ];
    paint.style = PaintingStyle.fill;
    for (final (corner, x, y) in [
      (paper.topLeft, 1.0, 1.0),
      (paper.topRight, -1.0, 1.0),
      (paper.bottomLeft, 1.0, -1.0),
      (paper.bottomRight, -1.0, -1.0),
    ]) {
      canvas.save();
      canvas.translate(corner.dx + x * 5, corner.dy + y * 4);
      canvas.scale(x, y);
      for (var index = 0; index < bricks.length; index++) {
        canvas.drawRect(
          bricks[index],
          paint
            ..color = index.isEven
                ? const Color(0xFFA64B2A)
                : const Color(0xFFC27048),
        );
      }
      canvas.restore();
    }
  }

  @override
  bool shouldRepaint(covariant _BaganPaperPainter oldDelegate) => false;
}

class _MandalayPaperPainter extends CustomPainter {
  const _MandalayPaperPainter();

  @override
  void paint(Canvas canvas, Size size) {
    final paper = (Offset.zero & size).deflate(2);
    final paint = Paint()
      ..shader = const LinearGradient(
        begin: Alignment.topLeft,
        end: Alignment.bottomRight,
        colors: [Color(0xFFFFF7E7), Color(0xFFF6EDD9)],
      ).createShader(paper);
    canvas.drawRect(paper, paint);
    paint
      ..shader = null
      ..style = PaintingStyle.stroke
      ..color = const Color(0xFFB28143)
      ..strokeWidth = 1;
    canvas.drawRect(paper, paint);
    canvas.drawRect(paper.deflate(3), paint..color = const Color(0xFFD5AB62));

    final carving = Path()
      ..moveTo(1, 24)
      ..cubicTo(4, 20, 4, 14, 8, 12)
      ..cubicTo(13, 9, 14, 17, 9, 18)
      ..quadraticBezierTo(7, 18, 7, 16)
      ..moveTo(1, 15)
      ..cubicTo(1, 9, 7, 4, 13, 4)
      ..cubicTo(17, 4, 19, 8, 16, 10)
      ..quadraticBezierTo(13, 12, 12, 8)
      ..moveTo(3, 6)
      ..cubicTo(8, 0, 13, 1, 19, 2)
      ..quadraticBezierTo(24, 3, 27, 1)
      ..moveTo(19, 5)
      ..quadraticBezierTo(23, 9, 27, 4);
    paint
      ..color = const Color(0xFFAD7834)
      ..strokeWidth = 1.35
      ..strokeCap = StrokeCap.round
      ..strokeJoin = StrokeJoin.round;
    canvas.save();
    canvas.translate(paper.left + 4, paper.top + 4);
    canvas.drawPath(carving, paint);
    canvas.restore();
    canvas.save();
    canvas.translate(paper.right - 4, paper.bottom - 4);
    canvas.rotate(math.pi);
    canvas.drawPath(carving, paint);
    canvas.restore();
  }

  @override
  bool shouldRepaint(covariant _MandalayPaperPainter oldDelegate) => false;
}

class _PaperNotePainter extends CustomPainter {
  const _PaperNotePainter();

  @override
  void paint(Canvas canvas, Size size) {
    final paint = Paint()..isAntiAlias = true;
    canvas.save();
    canvas.scale(size.width / 250, size.height / 120);
    final paper = Path()
      ..moveTo(7, 14)
      ..lineTo(30, 15)
      ..lineTo(52, 12)
      ..lineTo(74, 14)
      ..lineTo(98, 12)
      ..lineTo(120, 14)
      ..lineTo(140, 11)
      ..lineTo(160, 13)
      ..lineTo(183, 11)
      ..lineTo(204, 13)
      ..lineTo(223, 11)
      ..lineTo(244, 14)
      ..lineTo(242, 37)
      ..lineTo(244, 63)
      ..lineTo(242, 88)
      ..lineTo(244, 114)
      ..lineTo(221, 112)
      ..lineTo(200, 116)
      ..lineTo(179, 113)
      ..lineTo(157, 116)
      ..lineTo(135, 113)
      ..lineTo(112, 115)
      ..lineTo(92, 113)
      ..lineTo(71, 116)
      ..lineTo(51, 113)
      ..lineTo(28, 114)
      ..lineTo(7, 111)
      ..lineTo(9, 91)
      ..lineTo(6, 65)
      ..lineTo(8, 41)
      ..close();
    canvas.drawShadow(paper, _plum.withValues(alpha: 0.30), 3, false);
    canvas.drawPath(paper, paint..color = const Color(0xFFFFF0E6));
    final underline = Path()
      ..moveTo(83, 106)
      ..quadraticBezierTo(116, 100, 158, 101)
      ..lineTo(146, 105)
      ..lineTo(171, 104);
    canvas.drawPath(
      underline,
      paint
        ..color = const Color(0xFFB0A0BA)
        ..style = PaintingStyle.stroke
        ..strokeCap = StrokeCap.round
        ..strokeWidth = 1.7,
    );
    canvas.restore();
    paint.style = PaintingStyle.fill;

    canvas.save();
    canvas.translate(16, 16);
    canvas.rotate(-0.28);
    final tape = RRect.fromLTRBR(0, -7, 54, 8, const Radius.circular(2));
    canvas.drawRRect(tape, paint..color = const Color(0xFFF2BDC7));
    canvas.clipRRect(tape);
    paint.color = const Color(0x55FFF0FA);
    canvas.drawRect(const Rect.fromLTWH(0, -5, 54, 3), paint);
    canvas.drawRect(const Rect.fromLTWH(0, 2, 54, 3), paint);
    for (var x = 2.0; x < 54; x += 8) {
      canvas.drawRect(Rect.fromLTWH(x, -7, 3, 15), paint);
    }
    canvas.restore();

    canvas.save();
    canvas.translate(size.width - 32, size.height - 15);
    canvas.rotate(-math.pi / 4);
    final pencil = Path()
      ..moveTo(0, 0)
      ..lineTo(6, -3)
      ..lineTo(26, -3)
      ..quadraticBezierTo(31, 0, 26, 3)
      ..lineTo(6, 3)
      ..close();
    canvas.drawPath(pencil, paint..color = const Color(0xFFFFD299));
    canvas.drawRect(
      const Rect.fromLTWH(23, -3, 4, 6),
      paint..color = const Color(0xFFF2BDC7),
    );
    canvas.drawPath(
      pencil,
      paint
        ..color = _plum
        ..style = PaintingStyle.stroke
        ..strokeJoin = StrokeJoin.round
        ..strokeWidth = 1.3,
    );
    canvas.restore();
  }

  @override
  bool shouldRepaint(covariant _PaperNotePainter oldDelegate) => false;
}
