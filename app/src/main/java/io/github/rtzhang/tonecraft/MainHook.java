package io.github.rtzhang.tonecraft;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import io.github.rtzhang.tonecraft.hook.ConfigBridge;
import io.github.rtzhang.tonecraft.hook.HookLog;
import io.github.rtzhang.tonecraft.hook.SceneServiceHook;
import io.github.rtzhang.tonecraft.hook.SystemAudioHook;

/**
 * ToneCraft Xposed entry point (API 82).
 *
 * Scopes:
 *   - android (system_server)        -> SystemAudioHook + ConfigBridge + Session 0 DynamicsProcessing
 *   - com.nothing.audioeffect        -> SceneServiceHook (blocks DetectSceneService / AudioEffectControlService overwrites)
 */
public class MainHook implements IXposedHookLoadPackage {

    private static final String PKG_ANDROID = "android";
    private static final String PKG_AUDIO_EFFECT = "com.nothing.audioeffect";

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            if (lpparam == null || lpparam.packageName == null) return;
            if (PKG_ANDROID.equals(lpparam.packageName)) {
                HookLog.i("MainHook loaded in system_server (process=" + lpparam.processName + ")");
                ConfigBridge.ensureInitialized(ConfigBridge.resolveSystemContext());
                SystemAudioHook.install(lpparam.classLoader);
            } else if (PKG_AUDIO_EFFECT.equals(lpparam.packageName)) {
                HookLog.i("MainHook loaded in " + PKG_AUDIO_EFFECT);
                SceneServiceHook.install(lpparam.classLoader);
            }
        } catch (Throwable t) {
            HookLog.e("MainHook.handleLoadPackage error", t);
        }
    }
}
