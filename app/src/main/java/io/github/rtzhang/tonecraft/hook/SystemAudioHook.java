package io.github.rtzhang.tonecraft.hook;

import android.content.Context;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicInteger;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import io.github.rtzhang.tonecraft.audio.DynamicsEngine;
import io.github.rtzhang.tonecraft.config.ToneCraftConfig;

/**
 * system_server (android) hook for Nothing Phone (3) NtAudioEffectImpl.
 *
 * Targets (verified on NOS 5.0 nt-services.jar):
 *   - b(boolean, Handler) : audioServer startup / restart -> capture instance, cold-start replay
 *   - j(int)              : STREAM_MUSIC volume -> key=5 loudness overwrite guard
 *   - d()                 : onRoutingUpdated -> speaker-only enforcement & DP auto-bypass on headset/call
 *   - i(boolean)          : setEffectEnable -> prevent forcing AAC ON when user disabled key=6, prevent stale key=5 push
 *   - h(String)           : setAudioEffectParameters -> block external scene overwrites when guard ON
 *
 * All hook bodies are wrapped in try/catch(Throwable) to uphold the system_server stability red line.
 */
public final class SystemAudioHook {

    private static final String CLS_NT_AUDIO_EFFECT = "com.android.server.audio.NtAudioEffectImpl";
    private static final int DEVICE_OUT_SPEAKER = 2;

    private static volatile Object sImpl;
    private static volatile int sLastVolIndex = -1;
    private static volatile String sAppliedCfgName = null;
    private static volatile float sAppliedKey3 = Float.NaN;
    private static volatile float sAppliedKey5 = Float.NaN;
    private static volatile float sAppliedKey2 = Float.NaN;
    private static volatile float sAppliedKey1 = Float.NaN;
    private static volatile Boolean sAppliedKey6 = null;
    private static final float[] sAppliedPostEq = new float[ToneCraftConfig.POST_EQ_FREQS.length];
    private static volatile boolean sDpWasEnabled = false;
    private static volatile Handler sRampHandler;
    private static final AtomicInteger sAacRampGen = new AtomicInteger(0);
    private static final AtomicInteger sDpRampGen = new AtomicInteger(0);
    private static final DynamicsEngine sDpEngine = new DynamicsEngine();
    private static final ThreadLocal<Boolean> sInternalCall = new ThreadLocal<Boolean>() {
        @Override
        protected Boolean initialValue() {
            return Boolean.FALSE;
        }
    };

    private static Method sMethodSetConfig;   // f(String)
    private static Method sMethodSetParam;    // g(int, float)
    private static Method sMethodSetEnable;   // i(boolean)
    private static Method sMethodUpdateVol;   // j(int)
    private static Field sFieldNormVol;       // float f
    private static Field sFieldAudioService;  // AudioService d
    private static Field sFieldContext;       // Context b

    private SystemAudioHook() {
    }

    public static void install(ClassLoader cl) {
        try {
            Class<?> cls = XposedHelpers.findClassIfExists(CLS_NT_AUDIO_EFFECT, cl);
            if (cls == null) {
                HookLog.i("SystemAudioHook: " + CLS_NT_AUDIO_EFFECT + " not found (non-Nothing ROM?), passthrough");
                return;
            }
            resolveMembers(cls);

            ConfigBridge.setListener(new ConfigBridge.OnConfigUpdated() {
                @Override
                public void onConfigUpdated(ToneCraftConfig cfg, boolean resetFactory) {
                    applyConfigNow(cfg, resetFactory);
                }
            });

            // H1: b(boolean, Handler) — startup / audioserver restart
            hookByNameOrSig(cls, "b", new Class<?>[]{boolean.class, Handler.class}, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        sImpl = param.thisObject;
                        Context ctx = extractContext(param.thisObject);
                        ConfigBridge.ensureInitialized(ctx);
                        HookLog.report(ctx, "NtAudioEffectImpl.b captured (restart/boot), scheduling cold-start replay");
                        // Rebuild DP cleanly on audioserver restart
                        sDpEngine.release();
                        Handler h = (param.args != null && param.args.length > 1 && param.args[1] instanceof Handler)
                                ? (Handler) param.args[1]
                                : new Handler(Looper.getMainLooper());
                        h.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                try {
                                    ToneCraftConfig cfg = ConfigBridge.getConfig();
                                    if (cfg.masterEnabled) {
                                        HookLog.report(extractContext(sImpl), "cold-start replay: " + cfg.summaryLine());
                                        applyConfigNow(cfg, false, true);
                                    }
                                } catch (Throwable t) {
                                    HookLog.e("cold-start replay error", t);
                                }
                            }
                        }, 700L);
                    } catch (Throwable t) {
                        HookLog.e("H1 NtAudioEffectImpl.b error", t);
                    }
                }
            });

            // H2: j(int) — volume change -> key=5 Loudness overwrite guard
            hookByNameOrSig(cls, "j", new Class<?>[]{int.class}, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        sImpl = param.thisObject;
                        ConfigBridge.ensureInitialized(extractContext(param.thisObject));
                        int volIdx = (param.args != null && param.args.length > 0 && param.args[0] instanceof Integer)
                                ? (Integer) param.args[0] : -1;
                        sLastVolIndex = volIdx;
                        if (Boolean.TRUE.equals(sInternalCall.get())) {
                            return;
                        }
                        ToneCraftConfig cfg = ConfigBridge.getConfig();
                        if (cfg.masterEnabled && cfg.overrideGuard && isSpeakerRoute(param.thisObject)) {
                            // Keep NtAudioEffectImpl.f aligned with user's key=5 so subsequent i(true) never reverts
                            setNormVolField(param.thisObject, cfg.aacBassKey5);
                            HookLog.i("[OverrideGuard] blocked volume->key5 overwrite (volIdx=" + volIdx
                                    + ", holding key5=" + cfg.aacBassKey5 + ")");
                            param.setResult(null);
                        }
                    } catch (Throwable t) {
                        HookLog.e("H2 NtAudioEffectImpl.j error", t);
                    }
                }
            });

            // H3: d() — onRoutingUpdated (speaker-only enforcement + DP auto-bypass on headset/call)
            hookByNameOrSig(cls, "d", new Class<?>[]{}, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        sImpl = param.thisObject;
                        ConfigBridge.ensureInitialized(extractContext(param.thisObject));
                        ToneCraftConfig cfg = ConfigBridge.getConfig();
                        if (!cfg.masterEnabled) {
                            sDpEngine.apply(cfg, false);
                            return;
                        }
                        boolean spk = isSpeakerRoute(param.thisObject) && !isInCommunication(param.thisObject);
                        sDpEngine.apply(cfg, spk);
                        if (spk && cfg.overrideGuard) {
                            applyAacInternal(param.thisObject, cfg, true);
                        }
                    } catch (Throwable t) {
                        HookLog.e("H3 NtAudioEffectImpl.d error", t);
                    }
                }
            });

            // H4: i(boolean) — setEffectEnable
            hookByNameOrSig(cls, "i", new Class<?>[]{boolean.class}, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        sImpl = param.thisObject;
                        if (Boolean.TRUE.equals(sInternalCall.get())) {
                            return;
                        }
                        ToneCraftConfig cfg = ConfigBridge.getConfig();
                        if (!cfg.masterEnabled || !cfg.overrideGuard) {
                            return;
                        }
                        if (!isSpeakerRoute(param.thisObject)) {
                            return;
                        }
                        boolean reqEnable = (param.args != null && param.args.length > 0 && param.args[0] instanceof Boolean)
                                && (Boolean) param.args[0];
                        if (reqEnable && !cfg.aacEnableKey6) {
                            HookLog.i("[OverrideGuard] blocked system force-enable AAC (user key6=OFF)");
                            param.setResult(null);
                            return;
                        }
                        if (reqEnable) {
                            // Ensure internal field 'f' equals user key=5 before i(true) re-sends it!
                            setNormVolField(param.thisObject, cfg.aacBassKey5);
                        }
                    } catch (Throwable t) {
                        HookLog.e("H4 NtAudioEffectImpl.i error", t);
                    }
                }
            });

            // H5: h(String) — setAudioEffectParameters (block external scene/config overwrites + emergency ingress)
            hookByNameOrSig(cls, "h", new Class<?>[]{String.class}, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        sImpl = param.thisObject;
                        Context ctx = extractContext(param.thisObject);
                        ConfigBridge.ensureInitialized(ctx);
                        if (Boolean.TRUE.equals(sInternalCall.get())) {
                            return;
                        }
                        String arg = (param.args != null && param.args.length > 0 && param.args[0] instanceof String)
                                ? (String) param.args[0] : null;
                        if (arg == null) return;

                        // Optional direct ToneCraft ingress via AudioManager.setParameters
                        if (arg.startsWith("AudioEffect_set_param:TONECRAFT_JSON=")) {
                            String json = arg.substring("AudioEffect_set_param:TONECRAFT_JSON=".length());
                            ToneCraftConfig parsed = ToneCraftConfig.fromJsonString(json);
                            ConfigBridge.applyIncomingConfig(ctx, parsed, false);
                            param.setResult(null);
                            return;
                        }

                        ToneCraftConfig cfg = ConfigBridge.getConfig();
                        if (cfg.masterEnabled && cfg.overrideGuard && isSpeakerRoute(param.thisObject)) {
                            if (arg.startsWith("AudioEffect_set_config:")
                                    || arg.startsWith("AudioEffect_set_param:")) {
                                HookLog.i("[OverrideGuard] blocked external setAudioEffectParameters: " + arg);
                                param.setResult(null);
                            }
                        }
                    } catch (Throwable t) {
                        HookLog.e("H5 NtAudioEffectImpl.h error", t);
                    }
                }
            });

            HookLog.i("SystemAudioHook installed cleanly on " + CLS_NT_AUDIO_EFFECT);
        } catch (Throwable t) {
            HookLog.e("SystemAudioHook.install error (fail-safe passthrough)", t);
        }
    }

    private static void resolveMembers(Class<?> cls) {
        sMethodSetConfig = findMethodSafe(cls, "f", String.class);
        sMethodSetParam = findMethodSafe(cls, "g", int.class, float.class);
        sMethodSetEnable = findMethodSafe(cls, "i", boolean.class);
        sMethodUpdateVol = findMethodSafe(cls, "j", int.class);
        sFieldNormVol = findFieldSafe(cls, "f", float.class);
        sFieldAudioService = findFieldByNameSafe(cls, "d");
        sFieldContext = findFieldByNameSafe(cls, "b");
    }

    private static Handler rampHandler() {
        Handler h = sRampHandler;
        if (h == null) {
            synchronized (SystemAudioHook.class) {
                h = sRampHandler;
                if (h == null) {
                    HandlerThread ht = new HandlerThread("ToneCraft-Ramp");
                    ht.start();
                    h = new Handler(ht.getLooper());
                    sRampHandler = h;
                }
            }
        }
        return h;
    }

    private static void applyConfigNow(ToneCraftConfig cfg, boolean resetFactory) {
        applyConfigNow(cfg, resetFactory, false);
    }

    private static void applyConfigNow(ToneCraftConfig cfg, boolean resetFactory, boolean forceAll) {
        Object impl = sImpl;
        Context ctx = extractContext(impl);
        if (resetFactory) {
            sAacRampGen.incrementAndGet();
            sDpRampGen.incrementAndGet();
            sAppliedCfgName = null;
            sAppliedKey3 = Float.NaN;
            sAppliedKey5 = Float.NaN;
            sAppliedKey2 = Float.NaN;
            sAppliedKey1 = Float.NaN;
            sAppliedKey6 = null;
            sDpWasEnabled = false;
            for (int i = 0; i < sAppliedPostEq.length; i++) sAppliedPostEq[i] = 0f;
            sDpEngine.apply(cfg, false);
            if (impl != null) {
                sInternalCall.set(Boolean.TRUE);
                try {
                    if (sMethodSetConfig != null) sMethodSetConfig.invoke(impl, ToneCraftConfig.PRESET_MUSIC);
                    if (sMethodSetParam != null) {
                        sMethodSetParam.invoke(impl, 2, 0.0f);
                        sMethodSetParam.invoke(impl, 1, 0.0f);
                        sMethodSetParam.invoke(impl, 6, 1.0f);
                    }
                    if (sMethodSetEnable != null) sMethodSetEnable.invoke(impl, true);
                    int vol = sLastVolIndex >= 0 ? sLastVolIndex : queryCurrentMusicVol(impl);
                    if (vol >= 0 && sMethodUpdateVol != null) {
                        sMethodUpdateVol.invoke(impl, vol);
                    }
                } catch (Throwable t) {
                    HookLog.e("applyConfigNow(resetFactory) error", t);
                } finally {
                    sInternalCall.set(Boolean.FALSE);
                }
            }
            HookLog.report(ctx, "factory reset applied (stock MUSIC + vol-linked key5 + DP off)");
            return;
        }

        boolean spk = (impl == null) || (isSpeakerRoute(impl) && !isInCommunication(impl));
        boolean aacSent = false;
        if (impl != null && cfg.masterEnabled) {
            applyAacWithRamp(impl, cfg, forceAll);
            aacSent = true;
        }
        applyDpWithFade(cfg, spk, forceAll);
        HookLog.report(ctx, "applied " + cfg.summaryLine()
                + String.format(java.util.Locale.US, " | effIn=%.1fdB effLim=%.1fdB",
                cfg.effectiveInputGainDb(), cfg.effectiveLimiterThresholdDb())
                + " | aac=" + aacSent + " spk=" + spk + " DP=" + sDpEngine.getStatus());
    }

    /**
     * P0/P2: Hysteresis config selector to avoid repeated AAC_setConfig flips near 0.15/0.25/0.35.
     */
    private static String selectConfigWithHysteresis(float k3, String prevCfg) {
        if (ToneCraftConfig.PRESET_MUSIC.equals(prevCfg) && k3 < 0.165f) return ToneCraftConfig.PRESET_MUSIC;
        if (ToneCraftConfig.PRESET_MOVIE.equals(prevCfg) && k3 >= 0.135f && k3 < 0.265f) return ToneCraftConfig.PRESET_MOVIE;
        if (ToneCraftConfig.PRESET_GAME.equals(prevCfg) && k3 >= 0.235f && k3 < 0.365f) return ToneCraftConfig.PRESET_GAME;
        if (ToneCraftConfig.PRESET_SPEECH.equals(prevCfg) && k3 >= 0.335f) return ToneCraftConfig.PRESET_SPEECH;
        if (k3 < 0.15f) return ToneCraftConfig.PRESET_MUSIC;
        if (k3 < 0.25f) return ToneCraftConfig.PRESET_MOVIE;
        if (k3 < 0.35f) return ToneCraftConfig.PRESET_GAME;
        return ToneCraftConfig.PRESET_SPEECH;
    }

    /**
     * P0: 110 ms (5 steps x 22 ms) smooth ramp for key=3 and key=5 transitions,
     * sanitizing key=3 out of the 0.32-0.34 high-freq black hole and 0.24/0.26 step when key3SafeAvoid=true.
     */
    private static void applyAacWithRamp(final Object impl, final ToneCraftConfig cfg, boolean forceAll) {
        if (impl == null || cfg == null) return;
        final float targetK3 = ToneCraftConfig.sanitizeKey3(cfg.aacTonalKey3, cfg.key3SafeAvoid);
        final float targetK5 = cfg.aacBassKey5;
        final float prevK3 = sAppliedKey3;
        final float prevK5 = sAppliedKey5;

        final int gen = sAacRampGen.incrementAndGet();
        boolean needK3Ramp = !forceAll && !Float.isNaN(prevK3) && Math.abs(targetK3 - prevK3) > 0.015f;
        boolean needK5Ramp = !forceAll && !Float.isNaN(prevK5) && Math.abs(targetK5 - prevK5) > 0.08f;

        if (!needK3Ramp && !needK5Ramp) {
            applyAacStep(impl, cfg, targetK3, targetK5, forceAll);
            return;
        }

        // Apply non-ramped controls (key6/key2/key1) immediately, then interpolate key3/key5 over 110ms (5 x 22ms)
        final int steps = 5;
        final long stepDelayMs = 22L;
        final float startK3 = Float.isNaN(prevK3) ? targetK3 : prevK3;
        final float startK5 = Float.isNaN(prevK5) ? targetK5 : prevK5;
        Handler h = rampHandler();
        for (int s = 1; s <= steps; s++) {
            final int stepIdx = s;
            final float frac = (float) s / (float) steps;
            float interpK3 = startK3 + (targetK3 - startK3) * frac;
            // Never step through the 0.31-0.355 high-frequency black hole mid-ramp
            if (cfg.key3SafeAvoid && interpK3 > 0.306f && interpK3 < 0.355f) {
                interpK3 = (targetK3 >= 0.355f) ? 0.36f : 0.30f;
            }
            final float stepK3 = (s == steps) ? targetK3 : ToneCraftConfig.sanitizeKey3(interpK3, cfg.key3SafeAvoid);
            final float stepK5 = (s == steps) ? targetK5 : (startK5 + (targetK5 - startK5) * frac);
            h.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (sAacRampGen.get() != gen) return;
                    applyAacStep(impl, cfg, stepK3, stepK5, false);
                }
            }, (stepIdx - 1) * stepDelayMs);
        }
    }

    private static void applyAacInternal(Object impl, ToneCraftConfig cfg, boolean forceAll) {
        float targetK3 = ToneCraftConfig.sanitizeKey3(cfg.aacTonalKey3, cfg.key3SafeAvoid);
        applyAacStep(impl, cfg, targetK3, cfg.aacBassKey5, forceAll);
    }

    private static void applyAacStep(Object impl, ToneCraftConfig cfg, float targetK3, float targetK5, boolean forceAll) {
        if (impl == null || cfg == null) return;
        sInternalCall.set(Boolean.TRUE);
        try {
            setNormVolField(impl, targetK5);
            String targetCfg = selectConfigWithHysteresis(targetK3, sAppliedCfgName);
            boolean cfgChanged = forceAll || !targetCfg.equals(sAppliedCfgName);
            if (cfgChanged && sMethodSetConfig != null) {
                sMethodSetConfig.invoke(impl, targetCfg);
                sAppliedCfgName = targetCfg;
                // AAC_setConfig overwrites key=3 and key=5 internally, so re-assert immediately in same lock
                sAppliedKey3 = Float.NaN;
                sAppliedKey5 = Float.NaN;
            }
            if (sMethodSetParam != null) {
                boolean exactMatch = (ToneCraftConfig.PRESET_MUSIC.equals(targetCfg) && Math.abs(targetK3 - 0.10f) < 1e-4f)
                        || (ToneCraftConfig.PRESET_MOVIE.equals(targetCfg) && Math.abs(targetK3 - 0.20f) < 1e-4f)
                        || (ToneCraftConfig.PRESET_GAME.equals(targetCfg) && Math.abs(targetK3 - 0.30f) < 1e-4f)
                        || (ToneCraftConfig.PRESET_SPEECH.equals(targetCfg) && Math.abs(targetK3 - 0.40f) < 1e-4f);
                if ((!cfgChanged || !exactMatch)
                        && (forceAll || Float.isNaN(sAppliedKey3) || Math.abs(targetK3 - sAppliedKey3) > 1e-4f)) {
                    sMethodSetParam.invoke(impl, 3, targetK3);
                    sAppliedKey3 = targetK3;
                } else if (cfgChanged && exactMatch) {
                    sAppliedKey3 = targetK3;
                }
                if (forceAll || Float.isNaN(sAppliedKey5) || Math.abs(targetK5 - sAppliedKey5) > 1e-4f) {
                    sMethodSetParam.invoke(impl, 5, targetK5);
                    sAppliedKey5 = targetK5;
                }
                if (forceAll || Float.isNaN(sAppliedKey2) || Math.abs(cfg.aacStereoKey2 - sAppliedKey2) > 1e-4f) {
                    sMethodSetParam.invoke(impl, 2, cfg.aacStereoKey2);
                    sAppliedKey2 = cfg.aacStereoKey2;
                }
                if (forceAll || Float.isNaN(sAppliedKey1) || Math.abs(cfg.aacRotationKey1 - sAppliedKey1) > 1e-4f) {
                    sMethodSetParam.invoke(impl, 1, cfg.aacRotationKey1);
                    sAppliedKey1 = cfg.aacRotationKey1;
                }
                if (forceAll || sAppliedKey6 == null || sAppliedKey6 != cfg.aacEnableKey6) {
                    sMethodSetParam.invoke(impl, 6, cfg.aacEnableKey6 ? 1.0f : 0.0f);
                    if (sMethodSetEnable != null) {
                        sMethodSetEnable.invoke(impl, cfg.aacEnableKey6);
                    }
                    sAppliedKey6 = cfg.aacEnableKey6;
                }
            }
        } catch (Throwable t) {
            HookLog.e("applyAacStep error", t);
        } finally {
            sInternalCall.set(Boolean.FALSE);
        }
    }

    /**
     * P2: 120 ms (6 steps x 20 ms) PostEQ gain crossfade when toggling PostEQ or jumping > 1.5 dB,
     * eliminating the +5.26 dB / -2.22 dB biquad swap transient spike measured in EXP-4A.
     */
    private static void applyDpWithFade(final ToneCraftConfig cfg, final boolean spk, boolean forceAll) {
        final int gen = sDpRampGen.incrementAndGet();
        boolean shouldEnable = spk && cfg.masterEnabled && cfg.dpEnabled;
        if (!shouldEnable) {
            sDpWasEnabled = false;
            for (int i = 0; i < sAppliedPostEq.length; i++) sAppliedPostEq[i] = 0f;
            sDpEngine.apply(cfg, false);
            return;
        }
        final float[] targetGains = new float[ToneCraftConfig.POST_EQ_FREQS.length];
        for (int i = 0; i < targetGains.length; i++) {
            targetGains[i] = cfg.postEqEnabled ? cfg.postEqGains[i] : 0f;
        }
        final float[] startGains = new float[targetGains.length];
        float maxDelta = 0f;
        for (int i = 0; i < targetGains.length; i++) {
            startGains[i] = sDpWasEnabled ? sAppliedPostEq[i] : 0f;
            float d = Math.abs(targetGains[i] - startGains[i]);
            if (d > maxDelta) maxDelta = d;
        }
        if (forceAll || maxDelta <= 1.5f) {
            sDpEngine.apply(cfg, true, targetGains);
            System.arraycopy(targetGains, 0, sAppliedPostEq, 0, targetGains.length);
            sDpWasEnabled = true;
            return;
        }
        // Apply non-PostEQ DP stages immediately with startGains, then fade PostEQ over 120ms (6 x 20ms)
        sDpEngine.apply(cfg, true, startGains);
        sDpWasEnabled = true;
        final int steps = 6;
        final long stepMs = 20L;
        Handler h = rampHandler();
        for (int s = 1; s <= steps; s++) {
            final float frac = (float) s / (float) steps;
            final float[] frame = new float[targetGains.length];
            for (int i = 0; i < targetGains.length; i++) {
                frame[i] = startGains[i] + (targetGains[i] - startGains[i]) * frac;
            }
            h.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (sDpRampGen.get() != gen) return;
                    sDpEngine.updatePostEqGainsOnly(frame);
                    System.arraycopy(frame, 0, sAppliedPostEq, 0, frame.length);
                }
            }, s * stepMs);
        }
    }

    private static void setNormVolField(Object impl, float val) {
        if (impl == null || sFieldNormVol == null) return;
        try {
            sFieldNormVol.setFloat(impl, val);
        } catch (Throwable ignored) {
        }
    }

    private static final int NON_SPEAKER_HEADSET_MASK =
            0x4 | 0x8 | 0x80 | 0x100 | 0x200 | 0x4000 | 0x4000000 | 0x20000000;

    private static boolean isSpeakerRoute(Object impl) {
        if (impl == null || sFieldAudioService == null) return true;
        try {
            Object audioSvc = sFieldAudioService.get(impl);
            if (audioSvc == null) return true;
            Method getDev;
            try {
                getDev = audioSvc.getClass().getDeclaredMethod("getDeviceForStream", int.class);
            } catch (Throwable ignored) {
                getDev = audioSvc.getClass().getMethod("getDeviceForStream", int.class);
            }
            getDev.setAccessible(true);
            Object r = getDev.invoke(audioSvc, 3);
            if (r instanceof Integer) {
                int dev = (Integer) r;
                if (dev == 0 || (dev & DEVICE_OUT_SPEAKER) != 0) return true;
                return (dev & NON_SPEAKER_HEADSET_MASK) == 0;
            }
        } catch (Throwable ignored) {
        }
        return true;
    }

    private static boolean isInCommunication(Object impl) {
        if (impl == null || sFieldAudioService == null) return false;
        try {
            Object audioSvc = sFieldAudioService.get(impl);
            if (audioSvc == null) return false;
            Method m = audioSvc.getClass().getMethod("isInCommunication");
            Object r = m.invoke(audioSvc);
            return (r instanceof Boolean) && (Boolean) r;
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static int queryCurrentMusicVol(Object impl) {
        if (impl == null || sFieldAudioService == null) return -1;
        try {
            Object audioSvc = sFieldAudioService.get(impl);
            if (audioSvc == null) return -1;
            Method m = audioSvc.getClass().getMethod("getStreamVolume", int.class);
            Object r = m.invoke(audioSvc, 3);
            if (r instanceof Integer) {
                int v = (Integer) r;
                // Nothing stepless scale is 0..160 while getStreamVolume returns 0..16
                return v * 10;
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }

    private static Context extractContext(Object impl) {
        if (impl != null && sFieldContext != null) {
            try {
                Object c = sFieldContext.get(impl);
                if (c instanceof Context) return (Context) c;
            } catch (Throwable ignored) {
            }
        }
        return ConfigBridge.getSystemContext();
    }

    private static void hookByNameOrSig(Class<?> cls, String name, Class<?>[] params, XC_MethodHook cb) {
        Method target = findMethodSafe(cls, name, params);
        if (target != null) {
            XposedBridge.hookMethod(target, cb);
            HookLog.i("hooked " + cls.getSimpleName() + "." + target.getName() + "(" + params.length + " args)");
        } else {
            HookLog.i("method not found: " + cls.getSimpleName() + "." + name + " (skipping safely)");
        }
    }

    private static Method findMethodSafe(Class<?> cls, String name, Class<?>... params) {
        try {
            Method m = cls.getDeclaredMethod(name, params);
            m.setAccessible(true);
            return m;
        } catch (Throwable ignored) {
        }
        // Fallback: unique declared method matching exact parameter types
        Method match = null;
        for (Method m : cls.getDeclaredMethods()) {
            Class<?>[] pt = m.getParameterTypes();
            if (pt.length != params.length) continue;
            boolean ok = true;
            for (int i = 0; i < pt.length; i++) {
                if (!pt[i].equals(params[i])) {
                    ok = false;
                    break;
                }
            }
            if (ok) {
                if (match != null) return null; // ambiguous
                match = m;
            }
        }
        if (match != null) match.setAccessible(true);
        return match;
    }

    private static Field findFieldSafe(Class<?> cls, String name, Class<?> type) {
        try {
            Field f = cls.getDeclaredField(name);
            f.setAccessible(true);
            if (f.getType().equals(type)) return f;
        } catch (Throwable ignored) {
        }
        for (Field f : cls.getDeclaredFields()) {
            if (f.getType().equals(type)) {
                f.setAccessible(true);
                return f;
            }
        }
        return null;
    }

    private static Field findFieldByNameSafe(Class<?> cls, String name) {
        try {
            Field f = cls.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
