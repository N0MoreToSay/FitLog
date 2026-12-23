package com.fitlog.n0moretosay;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 五个页面。
 *
 * 版式规则（本轮重构）：
 * · 页内不再放大标题 —— 底部导航已经说明这是哪一页。
 * · 只有一张"主卡"承担该页的主要动作，其余信息退到卡片里的次行。
 * · 点击只改局部：日期、开关、数字都不再触发整页重建。
 */
final class Pages {
    private static final String[] WD = {"周日", "周一", "周二", "周三", "周四", "周五", "周六"};

    /* 训练页 */
    private static LinearLayout exList;
    private static TextView exSum, startMeta;
    private static FrameLayout workoutProgressTrack;
    private static View workoutProgressFill;
    private static String restAnchorExercise = "";
    private static int restAnchorSet = -1;
    private static final List<ExHolder> activeExerciseHolders = new ArrayList<>();

    /* 分析页 */

    private static LinearLayout analysisBox;
    private static long analysisCacheRevision = -1;
    private static String analysisCacheKey = "";
    private static List<JSONObject> analysisCacheSessions = Collections.emptyList();
    private static List<ExStat> analysisCacheStats = Collections.emptyList();
    private static long analysisBoundsRevision = -1;
    private static String[] analysisBoundsCache = {Store.today(), Store.today()};
    private static int analysisRenderToken;
    private static final int ANALYSIS_INITIAL_CARDS = 4;
    private static final int ANALYSIS_CARD_BATCH = 6;

    /* 体型页 */
    private static LinearLayout weightBox, photoBox;

    /* 设置页：需要就地改副标题的行 */
    private static LinearLayout analysisRow;

    /** Clear page anchors when the Activity dies so static helpers cannot retain old views. */
    static void releaseViews() {
        exList = null;
        exSum = null;
        startMeta = null;
        workoutProgressTrack = null;
        workoutProgressFill = null;
        analysisBox = null;
        weightBox = null;
        photoBox = null;
        analysisRow = null;

    }

    /* ------------------------------------------------------------------ 训练页 */

    /** 训练页：整屏固定版式，不滚动；训练中才切成可滚的动作清单。 */
    static View train(Activity a) {
        LinearLayout box = Ui.col();
        box.setLayoutParams(new LinearLayout.LayoutParams(-1, -1));
        if (Store.l("fitlog-start-at", 0) > 0) return trainLive(a, box);
        return trainReady(a, box);
    }

    private static final String[] QUOTES = {
            "稳定加重 更可靠", "先稳住核心 再输出力量", "动作标准 重于次数",
            "控制离心 掌握重量", "完整幅度 每次都算数", "恢复也是训练的一部分",
            "保持节奏 稳步前进", "专注当下这一组", "留下记录 看见进步",
            "今天完成 明天更强", "先保证质量 再增加重量", "按计划完成 就是进步",
            "最后一组 做完再走", "稳住重量 再来一个", "别让重量 控制动作",
            "顶峰收缩 保持控制", "练到位 不练虚", "今天流汗 明天有型",
            "热身到位 重量才有意义", "先找发力 再追重量", "每一次离心 都要控制",
            "肩胛稳定 力量更稳", "呼吸稳住 核心收紧", "节奏不乱 动作不散",
            "宁可少做 也要做准", "重量递增 动作不变", "训练有痕 进步有据",
            "状态不好 也完成计划", "把弱项 留给最专注的时候", "泵感会退 训练会留下",
            "今天深蹲 明天更稳", "背要拉开 肩要沉下", "胸先挺住 再把重量推起",
            "腿举到底 全程控制", "练背先收肩胛", "推到顶端 仍要保持张力",
            "不抢次数 只做有效重复", "留一分余力 给下一组质量", "该加重量 也要加控制",
            "训练不是赶路 每组都算", "记录重量 也记录状态", "先完成 再完美",
            "专注肌肉 不只专注数字", "休息够了 下一组见", "稳定输出 胜过偶尔爆发",
            "今天的容量 明天的底气", "把动作做满 把借力做少", "最后一组 才见训练态度",
            "重复正确 才能变得更强", "训练结束 恢复开始",
            "CONSISTENCY BUILDS STRENGTH", "STABILITY BEFORE POWER",
            "QUALITY OVER QUANTITY", "OWN THE ECCENTRIC", "MAKE EVERY REP COUNT",
            "RECOVERY BUILDS PERFORMANCE", "BUILD WITH EVERY REP", "ONE SET AT A TIME",
            "TRACK IT  BUILD IT", "SHOW UP  GROW STRONGER", "FORM FIRST  LOAD SECOND",
            "PROGRESS FOLLOWS CONSISTENCY", "LIGHT WEIGHT BABY", "YEAH BUDDY",
            "AIN'T NOTHIN' BUT A PEANUT", "NO PAIN  NO GAIN", "ONE MORE REP",
            "WARM UP THEN LOAD UP", "CONTROL THE WEIGHT", "EARN EVERY REP",
            "STRONG FORM STRONG RESULTS", "BRACE BREATHE DRIVE", "TEMPO BUILDS TENSION",
            "FULL RANGE FULL EFFORT", "TRAIN HARD RECOVER HARDER", "THE LAST REP COUNTS",
            "LEAVE NOTHING UNTRACKED", "BUILD THE BASE", "STAY TIGHT STAY STRONG",
            "PRESS WITH PURPOSE", "PULL WITH CONTROL", "SQUAT DEEP STAND TALL",
            "KEEP THE TENSION", "CHASE PROGRESS NOT EGO", "SMALL PLATES BIG PROGRESS",
            "SHOW UP AND EXECUTE", "TRAIN THE WEAK LINK", "REST THEN ATTACK",
            "STRONGER THAN LAST TIME", "LOAD IS EARNED", "PATIENCE BUILDS POWER",
            "MOVE WELL THEN MOVE MORE", "OWN EVERY INCH", "SET THE STANDARD",
            "DISCIPLINE OVER MOOD", "THE WORK SHOWS", "KEEP ADDING QUALITY",
            "BUILT REP BY REP", "FINISH WHAT YOU STARTED", "GOOD FORM NEVER LIES"
    };

    private static View trainReady(Activity a, LinearLayout box) {
        JSONObject today = Store.sessionToday(false);
        boolean completed = today != null && !today.optString("end").isEmpty();

        LinearLayout.LayoutParams quoteLp = Ui.lp(-1, 0, 1f);
        quoteLp.bottomMargin = Ui.px(Theme.GAP);
        box.addView(quoteCard(), quoteLp);

        Heat heat = heatData();
        LinearLayout.LayoutParams heatLp = new LinearLayout.LayoutParams(-1, Ui.px(250));
        heatLp.bottomMargin = Ui.px(Theme.GAP);
        box.addView(heatCard(heat), heatLp);

        LinearLayout.LayoutParams goLp = Ui.lp(-1, Ui.px(50));
        goLp.bottomMargin = Ui.px(Theme.GAP);
        box.addView(startButton(a, completed), goLp);
        return box;
    }

    /** 文案恢复主题色艺术字体，并根据卡片高度自动填充。 */
    private static View quoteCard() {
        FrameLayout wrap = new FrameLayout(Store.ctx);
        LinearLayout card = Ui.col();
        card.setMinimumHeight(Ui.px(190));
        card.setBackground(Ui.bgLine(Theme.CARD,
                Theme.LIGHT ? Theme.LINE : Theme.LINE2, Theme.R_CARD));

        ImageView dumbbell = new ImageView(Store.ctx);
        dumbbell.setImageResource(R.drawable.dumbbell_line);
        dumbbell.setColorFilter(Theme.ACC, android.graphics.PorterDuff.Mode.SRC_IN);
        dumbbell.setScaleType(ImageView.ScaleType.FIT_CENTER);
        dumbbell.setContentDescription("哑铃线稿");
        dumbbell.setPadding(Ui.px(14), Ui.px(10), Ui.px(14), Ui.px(2));
        card.addView(dumbbell, Ui.lp(-1, 0, 1.08f));

        String value = QUOTES[new java.util.Random().nextInt(QUOTES.length)];
        boolean english = value.matches("[\\x00-\\x7F ']+$");
        CharSequence display = styledQuote(value, english);
        FrameLayout copy = new FrameLayout(Store.ctx);
        TextView text = Ui.tv(display.toString(), english ? 24f : 28f, Theme.ACC, Theme.W_SEMI);
        text.setText(display);
        text.setSingleLine(false);
        text.setMaxLines(3);
        text.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        text.setLineSpacing(0, .96f);
        Typeface family = english ? Typeface.SERIF : Typeface.SANS_SERIF;
        text.setTypeface(Typeface.create(family, Theme.W_SEMI, false));
        text.setLetterSpacing(english ? .012f : .01f);
        FrameLayout.LayoutParams textLp = new FrameLayout.LayoutParams(-1, -1);
        textLp.setMargins(Ui.px(20), Ui.px(2), Ui.px(20), Ui.px(12));
        copy.addView(text, textLp);
        card.addView(copy, Ui.lp(-1, 0, .92f));
        copy.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            float scaled = Store.ctx.getResources().getDisplayMetrics().scaledDensity;
            int availableWidth = Math.max(1, r - l - Ui.px(40));
            int availableHeight = Math.max(1, b - t - Ui.px(14));
            float minSp = english ? 20f : 24f;
            float chosen = Math.min(english ? 42f : 48f,
                    Math.max(minSp, availableHeight / scaled * .46f));
            android.text.TextPaint measure = new android.text.TextPaint(text.getPaint());
            while (chosen > minSp) {
                measure.setTextSize(chosen * scaled);
                android.text.StaticLayout layout = android.text.StaticLayout.Builder
                        .obtain(display, 0, display.length(), measure, availableWidth)
                        .setAlignment(android.text.Layout.Alignment.ALIGN_NORMAL)
                        .setIncludePad(false)
                        .setLineSpacing(0, .96f)
                        .build();
                if (layout.getLineCount() <= 3 && layout.getHeight() <= availableHeight) break;
                chosen -= 1f;
            }
            text.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, chosen);
        });
        wrap.addView(card, new FrameLayout.LayoutParams(-1, -1));
        return wrap;
    }


    /** 短句一行，较长文案分成两到三行，并让相邻行左右错位。 */
    private static CharSequence styledQuote(String value, boolean english) {
        String[] words = value.trim().split("\\s+");
        int lines = english ? (words.length <= 3 ? 1 : words.length <= 7 ? 2 : 3)
                : Math.min(3, Math.max(1, words.length));
        StringBuilder text = new StringBuilder();
        int from = 0;
        for (int line = 0; line < lines; line++) {
            int remainingWords = words.length - from;
            int remainingLines = lines - line;
            int take = (int) Math.ceil(remainingWords / (double) remainingLines);
            if (line > 0) text.append('\n');
            for (int i = 0; i < take && from < words.length; i++, from++) {
                if (i > 0) text.append(' ');
                text.append(words[from]);
            }
        }
        android.text.SpannableString styled = new android.text.SpannableString(text.toString());
        int start = 0;
        int line = 0;
        while (start <= styled.length()) {
            int end = text.indexOf("\n", start);
            if (end < 0) end = styled.length();
            android.text.Layout.Alignment alignment = lines == 1
                    ? android.text.Layout.Alignment.ALIGN_CENTER
                    : line % 3 == 0 ? android.text.Layout.Alignment.ALIGN_NORMAL
                    : line % 3 == 1 ? android.text.Layout.Alignment.ALIGN_OPPOSITE
                    : android.text.Layout.Alignment.ALIGN_CENTER;
            styled.setSpan(new android.text.style.AlignmentSpan.Standard(alignment), start, end,
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (end >= styled.length()) break;
            start = end + 1;
            line++;
        }
        return styled;
    }

    /** 最近一次有效训练，作为首页的功能信息而不是第二张记录详情。 */
    private static View recentTrainingCard() {
        LinearLayout card = Ui.col();
        card.setMinimumHeight(Ui.px(112));
        card.setBackground(Ui.bgLine(Theme.CARD,
                Theme.LIGHT ? Theme.LINE : Theme.LINE2, Theme.R_CARD));
        Ui.pad(card, Theme.PAD_H, 12, Theme.PAD_H, 12);

        JSONObject latest = null;
        String latestKey = "";
        for (int i = 0; i < Store.sessions().length(); i++) {
            JSONObject session = Store.sessions().optJSONObject(i);
            if (session == null || Store.setsOf(session) <= 0) continue;
            String key = session.optString("date") + " "
                    + session.optString("end", session.optString("start"));
            if (latest == null || key.compareTo(latestKey) > 0) {
                latest = session;
                latestKey = key;
            }
        }

        LinearLayout head = Ui.row();
        head.addView(Ui.eyebrow("最近训练"));
        head.addView(new Space(Store.ctx), Ui.lp(0, 1, 1));
        head.addView(Ui.tv(latest == null ? "" : Store.dateCN(latest.optString("date")),
                Theme.S_NOTE, Theme.TX3, Theme.W_REG));
        card.addView(head);

        if (latest == null) {
            TextView empty = Ui.center("完成一次训练后 这里会显示最近记录",
                    Theme.S_BODY, Theme.TX2, Theme.W_MED);
            card.addView(empty, Ui.lp(-1, 0, 1));
            return card;
        }

        JSONArray exercises = latest.optJSONArray("exercises");
        LinkedHashSet<String> categories = new LinkedHashSet<>();
        List<String> names = new ArrayList<>();
        if (exercises != null) for (int i = 0; i < exercises.length(); i++) {
            JSONObject exercise = exercises.optJSONObject(i);
            if (exercise == null || exercise.optString("name").isEmpty()) continue;
            String name = exercise.optString("name");
            names.add(name);
            categories.add(Store.catOf(name));
        }

        LinearLayout description = Ui.col();
        description.setGravity(Gravity.CENTER_VERTICAL);
        String category = recentCategoryTitle(categories);
        description.addView(Ui.tv(category, Theme.S_HEAD, Theme.TX, Theme.W_SEMI));
        TextView actions = Ui.tv(recentActionNames(names), Theme.S_NOTE, Theme.TX2, Theme.W_REG);
        actions.setSingleLine(true);
        actions.setEllipsize(TextUtils.TruncateAt.END);
        actions.setPadding(0, Ui.px(4), 0, Ui.px(4));
        description.addView(actions);
        card.addView(description, Ui.lp(-1, 0, 1));

        LinearLayout metrics = Ui.row();
        metrics.setGravity(Gravity.CENTER);
        metrics.addView(recentMetric(Store.durText(Store.sessMin(latest)), "时长"), Ui.lp(0, -2, 1));
        metrics.addView(recentMetricDivider());
        metrics.addView(recentMetric(Store.setsOf(latest) + "组", "组数"), Ui.lp(0, -2, 1));
        metrics.addView(recentMetricDivider());
        metrics.addView(recentMetric(Store.volOf(latest) > 0 ? Store.tVol(latest) : "—", "容量"),
                Ui.lp(0, -2, 1));
        card.addView(metrics);
        return card;
    }

    private static String recentCategoryTitle(Set<String> categories) {
        if (categories == null || categories.isEmpty()) return "训练记录";
        if (categories.size() == 1) {
            String category = categories.iterator().next();
            if ("胸".equals(category) || "肩".equals(category) || "背".equals(category)
                    || "腿".equals(category) || "腹".equals(category)) return category + "部训练";
            return category + "训练";
        }
        StringBuilder text = new StringBuilder();
        int count = 0;
        for (String category : categories) {
            if (count++ >= 3) break;
            if (text.length() > 0) text.append(" · ");
            text.append(category);
        }
        return text.append("训练").toString();
    }

    private static String recentActionNames(List<String> names) {
        if (names == null || names.isEmpty()) return "没有动作明细";
        StringBuilder text = new StringBuilder();
        int shown = Math.min(3, names.size());
        for (int i = 0; i < shown; i++) {
            if (i > 0) text.append(" · ");
            text.append(names.get(i));
        }
        if (names.size() > shown) text.append(" 等").append(names.size()).append("个动作");
        return text.toString();
    }

    private static View recentMetric(String value, String label) {
        LinearLayout cell = Ui.col();
        cell.setGravity(Gravity.CENTER);
        cell.addView(Ui.center(value, Theme.S_BODY, Theme.TX, Theme.W_SEMI), Ui.lp(-1, -2));
        cell.addView(Ui.center(label, 10.5f, Theme.TX3, Theme.W_REG), Ui.lp(-1, -2));
        return cell;
    }

    private static View recentMetricDivider() {
        View divider = new View(Store.ctx);
        divider.setBackgroundColor(Theme.LINE2);
        divider.setLayoutParams(Ui.lp(1, Ui.px(28)));
        return divider;
    }

    private static LinearLayout.LayoutParams spaced(int topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = Ui.px(topDp);
        return p;
    }

    /** 训练首页的主行动区。 */
    private static View startButton(Activity a, boolean completed) {
        TextView button = Ui.button("开始", "acc", v -> {
            App.vibe(3);
            timerStart(a);
        });
        return button;
    }

    private static String startMetaText(int weekSessions) {
        JSONObject s = Store.sessionToday(false);
        if (s != null && !s.optString("end").isEmpty()) {
            StringBuilder b = new StringBuilder("今天 " + Store.setsOf(s) + " 组");
            if (Store.volOf(s) > 0) b.append(" · ").append(Store.tVol(s));
            int kcal = Store.sessionCalories(s);
            if (kcal > 0) b.append(" · 约 ").append(kcal).append(" kcal");
            if (!s.optString("state").isEmpty()) b.append(" · ").append(s.optString("state"));
            return b.toString();
        }
        return weekSessions > 0 ? "本周已练 " + weekSessions + " 次" : "本周还没有记录";
    }

    private static int weekSessions() {
        int n = 0;
        String monday = Store.addDays(Store.today(), -todayWeekIndex());
        for (int i = 0; i < Store.sessions().length(); i++) {
            JSONObject s = Store.sessions().optJSONObject(i);
            if (s == null) continue;
            String d = s.optString("date");
            if (d.compareTo(monday) >= 0 && d.compareTo(Store.today()) <= 0 && Store.setsOf(s) > 0) n++;
        }
        return n;
    }

    private static int setsOn(String date) {
        int total = 0;
        for (int i = 0; i < Store.sessions().length(); i++) {
            JSONObject s = Store.sessions().optJSONObject(i);
            if (s != null && date.equals(s.optString("date"))) total += Store.setsOf(s);
        }
        return total;
    }

    private static int streakDays() {
        int n = 0;
        String d = Store.today();
        if (setsOn(d) == 0) d = Store.addDays(d, -1);
        while (setsOn(d) > 0 && n < 400) { n++; d = Store.addDays(d, -1); }
        return n;
    }

    /** 8 周 × 7 天，行=周、列=周一到周日；颜色按当天总容量分级。 */
    private static final class Heat { int[] levels = new int[56]; }

    private static Heat heatData() {
        Heat h = new Heat();
        String monday = Store.addDays(Store.today(), -todayWeekIndex());
        String start = Store.addDays(monday, -49);

        Map<String, Double> per = new HashMap<>();
        for (int i = 0; i < Store.sessions().length(); i++) {
            JSONObject s = Store.sessions().optJSONObject(i);
            if (s == null) continue;
            double v = Store.volOf(s);
            if (v <= 0) continue;
            String d = s.optString("date");
            Double old = per.get(d);
            per.put(d, (old == null ? 0 : old) + v);
        }

        java.util.Calendar cur = java.util.Calendar.getInstance();
        cur.setTime(Store.parseDate(start));
        double[] raw = new double[56];
        double max = 1;
        for (int i = 0; i < 56; i++) {
            String d = String.format(Locale.US, "%04d-%02d-%02d",
                    cur.get(java.util.Calendar.YEAR), cur.get(java.util.Calendar.MONTH) + 1,
                    cur.get(java.util.Calendar.DAY_OF_MONTH));
            if (d.compareTo(Store.today()) > 0) {
                h.levels[i] = -1;
            } else {
                Double v = per.get(d);
                raw[i] = v == null ? 0 : v;
                max = Math.max(max, raw[i]);
            }
            cur.add(java.util.Calendar.DAY_OF_MONTH, 1);
        }
        for (int i = 0; i < 56; i++) {
            if (h.levels[i] < 0) continue;
            h.levels[i] = raw[i] == 0 ? 0 : Math.max(1, Math.min(4, (int) Math.ceil(raw[i] * 4.0 / max)));
        }
        return h;
    }

    private static View heatCard(Heat heat) {
        LinearLayout card = Ui.col();
        card.setBackground(Ui.bgLine(Theme.CARD, Theme.LIGHT ? Theme.LINE : Theme.LINE2, Theme.R_CARD));
        Ui.shadow(card);
        Ui.pad(card, 10, 10, 10, 10);

        FrameLayout hm = new FrameLayout(Store.ctx);
        LinearLayout.LayoutParams hmp = new LinearLayout.LayoutParams(-1, -1);
        hm.addView(new Charts.HeatView(heat.levels, 7, 230, false), new FrameLayout.LayoutParams(-1, -1));
        card.addView(hm, hmp);

        return card;
    }

    /** 本周：统计放到标题右侧，剩余高度全部留给七根柱子。 */
    private static View weekCard(Heat heat) {
        LinearLayout card = Ui.col();
        card.setBackground(Ui.bgLine(Theme.CARD, Theme.LIGHT ? Theme.LINE : Theme.LINE2, Theme.R_CARD));
        Ui.shadow(card);
        Ui.pad(card, Theme.PAD_H, 14, Theme.PAD_H, 14);

        int[] daily = weekDailySets();
        int sessions = 0, sets = 0;
        double vol = 0;
        int idx = todayWeekIndex();
        String monday = Store.addDays(Store.today(), -idx);
        for (int i = 0; i < 7; i++) sets += daily[i];
        for (int i = 0; i < Store.sessions().length(); i++) {
            JSONObject s = Store.sessions().optJSONObject(i);
            if (s == null) continue;
            String d = s.optString("date");
            if (d.compareTo(monday) >= 0 && d.compareTo(Store.today()) <= 0 && Store.setsOf(s) > 0) {
                sessions++;
                vol += Store.volOf(s);
            }
        }

        LinearLayout head = Ui.row();
        head.addView(Ui.eyebrow("本周"));
        head.addView(new Space(Store.ctx), Ui.lp(0, 1, 1));
        head.addView(Ui.tv(sessions + " 次 · " + sets + " 组 · " + Store.tText(vol),
                Theme.S_NOTE, Theme.TX3));
        card.addView(head);

        LinearLayout strip = Ui.row();
        strip.setGravity(Gravity.BOTTOM);
        LinearLayout.LayoutParams stp = new LinearLayout.LayoutParams(-1, 0, 1f);
        stp.topMargin = Ui.px(8);
        card.addView(strip, stp);

        int max = 1;
        for (int i = 0; i < 7; i++) max = Math.max(max, daily[i]);
        for (int i = 0; i < 7; i++) {
            final boolean today = i == idx;
            final int daySets = daily[i];
            LinearLayout col = Ui.col();
            col.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            col.setLayoutParams(Ui.lp(0, -1, 1));

            FrameLayout track = new FrameLayout(Store.ctx);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(Ui.px(12), 0, 1f);
            track.setLayoutParams(tp);
            View bar = new View(Store.ctx);
            /* 0 组固定为基线；只要训练过，柱高至少占 28%，避免和无训练混在一起。 */
            float ratio = daySets == 0 ? 0f : Math.max(0.28f, daySets / (float) max);
            FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(Ui.px(12), 0, Gravity.BOTTOM);
            bar.setLayoutParams(bp);
            int barColor;
            if (today && daySets > 0) {
                barColor = Theme.ACC;
            } else {
                barColor = daySets == 0 ? Theme.withAlpha(Theme.LINE2, 96)
                        : Theme.withAlpha(Theme.ACC, Theme.LIGHT ? 104 : 126);
            }
            bar.setBackground(Ui.bg(barColor, 6));
            track.addView(bar);
            track.addOnLayoutChangeListener((v, l, t, r2, b2, ol, ot, or, ob) -> {
                int h = daySets == 0 ? Ui.px(3)
                        : Math.max(Ui.px(18), Math.round((b2 - t) * ratio));
                ViewGroup.LayoutParams lp2 = bar.getLayoutParams();
                if (lp2.height != h) { lp2.height = h; bar.setLayoutParams(lp2); }
            });
            col.addView(track);

            strip.addView(col);
        }
        LinearLayout.LayoutParams weekdaysLp = Ui.lp(-1, Ui.px(16));
        weekdaysLp.topMargin = Ui.px(3);
        card.addView(weekdayRow(), weekdaysLp);
        return card;
    }

    private static View weekdayRow() {
        LinearLayout row = Ui.row();
        String[] labels = {"一", "二", "三", "四", "五", "六", "日"};
        int today = todayWeekIndex();
        for (int i = 0; i < labels.length; i++) {
            TextView day = Ui.center(labels[i], 10.5f,
                    i == today ? Theme.ACC2 : Theme.TX3,
                    i == today ? Theme.W_SEMI : Theme.W_REG);
            day.setIncludeFontPadding(false);
            row.addView(day, Ui.lp(0, -1, 1));
        }
        return row;
    }

    /** 本周一到周日的完成组数。 */
    private static int[] weekDailySets() {
        int[] out = new int[7];
        int idx = todayWeekIndex();
        String monday = Store.addDays(Store.today(), -idx);
        for (int i = 0; i < 7; i++) {
            out[i] = setsOn(Store.addDays(monday, i));
        }
        return out;
    }

    private static int todayWeekIndex() {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTime(Store.parseDate(Store.today()));
        int dow = c.get(java.util.Calendar.DAY_OF_WEEK) - java.util.Calendar.MONDAY;
        return dow < 0 ? 6 : dow;
    }

    /* -------------------------------------------------------------- 训练中 */

    private static View trainLive(Activity a, LinearLayout box) {
        LinearLayout overview = Ui.cardPad();
        overview.setPadding(Ui.px(16), Ui.px(12), Ui.px(14), Ui.px(12));
        LinearLayout overviewTop = Ui.row();
        overviewTop.addView(Ui.tv("本场训练", Theme.S_HEAD, Theme.TX, Theme.W_SEMI), Ui.lp(0, -2, 1));
        TextView live = Ui.center("进行中", Theme.S_NOTE, Theme.ACC2, Theme.W_MED);
        live.setPadding(Ui.px(11), Ui.px(5), Ui.px(11), Ui.px(5));
        live.setBackground(Ui.bg(Theme.ACC_BG, 12));
        overviewTop.addView(live);
        overview.addView(overviewTop);
        exSum = Ui.tv("", Theme.S_NOTE, Theme.TX2, Theme.W_MED);
        exSum.setPadding(0, Ui.px(5), 0, 0);
        overview.addView(exSum);
        workoutProgressTrack = new FrameLayout(Store.ctx);
        workoutProgressTrack.setBackground(Ui.bg(Theme.CARD2, 5));
        workoutProgressFill = new View(Store.ctx);
        workoutProgressFill.setBackground(Ui.bg(Theme.ACC, 5));
        workoutProgressFill.setPivotX(0);
        workoutProgressFill.setScaleX(0f);
        workoutProgressTrack.addView(workoutProgressFill,
                new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams progressLp = Ui.lp(-1, Ui.px(7));
        progressLp.topMargin = Ui.px(9);
        overview.addView(workoutProgressTrack, progressLp);
        box.addView(overview);

        exList = Ui.col();
        box.addView(exList);
        renderExList(a);

        LinearLayout add = Ui.addRow("添加动作", v -> Sheets.openPicker(a));
        LinearLayout.LayoutParams ap = Ui.lp(-1, Ui.px(50));
        box.addView(add, ap);

        ScrollView sv = Ui.pageScroll();
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setPadding(0, Ui.px(2), 0, Ui.px(18));
        sv.addView(box, new ScrollView.LayoutParams(-1, -2));
        return sv;
    }

    private static void renderExList(Activity a) {
        if (exList == null) return;
        activeExerciseHolders.clear();
        exList.removeAllViews();
        JSONObject s = Store.sessionToday(false);
        JSONArray done = s == null ? new JSONArray() : s.optJSONArray("exercises");
        JSONArray list = Store.batchOf(s);
        if (normalizeSupersetRounds(done) | normalizeSupersetRounds(list)) Store.saveSoon();
        paintLiveSummary(s, done, list);
        if (list.length() == 0 && (done == null || done.length() == 0)) {
            LinearLayout empty = Ui.col();
            empty.setBackground(Ui.bgLine(Theme.CARD, Theme.LINE, 20));
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(Ui.px(20), Ui.px(26), Ui.px(20), Ui.px(26));
            empty.addView(Ui.center("还没有动作", 14, Theme.TX, true));
            TextView hint = Ui.center("点下面的「添加动作」，再记录每组重量", 12, Theme.TX3);
            hint.setPadding(0, Ui.px(6), 0, 0);
            empty.addView(hint);
            LinearLayout.LayoutParams emptyLp = Ui.lp(-1, -2);
            emptyLp.bottomMargin = Ui.px(Theme.GAP);
            exList.addView(empty, emptyLp);
        }
        /* 已完成内容放在上方，并像记录页一样直接展示每一组。 */
        if (done != null && done.length() > 0) addDoneSection(a, done);
        if (list.length() > 0) {
            LinearLayout pendingHead = workoutSectionHead("待完成", list.length(), false);
            LinearLayout.LayoutParams pendingLp = Ui.lp(-1, -2);
            pendingLp.bottomMargin = Ui.px(8);
            exList.addView(pendingHead, pendingLp);
        }
        for (int i = 0; i < list.length(); i++) {
            JSONObject ex = list.optJSONObject(i);
            if (ex != null) exList.addView(exBlock(a, ex, i));
        }
    }

    /** Repair legacy rounds without changing set membership or workout totals. */
    private static boolean normalizeSupersetRounds(JSONArray exercises) {
        boolean changed = false;
        for (int i = 0; exercises != null && i < exercises.length(); i++) {
            JSONObject exercise = exercises.optJSONObject(i);
            JSONArray sets = exercise == null ? null : exercise.optJSONArray("sets");
            Map<String, Integer> nextRound = new HashMap<>();
            for (int j = 0; sets != null && j < sets.length(); j++) {
                JSONObject set = sets.optJSONObject(j);
                if (set == null || !"superset".equals(set.optString("group_type"))) continue;
                String groupId = set.optString("group_id").trim();
                if (groupId.isEmpty()) continue;
                int round = nextRound.containsKey(groupId) ? nextRound.get(groupId) + 1 : 1;
                nextRound.put(groupId, round);
                if (set.optInt("group_round", 0) != round) {
                    try { set.put("group_round", round); changed = true; }
                    catch (Exception ignored) {}
                }
            }
        }
        return changed;
    }

    private static void paintLiveSummary(JSONObject session, JSONArray done, JSONArray pending) {
        if (exSum == null || session == null) return;
        int finished = Store.setsDone(session);
        int total = Store.setsOf(session) + Store.setsCount(pending);
        int warmupDone = Store.warmupSetsDone(session);
        int warmupTotal = Store.warmupSetsOf(session) + Store.warmupSetsCount(pending);
        int exercises = (pending == null ? 0 : pending.length()) + (done == null ? 0 : done.length());
        if (total > 0) {
            String warmup = warmupTotal > 0 ? " · 热身 " + warmupDone + "/" + warmupTotal : "";
            exSum.setText(finished + " / " + total + " 正式组" + warmup + " · " + exercises + " 个动作");
        } else if (warmupTotal > 0) {
            exSum.setText("热身 " + warmupDone + " / " + warmupTotal + " 组 · " + exercises + " 个动作");
        } else exSum.setText("添加动作后即可开始记录");
        Ui.fitSingleLine(exSum, 9, Theme.S_NOTE);
        updateWorkoutProgress(finished, total);
    }

    private static void refreshLiveSummary() {
        JSONObject session = Store.sessionToday(false);
        if (session == null) return;
        paintLiveSummary(session, session.optJSONArray("exercises"), Store.batchOf(session));
    }

    private static void updateWorkoutProgress(int finished, int total) {
        if (workoutProgressFill == null) return;
        float ratio = total <= 0 ? 0f : Math.max(0f, Math.min(1f, finished / (float) total));
        workoutProgressFill.animate().cancel();
        workoutProgressFill.animate().scaleX(ratio).setDuration(180).start();
    }

    private static LinearLayout workoutSectionHead(String label, int count, boolean completed) {
        LinearLayout head = Ui.row();
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.tv(label, Theme.S_BODY, completed ? Theme.ACC2 : Theme.TX, Theme.W_SEMI);
        head.addView(title);
        TextView amount = Ui.center(count + " 个动作", Theme.S_NOTE, Theme.TX3, Theme.W_MED);
        amount.setPadding(Ui.px(9), Ui.px(3), Ui.px(9), Ui.px(3));
        amount.setBackground(Ui.bg(Theme.CARD2, 10));
        LinearLayout.LayoutParams amountLp = Ui.lp(-2, -2);
        amountLp.leftMargin = Ui.px(8);
        head.addView(amount, amountLp);
        return head;
    }

    /** 已完成动作直接显示每组内容，不再折叠。 */
    private static void addDoneSection(final Activity a, final JSONArray done) {
        LinearLayout box = Ui.col();
        LinearLayout.LayoutParams bp = Ui.lp(-1, -2);
        bp.bottomMargin = Ui.px(Theme.GAP);
        box.setLayoutParams(bp);

        LinearLayout head = workoutSectionHead("已完成", done.length(), true);
        box.addView(head);

        for (int i = 0; i < done.length(); i++) {
            final JSONObject ex = done.optJSONObject(i);
            if (ex == null) continue;
            final int doneIndex = i;
            final String name = ex.optString("name");
            final boolean cardio = Store.isCardio(name);
            JSONArray sets = ex.optJSONArray("sets");
            double vol = 0;
            if (sets != null) for (int j = 0; j < sets.length(); j++) vol += Store.setVol(name, sets.optJSONObject(j));

            LinearLayout completedCard = Ui.col();
            completedCard.setBackground(Ui.bgLine(Color.TRANSPARENT, Theme.LINE2, Theme.R_CARD));
            LinearLayout.LayoutParams completedLp = Ui.lp(-1, -2);
            completedLp.topMargin = Ui.px(8);

            LinearLayout row = Ui.row();
            row.setMinimumHeight(Ui.px(48));
            row.setPadding(Ui.px(16), Ui.px(8), Ui.px(12), Ui.px(8));
            LinearLayout info = Ui.col();
            info.setLayoutParams(Ui.lp(0, -2, 1));
            LinearLayout titleLine = Ui.row();
            TextView nm = actionNameTag(name, Theme.S_BODY, 150);
            titleLine.addView(nm, Ui.lp(-2, -2));
            if (!cardio) {
                String statText = Store.setCountText(sets)
                        + (vol > 0 ? " · " + Store.tText(vol) : "");
                TextView stats = Ui.tv(statText, Theme.S_NOTE, Theme.TX3, Theme.W_REG);
                Ui.fitSingleLine(stats, 8, Theme.S_NOTE);
                LinearLayout.LayoutParams statsLp = Ui.lp(0, -2, 1);
                statsLp.leftMargin = Ui.px(8);
                titleLine.addView(stats, statsLp);
            }
            info.addView(titleLine);
            row.addView(info);
            row.addView(Ui.more(v -> completedExerciseMenu(a, ex, doneIndex)));
            completedCard.addView(row);

            if (sets != null && sets.length() > 0) {
                completedCard.addView(completedSetsView(name, sets, cardio));
            }
            box.addView(completedCard, completedLp);
        }
        exList.addView(box);
    }

    private static View completedSetsView(String name, JSONArray sets, boolean cardio) {
        if (cardio) {
            TextView detail = Ui.center(cardioDetailFromSets(name, sets), Theme.S_NOTE, Theme.TX2, Theme.W_MED);
            detail.setBackground(Ui.bgLine(Color.TRANSPARENT, Theme.LINE2, 9));
            detail.setPadding(Ui.px(8), Ui.px(7), Ui.px(8), Ui.px(7));
            return Ui.margins(detail, 12, 2, 12, 10);
        }
        LinearLayout grid = Ui.col();
        LinearLayout gridRow = null;
        final int columns = 4;
        boolean twoLineSets = false;
        for (int i = 0; i < sets.length(); i++) {
            JSONObject candidate = sets.optJSONObject(i);
            if (!completedSetDescriptor(name, candidate).isEmpty()) { twoLineSets = true; break; }
        }
        int setHeight = Ui.px(twoLineSets ? 40 : 30);
        for (int i = 0; i < sets.length(); i++) {
            JSONObject set = sets.optJSONObject(i);
            if (set == null) continue;
            if (i % columns == 0) {
                gridRow = Ui.row();
                LinearLayout.LayoutParams rowLp = Ui.lp(-1, setHeight);
                if (i > 0) rowLp.topMargin = Ui.px(3);
                grid.addView(gridRow, rowLp);
            }
            TextView cell = Ui.center(completedSetText(name, set), Theme.S_NOTE, Theme.TX, Theme.W_MED);
            cell.setIncludeFontPadding(false);
            boolean twoLine = !completedSetDescriptor(name, set).isEmpty();
            cell.setSingleLine(!twoLine);
            cell.setMaxLines(twoLine ? 2 : 1);
            if (twoLine) cell.setLineSpacing(0, .9f);
            cell.setEllipsize(null);
            cell.setAutoSizeTextTypeUniformWithConfiguration(7, 12, 1,
                    android.util.TypedValue.COMPLEX_UNIT_SP);
            cell.setBackground(Ui.bgLine(Color.TRANSPARENT, Theme.LINE2, 9));
            cell.setPadding(Ui.px(2), 0, Ui.px(2), 0);
            LinearLayout.LayoutParams cellLp = Ui.lp(0, setHeight, 1);
            if (i % columns != 0) cellLp.leftMargin = Ui.px(3);
            gridRow.addView(cell, cellLp);
        }
        int remainder = sets.length() % columns;
        if (remainder != 0 && gridRow != null) {
            for (int i = remainder; i < columns; i++) {
                LinearLayout.LayoutParams spacerLp = Ui.lp(0, setHeight, 1);
                if (i != 0) spacerLp.leftMargin = Ui.px(3);
                gridRow.addView(new View(Store.ctx), spacerLp);
            }
        }
        return Ui.margins(grid, 12, 2, 12, 10);
    }

    private static String completedSetText(String name, JSONObject set) {
        String descriptor = completedSetDescriptor(name, set);
        String prefix = descriptor.isEmpty() ? "" : descriptor + "\n";
        String weight = trimNum(set.optDouble("weight", 0));
        String reps = trimNum(set.optDouble("reps", 0));
        if (Store.isAssisted(name) || Store.isWeightedBodyweight(name))
            return prefix + weight + "kg×" + reps;
        if (Store.isBW(name)) return prefix + reps + "次";
        return prefix + weight + "kg×" + reps;
    }

    private static String completedSetDescriptor(String name, JSONObject set) {
        String classification = Store.setClassificationLabel(set);
        String load = Store.isAssisted(name) ? "助力"
                : Store.isWeightedBodyweight(name) ? "负重"
                : Store.isBW(name) ? "自重" : "";
        if (classification.isEmpty()) return load;
        return load.isEmpty() ? classification : classification + " · " + load;
    }

    /** 已完成动作仍可退回编辑或从本场删除。 */
    private static void completedExerciseMenu(Activity a, JSONObject ex, int index) {
        LinearLayout body = Ui.col();
        body.addView(menuRow("edit", "退回并继续修改", true, v -> {
            App.closeSheet();
            JSONObject session = Store.sessionToday(true);
            JSONArray saved = session.optJSONArray("exercises");
            if (saved == null || index < 0 || index >= saved.length()) return;
            JSONObject moved = saved.optJSONObject(index);
            saved.remove(index);
            if (moved != null) Store.batchOf(session).put(moved);
            Store.save();
            renderExList(a);
        }));
        body.addView(menuRow("trash", "从本场训练删除", true, v -> {
            App.closeSheet();
            App.H.postDelayed(() -> App.confirm("删除已完成动作", "删除「" + ex.optString("name")
                    + "」及本场记录的组数？", () -> {
                JSONObject session = Store.sessionToday(true);
                JSONArray saved = session.optJSONArray("exercises");
                if (saved != null && index >= 0 && index < saved.length()) saved.remove(index);
                Store.save();
                renderExList(a);
            }), 160);
        }));
        App.openSheet(ex.optString("name"), body);
    }

    static void refreshExerciseList(Activity a) {
        if (exList != null) renderExList(a);
    }

    /** 一个动作卡片持有的东西：组数组、组容器、行视图，避免每次重绘整页。 */
    private static final class ExHolder {
        Activity a;
        JSONObject ex;
        JSONArray sets;
        LinearLayout rowsBox;
        TextView cardioSummary;
        final List<View> rows = new ArrayList<>();
        final Map<String, LinearLayout> dropGroupViews = new LinkedHashMap<>();
        final Map<Integer, LinearLayout> supersetGroupViews = new LinkedHashMap<>();
        final Set<Integer> dropRows = new LinkedHashSet<>();
        final Set<Integer> supersetRows = new LinkedHashSet<>();
        boolean cardio;
        int index;
    }

    private static TextView actionNameTag(String text, float size, int maxWidthDp) {
        return Ui.actionNameBadge(text);
    }

    private static View exBlock(Activity a, JSONObject ex, final int idx) {
        if (Store.isCardio(ex.optString("name"))) return cardioBlock(a, ex, idx);
        LinearLayout card = Ui.cardPad();
        card.setTag(ex);
        card.setPadding(Ui.px(16), Ui.px(13), Ui.px(12), Ui.px(10));

        final ExHolder h = new ExHolder();
        h.a = a; h.ex = ex; h.index = idx;
        h.cardio = Store.isCardio(ex.optString("name"));
        activeExerciseHolders.add(h);
        JSONArray s0 = ex.optJSONArray("sets");
        if (s0 == null) { s0 = new JSONArray(); try { ex.put("sets", s0); } catch (Exception ignored) {} }
        h.sets = s0;

        String exerciseName = ex.optString("name");
        LinearLayout hd = Ui.row();
        LinearLayout titleGroup = Ui.row();
        titleGroup.setLayoutParams(Ui.lp(0, -2, 1));
        TextView exerciseTitle = actionNameTag(exerciseName, 15.5f, 150);
        titleGroup.addView(exerciseTitle, Ui.lp(-2, -2));
        hd.addView(titleGroup);
        hd.addView(Ui.more(v -> exerciseMenu(a, ex, idx)));
        card.addView(hd);

        h.rowsBox = Ui.col();
        LinearLayout.LayoutParams rowsLp = Ui.lp(-1, -2);
        rowsLp.topMargin = Ui.px(8);
        h.rowsBox.setLayoutParams(rowsLp);
        card.addView(h.rowsBox);
        renderSetRows(h);

        if (h.cardio) {
            h.cardioSummary = Ui.tv("", Theme.S_NOTE, Theme.TX2, Theme.W_MED);
            h.cardioSummary.setGravity(Gravity.CENTER);
            h.cardioSummary.setPadding(Ui.px(8), Ui.px(8), Ui.px(8), Ui.px(8));
            h.cardioSummary.setBackground(Ui.bgLine(Color.TRANSPARENT, Theme.LINE2, 10));
            LinearLayout.LayoutParams summaryLp = Ui.lp(-1, -2);
            summaryLp.topMargin = Ui.px(6);
            card.addView(h.cardioSummary, summaryLp);
            paintCardioSummary(h);
        }

        LinearLayout foot = Ui.row();
        foot.setPadding(0, Ui.px(8), 0, 0);
        TextView add = Ui.center(h.cardio ? "添加一段" : "添加一组", 13, Theme.ACC2, Theme.W_MED);
        add.setBackground(Ui.ripple(Ui.bgLine(Theme.ACC_BG, Theme.ACC_LINE, Theme.R_BTN)));
        add.setOnClickListener(v -> {
            JSONObject last = h.sets.length() > 0 ? h.sets.optJSONObject(h.sets.length() - 1) : null;
            JSONObject n = new JSONObject();
            try {
                n.put("weight", last != null ? last.optDouble("weight", 0) : 0);
                n.put("reps", last != null ? last.optDouble("reps", 0) : 0);
                Store.prepareSet(n, h.sets.length());
            } catch (Exception ignored) {}
            h.sets.put(n); Store.save(); App.vibe(5);
            rebuildRows(h);
        });
        foot.addView(add, Ui.lp(0, Ui.px(44), 1));
        TextView complete = Ui.center(h.cardio ? "完成有氧" : "完成动作", 13, Theme.ACC2, Theme.W_MED);
        complete.setBackground(Ui.ripple(Ui.bgLine(Theme.ACC_BG, Theme.ACC_LINE, Theme.R_BTN)));
        complete.setOnClickListener(v -> finishExercise(a, ex, idx));
        LinearLayout.LayoutParams completeLp = Ui.lp(0, Ui.px(44), 1);
        completeLp.leftMargin = Ui.px(8);
        foot.addView(complete, completeLp);
        card.addView(foot);
        return card;
    }

    /** 有氧是一次连续记录，不使用力量训练的组表格。 */
    private static View cardioBlock(Activity a, JSONObject ex, final int idx) {
        final ExHolder h = new ExHolder();
        h.a = a; h.ex = ex; h.index = idx; h.cardio = true;
        h.sets = singleCardioSet(ex);

        LinearLayout card = Ui.cardPad();
        card.setTag(ex);
        card.setPadding(Ui.px(16), Ui.px(13), Ui.px(12), Ui.px(12));

        String exerciseName = ex.optString("name");
        LinearLayout hd = Ui.row();
        LinearLayout titleGroup = Ui.row();
        titleGroup.setLayoutParams(Ui.lp(0, -2, 1));
        TextView exerciseTitle = actionNameTag(exerciseName, 15.5f, 150);
        titleGroup.addView(exerciseTitle, Ui.lp(-2, -2));
        hd.addView(titleGroup);
        hd.addView(Ui.more(v -> exerciseMenu(a, ex, idx)));
        card.addView(hd);

        String name = ex.optString("name");
        List<String[]> specs = new ArrayList<>();
        if (Store.isInclineCardio(name)) specs.add(new String[]{"坡度", "incline", "%", "0.5"});
        if (Store.hasSpeedCardio(name)) specs.add(new String[]{"速度", "speed", "km/h", "0.5"});
        specs.add(new String[]{Store.isJumpCardio(name) ? "次数" : "距离", "weight",
                Store.cardioPrimaryUnit(name), String.valueOf(Store.cardioPrimaryStep(name))});
        specs.add(new String[]{"时间", "reps", "分钟", "1"});

        LinearLayout fields = Ui.col();
        LinearLayout.LayoutParams fieldsLp = Ui.lp(-1, -2);
        fieldsLp.topMargin = Ui.px(12);
        fields.setLayoutParams(fieldsLp);
        for (int i = 0; i < specs.size(); i += 2) {
            LinearLayout row = Ui.row();
            row.addView(cardioField(h, specs.get(i)), Ui.lp(0, -2, 1));
            if (i + 1 < specs.size()) {
                LinearLayout.LayoutParams nextLp = Ui.lp(0, -2, 1);
                nextLp.leftMargin = Ui.px(8);
                row.addView(cardioField(h, specs.get(i + 1)), nextLp);
            } else row.addView(new Space(Store.ctx), Ui.lp(0, 1, 1));
            if (i > 0) {
                LinearLayout.LayoutParams rowLp = Ui.lp(-1, -2);
                rowLp.topMargin = Ui.px(8);
                fields.addView(row, rowLp);
            } else fields.addView(row);
        }
        card.addView(fields);

        h.cardioSummary = Ui.tv("", Theme.S_NOTE, Theme.TX2, Theme.W_MED);
        h.cardioSummary.setGravity(Gravity.CENTER);
        h.cardioSummary.setPadding(Ui.px(8), Ui.px(9), Ui.px(8), Ui.px(9));
        h.cardioSummary.setBackground(Ui.bgLine(Color.TRANSPARENT, Theme.LINE2, 10));
        LinearLayout.LayoutParams summaryLp = Ui.lp(-1, -2);
        summaryLp.topMargin = Ui.px(10);
        card.addView(h.cardioSummary, summaryLp);
        paintCardioSummary(h);

        TextView complete = Ui.center("完成有氧", 13, Theme.ACC2, Theme.W_MED);
        complete.setBackground(Ui.ripple(Ui.bgLine(Theme.ACC_BG, Theme.ACC_LINE, Theme.R_BTN)));
        complete.setOnClickListener(v -> finishExercise(a, ex, idx));
        LinearLayout.LayoutParams completeLp = Ui.lp(-1, Ui.px(44));
        completeLp.topMargin = Ui.px(8);
        card.addView(complete, completeLp);
        return card;
    }

    /** 把旧版多段有氧合并成一条，保留总距离、总时间及已有扩展字段。 */
    private static JSONArray singleCardioSet(JSONObject ex) {
        JSONArray old = ex.optJSONArray("sets");
        if (old != null && old.length() == 1 && old.optJSONObject(0) != null) return old;
        JSONObject one = new JSONObject();
        double primary = 0, minutes = 0, incline = 0, speed = 0;
        if (old != null) for (int i = 0; i < old.length(); i++) {
            JSONObject x = old.optJSONObject(i);
            if (x == null) continue;
            primary += x.optDouble("weight", 0);
            minutes += x.optDouble("reps", 0);
            if (incline <= 0) incline = x.optDouble("incline", 0);
            if (speed <= 0) speed = x.optDouble("speed", 0);
        }
        try {
            one.put("weight", primary); one.put("reps", minutes);
            one.put("incline", incline); one.put("speed", speed);
            ex.put("sets", new JSONArray().put(one));
        } catch (Exception ignored) {}
        Store.saveSoon();
        return ex.optJSONArray("sets");
    }

    private static String cardioDetailFromSets(String name, JSONArray sets) {
        JSONObject merged = new JSONObject();
        double primary = 0, minutes = 0, incline = 0, speed = 0;
        if (sets != null) for (int i = 0; i < sets.length(); i++) {
            JSONObject x = sets.optJSONObject(i);
            if (x == null) continue;
            primary += x.optDouble("weight", 0);
            minutes += x.optDouble("reps", 0);
            if (incline <= 0) incline = x.optDouble("incline", 0);
            if (speed <= 0) speed = x.optDouble("speed", 0);
        }
        try {
            merged.put("weight", primary); merged.put("reps", minutes);
            merged.put("incline", incline); merged.put("speed", speed);
        } catch (Exception ignored) {}
        return Store.cardioDetailText(name, merged);
    }

    private static View cardioField(ExHolder h, String[] spec) {
        LinearLayout field = Ui.col();
        TextView label = Ui.tv(spec[0], Theme.S_NOTE, Theme.TX3, Theme.W_MED);
        label.setPadding(Ui.px(2), 0, 0, Ui.px(5));
        field.addView(label);
        field.addView(stepper(h, 0, spec[1], Store.parseNum(spec[3], 1), spec[2]), Ui.lp(-1, Ui.px(44)));
        return field;
    }

    private static void renderSetRows(final ExHolder h) {
        h.rows.clear();
        h.dropGroupViews.clear();
        h.supersetGroupViews.clear();
        h.dropRows.clear();
        h.supersetRows.clear();
        h.rowsBox.removeAllViews();
        for (int i = 0; i < h.sets.length();) {
            JSONObject set = h.sets.optJSONObject(i);
            if (Store.isDropSetGroup(set)) {
                String groupId = set.optString("group_id");
                int end = i + 1;
                while (end < h.sets.length()) {
                    JSONObject next = h.sets.optJSONObject(end);
                    if (!Store.isDropSetGroup(next)
                            || !groupId.equals(next.optString("group_id"))) break;
                    end++;
                }
                LinearLayout group = Ui.col();
                paintDropGroupFocus(group, groupId);
                h.dropGroupViews.put(groupId, group);
                addGroupTitle(group, "递减组");

                LinearLayout rows = Ui.col();
                for (int j = i; j < end; j++) {
                    h.dropRows.add(j);
                    addRow(h, j, rows, true);
                }
                group.addView(rows, Ui.lp(-1, -2));
                LinearLayout.LayoutParams groupLp = Ui.lp(-1, -2);
                groupLp.topMargin = Ui.px(4);
                groupLp.bottomMargin = Ui.px(4);
                h.rowsBox.addView(group, groupLp);
                i = end;
            } else if (set != null && "superset".equals(set.optString("group_type"))) {
                String label = set.optString("group_label").trim();
                if (label.isEmpty()) label = "A";
                int round = Math.max(1, set.optInt("group_round", 1));
                LinearLayout group = Ui.col();
                addGroupTitle(group, "超级组 " + label + "  第" + round + "轮");
                h.supersetRows.add(i);
                addRow(h, i, group, true);
                paintSupersetGroupFocus(h, i, group, set);
                h.supersetGroupViews.put(i, group);
                LinearLayout.LayoutParams groupLp = Ui.lp(-1, -2);
                groupLp.topMargin = Ui.px(4);
                groupLp.bottomMargin = Ui.px(4);
                h.rowsBox.addView(group, groupLp);
                i++;
            } else {
                addRow(h, i, h.rowsBox, false);
                i++;
            }
        }
    }

    private static View groupTitleLine(String text) {
        LinearLayout line = Ui.row();
        line.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.tv(text, 10f, Theme.ACC2, Theme.W_SEMI);
        title.setIncludeFontPadding(false);
        title.setSingleLine(true);
        line.addView(title, Ui.lp(-2, Ui.px(18)));
        View rule = new View(Store.ctx);
        rule.setBackgroundColor(Theme.ACC_LINE);
        LinearLayout.LayoutParams ruleLp = Ui.lp(0, Ui.px(1), 1);
        ruleLp.leftMargin = Ui.px(8);
        line.addView(rule, ruleLp);
        return line;
    }

    private static void addGroupTitle(LinearLayout group, String text) {
        LinearLayout.LayoutParams lp = Ui.lp(-1, Ui.px(18));
        lp.leftMargin = Ui.px(8);
        lp.rightMargin = Ui.px(8);
        lp.topMargin = Ui.px(4);
        group.addView(groupTitleLine(text), lp);
    }

    private static void addRow(final ExHolder h, final int j, LinearLayout parent, boolean grouped) {
        final boolean compact = Store.ctx.getResources().getConfiguration().screenWidthDp < 370;
        final LinearLayout block = Ui.row();
        block.setPadding(0, Ui.px(4), 0, Ui.px(4));
        paintRowFocus(h, j, block, h.sets.optJSONObject(j), grouped);

        final LinearLayout mark = Ui.col();
        mark.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams mp = Ui.lp(Ui.px(compact ? 38 : 44), Ui.px(44));
        mp.rightMargin = Ui.px(compact ? 5 : 8);
        block.addView(mark, mp);
        block.setTag(mark);
        JSONObject markedSet = h.sets.optJSONObject(j);
        paintMark(mark, j, markedSet != null && markedSet.optBoolean("done"), markedSet,
                isLogicalCurrentSet(h.index, j, markedSet));
        mark.setOnClickListener(v -> toggleSet(h, j));
        mark.setOnLongClickListener(v -> {
            openSetClassification(h, j);
            return true;
        });
        mark.setContentDescription("第 " + (j + 1) + " 组，点击完成，长按设置组类型");

        block.addView(stepper(h, j, "weight", h.cardio
                ? Store.cardioPrimaryStep(h.ex.optString("name")) : 2.5), Ui.lp(0, Ui.px(44), 1.15f));
        View reps = stepper(h, j, "reps", 1);
        LinearLayout.LayoutParams repsLp = Ui.lp(0, Ui.px(44), .85f);
        repsLp.leftMargin = Ui.px(compact ? 5 : 8);
        block.addView(reps, repsLp);

        IconView x = IconView.make("close", 14, Theme.withAlpha(Theme.TX3, 170));
        LinearLayout.LayoutParams xp = Ui.lp(Ui.px(compact ? 30 : 36), Ui.px(44));
        xp.leftMargin = Ui.px(compact ? 0 : 2);
        x.setLayoutParams(xp);
        x.setContentDescription("删除这一组");
        if (android.os.Build.VERSION.SDK_INT >= 26) x.setTooltipText("删除这一组");
        x.setOnClickListener(v -> {
            if (h.sets.length() <= 1) { App.toast("至少留一组"); return; }
            h.sets.remove(j);
            normalizeDropGroups(h.sets);
            Store.save();
            rebuildRows(h);
            App.vibe(4);
        });
        block.addView(x);

        h.rows.add(block);
        parent.addView(block);
    }

    /** 删除中间组后重建行与监听器，避免旧索引继续指向已经移动的数据。 */
    private static void rebuildRows(ExHolder h) {
        renderSetRows(h);
        paintCardioSummary(h);
        refreshLiveSummary();
    }

    private static void paintCardioSummary(ExHolder h) {
        if (!h.cardio || h.cardioSummary == null) return;
        h.cardioSummary.setText(Store.cardioDetailText(
                h.ex.optString("name"), h.sets.optJSONObject(0)));
    }

    private static void paintMark(LinearLayout mark, int j, boolean done, JSONObject set,
                                  boolean current) {
        mark.removeAllViews();
        if (done) mark.setBackground(Ui.bgLine(Color.TRANSPARENT, Theme.ACC, Theme.R_BTN));
        else mark.setBackground(Ui.bgLine(Theme.CARD, Theme.LINE2, Theme.R_BTN));
        String label = set != null && "superset".equals(set.optString("group_type"))
                ? "" : Store.setClassificationLabel(set);
        if (!label.isEmpty()) {
            TextView type = Ui.center(label, 8.5f, Theme.ACC2, Theme.W_SEMI);
            type.setIncludeFontPadding(false);
            type.setMaxLines(1);
            type.setAutoSizeTextTypeUniformWithConfiguration(7, 9, 1,
                    android.util.TypedValue.COMPLEX_UNIT_SP);
            mark.addView(type, Ui.lp(-1, Ui.px(17)));
        }
        if (done) mark.addView(IconView.make("check", label.isEmpty() ? 16 : 13, Theme.ACC2));
        else mark.addView(Ui.center(String.valueOf(j + 1), label.isEmpty() ? 13 : 11.5f,
                current ? Theme.ACC2 : Theme.TX2, current ? Theme.W_SEMI : Theme.W_MED));
    }

    private static boolean isLogicalCurrentSet(int exerciseIndex, int setIndex, JSONObject set) {
        TrainingProgress.Target target = TrainingProgress.firstUnchecked(
                Store.batchOf(Store.sessionToday(false)));
        return TrainingProgress.sameUnit(target, exerciseIndex, setIndex, set);
    }

    private static void paintRowFocus(ExHolder holder, int setIndex, View row,
                                      JSONObject set, boolean insideDropGroup) {
        row.setBackgroundColor(Color.TRANSPARENT);
        row.setPadding(0, Ui.px(4), 0, Ui.px(4));
    }

    private static void paintDropGroupFocus(LinearLayout group, String groupId) {
        group.setBackgroundColor(Color.TRANSPARENT);
    }

    private static void paintSupersetGroupFocus(ExHolder holder, int setIndex,
                                                 LinearLayout group, JSONObject set) {
        group.setBackgroundColor(Color.TRANSPARENT);
    }

    private static void repaintSetMarks() {
        for (ExHolder holder : activeExerciseHolders) {
            for (int i = 0; i < holder.rows.size() && i < holder.sets.length(); i++) {
                Object tag = holder.rows.get(i).getTag();
                JSONObject set = holder.sets.optJSONObject(i);
                if (tag instanceof LinearLayout && set != null) {
                    paintMark((LinearLayout) tag, i, set.optBoolean("done"), set,
                            isLogicalCurrentSet(holder.index, i, set));
                    paintRowFocus(holder, i, holder.rows.get(i), set,
                            holder.dropRows.contains(i) || holder.supersetRows.contains(i));
                }
            }
            for (Map.Entry<String, LinearLayout> entry : holder.dropGroupViews.entrySet())
                paintDropGroupFocus(entry.getValue(), entry.getKey());
            for (Map.Entry<Integer, LinearLayout> entry : holder.supersetGroupViews.entrySet()) {
                JSONObject set = holder.sets.optJSONObject(entry.getKey());
                if (set != null) paintSupersetGroupFocus(holder, entry.getKey(), entry.getValue(), set);
            }
        }
    }

    private static void openSetClassification(final ExHolder holder, final int index) {
        JSONObject set = holder.sets.optJSONObject(index);
        if (set == null) return;
        LinearLayout body = Ui.col();
        body.addView(setTypeRow("普通组", "独立计为 1 组", v ->
                applySetClassification(holder, index, "working", "")));
        body.addView(setTypeRow("热身组", "保留记录，不计入正式训练数据", v ->
                applySetClassification(holder, index, "warmup", "")));
        body.addView(setTypeRow("并入上一组递减", "多段重量与次数保留，合计只算 1 组", v ->
                applyDropSet(holder, index)));
        body.addView(setTypeRow("超级组", "选择 A/B/C 关联其他动作", v -> {
            App.closeSheet();
            App.H.postDelayed(() -> openSupersetPicker(holder, index), 160);
        }));
        body.addView(setTypeRow("自定义标记", "只做标记，不改变统计", v -> {
            App.closeSheet();
            App.H.postDelayed(() -> App.askText("自定义组标记", set.optString("set_label"),
                    "例如 顶组、暂停组", label -> {
                        String value = label.trim();
                        if (value.isEmpty()) return;
                        applySetClassification(holder, index, "custom", value);
                    }), 160);
        }));
        App.openSheet("第 " + (index + 1) + " 组 · 组类型", body);
    }

    private static View setTypeRow(String title, String detail, View.OnClickListener listener) {
        LinearLayout row = Ui.settingsRow(title, detail, "", listener, false);
        row.setMinimumHeight(Ui.px(58));
        return row;
    }

    private static void applySetClassification(ExHolder holder, int index, String type, String label) {
        JSONObject set = holder.sets.optJSONObject(index);
        if (set == null) return;
        boolean changedSuperset = "superset".equals(set.optString("group_type"));
        try {
            clearSetClassification(set);
            if ("working".equals(type)) set.remove("set_type");
            else set.put("set_type", type);
            if (label == null || label.trim().isEmpty()) set.remove("set_label");
            else set.put("set_label", label.trim());
        } catch (Exception ignored) {}
        App.closeSheet();
        normalizeDropGroups(holder.sets);
        Store.save();
        if (changedSuperset) renderExList(holder.a);
        else rebuildRows(holder);
        App.vibe(6);
    }

    private static void applyDropSet(ExHolder holder, int index) {
        if (index <= 0) {
            App.toast("递减段前面需要有一组");
            return;
        }
        JSONObject previous = holder.sets.optJSONObject(index - 1);
        JSONObject current = holder.sets.optJSONObject(index);
        if (previous == null || current == null) return;
        if (Store.isWarmupSet(previous)) {
            App.toast("热身组不能作为递减组起始段");
            return;
        }
        String previousGroupType = previous.optString("group_type");
        if (!previousGroupType.isEmpty() && !"drop_set".equals(previousGroupType)) {
            App.toast("上一组已有关联，请先改为普通组");
            return;
        }
        String groupId = previous.optString("group_id").trim();
        if ("drop_set".equals(previousGroupType) && !groupId.isEmpty()
                && groupId.equals(current.optString("group_id"))) {
            App.closeSheet();
            return;
        }
        try {
            int position;
            if ("drop_set".equals(previousGroupType) && !groupId.isEmpty()) {
                position = Math.max(2, previous.optInt("group_position", 1) + 1);
            } else {
                groupId = Store.newId();
                clearSetClassification(previous);
                previous.put("group_id", groupId);
                previous.put("group_type", "drop_set");
                previous.put("group_label", "递减");
                previous.put("group_round", 1);
                previous.put("group_position", 1);
                position = 2;
            }
            clearSetClassification(current);
            current.put("set_type", "drop");
            current.put("group_id", groupId);
            current.put("group_type", "drop_set");
            current.put("group_label", "递减");
            current.put("group_round", 1);
            current.put("group_position", position);
        } catch (Exception ignored) {}
        App.closeSheet();
        normalizeDropGroups(holder.sets);
        Store.save();
        rebuildRows(holder);
        App.vibe(6);
    }

    private static void clearSetClassification(JSONObject set) {
        set.remove("set_type"); set.remove("set_label");
        set.remove("group_id"); set.remove("group_type");
        set.remove("group_label"); set.remove("group_round");
        set.remove("group_position");
    }

    private static void normalizeDropGroups(JSONArray sets) {
        LinkedHashMap<String, List<JSONObject>> groups = new LinkedHashMap<>();
        for (int i = 0; sets != null && i < sets.length(); i++) {
            JSONObject set = sets.optJSONObject(i);
            if (!Store.isDropSetGroup(set)) continue;
            String id = set.optString("group_id");
            if (!groups.containsKey(id)) groups.put(id, new ArrayList<>());
            groups.get(id).add(set);
        }
        for (List<JSONObject> members : groups.values()) {
            if (members.size() < 2) {
                clearSetClassification(members.get(0));
                continue;
            }
            for (int i = 0; i < members.size(); i++) {
                JSONObject set = members.get(i);
                try {
                    set.put("group_position", i + 1);
                    set.put("group_round", 1);
                    if (i == 0) set.remove("set_type");
                    else set.put("set_type", "drop");
                } catch (Exception ignored) {}
            }
        }
    }

    private static void applySuperset(ExHolder holder, int index, String label) {
        applySuperset(holder, index, label, existingSetGroupId(label));
    }

    private static void applySuperset(ExHolder holder, int index, String label, String requestedGroupId) {
        JSONObject set = holder.sets.optJSONObject(index);
        if (set == null) return;
        String groupId = requestedGroupId == null ? "" : requestedGroupId.trim();
        boolean sameGroup = !groupId.isEmpty() && groupId.equals(set.optString("group_id"));
        String resolvedId = groupId.isEmpty() ? Store.newId() : groupId;
        int round = sameGroup && set.has("group_round")
                ? Math.max(1, set.optInt("group_round", 1))
                : nextSupersetRound(resolvedId, holder.ex.optString("id"));
        int position = sameGroup && set.has("group_position")
                ? Math.max(1, set.optInt("group_position", 1))
                : existingSetGroupPosition(resolvedId, holder.ex.optString("id"));
        try {
            set.remove("set_type"); set.remove("set_label");
            set.put("group_id", resolvedId);
            set.put("group_type", "superset");
            set.put("group_label", label);
            set.put("group_round", Math.max(1, round));
            set.put("group_position", Math.max(1, position));
        } catch (Exception ignored) {}
        App.closeSheet();
        Store.save();
        renderExList(holder.a);
        App.vibe(6);
    }

    /** Each exercise advances its own round inside a superset group. */
    private static int nextSupersetRound(String groupId, String exerciseId) {
        if (groupId == null || groupId.isEmpty()) return 1;
        int maxRound = 0;
        JSONObject session = Store.sessionToday(false);
        if (session == null) return 1;
        JSONArray[] groups = {session.optJSONArray("exercises"), Store.batchOf(session)};
        for (JSONArray exercises : groups) {
            for (int i = 0; exercises != null && i < exercises.length(); i++) {
                JSONObject exercise = exercises.optJSONObject(i);
                if (exercise == null || !exerciseId.equals(exercise.optString("id"))) continue;
                JSONArray sets = exercise.optJSONArray("sets");
                for (int j = 0; sets != null && j < sets.length(); j++) {
                    JSONObject candidate = sets.optJSONObject(j);
                    if (candidate == null || !groupId.equals(candidate.optString("group_id"))) continue;
                    maxRound = Math.max(maxRound, Math.max(1, candidate.optInt("group_round", 1)));
                }
            }
        }
        return maxRound + 1;
    }

    private static void openSupersetPicker(ExHolder holder, int index) {
        JSONObject current = holder.sets.optJSONObject(index);
        if (current == null) return;
        LinkedHashMap<String, String> groups = existingSupersetGroups();
        LinearLayout body = Ui.col();
        for (Map.Entry<String, String> entry : groups.entrySet()) {
            String label = entry.getKey();
            String groupId = entry.getValue();
            boolean selected = groupId.equals(current.optString("group_id"));
            body.addView(setTypeRow("超级组 " + label,
                    selected ? "当前已加入" : "加入这个组合",
                    v -> applySuperset(holder, index, label, groupId)));
        }
        String next = nextSupersetLabel(groups.keySet());
        body.addView(setTypeRow("新建超级组 " + next,
                "自动编号，不需要输入名称",
                v -> applySuperset(holder, index, next, "")));
        App.openSheet("选择超级组", body);
    }

    private static LinkedHashMap<String, String> existingSupersetGroups() {
        LinkedHashMap<String, String> groups = new LinkedHashMap<>();
        JSONObject session = Store.sessionToday(false);
        JSONArray pending = Store.batchOf(session);
        for (int i = 0; i < pending.length(); i++) {
            JSONObject exercise = pending.optJSONObject(i);
            JSONArray sets = exercise == null ? null : exercise.optJSONArray("sets");
            for (int j = 0; sets != null && j < sets.length(); j++) {
                JSONObject set = sets.optJSONObject(j);
                if (set == null || !"superset".equals(set.optString("group_type"))) continue;
                String id = set.optString("group_id").trim();
                String label = set.optString("group_label").trim();
                if (!id.isEmpty()) groups.put(label.isEmpty() ? "A" : label, id);
            }
        }
        return groups;
    }

    private static String nextSupersetLabel(Set<String> used) {
        for (char c = 'A'; c <= 'Z'; c++) {
            String label = String.valueOf(c);
            if (!used.contains(label)) return label;
        }
        for (int i = 1; ; i++) {
            String label = "S" + i;
            if (!used.contains(label)) return label;
        }
    }

    private static String existingSetGroupId(String label) {
        JSONObject session = Store.sessionToday(false);
        if (session == null) return "";
        JSONArray[] groups = {session.optJSONArray("exercises"), Store.batchOf(session)};
        for (JSONArray exercises : groups) for (int i = 0; exercises != null && i < exercises.length(); i++) {
            JSONArray sets = exercises.optJSONObject(i) == null ? null
                    : exercises.optJSONObject(i).optJSONArray("sets");
            for (int j = 0; sets != null && j < sets.length(); j++) {
                JSONObject set = sets.optJSONObject(j);
                if (set != null && "superset".equals(set.optString("group_type"))
                        && label.equalsIgnoreCase(set.optString("group_label")))
                    return set.optString("group_id");
            }
        }
        return "";
    }

    private static int existingSetGroupPosition(String groupId, String exerciseId) {
        if (groupId == null || groupId.isEmpty()) return 1;
        int maxPosition = 0;
        JSONObject session = Store.sessionToday(false);
        if (session == null) return 1;
        JSONArray[] groups = {session.optJSONArray("exercises"), Store.batchOf(session)};
        for (JSONArray exercises : groups) for (int i = 0; exercises != null && i < exercises.length(); i++) {
            JSONObject exercise = exercises.optJSONObject(i);
            JSONArray sets = exercise == null ? null : exercise.optJSONArray("sets");
            for (int j = 0; sets != null && j < sets.length(); j++) {
                JSONObject set = sets.optJSONObject(j);
                if (set == null || !groupId.equals(set.optString("group_id"))) continue;
                int position = Math.max(1, set.optInt("group_position", 1));
                if (exerciseId.equals(exercise.optString("id"))) return position;
                maxPosition = Math.max(maxPosition, position);
            }
        }
        return maxPosition + 1;
    }

    private static void toggleSet(ExHolder h, int j) {
        JSONObject st = h.sets.optJSONObject(j);
        if (st == null) return;
        boolean next = !st.optBoolean("done");
        JSONArray exercises = Store.batchOf(Store.sessionToday(false));
        TrainingProgress.setUnitDone(exercises, new TrainingProgress.Target(h.index, j, h.ex, st), next);
        Store.saveSoon();
        RestService.syncWorkout(h.a);
        App.vibe(5);
        repaintSetMarks();
        refreshLiveSummary();
        if (next && Store.optOn("auto_rest")) {
            Store.prepareExercise(h.ex);
            restAnchorExercise = h.ex.optString("name");
            restAnchorSet = j;
            Store.setS("fitlog-rest-anchor-exercise-id", h.ex.optString("id"));
            Store.setS("fitlog-rest-anchor-set-id", st.optString("id"));
            TrainingProgress.Target upcoming = TrainingProgress.firstUnchecked(exercises);
            App.restLabel = upcoming == null ? "" : upcoming.name + " · 第 " + (upcoming.setIndex + 1) + " 组";
            App.startRest(App.restSec);
        }
    }

    private static View stepper(final ExHolder h, final int j, final String key, final double step) {
        return stepper(h, j, key, step, null);
    }

    private static View stepper(final ExHolder h, final int j, final String key,
                                final double step, final String unitHint) {
        final boolean compact = Store.ctx.getResources().getConfiguration().screenWidthDp < 370;
        LinearLayout s = Ui.row();
        s.setBackground(Ui.bgLine(Theme.CARD, Theme.LINE2, 11));
        IconView minus = IconView.make("minus", 18, Theme.TX3);
        minus.setLayoutParams(Ui.lp(Ui.px(compact ? 28 : 34), -1));
        minus.setContentDescription("减");
        final EditText e = new EditText(Store.ctx);
        boolean fixedBodyWeight = !h.cardio && "weight".equals(key)
                && Store.locksBodyweightInput(h.ex.optString("name"));
        boolean assistedWeight = !h.cardio && "weight".equals(key)
                && Store.isAssisted(h.ex.optString("name"));
        JSONObject st = h.sets.optJSONObject(j);
        double v = st == null ? 0 : st.optDouble(key, 0);
        e.setText(fixedBodyWeight ? "自重" : formatSetValue(key, v));
        e.setHint(unitHint != null ? unitHint : key.equals("reps") ? "" : h.cardio
                ? Store.cardioPrimaryUnit(h.ex.optString("name")) : "kg");
        e.setSingleLine(true); e.setGravity(Gravity.CENTER);
        e.setTextColor(Theme.TX); e.setHintTextColor(Theme.withAlpha(Theme.TX3, 150));
        e.setBackgroundColor(0);
        e.setTextSize(compact ? 12.5f : 14);
        Ui.fitSingleLine(e, 9, compact ? 12.5f : 14f);
        e.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        e.setLayoutParams(Ui.lp(0, -1, 1));
        e.setPadding(0, 0, 0, 0);
        e.setInputType(fixedBodyWeight ? android.text.InputType.TYPE_NULL
                : android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if (!fixedBodyWeight) e.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c2, int a2, int b2, int c3) {}
            @Override public void onTextChanged(CharSequence c2, int a2, int b2, int c3) {}
            @Override public void afterTextChanged(android.text.Editable ed) {
                String raw = ed.toString().replaceAll("[^0-9.]", "");
                double val = Store.parseNum(raw, 0);
                if ("reps".equals(key)) val = Math.round(val);
                JSONObject target = h.sets.optJSONObject(j);
                if (target == null) return;
                try { target.put(key, val); } catch (Exception ignored) {}
                Store.saveSoon();
                paintCardioSummary(h);
            }
        });
        if (!fixedBodyWeight) e.setOnFocusChangeListener((vw, on) -> {
            if (on) {
                Ui.revealInput(e);
            } else {
                String raw = e.getText().toString().replaceAll("[^0-9.]", "");
                double val = Store.parseNum(raw, 0);
                if ("reps".equals(key)) val = Math.round(val);
                e.setText(formatSetValue(key, val));
                Store.flushSave();
                RestService.syncWorkout(h.a);
            }
        });
        IconView plus = IconView.make("plus", 18, Theme.TX3);
        plus.setLayoutParams(Ui.lp(Ui.px(compact ? 28 : 34), -1));
        plus.setContentDescription("加");
        if (fixedBodyWeight) {
            e.setFocusable(false);
            e.setCursorVisible(false);
            e.setTextColor(Theme.TX2);
            minus.setEnabled(false); plus.setEnabled(false);
            minus.setAlpha(.24f); plus.setAlpha(.24f);
        } else {
            minus.setOnClickListener(vv -> adjust(e, h, j, key, -step));
            plus.setOnClickListener(vv -> adjust(e, h, j, key, step));
        }
        s.addView(minus);
        if (assistedWeight && !compact) {
            TextView assisted = Ui.tv("助力", 10.5f, Theme.ACC2, Theme.W_SEMI);
            assisted.setPadding(Ui.px(2), 0, 0, 0);
            s.addView(assisted);
        }
        s.addView(e); s.addView(plus);
        return s;
    }

    private static void adjust(EditText e, ExHolder h, int j, String key, double d) {
        JSONObject st = h.sets.optJSONObject(j);
        if (st == null) return;
        double cur = st.optDouble(key, 0);
        double step = d;
        if ("weight".equals(key) && !h.cardio && cur >= 100) step = d > 0 ? 5 : -5;
        double v = Math.max(0, Math.round((cur + step) * 10) / 10.0);
        try { st.put(key, v); } catch (Exception ignored) {}
        e.setText(formatSetValue(key, v));
        Store.saveSoon();
        RestService.syncWorkout(h.a);
        paintCardioSummary(h);
        App.vibe(3);
    }

    private static String formatSetValue(String key, double value) {
        if (value == 0) return "";
        if ("reps".equals(key)) return String.valueOf((int) Math.round(value));
        return Math.abs(value - Math.rint(value)) < 0.001
                ? String.valueOf((int) Math.rint(value))
                : String.format(Locale.US, "%.1f", value);
    }

    /** 动作的二级菜单：上移 / 下移 / 删除，卡片上只留一个点。 */
    private static void exerciseMenu(Activity a, JSONObject ex, int idx) {
        LinearLayout body = Ui.col();
        body.addView(menuRow("up", "上移", idx > 0, v -> {
            App.closeSheet(); moveExercise(a, idx, idx - 1);
        }));
        body.addView(menuRow("down", "下移", idx < Store.batchOf(Store.sessionToday(true)).length() - 1, v -> {
            App.closeSheet(); moveExercise(a, idx, idx + 1);
        }));
        body.addView(menuRow("trash", "从这次训练里移除", true, v -> {
            App.closeSheet();
            App.H.postDelayed(() -> App.confirm("移除动作", "删除「" + ex.optString("name") + "」？", () -> {
                Store.batchOf(Store.sessionToday(true)).remove(idx);
                Store.save(); renderExList(a);
            }), 160);
        }));
        App.openSheet(ex.optString("name"), body);
    }

    private static View menuRow(String icon, String label, boolean enabled, View.OnClickListener cl) {
        LinearLayout r = Ui.row();
        r.setPadding(Ui.px(6), Ui.px(14), Ui.px(6), Ui.px(14));
        r.setMinimumHeight(Ui.px(52));
        r.setBackground(Ui.ripple(Ui.bg(Color.TRANSPARENT, 12)));
        IconView ic = IconView.make(icon, 18, enabled ? Theme.TX2 : Theme.withAlpha(Theme.TX3, 90));
        ic.setLayoutParams(Ui.lp(Ui.px(24), Ui.px(24)));
        r.addView(ic);
        TextView t = Ui.tv(label, 14, enabled ? Theme.TX : Theme.TX3);
        t.setPadding(Ui.px(12), 0, 0, 0);
        r.addView(t);
        if (enabled && cl != null) r.setOnClickListener(cl);
        return r;
    }

    private static void finishExercise(Activity a, JSONObject exercise, int index) {
        JSONArray sets = exercise.optJSONArray("sets");
        boolean cardio = Store.isCardio(exercise.optString("name"));
        if (sets == null || sets.length() == 0) {
            App.toast(cardio ? "请先填写有氧数据" : "先添加至少一组"); return;
        }
        if (cardio) {
            JSONObject set = sets.optJSONObject(0);
            if (set == null || set.optDouble("weight", 0) <= 0 || set.optDouble("reps", 0) <= 0) {
                App.toast(Store.isJumpCardio(exercise.optString("name"))
                        ? "请填写次数和时间" : "请填写距离和时间");
                return;
            }
            try {
                Store.prepareSet(set, 0);
                set.put("done", true); set.put("completed", true);
                if (!set.has("completed_at_ms")) set.put("completed_at_ms", System.currentTimeMillis());
            } catch (Exception ignored) {}
        }
        while (sets.length() > 1) {
            JSONObject tail = sets.optJSONObject(sets.length() - 1);
            if (tail != null && tail.optDouble("weight", 0) <= 0 && tail.optDouble("reps", 0) <= 0)
                sets.remove(sets.length() - 1);
            else break;
        }
        for (int i = 0; !cardio && i < sets.length(); i++) {
            JSONObject set = sets.optJSONObject(i);
            if (set == null || !(set.optDouble("reps", 0) > 0)) {
                App.toast("第 " + (i + 1) + " 组还没填次数"); return;
            }
            try {
                Store.prepareSet(set, i);
                set.put("completed", true);
                if (!set.has("completed_at_ms")) set.put("completed_at_ms", System.currentTimeMillis());
            } catch (Exception ignored) {}
        }
        JSONObject session = Store.sessionToday(true);
        Store.finishExerciseTiming(exercise);
        JSONArray saved = session.optJSONArray("exercises");
        if (saved == null) { saved = new JSONArray(); try { session.put("exercises", saved); } catch (Exception ignored) {} }
        saved.put(exercise);
        Store.batchOf(session).remove(index);
        Store.save(); App.vibe(10);
        renderExList(a);
    }

    private static void moveExercise(Activity a, int from, int to) {
        JSONObject session = Store.sessionToday(true);
        JSONArray pending = Store.batchOf(session);
        if (from < 0 || to < 0 || from >= pending.length() || to >= pending.length() || from == to) return;
        JSONArray reordered = new JSONArray();
        for (int i = 0; i < pending.length(); i++) {
            int source = i == from ? to : i == to ? from : i;
            JSONObject item = pending.optJSONObject(source);
            if (item != null) reordered.put(item);
        }
        try { session.put("pending", reordered); } catch (Exception ignored) {}
        Store.save(); App.vibe(6); renderExList(a);
    }

    /** 开始按钮：先起计时，再刷新到"训练中"版式。 */
    private static void timerStart(Activity a) {
        long start = Store.l("fitlog-start-at", 0);
        if (start > 0) { App.refresh(); return; }
        JSONObject s = Store.sessionForWorkoutStart();
        long now = System.currentTimeMillis();
        String hm = new SimpleDateFormat("HH:mm", Locale.US).format(new Date(now));
        try {
            s.put("start", hm);
            s.put("t0", now);
            s.put("state", "");
            s.remove("end"); s.remove("t1"); s.remove("sec");
        } catch (Exception ignored) {}
        Store.setWorkoutStart(now);
        Store.save();
        RestService.syncWorkout(a);
        App.vibe(12);
        App.refresh();
    }

    /** 结束训练（由底部的训练条调用）。 */
    static void endTraining() {
        JSONObject s = Store.sessionToday(true);
        long start = Store.l("fitlog-start-at", 0);
        if (start <= 0) return;
        long now = System.currentTimeMillis();
        try {
            String startTx = s.optString("start");
            String end = new SimpleDateFormat("HH:mm", Locale.US).format(new Date(now));
            if (!startTx.isEmpty() && end.compareTo(startTx) < 0) end = startTx;
            s.put("end", end); s.put("t1", now);
            if (!s.has("t0") || s.optLong("t0") == 0) s.put("t0", start);
            s.put("sec", Math.max(0, Math.round((now - s.optLong("t0")) / 1000f)));
        } catch (Exception ignored) {}
        Store.setWorkoutStart(0);
        RestService.stopWorkout(App.act);
        /* 只勾了组、没点「完成动作」的，收尾时一起存下来，别让数据白丢。 */
        commitPending(s);
        Store.pruneCompletedSession(s);
        if (Store.recordedSetsOf(s) == 0) {
            // 一组都没记：不留下空记录，避免历史里出现 0 组的训练
            dropSession(s);
            Store.save();
            if (App.restEnd > 0) App.endRest(false);
            App.vibe(new long[]{0, 30});
            App.toast("没有记录组数，这次训练已取消");
            App.refresh();
            return;
        }
        try { s.put("estimateWeightKg", Store.bodyWeightKg()); } catch (Exception ignored) {}
        if (App.restEnd > 0) App.endRest(false);
        Store.save();

        StringBuilder summary = new StringBuilder(Store.durText(Store.sessMin(s)))
                .append(" · ").append(Store.setsOf(s)).append(" 组")
                .append(" · ").append(Store.volOf(s) > 0 ? Store.tVol(s) : "—");
        int kcal = Store.sessionCalories(s);
        summary.append(" · ").append(kcal > 0 ? "约 " + kcal + " kcal" : "估算 —");
        App.refresh();
        App.H.postDelayed(() -> {
            if (App.act instanceof MainActivity)
                ((MainActivity) App.act).showFinishOverlay(summary.toString());
        }, 100);
    }

    /** 结束训练前，把待办里已经有次数的动作并入已完成，去掉空组。 */
    private static void commitPending(JSONObject s) {
        JSONArray pending = Store.batchOf(s);
        if (pending == null) return;
        JSONArray done = s.optJSONArray("exercises");
        if (done == null) {
            done = new JSONArray();
            try { s.put("exercises", done); } catch (Exception ignored) {}
        }
        for (int i = pending.length() - 1; i >= 0; i--) {
            JSONObject e = pending.optJSONObject(i);
            JSONArray sets = e == null ? null : e.optJSONArray("sets");
            if (sets == null) continue;
            JSONArray out = new JSONArray();
            for (int j = 0; j < sets.length(); j++) {
                JSONObject st = sets.optJSONObject(j);
                if (st != null && st.optDouble("reps", 0) > 0) {
                    try {
                        Store.prepareSet(st, j);
                        st.put("completed", true);
                        if (!st.has("completed_at_ms")) st.put("completed_at_ms", System.currentTimeMillis());
                    } catch (Exception ignored) {}
                    out.put(st);
                }
            }
            if (out.length() == 0) continue;
            try { e.put("sets", out); } catch (Exception ignored) {}
            Store.finishExerciseTiming(e);
            done.put(e);
            pending.remove(i);
        }
        // 训练结束后，未填写的待办动作不属于训练记录。
        try { s.put("pending", new JSONArray()); } catch (Exception ignored) {}
    }

    /** 丢掉一条还没成型的记录（0 组的情况）。 */
    private static void dropSession(JSONObject s) {
        JSONArray all = Store.sessions();
        String id = s.optString("id");
        for (int i = 0; i < all.length(); i++) {
            JSONObject x = all.optJSONObject(i);
            if (x == s || x != null && !id.isEmpty() && id.equals(x.optString("id"))) {

                all.remove(i);
                break;
            }
        }
    }

    /** 结束后只选择状态；点选即保存并关闭。 */
    private static void showTrainingStatePicker() {
        LinearLayout body = Ui.col();
        List<String> states = Store.states();
        for (int i = 0; i < states.size(); i += 2) {
            LinearLayout row = Ui.row();
            for (int j = 0; j < 2; j++) {
                if (i + j >= states.size()) { row.addView(new Space(Store.ctx), Ui.lp(0, 1, 1)); continue; }
                final String state = states.get(i + j);
                TextView choice = Ui.center(state, 13.5f, Theme.ACC2, true);
                choice.setGravity(Gravity.CENTER);
                choice.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
                choice.setSingleLine(true);
                choice.setPadding(Ui.px(8), 0, Ui.px(8), 0);
                choice.setMinHeight(Ui.px(50));
                choice.setBackground(Ui.ripple(Ui.bg(Theme.ACC_BG, 14)));
                choice.setOnClickListener(v -> saveTrainingState(state));
                LinearLayout.LayoutParams lp = Ui.lp(0, Ui.px(50), 1);
                if (j > 0) lp.leftMargin = Ui.px(10);
                row.addView(choice, lp);
            }
            body.addView(row);
            body.addView(Ui.gap(8));
        }

        TextView custom = Ui.center("＋ 自定义状态", 13.5f, Theme.ACC2, true);
        custom.setGravity(Gravity.CENTER);
        custom.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        custom.setSingleLine(true);
        custom.setPadding(Ui.px(8), 0, Ui.px(8), 0);
        custom.setBackground(Ui.ripple(Ui.bgLine(Theme.CARD2, Theme.ACC_LINE, 14)));
        custom.setOnClickListener(v -> App.askText("自定义训练状态", "", "例如：睡眠不足", name -> {
            String state = name.trim();
            if (state.isEmpty()) return;
            Store.addState(state);
            saveTrainingState(state);
        }));
        body.addView(custom, Ui.lp(-1, Ui.px(50)));

        App.openSheet("训练状态", body);
        App.vibe(8);
    }

    private static void saveTrainingState(String state) {
        JSONObject session = Store.sessionToday(true);
        try { session.put("state", state); } catch (Exception ignored) {}
        Store.save();

        refreshStartMeta();
        App.closeSheet();
        App.vibe(6);
    }

    private static void refreshStartMeta() {
        if (startMeta == null) return;
        startMeta.setText(startMetaText(weekSessions()));
    }

    /* ------------------------------------------------------------------ 分析页 */

    static View trend(Activity a) {
        LinearLayout box = Ui.col();
        analysisBox = Ui.col();
        box.addView(analysisBox);
        paintAnalysis();
        return box;
    }

    private static void paintAnalysis() {
        if (analysisBox == null) return;
        final int renderToken = ++analysisRenderToken;
        analysisBox.removeAllViews();
        int days = Store.analysisDays();
        String cacheKey = days + "|" + Store.s("fitlog-analysis-start", "") + "|"
                + Store.s("fitlog-analysis-end", "");
        long revision = Store.dataRevision();
        if (analysisCacheRevision != revision || !cacheKey.equals(analysisCacheKey)) {
            analysisCacheSessions = recentSessions(days);
            analysisCacheStats = exerciseStats(analysisCacheSessions);
            analysisCacheRevision = revision;
            analysisCacheKey = cacheKey;
        }
        List<ExStat> all = analysisCacheStats;

        /* 部位：只列出实际有数据的部位，避免空筛选。 */
        Set<String> availableCats = new LinkedHashSet<>();
        for (ExStat st : all) availableCats.add(Store.catOf(st.name));
        Set<String> cats = new LinkedHashSet<>();
        for (String standard : Store.CATS)
            if (availableCats.contains(standard) || "其他".equals(standard)) cats.add(standard);
        List<String> customCats = new ArrayList<>();
        for (String value : availableCats) if (!cats.contains(value)) customCats.add(value);
        Collections.sort(customCats, (x, y) -> Integer.compare(Store.catRank(x), Store.catRank(y)));
        cats.addAll(customCats);
        String cat = Store.analysisCat();
        if (cat.isEmpty() || !cats.contains(cat)) {
            cat = cats.isEmpty() ? "其他" : cats.iterator().next();
            Store.setAnalysisCat(cat);
        }
        if (!Store.analysisEq().isEmpty()) Store.setAnalysisEq("");
        List<ExStat> stats = new ArrayList<>();
        for (ExStat st : all) if (cat.equals(Store.catOf(st.name))) stats.add(st);
        sortAnalysisStats(stats);

        analysisBox.addView(filterBar(cats, cat));

        if (stats.isEmpty()) {
            LinearLayout e = Ui.col();
            e.setBackground(Ui.bg(Theme.CARD, Theme.R_CARD));
            Ui.pad(e, 18, 26, 18, 26);
            e.setGravity(Gravity.CENTER);
            e.addView(Ui.center("「" + cat + "」还没有记录",
                    Theme.S_BODY, Theme.TX2, Theme.W_MED));
            e.addView(Ui.center("练两次以上，这里就会出现进步曲线", Theme.S_NOTE, Theme.TX3, Theme.W_REG));
            analysisBox.addView(e);
            return;
        }
        analysisBox.addView(progressSummary(stats));
        int initial = Math.min(ANALYSIS_INITIAL_CARDS, stats.size());
        for (int i = 0; i < initial; i++) analysisBox.addView(statCard(stats.get(i), i < 3));
        if (initial < stats.size()) {
            final List<ExStat> pending = new ArrayList<>(stats);
            App.H.post(() -> appendAnalysisCards(pending, initial, renderToken));
        }
    }

    /** Add long analysis lists across frames so tab switching never has to build every chart at once. */
    private static void appendAnalysisCards(List<ExStat> stats, int start, int renderToken) {
        if (analysisBox == null || renderToken != analysisRenderToken) return;
        int end = Math.min(stats.size(), start + ANALYSIS_CARD_BATCH);
        for (int i = start; i < end; i++) analysisBox.addView(statCard(stats.get(i), false));
        if (end < stats.size()) App.H.post(() -> appendAnalysisCards(stats, end, renderToken));
    }

    /** 当前筛选条件下的动作进展总览，先告诉用户哪些动作没有进步。 */
    private static View progressSummary(List<ExStat> stats) {
        List<ExStat> improved = new ArrayList<>();
        List<ExStat> unchanged = new ArrayList<>();
        List<ExStat> declined = new ArrayList<>();
        List<ExStat> insufficient = new ArrayList<>();
        for (ExStat st : stats) {
            List<Double> series = pickSeries(st);
            if (series.size() < 2 || series.get(0) <= 0) {
                insufficient.add(st);
                continue;
            }
            double pct = st.pct();
            if (pct > 1) improved.add(st);
            else if (pct < -1) declined.add(st);
            else unchanged.add(st);
        }
        Collections.sort(declined, (x, y) -> Double.compare(x.pct(), y.pct()));
        Collections.sort(improved, (x, y) -> Double.compare(y.pct(), x.pct()));
        LinearLayout card = Ui.cardPad();
        card.setPadding(Ui.px(14), Ui.px(12), Ui.px(14), Ui.px(12));
        LinearLayout.LayoutParams cardLp = Ui.lp(-1, -2);
        cardLp.bottomMargin = Ui.px(10);
        card.setLayoutParams(cardLp);

        boolean added = false;
        if (!improved.isEmpty()) {
            addProgressCategory(card, "进步", improved, Theme.ACC2, false);
            added = true;
        }
        if (!unchanged.isEmpty()) {
            addProgressCategory(card, "持平", unchanged, Theme.TX2, added);
            added = true;
        }
        if (!declined.isEmpty()) {
            addProgressCategory(card, "退步", declined, Theme.DANGER, added);
            added = true;
        }
        if (!insufficient.isEmpty())
            addProgressCategory(card, "记录不足", insufficient, Theme.TX3, added);
        return card;
    }

    private static void addProgressCategory(LinearLayout card, String title,
                                            List<ExStat> items, int color, boolean separated) {
        if (separated) {
            View rule = Ui.divider();
            LinearLayout.LayoutParams ruleLp = Ui.lp(-1, 1);
            ruleLp.topMargin = Ui.px(5);
            ruleLp.bottomMargin = Ui.px(5);
            card.addView(rule, ruleLp);
        }
        LinearLayout heading = Ui.row();
        heading.setPadding(0, Ui.px(3), 0, Ui.px(4));
        View marker = new View(Store.ctx);
        marker.setBackground(Ui.bg(color, 2));
        LinearLayout.LayoutParams markerLp = Ui.lp(Ui.px(3), Ui.px(14));
        markerLp.rightMargin = Ui.px(8);
        heading.addView(marker, markerLp);
        heading.addView(Ui.tv(title, Theme.S_BODY, color, Theme.W_SEMI));
        heading.addView(new Space(Store.ctx), Ui.lp(0, 1, 1));
        heading.addView(Ui.tv(items.size() + " 个动作", Theme.S_NOTE, Theme.TX3, Theme.W_REG));
        card.addView(heading);
        for (int index = 0; index < items.size(); index++) {
            ExStat st = items.get(index);
            LinearLayout row = Ui.row();
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, Ui.px(4), 0, Ui.px(4));
            row.addView(actionNameTag(st.name, Theme.S_BODY, 150), Ui.lp(-2, -2));
            row.addView(new Space(Store.ctx), Ui.lp(0, 1, 1));
            List<Double> series = pickSeries(st);
            double pct = st.pct();
            String info = series.size() < 2
                    ? series.size() + " 次记录"
                    : (pct > 0 ? "+" : "") + trim(pct) + "%";
            TextView detail = Ui.tv(info, Theme.S_NOTE,
                    series.size() < 2 ? Theme.TX3 : color, Theme.W_SEMI);
            detail.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
            row.addView(detail);
            card.addView(row);
        }
    }

    /** 分析筛选：独立按钮，不再套灰色长轨道。 */
    private static View filterBar(Set<String> cats, String cat) {
        LinearLayout wrap = Ui.col();
        Ui.pad(wrap, 0, 2, 0, 10);
        LinearLayout.LayoutParams wp = Ui.lp(-1, -2);
        wp.bottomMargin = Ui.px(Theme.GAP);
        wrap.setLayoutParams(wp);

        LinearLayout metricLine = analysisButtonLine("指标",
                new String[]{"最大重量", "估算1RM", "训练容量"},
                new Object[]{2, 1, 0}, Store.analysisMetric(), v -> {
                    int m = (int) v.getTag();
                    if (m != Store.analysisMetric()) { Store.setAnalysisMetric(m); paintAnalysis(); App.vibe(3); }
                });
        LinearLayout.LayoutParams metricLp = Ui.lp(-1, Ui.px(40));
        metricLine.setLayoutParams(metricLp);
        wrap.addView(metricLine);

        String[] partNames = cats.toArray(new String[0]);
        final Object[] partVals = new Object[partNames.length];
        for (int i = 0; i < partNames.length; i++) partVals[i] = partNames[i];
        LinearLayout partLine = analysisButtonLine("部位", partNames, partVals,
                cat, v -> {
            String val = (String) v.getTag();
            Store.setAnalysisCat(val); paintAnalysis(); App.vibe(3);
        });
        LinearLayout.LayoutParams partLp = Ui.lp(-1, Ui.px(40));
        partLp.topMargin = Ui.px(8);
        partLine.setLayoutParams(partLp);
        wrap.addView(partLine);

        String[] bounds = analysisDateBounds();
        String selectedStart = Store.s("fitlog-analysis-start", "");
        String selectedEnd = Store.s("fitlog-analysis-end", "");
        if (selectedStart.isEmpty()) selectedStart = Store.addDays(bounds[1], -(Store.analysisDays() - 1));
        if (selectedEnd.isEmpty()) selectedEnd = bounds[1];
        selectedStart = clampDate(selectedStart, bounds[0], bounds[1]);
        selectedEnd = clampDate(selectedEnd, selectedStart, bounds[1]);
        LinearLayout timeLine = Ui.row();
        timeLine.setGravity(Gravity.CENTER_VERTICAL);
        timeLine.addView(Ui.tv("区间", Theme.S_NOTE, Theme.TX2, Theme.W_SEMI), Ui.lp(Ui.px(44), -2));
        timeLine.addView(new Charts.DateRangeView(bounds[0], bounds[1], selectedStart, selectedEnd,
                (start, end) -> {
                    Store.setS("fitlog-analysis-start", start);
                    Store.setS("fitlog-analysis-end", end);
                    paintAnalysis();
                    App.vibe(3);
                }), Ui.lp(0, Ui.px(40), 1));
        LinearLayout.LayoutParams timeLp = Ui.lp(-1, Ui.px(40));
        timeLp.topMargin = Ui.px(8);
        wrap.addView(timeLine, timeLp);
        return wrap;
    }

    private static LinearLayout analysisButtonLine(String label, String[] names, Object[] values,
                                                   Object current, View.OnClickListener cl) {
        LinearLayout row = Ui.row();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(Ui.tv(label, Theme.S_NOTE, Theme.TX2, Theme.W_SEMI), Ui.lp(Ui.px(44), -2));
        LinearLayout choices = Ui.row();
        row.addView(choices, Ui.lp(0, Ui.px(40), 1));
        float size = names.length > 7 ? 10f : Theme.S_NOTE;
        for (int i = 0; i < names.length; i++) {
            boolean on = values[i].equals(current);
            TextView item = Ui.center(names[i], size, on ? Theme.ON_ACC : Theme.TX2,
                    on ? Theme.W_SEMI : Theme.W_MED);
            Ui.fitSingleLine(item, 8, size);
            item.setBackground(Ui.ripple(Ui.bg(on ? Theme.ACC : Theme.CARD2, Theme.R_BTN)));
            item.setTag(values[i]);
            item.setOnClickListener(cl);
            LinearLayout.LayoutParams lp = Ui.lp(0, -1, 1);
            if (i > 0) lp.leftMargin = Ui.px(6);
            choices.addView(item, lp);
        }
        return row;
    }

    private static LinearLayout compactChoiceLine(String label, String[] names, Object[] values,
                                                   Object current, View.OnClickListener cl) {
        LinearLayout row = Ui.row();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(Ui.tv(label, Theme.S_NOTE, Theme.TX2, Theme.W_SEMI), Ui.lp(Ui.px(44), -2));
        LinearLayout choices = Ui.row();
        row.addView(choices, Ui.lp(0, Ui.px(40), 1));
        for (int i = 0; i < names.length; i++) {
            boolean on = values[i].equals(current);
            float size = names.length > 5 ? 10.5f : Theme.S_NOTE;
            TextView b = Ui.center(names[i], size, on ? Theme.ON_ACC : Theme.TX2,
                    on ? Theme.W_SEMI : Theme.W_REG);
            b.setBackground(Ui.ripple(on
                    ? Ui.bg(Theme.ACC, Theme.R_BTN)
                    : Ui.bgLine(Theme.CARD, Theme.LINE2, Theme.R_BTN)));
            b.setTag(values[i]);
            b.setOnClickListener(cl);
            LinearLayout.LayoutParams lp = Ui.lp(0, -1, 1);
            if (i > 0) lp.leftMargin = Ui.px(6);
            choices.addView(b, lp);
        }
        return row;
    }

    private static View filterSelect(String label, String value, View.OnClickListener cl) {
        LinearLayout box = Ui.row();
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(Ui.px(12), 0, Ui.px(10), 0);
        box.setBackground(Ui.ripple(Ui.bgLine(Theme.CARD, Theme.LINE2, Theme.R_BTN)));
        LinearLayout text = Ui.col();
        text.setLayoutParams(Ui.lp(0, -2, 1));
        text.addView(Ui.tv(label, 10.5f, Theme.TX3, Theme.W_REG));
        text.addView(Ui.tv(value, Theme.S_NOTE, Theme.TX, Theme.W_SEMI));
        box.addView(text);
        box.addView(IconView.make("down", 14, Theme.TX3), Ui.lp(Ui.px(18), Ui.px(18)));
        box.setOnClickListener(cl);
        return box;
    }

    private static void analysisPicker(boolean days) {
        LinearLayout body = Ui.col();
        String[] names = days ? new String[]{"近 30 天", "近 90 天", "近半年"}
                : new String[]{"训练容量", "推测 1RM", "最大重量"};
        int[] values = days ? new int[]{30, 90, 180} : new int[]{0, 1, 2};
        int current = days ? Store.analysisDays() : Store.analysisMetric();
        for (int i = 0; i < names.length; i++) {
            final int value = values[i];
            body.addView(menuRow(value == current ? "check" : "forward", names[i], true, v -> {
                if (days) Store.setAnalysisDays(value); else Store.setAnalysisMetric(value);
                App.closeSheet();
                App.H.postDelayed(Pages::paintAnalysis, 170);
                App.vibe(3);
            }));
        }
        App.openSheet(days ? "选择时间范围" : "选择观察指标", body);
    }

    private static LinearLayout tabRow(String[] names, Object[] values, Object current,
                                       View.OnClickListener cl) {
        LinearLayout row = Ui.row();
        for (int i = 0; i < names.length; i++) {
            boolean selected = values[i].equals(current);
            LinearLayout item = Ui.col();
            item.setGravity(Gravity.CENTER);
            item.setTag(values[i]);
            item.setOnClickListener(cl);
            TextView text = Ui.center(names[i], Theme.S_NOTE,
                    selected ? Theme.TX : Theme.TX3, selected ? Theme.W_SEMI : Theme.W_REG);
            item.addView(text, Ui.lp(-1, Ui.px(34)));
            View line = new View(Store.ctx);
            line.setBackgroundColor(selected ? Theme.ACC : Color.TRANSPARENT);
            item.addView(line, Ui.lp(-1, Ui.px(2)));
            row.addView(item, Ui.lp(0, Ui.px(36), 1));
        }
        return row;
    }

    /** 等宽分段轨道：选中项使用强调色实心，状态一眼可辨。 */
    private static LinearLayout choiceRow(String[] names, Object[] values, Object current,
                                          View.OnClickListener cl) {
        LinearLayout row = Ui.row();
        row.setPadding(Ui.px(3), Ui.px(3), Ui.px(3), Ui.px(3));
        row.setBackground(Ui.bg(Theme.CARD2, Theme.R_BTN));
        LinearLayout.LayoutParams rp = Ui.lp(-1, -2);
        rp.topMargin = Ui.px(8);
        row.setLayoutParams(rp);
        for (int i = 0; i < names.length; i++) {
            boolean selected = values[i].equals(current);
            TextView b = Ui.center(names[i], Theme.S_NOTE,
                    selected ? Theme.ON_ACC : Theme.TX3,
                    selected ? Theme.W_SEMI : Theme.W_REG);
            b.setBackground(Ui.ripple(selected
                    ? Ui.bg(Theme.ACC, 9)
                    : Ui.bg(Color.TRANSPARENT, 9)));
            b.setOnClickListener(cl);
            b.setTag(values[i]);
            LinearLayout.LayoutParams p = Ui.lp(0, Ui.px(42), 1);
            if (i > 0) p.leftMargin = Ui.px(3);
            row.addView(b, p);
        }
        return row;
    }

    /** 横滑胶囊行：选中值与 tag 相等即高亮，三组筛选共用。 */
    private static HorizontalScrollView chipRow(String[] names, final int[] values, int current,
                                                View.OnClickListener cl) {
        Object[] vals = new Object[values.length];
        for (int i = 0; i < values.length; i++) vals[i] = values[i];
        return chipRow(names, vals, current, cl, false);
    }

    private static HorizontalScrollView chipRow(String[] names, final String[] values, String current,
                                                View.OnClickListener cl, boolean stringTag) {
        Object[] vals = new Object[values.length];
        for (int i = 0; i < values.length; i++) vals[i] = values[i];
        return chipRow(names, vals, current, cl, stringTag);
    }

    private static HorizontalScrollView chipRow(String[] names, final Object[] values, Object current,
                                                View.OnClickListener cl, boolean unused) {
        HorizontalScrollView hs = new HorizontalScrollView(Store.ctx);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout strip = Ui.row();
        for (int i = 0; i < names.length; i++) {
            TextView chip = Ui.chipCompact(names[i], values[i].equals(current), cl);
            chip.setTag(values[i]);
            LinearLayout.LayoutParams cp = Ui.lp(-2, -2);
            cp.rightMargin = Ui.px(6);
            chip.setLayoutParams(cp);
            strip.addView(chip);
        }
        hs.addView(strip, new android.widget.FrameLayout.LayoutParams(-2, -2));
        return hs;
    }

    /** 当前指标对应的序列。容量看总容量，1RM 看 Epley 推测值，最大重量看单次顶重。 */
    private static List<Double> pickSeries(ExStat st) {
        int m = Store.analysisMetric();
        if (st.cardio && m == 0) return st.estSeries;
        return m == 1 ? st.estSeries : m == 2 ? st.maxSeries : st.volSeries;
    }

    private static final class ExStat {
        String name = "";
        /** 三条独立序列：总容量 / Epley 推测 1RM / 单次最大重量。 */
        List<Double> volSeries = new ArrayList<>();
        List<Double> estSeries = new ArrayList<>();
        List<Double> maxSeries = new ArrayList<>();
        List<String> dates = new ArrayList<>();
        double vol;
        int sets;
        String firstDate = "", lastDate = "";
        boolean cardio, bw, assisted;

        double pct() {
            List<Double> s = pickSeries(this);
            if (s.size() < 2) return 0;
            double first = s.get(0), last = s.get(s.size() - 1);
            return first > 0 ? (last - first) / first * 100 : 0;
        }
    }

    private static List<ExStat> exerciseStats(List<JSONObject> sessions) {
        Map<String, ExStat> map = new LinkedHashMap<>();
        for (JSONObject s : sessions) {
            JSONArray es = s.optJSONArray("exercises");
            if (es == null) continue;
            double sessionBodyWeight = Store.sessionBodyWeightKg(s);
            /* 每天每动作：容量、推测 1RM、最大重量。 */
            Map<String, double[]> perDay = new LinkedHashMap<>();
            for (int i = 0; i < es.length(); i++) {
                JSONObject e = es.optJSONObject(i);
                if (e == null) continue;
                String rawName = e.optString("name");
                String name = Store.analysisExerciseKey(rawName);
                JSONArray sets = e.optJSONArray("sets");
                if (sets == null || name.isEmpty()) continue;
                boolean hasMeaningfulSet = false;
                for (int j = 0; j < sets.length(); j++) {
                    JSONObject set = sets.optJSONObject(j);
                    if (set != null && !Store.isWarmupSet(set) && Store.isMeaningfulSet(set)) {
                        hasMeaningfulSet = true;
                        break;
                    }
                }
                if (!hasMeaningfulSet) continue;
                ExStat st = map.get(name);
                if (st == null) {
                    st = new ExStat();
                    st.name = name;
                    st.firstDate = s.optString("date");
                    st.cardio = Store.isCardio(name);
                    st.bw = Store.isBW(rawName);
                    st.assisted = Store.isAssisted(rawName);
                    map.put(name, st);
                }
                double best = 0, top = 0, vol = 0;
                for (int j = 0; j < sets.length(); j++) {
                    JSONObject x = sets.optJSONObject(j);
                    if (x == null || Store.isWarmupSet(x) || !Store.isMeaningfulSet(x)) continue;
                    double w = x.optDouble("weight", 0), r = x.optDouble("reps", 0);
                    st.sets++;
                    double v = Store.setVol(name, x, sessionBodyWeight);
                    vol += v;
                    st.vol += v;
                    double effective = Store.effectiveWeightKg(rawName, w, sessionBodyWeight);
                    double est = st.cardio ? r : (effective > 0 ? effective * (1 + r / 30.0) : r);
                    if (est > best) best = est;
                    if (effective > top) top = effective;
                }
                st.lastDate = s.optString("date");
                double[] day = perDay.get(name);
                if (day == null) perDay.put(name, new double[]{best, top, vol});
                else {
                    day[0] = Math.max(day[0], best);
                    day[1] = Math.max(day[1], top);
                    day[2] += vol;
                }
            }
            for (Map.Entry<String, double[]> en : perDay.entrySet()) {
                ExStat st = map.get(en.getKey());
                if (st == null) continue;
                double[] d = en.getValue();
                st.estSeries.add(d[0]);
                st.maxSeries.add(d[1]);
                st.volSeries.add(d[2]);
                st.dates.add(s.optString("date"));
            }
        }
        return new ArrayList<>(map.values());
    }

    /** Metric changes only reorder cached summaries; they never rescan the full history. */
    private static void sortAnalysisStats(List<ExStat> stats) {
        Collections.sort(stats, (x, y) -> {
            boolean ax = pickSeries(x).size() >= 2, ay = pickSeries(y).size() >= 2;
            if (ax != ay) return ax ? -1 : 1;
            if (ax) {
                int c = Double.compare(y.pct(), x.pct());
                if (c != 0) return c;
            }
            return Integer.compare(y.sets, x.sets);
        });
    }

    private static View statCard(ExStat st, boolean animate) {
        LinearLayout card = Ui.cardPad();
        card.setPadding(Ui.px(14), Ui.px(12), Ui.px(14), Ui.px(11));
        LinearLayout.LayoutParams cardLp = Ui.lp(-1, -2);
        cardLp.bottomMargin = Ui.px(10);
        card.setLayoutParams(cardLp);

        List<Double> series = pickSeries(st);
        boolean tracked = series.size() >= 2;
        double pct = st.pct();
        String latest = series.isEmpty() ? "—" : fmtMetric(series.get(series.size() - 1), st);

        LinearLayout top = Ui.row();
        TextView exerciseTitle = actionNameTag(st.name, 15, 150);
        top.addView(exerciseTitle, Ui.lp(-2, -2));
        top.addView(new Space(Store.ctx), Ui.lp(0, 1, 1));
        final TextView selectedMetric = Ui.tv(latest, Theme.S_HEAD, Theme.TX, Theme.W_SEMI);
        selectedMetric.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        Ui.fitSingleLine(selectedMetric, 10, Theme.S_HEAD);
        top.addView(selectedMetric);
        card.addView(top);

        LinearLayout context = Ui.row();
        context.setGravity(Gravity.CENTER_VERTICAL);
        String change = tracked ? (pct > 0 ? "+" : "") + Math.round(pct) + "%" : "新动作";
        TextView summary = Ui.tv("较首次 " + change,
                Theme.S_NOTE, tracked ? Theme.ACC2 : Theme.TX3, Theme.W_MED);
        context.addView(summary, Ui.lp(0, -2, 1));
        final TextView selectedDate = Ui.tv(st.lastDate.isEmpty() ? "" : Store.dateCN(st.lastDate),
                Theme.S_NOTE, Theme.TX3, Theme.W_REG);
        context.addView(selectedDate);
        LinearLayout.LayoutParams contextLp = Ui.lp(-1, -2);
        contextLp.topMargin = Ui.px(5);
        card.addView(context, contextLp);

        if (tracked) {
            FrameLayout sp = new FrameLayout(Store.ctx);
            sp.setPadding(0, Ui.px(5), 0, 0);
            sp.addView(new Charts.SparkView(series, pct >= 0, (index, value) -> {
                selectedMetric.setText(fmtMetric(value, st));
                if (index >= 0 && index < st.dates.size())
                    selectedDate.setText(Store.dateCN(st.dates.get(index)));
            }, animate), new FrameLayout.LayoutParams(-1, Ui.px(76)));
            card.addView(sp);
        }
        if (!series.isEmpty()) {
            LinearLayout facts = Ui.row();
            facts.setPadding(0, Ui.px(6), 0, 0);
            double best = Collections.max(series);
            facts.addView(analysisFact("首次", fmtMetric(series.get(0), st)), Ui.lp(0, -2, 1));
            View divider1 = new View(Store.ctx);
            divider1.setBackgroundColor(Theme.LINE2);
            facts.addView(divider1, Ui.lp(1, Ui.px(28)));
            facts.addView(analysisFact("最佳", fmtMetric(best, st)), Ui.lp(0, -2, 1));
            View divider2 = new View(Store.ctx);
            divider2.setBackgroundColor(Theme.LINE2);
            facts.addView(divider2, Ui.lp(1, Ui.px(28)));
            facts.addView(analysisFact("训练", series.size() + " 次"), Ui.lp(0, -2, 1));
            card.addView(facts);
        }
        return card;
    }

    private static View analysisFact(String label, String value) {
        LinearLayout cell = Ui.col();
        cell.setGravity(Gravity.CENTER);
        TextView v = Ui.tv(value, Theme.S_NOTE, Theme.TX, Theme.W_SEMI);
        v.setGravity(Gravity.CENTER);
        Ui.fitSingleLine(v, 8, Theme.S_NOTE);
        cell.addView(v);
        TextView l = Ui.tv(label, 10.5f, Theme.TX3, Theme.W_REG);
        l.setGravity(Gravity.CENTER);
        l.setPadding(0, Ui.px(1), 0, 0);
        cell.addView(l);
        return cell;
    }

    private static View metricCell(String label, String value) {
        LinearLayout c = Ui.col();
        c.addView(Ui.tv(value, Theme.S_NOTE, Theme.TX, Theme.W_MED));
        TextView l = Ui.tv(label, Theme.S_NOTE, Theme.TX3, Theme.W_REG);
        l.setPadding(0, Ui.px(2), 0, 0);
        c.addView(l);
        return c;
    }

    private static String changeText(ExStat st) {
        List<Double> series = pickSeries(st);
        if (series.isEmpty()) return "还没有数据";
        String first = fmtMetric(series.get(0), st), last = fmtMetric(series.get(series.size() - 1), st);
        return series.size() < 2 ? "首练 " + first : first + " → " + last;
    }

    /** 数值随指标换单位：容量、推测 1RM、最大有效重量均以 kg 表示。 */
    private static String fmtMetric(double v, ExStat st) {
        int m = Store.analysisMetric();
        if (st.cardio) return m == 2
                ? trim(v) + " " + Store.cardioPrimaryUnit(st.name)
                : trim(v) + " 分";
        if (st.assisted && m != 0) return "有效 " + trim(v) + " kg";
        return trim(v) + " kg";
    }

    private static String trim(double v) {
        return Math.abs(v - Math.rint(v)) < 0.05 ? String.valueOf((long) Math.rint(v))
                : String.format(Locale.US, "%.1f", v);
    }

    private static List<JSONObject> recentSessions(int days) {
        List<JSONObject> out = new ArrayList<>();
        String[] bounds = analysisDateBounds();
        String from = Store.s("fitlog-analysis-start", "");
        String to = Store.s("fitlog-analysis-end", "");
        if (from.isEmpty()) from = Store.addDays(bounds[1], -(days - 1));
        if (to.isEmpty()) to = bounds[1];
        from = clampDate(from, bounds[0], bounds[1]);
        to = clampDate(to, from, bounds[1]);
        for (int i = 0; i < Store.sessions().length(); i++) {
            JSONObject s = Store.sessions().optJSONObject(i);
            if (s != null && s.optString("date").compareTo(from) >= 0
                    && s.optString("date").compareTo(to) <= 0 && Store.setsOf(s) > 0) out.add(s);
        }
        Collections.sort(out, (x, y) -> x.optString("date").compareTo(y.optString("date")));
        return out;
    }

    private static String[] analysisDateBounds() {
        long revision = Store.dataRevision();
        if (analysisBoundsRevision == revision) return analysisBoundsCache.clone();
        String min = "", max = "";
        for (int i = 0; i < Store.sessions().length(); i++) {
            JSONObject s = Store.sessions().optJSONObject(i);
            if (s == null || Store.setsOf(s) <= 0) continue;
            String date = s.optString("date");
            if (date.isEmpty()) continue;
            if (min.isEmpty() || date.compareTo(min) < 0) min = date;
            if (max.isEmpty() || date.compareTo(max) > 0) max = date;
        }
        if (min.isEmpty()) min = Store.today();
        if (max.isEmpty()) max = min;
        analysisBoundsRevision = revision;
        analysisBoundsCache = new String[]{min, max};
        return analysisBoundsCache.clone();
    }

    private static String clampDate(String value, String min, String max) {
        if (value == null || value.isEmpty() || value.compareTo(min) < 0) return min;
        if (value.compareTo(max) > 0) return max;
        return value;
    }

    /* ------------------------------------------------------------------ 体型页 */

    static View body(Activity a) {
        LinearLayout box = Ui.col();
        box.addView(Ui.section("体重"));
        weightBox = Ui.col();
        box.addView(weightBox);
        buildWeight(a);

        box.addView(Ui.section("照片"));
        photoBox = Ui.col();
        box.addView(photoBox);
        buildPhotos(a);
        return box;
    }

    private static void buildWeight(Activity a) {
        if (weightBox == null) return;
        weightBox.removeAllViews();
        JSONArray ws = Store.weights();
        List<JSONObject> all = new ArrayList<>();
        for (int i = 0; i < ws.length(); i++) if (ws.optJSONObject(i) != null) all.add(ws.optJSONObject(i));
        Collections.sort(all, (x, y) -> x.optString("date").compareTo(y.optString("date")));
        JSONObject last = all.isEmpty() ? null : all.get(all.size() - 1);

        String rangeMode = Store.s("fitlog-weight-range-mode", "30");
        String rangeStart = Store.s("fitlog-weight-range-start", "");
        String rangeEnd = Store.s("fitlog-weight-range-end", "");
        List<JSONObject> shown = new ArrayList<>();
        String latestDate = last == null ? Store.today() : last.optString("date");
        String cutoff = "all".equals(rangeMode) || "custom".equals(rangeMode) ? ""
                : Store.addDays(latestDate, -Math.max(1, (int) Store.parseNum(rangeMode, 30)) + 1);
        for (JSONObject w : all) {
            String d = w.optString("date");
            boolean inRange = "all".equals(rangeMode)
                    || ("custom".equals(rangeMode)
                        ? (rangeStart.isEmpty() || d.compareTo(rangeStart) >= 0)
                            && (rangeEnd.isEmpty() || d.compareTo(rangeEnd) <= 0)
                        : d.compareTo(cutoff) >= 0 && d.compareTo(latestDate) <= 0);
            if (inRange) shown.add(w);
        }
        JSONObject displayLast = shown.isEmpty() ? last : shown.get(shown.size() - 1);

        List<Double> vals = new ArrayList<>();
        List<String> labs = new ArrayList<>();
        for (JSONObject w : shown) { vals.add(w.optDouble("weight")); labs.add(Store.mmdd(w.optString("date"))); }

        LinearLayout card = Ui.cardPad();

        LinearLayout reading = Ui.row();
        reading.setGravity(Gravity.CENTER_VERTICAL);
        final TextView selectedWeight;
        if (displayLast == null) {
            selectedWeight = Ui.tv("还没有记录", Theme.S_BODY, Theme.TX2, Theme.W_MED);
            reading.addView(selectedWeight);
        } else {
            selectedWeight = Ui.tv(trimNum(displayLast.optDouble("weight")), Theme.S_TITLE, Theme.TX, Theme.W_SEMI);
            reading.addView(selectedWeight);
            TextView unit = Ui.tv("kg", Theme.S_BODY, Theme.TX3, Theme.W_REG);
            LinearLayout.LayoutParams up = Ui.lp(-2, -2);
            up.leftMargin = Ui.px(5);
            reading.addView(unit, up);
        }
        reading.addView(new Space(Store.ctx), Ui.lp(0, 1, 1));
        TextView history = Ui.mini("管理", v -> Sheets.openWeightManager(a));
        reading.addView(history);
        card.addView(reading);

        final TextView selectedDate = Ui.tv(displayLast == null ? "尚未记录" : Store.dateCN(displayLast.optString("date")),
                Theme.S_NOTE, Theme.TX3, Theme.W_REG);
        selectedDate.setGravity(Gravity.START);
        selectedDate.setPadding(0, Ui.px(4), 0, 0);
        card.addView(selectedDate, Ui.lp(-1, -2));

        if (vals.size() >= 2) {
            LinearLayout chart = Ui.col();
            chart.setPadding(0, Ui.px(8), 0, 0);
            chart.addView(new Charts.LineView(vals, labs, (index, value) -> {
                if (index < 0 || index >= shown.size()) return;
                JSONObject point = shown.get(index);
                selectedDate.setText(Store.dateCN(point.optString("date")));
                selectedWeight.setText(trimNum(value));
            }));
            card.addView(chart);

            View rule = new View(Store.ctx);
            rule.setBackgroundColor(Theme.LINE);
            LinearLayout.LayoutParams ruleLp = Ui.lp(-1, 1);
            ruleLp.topMargin = Ui.px(10);
            card.addView(rule, ruleLp);
            card.addView(weightAnalysis(all));
        }

        weightBox.addView(card, Ui.lp(-1, -2));
        TextView record = Ui.button("记录体重", "acc", v -> openWeightEntry(a));
        LinearLayout.LayoutParams recordLp = Ui.lp(-1, Ui.px(50));
        recordLp.topMargin = Ui.px(Theme.GAP);
        recordLp.bottomMargin = Ui.px(Theme.GAP);
        weightBox.addView(record, recordLp);
    }

    /** 首页只保留入口；体重输入放进底部二级菜单。 */
    private static void openWeightEntry(Activity a) {
        a.getWindow().setSoftInputMode(
                android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
                        | android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        LinearLayout body = Ui.col();
        TextView date = Ui.tv(Store.dateCN(Store.today()), Theme.S_NOTE, Theme.TX3, Theme.W_MED);
        LinearLayout.LayoutParams dateLp = Ui.lp(-1, -2);
        dateLp.bottomMargin = Ui.px(10);
        body.addView(date, dateLp);

        final EditText kg = Ui.input("体重 kg", "", true);
        kg.setBackground(Ui.bgLine(Theme.CARD, Theme.LINE2, Theme.R_BTN));
        kg.setGravity(Gravity.CENTER);
        body.addView(kg, Ui.lp(-1, Ui.px(50)));

        TextView save = Ui.button("保存", "acc", null);
        save.setOnClickListener(v -> {
            double value = Store.parseNum(kg.getText().toString(), 0);
            if (value < 20 || value > 500) {
                App.toast("请输入 20–500 之间的体重");
                return;
            }
            double rounded = Math.round(value * 10) / 10.0;
            putWeight(Store.today(), rounded);
            App.closeSheet();
            buildWeight(a);
            buildPhoto(a);
            App.vibe(8);
        });
        App.openSheet("记录体重", body, save, () -> {
            android.view.inputmethod.InputMethodManager imm =
                    (android.view.inputmethod.InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(kg.getWindowToken(), 0);
            a.getWindow().setSoftInputMode(
                    android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                            | android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        });
        kg.requestFocus();
        kg.postDelayed(() -> {
            android.view.inputmethod.InputMethodManager imm =
                    (android.view.inputmethod.InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(kg, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        }, 220);
    }

    private static View weightAnalysis(List<JSONObject> all) {
        LinearLayout wrap = Ui.col();
        wrap.setPadding(0, Ui.px(6), 0, 0);
        if (all.size() < 2) return wrap;

        LinearLayout strip = Ui.row();
        LinearLayout.LayoutParams sp = Ui.lp(-1, -2);
        sp.topMargin = 0;
        strip.setLayoutParams(sp);
        strip.addView(signedCell(diffSince(all, 7), "近 7 天"), Ui.lp(0, -2, 1));
        View div1 = new View(Store.ctx);
        div1.setBackgroundColor(Theme.LINE2);
        strip.addView(div1, Ui.lp(1, Ui.px(30)));
        strip.addView(signedCell(diffSince(all, 30), "近 30 天"), Ui.lp(0, -2, 1));
        View div2 = new View(Store.ctx);
        div2.setBackgroundColor(Theme.LINE2);
        strip.addView(div2, Ui.lp(1, Ui.px(30)));
        strip.addView(signedCell(diffSince(all, 3650), "累计"), Ui.lp(0, -2, 1));
        wrap.addView(strip);
        return wrap;
    }

    private static LinearLayout signedCell(double diff, String label) {
        LinearLayout cell = Ui.col();
        cell.setGravity(Gravity.CENTER);
        String v = Math.abs(diff) < 0.05 ? "—" : signed(diff) + " kg";
        TextView value = Ui.tv(v, Theme.S_BODY, Math.abs(diff) < 0.05 ? Theme.TX3 : Theme.TX, Theme.W_SEMI);
        value.setGravity(Gravity.CENTER);
        Ui.tabular(value);
        cell.addView(value);
        TextView l = Ui.tv(label, Theme.S_NOTE, Theme.TX3, Theme.W_REG);
        l.setGravity(Gravity.CENTER);
        l.setPadding(0, Ui.px(2), 0, 0);
        cell.addView(l);
        return cell;
    }

    /** 与"最近一条之前 N 天"的记录比较。 */
    private static double diffSince(List<JSONObject> all, int days) {
        if (all.size() < 2) return 0;
        JSONObject last = all.get(all.size() - 1);
        double target = last.optDouble("weight");
        String cut = Store.addDays(last.optString("date"), -days);
        JSONObject base = null;
        for (JSONObject w : all) {
            if (w.optString("date").compareTo(cut) <= 0) base = w;
            else break;
        }
        if (base == null) base = all.get(0);
        double d = target - base.optDouble("weight");
        return Math.round(d * 10) / 10.0;
    }

    private static String signed(double v) {
        if (Math.abs(v) < 0.05) return "0";
        return (v > 0 ? "+" : "") + trimNum(v);
    }

    private static void buildPhotos(Activity a) {
        if (photoBox == null) return;
        photoBox.removeAllViews();
        JSONArray raw = Store.photos();
        List<JSONObject> all = new ArrayList<>();
        for (int i = 0; i < raw.length(); i++) if (raw.optJSONObject(i) != null) all.add(raw.optJSONObject(i));
        Collections.sort(all, (x, y) -> y.optString("date").compareTo(x.optString("date")));

        if (all.isEmpty()) {
            LinearLayout empty = Ui.col();
            empty.setBackground(Ui.bgLine(Theme.CARD, Theme.LINE, 20));
            empty.setPadding(Ui.px(18), Ui.px(14), Ui.px(18), Ui.px(14));
            empty.addView(photoHeader(a, all));
            photoBox.addView(empty);
            photoBox.addView(photoImportButton());
            return;
        }

        LinearLayout card = Ui.card();
        card.setPadding(Ui.px(8), Ui.px(8), Ui.px(8), Ui.px(4));
        card.addView(photoHeader(a, all));
        GridLayout grid = new GridLayout(Store.ctx);
        grid.setColumnCount(3);
        for (int i = 0; i < all.size(); i++) {
            final int index = i;
            LinearLayout cell = photoCell(all.get(i));
            cell.setOnClickListener(v -> Sheets.openViewer(Store.ctx, all, index));
            GridLayout.LayoutParams gp = new GridLayout.LayoutParams();
            gp.width = 0;
            gp.height = Ui.px(122);
            gp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            gp.setMargins(Ui.px(4), Ui.px(4), Ui.px(4), Ui.px(4));
            grid.addView(cell, gp);
        }
        card.addView(grid);
        TextView foot = Ui.tv("点开可以浏览与删除", 10.5f, Theme.TX3);
        foot.setPadding(Ui.px(8), Ui.px(6), 0, Ui.px(8));
        card.addView(foot);
        photoBox.addView(card, Ui.lp(-1, -2));
        photoBox.addView(photoImportButton());
    }

    private static View photoHeader(Activity a, List<JSONObject> all) {
        LinearLayout header = Ui.col();
        LinearLayout reading = Ui.row();
        reading.setGravity(Gravity.CENTER_VERTICAL);
        if (all.isEmpty()) {
            reading.addView(Ui.tv("还没有记录", Theme.S_BODY, Theme.TX2, Theme.W_MED));
        } else {
            reading.addView(Ui.tv(String.valueOf(all.size()), Theme.S_TITLE, Theme.TX, Theme.W_SEMI));
            TextView unit = Ui.tv("张", Theme.S_BODY, Theme.TX3, Theme.W_REG);
            LinearLayout.LayoutParams unitLp = Ui.lp(-2, -2);
            unitLp.leftMargin = Ui.px(5);
            reading.addView(unit, unitLp);
        }
        reading.addView(new Space(Store.ctx), Ui.lp(0, 1, 1));
        reading.addView(Ui.mini("管理", v -> Sheets.openPhotoManager(a)));
        header.addView(reading);
        TextView date = Ui.tv(all.isEmpty() ? "尚未记录" : Store.dateCN(all.get(0).optString("date")),
                Theme.S_NOTE, Theme.TX3, Theme.W_REG);
        date.setPadding(0, Ui.px(4), 0, Ui.px(4));
        header.addView(date);
        header.setPadding(Ui.px(8), Ui.px(4), Ui.px(8), Ui.px(4));
        return header;
    }

    private static View photoImportButton() {
        TextView addPhoto = Ui.button("添加照片", "acc", null);
        addPhoto.setOnClickListener(v -> App.pickImage(101));
        LinearLayout.LayoutParams p = Ui.lp(-1, Ui.px(50));
        p.topMargin = Ui.px(Theme.GAP);
        addPhoto.setLayoutParams(p);
        return addPhoto;
    }

    private static void buildPhoto(Activity a) { buildPhotos(a); }

    /** 体重 / 照片改动后只重绘这一块，不重建整页。 */
    static void refreshBody(Activity a) {
        buildWeight(a);
        buildPhotos(a);
    }

    private static LinearLayout photoCell(JSONObject p) {
        LinearLayout cell = new LinearLayout(Store.ctx);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setBackground(Ui.bg(Theme.CARD2, 12));
        cell.setClipToOutline(true);
        ImageView img = new ImageView(Store.ctx);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        img.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1));
        PhotoLoader.load(img, p, 320);
        cell.addView(img);
        TextView t = Ui.center(Store.mmdd(p.optString("date")), 10, Theme.TX3);
        t.setPadding(0, Ui.px(4), 0, Ui.px(4));
        cell.addView(t);
        return cell;
    }

    private static void putWeight(String date, double weight) {
        JSONArray ws = Store.weights();
        for (int i = ws.length() - 1; i >= 0; i--) {
            JSONObject w = ws.optJSONObject(i);
            if (w != null && date.equals(w.optString("date"))) ws.remove(i);
        }
        JSONObject n = new JSONObject();
        try { n.put("date", date); n.put("weight", weight); } catch (Exception ignored) {}
        ws.put(n);
        Store.save();

    }

    private static String trimNum(double value) {
        return Math.abs(value - Math.rint(value)) < 0.001
                ? String.valueOf((long) Math.rint(value))
                : String.format(Locale.US, "%.1f", value);
    }

    /* ------------------------------------------------------------------ 设置页 */

    static View me(Activity a) {
        LinearLayout box = Ui.col();

        box.addView(Ui.section("外观"));
        box.addView(lookCard(a));

        box.addView(Ui.section("训练"));
        box.addView(settingsCard(settingsGroupRows(a, new String[][]{
                {"lib", "动作库", Store.catalogCount() + " 个动作", "list"},
                {"groups", "动作组", Store.groups().length() + " 组", "layers"},
                {"defsets", "默认训练组数", "常用 " + Store.defaultSets() + " 组 · 首次 " + Store.firstUseSets() + " 组", "layers"},
                {"rest", "休息时长", restText(), "timer"},
                {"states", "训练状态", Store.states().size() + " 个可选", "bell"},
                {"bodyweight", "计算参考体重", "无体重记录时用于容量与热量估算 · "
                        + (int) Store.bodyWeightKg() + " kg", "body"}
        })));

        box.addView(Ui.section("提醒与反馈"));
        box.addView(feedbackCard(a));

        box.addView(Ui.section("数据"));
        LinearLayout dataCard = settingsCard(settingsGroupRows(a, new String[][]{
                {"exp", "导出备份", "压缩包：训练 + 体重 + 照片", "upArrow"},
                {"imp", "导入备份", "从 zip / json 恢复或合并", "downArrow"},
                {"del", "清空所有数据", "不可恢复，建议先导出", "trash"}
        }));
        box.addView(dataCard);

        box.addView(Ui.section("关于", "FitLog " + Store.appVersion(), null, null));
        box.addView(settingsCard(settingsGroupRows(a, new String[][]{
                {"help", "使用说明", "训练、记录与备份", "book"},
        })));
        TextView foot = Ui.center("FitLog " + Store.appVersion() + " · by N0MoreToSay", 11, Theme.TX3);
        foot.setPadding(0, Ui.px(18), 0, Ui.px(6));
        box.addView(foot);
        return box;
    }

    private static View lookCard(Activity a) {
        LinearLayout card = Ui.cardPad();
        card.setPadding(Ui.px(16), Ui.px(14), Ui.px(16), Ui.px(16));
        LinearLayout themeLine = appearanceButtonLine("主题",
                new String[]{"跟随系统", "浅色", "深色"},
                new String[]{"auto", "light", "dark"}, Theme.MODE, value -> {
                    Store.setS("theme", value);
                    recreateAppearance(a);
                });
        card.addView(themeLine, Ui.lp(-1, Ui.px(40)));

        String font = Store.s("fitlog-font", "system");
        LinearLayout fontLine = Ui.row();
        fontLine.setGravity(Gravity.CENTER_VERTICAL);
        fontLine.addView(Ui.tv("字体", Theme.S_NOTE, Theme.TX2, Theme.W_SEMI), Ui.lp(Ui.px(44), -2));
        LinearLayout fontChoices = Ui.row();
        fontLine.addView(fontChoices, Ui.lp(0, Ui.px(40), 1));
        String[] fontNames = {"系统", "无衬线", "衬线", "紧凑", "等宽"};
        String[] fontValues = {"system", "sans", "serif", "condensed", "mono"};
        for (int i = 0; i < fontNames.length; i++) {
            final String value = fontValues[i];
            boolean on = value.equals(font);
            TextView item = Ui.center(fontNames[i], 10.5f, on ? Theme.ON_ACC : Theme.TX2,
                    on ? Theme.W_SEMI : Theme.W_MED);
            item.setBackground(Ui.ripple(Ui.bg(on ? Theme.ACC : Theme.CARD2, Theme.R_BTN)));
            item.setOnClickListener(v -> {
                Store.setS("fitlog-font", value);
                recreateAppearance(a);
            });
            LinearLayout.LayoutParams itemLp = Ui.lp(0, -1, 1);
            if (i > 0) itemLp.leftMargin = Ui.px(4);
            fontChoices.addView(item, itemLp);
        }
        boolean customFontOn = "custom".equals(font);
        FrameLayout customFont = new FrameLayout(Store.ctx);
        customFont.setContentDescription("选择自定义字体");
        customFont.setBackground(Ui.ripple(Ui.bg(customFontOn ? Theme.ACC : Theme.CARD2, Theme.R_BTN)));
        customFont.addView(IconView.make(customFontOn ? "check" : "plus", 17,
                        customFontOn ? Theme.ON_ACC : Theme.TX2),
                new FrameLayout.LayoutParams(Ui.px(20), Ui.px(20), Gravity.CENTER));
        customFont.setOnClickListener(v -> App.pickFont(103));
        if (android.os.Build.VERSION.SDK_INT >= 26) customFont.setTooltipText("选择自定义字体");
        LinearLayout.LayoutParams customFontLp = Ui.lp(0, -1, 1);
        customFontLp.leftMargin = Ui.px(4);
        fontChoices.addView(customFont, customFontLp);
        LinearLayout.LayoutParams fontLp = Ui.lp(-1, Ui.px(40));
        fontLp.topMargin = Ui.px(10);
        card.addView(fontLine, fontLp);

        String customHex = Store.s("accent_custom", "#207559");
        int[] colors = Theme.swatches();
        int[] shown = {0, 1, 2, 5, 7};
        LinearLayout colorLine = Ui.row();
        colorLine.setGravity(Gravity.CENTER_VERTICAL);
        colorLine.addView(Ui.tv("颜色", Theme.S_NOTE, Theme.TX2, Theme.W_SEMI), Ui.lp(Ui.px(44), -2));
        LinearLayout palette = Ui.row();
        palette.setGravity(Gravity.CENTER_VERTICAL);
        colorLine.addView(palette, Ui.lp(0, Ui.px(40), 1));
        for (int pos = 0; pos < shown.length; pos++) {
            int i = shown[pos];
            final String id = Theme.ACCENT_IDS[i];
            View swatch = Ui.accentSwatch(colors[i], id.equals(Theme.ACCENT), Theme.ACCENT_NAMES[i]);
            swatch.setOnClickListener(v -> {
                Store.setS("accent", id);
                recreateAppearance(a);
            });
            LinearLayout.LayoutParams swatchLp = Ui.lp(0, Ui.px(40), 1);
            if (pos > 0) swatchLp.leftMargin = Ui.px(4);
            palette.addView(swatch, swatchLp);
        }
        boolean customColorOn = "custom".equals(Theme.ACCENT);
        FrameLayout customButton = new FrameLayout(Store.ctx);
        customButton.setContentDescription("自定义颜色");
        customButton.setBackground(Ui.ripple(Ui.bg(customColorOn ? Theme.ACC : Theme.CARD2, Theme.R_BTN)));
        customButton.addView(IconView.make(customColorOn ? "check" : "plus", 17,
                        customColorOn ? Theme.ON_ACC : Theme.TX2),
                new FrameLayout.LayoutParams(Ui.px(20), Ui.px(20), Gravity.CENTER));
        customButton.setOnClickListener(v -> openAccentPalette(a, customHex));
        if (android.os.Build.VERSION.SDK_INT >= 26) customButton.setTooltipText("自定义颜色");
        LinearLayout.LayoutParams customLp = Ui.lp(0, Ui.px(40), 1);
        customLp.leftMargin = Ui.px(4);
        palette.addView(customButton, customLp);
        LinearLayout.LayoutParams colorLp = Ui.lp(-1, Ui.px(40));
        colorLp.topMargin = Ui.px(10);
        card.addView(colorLine, colorLp);
        return card;
    }

    private static void openAccentPalette(Activity a, String currentHex) {
        LinearLayout body = Ui.col();
        final int[] picked = new int[]{Color.parseColor(currentHex)};
        final EditText hex = Ui.input("HEX，例如 #21A36D", currentHex, false);
        TextView note = Ui.tv("拖动圆点选择色相与饱和度", Theme.S_NOTE, Theme.TX3, Theme.W_REG);
        note.setPadding(0, 0, 0, Ui.px(8));
        body.addView(note);
        body.addView(Ui.accentPalette(picked[0], color -> {
            picked[0] = color;
            hex.setText(String.format(Locale.US, "#%06X", color & 0xFFFFFF));
            hex.setSelection(hex.length());
        }));
        LinearLayout.LayoutParams hp = Ui.lp(-1, Ui.px(46));
        hp.topMargin = Ui.px(10);
        body.addView(hex, hp);
        final android.app.Dialog[] ref = new android.app.Dialog[1];
        ref[0] = App.dialog("自定义强调色", body, "应用", "acc", () -> {
            String value = hex.getText().toString().trim().toUpperCase(Locale.US);
            if (!value.startsWith("#")) value = "#" + value;
            if (!value.matches("#[0-9A-F]{6}")) { App.toast("请输入 6 位 HEX 颜色"); return; }
            ref[0].dismiss();
            Store.setS("accent_custom", value);
            Store.setS("accent", "custom");
            recreateAppearance(a);
        });
    }

    private interface AppearancePick { void onPick(String value); }

    private static LinearLayout appearanceButtonLine(String label, String[] names, String[] values,
                                                     String current, AppearancePick pick) {
        LinearLayout row = Ui.row();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(Ui.tv(label, Theme.S_NOTE, Theme.TX2, Theme.W_SEMI), Ui.lp(Ui.px(44), -2));
        LinearLayout choices = Ui.row();
        row.addView(choices, Ui.lp(0, Ui.px(40), 1));
        for (int i = 0; i < names.length; i++) {
            final String value = values[i];
            boolean on = value.equals(current);
            TextView item = Ui.center(names[i], Theme.S_NOTE, on ? Theme.ON_ACC : Theme.TX2,
                    on ? Theme.W_SEMI : Theme.W_MED);
            item.setBackground(Ui.ripple(Ui.bg(on ? Theme.ACC : Theme.CARD2, Theme.R_BTN)));
            item.setContentDescription(label + "：" + names[i]);
            item.setOnClickListener(v -> pick.onPick(value));
            LinearLayout.LayoutParams lp = Ui.lp(0, -1, 1);
            if (i > 0) lp.leftMargin = Ui.px(6);
            choices.addView(item, lp);
        }
        return row;
    }

    private static void recreateAppearance(Activity a) {
        if (!Store.saveNow()) return;
        Store.setI("fitlog-recreate-tab", 4);
        Ui.applyFont();
        Theme.apply(a);
        a.recreate();
    }

    private static String analysisLabel() {
        int d = Store.analysisDays();
        return d == 30 ? "30 天" : d == 90 ? "90 天" : d == 180 ? "半年" : d + " 天";
    }

    /** 设置项改完后只更新对应行的副标题，不重建整页。 */
    static void updateSettingRows() {
        Ui.setRowSub(analysisRow, analysisLabel());
    }

    private static View feedbackCard(Activity a) {
        LinearLayout card = Ui.card();
        String[][] opts = {
                {"auto_rest", "自动开始休息", "勾选一组就按当前档位倒计时", "timer"},
                {"float", "休息时长可切换", "休息条里直接换时长", "settings"},
                {"vib", "震动", "开始、结束、倒计时都有反馈", "vibrate"},
                {"sound", "提示音", "休息结束响铃", "bell"}
        };
        for (int i = 0; i < opts.length; i++) {
            final String key = opts[i][0];
            if (i > 0) card.addView(Ui.divider(16));
            card.addView(Ui.switchRow(opts[i][1], null, opts[i][3], Store.optOn(key), on -> {
                Store.setOpt(key, on);
                App.syncRemind();
                App.vibe(6);
                if ("sound".equals(key)) {
                    if (on) App.bell(Store.bellName());
                }
            }));
            if ("sound".equals(key)) {
                card.addView(Ui.divider(16));
                card.addView(Ui.settingsRow("提示音类型", null, "bell",
                        v -> Sheets.openSetting(a, "feedback"), false));
            }
        }
        return card;
    }

    private static String restText() {
        JSONArray a = Store.restPresets(); StringBuilder b = new StringBuilder();
        for (int i = 0; i < a.length(); i++) { if (i > 0) b.append(" / "); b.append(a.optInt(i)); }
        return b + " 秒";
    }

    private static LinearLayout settingsGroupRows(Activity a, String[][] rows) {
        LinearLayout r = Ui.col();
        for (int i = 0; i < rows.length; i++) {
            String[] row = rows[i];
            if (i > 0) r.addView(Ui.divider(16));
            r.addView(Ui.settingsRow(row[1], null, row[3], v -> Sheets.openSetting(a, row[0]), "del".equals(row[0])));
        }
        return r;
    }

    private static LinearLayout settingsCard(LinearLayout rows) {
        LinearLayout card = Ui.card();
        card.addView(rows);
        return card;
    }
}
