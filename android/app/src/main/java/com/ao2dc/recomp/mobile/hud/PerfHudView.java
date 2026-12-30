package com.ao2dc.recomp.mobile.hud;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

import java.util.Locale;

/**
 * Sleek single-line tactical telemetry strip docked right beside [Skull ☰ AO2] at top-left:
 *   60 FPS · 16.6ms · 58°C · TURNIP
 *
 * Replaces the bulky corner box with a low-profile chamfered gunmetal strip matching k1pk3x.jpg.
 */
public final class PerfHudView extends View {

    private float fps = 0f;
    private float frameMs = 0f;
    private float socTempC = -1f;
    private int targetFps = 30;
    private String driverTag = "TURNIP";

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path platePath = new Path();

    public PerfHudView(Context context) {
        super(context);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setColor(0xAA4E5E73);
        textPaint.setTypeface(Typeface.MONOSPACE);
        textPaint.setFakeBoldText(true);
    }

    public void configure(int targetFps, String driverTag) {
        this.targetFps = Math.max(20, targetFps);
        if (driverTag != null && !driverTag.isEmpty()) {
            this.driverTag = driverTag;
        }
        invalidate();
    }

    public void updateTelemetry(float fps, float frameMs, float low1PctFps, float socTempC) {
        this.fps = fps;
        this.frameMs = frameMs;
        this.socTempC = socTempC;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float d = getResources().getDisplayMetrics().density;
        setMeasuredDimension(Math.round(238 * d), Math.round(28 * d));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float d = getResources().getDisplayMetrics().density;
        float c = 6f * d;

        platePath.reset();
        platePath.moveTo(1f * d, 1f * d);
        platePath.lineTo(w - c, 1f * d);
        platePath.lineTo(w - 1f * d, c);
        platePath.lineTo(w - 1f * d, h - 1f * d);
        platePath.lineTo(c, h - 1f * d);
        platePath.lineTo(1f * d, h - c);
        platePath.close();

        bgPaint.setShader(new LinearGradient(0, 0, 0, h, 0xCC1A212C, 0xCC0D1117, Shader.TileMode.CLAMP));
        canvas.drawPath(platePath, bgPaint);
        bgPaint.setShader(null);

        borderPaint.setStrokeWidth(1.2f * d);
        canvas.drawPath(platePath, borderPaint);

        int fpsColor;
        if (fps <= 0.1f) {
            fpsColor = 0xFF9AA6B8;
        } else if (fps >= targetFps * 0.88f) {
            fpsColor = 0xFF4CE088;
        } else if (fps >= targetFps * 0.65f) {
            fpsColor = 0xFFF5A623;
        } else {
            fpsColor = 0xFFFF5252;
        }

        // Status pulse dot
        dotPaint.setColor(fpsColor);
        canvas.drawCircle(10f * d, h * 0.5f, 3f * d, dotPaint);

        textPaint.setTextSize(9.5f * d);
        float baseY = h * 0.5f + 3.4f * d;
        float x = 18f * d;

        String fpsStr = String.format(Locale.US, "%.0f FPS", fps);
        textPaint.setColor(fpsColor);
        canvas.drawText(fpsStr, x, baseY, textPaint);
        x += textPaint.measureText(fpsStr) + 6f * d;

        String midStr = String.format(Locale.US, "· %.1fms · ", frameMs);
        textPaint.setColor(0xFFCBD5E1);
        canvas.drawText(midStr, x, baseY, textPaint);
        x += textPaint.measureText(midStr);

        String tempStr = socTempC > 0f ? String.format(Locale.US, "%.0f°C", socTempC) : "--°C";
        textPaint.setColor(socTempC >= 70f ? 0xFFFF5252 : (socTempC >= 55f ? 0xFFF5A623 : 0xFFA7F3D0));
        canvas.drawText(tempStr, x, baseY, textPaint);
        x += textPaint.measureText(tempStr) + 6f * d;

        textPaint.setColor(0xFFFFC966);
        canvas.drawText("· " + driverTag, x, baseY, textPaint);
    }
}
