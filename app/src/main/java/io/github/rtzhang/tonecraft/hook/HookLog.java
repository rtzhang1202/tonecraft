package io.github.rtzhang.tonecraft.hook;

import android.content.Context;
import android.net.Uri;
import android.os.Binder;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;

import de.robv.android.xposed.XposedBridge;
import io.github.rtzhang.tonecraft.StatusProvider;

/** Fail-safe logger for system_server and com.nothing.audioeffect hooks. */
public final class HookLog {

    private static final String TAG = "ToneCraft";
    private static volatile Handler sAsync;

    private HookLog() {
    }

    public static void i(String msg) {
        try {
            Log.i(TAG, msg);
        } catch (Throwable ignored) {
        }
        try {
            XposedBridge.log("[" + TAG + "] " + msg);
        } catch (Throwable ignored) {
        }
    }

    public static void e(String msg, Throwable t) {
        try {
            Log.e(TAG, msg, t);
        } catch (Throwable ignored) {
        }
        try {
            XposedBridge.log("[" + TAG + "] ERROR " + msg + ": " + (t != null ? t.toString() : "null"));
        } catch (Throwable ignored) {
        }
    }

    private static Handler async() {
        Handler h = sAsync;
        if (h == null) {
            synchronized (HookLog.class) {
                h = sAsync;
                if (h == null) {
                    HandlerThread ht = new HandlerThread("ToneCraft-LogIPC");
                    ht.start();
                    h = new Handler(ht.getLooper());
                    sAsync = h;
                }
            }
        }
        return h;
    }

    public static void report(final Context ctx, final String msg) {
        i(msg);
        if (ctx == null) return;
        try {
            async().post(new Runnable() {
                @Override
                public void run() {
                    long token = Binder.clearCallingIdentity();
                    try {
                        ctx.getContentResolver().call(
                                Uri.parse("content://" + StatusProvider.AUTHORITY),
                                "log", msg, null);
                    } catch (Throwable ignored) {
                    } finally {
                        Binder.restoreCallingIdentity(token);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    public static void heartbeat(final Context ctx, final String info) {
        if (ctx == null) return;
        try {
            async().post(new Runnable() {
                @Override
                public void run() {
                    long token = Binder.clearCallingIdentity();
                    try {
                        ctx.getContentResolver().call(
                                Uri.parse("content://" + StatusProvider.AUTHORITY),
                                "heartbeat", info, null);
                    } catch (Throwable ignored) {
                    } finally {
                        Binder.restoreCallingIdentity(token);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }
}
