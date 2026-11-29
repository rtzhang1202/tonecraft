package io.github.rtzhang.tonecraft.config;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * ToneCraft full parameter configuration (AAC/Dirac native + AOSP Session 0 DynamicsProcessing)
 * with built-in "默认增强音效" preset and user-named presets (schema v2, backward-compatible with v1).
 * Persisted atomically to /data/system/tonecraft.json (system_server) and app filesDir/tonecraft.json.
 */
public final class ToneCraftConfig {

    public static final int SCHEMA_VERSION = 2;
    public static final String SYSTEM_CONFIG_PATH = "/data/system/tonecraft.json";
    public static final String APP_CONFIG_FILENAME = "tonecraft.json";
    public static final String ASSET_DEFAULT_ENHANCED = "default_enhanced.json";

    public static final String ACTION_CONFIG_UPDATE = "io.github.rtzhang.tonecraft.CONFIG_UPDATE";
    public static final String EXTRA_CONFIG_JSON = "config_json";
    public static final String EXTRA_RESET_FACTORY = "reset_factory";

    // Settings.Global keys written by system_server (readable by app & com.nothing.audioeffect)
    public static final String SETTINGS_GUARD_KEY = "tonecraft_override_guard";
    public static final String SETTINGS_STATE_KEY = "tonecraft_active_json";
    public static final String SETTINGS_STATUS_KEY = "tonecraft_hook_status";

    public static final String PRESET_DEFAULT_ENHANCED = "DEFAULT_ENHANCED";
    public static final String PRESET_DEFAULT_ENHANCED_LABEL = "默认增强音效";
    public static final String PRESET_FACTORY = "FACTORY";
    public static final String PRESET_FACTORY_LABEL = "出厂原声";
    public static final String PRESET_CUSTOM = "CUSTOM";
    public static final String PRESET_MUSIC = "MUSIC";
    public static final String PRESET_MOVIE = "MOVIE";
    public static final String PRESET_GAME = "GAME";
    public static final String PRESET_SPEECH = "SPEECH";

    // PreEQ 5-band cutoff frequencies (Hz)
    public static final float[] PRE_EQ_FREQS = {80f, 250f, 1000f, 4000f, 12000f};
    public static final String[] PRE_EQ_LABELS = {"80 Hz", "250 Hz", "1 kHz", "4 kHz", "12 kHz"};

    // PostEQ 10-band cutoff frequencies (Hz)
    public static final float[] POST_EQ_FREQS = {
            60f, 110f, 200f, 350f, 650f, 1200f, 2400f, 4200f, 8000f, 14000f
    };
    public static final String[] POST_EQ_LABELS = {
            "60 Hz", "110 Hz", "200 Hz", "350 Hz", "650 Hz",
            "1.2 kHz", "2.4 kHz", "4.2 kHz", "8 kHz", "14 kHz"
    };

    // MBC 3-band cutoff frequencies (Hz)
    public static final float[] MBC_CUTOFFS = {250f, 3500f, 20000f};
    public static final String[] MBC_BAND_NAMES = {"低频段 (≤250 Hz)", "中频段 (250–3.5 kHz)", "高频段 (>3.5 kHz)"};

    public static final class MbcBandConfig {
        public boolean enabled = true;
        public float cutoffHz;
        public float thresholdDb = -18.0f;    // [-40, 0]
        public float ratio = 2.0f;            // [1.0, 8.0]
        public float attackMs = 5.0f;         // [1.0, 50.0]
        public float releaseMs = 60.0f;       // [10.0, 300.0]
        public float preGainDb = 0.0f;        // [-12, +12]
        public float postGainDb = 0.0f;       // [-12, +12]
        public float kneeWidthDb = 4.0f;      // [0, 12]
        public float noiseGateDb = -70.0f;    // [-90, -30]
        public float expanderRatio = 1.0f;    // [1.0, 4.0]

        public MbcBandConfig(float cutoffHz) {
            this.cutoffHz = cutoffHz;
        }

        public MbcBandConfig copy() {
            MbcBandConfig c = new MbcBandConfig(cutoffHz);
            c.enabled = enabled;
            c.thresholdDb = thresholdDb;
            c.ratio = ratio;
            c.attackMs = attackMs;
            c.releaseMs = releaseMs;
            c.preGainDb = preGainDb;
            c.postGainDb = postGainDb;
            c.kneeWidthDb = kneeWidthDb;
            c.noiseGateDb = noiseGateDb;
            c.expanderRatio = expanderRatio;
            return c;
        }

        public void clamp() {
            thresholdDb = clampF(thresholdDb, -40f, 0f);
            ratio = clampF(ratio, 1.0f, 8.0f);
            attackMs = clampF(attackMs, 1.0f, 50.0f);
            releaseMs = clampF(releaseMs, 10.0f, 300.0f);
            preGainDb = clampF(preGainDb, -12.0f, 12.0f);
            postGainDb = clampF(postGainDb, -12.0f, 12.0f);
            kneeWidthDb = clampF(kneeWidthDb, 0.0f, 12.0f);
            noiseGateDb = clampF(noiseGateDb, -90.0f, -30.0f);
            expanderRatio = clampF(expanderRatio, 1.0f, 4.0f);
        }

        public JSONObject toJson() throws Exception {
            JSONObject o = new JSONObject();
            o.put("enabled", enabled);
            o.put("cutoffHz", cutoffHz);
            o.put("thresholdDb", thresholdDb);
            o.put("ratio", ratio);
            o.put("attackMs", attackMs);
            o.put("releaseMs", releaseMs);
            o.put("preGainDb", preGainDb);
            o.put("postGainDb", postGainDb);
            o.put("kneeWidthDb", kneeWidthDb);
            o.put("noiseGateDb", noiseGateDb);
            o.put("expanderRatio", expanderRatio);
            return o;
        }

        public static MbcBandConfig fromJson(JSONObject o, float defaultCutoff) {
            MbcBandConfig b = new MbcBandConfig(defaultCutoff);
            if (o == null) return b;
            b.enabled = o.optBoolean("enabled", true);
            b.cutoffHz = (float) o.optDouble("cutoffHz", defaultCutoff);
            b.thresholdDb = (float) o.optDouble("thresholdDb", -18.0);
            b.ratio = (float) o.optDouble("ratio", 2.0);
            b.attackMs = (float) o.optDouble("attackMs", 5.0);
            b.releaseMs = (float) o.optDouble("releaseMs", 60.0);
            b.preGainDb = (float) o.optDouble("preGainDb", 0.0);
            b.postGainDb = (float) o.optDouble("postGainDb", 0.0);
            b.kneeWidthDb = (float) o.optDouble("kneeWidthDb", 4.0);
            b.noiseGateDb = (float) o.optDouble("noiseGateDb", -70.0);
            b.expanderRatio = (float) o.optDouble("expanderRatio", 1.0);
            b.clamp();
            return b;
        }
    }

    /** User-saved named preset stored in tonecraft.json ("presets" array, schema v2). */
    public static final class UserPreset {
        public String id;
        public String name;
        public long createdAtMs;
        public ToneCraftConfig snapshot;

        public UserPreset(String id, String name, long createdAtMs, ToneCraftConfig snapshot) {
            this.id = id;
            this.name = name;
            this.createdAtMs = createdAtMs;
            this.snapshot = snapshot;
        }

        public JSONObject toJson() throws Exception {
            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("name", name);
            o.put("createdAtMs", createdAtMs);
            o.put("params", snapshot.toParamsJsonObject());
            return o;
        }

        public static UserPreset fromJson(JSONObject o) {
            if (o == null) return null;
            String name = o.optString("name", "").trim();
            if (name.isEmpty()) return null;
            String id = o.optString("id", "").trim();
            if (id.isEmpty()) {
                id = "USER_" + o.optLong("createdAtMs", System.currentTimeMillis());
            }
            long ts = o.optLong("createdAtMs", 0L);
            JSONObject paramsObj = o.optJSONObject("params");
            ToneCraftConfig snap = (paramsObj != null)
                    ? ToneCraftConfig.fromParamsJsonObject(paramsObj)
                    : ToneCraftConfig.createDefaultEnhanced();
            snap.activePreset = id;
            return new UserPreset(id, name, ts, snap);
        }

        public UserPreset copy() {
            ToneCraftConfig snapCopy = snapshot != null ? snapshot.copyWithoutPresets() : createDefaultEnhanced();
            return new UserPreset(id, name, createdAtMs, snapCopy);
        }
    }

    // Master control
    public boolean masterEnabled = false;
    public boolean overrideGuard = false;
    public String activePreset = PRESET_DEFAULT_ENHANCED;

    // AAC / Dirac Native Engine (Effect ID 11)
    public boolean aacEnableKey6 = true;
    public float aacBassKey5 = -0.60f;        // [-1.0, +1.0], -1.0 = +8dB@100-200Hz
    public float aacTonalKey3 = 0.29f;        // [0.10, 0.40] continuous (0.1/0.2/0.3/0.4)
    public float aacStereoKey2 = 0.00f;       // [-1.0, +1.0] (unmapped on Phone 3 speaker)
    public float aacRotationKey1 = 0.00f;     // [-1.0, +1.0] (unmapped on Phone 3 speaker)

    // AOSP DynamicsProcessing (Session 0 overlay)
    public boolean dpEnabled = false;
    public float dpInputGainDb = 0.0f;        // [-12.0, +6.0]

    public boolean preEqEnabled = false;
    public float[] preEqGains = new float[PRE_EQ_FREQS.length];

    public boolean mbcEnabled = false;
    public MbcBandConfig[] mbcBands = new MbcBandConfig[]{
            new MbcBandConfig(MBC_CUTOFFS[0]),
            new MbcBandConfig(MBC_CUTOFFS[1]),
            new MbcBandConfig(MBC_CUTOFFS[2])
    };

    public boolean postEqEnabled = false;
    public float[] postEqGains = new float[POST_EQ_FREQS.length];

    public boolean limiterEnabled = true;
    public float limiterThresholdDb = -1.5f;  // [-12.0, 0.0]
    public float limiterRatio = 10.0f;        // [2.0, 10.0]
    public float limiterAttackMs = 2.0f;      // [1.0, 20.0]
    public float limiterReleaseMs = 60.0f;    // [20.0, 200.0]
    public float limiterPostGainDb = 0.0f;    // [-6.0, +6.0]

    // Coupling guardrails (P0/P1)
    public boolean key3SafeAvoid = true;        // Avoid 0.32-0.34 high-freq black hole & 0.24/0.26 step
    public boolean autoHeadroomEnabled = true;  // Auto pre-attenuation & limiter headroom on bass boost

    public long updatedAtMs = 0L;

    // Schema v2: user-named presets persisted alongside active config
    public final List<UserPreset> presets = new ArrayList<>();

    /**
     * Built-in "默认增强音效" (user-tuned baseline; matches assets/default_enhanced.json).
     * Used as fresh-install default and "恢复默认" target.
     */
    public static ToneCraftConfig createDefaultEnhanced() {
        ToneCraftConfig c = new ToneCraftConfig();
        c.masterEnabled = true;
        c.overrideGuard = true;
        c.activePreset = PRESET_DEFAULT_ENHANCED;
        c.aacEnableKey6 = true;
        c.aacBassKey5 = -0.60f;
        c.aacTonalKey3 = 0.29f;
        c.aacStereoKey2 = 0.00f;
        c.aacRotationKey1 = 0.00f;
        c.dpEnabled = true;
        c.dpInputGainDb = 0.0f;
        c.preEqEnabled = false;
        c.preEqGains = new float[]{0f, 0f, 0f, 0f, 0f};
        c.mbcEnabled = false;
        c.mbcBands = new MbcBandConfig[]{
                new MbcBandConfig(MBC_CUTOFFS[0]),
                new MbcBandConfig(MBC_CUTOFFS[1]),
                new MbcBandConfig(MBC_CUTOFFS[2])
        };
        c.postEqEnabled = true;
        c.postEqGains = new float[]{2.5f, 4.5f, 6.5f, 0f, -4.0f, -2.5f, -0.5f, 0f, 0f, 0f};
        c.limiterEnabled = true;
        c.limiterThresholdDb = -1.5f;
        c.limiterRatio = 10.0f;
        c.limiterAttackMs = 2.0f;
        c.limiterReleaseMs = 60.0f;
        c.limiterPostGainDb = 0.0f;
        c.updatedAtMs = System.currentTimeMillis();
        c.clampAll();
        return c;
    }

    /** Load built-in "默认增强音效" from APK assets/default_enhanced.json with safe fallback. */
    public static ToneCraftConfig loadDefaultEnhancedFromAssets(Context ctx) {
        if (ctx != null) {
            try (InputStream is = ctx.getAssets().open(ASSET_DEFAULT_ENHANCED);
                 ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[2048];
                int n;
                while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
                String json = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                ToneCraftConfig parsed = fromJsonString(json);
                parsed.activePreset = PRESET_DEFAULT_ENHANCED;
                parsed.updatedAtMs = System.currentTimeMillis();
                return parsed;
            } catch (Throwable ignored) {
            }
        }
        return createDefaultEnhanced();
    }

    /** Built-in "出厂原声" preset (key=5=-1.0 / MUSIC / DP off / system vol-linked). */
    public static ToneCraftConfig createFactoryDefault() {
        ToneCraftConfig c = new ToneCraftConfig();
        c.masterEnabled = false;
        c.overrideGuard = false;
        c.activePreset = PRESET_FACTORY;
        c.aacEnableKey6 = true;
        c.aacBassKey5 = -1.00f;
        c.aacTonalKey3 = 0.10f;
        c.aacStereoKey2 = 0.00f;
        c.aacRotationKey1 = 0.00f;
        c.dpEnabled = false;
        c.dpInputGainDb = 0.0f;
        c.preEqEnabled = false;
        c.mbcEnabled = false;
        c.postEqEnabled = false;
        c.limiterEnabled = true;
        c.limiterThresholdDb = -1.5f;
        c.limiterRatio = 10.0f;
        c.limiterAttackMs = 2.0f;
        c.limiterReleaseMs = 60.0f;
        c.limiterPostGainDb = 0.0f;
        c.updatedAtMs = System.currentTimeMillis();
        return c;
    }

    /** Copy all audio parameters from src into this config while preserving this.presets. */
    public void copyParamsFrom(ToneCraftConfig src) {
        if (src == null) return;
        this.masterEnabled = src.masterEnabled;
        this.overrideGuard = src.overrideGuard;
        this.activePreset = src.activePreset;
        this.aacEnableKey6 = src.aacEnableKey6;
        this.aacBassKey5 = src.aacBassKey5;
        this.aacTonalKey3 = src.aacTonalKey3;
        this.aacStereoKey2 = src.aacStereoKey2;
        this.aacRotationKey1 = src.aacRotationKey1;
        this.dpEnabled = src.dpEnabled;
        this.dpInputGainDb = src.dpInputGainDb;
        this.preEqEnabled = src.preEqEnabled;
        System.arraycopy(src.preEqGains, 0, this.preEqGains, 0,
                Math.min(src.preEqGains.length, this.preEqGains.length));
        this.mbcEnabled = src.mbcEnabled;
        for (int i = 0; i < Math.min(src.mbcBands.length, this.mbcBands.length); i++) {
            this.mbcBands[i] = src.mbcBands[i].copy();
        }
        this.postEqEnabled = src.postEqEnabled;
        System.arraycopy(src.postEqGains, 0, this.postEqGains, 0,
                Math.min(src.postEqGains.length, this.postEqGains.length));
        this.limiterEnabled = src.limiterEnabled;
        this.limiterThresholdDb = src.limiterThresholdDb;
        this.limiterRatio = src.limiterRatio;
        this.limiterAttackMs = src.limiterAttackMs;
        this.limiterReleaseMs = src.limiterReleaseMs;
        this.limiterPostGainDb = src.limiterPostGainDb;
        this.key3SafeAvoid = src.key3SafeAvoid;
        this.autoHeadroomEnabled = src.autoHeadroomEnabled;
        this.updatedAtMs = System.currentTimeMillis();
        clampAll();
    }

    public void copyPresetsFrom(ToneCraftConfig src) {
        this.presets.clear();
        if (src == null) return;
        for (UserPreset up : src.presets) {
            if (up != null) this.presets.add(up.copy());
        }
    }

    /** Save or update a named user preset from current audio parameters. */
    public UserPreset saveUserPreset(String rawName) {
        String name = rawName == null ? "" : rawName.trim();
        if (name.isEmpty()) return null;
        if (name.length() > 24) name = name.substring(0, 24);
        long now = System.currentTimeMillis();
        ToneCraftConfig snap = copyWithoutPresets();
        snap.masterEnabled = true;
        // Replace existing preset with same name if present
        for (int i = 0; i < presets.size(); i++) {
            if (name.equals(presets.get(i).name)) {
                UserPreset updated = new UserPreset(presets.get(i).id, name, now, snap);
                snap.activePreset = updated.id;
                presets.set(i, updated);
                this.activePreset = updated.id;
                this.updatedAtMs = now;
                return updated;
            }
        }
        String id = "USER_" + now;
        snap.activePreset = id;
        UserPreset created = new UserPreset(id, name, now, snap);
        presets.add(created);
        this.activePreset = id;
        this.updatedAtMs = now;
        return created;
    }

    public boolean deleteUserPreset(String id) {
        if (id == null) return false;
        for (int i = 0; i < presets.size(); i++) {
            if (id.equals(presets.get(i).id)) {
                presets.remove(i);
                if (id.equals(this.activePreset)) {
                    this.activePreset = PRESET_CUSTOM;
                }
                this.updatedAtMs = System.currentTimeMillis();
                return true;
            }
        }
        return false;
    }

    public UserPreset findUserPreset(String id) {
        if (id == null) return null;
        for (UserPreset up : presets) {
            if (id.equals(up.id)) return up;
        }
        return null;
    }

    /** Concise Chinese parameter summary for Save Preset dialog. */
    public String humanParamSummary() {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US, "低音 key=5：%+.2f   音色 key=3：%.2f", aacBassKey5, aacTonalKey3));
        sb.append("\nAAC 引擎：").append(aacEnableKey6 ? "开" : "关")
                .append("   防覆写：").append(overrideGuard ? "开" : "关");
        sb.append("\n动态处理 DP：").append(dpEnabled ? "开" : "关");
        if (dpEnabled) {
            sb.append("（");
            List<String> parts = new ArrayList<>();
            if (Math.abs(dpInputGainDb) > 0.05f) {
                parts.add(String.format(Locale.US, "输入 %+.1fdB", dpInputGainDb));
            }
            if (preEqEnabled) parts.add("PreEQ");
            if (mbcEnabled) parts.add("MBC");
            if (postEqEnabled) {
                parts.add(String.format(Locale.US, "PostEQ %+.1f/%+.1f/%+.1f…",
                        postEqGains[0], postEqGains[1], postEqGains[2]));
            }
            if (limiterEnabled) {
                parts.add(String.format(Locale.US, "限幅 %.1fdB", limiterThresholdDb));
            }
            if (parts.isEmpty()) {
                sb.append("直通");
            } else {
                for (int i = 0; i < parts.size(); i++) {
                    if (i > 0) sb.append(" · ");
                    sb.append(parts.get(i));
                }
            }
            sb.append("）");
        }
        return sb.toString();
    }

    /** Apply one of the 4 official AAC scenes (key=3) + tuned key=5 bass pairing. */
    public void applyScenePreset(String preset) {
        this.masterEnabled = true;
        this.overrideGuard = true;
        this.aacEnableKey6 = true;
        if (PRESET_MUSIC.equals(preset)) {
            this.activePreset = PRESET_MUSIC;
            this.aacTonalKey3 = 0.10f;
            this.aacBassKey5 = -0.35f;
        } else if (PRESET_MOVIE.equals(preset)) {
            this.activePreset = PRESET_MOVIE;
            this.aacTonalKey3 = 0.20f;
            this.aacBassKey5 = -0.50f;
        } else if (PRESET_GAME.equals(preset)) {
            this.activePreset = PRESET_GAME;
            this.aacTonalKey3 = 0.30f;
            this.aacBassKey5 = -0.25f;
        } else if (PRESET_SPEECH.equals(preset)) {
            this.activePreset = PRESET_SPEECH;
            this.aacTonalKey3 = 0.40f;
            this.aacBassKey5 = 0.00f;
        } else {
            this.activePreset = PRESET_CUSTOM;
        }
        this.updatedAtMs = System.currentTimeMillis();
        clampAll();
    }

    /** Map key=3 to nearest official AAC_setConfig name (for PSLimiter case alignment). */
    public String nearestConfigName() {
        if (aacTonalKey3 < 0.15f) return PRESET_MUSIC;
        if (aacTonalKey3 < 0.25f) return PRESET_MOVIE;
        if (aacTonalKey3 < 0.35f) return PRESET_GAME;
        return PRESET_SPEECH;
    }

    public boolean isExactSceneValue() {
        return Math.abs(aacTonalKey3 - 0.10f) < 0.005f
                || Math.abs(aacTonalKey3 - 0.20f) < 0.005f
                || Math.abs(aacTonalKey3 - 0.30f) < 0.005f
                || Math.abs(aacTonalKey3 - 0.40f) < 0.005f;
    }

    /**
     * P0: Sanitize key=3 to avoid hardware mobile.config 0.32-0.34 (-18..-27.5 dB) high-freq black hole
     * and 0.24/0.26 (-1.3..-3.5 dB) step, and align IEEE float exact net-points (0.10/0.20/0.30/0.40)
     * so libMobileAPI_SHARED.so's |s1 - anchor| < 1e-6 branch zeroes the 3 unused PSLimiters.
     * Note: 0.29 (default enhanced preset) sits in the safe zone [0.28, 0.30] and is preserved untouched.
     */
    public static float sanitizeKey3(float raw, boolean safeAvoid) {
        float v = clampF(raw, 0.10f, 0.40f);
        // Micro-snap exact scene net points (avoid float drift like 0.29999998 missing 1e-6 check)
        if (Math.abs(v - 0.10f) <= 0.006f) return 0.10f;
        if (Math.abs(v - 0.20f) <= 0.006f) return 0.20f;
        if (Math.abs(v - 0.30f) <= 0.006f) return 0.30f;
        if (Math.abs(v - 0.40f) <= 0.006f) return 0.40f;
        if (!safeAvoid) return Math.round(v * 100.0f) / 100.0f;
        // Avoid 0.31-0.355 high-frequency black hole (-18..-27.5 dB @ 5-16 kHz)
        if (v > 0.306f && v < 0.355f) {
            return v <= 0.33f ? 0.30f : 0.36f;
        }
        // Avoid 0.235-0.265 broadband step cliff
        if (v > 0.235f && v < 0.265f) {
            return v <= 0.25f ? 0.22f : 0.28f;
        }
        return Math.round(v * 100.0f) / 100.0f;
    }

    public static boolean isKey3InBlackHole(float k3) {
        return k3 >= 0.315f && k3 <= 0.355f;
    }

    public static boolean isKey3InStepZone(float k3) {
        return k3 >= 0.235f && k3 <= 0.265f;
    }

    /** P1: Estimate combined low-frequency boost load (dB) across DP EQ and AAC key=5. */
    public float computeBassLoadDb() {
        float eqBass = 0f;
        if (dpEnabled && postEqEnabled) {
            for (int i = 0; i < 3 && i < postEqGains.length; i++) {
                if (postEqGains[i] > eqBass) eqBass = postEqGains[i];
            }
        }
        if (dpEnabled && preEqEnabled) {
            float preBass = Math.max(preEqGains[0], preEqGains[1]);
            if (preBass > 0f) eqBass += preBass;
        }
        float aacBass = (aacEnableKey6 && aacBassKey5 < -0.30f)
                ? (-0.30f - aacBassKey5) * 5.0f
                : 0f;
        return Math.max(0f, eqBass + aacBass);
    }

    /** P1: Automatic pre-attenuation (<= 0 dB) when bass load exceeds safe headroom (3.5 dB). */
    public float computeAutoHeadroomAttenDb() {
        if (!dpEnabled || !autoHeadroomEnabled) return 0f;
        float load = computeBassLoadDb();
        if (load <= 3.5f) return 0f;
        return -clampF((load - 3.5f) * 0.55f, 0f, 6.0f);
    }

    public float effectiveInputGainDb() {
        return clampF(dpInputGainDb + computeAutoHeadroomAttenDb(), -12.0f, 6.0f);
    }

    public float effectiveLimiterThresholdDb() {
        if (!dpEnabled || !limiterEnabled || !autoHeadroomEnabled) return limiterThresholdDb;
        float load = computeBassLoadDb();
        if (load <= 3.5f) return limiterThresholdDb;
        float linked = -1.5f - (load - 3.5f) * 0.22f;
        return clampF(Math.min(limiterThresholdDb, linked), -6.0f, 0.0f);
    }

    /** P1: 3-stage cascaded limiter stack live status summary for UI visualization. */
    public String limiterStackSummary() {
        String s1;
        if (!aacEnableKey6) {
            s1 = "① Dirac PSLimiter：已旁路（无原厂多段保护）";
        } else if (isExactSceneValue()) {
            s1 = "① Dirac PSLimiter：单路净点（" + nearestConfigName() + "，其余 3 路已清零）";
        } else {
            s1 = String.format(Locale.US, "① Dirac PSLimiter：中间值多路级联（k3=%.2f）", aacTonalKey3);
        }
        String s2;
        if (!dpEnabled || !limiterEnabled) {
            s2 = "② DP Limiter：已关闭";
        } else {
            float atten = computeAutoHeadroomAttenDb();
            float effTh = effectiveLimiterThresholdDb();
            if (autoHeadroomEnabled && atten < -0.05f) {
                s2 = String.format(Locale.US, "② DP Limiter：生效 · 联动阈值 %.1f dB（自动余量 %+.1f dB）", effTh, atten);
            } else {
                s2 = String.format(Locale.US, "② DP Limiter：生效 · 阈值 %.1f dB / %.0f:1", limiterThresholdDb, limiterRatio);
            }
        }
        float load = computeBassLoadDb();
        String risk = load >= 9.0f ? "高" : (load >= 5.5f ? "中" : "低");
        String s3 = String.format(Locale.US, "③ TFA9874 SmartPA：硬件振幅保护常驻（低频负荷 %.1f dB · 泵动风险：%s）", load, risk);
        return s1 + "\n" + s2 + "\n" + s3;
    }

    /** P3: One-tap coupling audit result. */
    public static final class CouplingAuditResult {
        public final int riskLevel; // 0 = 安全通过, 1 = 存在优化建议, 2 = 发现高危耦合
        public final String headline;
        public final String details;
        public final boolean canAutoOptimize;

        public CouplingAuditResult(int riskLevel, String headline, String details, boolean canAutoOptimize) {
            this.riskLevel = riskLevel;
            this.headline = headline;
            this.details = details;
            this.canAutoOptimize = canAutoOptimize;
        }
    }

    public CouplingAuditResult runCouplingAudit() {
        int risk = 0;
        boolean canFix = false;
        StringBuilder sb = new StringBuilder();

        // 1. key=3 black hole & step check (note: 0.29 is in safe zone [0.26..0.32] avoiding 0.32-0.34)
        if (isKey3InBlackHole(aacTonalKey3)) {
            risk = Math.max(risk, 2);
            canFix = true;
            sb.append("• [高危] 音色 key=3=").append(String.format(Locale.US, "%.2f", aacTonalKey3))
                    .append(" 位于 0.32–0.34 高频黑洞区（实测 5–16 kHz 衰减 -18~-27.5 dB），建议移至 0.30 或 ≥0.36。\n");
        } else if (isKey3InStepZone(aacTonalKey3)) {
            risk = Math.max(risk, 1);
            canFix = true;
            sb.append("• [提示] 音色 key=3=").append(String.format(Locale.US, "%.2f", aacTonalKey3))
                    .append(" 位于 0.24–0.26 边界阶跃区，建议吸附至 0.22 或 0.28–0.30。\n");
        } else if (isExactSceneValue()) {
            sb.append("• [安全] 音色 key=3=").append(String.format(Locale.US, "%.2f", aacTonalKey3))
                    .append(" 命中原厂单路 PSLimiter 净点，无多路限压叠加。\n");
        } else {
            sb.append("• [安全] 音色 key=3=").append(String.format(Locale.US, "%.2f", aacTonalKey3))
                    .append(" 处于安全连续区（避开 0.32–0.34 黑洞与 0.24/0.26 阶跃）；若追求单路限压净点可微调至 ")
                    .append(String.format(Locale.US, "%.2f", nearestSceneFloat())).append("。\n");
        }

        // 2. key=5 x key=3 collapse combo
        if (aacEnableKey6 && aacBassKey5 <= -0.80f && aacTonalKey3 >= 0.22f && aacTonalKey3 <= 0.36f) {
            risk = Math.max(risk, 2);
            canFix = true;
            sb.append(String.format(Locale.US,
                    "• [高危] 低音 key=5=%.2f 与 key=3=%.2f 叠加易触发 -10 dB 宽带塌陷与 -4.4 dB PowerEQ 慢泵动，建议 key=5 控制在 -0.55 ~ -0.70。\n",
                    aacBassKey5, aacTonalKey3));
        } else {
            sb.append(String.format(Locale.US,
                    "• [安全] 低音 key=5=%+.2f 未进入极端塌陷区（已启用 110 ms 斜坡平滑下发）。\n", aacBassKey5));
        }

        // 3. 3-stage limiter & auto headroom check
        float load = computeBassLoadDb();
        float atten = computeAutoHeadroomAttenDb();
        if (!aacEnableKey6 && dpEnabled && postEqEnabled && load >= 4.0f) {
            risk = Math.max(risk, 1);
            sb.append("• [提示] AAC 关闭下叠加较大 PostEQ 低频易引发中频 -1.9 dB 泵动，建议开启 AAC 或降低输入增益。\n");
        }
        if (dpEnabled && load >= 5.0f) {
            if (autoHeadroomEnabled) {
                sb.append(String.format(Locale.US,
                        "• [安全] 低频总负荷 %.1f dB：自动余量补偿已介入（输入预衰减 %+.1f dB，联动限幅阈值 %.1f dB），有效抑制三重限压泵动。\n",
                        load, atten, effectiveLimiterThresholdDb()));
            } else if (dpInputGainDb > -2.0f) {
                risk = Math.max(risk, 1);
                canFix = true;
                sb.append(String.format(Locale.US,
                        "• [提示] 低频负荷 %.1f dB 且未开启自动余量补偿，建议开启「自动限压余量补偿」或将输入增益调至 -2.0 dB。\n", load));
            }
        } else {
            sb.append(String.format(Locale.US, "• [安全] 当前低频负荷 %.1f dB，三级限压余量充足。\n", load));
        }

        // 4. Ramp & PostEQ fade guardrails
        sb.append("• [已启用] 110 ms 参数斜坡下发 + 120 ms DP PostEQ 淡化 + PowerEQ 1.8 s 收敛提示。");

        String headline = risk == 2 ? "发现高危耦合风险"
                : (risk == 1 ? "存在可优化耦合项" : "体检通过 · 当前组合安全");
        return new CouplingAuditResult(risk, headline, sb.toString(), canFix);
    }

    public float nearestSceneFloat() {
        if (aacTonalKey3 < 0.15f) return 0.10f;
        if (aacTonalKey3 < 0.25f) return 0.20f;
        if (aacTonalKey3 < 0.35f) return 0.30f;
        return 0.40f;
    }

    /** Apply safe optimizations for high-risk coupling issues without wiping user EQ character. */
    public void applyCouplingSafeFix() {
        this.key3SafeAvoid = true;
        this.autoHeadroomEnabled = true;
        this.aacTonalKey3 = sanitizeKey3(this.aacTonalKey3, true);
        if (this.aacBassKey5 <= -0.80f && this.aacTonalKey3 >= 0.22f && this.aacTonalKey3 <= 0.36f) {
            this.aacBassKey5 = -0.65f;
        }
        this.updatedAtMs = System.currentTimeMillis();
        clampAll();
    }

    public void clampAll() {
        aacBassKey5 = clampF(aacBassKey5, -1.0f, 1.0f);
        aacTonalKey3 = clampF(aacTonalKey3, 0.10f, 0.40f);
        aacStereoKey2 = clampF(aacStereoKey2, -1.0f, 1.0f);
        aacRotationKey1 = clampF(aacRotationKey1, -1.0f, 1.0f);
        dpInputGainDb = clampF(dpInputGainDb, -12.0f, 6.0f);
        for (int i = 0; i < preEqGains.length; i++) {
            preEqGains[i] = clampF(preEqGains[i], -12.0f, 12.0f);
        }
        for (int i = 0; i < postEqGains.length; i++) {
            postEqGains[i] = clampF(postEqGains[i], -12.0f, 12.0f);
        }
        for (MbcBandConfig b : mbcBands) {
            b.clamp();
        }
        limiterThresholdDb = clampF(limiterThresholdDb, -12.0f, 0.0f);
        limiterRatio = clampF(limiterRatio, 2.0f, 10.0f);
        limiterAttackMs = clampF(limiterAttackMs, 1.0f, 20.0f);
        limiterReleaseMs = clampF(limiterReleaseMs, 20.0f, 200.0f);
        limiterPostGainDb = clampF(limiterPostGainDb, -6.0f, 6.0f);
    }

    public ToneCraftConfig copy() {
        try {
            return fromJsonString(toJsonString(0));
        } catch (Throwable t) {
            return createDefaultEnhanced();
        }
    }

    public ToneCraftConfig copyWithoutPresets() {
        ToneCraftConfig c = new ToneCraftConfig();
        c.copyParamsFrom(this);
        return c;
    }

    public String summaryLine() {
        return String.format(Locale.US,
                "master=%s guard=%s preset=%s k6=%s k5=%.2f k3=%.2f k2=%.2f dp=%s(pre=%s mbc=%s post=%s lim=%s) userPresets=%d",
                masterEnabled, overrideGuard, activePreset, aacEnableKey6,
                aacBassKey5, aacTonalKey3, aacStereoKey2,
                dpEnabled, preEqEnabled, mbcEnabled, postEqEnabled, limiterEnabled, presets.size());
    }

    private JSONObject toParamsJsonObject() throws Exception {
        clampAll();
        JSONObject o = new JSONObject();
        o.put("masterEnabled", masterEnabled);
        o.put("overrideGuard", overrideGuard);
        o.put("activePreset", activePreset);
        o.put("aacEnableKey6", aacEnableKey6);
        o.put("aacBassKey5", round3(aacBassKey5));
        o.put("aacTonalKey3", round3(aacTonalKey3));
        o.put("aacStereoKey2", round3(aacStereoKey2));
        o.put("aacRotationKey1", round3(aacRotationKey1));
        o.put("dpEnabled", dpEnabled);
        o.put("dpInputGainDb", round2(dpInputGainDb));
        o.put("preEqEnabled", preEqEnabled);
        JSONArray preArr = new JSONArray();
        for (float g : preEqGains) preArr.put(round2(g));
        o.put("preEqGains", preArr);
        o.put("mbcEnabled", mbcEnabled);
        JSONArray mbcArr = new JSONArray();
        for (MbcBandConfig b : mbcBands) mbcArr.put(b.toJson());
        o.put("mbcBands", mbcArr);
        o.put("postEqEnabled", postEqEnabled);
        JSONArray postArr = new JSONArray();
        for (float g : postEqGains) postArr.put(round2(g));
        o.put("postEqGains", postArr);
        o.put("limiterEnabled", limiterEnabled);
        o.put("limiterThresholdDb", round2(limiterThresholdDb));
        o.put("limiterRatio", round2(limiterRatio));
        o.put("limiterAttackMs", round2(limiterAttackMs));
        o.put("limiterReleaseMs", round2(limiterReleaseMs));
        o.put("limiterPostGainDb", round2(limiterPostGainDb));
        o.put("key3SafeAvoid", key3SafeAvoid);
        o.put("autoHeadroomEnabled", autoHeadroomEnabled);
        return o;
    }

    public String toJsonString(int indent) {
        try {
            JSONObject o = toParamsJsonObject();
            o.put("schema", SCHEMA_VERSION);
            o.put("updatedAtMs", updatedAtMs);
            JSONArray presetArr = new JSONArray();
            for (UserPreset up : presets) {
                if (up != null) presetArr.put(up.toJson());
            }
            o.put("presets", presetArr);
            return indent > 0 ? o.toString(indent) : o.toString();
        } catch (Throwable t) {
            return "{}";
        }
    }

    private static ToneCraftConfig fromParamsJsonObject(JSONObject o) {
        ToneCraftConfig c = createFactoryDefault();
        if (o == null) return c;
        c.masterEnabled = o.optBoolean("masterEnabled", false);
        c.overrideGuard = o.optBoolean("overrideGuard", false);
        c.activePreset = o.optString("activePreset", PRESET_CUSTOM);
        c.aacEnableKey6 = o.optBoolean("aacEnableKey6", true);
        c.aacBassKey5 = (float) o.optDouble("aacBassKey5", 0.0);
        c.aacTonalKey3 = (float) o.optDouble("aacTonalKey3", 0.10);
        c.aacStereoKey2 = (float) o.optDouble("aacStereoKey2", 0.0);
        c.aacRotationKey1 = (float) o.optDouble("aacRotationKey1", 0.0);
        c.dpEnabled = o.optBoolean("dpEnabled", false);
        c.dpInputGainDb = (float) o.optDouble("dpInputGainDb", 0.0);
        c.preEqEnabled = o.optBoolean("preEqEnabled", false);
        JSONArray preArr = o.optJSONArray("preEqGains");
        if (preArr != null) {
            for (int i = 0; i < Math.min(preArr.length(), c.preEqGains.length); i++) {
                c.preEqGains[i] = (float) preArr.optDouble(i, 0.0);
            }
        }
        c.mbcEnabled = o.optBoolean("mbcEnabled", false);
        JSONArray mbcArr = o.optJSONArray("mbcBands");
        if (mbcArr != null) {
            for (int i = 0; i < Math.min(mbcArr.length(), c.mbcBands.length); i++) {
                c.mbcBands[i] = MbcBandConfig.fromJson(mbcArr.optJSONObject(i), MBC_CUTOFFS[i]);
            }
        }
        c.postEqEnabled = o.optBoolean("postEqEnabled", false);
        JSONArray postArr = o.optJSONArray("postEqGains");
        if (postArr != null) {
            for (int i = 0; i < Math.min(postArr.length(), c.postEqGains.length); i++) {
                c.postEqGains[i] = (float) postArr.optDouble(i, 0.0);
            }
        }
        c.limiterEnabled = o.optBoolean("limiterEnabled", true);
        c.limiterThresholdDb = (float) o.optDouble("limiterThresholdDb", -1.5);
        c.limiterRatio = (float) o.optDouble("limiterRatio", 10.0);
        c.limiterAttackMs = (float) o.optDouble("limiterAttackMs", 2.0);
        c.limiterReleaseMs = (float) o.optDouble("limiterReleaseMs", 60.0);
        c.limiterPostGainDb = (float) o.optDouble("limiterPostGainDb", 0.0);
        c.key3SafeAvoid = o.optBoolean("key3SafeAvoid", true);
        c.autoHeadroomEnabled = o.optBoolean("autoHeadroomEnabled", true);
        c.clampAll();
        return c;
    }

    public static ToneCraftConfig fromJsonString(String json) {
        if (json == null || json.trim().isEmpty()) return createDefaultEnhanced();
        try {
            JSONObject o = new JSONObject(json);
            ToneCraftConfig c = fromParamsJsonObject(o);
            c.updatedAtMs = o.optLong("updatedAtMs", 0L);
            JSONArray presetArr = o.optJSONArray("presets");
            if (presetArr != null) {
                for (int i = 0; i < presetArr.length(); i++) {
                    UserPreset up = UserPreset.fromJson(presetArr.optJSONObject(i));
                    if (up != null) c.presets.add(up);
                }
            }
            c.clampAll();
            return c;
        } catch (Throwable ignored) {
            return createDefaultEnhanced();
        }
    }

    public static float clampF(float v, float lo, float hi) {
        if (Float.isNaN(v) || Float.isInfinite(v)) return lo;
        return Math.max(lo, Math.min(hi, v));
    }

    private static double round2(float v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static double round3(float v) {
        return Math.round(v * 1000.0) / 1000.0;
    }
}
