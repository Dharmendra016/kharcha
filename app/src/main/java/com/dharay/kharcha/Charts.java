package com.dharay.kharcha;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** Lightweight Canvas charts. Every chart animates in and supports tap-to-inspect. */
final class Charts {
    static float dp(Context c, float v) {
        return c.getResources().getDisplayMetrics().density * v;
    }

    abstract static class Animated extends View {
        float progress = 0f;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        Animated(Context c) {
            super(c);
            text.setColor(T.MUTED);
            text.setTextSize(Charts.dp(c, 11));
        }
        float dp(float v) {
            return Charts.dp(getContext(), v);
        }
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
            a.setDuration(750);
            a.setInterpolator(new DecelerateInterpolator(2f));
            a.addUpdateListener(v -> {
                progress = (float) v.getAnimatedValue();
                invalidate();
            });
            a.start();
        }
    }

    /** Ring chart with a centred headline. */
    static class Donut extends Animated {
        final long[] values;
        final int[] colors;
        final String title, value;
        int selected = -1;
        final String[] labels;
        Donut(Context c, long[] values, int[] colors, String[] labels, String title, String value) {
            super(c);
            this.values = values;
            this.colors = colors;
            this.labels = labels;
            this.title = title;
            this.value = value;
            setContentDescription(title + " " + value);
        }
        protected void onMeasure(int w, int h) {
            int size = MeasureSpec.getSize(w);
            int side = (int) Math.min(size, dp(210));
            setMeasuredDimension(size, side);
        }
        protected void onDraw(Canvas c) {
            long total = 0;
            for (long v : values) total += Math.max(0, v);
            float side = Math.min(getWidth(), getHeight());
            float stroke = dp(24);
            float cx = getWidth() / 2f, cy = getHeight() / 2f, r = side / 2f - stroke / 2f - dp(4);
            RectF box = new RectF(cx - r, cy - r, cx + r, cy + r);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.BUTT);
            p.setStrokeWidth(stroke);
            p.setColor(T.SURFACE2);
            c.drawArc(box, 0, 360, false, p);
            if (total > 0) {
                float start = -90, gap = values.length > 1 ? 1.6f : 0;
                float budget = 360f * progress;
                for (int i = 0; i < values.length; i++) {
                    if (values[i] <= 0)
                        continue;
                    float sweep = 360f * values[i] / total;
                    float drawn = Math.min(sweep, Math.max(0, budget - (start + 90)));
                    if (drawn > gap) {
                        p.setColor(colors[i]);
                        p.setStrokeWidth(i == selected ? stroke + dp(6) : stroke);
                        c.drawArc(box, start + gap / 2, drawn - gap, false, p);
                    }
                    start += sweep;
                }
            }
            p.setStyle(Paint.Style.FILL);
            String head = selected >= 0 ? labels[selected] : title;
            String main = selected >= 0 ? Fmt.money(values[selected]) : value;
            text.setTextAlign(Paint.Align.CENTER);
            text.setColor(T.MUTED);
            text.setTextSize(dp(12));
            text.setTypeface(Typeface.DEFAULT);
            c.drawText(ellipsize(head, r * 1.4f), cx, cy - dp(6), text);
            text.setColor(T.INK);
            text.setTextSize(dp(main.length() > 13 ? 16 : 19));
            text.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            c.drawText(main, cx, cy + dp(17), text);
            if (selected >= 0 && total > 0) {
                text.setTextSize(dp(11));
                text.setTypeface(Typeface.DEFAULT);
                text.setColor(colors[selected]);
                c.drawText(Math.round(100.0 * values[selected] / total) + "% of total", cx,
                    cy + dp(36), text);
            }
        }
        String ellipsize(String s, float width) {
            if (text.measureText(s) <= width)
                return s;
            while (s.length() > 1 && text.measureText(s + "…") > width)
                s = s.substring(0, s.length() - 1);
            return s + "…";
        }
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() != MotionEvent.ACTION_UP)
                return true;
            long total = 0;
            for (long v : values) total += Math.max(0, v);
            if (total <= 0)
                return true;
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            double angle = Math.toDegrees(Math.atan2(e.getY() - cy, e.getX() - cx)) + 90;
            if (angle < 0)
                angle += 360;
            float acc = 0;
            int hit = -1;
            for (int i = 0; i < values.length; i++) {
                if (values[i] <= 0)
                    continue;
                float sweep = 360f * values[i] / total;
                if (angle >= acc && angle < acc + sweep) {
                    hit = i;
                    break;
                }
                acc += sweep;
            }
            selected = hit == selected ? -1 : hit;
            invalidate();
            return true;
        }
    }

    /** Vertical bars (e.g. spending per day) with an average line and tap-to-read. */
    static class Bars extends Animated {
        final long[] values;
        final String[] labels, full;
        final int color, highlight;
        int selected = -1, labelEvery;
        final boolean averageLine;
        Bars(Context c, long[] values, String[] labels, String[] full, int color, int highlight,
            int labelEvery, boolean averageLine) {
            super(c);
            this.values = values;
            this.labels = labels;
            this.full = full;
            this.color = color;
            this.highlight = highlight;
            this.labelEvery = labelEvery;
            this.averageLine = averageLine;
            setContentDescription("Bar chart");
        }
        protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), (int) dp(190));
        }
        long max() {
            long m = 1;
            for (long v : values) m = Math.max(m, v);
            return m;
        }
        protected void onDraw(Canvas c) {
            int n = values.length;
            if (n == 0)
                return;
            float top = dp(30), bottom = getHeight() - dp(22), left = dp(4),
                  right = getWidth() - dp(4);
            float h = bottom - top, slot = (right - left) / n, bw = Math.max(dp(3), slot * 0.62f);
            long max = max();
            long sum = 0;
            int nonZero = 0;
            for (long v : values) {
                sum += Math.max(0, v);
                if (v > 0)
                    nonZero++;
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(T.LINE);
            c.drawRect(left, bottom, right, bottom + dp(1), p);
            for (int i = 0; i < n; i++) {
                float x = left + slot * i + (slot - bw) / 2;
                float bh = Math.max(values[i] > 0 ? dp(3) : 0, h * values[i] / max * progress);
                p.setColor(i == selected ? highlight : selected >= 0 ? T.alpha(color, 0x66) : color);
                if (bh > 0)
                {
                    float rr = Math.min(bw / 2.4f, dp(6));
                    c.drawRoundRect(x, bottom - bh, x + bw, bottom, rr, rr, p);
                }
                if (labelEvery > 0 && (i % labelEvery == 0 || i == n - 1)) {
                    text.setTextAlign(Paint.Align.CENTER);
                    text.setColor(T.MUTED);
                    text.setTextSize(dp(10));
                    c.drawText(labels[i], x + bw / 2, bottom + dp(15), text);
                }
            }
            if (averageLine && nonZero > 0) {
                float avg = sum / (float) n;
                float y = bottom - h * avg / max;
                p.setColor(T.AMBER);
                p.setStrokeWidth(dp(1.5f));
                p.setPathEffect(new DashPathEffect(new float[] {dp(5), dp(4)}, 0));
                p.setStyle(Paint.Style.STROKE);
                c.drawLine(left, y, right, y, p);
                p.setPathEffect(null);
                p.setStyle(Paint.Style.FILL);
                text.setTextAlign(Paint.Align.RIGHT);
                text.setColor(T.AMBER);
                text.setTextSize(dp(11));
                c.drawText("avg " + Fmt.compact((long) avg) + "/day", right, dp(14), text);
            }
            text.setTextAlign(Paint.Align.LEFT);
            text.setTextSize(dp(12));
            if (selected >= 0) {
                text.setColor(T.INK);
                text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                c.drawText(full[selected] + "  ·  " + Fmt.money(values[selected]), left, dp(14),
                    text);
                text.setTypeface(Typeface.DEFAULT);
            } else {
                text.setColor(T.MUTED);
                c.drawText("Tap a bar for details", left, dp(14), text);
            }
        }
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN || e.getAction() == MotionEvent.ACTION_MOVE) {
                int i = (int) ((e.getX() - dp(4)) / ((getWidth() - dp(8)) / values.length));
                selected = Math.max(0, Math.min(values.length - 1, i));
                invalidate();
            }
            return true;
        }
    }

    /** Two smooth lines (income vs spending) with gradient area and tap-to-read. */
    static class Trend extends Animated {
        final long[] a, b;
        final String[] labels;
        final int colorA, colorB;
        int selected;
        Trend(Context c, long[] a, long[] b, String[] labels, int colorA, int colorB) {
            super(c);
            this.a = a;
            this.b = b;
            this.labels = labels;
            this.colorA = colorA;
            this.colorB = colorB;
            selected = labels.length - 1;
            setContentDescription("Income and spending trend");
        }
        protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), (int) dp(200));
        }
        float[] xs() {
            int n = labels.length;
            float left = dp(16), right = getWidth() - dp(16);
            float[] out = new float[n];
            for (int i = 0; i < n; i++) out[i] = n == 1 ? (left + right) / 2 : left + (right - left) * i / (n - 1);
            return out;
        }
        protected void onDraw(Canvas c) {
            int n = labels.length;
            float top = dp(14), bottom = getHeight() - dp(26);
            long max = 1;
            for (int i = 0; i < n; i++) max = Math.max(max, Math.max(a[i], b[i]));
            float[] x = xs();
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1));
            p.setColor(T.LINE);
            for (int g = 0; g <= 3; g++) {
                float y = top + (bottom - top) * g / 3f;
                c.drawLine(x[0] - dp(10), y, x[n - 1] + dp(10), y, p);
            }
            text.setTextSize(dp(10));
            text.setColor(T.FAINT);
            text.setTextAlign(Paint.Align.LEFT);
            c.drawText(Fmt.compact(max), x[0] - dp(10), top - dp(3), text);
            series(c, a, colorA, x, top, bottom, max);
            series(c, b, colorB, x, top, bottom, max);
            p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < n; i++) {
                text.setTextAlign(Paint.Align.CENTER);
                text.setTextSize(dp(11));
                text.setColor(i == selected ? T.INK : T.MUTED);
                text.setTypeface(i == selected ? Typeface.create("sans-serif-medium", Typeface.BOLD)
                                               : Typeface.DEFAULT);
                c.drawText(labels[i], x[i], getHeight() - dp(6), text);
            }
            text.setTypeface(Typeface.DEFAULT);
            if (selected >= 0) {
                p.setColor(T.alpha(T.INK, 0x30));
                p.setStrokeWidth(dp(1));
                c.drawLine(x[selected], top, x[selected], bottom, p);
                dot(c, x[selected], y(a[selected], top, bottom, max), colorA);
                dot(c, x[selected], y(b[selected], top, bottom, max), colorB);
            }
        }
        float y(long v, float top, float bottom, long max) {
            return bottom - (bottom - top) * (v / (float) max) * progress;
        }
        void dot(Canvas c, float x, float y, int color) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(T.SURFACE);
            c.drawCircle(x, y, dp(6), p);
            p.setColor(color);
            c.drawCircle(x, y, dp(4), p);
        }
        void series(Canvas c, long[] v, int color, float[] x, float top, float bottom, long max) {
            Path line = new Path();
            for (int i = 0; i < v.length; i++) {
                float yy = y(v[i], top, bottom, max);
                if (i == 0)
                    line.moveTo(x[i], yy);
                else {
                    float px = x[i - 1], py = y(v[i - 1], top, bottom, max), mx = (px + x[i]) / 2;
                    line.cubicTo(mx, py, mx, yy, x[i], yy);
                }
            }
            Path area = new Path(line);
            area.lineTo(x[x.length - 1], bottom);
            area.lineTo(x[0], bottom);
            area.close();
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0, top, 0, bottom, T.alpha(color, 0x40),
                T.alpha(color, 0x00), Shader.TileMode.CLAMP));
            c.drawPath(area, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2.5f));
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(color);
            c.drawPath(line, p);
        }
        Runnable onSelect;
        public boolean onTouchEvent(MotionEvent e) {
            float[] x = xs();
            int best = 0;
            for (int i = 1; i < x.length; i++)
                if (Math.abs(x[i] - e.getX()) < Math.abs(x[best] - e.getX()))
                    best = i;
            if (best != selected) {
                selected = best;
                invalidate();
                if (onSelect != null)
                    onSelect.run();
            }
            return true;
        }
    }

    /** Hero-card sparkline of cumulative spending through the month. */
    static class Spark extends Animated {
        final long[] cumulative;
        final int upto;
        final long budget;
        Spark(Context c, long[] cumulative, int upto, long budget) {
            super(c);
            this.cumulative = cumulative;
            this.upto = upto;
            this.budget = budget;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        protected void onDraw(Canvas c) {
            int n = cumulative.length;
            if (n < 2)
                return;
            long max = Math.max(1, Math.max(budget, cumulative[Math.max(0, upto)]));
            float w = getWidth(), h = getHeight() - dp(4);
            Path line = new Path();
            int last = Math.max(1, Math.min(upto, n - 1));
            for (int i = 0; i <= last; i++) {
                float x = w * i / (n - 1), y = h - h * cumulative[i] / max * progress + dp(2);
                if (i == 0)
                    line.moveTo(x, y);
                else
                    line.lineTo(x, y);
            }
            Path area = new Path(line);
            area.lineTo(w * last / (n - 1), h + dp(2));
            area.lineTo(0, h + dp(2));
            area.close();
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(
                0, 0, 0, h, 0x55FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            c.drawPath(area, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2));
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setColor(0xffFFFFFF);
            c.drawPath(line, p);
            if (budget > 0) {
                float y = h - h * budget / max + dp(2);
                p.setStrokeWidth(dp(1));
                p.setColor(0x99FFD58A);
                p.setPathEffect(new DashPathEffect(new float[] {dp(4), dp(4)}, 0));
                c.drawLine(0, y, w, y, p);
                p.setPathEffect(null);
            }
            float ex = w * last / (n - 1), ey = h - h * cumulative[last] / max * progress + dp(2);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xffFFFFFF);
            c.drawCircle(ex, ey, dp(3.5f), p);
        }
    }

    /** Rounded progress track. Values above 1 render in the over colour. */
    static class Meter extends Animated {
        final float fraction;
        final int color, track;
        Meter(Context c, float fraction, int color, int track) {
            super(c);
            this.fraction = fraction;
            this.color = color;
            this.track = track;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        protected void onDraw(Canvas c) {
            float h = getHeight(), w = getWidth(), r = h / 2;
            p.setStyle(Paint.Style.FILL);
            p.setColor(track);
            c.drawRoundRect(0, 0, w, h, r, r, p);
            float f = Math.max(0, Math.min(1, fraction)) * progress;
            if (f > 0) {
                p.setColor(color);
                c.drawRoundRect(0, 0, Math.max(h, w * f), h, r, r, p);
            }
        }
    }

    private Charts() {}
}
