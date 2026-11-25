import 'dart:math' as math;

import 'package:flutter/material.dart';

const _plum = Color(0xFF2D264C);

enum NxPaperClockStyle { erosensi, mandalay, bagan }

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
                              : (isNote ? 'cursive' : 'serif'),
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
