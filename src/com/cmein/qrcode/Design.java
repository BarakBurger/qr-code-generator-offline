package com.cmein.qrcode;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The design system: one place for colour, spacing, type and the shapes of the
 * controls, so every part of the form is built from the same pieces.
 *
 * <p>A single column of quiet neutrals with one warm accent reserved for the
 * action in hand, because the QR code itself is pure black on white and must be
 * the highest contrast thing on the screen. Light and dark are a designed pair,
 * not an inversion. Nothing is said with colour alone: errors carry their text.
 */
final class Design {

    // --- spacing, on a 4dp rhythm --------------------------------------------
    static final int XS = 4, SM = 8, MD = 12, LG = 16, XL = 24, XXL = 32;

    // --- type scale, in sp so it follows the system text size ----------------
    static final float OVERLINE = 11.5f, CAPTION = 13f, BODY = 15f,
            TITLE = 17f, SECTION = 21f, DISPLAY = 28f;

    private static final int CARD_RADIUS = 18, CONTROL_RADIUS = 14, CHIP_RADIUS = 12;

    /** Every control is at least this tall. */
    static final int TOUCH = 56;

    final Context ctx;
    final boolean dark;

    /** Page background, the card surface above it, a sunken field, the hairline. */
    final int background, surface, surfaceSunken, border;
    /** Text: full strength, quieter, and quieter still. */
    final int ink, muted, faint;
    /** The accent for the action in hand, and the colour of a problem. */
    final int accent, onAccent, accentWash, accentInk, danger, dangerWash;

    Design(Context ctx) {
        this.ctx = ctx;
        this.dark = (ctx.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        if (dark) {
            background = 0xFF0E1013;
            surface = 0xFF171A1F;
            surfaceSunken = 0xFF11141A;
            border = 0xFF2A2F38;
            ink = 0xFFE9ECF1;
            muted = 0xFFAFB8C4;
            faint = 0xFF8A93A0;
            accent = 0xFFFDB174;
            onAccent = 0xFF24150A;
            accentWash = 0xFF2A1C10;
            accentInk = 0xFFFDB174;
            danger = 0xFFFFA79B;
            dangerWash = 0xFF2E1613;
        } else {
            background = 0xFFF5F6F9;
            surface = 0xFFFFFFFF;
            surfaceSunken = 0xFFEEF0F4;
            border = 0xFFDCE0E7;
            ink = 0xFF14171C;
            muted = 0xFF4C5563;
            faint = 0xFF5F6874;
            accent = 0xFF9A3412;
            onAccent = 0xFFFFFFFF;
            accentWash = 0xFFFBEDE5;
            accentInk = 0xFF8A2F10;
            danger = 0xFF9B1C1C;
            dangerWash = 0xFFFCEAEA;
        }
    }

    int dp(float n) {
        return Math.round(n * ctx.getResources().getDisplayMetrics().density);
    }

    // --- text ----------------------------------------------------------------

    private TextView base(float size, int color, int weight) {
        TextView v = new TextView(ctx);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        v.setTextColor(color);
        v.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL), weight);
        v.setLineSpacing(dp(2.5f), 1f);
        return v;
    }

    /** A small all-caps label that names a field or a section without shouting. */
    TextView overline(String text) {
        TextView v = base(OVERLINE, faint, Typeface.BOLD);
        v.setText(text.toUpperCase());
        v.setLetterSpacing(0.14f);
        return v;
    }

    /** The visible label above a field. Never a placeholder standing in for one. */
    TextView fieldLabel(String text) {
        TextView v = base(CAPTION, muted, Typeface.BOLD);
        v.setText(text);
        v.setLetterSpacing(0.02f);
        return v;
    }

    TextView display(String text) {
        TextView v = base(DISPLAY, ink, Typeface.BOLD);
        v.setText(text);
        v.setLineSpacing(0, 1.05f);
        return v;
    }

    TextView section(String text) {
        TextView v = base(SECTION, ink, Typeface.BOLD);
        v.setText(text);
        return v;
    }

    TextView title(String text) {
        TextView v = base(TITLE, ink, Typeface.BOLD);
        v.setText(text);
        return v;
    }

    TextView body(String text) {
        TextView v = base(BODY, muted, Typeface.NORMAL);
        v.setText(text);
        return v;
    }

    /** Helper text under a field: what to put in it, in plain words. */
    TextView helper(String text) {
        TextView v = base(CAPTION, faint, Typeface.NORMAL);
        v.setText(text);
        return v;
    }

    /** What went wrong and how to fix it. Hidden until the field is left. */
    TextView error() {
        TextView v = base(CAPTION, danger, Typeface.BOLD);
        v.setVisibility(View.GONE);
        return v;
    }

    TextView caption(String text) {
        TextView v = base(CAPTION, muted, Typeface.NORMAL);
        v.setText(text);
        return v;
    }

    /** The encoded payload, in a monospaced face so every character is visible. */
    TextView mono(String text) {
        TextView v = base(CAPTION, muted, Typeface.NORMAL);
        v.setTypeface(Typeface.MONOSPACE);
        v.setText(text);
        return v;
    }

    // --- shapes --------------------------------------------------------------

    GradientDrawable shape(int fill, int strokeColor, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radius));
        if (strokeColor != Color.TRANSPARENT) {
            g.setStroke(Math.max(1, dp(1)), strokeColor);
        }
        return g;
    }

    /** A pressed state you can see, on any surface, without moving the layout. */
    Drawable pressable(Drawable face, int tint) {
        return new RippleDrawable(
                ColorStateList.valueOf(withAlpha(tint, dark ? 64 : 40)), face, null);
    }

    static int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    // --- containers ----------------------------------------------------------

    LinearLayout column() {
        LinearLayout v = new LinearLayout(ctx);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }

    LinearLayout row() {
        LinearLayout v = new LinearLayout(ctx);
        v.setOrientation(LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }

    LinearLayout card() {
        LinearLayout v = column();
        v.setBackground(shape(surface, border, CARD_RADIUS));
        v.setPadding(dp(LG), dp(LG), dp(LG), dp(LG));
        return v;
    }

    ImageView icon(int drawable, int tint, int size) {
        ImageView v = new ImageView(ctx);
        v.setImageResource(drawable);
        v.setImageTintList(ColorStateList.valueOf(tint));
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        return v;
    }

    // --- controls ------------------------------------------------------------

    /** The one filled action on the screen. Everything else is quieter than this. */
    TextView primaryButton(String label, Runnable click) {
        return buttonFace(label, onAccent, accent, Color.TRANSPARENT, onAccent, click);
    }

    /** A supporting action: outlined, clearly below the primary one. */
    TextView secondaryButton(String label, Runnable click) {
        return buttonFace(label, ink, Color.TRANSPARENT, border, ink, click);
    }

    private TextView buttonFace(String label, int textColor, int fill, int stroke,
                                int ripple, Runnable click) {
        TextView v = base(BODY, textColor, Typeface.BOLD);
        v.setText(label);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(TOUCH));
        v.setPadding(dp(LG), dp(LG), dp(LG), dp(LG));
        v.setBackground(pressable(shape(fill, stroke, CONTROL_RADIUS), ripple));
        v.setClickable(true);
        v.setFocusable(true);
        v.setOnClickListener(w -> click.run());
        return v;
    }

    /** Disabled: visibly out of reach, announced as such, and genuinely inert. */
    void setEnabled(View v, boolean enabled) {
        v.setEnabled(enabled);
        v.setClickable(enabled);
        v.setAlpha(enabled ? 1f : 0.38f);
    }

    /**
     * One choice out of several, shown in full rather than hidden behind a menu.
     * The chosen one is filled and says so to a screen reader; the rest are
     * outlined, so the state is not carried by colour alone.
     */
    TextView chip(String label, boolean selected, Runnable click) {
        TextView v = base(CAPTION, selected ? onAccent : ink, Typeface.BOLD);
        v.setText(label);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(TOUCH));
        v.setMinWidth(dp(TOUCH));
        v.setPadding(dp(LG), dp(MD), dp(LG), dp(MD));
        v.setBackground(pressable(
                shape(selected ? accent : surface, selected ? Color.TRANSPARENT : border,
                        CHIP_RADIUS),
                selected ? onAccent : ink));
        v.setClickable(true);
        v.setFocusable(true);
        v.setSelected(selected);
        v.setOnClickListener(w -> click.run());
        return v;
    }

    EditText input(int inputType, String hint) {
        EditText v = new EditText(ctx);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, BODY + 1);
        v.setTextColor(ink);
        v.setHintTextColor(faint);
        v.setHint(hint);
        v.setInputType(inputType);
        v.setBackground(shape(surfaceSunken, border, CONTROL_RADIUS));
        v.setPadding(dp(LG), dp(MD), dp(LG), dp(MD));
        v.setMinHeight(dp(TOUCH));
        if ((inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0) {
            v.setGravity(Gravity.TOP | Gravity.START);
            v.setMinLines(3);
        }
        return v;
    }

    /** Marks a field as wrong without relying on the red alone. */
    void markInvalid(EditText field, boolean invalid) {
        field.setBackground(shape(invalid ? dangerWash : surfaceSunken,
                invalid ? danger : border, CONTROL_RADIUS));
    }

    // --- layout helpers ------------------------------------------------------

    static LinearLayout.LayoutParams fill() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    LinearLayout.LayoutParams fill(int topMargin) {
        LinearLayout.LayoutParams lp = fill();
        lp.topMargin = dp(topMargin);
        return lp;
    }

    static LinearLayout.LayoutParams grow() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }

    void space(ViewGroup into, int height) {
        View v = new View(ctx);
        into.addView(v, new LinearLayout.LayoutParams(1, dp(height)));
    }
}
