package io.github.rtzhang.tonecraft.config;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

/**
 * ToneCraft full parameter configuration (AAC/Dirac native + AOSP Session 0 DynamicsProcessing).
 * Persisted atomically to /data/system/tonecraft.json (system_server) and app filesDir/tonecraft.json.
 */
public final class ToneCraftConfig {

    public static final int SCHEMA_VERSION = 1;
    public static final String SYSTEM_CONFIG_PATH = "/data/system/tonecraft.json";
    public static final String APP_CONFIG_FILENAME = "tonecraft.json";

    public static final String ACTION_CONFIG_UPDATE = "io.github.rtzhang.tonecraft.CONFIG_UPDATE";
    public static final String EXTRA_CONFIG_JSON = "config_json";
    public static final String EXTRA_RESET_FACTORY = "reset_factory";

    // Settings.Global keys written by system_server (readable by app & com.nothing.audioeffect)
    public static final String SETTINGS_GUARD_KEY = "tonecraft_override_guard";
    public static final String SETTINGS_STATE_KEY = "tonecraft_active_json";
    public static final String SETTINGS_STATUS_KEY = "tonecraft_hook_status";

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

    // Master control
    public boolean masterEnabled = false;
    public boolean overrideGuard = false;
    public String activePreset = PRESET_MUSIC;

    // AAC / Dirac Native Engine (Effect ID 11)
    public boolean aacEnableKey6 = true;
    public float aacBassKey5 = -0.125f;       // [-1.0, +1.0], -1.0 = +8dB@100-200Hz
    public float aacTonalKey3 = 0.10f;        // [0.10, 0.40] continuous (0.1/0.2/0.3/0.4)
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

    public long updatedAtMs = 0L;

    public static ToneCraftConfig createFactoryDefault() {
        ToneCraftConfig c = new ToneCraftConfig();
        c.masterEnabled = false;
        c.overrideGuard = false;
        c.activePreset = PRESET_MUSIC;
        c.aacEnableKey6 = true;
        c.aacBassKey5 = 0.00f;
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
            return createFactoryDefault();
        }
    }

    public String summaryLine() {
        return String.format(Locale.US,
                "master=%s guard=%s preset=%s k6=%s k5=%.2f k3=%.2f k2=%.2f dp=%s(pre=%s mbc=%s post=%s lim=%s)",
                masterEnabled, overrideGuard, activePreset, aacEnableKey6,
                aacBassKey5, aacTonalKey3, aacStereoKey2,
                dpEnabled, preEqEnabled, mbcEnabled, postEqEnabled, limiterEnabled);
    }

    public String toJsonString(int indent) {
        try {
            clampAll();
            JSONObject o = new JSONObject();
            o.put("schema", SCHEMA_VERSION);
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
            o.put("updatedAtMs", updatedAtMs);
            return indent > 0 ? o.toString(indent) : o.toString();
        } catch (Throwable t) {
            return "{}";
        }
    }

    public static ToneCraftConfig fromJsonString(String json) {
        ToneCraftConfig c = createFactoryDefault();
        if (json == null || json.trim().isEmpty()) return c;
        try {
            JSONObject o = new JSONObject(json);
            c.masterEnabled = o.optBoolean("masterEnabled", false);
            c.overrideGuard = o.optBoolean("overrideGuard", false);
            c.activePreset = o.optString("activePreset", PRESET_MUSIC);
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
            c.updatedAtMs = o.optLong("updatedAtMs", 0L);
            c.clampAll();
        } catch (Throwable ignored) {
        }
        return c;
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
