package com.ao2dc.recomp.mobile.controls;

import android.content.Context;
import android.content.SharedPreferences;

import com.ao2dc.recomp.mobile.controls.TouchControlModel.ControlId;
import com.ao2dc.recomp.mobile.controls.TouchControlModel.ControlPlacement;
import com.ao2dc.recomp.mobile.core.AppPrefs;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.EnumMap;
import java.util.Map;

/**
 * Manages the 4 Army of Two: The Devil's Cartel touch presets and persists user customizations
 * (position, scale, visibility) from the interactive on-screen layout editor as JSON.
 */
public final class TouchLayoutStore {
    private static final String PREFS_NAME = "ao2dc_touch_layouts";

    private final SharedPreferences sp;

    public TouchLayoutStore(Context context) {
        this.sp = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public Map<ControlId, ControlPlacement> loadLayout(String presetId) {
        Map<ControlId, ControlPlacement> defaults = buildPresetDefaults(presetId);
        String raw = sp.getString("layout_" + presetId, null);
        if (raw == null || raw.isEmpty()) {
            return defaults;
        }
        return mergeFromJson(defaults, raw);
    }

    public void saveLayout(String presetId, Map<ControlId, ControlPlacement> layout) {
        sp.edit().putString("layout_" + presetId, toJson(layout)).apply();
    }

    public void resetPreset(String presetId) {
        sp.edit().remove("layout_" + presetId).apply();
    }

    /** Pure-Java preset factory (unit-testable). */
    public static Map<ControlId, ControlPlacement> buildPresetDefaults(String presetId) {
        Map<ControlId, ControlPlacement> map = new EnumMap<>(ControlId.class);

        // Baseline: 2-Finger Tactical (Army of Two: The Devil's Cartel combat HUD layout)
        put(map, ControlId.LEFT_STICK,     0.12f, 0.76f, 1.08f, true);
        put(map, ControlId.FIRE_LEFT,      0.22f, 0.61f, 0.92f, true);
        put(map, ControlId.FIRE_RIGHT,     0.86f, 0.72f, 1.15f, true);
        put(map, ControlId.ADS_LT,         0.76f, 0.60f, 1.08f, true);
        put(map, ControlId.AUTO_ADS_FIRE,  0.87f, 0.52f, 0.88f, true);
        put(map, ControlId.COVER_A,        0.74f, 0.83f, 1.08f, true);
        put(map, ControlId.OVERKILL_RB,    0.63f, 0.83f, 1.12f, true);
        put(map, ControlId.RELOAD_X,       0.84f, 0.90f, 0.88f, true);
        put(map, ControlId.WEAPON_Y,       0.94f, 0.85f, 0.86f, true);
        put(map, ControlId.GRENADE_LB,     0.65f, 0.64f, 0.88f, true);
        put(map, ControlId.MELEE_B,        0.95f, 0.64f, 0.86f, true);
        put(map, ControlId.SHOULDER_RS,    0.76f, 0.43f, 0.82f, true);

        // Partner AI Tactical Squad Command Strip (docked right below top-left AO2 command bar)
        put(map, ControlId.SQUAD_ADVANCE,  0.19f, 0.15f, 0.88f, true);
        put(map, ControlId.SQUAD_REGROUP,  0.27f, 0.15f, 0.88f, true);
        put(map, ControlId.SQUAD_HOLD,     0.35f, 0.15f, 0.88f, true);
        put(map, ControlId.SQUAD_AGGRO,    0.43f, 0.15f, 0.88f, true);

        // System triggers (top-right beveled tactical plates)
        put(map, ControlId.OBJECTIVE_BACK, 0.82f, 0.08f, 0.92f, true);
        put(map, ControlId.PAUSE_START,    0.92f, 0.08f, 0.92f, true);

        if (AppPrefs.TOUCH_PRESET_3F.equals(presetId)) {
            // 3-Finger Claw: left index fires at top-left, right thumb focuses on camera + ADS/Cover
            put(map, ControlId.FIRE_LEFT,     0.12f, 0.24f, 1.15f, true);
            put(map, ControlId.FIRE_RIGHT,    0.89f, 0.66f, 0.95f, true);
            put(map, ControlId.AUTO_ADS_FIRE, 0.89f, 0.44f, 0.85f, false);
            put(map, ControlId.ADS_LT,        0.78f, 0.54f, 1.05f, true);
        } else if (AppPrefs.TOUCH_PRESET_4F.equals(presetId)) {
            // 4-Finger Pro: Left index = FIRE, Right index = ADS + Overkill, thumbs = Stick + Look/Cover
            put(map, ControlId.FIRE_LEFT,     0.12f, 0.22f, 1.20f, true);
            put(map, ControlId.ADS_LT,        0.87f, 0.22f, 1.15f, true);
            put(map, ControlId.OVERKILL_RB,   0.75f, 0.22f, 1.00f, true);
            put(map, ControlId.FIRE_RIGHT,    0.90f, 0.72f, 0.90f, false);
            put(map, ControlId.AUTO_ADS_FIRE, 0.88f, 0.46f, 0.85f, false);
            put(map, ControlId.COVER_A,       0.84f, 0.78f, 1.15f, true);
            put(map, ControlId.RELOAD_X,      0.72f, 0.82f, 1.00f, true);
        } else if (AppPrefs.TOUCH_PRESET_CLASSIC.equals(presetId)) {
            // Classic Xbox 360 layout (diamond ABXY + traditional cross D-Pad + shoulder bumpers)
            put(map, ControlId.LEFT_STICK,    0.15f, 0.74f, 1.05f, true);
            put(map, ControlId.SQUAD_ADVANCE, 0.14f, 0.34f, 0.92f, true);
            put(map, ControlId.SQUAD_REGROUP, 0.14f, 0.50f, 0.92f, true);
            put(map, ControlId.SQUAD_HOLD,    0.08f, 0.42f, 0.92f, true);
            put(map, ControlId.SQUAD_AGGRO,   0.20f, 0.42f, 0.92f, true);

            put(map, ControlId.ADS_LT,        0.10f, 0.15f, 1.00f, true);
            put(map, ControlId.GRENADE_LB,    0.22f, 0.15f, 0.95f, true);
            put(map, ControlId.OVERKILL_RB,   0.78f, 0.15f, 1.00f, true);
            put(map, ControlId.FIRE_RIGHT,    0.90f, 0.15f, 1.05f, true);
            put(map, ControlId.FIRE_LEFT,     0.12f, 0.25f, 0.90f, false);
            put(map, ControlId.AUTO_ADS_FIRE, 0.88f, 0.44f, 0.85f, false);

            // ABXY Diamond
            put(map, ControlId.WEAPON_Y,      0.86f, 0.56f, 1.00f, true);
            put(map, ControlId.RELOAD_X,      0.79f, 0.70f, 1.00f, true);
            put(map, ControlId.MELEE_B,       0.93f, 0.70f, 1.00f, true);
            put(map, ControlId.COVER_A,       0.86f, 0.84f, 1.05f, true);
            put(map, ControlId.SHOULDER_RS,   0.69f, 0.82f, 0.90f, true);
        }

        return map;
    }

    private static void put(Map<ControlId, ControlPlacement> map, ControlId id,
                            float x, float y, float scale, boolean visible) {
        map.put(id, new ControlPlacement(id, x, y, scale, visible));
    }

    public static String toJson(Map<ControlId, ControlPlacement> layout) {
        JSONArray arr = new JSONArray();
        for (ControlPlacement p : layout.values()) {
            try {
                JSONObject o = new JSONObject();
                o.put("key", p.id.key);
                o.put("x", p.normX);
                o.put("y", p.normY);
                o.put("scale", p.scale);
                o.put("visible", p.visible);
                arr.put(o);
            } catch (Exception ignored) {
            }
        }
        return arr.toString();
    }

    public static Map<ControlId, ControlPlacement> mergeFromJson(
            Map<ControlId, ControlPlacement> base, String json) {
        Map<ControlId, ControlPlacement> out = new EnumMap<>(ControlId.class);
        for (Map.Entry<ControlId, ControlPlacement> e : base.entrySet()) {
            out.put(e.getKey(), e.getValue().copy());
        }
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                ControlId id = ControlId.fromKey(o.optString("key", ""));
                if (id == null) continue;
                float x = (float) o.optDouble("x", out.get(id).normX);
                float y = (float) o.optDouble("y", out.get(id).normY);
                float sc = (float) o.optDouble("scale", out.get(id).scale);
                boolean vis = o.optBoolean("visible", out.get(id).visible);
                out.put(id, new ControlPlacement(id, x, y, sc, vis));
            }
        } catch (Exception ignored) {
        }
        return out;
    }
}
