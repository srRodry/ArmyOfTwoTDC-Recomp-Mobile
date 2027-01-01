package com.ao2dc.recomp.mobile.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;

/**
 * Custom Canvas-rendered chamfered gunmetal plates, riveted tactical frames, glowing amber/crimson
 * CTAs, and dual-tone vector icons matching the Army of Two: The Devil's Cartel tactical cockpit.
 */
public final class TacticalChrome {

    private TacticalChrome() {}

    public enum PlateStyle {
        GUNMETAL_CARD,      // Dark beveled steel card with 4 corner rivets
        AMBER_ACTIVE,       // Active/selected card with glowing gold/amber border & warm bloom
        CRIMSON_CTA,        // Primary crimson-orange operation CTA with >>> <<< tactical chevrons
        CRIMSON_DANGER,     // Dark crimson danger/exit button
        EMERALD_READY,      // Readiness panel with dark emerald gradient & glowing green edge
        EMERALD_PILL,       // Top status pill (Adreno / Turnip Ready)
        STEEL_PILL,         // Compact beveled pill (PT-BR / EN, segmented controls)
        CONSOLE_FRAME,      // Main center tactical console with corner rivets & top hazard stripes
        SECONDARY_CTA       // Dark charcoal button with amber border & bevel
    }

    public static PlateDrawable plate(Context ctx, PlateStyle style) {
        return new PlateDrawable(ctx.getResources().getDisplayMetrics().density, style);
    }

    public static PlateDrawable plate(Context ctx, PlateStyle style, boolean showRivets) {
        return new PlateDrawable(ctx.getResources().getDisplayMetrics().density, style, showRivets);
    }

    public static final class PlateDrawable extends Drawable {
        private final float d;
        private final PlateStyle style;
        private final boolean showRivets;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint innerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint accentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path outerPath = new Path();
        private final Path innerPath = new Path();

        public PlateDrawable(float density, PlateStyle style) {
            this(density, style, style != PlateStyle.EMERALD_PILL && style != PlateStyle.STEEL_PILL);
        }

        public PlateDrawable(float density, PlateStyle style, boolean showRivets) {
            this.d = density;
            this.style = style;
            this.showRivets = showRivets;
            borderPaint.setStyle(Paint.Style.STROKE);
            innerPaint.setStyle(Paint.Style.STROKE);
            glowPaint.setStyle(Paint.Style.STROKE);
        }

        private void buildChamferPath(Path p, float l, float t, float r, float b, float c) {
            p.reset();
            p.moveTo(l + c, t);
            p.lineTo(r - c, t);
            p.lineTo(r, t + c);
            p.lineTo(r, b - c);
            p.lineTo(r - c, b);
            p.lineTo(l + c, b);
            p.lineTo(l, b - c);
            p.lineTo(l, t + c);
            p.close();
        }

        @Override
        public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            float w = bounds.width();
            float h = bounds.height();
            if (w <= 2f || h <= 2f) return;

            float pad = 2.5f * d;
            float l = bounds.left + pad;
            float t = bounds.top + pad;
            float r = bounds.right - pad;
            float b = bounds.bottom - pad;
            float chamf = (style == PlateStyle.EMERALD_PILL || style == PlateStyle.STEEL_PILL)
                    ? 4.5f * d
                    : Math.min(9f * d, Math.min(w, h) * 0.22f);

            buildChamferPath(outerPath, l, t, r, b, chamf);
            buildChamferPath(innerPath, l + 1.5f * d, t + 1.5f * d, r - 1.5f * d, b - 1.5f * d,
                    Math.max(2f * d, chamf - 1.5f * d));

            int topCol, botCol, borderCol, glowCol = 0, innerCol = 0x26FFFFFF;
            float strokeW = 1.4f * d;

            switch (style) {
                case AMBER_ACTIVE:
                    topCol = 0xEE352714;
                    botCol = 0xEE18140F;
                    borderCol = 0xFFF5A623;
                    glowCol = 0x55F59E0B;
                    innerCol = 0x44FFC457;
                    strokeW = 1.8f * d;
                    break;
                case CRIMSON_CTA:
                    topCol = 0xFFCC3A1B;
                    botCol = 0xFF7B160D;
                    borderCol = 0xFFFF8A3D;
                    glowCol = 0x66FF5522;
                    innerCol = 0x44FFB26B;
                    strokeW = 1.9f * d;
                    break;
                case CRIMSON_DANGER:
                    topCol = 0xEE5C171B;
                    botCol = 0xEE340C10;
                    borderCol = 0xFFCC3B3B;
                    glowCol = 0x38E53232;
                    innerCol = 0x30FF7070;
                    strokeW = 1.5f * d;
                    break;
                case EMERALD_READY:
                    topCol = 0xEB182A24;
                    botCol = 0xEB0F1917;
                    borderCol = 0xFF4CD97B;
                    glowCol = 0x3832D27A;
                    innerCol = 0x2B7DF3A6;
                    strokeW = 1.5f * d;
                    break;
                case EMERALD_PILL:
                    topCol = 0xE614211D;
                    botCol = 0xE60C1514;
                    borderCol = 0xFF3E6E58;
                    glowCol = 0x2432D27A;
                    innerCol = 0x1F6AE89C;
                    strokeW = 1.2f * d;
                    break;
                case STEEL_PILL:
                    topCol = 0xE6222934;
                    botCol = 0xE6141921;
                    borderCol = 0xFF475569;
                    innerCol = 0x1FFFFFFF;
                    strokeW = 1.1f * d;
                    break;
                case CONSOLE_FRAME:
                    topCol = 0xEB1B212A;
                    botCol = 0xEB11151C;
                    borderCol = 0xFF566478;
                    innerCol = 0x22CBD5E1;
                    strokeW = 1.6f * d;
                    break;
                case SECONDARY_CTA:
                    topCol = 0xEB22272F;
                    botCol = 0xEB13161C;
                    borderCol = 0xFFC5872A;
                    glowCol = 0x28F59E0B;
                    innerCol = 0x28FFC457;
                    strokeW = 1.4f * d;
                    break;
                case GUNMETAL_CARD:
                default:
                    topCol = 0xE6232B36;
                    botCol = 0xE6131820;
                    borderCol = 0xFF465365;
                    innerCol = 0x1DFFFFFF;
                    strokeW = 1.3f * d;
                    break;
            }

            // Soft outer glow halo for active/CTA panels
            if (glowCol != 0) {
                glowPaint.setColor(glowCol);
                glowPaint.setStrokeWidth(strokeW + 3.2f * d);
                canvas.drawPath(outerPath, glowPaint);
            }

            // Brushed metallic vertical gradient fill
            fillPaint.setShader(new LinearGradient(l, t, l, b, topCol, botCol, Shader.TileMode.CLAMP));
            canvas.drawPath(outerPath, fillPaint);
            fillPaint.setShader(null);

            // Subtle weathered brushed steel horizontal grain + top specular sheen
            canvas.save();
            canvas.clipPath(outerPath);
            accentPaint.setStyle(Paint.Style.STROKE);
            accentPaint.setStrokeWidth(0.75f * d);
            accentPaint.setColor(0x0FFFFFFF);
            float grainStep = 6.5f * d;
            for (float gy = t + 3f * d; gy < b; gy += grainStep) {
                canvas.drawLine(l, gy, r, gy, accentPaint);
            }
            // Top metallic bevel sheen
            fillPaint.setShader(new LinearGradient(l, t, l, t + Math.min(18f * d, (b - t) * 0.35f),
                    0x22FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            canvas.drawRect(l, t, r, t + Math.min(18f * d, (b - t) * 0.35f), fillPaint);
            fillPaint.setShader(null);

            // Hazard stripes along top/bottom rails of CRIMSON_CTA, SECONDARY_CTA, and CONSOLE_FRAME
            if (style == PlateStyle.CRIMSON_CTA && w > 120f * d) {
                float railH = Math.max(4.5f * d, (b - t) * 0.085f);
                accentPaint.setStyle(Paint.Style.FILL);
                accentPaint.setColor(0x8818120B);
                canvas.drawRect(l, t, r, t + railH, accentPaint);
                canvas.drawRect(l, b - railH, r, b, accentPaint);
                accentPaint.setColor(0xBBF59E0B);
                float period = 10f * d;
                for (float hx = l - period; hx < r + period; hx += period) {
                    canvas.drawLine(hx, t + railH, hx + 4.5f * d, t, accentPaint);
                    canvas.drawLine(hx, b, hx + 4.5f * d, b - railH, accentPaint);
                }
                accentPaint.setStyle(Paint.Style.STROKE);
                accentPaint.setStrokeWidth(2.6f * d);
                accentPaint.setStrokeCap(Paint.Cap.SQUARE);
                accentPaint.setColor(0x99FFB74D);
                float cy = (t + b) * 0.5f;
                float chH = Math.min(11f * d, (b - t) * 0.23f);
                for (int i = 0; i < 3; i++) {
                    float lx = l + (13f + i * 7.5f) * d;
                    canvas.drawLine(lx, cy - chH, lx + chH * 0.68f, cy, accentPaint);
                    canvas.drawLine(lx + chH * 0.68f, cy, lx, cy + chH, accentPaint);
                    float rx = r - (13f + i * 7.5f) * d;
                    canvas.drawLine(rx, cy - chH, rx - chH * 0.68f, cy, accentPaint);
                    canvas.drawLine(rx - chH * 0.68f, cy, rx, cy + chH, accentPaint);
                }
            } else if (style == PlateStyle.CONSOLE_FRAME && w > 180f * d) {
                accentPaint.setStyle(Paint.Style.STROKE);
                accentPaint.setStrokeWidth(3.2f * d);
                accentPaint.setColor(0xBB946A28);
                float y1 = t + 5f * d;
                float y2 = t + 14f * d;
                for (int i = 0; i < 5; i++) {
                    float lx = l + (22f + i * 7f) * d;
                    canvas.drawLine(lx, y2, lx + 5f * d, y1, accentPaint);
                    float rx = r - (22f + i * 7f) * d;
                    canvas.drawLine(rx, y2, rx - 5f * d, y1, accentPaint);
                }
            }
            canvas.restore();

            // Subtle inner highlight bevel
            innerPaint.setColor(innerCol);
            innerPaint.setStrokeWidth(1.0f * d);
            canvas.drawPath(innerPath, innerPaint);

            // Primary metallic border
            borderPaint.setColor(borderCol);
            borderPaint.setStrokeWidth(strokeW);
            canvas.drawPath(outerPath, borderPaint);

            // Side amber/fire micro-tabs on active & CTA cards
            if (style == PlateStyle.AMBER_ACTIVE || style == PlateStyle.CRIMSON_CTA
                    || style == PlateStyle.EMERALD_READY) {
                accentPaint.setStyle(Paint.Style.FILL);
                accentPaint.setColor(borderCol);
                float midY = (t + b) * 0.5f;
                float tabH = Math.min(11f * d, (b - t) * 0.24f);
                canvas.drawRect(l - 1f * d, midY - tabH, l + 2.2f * d, midY + tabH, accentPaint);
                canvas.drawRect(r - 2.2f * d, midY - tabH, r + 1f * d, midY + tabH, accentPaint);
            }

            // 3D beveled metallic corner rivets (+ mid-edge bolts on wide cards)
            if (showRivets && w > 48f * d && h > 28f * d) {
                float inset = Math.max(chamf * 0.85f, 7f * d);
                boolean warm = (style == PlateStyle.AMBER_ACTIVE || style == PlateStyle.CRIMSON_CTA);
                drawRivet(canvas, l + inset, t + inset, warm);
                drawRivet(canvas, r - inset, t + inset, warm);
                drawRivet(canvas, l + inset, b - inset, warm);
                drawRivet(canvas, r - inset, b - inset, warm);
                if (w > 165f * d) {
                    float midX = (l + r) * 0.5f;
                    drawRivet(canvas, midX, t + 5.5f * d, warm);
                    drawRivet(canvas, midX, b - 5.5f * d, warm);
                }
            }
        }

        private void drawRivet(Canvas canvas, float cx, float cy, boolean warm) {
            float rvR = 2.1f * d;
            accentPaint.setStyle(Paint.Style.FILL);
            // Dark recessed socket
            accentPaint.setColor(0xCC0A0D12);
            canvas.drawCircle(cx, cy, rvR + 0.8f * d, accentPaint);
            // Metallic bolt head
            accentPaint.setColor(warm ? 0xE6F59E0B : 0xCC7B8A9E);
            canvas.drawCircle(cx, cy, rvR, accentPaint);
            // Top-left specular glint
            accentPaint.setColor(warm ? 0xFFFFF3C4 : 0xCCDAE4F2);
            canvas.drawCircle(cx - rvR * 0.30f, cy - rvR * 0.30f, rvR * 0.36f, accentPaint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter colorFilter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    public enum IconKind {
        SKULL_CREST,
        DISC_FOLDER,
        GRAPHICS_CHART,
        VULKAN_CHIP,
        CONTROLS_GYRO,
        CLOUD_SAVE,
        TERMINAL_LOGS,
        BATTERY,
        GAUGE_BALANCED,
        REFRESH_40,
        TURBO_60,
        AUDIO_WAVE,
        FLOPPY_SAVE,
        EXIT_DOOR,
        HUD_EDIT,
        GYRO_COMPASS,
        CAMERA_SNAP,
        GAMEPAD_SMALL
    }

    /** Crisp vector Canvas icon view with metallic silver & amber Army of Two styling. */
    public static final class TacticalIconView extends View {
        private final IconKind kind;
        private final int primaryColor;
        private final int accentColor;
        private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private final Path path = new Path();

        public TacticalIconView(Context context, IconKind kind) {
            this(context, kind, 0xFFD9E1EB, 0xFFF5A623);
        }

        public TacticalIconView(Context context, IconKind kind, int primaryColor, int accentColor) {
            super(context);
            this.kind = kind;
            this.primaryColor = primaryColor;
            this.accentColor = accentColor;
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeCap(Paint.Cap.ROUND);
            pStroke.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            float w = getWidth();
            float h = getHeight();
            float s = Math.min(w, h);
            if (s <= 4f) return;
            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float r = s * 0.42f;
            float sw = Math.max(1.8f, s * 0.068f);

            pFill.setColor(primaryColor);
            pStroke.setColor(primaryColor);
            pStroke.setStrokeWidth(sw);

            switch (kind) {
                case SKULL_CREST: {
                    // Metallic tactical shield behind skull
                    path.reset();
                    path.moveTo(cx, cy - r * 1.05f);
                    path.lineTo(cx + r * 0.92f, cy - r * 0.72f);
                    path.lineTo(cx + r * 0.80f, cy + r * 0.35f);
                    path.lineTo(cx, cy + r * 1.05f);
                    path.lineTo(cx - r * 0.80f, cy + r * 0.35f);
                    path.lineTo(cx - r * 0.92f, cy - r * 0.72f);
                    path.close();
                    pFill.setColor(0xFF1A2029);
                    c.drawPath(path, pFill);
                    pStroke.setColor(0xFF9AA8BA);
                    pStroke.setStrokeWidth(sw * 0.85f);
                    c.drawPath(path, pStroke);

                    // Iconic AO2 ballistic skull mask
                    pFill.setColor(0xFFE5ECF4);
                    c.drawCircle(cx, cy - r * 0.18f, r * 0.52f, pFill);
                    rf.set(cx - r * 0.34f, cy + r * 0.06f, cx + r * 0.34f, cy + r * 0.64f);
                    c.drawRoundRect(rf, r * 0.14f, r * 0.14f, pFill);

                    // Angry eyes + nasal cavity + jaw vents
                    pFill.setColor(0xFF11151B);
                    c.drawCircle(cx - r * 0.21f, cy - r * 0.14f, r * 0.14f, pFill);
                    c.drawCircle(cx + r * 0.21f, cy - r * 0.14f, r * 0.14f, pFill);
                    path.reset();
                    path.moveTo(cx, cy - r * 0.02f);
                    path.lineTo(cx + r * 0.09f, cy + r * 0.20f);
                    path.lineTo(cx - r * 0.09f, cy + r * 0.20f);
                    path.close();
                    c.drawPath(path, pFill);
                    pStroke.setColor(0xFF11151B);
                    pStroke.setStrokeWidth(sw * 0.65f);
                    for (int i = -1; i <= 1; i++) {
                        float tx = cx + i * r * 0.16f;
                        c.drawLine(tx, cy + r * 0.36f, tx, cy + r * 0.60f, pStroke);
                    }
                    break;
                }
                case DISC_FOLDER: {
                    // Xbox disc behind amber folder
                    pFill.setColor(0xFFCBD5E1);
                    c.drawCircle(cx - r * 0.18f, cy - r * 0.12f, r * 0.62f, pFill);
                    pFill.setColor(0xFF151B24);
                    c.drawCircle(cx - r * 0.18f, cy - r * 0.12f, r * 0.18f, pFill);
                    pFill.setColor(accentColor);
                    rf.set(cx - r * 0.15f, cy - r * 0.05f, cx + r * 0.88f, cy + r * 0.72f);
                    c.drawRoundRect(rf, r * 0.12f, r * 0.12f, pFill);
                    rf.set(cx - r * 0.15f, cy - r * 0.22f, cx + r * 0.32f, cy + r * 0.08f);
                    c.drawRoundRect(rf, r * 0.08f, r * 0.08f, pFill);
                    break;
                }
                case GRAPHICS_CHART: {
                    // Tactical bar chart + upward trend arrow
                    pStroke.setColor(primaryColor);
                    c.drawLine(cx - r * 0.80f, cy + r * 0.72f, cx + r * 0.82f, cy + r * 0.72f, pStroke);
                    c.drawLine(cx - r * 0.80f, cy - r * 0.72f, cx - r * 0.80f, cy + r * 0.72f, pStroke);
                    pFill.setColor(accentColor);
                    float[] heights = {0.38f, 0.62f, 0.92f};
                    for (int i = 0; i < 3; i++) {
                        float bx = cx - r * 0.52f + i * r * 0.44f;
                        rf.set(bx, cy + r * (0.64f - heights[i] * 1.1f), bx + r * 0.28f, cy + r * 0.64f);
                        c.drawRect(rf, pFill);
                    }
                    pStroke.setColor(0xFFFFD166);
                    c.drawLine(cx - r * 0.48f, cy + r * 0.15f, cx + r * 0.55f, cy - r * 0.62f, pStroke);
                    break;
                }
                case VULKAN_CHIP: {
                    // CPU/GPU die with amber core + metallic pins
                    pStroke.setColor(accentColor);
                    pStroke.setStrokeWidth(sw * 0.8f);
                    for (int i = -1; i <= 1; i++) {
                        float off = i * r * 0.36f;
                        c.drawLine(cx + off, cy - r * 0.92f, cx + off, cy - r * 0.58f, pStroke);
                        c.drawLine(cx + off, cy + r * 0.58f, cx + off, cy + r * 0.92f, pStroke);
                        c.drawLine(cx - r * 0.92f, cy + off, cx - r * 0.58f, cy + off, pStroke);
                        c.drawLine(cx + r * 0.58f, cy + off, cx + r * 0.92f, cy + off, pStroke);
                    }
                    rf.set(cx - r * 0.58f, cy - r * 0.58f, cx + r * 0.58f, cy + r * 0.58f);
                    pFill.setColor(0xFF1A222E);
                    c.drawRoundRect(rf, r * 0.14f, r * 0.14f, pFill);
                    pStroke.setColor(primaryColor);
                    pStroke.setStrokeWidth(sw);
                    c.drawRoundRect(rf, r * 0.14f, r * 0.14f, pStroke);
                    pFill.setColor(accentColor);
                    rf.set(cx - r * 0.28f, cy - r * 0.28f, cx + r * 0.28f, cy + r * 0.28f);
                    c.drawRect(rf, pFill);
                    break;
                }
                case CONTROLS_GYRO: {
                    // Gamepad + amber gyroscope reticle side-by-side
                    rf.set(cx - r * 0.96f, cy - r * 0.32f, cx + r * 0.06f, cy + r * 0.36f);
                    pFill.setColor(primaryColor);
                    c.drawRoundRect(rf, r * 0.30f, r * 0.30f, pFill);
                    pFill.setColor(0xFF18202B);
                    c.drawCircle(cx - r * 0.66f, cy + r * 0.02f, r * 0.10f, pFill);
                    c.drawCircle(cx - r * 0.22f, cy - r * 0.06f, r * 0.08f, pFill);
                    c.drawCircle(cx - r * 0.12f, cy + r * 0.08f, r * 0.08f, pFill);

                    float gx = cx + r * 0.58f;
                    pStroke.setColor(accentColor);
                    c.drawCircle(gx, cy, r * 0.42f, pStroke);
                    c.drawLine(gx - r * 0.56f, cy, gx - r * 0.26f, cy, pStroke);
                    c.drawLine(gx + r * 0.26f, cy, gx + r * 0.56f, cy, pStroke);
                    c.drawLine(gx, cy - r * 0.56f, gx, cy - r * 0.26f, pStroke);
                    c.drawLine(gx, cy + r * 0.26f, gx, cy + r * 0.56f, pStroke);
                    break;
                }
                case CLOUD_SAVE: {
                    pFill.setColor(primaryColor);
                    c.drawCircle(cx - r * 0.34f, cy - r * 0.04f, r * 0.34f, pFill);
                    c.drawCircle(cx + r * 0.02f, cy - r * 0.24f, r * 0.42f, pFill);
                    c.drawCircle(cx + r * 0.42f, cy - r * 0.02f, r * 0.32f, pFill);
                    rf.set(cx - r * 0.62f, cy - r * 0.06f, cx + r * 0.68f, cy + r * 0.30f);
                    c.drawRoundRect(rf, r * 0.16f, r * 0.16f, pFill);
                    pFill.setColor(accentColor);
                    rf.set(cx - r * 0.48f, cy + r * 0.18f, cx + r * 0.48f, cy + r * 0.68f);
                    c.drawRoundRect(rf, r * 0.12f, r * 0.12f, pFill);
                    pFill.setColor(0xFF151B24);
                    c.drawCircle(cx + r * 0.26f, cy + r * 0.44f, r * 0.08f, pFill);
                    break;
                }
                case TERMINAL_LOGS: {
                    rf.set(cx - r * 0.86f, cy - r * 0.66f, cx + r * 0.86f, cy + r * 0.66f);
                    pFill.setColor(0xFF141A22);
                    c.drawRoundRect(rf, r * 0.14f, r * 0.14f, pFill);
                    pStroke.setColor(primaryColor);
                    c.drawRoundRect(rf, r * 0.14f, r * 0.14f, pStroke);
                    pStroke.setColor(accentColor);
                    c.drawLine(cx - r * 0.46f, cy - r * 0.22f, cx - r * 0.16f, cy + r * 0.04f, pStroke);
                    c.drawLine(cx - r * 0.16f, cy + r * 0.04f, cx - r * 0.46f, cy + r * 0.30f, pStroke);
                    c.drawLine(cx + r * 0.02f, cy + r * 0.30f, cx + r * 0.46f, cy + r * 0.30f, pStroke);
                    break;
                }
                case BATTERY: {
                    rf.set(cx - r * 0.82f, cy - r * 0.44f, cx + r * 0.66f, cy + r * 0.44f);
                    c.drawRoundRect(rf, r * 0.12f, r * 0.12f, pStroke);
                    pFill.setColor(primaryColor);
                    rf.set(cx + r * 0.68f, cy - r * 0.18f, cx + r * 0.88f, cy + r * 0.18f);
                    c.drawRect(rf, pFill);
                    rf.set(cx - r * 0.64f, cy - r * 0.26f, cx + r * 0.16f, cy + r * 0.26f);
                    c.drawRect(rf, pFill);
                    break;
                }
                case GAUGE_BALANCED:
                case TURBO_60: {
                    rf.set(cx - r * 0.78f, cy - r * 0.66f, cx + r * 0.78f, cy + r * 0.90f);
                    pStroke.setColor(kind == IconKind.GAUGE_BALANCED ? accentColor : primaryColor);
                    c.drawArc(rf, 180f, 180f, false, pStroke);
                    float angle = kind == IconKind.TURBO_60 ? -25f : -45f;
                    double rad = Math.toRadians(angle);
                    c.drawLine(cx, cy + r * 0.16f,
                            cx + (float) Math.cos(rad) * r * 0.56f,
                            cy + r * 0.16f + (float) Math.sin(rad) * r * 0.56f, pStroke);
                    pFill.setColor(accentColor);
                    c.drawCircle(cx, cy + r * 0.16f, r * 0.14f, pFill);
                    break;
                }
                case REFRESH_40: {
                    rf.set(cx - r * 0.66f, cy - r * 0.66f, cx + r * 0.66f, cy + r * 0.66f);
                    c.drawArc(rf, 200f, 140f, false, pStroke);
                    c.drawArc(rf, 20f, 140f, false, pStroke);
                    c.drawLine(cx + r * 0.48f, cy - r * 0.46f, cx + r * 0.68f, cy - r * 0.18f, pStroke);
                    c.drawLine(cx - r * 0.48f, cy + r * 0.46f, cx - r * 0.68f, cy + r * 0.18f, pStroke);
                    break;
                }
                case AUDIO_WAVE: {
                    float[] bars = {0.26f, 0.54f, 0.88f, 0.62f, 0.32f};
                    for (int i = 0; i < bars.length; i++) {
                        float x = cx + (i - 2) * r * 0.36f;
                        pStroke.setColor(i == 2 ? accentColor : primaryColor);
                        c.drawLine(x, cy - r * bars[i], x, cy + r * bars[i], pStroke);
                    }
                    break;
                }
                case FLOPPY_SAVE: {
                    rf.set(cx - r * 0.72f, cy - r * 0.72f, cx + r * 0.72f, cy + r * 0.72f);
                    c.drawRoundRect(rf, r * 0.12f, r * 0.12f, pStroke);
                    rf.set(cx - r * 0.38f, cy - r * 0.70f, cx + r * 0.32f, cy - r * 0.24f);
                    pFill.setColor(accentColor);
                    c.drawRect(rf, pFill);
                    rf.set(cx - r * 0.44f, cy + r * 0.08f, cx + r * 0.44f, cy + r * 0.56f);
                    pFill.setColor(primaryColor);
                    c.drawRect(rf, pFill);
                    break;
                }
                case EXIT_DOOR: {
                    pStroke.setColor(0xFFFF6B6B);
                    rf.set(cx - r * 0.72f, cy - r * 0.72f, cx + r * 0.16f, cy + r * 0.72f);
                    c.drawRoundRect(rf, r * 0.10f, r * 0.10f, pStroke);
                    c.drawLine(cx - r * 0.10f, cy, cx + r * 0.76f, cy, pStroke);
                    c.drawLine(cx + r * 0.48f, cy - r * 0.28f, cx + r * 0.76f, cy, pStroke);
                    c.drawLine(cx + r * 0.48f, cy + r * 0.28f, cx + r * 0.76f, cy, pStroke);
                    break;
                }
                case HUD_EDIT: {
                    pStroke.setColor(accentColor);
                    float b = r * 0.72f;
                    float arm = r * 0.32f;
                    c.drawLine(cx - b, cy - b, cx - b + arm, cy - b, pStroke);
                    c.drawLine(cx - b, cy - b, cx - b, cy - b + arm, pStroke);
                    c.drawLine(cx + b, cy - b, cx + b - arm, cy - b, pStroke);
                    c.drawLine(cx + b, cy - b, cx + b, cy - b + arm, pStroke);
                    c.drawLine(cx - b, cy + b, cx - b + arm, cy + b, pStroke);
                    c.drawLine(cx - b, cy + b, cx - b, cy + b - arm, pStroke);
                    c.drawLine(cx + b, cy + b, cx + b - arm, cy + b, pStroke);
                    c.drawLine(cx + b, cy + b, cx + b, cy + b - arm, pStroke);
                    c.drawCircle(cx, cy, r * 0.34f, pStroke);
                    c.drawLine(cx - r * 0.50f, cy, cx + r * 0.50f, cy, pStroke);
                    c.drawLine(cx, cy - r * 0.50f, cx, cy + r * 0.50f, pStroke);
                    break;
                }
                case GYRO_COMPASS: {
                    pStroke.setColor(primaryColor);
                    c.drawCircle(cx, cy, r * 0.74f, pStroke);
                    c.drawLine(cx - r * 0.90f, cy, cx - r * 0.45f, cy, pStroke);
                    c.drawLine(cx + r * 0.45f, cy, cx + r * 0.90f, cy, pStroke);
                    c.drawLine(cx, cy - r * 0.90f, cx, cy - r * 0.45f, pStroke);
                    c.drawLine(cx, cy + r * 0.45f, cx, cy + r * 0.90f, pStroke);
                    pFill.setColor(accentColor);
                    c.drawCircle(cx, cy, r * 0.22f, pFill);
                    break;
                }
                case CAMERA_SNAP: {
                    rf.set(cx - r * 0.78f, cy - r * 0.46f, cx + r * 0.78f, cy + r * 0.62f);
                    c.drawRoundRect(rf, r * 0.16f, r * 0.16f, pStroke);
                    c.drawLine(cx - r * 0.36f, cy - r * 0.46f, cx - r * 0.20f, cy - r * 0.68f, pStroke);
                    c.drawLine(cx - r * 0.20f, cy - r * 0.68f, cx + r * 0.20f, cy - r * 0.68f, pStroke);
                    c.drawLine(cx + r * 0.20f, cy - r * 0.68f, cx + r * 0.36f, cy - r * 0.46f, pStroke);
                    pStroke.setColor(accentColor);
                    c.drawCircle(cx, cy + r * 0.08f, r * 0.30f, pStroke);
                    break;
                }
                case GAMEPAD_SMALL: {
                    rf.set(cx - r * 0.86f, cy - r * 0.44f, cx + r * 0.86f, cy + r * 0.46f);
                    pFill.setColor(primaryColor);
                    c.drawRoundRect(rf, r * 0.38f, r * 0.38f, pFill);
                    pFill.setColor(0xFF151B24);
                    c.drawCircle(cx - r * 0.42f, cy, r * 0.14f, pFill);
                    c.drawCircle(cx + r * 0.36f, cy - r * 0.10f, r * 0.10f, pFill);
                    c.drawCircle(cx + r * 0.52f, cy + r * 0.10f, r * 0.10f, pFill);
                    break;
                }
            }
        }
    }
}
