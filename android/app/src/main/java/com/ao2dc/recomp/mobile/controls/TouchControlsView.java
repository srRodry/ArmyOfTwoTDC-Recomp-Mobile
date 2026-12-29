package com.ao2dc.recomp.mobile.controls;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.util.SparseArray;
import android.view.MotionEvent;
import android.view.View;

import com.ao2dc.recomp.mobile.controls.TouchControlModel.ControlId;
import com.ao2dc.recomp.mobile.controls.TouchControlModel.ControlPlacement;
import com.ao2dc.recomp.mobile.controls.TouchControlModel.ControlStyle;
import com.ao2dc.recomp.mobile.controls.TouchControlModel.StickOutput;
import com.ao2dc.recomp.mobile.core.AppPrefs;
import com.ao2dc.recomp.mobile.game.NativeBridge;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;

/**
 * Hardware-accelerated tactical touch HUD tailored to Army of Two: The Devil's Cartel.
 *
 * Highlights:
 *   - Floating/fixed left movement stick with outer-ring Roadie Run auto-sprint lock
 *   - Right-half drag-to-look camera with dual hip-fire / ADS sensitivity (also works while holding FIRE)
 *   - Dedicated COVER (A), crimson OVERKILL (RB), SNAP (LT+RT), and Partner AI Squad Strip (D-Pad)
 *   - Instant Combat <-> Menu labeling mode for weapon/mask customization menus
 *   - Built-in interactive Layout Editor (drag to move, scale controls, toggle visibility, save/reset)
 */
public final class TouchControlsView extends View {

    public interface HudCallbacks {
        void onAdsStateChanged(boolean adsActive);
        void onLayoutSaved(Map<ControlId, ControlPlacement> layout);
        void onLayoutEditExited();
        void onUserTouchedScreen();
    }

    private static final class ActivePointer {
        final int pointerId;
        ControlId boundControl; // null when acting as free right-half look drag
        boolean drivesCameraLook;
        float lastX;
        float lastY;
        long lastTimeNs;
        float stickOriginX;
        float stickOriginY;

        ActivePointer(int id, float x, float y, long timeNs) {
            this.pointerId = id;
            this.lastX = x;
            this.lastY = y;
            this.lastTimeNs = timeNs;
        }
    }

    private final Map<ControlId, ControlPlacement> layout = new EnumMap<>(ControlId.class);
    private final EnumSet<ControlId> pressedControls = EnumSet.noneOf(ControlId.class);
    private final SparseArray<ActivePointer> activePointers = new SparseArray<>();

    private HudCallbacks callbacks;
    private AppPrefs.SettingsSnapshot settings = new AppPrefs.SettingsSnapshot();
    private boolean menuMode = false;
    private boolean editMode = false;
    private boolean previewTelemetry = false;
    private boolean hudHiddenForGamepad = false;

    // Live virtual gamepad state
    private int stickLx = 0;
    private int stickLy = 0;
    private boolean autoSprintActive = false;
    private float stickVisualDx = 0f;
    private float stickVisualDy = 0f;
    private float stickDynamicOriginX = -1f;
    private float stickDynamicOriginY = -1f;

    private int lookRx = 0;
    private int lookRy = 0;
    private long lastLookEventMs = 0;
    private int liveGyroX = 0;
    private int liveGyroY = 0;
    private boolean adsToggledOn = false;
    private boolean lastPublishedAds = false;
    private int lastPublishedButtons = 0;
    private int lastPublishedLt = 0;
    private int lastPublishedRt = 0;

    // Interactive layout editor state
    private ControlId selectedEditControl = null;
    private int editorDragPointerId = -1;
    private final RectF editToolbarSave = new RectF();
    private final RectF editToolbarReset = new RectF();
    private final RectF editToolbarScaleMinus = new RectF();
    private final RectF editToolbarScalePlus = new RectF();
    private final RectF editToolbarToggleVis = new RectF();

    // Paints
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tmpRect = new RectF();

    private final Runnable lookDecayRunnable = new Runnable() {
        @Override
        public void run() {
            if (lookRx == 0 && lookRy == 0) return;
            long elapsed = SystemClock.uptimeMillis() - lastLookEventMs;
            if (elapsed > 35) {
                lookRx = 0;
                lookRy = 0;
                pushNativeState();
                if (previewTelemetry) invalidate();
            } else {
                postDelayed(this, 16);
            }
        }
    };

    public TouchControlsView(Context context) {
        super(context);
        setClickable(true);
        setFocusable(false);

        strokePaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStyle(Paint.Style.STROKE);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        subTextPaint.setTextAlign(Paint.Align.CENTER);
        subTextPaint.setTypeface(Typeface.MONOSPACE);
        gridPaint.setColor(0x28F2A92C);
        gridPaint.setStrokeWidth(1.5f);

        setLayoutMap(TouchLayoutStore.buildPresetDefaults(AppPrefs.TOUCH_PRESET_2F));
    }

    public void setCallbacks(HudCallbacks callbacks) {
        this.callbacks = callbacks;
    }

    public void applySettings(AppPrefs.SettingsSnapshot s) {
        this.settings = s != null ? s : new AppPrefs.SettingsSnapshot();
        invalidate();
    }

    public void setLayoutMap(Map<ControlId, ControlPlacement> map) {
        layout.clear();
        for (Map.Entry<ControlId, ControlPlacement> e : map.entrySet()) {
            layout.put(e.getKey(), e.getValue().copy());
        }
        invalidate();
    }

    public Map<ControlId, ControlPlacement> getLayoutCopy() {
        Map<ControlId, ControlPlacement> copy = new EnumMap<>(ControlId.class);
        for (Map.Entry<ControlId, ControlPlacement> e : layout.entrySet()) {
            copy.put(e.getKey(), e.getValue().copy());
        }
        return copy;
    }

    public void setMenuMode(boolean menuMode) {
        this.menuMode = menuMode;
        invalidate();
    }

    public boolean isMenuMode() {
        return menuMode;
    }

    public void setEditMode(boolean editMode) {
        this.editMode = editMode;
        if (editMode) {
            hudHiddenForGamepad = false;
            clearAllInputs();
            selectedEditControl = ControlId.FIRE_RIGHT;
        } else {
            selectedEditControl = null;
            editorDragPointerId = -1;
        }
        invalidate();
    }

    public boolean isEditMode() {
        return editMode;
    }

    public void setPreviewTelemetry(boolean enabled) {
        this.previewTelemetry = enabled;
        invalidate();
    }

    public void setHudHiddenForGamepad(boolean hidden) {
        if (editMode) hidden = false;
        if (this.hudHiddenForGamepad != hidden) {
            this.hudHiddenForGamepad = hidden;
            invalidate();
        }
    }

    public void updateGyroTelemetry(int gx, int gy) {
        this.liveGyroX = gx;
        this.liveGyroY = gy;
        if (previewTelemetry) {
            postInvalidateOnAnimation();
        }
    }

    public void clearAllInputs() {
        activePointers.clear();
        pressedControls.clear();
        stickLx = 0;
        stickLy = 0;
        stickVisualDx = 0f;
        stickVisualDy = 0f;
        stickDynamicOriginX = -1f;
        stickDynamicOriginY = -1f;
        autoSprintActive = false;
        lookRx = 0;
        lookRy = 0;
        adsToggledOn = false;
        pushNativeState();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        if (previewTelemetry) {
            drawTacticalRangeBackdrop(canvas, w, h);
        }

        if (hudHiddenForGamepad && !editMode) {
            return;
        }

        if (editMode) {
            drawEditorGrid(canvas, w, h);
        }

        int baseAlpha = editMode ? 225 : Math.round(TouchControlModel.clamp(settings.hudOpacity, 25, 100) * 2.55f);

        for (ControlPlacement p : layout.values()) {
            if (!p.visible && !editMode) continue;
            float cx = p.normX * w;
            float cy = p.normY * h;
            float radius = p.id.baseRadiusRatio * h * p.scale;

            int alpha = p.visible ? baseAlpha : Math.max(45, baseAlpha / 3);
            if (p.id == ControlId.LEFT_STICK) {
                drawLeftStick(canvas, p, cx, cy, radius, alpha);
            } else {
                drawTacticalButton(canvas, p, cx, cy, radius, alpha);
            }
        }

        if (editMode) {
            drawEditorToolbar(canvas, w, h);
        } else if (previewTelemetry) {
            drawInputTelemetryBanner(canvas, w, h);
        }
    }

    private void drawTacticalRangeBackdrop(Canvas canvas, int w, int h) {
        canvas.drawColor(0xFF0E1218);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0x18F2A92C);
        p.setStrokeWidth(1.5f);
        float step = Math.max(48f, h / 10f);
        for (float x = step; x < w; x += step) canvas.drawLine(x, 0, x, h, p);
        for (float y = step; y < h; y += step) canvas.drawLine(0, y, w, y, p);

        // Tactical Crosshair responding to look + gyro deflection
        float retX = w * 0.5f + ((lookRx + liveGyroX) / 32767f) * (w * 0.14f);
        float retY = h * 0.45f - ((lookRy + liveGyroY) / 32767f) * (h * 0.18f);
        boolean ads = isAdsCurrentlyActive();
        boolean firing = lastPublishedRt > 10;

        p.setColor(firing ? 0xFFE53232 : (ads ? 0xFFF2A92C : 0xCC9AA6B8));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(ads ? 3f : 2f);
        float gap = ads ? 8f : 16f;
        float arm = ads ? 14f : 22f;
        canvas.drawLine(retX - gap - arm, retY, retX - gap, retY, p);
        canvas.drawLine(retX + gap, retY, retX + gap + arm, retY, p);
        canvas.drawLine(retX, retY - gap - arm, retX, retY - gap, p);
        canvas.drawLine(retX, retY + gap, retX, retY + gap + arm, p);
        canvas.drawCircle(retX, retY, ads ? 4f : 2.5f, p);
    }

    private void drawLeftStick(Canvas canvas, ControlPlacement p, float defaultCx, float defaultCy,
                               float radius, int alpha) {
        float cx = (!editMode && stickDynamicOriginX >= 0f) ? stickDynamicOriginX : defaultCx;
        float cy = (!editMode && stickDynamicOriginY >= 0f) ? stickDynamicOriginY : defaultCy;

        // Outer tactical ring
        fillPaint.setColor(Color.argb(Math.round(alpha * 0.28f), 18, 22, 28));
        canvas.drawCircle(cx, cy, radius, fillPaint);

        strokePaint.setStrokeWidth(selectedEditControl == p.id ? 4.5f : 2.5f);
        strokePaint.setColor(selectedEditControl == p.id
                ? Color.argb(255, 255, 196, 87)
                : (autoSprintActive ? Color.argb(alpha, 242, 169, 44) : Color.argb(alpha, 164, 176, 194)));
        canvas.drawCircle(cx, cy, radius, strokePaint);

        // Auto-sprint chevron at top of stick ring
        if (settings.autoSprint) {
            subTextPaint.setTextSize(Math.max(18f, radius * 0.20f));
            subTextPaint.setColor(autoSprintActive
                    ? Color.argb(255, 242, 169, 44)
                    : Color.argb(Math.round(alpha * 0.65f), 164, 176, 194));
            canvas.drawText(autoSprintActive ? "▲ SPRINT" : "▲", cx, cy - radius * 0.72f, subTextPaint);
        }

        // Inner thumb nub
        float nubR = radius * 0.42f;
        float nubX = cx + stickVisualDx;
        float nubY = cy + stickVisualDy;
        fillPaint.setColor(autoSprintActive
                ? Color.argb(alpha, 242, 169, 44)
                : Color.argb(Math.round(alpha * 0.72f), 46, 56, 72));
        canvas.drawCircle(nubX, nubY, nubR, fillPaint);
        strokePaint.setStrokeWidth(2.5f);
        strokePaint.setColor(Color.argb(alpha, 242, 169, 44));
        canvas.drawCircle(nubX, nubY, nubR, strokePaint);
    }

    private void drawTacticalButton(Canvas canvas, ControlPlacement p, float cx, float cy,
                                    float radius, int alpha) {
        boolean pressed = pressedControls.contains(p.id)
                || (p.id == ControlId.ADS_LT && adsToggledOn);
        boolean selected = editMode && selectedEditControl == p.id;

        int fillColor;
        int borderColor;
        int labelColor = Color.argb(alpha, 243, 245, 248);

        switch (p.id.style) {
            case OVERKILL:
                fillColor = pressed ? Color.argb(alpha, 229, 50, 50) : Color.argb(Math.round(alpha * 0.42f), 154, 27, 27);
                borderColor = Color.argb(alpha, 255, 82, 82);
                break;
            case FIRE:
            case AUTO_FIRE:
                fillColor = pressed ? Color.argb(alpha, 242, 169, 44) : Color.argb(Math.round(alpha * 0.38f), 34, 42, 54);
                borderColor = Color.argb(alpha, 242, 169, 44);
                if (pressed) labelColor = Color.argb(255, 12, 14, 17);
                break;
            case COVER:
                fillColor = pressed ? Color.argb(alpha, 50, 210, 122) : Color.argb(Math.round(alpha * 0.36f), 26, 36, 44);
                borderColor = Color.argb(alpha, 50, 210, 122);
                if (pressed) labelColor = Color.argb(255, 12, 14, 17);
                break;
            case ADS:
                fillColor = pressed ? Color.argb(alpha, 76, 168, 255) : Color.argb(Math.round(alpha * 0.36f), 24, 34, 48);
                borderColor = Color.argb(alpha, 76, 168, 255);
                break;
            case SQUAD:
                fillColor = pressed ? Color.argb(alpha, 242, 169, 44) : Color.argb(Math.round(alpha * 0.40f), 20, 25, 34);
                borderColor = Color.argb(alpha, 242, 169, 44);
                if (pressed) labelColor = Color.argb(255, 12, 14, 17);
                break;
            default:
                fillColor = pressed ? Color.argb(alpha, 242, 169, 44) : Color.argb(Math.round(alpha * 0.36f), 24, 30, 40);
                borderColor = Color.argb(alpha, 164, 176, 194);
                if (pressed) labelColor = Color.argb(255, 12, 14, 17);
                break;
        }

        if (selected) {
            borderColor = Color.argb(255, 255, 214, 102);
        }

        boolean pillShape = (p.id.style == ControlStyle.SQUAD || p.id.style == ControlStyle.SYSTEM);
        if (pillShape) {
            float halfW = radius * 1.28f;
            float halfH = radius * 0.72f;
            tmpRect.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH);
            fillPaint.setColor(fillColor);
            canvas.drawRoundRect(tmpRect, halfH * 0.45f, halfH * 0.45f, fillPaint);
            strokePaint.setStrokeWidth(selected ? 4.5f : 2.2f);
            strokePaint.setColor(borderColor);
            canvas.drawRoundRect(tmpRect, halfH * 0.45f, halfH * 0.45f, strokePaint);
        } else {
            if (p.id.style == ControlStyle.OVERKILL) {
                glowPaint.setStrokeWidth(3f);
                glowPaint.setColor(Color.argb(Math.round(alpha * 0.45f), 255, 82, 82));
                canvas.drawCircle(cx, cy, radius * 1.13f, glowPaint);
            }
            fillPaint.setColor(fillColor);
            canvas.drawCircle(cx, cy, radius, fillPaint);
            strokePaint.setStrokeWidth(selected ? 4.5f : (pressed ? 3.5f : 2.4f));
            strokePaint.setColor(borderColor);
            canvas.drawCircle(cx, cy, radius, strokePaint);
        }

        String mainText = menuMode ? p.id.menuLabel : p.id.combatLabel;
        String subText = menuMode ? p.id.combatLabel : p.id.menuLabel;

        textPaint.setColor(labelColor);
        textPaint.setTextSize(Math.max(16f, radius * (mainText.length() > 5 ? 0.34f : 0.42f)));
        float baselineOffset = pillShape ? (textPaint.getTextSize() * 0.35f) : (textPaint.getTextSize() * 0.10f);
        canvas.drawText(mainText, cx, cy + baselineOffset, textPaint);

        if (!pillShape) {
            subTextPaint.setColor(Color.argb(Math.round(alpha * 0.72f), 242, 169, 44));
            subTextPaint.setTextSize(Math.max(13f, radius * 0.25f));
            canvas.drawText(subText, cx, cy + radius * 0.56f, subTextPaint);
        }
    }

    private void drawEditorGrid(Canvas canvas, int w, int h) {
        canvas.drawColor(0x55000000);
        for (int i = 1; i < 10; i++) {
            float x = (w * i) / 10f;
            float y = (h * i) / 10f;
            canvas.drawLine(x, 0, x, h, gridPaint);
            canvas.drawLine(0, y, w, y, gridPaint);
        }
    }

    private void drawEditorToolbar(Canvas canvas, int w, int h) {
        float barH = Math.max(54f, h * 0.095f);
        float barW = Math.min(w * 0.88f, 880f);
        float left = (w - barW) * 0.5f;
        float top = Math.max(12f, h * 0.02f);

        tmpRect.set(left, top, left + barW, top + barH);
        fillPaint.setColor(0xEA141921);
        canvas.drawRoundRect(tmpRect, 14f, 14f, fillPaint);
        strokePaint.setStrokeWidth(2.5f);
        strokePaint.setColor(0xFFF2A92C);
        canvas.drawRoundRect(tmpRect, 14f, 14f, strokePaint);

        float pad = 8f;
        float segW = barW / 6f;
        String selName = selectedEditControl != null ? selectedEditControl.combatLabel : "SELECT";
        ControlPlacement sel = selectedEditControl != null ? layout.get(selectedEditControl) : null;
        String scaleTxt = sel != null ? String.format(Locale.US, "%s %.0f%%", selName, sel.scale * 100f) : selName;

        textPaint.setTextSize(Math.max(18f, barH * 0.30f));
        textPaint.setColor(0xFFFFC457);
        canvas.drawText(scaleTxt, left + segW * 0.9f, top + barH * 0.62f, textPaint);

        editToolbarScaleMinus.set(left + segW * 1.8f, top + pad, left + segW * 2.55f, top + barH - pad);
        editToolbarScalePlus.set(left + segW * 2.65f, top + pad, left + segW * 3.40f, top + barH - pad);
        editToolbarToggleVis.set(left + segW * 3.50f, top + pad, left + segW * 4.35f, top + barH - pad);
        editToolbarReset.set(left + segW * 4.45f, top + pad, left + segW * 5.18f, top + barH - pad);
        editToolbarSave.set(left + segW * 5.25f, top + pad, left + barW - pad, top + barH - pad);

        drawToolbarChip(canvas, editToolbarScaleMinus, "SIZE -", 0xFF222A36, 0xFFF3F5F8);
        drawToolbarChip(canvas, editToolbarScalePlus, "SIZE +", 0xFF222A36, 0xFFF3F5F8);
        String visLabel = (sel != null && !sel.visible) ? "SHOW" : "HIDE";
        drawToolbarChip(canvas, editToolbarToggleVis, visLabel, 0xFF222A36, 0xFFFFC457);
        drawToolbarChip(canvas, editToolbarReset, "RESET", 0xFF5A1A1A, 0xFFFFD0D0);
        drawToolbarChip(canvas, editToolbarSave, "SAVE", 0xFFF2A92C, 0xFF0C0E11);
    }

    private void drawToolbarChip(Canvas canvas, RectF r, String label, int bg, int fg) {
        fillPaint.setColor(bg);
        canvas.drawRoundRect(r, 8f, 8f, fillPaint);
        textPaint.setColor(fg);
        textPaint.setTextSize(Math.max(16f, r.height() * 0.36f));
        canvas.drawText(label, r.centerX(), r.centerY() + textPaint.getTextSize() * 0.35f, textPaint);
    }

    private void drawInputTelemetryBanner(Canvas canvas, int w, int h) {
        String info = String.format(Locale.US,
                "LS:(%d,%d)%s  RS:(%d,%d)  GYRO:(%d,%d)  LT:%d RT:%d  BTN:0x%04X",
                stickLx, stickLy, autoSprintActive ? "[SPRINT]" : "",
                lookRx, lookRy, liveGyroX, liveGyroY,
                lastPublishedLt, lastPublishedRt, lastPublishedButtons);
        subTextPaint.setTextSize(Math.max(18f, h * 0.025f));
        subTextPaint.setColor(0xFFF2A92C);
        float y = h * 0.96f;
        fillPaint.setColor(0xAA0C0E11);
        canvas.drawRect(w * 0.15f, y - 28f, w * 0.85f, y + 10f, fillPaint);
        canvas.drawText(info, w * 0.5f, y, subTextPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (callbacks != null) {
            callbacks.onUserTouchedScreen();
        }
        if (hudHiddenForGamepad && !editMode) {
            hudHiddenForGamepad = false;
            invalidate();
        }

        if (editMode) {
            return handleEditorTouch(event);
        }

        int action = event.getActionMasked();
        int idx = event.getActionIndex();
        int pointerId = event.getPointerId(idx);
        long nowNs = SystemClock.elapsedRealtimeNanos();

        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                float x = event.getX(idx);
                float y = event.getY(idx);
                ActivePointer ap = new ActivePointer(pointerId, x, y, nowNs);
                ControlId hit = hitTestControl(x, y, false);
                if (hit != null) {
                    ap.boundControl = hit;
                    if (hit == ControlId.LEFT_STICK) {
                        ap.stickOriginX = x;
                        ap.stickOriginY = y;
                        stickDynamicOriginX = x;
                        stickDynamicOriginY = y;
                    } else {
                        pressedControls.add(hit);
                        if (hit == ControlId.ADS_LT && settings.adsToggleMode) {
                            adsToggledOn = !adsToggledOn;
                        }
                        // Allow smooth drag-to-aim while holding Fire / Snap / ADS on right half!
                        if (hit == ControlId.FIRE_RIGHT || hit == ControlId.AUTO_ADS_FIRE
                                || hit == ControlId.ADS_LT) {
                            ap.drivesCameraLook = true;
                        }
                    }
                } else if (x < getWidth() * 0.42f && !hasActiveStickPointer()) {
                    // Floating left stick anywhere on lower-left open zone
                    ap.boundControl = ControlId.LEFT_STICK;
                    ap.stickOriginX = x;
                    ap.stickOriginY = y;
                    stickDynamicOriginX = x;
                    stickDynamicOriginY = y;
                } else {
                    // Open right-half area: drag-to-look camera
                    ap.drivesCameraLook = true;
                }
                activePointers.put(pointerId, ap);
                pushNativeState();
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                boolean lookUpdated = false;
                for (int i = 0; i < event.getPointerCount(); i++) {
                    int pid = event.getPointerId(i);
                    ActivePointer ap = activePointers.get(pid);
                    if (ap == null) continue;
                    float x = event.getX(i);
                    float y = event.getY(i);
                    float dx = x - ap.lastX;
                    float dy = y - ap.lastY;
                    float dtSec = Math.max(0.004f, (nowNs - ap.lastTimeNs) / 1_000_000_000f);

                    if (ap.boundControl == ControlId.LEFT_STICK) {
                        ControlPlacement sp = layout.get(ControlId.LEFT_STICK);
                        float rad = (sp != null ? sp.id.baseRadiusRatio * getHeight() * sp.scale : getHeight() * 0.12f);
                        float ox = x - ap.stickOriginX;
                        float oy = y - ap.stickOriginY;
                        StickOutput out = TouchControlModel.computeStickAxes(ox, oy, rad, settings.autoSprint);
                        stickLx = out.axisX;
                        stickLy = out.axisY;
                        autoSprintActive = out.autoSprint;
                        float mag = (float) Math.hypot(ox, oy);
                        if (mag > rad && mag > 1f) {
                            stickVisualDx = (ox / mag) * rad;
                            stickVisualDy = (oy / mag) * rad;
                        } else {
                            stickVisualDx = ox;
                            stickVisualDy = oy;
                        }
                    } else if (ap.drivesCameraLook) {
                        int[] look = TouchControlModel.computeLookAxes(
                                dx, dy, getHeight(), dtSec,
                                isAdsCurrentlyActive(),
                                settings.hipSensitivity,
                                settings.adsSensitivity,
                                settings.invertY);
                        lookRx = look[0];
                        lookRy = look[1];
                        lastLookEventMs = SystemClock.uptimeMillis();
                        lookUpdated = true;
                    }

                    ap.lastX = x;
                    ap.lastY = y;
                    ap.lastTimeNs = nowNs;
                }
                if (lookUpdated) {
                    removeCallbacks(lookDecayRunnable);
                    postDelayed(lookDecayRunnable, 24);
                }
                pushNativeState();
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_CANCEL: {
                ActivePointer ap = activePointers.get(pointerId);
                activePointers.remove(pointerId);
                if (ap != null) {
                    if (ap.boundControl == ControlId.LEFT_STICK) {
                        stickLx = 0;
                        stickLy = 0;
                        stickVisualDx = 0f;
                        stickVisualDy = 0f;
                        stickDynamicOriginX = -1f;
                        stickDynamicOriginY = -1f;
                        autoSprintActive = false;
                    } else if (ap.boundControl != null) {
                        rebuildPressedSet();
                    }
                    if (ap.drivesCameraLook) {
                        lookRx = 0;
                        lookRy = 0;
                    }
                }
                if (action == MotionEvent.ACTION_CANCEL) {
                    clearAllInputs();
                } else {
                    pushNativeState();
                    invalidate();
                }
                return true;
            }
            default:
                return super.onTouchEvent(event);
        }
    }

    private boolean handleEditorTouch(MotionEvent event) {
        int action = event.getActionMasked();
        float x = event.getX();
        float y = event.getY();

        if (action == MotionEvent.ACTION_DOWN) {
            if (editToolbarSave.contains(x, y)) {
                setEditMode(false);
                if (callbacks != null) {
                    callbacks.onLayoutSaved(getLayoutCopy());
                    callbacks.onLayoutEditExited();
                }
                return true;
            }
            if (editToolbarReset.contains(x, y)) {
                setLayoutMap(TouchLayoutStore.buildPresetDefaults(settings.touchPreset));
                return true;
            }
            if (selectedEditControl != null) {
                ControlPlacement p = layout.get(selectedEditControl);
                if (p != null) {
                    if (editToolbarScaleMinus.contains(x, y)) {
                        p.scale = TouchControlModel.clamp(p.scale - 0.10f, 0.6f, 1.6f);
                        invalidate();
                        return true;
                    }
                    if (editToolbarScalePlus.contains(x, y)) {
                        p.scale = TouchControlModel.clamp(p.scale + 0.10f, 0.6f, 1.6f);
                        invalidate();
                        return true;
                    }
                    if (editToolbarToggleVis.contains(x, y)) {
                        p.visible = !p.visible;
                        invalidate();
                        return true;
                    }
                }
            }

            ControlId hit = hitTestControl(x, y, true);
            if (hit != null) {
                selectedEditControl = hit;
                editorDragPointerId = event.getPointerId(0);
                invalidate();
            }
            return true;
        } else if (action == MotionEvent.ACTION_MOVE && editorDragPointerId >= 0 && selectedEditControl != null) {
            ControlPlacement p = layout.get(selectedEditControl);
            if (p != null && getWidth() > 0 && getHeight() > 0) {
                float nx = Math.round((x / getWidth()) * 100f) / 100f;
                float ny = Math.round((y / getHeight()) * 100f) / 100f;
                p.normX = TouchControlModel.clamp(nx, 0.04f, 0.96f);
                p.normY = TouchControlModel.clamp(ny, 0.08f, 0.94f);
                invalidate();
            }
            return true;
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            editorDragPointerId = -1;
            return true;
        }
        return true;
    }

    private ControlId hitTestControl(float x, float y, boolean includeHidden) {
        int w = getWidth();
        int h = getHeight();
        ControlId best = null;
        float bestDist = Float.MAX_VALUE;
        for (ControlPlacement p : layout.values()) {
            if (!p.visible && !includeHidden) continue;
            float cx = p.normX * w;
            float cy = p.normY * h;
            float r = p.id.baseRadiusRatio * h * p.scale * 1.18f; // generous hit target
            float dist = (float) Math.hypot(x - cx, y - cy);
            if (dist <= r && dist < bestDist) {
                best = p.id;
                bestDist = dist;
            }
        }
        return best;
    }

    private boolean hasActiveStickPointer() {
        for (int i = 0; i < activePointers.size(); i++) {
            if (activePointers.valueAt(i).boundControl == ControlId.LEFT_STICK) return true;
        }
        return false;
    }

    private void rebuildPressedSet() {
        pressedControls.clear();
        for (int i = 0; i < activePointers.size(); i++) {
            ControlId cid = activePointers.valueAt(i).boundControl;
            if (cid != null && cid != ControlId.LEFT_STICK) {
                pressedControls.add(cid);
            }
        }
    }

    private boolean isAdsCurrentlyActive() {
        return pressedControls.contains(ControlId.ADS_LT)
                || pressedControls.contains(ControlId.AUTO_ADS_FIRE)
                || adsToggledOn;
    }

    private void pushNativeState() {
        int buttons = 0;
        for (ControlId id : pressedControls) {
            buttons |= id.buttonMask;
        }
        if (autoSprintActive) {
            buttons |= TouchControlModel.BTN_LS;
        }

        boolean ads = isAdsCurrentlyActive();
        boolean fire = pressedControls.contains(ControlId.FIRE_RIGHT)
                || pressedControls.contains(ControlId.FIRE_LEFT)
                || pressedControls.contains(ControlId.AUTO_ADS_FIRE);

        int lt = ads ? 255 : 0;
        int rt = fire ? 255 : 0;

        lastPublishedButtons = buttons;
        lastPublishedLt = lt;
        lastPublishedRt = rt;

        if (ads != lastPublishedAds) {
            lastPublishedAds = ads;
            if (callbacks != null) {
                callbacks.onAdsStateChanged(ads);
            }
        }

        NativeBridge.setTouchState(buttons, lt, rt, stickLx, stickLy, lookRx, lookRy);
    }
}
