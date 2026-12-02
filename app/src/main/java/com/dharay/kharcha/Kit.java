package com.dharay.kharcha;

import android.app.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;

/** Reusable, theme-aware building blocks for the code-built UI. */
abstract class Kit extends Activity {
    int dp(float f) {
        return (int) (getResources().getDisplayMetrics().density * f + .5f);
    }

    GradientDrawable round(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    GradientDrawable outline(int fill, int stroke, float radius) {
        GradientDrawable d = round(fill, radius);
        d.setStroke(dp(1), stroke);
        return d;
    }

    GradientDrawable gradient(int a, int b, float radius) {
        GradientDrawable d =
            new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {a, b});
        d.setCornerRadius(dp(radius));
        return d;
    }

    Drawable ripple(Drawable content, float radius) {
        return new RippleDrawable(
            ColorStateList.valueOf(T.RIPPLE), content, round(0xff000000, radius));
    }

    <V extends View> V tap(V v, float radius, Runnable action) {
        v.setForeground(ripple(null, radius));
        v.setClickable(true);
        v.setOnClickListener(x -> action.run());
        return v;
    }

    LinearLayout col() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }

    LinearLayout row() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }

    static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);

    TextView text(String t, float sp, int color) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setLineSpacing(dp(1.5f), 1f);
        return v;
    }

    TextView medium(String t, float sp, int color) {
        TextView v = text(t, sp, color);
        v.setTypeface(MEDIUM);
        return v;
    }

    TextView bold(String t, float sp, int color) {
        TextView v = text(t, sp, color);
        v.setTypeface(BOLD);
        return v;
    }

    TextView single(TextView v) {
        v.setSingleLine(true);
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return v;
    }

    View gap(int size) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        return v;
    }

    void space(ViewGroup p, int size) {
        p.addView(gap(size));
    }

    LinearLayout.LayoutParams weight(float w) {
        return new LinearLayout.LayoutParams(0, -2, w);
    }

    LinearLayout.LayoutParams fill() {
        return new LinearLayout.LayoutParams(-1, -2);
    }

    LinearLayout card(ViewGroup parent) {
        LinearLayout c = col();
        c.setPadding(dp(16), dp(16), dp(16), dp(16));
        c.setBackground(round(T.SURFACE, 22));
        c.setElevation(T.dark ? 0 : dp(0.6f));
        LinearLayout.LayoutParams lp = fill();
        lp.bottomMargin = dp(12);
        parent.addView(c, lp);
        return c;
    }

    /** Card with a title row (title, optional right-side text). */
    LinearLayout section(ViewGroup parent, String title, String right) {
        LinearLayout c = card(parent);
        LinearLayout r = row();
        r.addView(medium(title, 16, T.INK), weight(1));
        if (right != null)
            r.addView(text(right, 12, T.MUTED));
        c.addView(r);
        space(c, 10);
        return c;
    }

    TextView heading(ViewGroup parent, String t) {
        TextView v = medium(t.toUpperCase(java.util.Locale.ROOT), 12, T.MUTED);
        v.setLetterSpacing(0.08f);
        v.setPadding(dp(4), dp(14), 0, dp(8));
        parent.addView(v);
        return v;
    }

    /** Filled or tonal button. */
    TextView button(String title, boolean primary, Runnable action) {
        TextView b = medium(title, 15, primary ? T.ON_PRIMARY : T.PRIMARY);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(18), dp(13), dp(18), dp(13));
        b.setBackground(round(primary ? T.PRIMARY : T.PRIMARY_SOFT, 16));
        b.setMinHeight(dp(48));
        return tap(b, 16, action);
    }

    TextView danger(String title, Runnable action) {
        TextView b = medium(title, 15, T.RED);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(18), dp(13), dp(18), dp(13));
        b.setBackground(round(T.RED_SOFT, 16));
        return tap(b, 16, action);
    }

    void addButton(LinearLayout p, TextView b) {
        LinearLayout.LayoutParams lp = fill();
        lp.topMargin = dp(10);
        p.addView(b, lp);
    }

    TextView chip(String label, boolean selected, Runnable action) {
        TextView c = medium(label, 13, selected ? T.ON_PRIMARY : T.INK);
        c.setPadding(dp(14), dp(8), dp(14), dp(8));
        c.setBackground(selected ? round(T.PRIMARY, 20) : outline(T.SURFACE, T.LINE, 20));
        c.setGravity(Gravity.CENTER);
        return tap(c, 20, action);
    }

    TextView pill(String label, int fg, int bg) {
        TextView c = medium(label, 11, fg);
        c.setPadding(dp(8), dp(3), dp(8), dp(3));
        c.setBackground(round(bg, 10));
        return c;
    }

    /** Line icon on a tinted circle. A name like "#3" draws the number instead. */
    Glyphs.View avatar(String icon, int color, int size) {
        Glyphs.View a = new Glyphs.View(this, icon, color, T.alpha(color, T.dark ? 0x33 : 0x1F));
        if (icon.startsWith("#"))
            a.number = icon.substring(1);
        a.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        return a;
    }

    /** Puts a line icon before the text, tinted like the text. */
    <V extends TextView> V withIcon(V t, String icon, float sizeDp) {
        Glyphs.Drawable d = new Glyphs.Drawable(icon, t.getCurrentTextColor(), dp(sizeDp));
        t.setCompoundDrawablesRelative(d, null, null, null);
        t.setCompoundDrawablePadding(dp(7));
        return t;
    }

    TextView chip(String icon, String label, boolean selected, Runnable action) {
        return withIcon(chip(label, selected, action), icon, 16);
    }

    TextView button(String icon, String title, boolean primary, Runnable action) {
        return withIcon(button(title, primary, action), icon, 18);
    }

    TextView pill(String icon, String label, int fg, int bg) {
        return withIcon(pill(label, fg, bg), icon, 12);
    }

    View divider(int inset) {
        View v = new View(this);
        v.setBackgroundColor(T.LINE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.8f)));
        lp.leftMargin = dp(inset);
        v.setLayoutParams(lp);
        return v;
    }

    EditText input(String hint, String value, int type) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setInputType(type);
        e.setTextSize(16);
        e.setTextColor(T.INK);
        e.setHintTextColor(T.FAINT);
        e.setBackground(round(T.SURFACE2, 14));
        e.setPadding(dp(14), dp(12), dp(14), dp(12));
        return e;
    }

    EditText field(LinearLayout form, String label, String hint, String value, int type) {
        form.addView(fieldLabel(label));
        EditText e = input(hint, value, type);
        form.addView(e, fill());
        space(form, 14);
        return e;
    }

    TextView fieldLabel(String label) {
        TextView t = medium(label, 13, T.MUTED);
        t.setPadding(dp(2), 0, 0, dp(6));
        return t;
    }

    static final int TEXT = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
    static final int MONEY = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL;

    Switch toggle(boolean on) {
        Switch s = new Switch(this);
        s.setChecked(on);
        int[][] states = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new ColorStateList(states, new int[] {T.PRIMARY, T.dark ? 0xff9AA7A4 : 0xffFFFFFF}));
        s.setTrackTintList(new ColorStateList(
            states, new int[] {T.alpha(T.PRIMARY, 0x80), T.dark ? 0xff3A4644 : 0xffC9D3D0}));
        return s;
    }

    /** Segmented control; returns a holder whose [0] is the selected index. */
    int[] segmented(LinearLayout parent, String[] options, int selected, Runnable onChange) {
        int[] state = {selected};
        LinearLayout bar = row();
        bar.setBackground(round(T.SURFACE2, 14));
        bar.setPadding(dp(4), dp(4), dp(4), dp(4));
        TextView[] items = new TextView[options.length];
        Runnable paint = () -> {
            for (int i = 0; i < items.length; i++) {
                boolean on = i == state[0];
                items[i].setTextColor(on ? T.INK : T.MUTED);
                items[i].setBackground(on ? round(T.SURFACE, 11) : null);
                items[i].setElevation(on && !T.dark ? dp(1) : 0);
            }
        };
        for (int i = 0; i < options.length; i++) {
            final int index = i;
            TextView t = medium(options[i], 13, T.MUTED);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(4), dp(9), dp(4), dp(9));
            items[i] = t;
            tap(t, 11, () -> {
                state[0] = index;
                paint.run();
                if (onChange != null)
                    onChange.run();
            });
            bar.addView(t, weight(1));
        }
        paint.run();
        parent.addView(bar, fill());
        return state;
    }

    void toast(String t) {
        Toast.makeText(this, t, Toast.LENGTH_LONG).show();
    }

    /** Settings-style row: icon, title, subtitle, trailing view or chevron. */
    LinearLayout listRow(ViewGroup parent, String emoji, int color, String title, String sub,
        View trailing, Runnable action) {
        LinearLayout r = row();
        r.setPadding(dp(14), dp(12), dp(14), dp(12));
        r.setMinimumHeight(dp(60));
        if (emoji != null) {
            r.addView(avatar(emoji, color, 38));
            r.addView(gap(14));
        }
        LinearLayout t = col();
        t.addView(medium(title, 15, T.INK));
        if (sub != null && !sub.isEmpty()) {
            TextView s = text(sub, 12.5f, T.MUTED);
            s.setMaxLines(4);
            s.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.addView(s);
        }
        r.addView(t, weight(1));
        if (trailing != null)
            r.addView(trailing);
        else if (action != null)
            r.addView(icon("right", T.FAINT, 18));
        if (action != null)
            tap(r, 0, action);
        parent.addView(r, fill());
        return r;
    }

    /** Groups rows in one rounded surface with hairline dividers. */
    LinearLayout group(ViewGroup parent) {
        LinearLayout g = col();
        g.setBackground(round(T.SURFACE, 20));
        g.setClipToOutline(true);
        g.setElevation(T.dark ? 0 : dp(0.6f));
        LinearLayout.LayoutParams lp = fill();
        lp.bottomMargin = dp(8);
        parent.addView(g, lp);
        return g;
    }

    void groupDividers(LinearLayout g, int inset) {
        for (int i = g.getChildCount() - 1; i > 0; i--) g.addView(divider(inset), i);
    }

    /** Bottom sheet with a title, scrolling content and optional sticky primary action. */
    class Sheet {
        final Dialog dialog;
        final LinearLayout content;
        final TextView error;
        Sheet(String title, String subtitle) {
            dialog = new Dialog(Kit.this);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            LinearLayout root = col();
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(T.SURFACE);
            float r = dp(26);
            bg.setCornerRadii(new float[] {r, r, r, r, 0, 0, 0, 0});
            root.setBackground(bg);
            View handle = new View(Kit.this);
            handle.setBackground(round(T.LINE, 3));
            LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(dp(40), dp(5));
            hp.gravity = Gravity.CENTER_HORIZONTAL;
            hp.topMargin = dp(10);
            root.addView(handle, hp);
            LinearLayout head = col();
            head.setPadding(dp(22), dp(14), dp(22), dp(6));
            head.addView(bold(title, 21, T.INK));
            if (subtitle != null)
                head.addView(text(subtitle, 13, T.MUTED));
            root.addView(head);
            ScrollView scroll = new ScrollView(Kit.this);
            content = col();
            content.setPadding(dp(22), dp(10), dp(22), dp(22));
            scroll.addView(content);
            root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
            error = text("", 13, T.RED);
            error.setPadding(dp(22), 0, dp(22), 0);
            error.setVisibility(View.GONE);
            root.addView(error);
            footer = col();
            footer.setPadding(dp(22), dp(4), dp(22), dp(18));
            root.addView(footer);
            dialog.setContentView(root);
            Window w = dialog.getWindow();
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setGravity(Gravity.BOTTOM);
            w.setWindowAnimations(android.R.style.Animation_InputMethod);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            w.setDimAmount(0.45f);
            w.setLayout(-1, -2);
        }
        final LinearLayout footer;
        Sheet primary(String label, ThrowingRunnable action) {
            TextView b = button(label, true, () -> {
                try {
                    action.run();
                } catch (Exception ex) {
                    fail(ex instanceof NumberFormatException || ex instanceof ArithmeticException
                            ? "Enter a valid amount with up to two decimal places."
                            : String.valueOf(ex.getMessage()));
                }
            });
            footer.addView(b, fill());
            return this;
        }
        void fail(String message) {
            error.setText(message);
            error.setVisibility(View.VISIBLE);
            error.setPadding(dp(22), dp(4), dp(22), dp(4));
        }
        Sheet show() {
            dialog.show();
            dialog.getWindow().setLayout(-1, -2);
            return this;
        }
        void dismiss() {
            dialog.dismiss();
        }
    }

    interface ThrowingRunnable {
        void run() throws Exception;
    }

    void confirm(String title, String message, String yes, boolean destructive, Runnable action) {
        AlertDialog d = new AlertDialog.Builder(this)
                            .setTitle(title)
                            .setMessage(message)
                            .setPositiveButton(yes, (x, w) -> action.run())
                            .setNegativeButton("Cancel", null)
                            .show();
        if (destructive)
            d.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(T.RED);
    }

    /** Simple wrap-around layout for chips. */
    static class Flow extends ViewGroup {
        final int hGap, vGap;
        Flow(android.content.Context c, int hGap, int vGap) {
            super(c);
            this.hGap = hGap;
            this.vGap = vGap;
        }
        protected void onMeasure(int ws, int hs) {
            int width = MeasureSpec.getSize(ws) - getPaddingLeft() - getPaddingRight();
            int x = 0, y = 0, lineH = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View c = getChildAt(i);
                if (c.getVisibility() == GONE)
                    continue;
                measureChild(c, MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                if (x > 0 && x + c.getMeasuredWidth() > width) {
                    x = 0;
                    y += lineH + vGap;
                    lineH = 0;
                }
                x += c.getMeasuredWidth() + hGap;
                lineH = Math.max(lineH, c.getMeasuredHeight());
            }
            setMeasuredDimension(MeasureSpec.getSize(ws), y + lineH + getPaddingTop() + getPaddingBottom());
        }
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int width = r - l - getPaddingLeft() - getPaddingRight();
            int x = 0, y = 0, lineH = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View c = getChildAt(i);
                if (c.getVisibility() == GONE)
                    continue;
                if (x > 0 && x + c.getMeasuredWidth() > width) {
                    x = 0;
                    y += lineH + vGap;
                    lineH = 0;
                }
                c.layout(getPaddingLeft() + x, getPaddingTop() + y,
                    getPaddingLeft() + x + c.getMeasuredWidth(),
                    getPaddingTop() + y + c.getMeasuredHeight());
                x += c.getMeasuredWidth() + hGap;
                lineH = Math.max(lineH, c.getMeasuredHeight());
            }
        }
    }

    View icon(String kind, int color, int size) {
        Glyphs.View i = new Glyphs.View(this, kind, color, 0);
        i.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        return i;
    }
}
