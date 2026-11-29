package io.github.rtzhang.tonecraft.ui;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/**
 * ToneCraft Material 3 (M3) Design System — pure Android SDK implementation following KeyPilot tokens.
 * - Dynamic Monet palette (system_accent1_*, system_neutral1_*, system_neutral2_*) auto day/night
 * - Unified corner radius family: Card = 24dp, Inner Slot = 26dp, Pill/Switch/Slider/Sheet = 28dp
 * - 8dp spacing rhythm, custom M3 Switch & M3 Expressive Slider (zero raw Android SeekBar/Spinner)
 */
public final class UiTheme {

    public static final int RADIUS_CARD = 24;
    public static final int RADIUS_INPUT = 26;
    public static final int RADIUS_PILL = 28;

    public static final class Palette {
        public final boolean isDark;
        public final int surface;
        public final int surfaceContainer;
        public final int surfaceContainerHigh;
        public final int primary;
        public final int onPrimary;
        public final int primaryContainer;
        public final int onPrimaryContainer;
        public final int onSurface;
        public final int onSurfaceVariant;
        public final int outline;
        public final int outlineVariant;
        public final int error;
        public final int errorContainer;
        public final int onErrorContainer;

        Palette(boolean isDark,
                int surface, int surfaceContainer, int surfaceContainerHigh,
                int primary, int onPrimary, int primaryContainer, int onPrimaryContainer,
                int onSurface, int onSurfaceVariant, int outline, int outlineVariant,
                int error, int errorContainer, int onErrorContainer) {
            this.isDark = isDark;
            this.surface = surface;
            this.surfaceContainer = surfaceContainer;
            this.surfaceContainerHigh = surfaceContainerHigh;
            this.primary = primary;
            this.onPrimary = onPrimary;
            this.primaryContainer = primaryContainer;
            this.onPrimaryContainer = onPrimaryContainer;
            this.onSurface = onSurface;
            this.onSurfaceVariant = onSurfaceVariant;
            this.outline = outline;
            this.outlineVariant = outlineVariant;
            this.error = error;
            this.errorContainer = errorContainer;
            this.onErrorContainer = onErrorContainer;
        }
    }

    private UiTheme() {
    }

    public static Palette colors(Context ctx) {
        boolean dark = (ctx.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                if (dark) {
                    int n1000 = ctx.getColor(android.R.color.system_neutral1_1000);
                    int n900 = ctx.getColor(android.R.color.system_neutral1_900);
                    int n800 = ctx.getColor(android.R.color.system_neutral1_800);
                    return new Palette(
                            true,
                            blend(n1000, n900, 0.35f),
                            blend(n900, n800, 0.25f),
                            blend(n900, n800, 0.65f),
                            ctx.getColor(android.R.color.system_accent1_200),
                            ctx.getColor(android.R.color.system_accent1_800),
                            ctx.getColor(android.R.color.system_accent1_700),
                            ctx.getColor(android.R.color.system_accent1_100),
                            ctx.getColor(android.R.color.system_neutral1_100),
                            ctx.getColor(android.R.color.system_neutral2_200),
                            ctx.getColor(android.R.color.system_neutral2_400),
                            ctx.getColor(android.R.color.system_neutral2_700),
                            0xFFF2B8B5, 0xFF5C1916, 0xFFF9DEDC);
                } else {
                    return new Palette(
                            false,
                            ctx.getColor(android.R.color.system_neutral1_10),
                            ctx.getColor(android.R.color.system_neutral1_50),
                            ctx.getColor(android.R.color.system_neutral1_100),
                            ctx.getColor(android.R.color.system_accent1_600),
                            ctx.getColor(android.R.color.system_accent1_0),
                            ctx.getColor(android.R.color.system_accent1_100),
                            ctx.getColor(android.R.color.system_accent1_900),
                            ctx.getColor(android.R.color.system_neutral1_900),
                            ctx.getColor(android.R.color.system_neutral2_700),
                            ctx.getColor(android.R.color.system_neutral2_500),
                            ctx.getColor(android.R.color.system_neutral2_200),
                            0xFFB3261E, 0xFFF9DEDC, 0xFF410E0B);
                }
            } catch (Throwable ignored) {
            }
        }
        if (dark) {
            return new Palette(true,
                    0xFF121316, 0xFF1E2025, 0xFF282B31,
                    0xFFD0BCFF, 0xFF381E72, 0xFF4F378B, 0xFFEADDFF,
                    0xFFE6E1E5, 0xFFCAC4D0, 0xFF938F99, 0xFF49454F,
                    0xFFF2B8B5, 0xFF5C1916, 0xFFF9DEDC);
        } else {
            return new Palette(false,
                    0xFFFEF7FF, 0xFFF3EDF7, 0xFFE6E0E9,
                    0xFF6750A4, 0xFFFFFFFF, 0xFFEADDFF, 0xFF21005D,
                    0xFF1D1B20, 0xFF49454F, 0xFF79747E, 0xFFCAC4D0,
                    0xFFB3261E, 0xFFF9DEDC, 0xFF410E0B);
        }
    }

    public static int dp(Context ctx, int dp) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, ctx.getResources().getDisplayMetrics());
    }

    public static int withAlpha(int color, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        return (color & 0x00FFFFFF) | (a << 24);
    }

    public static int blend(int c1, int c2, float ratio) {
        float inv = 1f - ratio;
        return Color.rgb(
                Math.round(Color.red(c1) * inv + Color.red(c2) * ratio),
                Math.round(Color.green(c1) * inv + Color.green(c2) * ratio),
                Math.round(Color.blue(c1) * inv + Color.blue(c2) * ratio));
    }

    public static Typeface fontMedium() {
        return Typeface.create("sans-serif-medium", Typeface.NORMAL);
    }

    public static Typeface fontRegular() {
        return Typeface.create("sans-serif", Typeface.NORMAL);
    }

    public static Typeface fontMono() {
        return Typeface.create("monospace", Typeface.NORMAL);
    }

    public static GradientDrawable roundedShape(Context ctx, int fillColor, int strokeColor,
                                                int strokeDp, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fillColor);
        d.setCornerRadius(dp(ctx, radiusDp));
        if (strokeColor != 0 && strokeDp > 0) {
            d.setStroke(dp(ctx, strokeDp), strokeColor);
        }
        return d;
    }

    public static Drawable rippleSurface(Context ctx, int fillColor, int strokeColor,
                                         int strokeDp, int radiusDp, int rippleBaseColor) {
        GradientDrawable content = roundedShape(ctx, fillColor, strokeColor, strokeDp, radiusDp);
        GradientDrawable mask = roundedShape(ctx, 0xFFFFFFFF, 0, 0, radiusDp);
        return new RippleDrawable(
                ColorStateList.valueOf(withAlpha(rippleBaseColor, 0.12f)),
                content, mask);
    }

    public static LinearLayout makeCard(Context ctx, boolean heroTint) {
        Palette p = colors(ctx);
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        int bg = heroTint ? blend(p.surfaceContainer, p.primaryContainer, p.isDark ? 0.28f : 0.36f)
                : p.surfaceContainer;
        int stroke = heroTint ? withAlpha(p.primary, 0.28f) : 0;
        card.setBackground(roundedShape(ctx, bg, stroke, heroTint ? 1 : 0, RADIUS_CARD));
        int ph = dp(ctx, 18);
        int pv = dp(ctx, 16);
        card.setPadding(ph, pv, ph, pv);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(ctx, 8);
        card.setLayoutParams(lp);
        return card;
    }

    public static TextView makeText(Context ctx, String text, float sp, boolean medium, int color) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        tv.setTypeface(medium ? fontMedium() : fontRegular());
        return tv;
    }

    public static TextView makePillBadge(Context ctx, String text, boolean accent) {
        Palette p = colors(ctx);
        TextView tv = makeText(ctx, text, 11, true, accent ? p.onPrimaryContainer : p.onSurfaceVariant);
        tv.setBackground(roundedShape(
                ctx,
                accent ? p.primaryContainer : p.surfaceContainerHigh,
                0, 0, RADIUS_PILL));
        tv.setPadding(dp(ctx, 10), dp(ctx, 4), dp(ctx, 10), dp(ctx, 4));
        tv.setSingleLine(true);
        return tv;
    }

    public enum ButtonStyle { FILLED, TONAL, OUTLINED, TEXT }

    public static TextView makeButton(Context ctx, String label, ButtonStyle style,
                                      View.OnClickListener listener) {
        Palette p = colors(ctx);
        TextView btn = new TextView(ctx);
        btn.setText(label);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        btn.setTypeface(fontMedium());
        btn.setAllCaps(false);
        btn.setStateListAnimator(null);
        btn.setGravity(Gravity.CENTER);
        btn.setMinHeight(dp(ctx, 40));
        btn.setSingleLine(true);
        btn.setEllipsize(TextUtils.TruncateAt.END);
        btn.setPadding(dp(ctx, 14), dp(ctx, 8), dp(ctx, 14), dp(ctx, 8));
        switch (style) {
            case FILLED:
                btn.setTextColor(p.onPrimary);
                btn.setBackground(rippleSurface(ctx, p.primary, 0, 0, RADIUS_PILL, p.onPrimary));
                break;
            case TONAL:
                btn.setTextColor(p.onPrimaryContainer);
                btn.setBackground(rippleSurface(ctx, p.primaryContainer, 0, 0, RADIUS_PILL, p.onPrimaryContainer));
                break;
            case OUTLINED:
                btn.setTextColor(p.primary);
                btn.setBackground(rippleSurface(ctx, Color.TRANSPARENT, p.outline, 1, RADIUS_PILL, p.primary));
                break;
            case TEXT:
            default:
                btn.setTextColor(p.primary);
                btn.setBackground(rippleSurface(ctx, Color.TRANSPARENT, 0, 0, RADIUS_PILL, p.primary));
                break;
        }
        btn.setClickable(true);
        btn.setFocusable(true);
        if (listener != null) btn.setOnClickListener(listener);
        return btn;
    }

    public static TextView makePresetChip(Context ctx, String label, boolean selected,
                                          View.OnClickListener listener) {
        Palette p = colors(ctx);
        TextView chip = new TextView(ctx);
        chip.setText(label);
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        chip.setTypeface(fontMedium());
        chip.setGravity(Gravity.CENTER);
        chip.setMinHeight(dp(ctx, 40));
        chip.setSingleLine(true);
        chip.setPadding(dp(ctx, 8), dp(ctx, 8), dp(ctx, 8), dp(ctx, 8));
        stylePresetChip(ctx, chip, selected);
        chip.setClickable(true);
        chip.setFocusable(true);
        if (listener != null) chip.setOnClickListener(listener);
        return chip;
    }

    public static TextView makeActionChip(Context ctx, String label, View.OnClickListener listener) {
        Palette p = colors(ctx);
        TextView chip = new TextView(ctx);
        chip.setText(label);
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        chip.setTypeface(fontMedium());
        chip.setGravity(Gravity.CENTER);
        chip.setMinHeight(dp(ctx, 40));
        chip.setSingleLine(true);
        chip.setPadding(dp(ctx, 14), dp(ctx, 8), dp(ctx, 14), dp(ctx, 8));
        chip.setTextColor(p.primary);
        chip.setBackground(rippleSurface(ctx, Color.TRANSPARENT, p.primary, 1, RADIUS_PILL, p.primary));
        chip.setClickable(true);
        chip.setFocusable(true);
        if (listener != null) chip.setOnClickListener(listener);
        return chip;
    }

    public static void stylePresetChip(Context ctx, TextView chip, boolean selected) {
        Palette p = colors(ctx);
        if (selected) {
            chip.setTextColor(p.onPrimary);
            chip.setBackground(rippleSurface(ctx, p.primary, 0, 0, RADIUS_PILL, p.onPrimary));
        } else {
            chip.setTextColor(p.onSurface);
            chip.setBackground(rippleSurface(ctx, p.surfaceContainerHigh, p.outlineVariant, 1, RADIUS_PILL, p.onSurface));
        }
    }

    public static View makeDivider(Context ctx) {
        Palette p = colors(ctx);
        View v = new View(ctx);
        v.setBackgroundColor(withAlpha(p.outlineVariant, 0.55f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(ctx, 1)));
        lp.topMargin = dp(ctx, 10);
        lp.bottomMargin = dp(ctx, 10);
        v.setLayoutParams(lp);
        return v;
    }

    // -------------------------------------------------------------- M3 Switch

    private static final class ThumbCircleDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int boxW;
        private final int boxH;
        private final float radiusPx;
        private final float edgeCenterOffsetPx;
        private final boolean checkedState;

        ThumbCircleDrawable(int boxW, int boxH, float diameterPx, float edgeCenterOffsetPx,
                            boolean checkedState, int color) {
            this.boxW = boxW;
            this.boxH = boxH;
            this.radiusPx = diameterPx * 0.5f;
            this.edgeCenterOffsetPx = edgeCenterOffsetPx;
            this.checkedState = checkedState;
            this.paint.setColor(color);
            this.paint.setStyle(Paint.Style.FILL);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float cx = checkedState ? (b.right - edgeCenterOffsetPx) : (b.left + edgeCenterOffsetPx);
            canvas.drawCircle(cx, b.exactCenterY(), radiusPx, paint);
        }

        @Override public int getIntrinsicWidth() { return boxW; }
        @Override public int getIntrinsicHeight() { return boxH; }
        @Override public boolean getPadding(Rect padding) { padding.set(0, 0, 0, 0); return false; }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    public static Switch makeSwitch(Context ctx) {
        Palette p = colors(ctx);
        Switch sw = new Switch(ctx);
        sw.setShowText(false);
        sw.setText("");
        sw.setMinHeight(dp(ctx, 44));
        sw.setSwitchMinWidth(dp(ctx, 52));
        sw.setPadding(dp(ctx, 8), 0, 0, 0);

        int trackW = dp(ctx, 52);
        int trackH = dp(ctx, 32);
        int halfH = dp(ctx, 16);

        GradientDrawable trackOn = new GradientDrawable();
        trackOn.setCornerRadius(halfH);
        trackOn.setColor(p.primary);
        trackOn.setSize(trackW, trackH);

        GradientDrawable trackOff = new GradientDrawable();
        trackOff.setCornerRadius(halfH);
        trackOff.setColor(p.surfaceContainerHigh);
        trackOff.setStroke(dp(ctx, 2), p.outline);
        trackOff.setSize(trackW, trackH);

        StateListDrawable track = new StateListDrawable();
        track.addState(new int[]{android.R.attr.state_checked}, trackOn);
        track.addState(new int[]{}, trackOff);

        int thumbBoxW = dp(ctx, 26);
        StateListDrawable thumb = new StateListDrawable();
        thumb.addState(new int[]{android.R.attr.state_checked},
                new ThumbCircleDrawable(thumbBoxW, trackH, dp(ctx, 24), halfH, true, p.onPrimary));
        thumb.addState(new int[]{},
                new ThumbCircleDrawable(thumbBoxW, trackH, dp(ctx, 16), halfH, false, p.onSurfaceVariant));

        sw.setTrackDrawable(track);
        sw.setThumbDrawable(thumb);
        sw.setThumbTextPadding(0);
        sw.setTrackTintList(null);
        sw.setThumbTintList(null);
        return sw;
    }

    // --------------------------------------------------- M3 Expressive Slider

    public interface OnSliderChangeListener {
        /** Called immediately on value change (throttled during drag, always fired on ACTION_UP). */
        void onValueChanged(float value, boolean fromUser, boolean finished);
    }

    /**
     * Pure-Canvas M3 Expressive Slider (replaces raw SeekBar):
     * - Thick rounded active/inactive pill track + crisp vertical thumb handle with M3 gap
     * - Optional center/default tick mark
     * - 44dp touch target, blocks parent ScrollView hijack during horizontal drag
     * - Built-in throttle (<= 60ms) so dragging feels instant while keeping DSP/IPC silky smooth
     */
    public static final class M3SliderView extends View {
        private final float minVal;
        private final float maxVal;
        private final float step;
        private final float defaultVal;
        private final boolean hero;
        private final Palette palette;

        private float currentVal;
        private boolean dragging;
        private long lastDispatchMs;
        private OnSliderChangeListener listener;

        private final Paint activePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint inactivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        public M3SliderView(Context ctx, float minVal, float maxVal, float step,
                            float defaultVal, boolean hero) {
            super(ctx);
            this.minVal = minVal;
            this.maxVal = maxVal;
            this.step = step > 0f ? step : 0.01f;
            this.defaultVal = defaultVal;
            this.hero = hero;
            this.currentVal = clampStep(defaultVal);
            this.palette = colors(ctx);

            activePaint.setColor(palette.primary);
            inactivePaint.setColor(palette.isDark
                    ? withAlpha(palette.outline, 0.35f)
                    : withAlpha(palette.outlineVariant, 0.85f));
            thumbPaint.setColor(palette.primary);
            tickPaint.setColor(withAlpha(palette.onSurfaceVariant, 0.45f));
            setMinimumHeight(dp(ctx, hero ? 48 : 42));
            setClickable(true);
        }

        public void setOnSliderChangeListener(OnSliderChangeListener l) {
            this.listener = l;
        }

        public float getValue() {
            return currentVal;
        }

        public void setValue(float v) {
            float snapped = clampStep(v);
            if (Math.abs(snapped - currentVal) > 1e-5f) {
                currentVal = snapped;
                invalidate();
            }
        }

        private float clampStep(float v) {
            if (Float.isNaN(v)) v = defaultVal;
            float clamped = Math.max(minVal, Math.min(maxVal, v));
            float steps = Math.round((clamped - minVal) / step);
            float snapped = minVal + steps * step;
            return Math.max(minVal, Math.min(maxVal, snapped));
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int h = dp(getContext(), hero ? 48 : 42);
            int w = MeasureSpec.getSize(widthMeasureSpec);
            setMeasuredDimension(w, resolveSize(h, heightMeasureSpec));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            Context ctx = getContext();
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float padH = dp(ctx, 6);
            float trackH = dp(ctx, hero ? 16 : 10);
            float trackR = trackH * 0.5f;
            float thumbW = dp(ctx, dragging ? 6 : 4);
            float thumbH = dp(ctx, hero ? 34 : 26);
            float gap = dp(ctx, 5);

            float usableW = Math.max(1f, w - 2f * padH);
            float frac = (maxVal > minVal) ? ((currentVal - minVal) / (maxVal - minVal)) : 0f;
            float cx = padH + frac * usableW;
            float cy = h * 0.5f;

            // Active track (left of thumb)
            float activeRight = cx - thumbW * 0.5f - gap;
            if (activeRight > padH + 2f) {
                rect.set(padH, cy - trackH * 0.5f, activeRight, cy + trackH * 0.5f);
                canvas.drawRoundRect(rect, trackR, trackR, activePaint);
            }

            // Inactive track (right of thumb)
            float inactiveLeft = cx + thumbW * 0.5f + gap;
            if (w - padH > inactiveLeft + 2f) {
                rect.set(inactiveLeft, cy - trackH * 0.5f, w - padH, cy + trackH * 0.5f);
                canvas.drawRoundRect(rect, trackR, trackR, inactivePaint);
            }

            // Default/zero tick dot on inactive/active track
            if (defaultVal > minVal && defaultVal < maxVal) {
                float defFrac = (defaultVal - minVal) / (maxVal - minVal);
                float dx = padH + defFrac * usableW;
                if (Math.abs(dx - cx) > dp(ctx, 8)) {
                    canvas.drawCircle(dx, cy, dp(ctx, 2), tickPaint);
                }
            }

            // Vertical M3 Expressive pill handle
            rect.set(cx - thumbW * 0.5f, cy - thumbH * 0.5f, cx + thumbW * 0.5f, cy + thumbH * 0.5f);
            canvas.drawRoundRect(rect, thumbW * 0.5f, thumbW * 0.5f, thumbPaint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (!isEnabled()) return false;
            float padH = dp(getContext(), 6);
            float usableW = Math.max(1f, getWidth() - 2f * padH);
            float frac = Math.max(0f, Math.min(1f, (event.getX() - padH) / usableW));
            float next = clampStep(minVal + frac * (maxVal - minVal));

            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                dragging = true;
                ViewParent parent = getParent();
                if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
                updateFromTouch(next, false);
                return true;
            } else if (action == MotionEvent.ACTION_MOVE) {
                updateFromTouch(next, false);
                return true;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                dragging = false;
                ViewParent parent = getParent();
                if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
                updateFromTouch(next, true);
                return true;
            }
            return super.onTouchEvent(event);
        }

        private void updateFromTouch(float next, boolean finished) {
            boolean changed = Math.abs(next - currentVal) > 1e-5f;
            currentVal = next;
            invalidate();
            if (listener == null) return;
            long now = System.currentTimeMillis();
            if (finished || (changed && (now - lastDispatchMs >= 55L))) {
                lastDispatchMs = now;
                listener.onValueChanged(currentVal, true, finished);
            }
        }
    }

    // ------------------------------------------------------- M3 Bottom Sheet

    private static final class MaxHeightScrollView extends ScrollView {
        private final int maxHeightPx;

        MaxHeightScrollView(Context ctx, int maxHeightPx) {
            super(ctx);
            this.maxHeightPx = maxHeightPx;
            setVerticalScrollBarEnabled(false);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxHeightPx, MeasureSpec.AT_MOST));
        }
    }

    public static final class BottomSheet {
        public final Dialog dialog;
        public final LinearLayout body;
        public final LinearLayout footer;

        BottomSheet(Dialog dialog, LinearLayout body, LinearLayout footer) {
            this.dialog = dialog;
            this.body = body;
            this.footer = footer;
        }

        public void show() {
            dialog.show();
            Window w = dialog.getWindow();
            if (w != null) {
                w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
                if (Build.VERSION.SDK_INT >= 30) {
                    w.setDecorFitsSystemWindows(false);
                    WindowInsetsController ctrl = w.getInsetsController();
                    if (ctrl != null) {
                        Palette p = colors(dialog.getContext());
                        int mask = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                        ctrl.setSystemBarsAppearance(p.isDark ? 0 : mask, mask);
                    }
                }
                w.setNavigationBarColor(Color.TRANSPARENT);
                w.setStatusBarColor(Color.TRANSPARENT);
            }
        }

        public void dismiss() {
            try { dialog.dismiss(); } catch (Throwable ignored) {}
        }
    }

    public static BottomSheet createBottomSheet(Context ctx, String title, String subtitle) {
        Palette p = colors(ctx);
        final Dialog dlg = new Dialog(ctx, android.R.style.Theme_DeviceDefault_NoActionBar);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            w.setStatusBarColor(Color.TRANSPARENT);
            w.setNavigationBarColor(Color.TRANSPARENT);
            if (Build.VERSION.SDK_INT >= 30) w.setDecorFitsSystemWindows(false);
        }

        FrameLayout scrim = new FrameLayout(ctx);
        scrim.setBackgroundColor(Color.argb(135, 0, 0, 0));
        scrim.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dlg.dismiss(); }
        });

        final LinearLayout sheet = new LinearLayout(ctx);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setClickable(true);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(p.surfaceContainer);
        float r = dp(ctx, RADIUS_PILL);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sheet.setBackground(bg);
        final int ph = dp(ctx, 20);
        final int pt = dp(ctx, 12);
        final int pbBase = dp(ctx, 28);
        sheet.setPadding(ph, pt, ph, pbBase);
        scrim.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int navBot = insets.getSystemWindowInsetBottom();
                sheet.setPadding(ph, pt, ph, Math.max(pbBase, navBot + dp(ctx, 16)));
                return insets;
            }
        });

        View handle = new View(ctx);
        handle.setBackground(roundedShape(ctx, p.outlineVariant, 0, 0, RADIUS_PILL));
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp(ctx, 36), dp(ctx, 4));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.bottomMargin = dp(ctx, 12);
        sheet.addView(handle, hLp);

        sheet.addView(makeText(ctx, title, 18, true, p.onSurface));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = makeText(ctx, subtitle, 12, false, p.onSurfaceVariant);
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sLp.topMargin = dp(ctx, 4);
            sheet.addView(sub, sLp);
        }

        LinearLayout body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.VERTICAL);
        int maxH = (int) (ctx.getResources().getDisplayMetrics().heightPixels * 0.56f);
        MaxHeightScrollView sv = new MaxHeightScrollView(ctx, maxH);
        sv.addView(body, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        svLp.topMargin = dp(ctx, 12);
        sheet.addView(sv, svLp);

        LinearLayout footer = new LinearLayout(ctx);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fLp.topMargin = dp(ctx, 12);
        sheet.addView(footer, fLp);

        scrim.addView(sheet, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        dlg.setContentView(scrim, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return new BottomSheet(dlg, body, footer);
    }

    /** Centered Material 3 Dialog (28dp rounded surfaceContainer card, soft-keyboard friendly). */
    public static BottomSheet createM3Dialog(Context ctx, String title, String subtitle) {
        Palette p = colors(ctx);
        final Dialog dlg = new Dialog(ctx, android.R.style.Theme_DeviceDefault_NoActionBar);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            w.setStatusBarColor(Color.TRANSPARENT);
            w.setNavigationBarColor(Color.TRANSPARENT);
            if (Build.VERSION.SDK_INT >= 30) w.setDecorFitsSystemWindows(false);
        }

        FrameLayout scrim = new FrameLayout(ctx);
        scrim.setBackgroundColor(Color.argb(145, 0, 0, 0));
        scrim.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dlg.dismiss(); }
        });

        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setClickable(true);
        card.setBackground(roundedShape(ctx, p.surfaceContainer, p.outlineVariant, 1, RADIUS_PILL));
        int pad = dp(ctx, 22);
        card.setPadding(pad, pad, pad, dp(ctx, 18));

        card.addView(makeText(ctx, title, 19, true, p.onSurface));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = makeText(ctx, subtitle, 12, false, p.onSurfaceVariant);
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sLp.topMargin = dp(ctx, 4);
            card.addView(sub, sLp);
        }

        LinearLayout body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = dp(ctx, 14);
        card.addView(body, bLp);

        LinearLayout footer = new LinearLayout(ctx);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fLp.topMargin = dp(ctx, 18);
        card.addView(footer, fLp);

        FrameLayout.LayoutParams cLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        int marginH = dp(ctx, 24);
        cLp.setMargins(marginH, dp(ctx, 24), marginH, dp(ctx, 24));
        scrim.addView(card, cLp);
        dlg.setContentView(scrim, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return new BottomSheet(dlg, body, footer);
    }
}
