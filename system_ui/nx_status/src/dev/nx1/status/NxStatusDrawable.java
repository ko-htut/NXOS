package dev.nx1.status;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

/** A passive, SDK-only combined battery/Wi-Fi/selected-cellular glyph. */
public final class NxStatusDrawable extends Drawable {
    public static final class Palette {
        public static final Palette DARK_BACKGROUND =
                new Palette(0xFFFFFFFF, 0x40FFFFFF, 0xFFFFCE81);
        public static final Palette LIGHT_BACKGROUND =
                new Palette(0xFF29443A, 0x4029443A, 0xFF9C4818);
        public final int foreground;
        public final int track;
        public final int warning;

        public Palette(int foreground, int track, int warning) {
            this.foreground = foreground;
            this.track = track;
            this.warning = warning;
        }
    }

    private static final float SIZE = 32f;
    private static final RectF RING = new RectF(3f, 2f, 29f, 28f);
    private static final float[] DOT_X = {11f, 14.3f, 17.6f, 20.9f};

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final DashPathEffect unknownDashes = new DashPathEffect(new float[]{1.6f, 2.2f}, 0);
    private NxStatusState status;
    private Palette palette = Palette.DARK_BACKGROUND;
    private int drawableAlpha = 255;
    private ColorFilter colorFilter;

    /** Callers should set density-scaled bounds; the coordinate space itself is 32 units. */
    public NxStatusDrawable(NxStatusState status) {
        if (status == null) throw new NullPointerException("status");
        this.status = status;
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
    }

    /** Supply on the owning View/UI thread. No polling, animation, or service is started. */
    public void setStatus(NxStatusState status) {
        if (status == null) throw new NullPointerException("status");
        if (!status.equals(this.status)) {
            this.status = status;
            invalidateSelf();
        }
    }

    public NxStatusState getStatus() { return status; }

    public void setPalette(Palette palette) {
        if (palette == null) throw new NullPointerException("palette");
        this.palette = palette;
        invalidateSelf();
    }

    public void setLightBackground(boolean lightBackground) {
        setPalette(lightBackground ? Palette.LIGHT_BACKGROUND : Palette.DARK_BACKGROUND);
    }

    /** Monochrome tint suitable for SystemUI's actual dark-area tint callbacks. */
    public void setColor(int color) {
        int trackAlpha = Math.round(Color.alpha(color) * 0.25f);
        setPalette(new Palette(color, (color & 0x00FFFFFF) | (trackAlpha << 24), color));
    }

    @Override public void setTint(int tintColor) { setColor(tintColor); }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        if (b.isEmpty() || drawableAlpha == 0) return;
        float scale = Math.min(b.width(), b.height()) / SIZE;
        int save = canvas.save();
        canvas.translate(b.exactCenterX() - SIZE * scale / 2,
                b.exactCenterY() - SIZE * scale / 2);
        canvas.scale(scale, scale);
        drawBattery(canvas);
        drawWifi(canvas);
        drawCellular(canvas);
        if (status.charging) drawCharging(canvas);
        canvas.restoreToCount(save);
    }

    /** Battery ring stroke: 0.2 thicker than the 1.8 Wi-Fi marks so the level reads first. */
    private static final float RING_STROKE = 2.0f;

    /**
     * NX level colours for the filled ring. Light variants sit on dark backgrounds (white icons),
     * deeper variants on light backgrounds (ink icons), so both keep contrast.
     */
    static int levelColor(int percent, boolean charging, boolean onDarkBackground) {
        if (charging) return onDarkBackground ? 0xFF5FD69A : 0xFF1F8A55;   // NX mint
        if (percent > 50) return onDarkBackground ? 0xFF6FD3A0 : 0xFF216B48; // NX green
        if (percent > 30) return onDarkBackground ? 0xFFF6C85F : 0xFFA86F00; // butter / amber
        if (percent > 15) return onDarkBackground ? 0xFFF59A5B : 0xFFB8541A; // peach / orange
        return onDarkBackground ? 0xFFFF6B6B : 0xFFC62828;                   // red
    }

    private boolean onDarkBackground() {
        int c = palette.foreground;
        double l = 0.2126 * Color.red(c) + 0.7152 * Color.green(c) + 0.0722 * Color.blue(c);
        return l > 140;
    }

    private void drawBattery(Canvas canvas) {
        stroke(palette.track, RING_STROKE);
        canvas.drawArc(RING, 140f, 260f, false, paint);
        stroke(status.batteryPercent >= 0
                ? levelColor(status.batteryPercent, status.charging, onDarkBackground())
                : palette.foreground, RING_STROKE);
        if (status.batteryPercent == -1) {
            paint.setPathEffect(unknownDashes);
            canvas.drawArc(RING, 140f, 260f, false, paint);
            paint.setPathEffect(null);
        } else if (status.batteryPercent > 0) {
            canvas.drawArc(RING, 140f, 260f * status.batteryPercent / 100f, false, paint);
        }
    }

    private void drawWifi(Canvas canvas) {
        if (status.wifiConnected || status.dataType == null) {
            // Wi-Fi track arcs; skipped when the centre shows the mobile data label instead.
            stroke(palette.track, 1.8f);
            wifiArc(canvas, 0);
            wifiArc(canvas, 1);
            wifiArc(canvas, 2);
        }
        if (status.wifiConnected) {
            // Level 0 is no lit marks; level 1 lights the dot, then each of three arcs.
            if (status.wifiSignalKnown) {
                stroke(palette.foreground, 1.8f);
                if (status.wifiLevel >= 2) wifiArc(canvas, 0);
                if (status.wifiLevel >= 3) wifiArc(canvas, 1);
                if (status.wifiLevel >= 4) wifiArc(canvas, 2);
                fill(status.wifiLevel >= 1 ? palette.foreground : palette.track);
            } else {
                stroke(palette.foreground, 0.75f);
            }
            canvas.drawCircle(16f, 20f, 1.25f, paint);
            if (!status.wifiSignalKnown) drawQuestion(canvas, 25.2f, 12f);
            if (!status.wifiValidated) {
                // Connected is not a claim of validated Internet access.
                stroke(palette.warning, 1.25f);
                canvas.drawLine(7f, 18.4f, 7f, 20.4f, paint);
                fill(palette.warning);
                canvas.drawCircle(7f, 22f, 0.65f, paint);
            }
        } else if (status.dataType != null) {
            // On mobile data the ring's centre names the network instead of a crossed-out Wi-Fi.
            fill(palette.foreground);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(status.dataType.length() > 1 ? 8.5f : 9.5f);
            canvas.drawText(status.dataType, 16f, 18.6f, paint);
        } else {
            fill(palette.track);
            canvas.drawCircle(16f, 20f, 1.25f, paint);
            stroke(palette.foreground, 1.3f);
            canvas.drawLine(10.3f, 21.7f, 21.7f, 12.7f, paint);
        }
    }

    private void wifiArc(Canvas canvas, int arc) {
        path.reset();
        if (arc == 0) {
            path.moveTo(13f, 17f);
            path.quadTo(16f, 14.3f, 19f, 17f);
        } else if (arc == 1) {
            path.moveTo(10.5f, 14.5f);
            path.quadTo(16f, 9.7f, 21.5f, 14.5f);
        } else {
            path.moveTo(8f, 12f);
            path.quadTo(16f, 5f, 24f, 12f);
        }
        canvas.drawPath(path, paint);
    }

    private void drawCellular(Canvas canvas) {
        if (!status.simPresent) {
            stroke(palette.foreground, 1.25f);
            canvas.drawLine(14.5f, 25.5f, 17.5f, 28.5f, paint);
            canvas.drawLine(17.5f, 25.5f, 14.5f, 28.5f, paint);
            return;
        }
        for (int i = 0; i < DOT_X.length; i++) {
            if (!status.signalKnown) {
                stroke(palette.foreground, 0.65f);
            } else {
                fill(i < status.simLevel ? palette.foreground : palette.track);
            }
            canvas.drawCircle(DOT_X[i], 27f, 1f, paint);
        }
        if (!status.signalKnown) {
            drawQuestion(canvas, 25f, 28.5f);
        } else if (status.roaming) {
            fill(palette.foreground);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(4.8f);
            canvas.drawText("R", 25.2f, 28.7f, paint);
        }
    }

    private void drawQuestion(Canvas canvas, float x, float baseline) {
        fill(palette.foreground);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(4.5f);
        canvas.drawText("?", x, baseline, paint);
    }

    private void drawCharging(Canvas canvas) {
        fill(palette.foreground);
        path.reset();
        path.moveTo(26.2f, 15.2f);
        path.lineTo(23.7f, 18.7f);
        path.lineTo(25.3f, 18.7f);
        path.lineTo(24.7f, 21.4f);
        path.lineTo(27.2f, 17.8f);
        path.lineTo(25.7f, 17.8f);
        path.close();
        canvas.drawPath(path, paint);
    }

    private void stroke(int color, float width) {
        prepare(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
    }

    private void fill(int color) {
        prepare(color);
        paint.setStyle(Paint.Style.FILL);
    }

    private void prepare(int color) {
        paint.setPathEffect(null);
        paint.setColor(color);
        paint.setAlpha(Math.round(Color.alpha(color) * drawableAlpha / 255f));
        paint.setColorFilter(colorFilter);
    }

    @Override public void setAlpha(int alpha) {
        if (alpha < 0 || alpha > 255) throw new IllegalArgumentException("alpha must be 0..255");
        drawableAlpha = alpha;
        invalidateSelf();
    }

    @Override public int getAlpha() { return drawableAlpha; }
    @Override public void setColorFilter(ColorFilter filter) {
        colorFilter = filter;
        invalidateSelf();
    }
    @Override public ColorFilter getColorFilter() { return colorFilter; }
    @SuppressWarnings("deprecation")
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public int getIntrinsicWidth() { return 32; }
    @Override public int getIntrinsicHeight() { return 32; }
}
