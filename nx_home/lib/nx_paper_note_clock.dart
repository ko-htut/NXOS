import 'dart:math' as math;

import 'package:flutter/material.dart';

const _plum = Color(0xFF2D264C);

/// The erosensi face for the existing NX Clock card.
class NxPaperNoteClock extends StatelessWidget {
  const NxPaperNoteClock({
    super.key,
    required this.time,
    required this.date,
    required this.myanmar,
    this.onTap,
  });

  final String time;
  final String date;
  final bool myanmar;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) => Center(
    child: SizedBox(
      width: 250,
      child: CustomPaint(
        painter: const _PaperNotePainter(),
        child: Material(
          color: Colors.transparent,
          child: InkWell(
            onTap: onTap,
            borderRadius: BorderRadius.circular(14),
            child: Padding(
              padding: const EdgeInsets.fromLTRB(24, 23, 24, 24),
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
                        color: _plum,
                        fontFamily: myanmar ? null : 'cursive',
                        fontSize: myanmar ? 42 : 51,
                        height: myanmar ? 1.5 : 1.14,
                        fontStyle: myanmar
                            ? FontStyle.normal
                            : FontStyle.italic,
                        fontWeight: FontWeight.w600,
                        fontFeatures: const [FontFeature.tabularFigures()],
                      ),
                    ),
                  ),
                  Text(
                    date,
                    textAlign: TextAlign.center,
                    style: const TextStyle(
                      color: Color(0xFF675369),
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
