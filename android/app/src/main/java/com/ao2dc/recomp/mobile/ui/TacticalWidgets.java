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

    /**
     * Live 60 FPS animated battlefield atmosphere for the Tactical Launcher and sub-screens:
     *   - Flickering cartel-inferno base fire glow + rising ember particles
     *   - Parallax drifting volumetric dust & smoke wisps
     *   - Periodic gunfire bursts (bright muzzle flashes, bullet tracers, impact sparks, micro-shake)
     *   - Interactive fire/spark burst on touch via triggerImpactBurst(x, y)
     * Zero heap allocations inside onDraw().
     */
    public static final class TacticalBackdropView extends View {
        private static final int EMBER_COUNT = 48;
        private static final int DUST_COUNT = 34;
        private static final int SMOKE_COUNT = 10;
        private static final int TRACER_COUNT = 8;
        private static final int SPARK_COUNT = 44;

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint silhouettePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tracerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint flashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path silhouette = new Path();
        private final java.util.Random rng = new java.util.Random(0x454109AB);

        // Pre-allocated particle pools (zero per-frame GC)
        private final float[] eX = new float[EMBER_COUNT];
        private final float[] eY = new float[EMBER_COUNT];
        private final float[] eVy = new float[EMBER_COUNT];
        private final float[] eSize = new float[EMBER_COUNT];
        private final float[] ePhase = new float[EMBER_COUNT];
        private final float[] eLife = new float[EMBER_COUNT];

        private final float[] dX = new float[DUST_COUNT];
        private final float[] dY = new float[DUST_COUNT];
        private final float[] dVx = new float[DUST_COUNT];
        private final float[] dVy = new float[DUST_COUNT];
        private final float[] dSize = new float[DUST_COUNT];
        private final float[] dAlpha = new float[DUST_COUNT];

        private final float[] smX = new float[SMOKE_COUNT];
        private final float[] smY = new float[SMOKE_COUNT];
        private final float[] smVx = new float[SMOKE_COUNT];
        private final float[] smR = new float[SMOKE_COUNT];
        private final float[] smAlpha = new float[SMOKE_COUNT];

        private final boolean[] trActive = new boolean[TRACER_COUNT];
        private final float[] trX = new float[TRACER_COUNT];
        private final float[] trY = new float[TRACER_COUNT];
        private final float[] trVx = new float[TRACER_COUNT];
        private final float[] trVy = new float[TRACER_COUNT];
        private final float[] trLen = new float[TRACER_COUNT];
        private final float[] trLife = new float[TRACER_COUNT];

        private final boolean[] spActive = new boolean[SPARK_COUNT];
        private final float[] spX = new float[SPARK_COUNT];
        private final float[] spY = new float[SPARK_COUNT];
        private final float[] spVx = new float[SPARK_COUNT];
        private final float[] spVy = new float[SPARK_COUNT];
        private final float[] spLife = new float[SPARK_COUNT];
        private final float[] spMaxLife = new float[SPARK_COUNT];

        // Muzzle flash & gunfire burst state
        private float muzzleX, muzzleY, muzzleLife, muzzleSize;
        private int burstRemaining = 0;
        private float burstCooldown = 0.0f;
        private float nextBurstTimer = 1.1f;
        private boolean burstFromLeft = true;
        private float shakePower = 0f;
        private float animTime = 0f;

        private boolean initializedParticles = false;
        private boolean animationsEnabled = true;
        private boolean dimmer = false;
        private long lastFrameNs = 0L;
        private LinearGradient bgGradient;
        private RadialGradient vignetteGradient;
        private float cachedW = -1f, cachedH = -1f;
        private final float d;

        private final Runnable frameTicker = this::tickFrame;

        public TacticalBackdropView(Context context) {
            super(context);
            this.d = context.getResources().getDisplayMetrics().density;
            init();
        }

        public TacticalBackdropView(Context context, AttributeSet attrs) {
            super(context, attrs);
            this.d = context.getResources().getDisplayMetrics().density;
            init();
        }

        private void init() {
            gridPaint.setColor(0x12A4B0C2);
            gridPaint.setStrokeWidth(0.9f * d);
            silhouettePaint.setStyle(Paint.Style.FILL);
            tracerPaint.setStyle(Paint.Style.STROKE);
            tracerPaint.setStrokeCap(Paint.Cap.ROUND);
            flashPaint.setStyle(Paint.Style.FILL);
        }

        public void setDimmer(boolean dimmer) {
            this.dimmer = dimmer;
            invalidate();
        }

        public void setAnimationsEnabled(boolean enabled) {
            this.animationsEnabled = enabled;
            if (enabled) {
                lastFrameNs = 0L;
                removeCallbacks(frameTicker);
                postOnAnimation(frameTicker);
            } else {
                removeCallbacks(frameTicker);
            }
        }

        /** Triggers a kinetic spark + fire flash burst at view coordinates (e.g. button tap). */
        public void triggerImpactBurst(float x, float y) {
            if (!animationsEnabled) return;
            muzzleX = x;
            muzzleY = y;
            muzzleSize = 48f * d;
            muzzleLife = 0.14f;
            shakePower = Math.max(shakePower, 2.2f * d);
            spawnSparks(x, y, 12, 260f * d, -120f * d);
            invalidate();
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (animationsEnabled) {
                lastFrameNs = 0L;
                removeCallbacks(frameTicker);
                postOnAnimation(frameTicker);
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            removeCallbacks(frameTicker);
            super.onDetachedFromWindow();
        }

        private void tickFrame() {
            if (!animationsEnabled || !isAttachedToWindow()) return;
            long now = System.nanoTime();
            float dt = (lastFrameNs == 0L) ? 0.016f : Math.min(0.05f, (now - lastFrameNs) * 1e-9f);
            lastFrameNs = now;
            if (getWidth() > 0 && getHeight() > 0) {
                stepSimulation(dt, getWidth(), getHeight());
                invalidate();
            }
            postOnAnimation(frameTicker);
        }

        private void initPools(float w, float h) {
            for (int i = 0; i < EMBER_COUNT; i++) {
                respawnEmber(i, w, h, true);
            }
            for (int i = 0; i < DUST_COUNT; i++) {
                dX[i] = rng.nextFloat() * w;
                dY[i] = rng.nextFloat() * h;
                dVx[i] = (14f + rng.nextFloat() * 34f) * d;
                dVy[i] = (-4f + rng.nextFloat() * 8f) * d;
                dSize[i] = (0.8f + rng.nextFloat() * 1.9f) * d;
                dAlpha[i] = 0.18f + rng.nextFloat() * 0.34f;
            }
            for (int i = 0; i < SMOKE_COUNT; i++) {
                smX[i] = rng.nextFloat() * w;
                smY[i] = h * (0.18f + rng.nextFloat() * 0.78f);
                smVx[i] = (8f + rng.nextFloat() * 16f) * d;
                smR[i] = h * (0.28f + rng.nextFloat() * 0.24f);
                smAlpha[i] = 0.05f + rng.nextFloat() * 0.07f;
            }
            initializedParticles = true;
        }

        private void respawnEmber(int i, float w, float h, boolean randomY) {
            eX[i] = rng.nextFloat() * w;
            eY[i] = randomY ? rng.nextFloat() * h : (h + rng.nextFloat() * 26f * d);
            eVy[i] = -(28f + rng.nextFloat() * 68f) * d;
            eSize[i] = (1.2f + rng.nextFloat() * 2.4f) * d;
            ePhase[i] = rng.nextFloat() * 6.283f;
            eLife[i] = 0.5f + rng.nextFloat() * 0.5f;
        }

        private void spawnSparks(float x, float y, int count, float speed, float biasY) {
            int spawned = 0;
            for (int i = 0; i < SPARK_COUNT && spawned < count; i++) {
                if (spActive[i]) continue;
                float angle = rng.nextFloat() * 6.283f;
                float mag = speed * (0.35f + rng.nextFloat() * 0.85f);
                spActive[i] = true;
                spX[i] = x;
                spY[i] = y;
                spVx[i] = (float) Math.cos(angle) * mag;
                spVy[i] = (float) Math.sin(angle) * mag + biasY;
                spMaxLife[i] = 0.24f + rng.nextFloat() * 0.36f;
                spLife[i] = spMaxLife[i];
                spawned++;
            }
        }

        private void fireTracer(float w, float h) {
            float startX = burstFromLeft ? w * (0.04f + rng.nextFloat() * 0.16f)
                    : w * (0.80f + rng.nextFloat() * 0.16f);
            float startY = h * (0.28f + rng.nextFloat() * 0.44f);
            float dir = burstFromLeft ? 1f : -1f;
            float speed = (1450f + rng.nextFloat() * 650f) * d;
            float slope = (-0.18f + rng.nextFloat() * 0.36f);

            muzzleX = startX;
            muzzleY = startY;
            muzzleSize = (36f + rng.nextFloat() * 34f) * d;
            muzzleLife = 0.095f;
            shakePower = Math.min(4.2f * d, shakePower + 1.8f * d);
            spawnSparks(startX, startY, 5, 190f * d, -40f * d);

            for (int i = 0; i < TRACER_COUNT; i++) {
                if (trActive[i]) continue;
                trActive[i] = true;
                trX[i] = startX;
                trY[i] = startY;
                trVx[i] = dir * speed;
                trVy[i] = slope * speed;
                trLen[i] = (75f + rng.nextFloat() * 85f) * d;
                trLife[i] = 0.45f;
                break;
            }
        }

        private void stepSimulation(float dt, float w, float h) {
            if (!initializedParticles) initPools(w, h);
            animTime += dt;

            // Fire embers
            for (int i = 0; i < EMBER_COUNT; i++) {
                eY[i] += eVy[i] * dt;
                eX[i] += (float) Math.sin(animTime * 2.2f + ePhase[i]) * 18f * d * dt + 10f * d * dt;
                eLife[i] = 0.55f + 0.45f * (float) Math.sin(animTime * 5.0f + ePhase[i]);
                if (eY[i] < -16f * d || eX[i] > w + 20f * d) {
                    respawnEmber(i, w, h, false);
                }
            }

            // Drifting battlefield dust
            for (int i = 0; i < DUST_COUNT; i++) {
                dX[i] += dVx[i] * dt;
                dY[i] += dVy[i] * dt;
                if (dX[i] > w + 10f * d) {
                    dX[i] = -8f * d;
                    dY[i] = rng.nextFloat() * h;
                }
                if (dY[i] < -8f * d) dY[i] = h + 6f * d;
                if (dY[i] > h + 8f * d) dY[i] = -6f * d;
            }

            // Volumetric smoke clouds
            for (int i = 0; i < SMOKE_COUNT; i++) {
                smX[i] += smVx[i] * dt;
                if (smX[i] - smR[i] > w) {
                    smX[i] = -smR[i];
                    smY[i] = h * (0.20f + rng.nextFloat() * 0.72f);
                }
            }

            // Periodic gunfire bursts
            if (!dimmer) {
                if (burstRemaining > 0) {
                    burstCooldown -= dt;
                    if (burstCooldown <= 0f) {
                        fireTracer(w, h);
                        burstRemaining--;
                        burstCooldown = 0.08f + rng.nextFloat() * 0.09f;
                    }
                } else {
                    nextBurstTimer -= dt;
                    if (nextBurstTimer <= 0f) {
                        burstFromLeft = rng.nextBoolean();
                        burstRemaining = 2 + rng.nextInt(4);
                        burstCooldown = 0f;
                        nextBurstTimer = 1.9f + rng.nextFloat() * 2.5f;
                    }
                }
            }

            // Active bullet tracers
            for (int i = 0; i < TRACER_COUNT; i++) {
                if (!trActive[i]) continue;
                trX[i] += trVx[i] * dt;
                trY[i] += trVy[i] * dt;
                trLife[i] -= dt;
                if (trLife[i] <= 0f || trX[i] < -160f * d || trX[i] > w + 160f * d) {
                    // Occasional ricochet spark burst on far wall
                    if (trX[i] > w * 0.85f && trX[i] < w + 80f * d) {
                        spawnSparks(w - 6f * d, Math.max(0f, Math.min(h, trY[i])), 6, 220f * d, -80f * d);
                    }
                    trActive[i] = false;
                }
            }

            // Impact sparks with gravity
            for (int i = 0; i < SPARK_COUNT; i++) {
                if (!spActive[i]) continue;
                spX[i] += spVx[i] * dt;
                spY[i] += spVy[i] * dt;
                spVy[i] += 540f * d * dt;
                spLife[i] -= dt;
                if (spLife[i] <= 0f) spActive[i] = false;
            }

            if (muzzleLife > 0f) muzzleLife = Math.max(0f, muzzleLife - dt);
            if (shakePower > 0.05f) shakePower *= (float) Math.pow(0.015, dt);
            else shakePower = 0f;
        }

        @Override
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;

            if (w != cachedW || h != cachedH) {
                cachedW = w;
                cachedH = h;
                bgGradient = new LinearGradient(0, 0, 0, h,
                        0xFF0E1218, 0xFF07090C, Shader.TileMode.CLAMP);
                vignetteGradient = new RadialGradient(
                        w * 0.5f, h * 0.5f, Math.max(w, h) * 0.68f,
                        new int[]{0x00000000, dimmer ? 0xBB05070A : 0x8A05070A},
                        new float[]{0.48f, 1f},
                        Shader.TileMode.CLAMP);
                if (!initializedParticles) initPools(w, h);
            }

            c.save();
            if (shakePower > 0.1f) {
                float sx = (rng.nextFloat() * 2f - 1f) * shakePower;
                float sy = (rng.nextFloat() * 2f - 1f) * shakePower * 0.7f;
                c.translate(sx, sy);
            }

            // 1. Base obsidian-carbon gradient
            paint.setShader(bgGradient);
            c.drawRect(-10f, -10f, w + 10f, h + 10f, paint);

            // 2. Flickering warm cartel fire / inferno horizon glow
            float flicker = 0.85f + 0.15f * (float) Math.sin(animTime * 6.4f)
                    + 0.08f * (float) Math.sin(animTime * 15.2f);
            int fireAlpha = dimmer ? 0x26 : Math.min(0x6E, Math.round(0x52 * flicker));
            paint.setShader(new RadialGradient(
                    w * 0.30f, h * 0.96f, Math.max(w, h) * 0.62f,
                    new int[]{(fireAlpha << 24) | 0xFF5A14, ((fireAlpha / 2) << 24) | 0xA8320A, 0x00090B0E},
                    new float[]{0f, 0.45f, 1f},
                    Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, paint);

            // Secondary warm amber glow behind the right operative silhouettes
            int midAlpha = dimmer ? 0x1A : Math.min(0x48, Math.round(0x36 * flicker));
            paint.setShader(new RadialGradient(
                    w * 0.62f, h * 0.48f, Math.max(w, h) * 0.48f,
                    new int[]{(midAlpha << 24) | 0xD9771C, 0x00090B0E},
                    new float[]{0f, 1f},
                    Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, paint);
            paint.setShader(null);

            // 3. Subtle drifting tactical smoke clouds behind operatives
            for (int i = 0; i < SMOKE_COUNT; i++) {
                int sa = Math.round(255f * smAlpha[i] * (dimmer ? 0.55f : 1f));
                paint.setShader(new RadialGradient(
                        smX[i], smY[i], smR[i],
                        new int[]{(sa << 24) | 0x6E7887, 0x00090B0E},
                        new float[]{0f, 1f},
                        Shader.TileMode.CLAMP));
                c.drawCircle(smX[i], smY[i], smR[i], paint);
            }
            paint.setShader(null);

            // 4. Dual masked-operative silhouettes (Alpha & Bravo) peeking behind Tactical Hub
            int alphaOp = dimmer ? 0x1E : 0x42;
            drawOperativeSilhouette(c, w * 0.58f, h * 0.22f, h * 0.90f, (alphaOp << 24) | 0x121820);
            drawOperativeSilhouette(c, w * 0.72f, h * 0.14f, h * 1.02f, ((alphaOp + 0x12) << 24) | 0x0E131A);

            // 5. Subtle tactical HUD grid & slow radar sweep line
            float step = Math.max(44f, h / 9f);
            for (float x = step; x < w; x += step) {
                c.drawLine(x, 0, x, h, gridPaint);
            }
            for (float y = step; y < h; y += step) {
                c.drawLine(0, y, w, y, gridPaint);
            }
            if (!dimmer) {
                float scanY = ((animTime * 0.085f) % 1.0f) * h;
                paint.setShader(new LinearGradient(0, scanY - 26f * d, 0, scanY + 2f * d,
                        new int[]{0x00F5A623, 0x1AF5A623}, null, Shader.TileMode.CLAMP));
                c.drawRect(0, scanY - 26f * d, w, scanY + 2f * d, paint);
                paint.setShader(null);
            }

            // 6. Muzzle flash light bloom
            if (muzzleLife > 0f) {
                float mf = Math.min(1f, muzzleLife / 0.10f);
                int coreA = Math.round(235f * mf);
                int haloA = Math.round(130f * mf);
                flashPaint.setShader(new RadialGradient(
                        muzzleX, muzzleY, muzzleSize * 2.1f,
                        new int[]{(coreA << 24) | 0xFFF3B0, (haloA << 24) | 0xFF7B1A, 0x00FF3B00},
                        new float[]{0f, 0.32f, 1f},
                        Shader.TileMode.CLAMP));
                c.drawCircle(muzzleX, muzzleY, muzzleSize * 2.1f, flashPaint);
                flashPaint.setShader(null);
            }

            // 7. Fast glowing bullet tracers
            for (int i = 0; i < TRACER_COUNT; i++) {
                if (!trActive[i]) continue;
                float norm = Math.max(0.001f, (float) Math.hypot(trVx[i], trVy[i]));
                float tx = trX[i] - (trVx[i] / norm) * trLen[i];
                float ty = trY[i] - (trVy[i] / norm) * trLen[i];
                float alphaF = Math.min(1f, trLife[i] * 3.5f);
                tracerPaint.setStrokeWidth(2.6f * d);
                tracerPaint.setShader(new LinearGradient(tx, ty, trX[i], trY[i],
                        new int[]{0x00FF6B1A, (Math.round(170f * alphaF) << 24) | 0xFFA726,
                                (Math.round(255f * alphaF) << 24) | 0xFFF8D6},
                        new float[]{0f, 0.65f, 1f}, Shader.TileMode.CLAMP));
                c.drawLine(tx, ty, trX[i], trY[i], tracerPaint);
            }
            tracerPaint.setShader(null);

            // 8. Rising fire embers with warm glow halo
            float dimFactor = dimmer ? 0.45f : 1f;
            for (int i = 0; i < EMBER_COUNT; i++) {
                float lf = eLife[i] * dimFactor;
                int haloA = Math.min(255, Math.round(92f * lf));
                int coreA = Math.min(255, Math.round(235f * lf));
                flashPaint.setColor((haloA << 24) | 0xFF5A14);
                c.drawCircle(eX[i], eY[i], eSize[i] * 2.4f, flashPaint);
                flashPaint.setColor((coreA << 24) | 0xFFD166);
                c.drawCircle(eX[i], eY[i], eSize[i], flashPaint);
            }

            // 9. Impact sparks
            for (int i = 0; i < SPARK_COUNT; i++) {
                if (!spActive[i]) continue;
                float sf = Math.max(0f, spLife[i] / spMaxLife[i]);
                int sa = Math.min(255, Math.round(255f * sf));
                tracerPaint.setStrokeWidth((1.4f + sf) * d);
                tracerPaint.setColor((sa << 24) | 0xFFE082);
                c.drawLine(spX[i], spY[i], spX[i] - spVx[i] * 0.028f, spY[i] - spVy[i] * 0.028f, tracerPaint);
            }

            // 10. Drifting warm dust motes
            for (int i = 0; i < DUST_COUNT; i++) {
                int da = Math.round(255f * dAlpha[i] * dimFactor);
                flashPaint.setColor((da << 24) | 0xD9C2A3);
                c.drawCircle(dX[i], dY[i], dSize[i], flashPaint);
            }

            // 11. Outer cockpit vignette
            paint.setShader(vignetteGradient);
            c.drawRect(-10f, -10f, w + 10f, h + 10f, paint);
            paint.setShader(null);
            c.restore();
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

            // Glowing skull-mask visor glint warmed by battlefield fire
            silhouettePaint.setColor(dimmer ? 0x16FFAA44 : 0x36FF9E3D);
            c.drawCircle(cx - headR * 0.30f, headCy - headR * 0.04f, headR * 0.16f, silhouettePaint);
            c.drawCircle(cx + headR * 0.30f, headCy - headR * 0.04f, headR * 0.16f, silhouettePaint);
        }
    }

    /** Industrial scrolling caution/hazard stripe bar matching the AO2 tactical cockpit mockup. */
    public static final class TacticalHazardBarView extends View {
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stripePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path stripePath = new Path();
        private final float d;
        private float offset = 0f;
        private int stripeColor = 0xAA8C6324;
        private final Runnable ticker = new Runnable() {
            @Override
            public void run() {
                if (!isAttachedToWindow()) return;
                offset = (offset + 0.55f * d) % (12f * d);
                invalidate();
                postOnAnimation(this);
            }
        };

        public TacticalHazardBarView(Context context) {
            super(context);
            this.d = context.getResources().getDisplayMetrics().density;
            bgPaint.setColor(0x550C1016);
            stripePaint.setStyle(Paint.Style.FILL);
        }

        public void setStripeColor(int color) {
            this.stripeColor = color;
            invalidate();
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            removeCallbacks(ticker);
            postOnAnimation(ticker);
        }

        @Override
        protected void onDetachedFromWindow() {
            removeCallbacks(ticker);
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            c.drawRect(0, 0, w, h, bgPaint);
            stripePaint.setColor(stripeColor);
            float period = 12f * d;
            float stripeW = 5.5f * d;
            c.save();
            c.clipRect(0, 0, w, h);
            for (float x = -period * 2f + offset; x < w + period; x += period) {
                stripePath.reset();
                stripePath.moveTo(x, h);
                stripePath.lineTo(x + stripeW, h);
                stripePath.lineTo(x + stripeW + h * 0.9f, 0);
                stripePath.lineTo(x + h * 0.9f, 0);
                stripePath.close();
                c.drawPath(stripePath, stripePaint);
            }
            c.restore();
        }
    }

    /** Animated sweeping ECG readiness pulse waveform shown inside "PRONTO PARA OPERAÇÃO". */
    public static final class TacticalPulseView extends View {
        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint headPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path wave = new Path();
        private int accentColor = 0xFF56F08A;
        private float sweepFrac = 0.72f;
        private final float d;
        private final Runnable sweepTicker = new Runnable() {
            @Override
            public void run() {
                if (!isAttachedToWindow()) return;
                sweepFrac += 0.011f;
                if (sweepFrac > 1.25f) sweepFrac = 0f;
                invalidate();
                postOnAnimation(this);
            }
        };

        public TacticalPulseView(Context context) {
            super(context);
            this.d = context.getResources().getDisplayMetrics().density;
            init();
        }

        public TacticalPulseView(Context context, AttributeSet attrs) {
            super(context, attrs);
            this.d = context.getResources().getDisplayMetrics().density;
            init();
        }

        private void init() {
            gridPaint.setColor(0x1F56F08A);
            gridPaint.setStrokeWidth(0.9f * d);
            glowPaint.setStyle(Paint.Style.STROKE);
            glowPaint.setStrokeWidth(4.8f * d);
            glowPaint.setStrokeCap(Paint.Cap.ROUND);
            glowPaint.setStrokeJoin(Paint.Join.ROUND);
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(1.9f * d);
            linePaint.setStrokeCap(Paint.Cap.ROUND);
            linePaint.setStrokeJoin(Paint.Join.ROUND);
            headPaint.setStyle(Paint.Style.FILL);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            removeCallbacks(sweepTicker);
            postOnAnimation(sweepTicker);
        }

        @Override
        protected void onDetachedFromWindow() {
            removeCallbacks(sweepTicker);
            super.onDetachedFromWindow();
        }

        public void setAccentColor(int color) {
            this.accentColor = color;
            invalidate();
        }

        private float sampleWaveY(float t, float mid, float amp) {
            if (t > 0.24f && t < 0.31f) return mid - amp * 0.26f * ((t - 0.24f) / 0.07f);
            if (t >= 0.31f && t < 0.37f) return mid - amp * 0.26f + amp * 0.44f * ((t - 0.31f) / 0.06f);
            if (t >= 0.37f && t < 0.44f) return mid + amp * 0.18f - amp * 1.14f * ((t - 0.37f) / 0.07f);
            if (t >= 0.44f && t < 0.51f) return mid - amp * 0.96f + amp * 1.68f * ((t - 0.44f) / 0.07f);
            if (t >= 0.51f && t < 0.58f) return mid + amp * 0.72f - amp * 1.16f * ((t - 0.51f) / 0.07f);
            if (t >= 0.58f && t < 0.65f) return mid - amp * 0.44f + amp * 0.58f * ((t - 0.58f) / 0.07f);
            if (t >= 0.65f && t < 0.73f) return mid + amp * 0.14f * (1f - (t - 0.65f) / 0.08f);
            return mid;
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

            // Bright phosphor scanning dot sweeping across the heartbeat waveform
            if (sweepFrac <= 1.0f) {
                float hx = sweepFrac * w;
                float hy = sampleWaveY(sweepFrac, mid, amp);
                headPaint.setColor((accentColor & 0x00FFFFFF) | 0x66000000);
                c.drawCircle(hx, hy, 5.5f * d, headPaint);
                headPaint.setColor(0xFFFFFFFF);
                c.drawCircle(hx, hy, 2.2f * d, headPaint);
            }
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
