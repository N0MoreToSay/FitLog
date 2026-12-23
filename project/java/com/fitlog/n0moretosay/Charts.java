package com.fitlog.n0moretosay;

import android.animation.ValueAnimator;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import java.util.List;
import java.util.Map;

/**
 * 原生 Canvas 图表。
 * 统一规则：留白一致、网格最弱、数据最重；只给"当前值"上强调色。
 */
final class Charts {
    interface OnPointSelected { void onSelected(int index, double value); }

    private static Paint textPaint(int color, float size, Paint.Align align) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color); p.setTextSize(Ui.dp(size)); p.setTextAlign(align);
        p.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL));
        return p;
    }

    static class MuscleMapView extends View {
        private final Map<String, Integer> values;
        private final int max;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        MuscleMapView(Map<String, Integer> values) {
            super(Store.ctx); this.values = values;
            int m = 1; for (int v : values.values()) m = Math.max(m, v); max = m;
            setLayoutParams(new android.view.ViewGroup.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(232)));
        }

        private int muscle(String key) {
            int value = values.containsKey(key) ? values.get(key) : 0;
            int alpha = value == 0 ? (Theme.LIGHT ? 30 : 34) : 96 + Math.round(159f * value / max);
            return Theme.withAlpha(Theme.fill(), Math.min(255, alpha));
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float front = getWidth() * .30f, back = getWidth() * .70f, top = Ui.dp(18);
            drawFigure(canvas, front, top, false);
            drawFigure(canvas, back, top, true);
            Paint p = textPaint(Theme.TX3, 10.5f, Paint.Align.CENTER);
            canvas.drawText("正面", front, getHeight() - Ui.dp(10), p);
            canvas.drawText("背面", back, getHeight() - Ui.dp(10), p);
        }

        private void drawFigure(Canvas c, float cx, float top, boolean back) {
            int base = Theme.CARD3;
            paint.setStyle(Paint.Style.FILL); paint.setColor(base);
            c.drawCircle(cx, top + Ui.dp(15), Ui.dp(12), paint);
            c.drawRoundRect(new RectF(cx - Ui.dp(23), top + Ui.dp(33), cx + Ui.dp(23), top + Ui.dp(108)),
                    Ui.dp(16), Ui.dp(16), paint);
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeWidth(Ui.dp(15));
            c.drawLine(cx - Ui.dp(22), top + Ui.dp(48), cx - Ui.dp(40), top + Ui.dp(106), paint);
            c.drawLine(cx + Ui.dp(22), top + Ui.dp(48), cx + Ui.dp(40), top + Ui.dp(106), paint);
            paint.setStrokeWidth(Ui.dp(17));
            c.drawLine(cx - Ui.dp(12), top + Ui.dp(104), cx - Ui.dp(16), top + Ui.dp(176), paint);
            c.drawLine(cx + Ui.dp(12), top + Ui.dp(104), cx + Ui.dp(16), top + Ui.dp(176), paint);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(muscle("肩"));
            c.drawCircle(cx - Ui.dp(21), top + Ui.dp(49), Ui.dp(9), paint);
            c.drawCircle(cx + Ui.dp(21), top + Ui.dp(49), Ui.dp(9), paint);
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(Ui.dp(8)); paint.setColor(muscle("手臂"));
            c.drawLine(cx - Ui.dp(31), top + Ui.dp(64), cx - Ui.dp(39), top + Ui.dp(101), paint);
            c.drawLine(cx + Ui.dp(31), top + Ui.dp(64), cx + Ui.dp(39), top + Ui.dp(101), paint);
            paint.setStrokeWidth(Ui.dp(11)); paint.setColor(muscle("腿"));
            c.drawLine(cx - Ui.dp(11), top + Ui.dp(118), cx - Ui.dp(15), top + Ui.dp(173), paint);
            c.drawLine(cx + Ui.dp(11), top + Ui.dp(118), cx + Ui.dp(15), top + Ui.dp(173), paint);
            paint.setStyle(Paint.Style.FILL);
            if (back) {
                paint.setColor(muscle("背"));
                c.drawRoundRect(new RectF(cx - Ui.dp(17), top + Ui.dp(55), cx + Ui.dp(17), top + Ui.dp(99)),
                        Ui.dp(9), Ui.dp(9), paint);
            } else {
                paint.setColor(muscle("胸"));
                c.drawRoundRect(new RectF(cx - Ui.dp(18), top + Ui.dp(54), cx - Ui.dp(1), top + Ui.dp(75)),
                        Ui.dp(6), Ui.dp(6), paint);
                c.drawRoundRect(new RectF(cx + Ui.dp(1), top + Ui.dp(54), cx + Ui.dp(18), top + Ui.dp(75)),
                        Ui.dp(6), Ui.dp(6), paint);
                paint.setColor(muscle("腹"));
                c.drawRoundRect(new RectF(cx - Ui.dp(10), top + Ui.dp(78), cx + Ui.dp(10), top + Ui.dp(104)),
                        Ui.dp(6), Ui.dp(6), paint);
            }
        }
    }

    static class BarView extends View {
        private final List<Double> vals;
        private final List<String> labels;
        private final String unit;

        BarView(List<Double> vals, List<String> labels, String unit) {
            super(Store.ctx); this.vals = vals; this.labels = labels; this.unit = unit;
            setLayoutParams(new android.view.ViewGroup.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(172)));
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            int W = getWidth(), H = getHeight();
            int n = vals.size();
            if (n == 0) return;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            float pl = Ui.dp(4), pr = Ui.dp(4), pt = Ui.dp(26), pb = Ui.dp(24);
            float base = H - pb;
            double max = 1;
            for (double v : vals) if (v > max) max = v;

            p.setStrokeWidth(1);
            for (int i = 0; i <= 2; i++) {
                float y = base - (base - pt) * i / 2f;
                p.setColor(i == 0 ? Theme.LINE2 : Theme.GRID);
                c.drawLine(pl, y, W - pr, y, p);
            }

            float gap = Ui.dp(12);
            float bw = Math.min(Ui.dp(40), (W - pl - pr - gap * (n - 1)) / n);
            float used = bw * n + gap * (n - 1);
            float x0 = pl + (W - pl - pr - used) / 2f;
            for (int i = 0; i < n; i++) {
                double v = vals.get(i);
                boolean last = i == n - 1;
                float h = v <= 0 ? Ui.dp(3) : Math.max(Ui.dp(6), (base - pt) * (float) (v / max));
                float x = x0 + i * (bw + gap), y = base - h;
                if (v <= 0) {
                    p.setColor(Theme.withAlpha(last ? Theme.fill() : Theme.TX3, 90));
                } else {
                    p.setColor(last ? Theme.fill() : Theme.withAlpha(Theme.fill(), Theme.LIGHT ? 70 : 96));
                }
                p.setStyle(Paint.Style.FILL);
                c.drawRoundRect(new RectF(x, y, x + bw, base), Math.min(Ui.dp(8), bw / 2f), Math.min(Ui.dp(8), bw / 2f), p);
                if (v > 0) {
                    Paint tp = textPaint(last ? Theme.TX : Theme.TX3, last ? 11 : 10, Paint.Align.CENTER);
                    c.drawText(trim(v), x + bw / 2, y - Ui.dp(8), tp);
                }
                Paint lp = textPaint(last ? Theme.TX2 : Theme.TX3, 9.5f, Paint.Align.CENTER);
                c.drawText(labels.get(i), x + bw / 2, H - Ui.dp(4), lp);
            }
        }
    }

    /** 双端日期轨道：左右矩形拖拽块分别选择开始和结束日期。 */
    static class DateRangeView extends View {
        interface OnRangeChanged { void onChanged(String start, String end); }

        private final String minDate;
        private final int spanDays;
        private final OnRangeChanged listener;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int leftDay;
        private int rightDay;
        private boolean movingLeft;
        private boolean overlapping;
        private boolean dragging;
        private boolean showDates;
        private float downX;
        private float downY;

        DateRangeView(String minDate, String maxDate, String selectedStart, String selectedEnd,
                      OnRangeChanged listener) {
            super(Store.ctx);
            this.minDate = minDate;
            this.spanDays = Math.max(0, Store.daysBetween(minDate, maxDate));
            this.listener = listener;
            leftDay = clamp(Store.daysBetween(minDate, selectedStart));
            rightDay = clamp(Store.daysBetween(minDate, selectedEnd));
            if (leftDay > rightDay) leftDay = rightDay;
            setClickable(true);
            setContentDescription("日期范围 " + dateAt(leftDay) + " 至 " + dateAt(rightDay));
            setLayoutParams(new android.view.ViewGroup.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(40)));
        }

        private int clamp(int day) { return Math.max(0, Math.min(spanDays, day)); }
        private String dateAt(int day) { return Store.addDays(minDate, clamp(day)); }
        private float trackStart() { return Ui.dp(10); }
        private float trackEnd() { return Math.max(trackStart() + 1, getWidth() - Ui.dp(44)); }
        private float xFor(int day) {
            return spanDays == 0 ? getWidth() / 2f
                    : trackStart() + (trackEnd() - trackStart()) * day / (float) spanDays;
        }
        private int dayFor(float x) {
            float usable = Math.max(1, trackEnd() - trackStart());
            return clamp(Math.round(Math.max(0, Math.min(1, (x - trackStart()) / usable)) * spanDays));
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            float y = getHeight() / 2f, lx = xFor(leftDay), rx = xFor(rightDay);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(Ui.dp(4));
            paint.setColor(Theme.LINE2);
            c.drawLine(trackStart(), y, trackEnd(), y, paint);
            paint.setColor(Theme.ACC);
            c.drawLine(lx, y, rx, y, paint);

            paint.setStyle(Paint.Style.FILL);
            float outerHalfW = Ui.dp(8), outerHalfH = Ui.dp(12);
            float innerHalfW = Ui.dp(5.5f), innerHalfH = Ui.dp(9.5f);
            paint.setColor(Theme.CARD);
            c.drawRoundRect(new RectF(lx - outerHalfW, y - outerHalfH,
                    lx + outerHalfW, y + outerHalfH), Ui.dp(5), Ui.dp(5), paint);
            c.drawRoundRect(new RectF(rx - outerHalfW, y - outerHalfH,
                    rx + outerHalfW, y + outerHalfH), Ui.dp(5), Ui.dp(5), paint);
            paint.setColor(Theme.ACC);
            c.drawRoundRect(new RectF(lx - innerHalfW, y - innerHalfH,
                    lx + innerHalfW, y + innerHalfH), Ui.dp(3.5f), Ui.dp(3.5f), paint);
            c.drawRoundRect(new RectF(rx - innerHalfW, y - innerHalfH,
                    rx + innerHalfW, y + innerHalfH), Ui.dp(3.5f), Ui.dp(3.5f), paint);

            Paint daysText = textPaint(Theme.TX3, 10.5f, Paint.Align.RIGHT);
            daysText.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
            float daysBaseline = y - (daysText.ascent() + daysText.descent()) / 2f;
            c.drawText((rightDay - leftDay + 1) + "天", getWidth(), daysBaseline, daysText);

            if (showDates) {
                Paint leftText = textPaint(Theme.TX, 9.5f, Paint.Align.CENTER);
                leftText.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
                Paint rightText = textPaint(Theme.TX, 9.5f, Paint.Align.CENTER);
                rightText.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
                boolean close = rx - lx < Ui.dp(94);
                String leftDate = (close ? Store.mmdd(dateAt(leftDay)) : dateAt(leftDay)).replace('-', '.');
                String rightDate = (close ? Store.mmdd(dateAt(rightDay)) : dateAt(rightDay)).replace('-', '.');
                float leftHalf = leftText.measureText(leftDate) / 2f;
                float rightHalf = rightText.measureText(rightDate) / 2f;
                float leftCx = Math.max(leftHalf, Math.min(getWidth() - leftHalf, lx));
                float rightCx = Math.max(rightHalf, Math.min(getWidth() - rightHalf, rx));
                float baseline = getHeight() - Ui.dp(1.5f);
                if (leftDay == rightDay) {
                    c.drawText(dateAt(leftDay).replace('-', '.'),
                            Math.max(leftHalf, Math.min(getWidth() - leftHalf, lx)), baseline, leftText);
                } else {
                    c.drawText(leftDate, leftCx, baseline, leftText);
                    c.drawText(rightDate, rightCx, baseline, rightText);
                }
            }
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                float leftDistance = Math.abs(event.getX() - xFor(leftDay));
                float rightDistance = Math.abs(event.getX() - xFor(rightDay));
                if (Math.min(leftDistance, rightDistance) > Ui.dp(20)) return false;
                downX = event.getX();
                downY = event.getY();
                overlapping = leftDay == rightDay;
                movingLeft = leftDistance <= rightDistance;
                dragging = false;
                showDates = true;
                invalidate();
                return true;
            }
            if (action == MotionEvent.ACTION_MOVE) {
                float dx = event.getX() - downX;
                float dy = event.getY() - downY;
                if (!dragging) {
                    int slop = ViewConfiguration.get(Store.ctx).getScaledTouchSlop();
                    if (Math.abs(dx) < slop && Math.abs(dy) < slop) return true;
                    if (Math.abs(dy) > Math.abs(dx)) {
                        getParent().requestDisallowInterceptTouchEvent(false);
                        return false;
                    }
                    dragging = true;
                    if (overlapping) movingLeft = dx < 0;
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                int day = dayFor(event.getX());
                if (movingLeft) leftDay = Math.min(day, rightDay);
                else rightDay = Math.max(day, leftDay);
                setContentDescription("日期范围 " + dateAt(leftDay) + " 至 " + dateAt(rightDay));
                invalidate();
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                getParent().requestDisallowInterceptTouchEvent(false);
                if (action == MotionEvent.ACTION_UP && dragging) {
                    performClick();
                    if (listener != null) listener.onChanged(dateAt(leftDay), dateAt(rightDay));
                }
                dragging = false;
                if (action == MotionEvent.ACTION_CANCEL) {
                    showDates = false;
                    invalidate();
                } else {
                    postDelayed(() -> { showDates = false; invalidate(); }, 700);
                }
                return true;
            }
            return true;
        }

        @Override public boolean performClick() {
            super.performClick();
            return true;
        }
    }

    static class LineView extends View {
        private final List<Double> vals;
        private final List<String> labels;
        private final OnPointSelected pointListener;
        private float reveal;
        private ValueAnimator revealAnimator;
        private boolean revealed;
        private int selectedIndex;

        LineView(List<Double> vals, List<String> labels) {
            this(vals, labels, null);
        }

        LineView(List<Double> vals, List<String> labels, OnPointSelected listener) {
            super(Store.ctx); this.vals = vals; this.labels = labels; this.pointListener = listener;
            selectedIndex = Math.max(0, vals.size() - 1);
            setLayoutParams(new android.view.ViewGroup.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(158)));
            setClickable(listener != null);
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (revealed || vals.size() < 2) return;
            revealed = true;
            revealAnimator = ValueAnimator.ofFloat(0f, 1f);
            revealAnimator.setStartDelay(70);
            revealAnimator.setDuration(620);
            revealAnimator.setInterpolator(new android.view.animation.DecelerateInterpolator(1.3f));
            revealAnimator.addUpdateListener(a -> {
                reveal = (float) a.getAnimatedValue();
                invalidate();
            });
            revealAnimator.start();
        }

        @Override protected void onDetachedFromWindow() {
            if (revealAnimator != null) revealAnimator.cancel();
            revealAnimator = null;
            super.onDetachedFromWindow();
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            int W = getWidth(), H = getHeight();
            if (vals.size() < 2) return;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            float pl = Ui.dp(6), pr = Ui.dp(6), pt = Ui.dp(18), pb = Ui.dp(20);
            double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
            for (double v : vals) { min = Math.min(min, v); max = Math.max(max, v); }
            if (max - min < 0.8) { min -= 0.6; max += 0.6; }
            double pad = (max - min) * .22; min -= pad; max += pad;
            int n = vals.size();
            float[] xs = new float[n], ys = new float[n];
            for (int i = 0; i < n; i++) {
                xs[i] = pl + (W - pl - pr) * i / (n - 1f);
                ys[i] = pt + (H - pt - pb) * (float) (1 - (vals.get(i) - min) / (max - min));
            }

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Ui.dp(1));
            p.setColor(Theme.GRID);
            for (int i = 0; i < 3; i++) {
                float gy = pt + (H - pt - pb) * i / 2f;
                c.drawLine(pl, gy, W - pr, gy, p);
            }

            int save = c.save();
            c.clipRect(0, 0, getWidth() * reveal, getHeight());
            Path fill = smoothPath(xs, ys);
            fill.lineTo(xs[n - 1], H - pb); fill.lineTo(xs[0], H - pb); fill.close();
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0, pt, 0, H - pb,
                    Theme.withAlpha(Theme.ACC, Theme.LIGHT ? 56 : 64), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            c.drawPath(fill, p);
            p.setShader(null);

            p.setColor(Theme.ACC); p.setStrokeWidth(Ui.dp(2.2f));
            p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND);
            c.drawPath(smoothPath(xs, ys), p);
            c.restoreToCount(save);

            int selected = Math.max(0, Math.min(selectedIndex, n - 1));
            if (pointListener != null && reveal > .98f) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Ui.dp(1));
                p.setColor(Theme.withAlpha(Theme.ACC, Theme.LIGHT ? 72 : 110));
                c.drawLine(xs[selected], pt, xs[selected], H - pb, p);
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(Theme.CARD);
            c.drawCircle(xs[selected], ys[selected], Ui.dp(5.5f), p);
            p.setColor(Theme.ACC);
            c.drawCircle(xs[selected], ys[selected], Ui.dp(3.2f), p);

            Paint lp = textPaint(Theme.TX3, 9.5f, Paint.Align.LEFT);
            c.drawText(labels.get(0), pl, H - Ui.dp(3), lp);
            lp.setTextAlign(Paint.Align.RIGHT);
            c.drawText(labels.get(n - 1), W - pr, H - Ui.dp(3), lp);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (pointListener == null || vals.size() < 2 || getWidth() <= 0) return super.onTouchEvent(event);
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                float pl = Ui.dp(6), usable = Math.max(1, getWidth() - Ui.dp(12));
                float ratio = Math.max(0, Math.min(1, (event.getX() - pl) / usable));
                int next = Math.round(ratio * (vals.size() - 1));
                if (next != selectedIndex || action == MotionEvent.ACTION_DOWN) {
                    selectedIndex = next;
                    pointListener.onSelected(next, vals.get(next));
                    invalidate();
                }
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                getParent().requestDisallowInterceptTouchEvent(false);
                if (action == MotionEvent.ACTION_UP) performClick();
                return true;
            }
            return true;
        }

        @Override public boolean performClick() {
            super.performClick();
            return true;
        }

        private static Path smoothPath(float[] xs, float[] ys) {
            Path path = new Path();
            path.moveTo(xs[0], ys[0]);
            for (int i = 1; i < xs.length; i++) {
                float midX = (xs[i - 1] + xs[i]) / 2f;
                path.cubicTo(midX, ys[i - 1], midX, ys[i], xs[i], ys[i]);
            }
            return path;
        }
    }

    private static String trim(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.001) return String.valueOf((long) Math.rint(value));
        return String.format(java.util.Locale.US, "%.1f", value);
    }

    /** 热度格：按列数铺满宽度，行高自适应；0 值也有淡淡的底。 */
    static class HeatView extends View {
        private final int[] levels;
        private final int cols;

        HeatView(int[] levels, int cols) {
            this(levels, cols, 134);
        }

        private final boolean columnMajor;

        HeatView(int[] levels, int cols, int height) { this(levels, cols, height, false); }

        /** columnMajor：每一列是一周，从上到下是周一到周日。 */
        HeatView(int[] levels, int cols, int height, boolean columnMajor) {
            super(Store.ctx); this.levels = levels; this.cols = cols; this.columnMajor = columnMajor;
            setLayoutParams(new android.view.ViewGroup.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(height)));
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            int n = levels.length;
            int rows = Math.max(1, (n + cols - 1) / cols);
            float gapY = Ui.dp(columnMajor ? 3 : 5);
            float cellW = getWidth() / (float) cols;
            float sizeW = cellW - Ui.dp(columnMajor ? 3 : 6);
            float sizeH = (getHeight() - gapY * (rows - 1)) / rows;
            float size = Math.min(sizeW, sizeH);
            float totalH = rows * size + gapY * (rows - 1);
            float y0 = (getHeight() - totalH) / 2f;
            float radius = Math.min(Ui.dp(9), size / 3.2f);
            for (int i = 0; i < n; i++) {
                int lv = levels[i];
                p.setColor(Theme.heat(lv));
                int w = columnMajor ? i % rows : i / cols;
                int d = columnMajor ? i / rows : i % cols;
                float x = d * cellW + (cellW - size) / 2f;
                float y = y0 + w * (size + gapY);
                c.drawRoundRect(new RectF(x, y, x + size, y + size), radius, radius, p);
            }
        }
    }

    /** 迷你趋势线：动作卡里的一行小折线，只表达方向，不占高度。 */
    static class SparkView extends View {
        private final List<Double> vals;
        private final boolean strong;
        private final OnPointSelected pointListener;
        private float reveal;
        private ValueAnimator revealAnimator;
        private boolean revealed;
        private int selectedIndex;
        private final boolean animateReveal;

        SparkView(List<Double> vals, boolean strong) {
            this(vals, strong, null);
        }

        SparkView(List<Double> vals, boolean strong, OnPointSelected listener) {
            this(vals, strong, listener, true);
        }

        SparkView(List<Double> vals, boolean strong, OnPointSelected listener, boolean animateReveal) {
            super(Store.ctx); this.vals = vals; this.strong = strong; this.pointListener = listener;
            this.animateReveal = animateReveal;
            if (!animateReveal) { reveal = 1f; revealed = true; }
            selectedIndex = Math.max(0, vals.size() - 1);
            setLayoutParams(new android.view.ViewGroup.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(38)));
            setClickable(listener != null);
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (!animateReveal || revealed || vals.size() < 2) return;
            revealed = true;
            revealAnimator = ValueAnimator.ofFloat(0f, 1f);
            revealAnimator.setStartDelay(70);
            revealAnimator.setDuration(520);
            revealAnimator.setInterpolator(new android.view.animation.DecelerateInterpolator(1.35f));
            revealAnimator.addUpdateListener(a -> {
                reveal = (float) a.getAnimatedValue();
                invalidate();
            });
            revealAnimator.start();
        }

        @Override protected void onDetachedFromWindow() {
            if (revealAnimator != null) revealAnimator.cancel();
            revealAnimator = null;
            super.onDetachedFromWindow();
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            int n = vals.size();
            if (n < 2) {
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setStrokeWidth(Ui.dp(1.6f)); p.setColor(Theme.withAlpha(Theme.LINE2, 160));
                p.setStrokeCap(Paint.Cap.ROUND);
                c.drawLine(0, getHeight() / 2f, getWidth(), getHeight() / 2f, p);
                return;
            }
            double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
            for (double v : vals) { min = Math.min(min, v); max = Math.max(max, v); }
            if (max - min < 0.001) { min -= 1; max += 1; }
            float pt = Ui.dp(6), pb = Ui.dp(6);
            int W = getWidth();
            float[] xs = new float[n], ys = new float[n];
            for (int i = 0; i < n; i++) {
                xs[i] = W * i / (n - 1f);
                ys[i] = pt + (getHeight() - pt - pb) * (float) (1 - (vals.get(i) - min) / (max - min));
            }
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStrokeWidth(Ui.dp(1));
            p.setColor(Theme.GRID);
            for (int i = 0; i < 3; i++) {
                float gy = pt + (getHeight() - pt - pb) * i / 2f;
                c.drawLine(0, gy, W, gy, p);
            }
            Path path = new Path();
            path.moveTo(xs[0], ys[0]);
            for (int i = 1; i < n; i++) {
                float mid = (xs[i - 1] + xs[i]) / 2f;
                path.cubicTo(mid, ys[i - 1], mid, ys[i], xs[i], ys[i]);
            }
            int save = c.save();
            c.clipRect(0, 0, getWidth() * reveal, getHeight());
            Path fill = new Path(path);
            fill.lineTo(xs[n - 1], getHeight() - pb);
            fill.lineTo(xs[0], getHeight() - pb);
            fill.close();
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0, pt, 0, getHeight() - pb,
                    Theme.withAlpha(Theme.ACC, Theme.LIGHT ? 46 : 58),
                    Color.TRANSPARENT, Shader.TileMode.CLAMP));
            c.drawPath(fill, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Ui.dp(1.8f));
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(Theme.ACC);
            c.drawPath(path, p);
            p.setStyle(Paint.Style.FILL);
            int pointColor = Theme.ACC;
            for (int i = 0; i < n; i++) {
                p.setColor(Theme.CARD);
                c.drawCircle(xs[i], ys[i], Ui.dp(i == selectedIndex ? 3.8f : 2.8f), p);
                p.setColor(pointColor);
                c.drawCircle(xs[i], ys[i], Ui.dp(i == selectedIndex ? 2.3f : 1.6f), p);
            }
            c.restoreToCount(save);

            if (pointListener != null && reveal > .98f) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Ui.dp(1));
                p.setColor(Theme.withAlpha(Theme.ACC, Theme.LIGHT ? 72 : 110));
                c.drawLine(xs[selectedIndex], pt, xs[selectedIndex], getHeight() - pb, p);
            }
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (pointListener == null || vals.size() < 2 || getWidth() <= 0) return super.onTouchEvent(event);
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) getParent().requestDisallowInterceptTouchEvent(true);
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                float ratio = Math.max(0, Math.min(1, event.getX() / Math.max(1, getWidth())));
                int next = Math.round(ratio * (vals.size() - 1));
                if (next != selectedIndex || action == MotionEvent.ACTION_DOWN) {
                    selectedIndex = next;
                    pointListener.onSelected(next, vals.get(next));
                    invalidate();
                }
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                getParent().requestDisallowInterceptTouchEvent(false);
                if (action == MotionEvent.ACTION_UP) performClick();
                return true;
            }
            return true;
        }

        @Override public boolean performClick() {
            super.performClick();
            return true;
        }
    }
}
