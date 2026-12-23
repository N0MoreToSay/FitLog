package com.fitlog.n0moretosay;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;

/**
 * 组件库。所有间距、字号、圆角都从这里取，页面不再自己发明。
 *
 * 排版只有四档：20 标题 / 16 模块标题 / 14 正文 / 12 辅助备注；字重 450 / 550 / 650。
 * 圆角：卡片 16 · 按钮 12。间距：卡片内 20/16，卡片间 18。
 */
final class Ui {
    static final float GUTTER = 16f;

    /**
     * 字体：中文走系统中文字体（iOS PingFang SC / Android 思源黑体），
     * 英文数字走系统无衬线体（Inter 的近似替代）。
     * Android 没有 PingFang / Inter 系统字体，加载 assets 字体在部分机型上不可靠，
     * 这里统一走系统字体家族，只使用 450 / 550 / 650 三档字重。
     */
    static android.graphics.Typeface W400 =
            android.graphics.Typeface.create(android.graphics.Typeface.create("sans-serif", 0), 450, false);
    static android.graphics.Typeface W500 =
            android.graphics.Typeface.create(android.graphics.Typeface.create("sans-serif", 0), 550, false);
    static android.graphics.Typeface W600 =
            android.graphics.Typeface.create(android.graphics.Typeface.create("sans-serif", 0), 650, false);

    private static android.graphics.Typeface weighted(android.graphics.Typeface base, int weight) {
        return android.graphics.Typeface.create(base, weight, false);
    }

    static void applyFont() {
        String font = Store.s("fitlog-font", "system");
        if ("sans".equals(font)) {
            android.graphics.Typeface base = android.graphics.Typeface.create("sans-serif", 0);
            W400 = weighted(base, 450); W500 = weighted(base, 550); W600 = weighted(base, 650);
        } else if ("custom".equals(font)) {
            try {
                java.io.File file = new java.io.File(Store.ctx.getFilesDir(), "custom_font.bin");
                android.graphics.Typeface base = android.graphics.Typeface.createFromFile(file);
                W400 = weighted(base, 450); W500 = weighted(base, 550); W600 = weighted(base, 650);
            } catch (Throwable ignored) {
                W400 = weighted(android.graphics.Typeface.DEFAULT, 450);
                W500 = weighted(android.graphics.Typeface.DEFAULT, 550);
                W600 = weighted(android.graphics.Typeface.DEFAULT, 650);
            }
        } else if ("serif".equals(font)) {
            android.graphics.Typeface base = android.graphics.Typeface.create("serif", 0);
            W400 = weighted(base, 450); W500 = weighted(base, 550); W600 = weighted(base, 650);
        } else if ("condensed".equals(font)) {
            android.graphics.Typeface base = android.graphics.Typeface.create("sans-serif-condensed", 0);
            W400 = weighted(base, 450); W500 = weighted(base, 550); W600 = weighted(base, 650);
        } else if ("mono".equals(font)) {
            android.graphics.Typeface base = android.graphics.Typeface.create("monospace", 0);
            W400 = weighted(base, 450); W500 = weighted(base, 550); W600 = weighted(base, 650);
        } else {
            W400 = weighted(android.graphics.Typeface.DEFAULT, 450);
            W500 = weighted(android.graphics.Typeface.DEFAULT, 550);
            W600 = weighted(android.graphics.Typeface.DEFAULT, 650);
        }
    }

    static boolean installCustomFont(byte[] data, String name) {
        if (data == null || data.length < 1024 || data.length > 25 * 1024 * 1024) return false;
        String lower = name == null ? "" : name.toLowerCase(java.util.Locale.US);
        if (!(lower.endsWith(".ttf") || lower.endsWith(".otf") || lower.endsWith(".ttc"))) return false;
        java.io.File file = new java.io.File(Store.ctx.getFilesDir(), "custom_font.bin");
        try {
            java.io.FileOutputStream out = new java.io.FileOutputStream(file, false);
            out.write(data);
            out.close();
            android.graphics.Typeface test = android.graphics.Typeface.createFromFile(file);
            if (test == null) throw new IllegalArgumentException("invalid font");
            Store.setS("fitlog-custom-font-name", name);
            return true;
        } catch (Throwable ignored) {
            file.delete();
            return false;
        }
    }

    static float dp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, Store.ctx.getResources().getDisplayMetrics());
    }
    static int px(float v) { return Math.round(dp(v)); }

    static android.graphics.Typeface tf(int weight) {
        return weight >= Theme.W_SEMI ? W600 : weight >= Theme.W_MED ? W500 : W400;
    }

    /** 把任意字号收进四档：20 / 16 / 14 / 12。 */
    static float snap(float size) {
        if (size >= 18f) return Theme.S_TITLE;
        if (size >= 15f) return Theme.S_HEAD;
        if (size >= 13f) return Theme.S_BODY;
        return Theme.S_NOTE;
    }

    /* ------------------------------------------------------------------ 底层 */

    static GradientDrawable bg(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius));
        return d;
    }

    /** 不用投影：靠 BG 与 CARD 的色差区分层级，避免深色下出现难看的灰边。 */
    static void shadow(View v) {
        v.setElevation(0);
    }
    static GradientDrawable bgLine(int color, int line, float radius) {
        GradientDrawable d = bg(color, radius);
        d.setStroke(Math.max(1, px(1)), line);
        return d;
    }
    /** 自上而下的柔和渐变，用于"英雄"卡与选中块。 */
    static GradientDrawable grad(int top, int bottom, float radius) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, bottom});
        d.setCornerRadius(dp(radius));
        return d;
    }
    static GradientDrawable gradLine(int top, int bottom, int line, float radius) {
        GradientDrawable d = grad(top, bottom, radius);
        d.setStroke(Math.max(1, px(1)), line);
        return d;
    }
    static Drawable ripple(Drawable content) {
        int tint = Theme.LIGHT ? 0x14141916 : 0x1FFFFFFF;
        return new RippleDrawable(android.content.res.ColorStateList.valueOf(tint), content, null);
    }
    static void setBg(View v, Drawable d) { v.setBackground(ripple(d)); }
    static void pad(View v, float l, float t, float r, float b) { v.setPadding(px(l), px(t), px(r), px(b)); }
    static void pad(View v, float all) { pad(v, all, all, all, all); }
    static LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }
    static LinearLayout.LayoutParams lp(int w, int h, float weight) { return new LinearLayout.LayoutParams(w, h, weight); }
    static LinearLayout.LayoutParams lp(float w) { return new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, w); }
    static Space gap(float h) { Space s = new Space(Store.ctx); s.setLayoutParams(lp(LinearLayout.LayoutParams.MATCH_PARENT, px(h))); return s; }

    /* ------------------------------------------------------------------ 文字 */

    static TextView tv(String text, float size, int color) { return tv(text, size, color, false); }
    static TextView tv(String text, float size, int color, boolean bold) {
        return tv(text, size, color, bold ? Theme.W_SEMI : Theme.W_REG);
    }
    static TextView tv(String text, float size, int color, int weight) {
        TextView t = new TextView(Store.ctx);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, snap(size));
        t.setTextColor(color);
        t.setTypeface(tf(weight));
        t.setIncludeFontPadding(false);
        t.setLineSpacing(0, Theme.LINE_MULT);
        if (android.os.Build.VERSION.SDK_INT >= 23) t.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_HIGH_QUALITY);
        return t;
    }
    static TextView serif(String text, float size, int color, boolean bold) {
        return tv(text, size, color, bold);
    }
    static TextView center(String text, float size, int color, boolean bold) {
        return center(text, size, color, bold ? Theme.W_SEMI : Theme.W_REG);
    }
    static TextView center(String text, float size, int color, int weight) {
        TextView t = tv(text, size, color, weight); t.setGravity(Gravity.CENTER); return t;
    }
    static TextView center(String text, float size, int color) {
        return center(text, size, color, Theme.W_REG);
    }
    /** 页面主标题：20 / 600。 */
    static TextView h1(String text) {
        TextView t = tv(text, Theme.S_TITLE, Theme.TX, Theme.W_SEMI);
        t.setLetterSpacing(-0.01f);
        return t;
    }
    /** 卡片标题 16 / 600。 */
    static TextView h2(String text) { return tv(text, Theme.S_HEAD, Theme.TX, Theme.W_SEMI); }
    static TextView h3(String text) { return tv(text, Theme.S_BODY, Theme.TX, Theme.W_MED); }
    /** 说明文字 12 / 400。 */
    static TextView lb(String text) { return tv(text, Theme.S_NOTE, Theme.TX3, Theme.W_REG); }
    static TextView side(String text) { return tv(text, Theme.S_NOTE, Theme.TX3, Theme.W_REG); }
    /** 章节小标签：12 / 500 + 6% 字距，替代又大又黑的二级标题。 */
    static TextView eyebrow(String text) {
        TextView t = tv(text, Theme.S_NOTE, Theme.TX3, Theme.W_MED);
        t.setLetterSpacing(0.06f);
        return t;
    }
    /** 关键数字 20 / 600，等宽数字，不跳。 */
    static TextView metric(String text) {
        TextView t = tv(text, Theme.S_TITLE, Theme.TX, Theme.W_SEMI);
        t.setLetterSpacing(-0.01f);
        tabular(t);
        return t;
    }
    /** 等宽数字（计时、数值列），避免跳动。 */
    static void tabular(TextView t) {
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            t.setFontFeatureSettings("tnum");
        }
    }

    /* ------------------------------------------------------------------ 容器 */

    static LinearLayout row() {
        LinearLayout l = new LinearLayout(Store.ctx);
        l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL);
        l.setClipChildren(false); l.setClipToPadding(false);
        return l;
    }
    static LinearLayout col() {
        LinearLayout l = new LinearLayout(Store.ctx);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setClipChildren(false); l.setClipToPadding(false);
        return l;
    }
    /** 标准卡片：白面 + 16 圆角 + 极淡投影，内边距由调用方决定。 */
    static LinearLayout card() {
        LinearLayout c = col();
        c.setBackground(bgLine(Theme.CARD, Theme.LIGHT ? Theme.LINE : Theme.LINE2, Theme.R_CARD));
        shadow(c);
        LinearLayout.LayoutParams p = lp(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.bottomMargin = px(Theme.GAP); c.setLayoutParams(p);
        return c;
    }
    /** 卡片默认内边距：上下 20、左右 16。 */
    static LinearLayout cardPad() {
        LinearLayout c = card();
        pad(c, Theme.PAD_H, Theme.PAD_V, Theme.PAD_H, Theme.PAD_V);
        return c;
    }

    /** 英雄卡：整屏唯一的强调色块，承载"当前最重要的一件事"。 */
    static LinearLayout hero() {
        LinearLayout c = col();
        c.setBackground(gradLine(Theme.withAlpha(Theme.ACC, Theme.LIGHT ? 18 : 30),
                Theme.withAlpha(Theme.ACC, Theme.LIGHT ? 4 : 8), Theme.ACC_LINE, Theme.R_CARD));
        pad(c, Theme.PAD_H, Theme.PAD_V, Theme.PAD_H, Theme.PAD_V);
        LinearLayout.LayoutParams p = lp(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.bottomMargin = px(Theme.GAP); c.setLayoutParams(p);
        return c;
    }

    /** 内嵌块：卡片里的分组底（比卡片再低一层）。 */
    static LinearLayout inset() {
        LinearLayout c = col();
        c.setBackground(bg(Theme.CARD2, 12));
        return c;
    }

    static LinearLayout cardHd(String title, String side) {
        LinearLayout h = row(); pad(h, Theme.PAD_H, 18, Theme.PAD_H, 8);
        h.addView(h2(title));
        if (side != null && !side.isEmpty()) {
            TextView s = side(side); s.setGravity(Gravity.END);
            LinearLayout.LayoutParams p = lp(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
            p.gravity = Gravity.END; s.setLayoutParams(p); h.addView(s);
        }
        return h;
    }

    /**
     * 章节头：小标签 + 右侧动作。全屏统一用它分隔内容，不再用大号黑体标题。
     */
    static LinearLayout section(String label, String action, View.OnClickListener cl) {
        return section(label, null, action, cl);
    }
    /** 章节头：小标签 (+ 弱化说明) + 右侧文字动作。 */
    static LinearLayout section(String label, String meta, String action, View.OnClickListener cl) {
        LinearLayout h = row();
        LinearLayout.LayoutParams lp = lp(-1, -2);
        lp.topMargin = px(6); lp.bottomMargin = px(10);
        h.setLayoutParams(lp);
        h.addView(eyebrow(label));
        if (meta != null && !meta.isEmpty()) {
            TextView m = tv(meta, Theme.S_NOTE, Theme.withAlpha(Theme.TX3, 220), Theme.W_REG);
            m.setPadding(px(8), 0, 0, 0);
            h.addView(m);
        }
        if (action != null && !action.isEmpty()) {
            TextView a = tv(action, Theme.S_NOTE, Theme.ACC2, Theme.W_MED);
            LinearLayout.LayoutParams p = lp(0, -2, 1); p.gravity = Gravity.END;
            a.setLayoutParams(p); a.setGravity(Gravity.END);
            a.setPadding(px(12), px(6), 0, px(6));
            if (cl != null) a.setOnClickListener(cl);
            h.addView(a);
        }
        return h;
    }
    static LinearLayout section(String label) { return section(label, null, null, null); }

    static View divider() {
        View v = new View(Store.ctx);
        v.setBackgroundColor(Theme.LINE);
        v.setLayoutParams(lp(LinearLayout.LayoutParams.MATCH_PARENT, 1));
        return v;
    }
    /** 缩进分隔线：与列表文字左缘对齐。 */
    static View divider(float leftInset) {
        View v = divider();
        LinearLayout.LayoutParams p = lp(-1, 1);
        p.leftMargin = px(leftInset);
        v.setLayoutParams(p);
        return v;
    }

    /* ------------------------------------------------------------------ 操作 */

    static TextView button(String text, String style, View.OnClickListener cl) {
        TextView b = center(text, Theme.S_HEAD, Theme.TX, true);
        b.setMinHeight(px(50)); b.setMaxHeight(px(50));
        b.setSingleLine(true); b.setEllipsize(TextUtils.TruncateAt.END);
        pad(b, 14, 10, 14, 10);
        if ("acc".equals(style)) {
            b.setTextColor(Theme.ON_ACC); setBg(b, bg(Theme.ACC, Theme.R_BTN));
        } else if ("soft".equals(style)) {
            b.setTextColor(Theme.ACC2); setBg(b, bg(Theme.ACC_BG, Theme.R_BTN));
        } else if ("line".equals(style)) {
            b.setTextColor(Theme.TX2); setBg(b, bgLine(Color.TRANSPARENT, Theme.LINE2, Theme.R_BTN));
        } else if ("danger".equals(style)) {
            b.setTextColor(Theme.DANGER); setBg(b, bg(Theme.DANGER_BG, Theme.R_BTN));
        } else if ("dangerFill".equals(style)) {
            b.setTextColor(Theme.LIGHT ? Color.WHITE : 0xFF2A0906); setBg(b, bg(Theme.DANGER, Theme.R_BTN));
        } else {
            b.setTextColor(Theme.TX); setBg(b, bg(Theme.CARD2, Theme.R_BTN));
        }
        b.setLayoutParams(lp(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        if (cl != null) b.setOnClickListener(cl);
        return b;
    }

    /** 小号按钮：38 高、12 圆角，用于行内动作。 */
    static TextView mini(String text, View.OnClickListener cl) {
        TextView b = center(text, Theme.S_BODY, Theme.ACC2, true);
        b.setMinHeight(px(38)); b.setMaxHeight(px(38));
        b.setSingleLine(true); b.setEllipsize(TextUtils.TruncateAt.END);
        pad(b, 13, 6, 13, 6);
        b.setLayoutParams(lp(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        setBg(b, bg(Theme.ACC_BG, Theme.R_BTN));
        if (cl != null) b.setOnClickListener(cl);
        return b;
    }
    static TextView mini(String text, String style, View.OnClickListener cl) {
        TextView b = mini(text, cl);
        if ("acc".equals(style)) {
            b.setTextColor(Theme.ON_ACC); setBg(b, bg(Theme.ACC, Theme.R_BTN));
        } else if ("dan".equals(style)) {
            b.setTextColor(Theme.DANGER); setBg(b, bg(Theme.DANGER_BG, Theme.R_BTN));
        } else if ("line".equals(style)) {
            b.setTextColor(Theme.TX2); setBg(b, bgLine(Color.TRANSPARENT, Theme.LINE2, Theme.R_BTN));
        } else if ("plain".equals(style)) {
            b.setTextColor(Theme.TX3); setBg(b, bg(Color.TRANSPARENT, Theme.R_BTN));
        }
        return b;
    }
    /** 纯文字按钮：没有底色，用在卡片右侧。 */
    static TextView textButton(String text, View.OnClickListener cl) {
        TextView b = tv(text, Theme.S_BODY, Theme.ACC2, Theme.W_MED);
        b.setGravity(Gravity.CENTER_VERTICAL);
        pad(b, 6, 8, 6, 8);
        if (cl != null) b.setOnClickListener(cl);
        return b;
    }

    static IconView iconButton(String icon, int color, int bg, String description, View.OnClickListener cl) {
        return iconButton(icon, color, bg, 40, description, cl);
    }
    static IconView iconButton(String icon, int color, int bg, int size, String description, View.OnClickListener cl) {
        IconView b = IconView.make(icon, size == 40 ? 19 : 18, color);
        b.setLayoutParams(lp(px(size), px(size)));
        if (bg != Color.TRANSPARENT) setBg(b, bg(bg, size / 2f));
        else b.setBackground(ripple(bg(Color.TRANSPARENT, size / 2f)));
        b.setContentDescription(description);
        if (android.os.Build.VERSION.SDK_INT >= 26) b.setTooltipText(description);
        if (cl != null) b.setOnClickListener(cl);
        return b;
    }

    static TextView chip(String text, boolean on, View.OnClickListener cl) {
        TextView b = center(text, Theme.S_NOTE, on ? Theme.ACC2 : Theme.TX2, on);
        b.setMinHeight(px(34)); b.setMinWidth(px(44)); b.setMaxLines(2);
        b.setEllipsize(TextUtils.TruncateAt.END); pad(b, 13, 5, 13, 5);
        b.setBackground(ripple(on ? bg(Theme.ACC_BG, 16) : bg(Theme.CARD2, 16)));
        if (cl != null) b.setOnClickListener(cl);
        return b;
    }
    /** 紧凑胶囊：筛选条专用，比 chip 矮 4dp，横向不抢空间。 */
    static TextView chipCompact(String text, boolean on, View.OnClickListener cl) {
        TextView b = center(text, Theme.S_NOTE, on ? Theme.ON_ACC : Theme.TX2, on);
        b.setMinHeight(px(46)); b.setMinWidth(px(56)); b.setGravity(Gravity.CENTER);
        b.setSingleLine(true); b.setEllipsize(TextUtils.TruncateAt.END);
        pad(b, 16, 6, 16, 6);
        b.setBackground(ripple(on ? bg(Theme.ACC, Theme.R_BTN) : bg(Theme.CARD2, Theme.R_BTN)));
        if (cl != null) b.setOnClickListener(cl);
        return b;
    }

    /** 细进度条：track 里塞一个 tag=fill 的块，用 setProgress 改比例。 */
    static LinearLayout progressTrack(int height, float radius) {
        LinearLayout track = row();
        track.setBackground(bg(Theme.CARD3, radius));
        View fill = new View(Store.ctx);
        fill.setTag("fill");
        fill.setBackground(bg(Theme.ACC, radius));
        track.addView(fill, lp(0, -1, 0.02f));
        View rest = new View(Store.ctx);
        track.addView(rest, lp(0, -1, 0.98f));
        track.setLayoutParams(new LinearLayout.LayoutParams(-1, px(height)));
        return track;
    }

    static void setProgress(LinearLayout track, float ratio) {
        if (track == null) return;
        View fill = track.findViewWithTag("fill");
        if (fill == null) return;
        float r = Math.max(0f, Math.min(1f, ratio));
        LinearLayout.LayoutParams fp = (LinearLayout.LayoutParams) fill.getLayoutParams();
        fp.weight = Math.max(0.001f, r);
        fill.setLayoutParams(fp);
        View rest = track.getChildAt(1);
        if (rest != null) {
            LinearLayout.LayoutParams rp = (LinearLayout.LayoutParams) rest.getLayoutParams();
            rp.weight = Math.max(0.001f, 1f - r);
            rest.setLayoutParams(rp);
        }
    }

    /** 虚线描边、透明底 —— 对应网页 .chip.ghost。 */
    static GradientDrawable dashed(int line, float radius) {        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(dp(radius));
        d.setColor(Color.TRANSPARENT);
        d.setStroke(Math.max(1, px(1)), line, dp(4), dp(3));
        return d;
    }

    /** 设置分段控件：选中项直接使用当前强调色。 */
    static LinearLayout seg(String[] items, int selected, View.OnClickListener cl) {
        LinearLayout s = row();
        s.setBackground(bg(Theme.CARD2, Theme.R_BTN)); pad(s, 3, 3, 3, 3);
        for (int i = 0; i < items.length; i++) {
            TextView t = center(items[i], Theme.S_NOTE, i == selected ? Theme.ON_ACC : Theme.TX3,
                    i == selected ? Theme.W_SEMI : Theme.W_REG);
            t.setMinHeight(px(38)); t.setMaxLines(2); t.setTag(i);
            pad(t, 4, 6, 4, 6);
            if (i == selected) t.setBackground(bg(Theme.ACC, 9));
            else t.setBackground(ripple(bg(Color.TRANSPARENT, 9)));
            t.setOnClickListener(cl);
            LinearLayout.LayoutParams p = lp(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1); s.addView(t, p);
        }
        return s;
    }

    /** 下划线标签页。 */
    static LinearLayout tabs(String[] items, int selected, View.OnClickListener cl) {
        LinearLayout bar = row();
        for (int i = 0; i < items.length; i++) {
            LinearLayout cell = col(); cell.setGravity(Gravity.CENTER);
            cell.setTag(i); cell.setMinimumHeight(px(44));
            TextView label = center(items[i], Theme.S_BODY, i == selected ? Theme.TX : Theme.TX3,
                    i == selected ? Theme.W_SEMI : Theme.W_REG);
            label.setPadding(px(6), px(10), px(6), px(7)); cell.addView(label);
            View line = new View(Store.ctx);
            line.setBackground(bg(i == selected ? Theme.ACC : Color.TRANSPARENT, 2));
            cell.addView(line, lp(px(28), px(3)));
            cell.setOnClickListener(cl);
            bar.addView(cell, lp(0, -2, 1));
        }
        return bar;
    }

    static EditText input(String hint, String value, boolean decimal) {
        boolean search = hint != null && hint.contains("搜");
        EditText e = search ? new SearchField() : new EditText(Store.ctx);
        e.setHint(hint); e.setText(value); e.setHintTextColor(Theme.TX3); e.setTextColor(Theme.TX);
        e.setTextSize(TypedValue.COMPLEX_UNIT_DIP, Theme.S_BODY);
        e.setTypeface(W400);
        e.setSingleLine(true);
        e.setInputType(decimal ? android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                : android.text.InputType.TYPE_CLASS_TEXT);
        e.setBackground(search ? bgLine(Theme.CARD, Theme.LINE2, 17) : bg(Theme.CARD2, Theme.R_BTN));
        if (search) pad(e, 44, 11, 14, 11); else pad(e, 13, 11, 13, 11);
        e.setMinHeight(px(46));
        e.setOnFocusChangeListener((v, focused) -> {
            if (focused) revealInput(e);
        });
        return e;
    }

    /** Keep compact values complete on narrow phones; shrink before clipping or ellipsizing. */
    static <T extends TextView> T fitSingleLine(T text, float minSp, float maxSp) {
        text.setSingleLine(true);
        text.setEllipsize(null);
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            text.setAutoSizeTextTypeUniformWithConfiguration(
                    Math.max(1, Math.round(minSp)), Math.max(1, Math.round(maxSp)), 1,
                    TypedValue.COMPLEX_UNIT_SP);
        }
        return text;
    }

    /** 动作名是信息标签而非按钮：保留实底，但尺寸低于所有可点击选项。 */
    static TextView actionNameBadge(String text) {
        TextView tag = tv(text, Theme.S_BODY, Theme.ON_ACC, Theme.W_SEMI);
        tag.setGravity(Gravity.CENTER);
        tag.setIncludeFontPadding(false);
        tag.setPadding(px(12), 0, px(12), 0);
        tag.setMinHeight(px(36));
        tag.setMaxHeight(px(36));
        tag.setMinWidth(px(64));
        tag.setMaxWidth(px(240));
        tag.setBackground(bg(Theme.ACC, 9));
        tag.setSingleLine(true);
        tag.setEllipsize(null);
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            tag.setAutoSizeTextTypeUniformWithConfiguration(10, 15, 1,
                    TypedValue.COMPLEX_UNIT_SP);
        }
        return tag;
    }

    /** 仅在键盘会遮挡时移动，并在键盘上方保留一个输入框高度。 */
    static void revealInput(View input) {
        if (App.act instanceof MainActivity) ((MainActivity) App.act).onInputFocused();
        input.postDelayed(() -> {
            android.graphics.Rect visible = new android.graphics.Rect();
            input.getWindowVisibleDisplayFrame(visible);
            int[] location = new int[2];
            input.getLocationOnScreen(location);
            int inputBottom = location[1] + input.getHeight();
            int targetBottom = visible.bottom - input.getHeight();
            int move = inputBottom - targetBottom;
            if (move <= 0) return;
            android.graphics.Rect area = new android.graphics.Rect(
                    0, 0, input.getWidth(), input.getHeight() + move);
            input.requestRectangleOnScreen(area, false);
        }, 320);
    }

    /** 等宽并排的操作按钮。 */
    static LinearLayout actionRow(View... actions) {
        LinearLayout row = row();
        for (int i = 0; i < actions.length; i++) {
            View action = actions[i];
            LinearLayout.LayoutParams p = lp(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
            if (i > 0) p.leftMargin = px(10);
            action.setLayoutParams(p);
            row.addView(action);
        }
        return row;
    }

    static <T extends View> T margins(T view, float left, float top, float right, float bottom) {
        LinearLayout.LayoutParams p = lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        p.setMargins(px(left), px(top), px(right), px(bottom));
        view.setLayoutParams(p);
        return view;
    }

    static LinearLayout kvRow(String k, String v) {
        LinearLayout r = row(); pad(r, 0, 9, 0, 9);
        r.addView(tv(k, 13, Theme.TX3));
        TextView b = tv(v, 13, Theme.TX, true); b.setGravity(Gravity.END);
        b.setLayoutParams(lp(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1)); r.addView(b);
        return r;
    }

    /** 设置行只保留文字与尾部状态，避免重复、含义含混的装饰图标。 */
    static LinearLayout settingsRow(String title, String sub, String icon, View.OnClickListener cl, boolean danger) {
        LinearLayout r = row(); pad(r, Theme.PAD_H, 8, Theme.PAD_H, 8);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setLayoutParams(lp(LinearLayout.LayoutParams.MATCH_PARENT, px(58)));
        r.setBackground(ripple(bg(Color.TRANSPARENT, 0)));
        LinearLayout tx = col(); LinearLayout.LayoutParams tp = lp(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        tx.setLayoutParams(tp);
        tx.addView(tv(title, Theme.S_BODY, danger ? Theme.DANGER : Theme.TX, Theme.W_MED));
        if (sub != null && !sub.isEmpty()) {
            TextView secondary = tv(sub, Theme.S_NOTE, Theme.TX3, Theme.W_REG);
            secondary.setTag("sub");
            secondary.setMaxLines(1); secondary.setEllipsize(TextUtils.TruncateAt.END);
            secondary.setPadding(0, px(3), 0, 0);
            tx.addView(secondary);
        }
        r.addView(tx);
        r.addView(IconView.make("forward", 14, danger ? Theme.DANGER
                : Theme.withAlpha(Theme.ACC2, 190)), lp(px(18), px(18)));
        if (cl != null) r.setOnClickListener(cl);
        return r;
    }

    /** 只展示事实、不可点的行：右侧是数值，没有箭头。 */
    static LinearLayout infoRow(String title, String sub, String value, String icon) {
        LinearLayout r = row(); pad(r, Theme.PAD_H, 10, Theme.PAD_H, 10);
        r.setMinimumHeight(px(56));
        FrameLayout shell = new FrameLayout(Store.ctx);
        shell.setBackground(bg(Theme.ACC_BG, 10));
        shell.addView(IconView.make(icon, 17, Theme.ACC2),
                new FrameLayout.LayoutParams(px(17), px(17), Gravity.CENTER));
        LinearLayout.LayoutParams sp = lp(px(32), px(32)); sp.rightMargin = px(12);
        r.addView(shell, sp);
        LinearLayout tx = col(); tx.setLayoutParams(lp(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        tx.addView(tv(title, Theme.S_BODY, Theme.TX, Theme.W_MED));
        if (sub != null && !sub.isEmpty()) {
            TextView secondary = tv(sub, Theme.S_NOTE, Theme.TX3, Theme.W_REG);
            secondary.setTag("sub");
            secondary.setMaxLines(1); secondary.setEllipsize(TextUtils.TruncateAt.END);
            secondary.setPadding(0, px(3), 0, 0);
            tx.addView(secondary);
        }
        r.addView(tx);
        r.addView(tv(value, Theme.S_NOTE, Theme.TX2, Theme.W_MED));
        return r;
    }

    /** 就地改设置行的副标题，避免为了一个数字重绘整页。 */
    static void setRowSub(View row, String sub) {
        if (row == null) return;
        View v = row.findViewWithTag("sub");
        if (v instanceof TextView) ((TextView) v).setText(sub);
    }

    /** 开关行：整行可点，状态就地翻转，不触发页面重建。 */
    interface OnToggle { void on(boolean value); }

    static LinearLayout switchRow(String title, String sub, boolean on, OnToggle cb) {
        return switchRow(title, sub, null, on, cb);
    }

    static LinearLayout switchRow(String title, String sub, String icon, boolean on, OnToggle cb) {
        LinearLayout r = row(); pad(r, Theme.PAD_H, 8, Theme.PAD_H, 8);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setLayoutParams(lp(LinearLayout.LayoutParams.MATCH_PARENT, px(58)));
        r.setBackground(ripple(bg(Color.TRANSPARENT, 0)));
        LinearLayout tx = col(); tx.setLayoutParams(lp(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        tx.addView(tv(title, Theme.S_BODY, Theme.TX, Theme.W_MED));
        if (sub != null && !sub.isEmpty()) {
            TextView s = tv(sub, Theme.S_NOTE, Theme.TX3, Theme.W_REG);
            s.setPadding(0, px(3), 0, 0);
            tx.addView(s);
        }
        r.addView(tx);
        ToggleView sw = new ToggleView(on);
        r.addView(sw);
        r.setOnClickListener(v -> {
            boolean next = !sw.isOn();
            sw.setOn(next);
            if (cb != null) cb.on(next);
        });
        return r;
    }

    /** 主行动按钮：整屏最重的一块，实心强调色 + 图标，圆角 12。 */
    static LinearLayout cta(String text, String iconName, View.OnClickListener cl) {
        return cta(text, iconName, 56, cl);
    }

    static LinearLayout cta(String text, String iconName, int height, View.OnClickListener cl) {
        LinearLayout b = row();
        b.setGravity(Gravity.CENTER);
        b.setBackground(ripple(bg(Theme.ACC, Theme.R_BTN)));
        b.setMinimumHeight(px(height));
        b.setLayoutParams(lp(LinearLayout.LayoutParams.MATCH_PARENT, px(height)));
        if (iconName != null && !iconName.isEmpty()) {
            IconView ic = IconView.make(iconName, 18, Theme.ON_ACC);
            LinearLayout.LayoutParams ip = lp(px(18), px(18)); ip.rightMargin = px(8);
            b.addView(ic, ip);
        }
        TextView t = center(text, Theme.S_HEAD, Theme.ON_ACC, true);
        b.addView(t);
        if (cl != null) b.setOnClickListener(cl);
        return b;
    }

    /** 三点菜单：把"编辑/删除"收进二级操作，卡片上只留一个不起眼的入口。 */
    static IconView more(View.OnClickListener cl) {
        IconView v = IconView.make("more", 18, Theme.TX3);
        v.setLayoutParams(lp(px(30), px(30)));
        v.setBackground(ripple(bg(Color.TRANSPARENT, 15)));
        v.setContentDescription("更多操作");
        if (android.os.Build.VERSION.SDK_INT >= 26) v.setTooltipText("更多操作");
        if (cl != null) v.setOnClickListener(cl);
        return v;
    }

    /** 页面级新增动作属于一级命令，使用主题色实底。 */
    static LinearLayout addRow(String text, View.OnClickListener cl) {
        LinearLayout b = row();
        b.setGravity(Gravity.CENTER);
        b.setMinimumHeight(px(50));
        b.setBackground(ripple(bg(Theme.ACC, Theme.R_BTN)));
        TextView t = center(text, Theme.S_BODY, Theme.ON_ACC, Theme.W_MED);
        b.addView(t);
        b.setLayoutParams(lp(-1, px(50)));
        if (cl != null) b.setOnClickListener(cl);
        return b;
    }

    static LinearLayout ghostAdd(String text, View.OnClickListener cl) {
        LinearLayout b = row();
        b.setGravity(Gravity.CENTER);
        b.setMinimumHeight(px(48));
        b.setBackground(ripple(dashed(Theme.LINE2, Theme.R_BTN)));
        TextView t = center(text, Theme.S_BODY, Theme.TX2, Theme.W_MED);
        b.addView(t);
        LinearLayout.LayoutParams p = lp(-1, px(48));
        p.bottomMargin = px(4);
        b.setLayoutParams(p);
        if (cl != null) b.setOnClickListener(cl);
        return b;
    }

    static ImageView accentDot(int color, boolean on) {
        ImageView v = new ImageView(Store.ctx);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL); d.setColor(color);
        d.setStroke(px(on ? 3 : 1), on ? Theme.TX : Theme.LINE2);
        v.setBackground(d); v.setLayoutParams(lp(px(38), px(38)));
        return v;
    }

    static View accentSwatch(int color, boolean on, String description) {
        AccentSwatchView v = new AccentSwatchView(color, on);
        v.setContentDescription(description);
        if (android.os.Build.VERSION.SDK_INT >= 26) v.setTooltipText(description);
        return v;
    }

    /** 色板格子：方块色片 + 名字，选中时描一圈细边并打勾，整格可点。 */
    static LinearLayout accentCell(int color, String name, boolean on, View.OnClickListener cl) {
        LinearLayout cell = col();
        cell.setGravity(Gravity.CENTER);
        cell.setPadding(0, px(2), 0, px(2));
        cell.setBackground(ripple(bg(Color.TRANSPARENT, 12)));
        cell.addView(accentSwatch(color, on, name));
        TextView t = center(name, Theme.S_NOTE, on ? Theme.TX : Theme.TX3,
                on ? Theme.W_MED : Theme.W_REG);
        t.setPadding(0, px(6), 0, 0);
        cell.addView(t);
        if (cl != null) cell.setOnClickListener(cl);
        return cell;
    }

    interface OnColorPick { void onColor(int color); }

    static View accentPalette(int color, OnColorPick cb) {
        return new AccentPaletteView(color, cb);
    }

    static View toggle(boolean on) { return new ToggleView(on); }

    /** 状态小圆点。 */
    static View dot(int color, float size) {
        View v = new View(Store.ctx);
        v.setBackground(bg(color, size / 2f));
        v.setLayoutParams(lp(px(size), px(size)));
        return v;
    }

    static View timerDial(View clock) {
        FrameLayout dial = new FrameLayout(Store.ctx);
        dial.setLayoutParams(lp(LinearLayout.LayoutParams.MATCH_PARENT, px(188)));
        dial.addView(new TimerHaloView(), new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        dial.addView(clock, cp);
        return dial;
    }

    static ScrollView pageScroll() {
        ScrollView s = new ScrollView(Store.ctx);
        s.setFillViewport(true);
        s.setVerticalScrollBarEnabled(false);
        s.setFadingEdgeLength(0);
        s.setClipToPadding(false);
        s.setClipChildren(false);
        /* 顶部回弹会触发额外绘制，长页面尤其容易出现一次明显顿挫。 */
        s.setOverScrollMode(View.OVER_SCROLL_NEVER);
        return s;
    }

    static void pressMotion(View v) { /* ripple 已提供反馈，不再做缩放 */ }
}

final class SearchField extends EditText {
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    SearchField() { super(Store.ctx); }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        iconPaint.setStyle(Paint.Style.STROKE); iconPaint.setStrokeWidth(Ui.dp(1.7f));
        iconPaint.setStrokeCap(Paint.Cap.ROUND); iconPaint.setColor(Theme.TX3);
        float cx = Ui.dp(22), cy = getHeight() / 2f - Ui.dp(1);
        canvas.drawCircle(cx, cy, Ui.dp(6), iconPaint);
        canvas.drawLine(cx + Ui.dp(4.5f), cy + Ui.dp(4.5f), cx + Ui.dp(9), cy + Ui.dp(9), iconPaint);
    }
}

/** 色片：同高圆角矩形；仅用对勾表示选中，不再增加外圈。 */
final class AccentSwatchView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int swatch;
    private final boolean selected;

    AccentSwatchView(int swatch, boolean selected) {
        super(Store.ctx); this.swatch = swatch; this.selected = selected;
        setLayoutParams(Ui.lp(Ui.px(38), Ui.px(38)));
        setClickable(true);
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        RectF box = new RectF(Ui.dp(1), Ui.dp(1), getWidth() - Ui.dp(1), getHeight() - Ui.dp(1));
        paint.setStyle(Paint.Style.FILL); paint.setColor(swatch);
        c.drawRoundRect(box, Ui.dp(10), Ui.dp(10), paint);
        if (selected) {
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(Ui.dp(2));
            paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setColor(Color.WHITE);
            Path check = new Path();
            check.moveTo(cx - Ui.dp(4.5f), cy);
            check.lineTo(cx - Ui.dp(1.2f), cy + Ui.dp(3.4f));
            check.lineTo(cx + Ui.dp(5f), cy - Ui.dp(3.4f));
            c.drawPath(check, paint);
        }
    }
}

/** 自定义强调色色盘：角度选色相，离中心距离选饱和度。 */
final class AccentPaletteView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] hsv = new float[]{150f, .55f, .72f};
    private final Ui.OnColorPick callback;

    AccentPaletteView(int color, Ui.OnColorPick callback) {
        super(Store.ctx);
        Color.colorToHSV(color, hsv);
        hsv[2] = Theme.LIGHT ? .68f : .82f;
        this.callback = callback;
        setLayoutParams(Ui.lp(-1, Ui.px(190)));
        setContentDescription("自定义强调色色盘");
    }

    private float radius() { return Math.max(1, Math.min(getWidth(), getHeight()) / 2f - Ui.dp(10)); }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float cx = getWidth() / 2f, cy = getHeight() / 2f, r = radius();
        paint.setShader(new SweepGradient(cx, cy, new int[]{
                0xFFFF4040, 0xFFFFFF40, 0xFF40FF40, 0xFF40FFFF,
                0xFF4040FF, 0xFFFF40FF, 0xFFFF4040}, null));
        c.drawCircle(cx, cy, r, paint);
        paint.setShader(new RadialGradient(cx, cy, r, Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, paint);
        paint.setShader(null);
        float a = (float) Math.toRadians(hsv[0]);
        float x = cx + (float) Math.cos(a) * r * hsv[1];
        float y = cy + (float) Math.sin(a) * r * hsv[1];
        paint.setStyle(Paint.Style.FILL); paint.setColor(Color.HSVToColor(hsv));
        c.drawCircle(x, y, Ui.dp(9), paint);
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(Ui.dp(3)); paint.setColor(Color.WHITE);
        c.drawCircle(x, y, Ui.dp(10.5f), paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void pick(float x, float y) {
        float dx = x - getWidth() / 2f, dy = y - getHeight() / 2f;
        float r = radius();
        float d = Math.min(r, (float) Math.sqrt(dx * dx + dy * dy));
        hsv[0] = ((float) Math.toDegrees(Math.atan2(dy, dx)) + 360f) % 360f;
        hsv[1] = Math.max(.08f, d / r);
        int color = Color.HSVToColor(hsv);
        invalidate();
        if (callback != null) callback.onColor(color);
    }

    @Override public boolean onTouchEvent(android.view.MotionEvent e) {
        if (e.getAction() == android.view.MotionEvent.ACTION_DOWN
                || e.getAction() == android.view.MotionEvent.ACTION_MOVE) {
            pick(e.getX(), e.getY());
            return true;
        }
        return e.getAction() == android.view.MotionEvent.ACTION_UP || super.onTouchEvent(e);
    }
}

final class ToggleView extends View {
    private boolean on;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    ToggleView(boolean on) {
        super(Store.ctx); this.on = on;
        setLayoutParams(Ui.lp(Ui.px(56), Ui.px(44)));
        setClickable(false);
    }

    boolean isOn() { return on; }
    void setOn(boolean value) { on = value; invalidate(); }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float w = Ui.dp(46), h = Ui.dp(28);
        float left = (getWidth() - w) / 2f, top = (getHeight() - h) / 2f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(on ? Theme.ACC : Theme.CARD3);
        c.drawRoundRect(left, top, left + w, top + h, h / 2f, h / 2f, paint);
        paint.setColor(on ? Theme.ON_ACC : Theme.TX3);
        float r = Ui.dp(on ? 10 : 8);
        float cx = on ? left + w - Ui.dp(14) : left + Ui.dp(14);
        c.drawCircle(cx, top + h / 2f, r, paint);
    }
}

final class TimerHaloView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    TimerHaloView() { super(Store.ctx); }
    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float cx = getWidth() / 2f, cy = getHeight() / 2f + Ui.dp(7);
        float rx = Math.min(Ui.dp(126), getWidth() * .36f), ry = Ui.dp(70);
        RectF oval = new RectF(cx - rx, cy - ry, cx + rx, cy + ry);
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(Ui.dp(6)); paint.setColor(Theme.withAlpha(Theme.ACC, Theme.LIGHT ? 22 : 38));
        c.drawArc(oval, 155, 230, false, paint);
        paint.setStrokeWidth(Ui.dp(3)); paint.setColor(Theme.ACC);
        c.drawArc(oval, 155, 108, false, paint);
        paint.setStyle(Paint.Style.FILL); paint.setColor(Theme.ACC);
        c.drawCircle(cx - rx * .9f, cy + ry * .48f, Ui.dp(3.5f), paint);
        c.drawCircle(cx + rx * .9f, cy + ry * .48f, Ui.dp(3.5f), paint);
    }
}

/** 休息胶囊的倒计时填充：直接按剩余比例绘制，避免 scaleX 把圆角一起压扁。 */
final class RestFillView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float ratio = 1f;

    RestFillView() { super(Store.ctx); }

    void setRatio(float value) {
        ratio = Math.max(0f, Math.min(1f, value));
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float right = getWidth() * ratio;
        if (right <= 0f) return;
        float radius = Math.min(Ui.dp(26), Math.min(getHeight() / 2f, right / 2f));
        paint.setColor(Theme.withAlpha(Theme.ACC, Theme.LIGHT ? 58 : 78));
        canvas.drawRoundRect(0, 0, right, getHeight(), radius, radius, paint);
    }
}

/** 休息倒计时环。 */
final class RestCountdownView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float ratio = 1f;

    RestCountdownView() { super(Store.ctx); }

    void setRatio(float value) {
        ratio = Math.max(0f, Math.min(1f, value));
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        float r = Math.max(Ui.dp(11), Math.min(getWidth(), getHeight()) / 2f - Ui.dp(9));
        RectF oval = new RectF(cx - r, cy - r, cx + r, cy + r);
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(Ui.dp(3)); paint.setColor(Theme.CARD3);
        c.drawCircle(cx, cy, r, paint);
        paint.setColor(Theme.ACC);
        c.drawArc(oval, -90, 360f * ratio, false, paint);
        paint.setStyle(Paint.Style.FILL);
        c.drawCircle(cx, cy, Ui.dp(2.5f), paint);
    }
}

/** 计时数字：自绘基线，避免多 TextView 拼装时冒号错位。 */
final class ClockView extends View {
    private final Paint num = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint colon = new Paint(Paint.ANTI_ALIAS_FLAG);
    private String h = "00", m = "00", s = "00";
    private final float size = 42f;

    ClockView() {
        super(Store.ctx);
        num.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        num.setTextSize(Ui.dp(size));
        num.setColor(Theme.TX);
        if (android.os.Build.VERSION.SDK_INT >= 21) num.setFontFeatureSettings("tnum");
        colon.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        colon.setTextSize(Ui.dp(size - 2));
        colon.setColor(Theme.withAlpha(Theme.TX3, 150));
    }

    void set(String hh, String mm, String ss) {
        if (hh.equals(h) && mm.equals(m) && ss.equals(s)) return;
        h = hh; m = mm; s = ss;
        requestLayout();
        invalidate();
    }

    private float gap() { return Ui.dp(2); }
    private float colonSlot() { return Ui.dp(6); }

    @Override protected void onMeasure(int wSpec, int hSpec) {
        float wpx = num.measureText(h) + num.measureText(m) + num.measureText(s)
                + (colonSlot() + gap() * 2) * 2;
        setMeasuredDimension((int) Math.ceil(wpx), (int) Math.ceil(Ui.dp(size) * 1.3f));
    }

    private void drawColon(Canvas c, float x, float baseline) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Theme.withAlpha(Theme.TX3, 205));
        float cx = x + colonSlot() / 2f;
        c.drawCircle(cx, baseline - Ui.dp(25f), Ui.dp(3.2f), p);
        c.drawCircle(cx, baseline - Ui.dp(13f), Ui.dp(3.2f), p);
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        Paint.FontMetrics fm = num.getFontMetrics();
        float baseline = getHeight() / 2f - (fm.ascent + fm.descent) / 2f;
        float x = 0;
        c.drawText(h, x, baseline, num); x += num.measureText(h) + gap();
        drawColon(c, x, baseline); x += colonSlot() + gap();
        c.drawText(m, x, baseline, num); x += num.measureText(m) + gap();
        drawColon(c, x, baseline); x += colonSlot() + gap();
        num.setColor(Theme.ACC2);
        c.drawText(s, x, baseline, num);
        num.setColor(Theme.TX);
    }
}

/** 轻量矢量图标：24 网格、1.7dp 线宽，视觉重量统一。 */
final class IconView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final String name;
    private final float size;
    private int color;

    private IconView(String name, float size, int color) {
        super(Store.ctx);
        this.name = name; this.size = size; this.color = color;
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(1.7f);
        paint.setColor(color); paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeJoin(Paint.Join.ROUND);
        setLayoutParams(new ViewGroup.LayoutParams(Ui.px(size), Ui.px(size)));
    }
    static IconView make(String name, float size, int color) { return new IconView(name, size, color); }
    void setColor(int c) { color = c; paint.setColor(c); invalidate(); }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float S = Ui.dp(size) / 24f;
        float visual = Ui.dp(size);
        c.save();
        c.translate((getWidth() - visual) / 2f, (getHeight() - visual) / 2f);
        c.scale(S, S);
        switch (name) {
            case "train":
                c.drawRoundRect(2.8f,9.2f,5.5f,14.8f,1.2f,1.2f,paint);
                c.drawRoundRect(5.5f,6.8f,8.6f,17.2f,1.4f,1.4f,paint);
                c.drawRoundRect(15.4f,6.8f,18.5f,17.2f,1.4f,1.4f,paint);
                c.drawRoundRect(18.5f,9.2f,21.2f,14.8f,1.2f,1.2f,paint);
                c.drawLine(8.6f,12,15.4f,12,paint); break;
            case "log":
                c.drawRoundRect(4,3.5f,20,20.5f,3f,3f,paint);
                for (int yy = 8; yy <= 16; yy += 4) {
                    c.drawCircle(7.2f,yy,0.85f,paint); c.drawLine(10,yy,17,yy,paint);
                }
                break;
            case "trend":
                path.reset(); path.moveTo(3.5f,18); path.cubicTo(7,17,7.5f,10,11,11.5f);
                path.cubicTo(14,13,15.5f,5.5f,20.5f,6.5f); c.drawPath(path,paint);
                c.drawCircle(3.5f,18,1.2f,paint); c.drawCircle(11,11.5f,1.2f,paint);
                c.drawCircle(20.5f,6.5f,1.2f,paint); break;
            case "body":
                c.drawCircle(12,4.8f,2.2f,paint);
                path.reset(); path.moveTo(8,9); path.quadTo(12,7.2f,16,9);
                path.lineTo(15,14); path.lineTo(17.5f,20);
                path.moveTo(8,9); path.lineTo(9,14); path.lineTo(6.5f,20);
                path.moveTo(9,14); path.quadTo(12,15.2f,15,14); c.drawPath(path,paint); break;
            case "muscle":
                // Lucide biceps-flexed, ISC licensed.
                path.reset();
                path.moveTo(12.409f, 13.017f);
                path.cubicTo(14.2f, 8.8f, 20.5f, 9.3f, 22f, 15f);
                path.cubicTo(22f, 18.866f, 18f, 22f, 13f, 22f);
                path.cubicTo(8.923f, 22f, 4.847f, 21.18f, 2.629f, 19.538f);
                path.cubicTo(2.203f, 19.222f, 1.998f, 18.706f, 2.009f, 18.176f);
                path.cubicTo(2.118f, 12.723f, 2.627f, 2f, 10f, 2f);
                path.cubicTo(11.657f, 2f, 13f, 3.343f, 13f, 5f);
                path.cubicTo(13f, 6.105f, 12.105f, 7f, 11f, 7f);
                path.cubicTo(9.895f, 7f, 9.36f, 6.556f, 9f, 6f);
                c.drawPath(path, paint);
                path.reset(); path.moveTo(15f, 14f);
                path.cubicTo(12.6f, 12.5f, 9f, 13.3f, 7.416f, 16f);
                c.drawPath(path, paint);
                path.reset(); path.moveTo(9.964f, 6.825f);
                path.cubicTo(8.019f, 7.977f, 9.5f, 13f, 8f, 15f);
                c.drawPath(path, paint);
                break;
            case "settings":
                path.reset(); path.moveTo(4,6); path.lineTo(8,6); path.moveTo(12,6); path.lineTo(20,6);
                path.moveTo(4,12); path.lineTo(13,12); path.moveTo(17,12); path.lineTo(20,12);
                path.moveTo(4,18); path.lineTo(7,18); path.moveTo(11,18); path.lineTo(20,18); c.drawPath(path,paint);
                c.drawCircle(10,6,2,paint); c.drawCircle(15,12,2,paint); c.drawCircle(9,18,2,paint); break;
            case "trash":
                c.drawLine(5,7,19,7,paint); c.drawLine(9.5f,7,9.5f,5.2f,paint); c.drawLine(14.5f,5.2f,14.5f,7,paint);
                path.reset(); path.moveTo(7,7); path.lineTo(7.8f,19.2f); path.lineTo(16.2f,19.2f); path.lineTo(17,7); c.drawPath(path,paint); break;
            case "edit":
                path.reset(); path.moveTo(5,19); path.lineTo(8.5f,18.2f); path.lineTo(19,7.7f);
                path.lineTo(15.3f,4); path.lineTo(4.8f,14.5f); path.close();
                path.moveTo(13.8f,5.5f); path.lineTo(17.5f,9.2f); c.drawPath(path,paint); break;
            case "plus":
                c.drawLine(12,5,12,19,paint); c.drawLine(5,12,19,12,paint); break;
            case "minus": c.drawLine(5,12,19,12,paint); break;
            case "close":
                c.drawLine(6,6,18,18,paint); c.drawLine(18,6,6,18,paint); break;
            case "check":
                path.reset(); path.moveTo(5,12.5f); path.lineTo(10,17); path.lineTo(19,7);
                c.drawPath(path, paint); break;
            case "spark":
                path.reset(); path.moveTo(12,3); path.lineTo(13.8f,10.2f); path.lineTo(21,12); path.lineTo(13.8f,13.8f);
                path.lineTo(12,21); path.lineTo(10.2f,13.8f); path.lineTo(3,12); path.lineTo(10.2f,10.2f); path.close(); c.drawPath(path,paint); break;
            case "list":
                for (int i=0;i<3;i++) { c.drawLine(8,6+i*6,20,6+i*6,paint); c.drawCircle(5,6+i*6,1.2f,paint); } break;
            case "layers":
                path.reset(); path.moveTo(12,3); path.lineTo(21,8); path.lineTo(12,13); path.lineTo(3,8); path.close();
                path.moveTo(3,13); path.lineTo(12,18); path.lineTo(21,13); c.drawPath(path,paint); break;
            case "timer":
                c.drawCircle(12,13,8,paint); c.drawLine(12,13,12,8,paint); c.drawLine(12,13,15.5f,15.5f,paint); c.drawLine(9,2,15,2,paint); break;
            case "bell":
                path.reset(); path.moveTo(6,17); path.lineTo(18,17); path.lineTo(16,14); path.lineTo(16,10);
                path.quadTo(16,6,12,6); path.quadTo(8,6,8,10); path.lineTo(8,14); path.close(); c.drawPath(path,paint);
                c.drawLine(10.5f,19.5f,13.5f,19.5f,paint); break;
            case "vibrate":
                c.drawRoundRect(8,4,16,20,2,2,paint);
                path.reset(); path.moveTo(5.5f,7.5f); path.quadTo(3.5f,12,5.5f,16.5f);
                path.moveTo(18.5f,7.5f); path.quadTo(20.5f,12,18.5f,16.5f); c.drawPath(path,paint);
                c.drawLine(11,17.5f,13,17.5f,paint); break;
            case "trophy":
                path.reset();
                path.moveTo(8,4.5f); path.lineTo(16,4.5f); path.lineTo(15.4f,10.2f);
                path.cubicTo(15.1f,13,13.8f,14.5f,12,14.5f);
                path.cubicTo(10.2f,14.5f,8.9f,13,8.6f,10.2f); path.close();
                c.drawPath(path,paint);
                path.reset(); path.moveTo(8,6.5f); path.lineTo(4.5f,6.5f); path.lineTo(5.1f,10f);
                path.cubicTo(5.4f,11.7f,6.6f,12.5f,8.8f,12.5f);
                path.moveTo(16,6.5f); path.lineTo(19.5f,6.5f); path.lineTo(18.9f,10f);
                path.cubicTo(18.6f,11.7f,17.4f,12.5f,15.2f,12.5f);
                path.moveTo(12,14.5f); path.lineTo(12,18.5f);
                path.moveTo(8.5f,20); path.lineTo(15.5f,20);
                c.drawPath(path,paint); break;
            case "refresh":
                path.reset(); path.moveTo(19, 8); path.lineTo(19, 4); path.lineTo(15, 4);
                path.moveTo(18.3f, 5.5f); path.cubicTo(14.8f, 2.7f, 9.5f, 3.2f, 6.5f, 6.5f);
                path.cubicTo(3.7f, 9.6f, 3.8f, 14.4f, 6.8f, 17.4f);
                path.moveTo(5, 16); path.lineTo(5, 20); path.lineTo(9, 20);
                path.moveTo(5.7f, 18.5f); path.cubicTo(9.2f, 21.3f, 14.5f, 20.8f, 17.5f, 17.5f);
                path.cubicTo(20.3f, 14.4f, 20.2f, 9.6f, 17.2f, 6.6f);
                c.drawPath(path, paint); break;
            case "send":
                path.reset(); path.moveTo(3.5f, 4.5f); path.lineTo(21, 12);
                path.lineTo(3.5f, 19.5f); path.lineTo(7.3f, 12); path.close();
                path.moveTo(7.3f, 12); path.lineTo(15.5f, 12);
                c.drawPath(path, paint); break;
            case "chat":
                path.reset(); path.moveTo(5.5f, 5f); path.lineTo(18.5f, 5f);
                path.quadTo(21f, 5f, 21f, 7.5f); path.lineTo(21f, 14.5f);
                path.quadTo(21f, 17f, 18.5f, 17f); path.lineTo(11f, 17f);
                path.lineTo(6.5f, 20.5f); path.lineTo(7.3f, 17f); path.lineTo(5.5f, 17f);
                path.quadTo(3f, 17f, 3f, 14.5f); path.lineTo(3f, 7.5f);
                path.quadTo(3f, 5f, 5.5f, 5f); c.drawPath(path, paint);
                paint.setStyle(Paint.Style.FILL);
                c.drawCircle(8f, 11f, 1.05f, paint); c.drawCircle(12f, 11f, 1.05f, paint);
                c.drawCircle(16f, 11f, 1.05f, paint);
                paint.setStyle(Paint.Style.STROKE); break;
            case "sort":
                for (int i=0;i<3;i++) { c.drawLine(4,6+i*6,20,6+i*6,paint); c.drawCircle(8,6+i*6,1.2f,paint); } break;
            case "up": path.reset(); path.moveTo(6,14); path.lineTo(12,8); path.lineTo(18,14); c.drawPath(path,paint); break;
            case "down": path.reset(); path.moveTo(6,10); path.lineTo(12,16); path.lineTo(18,10); c.drawPath(path,paint); break;
            case "back": path.reset(); path.moveTo(15,5); path.lineTo(8,12); path.lineTo(15,19); c.drawPath(path,paint); break;
            case "forward": path.reset(); path.moveTo(9.5f,5); path.lineTo(16,12); path.lineTo(9.5f,19); c.drawPath(path,paint); break;
            case "drag":
                for (int yy = 7; yy <= 17; yy += 5) {
                    c.drawCircle(9, yy, 1.15f, paint);
                    c.drawCircle(15, yy, 1.15f, paint);
                }
                break;
            case "camera":
                c.drawRoundRect(3,8.5f,21,20,2.5f,2.5f,paint); c.drawCircle(12,13.6f,3.6f,paint); break;
            case "book":
                path.reset(); path.moveTo(4,5); path.lineTo(11,5); path.lineTo(13,7); path.lineTo(20,7); path.lineTo(20,19);
                path.lineTo(13,19); path.lineTo(11,17); path.lineTo(4,17); path.close(); c.drawPath(path,paint); break;
            case "heart":
                path.reset(); path.moveTo(12,20); path.cubicTo(3,14,4,7,9,6); path.cubicTo(11,5.5f,12,7,12,8);
                path.cubicTo(12,7,13,5.5f,15,6); path.cubicTo(20,7,21,14,12,20); path.close(); c.drawPath(path,paint); break;
            case "upArrow": path.reset(); path.moveTo(12,20); path.lineTo(12,4); path.moveTo(7,9); path.lineTo(12,4); path.lineTo(17,9); c.drawPath(path,paint); break;
            case "downArrow": path.reset(); path.moveTo(12,4); path.lineTo(12,20); path.moveTo(7,15); path.lineTo(12,20); path.lineTo(17,15); c.drawPath(path,paint); break;
            case "more":
                paint.setStyle(Paint.Style.FILL);
                c.drawCircle(5.4f, 12, 1.55f, paint);
                c.drawCircle(12, 12, 1.55f, paint);
                c.drawCircle(18.6f, 12, 1.55f, paint);
                paint.setStyle(Paint.Style.STROKE); break;
            case "play":
                paint.setStyle(Paint.Style.FILL);
                path.reset(); path.moveTo(8, 5.4f); path.lineTo(19, 12); path.lineTo(8, 18.6f); path.close();
                c.drawPath(path, paint); paint.setStyle(Paint.Style.STROKE); break;
            case "stop":
                paint.setStyle(Paint.Style.FILL);
                c.drawRoundRect(new RectF(6.5f, 6.5f, 17.5f, 17.5f), 2.6f, 2.6f, paint);
                paint.setStyle(Paint.Style.STROKE); break;
            default: c.drawCircle(12,12,4,paint);
        }
        c.restore();
    }
}

/** 训练完成页的短时烟花粒子，随覆盖层销毁，不保留后台动画。 */
final class FireworkView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private android.animation.ValueAnimator animator;
    private float progress;

    FireworkView() {
        super(Store.ctx);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        animator = android.animation.ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(2600);
        animator.setInterpolator(new android.view.animation.LinearInterpolator());
        animator.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override protected void onDetachedFromWindow() {
        if (animator != null) animator.cancel();
        animator = null;
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        float reach = Math.min(w, h) * .25f;
        drawBurst(canvas, w * .22f, h * .27f, 0f, reach, Theme.ACC, 0.2f);
        drawBurst(canvas, w * .78f, h * .24f, .12f, reach * .92f, 0xFFFFC857, 1.1f);
        drawBurst(canvas, w * .16f, h * .64f, .28f, reach * .78f, 0xFF43C6AC, 2.0f);
        drawBurst(canvas, w * .84f, h * .62f, .40f, reach * .82f, 0xFFFF6B6B, 2.8f);
    }

    private void drawBurst(Canvas canvas, float cx, float cy, float delay,
                           float reach, int color, float angleOffset) {
        float t = (progress - delay) / .55f;
        if (t < 0f || t > 1f) return;
        int alpha = Math.max(0, Math.min(255, Math.round(255 * (1f - t) * (1f - t))));
        paint.setColor((color & 0x00FFFFFF) | (alpha << 24));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(Ui.dp(2.2f));
        int rays = 18;
        float radius = Ui.dp(10) + reach * t;
        float tail = Ui.dp(8) + Ui.dp(7) * t;
        float gravity = Ui.dp(22) * t * t;
        for (int i = 0; i < rays; i++) {
            float angle = angleOffset + (float) (Math.PI * 2 * i / rays);
            float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
            float x2 = cx + cos * radius;
            float y2 = cy + sin * radius + gravity;
            float x1 = cx + cos * Math.max(0, radius - tail);
            float y1 = cy + sin * Math.max(0, radius - tail) + gravity;
            paint.setStyle(Paint.Style.STROKE);
            canvas.drawLine(x1, y1, x2, y2, paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(x2, y2, Ui.dp(2.2f), paint);
        }
    }
}
