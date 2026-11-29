package io.github.rtzhang.tonecraft.audio;

import android.media.audiofx.DynamicsProcessing;
import android.util.Log;

import io.github.rtzhang.tonecraft.config.ToneCraftConfig;

/**
 * Session 0 AOSP DynamicsProcessing overlay engine (PreEQ 5-band + MBC 3-band + PostEQ 10-band + Limiter).
 * Uses clean AIDL-compliant Config.Builder defaults (verified on Android 17 libdynamicsprocessing.so).
 */
public final class DynamicsEngine {

    private static final String TAG = "ToneCraft.DP";

    private DynamicsProcessing mDp;
    private boolean mCreated;
    private String mStatus = "未初始化";

    public synchronized boolean ensureCreated() {
        if (mDp != null && mCreated) {
            return true;
        }
        release();
        try {
            // Clean default architecture: Android 17 AIDL libdynamicsprocessing.so rejects
            // enabled bands inside a disabled Eq stage during constructor init.
            DynamicsProcessing.Config cfg = new DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2, // stereo
                    true, ToneCraftConfig.PRE_EQ_FREQS.length,
                    true, ToneCraftConfig.MBC_CUTOFFS.length,
                    true, ToneCraftConfig.POST_EQ_FREQS.length,
                    true).build();
            mDp = new DynamicsProcessing(0, 0, cfg);
            mDp.setEnabled(false);
            mCreated = true;
            mStatus = "就绪 (ID " + mDp.getId() + ")";
            Log.i(TAG, "DynamicsProcessing created on Session 0: id=" + mDp.getId());
            return true;
        } catch (Throwable t) {
            mCreated = false;
            mStatus = "不可用 (" + t.getClass().getSimpleName() + ")";
            Log.e(TAG, "Failed creating DynamicsProcessing on Session 0", t);
            release();
            return false;
        }
    }

    public synchronized void apply(ToneCraftConfig cfg, boolean speakerActive) {
        apply(cfg, speakerActive, null);
    }

    public synchronized void apply(ToneCraftConfig cfg, boolean speakerActive, float[] postEqGainsOverride) {
        if (cfg == null) return;
        boolean shouldEnable = speakerActive && cfg.masterEnabled && cfg.dpEnabled;
        if (!shouldEnable) {
            if (mDp != null) {
                try {
                    mDp.setEnabled(false);
                    mStatus = "已旁路 (ID " + mDp.getId() + ")";
                } catch (Throwable t) {
                    Log.w(TAG, "disable DP failed, releasing", t);
                    release();
                }
            }
            return;
        }
        if (!ensureCreated()) {
            return;
        }
        try {
            cfg.clampAll();
            float effInputGain = cfg.effectiveInputGainDb();
            float effLimThresh = cfg.effectiveLimiterThresholdDb();
            mDp.setInputGainAllChannelsTo(effInputGain);

            // PreEQ (5-band): keep stage enabled and zero gains when toggled off for zero-click AIDL stability
            DynamicsProcessing.Eq preEq = new DynamicsProcessing.Eq(
                    true, true, ToneCraftConfig.PRE_EQ_FREQS.length);
            for (int i = 0; i < ToneCraftConfig.PRE_EQ_FREQS.length; i++) {
                float gain = cfg.preEqEnabled ? cfg.preEqGains[i] : 0.0f;
                preEq.setBand(i, new DynamicsProcessing.EqBand(true, ToneCraftConfig.PRE_EQ_FREQS[i], gain));
            }
            mDp.setPreEqAllChannelsTo(preEq);

            // MBC (3-band, all 9 parameters per band): unity passthrough when disabled
            DynamicsProcessing.Mbc mbc = new DynamicsProcessing.Mbc(
                    true, true, ToneCraftConfig.MBC_CUTOFFS.length);
            for (int i = 0; i < ToneCraftConfig.MBC_CUTOFFS.length; i++) {
                ToneCraftConfig.MbcBandConfig b = cfg.mbcBands[i];
                boolean activeBand = cfg.mbcEnabled && b.enabled;
                if (activeBand) {
                    mbc.setBand(i, new DynamicsProcessing.MbcBand(
                            true, b.cutoffHz, b.attackMs, b.releaseMs, b.ratio,
                            b.thresholdDb, b.kneeWidthDb, b.noiseGateDb, b.expanderRatio,
                            b.preGainDb, b.postGainDb));
                } else {
                    mbc.setBand(i, new DynamicsProcessing.MbcBand(
                            true, b.cutoffHz, 5f, 60f, 1.0f,
                            0.0f, 0.0f, -90.0f, 1.0f, 0.0f, 0.0f));
                }
            }
            mDp.setMbcAllChannelsTo(mbc);

            // PostEQ (10-band) — supports 120ms crossfade gain override
            DynamicsProcessing.Eq postEq = new DynamicsProcessing.Eq(
                    true, true, ToneCraftConfig.POST_EQ_FREQS.length);
            for (int i = 0; i < ToneCraftConfig.POST_EQ_FREQS.length; i++) {
                float gain = (postEqGainsOverride != null && i < postEqGainsOverride.length)
                        ? postEqGainsOverride[i]
                        : (cfg.postEqEnabled ? cfg.postEqGains[i] : 0.0f);
                postEq.setBand(i, new DynamicsProcessing.EqBand(true, ToneCraftConfig.POST_EQ_FREQS[i], gain));
            }
            mDp.setPostEqAllChannelsTo(postEq);

            // Limiter (all 5 parameters, with auto-headroom threshold linkage)
            DynamicsProcessing.Limiter lim = new DynamicsProcessing.Limiter(
                    true,
                    cfg.limiterEnabled,
                    0,
                    cfg.limiterAttackMs,
                    cfg.limiterReleaseMs,
                    cfg.limiterRatio,
                    effLimThresh,
                    cfg.limiterPostGainDb);
            mDp.setLimiterAllChannelsTo(lim);

            mDp.setEnabled(true);
            mStatus = "运行中 (ID " + mDp.getId() + ")";
        } catch (Throwable t) {
            Log.e(TAG, "apply DynamicsProcessing failed, recreating next cycle", t);
            mStatus = "异常重连中";
            release();
        }
    }

    /** Fast PostEQ-only update for 120ms crossfade ramp without touching other DP stages. */
    public synchronized void updatePostEqGainsOnly(float[] gains) {
        if (mDp == null || !mCreated || gains == null) return;
        try {
            DynamicsProcessing.Eq postEq = new DynamicsProcessing.Eq(
                    true, true, ToneCraftConfig.POST_EQ_FREQS.length);
            for (int i = 0; i < ToneCraftConfig.POST_EQ_FREQS.length; i++) {
                float g = i < gains.length ? ToneCraftConfig.clampF(gains[i], -12f, 12f) : 0f;
                postEq.setBand(i, new DynamicsProcessing.EqBand(true, ToneCraftConfig.POST_EQ_FREQS[i], g));
            }
            mDp.setPostEqAllChannelsTo(postEq);
        } catch (Throwable ignored) {
        }
    }

    public synchronized String getStatus() {
        return mStatus;
    }

    public synchronized int getEffectId() {
        if (mDp == null) return -1;
        try {
            return mDp.getId();
        } catch (Throwable t) {
            return -1;
        }
    }

    public synchronized void release() {
        if (mDp != null) {
            try { mDp.setEnabled(false); } catch (Throwable ignored) {}
            try { mDp.release(); } catch (Throwable ignored) {}
            mDp = null;
        }
        mCreated = false;
    }
}
