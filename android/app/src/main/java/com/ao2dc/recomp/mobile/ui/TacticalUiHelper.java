package com.ao2dc.recomp.mobile.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.ao2dc.recomp.mobile.R;

/**
 * Shared programmatic UI builders for settings, setup, driver, save, and diagnostic screens
 * styled with the Army of Two: The Devil's Cartel dark carbon / amber / crimson tactical theme.
 */
public final class TacticalUiHelper {

    public interface OnSeekChanged {
        void onChanged(int progress, TextView valueLabel);
    }

    public interface OnToggleChanged {
        void onChanged(boolean checked);
    }

    private TacticalUiHelper() {}

    public static int dp(Context ctx, int dp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, ctx.getResources().getDisplayMetrics()));
    }

    /** Creates the standard scrollable screen skeleton with a tactical top header and back action. */
    public static LinearLayout buildScreenScaffold(Activity activity, String title) {
        android.widget.FrameLayout frame = new android.widget.FrameLayout(activity);
        TacticalWidgets.TacticalBackdropView bg = new TacticalWidgets.TacticalBackdropView(activity);
        bg.setDimmer(true);
        frame.addView(bg, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(activity, 16);
        root.setPadding(pad, dp(activity, 12), pad, dp(activity, 12));

        // Top Bar
        LinearLayout bar = new LinearLayout(activity);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(0, 0, 0, dp(activity, 10));

        TextView backBtn = new TextView(activity);
        backBtn.setText("←");
        backBtn.setTextSize(18);
        backBtn.setTypeface(Typeface.DEFAULT_BOLD);
        backBtn.setTextColor(ContextCompat.getColor(activity, R.color.ao2_amber_bright));
        backBtn.setBackground(TacticalChrome.plate(activity, TacticalChrome.PlateStyle.STEEL_PILL, false));
        backBtn.setPadding(dp(activity, 14), dp(activity, 6), dp(activity, 14), dp(activity, 6));
        backBtn.setClickable(true);
        backBtn.setFocusable(true);
        backBtn.setOnClickListener(v -> activity.finish());
        bar.addView(backBtn);

        TextView titleView = new TextView(activity);
        titleView.setText(title.toUpperCase());
        titleView.setTextSize(15);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        titleView.setLetterSpacing(0.06f);
        titleView.setTextColor(ContextCompat.getColor(activity, R.color.ao2_text_primary));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(dp(activity, 12));
        titleView.setLayoutParams(tlp);
        bar.addView(titleView);

        root.addView(bar);

        TacticalWidgets.TacticalHazardBarView hazard = new TacticalWidgets.TacticalHazardBarView(activity);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 4));
        dlp.bottomMargin = dp(activity, 10);
        root.addView(hazard, dlp);

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        frame.addView(root, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        activity.setContentView(frame);
        return content;
    }

    public static LinearLayout addCard(Context ctx, ViewGroup parent) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(TacticalChrome.plate(ctx, TacticalChrome.PlateStyle.GUNMETAL_CARD, true));
        int p = dp(ctx, 14);
        card.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, 10);
        parent.addView(card, lp);
        return card;
    }

    public static TextView addSectionLabel(Context ctx, ViewGroup parent, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text.toUpperCase());
        tv.setTextSize(11);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setLetterSpacing(0.08f);
        tv.setTextColor(ContextCompat.getColor(ctx, R.color.ao2_amber_primary));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, 6);
        parent.addView(tv, lp);
        return tv;
    }

    public static TextView addBodyText(Context ctx, ViewGroup parent, String text, int colorRes) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(12);
        tv.setTextColor(ContextCompat.getColor(ctx, colorRes));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, 6);
        parent.addView(tv, lp);
        return tv;
    }

    public static Switch addToggleRow(Context ctx, ViewGroup parent, String label, boolean initial,
                                      OnToggleChanged listener) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(ctx, 6), 0, dp(ctx, 6));

        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextSize(13);
        tv.setTextColor(ContextCompat.getColor(ctx, R.color.ao2_text_primary));
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = new Switch(ctx);
        sw.setChecked(initial);
        sw.setOnCheckedChangeListener((b, checked) -> {
            if (listener != null) listener.onChanged(checked);
        });
        row.addView(sw);
        parent.addView(row);
        return sw;
    }

    public static Spinner addSpinnerRow(Context ctx, ViewGroup parent, String label,
                                        String[] options, int initialIndex) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(ctx, 6), 0, dp(ctx, 6));

        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextSize(13);
        tv.setTextColor(ContextCompat.getColor(ctx, R.color.ao2_text_primary));
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Spinner sp = new Spinner(ctx);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(ctx,
                android.R.layout.simple_spinner_dropdown_item, options);
        sp.setAdapter(adapter);
        if (initialIndex >= 0 && initialIndex < options.length) {
            sp.setSelection(initialIndex);
        }
        row.addView(sp, new LinearLayout.LayoutParams(dp(ctx, 190), ViewGroup.LayoutParams.WRAP_CONTENT));
        parent.addView(row);
        return sp;
    }

    public static SeekBar addSliderRow(Context ctx, ViewGroup parent, String label, int max,
                                       int initial, String initialValText, OnSeekChanged listener) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(ctx, 6), 0, dp(ctx, 6));

        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextSize(13);
        tv.setTextColor(ContextCompat.getColor(ctx, R.color.ao2_text_primary));
        hdr.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView val = new TextView(ctx);
        val.setText(initialValText);
        val.setTextSize(12);
        val.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        val.setTextColor(ContextCompat.getColor(ctx, R.color.ao2_amber_bright));
        hdr.addView(val);
        box.addView(hdr);

        SeekBar sb = new SeekBar(ctx);
        sb.setMax(max);
        sb.setProgress(Math.max(0, Math.min(max, initial)));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (listener != null) listener.onChanged(progress, val);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        box.addView(sb);
        parent.addView(box);
        return sb;
    }

    public static TextView addPrimaryButton(Context ctx, ViewGroup parent, String text,
                                            View.OnClickListener onClick) {
        TextView btn = new TextView(ctx);
        btn.setText(text.toUpperCase());
        btn.setGravity(Gravity.CENTER);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextSize(13);
        btn.setLetterSpacing(0.06f);
        btn.setTextColor(0xFFFFD89B);
        btn.setBackground(TacticalChrome.plate(ctx, TacticalChrome.PlateStyle.CRIMSON_CTA, true));
        btn.setClickable(true);
        btn.setFocusable(true);
        btn.setPadding(dp(ctx, 16), dp(ctx, 12), dp(ctx, 16), dp(ctx, 12));
        btn.setOnClickListener(onClick);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(ctx, 6);
        lp.bottomMargin = dp(ctx, 6);
        parent.addView(btn, lp);
        return btn;
    }

    public static TextView addSecondaryButton(Context ctx, ViewGroup parent, String text,
                                              View.OnClickListener onClick) {
        TextView btn = new TextView(ctx);
        btn.setText(text);
        btn.setGravity(Gravity.CENTER);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextSize(12);
        btn.setTextColor(0xFFFFC966);
        btn.setBackground(TacticalChrome.plate(ctx, TacticalChrome.PlateStyle.SECONDARY_CTA, false));
        btn.setClickable(true);
        btn.setFocusable(true);
        btn.setPadding(dp(ctx, 14), dp(ctx, 10), dp(ctx, 14), dp(ctx, 10));
        btn.setOnClickListener(onClick);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(ctx, 4);
        lp.bottomMargin = dp(ctx, 4);
        parent.addView(btn, lp);
        return btn;
    }

    /** Handles physical controller B / Back button uniformly across sub-activities. */
    public static boolean handleGamepadBack(Activity activity, int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BUTTON_B) {
            activity.finish();
            return true;
        }
        return false;
    }
}
