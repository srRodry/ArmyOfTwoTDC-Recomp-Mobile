package com.ao2dc.recomp.mobile.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.util.Locale;

/**
 * Custom Canvas widgets for the Army of Two: The Devil's Cartel tactical UI:
 *   - TacticalBackdropView: smoky dark combat atmosphere + subtle operative silhouettes + grid
 *   - TacticalPulseView: live emerald ECG pulse waveform inside "PRONTO PARA OPERAÇÃO"
 *   - TacticalLedSliderView: segmented amber LED-bar slider for the in-game Tactical Console
 *   - TacticalFrametimeView: real-time green frametime graph + telemetry readout
 */
public final class TacticalWidgets {

    private TacticalWidgets() {}

    /** Atmospheric dark gunmetal + warm ember battlefield background for the Tactical Launcher. */
    public static final class TacticalBackdropView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint silhouettePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path silhouette = new Path();

        public TacticalBackdropView(Context context) {
            super(context);
            init();
        }

        public TacticalBackdropView(Context context, AttributeSet attrs) {
            super(context, attrs);
            init();
        }

        private void init() {
            gridPaint.setColor(0x14A4B0C2);
            gridPaint.setStrokeWidth(1f);
            silhouettePaint.setStyle(Paint.Style.FILL);
        }

        @Override
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;

            // Base obsidian-carbon gradient
            paint.setShader(new LinearGradient(0, 0, 0, h,
                    0xFF0E1218, 0xFF090B0E, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, paint);

            // Warm Mexican-cartel ember / dust radial glow behind center operatives
            paint.setShader(new RadialGradient(
                    w * 0.50f, h * 0.44f, Math.max(w, h) * 0.56f,
                    new int[]{0x42A8601C, 0x22543112, 0x00090B0E},
                    new float[]{0f, 0.48f, 1f},
                    Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, paint);
            paint.setShader(null);

            // Subtle dual masked-operative silhouettes (Alpha & Bravo) in background center
            drawOperativeSilhouette(c, w * 0.37f, h * 0.24f, h * 0.92f, 0x2C171E26);
            drawOperativeSilhouette(c, w * 0.61f, h * 0.16f, h * 1.02f, 0x3612171F);

            // Subtle tactical HUD grid lines
            float step = Math.max(44f, h / 9f);
            for (float x = step; x < w; x += step) {
                c.drawLine(x, 0, x, h, gridPaint);
            }
            for (float y = step; y < h; y += step) {
                c.drawLine(0, y, w, y, gridPaint);
            }

            // Soft outer vignette to frame the cockpit cleanly
            paint.setShader(new RadialGradient(
                    w * 0.5f, h * 0.5f, Math.max(w, h) * 0.66f,
                    new int[]{0x00000000, 0x8806080B},
                    new float[]{0.55f, 1f},
                    Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
        }

        private void drawOperativeSilhouette(Canvas c, float cx, float headTopY, float scaleH, int col) {
            silhouettePaint.setColor(col);
            float headR = scaleH * 0.088f;
            float headCy = headTopY + headR;
            c.drawCircle(cx, headCy, headR, silhouettePaint);

            silhouette.reset();
            silhouette.moveTo(cx - headR * 2.5f, headCy + headR * 1.85f);
            silhouette.lineTo(cx - headR * 1.45f, headCy + headR * 1.05f);
            silhouette.lineTo(cx + headR * 1.45f, headCy + headR * 1.05f);
            silhouette.lineTo(cx + headR * 2.5f, headCy + headR * 1.85f);
            silhouette.lineTo(cx + headR * 2.2f, headTopY + scaleH);
            silhouette.lineTo(cx - headR * 2.2f, headTopY + scaleH);
            silhouette.close();
            c.drawPath(silhouette, silhouettePaint);

            // Subtle skull-mask visor gleam
            silhouettePaint.setColor(0x18D8E4F2);
            c.drawCircle(cx - headR * 0.30f, headCy - headR * 0.04f, headR * 0.18f, silhouettePaint);
            c.drawCircle(cx + headR * 0.30f, headCy - headR * 0.04f, headR * 0.18f, silhouettePaint);
        }
    }

    /** Emerald ECG readiness pulse waveform shown on the right of "PRONTO PARA OPERAÇÃO". */
    public static final class TacticalPulseView extends View {
        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path wave = new Path();
        private int accentColor = 0xFF56F08A;

        public TacticalPulseView(Context context) {
            super(context);
            init();
        }

        public TacticalPulseView(Context context, AttributeSet attrs) {
            super(context, attrs);
            init();
        }

        private void init() {
            float d = getResources().getDisplayMetrics().density;
            gridPaint.setColor(0x1F56F08A);
            gridPaint.setStrokeWidth(0.9f * d);
            glowPaint.setStyle(Paint.Style.STROKE);
            glowPaint.setStrokeWidth(4.5f * d);
            glowPaint.setStrokeCap(Paint.Cap.ROUND);
            glowPaint.setStrokeJoin(Paint.Join.ROUND);
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(1.8f * d);
            linePaint.setStrokeCap(Paint.Cap.ROUND);
            linePaint.setStrokeJoin(Paint.Join.ROUND);
        }

        public void setAccentColor(int color) {
            this.accentColor = color;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            float w = getWidth();
            float h = getHeight();
            if (w <= 8f || h <= 8f) return;

            gridPaint.setColor((accentColor & 0x00FFFFFF) | 0x22000000);
            float step = h / 4f;
            for (float y = step; y < h; y += step) {
                c.drawLine(0, y, w, y, gridPaint);
            }
            for (float x = step; x < w; x += step) {
                c.drawLine(x, 0, x, h, gridPaint);
            }

            float mid = h * 0.56f;
            float amp = h * 0.38f;
            wave.reset();
            wave.moveTo(0, mid);
            wave.lineTo(w * 0.24f, mid);
            wave.lineTo(w * 0.31f, mid - amp * 0.26f);
            wave.lineTo(w * 0.37f, mid + amp * 0.18f);
            wave.lineTo(w * 0.44f, mid - amp * 0.96f);
            wave.lineTo(w * 0.51f, mid + amp * 0.72f);
            wave.lineTo(w * 0.58f, mid - amp * 0.44f);
            wave.lineTo(w * 0.65f, mid + amp * 0.14f);
            wave.lineTo(w * 0.73f, mid);
            wave.lineTo(w, mid);

            glowPaint.setColor((accentColor & 0x00FFFFFF) | 0x44000000);
            c.drawPath(wave, glowPaint);
            linePaint.setColor(accentColor);
            c.drawPath(wave, linePaint);
        }
    }

    /** Segmented amber LED-bar tactical slider matching the in-game console design mockup. */
    public static final class TacticalLedSliderView extends View {
        public interface OnValueChangeListener {
            void onChanged(int value);
        }

        private int minVal = 0;
        private int maxVal = 100;
        private int value = 65;
        private OnValueChangeListener listener;

        private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint badgeBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private final float d;

        public TacticalLedSliderView(Context context) {
            super(context);
            this.d = context.getResources().getDisplayMetrics().density;
            badgeBorder.setStyle(Paint.Style.STROKE);
            badgeBorder.setStrokeWidth(1.2f * d);
            badgeBorder.setColor(0xFFCC8B24);
            textPaint.setColor(0xFFFFC457);
            textPaint.setTypeface(Typeface.MONOSPACE);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(11f * d);
        }

        public void configure(int min, int max, int initial, OnValueChangeListener listener) {
            this.minVal = min;
            this.maxVal = Math.max(min + 1, max);
            this.value = Math.max(min, Math.min(this.maxVal, initial));
            this.listener = listener;
            invalidate();
        }

        public void setValue(int v) {
            this.value = Math.max(minVal, Math.min(maxVal, v));
            invalidate();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int w = MeasureSpec.getSize(widthMeasureSpec);
            setMeasuredDimension(Math.max(Math.round(140 * d), w), Math.round(28 * d));
        }

        @Override
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            float w = getWidth();
            float h = getHeight();
            float badgeW = 46f * d;
            float trackL = 2f * d;
            float trackR = w - badgeW - 8f * d;
            float trackW = Math.max(40f * d, trackR - trackL);
            float cy = h * 0.5f;

            // Recessed dark bar groove
            badgePaint.setColor(0xDD0B0E14);
            rf.set(trackL, cy - 6f * d, trackR, cy + 6f * d);
            c.drawRoundRect(rf, 3f * d, 3f * d, badgePaint);

            // 32 segmented LED ticks
            float frac = (value - minVal) / (float) (maxVal - minVal);
            int segments = 30;
            float segStep = (trackW - 6f * d) / segments;
            float segW = Math.max(2f * d, segStep * 0.64f);
            for (int i = 0; i < segments; i++) {
                float sx = trackL + 3f * d + i * segStep;
                boolean lit = ((i + 0.5f) / segments) <= frac;
                barPaint.setColor(lit ? 0xFFF59E0B : 0xFF2B3442);
                rf.set(sx, cy - 4.2f * d, sx + segW, cy + 4.2f * d);
                c.drawRoundRect(rf, 1f * d, 1f * d, barPaint);
            }

            // Glowing metallic thumb capsule
            float thumbX = trackL + 4f * d + frac * (trackW - 8f * d);
            thumbPaint.setColor(0x55FFAE33);
            rf.set(thumbX - 6f * d, cy - 10f * d, thumbX + 6f * d, cy + 10f * d);
            c.drawRoundRect(rf, 4f * d, 4f * d, thumbPaint);
            thumbPaint.setColor(0xFFFFCA66);
            rf.set(thumbX - 4f * d, cy - 8.5f * d, thumbX + 4f * d, cy + 8.5f * d);
            c.drawRoundRect(rf, 3f * d, 3f * d, thumbPaint);

            // Right amber percentage readout pill
            rf.set(w - badgeW, cy - 10f * d, w - 1f * d, cy + 10f * d);
            badgePaint.setColor(0xEE181B22);
            c.drawRoundRect(rf, 3f * d, 3f * d, badgePaint);
            c.drawRoundRect(rf, 3f * d, 3f * d, badgeBorder);
            c.drawText(value + "%", rf.centerX(), rf.centerY() + 4f * d, textPaint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                float badgeW = 46f * d;
                float trackL = 2f * d;
                float trackR = getWidth() - badgeW - 8f * d;
                float frac = Math.max(0f, Math.min(1f, (event.getX() - trackL) / Math.max(1f, trackR - trackL)));
                int next = minVal + Math.round(frac * (maxVal - minVal));
                if (next != value) {
                    value = next;
                    invalidate();
                    if (listener != null) listener.onChanged(value);
                }
                return true;
            }
            return super.onTouchEvent(event);
        }
    }

    /** Framed real-time frametime graph widget inside the In-Game Tactical Pause Console. */
    public static final class TacticalFrametimeView extends View {
        private static final int SAMPLES = 48;
        private final float[] ring = new float[SAMPLES];
        private int head = 0;

        private float fps = 0f;
        private float frameMs = 0f;
        private float tempC = 0f;
        private int targetFps = 30;
        private String driverTag = "TURNIP";
        private boolean adpfActive = true;

        private final float d;
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private final Path path = new Path();

        public TacticalFrametimeView(Context context) {
            super(context);
            this.d = context.getResources().getDisplayMetrics().density;
            bgPaint.setColor(0xDD0A0E14);
            gridPaint.setColor(0x1E64748B);
            gridPaint.setStrokeWidth(0.9f * d);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(1.2f * d);
            borderPaint.setColor(0xFF3A4759);
            glowPaint.setStyle(Paint.Style.STROKE);
            glowPaint.setStrokeWidth(4f * d);
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(1.8f * d);
            textPaint.setTypeface(Typeface.MONOSPACE);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(10f * d);
            for (int i = 0; i < SAMPLES; i++) ring[i] = 16.6f;
        }

        public void configure(int targetFps, String driverTag, boolean adpfActive) {
            this.targetFps = Math.max(20, targetFps);
            this.driverTag = driverTag != null ? driverTag : "VULKAN";
            this.adpfActive = adpfActive;
            invalidate();
        }

        public void pushSample(float fps, float frameMs, float tempC) {
            this.fps = fps;
            this.frameMs = frameMs;
            this.tempC = tempC;
            ring[head] = Math.max(2f, Math.min(80f, frameMs > 0.1f ? frameMs : (1000f / targetFps)));
            head = (head + 1) % SAMPLES;
            invalidate();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int w = MeasureSpec.getSize(widthMeasureSpec);
            setMeasuredDimension(Math.max(Math.round(200 * d), w), Math.round(62 * d));
        }

        @Override
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            float w = getWidth();
            float h = getHeight();
            rf.set(1f * d, 1f * d, w - 1f * d, h - 1f * d);
            c.drawRoundRect(rf, 4f * d, 4f * d, bgPaint);

            float gTop = 6f * d;
            float gBot = h - 20f * d;
            float gL = 8f * d;
            float gR = w - 8f * d;

            for (int i = 0; i <= 3; i++) {
                float y = gTop + (gBot - gTop) * (i / 3f);
                c.drawLine(gL, y, gR, y, gridPaint);
            }
            for (int i = 1; i < 10; i++) {
                float x = gL + (gR - gL) * (i / 10f);
                c.drawLine(x, gTop, x, gBot, gridPaint);
            }

            int color = (fps <= 0.1f || fps >= targetFps * 0.88f)
                    ? 0xFF4CE088 : (fps >= targetFps * 0.65f ? 0xFFF5A623 : 0xFFFF5252);

            path.reset();
            float stepX = (gR - gL) / (SAMPLES - 1);
            for (int i = 0; i < SAMPLES; i++) {
                int idx = (head + i) % SAMPLES;
                float norm = Math.min(1f, ring[idx] / 66f);
                float x = gL + i * stepX;
                float y = gBot - norm * (gBot - gTop);
                if (i == 0) path.moveTo(x, y);
                else path.lineTo(x, y);
            }
            glowPaint.setColor((color & 0x00FFFFFF) | 0x44000000);
            c.drawPath(path, glowPaint);
            linePaint.setColor(color);
            c.drawPath(path, linePaint);

            textPaint.setColor(color);
            String tempTxt = tempC > 0f ? String.format(Locale.US, "%.0f°C", tempC) : "--°C";
            String summary = String.format(Locale.US, "%.0f FPS · %.1fms · %s · %s · %s",
                    fps, frameMs, tempTxt, adpfActive ? "ADPF ATIVO" : "ADPF OFF", driverTag);
            c.drawText(summary, w * 0.5f, h - 6f * d, textPaint);

            c.drawRoundRect(rf, 4f * d, 4f * d, borderPaint);
        }
    }
}
