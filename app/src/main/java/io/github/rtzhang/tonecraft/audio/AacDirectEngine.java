package io.github.rtzhang.tonecraft.audio;

import android.content.Context;
import android.media.AudioManager;
import android.media.audiofx.AudioEffect;
import android.util.Log;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

import io.github.rtzhang.tonecraft.config.ToneCraftConfig;

/**
 * Direct Session 0 AudioEffect controller for Nothing Phone (3) AAC/Dirac engine (Effect ID 11).
 *
 * Primary path:  AudioEffect(EFFECT_TYPE_NULL, UUID_AAC, priority=0, sessionId=0)
 *                -> setParameter(LE int32 cmd, payload) directly hits libAACeffect_NTaidl.so
 *                (verified hasControl=true, rcSet=0, avoids NtAudioEffectImpl.h() "0" quirk).
 * Fallback path: AudioManager.setParameters("AudioEffect_set_param:id=...,param=...")
 *                with safe float formatting ("0.0" instead of "0" for non-disable keys).
 */
public final class AacDirectEngine {

    private static final String TAG = "ToneCraft.AAC";
    public static final UUID EFFECT_TYPE_NULL = UUID.fromString("ec7178ec-e5e1-4432-a3f4-4657e6795210");
    public static final UUID UUID_AAC = UUID.fromString("ae737c63-f2c0-5457-909e-1e940c91b67b");

    public static final int CMD_SET_CONFIG = 0x10012de0;
    public static final int CMD_SET_PARAM = 0x10012de1;

    private AudioEffect mEffect;
    private Method mSetParamMethod;
    private boolean mDirectAvailable;
    private int mEffectId = -1;
    private String mLastPath = "未连接";

    public synchronized boolean ensureDirectConnected() {
        if (mEffect != null && mDirectAvailable) {
            return true;
        }
        release();
        AudioEffect fx = null;
        try {
            // Check hidden setParameter BEFORE instantiating AudioEffect so we never leak
            // a client handle or steal Effect ID 11 control from system_server on Android 17.
            Method setP = AudioEffect.class.getDeclaredMethod("setParameter", byte[].class, byte[].class);
            setP.setAccessible(true);
            Constructor<AudioEffect> ctor = AudioEffect.class.getDeclaredConstructor(
                    UUID.class, UUID.class, int.class, int.class);
            ctor.setAccessible(true);
            fx = ctor.newInstance(EFFECT_TYPE_NULL, UUID_AAC, 0, 0);
            if (!fx.hasControl()) {
                fx.release();
                fx = null;
                mDirectAvailable = false;
                mLastPath = "AudioManager 通道（Session 0 由 system_server 控制）";
                Log.i(TAG, "Direct AudioEffect hasControl=false; released immediately to avoid contention");
                return false;
            }
            mEffect = fx;
            mSetParamMethod = setP;
            mEffectId = fx.getId();
            mDirectAvailable = true;
            mLastPath = "Session 0 直连 (ID " + mEffectId + ")";
            Log.i(TAG, "Direct AudioEffect connected: id=" + mEffectId + " hasControl=true");
            return true;
        } catch (Throwable t) {
            if (fx != null) {
                try {
                    fx.release();
                } catch (Throwable ignored) {
                }
            }
            mDirectAvailable = false;
            mLastPath = "AudioManager 通道（实时下发）";
            Log.i(TAG, "Direct AudioEffect restricted in app sandbox (" + t.getClass().getSimpleName()
                    + "), using AudioManager/system_server path");
            return false;
        }
    }

    public synchronized boolean isDirectAvailable() {
        return mDirectAvailable && mEffect != null;
    }

    public synchronized String getPathSummary() {
        return mLastPath;
    }

    public synchronized int getEffectId() {
        return mEffectId;
    }

    /** Send AAC_SET_CONFIG (0x10012de0): MUSIC / MOVIE / GAME / SPEECH. */
    public synchronized boolean setConfig(Context ctx, String configName) {
        if (configName == null || configName.isEmpty()) return false;
        if (ensureDirectConnected()) {
            try {
                byte[] cmd = ByteBuffer.allocate(4).order(ByteOrder.nativeOrder())
                        .putInt(CMD_SET_CONFIG).array();
                byte[] val = configName.getBytes(StandardCharsets.US_ASCII);
                int rc = (Integer) mSetParamMethod.invoke(mEffect, cmd, val);
                if (rc == 0) {
                    Log.d(TAG, "direct setConfig(" + configName + ") rc=0");
                    return true;
                }
                Log.w(TAG, "direct setConfig(" + configName + ") rc=" + rc + ", trying fallback");
            } catch (Throwable t) {
                Log.w(TAG, "direct setConfig failed, reconnecting: " + t.getMessage());
                release();
            }
        }
        return sendViaAudioManager(ctx, "AudioEffect_set_config:" + configName);
    }

    /** Send AAC_SET_PARAM (0x10012de1): big-endian [int32 key][float32 value]. */
    public synchronized boolean setParam(Context ctx, int key, float value) {
        if (ensureDirectConnected()) {
            try {
                byte[] cmd = ByteBuffer.allocate(4).order(ByteOrder.nativeOrder())
                        .putInt(CMD_SET_PARAM).array();
                byte[] payload = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN)
                        .putInt(key).putFloat(value).array();
                int rc = (Integer) mSetParamMethod.invoke(mEffect, cmd, payload);
                if (rc == 0) {
                    if (key == 6) {
                        try {
                            mEffect.setEnabled(value > 0.5f);
                        } catch (Throwable ignored) {
                        }
                    }
                    Log.d(TAG, String.format(Locale.US, "direct setParam(key=%d, val=%.3f) rc=0", key, value));
                    return true;
                }
                Log.w(TAG, "direct setParam(key=" + key + ") rc=" + rc + ", trying fallback");
            } catch (Throwable t) {
                Log.w(TAG, "direct setParam failed, reconnecting: " + t.getMessage());
                release();
            }
        }
        // Avoid NtAudioEffectImpl.h() literal "0" bug for non-key6 params!
        String valStr;
        if (key == 6) {
            valStr = (value > 0.5f) ? "1" : "0";
        } else {
            valStr = String.format(Locale.US, "%.4f", value);
            if ("0".equals(valStr)) valStr = "0.0";
        }
        return sendViaAudioManager(ctx, "AudioEffect_set_param:id=" + key + ",param=" + valStr);
    }

    /** Apply all AAC parameters from a ToneCraftConfig snapshot. */
    public synchronized void applyAll(Context ctx, ToneCraftConfig cfg) {
        if (cfg == null) return;
        // 1. Align PSLimiter scene bucket via AAC_setConfig
        setConfig(ctx, cfg.nearestConfigName());
        // 2. Apply exact continuous key=3 if between presets
        if (!cfg.isExactSceneValue()) {
            setParam(ctx, 3, cfg.aacTonalKey3);
        }
        // 3. Apply key=5 (Loudness / Bass), key=2 (Stereo width), key=1 (Rotation)
        setParam(ctx, 5, cfg.aacBassKey5);
        setParam(ctx, 2, cfg.aacStereoKey2);
        setParam(ctx, 1, cfg.aacRotationKey1);
        // 4. Apply key=6 (Enable) last so Effect ID 11 state matches user choice
        setParam(ctx, 6, cfg.aacEnableKey6 ? 1.0f : 0.0f);
    }

    private boolean sendViaAudioManager(Context ctx, String kv) {
        if (ctx == null) return false;
        try {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                am.setParameters(kv);
                Log.d(TAG, "fallback AudioManager.setParameters: " + kv);
                return true;
            }
        } catch (Throwable t) {
            Log.e(TAG, "AudioManager.setParameters failed: " + kv, t);
        }
        return false;
    }

    public synchronized void release() {
        if (mEffect != null) {
            try {
                mEffect.release();
            } catch (Throwable ignored) {
            }
            mEffect = null;
        }
        mSetParamMethod = null;
        mDirectAvailable = false;
    }
}
