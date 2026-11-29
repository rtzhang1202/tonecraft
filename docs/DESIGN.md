# 调音台 ToneCraft (`io.github.rtzhang.tonecraft`) 设计文档

## 架构概览
- **双引擎串联（Session 0，零改 `/vendor`）**：
  1. **AAC / Dirac 原生引擎**（Effect ID 11，UUID `ae737c63-f2c0-5457-909e-1e940c91b67b`）：优先通过 Session 0 直连 `AudioEffect(EFFECT_TYPE_NULL, UUID_AAC, 0, 0)` 下发 `0x10012de0` / `0x10012de1`，备选 `AudioManager.setParameters`；全部暴露 `key=5`（低音能量，头牌）、`key=3`（音色平衡 `0.10..0.40` 连续）、`key=6`（AAC 开关）、`key=2`（立体声宽度，标注本机无效）、`key=1`（声场旋转，标注本机无效）。
  2. **AOSP `DynamicsProcessing`**（Session 0 叠加）：由 `system_server` 托管（App 被杀或重启后持续生效，耳机/通话自动旁路），全部暴露输入增益、5 段 PreEQ、3 段×9 参 MBC、10 段 PostEQ、5 参 Limiter。
- **Xposed 防覆写作用域**：
  - `android`（`system_server`）：Hook `NtAudioEffectImpl.b/j/d/i/h`（防音量联动覆写 `key=5`、防路由强开、冷启动从 `/data/system/tonecraft.json` 自动恢复）。
  - `com.nothing.audioeffect`：Hook `AudioEffectControlService.setMode`/`EffectOff` 与 `DetectSceneService$Task.handlesocket`（读取 `Settings.Global["tonecraft_override_guard"]`，守护开启时阻断后台自动场景切换）。
- **持久化**：`/data/system/tonecraft.json`（原子写入 `.tmp -> fsync -> rename`）+ App `filesDir/tonecraft.json` + `Settings.Global` 实时同步。
