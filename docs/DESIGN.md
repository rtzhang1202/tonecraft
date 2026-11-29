# 调音台 ToneCraft (`io.github.rtzhang.tonecraft`) 设计文档

## 1. 架构概览
- **双引擎串联（AudioFlinger Session 0，零改 `/vendor`、零刷 TFA 固件）**：
  1. **AAC / Dirac 原生引擎（Effect ID 11，UUID `ae737c63-f2c0-5457-909e-1e940c91b67b`）**：
     - Xposed 激活时由 `system_server` 内 `SystemAudioHook` 直接调用 `NtAudioEffectImpl.f()/g()/i()` 下发 `0x10012de0` / `0x10012de1`（规避 Android 17 App 沙箱对隐藏 `AudioEffect.setParameter` 反射的限制，避免 App 进程抢占 Effect ID 11 `Ctrl` 锁）；未激活时自动回退本地通道。
     - 全量暴露 `key=5`（低音能量，头牌）、`key=3`（音色平衡 `0.10..0.40` 连续）、`key=6`（AAC 开关）、`key=2`（立体声宽度，本机未接线）、`key=1`（声场旋转，本机未接线）。
  2. **AOSP `DynamicsProcessing`（Session 0 叠加，Effect ID 19）**：
     - 由 `system_server` 托管（App 被杀或重启后持续生效，耳机/通话路由自动旁路），全部暴露输入预增益、5 段 PreEQ、3 段×9 参 MBC、10 段 PostEQ、5 参 Limiter。

## 2. Xposed 防覆写作用域
- **`android`（`system_server`）**：Hook `NtAudioEffectImpl.b/j/d/i/h`（阻断音量联动覆写 `key=5`、阻断路由强开与外部场景改写、冷启动从 `/data/system/tonecraft.json` 自动重放）。
- **`com.nothing.audioeffect`**：Hook `AudioEffectControlService.setMode`/`EffectOff` 与 `DetectSceneService$Task.handlesocket`（读取 `Settings.Global["tonecraft_override_guard"]`，守护开启时阻断后台自动场景切换）。

## 3. 耦合治理与防跳变设计（P0–P3）
- **P0 `key=3` 黑洞/阶跃规避与斜坡下发**：`ToneCraftConfig.sanitizeKey3()` 默认绕开 `mobile.config` 的 `0.32–0.34` 高频黑洞（`-18..-27.5 dB`）与 `0.24/0.26` 阶跃，并将 `{0.10, 0.20, 0.30, 0.40}` 精确对齐至 IEEE 浮点净点（命中 `libMobileAPI_SHARED.so` `0xb5bac..0xb5d24` 的 `±1e-6` 清零其余 3 路 `PSLimiter` 分支）；`SystemAudioHook` 独立 `ToneCraft-Ramp` 线程执行 `110 ms`（5 步×22 ms）斜坡插值与磁滞 `AAC_setConfig` 切换。
- **P1 自动限压余量与三级限压可视化**：低频总负荷 `> 3.5 dB` 时自动计算有效输入预衰减与联动 Limiter 阈值（不改动用户存储原值），UI 实时呈现 ① Dirac PSLimiter / ② DP Limiter / ③ TFA9874 SmartPA 三级限压链状态。
- **P2 PowerEQ 收敛提示与 PostEQ 淡化**：拖动 `key=5/3` 展示 `1.8 s` 自适应收敛药丸；`DP PostEQ` 开关/大步进实施 `120 ms`（6 步×20 ms）增益交叉淡化，消除 biquad 切换瞬态尖峰。
- **P3 一键「耦合体检」**：扫描当前参数组合风险并支持一键安全优化。

## 4. 持久化与预设系统（Schema v2）
- 单文件原子持久化 `/data/system/tonecraft.json`（`.tmp -> fsync -> rename`，向后兼容 schema v1）+ App 缓存 + `Settings.Global` 实时同步。
- 内置 `assets/default_enhanced.json`（「默认增强音效」），冷启动尊重已有用户态不覆盖，支持用户自定义命名预设（`presets[]` 数组）与长按删除。
