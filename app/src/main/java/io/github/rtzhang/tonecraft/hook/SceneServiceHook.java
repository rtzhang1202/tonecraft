package io.github.rtzhang.tonecraft.hook;

import android.content.Context;
import android.provider.Settings;

import java.lang.reflect.Field;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import io.github.rtzhang.tonecraft.config.ToneCraftConfig;

/**
 * com.nothing.audioeffect hook:
 * Blocks AudioEffectControlService.setMode(int), EffectOff(), and DetectSceneService$Task.handlesocket()
 * whenever Settings.Global["tonecraft_override_guard"] == 1.
 * When guard == 0 (factory default or module disabled), 100% transparent passthrough.
 */
public final class SceneServiceHook {

    private static final String CLS_CTRL = "com.nothing.audioeffect.AudioEffectControlService";
    private static final String CLS_DETECT_TASK = "com.nothing.audioeffect.DetectSceneService$Task";

    private SceneServiceHook() {
    }

    public static void install(ClassLoader cl) {
        try {
            Class<?> ctrlCls = XposedHelpers.findClassIfExists(CLS_CTRL, cl);
            if (ctrlCls != null) {
                XposedBridge.hookAllMethods(ctrlCls, "setMode", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        try {
                            Context ctx = (param.thisObject instanceof Context) ? (Context) param.thisObject : null;
                            if (isGuardEnabled(ctx)) {
                                Object mode = (param.args != null && param.args.length > 0) ? param.args[0] : "?";
                                HookLog.i("[SceneGuard] blocked AudioEffectControlService.setMode(" + mode + ")");
                                param.setResult(null);
                            }
                        } catch (Throwable t) {
                            HookLog.e("SceneGuard setMode error", t);
                        }
                    }
                });

                XposedBridge.hookAllMethods(ctrlCls, "EffectOff", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        try {
                            Context ctx = (param.thisObject instanceof Context) ? (Context) param.thisObject : null;
                            if (isGuardEnabled(ctx)) {
                                HookLog.i("[SceneGuard] blocked AudioEffectControlService.EffectOff()");
                                param.setResult(null);
                            }
                        } catch (Throwable t) {
                            HookLog.e("SceneGuard EffectOff error", t);
                        }
                    }
                });
                HookLog.i("SceneServiceHook installed on " + CLS_CTRL);
            } else {
                HookLog.i("SceneServiceHook: " + CLS_CTRL + " not found");
            }

            Class<?> taskCls = XposedHelpers.findClassIfExists(CLS_DETECT_TASK, cl);
            if (taskCls != null) {
                XposedBridge.hookAllMethods(taskCls, "handlesocket", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        try {
                            Context ctx = extractTaskContext(param.thisObject);
                            if (isGuardEnabled(ctx)) {
                                HookLog.i("[SceneGuard] skipped DetectSceneService$Task.handlesocket()");
                                param.setResult(null);
                            }
                        } catch (Throwable t) {
                            HookLog.e("SceneGuard handlesocket error", t);
                        }
                    }
                });
                HookLog.i("SceneServiceHook installed on " + CLS_DETECT_TASK);
            }
        } catch (Throwable t) {
            HookLog.e("SceneServiceHook.install error", t);
        }
    }

    private static boolean isGuardEnabled(Context ctx) {
        if (ctx == null) {
            ctx = ConfigBridge.resolveSystemContext();
        }
        if (ctx == null) return false;
        try {
            return Settings.Global.getInt(ctx.getContentResolver(), ToneCraftConfig.SETTINGS_GUARD_KEY, 0) == 1;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Context extractTaskContext(Object task) {
        if (task == null) return null;
        try {
            Field outer = task.getClass().getDeclaredField("this$0");
            outer.setAccessible(true);
            Object detectSvc = outer.get(task);
            if (detectSvc != null) {
                Field ctxF = detectSvc.getClass().getDeclaredField("mContext");
                ctxF.setAccessible(true);
                Object c = ctxF.get(detectSvc);
                if (c instanceof Context) return (Context) c;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
