# 调音台 ToneCraft (`io.github.rtzhang.tonecraft`)

> **Nothing Phone (3) 扬声器常驻双引擎调音 Xposed 模块 + Material 3 实时控制面板**
> **Persistent Dual-Engine Speaker Tuning Xposed Module & Material 3 Control Panel for Nothing Phone (3)**

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Target: Android 17 / NOS 5.0](https://img.shields.io/badge/Android-17%20%2F%20NOS%205.0-brightgreen.svg)](#installation--安装)
[![DevLog](https://img.shields.io/badge/DevLog-完整逆向与实测记录-orange.svg)](https://github.com/rtzhang1202/nothing-phone3-devlog/tree/main/tonecraft-%E6%89%AC%E5%A3%B0%E5%99%A8%E8%B0%83%E9%9F%B3)

---

## 核心特性 / Highlights

- **原生 Dirac/AAC 引擎解绑与实时控制（Effect ID 11）**
  - 解绑音量键覆写（`NtAudioEffectImpl.j()`）与后台场景自动改写（`com.nothing.audioeffect`），开放头牌 **低音能量（`key=5`）**（实测 100–200 Hz 释放 `+8 dB`）、**连续音色平衡（`key=3`）**、**AAC 全局开关（`key=6`）** 及保留参数（`key=1/2`，界面明示本机未接线）。
  - Unlock Nothing Phone (3)'s native Dirac PowerSound DSP (`Effect ID 11`) by intercepting volume-linked loudness overwrites and background scene-detection overrides.
- **Session 0 `DynamicsProcessing` 精密叠加引擎（Effect ID 19）**
  - 由 `system_server` 托管（App 划掉或重启后持续生效，连接耳机/通话自动旁路），完整开放 **输入预增益、5 段 PreEQ、3 段×9 参 MBC、10 段 PostEQ、5 参防破音 Limiter**。
  - System-hosted Session 0 AOSP `DynamicsProcessing` overlay (auto-bypassed on headset/call), exposing full PreEQ, 3-band MBC, 10-band PostEQ, and 5-parameter Limiter controls.
- **耦合防跳变与三级限压保护（P0–P3）**
  - `key=3` 智能安全吸附（自动避开实测 `-18..-27.5 dB` 的 `0.32–0.34` 高频黑洞与 `0.24/0.26` 阶跃，精确对齐 `{0.10, 0.20, 0.30, 0.40}` 单路 `PSLimiter` 净点）；
  - `110 ms` 参数斜坡插值下发 + `120 ms` DP PostEQ 淡化 + 低频自动限压余量补偿 + 三级限压链实时状态可视化 + 一键「耦合体检」。
- **预设系统（Schema v2）**
  - 内置实调 **「默认增强音效」**（`assets/default_enhanced.json`）、四档原厂场景与 **「出厂原声」**；支持自定义命名保存、横向芯片点选切换、长按删除与 `/data/system/tonecraft.json` 冷启动自动重放。
- **每参数带中文说明**：所有滑块与开关下方均附实测数据来源的含义、听感效果、安全建议与默认值。

---

## 界面与声学实测截图 / Screenshots

| 主控面板（低音头牌 + 预设行） | 三级限压链与自动余量补偿 | 一键「耦合体检」报告 | `key=3` 黑洞消除前后实测 |
|---|---|---|---|
| ![Main UI](screenshots/01_main_top.png) | ![Limiter Stack](screenshots/02_limiter_stack.png) | ![Coupling Audit](screenshots/03_coupling_audit_safe.png) | ![Before vs After](screenshots/04_key3_before_vs_after.png) |

---

## 安装 / Installation

### 环境要求 / Prerequisites
- **设备**：Nothing Phone (3)（A024 / Metroid），实测系统 Nothing OS 5.0（Android 17 / SDK 37）
- **权限**：**Magisk Root + LSPosed / Vector**（本模块需要 Hook `system_server` 与 `com.nothing.audioeffect`，无 Root/Xposed 环境下防覆写与冷启动重放不可用）

### 安装步骤 / Steps
1. 从 [GitHub Releases](https://github.com/rtzhang1202/tonecraft/releases) 或 [`release/ToneCraft.apk`](release/ToneCraft.apk) 下载安装包（校验 `SHA-256: 34fdc2cf60cae0a3522e9caa6a3ada95bd92ee2ff3aaa75267db6aaca5bf5967`）；
2. 安装 APK 并在 LSPosed / Vector 管理器中启用 **调音台 ToneCraft**；
3. 确认勾选作用域：**`系统框架 (android)`** 与 **`NothingAudioEffectService (com.nothing.audioeffect)`**；
4. **重启手机**，打开 ToneCraft，顶部状态药丸显示 **「Xposed 已激活 · 防覆写开启」** 即可实时调音。

### 从源码构建 / Build from Source
```bash
bash build.sh
```
构建脚本使用 Android SDK `aapt2` + `javac` + `d8` + `apksigner`（零 Gradle 依赖），产物输出至 `release/ToneCraft.apk`。详见 [`docs/DESIGN.md`](docs/DESIGN.md)。

---

## 风险与安全声明 / Risk Disclaimer

1. **Root 与 Xposed 风险**：本模块注入 `system_server` 音频服务（所有钩子均内置 `try/catch(Throwable)` fail-safe 兜底，经 3 次连续重启零崩溃验证）；系统大版本 OTA 后若 `nt-services.jar` 混淆签名变更，钩子会自动安全降级为原厂透传。
2. **扬声器硬件保护（强烈建议开启限幅器）**：
   - 请**保持「启用输出限幅保护（Limiter）」与「低频自动限压余量补偿」开启**；
   - 大音量（>80%）下不建议将 `key=5` 强锁 `-1.00` 同时叠加高增益低频 EQ，以免增加 TFA9874 扬声器振幅负担或引发严重限压泵动；
   - 任何时候点击顶部「恢复默认」可回到内置安全调音，或点选「出厂原声」完全退回原厂音频状态。
3. 本项目仅供学习交流与个人设备调音研究，使用前请充分理解 Root/Xposed 操作风险。

---

## 许可协议 / License

[MIT License](LICENSE) © 2026 rtzhang1202
