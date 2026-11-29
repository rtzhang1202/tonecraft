package io.github.rtzhang.tonecraft.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/**
 * Reusable M3 parameter row builders:
 * - SliderRow: title + non-redundant value pill + M3SliderView + min/max hints + Chinese explanation
 * - SwitchRow: title + Chinese explanation + trailing M3 Switch
 * - CollapsibleSection: clean M3 accordion row inside cards to expose all 30+ parameters without clutter
 */
public final class ParamRowBuilder {

    public interface ValueFormatter {
        String format(float v);
    }

    public static final class SliderRow {
        public final LinearLayout root;
        public final TextView valueTv;
        public final UiTheme.M3SliderView slider;
        private final ValueFormatter formatter;

        SliderRow(LinearLayout root, TextView valueTv, UiTheme.M3SliderView slider, ValueFormatter formatter) {
            this.root = root;
            this.valueTv = valueTv;
            this.slider = slider;
            this.formatter = formatter;
        }

        public void setValueSilently(float v) {
            slider.setValue(v);
            valueTv.setText(formatter.format(slider.getValue()));
        }
    }

    public static final class SwitchRow {
        public final LinearLayout root;
        public final Switch sw;
        private boolean suppress;

        SwitchRow(LinearLayout root, Switch sw) {
            this.root = root;
            this.sw = sw;
        }

        public void setCheckedSilently(boolean checked) {
            suppress = true;
            sw.setChecked(checked);
            suppress = false;
        }

        boolean isSuppressed() {
            return suppress;
        }
    }

    public interface OnSwitchToggle {
        void onToggle(boolean checked);
    }

    private ParamRowBuilder() {
    }

    public static SliderRow makeSliderRow(
            Context ctx,
            String title,
            String leftHint,
            String rightHint,
            String description,
            float min,
            float max,
            float step,
            float defaultVal,
            boolean hero,
            final ValueFormatter formatter,
            final UiTheme.OnSliderChangeListener onChanged) {

        UiTheme.Palette p = UiTheme.colors(ctx);
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = UiTheme.dp(ctx, hero ? 4 : 10);
        box.setLayoutParams(blp);

        // Header: title on left, non-redundant formatted numeric value pill on right
        LinearLayout head = new LinearLayout(ctx);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView titleTv = UiTheme.makeText(ctx, title, hero ? 16 : 14, true, p.onSurface);
        titleTv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(titleTv);

        final TextView valTv = UiTheme.makeText(ctx, formatter.format(defaultVal),
                hero ? 15 : 13, true, hero ? p.onPrimaryContainer : p.primary);
        valTv.setTypeface(UiTheme.fontMono());
        valTv.setBackground(UiTheme.roundedShape(
                ctx,
                hero ? p.primaryContainer : p.surfaceContainerHigh,
                0, 0, UiTheme.RADIUS_PILL));
        valTv.setPadding(UiTheme.dp(ctx, 10), UiTheme.dp(ctx, 3), UiTheme.dp(ctx, 10), UiTheme.dp(ctx, 3));
        valTv.setSingleLine(true);
        head.addView(valTv);
        box.addView(head);

        // M3 Expressive Slider
        final UiTheme.M3SliderView slider = new UiTheme.M3SliderView(ctx, min, max, step, defaultVal, hero);
        slider.setOnSliderChangeListener(new UiTheme.OnSliderChangeListener() {
            @Override
            public void onValueChanged(float value, boolean fromUser, boolean finished) {
                valTv.setText(formatter.format(value));
                if (onChanged != null) {
                    onChanged.onValueChanged(value, fromUser, finished);
                }
            }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = UiTheme.dp(ctx, 2);
        box.addView(slider, slp);

        // Optional edge scale labels
        if (leftHint != null || rightHint != null) {
            LinearLayout scaleRow = new LinearLayout(ctx);
            scaleRow.setOrientation(LinearLayout.HORIZONTAL);
            TextView lTv = UiTheme.makeText(ctx, leftHint != null ? leftHint : "", 11, false, p.onSurfaceVariant);
            lTv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView rTv = UiTheme.makeText(ctx, rightHint != null ? rightHint : "", 11, false, p.onSurfaceVariant);
            rTv.setGravity(Gravity.END);
            scaleRow.addView(lTv);
            scaleRow.addView(rTv);
            box.addView(scaleRow);
        }

        // Wrapped Chinese explanation text (never truncated)
        if (description != null && !description.isEmpty()) {
            TextView descTv = UiTheme.makeText(ctx, description, 12, false, p.onSurfaceVariant);
            descTv.setLineSpacing(UiTheme.dp(ctx, 2), 1.0f);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.topMargin = UiTheme.dp(ctx, 4);
            box.addView(descTv, dlp);
        }

        return new SliderRow(box, valTv, slider, formatter);
    }

    public static SwitchRow makeSwitchRow(
            Context ctx,
            String title,
            String description,
            boolean initialChecked,
            final OnSwitchToggle onToggle) {

        UiTheme.Palette p = UiTheme.colors(ctx);
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = UiTheme.dp(ctx, 8);
        row.setLayoutParams(rlp);

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.rightMargin = UiTheme.dp(ctx, 12);
        textCol.setLayoutParams(tlp);

        textCol.addView(UiTheme.makeText(ctx, title, 14, true, p.onSurface));
        if (description != null && !description.isEmpty()) {
            TextView d = UiTheme.makeText(ctx, description, 12, false, p.onSurfaceVariant);
            d.setLineSpacing(UiTheme.dp(ctx, 2), 1.0f);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.topMargin = UiTheme.dp(ctx, 2);
            textCol.addView(d, dlp);
        }
        row.addView(textCol);

        final Switch sw = UiTheme.makeSwitch(ctx);
        sw.setChecked(initialChecked);
        final SwitchRow holder = new SwitchRow(row, sw);
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (!holder.isSuppressed() && onToggle != null) {
                    onToggle.onToggle(isChecked);
                }
            }
        });
        row.addView(sw);
        return holder;
    }

    /** Clean collapsible subgroup container inside a card so every single parameter is reachable. */
    public static LinearLayout makeCollapsibleGroup(
            Context ctx,
            String title,
            String subtitle,
            boolean initiallyExpanded,
            LinearLayout parentCard) {

        UiTheme.Palette p = UiTheme.colors(ctx);
        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackground(UiTheme.rippleSurface(
                ctx, p.surfaceContainerHigh, 0, 0, UiTheme.RADIUS_INPUT, p.onSurface));
        header.setPadding(UiTheme.dp(ctx, 14), UiTheme.dp(ctx, 10), UiTheme.dp(ctx, 14), UiTheme.dp(ctx, 10));
        header.setClickable(true);
        header.setFocusable(true);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = UiTheme.dp(ctx, 10);
        header.setLayoutParams(hlp);

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.rightMargin = UiTheme.dp(ctx, 12);
        col.setLayoutParams(clp);
        col.addView(UiTheme.makeText(ctx, title, 14, true, p.onSurface));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView subTv = UiTheme.makeText(ctx, subtitle, 11, false, p.onSurfaceVariant);
            subTv.setLineSpacing(UiTheme.dp(ctx, 2), 1.0f);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = UiTheme.dp(ctx, 2);
            col.addView(subTv, slp);
        }
        header.addView(col);

        final TextView arrow = UiTheme.makeText(ctx, initiallyExpanded ? "收起 ▴" : "展开 ▾",
                12, true, p.primary);
        arrow.setSingleLine(true);
        header.addView(arrow);
        parentCard.addView(header);

        final LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(UiTheme.dp(ctx, 4), UiTheme.dp(ctx, 4), UiTheme.dp(ctx, 4), UiTheme.dp(ctx, 4));
        content.setVisibility(initiallyExpanded ? View.VISIBLE : View.GONE);
        parentCard.addView(content);

        header.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean next = (content.getVisibility() != View.VISIBLE);
                content.setVisibility(next ? View.VISIBLE : View.GONE);
                arrow.setText(next ? "收起 ▴" : "展开 ▾");
            }
        });
        return content;
    }
}
