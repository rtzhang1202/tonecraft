package io.github.rtzhang.tonecraft;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import io.github.rtzhang.tonecraft.audio.AacDirectEngine;
import io.github.rtzhang.tonecraft.audio.DynamicsEngine;
import io.github.rtzhang.tonecraft.config.ToneCraftConfig;
import io.github.rtzhang.tonecraft.ui.ParamRowBuilder;
import io.github.rtzhang.tonecraft.ui.UiTheme;

/**
 * 调音台 ToneCraft — Material 3 控制面板
 *
 * 布局层次：
 *   1. 顶部标题栏：应用名 + 引擎激活状态药丸 + 一键「恢复默认」药丸钮
 *   2. 头牌低音卡片（Hero Card）：key=5 低音能量大滑块 + 4 场景预设芯片（音乐/影院/游戏/语音）
 *   3. AAC / Dirac 原生引擎卡片：key=6 总开关 + 防系统覆写保护 + key=3 音色平衡 + key=2 立体声宽度 + key=1 声场旋转
 *   4. 动态处理引擎卡片（Session 0 DynamicsProcessing）：总开关 + 输入增益 + PostEQ(10段) + PreEQ(5段) + MBC(3段x9参)
 *   5. 扬声器防破音限幅器卡片（Limiter）：总开关 + 全部 5 项限幅参数
 *   6. 底部状态与诊断卡片：下发通路、持久化路径、实时日志 BottomSheet
 */
public class MainActivity extends Activity {

    private static final String[] PRE_EQ_DESCS = {
            "80 Hz 超低频预调：影响进入压缩器前的极低频能量（默认 0.0 dB）。",
            "250 Hz 低频预调：调节进入动态处理前的鼓点厚度（默认 0.0 dB）。",
            "1 kHz 中频预调：微调进入压缩前的人声主体比重（默认 0.0 dB）。",
            "4 kHz 临场预调：控制齿音与扬声器原厂谐振区能量（默认 0.0 dB）。",
            "12 kHz 高频预调：调节极高频明亮度的前置输入（默认 0.0 dB）。"
    };

    private static final String[] POST_EQ_DESCS = {
            "60 Hz 次低音下潜：增强低频氛围感，微扬声器受物理限制建议 ≤ +6 dB（默认 0.0 dB）。",
            "110 Hz 低音核心：Nothing 扬声器低频有效响应起点，提升最易感知浑厚感（默认 0.0 dB）。",
            "200 Hz 鼓点力度：增强底鼓冲击与温暖度，过高易发闷（默认 0.0 dB）。",
            "350 Hz 中低厚度：增强乐器与男声厚度，过高易产生箱声（默认 0.0 dB）。",
            "650 Hz 中频基底：影响人声饱满度与整体结像（默认 0.0 dB）。",
            "1.2 kHz 人声主体：提升人声贴耳感与对白清晰度（默认 0.0 dB）。",
            "2.4 kHz 清晰明亮度：增强咬字与乐器线条，过高易刺耳（默认 0.0 dB）。",
            "4.2 kHz 临场/原厂谐振点：实测裸喇叭谐振峰所在区，适度衰减可去尖刺（默认 0.0 dB）。",
            "8 kHz 高频泛音：提升镲片与空间通透感（默认 0.0 dB）。",
            "14 kHz 空气感：提升极高频细腻度与延展（默认 0.0 dB）。"
    };

    private ToneCraftConfig mCfg;
    private final AacDirectEngine mAacDirect = new AacDirectEngine();
    private final DynamicsEngine mLocalDp = new DynamicsEngine();
    private boolean mHookActive;

    // UI references for live sync
    private final Handler mUiHandler = new Handler(Looper.getMainLooper());
    private Runnable mAdaptiveResetTask;
    private TextView mStatusPill;
    private TextView mAdaptivePill;
    private TextView mLimiterStackText;
    private TextView mDiagText;
    private ParamRowBuilder.SliderRow mBassKey5Row;
    private ParamRowBuilder.SliderRow mTonalKey3Row;
    private ParamRowBuilder.SliderRow mStereoKey2Row;
    private ParamRowBuilder.SliderRow mRotKey1Row;
    private ParamRowBuilder.SwitchRow mKey6Switch;
    private ParamRowBuilder.SwitchRow mGuardSwitch;
    private ParamRowBuilder.SwitchRow mKey3SafeSwitch;
    private ParamRowBuilder.SwitchRow mAutoHeadroomSwitch;

    private HorizontalScrollView mPresetScroll;
    private LinearLayout mPresetChipRow;

    private ParamRowBuilder.SwitchRow mDpSwitch;
    private ParamRowBuilder.SliderRow mInputGainRow;
    private ParamRowBuilder.SwitchRow mPostEqSwitch;
    private ParamRowBuilder.SliderRow[] mPostEqRows;
    private ParamRowBuilder.SwitchRow mPreEqSwitch;
    private ParamRowBuilder.SliderRow[] mPreEqRows;

    private ParamRowBuilder.SwitchRow mMbcSwitch;
    private int mSelectedMbcBand = 0;
    private TextView[] mMbcBandChips = new TextView[3];
    private ParamRowBuilder.SwitchRow mMbcBandEnableSwitch;
    private ParamRowBuilder.SliderRow mMbcThreshRow;
    private ParamRowBuilder.SliderRow mMbcRatioRow;
    private ParamRowBuilder.SliderRow mMbcAttackRow;
    private ParamRowBuilder.SliderRow mMbcReleaseRow;
    private ParamRowBuilder.SliderRow mMbcPreGainRow;
    private ParamRowBuilder.SliderRow mMbcPostGainRow;
    private ParamRowBuilder.SliderRow mMbcKneeRow;
    private ParamRowBuilder.SliderRow mMbcGateRow;
    private ParamRowBuilder.SliderRow mMbcExpRow;

    private ParamRowBuilder.SwitchRow mLimSwitch;
    private ParamRowBuilder.SliderRow mLimThreshRow;
    private ParamRowBuilder.SliderRow mLimRatioRow;
    private ParamRowBuilder.SliderRow mLimAttackRow;
    private ParamRowBuilder.SliderRow mLimReleaseRow;
    private ParamRowBuilder.SliderRow mLimPostGainRow;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        mCfg = loadInitialConfig();
        mHookActive = isSystemHookActive();
        if (!mHookActive) {
            mAacDirect.ensureDirectConnected();
        } else {
            mAacDirect.release();
        }

        buildUi();
        setupEdgeToEdge();
        syncUiFromConfig();
        refreshStatusViews();
    }

    @Override
    protected void onResume() {
        super.onResume();
        mHookActive = isSystemHookActive();
        // Refresh from live system_server state if available
        ToneCraftConfig live = readLiveSystemConfig();
        if (live != null) {
            mCfg = live;
            syncUiFromConfig();
        }
        refreshStatusViews();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mUiHandler.removeCallbacksAndMessages(null);
        mAacDirect.release();
        mLocalDp.release();
    }

    private void setupEdgeToEdge() {
        try {
            Window w = getWindow();
            if (w != null) {
                w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
                w.setStatusBarColor(Color.TRANSPARENT);
                w.setNavigationBarColor(Color.TRANSPARENT);
                if (Build.VERSION.SDK_INT >= 30) {
                    w.setDecorFitsSystemWindows(false);
                    WindowInsetsController ctrl = w.getInsetsController();
                    if (ctrl != null) {
                        UiTheme.Palette p = UiTheme.colors(this);
                        int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                        ctrl.setSystemBarsAppearance(p.isDark ? 0 : mask, mask);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    // -------------------------------------------------------------- UI Layout

    private void buildUi() {
        UiTheme.Palette p = UiTheme.colors(this);

        // Root frame: top status-bar solid scrim prevents scrolled cards from colliding with system clock/icons
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(p.surface);

        final View statusSpacer = new View(this);
        statusSpacer.setBackgroundColor(p.surface);
        statusSpacer.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiTheme.dp(this, 36)));
        outer.addView(statusSpacer);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(p.surface);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        final int padH = UiTheme.dp(this, 16);
        final int padBotBase = UiTheme.dp(this, 28);
        root.setPadding(padH, UiTheme.dp(this, 6), padH, padBotBase);

        outer.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int top = insets.getSystemWindowInsetTop();
                int bot = insets.getSystemWindowInsetBottom();
                ViewGroup.LayoutParams slp = statusSpacer.getLayoutParams();
                slp.height = Math.max(top, UiTheme.dp(MainActivity.this, 24));
                statusSpacer.setLayoutParams(slp);
                root.setPadding(padH, UiTheme.dp(MainActivity.this, 6),
                        padH, Math.max(padBotBase, bot + UiTheme.dp(MainActivity.this, 16)));
                return insets;
            }
        });

        // 1. Top Header Bar
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleCol.addView(UiTheme.makeText(this, "调音台 ToneCraft", 22, true, p.onSurface));

        mStatusPill = UiTheme.makePillBadge(this, "检测中…", true);
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        spLp.topMargin = UiTheme.dp(this, 4);
        titleCol.addView(mStatusPill, spLp);
        topBar.addView(titleCol);

        TextView resetBtn = UiTheme.makeButton(this, "恢复默认", UiTheme.ButtonStyle.TONAL,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        performRestoreDefaultEnhanced();
                    }
                });
        topBar.addView(resetBtn);
        root.addView(topBar);

        // 2. HERO CARD — 低音能量头牌 + 耦合体检 + 预设方案
        LinearLayout heroCard = UiTheme.makeCard(this, true);
        LinearLayout heroHeader = new LinearLayout(this);
        heroHeader.setOrientation(LinearLayout.HORIZONTAL);
        heroHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView heroEyebrow = UiTheme.makeText(this, "核心低音控制 · AAC key=5", 12, true, p.primary);
        heroEyebrow.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        heroHeader.addView(heroEyebrow);
        TextView auditBtn = UiTheme.makeActionChip(this, "耦合体检", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showCouplingAuditDialog();
            }
        });
        auditBtn.setMinHeight(UiTheme.dp(this, 32));
        auditBtn.setPadding(UiTheme.dp(this, 12), UiTheme.dp(this, 5), UiTheme.dp(this, 12), UiTheme.dp(this, 5));
        auditBtn.setTextSize(12);
        heroHeader.addView(auditBtn);
        heroCard.addView(heroHeader);

        mBassKey5Row = ParamRowBuilder.makeSliderRow(
                this,
                "低音能量（与音色/DP低频联动）",
                "释放低频 -1.00",
                "滚降收敛 +1.00",
                "-1.00 释放原生低频（+8 dB@100–200 Hz），日常建议 -0.55~-0.70（避免 -1.00 叠加 key=3 塌陷）；已启用 110 ms 斜坡下发，PowerEQ 需 1–2 秒自适应收敛。",
                -1.0f, 1.0f, 0.05f, -0.60f, true,
                new ParamRowBuilder.ValueFormatter() {
                    @Override
                    public String format(float v) {
                        return String.format(Locale.US, "%+.2f", v);
                    }
                },
                new UiTheme.OnSliderChangeListener() {
                    @Override
                    public void onValueChanged(float value, boolean fromUser, boolean finished) {
                        if (!fromUser) return;
                        mCfg.masterEnabled = true;
                        mCfg.overrideGuard = true;
                        mCfg.aacBassKey5 = value;
                        mCfg.activePreset = ToneCraftConfig.PRESET_CUSTOM;
                        mGuardSwitch.setCheckedSilently(true);
                        updatePresetChips();
                        triggerPowerEqAdaptiveHint();
                        dispatchSingleAacParam(5, value, finished);
                    }
                });
        heroCard.addView(mBassKey5Row.root);

        mAdaptivePill = UiTheme.makePillBadge(this, "PowerEQ 已稳态 · 110 ms 斜坡平滑保护", false);
        LinearLayout.LayoutParams apLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        apLp.topMargin = UiTheme.dp(this, 6);
        heroCard.addView(mAdaptivePill, apLp);

        // Scrollable Preset Chip Row (默认增强音效 / 用户自定义预设 / 音乐·影院·游戏·语音 / 出厂原声 / ＋保存)
        TextView presetTitle = UiTheme.makeText(this, "预设方案（左右滑动 · 长按自定义预设可删除）",
                12, true, p.onSurfaceVariant);
        LinearLayout.LayoutParams ptLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ptLp.topMargin = UiTheme.dp(this, 12);
        ptLp.bottomMargin = UiTheme.dp(this, 6);
        heroCard.addView(presetTitle, ptLp);

        mPresetScroll = new HorizontalScrollView(this);
        mPresetScroll.setHorizontalScrollBarEnabled(false);
        mPresetScroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        mPresetChipRow = new LinearLayout(this);
        mPresetChipRow.setOrientation(LinearLayout.HORIZONTAL);
        mPresetChipRow.setGravity(Gravity.CENTER_VERTICAL);
        mPresetScroll.addView(mPresetChipRow, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        heroCard.addView(mPresetScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(heroCard);

        // 3. AAC / Dirac 原生引擎卡片
        LinearLayout aacCard = UiTheme.makeCard(this, false);
        aacCard.addView(UiTheme.makeText(this, "AAC / Dirac 原生引擎", 16, true, p.onSurface));

        mKey6Switch = ParamRowBuilder.makeSwitchRow(
                this,
                "AAC 全局引擎开关（key=6）",
                "开启/旁路 Nothing 原厂 Dirac PowerSound 扬声器调音链；关闭后退回裸喇叭频响（-3.5 dB 响度，4 kHz 谐振峰裸露），默认开启。",
                true,
                new ParamRowBuilder.OnSwitchToggle() {
                    @Override
                    public void onToggle(boolean checked) {
                        mCfg.masterEnabled = true;
                        mCfg.overrideGuard = true;
                        mCfg.aacEnableKey6 = checked;
                        mGuardSwitch.setCheckedSilently(true);
                        dispatchSingleAacParam(6, checked ? 1.0f : 0.0f, true);
                    }
                });
        aacCard.addView(mKey6Switch.root);

        mGuardSwitch = ParamRowBuilder.makeSwitchRow(
                this,
                "防系统覆写保护（Xposed 拦截）",
                "拦截音量键覆写 key=5 与后台场景服务自动改写 key=3/key=6；关闭则放行原厂自动切换。",
                false,
                new ParamRowBuilder.OnSwitchToggle() {
                    @Override
                    public void onToggle(boolean checked) {
                        mCfg.overrideGuard = checked;
                        if (checked) mCfg.masterEnabled = true;
                        dispatchFullConfig(true);
                    }
                });
        aacCard.addView(mGuardSwitch.root);
        aacCard.addView(UiTheme.makeDivider(this));

        mTonalKey3Row = ParamRowBuilder.makeSliderRow(
                this,
                "音色平衡（key=3 · 自动避开高频黑洞）",
                "安全净点 0.10 / 0.20",
                "0.30 游戏 · 0.40 语音",
                "0.10/0.20/0.30/0.40 为单路 PSLimiter 净点（0.29 属安全区）；开启安全吸附后自动绕开 0.32–0.34（-20 dB 高频黑洞）与 0.24/0.26 阶跃，斜坡平滑下发。",
                0.10f, 0.40f, 0.01f, 0.29f, false,
                new ParamRowBuilder.ValueFormatter() {
                    @Override
                    public String format(float v) {
                        return String.format(Locale.US, "%.2f", v);
                    }
                },
                new UiTheme.OnSliderChangeListener() {
                    @Override
                    public void onValueChanged(float value, boolean fromUser, boolean finished) {
                        if (!fromUser) return;
                        float eff = ToneCraftConfig.sanitizeKey3(value, mCfg.key3SafeAvoid);
                        if (Math.abs(eff - value) > 0.002f) {
                            mTonalKey3Row.setValueSilently(eff);
                        }
                        mCfg.masterEnabled = true;
                        mCfg.overrideGuard = true;
                        mCfg.aacTonalKey3 = eff;
                        mCfg.activePreset = ToneCraftConfig.PRESET_CUSTOM;
                        mGuardSwitch.setCheckedSilently(true);
                        updatePresetChips();
                        triggerPowerEqAdaptiveHint();
                        dispatchSingleAacParam(3, eff, finished);
                    }
                });
        aacCard.addView(mTonalKey3Row.root);

        mKey3SafeSwitch = ParamRowBuilder.makeSwitchRow(
                this,
                "音色安全吸附（避开黑洞与阶跃）",
                "自动绕开 0.32–0.34 高频黑洞与 0.24/0.26 阶跃，并将四档原厂净点精确对齐至 1e-6 以清零冗余 PSLimiter（默认开启）。",
                true,
                new ParamRowBuilder.OnSwitchToggle() {
                    @Override
                    public void onToggle(boolean checked) {
                        mCfg.key3SafeAvoid = checked;
                        if (checked) {
                            mCfg.aacTonalKey3 = ToneCraftConfig.sanitizeKey3(mCfg.aacTonalKey3, true);
                            mTonalKey3Row.setValueSilently(mCfg.aacTonalKey3);
                        }
                        dispatchFullConfig(true);
                    }
                });
        aacCard.addView(mKey3SafeSwitch.root);

        mStereoKey2Row = ParamRowBuilder.makeSliderRow(
                this,
                "立体声宽度（key=2 · 本机无效）",
                "窄声场 -1.00",
                "宽声场 +1.00",
                "Dirac 保留参数，指令可正常下发（rc=0），但本机扬声器加密配置未接线（实测频响变化 < 0.2 dB，本机无效），默认 0.00。",
                -1.0f, 1.0f, 0.05f, 0.0f, false,
                new ParamRowBuilder.ValueFormatter() {
                    @Override
                    public String format(float v) {
                        return String.format(Locale.US, "%+.2f", v);
                    }
                },
                new UiTheme.OnSliderChangeListener() {
                    @Override
                    public void onValueChanged(float value, boolean fromUser, boolean finished) {
                        if (!fromUser) return;
                        mCfg.masterEnabled = true;
                        mCfg.aacStereoKey2 = value;
                        dispatchSingleAacParam(2, value, finished);
                    }
                });
        aacCard.addView(mStereoKey2Row.root);

        mRotKey1Row = ParamRowBuilder.makeSliderRow(
                this,
                "声场旋转（key=1 · 本机无效）",
                "左偏 -1.00",
                "右偏 +1.00",
                "Dirac 保留旋转参数，指令可正常下发（rc=0），但本机扬声器加密配置未接线（实测无声学变化，本机无效），默认 0.00。",
                -1.0f, 1.0f, 0.05f, 0.0f, false,
                new ParamRowBuilder.ValueFormatter() {
                    @Override
                    public String format(float v) {
                        return String.format(Locale.US, "%+.2f", v);
                    }
                },
                new UiTheme.OnSliderChangeListener() {
                    @Override
                    public void onValueChanged(float value, boolean fromUser, boolean finished) {
                        if (!fromUser) return;
                        mCfg.masterEnabled = true;
                        mCfg.aacRotationKey1 = value;
                        dispatchSingleAacParam(1, value, finished);
                    }
                });
        aacCard.addView(mRotKey1Row.root);
        root.addView(aacCard);

        // 4. 动态处理引擎卡片（Session 0 AOSP DynamicsProcessing）
        LinearLayout dpCard = UiTheme.makeCard(this, false);
        dpCard.addView(UiTheme.makeText(this, "动态处理引擎（Session 0 叠加）", 16, true, p.onSurface));

        mDpSwitch = ParamRowBuilder.makeSwitchRow(
                this,
                "启用 DynamicsProcessing",
                "在 Session 0 叠加 AOSP 前/后置 EQ、3 段多段动态压缩与防破音限幅器；仅扬声器生效，连接耳机自动旁路，默认关闭。",
                false,
                new ParamRowBuilder.OnSwitchToggle() {
                    @Override
                    public void onToggle(boolean checked) {
                        mCfg.dpEnabled = checked;
                        if (checked) mCfg.masterEnabled = true;
                        dispatchFullConfig(true);
                    }
                });
        dpCard.addView(mDpSwitch.root);

        mInputGainRow = ParamRowBuilder.makeSliderRow(
                this,
                "输入预增益",
                "-12.0 dB",
                "+6.0 dB",
                "进入均衡与压缩前的整体电平；大幅拉高 EQ 低频时建议调至 -2.0 ~ -4.0 dB 防削波，默认 0.0 dB。",
                -12.0f, 6.0f, 0.5f, 0.0f, false,
                dbFmt(),
                new UiTheme.OnSliderChangeListener() {
                    @Override
                    public void onValueChanged(float value, boolean fromUser, boolean finished) {
                        if (!fromUser) return;
                        enableDpAuto();
                        mCfg.dpInputGainDb = value;
                        dispatchFullConfig(finished);
                    }
                });
        dpCard.addView(mInputGainRow.root);

        // Subgroup A: PostEQ (10-band)
        LinearLayout postBox = ParamRowBuilder.makeCollapsibleGroup(
                this, "后置均衡器（PostEQ · 10 段）",
                "60 Hz ~ 14 kHz 精细塑形（压缩之后），全部 10 段独立可调", false, dpCard);
        mPostEqSwitch = ParamRowBuilder.makeSwitchRow(
                this, "启用 PostEQ",
                "在多段压缩之后进行最终音色微调，最直观改变听感。", false,
                new ParamRowBuilder.OnSwitchToggle() {
                    @Override
                    public void onToggle(boolean checked) {
                        if (checked) enableDpAuto();
                        mCfg.postEqEnabled = checked;
                        dispatchFullConfig(true);
                    }
                });
        postBox.addView(mPostEqSwitch.root);
        mPostEqRows = new ParamRowBuilder.SliderRow[ToneCraftConfig.POST_EQ_FREQS.length];
        for (int i = 0; i < ToneCraftConfig.POST_EQ_FREQS.length; i++) {
            final int idx = i;
            mPostEqRows[i] = ParamRowBuilder.makeSliderRow(
                    this,
                    ToneCraftConfig.POST_EQ_LABELS[i],
                    "-12 dB", "+12 dB",
                    POST_EQ_DESCS[i],
                    -12.0f, 12.0f, 0.5f, 0.0f, false,
                    dbFmt(),
                    new UiTheme.OnSliderChangeListener() {
                        @Override
                        public void onValueChanged(float value, boolean fromUser, boolean finished) {
                            if (!fromUser) return;
                            enableDpAuto();
                            mCfg.postEqEnabled = true;
                            mPostEqSwitch.setCheckedSilently(true);
                            mCfg.postEqGains[idx] = value;
                            dispatchFullConfig(finished);
                        }
                    });
            postBox.addView(mPostEqRows[i].root);
        }

        // Subgroup B: PreEQ (5-band)
        LinearLayout preBox = ParamRowBuilder.makeCollapsibleGroup(
                this, "前置均衡器（PreEQ · 5 段）",
                "80 Hz ~ 12 kHz（压缩之前），控制进入压缩器的各频段比重", false, dpCard);
        mPreEqSwitch = ParamRowBuilder.makeSwitchRow(
                this, "启用 PreEQ",
                "在多段压缩器前调节频率平衡，可改变各频段触发压缩的灵敏度。", false,
                new ParamRowBuilder.OnSwitchToggle() {
                    @Override
                    public void onToggle(boolean checked) {
                        if (checked) enableDpAuto();
                        mCfg.preEqEnabled = checked;
                        dispatchFullConfig(true);
                    }
                });
        preBox.addView(mPreEqSwitch.root);
        mPreEqRows = new ParamRowBuilder.SliderRow[ToneCraftConfig.PRE_EQ_FREQS.length];
        for (int i = 0; i < ToneCraftConfig.PRE_EQ_FREQS.length; i++) {
            final int idx = i;
            mPreEqRows[i] = ParamRowBuilder.makeSliderRow(
                    this,
                    ToneCraftConfig.PRE_EQ_LABELS[i],
                    "-12 dB", "+12 dB",
                    PRE_EQ_DESCS[i],
                    -12.0f, 12.0f, 0.5f, 0.0f, false,
                    dbFmt(),
                    new UiTheme.OnSliderChangeListener() {
                        @Override
                        public void onValueChanged(float value, boolean fromUser, boolean finished) {
                            if (!fromUser) return;
                            enableDpAuto();
                            mCfg.preEqEnabled = true;
                            mPreEqSwitch.setCheckedSilently(true);
                            mCfg.preEqGains[idx] = value;
                            dispatchFullConfig(finished);
                        }
                    });
            preBox.addView(mPreEqRows[i].root);
        }

        // Subgroup C: MBC (3-band x all 9 parameters)
        LinearLayout mbcBox = ParamRowBuilder.makeCollapsibleGroup(
                this, "多段动态压缩器（MBC · 3 段全参数）",
                "低/中/高 3 频段独立阈值、压缩比、启动/释放、前后增益、拐点与噪声门", false, dpCard);
        mMbcSwitch = ParamRowBuilder.makeSwitchRow(
                this, "启用多段动态压缩（MBC）",
                "压平低频瞬态峰值并抬升平均能量，使小音量下低音更扎实、大音量不轰头，默认关闭。", false,
                new ParamRowBuilder.OnSwitchToggle() {
                    @Override
                    public void onToggle(boolean checked) {
                        if (checked) enableDpAuto();
                        mCfg.mbcEnabled = checked;
                        dispatchFullConfig(true);
                    }
                });
        mbcBox.addView(mMbcSwitch.root);

        LinearLayout mbcTabs = new LinearLayout(this);
        mbcTabs.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams mtLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mtLp.topMargin = UiTheme.dp(this, 8);
        String[] shortBands = {"低频 ≤250Hz", "中频 250-3.5k", "高频 >3.5k"};
        for (int i = 0; i < 3; i++) {
            final int bandIdx = i;
            TextView tab = UiTheme.makePresetChip(this, shortBands[i], i == 0, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    mSelectedMbcBand = bandIdx;
                    syncMbcBandUi();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = UiTheme.dp(this, 6);
            mbcTabs.addView(tab, lp);
            mMbcBandChips[i] = tab;
        }
        mbcBox.addView(mbcTabs, mtLp);

        mMbcBandEnableSwitch = ParamRowBuilder.makeSwitchRow(
                this, "启用当前频段压缩",
                "单独控制当前选中频段是否参与动态压缩。", true,
                new ParamRowBuilder.OnSwitchToggle() {
                    @Override
                    public void onToggle(boolean checked) {
                        enableMbcAuto();
                        mCfg.mbcBands[mSelectedMbcBand].enabled = checked;
                        dispatchFullConfig(true);
                    }
                });
        mbcBox.addView(mMbcBandEnableSwitch.root);

        mMbcThreshRow = ParamRowBuilder.makeSliderRow(
                this, "压缩阈值", "-40 dB", "0 dB",
                "超过该电平后开始压缩；值越低介入越早，默认 -18.0 dB。",
                -40f, 0f, 1f, -18f, false, dbFmt(), mbcListener(0));
        mMbcRatioRow = ParamRowBuilder.makeSliderRow(
                this, "压缩比", "1.0:1", "8.0:1",
                "超阈值后的压制强度；1:1 不压缩，2:1~4:1 自然紧实，默认 2.0:1。",
                1f, 8f, 0.5f, 2f, false, ratioFmt(), mbcListener(1));
        mMbcAttackRow = ParamRowBuilder.makeSliderRow(
                this, "启动时间", "1 ms", "50 ms",
                "触发压缩的响应速度；短时间压鼓头，长时间保留冲击感，默认 5 ms。",
                1f, 50f, 1f, 5f, false, msFmt(), mbcListener(2));
        mMbcReleaseRow = ParamRowBuilder.makeSliderRow(
                this, "释放时间", "10 ms", "300 ms",
                "信号回落后恢复增益的时间；过短易抽吸，默认 60 ms。",
                10f, 300f, 5f, 60f, false, msFmt(), mbcListener(3));
        mMbcPreGainRow = ParamRowBuilder.makeSliderRow(
                this, "压缩前增益", "-12 dB", "+12 dB",
                "推入该频段压缩器的前置增益，默认 0.0 dB。",
                -12f, 12f, 0.5f, 0f, false, dbFmt(), mbcListener(4));
        mMbcPostGainRow = ParamRowBuilder.makeSliderRow(
                this, "压缩后补偿增益", "-12 dB", "+12 dB",
                "补偿压缩后的响度损失（Makeup Gain），建议配合限幅器使用，默认 0.0 dB。",
                -12f, 12f, 0.5f, 0f, false, dbFmt(), mbcListener(5));
        mMbcKneeRow = ParamRowBuilder.makeSliderRow(
                this, "拐点宽度", "0 dB", "12 dB",
                "阈值附近的软过渡区间；数值越大过渡越平滑自然，默认 4.0 dB。",
                0f, 12f, 0.5f, 4f, false, dbFmt(), mbcListener(6));
        mMbcGateRow = ParamRowBuilder.makeSliderRow(
                this, "噪声门阈值", "-90 dB", "-30 dB",
                "低于该电平时由扩展器压低底噪，默认 -70 dB。",
                -90f, -30f, 2f, -70f, false, dbFmt(), mbcListener(7));
        mMbcExpRow = ParamRowBuilder.makeSliderRow(
                this, "扩展比", "1.0:1", "4.0:1",
                "低于噪声门阈值时的衰减斜率；1.0:1 为关闭扩展，默认 1.0:1。",
                1f, 4f, 0.5f, 1f, false, ratioFmt(), mbcListener(8));

        mbcBox.addView(mMbcThreshRow.root);
        mbcBox.addView(mMbcRatioRow.root);
        mbcBox.addView(mMbcAttackRow.root);
        mbcBox.addView(mMbcReleaseRow.root);
        mbcBox.addView(mMbcPreGainRow.root);
        mbcBox.addView(mMbcPostGainRow.root);
        mbcBox.addView(mMbcKneeRow.root);
        mbcBox.addView(mMbcGateRow.root);
        mbcBox.addView(mMbcExpRow.root);
        root.addView(dpCard);

        // 5. 扬声器防破音限幅器卡片（Limiter）
        LinearLayout limCard = UiTheme.makeCard(this, false);
        limCard.addView(UiTheme.makeText(this, "扬声器防破音限幅器（Limiter）", 16, true, p.onSurface));

        mLimSwitch = ParamRowBuilder.makeSwitchRow(
                this, "启用输出限幅保护（三级限压第 ② 级）",
                "在动态处理链路末端削峰，防止高增益低音导致 TFA9874 削波破音；PostEQ 切换自动带 120 ms 淡化。", true,
                new ParamRowBuilder.OnSwitchToggle() {
                    @Override
                    public void onToggle(boolean checked) {
                        if (checked) enableDpAuto();
                        mCfg.limiterEnabled = checked;
                        dispatchFullConfig(true);
                    }
                });
        limCard.addView(mLimSwitch.root);

        mAutoHeadroomSwitch = ParamRowBuilder.makeSwitchRow(
                this, "低频自动限压余量补偿（与低音联动）",
                "当 key=5 或 PostEQ 低频总负荷 > 3.5 dB 时，自动施加输入预衰减并联动限幅阈值，缓解三级限压泵动（不改动你的滑块原值，默认开启）。", true,
                new ParamRowBuilder.OnSwitchToggle() {
                    @Override
                    public void onToggle(boolean checked) {
                        mCfg.autoHeadroomEnabled = checked;
                        dispatchFullConfig(true);
                    }
                });
        limCard.addView(mAutoHeadroomSwitch.root);

        // P1: 3-stage cascaded limiter stack visualizer box
        LinearLayout stackBox = new LinearLayout(this);
        stackBox.setOrientation(LinearLayout.VERTICAL);
        stackBox.setBackground(UiTheme.roundedShape(this, p.surfaceContainerHigh, p.outlineVariant, 1, 16));
        stackBox.setPadding(UiTheme.dp(this, 14), UiTheme.dp(this, 10), UiTheme.dp(this, 14), UiTheme.dp(this, 10));
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stLp.topMargin = UiTheme.dp(this, 8);
        stLp.bottomMargin = UiTheme.dp(this, 4);
        stackBox.addView(UiTheme.makeText(this, "当前三级限压链状态（实时联动）", 12, true, p.primary));
        mLimiterStackText = UiTheme.makeText(this, "", 11.5f, false, p.onSurfaceVariant);
        mLimiterStackText.setLineSpacing(UiTheme.dp(this, 3), 1.0f);
        LinearLayout.LayoutParams lstLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lstLp.topMargin = UiTheme.dp(this, 4);
        stackBox.addView(mLimiterStackText, lstLp);
        limCard.addView(stackBox, stLp);

        LinearLayout limBox = ParamRowBuilder.makeCollapsibleGroup(
                this, "限幅器详细参数（5 项）",
                "阈值 / 压缩比 / 启动 / 释放 / 输出补偿（默认 -1.5 dB 安全封顶）", false, limCard);
        mLimThreshRow = ParamRowBuilder.makeSliderRow(
                this, "限幅阈值", "-12.0 dB", "0.0 dB",
                "允许通过的最大峰值上限；建议 -1.5 ~ -0.5 dB 保护扬声器，默认 -1.5 dB。",
                -12f, 0f, 0.5f, -1.5f, false, dbFmt(), limListener(0));
        mLimRatioRow = ParamRowBuilder.makeSliderRow(
                this, "限幅压缩比", "2.0:1", "10.0:1",
                "超过阈值时的硬限幅比例；10:1 接近砖墙限幅，默认 10.0:1。",
                2f, 10f, 0.5f, 10f, false, ratioFmt(), limListener(1));
        mLimAttackRow = ParamRowBuilder.makeSliderRow(
                this, "限幅启动时间", "1 ms", "20 ms",
                "捕捉峰值尖峰的速度；越短保护越及时，默认 2 ms。",
                1f, 20f, 1f, 2f, false, msFmt(), limListener(2));
        mLimReleaseRow = ParamRowBuilder.makeSliderRow(
                this, "限幅释放时间", "20 ms", "200 ms",
                "峰值过后恢复正常电平的时长，默认 60 ms。",
                20f, 200f, 5f, 60f, false, msFmt(), limListener(3));
        mLimPostGainRow = ParamRowBuilder.makeSliderRow(
                this, "输出补偿增益", "-6.0 dB", "+6.0 dB",
                "限幅后最终电平微调；过高有削波风险，建议 0.0 dB。",
                -6f, 6f, 0.5f, 0f, false, dbFmt(), limListener(4));

        limBox.addView(mLimThreshRow.root);
        limBox.addView(mLimRatioRow.root);
        limBox.addView(mLimAttackRow.root);
        limBox.addView(mLimReleaseRow.root);
        limBox.addView(mLimPostGainRow.root);
        root.addView(limCard);

        // 6. 底部状态与日志诊断卡
        LinearLayout diagCard = UiTheme.makeCard(this, false);
        LinearLayout diagHead = new LinearLayout(this);
        diagHead.setOrientation(LinearLayout.HORIZONTAL);
        diagHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView diagTitle = UiTheme.makeText(this, "引擎链路与持久化状态", 14, true, p.onSurface);
        diagTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        diagHead.addView(diagTitle);
        diagHead.addView(UiTheme.makeButton(this, "查看日志", UiTheme.ButtonStyle.TEXT,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        showLogSheet();
                    }
                }));
        diagCard.addView(diagHead);

        mDiagText = UiTheme.makeText(this, "", 12, false, p.onSurfaceVariant);
        mDiagText.setLineSpacing(UiTheme.dp(this, 3), 1.0f);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.topMargin = UiTheme.dp(this, 4);
        diagCard.addView(mDiagText, dLp);
        root.addView(diagCard);

        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        outer.addView(scroll);
        setContentView(outer);
    }

    private void rebuildPresetChips() {
        if (mPresetChipRow == null) return;
        mPresetChipRow.removeAllViews();
        final int gap = UiTheme.dp(this, 8);
        final int padH = UiTheme.dp(this, 14);
        final int padV = UiTheme.dp(this, 8);

        // 1. 内置「默认增强音效」
        addScrollablePresetChip(
                ToneCraftConfig.PRESET_DEFAULT_ENHANCED_LABEL,
                ToneCraftConfig.PRESET_DEFAULT_ENHANCED.equals(mCfg.activePreset),
                false, padH, padV, gap,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        performRestoreDefaultEnhanced();
                    }
                }, null);

        // 2. 用户自定义命名预设（点击加载 / 长按删除）
        for (int i = 0; i < mCfg.presets.size(); i++) {
            final ToneCraftConfig.UserPreset up = mCfg.presets.get(i);
            if (up == null) continue;
            addScrollablePresetChip(
                    up.name,
                    up.id.equals(mCfg.activePreset),
                    true, padH, padV, gap,
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            applyUserPreset(up);
                        }
                    },
                    new View.OnLongClickListener() {
                        @Override
                        public boolean onLongClick(View v) {
                            showDeletePresetDialog(up);
                            return true;
                        }
                    });
        }

        // 3. 原厂四档场景预设（音乐 / 影院 / 游戏 / 语音）
        final String[][] scenes = new String[][]{
                {"音乐", ToneCraftConfig.PRESET_MUSIC},
                {"影院", ToneCraftConfig.PRESET_MOVIE},
                {"游戏", ToneCraftConfig.PRESET_GAME},
                {"语音", ToneCraftConfig.PRESET_SPEECH}
        };
        for (final String[] sc : scenes) {
            addScrollablePresetChip(
                    sc[0],
                    sc[1].equals(mCfg.activePreset),
                    true, padH, padV, gap,
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            applyScenePresetFromUi(sc[1]);
                        }
                    }, null);
        }

        // 4. 内置「出厂原声」（key=5=-1.0 / MUSIC / DP 关）
        addScrollablePresetChip(
                ToneCraftConfig.PRESET_FACTORY_LABEL,
                ToneCraftConfig.PRESET_FACTORY.equals(mCfg.activePreset),
                true, padH, padV, gap,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        applyFactoryStockPreset();
                    }
                }, null);

        // 5. 行尾「＋保存」按钮（弹出 M3 命名保存对话框）
        TextView saveChip = UiTheme.makeActionChip(this, "＋ 保存", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSavePresetDialog();
            }
        });
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.leftMargin = gap;
        mPresetChipRow.addView(saveChip, sLp);
    }

    private void addScrollablePresetChip(String label, boolean selected, boolean leftGap,
                                         int padH, int padV, int gap,
                                         View.OnClickListener onClick,
                                         View.OnLongClickListener onLongClick) {
        TextView chip = UiTheme.makePresetChip(this, label, selected, onClick);
        chip.setPadding(padH, padV, padH, padV);
        if (onLongClick != null) {
            chip.setLongClickable(true);
            chip.setOnLongClickListener(onLongClick);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (leftGap) lp.leftMargin = gap;
        mPresetChipRow.addView(chip, lp);
    }

    private void applyScenePresetFromUi(String presetKey) {
        mCfg.applyScenePreset(presetKey);
        syncUiFromConfig();
        if (mAacDirect.isDirectAvailable() || !mHookActive) {
            mAacDirect.setConfig(MainActivity.this, presetKey);
            mAacDirect.setParam(MainActivity.this, 5, mCfg.aacBassKey5);
            mAacDirect.setParam(MainActivity.this, 6, 1.0f);
        }
        dispatchFullConfig(true);
    }

    private void applyUserPreset(ToneCraftConfig.UserPreset up) {
        if (up == null || up.snapshot == null) return;
        mCfg.copyParamsFrom(up.snapshot);
        mCfg.activePreset = up.id;
        mCfg.masterEnabled = true;
        syncUiFromConfig();
        dispatchFullConfig(true);
        Toast.makeText(this, "已加载预设「" + up.name + "」", Toast.LENGTH_SHORT).show();
    }

    private void showSavePresetDialog() {
        UiTheme.Palette p = UiTheme.colors(this);
        final UiTheme.BottomSheet dlg = UiTheme.createM3Dialog(
                this, "保存为自定义预设", "将当前所有调音参数存为可随时切换的命名预设");

        final EditText nameInput = new EditText(this);
        nameInput.setHint("输入预设名称（如：深夜低音）");
        nameInput.setTextColor(p.onSurface);
        nameInput.setHintTextColor(p.onSurfaceVariant);
        nameInput.setTextSize(15);
        nameInput.setSingleLine(true);
        nameInput.setInputType(InputType.TYPE_CLASS_TEXT);
        nameInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(24)});
        nameInput.setBackground(UiTheme.roundedShape(
                this, p.surfaceContainerHigh, p.outline, 1, 16));
        int ih = UiTheme.dp(this, 14);
        int iv = UiTheme.dp(this, 12);
        nameInput.setPadding(ih, iv, ih, iv);
        dlg.body.addView(nameInput, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Current parameter summary box
        LinearLayout sumBox = new LinearLayout(this);
        sumBox.setOrientation(LinearLayout.VERTICAL);
        sumBox.setBackground(UiTheme.roundedShape(
                this, p.surfaceContainerHigh, 0, 0, 16));
        sumBox.setPadding(UiTheme.dp(this, 14), UiTheme.dp(this, 10),
                UiTheme.dp(this, 14), UiTheme.dp(this, 10));
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sbLp.topMargin = UiTheme.dp(this, 12);

        sumBox.addView(UiTheme.makeText(this, "当前参数摘要", 12, true, p.primary));
        TextView sumTv = UiTheme.makeText(this, mCfg.humanParamSummary(), 12, false, p.onSurfaceVariant);
        sumTv.setLineSpacing(UiTheme.dp(this, 2), 1.0f);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stLp.topMargin = UiTheme.dp(this, 4);
        sumBox.addView(sumTv, stLp);
        dlg.body.addView(sumBox, sbLp);

        TextView cancelBtn = UiTheme.makeButton(this, "取消", UiTheme.ButtonStyle.TEXT,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dlg.dismiss();
                    }
                });
        TextView saveBtn = UiTheme.makeButton(this, "保存", UiTheme.ButtonStyle.FILLED,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String name = nameInput.getText() == null ? "" : nameInput.getText().toString().trim();
                        if (name.isEmpty()) {
                            Toast.makeText(MainActivity.this, "请输入预设名称", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        ToneCraftConfig.UserPreset saved = mCfg.saveUserPreset(name);
                        if (saved != null) {
                            syncUiFromConfig();
                            dispatchFullConfig(true);
                            Toast.makeText(MainActivity.this, "已保存预设「" + saved.name + "」", Toast.LENGTH_SHORT).show();
                        }
                        dlg.dismiss();
                    }
                });
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        saveLp.leftMargin = UiTheme.dp(this, 8);
        dlg.footer.addView(cancelBtn);
        dlg.footer.addView(saveBtn, saveLp);
        dlg.show();
    }

    private void showDeletePresetDialog(final ToneCraftConfig.UserPreset up) {
        if (up == null) return;
        UiTheme.Palette p = UiTheme.colors(this);
        final UiTheme.BottomSheet dlg = UiTheme.createM3Dialog(
                this, "删除自定义预设", "确定要删除「" + up.name + "」吗？删除后无法恢复。");
        TextView info = UiTheme.makeText(this,
                up.snapshot != null ? up.snapshot.humanParamSummary() : "",
                12, false, p.onSurfaceVariant);
        info.setLineSpacing(UiTheme.dp(this, 2), 1.0f);
        dlg.body.addView(info);

        TextView cancelBtn = UiTheme.makeButton(this, "取消", UiTheme.ButtonStyle.TEXT,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dlg.dismiss();
                    }
                });
        TextView delBtn = UiTheme.makeButton(this, "删除", UiTheme.ButtonStyle.FILLED,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (mCfg.deleteUserPreset(up.id)) {
                            syncUiFromConfig();
                            dispatchFullConfig(true);
                            Toast.makeText(MainActivity.this, "已删除预设「" + up.name + "」", Toast.LENGTH_SHORT).show();
                        }
                        dlg.dismiss();
                    }
                });
        LinearLayout.LayoutParams delLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        delLp.leftMargin = UiTheme.dp(this, 8);
        dlg.footer.addView(cancelBtn);
        dlg.footer.addView(delBtn, delLp);
        dlg.show();
    }

    private UiTheme.OnSliderChangeListener mbcListener(final int fieldIdx) {
        return new UiTheme.OnSliderChangeListener() {
            @Override
            public void onValueChanged(float value, boolean fromUser, boolean finished) {
                if (!fromUser) return;
                enableMbcAuto();
                ToneCraftConfig.MbcBandConfig b = mCfg.mbcBands[mSelectedMbcBand];
                switch (fieldIdx) {
                    case 0: b.thresholdDb = value; break;
                    case 1: b.ratio = value; break;
                    case 2: b.attackMs = value; break;
                    case 3: b.releaseMs = value; break;
                    case 4: b.preGainDb = value; break;
                    case 5: b.postGainDb = value; break;
                    case 6: b.kneeWidthDb = value; break;
                    case 7: b.noiseGateDb = value; break;
                    case 8: b.expanderRatio = value; break;
                }
                dispatchFullConfig(finished);
            }
        };
    }

    private UiTheme.OnSliderChangeListener limListener(final int fieldIdx) {
        return new UiTheme.OnSliderChangeListener() {
            @Override
            public void onValueChanged(float value, boolean fromUser, boolean finished) {
                if (!fromUser) return;
                enableDpAuto();
                mCfg.limiterEnabled = true;
                mLimSwitch.setCheckedSilently(true);
                switch (fieldIdx) {
                    case 0: mCfg.limiterThresholdDb = value; break;
                    case 1: mCfg.limiterRatio = value; break;
                    case 2: mCfg.limiterAttackMs = value; break;
                    case 3: mCfg.limiterReleaseMs = value; break;
                    case 4: mCfg.limiterPostGainDb = value; break;
                }
                dispatchFullConfig(finished);
            }
        };
    }

    private void enableDpAuto() {
        mCfg.masterEnabled = true;
        if (!mCfg.dpEnabled) {
            mCfg.dpEnabled = true;
            mDpSwitch.setCheckedSilently(true);
        }
    }

    private void enableMbcAuto() {
        enableDpAuto();
        if (!mCfg.mbcEnabled) {
            mCfg.mbcEnabled = true;
            mMbcSwitch.setCheckedSilently(true);
        }
    }

    // --------------------------------------------------------- Sync & Dispatch

    private void syncUiFromConfig() {
        mCfg.clampAll();
        mBassKey5Row.setValueSilently(mCfg.aacBassKey5);
        mTonalKey3Row.setValueSilently(mCfg.aacTonalKey3);
        mStereoKey2Row.setValueSilently(mCfg.aacStereoKey2);
        mRotKey1Row.setValueSilently(mCfg.aacRotationKey1);
        mKey6Switch.setCheckedSilently(mCfg.aacEnableKey6);
        mGuardSwitch.setCheckedSilently(mCfg.overrideGuard);
        mKey3SafeSwitch.setCheckedSilently(mCfg.key3SafeAvoid);
        updatePresetChips();

        mDpSwitch.setCheckedSilently(mCfg.dpEnabled);
        mInputGainRow.setValueSilently(mCfg.dpInputGainDb);
        mPostEqSwitch.setCheckedSilently(mCfg.postEqEnabled);
        for (int i = 0; i < mPostEqRows.length; i++) {
            mPostEqRows[i].setValueSilently(mCfg.postEqGains[i]);
        }
        mPreEqSwitch.setCheckedSilently(mCfg.preEqEnabled);
        for (int i = 0; i < mPreEqRows.length; i++) {
            mPreEqRows[i].setValueSilently(mCfg.preEqGains[i]);
        }
        mMbcSwitch.setCheckedSilently(mCfg.mbcEnabled);
        syncMbcBandUi();

        mLimSwitch.setCheckedSilently(mCfg.limiterEnabled);
        mAutoHeadroomSwitch.setCheckedSilently(mCfg.autoHeadroomEnabled);
        mLimThreshRow.setValueSilently(mCfg.limiterThresholdDb);
        mLimRatioRow.setValueSilently(mCfg.limiterRatio);
        mLimAttackRow.setValueSilently(mCfg.limiterAttackMs);
        mLimReleaseRow.setValueSilently(mCfg.limiterReleaseMs);
        mLimPostGainRow.setValueSilently(mCfg.limiterPostGainDb);
    }

    private void syncMbcBandUi() {
        for (int i = 0; i < 3; i++) {
            UiTheme.stylePresetChip(this, mMbcBandChips[i], i == mSelectedMbcBand);
        }
        ToneCraftConfig.MbcBandConfig b = mCfg.mbcBands[mSelectedMbcBand];
        mMbcBandEnableSwitch.setCheckedSilently(b.enabled);
        mMbcThreshRow.setValueSilently(b.thresholdDb);
        mMbcRatioRow.setValueSilently(b.ratio);
        mMbcAttackRow.setValueSilently(b.attackMs);
        mMbcReleaseRow.setValueSilently(b.releaseMs);
        mMbcPreGainRow.setValueSilently(b.preGainDb);
        mMbcPostGainRow.setValueSilently(b.postGainDb);
        mMbcKneeRow.setValueSilently(b.kneeWidthDb);
        mMbcGateRow.setValueSilently(b.noiseGateDb);
        mMbcExpRow.setValueSilently(b.expanderRatio);
    }

    private void updatePresetChips() {
        rebuildPresetChips();
    }

    /** Ultra-low-latency direct AAC key dispatch + system_server broadcast sync. */
    private void dispatchSingleAacParam(int key, float val, boolean persistNow) {
        mCfg.updatedAtMs = System.currentTimeMillis();
        // 1. If Session 0 direct AudioEffect is available, push directly (<= 2ms);
        //    otherwise when Xposed is active, system_server applies via broadcast (avoiding H5 self-block).
        if (mAacDirect.isDirectAvailable() || !mHookActive) {
            mAacDirect.setParam(this, key, val);
        }
        // 2. Sync to system_server (applies AAC via NtAudioEffectImpl + updates guard + /data/system/tonecraft.json)
        broadcastConfigToSystem(false);
        if (persistNow) {
            saveAppCache(mCfg);
        }
        refreshStatusViews();
    }

    private void dispatchFullConfig(boolean persistNow) {
        mCfg.updatedAtMs = System.currentTimeMillis();
        mCfg.clampAll();
        if (mCfg.masterEnabled && (mAacDirect.isDirectAvailable() || !mHookActive)) {
            mAacDirect.applyAll(this, mCfg);
        }
        broadcastConfigToSystem(false);
        // Standalone fallback: if Xposed system_server hook is not yet active, host DP locally
        if (!mHookActive) {
            mLocalDp.apply(mCfg, true);
        } else {
            mLocalDp.release();
        }
        if (persistNow) {
            saveAppCache(mCfg);
        }
        refreshStatusViews();
    }

    /** Restore to built-in "默认增强音效" (assets/default_enhanced.json), preserving user presets. */
    private void performRestoreDefaultEnhanced() {
        ToneCraftConfig def = ToneCraftConfig.loadDefaultEnhancedFromAssets(this);
        mCfg.copyParamsFrom(def);
        mCfg.activePreset = ToneCraftConfig.PRESET_DEFAULT_ENHANCED;
        syncUiFromConfig();
        dispatchFullConfig(true);
        Toast.makeText(this, "已恢复「默认增强音效」", Toast.LENGTH_SHORT).show();
    }

    /** Switch to built-in "出厂原声" (MUSIC + vol-linked key=5 + DP off), preserving user presets. */
    private void applyFactoryStockPreset() {
        ToneCraftConfig stock = ToneCraftConfig.createFactoryDefault();
        mCfg.copyParamsFrom(stock);
        mCfg.activePreset = ToneCraftConfig.PRESET_FACTORY;
        mLocalDp.apply(mCfg, false);
        mLocalDp.release();
        if (mAacDirect.isDirectAvailable() || !mHookActive) {
            mAacDirect.setConfig(this, ToneCraftConfig.PRESET_MUSIC);
            mAacDirect.setParam(this, 2, 0.0f);
            mAacDirect.setParam(this, 1, 0.0f);
            mAacDirect.setParam(this, 6, 1.0f);
        }
        broadcastConfigToSystem(true);
        saveAppCache(mCfg);
        syncUiFromConfig();
        refreshStatusViews();
        Toast.makeText(this, "已切换「出厂原声」（MUSIC · 音量联动 · DP 关闭）", Toast.LENGTH_SHORT).show();
    }

    private void broadcastConfigToSystem(boolean resetFactory) {
        try {
            Intent i = new Intent(ToneCraftConfig.ACTION_CONFIG_UPDATE);
            i.putExtra(ToneCraftConfig.EXTRA_CONFIG_JSON, mCfg.toJsonString(0));
            i.putExtra(ToneCraftConfig.EXTRA_RESET_FACTORY, resetFactory);
            sendBroadcast(i);
        } catch (Throwable ignored) {
        }
    }

    private void refreshStatusViews() {
        String hookStatus = null;
        try {
            hookStatus = Settings.Global.getString(getContentResolver(), ToneCraftConfig.SETTINGS_STATUS_KEY);
        } catch (Throwable ignored) {
        }
        mHookActive = (hookStatus != null && !hookStatus.isEmpty());
        if (mHookActive) {
            mStatusPill.setText(mCfg.overrideGuard ? "Xposed 已激活 · 防覆写开启" : "Xposed 已激活 · 放行原厂");
        } else {
            mStatusPill.setText(mAacDirect.isDirectAvailable() ? "直连模式（未勾选 Xposed）" : "AudioManager 模式");
        }
        String aacPath = mHookActive
                ? "system_server Session 0 直控 Effect ID 11"
                : mAacDirect.getPathSummary();
        String dpInfo = mHookActive ? "由 system_server Session 0 托管" : ("本地托管 · " + mLocalDp.getStatus());
        if (mLimiterStackText != null) {
            mLimiterStackText.setText(mCfg.limiterStackSummary());
        }
        mDiagText.setText("AAC 通路：" + aacPath
                + "\n动态处理：" + dpInfo
                + "\n持久化：/data/system/tonecraft.json (v" + ToneCraftConfig.SCHEMA_VERSION
                + " · 自定义预设 " + mCfg.presets.size() + " 个)"
                + (mHookActive ? ("\n钩子状态：" + hookStatus) : "\n提示：请在 LSPosed / Vector 勾选「系统框架 + NothingAudioEffectService」并重启以启用防覆写与开机自启"));
    }

    /** P2: Display 1.8s PowerEQ adaptive convergence hint after key=5 / key=3 updates. */
    private void triggerPowerEqAdaptiveHint() {
        if (mAdaptivePill == null) return;
        UiTheme.Palette p = UiTheme.colors(this);
        mAdaptivePill.setText("PowerEQ 正在自适应收敛 (约 1.8 s)...");
        mAdaptivePill.setTextColor(p.onPrimaryContainer);
        mAdaptivePill.setBackground(UiTheme.roundedShape(this, p.primaryContainer, 0, 0, UiTheme.RADIUS_PILL));
        if (mAdaptiveResetTask != null) {
            mUiHandler.removeCallbacks(mAdaptiveResetTask);
        }
        mAdaptiveResetTask = new Runnable() {
            @Override
            public void run() {
                if (mAdaptivePill == null) return;
                UiTheme.Palette p2 = UiTheme.colors(MainActivity.this);
                mAdaptivePill.setText("PowerEQ 已稳态 · 110 ms 斜坡平滑保护");
                mAdaptivePill.setTextColor(p2.onSurfaceVariant);
                mAdaptivePill.setBackground(UiTheme.roundedShape(
                        MainActivity.this, p2.surfaceContainerHigh, 0, 0, UiTheme.RADIUS_PILL));
            }
        };
        mUiHandler.postDelayed(mAdaptiveResetTask, 1800L);
    }

    /** P3: One-tap Coupling Audit M3 Dialog scanning key=3/key=5/DP/Limiter/TFA coupling risks. */
    private void showCouplingAuditDialog() {
        UiTheme.Palette p = UiTheme.colors(this);
        final ToneCraftConfig.CouplingAuditResult res = mCfg.runCouplingAudit();
        final UiTheme.BottomSheet dlg = UiTheme.createM3Dialog(
                this, "耦合体检报告", res.headline);

        // Verdict pill + live 3-stage limiter summary
        TextView badge = UiTheme.makePillBadge(this, res.headline, res.riskLevel == 0);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.bottomMargin = UiTheme.dp(this, 10);
        dlg.body.addView(badge, bLp);

        TextView detailTv = UiTheme.makeText(this, res.details, 12.5f, false, p.onSurface);
        detailTv.setLineSpacing(UiTheme.dp(this, 3), 1.0f);
        dlg.body.addView(detailTv);

        LinearLayout stackCard = new LinearLayout(this);
        stackCard.setOrientation(LinearLayout.VERTICAL);
        stackCard.setBackground(UiTheme.roundedShape(this, p.surfaceContainerHigh, 0, 0, 16));
        stackCard.setPadding(UiTheme.dp(this, 12), UiTheme.dp(this, 10), UiTheme.dp(this, 12), UiTheme.dp(this, 10));
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scLp.topMargin = UiTheme.dp(this, 12);
        stackCard.addView(UiTheme.makeText(this, "三级限压链快照", 11.5f, true, p.primary));
        TextView stv = UiTheme.makeText(this, mCfg.limiterStackSummary(), 11.5f, false, p.onSurfaceVariant);
        stv.setLineSpacing(UiTheme.dp(this, 2), 1.0f);
        LinearLayout.LayoutParams stvLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stvLp.topMargin = UiTheme.dp(this, 4);
        stackCard.addView(stv, stvLp);
        dlg.body.addView(stackCard, scLp);

        if (res.canAutoOptimize) {
            TextView optBtn = UiTheme.makeButton(this, "一键安全优化", UiTheme.ButtonStyle.TONAL,
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            mCfg.applyCouplingSafeFix();
                            syncUiFromConfig();
                            triggerPowerEqAdaptiveHint();
                            dispatchFullConfig(true);
                            Toast.makeText(MainActivity.this, "已应用耦合安全优化", Toast.LENGTH_SHORT).show();
                            dlg.dismiss();
                        }
                    });
            dlg.footer.addView(optBtn);
        }
        TextView closeBtn = UiTheme.makeButton(this, "关闭", UiTheme.ButtonStyle.FILLED,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dlg.dismiss();
                    }
                });
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.leftMargin = UiTheme.dp(this, 8);
        dlg.footer.addView(closeBtn, cLp);
        dlg.show();
    }

    private void showLogSheet() {
        UiTheme.Palette p = UiTheme.colors(this);
        final UiTheme.BottomSheet sheet = UiTheme.createBottomSheet(
                this, "ToneCraft 实时运行日志", "来自 system_server 与 com.nothing.audioeffect 钩子");
        String text = readLocalFile(new File(getFilesDir(), StatusProvider.LOG_FILENAME));
        if (text == null || text.trim().isEmpty()) {
            text = "暂无钩子日志。\n若已启用 Xposed 模块，请拖动任意滑块或调节音量触发事件。";
        }
        TextView tv = UiTheme.makeText(this, text, 11, false, p.onSurface);
        tv.setTypeface(UiTheme.fontMono());
        tv.setLineSpacing(UiTheme.dp(this, 2), 1.0f);
        sheet.body.addView(tv);
        sheet.footer.addView(UiTheme.makeButton(this, "关闭", UiTheme.ButtonStyle.FILLED,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        sheet.dismiss();
                    }
                }));
        sheet.show();
    }

    // ----------------------------------------------------------- Persistence

    private boolean isSystemHookActive() {
        try {
            String s = Settings.Global.getString(getContentResolver(), ToneCraftConfig.SETTINGS_STATUS_KEY);
            return s != null && !s.trim().isEmpty();
        } catch (Throwable t) {
            return false;
        }
    }

    private ToneCraftConfig readLiveSystemConfig() {
        try {
            String json = Settings.Global.getString(getContentResolver(), ToneCraftConfig.SETTINGS_STATE_KEY);
            if (json != null && json.trim().startsWith("{")) {
                return ToneCraftConfig.fromJsonString(json);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private ToneCraftConfig loadInitialConfig() {
        ToneCraftConfig live = readLiveSystemConfig();
        if (live != null) {
            return live;
        }
        String cached = readLocalFile(new File(getFilesDir(), ToneCraftConfig.APP_CONFIG_FILENAME));
        if (cached != null && cached.trim().startsWith("{")) {
            return ToneCraftConfig.fromJsonString(cached);
        }
        return ToneCraftConfig.loadDefaultEnhancedFromAssets(this);
    }

    private void saveAppCache(ToneCraftConfig cfg) {
        try {
            File f = new File(getFilesDir(), ToneCraftConfig.APP_CONFIG_FILENAME);
            try (FileOutputStream fos = new FileOutputStream(f, false)) {
                fos.write(cfg.toJsonString(2).getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) {
        }
    }

    private static String readLocalFile(File f) {
        if (f == null || !f.exists() || f.length() <= 0) return null;
        try (FileInputStream fis = new FileInputStream(f);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) > 0) bos.write(buf, 0, n);
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return null;
        }
    }

    private static ParamRowBuilder.ValueFormatter dbFmt() {
        return new ParamRowBuilder.ValueFormatter() {
            @Override
            public String format(float v) {
                return String.format(Locale.US, "%+.1f dB", v);
            }
        };
    }

    private static ParamRowBuilder.ValueFormatter ratioFmt() {
        return new ParamRowBuilder.ValueFormatter() {
            @Override
            public String format(float v) {
                return String.format(Locale.US, "%.1f:1", v);
            }
        };
    }

    private static ParamRowBuilder.ValueFormatter msFmt() {
        return new ParamRowBuilder.ValueFormatter() {
            @Override
            public String format(float v) {
                return String.format(Locale.US, "%.0f ms", v);
            }
        };
    }
}
