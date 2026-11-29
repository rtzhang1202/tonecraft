package io.github.rtzhang.tonecraft.hook;

import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.provider.Settings;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.rtzhang.tonecraft.config.ToneCraftConfig;

/**
 * Configuration & persistence bridge inside system_server (UID 1000):
 * - Loads /data/system/tonecraft.json on cold start.
 * - Registers BroadcastReceiver for io.github.rtzhang.tonecraft.CONFIG_UPDATE.
 * - Atomically persists /data/system/tonecraft.json (debounced 200ms on background IO thread).
 * - Publishes guard flag, active JSON, and live status to Settings.Global so
 *   both com.nothing.audioeffect and ToneCraft UI can read without SELinux hurdles.
 */
public final class ConfigBridge {

    public interface OnConfigUpdated {
        void onConfigUpdated(ToneCraftConfig cfg, boolean resetFactory);
    }

    private static final int RECEIVER_EXPORTED_FLAG = 0x2;

    private static volatile ToneCraftConfig sConfig = ToneCraftConfig.createDefaultEnhanced();
    private static volatile Context sSystemContext;
    private static volatile OnConfigUpdated sListener;
    private static final AtomicBoolean sLoaded = new AtomicBoolean(false);
    private static final AtomicBoolean sReceiverRegistered = new AtomicBoolean(false);
    private static volatile Handler sIoHandler;
    private static Runnable sPendingWrite;

    private ConfigBridge() {
    }

    public static void setListener(OnConfigUpdated listener) {
        sListener = listener;
    }

    public static ToneCraftConfig getConfig() {
        if (!sLoaded.get()) {
            loadFromDiskOnce();
        }
        return sConfig;
    }

    public static Context getSystemContext() {
        Context ctx = sSystemContext;
        if (ctx != null) return ctx;
        ctx = resolveSystemContext();
        if (ctx != null) sSystemContext = ctx;
        return ctx;
    }

    public static void ensureInitialized(Context ctx) {
        try {
            if (ctx != null && sSystemContext == null) {
                sSystemContext = ctx;
            }
            Context useCtx = sSystemContext != null ? sSystemContext : resolveSystemContext();
            if (useCtx != null) {
                sSystemContext = useCtx;
            }
            loadFromDiskOnce();
            if (useCtx != null && !sReceiverRegistered.get()) {
                tryRegisterReceiver(useCtx);
            }
            if (useCtx != null) {
                publishSettingsGlobal(useCtx, sConfig, "已激活 (system_server)");
            }
        } catch (Throwable t) {
            HookLog.e("ConfigBridge.ensureInitialized error", t);
        }
    }

    private static Handler ioHandler() {
        Handler h = sIoHandler;
        if (h == null) {
            synchronized (ConfigBridge.class) {
                h = sIoHandler;
                if (h == null) {
                    HandlerThread ht = new HandlerThread("ToneCraft-ConfigIO");
                    ht.start();
                    h = new Handler(ht.getLooper());
                    sIoHandler = h;
                }
            }
        }
        return h;
    }

    private static void loadFromDiskOnce() {
        if (!sLoaded.compareAndSet(false, true)) return;
        try {
            File f = new File(ToneCraftConfig.SYSTEM_CONFIG_PATH);
            if (!f.exists() || !f.isFile() || f.length() <= 0) {
                sConfig = ToneCraftConfig.createDefaultEnhanced();
                HookLog.i("cold start: " + ToneCraftConfig.SYSTEM_CONFIG_PATH + " not found, using default enhanced preset -> " + sConfig.summaryLine());
                return;
            }
            String json = readFileUtf8(f);
            ToneCraftConfig parsed = ToneCraftConfig.fromJsonString(json);
            sConfig = parsed;
            HookLog.i("cold start: loaded " + ToneCraftConfig.SYSTEM_CONFIG_PATH + " -> " + parsed.summaryLine());
        } catch (Throwable t) {
            HookLog.e("cold start load failed, falling back to default enhanced preset", t);
            sConfig = ToneCraftConfig.createDefaultEnhanced();
        }
    }

    public static void applyIncomingConfig(final Context ctx, final ToneCraftConfig parsed, final boolean resetFactory) {
        if (parsed == null) return;
        parsed.clampAll();
        sConfig = parsed;
        OnConfigUpdated l = sListener;
        if (l != null) {
            try {
                l.onConfigUpdated(parsed, resetFactory);
            } catch (Throwable t) {
                HookLog.e("onConfigUpdated listener error", t);
            }
        }
        schedulePersistAndPublish(ctx, parsed, resetFactory ? "已恢复出厂默认" : "已激活 · 实时同步");
    }

    private static synchronized void tryRegisterReceiver(final Context ctx) {
        if (sReceiverRegistered.get()) return;
        try {
            IntentFilter filter = new IntentFilter(ToneCraftConfig.ACTION_CONFIG_UPDATE);
            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    try {
                        if (intent == null || !ToneCraftConfig.ACTION_CONFIG_UPDATE.equals(intent.getAction())) {
                            return;
                        }
                        boolean reset = intent.getBooleanExtra(ToneCraftConfig.EXTRA_RESET_FACTORY, false);
                        String json = intent.getStringExtra(ToneCraftConfig.EXTRA_CONFIG_JSON);
                        ToneCraftConfig parsed;
                        if (reset) {
                            parsed = ToneCraftConfig.createFactoryDefault();
                            // Preserve user-saved named presets across factory sound reset
                            if (json != null && json.trim().startsWith("{")) {
                                ToneCraftConfig incoming = ToneCraftConfig.fromJsonString(json);
                                parsed.copyPresetsFrom(incoming);
                            } else if (sConfig != null) {
                                parsed.copyPresetsFrom(sConfig);
                            }
                        } else {
                            parsed = ToneCraftConfig.fromJsonString(json);
                        }
                        applyIncomingConfig(context, parsed, reset);
                    } catch (Throwable t) {
                        HookLog.e("CONFIG_UPDATE onReceive error", t);
                    }
                }
            };
            if (Build.VERSION.SDK_INT >= 33) {
                Method m = Context.class.getMethod("registerReceiver",
                        BroadcastReceiver.class, IntentFilter.class, int.class);
                m.invoke(ctx, receiver, filter, RECEIVER_EXPORTED_FLAG);
            } else {
                ctx.registerReceiver(receiver, filter);
            }
            sReceiverRegistered.set(true);
            HookLog.report(ctx, "ConfigBridge ready: " + ToneCraftConfig.ACTION_CONFIG_UPDATE);
            HookLog.heartbeat(ctx, "active (" + sConfig.summaryLine() + ")");
        } catch (Throwable t) {
            HookLog.i("ConfigBridge receiver deferred (AMS not ready): " + t.getClass().getSimpleName());
        }
    }

    public static void schedulePersistAndPublish(final Context ctx, final ToneCraftConfig cfg, final String status) {
        final String pretty = cfg.toJsonString(2);
        final String compact = cfg.toJsonString(0);
        // Immediate guard flag publish so SceneServiceHook sees it right away
        publishGuardFlagImmediate(ctx, cfg.masterEnabled && cfg.overrideGuard);
        Handler h = ioHandler();
        synchronized (ConfigBridge.class) {
            if (sPendingWrite != null) {
                h.removeCallbacks(sPendingWrite);
            }
            sPendingWrite = new Runnable() {
                @Override
                public void run() {
                    atomicWrite(new File(ToneCraftConfig.SYSTEM_CONFIG_PATH), pretty);
                    publishSettingsGlobal(ctx, cfg, status, compact);
                    HookLog.heartbeat(ctx, status + " | " + cfg.summaryLine());
                }
            };
            h.postDelayed(sPendingWrite, 180L);
        }
    }

    private static void publishGuardFlagImmediate(Context ctx, boolean guardOn) {
        Context c = ctx != null ? ctx : sSystemContext;
        if (c == null) return;
        long token = Binder.clearCallingIdentity();
        try {
            Settings.Global.putInt(c.getContentResolver(), ToneCraftConfig.SETTINGS_GUARD_KEY, guardOn ? 1 : 0);
        } catch (Throwable ignored) {
        } finally {
            Binder.restoreCallingIdentity(token);
        }
    }

    public static void publishSettingsGlobal(Context ctx, ToneCraftConfig cfg, String status) {
        publishSettingsGlobal(ctx, cfg, status, cfg.toJsonString(0));
    }

    private static void publishSettingsGlobal(Context ctx, ToneCraftConfig cfg, String status, String compactJson) {
        Context c = ctx != null ? ctx : sSystemContext;
        if (c == null) return;
        long token = Binder.clearCallingIdentity();
        try {
            ContentResolver cr = c.getContentResolver();
            Settings.Global.putInt(cr, ToneCraftConfig.SETTINGS_GUARD_KEY,
                    (cfg.masterEnabled && cfg.overrideGuard) ? 1 : 0);
            Settings.Global.putString(cr, ToneCraftConfig.SETTINGS_STATE_KEY, compactJson);
            Settings.Global.putString(cr, ToneCraftConfig.SETTINGS_STATUS_KEY, status);
        } catch (Throwable t) {
            HookLog.e("publishSettingsGlobal failed", t);
        } finally {
            Binder.restoreCallingIdentity(token);
        }
    }

    private static synchronized void atomicWrite(File target, String json) {
        File tmp = new File(target.getPath() + ".tmp");
        try {
            File parent = target.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            try (FileOutputStream fos = new FileOutputStream(tmp, false)) {
                fos.write(json.getBytes(StandardCharsets.UTF_8));
                fos.flush();
                try {
                    fos.getFD().sync();
                } catch (Throwable ignored) {
                }
            }
            if (!tmp.renameTo(target)) {
                try (FileOutputStream fos = new FileOutputStream(target, false)) {
                    fos.write(json.getBytes(StandardCharsets.UTF_8));
                    fos.flush();
                }
                tmp.delete();
            }
            // Make readable by system/shell diagnostics while owned by system (1000)
            target.setReadable(true, false);
            HookLog.i("persisted " + target.getPath() + " (" + json.length() + " bytes)");
        } catch (Throwable t) {
            HookLog.e("atomicWrite failed: " + target.getPath(), t);
            try {
                if (tmp.exists()) tmp.delete();
            } catch (Throwable ignored) {
            }
        }
    }

    private static String readFileUtf8(File f) throws Exception {
        try (FileInputStream fis = new FileInputStream(f);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    public static Context resolveSystemContext() {
        try {
            Class<?> atCls = Class.forName("android.app.ActivityThread");
            Method currentAt = atCls.getDeclaredMethod("currentActivityThread");
            currentAt.setAccessible(true);
            Object at = currentAt.invoke(null);
            if (at != null) {
                Method getSysCtx = atCls.getDeclaredMethod("getSystemContext");
                getSysCtx.setAccessible(true);
                Object ctx = getSysCtx.invoke(at);
                if (ctx instanceof Context) return (Context) ctx;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
