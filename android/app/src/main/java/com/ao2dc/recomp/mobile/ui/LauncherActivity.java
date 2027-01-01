package com.ao2dc.recomp.mobile.ui;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.ao2dc.recomp.mobile.BuildConfig;
import com.ao2dc.recomp.mobile.R;
import com.ao2dc.recomp.mobile.core.AppPrefs;
import com.ao2dc.recomp.mobile.core.AppStorage;
import com.ao2dc.recomp.mobile.core.GameDataVerifier;
import com.ao2dc.recomp.mobile.core.GpuProfiler;
import com.ao2dc.recomp.mobile.core.LocaleHelper;
import com.ao2dc.recomp.mobile.core.TomlConfigWriter;
import com.ao2dc.recomp.mobile.game.Ao2dcGameActivity;
import com.ao2dc.recomp.mobile.ui.TacticalChrome.IconKind;
import com.ao2dc.recomp.mobile.ui.TacticalChrome.PlateStyle;
import com.ao2dc.recomp.mobile.ui.TacticalChrome.TacticalIconView;
import com.ao2dc.recomp.mobile.ui.TacticalWidgets.TacticalBackdropView;
import com.ao2dc.recomp.mobile.ui.TacticalWidgets.TacticalPulseView;

/**
 * Army of Two: The Devil's Cartel Mobile — Central Tática (Landscape Tactical Cockpit Launcher).
 *
 * Designed specifically around the game's dark gunmetal / amber / crimson-overkill aesthetic:
 *   - Atmospheric smoky battlefield backdrop with dual operative silhouettes
 *   - Riveted chamfered steel modules with glowing amber active states
 *   - Live readiness panel with emerald ECG waveform & TU1 / HD pack telemetry
 *   - 2x2 performance profile selector + crimson-orange "INICIAR OPERAÇÃO" CTA
 *   - 2x3 Central Tática grid with crisp dual-tone vector icons
 */
public final class LauncherActivity extends AppCompatActivity {

    private AppPrefs prefs;
    private AppStorage storage;
    private GpuProfiler.GpuProfile gpuProfile;
    private AppPrefs.SettingsSnapshot settings;

    private TacticalBackdropView backdropView;
    private View gpuStatusDot;
    private TextView txtGpuBadge;
    private LinearLayout readinessCard;
    private TextView txtReadinessTitle;
    private TextView txtReadinessDetails;
    private TacticalPulseView pulseView;
    private LinearLayout btnPlay;
    private TextView txtPlayTitle;
    private TextView txtPlaySub;

    private LinearLayout chipBattery;
    private LinearLayout chipBalanced;
    private LinearLayout chipPerf40;
    private LinearLayout chipMax60;
    private TextView chipBatteryTitle;
    private TextView chipBalancedTitle;
    private TextView chipPerf40Title;
    private TextView chipMax60Title;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        LocaleHelper.applySavedLocale(this);
        super.onCreate(savedInstanceState);

        prefs = new AppPrefs(this);
        storage = new AppStorage(this);
        gpuProfile = GpuProfiler.detectLive();
        settings = prefs.load();

        if (!prefs.isFirstRunInitialized()) {
            AppPrefs.applyPreset(settings, gpuProfile.recommendedPreset, gpuProfile);
            prefs.save(settings);
            prefs.markFirstRunInitialized();
        }

        buildTacticalCockpit();
        syncUi();
        startAmbientAnimations();
    }

    @Override
    protected void onResume() {
        super.onResume();
        settings = prefs.load();
        syncUi();
        if (backdropView != null) {
            backdropView.setAnimationsEnabled(true);
        }
    }

    @Override
    protected void onPause() {
        if (backdropView != null) {
            backdropView.setAnimationsEnabled(false);
        }
        super.onPause();
    }

    private int dp(int v) {
        return TacticalUiHelper.dp(this, v);
    }

    private void attachCombatFeedback(View view) {
        view.setOnTouchListener((v, ev) -> {
            int act = ev.getActionMasked();
            if (act == android.view.MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(0.955f).scaleY(0.955f).setDuration(75).start();
                if (backdropView != null) {
                    int[] loc = new int[2];
                    v.getLocationOnScreen(loc);
                    int[] rootLoc = new int[2];
                    backdropView.getLocationOnScreen(rootLoc);
                    backdropView.triggerImpactBurst(
                            loc[0] - rootLoc[0] + ev.getX(),
                            loc[1] - rootLoc[1] + ev.getY());
                }
            } else if (act == android.view.MotionEvent.ACTION_UP
                    || act == android.view.MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(1.8f))
                        .setDuration(180).start();
            }
            return false;
        });
    }

    private void startAmbientAnimations() {
        if (btnPlay != null) {
            android.animation.ObjectAnimator pulseX =
                    android.animation.ObjectAnimator.ofFloat(btnPlay, "scaleX", 1f, 1.018f, 1f);
            pulseX.setDuration(1650);
            pulseX.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            pulseX.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
            pulseX.start();

            android.animation.ObjectAnimator pulseY =
                    android.animation.ObjectAnimator.ofFloat(btnPlay, "scaleY", 1f, 1.032f, 1f);
            pulseY.setDuration(1650);
            pulseY.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            pulseY.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
            pulseY.start();
        }
        if (gpuStatusDot != null) {
            android.animation.ObjectAnimator dotPulse =
                    android.animation.ObjectAnimator.ofFloat(gpuStatusDot, "alpha", 0.35f, 1f, 0.35f);
            dotPulse.setDuration(1200);
            dotPulse.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            dotPulse.start();
        }
    }

    private void buildTacticalCockpit() {
        FrameLayout root = new FrameLayout(this);

        // Layer 0: Live animated Army of Two combat backdrop (fire, tracers, muzzle flash, dust)
        backdropView = new TacticalBackdropView(this);
        root.addView(backdropView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Layer 1: Main vertical cockpit layout (Header + 2-pane content + Bottom telemetry bar)
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setPadding(dp(14), dp(8), dp(14), dp(6));

        shell.addView(buildTopHeader(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Subtle metallic hairline separator
        View sep = new View(this);
        sep.setBackgroundColor(0x55475569);
        LinearLayout.LayoutParams sepLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        sepLp.topMargin = dp(6);
        sepLp.bottomMargin = dp(8);
        shell.addView(sep, sepLp);

        // Main 2-Pane Landscape Body
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        body.setBaselineAligned(false);

        ScrollView leftScroll = new ScrollView(this);
        leftScroll.setFillViewport(true);
        leftScroll.setVerticalScrollBarEnabled(false);
        leftScroll.addView(buildLeftColumn());
        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 0.46f);
        leftLp.setMarginEnd(dp(12));
        body.addView(leftScroll, leftLp);

        ScrollView rightScroll = new ScrollView(this);
        rightScroll.setFillViewport(true);
        rightScroll.setVerticalScrollBarEnabled(false);
        rightScroll.addView(buildRightColumn());
        LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 0.54f);
        body.addView(rightScroll, rightLp);

        shell.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Bottom Tactical Footer Strip
        shell.addView(buildFooterBar(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.addView(shell, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(root);
    }

    private View buildTopHeader() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);

        TacticalIconView crest = new TacticalIconView(this, IconKind.SKULL_CREST);
        bar.addView(crest, new LinearLayout.LayoutParams(dp(36), dp(36)));

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleLp.setMarginStart(dp(8));

        TextView title = new TextView(this);
        title.setText("ARMY OF TWO: THE DEVIL'S CARTEL");
        title.setTextColor(0xFFEFF3F8);
        title.setTextSize(15f);
        title.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        title.setLetterSpacing(0.05f);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        titleBox.addView(title);

        LinearLayout subRow = new LinearLayout(this);
        subRow.setOrientation(LinearLayout.HORIZONTAL);
        subRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView subtitle = new TextView(this);
        subtitle.setText(R.string.app_subtitle);
        subtitle.setTextColor(0xFF94A3B8);
        subtitle.setTextSize(9.5f);
        subtitle.setTypeface(Typeface.MONOSPACE);
        subtitle.setSingleLine(true);
        subRow.addView(subtitle);

        TextView portTag = new TextView(this);
        portTag.setText("NATIVE PORT");
        portTag.setTextColor(0xFFC8D4E3);
        portTag.setTextSize(8f);
        portTag.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        portTag.setBackground(TacticalChrome.plate(this, PlateStyle.STEEL_PILL, false));
        portTag.setPadding(dp(6), dp(2), dp(6), dp(2));
        LinearLayout.LayoutParams ptLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ptLp.setMarginStart(dp(6));
        subRow.addView(portTag, ptLp);

        titleBox.addView(subRow);
        bar.addView(titleBox, titleLp);

        // Glowing Emerald GPU / Turnip Status Pill
        LinearLayout gpuPill = new LinearLayout(this);
        gpuPill.setOrientation(LinearLayout.HORIZONTAL);
        gpuPill.setGravity(Gravity.CENTER_VERTICAL);
        gpuPill.setBackground(TacticalChrome.plate(this, PlateStyle.EMERALD_PILL, false));
        gpuPill.setPadding(dp(10), dp(5), dp(12), dp(5));

        gpuStatusDot = new View(this);
        gpuStatusDot.setBackgroundColor(0xFF4CE088);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(6), dp(6));
        dotLp.setMarginEnd(dp(6));
        gpuPill.addView(gpuStatusDot, dotLp);

        txtGpuBadge = new TextView(this);
        txtGpuBadge.setTextColor(0xFFA7F3D0);
        txtGpuBadge.setTextSize(10f);
        txtGpuBadge.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        txtGpuBadge.setLetterSpacing(0.04f);
        gpuPill.addView(txtGpuBadge);

        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pillLp.setMarginEnd(dp(8));
        bar.addView(gpuPill, pillLp);

        // Language Toggle Pill (PT-BR / EN)
        TextView btnLang = new TextView(this);
        btnLang.setText(R.string.lang_toggle_label);
        btnLang.setTextColor(0xFFE2E8F0);
        btnLang.setTextSize(10f);
        btnLang.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        btnLang.setBackground(TacticalChrome.plate(this, PlateStyle.STEEL_PILL, false));
        btnLang.setPadding(dp(10), dp(5), dp(10), dp(5));
        btnLang.setClickable(true);
        btnLang.setFocusable(true);
        btnLang.setOnClickListener(v -> {
            LocaleHelper.toggleLanguage(this);
            recreate();
        });
        bar.addView(btnLang);

        return bar;
    }

    private View buildLeftColumn() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        // 1. Readiness Status Panel (with live ECG waveform on right)
        readinessCard = new LinearLayout(this);
        readinessCard.setOrientation(LinearLayout.HORIZONTAL);
        readinessCard.setGravity(Gravity.CENTER_VERTICAL);
        readinessCard.setBackground(TacticalChrome.plate(this, PlateStyle.EMERALD_READY, false));
        readinessCard.setPadding(dp(12), dp(9), dp(10), dp(9));

        LinearLayout readyTextCol = new LinearLayout(this);
        readyTextCol.setOrientation(LinearLayout.VERTICAL);

        txtReadinessTitle = new TextView(this);
        txtReadinessTitle.setTextSize(12.5f);
        txtReadinessTitle.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        txtReadinessTitle.setLetterSpacing(0.06f);
        readyTextCol.addView(txtReadinessTitle);

        txtReadinessDetails = new TextView(this);
        txtReadinessDetails.setTextColor(0xFFCBD5E1);
        txtReadinessDetails.setTextSize(10f);
        txtReadinessDetails.setTypeface(Typeface.MONOSPACE);
        txtReadinessDetails.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams detLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        detLp.topMargin = dp(3);
        readyTextCol.addView(txtReadinessDetails, detLp);

        readinessCard.addView(readyTextCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        pulseView = new TacticalPulseView(this);
        LinearLayout.LayoutParams pulseLp = new LinearLayout.LayoutParams(dp(86), dp(46));
        pulseLp.setMarginStart(dp(6));
        readinessCard.addView(pulseView, pulseLp);

        col.addView(readinessCard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 2. Section Header: PERFIL DE DESEMPENHO
        LinearLayout secRow = new LinearLayout(this);
        secRow.setOrientation(LinearLayout.HORIZONTAL);
        secRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams secLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        secLp.topMargin = dp(8);
        secLp.bottomMargin = dp(5);

        TextView secLabel = new TextView(this);
        secLabel.setText(R.string.section_presets);
        secLabel.setTextColor(0xFFD0D9E6);
        secLabel.setTextSize(10.5f);
        secLabel.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        secLabel.setLetterSpacing(0.08f);
        secRow.addView(secLabel);

        TacticalWidgets.TacticalHazardBarView secHazard = new TacticalWidgets.TacticalHazardBarView(this);
        LinearLayout.LayoutParams slLp = new LinearLayout.LayoutParams(0, dp(4), 1f);
        slLp.setMarginStart(dp(8));
        secRow.addView(secHazard, slLp);
        col.addView(secRow, secLp);

        // 3. 2x2 Performance Preset Cards
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        chipBattery = buildPresetCard(R.string.preset_battery, R.string.preset_battery_sub,
                IconKind.BATTERY, v -> selectPreset(AppPrefs.PRESET_BATTERY_30));
        chipBatteryTitle = (TextView) chipBattery.getTag();
        chipBalanced = buildPresetCard(R.string.preset_balanced, R.string.preset_balanced_sub,
                IconKind.GAUGE_BALANCED, v -> selectPreset(AppPrefs.PRESET_BALANCED_540));
        chipBalancedTitle = (TextView) chipBalanced.getTag();

        LinearLayout.LayoutParams cLeft = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cLeft.setMarginEnd(dp(6));
        LinearLayout.LayoutParams cRight = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        row1.addView(chipBattery, cLeft);
        row1.addView(chipBalanced, cRight);
        col.addView(row1);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r2Lp.topMargin = dp(6);
        chipPerf40 = buildPresetCard(R.string.preset_perf40, R.string.preset_perf40_sub,
                IconKind.REFRESH_40, v -> selectPreset(AppPrefs.PRESET_PERF_40));
        chipPerf40Title = (TextView) chipPerf40.getTag();
        chipMax60 = buildPresetCard(R.string.preset_max60, R.string.preset_max60_sub,
                IconKind.TURBO_60, v -> selectPreset(AppPrefs.PRESET_MAX_60));
        chipMax60Title = (TextView) chipMax60.getTag();

        LinearLayout.LayoutParams cLeft2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cLeft2.setMarginEnd(dp(6));
        LinearLayout.LayoutParams cRight2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        row2.addView(chipPerf40, cLeft2);
        row2.addView(chipMax60, cRight2);
        col.addView(row2, r2Lp);

        // 4. Primary Crimson-Orange Operation CTA (>>> INICIAR OPERAÇÃO <<<)
        btnPlay = new LinearLayout(this);
        btnPlay.setOrientation(LinearLayout.HORIZONTAL);
        btnPlay.setGravity(Gravity.CENTER);
        btnPlay.setBackground(TacticalChrome.plate(this, PlateStyle.CRIMSON_CTA, true));
        btnPlay.setPadding(dp(28), dp(9), dp(14), dp(9));
        btnPlay.setClickable(true);
        btnPlay.setFocusable(true);
        btnPlay.setOnClickListener(v -> onPlayPressed());
        attachCombatFeedback(btnPlay);

        LinearLayout playTextCol = new LinearLayout(this);
        playTextCol.setOrientation(LinearLayout.VERTICAL);
        playTextCol.setGravity(Gravity.CENTER_HORIZONTAL);

        txtPlayTitle = new TextView(this);
        txtPlayTitle.setText(R.string.btn_play);
        txtPlayTitle.setTextColor(0xFFFFD89B);
        txtPlayTitle.setTextSize(15.5f);
        txtPlayTitle.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        txtPlayTitle.setLetterSpacing(0.08f);
        playTextCol.addView(txtPlayTitle);

        txtPlaySub = new TextView(this);
        txtPlaySub.setText(R.string.btn_play_sub);
        txtPlaySub.setTextColor(0xFFE7B89C);
        txtPlaySub.setTextSize(8.5f);
        txtPlaySub.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        txtPlaySub.setLetterSpacing(0.06f);
        playTextCol.addView(txtPlaySub);

        btnPlay.addView(playTextCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TacticalIconView playSkull = new TacticalIconView(this, IconKind.SKULL_CREST);
        btnPlay.addView(playSkull, new LinearLayout.LayoutParams(dp(28), dp(28)));

        LinearLayout.LayoutParams playLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        playLp.topMargin = dp(9);
        col.addView(btnPlay, playLp);

        // 5. Secondary Button: TESTAR HUD TÁTICO & GIROSCÓPIO
        LinearLayout btnPreview = new LinearLayout(this);
        btnPreview.setOrientation(LinearLayout.HORIZONTAL);
        btnPreview.setGravity(Gravity.CENTER);
        btnPreview.setBackground(TacticalChrome.plate(this, PlateStyle.SECONDARY_CTA, false));
        btnPreview.setPadding(dp(12), dp(8), dp(12), dp(8));
        btnPreview.setClickable(true);
        btnPreview.setFocusable(true);
        btnPreview.setOnClickListener(v -> {
            Intent i = new Intent(this, LayoutEditorActivity.class);
            i.putExtra(LayoutEditorActivity.EXTRA_START_IN_EDIT_MODE, false);
            startActivity(i);
        });
        attachCombatFeedback(btnPreview);

        TacticalIconView padIco = new TacticalIconView(this, IconKind.GAMEPAD_SMALL, 0xFFF5A623, 0xFFF5A623);
        LinearLayout.LayoutParams piLp = new LinearLayout.LayoutParams(dp(18), dp(18));
        piLp.setMarginEnd(dp(8));
        btnPreview.addView(padIco, piLp);

        TextView prevTxt = new TextView(this);
        prevTxt.setText(R.string.btn_play_preview);
        prevTxt.setTextColor(0xFFFFC966);
        prevTxt.setTextSize(10.5f);
        prevTxt.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        prevTxt.setLetterSpacing(0.05f);
        btnPreview.addView(prevTxt);

        LinearLayout.LayoutParams prevLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prevLp.topMargin = dp(6);
        col.addView(btnPreview, prevLp);

        return col;
    }

    private LinearLayout buildPresetCard(int titleRes, int subRes, IconKind icon, View.OnClickListener click) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(TacticalChrome.plate(this, PlateStyle.GUNMETAL_CARD, false));
        card.setPadding(dp(10), dp(8), dp(8), dp(8));
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(click);
        attachCombatFeedback(card);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(this);
        title.setText(titleRes);
        title.setTextColor(0xFFEFF3F8);
        title.setTextSize(11f);
        title.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        title.setSingleLine(true);
        textCol.addView(title);

        TextView sub = new TextView(this);
        sub.setText(subRes);
        sub.setTextColor(0xFF94A3B8);
        sub.setTextSize(9f);
        sub.setSingleLine(true);
        textCol.addView(sub);

        card.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TacticalIconView iv = new TacticalIconView(this, icon);
        card.addView(iv, new LinearLayout.LayoutParams(dp(22), dp(22)));

        card.setTag(title);
        return card;
    }

    private View buildRightColumn() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        // Header: CENTRAL TÁTICA  ----  TACTICAL HUB // CT-01
        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hdrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hdrLp.bottomMargin = dp(6);

        TextView hTitle = new TextView(this);
        hTitle.setText(R.string.section_modules);
        hTitle.setTextColor(0xFFE2E8F0);
        hTitle.setTextSize(11.5f);
        hTitle.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        hTitle.setLetterSpacing(0.08f);
        hdr.addView(hTitle);

        TacticalWidgets.TacticalHazardBarView hHazard = new TacticalWidgets.TacticalHazardBarView(this);
        LinearLayout.LayoutParams hlLp = new LinearLayout.LayoutParams(0, dp(4), 1f);
        hlLp.setMarginStart(dp(8));
        hlLp.setMarginEnd(dp(8));
        hdr.addView(hHazard, hlLp);

        TextView hCode = new TextView(this);
        hCode.setText("TACTICAL HUB // CT-01");
        hCode.setTextColor(0xFF7B8A9E);
        hCode.setTextSize(9f);
        hCode.setTypeface(Typeface.MONOSPACE);
        hdr.addView(hCode);

        col.addView(hdr, hdrLp);

        // 2x3 Riveted Module Grid
        col.addView(buildModuleRow(
                buildModuleCard(IconKind.DISC_FOLDER, R.string.card_game_data, R.string.card_game_data_sub,
                        v -> startActivity(new Intent(this, GameSetupActivity.class))),
                buildModuleCard(IconKind.GRAPHICS_CHART, R.string.card_graphics, R.string.card_graphics_sub,
                        v -> startActivity(new Intent(this, GraphicsSettingsActivity.class))),
                false));

        col.addView(buildModuleRow(
                buildModuleCard(IconKind.VULKAN_CHIP, R.string.card_drivers, R.string.card_drivers_sub,
                        v -> startActivity(new Intent(this, DriverManagerActivity.class))),
                buildModuleCard(IconKind.CONTROLS_GYRO, R.string.card_controls, R.string.card_controls_sub,
                        v -> startActivity(new Intent(this, ControlsSettingsActivity.class))),
                true));

        col.addView(buildModuleRow(
                buildModuleCard(IconKind.CLOUD_SAVE, R.string.card_saves, R.string.card_saves_sub,
                        v -> startActivity(new Intent(this, SaveManagerActivity.class))),
                buildModuleCard(IconKind.TERMINAL_LOGS, R.string.card_diagnostics, R.string.card_diagnostics_sub,
                        v -> startActivity(new Intent(this, DiagnosticsActivity.class))),
                true));

        return col;
    }

    private LinearLayout buildModuleRow(View left, View right, boolean topGap) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (topGap) lp.topMargin = dp(7);
        row.setLayoutParams(lp);

        LinearLayout.LayoutParams lpL = new LinearLayout.LayoutParams(0, dp(82), 1f);
        lpL.setMarginEnd(dp(7));
        LinearLayout.LayoutParams lpR = new LinearLayout.LayoutParams(0, dp(82), 1f);
        row.addView(left, lpL);
        row.addView(right, lpR);
        return row;
    }

    private View buildModuleCard(IconKind icon, int titleRes, int subRes, View.OnClickListener click) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setBackground(TacticalChrome.plate(this, PlateStyle.GUNMETAL_CARD, true));
        card.setPadding(dp(10), dp(8), dp(10), dp(8));
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(click);
        attachCombatFeedback(card);

        TacticalIconView iv = new TacticalIconView(this, icon);
        card.addView(iv, new LinearLayout.LayoutParams(dp(30), dp(30)));

        TextView title = new TextView(this);
        title.setText(titleRes);
        title.setTextColor(0xFFF1F5F9);
        title.setTextSize(11.5f);
        title.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        title.setGravity(Gravity.CENTER);
        title.setSingleLine(true);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = dp(4);
        card.addView(title, tLp);

        TextView sub = new TextView(this);
        sub.setText(subRes);
        sub.setTextColor(0xFF94A3B8);
        sub.setTextSize(9f);
        sub.setGravity(Gravity.CENTER);
        sub.setMaxLines(1);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(sub);

        return card;
    }

    private View buildFooterBar() {
        TextView footer = new TextView(this);
        footer.setText(R.string.footer_tactical);
        footer.setTextColor(0xFF7B8A9E);
        footer.setTextSize(8.5f);
        footer.setTypeface(Typeface.MONOSPACE);
        footer.setLetterSpacing(0.08f);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(4), 0, 0);
        return footer;
    }

    private void selectPreset(String presetId) {
        AppPrefs.applyPreset(settings, presetId, gpuProfile);
        prefs.save(settings);
        writeTomlQuietly();
        syncUi();
    }

    private void syncUi() {
        txtGpuBadge.setText(gpuProfile.badgeText);

        boolean dataPresent = GameDataVerifier.hasRequiredFilesPresent(storage);
        boolean hdPresent = storage.getHdPackFile().isFile();
        boolean tuPresent = GameDataVerifier.findTitleUpdateFile(storage.getTitleUpdateDir()) != null;
        boolean nativeBundled = BuildConfig.HAS_NATIVE_RUNTIME_PACKAGED;

        if (!nativeBundled) {
            txtReadinessTitle.setText(R.string.status_shell_mode);
            txtReadinessTitle.setTextColor(ContextCompat.getColor(this, R.color.ao2_status_info));
            pulseView.setAccentColor(0xFF4CA8FF);
            txtPlayTitle.setText(dataPresent ? R.string.btn_play : R.string.btn_setup_required);
        } else if (dataPresent) {
            txtReadinessTitle.setText(R.string.status_ready);
            txtReadinessTitle.setTextColor(0xFF7DF3A6);
            pulseView.setAccentColor(0xFF56F08A);
            readinessCard.setBackground(TacticalChrome.plate(this, PlateStyle.EMERALD_READY, false));
            txtPlayTitle.setText(R.string.btn_play);
        } else {
            txtReadinessTitle.setText(R.string.status_missing_data);
            txtReadinessTitle.setTextColor(0xFFFFC457);
            pulseView.setAccentColor(0xFFF5A623);
            readinessCard.setBackground(TacticalChrome.plate(this, PlateStyle.AMBER_ACTIVE, false));
            txtPlayTitle.setText(R.string.btn_setup_required);
        }

        String details = String.format(
                "%dp · %d FPS · %s · %s\n%s | %s",
                settings.resolutionHeight,
                settings.targetFps,
                settings.postAa.toUpperCase(),
                settings.bigCoreAdpf ? "ADPF+BIG" : "STD",
                getString(tuPresent ? R.string.status_tu1_ok : R.string.status_tu1_missing),
                getString((hdPresent && settings.mountHdPack) ? R.string.status_hd_on : R.string.status_hd_off));
        txtReadinessDetails.setText(details);

        highlightPresetChip(chipBattery, chipBatteryTitle, AppPrefs.PRESET_BATTERY_30.equals(settings.preset));
        highlightPresetChip(chipBalanced, chipBalancedTitle, AppPrefs.PRESET_BALANCED_540.equals(settings.preset));
        highlightPresetChip(chipPerf40, chipPerf40Title, AppPrefs.PRESET_PERF_40.equals(settings.preset));
        highlightPresetChip(chipMax60, chipMax60Title, AppPrefs.PRESET_MAX_60.equals(settings.preset));
    }

    private void highlightPresetChip(LinearLayout chip, TextView title, boolean selected) {
        chip.setBackground(TacticalChrome.plate(
                this, selected ? PlateStyle.AMBER_ACTIVE : PlateStyle.GUNMETAL_CARD, false));
        title.setTextColor(selected ? 0xFFFFC966 : 0xFFEFF3F8);
    }

    private void onPlayPressed() {
        if (!GameDataVerifier.hasRequiredFilesPresent(storage)) {
            startActivity(new Intent(this, GameSetupActivity.class));
            return;
        }
        launchGameActivity(!BuildConfig.HAS_NATIVE_RUNTIME_PACKAGED, false);
    }

    private void launchGameActivity(boolean previewOnly, boolean openLayoutEditor) {
        writeTomlQuietly();
        Intent intent = new Intent(this, Ao2dcGameActivity.class);
        intent.putExtra(Ao2dcGameActivity.EXTRA_PREVIEW_ONLY, previewOnly);
        intent.putExtra(Ao2dcGameActivity.EXTRA_OPEN_LAYOUT_EDITOR, openLayoutEditor);
        startActivity(intent);
    }

    private void writeTomlQuietly() {
        try {
            String toml = TomlConfigWriter.renderToml(
                    settings, gpuProfile, storage.getPipelineCacheFile().getAbsolutePath());
            TomlConfigWriter.writeToFile(storage.getConfigTomlFile(), toml);
        } catch (Exception e) {
            Toast.makeText(this, "Config write error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BUTTON_START) {
            onPlayPressed();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}
