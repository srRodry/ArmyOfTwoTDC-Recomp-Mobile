package com.ao2dc.recomp.mobile.hud;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.ao2dc.recomp.mobile.R;
import com.ao2dc.recomp.mobile.ui.TacticalUiHelper;

/**
 * Unobtrusive top-left tactical pull-tab and slide-over in-game quick menu:
 *   - Instant Combat <-> Menu HUD mode switch
 *   - Interactive On-Screen Layout Editor trigger
 *   - Touch preset cycle (2F / 3F Claw / 4F Pro / Classic)
 *   - Gyro Aim cycle (Off / ADS-Only / Always)
 *   - Perf HUD toggle, Quick Save Backup, Audio Mute, Clean Exit to Launcher
 */
public final class TacticalDrawerView extends FrameLayout {

    public interface DrawerActions {
        void onToggleCombatMenuMode();
        void onOpenLayoutEditor();
        void onCycleTouchPreset();
        void onCycleGyroMode();
        void onTogglePerfHud();
        void onQuickSaveBackup();
        void onToggleMuteAudio();
        void onExitToLauncher();
    }

    private final TextView tabButton;
    private final LinearLayout drawerPanel;
    private final TextView btnMode;
    private final TextView btnPreset;
    private final TextView btnGyro;
    private final TextView btnMute;

    private DrawerActions actions;
    private boolean expanded = false;

    public TacticalDrawerView(Context context) {
        super(context);
        int dp8 = TacticalUiHelper.dp(context, 8);
        int dp12 = TacticalUiHelper.dp(context, 12);

        // Compact floating pull-tab (top-left)
        tabButton = new TextView(context);
        tabButton.setText("☰ AO2");
        tabButton.setTextSize(11);
        tabButton.setTypeface(Typeface.DEFAULT_BOLD);
        tabButton.setTextColor(ContextCompat.getColor(context, R.color.ao2_amber_bright));
        tabButton.setBackgroundResource(R.drawable.bg_tactical_card);
        tabButton.setPadding(dp12, dp8, dp12, dp8);
        tabButton.setOnClickListener(v -> toggleDrawer());
        FrameLayout.LayoutParams tabLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tabLp.gravity = Gravity.TOP | Gravity.START;
        tabLp.setMargins(dp8, dp8, 0, 0);
        addView(tabButton, tabLp);

        // Slide-over translucent drawer panel
        drawerPanel = new LinearLayout(context);
        drawerPanel.setOrientation(LinearLayout.VERTICAL);
        drawerPanel.setBackgroundColor(ContextCompat.getColor(context, R.color.ao2_hud_scrim));
        drawerPanel.setPadding(dp12, dp12, dp12, dp12);
        drawerPanel.setVisibility(View.GONE);

        TextView hdr = new TextView(context);
        hdr.setText("AO2 TDC TACTICAL MENU");
        hdr.setTextSize(12);
        hdr.setTypeface(Typeface.DEFAULT_BOLD);
        hdr.setLetterSpacing(0.08f);
        hdr.setTextColor(ContextCompat.getColor(context, R.color.ao2_amber_primary));
        hdr.setPadding(0, 0, 0, dp8);
        drawerPanel.addView(hdr);

        btnMode = addDrawerButton(context, "HUD: COMBAT", v -> {
            if (actions != null) actions.onToggleCombatMenuMode();
        });
        addDrawerButton(context, context.getString(R.string.hud_edit_layout), v -> {
            closeDrawer();
            if (actions != null) actions.onOpenLayoutEditor();
        });
        btnPreset = addDrawerButton(context, "Preset: 2-Finger", v -> {
            if (actions != null) actions.onCycleTouchPreset();
        });
        btnGyro = addDrawerButton(context, "Gyro: ADS-Only", v -> {
            if (actions != null) actions.onCycleGyroMode();
        });
        addDrawerButton(context, context.getString(R.string.hud_toggle_perf), v -> {
            if (actions != null) actions.onTogglePerfHud();
        });
        addDrawerButton(context, context.getString(R.string.hud_quick_save), v -> {
            if (actions != null) actions.onQuickSaveBackup();
        });
        btnMute = addDrawerButton(context, context.getString(R.string.hud_mute_audio), v -> {
            if (actions != null) actions.onToggleMuteAudio();
        });

        TextView exitBtn = addDrawerButton(context, context.getString(R.string.hud_exit_game), v -> {
            if (actions != null) actions.onExitToLauncher();
        });
        exitBtn.setTextColor(ContextCompat.getColor(context, R.color.ao2_overkill_glow));

        FrameLayout.LayoutParams panelLp = new FrameLayout.LayoutParams(
                TacticalUiHelper.dp(context, 230), ViewGroup.LayoutParams.WRAP_CONTENT);
        panelLp.gravity = Gravity.TOP | Gravity.START;
        panelLp.setMargins(dp8, TacticalUiHelper.dp(context, 48), 0, 0);
        addView(drawerPanel, panelLp);
    }

    public void setActions(DrawerActions actions) {
        this.actions = actions;
    }

    public void syncLabels(boolean menuMode, String presetLabel, String gyroLabel, boolean muted) {
        btnMode.setText(menuMode
                ? "HUD: " + getContext().getString(R.string.hud_mode_menu)
                : "HUD: " + getContext().getString(R.string.hud_mode_combat));
        btnPreset.setText("Layout: " + presetLabel);
        btnGyro.setText("Gyro: " + gyroLabel);
        btnMute.setText(muted ? "Audio: MUTED" : getContext().getString(R.string.hud_mute_audio));
    }

    public void toggleDrawer() {
        expanded = !expanded;
        drawerPanel.setVisibility(expanded ? View.VISIBLE : View.GONE);
    }

    public void closeDrawer() {
        expanded = false;
        drawerPanel.setVisibility(View.GONE);
    }

    private TextView addDrawerButton(Context ctx, String label, OnClickListener onClick) {
        TextView btn = new TextView(ctx);
        btn.setText(label);
        btn.setTextSize(12);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextColor(ContextCompat.getColor(ctx, R.color.ao2_text_primary));
        btn.setBackgroundResource(R.drawable.bg_tactical_card);
        int p = TacticalUiHelper.dp(ctx, 9);
        btn.setPadding(p, p, p, p);
        btn.setOnClickListener(onClick);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = TacticalUiHelper.dp(ctx, 6);
        drawerPanel.addView(btn, lp);
        return btn;
    }
}
