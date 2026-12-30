package com.ao2dc.recomp.mobile.hud;

import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.ao2dc.recomp.mobile.R;
import com.ao2dc.recomp.mobile.core.AppPrefs;
import com.ao2dc.recomp.mobile.ui.TacticalChrome;
import com.ao2dc.recomp.mobile.ui.TacticalChrome.IconKind;
import com.ao2dc.recomp.mobile.ui.TacticalChrome.PlateStyle;
import com.ao2dc.recomp.mobile.ui.TacticalChrome.TacticalIconView;
import com.ao2dc.recomp.mobile.ui.TacticalUiHelper;
import com.ao2dc.recomp.mobile.ui.TacticalWidgets.TacticalFrametimeView;
import com.ao2dc.recomp.mobile.ui.TacticalWidgets.TacticalLedSliderView;

/**
 * In-game Army of Two: The Devil's Cartel Real-Time Tactical Console & Top Command Bar.
 *
 * Collapsed state:
 *   - Compact top-left beveled [Skull ☰ AO2] command tab joined seamlessly with the single-line
 *     live telemetry bar (FPS · ms · Temp · Driver).
 *
 * Expanded state ("PAINEL TÁTICO EM TEMPO REAL"):
 *   - Full-screen translucent tactical console with left beveled tab rail, center riveted
 *     real-time tuning console (frametime graph, resolution, AA, LED sliders for gyro & HUD
 *     opacity, control profiles), and right rapid-action rail (RETOMAR OPERAÇÃO, EDITAR LAYOUT
 *     DO HUD, CALIBRAR GIROSCÓPIO, SNAPSHOT RÁPIDO).
 */
public final class TacticalDrawerView extends FrameLayout {

    public interface DrawerActions {
        void onToggleCombatMenuMode();
        void onOpenLayoutEditor();
        void onSelectTouchPreset(String presetId);
        void onSelectGyroMode(String gyroMode);
        void onGyroSensitivityChanged(float sensitivity);
        void onHudOpacityChanged(int opacityPercent);
        void onSelectResolutionHeight(int height);
        void onSelectAntiAliasing(String aaMode);
        void onTogglePerfHud();
        void onCalibrateGyro();
        void onQuickSaveBackup();
        void onToggleMuteAudio();
        void onToggleHaptics();
        void onExitToLauncher();
    }

    private final LinearLayout topCommandBar;
    private final PerfHudView compactTelemetryBar;
    private final LinearLayout consoleOverlay;

    private final TacticalFrametimeView frametimeView;
    private final TextView consoleGpuBadge;

    // Left nav tabs
    private final LinearLayout tabPerf;
    private final LinearLayout tabControls;
    private final LinearLayout tabAudio;
    private final LinearLayout tabSaves;
    private int activeTab = 0;

    // Center tab containers
    private final LinearLayout panePerf;
    private final LinearLayout paneControls;
    private final LinearLayout paneAudio;
    private final LinearLayout paneSaves;

    // Interactive segmented controls & sliders
    private TextView segRes480, segRes540, segRes720;
    private TextView segAaOff, segAaFxaa, segAaUltra;
    private TextView segProf2f, segProf3f, segProf4f;
    private TextView segCtrl2f, segCtrl3f, segCtrl4f, segCtrlClassic;
    private TextView segGyroOff, segGyroAds, segGyroAlways;
    private TacticalLedSliderView sliderGyroPerf;
    private TacticalLedSliderView sliderOpacityPerf;
    private TacticalLedSliderView sliderGyroCtrl;
    private TacticalLedSliderView sliderOpacityCtrl;
    private TextView btnAudioMute;
    private TextView btnAudioPerfBar;
    private TextView btnAudioHaptics;
    private TextView btnAudioHudMode;

    private DrawerActions actions;
    private boolean expanded = false;
    private AppPrefs.SettingsSnapshot currentSettings = new AppPrefs.SettingsSnapshot();
    private boolean currentMenuMode = false;
    private boolean currentMuted = false;

    public TacticalDrawerView(Context context) {
        super(context);
        int dp4 = dp(4);
        int dp8 = dp(8);

        // =========================================================================
        // 1. COLLAPSED TOP-LEFT INTEGRATED COMMAND + TELEMETRY STRIP (matches k1pk3x.jpg)
        // =========================================================================
        topCommandBar = new LinearLayout(context);
        topCommandBar.setOrientation(LinearLayout.HORIZONTAL);
        topCommandBar.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout ao2Btn = new LinearLayout(context);
        ao2Btn.setOrientation(LinearLayout.HORIZONTAL);
        ao2Btn.setGravity(Gravity.CENTER_VERTICAL);
        ao2Btn.setBackground(TacticalChrome.plate(context, PlateStyle.AMBER_ACTIVE, false));
        ao2Btn.setPadding(dp(8), dp(4), dp(10), dp(4));
        ao2Btn.setClickable(true);
        ao2Btn.setFocusable(true);
        ao2Btn.setOnClickListener(v -> toggleDrawer());

        TacticalIconView miniSkull = new TacticalIconView(context, IconKind.SKULL_CREST);
        ao2Btn.addView(miniSkull, new LinearLayout.LayoutParams(dp(18), dp(18)));

        TextView ao2Label = new TextView(context);
        ao2Label.setText("☰ AO2");
        ao2Label.setTextColor(0xFFF8FAFC);
        ao2Label.setTextSize(11f);
        ao2Label.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        ao2Label.setLetterSpacing(0.05f);
        LinearLayout.LayoutParams alLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alLp.setMarginStart(dp(5));
        ao2Btn.addView(ao2Label, alLp);

        topCommandBar.addView(ao2Btn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(30)));

        compactTelemetryBar = new PerfHudView(context);
        LinearLayout.LayoutParams teleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(28));
        teleLp.setMarginStart(dp(4));
        topCommandBar.addView(compactTelemetryBar, teleLp);

        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barLp.gravity = Gravity.TOP | Gravity.START;
        barLp.setMargins(dp8, dp(6), 0, 0);
        addView(topCommandBar, barLp);

        // =========================================================================
        // 2. FULL-SCREEN REAL-TIME TACTICAL PAUSE CONSOLE (matches 2rv882.jpg)
        // =========================================================================
        consoleOverlay = new LinearLayout(context);
        consoleOverlay.setOrientation(LinearLayout.VERTICAL);
        consoleOverlay.setBackgroundColor(0xDE0B0E14);
        consoleOverlay.setPadding(dp(14), dp(8), dp(14), dp(6));
        consoleOverlay.setClickable(true);
        consoleOverlay.setVisibility(View.GONE);

        // Top Bar
        LinearLayout hdr = new LinearLayout(context);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);

        TacticalIconView crest = new TacticalIconView(context, IconKind.SKULL_CREST);
        hdr.addView(crest, new LinearLayout.LayoutParams(dp(34), dp(34)));

        LinearLayout titleCol = new LinearLayout(context);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tcLp.setMarginStart(dp(8));

        TextView title = new TextView(context);
        title.setText("ARMY OF TWO: THE DEVIL'S CARTEL");
        title.setTextColor(0xFFEFF3F8);
        title.setTextSize(14f);
        title.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        title.setLetterSpacing(0.05f);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        titleCol.addView(title);

        TextView sub = new TextView(context);
        sub.setText(R.string.app_subtitle);
        sub.setTextColor(0xFF94A3B8);
        sub.setTextSize(9f);
        sub.setTypeface(Typeface.MONOSPACE);
        titleCol.addView(sub);
        hdr.addView(titleCol, tcLp);

        LinearLayout gpuPill = new LinearLayout(context);
        gpuPill.setOrientation(LinearLayout.HORIZONTAL);
        gpuPill.setGravity(Gravity.CENTER_VERTICAL);
        gpuPill.setBackground(TacticalChrome.plate(context, PlateStyle.EMERALD_PILL, false));
        gpuPill.setPadding(dp(10), dp(4), dp(12), dp(4));

        View dot = new View(context);
        dot.setBackgroundColor(0xFF4CE088);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(6), dp(6));
        dotLp.setMarginEnd(dp(6));
        gpuPill.addView(dot, dotLp);

        consoleGpuBadge = new TextView(context);
        consoleGpuBadge.setText("VULKAN READY");
        consoleGpuBadge.setTextColor(0xFFA7F3D0);
        consoleGpuBadge.setTextSize(9.5f);
        consoleGpuBadge.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        gpuPill.addView(consoleGpuBadge);
        hdr.addView(gpuPill);

        consoleOverlay.addView(hdr, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View line = new View(context);
        line.setBackgroundColor(0x44475569);
        LinearLayout.LayoutParams lineLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lineLp.topMargin = dp(5);
        lineLp.bottomMargin = dp(8);
        consoleOverlay.addView(line, lineLp);

        // Main 3-column tactical cockpit body
        LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.HORIZONTAL);
        body.setBaselineAligned(false);

        // --- LEFT NAV RAIL ---
        LinearLayout leftRail = new LinearLayout(context);
        leftRail.setOrientation(LinearLayout.VERTICAL);

        tabPerf = buildNavTab(context, IconKind.VULKAN_CHIP, R.string.console_tab_perf,
                PlateStyle.AMBER_ACTIVE, v -> selectTab(0));
        tabControls = buildNavTab(context, IconKind.GAMEPAD_SMALL, R.string.console_tab_controls,
                PlateStyle.GUNMETAL_CARD, v -> selectTab(1));
        tabAudio = buildNavTab(context, IconKind.AUDIO_WAVE, R.string.console_tab_audio,
                PlateStyle.GUNMETAL_CARD, v -> selectTab(2));
        tabSaves = buildNavTab(context, IconKind.FLOPPY_SAVE, R.string.console_tab_saves,
                PlateStyle.GUNMETAL_CARD, v -> selectTab(3));
        LinearLayout btnExit = buildNavTab(context, IconKind.EXIT_DOOR, R.string.console_exit,
                PlateStyle.CRIMSON_DANGER, v -> {
                    if (actions != null) actions.onExitToLauncher();
                });

        addWeightedRailItem(leftRail, tabPerf, dp(5));
        addWeightedRailItem(leftRail, tabControls, dp(5));
        addWeightedRailItem(leftRail, tabAudio, dp(5));
        addWeightedRailItem(leftRail, tabSaves, dp(5));
        addWeightedRailItem(leftRail, btnExit, 0);

        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 0.23f);
        leftLp.setMarginEnd(dp(10));
        body.addView(leftRail, leftLp);

        // --- CENTER CONSOLE FRAME ---
        LinearLayout centerFrame = new LinearLayout(context);
        centerFrame.setOrientation(LinearLayout.VERTICAL);
        centerFrame.setBackground(TacticalChrome.plate(context, PlateStyle.CONSOLE_FRAME, true));
        centerFrame.setPadding(dp(14), dp(8), dp(14), dp(10));

        TextView consoleHdr = new TextView(context);
        consoleHdr.setText(R.string.console_title);
        consoleHdr.setTextColor(0xFFFFC966);
        consoleHdr.setTextSize(12f);
        consoleHdr.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        consoleHdr.setLetterSpacing(0.08f);
        consoleHdr.setGravity(Gravity.CENTER);
        consoleHdr.setPadding(0, dp(2), 0, dp(6));
        centerFrame.addView(consoleHdr);

        frametimeView = new TacticalFrametimeView(context);
        LinearLayout.LayoutParams ftLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(58));
        ftLp.bottomMargin = dp(6);
        centerFrame.addView(frametimeView, ftLp);

        ScrollView centerScroll = new ScrollView(context);
        centerScroll.setFillViewport(true);
        centerScroll.setVerticalScrollBarEnabled(false);

        FrameLayout tabStack = new FrameLayout(context);
        panePerf = buildPerfPane(context);
        paneControls = buildControlsPane(context);
        paneAudio = buildAudioPane(context);
        paneSaves = buildSavesPane(context);
        paneControls.setVisibility(View.GONE);
        paneAudio.setVisibility(View.GONE);
        paneSaves.setVisibility(View.GONE);

        tabStack.addView(panePerf);
        tabStack.addView(paneControls);
        tabStack.addView(paneAudio);
        tabStack.addView(paneSaves);
        centerScroll.addView(tabStack);

        centerFrame.addView(centerScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout.LayoutParams centerLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 0.54f);
        centerLp.setMarginEnd(dp(10));
        body.addView(centerFrame, centerLp);

        // --- RIGHT ACTION RAIL ---
        LinearLayout rightRail = new LinearLayout(context);
        rightRail.setOrientation(LinearLayout.VERTICAL);

        // Big Crimson "RETOMAR OPERAÇÃO"
        LinearLayout btnResume = new LinearLayout(context);
        btnResume.setOrientation(LinearLayout.VERTICAL);
        btnResume.setGravity(Gravity.CENTER);
        btnResume.setBackground(TacticalChrome.plate(context, PlateStyle.CRIMSON_CTA, true));
        btnResume.setPadding(dp(18), dp(12), dp(18), dp(12));
        btnResume.setClickable(true);
        btnResume.setFocusable(true);
        btnResume.setOnClickListener(v -> closeDrawer());

        TextView resumeTxt = new TextView(context);
        resumeTxt.setText(R.string.console_resume);
        resumeTxt.setTextColor(0xFFFFE4B5);
        resumeTxt.setTextSize(13f);
        resumeTxt.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        resumeTxt.setLetterSpacing(0.06f);
        resumeTxt.setGravity(Gravity.CENTER);
        btnResume.addView(resumeTxt);

        LinearLayout.LayoutParams resLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.55f);
        resLp.bottomMargin = dp(7);
        rightRail.addView(btnResume, resLp);

        LinearLayout btnEditHud = buildNavTab(context, IconKind.HUD_EDIT, R.string.console_edit_hud,
                PlateStyle.SECONDARY_CTA, v -> {
                    closeDrawer();
                    if (actions != null) actions.onOpenLayoutEditor();
                });
        LinearLayout btnCalGyro = buildNavTab(context, IconKind.GYRO_COMPASS, R.string.console_cal_gyro,
                PlateStyle.GUNMETAL_CARD, v -> {
                    if (actions != null) actions.onCalibrateGyro();
                });
        LinearLayout btnSnap = buildNavTab(context, IconKind.CAMERA_SNAP, R.string.console_snapshot,
                PlateStyle.GUNMETAL_CARD, v -> {
                    if (actions != null) actions.onQuickSaveBackup();
                });

        addWeightedRailItem(rightRail, btnEditHud, dp(6));
        addWeightedRailItem(rightRail, btnCalGyro, dp(6));
        addWeightedRailItem(rightRail, btnSnap, 0);

        body.addView(rightRail, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 0.23f));

        consoleOverlay.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Footer
        TextView footer = new TextView(context);
        footer.setText(R.string.footer_tactical);
        footer.setTextColor(0xFF7B8A9E);
        footer.setTextSize(8.5f);
        footer.setTypeface(Typeface.MONOSPACE);
        footer.setLetterSpacing(0.08f);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp4, 0, 0);
        consoleOverlay.addView(footer);

        addView(consoleOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private LinearLayout buildPerfPane(Context ctx) {
        LinearLayout p = new LinearLayout(ctx);
        p.setOrientation(LinearLayout.VERTICAL);

        // Resolution Scale
        addMiniLabel(ctx, p, R.string.console_res_scale);
        LinearLayout resRow = makeSegRow(ctx);
        segRes480 = makeSegBtn(ctx, "480p", v -> {
            currentSettings.resolutionHeight = 480;
            if (actions != null) actions.onSelectResolutionHeight(480);
            refreshControlStates();
        });
        segRes540 = makeSegBtn(ctx, "540p", v -> {
            currentSettings.resolutionHeight = 540;
            if (actions != null) actions.onSelectResolutionHeight(540);
            refreshControlStates();
        });
        segRes720 = makeSegBtn(ctx, "720p", v -> {
            currentSettings.resolutionHeight = 720;
            if (actions != null) actions.onSelectResolutionHeight(720);
            refreshControlStates();
        });
        addSegButtons(resRow, segRes480, segRes540, segRes720);
        p.addView(resRow);

        // Anti-Aliasing (live runtime option!)
        addMiniLabel(ctx, p, R.string.console_aa);
        LinearLayout aaRow = makeSegRow(ctx);
        segAaOff = makeSegBtn(ctx, ctx.getString(R.string.console_aa_off), v -> {
            currentSettings.postAa = "none";
            if (actions != null) actions.onSelectAntiAliasing("none");
            refreshControlStates();
        });
        segAaFxaa = makeSegBtn(ctx, ctx.getString(R.string.console_aa_fxaa), v -> {
            currentSettings.postAa = "fxaa";
            if (actions != null) actions.onSelectAntiAliasing("fxaa");
            refreshControlStates();
        });
        segAaUltra = makeSegBtn(ctx, ctx.getString(R.string.console_aa_high), v -> {
            currentSettings.postAa = "fxaa_extreme";
            if (actions != null) actions.onSelectAntiAliasing("fxaa_extreme");
            refreshControlStates();
        });
        addSegButtons(aaRow, segAaOff, segAaFxaa, segAaUltra);
        p.addView(aaRow);

        // Gyro Sensitivity LED slider
        addMiniLabel(ctx, p, R.string.console_gyro_sens);
        sliderGyroPerf = new TacticalLedSliderView(ctx);
        sliderGyroPerf.configure(10, 200, 100, val -> {
            float sens = val / 100f;
            currentSettings.gyroSensitivity = sens;
            if (sliderGyroCtrl != null) sliderGyroCtrl.setValue(val);
            if (actions != null) actions.onGyroSensitivityChanged(sens);
        });
        p.addView(sliderGyroPerf, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(26)));

        // Control Profile
        addMiniLabel(ctx, p, R.string.console_ctrl_profile);
        LinearLayout profRow = makeSegRow(ctx);
        segProf2f = makeSegBtn(ctx, ctx.getString(R.string.console_prof_2f), v -> applyPresetFromUi(AppPrefs.TOUCH_PRESET_2F));
        segProf3f = makeSegBtn(ctx, ctx.getString(R.string.console_prof_3f), v -> applyPresetFromUi(AppPrefs.TOUCH_PRESET_3F));
        segProf4f = makeSegBtn(ctx, ctx.getString(R.string.console_prof_4f), v -> applyPresetFromUi(AppPrefs.TOUCH_PRESET_4F));
        addSegButtons(profRow, segProf2f, segProf3f, segProf4f);
        p.addView(profRow);

        // HUD Opacity LED slider
        addMiniLabel(ctx, p, R.string.console_hud_opacity);
        sliderOpacityPerf = new TacticalLedSliderView(ctx);
        sliderOpacityPerf.configure(25, 100, 75, val -> {
            currentSettings.hudOpacity = val;
            if (sliderOpacityCtrl != null) sliderOpacityCtrl.setValue(val);
            if (actions != null) actions.onHudOpacityChanged(val);
        });
        p.addView(sliderOpacityPerf, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(26)));

        return p;
    }

    private LinearLayout buildControlsPane(Context ctx) {
        LinearLayout p = new LinearLayout(ctx);
        p.setOrientation(LinearLayout.VERTICAL);

        addMiniLabel(ctx, p, R.string.console_ctrl_profile);
        LinearLayout row1 = makeSegRow(ctx);
        segCtrl2f = makeSegBtn(ctx, ctx.getString(R.string.console_prof_2f), v -> applyPresetFromUi(AppPrefs.TOUCH_PRESET_2F));
        segCtrl3f = makeSegBtn(ctx, ctx.getString(R.string.console_prof_3f), v -> applyPresetFromUi(AppPrefs.TOUCH_PRESET_3F));
        segCtrl4f = makeSegBtn(ctx, ctx.getString(R.string.console_prof_4f), v -> applyPresetFromUi(AppPrefs.TOUCH_PRESET_4F));
        segCtrlClassic = makeSegBtn(ctx, "CLASSIC", v -> applyPresetFromUi(AppPrefs.TOUCH_PRESET_CLASSIC));
        addSegButtons(row1, segCtrl2f, segCtrl3f, segCtrl4f, segCtrlClassic);
        p.addView(row1);

        addMiniLabel(ctx, p, R.string.opt_gyro_mode);
        LinearLayout gyroRow = makeSegRow(ctx);
        segGyroOff = makeSegBtn(ctx, "OFF", v -> applyGyroMode(AppPrefs.GYRO_OFF));
        segGyroAds = makeSegBtn(ctx, "ADS-ONLY", v -> applyGyroMode(AppPrefs.GYRO_ADS_ONLY));
        segGyroAlways = makeSegBtn(ctx, "ALWAYS", v -> applyGyroMode(AppPrefs.GYRO_ALWAYS));
        addSegButtons(gyroRow, segGyroOff, segGyroAds, segGyroAlways);
        p.addView(gyroRow);

        addMiniLabel(ctx, p, R.string.console_gyro_sens);
        sliderGyroCtrl = new TacticalLedSliderView(ctx);
        sliderGyroCtrl.configure(10, 200, 100, val -> {
            float sens = val / 100f;
            currentSettings.gyroSensitivity = sens;
            if (sliderGyroPerf != null) sliderGyroPerf.setValue(val);
            if (actions != null) actions.onGyroSensitivityChanged(sens);
        });
        p.addView(sliderGyroCtrl, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(26)));

        addMiniLabel(ctx, p, R.string.console_hud_opacity);
        sliderOpacityCtrl = new TacticalLedSliderView(ctx);
        sliderOpacityCtrl.configure(25, 100, 75, val -> {
            currentSettings.hudOpacity = val;
            if (sliderOpacityPerf != null) sliderOpacityPerf.setValue(val);
            if (actions != null) actions.onHudOpacityChanged(val);
        });
        p.addView(sliderOpacityCtrl, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(26)));

        return p;
    }

    private LinearLayout buildAudioPane(Context ctx) {
        LinearLayout p = new LinearLayout(ctx);
        p.setOrientation(LinearLayout.VERTICAL);

        btnAudioMute = makeActionStripButton(ctx, ctx.getString(R.string.hud_mute_audio), v -> {
            if (actions != null) actions.onToggleMuteAudio();
        });
        btnAudioPerfBar = makeActionStripButton(ctx, ctx.getString(R.string.hud_toggle_perf), v -> {
            if (actions != null) actions.onTogglePerfHud();
        });
        btnAudioHaptics = makeActionStripButton(ctx, ctx.getString(R.string.opt_haptics), v -> {
            if (actions != null) actions.onToggleHaptics();
        });
        btnAudioHudMode = makeActionStripButton(ctx, "HUD: COMBATE / MENU", v -> {
            if (actions != null) actions.onToggleCombatMenuMode();
        });

        p.addView(btnAudioMute);
        p.addView(btnAudioPerfBar);
        p.addView(btnAudioHaptics);
        p.addView(btnAudioHudMode);
        return p;
    }

    private LinearLayout buildSavesPane(Context ctx) {
        LinearLayout p = new LinearLayout(ctx);
        p.setOrientation(LinearLayout.VERTICAL);

        TextView info = new TextView(ctx);
        info.setText(R.string.card_saves_sub);
        info.setTextColor(0xFF94A3B8);
        info.setTextSize(10.5f);
        info.setPadding(0, dp(4), 0, dp(10));
        p.addView(info);

        TextView snapBtn = makeActionStripButton(ctx, ctx.getString(R.string.btn_create_backup), v -> {
            if (actions != null) actions.onQuickSaveBackup();
        });
        snapBtn.setBackground(TacticalChrome.plate(ctx, PlateStyle.AMBER_ACTIVE, false));
        snapBtn.setTextColor(0xFFFFD89B);
        p.addView(snapBtn);
        return p;
    }

    private void applyPresetFromUi(String presetId) {
        currentSettings.touchPreset = presetId;
        if (actions != null) actions.onSelectTouchPreset(presetId);
        refreshControlStates();
    }

    private void applyGyroMode(String mode) {
        currentSettings.gyroMode = mode;
        if (actions != null) actions.onSelectGyroMode(mode);
        refreshControlStates();
    }

    private void selectTab(int index) {
        activeTab = index;
        panePerf.setVisibility(index == 0 ? View.VISIBLE : View.GONE);
        paneControls.setVisibility(index == 1 ? View.VISIBLE : View.GONE);
        paneAudio.setVisibility(index == 2 ? View.VISIBLE : View.GONE);
        paneSaves.setVisibility(index == 3 ? View.VISIBLE : View.GONE);

        styleNavTab(tabPerf, index == 0);
        styleNavTab(tabControls, index == 1);
        styleNavTab(tabAudio, index == 2);
        styleNavTab(tabSaves, index == 3);
    }

    private void styleNavTab(LinearLayout tab, boolean active) {
        tab.setBackground(TacticalChrome.plate(
                getContext(), active ? PlateStyle.AMBER_ACTIVE : PlateStyle.GUNMETAL_CARD, false));
        View child = tab.getChildAt(1);
        if (child instanceof TextView) {
            ((TextView) child).setTextColor(active ? 0xFFFFD89B : 0xFFE2E8F0);
        }
    }

    private LinearLayout buildNavTab(Context ctx, IconKind icon, int labelRes,
                                     PlateStyle style, OnClickListener click) {
        LinearLayout btn = new LinearLayout(ctx);
        btn.setOrientation(LinearLayout.HORIZONTAL);
        btn.setGravity(Gravity.CENTER_VERTICAL);
        btn.setBackground(TacticalChrome.plate(ctx, style, false));
        btn.setPadding(dp(10), dp(6), dp(8), dp(6));
        btn.setClickable(true);
        btn.setFocusable(true);
        btn.setOnClickListener(click);

        TacticalIconView iv = new TacticalIconView(ctx, icon);
        LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(dp(22), dp(22));
        ivLp.setMarginEnd(dp(8));
        btn.addView(iv, ivLp);

        TextView tv = new TextView(ctx);
        tv.setText(labelRes);
        tv.setTextColor(style == PlateStyle.AMBER_ACTIVE ? 0xFFFFD89B
                : (style == PlateStyle.CRIMSON_DANGER ? 0xFFFFB4B4 : 0xFFE2E8F0));
        tv.setTextSize(10f);
        tv.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        tv.setLetterSpacing(0.04f);
        btn.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return btn;
    }

    private void addWeightedRailItem(LinearLayout rail, View item, int bottomMarginPx) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        lp.bottomMargin = bottomMarginPx;
        rail.addView(item, lp);
    }

    private void addMiniLabel(Context ctx, LinearLayout parent, int textRes) {
        TextView tv = new TextView(ctx);
        tv.setText(textRes);
        tv.setTextColor(0xFFCBD5E1);
        tv.setTextSize(9f);
        tv.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        tv.setLetterSpacing(0.07f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(4);
        lp.bottomMargin = dp(3);
        parent.addView(tv, lp);
    }

    private LinearLayout makeSegRow(Context ctx) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        return row;
    }

    private TextView makeSegBtn(Context ctx, String label, OnClickListener click) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextColor(0xFFCBD5E1);
        tv.setTextSize(9.5f);
        tv.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setBackground(TacticalChrome.plate(ctx, PlateStyle.STEEL_PILL, false));
        tv.setPadding(dp(4), dp(6), dp(4), dp(6));
        tv.setClickable(true);
        tv.setFocusable(true);
        tv.setOnClickListener(click);
        return tv;
    }

    private void addSegButtons(LinearLayout row, TextView... buttons) {
        for (int i = 0; i < buttons.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < buttons.length - 1) lp.setMarginEnd(dp(4));
            row.addView(buttons[i], lp);
        }
    }

    private TextView makeActionStripButton(Context ctx, String label, OnClickListener click) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextColor(0xFFE2E8F0);
        tv.setTextSize(10.5f);
        tv.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        tv.setGravity(Gravity.CENTER_VERTICAL);
        tv.setBackground(TacticalChrome.plate(ctx, PlateStyle.GUNMETAL_CARD, false));
        tv.setPadding(dp(12), dp(9), dp(12), dp(9));
        tv.setClickable(true);
        tv.setFocusable(true);
        tv.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(6);
        tv.setLayoutParams(lp);
        return tv;
    }

    private void styleSeg(TextView btn, boolean selected) {
        if (btn == null) return;
        btn.setBackground(TacticalChrome.plate(
                getContext(), selected ? PlateStyle.AMBER_ACTIVE : PlateStyle.STEEL_PILL, false));
        btn.setTextColor(selected ? 0xFFFFD166 : 0xFFCBD5E1);
    }

    private void refreshControlStates() {
        styleSeg(segRes480, currentSettings.resolutionHeight <= 480);
        styleSeg(segRes540, currentSettings.resolutionHeight > 480 && currentSettings.resolutionHeight < 720);
        styleSeg(segRes720, currentSettings.resolutionHeight >= 720);

        styleSeg(segAaOff, "none".equals(currentSettings.postAa));
        styleSeg(segAaFxaa, "fxaa".equals(currentSettings.postAa));
        styleSeg(segAaUltra, "fxaa_extreme".equals(currentSettings.postAa));

        boolean is2f = AppPrefs.TOUCH_PRESET_2F.equals(currentSettings.touchPreset);
        boolean is3f = AppPrefs.TOUCH_PRESET_3F.equals(currentSettings.touchPreset);
        boolean is4f = AppPrefs.TOUCH_PRESET_4F.equals(currentSettings.touchPreset);
        boolean isCl = AppPrefs.TOUCH_PRESET_CLASSIC.equals(currentSettings.touchPreset);
        styleSeg(segProf2f, is2f);
        styleSeg(segProf3f, is3f);
        styleSeg(segProf4f, is4f);
        styleSeg(segCtrl2f, is2f);
        styleSeg(segCtrl3f, is3f);
        styleSeg(segCtrl4f, is4f);
        styleSeg(segCtrlClassic, isCl);

        styleSeg(segGyroOff, AppPrefs.GYRO_OFF.equals(currentSettings.gyroMode));
        styleSeg(segGyroAds, AppPrefs.GYRO_ADS_ONLY.equals(currentSettings.gyroMode));
        styleSeg(segGyroAlways, AppPrefs.GYRO_ALWAYS.equals(currentSettings.gyroMode));

        int gyroPct = Math.max(10, Math.min(200, Math.round(currentSettings.gyroSensitivity * 100f)));
        if (sliderGyroPerf != null) sliderGyroPerf.setValue(gyroPct);
        if (sliderGyroCtrl != null) sliderGyroCtrl.setValue(gyroPct);
        if (sliderOpacityPerf != null) sliderOpacityPerf.setValue(currentSettings.hudOpacity);
        if (sliderOpacityCtrl != null) sliderOpacityCtrl.setValue(currentSettings.hudOpacity);

        if (btnAudioMute != null) {
            btnAudioMute.setText(currentMuted ? "ÁUDIO: SILENCIADO" : "ÁUDIO: ATIVO (ESTÉREO)");
        }
        if (btnAudioPerfBar != null) {
            btnAudioPerfBar.setText(currentSettings.showPerfHud ? "TELEMETRIA FPS: VISÍVEL" : "TELEMETRIA FPS: OCULTA");
        }
        if (btnAudioHaptics != null) {
            btnAudioHaptics.setText(currentSettings.hapticsEnabled ? "VIBRAÇÃO HÁPTICA: ATIVA" : "VIBRAÇÃO HÁPTICA: DESATIVADA");
        }
        if (btnAudioHudMode != null) {
            btnAudioHudMode.setText(currentMenuMode
                    ? "HUD: " + getContext().getString(R.string.hud_mode_menu)
                    : "HUD: " + getContext().getString(R.string.hud_mode_combat));
        }
    }

    public void setActions(DrawerActions actions) {
        this.actions = actions;
    }

    public void configureHardware(int targetFps, String gpuBadge, String shortDriverTag, boolean adpfActive) {
        consoleGpuBadge.setText(gpuBadge != null ? gpuBadge : "VULKAN");
        compactTelemetryBar.configure(targetFps, shortDriverTag);
        frametimeView.configure(targetFps, shortDriverTag, adpfActive);
    }

    public void syncState(AppPrefs.SettingsSnapshot settings, boolean menuMode, boolean muted) {
        this.currentSettings = settings != null ? settings : new AppPrefs.SettingsSnapshot();
        this.currentMenuMode = menuMode;
        this.currentMuted = muted;
        compactTelemetryBar.setVisibility(this.currentSettings.showPerfHud ? View.VISIBLE : View.GONE);
        refreshControlStates();
    }

    public void updateTelemetry(float fps, float frameMs, float low1PctFps, float socTempC) {
        compactTelemetryBar.updateTelemetry(fps, frameMs, low1PctFps, socTempC);
        frametimeView.pushSample(fps, frameMs, socTempC);
    }

    public void setCompactBarVisible(boolean visible) {
        topCommandBar.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    public boolean isExpanded() {
        return expanded;
    }

    public void toggleDrawer() {
        expanded = !expanded;
        consoleOverlay.setVisibility(expanded ? View.VISIBLE : View.GONE);
        topCommandBar.setVisibility(expanded ? View.GONE : View.VISIBLE);
    }

    public void closeDrawer() {
        expanded = false;
        consoleOverlay.setVisibility(View.GONE);
        topCommandBar.setVisibility(View.VISIBLE);
    }

    private int dp(int v) {
        return TacticalUiHelper.dp(getContext(), v);
    }
}
