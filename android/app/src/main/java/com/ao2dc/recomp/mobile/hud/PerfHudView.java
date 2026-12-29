package com.ao2dc.recomp.mobile.hud;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

import java.util.Locale;

/**
 * Compact tactical performance telemetry overlay displaying real-time FPS, 1% Low FPS,
 * frame-time sparkline, SoC temperature, and active Vulkan GPU badge.
 */
public final class PerfHudView extends View {

    private static final int GRAPH_SAMPLES = 40;
    private final float[] frameMsRing = new float[GRAPH_SAMPLES];
    private int ringHead = 0;

    private float fps = 0f;
    private float frameMs = 0f;
    private float low1PctFps = 0f;
    private float socTempC = -1f;
    private int targetFps = 30;
    private String gpuTag = "VULKAN";

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint graphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF boxRect = new RectF();

    public PerfHudView(Context context) {
        super(context);
        bgPaint.setColor(0xC20C0F14);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(2f);
        borderPaint.setColor(0x99F2A92C);
        textPaint.setTypeface(Typeface.MONOSPACE);
        textPaint.setTextSize(26f);
        textPaint.setColor(0xFFF3F5F8);
        graphPaint.setStrokeWidth(2.4f);
        graphPaint.setStyle(Paint.Style.STROKE);
    }

    public void configure(int targetFps, String gpuTag) {
        this.targetFps = Math.max(20, targetFps);
        this.gpuTag = gpuTag != null ? gpuTag : "VULKAN";
        invalidate();
    }

    public void updateTelemetry(float fps, float frameMs, float low1PctFps, float socTempC) {
        this.fps = fps;
        this.frameMs = frameMs;
        this.low1PctFps = low1PctFps;
        this.socTempC = socTempC;
        frameMsRing[ringHead] = Math.max(1f, Math.min(60f, frameMs));
        ringHead = (ringHead + 1) % GRAPH_SAMPLES;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float d = getResources().getDisplayMetrics().density;
        setMeasuredDimension(Math.round(215 * d), Math.round(58 * d));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float d = getResources().getDisplayMetrics().density;

        boxRect.set(2, 2, w - 2, h - 2);
        canvas.drawRoundRect(boxRect, 8 * d, 8 * d, bgPaint);
        canvas.drawRoundRect(boxRect, 8 * d, 8 * d, borderPaint);

        int fpsColor;
        if (fps <= 0.1f) {
            fpsColor = 0xFF9AA6B8;
        } else if (fps >= targetFps * 0.90f) {
            fpsColor = 0xFF32D27A;
        } else if (fps >= targetFps * 0.72f) {
            fpsColor = 0xFFF2A92C;
        } else {
            fpsColor = 0xFFE53232;
        }

        textPaint.setTextSize(11f * d);
        textPaint.setColor(fpsColor);
        String line1 = String.format(Locale.US, "%.1f FPS  1%%:%.0f  %.1fms",
                fps, low1PctFps, frameMs);
        canvas.drawText(line1, 8 * d, 16 * d, textPaint);

        textPaint.setTextSize(9.5f * d);
        textPaint.setColor(socTempC >= 46f ? 0xFFE53232 : 0xFFA4B0C2);
        String tempStr = socTempC > 0f ? String.format(Locale.US, "%.1f°C", socTempC) : "--°C";
        String line2 = gpuTag + "  •  " + tempStr;
        canvas.drawText(line2, 8 * d, 30 * d, textPaint);

        // Mini frame-time sparkline
        float gLeft = 8 * d;
        float gRight = w - 8 * d;
        float gTop = 35 * d;
        float gBot = h - 5 * d;
        float stepX = (gRight - gLeft) / (GRAPH_SAMPLES - 1);
        graphPaint.setColor(fpsColor);

        float prevX = gLeft;
        float prevY = gBot;
        for (int i = 0; i < GRAPH_SAMPLES; i++) {
            int idx = (ringHead + i) % GRAPH_SAMPLES;
            float ms = frameMsRing[idx];
            float norm = Math.min(1f, ms / 50f);
            float x = gLeft + i * stepX;
            float y = gBot - norm * (gBot - gTop);
            if (i > 0) {
                canvas.drawLine(prevX, prevY, x, y, graphPaint);
            }
            prevX = x;
            prevY = y;
        }
    }
}
