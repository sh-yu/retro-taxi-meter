package io.github.shyu.retrotaxi;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.Locale;

@SuppressLint("ViewConstructor") // Constructed in code with a live meter and theme.
final class MeterDisplay extends View {
    private static final Typeface BOLD = Typeface.create("sans-serif-condensed", Typeface.BOLD);
    private static final Typeface NORMAL = Typeface.create("sans-serif", Typeface.NORMAL);
    private static final Typeface MONO = Typeface.create("monospace", Typeface.BOLD);
    private static final int[] DIGITS = {63,6,91,79,102,109,125,7,127,111};
    private static final float[][] SEGMENTS = {
        {5,1,25,1,29,5,25,9,5,9,1,5}, {25,10,29,6,33,10,33,26,29,30,25,26},
        {25,36,29,32,33,36,33,52,29,56,25,52}, {5,53,25,53,29,57,25,61,5,61,1,57},
        {-3,36,1,32,5,36,5,52,1,56,-3,52}, {-3,10,1,6,5,10,5,26,1,30,-3,26},
        {5,27,25,27,29,31,25,35,5,35,1,31}
    };
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final Era era;
    private final Meter meter;
    private Shader base, bloom, reflection;
    private long lastFrame;
    private double gait;

    private boolean vfd() { return era != Era.TENS; }

    MeterDisplay(Context context, Meter meter, Era era) {
        super(context);
        this.era = era; this.meter = meter;
        if (vfd()) setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        if (w <= 0 || h <= 0) return;
        base = new LinearGradient(0, 0, 0, h, new int[]{0xff04090e, era.glass, 0xff03070c},
                new float[]{0, .55f, 1}, Shader.TileMode.CLAMP);
        bloom = new RadialGradient(w * .58f, h * .47f, w * .64f,
                new int[]{withAlpha(era.digits, 45), withAlpha(era.accent, 14), Color.TRANSPARENT},
                new float[]{0, .48f, 1}, Shader.TileMode.CLAMP);
        reflection = new LinearGradient(w * .05f, 0, w * .6f, h * .75f,
                new int[]{0x1effffff, 0x06ffffff, 0x00ffffff}, new float[]{0, .38f, 1}, Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float s = Math.min(w / 318f, h / 194f), width = w / s;
        float r = 9 * s;
        rounded(c, 0, 0, w, h, r, 0xff06090d);
        rect.set(s, s, w - s, h - s);
        paint.setColor(Color.WHITE); paint.setShader(base); c.drawRoundRect(rect, r, r, paint);
        if (vfd()) {
            paint.setShader(bloom); c.drawRoundRect(rect, r, r, paint);
            paint.setShader(null); paint.setColor(0x09000000);
            for (float y = 5 * s; y < h - 5 * s; y += 3 * s) c.drawRect(5 * s, y, w - 5 * s, y + s, paint);
        }
        paint.setShader(reflection); paint.setColor(Color.WHITE); c.drawRoundRect(rect, r, r, paint);
        paint.setShader(null); paint.setColor(withAlpha(era.digits, 90));
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(s); c.drawRoundRect(rect, r, r, paint);
        paint.setStyle(Paint.Style.FILL);

        c.save(); c.translate(0, (h - 194 * s) / 2); c.scale(s, s);
        rounded(c, 14, 12, 74, 36, 5, withAlpha(era.accent, 40));
        type(c, Meter.LABELS[meter.visibleMode()], 44, 29, 13, era.accent, BOLD, Paint.Align.CENTER, false);
        String speed = meter.active && !meter.hasFix ? "— km/h" : String.format(Locale.US, "%.1f km/h", meter.kmh);
        type(c, speed, width - 15, 29, 14, era.accent, MONO, Paint.Align.RIGHT, true);
        type(c, "미터 요금", 15, 58, 12, era.digits, BOLD, Paint.Align.LEFT, false);
        int total = meter.total();
        if (era == Era.TENS) {
            type(c, String.format(Locale.US, "%,d", total), width - 49, 115, total > 99999 ? 51 : 68,
                    era.digits, BOLD, Paint.Align.RIGHT, true);
        } else drawNumber(c, Integer.toString(total), width - 49, 64, total > 99999 ? .72f : .82f);
        type(c, "원", width - 16, 112, 17, era.digits, BOLD, Paint.Align.RIGHT, true);
        rect.set(14, 127, width - 14, 128);
        paint.setColor(withAlpha(era.digits, 58)); c.drawRect(rect, paint);

        int secondary = era == Era.TENS ? 0xffdfb6ff : era.accent;
        type(c, "주행 거리", 15, 152, 12, secondary, BOLD, Paint.Align.LEFT, false);
        type(c, String.format(Locale.US, "%.2f km", meter.meters / 1000.0), 15, 174, 16, secondary, MONO, Paint.Align.LEFT, true);
        type(c, "경과 시간", width - 15, 152, 12, era.accent, BOLD, Paint.Align.RIGHT, false);
        int seconds = (int)meter.seconds;
        type(c, String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60), width - 15, 174,
                16, era.accent, MONO, Paint.Align.RIGHT, true);
        drawHorse(c, width / 2 - 25, 142);
        c.restore();
    }

    private void drawNumber(Canvas c, String number, float end, float y, float scale) {
        int columns = Math.max(5, number.length());
        int padding = columns - number.length();
        c.save(); c.translate(end - columns * 41 * scale, y); c.scale(scale, scale);
        for (int i = 0; i < columns; i++) {
            int mask = i < padding ? 0 : DIGITS[number.charAt(i - padding) - '0'];
            for (int j = 0; j < 7; j++) {
                boolean on = (mask & (1 << j)) != 0;
                float[] p = SEGMENTS[j];
                path.rewind(); path.moveTo(p[0], p[1]);
                for (int k = 2; k < p.length; k += 2) path.lineTo(p[k], p[k + 1]);
                path.close();
                paint.setColor(on ? era.digits : withAlpha(era.digits, 24));
                if (on && vfd()) paint.setShadowLayer(era == Era.NOUGHTS ? 5f : 4f, 0, 0, era.digits);
                c.drawPath(path, paint); paint.clearShadowLayer();
            }
            c.translate(41, 0);
        }
        c.restore();
    }

    private void drawHorse(Canvas c, float x, float y) {
        boolean moving = meter.active && meter.hasFix && meter.kmh >= 1.2;
        long now = SystemClock.uptimeMillis();
        if (moving) {
            double cyclesPerSecond = .85 + Math.min(meter.kmh, 110) * .022;
            if (lastFrame != 0) gait = (gait + Math.min(now - lastFrame, 90) * .001 * cyclesPerSecond * Math.PI * 2) % (Math.PI * 2);
            lastFrame = now; postInvalidateDelayed(40);
        } else { lastFrame = 0; gait = 0; }
        float bounce = moving ? (float)(Math.cos(gait * 2) * 1.15) : 0;
        c.save(); c.translate(x, y + bounce);
        paint.setColor(era.accent); paint.setStrokeWidth(1.65f);
        paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeJoin(Paint.Join.ROUND); paint.setStyle(Paint.Style.STROKE);
        if (vfd()) paint.setShadowLayer(3f, 0, 0, withAlpha(era.accent, 205));

        // Offset fore and hind legs for a recognizable gallop rather than sliding the whole icon.
        horseLeg(c, 13, 22, false, moving ? gait + 2.4 : 0, moving);
        horseLeg(c, 33, 22, true, moving ? gait + 1.8 : 0, moving);
        path.rewind(); path.moveTo(10, 15);
        path.cubicTo(4, 13, 5, 24, 0, 23);
        path.moveTo(9, 19); path.cubicTo(10, 13, 15, 11, 21, 12);
        path.cubicTo(26, 13, 31, 13, 34, 10); path.lineTo(38, 5);
        path.lineTo(38, 1); path.lineTo(41, 4); path.lineTo(43, 1); path.lineTo(43, 6);
        path.lineTo(49, 11); path.lineTo(48, 14); path.lineTo(43, 13); path.lineTo(40, 12);
        path.cubicTo(39, 19, 36, 24, 31, 24); path.lineTo(17, 23); path.cubicTo(12, 24, 10, 22, 9, 19);
        c.drawPath(path, paint);
        horseLeg(c, 16, 23, false, gait, moving);
        horseLeg(c, 35, 22, true, gait + .95, moving);
        paint.setStyle(Paint.Style.FILL); c.drawCircle(43, 8, .9f, paint); paint.clearShadowLayer();
        paint.setStrokeCap(Paint.Cap.BUTT); paint.setStrokeJoin(Paint.Join.MITER); c.restore();
    }

    private void horseLeg(Canvas c, float x, float y, boolean front, double phase, boolean moving) {
        float swing = moving ? (float)Math.sin(phase) * 8f : (front ? 1.5f : -1.5f);
        float lift = moving ? Math.max(0, (float)Math.cos(phase)) * 4.5f : 0;
        path.rewind(); path.moveTo(x, y);
        path.lineTo(x + swing * .65f + (front ? 1 : -2), y + 5 - lift * .35f);
        path.lineTo(x + swing, y + 11 - lift);
        path.rLineTo(2.4f, 0); c.drawPath(path, paint);
    }

    private void rounded(Canvas c, float left, float top, float right, float bottom, float r, int color) {
        rect.set(left, top, right, bottom); paint.setColor(color); c.drawRoundRect(rect, r, r, paint);
    }

    private void type(Canvas c, String value, float x, float y, float size, int color, Typeface font,
                      Paint.Align align, boolean glow) {
        paint.setTypeface(font == null ? NORMAL : font); paint.setTextSize(size); paint.setTextAlign(align);
        paint.setColor(color);
        if (glow && vfd()) paint.setShadowLayer(size > 30 ? 8f : 3f, 0, 0, withAlpha(color, 170));
        c.drawText(value, x, y, paint); paint.clearShadowLayer();
    }

    private static int withAlpha(int color, int alpha) { return (color & 0x00ffffff) | (alpha << 24); }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        String speed = meter.active && !meter.hasFix ? ", GPS 신호 대기" : String.format(Locale.KOREA, ", 속도 %.1f킬로미터 매시", meter.kmh);
        info.setContentDescription(Meter.LABELS[meter.visibleMode()] + ", 요금 " + meter.total() + "원" + speed);
    }
}
