package com.fitlog.n0moretosay;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.Set;

/** 弹层与卡片：动作选择、记录编辑、分析图表、照片、设置与备份。 */
final class Sheets {
    private static final String[] WD = {"周日", "周一", "周二", "周三", "周四", "周五", "周六"};
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final Map<String, Integer> POPULAR_EXERCISE_RANK = popularExerciseRank();

    private interface Action { void run(); }
    private interface Metric { double value(JSONObject s); }
    private interface ExCallback { void ok(String name, String cat, String eq, String loadMode); }

    private static Map<String, Integer> popularExerciseRank() {
        String[] names = {
                "杠铃卧推", "杠铃深蹲", "硬拉", "引体向上", "俯卧撑", "哑铃卧推",
                "上斜杠铃卧推", "宽握高位下拉", "坐姿划船", "单臂哑铃划船",
                "哑铃肩推", "杠铃推举", "哑铃侧平举", "杠铃弯举", "哑铃弯举",
                "三头下压", "窄距杠铃卧推", "罗马尼亚硬拉", "45度腿举", "腿屈伸", "坐姿腿弯举",
                "保加利亚分腿蹲", "臀推", "高脚杯深蹲", "箭步走", "哑铃飞鸟",
                "蝴蝶机夹胸", "双杠臂屈伸", "直臂下压", "绳索面拉", "史密斯深蹲",
                "哈克深蹲", "站姿提踵", "锤式弯举", "仰卧杠铃臂屈伸",
                "过顶臂屈伸", "平板支撑", "卷腹", "健腹轮", "跑步机快走",
                "跑步机慢跑", "户外跑", "动感单车", "椭圆机", "划船机", "跳绳", "泳池游泳"
        };
        Map<String, Integer> out = new HashMap<>();
        for (int i = 0; i < names.length; i++) out.put(names[i], i);
        return out;
    }

    // ---------------------------------------------------------------- 通用小工具

    private static JSONObject copy(JSONObject o) {
        if (o == null) return new JSONObject();
        try { return new JSONObject(o.toString()); }
        catch (Exception e) { return new JSONObject(); }
    }

    private static TextView pill(String text, int fg, int bg) {
        TextView t = Ui.center(text, 11.5f, fg, true);
        t.setBackground(Ui.bg(bg, 14));
        t.setPadding(Ui.px(9), Ui.px(3), Ui.px(9), Ui.px(3));
        return t;
    }

    private static View icon(String name, int color, String description) {
        View v = IconView.make(name, 16, color);
        v.setLayoutParams(Ui.lp(Ui.px(48), Ui.px(48)));
        v.setContentDescription(description);
        if (android.os.Build.VERSION.SDK_INT >= 26) v.setTooltipText(description);
        return v;
    }

    private static void wrap(LinearLayout parent, List<View> items, int perRow) {
        parent.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < items.size(); i += perRow) {
            LinearLayout r = Ui.row();
            r.setPadding(0, Ui.px(3), 0, Ui.px(3));
            int count = Math.min(perRow, items.size() - i);
            for (int offset = 0; offset < count; offset++) {
                int j = i + offset;
                View v = items.get(j);
                LinearLayout.LayoutParams p = Ui.lp(0, -2, 1);
                if (offset > 0) p.leftMargin = Ui.px(6);
                r.addView(v, p);
            }
            for (int j = count; j < perRow; j++) {
                android.widget.Space blank = new android.widget.Space(Store.ctx);
                LinearLayout.LayoutParams p = Ui.lp(0, 1, 1);
                if (j > 0) p.leftMargin = Ui.px(6);
                r.addView(blank, p);
            }
            parent.addView(r);
        }
    }

    private static int groupSetCount(JSONArray items) {
        int sets = 0;
        if (items == null) return 0;
        for (int i = 0; i < items.length(); i++) {
            JSONObject exercise = items.optJSONObject(i);
            JSONArray exerciseSets = exercise == null ? null : exercise.optJSONArray("sets");
            if (exerciseSets != null) sets += exerciseSets.length();
        }
        return sets;
    }

    private static String exerciseNames(JSONArray items) {
        if (items == null || items.length() == 0) return "还没有动作";
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < items.length(); i++) {
            JSONObject exercise = items.optJSONObject(i);
            String name = exercise == null ? "" : exercise.optString("name");
            if (name.isEmpty()) continue;
            if (text.length() > 0) text.append("、");
            text.append(name);
        }
        return text.length() == 0 ? "还没有动作" : text.toString();
    }

    /** 添加动作与设置页共用同一套动作组卡片。 */
    private static LinearLayout groupCard(JSONObject group, boolean management,
                                          View.OnClickListener open, View.OnClickListener remove) {
        JSONArray items = group == null ? null : group.optJSONArray("items");
        LinearLayout card = Ui.col();
        card.setBackground(Ui.ripple(Ui.bg(Theme.CARD2, 16)));
        LinearLayout.LayoutParams cardParams = Ui.lp(-1, -2);
        cardParams.bottomMargin = Ui.px(6);
        card.setLayoutParams(cardParams);
        LinearLayout row = Ui.row();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.px(16), Ui.px(12), Ui.px(10), Ui.px(12));
        row.setMinimumHeight(Ui.px(68));

        LinearLayout copy = Ui.col();
        copy.setLayoutParams(Ui.lp(0, -2, 1));
        copy.addView(Ui.tv(group == null ? "未命名动作组" : group.optString("name", "未命名动作组"),
                Theme.S_BODY, Theme.TX, Theme.W_SEMI));
        TextView names = Ui.tv(exerciseNames(items), Theme.S_NOTE, Theme.TX3, Theme.W_REG);
        names.setMaxLines(2);
        names.setEllipsize(android.text.TextUtils.TruncateAt.END);
        names.setPadding(0, Ui.px(4), Ui.px(10), 0);
        copy.addView(names);
        row.addView(copy);

        String count = (items == null ? 0 : items.length()) + " 动作";
        int sets = groupSetCount(items);
        if (sets > 0) count += "\n" + sets + " 组";
        TextView amount = Ui.center(count, Theme.S_NOTE, Theme.TX2, Theme.W_MED);
        amount.setGravity(Gravity.CENTER);
        amount.setMinWidth(Ui.px(48));
        row.addView(amount);

        if (management) {
            View delete = Ui.iconButton("trash", Theme.DANGER, 0, 36, "删除动作组", remove);
            LinearLayout.LayoutParams dp = Ui.lp(Ui.px(36), Ui.px(36));
            dp.leftMargin = Ui.px(6);
            row.addView(delete, dp);
        } else {
            View arrow = IconView.make("forward", 15, Theme.TX3);
            LinearLayout.LayoutParams ap = Ui.lp(Ui.px(24), Ui.px(32));
            ap.leftMargin = Ui.px(4);
            row.addView(arrow, ap);
        }
        if (open != null) row.setOnClickListener(open);
        card.addView(row);
        return card;
    }

    private static List<View> chips(String[] labels, String selected, View.OnClickListener cl) {
        List<View> out = new ArrayList<>();
        for (String s : labels) out.add(Ui.chip(s, s.equals(selected), cl));
        return out;
    }

    /** 固定高度的等宽选项，避免器械名称字数不同导致矩形高低不一。 */
    private static List<View> fixedChoices(String[] labels, String selected, View.OnClickListener cl) {
        List<View> out = new ArrayList<>();
        for (String label : labels) {
            boolean on = label.equals(selected);
            TextView choice = Ui.center(label, Theme.S_NOTE, on ? Theme.ACC2 : Theme.TX2, on);
            choice.setMinHeight(Ui.px(42));
            choice.setMaxHeight(Ui.px(42));
            choice.setSingleLine(true);
            choice.setPadding(Ui.px(5), 0, Ui.px(5), 0);
            choice.setBackground(Ui.ripple(on
                    ? Ui.bg(Theme.ACC_BG, Theme.R_BTN)
                    : Ui.bgLine(android.graphics.Color.TRANSPARENT, Theme.LINE, Theme.R_BTN)));
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                choice.setAutoSizeTextTypeUniformWithConfiguration(10, 13, 1,
                        android.util.TypedValue.COMPLEX_UNIT_SP);
            }
            if (cl != null) choice.setOnClickListener(cl);
            out.add(choice);
        }
        return out;
    }

    private static View chipStrip(List<View> items) {
        HorizontalScrollView scroll = new HorizontalScrollView(Store.ctx);
        scroll.setHorizontalScrollBarEnabled(false); scroll.setFillViewport(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout row = Ui.row(); row.setPadding(0, Ui.px(3), Ui.px(4), Ui.px(3));
        for (int i = 0; i < items.size(); i++) {
            View item = items.get(i);
            LinearLayout.LayoutParams p = Ui.lp(-2, -2);
            if (i > 0) p.leftMargin = Ui.px(7);
            row.addView(item, p);
        }
        scroll.addView(row, new HorizontalScrollView.LayoutParams(-2, -2));
        return scroll;
    }

    private static View filterRow(String label, List<View> items) {
        LinearLayout row = Ui.row();
        TextView title = Ui.tv(label, 12, Theme.TX3, true);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setMinWidth(Ui.px(48));
        row.addView(title, Ui.lp(Ui.px(56), Ui.px(48)));
        View strip = chipStrip(items);
        row.addView(strip, Ui.lp(0, Ui.px(48), 1));
        return row;
    }

    private static LinearLayout rowRight(View left, View right) {
        LinearLayout r = Ui.row();
        r.addView(left);
        LinearLayout.LayoutParams p = Ui.lp(0, -2, 1); p.gravity = Gravity.END;
        if (right instanceof TextView) ((TextView) right).setGravity(Gravity.END);
        right.setLayoutParams(p); r.addView(right);
        return r;
    }

    private static View statRow(String k, String v) { return Ui.kvRow(k, v); }

    private static TextView fieldLabel(String text) {
        TextView t = Ui.tv(text, 11.5f, Theme.TX3, true);
        t.setPadding(0, Ui.px(14), 0, Ui.px(8));
        return t;
    }

    private static View barRow(String label, String right, double pct, int color) {
        LinearLayout box = Ui.col(); box.setPadding(0, Ui.px(5), 0, Ui.px(5));
        box.addView(rowRight(Ui.tv(label, 12.5f, Theme.TX2), Ui.tv(right, 12.5f, Theme.TX, true)));
        LinearLayout track = Ui.row();
        track.setBackground(Ui.bg(Theme.CARD3, 4));
        track.setLayoutParams(Ui.lp(-1, Ui.px(7)));
        View fill = new View(Store.ctx);
        fill.setBackground(Ui.bg(color, 4));
        fill.setLayoutParams(Ui.lp(0, Ui.px(7), (float) Math.max(0.5, Math.min(100, pct))));
        track.addView(fill);
        View rest = new View(Store.ctx);
        rest.setLayoutParams(Ui.lp(0, Ui.px(7), (float) Math.max(0, 100 - pct)));
        track.addView(rest);
        box.addView(track);
        return box;
    }

    private static View progRow(String name, String sub, String right, boolean neg) {
        LinearLayout r = Ui.row(); r.setPadding(0, Ui.px(8), 0, Ui.px(8));
        LinearLayout t = Ui.col();
        t.addView(Ui.tv(name, 13.5f, Theme.TX, true));
        t.addView(Ui.tv(sub, 11.5f, Theme.TX3));
        t.setLayoutParams(Ui.lp(0, -2, 1)); r.addView(t);
        TextView v = Ui.tv(right, 13, neg ? Theme.DANGER : Theme.ACC, true);
        r.addView(v);
        return r;
    }

    private static LinearLayout metricCard(String title, String metric, View body) {
        LinearLayout c = Ui.card();
        LinearLayout head = Ui.col(); head.setPadding(Ui.px(18), Ui.px(16), Ui.px(18), Ui.px(8));
        head.addView(Ui.tv(title, 13, Theme.TX2, true));
        TextView value = Ui.tv(metric, 23, Theme.TX, true); value.setPadding(0, Ui.px(2), 0, 0); head.addView(value);
        c.addView(head);
        LinearLayout b = Ui.col(); b.setPadding(Ui.px(18), 0, Ui.px(18), Ui.px(16));
        b.addView(body); c.addView(b);
        return c;
    }

    private static LinearLayout emptyCard(String title, String metric, String msg) {
        LinearLayout b = Ui.col();
        TextView t = Ui.center(msg, 13, Theme.TX3, false);
        t.setPadding(0, Ui.px(24), 0, Ui.px(24)); b.addView(t);
        return metricCard(title, metric, b);
    }

    private static String mondayOf(String date) {
        Calendar c = Calendar.getInstance();
        c.setTime(Store.parseDate(date));
        int wd = c.get(Calendar.DAY_OF_WEEK);
        c.add(Calendar.DATE, -(wd == Calendar.SUNDAY ? 6 : wd - Calendar.MONDAY));
        return Store.ymd(c.getTime());
    }

    private static int rangeWeeks(List<JSONObject> ss) {
        if (App.trendDays == 30) return 5;
        if (App.trendDays == 90) return 13;
        if (ss == null || ss.isEmpty()) return 13;
        String first = Store.today();
        for (JSONObject s : ss) {
            String d = s == null ? null : s.optString("date");
            if (d != null && !d.isEmpty() && d.compareTo(first) < 0) first = d;
        }
        int days = Math.max(1, (int) Math.round((Store.parseDate(Store.today()).getTime()
                - Store.parseDate(first).getTime()) / 86400000.0)) + 1;
        return Math.max(5, Math.min(260, (int) Math.ceil(days / 7.0) + 1));
    }

    private static final class Buckets {
        final List<Double> vals = new ArrayList<>();
        final List<String> labs = new ArrayList<>();
        int merged;
        double sum, top;
    }

    private static Buckets weekBuckets(List<JSONObject> ss, Metric m) {
        Buckets b = new Buckets();
        Map<String, Double> map = new HashMap<>();
        for (JSONObject s : ss) {
            if (s == null) continue;
            double v = m.value(s);
            String k = mondayOf(s.optString("date"));
            map.put(k, (map.containsKey(k) ? map.get(k) : 0) + v);
            b.sum += v;
        }
        int n = rangeWeeks(ss);
        int step = n > 20 ? (int) Math.ceil(n / 16.0) : 1;
        b.merged = step > 1 ? step : 0;
        String mon = mondayOf(Store.today());
        for (int i = n - 1; i >= 0; i -= step) {
            double val = 0; int cnt = 0; String label = "";
            for (int j = 0; j < step && i - j >= 0; j++) {
                String k = Store.addDays(mon, -(i - j) * 7);
                val += map.containsKey(k) ? map.get(k) : 0;
                cnt++;
                if (j == 0) label = Store.mmdd(k);
            }
            double avg = Math.round(val / Math.max(1, cnt));
            b.vals.add(avg); b.labs.add(label);
            if (avg > b.top) b.top = avg;
        }
        return b;
    }

    private static LinearLayout weekCard(String title, String metric, List<JSONObject> ss,
                                         Metric m, String caption, String unit, boolean tri) {
        if (ss == null || ss.isEmpty()) return emptyCard(title, "—", "这段时间还没有训练");
        Buckets b = weekBuckets(ss, m);
        LinearLayout body = Ui.col();
        body.addView(new Charts.BarView(b.vals, b.labs, unit));
        if (tri) {
            int avg = (int) Math.round(b.sum / Math.max(1, rangeWeeks(ss)));
            body.addView(statRow("平均每周", avg + " " + unit));
            body.addView(statRow(b.merged > 0 ? "区间最高" : "单周最多", (int) b.top + " " + unit));
            body.addView(statRow("共", Store.nf(b.sum) + " " + unit));
        } else {
            TextView t = Ui.center(caption, 11.5f, Theme.TX3, false);
            t.setPadding(0, Ui.px(8), 0, 0); body.addView(t);
        }
        return metricCard(title, metric, body);
    }

    // ---------------------------------------------------------------- 动作选择与新建

    private static JSONArray seedSets(String name) {
        JSONArray last = null;
        boolean usedBefore = false;
        String canonicalName = Store.canonicalExercise(name);
        JSONArray ss = Store.sessions();
        for (int i = ss.length() - 1; i >= 0; i--) {
            JSONObject s = ss.optJSONObject(i);
            if (s == null) continue;
            JSONArray es = s.optJSONArray("exercises");
            if (es == null) continue;
            for (int j = 0; j < es.length(); j++) {
                JSONObject e = es.optJSONObject(j);
                if (e != null && canonicalName.equals(Store.canonicalExercise(e.optString("name")))) {
                    usedBefore = true;
                    JSONArray sets = e.optJSONArray("sets");
                    if (last == null && !Store.today().equals(s.optString("date"))
                            && sets != null && sets.length() > 0) last = sets;
                    break;
                }
            }
        }
        JSONArray out = new JSONArray();
        int n = Store.isCardio(name) ? 1 : Math.max(1,
                usedBefore ? Store.defaultSets() : Store.firstUseSets());
        for (int i = 0; i < n; i++) {
            JSONObject src = last == null ? null : last.optJSONObject(Math.min(i, last.length() - 1));
            JSONObject x = new JSONObject();
            try {
                x.put("id", Store.newId());
                x.put("order", i + 1);
                x.put("created_at_ms", System.currentTimeMillis());
                x.put("weight", src == null ? 0 : src.optDouble("weight", 0));
                x.put("reps", src == null ? 0 : src.optDouble("reps", 0));
                if (Store.isCardio(name)) {
                    x.put("incline", src == null ? 0 : src.optDouble("incline", 0));
                    x.put("speed", src == null ? 0 : src.optDouble("speed", 0));
                }
            } catch (Exception ignored) {}
            out.put(x);
        }
        return out;
    }

    private static boolean toggleIn(JSONArray arr, String name) {
        boolean had = false;
        for (int i = arr.length() - 1; i >= 0; i--) {
            JSONObject e = arr.optJSONObject(i);
            if (e != null && name.equals(e.optString("name"))) { arr.remove(i); had = true; }
        }
        if (!had) {
            JSONObject e = new JSONObject();
            try {
                e.put("name", name);
                e.put("body_part", Store.catOf(name));
                e.put("sets", seedSets(name));
                Store.prepareExercise(e);
            } catch (Exception ignored) {}
            arr.put(e);
        }
        return !had;
    }

    private static JSONObject namedExercise(String name) {
        JSONObject e = new JSONObject();
        try {
            e.put("name", name);
            e.put("body_part", Store.catOf(name));
            e.put("sets", seedSets(name));
            Store.prepareExercise(e);
        } catch (Exception ignored) {}
        return e;
    }

    private static Set<String> hiddenRecentNames() {
        Set<String> out = new HashSet<>();
        try {
            JSONArray a = new JSONArray(Store.s("fitlog-hidden-recents", "[]"));
            for (int i = 0; i < a.length(); i++) if (!a.optString(i).isEmpty()) out.add(a.optString(i));
        } catch (Throwable ignored) {}
        return out;
    }

    private static void saveHiddenRecentNames(Set<String> names) {
        JSONArray a = new JSONArray();
        for (String name : names) a.put(name);
        Store.setS("fitlog-hidden-recents", a.toString());
    }

    private static List<String> recentNames(int limit) { return recentNames(limit, false); }
    private static List<String> recentNames(int limit, boolean includeHidden) {
        List<JSONObject> ss = new ArrayList<>();
        for (int i = 0; i < Store.sessions().length(); i++) ss.add(Store.sessions().optJSONObject(i));
        final List<String> out = new ArrayList<>();
        Set<String> hidden = hiddenRecentNames();
        Collections.sort(ss, (x, y) -> y.optString("date").compareTo(x.optString("date")));
        for (JSONObject s : ss) {
            if (s == null) continue;
            JSONArray es = s.optJSONArray("exercises");
            if (es == null) continue;
            for (int i = 0; i < es.length(); i++) {
                JSONObject e = es.optJSONObject(i);
                if (e != null && !e.optString("name").isEmpty()
                        && (includeHidden || !hidden.contains(e.optString("name")))
                        && !out.contains(e.optString("name"))) {
                    out.add(e.optString("name"));
                    if (out.size() >= limit) return out;
                }
            }
        }
        return out;
    }

    private static void askExercise(Context c, String title, String defName, String defCat,
                                    String defEq, String defLoadMode, final ExCallback cb) {
        LinearLayout box = Ui.col(); box.setPadding(Ui.px(16), Ui.px(12), Ui.px(16), Ui.px(4));
        final EditText name = Ui.input("动作名，例如 窄距杠铃卧推", defName == null ? "" : defName, false);
        if (defName != null) {
            name.setFocusable(false);
            name.setCursorVisible(false);
        }
        box.addView(name);
        final List<String> cats = new ArrayList<>(Arrays.asList(Store.CATS));
        final String[] sel = new String[3];
        sel[0] = defCat != null && cats.contains(defCat) ? defCat : "其他";
        sel[1] = Store.normalizeEquipment(defEq, defName, sel[0]);
        sel[2] = defLoadMode;
        box.addView(Ui.gap(12));
        box.addView(Ui.tv("分类", 12, Theme.TX3));
        final LinearLayout catBox = Ui.row(); box.addView(catBox);
        box.addView(Ui.gap(10));
        final TextView equipmentTitle = Ui.tv("器械", 12, Theme.TX3);
        box.addView(equipmentTitle);
        final LinearLayout eqBox = Ui.row(); box.addView(eqBox);
        final LinearLayout loadSection = Ui.col();
        loadSection.addView(Ui.gap(10));
        loadSection.addView(Ui.tv("负载方式", 12, Theme.TX3));
        final LinearLayout loadBox = Ui.row(); loadSection.addView(loadBox);
        box.addView(loadSection);
        final Action[] paintEq = new Action[1], paintLoad = new Action[1];
        paintLoad[0] = () -> {
            loadBox.removeAllViews();
            if ("有氧".equals(sel[0])) {
                sel[2] = "cardio";
                loadSection.setVisibility(View.GONE);
                return;
            }
            String[] labels = loadModeLabels(sel[1]);
            String current = loadModeLabel(sel[2]);
            if (!Arrays.asList(labels).contains(current)) sel[2] = loadModeValue(labels[0]);
            if (labels.length == 1) {
                loadSection.setVisibility(View.GONE);
                return;
            }
            loadSection.setVisibility(View.VISIBLE);
            final String selected = loadModeLabel(sel[2]);
            wrap(loadBox, fixedChoices(labels, selected, v -> {
                sel[2] = loadModeValue(((TextView) v).getText().toString());
                paintLoad[0].run();
            }), 3);
        };
        paintEq[0] = () -> {
            eqBox.removeAllViews();
            equipmentTitle.setText("有氧".equals(sel[0]) ? "方式 / 器械" : "器械");
            String[] eqs = Store.equipsFor(sel[0]);
            if (sel[1] == null || !Arrays.asList(eqs).contains(sel[1])) sel[1] = eqs[0];
            wrap(eqBox, fixedChoices(eqs, sel[1], v -> {
                sel[1] = ((TextView) v).getText().toString();
                paintEq[0].run();
                paintLoad[0].run();
            }), 3);
        };
        wrap(catBox, chips(cats.toArray(new String[0]), sel[0], v -> {
            sel[0] = ((TextView) v).getText().toString();
            paintEq[0].run();
            paintLoad[0].run();
            for (int i = 0; i < catBox.getChildCount(); i++) {
                LinearLayout r = (LinearLayout) catBox.getChildAt(i);
                for (int j = 0; j < r.getChildCount(); j++) {
                    TextView t = (TextView) r.getChildAt(j);
                    boolean on = t.getText().toString().equals(sel[0]);
                    t.setTextColor(on ? Theme.ACC : Theme.TX2);
                    t.setBackground(on ? Ui.bg(Theme.ACC_BG, 20) : Ui.bgLine(android.graphics.Color.TRANSPARENT, Theme.LINE, 20));
                }
            }
        }), 4);
        paintEq[0].run();
        if (sel[2] == null && defName != null) sel[2] = Store.loadMode(defName);
        paintLoad[0].run();
        final android.app.Dialog[] dref = new android.app.Dialog[1];
        dref[0] = App.dialog(title, box, "确定", "acc", () -> {
            String n = name.getText().toString().trim();
            if (n.isEmpty()) { App.toast("写个名字"); return; }
            if (n.length() > 40) { App.toast("名字太长"); return; }
            dref[0].dismiss();
            cb.ok(n, sel[0], sel[1], sel[2]);
        });
    }

    private static String loadModeLabel(String mode) {
        if ("bodyweight".equals(mode)) return "自重 / 负重";
        if ("assisted".equals(mode)) return "助力";
        return "外部重量";
    }

    private static String loadModeValue(String label) {
        if (label.startsWith("自重")) return "bodyweight";
        if ("助力".equals(label)) return "assisted";
        return "external";
    }

    private static String[] loadModeLabels(String equipment) {
        if ("固定器械".equals(equipment)) return new String[]{"外部重量", "助力"};
        if ("无器械".equals(equipment) || "单杠/双杠".equals(equipment))
            return new String[]{"自重 / 负重"};
        return new String[]{"外部重量"};
    }

    private static String loadModeShortLabel(String mode) {
        if ("cardio".equals(mode)) return "有氧";
        if ("bodyweight".equals(mode)) return "自重";
        if ("assisted".equals(mode)) return "助力";
        return "外部";
    }

    private static String[] catsOfData() {
        JSONArray a = Store.DATA.optJSONArray("cats");
        if (a == null) return Store.CATS;
        String[] out = new String[a.length()];
        for (int i = 0; i < a.length(); i++) out[i] = a.optString(i);
        Arrays.sort(out, (x, y) -> Integer.compare(Store.catRank(x), Store.catRank(y)));
        return out;
    }

    /** 网页版「选择动作」弹层。 */
    static void openPicker(Activity a) {
        JSONArray target = Store.batchOf(Store.sessionToday(true));
        final Pick p = new Pick(a, target);
        p.open();
    }

    private static final class Pick {
        final Activity a;
        final JSONArray target;
        final Action onDone;
        String tab = "lib", cat = "全部", eq = "全部", q = "";
        int visibleLimit = 36;
        LinearLayout root, rows, footer, catStrip, eqStrip;
        TextView selection, doneButton;

        Pick(Activity a, JSONArray target) { this(a, target, null); }

        Pick(Activity a, JSONArray target, Action onDone) {
            this.a = a;
            this.target = target;
            this.onDone = onDone;
        }

        void open() {
            root = Ui.col();
            footer = Ui.col();
            paint();
            App.openSheetWithFooter("添加动作", root, footer);
        }

        void paint() {
            root.removeAllViews();
            root.addView(segRow());
            root.addView(Ui.gap(12));
            if ("lib".equals(tab)) buildLib();
            else if ("group".equals(tab)) buildGroups();
            else paintHistory();
            paintFooter();
            root.requestLayout();
            footer.requestLayout();
        }

        /** 三个分区压成一条紧凑分段，不再各占一整行。 */
        private LinearLayout segRow() {
            LinearLayout seg = Ui.row();
            seg.setBackground(Ui.bg(Theme.CARD2, 12));
            seg.setPadding(Ui.px(3), Ui.px(3), Ui.px(3), Ui.px(3));
            String[] names = {"动作库", "动作组", "最近训练"};
            String[] keys = {"lib", "group", "hist"};
            for (int i = 0; i < 3; i++) {
                final String key = keys[i];
                boolean on = key.equals(tab);
                TextView t = Ui.center(names[i], 12.5f, on ? Theme.TX : Theme.TX3, on);
                t.setBackground(Ui.bg(on ? Theme.CARD : android.graphics.Color.TRANSPARENT, 9));
                if (on) t.setElevation(Ui.px(2));
                t.setOnClickListener(v -> {
                    if (key.equals(tab)) return;
                    tab = key;
                    App.vibe(3);
                    paint();
                });
                seg.addView(t, new LinearLayout.LayoutParams(0, Ui.px(34), 1));
            }
            return seg;
        }

        private void buildLib() {
            LinearLayout searchRow = Ui.row();
            EditText search = Ui.input("搜动作名", q, false);
            searchRow.addView(search, Ui.lp(0, Ui.px(42), 1));

            TextView add = Ui.center("＋", 22, Theme.ACC2, true);
            add.setBackground(Ui.ripple(Ui.bg(Theme.ACC_BG, 12)));
            add.setContentDescription("新建动作");
            if (android.os.Build.VERSION.SDK_INT >= 26) add.setTooltipText("新建动作");
            add.setOnClickListener(v -> newExercise());
            LinearLayout.LayoutParams ap = Ui.lp(Ui.px(42), Ui.px(42));
            ap.leftMargin = Ui.px(8);
            searchRow.addView(add, ap);
            root.addView(searchRow);

            search.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
                @Override public void afterTextChanged(Editable s) {
                    q = s.toString();
                    visibleLimit = 36;
                    refreshRows();
                }
            });

            catStrip = new LinearLayout(Store.ctx);
            catStrip.setOrientation(LinearLayout.HORIZONTAL);
            HorizontalScrollView csv = new HorizontalScrollView(Store.ctx);
            csv.setHorizontalScrollBarEnabled(false);
            csv.setOverScrollMode(View.OVER_SCROLL_NEVER);
            csv.addView(catStrip, new FrameLayout.LayoutParams(-2, -1));
            LinearLayout.LayoutParams csp = new LinearLayout.LayoutParams(-1, Ui.px(36));
            csp.topMargin = Ui.px(10);
            root.addView(csv, csp);
            buildCatStrip();

            eqStrip = new LinearLayout(Store.ctx);
            eqStrip.setOrientation(LinearLayout.HORIZONTAL);
            HorizontalScrollView esv = new HorizontalScrollView(Store.ctx);
            esv.setHorizontalScrollBarEnabled(false);
            esv.setOverScrollMode(View.OVER_SCROLL_NEVER);
            esv.addView(eqStrip, new FrameLayout.LayoutParams(-2, -1));
            LinearLayout.LayoutParams esp = new LinearLayout.LayoutParams(-1, Ui.px(36));
            esp.topMargin = Ui.px(6);
            root.addView(esv, esp);
            buildEqStrip();

            root.addView(Ui.gap(6));
            rows = Ui.col();
            root.addView(rows);
            refreshRows();
        }

        /** 部位：只留一排可横滑的标签，选中只换标签样式，整块面板不重建。 */
        void buildCatStrip() {
            catStrip.removeAllViews();
            List<String> cs = new ArrayList<>();
            cs.add("全部");
            cs.addAll(Arrays.asList(catsOfData()));
            for (final String c : cs) {
                boolean on = cat.equals(c);
                TextView chip = Ui.center(c, 12, on ? Theme.ACC : Theme.TX2, on);
                chip.setBackground(Ui.bg(on ? Theme.ACC_BG : Theme.CARD2, 17));
                chip.setPadding(Ui.px(14), 0, Ui.px(14), 0);
                chip.setOnClickListener(v -> {
                    if (cat.equals(c)) return;
                    cat = c;
                    eq = "全部";
                    visibleLimit = 36;
                    buildCatStrip();
                    buildEqStrip();
                    refreshRows();
                    App.vibe(3);
                });
                LinearLayout.LayoutParams lp = Ui.lp(-2, Ui.px(34));
                lp.rightMargin = Ui.px(6);
                catStrip.addView(chip, lp);
            }
        }

        /** 器械：只在有得选的时候出现，同样是一排标签。 */
        void buildEqStrip() {
            eqStrip.removeAllViews();
            List<String> es = new ArrayList<>();
            es.add("全部");
            es.addAll(Arrays.asList(Store.equipsFor("全部".equals(cat) ? null : cat)));
            if (es.size() <= 2) { eqStrip.setVisibility(View.GONE); return; }
            eqStrip.setVisibility(View.VISIBLE);
            for (final String e : es) {
                boolean on = eq.equals(e);
                String label = "史密斯机".equals(e) ? "史密斯" : "固定器械".equals(e) ? "固定" : e;
                TextView chip = Ui.center(label, 12, on ? Theme.ACC : Theme.TX2, on);
                chip.setBackground(Ui.bg(on ? Theme.ACC_BG : Theme.CARD2, 17));
                chip.setPadding(Ui.px(14), 0, Ui.px(14), 0);
                chip.setOnClickListener(v -> {
                    if (eq.equals(e)) return;
                    eq = e;
                    visibleLimit = 36;
                    buildEqStrip();
                    refreshRows();
                    App.vibe(3);
                });
                LinearLayout.LayoutParams lp = Ui.lp(-2, Ui.px(34));
                lp.rightMargin = Ui.px(6);
                eqStrip.addView(chip, lp);
            }
        }

        void buildGroups() {
            LinearLayout head = Ui.row();
            head.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams hp = Ui.lp(-1, -2);
            hp.topMargin = Ui.px(4);
            hp.bottomMargin = Ui.px(10);
            head.setLayoutParams(hp);
            LinearLayout title = Ui.col();
            title.setLayoutParams(Ui.lp(0, -2, 1));
            title.addView(Ui.tv("我的动作组", Theme.S_BODY, Theme.TX, Theme.W_SEMI));
            TextView count = Ui.tv(target.length() + " 个动作已选", Theme.S_NOTE, Theme.TX3, Theme.W_REG);
            count.setPadding(0, Ui.px(2), 0, 0);
            title.addView(count);
            head.addView(title);
            head.addView(Ui.mini("保存当前选择", v -> saveAsGroup()));
            root.addView(head);
            paintGroups();
        }

        void paintFooter() {
            footer.removeAllViews();
            selection = Ui.center(selLine(), 11.5f, Theme.TX3, false);
            selection.setSingleLine(true);
            selection.setEllipsize(android.text.TextUtils.TruncateAt.END);
            selection.setPadding(0, Ui.px(2), 0, Ui.px(8));
            footer.addView(selection);
            doneButton = Ui.button("完成 · 已选 " + target.length() + " 个", "acc", v -> {
                App.closeSheet();
                if (onDone != null) onDone.run();
                else Pages.refreshExerciseList(a);
                App.vibe(8);
            });
            footer.addView(doneButton);
        }

        void refreshFooter() {
            if (selection != null) selection.setText(selLine());
            if (doneButton != null) doneButton.setText("完成 · 已选 " + target.length() + " 个");
        }

        String selLine() {
            Set<String> seen = new HashSet<>();
            List<String> names = new ArrayList<>();
            for (int i = 0; i < target.length(); i++) {
                JSONObject e = target.optJSONObject(i);
                if (e == null) continue;
                String n = e.optString("name");
                if (!n.isEmpty() && seen.add(n)) names.add(n);
            }
            if (names.isEmpty()) return "还没选动作 · 点一下上面的格子加入";
            StringBuilder b = new StringBuilder("已选 " + names.size() + " 个动作 · ");
            for (int i = 0; i < Math.min(6, names.size()); i++) {
                if (i > 0) b.append("、");
                b.append(names.get(i));
            }
            if (names.size() > 6) b.append(" 等");
            return b.toString();
        }

        boolean contains(String name) {
            for (int i = 0; i < target.length(); i++) {
                JSONObject e = target.optJSONObject(i);
                if (e != null && name.equals(e.optString("name"))) return true;
            }
            return false;
        }

        void toggle(String name, TextView choice, boolean tile) {
            boolean added = toggleIn(target, name);
            Store.save();
            App.vibe(added ? 16 : 12);
            choice.setText(name);
            choice.setTextColor(added ? Theme.ACC : tile ? Theme.TX : Theme.TX2);
            choice.setBackground(Ui.bg(added ? Theme.ACC_BG : tile ? Theme.CARD2 : Theme.CARD3, 16));
            refreshFooter();
        }

        void manageRecent() {
            final LinearLayout panel = Ui.col();
            final Set<String> hidden = hiddenRecentNames();
            TextView note = Ui.tv("隐藏只影响“最近动作”，不会删除训练记录或动作库。", 12, Theme.TX3);
            note.setPadding(0, 0, 0, Ui.px(10));
            panel.addView(note);
            List<String> all = recentNames(40, true);
            if (all.isEmpty()) panel.addView(Ui.center("还没有最近动作", 13, Theme.TX3, false));
            for (final String name : all) {
                LinearLayout row = Ui.row();
                row.setPadding(Ui.px(10), Ui.px(7), Ui.px(4), Ui.px(7));
                TextView label = Ui.tv(name, 13.5f, hidden.contains(name) ? Theme.TX3 : Theme.TX, true);
                label.setLayoutParams(Ui.lp(0, -2, 1));
                row.addView(label);
                TextView hide = Ui.mini(hidden.contains(name) ? "恢复" : "隐藏", v -> {
                    if (hidden.contains(name)) hidden.remove(name); else hidden.add(name);
                    saveHiddenRecentNames(hidden);
                    manageRecent();
                });
                row.addView(hide);
                panel.addView(row);
                panel.addView(Ui.divider());
            }
            panel.addView(Ui.margins(Ui.button("返回动作选择", "soft", v -> open()), 0, 12, 0, 0));
            App.openSheet("管理最近动作", panel);
        }

        /** 只重画格子，不动上面的搜索与筛选。 */
        void refreshRows() {
            if (rows == null) return;
            rows.removeAllViews();
            List<String> names = new ArrayList<>();
            JSONObject ex = Store.exercises();
            for (Iterator<String> it = ex.keys(); it.hasNext();) {
                String n = it.next();
                if (!Store.catalogShows(n)) continue;
                if (!"全部".equals(cat) && !cat.equals(ex.optString(n))) continue;
                if (!"全部".equals(eq) && !eq.equals(Store.eqOf(n))) continue;
                String query = q.trim().toLowerCase();
                if (!query.isEmpty() && !n.toLowerCase().contains(query)) continue;
                names.add(n);
            }
            Collections.sort(names, (x, y) -> {
                int xr = POPULAR_EXERCISE_RANK.containsKey(x) ? POPULAR_EXERCISE_RANK.get(x) : Integer.MAX_VALUE;
                int yr = POPULAR_EXERCISE_RANK.containsKey(y) ? POPULAR_EXERCISE_RANK.get(y) : Integer.MAX_VALUE;
                if (xr != yr) return Integer.compare(xr, yr);
                int byPart = Integer.compare(Store.catRank(ex.optString(x)), Store.catRank(ex.optString(y)));
                return byPart != 0 ? byPart : x.compareTo(y);
            });
            if (names.isEmpty()) {
                TextView t = Ui.center("没找到，换个词或新建一个", 13, Theme.TX3, false);
                t.setPadding(0, Ui.px(24), 0, Ui.px(24));
                rows.addView(t);
                rows.requestLayout();
                root.requestLayout();
                return;
            }
            List<View> tiles = new ArrayList<>();
            int shown = Math.min(visibleLimit, names.size());
            for (final String n : names.subList(0, shown)) {
                boolean on = contains(n);
                TextView t = Ui.center(n, 12.5f, on ? Theme.ACC : Theme.TX, true);
                t.setMinHeight(Ui.px(52));
                t.setMaxLines(2);
                t.setPadding(Ui.px(6), Ui.px(6), Ui.px(6), Ui.px(6));
                t.setBackground(Ui.bg(on ? Theme.ACC_BG : Theme.CARD2, 18));
                t.setOnClickListener(v -> toggle(n, (TextView) v, true));
                tiles.add(t);
            }
            int columns = Store.ctx.getResources().getConfiguration().screenWidthDp < 380 ? 2 : 3;
            wrap(rows, tiles, columns);
            if (shown < names.size()) {
                int remaining = names.size() - shown;
                TextView more = Ui.center("显示其余 " + remaining + " 个动作", 12.5f, Theme.ACC, true);
                more.setMinHeight(Ui.px(46));
                more.setBackground(Ui.ripple(Ui.bg(Theme.ACC_BG, 16)));
                more.setOnClickListener(v -> {
                    visibleLimit += 36;
                    refreshRows();
                });
                rows.addView(Ui.margins(more, 0, 8, 0, 2));
            }
            rows.requestLayout();
            root.requestLayout();
        }

        void newExercise() {
            askExercise(a, "新建动作", null, "全部".equals(cat) ? null : cat, null, null, (name, c, e, loadMode) -> {
                boolean existed = Store.exercises().has(name) && Store.catalogShows(name);
                if (existed) {
                    if (!contains(name)) toggleIn(target, name);
                    App.toast("动作已存在，已加入本次选择");
                    paint();
                    return;
                }
                try { Store.exercises().put(name, c); Store.eq().put(name, e); Store.setLoadMode(name, loadMode); Store.catalogAdd(name); }
                catch (Exception ignored) {}
                Store.save();
                if (!contains(name)) toggleIn(target, name);
                paint();
            });
        }

        void saveAsGroup() {
            if (target.length() == 0) { App.toast("先选几个动作"); return; }
            App.askText("存为动作组", "", "例如：推日 / 腿日", name -> {
                if (name.trim().isEmpty()) return;
                JSONArray items = new JSONArray();
                Set<String> seen = new HashSet<>();
                for (int i = 0; i < target.length(); i++) {
                    JSONObject e = target.optJSONObject(i);
                    if (e == null || !seen.add(e.optString("name"))) continue;
                    items.put(copy(e));
                }
                JSONObject g = new JSONObject();
                try {
                    g.put("id", Store.newId());
                    g.put("name", name.trim());
                    g.put("items", items);
                } catch (Exception ignored) {}
                Store.groups().put(g);
                Store.save();
                tab = "group";
                paint();
            });
        }

        void paintGroups() {
            JSONArray gs = Store.groups();
            if (gs.length() == 0) {
                TextView t = Ui.center("还没有动作组\n在「动作库」选好动作，再回来存成一组", 13, Theme.TX3, false);
                t.setPadding(0, Ui.px(40), 0, Ui.px(40)); root.addView(t); return;
            }
            for (int i = 0; i < gs.length(); i++) {
                final JSONObject g = gs.optJSONObject(i);
                if (g == null) continue;
                LinearLayout card = groupCard(g, false, v -> {
                    JSONArray list = g.optJSONArray("items");
                    int n = 0;
                    if (list != null) for (int j = 0; j < list.length(); j++) {
                        JSONObject e = list.optJSONObject(j);
                        if (e == null) continue;
                        String nm = e.optString("name");
                        if (contains(nm)) continue;
                        JSONObject ne = new JSONObject();
                        try {
                            ne.put("name", nm);
                            ne.put("body_part", Store.catOf(nm));
                            JSONArray ss = e.optJSONArray("sets"), out = new JSONArray();
                            if (ss != null) for (int k = 0; k < ss.length(); k++) {
                                JSONObject x = ss.optJSONObject(k), y = new JSONObject();
                                y.put("weight", x == null ? 0 : x.optDouble("weight", 0));
                                y.put("reps", x == null ? 0 : x.optDouble("reps", 0));
                                out.put(y);
                            }
                            ne.put("sets", out.length() > 0 ? out : seedSets(nm));
                        } catch (Exception ignored) {}
                        Store.prepareExercise(ne);
                        target.put(ne); n++;
                    }
                    Store.save(); App.vibe(12); paint();
                    if (n == 0) App.toast("这组动作都已经在列表里了");
                }, null);
                root.addView(card);
            }
        }

        void paintHistory() {
            TextView lb = Ui.tv("近 30 天训练 · 点整张卡片沿用", 12, Theme.TX3);
            lb.setPadding(0, Ui.px(2), 0, Ui.px(10)); root.addView(lb);
            int shown = 0;
            for (int i = 1; i <= 30; i++) {
                final String d = Store.addDays(Store.today(), -i);
                JSONObject found = null;
                for (int j = 0; j < Store.sessions().length(); j++) {
                    JSONObject s = Store.sessions().optJSONObject(j);
                    if (s != null && d.equals(s.optString("date"))
                            && s.optJSONArray("exercises") != null && s.optJSONArray("exercises").length() > 0) {
                        found = s; break;
                    }
                }
                if (found == null) continue;
                shown++;
                LinearLayout r = Ui.col();
                r.setPadding(Ui.px(16), Ui.px(12), Ui.px(16), Ui.px(12));
                r.setBackground(Ui.ripple(Ui.bg(Theme.CARD2, 16)));
                int n = found == null ? 0 : found.optJSONArray("exercises").length();
                int sets = found == null ? 0 : Store.setsOf(found);
                LinearLayout top = Ui.row();
                top.setGravity(Gravity.CENTER_VERTICAL);
                TextView date = Ui.tv(Store.mmdd(d) + "  " + WD[Store.parseDate(d).getDay()],
                        Theme.S_BODY, Theme.TX, Theme.W_SEMI);
                date.setLayoutParams(Ui.lp(0, -2, 1));
                top.addView(date);
                top.addView(Ui.tv(n + " 动作  " + sets + " 组", Theme.S_NOTE, Theme.TX3, Theme.W_MED));
                r.addView(top);
                TextView detail = Ui.tv(exerciseNames(found.optJSONArray("exercises")),
                        Theme.S_NOTE, Theme.TX2, Theme.W_REG);
                detail.setMaxLines(2);
                detail.setEllipsize(android.text.TextUtils.TruncateAt.END);
                detail.setPadding(0, Ui.px(6), 0, 0);
                r.addView(detail);
                final JSONObject foundFinal = found;
                if (foundFinal != null) r.setOnClickListener(v -> {
                    JSONArray es = foundFinal.optJSONArray("exercises");
                    int add = 0;
                    for (int j = 0; j < es.length(); j++) {
                        JSONObject e = es.optJSONObject(j);
                        if (e == null || contains(e.optString("name"))) continue;
                        JSONObject ne = new JSONObject();
                        try {
                            String name = e.optString("name");
                            ne.put("name", name);
                            ne.put("body_part", e.optString("body_part", Store.catOf(name)));
                            ne.put("sets", copySets(e.optJSONArray("sets")));
                        }
                        catch (Exception ignored) {}
                        Store.prepareExercise(ne);
                        target.put(ne); add++;
                    }
                    Store.save(); App.vibe(10);
                    if (add == 0) App.toast("都已经在列表里了");
                    paint();
                });
                else r.setAlpha(0.68f);
                root.addView(r);
                root.addView(Ui.gap(6));
            }
            if (shown == 0) root.addView(Ui.center("近 30 天还没有训练记录", 13, Theme.TX3, false));
        }

        void libManager() {
            final String[] q = {""};
            final LinearLayout box = Ui.col();
            final Runnable[] paintList = new Runnable[1];
            paintList[0] = () -> {
                box.removeAllViews();
                JSONArray cs = Store.DATA.optJSONArray("cats");
                final String[] cats = catsOfData();
                for (String c : cats) {
                    LinearLayout hd = Ui.row(); hd.setPadding(0, Ui.px(8), 0, Ui.px(4));
                    hd.addView(Ui.tv(c, 13.5f, Theme.TX, true));
                    TextView del = Ui.mini("删部位", v -> App.confirm("删除部位", "删除「" + c + "」及该部位下的所有动作？", () -> {
                        JSONObject ex = Store.exercises(), eq = Store.eq();
                        for (String n : new ArrayList<String>(names(ex))) if (c.equals(ex.optString(n))) {
                            Store.removeCatalogExercise(n);
                        }
                        JSONArray keep = new JSONArray();
                        for (String x : cats) if (!x.equals(c)) keep.put(x);
                        try { Store.DATA.put("cats", keep); } catch (Exception ignored) {} Store.save(); paintList[0].run();
                    }));
                    if (!Arrays.asList(Store.CATS).contains(c)) hd.addView(del);
                    box.addView(hd);
                    for (String n : new ArrayList<String>(names(Store.exercises()))) {
                        if (!Store.catalogShows(n) || !c.equals(Store.catOf(n))) continue;
                        if (!q[0].trim().isEmpty() && !n.toLowerCase().contains(q[0].trim().toLowerCase())) continue;
                        LinearLayout r = Ui.row(); r.setPadding(0, Ui.px(4), 0, Ui.px(4));
                        TextView nm = Ui.tv(n, 12.5f, Theme.TX2);
                        nm.setLayoutParams(Ui.lp(0, -2, 1)); r.addView(nm);
                        r.addView(Ui.tv(Store.eqOf(n), 11, Theme.TX3));
                        View d = icon("trash", Theme.DANGER, "删除动作");
                        d.setOnClickListener(v -> App.confirm("删除动作", "删除「" + n + "」？", () -> {
                            Store.removeCatalogExercise(n); Store.save();
                            paintList[0].run();
                        }));
                        r.addView(d); box.addView(r);
                    }
                }
            };
            LinearLayout r = Ui.col();
            EditText search = Ui.input("搜动作名", "", false);
            search.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
                @Override public void afterTextChanged(Editable s) { q[0] = s.toString(); paintList[0].run(); }
            });
            r.addView(search); r.addView(Ui.gap(8));
            r.addView(box); paintList[0].run();
            TextView back = Ui.mini("返回", v -> paint());
            TextView ex = Ui.mini("新建动作", v -> askExercise(a, "新增动作", null, null, null, null, (name, c, e, loadMode) -> {
                if (Store.exercises().has(name) && Store.catalogShows(name)) { App.toast("已经有了"); return; }
                try { Store.exercises().put(name, c); Store.eq().put(name, e); Store.setLoadMode(name, loadMode); Store.catalogAdd(name); }
                catch (Exception ignored) {}
                Store.save(); paintList[0].run();
            }));
            r.addView(Ui.gap(10)); r.addView(Ui.actionRow(back, ex));
            App.openSheet("库管理", r);
        }
    }

    private static JSONArray copySets(JSONArray src) {
        JSONArray out = new JSONArray();
        if (src == null) return out;
        for (int i = 0; i < src.length(); i++) {
            JSONObject s = src.optJSONObject(i), x = new JSONObject();
            try {
                x.put("weight", s == null ? 0 : s.optDouble("weight", 0));
                x.put("reps", s == null ? 0 : s.optDouble("reps", 0));
                if (s != null && s.has("incline")) x.put("incline", s.optDouble("incline", 0));
                if (s != null && s.has("speed")) x.put("speed", s.optDouble("speed", 0));
            } catch (Exception ignored) {}
            out.put(x);
        }
        return out;
    }

    /** 编辑/新建训练的共用弹层。 */
    private static void editSession(final Activity a, final JSONObject draft, final boolean isNew) {
        try {
            if (!draft.has("__edit_original_date")) {
                draft.put("__edit_original_date", draft.optString("date"));
                draft.put("__edit_original_start", draft.optString("start"));
                draft.put("__edit_original_end", draft.optString("end"));
            }
        } catch (Exception ignored) {}
        final String originalDate = draft.optString("__edit_original_date");
        final String originalStart = draft.optString("__edit_original_start");
        final String originalEnd = draft.optString("__edit_original_end");
        final LinearLayout root = Ui.col();
        final EditText etDate = Ui.input("日期 yyyy-MM-dd", draft.optString("date"), false);
        final EditText etStart = Ui.input("开始 08:30", draft.optString("start"), false);
        final EditText etEnd = Ui.input("结束 10:30", draft.optString("end"), false);
        final EditText etNote = Ui.input("备注（今天感觉如何）", draft.optString("note"), false);
        final LinearLayout stateBox = Ui.col();
        final List<String> states = Store.states();
        final Action[] paintStates = new Action[1];
        paintStates[0] = () -> {
            stateBox.removeAllViews();
            List<View> cs = new ArrayList<>(chips(states.toArray(new String[0]), draft.optString("state"), v -> {
                String s = ((TextView) v).getText().toString();
                try {
                    if (s.equals(draft.optString("state"))) draft.put("state", "");
                    else draft.put("state", s);
                } catch (Exception ignored) {}
                paintStates[0].run();
            }));
            cs.add(Ui.chip("自定义", false, v -> App.askText("自定义训练状态", "", "例如：睡眠不足", name -> {
                if (name.trim().isEmpty()) return;
                if (!states.contains(name.trim())) { states.add(name.trim()); Store.setStates(states); }
                try { draft.put("state", name.trim()); } catch (Exception ignored) {}
                paintStates[0].run();
            })));
            wrap(stateBox, cs, 4);
        };
        final LinearLayout exBox = Ui.col();
        final List<EditText> wFields = new ArrayList<>(), rFields = new ArrayList<>();
        final List<Integer> wIdx = new ArrayList<>(), rIdx = new ArrayList<>();
        final List<EditText> extraFields = new ArrayList<>();
        final List<String> extraKeys = new ArrayList<>();
        final List<Integer> extraIdx = new ArrayList<>();
        final Action[] syncDraft = new Action[1];
        final Action[] paintEx = new Action[1];
        paintEx[0] = () -> {
            exBox.removeAllViews(); wFields.clear(); rFields.clear(); wIdx.clear(); rIdx.clear();
            extraFields.clear(); extraKeys.clear(); extraIdx.clear();
            JSONArray es = draft.optJSONArray("exercises");
            if (es == null) { es = new JSONArray(); try { draft.put("exercises", es); } catch (Exception ignored) {} }
            if (es.length() == 0) {
                TextView t = Ui.center("还没有动作", 13, Theme.TX3, false);
                t.setPadding(0, Ui.px(20), 0, Ui.px(20)); exBox.addView(t); return;
            }
            for (int i = 0; i < es.length(); i++) {
                final JSONObject e = es.optJSONObject(i);
                if (e == null) continue;
                LinearLayout wrap = Ui.col();
                wrap.setBackground(Ui.bgLine(Theme.CARD, Theme.LINE, 16));
                wrap.setPadding(Ui.px(14), Ui.px(12), Ui.px(14), Ui.px(8));
                LinearLayout.LayoutParams wp = Ui.lp(-1, -2); wp.bottomMargin = Ui.px(10); wrap.setLayoutParams(wp);
                LinearLayout hd = Ui.row();
                boolean cardio = Store.isCardio(e.optString("name"));
                hd.addView(Ui.actionNameBadge(e.optString("name")), Ui.lp(-2, -2));
                hd.addView(new View(Store.ctx), Ui.lp(0, 1, 1));
                final int ei = i;
                View del = Ui.iconButton("trash", Theme.TX3, 0, 32, "从记录中移除动作", null);
                del.setOnClickListener(v -> {
                    draft.optJSONArray("exercises").remove(ei);
                    paintEx[0].run(); App.vibe(8);
                });
                hd.addView(del); wrap.addView(hd);
                JSONArray sets = e.optJSONArray("sets");
                if (sets == null) { sets = new JSONArray(); try { e.put("sets", sets); } catch (Exception ignored) {} }
                if (cardio) {
                    JSONObject st = new JSONObject();
                    double primary = 0, minutes = 0, incline = 0, speed = 0;
                    for (int j = 0; j < sets.length(); j++) {
                        JSONObject old = sets.optJSONObject(j);
                        if (old == null) continue;
                        primary += old.optDouble("weight", 0); minutes += old.optDouble("reps", 0);
                        if (incline <= 0) incline = old.optDouble("incline", 0);
                        if (speed <= 0) speed = old.optDouble("speed", 0);
                    }
                    try {
                        st.put("weight", primary); st.put("reps", minutes);
                        st.put("incline", incline); st.put("speed", speed);
                        sets = new JSONArray().put(st); e.put("sets", sets);
                    } catch (Exception ignored) {}

                    List<String[]> specs = new ArrayList<>();
                    String cardioName = e.optString("name");
                    if (Store.isInclineCardio(cardioName)) specs.add(new String[]{"坡度 %", "incline"});
                    if (Store.hasSpeedCardio(cardioName)) specs.add(new String[]{"速度 km/h", "speed"});
                    specs.add(new String[]{Store.isJumpCardio(cardioName) ? "次数" : "距离 "
                            + Store.cardioPrimaryUnit(cardioName), "weight"});
                    specs.add(new String[]{"时间 分钟", "reps"});
                    LinearLayout metrics = Ui.col();
                    metrics.setPadding(0, Ui.px(10), 0, Ui.px(4));
                    for (int j = 0; j < specs.size(); j += 2) {
                        LinearLayout metricRow = Ui.row();
                        for (int col = 0; col < 2; col++) {
                            int pos = j + col;
                            if (pos >= specs.size()) {
                                metricRow.addView(new View(Store.ctx), Ui.lp(0, 1, 1));
                                continue;
                            }
                            String[] spec = specs.get(pos);
                            EditText input = Ui.input("0", trimNum(st.optDouble(spec[1], 0)), true);
                            input.setGravity(Gravity.CENTER);
                            LinearLayout metric = Ui.col();
                            TextView metricLabel = Ui.tv(spec[0], Theme.S_NOTE, Theme.TX3, Theme.W_MED);
                            metricLabel.setPadding(Ui.px(2), 0, 0, Ui.px(4));
                            metric.addView(metricLabel);
                            metric.addView(input, Ui.lp(-1, Ui.px(46)));
                            LinearLayout.LayoutParams metricLp = Ui.lp(0, -2, 1);
                            if (col > 0) metricLp.leftMargin = Ui.px(8);
                            metricRow.addView(metric, metricLp);
                            if ("weight".equals(spec[1])) { wFields.add(input); wIdx.add(i); rIdx.add(0); }
                            else if ("reps".equals(spec[1])) { rFields.add(input); }
                            else { extraFields.add(input); extraKeys.add(spec[1]); extraIdx.add(i); }
                        }
                        if (j > 0) {
                            LinearLayout.LayoutParams metricRowLp = Ui.lp(-1, -2);
                            metricRowLp.topMargin = Ui.px(8);
                            metrics.addView(metricRow, metricRowLp);
                        } else metrics.addView(metricRow);
                    }
                    wrap.addView(metrics);
                    exBox.addView(wrap);
                    continue;
                }
                for (int j = 0; j < sets.length(); j++) {
                    JSONObject st = sets.optJSONObject(j);
                    LinearLayout sr = Ui.row(); sr.setPadding(0, Ui.px(3), 0, Ui.px(3));
                    String classification = Store.setClassificationLabel(st);
                    TextView setNo = Ui.center(classification.isEmpty() ? String.valueOf(j + 1)
                            : classification, classification.isEmpty() ? 13 : 10.5f,
                            classification.isEmpty() ? Theme.TX2 : Theme.ACC2, true);
                    setNo.setSingleLine(true);
                    setNo.setMaxLines(1);
                    setNo.setAutoSizeTextTypeUniformWithConfiguration(7, 13, 1,
                            android.util.TypedValue.COMPLEX_UNIT_SP);
                    setNo.setIncludeFontPadding(false);
                    setNo.setBackground(Ui.ripple(Ui.bgLine(Theme.CARD, Theme.LINE2, Theme.R_BTN)));
                    final int setIndex = j;
                    setNo.setContentDescription("第 " + (j + 1) + " 组，点击设置组类型");
                    setNo.setOnClickListener(v -> {
                        if (syncDraft[0] != null) syncDraft[0].run();
                        openDraftSetClassification(a, draft, isNew, e, setIndex);
                    });
                    LinearLayout.LayoutParams np = Ui.lp(Ui.px(44), Ui.px(44)); np.rightMargin = Ui.px(8);
                    sr.addView(setNo, np);
                    EditText w = Ui.input("0", st == null ? "" : trimNum(st.optDouble("weight", 0)), true);
                    w.setGravity(Gravity.CENTER);
                    boolean bodyweight = Store.locksBodyweightInput(e.optString("name"));
                    if (bodyweight) { w.setText("自重"); w.setEnabled(false); }
                    LinearLayout.LayoutParams wLp = Ui.lp(0, Ui.px(44), 1.15f); wLp.rightMargin = Ui.px(8);
                    sr.addView(editStepper(w, 2.5,
                            Store.isAssisted(e.optString("name")) ? "助力" : null, bodyweight), wLp);
                    EditText r = Ui.input("0", st == null ? "" : trimNum(st.optDouble("reps", 0)), true);
                    r.setGravity(Gravity.CENTER);
                    sr.addView(editStepper(r, 1, null, false), Ui.lp(0, Ui.px(44), .85f));
                    wFields.add(w); rFields.add(r); wIdx.add(i); rIdx.add(j);
                    wrap.addView(sr);
                }
                TextView more = Ui.center("添加一组", 13, Theme.ACC2, Theme.W_MED);
                more.setBackground(Ui.ripple(Ui.bgLine(Theme.ACC_BG, Theme.ACC_LINE, Theme.R_BTN)));
                more.setOnClickListener(v -> {
                    JSONArray ss = e.optJSONArray("sets");
                    JSONObject x = new JSONObject();
                    if (ss != null && ss.length() > 0) {
                        JSONObject last = ss.optJSONObject(ss.length() - 1);
                        try {
                            x.put("weight", last == null ? 0 : last.optDouble("weight", 0));
                            x.put("reps", last == null ? 0 : last.optDouble("reps", 0));
                        } catch (Exception ignored) {}
                    }
                    ss.put(x); paintEx[0].run();
                });
                TextView less = Ui.center("删除末组", 13, Theme.TX2, Theme.W_MED);
                less.setBackground(Ui.ripple(Ui.bgLine(Theme.CARD, Theme.LINE2, Theme.R_BTN)));
                less.setOnClickListener(v -> {
                    JSONArray ss = e.optJSONArray("sets");
                    if (ss != null && ss.length() > 1) ss.remove(ss.length() - 1);
                    paintEx[0].run();
                });
                LinearLayout foot = Ui.row();
                foot.setPadding(0, Ui.px(7), 0, 0);
                foot.addView(more, Ui.lp(0, Ui.px(44), 1));
                if (sets.length() > 1) {
                    LinearLayout.LayoutParams lessLp = Ui.lp(0, Ui.px(44), 1);
                    lessLp.leftMargin = Ui.px(8);
                    foot.addView(less, lessLp);
                }
                wrap.addView(foot);
                exBox.addView(wrap);
            }
        };
        syncDraft[0] = () -> {
            try {
                draft.put("date", etDate.getText().toString().trim());
                draft.put("start", etStart.getText().toString().trim());
                draft.put("end", etEnd.getText().toString().trim());
                draft.put("note", etNote.getText().toString().trim());
                for (int k = 0; k < wFields.size(); k++) {
                    JSONObject st = draft.optJSONArray("exercises").optJSONObject(wIdx.get(k))
                            .optJSONArray("sets").optJSONObject(rIdx.get(k));
                    if (st == null) continue;
                    st.put("weight", Store.parseNum(wFields.get(k).getText().toString(), 0));
                    if (k < rFields.size()) st.put("reps", Store.parseNum(rFields.get(k).getText().toString(), 0));
                }
                for (int k = 0; k < extraFields.size(); k++) {
                    JSONObject st = draft.optJSONArray("exercises").optJSONObject(extraIdx.get(k))
                            .optJSONArray("sets").optJSONObject(0);
                    if (st != null) st.put(extraKeys.get(k),
                            Store.parseNum(extraFields.get(k).getText().toString(), 0));
                }
            } catch (Exception ignored) {}
        };

        root.addView(fieldLabel("日期")); root.addView(etDate);
        LinearLayout timeRow = Ui.actionRow(etStart, etEnd);
        root.addView(Ui.gap(10));
        root.addView(timeRow);
        root.addView(fieldLabel("训练状态")); root.addView(stateBox);
        root.addView(fieldLabel("训练内容")); root.addView(exBox);
        root.addView(Ui.button("添加动作", "line", v -> {
            syncDraft[0].run();
            new Pick(a, draft.optJSONArray("exercises"), () ->
                    App.H.postDelayed(() -> editSession(a, draft, isNew), 180)).open();
        }));
        root.addView(fieldLabel("备注")); root.addView(etNote);
        TextView cancel = Ui.button("取消", "line", v -> App.closeSheet());
        TextView save = Ui.button("保存", "acc", v -> {
            syncDraft[0].run();
            String st = draft.optString("start"), en = draft.optString("end");
            if (!st.isEmpty() && !en.isEmpty() && en.compareTo(st) < 0) { App.toast("结束时间不能早于开始"); return; }
            if (draft.optString("date").isEmpty()) { App.toast("先选一个日期"); return; }
            boolean timingChanged = isNew
                    || !originalDate.equals(draft.optString("date"))
                    || !originalStart.equals(draft.optString("start"))
                    || !originalEnd.equals(draft.optString("end"));
            if (timingChanged) {
                try { Store.applyEditedDuration(draft); }
                catch (Exception e) { App.toast("训练时间格式不正确"); return; }
            }
            draft.remove("__edit_original_date");
            draft.remove("__edit_original_start");
            draft.remove("__edit_original_end");
            JSONArray all = Store.sessions();
            if (isNew) all.put(draft);
            else {
                boolean found = false;
                for (int i = 0; i < all.length(); i++) {
                    JSONObject s = all.optJSONObject(i);
                    if (s != null && draft.optString("id").equals(s.optString("id"))) { try { all.put(i, draft); } catch (Exception ignored) {} found = true; break; }
                }
                if (!found) all.put(draft);
            }
            Store.save();

            App.closeSheet();
            if (a instanceof MainActivity) ((MainActivity) a).refreshRecordsPage();
            App.vibe(10);
        });
        LinearLayout footer = Ui.col();
        footer.addView(Ui.divider());
        LinearLayout btnRow = Ui.actionRow(cancel, save);
        btnRow.setPadding(0, Ui.px(12), 0, 0);
        footer.addView(btnRow);
        paintStates[0].run(); paintEx[0].run();
        App.openSheetWithFooter((isNew ? "新建 " : "编辑 ") + Store.dateCN(draft.optString("date")), root, footer);
    }

    private static void openDraftSetClassification(Activity a, JSONObject draft, boolean isNew,
                                                   JSONObject exercise, int index) {
        JSONArray sets = exercise == null ? null : exercise.optJSONArray("sets");
        JSONObject set = sets == null ? null : sets.optJSONObject(index);
        if (set == null) return;
        final boolean[] chosen = {false};
        LinearLayout body = Ui.col();
        body.addView(draftSetTypeRow("普通组", "独立计为 1 组", v -> {
            chosen[0] = true;
            applyDraftSetType(set, "working", "");
            finishDraftSetEdit(a, draft, isNew, sets);
        }));
        body.addView(draftSetTypeRow("热身组", "保留记录，不计入正式训练数据", v -> {
            chosen[0] = true;
            applyDraftSetType(set, "warmup", "");
            finishDraftSetEdit(a, draft, isNew, sets);
        }));
        body.addView(draftSetTypeRow("并入上一组递减", "多段重量与次数保留，合计只算 1 组", v -> {
            if (!applyDraftDropSet(sets, index)) return;
            chosen[0] = true;
            finishDraftSetEdit(a, draft, isNew, sets);
        }));
        body.addView(draftSetTypeRow("超级组", "选择 A/B/C 关联记录内其他动作", v -> {
            chosen[0] = true;
            openDraftSupersetPicker(a, draft, isNew, exercise, index);
        }));
        body.addView(draftSetTypeRow("自定义标记", "只做标记，不改变统计", v ->
                App.askText("自定义组标记", set.optString("set_label"), "例如 顶组、暂停组", label -> {
                    String value = label.trim();
                    if (value.isEmpty()) return;
                    chosen[0] = true;
                    applyDraftSetType(set, "custom", value);
                    finishDraftSetEdit(a, draft, isNew, sets);
                })));
        App.openSheet("第 " + (index + 1) + " 组 · 组类型", body,
                () -> { if (!chosen[0]) App.H.postDelayed(() -> editSession(a, draft, isNew), 160); });
    }

    private static View draftSetTypeRow(String title, String detail, View.OnClickListener listener) {
        LinearLayout row = Ui.settingsRow(title, detail, "", listener, false);
        row.setMinimumHeight(Ui.px(58));
        return row;
    }

    private static void applyDraftSetType(JSONObject set, String type, String label) {
        if (set == null) return;
        clearDraftSetType(set);
        try {
            if (!"working".equals(type)) set.put("set_type", type);
            if (label != null && !label.trim().isEmpty()) set.put("set_label", label.trim());
        } catch (Exception ignored) {}
    }

    private static boolean applyDraftDropSet(JSONArray sets, int index) {
        if (sets == null || index <= 0) {
            App.toast("递减段前面需要有一组");
            return false;
        }
        JSONObject previous = sets.optJSONObject(index - 1);
        JSONObject current = sets.optJSONObject(index);
        if (previous == null || current == null) return false;
        if (Store.isWarmupSet(previous)) {
            App.toast("热身组不能作为递减组起始段");
            return false;
        }
        String previousType = previous.optString("group_type");
        if (!previousType.isEmpty() && !"drop_set".equals(previousType)) {
            App.toast("上一组已有关联，请先改为普通组");
            return false;
        }
        String groupId = previous.optString("group_id").trim();
        try {
            int position;
            if ("drop_set".equals(previousType) && !groupId.isEmpty()) {
                position = Math.max(2, previous.optInt("group_position", 1) + 1);
            } else {
                groupId = Store.newId();
                clearDraftSetType(previous);
                previous.put("group_id", groupId);
                previous.put("group_type", "drop_set");
                previous.put("group_label", "递减");
                previous.put("group_round", 1);
                previous.put("group_position", 1);
                position = 2;
            }
            clearDraftSetType(current);
            current.put("set_type", "drop");
            current.put("group_id", groupId);
            current.put("group_type", "drop_set");
            current.put("group_label", "递减");
            current.put("group_round", 1);
            current.put("group_position", position);
            normalizeDraftDropGroups(sets);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static void normalizeDraftDropGroups(JSONArray sets) {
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
                clearDraftSetType(members.get(0));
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

    private static void openDraftSupersetPicker(Activity a, JSONObject draft, boolean isNew,
                                                JSONObject exercise, int index) {
        JSONArray sets = exercise == null ? null : exercise.optJSONArray("sets");
        JSONObject current = sets == null ? null : sets.optJSONObject(index);
        if (current == null) return;
        final boolean[] chosen = {false};
        LinkedHashMap<String, String> groups = draftSupersetGroups(draft);
        LinearLayout body = Ui.col();
        for (Map.Entry<String, String> entry : groups.entrySet()) {
            String label = entry.getKey();
            String groupId = entry.getValue();
            boolean selected = groupId.equals(current.optString("group_id"));
            body.addView(draftSetTypeRow("超级组 " + label,
                    selected ? "当前已加入" : "加入这个组合", v -> {
                        chosen[0] = true;
                        applyDraftSuperset(draft, exercise, current, label, groupId);
                        finishDraftSetEdit(a, draft, isNew, sets);
                    }));
        }
        String next = nextDraftSupersetLabel(groups.keySet());
        body.addView(draftSetTypeRow("新建超级组 " + next,
                "自动编号，不需要输入名称", v -> {
                    chosen[0] = true;
                    applyDraftSuperset(draft, exercise, current, next, "");
                    finishDraftSetEdit(a, draft, isNew, sets);
                }));
        App.openSheet("选择超级组", body,
                () -> { if (!chosen[0]) App.H.postDelayed(() -> editSession(a, draft, isNew), 160); });
    }

    private static LinkedHashMap<String, String> draftSupersetGroups(JSONObject draft) {
        LinkedHashMap<String, String> groups = new LinkedHashMap<>();
        JSONArray exercises = draft == null ? null : draft.optJSONArray("exercises");
        for (int i = 0; exercises != null && i < exercises.length(); i++) {
            JSONObject exercise = exercises.optJSONObject(i);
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

    private static void applyDraftSuperset(JSONObject draft, JSONObject exercise, JSONObject set,
                                           String label, String requestedGroupId) {
        String groupId = requestedGroupId == null ? "" : requestedGroupId.trim();
        boolean sameGroup = !groupId.isEmpty() && groupId.equals(set.optString("group_id"));
        String resolved = groupId.isEmpty() ? Store.newId() : groupId;
        String exerciseId = exercise.optString("id");
        int round = sameGroup && set.has("group_round")
                ? Math.max(1, set.optInt("group_round", 1))
                : nextDraftSupersetRound(draft, resolved, exerciseId);
        int position = sameGroup && set.has("group_position")
                ? Math.max(1, set.optInt("group_position", 1))
                : draftSupersetPosition(draft, resolved, exerciseId);
        clearDraftSetType(set);
        try {
            set.put("group_id", resolved);
            set.put("group_type", "superset");
            set.put("group_label", label);
            set.put("group_round", round);
            set.put("group_position", position);
        } catch (Exception ignored) {}
    }

    private static int nextDraftSupersetRound(JSONObject draft, String groupId, String exerciseId) {
        int max = 0;
        JSONArray exercises = draft == null ? null : draft.optJSONArray("exercises");
        for (int i = 0; exercises != null && i < exercises.length(); i++) {
            JSONObject exercise = exercises.optJSONObject(i);
            if (exercise == null || !exerciseId.equals(exercise.optString("id"))) continue;
            JSONArray sets = exercise.optJSONArray("sets");
            for (int j = 0; sets != null && j < sets.length(); j++) {
                JSONObject set = sets.optJSONObject(j);
                if (set != null && groupId.equals(set.optString("group_id")))
                    max = Math.max(max, Math.max(1, set.optInt("group_round", 1)));
            }
        }
        return max + 1;
    }

    private static int draftSupersetPosition(JSONObject draft, String groupId, String exerciseId) {
        int max = 0;
        JSONArray exercises = draft == null ? null : draft.optJSONArray("exercises");
        for (int i = 0; exercises != null && i < exercises.length(); i++) {
            JSONObject exercise = exercises.optJSONObject(i);
            JSONArray sets = exercise == null ? null : exercise.optJSONArray("sets");
            for (int j = 0; sets != null && j < sets.length(); j++) {
                JSONObject set = sets.optJSONObject(j);
                if (set == null || !groupId.equals(set.optString("group_id"))) continue;
                int position = Math.max(1, set.optInt("group_position", 1));
                if (exerciseId.equals(exercise.optString("id"))) return position;
                max = Math.max(max, position);
            }
        }
        return max + 1;
    }

    private static String nextDraftSupersetLabel(Set<String> used) {
        for (char c = 'A'; c <= 'Z'; c++) {
            String label = String.valueOf(c);
            if (!used.contains(label)) return label;
        }
        for (int i = 1; ; i++) {
            String label = "S" + i;
            if (!used.contains(label)) return label;
        }
    }

    private static void clearDraftSetType(JSONObject set) {
        if (set == null) return;
        set.remove("set_type");
        set.remove("set_label");
        set.remove("group_id");
        set.remove("group_type");
        set.remove("group_label");
        set.remove("group_round");
        set.remove("group_position");
    }

    private static void finishDraftSetEdit(Activity a, JSONObject draft, boolean isNew, JSONArray sets) {
        normalizeDraftDropGroups(sets);
        App.closeSheet();
        App.vibe(6);
        App.H.postDelayed(() -> editSession(a, draft, isNew), 190);
    }

    private static View editStepper(final EditText input, final double step,
                                    String prefix, boolean locked) {
        LinearLayout row = Ui.row();
        row.setBackground(Ui.bgLine(Theme.CARD, Theme.LINE2, 11));
        input.setBackgroundColor(Color.TRANSPARENT);
        input.setPadding(0, 0, 0, 0);
        IconView minus = IconView.make("minus", 18, Theme.TX3);
        IconView plus = IconView.make("plus", 18, Theme.TX3);
        minus.setContentDescription("减");
        plus.setContentDescription("加");
        row.addView(minus, Ui.lp(Ui.px(34), -1));
        if (prefix != null && !prefix.isEmpty()) {
            TextView label = Ui.tv(prefix, 10.5f, Theme.ACC2, Theme.W_SEMI);
            row.addView(label);
        }
        row.addView(input, Ui.lp(0, -1, 1));
        row.addView(plus, Ui.lp(Ui.px(34), -1));
        if (locked) {
            minus.setAlpha(.24f); plus.setAlpha(.24f);
            minus.setEnabled(false); plus.setEnabled(false);
        } else {
            minus.setOnClickListener(v -> adjustDraftInput(input, -step));
            plus.setOnClickListener(v -> adjustDraftInput(input, step));
        }
        return row;
    }

    private static void adjustDraftInput(EditText input, double delta) {
        double value = Store.parseNum(input.getText().toString(), 0);
        value = Math.max(0, Math.round((value + delta) * 10) / 10.0);
        input.setText(trimNum(value));
        input.setSelection(input.length());
        App.vibe(3);
    }

    private static String trimNum(double v) {
        if (v == 0) return "";
        if (Math.abs(v - Math.rint(v)) < 0.001) return String.valueOf((long) Math.rint(v));
        return String.format(java.util.Locale.US, "%.1f", v);
    }

    /** 补记/编辑时用的简版多选器（AlertDialog，不替换当前编辑弹层）。 */
    private static void simplePick(final Activity a, final JSONArray target, final Action changed) {
        LinearLayout root = Ui.col(); root.setPadding(Ui.px(16), Ui.px(12), Ui.px(16), Ui.px(4));
        final EditText search = Ui.input("搜动作名", "", false);
        root.addView(search);
        final LinearLayout tiles = Ui.col(); root.addView(tiles);
        final Action[] paint = new Action[1];
        paint[0] = () -> {
            tiles.removeAllViews();
            String q = search.getText().toString().trim().toLowerCase();
            List<View> list = new ArrayList<>();
            for (Iterator<String> it = Store.exercises().keys(); it.hasNext();) { String n = it.next();
                if (!Store.catalogShows(n)) continue;
                if (!q.isEmpty() && !n.toLowerCase().contains(q)) continue;
                boolean on = false;
                for (int i = 0; i < target.length(); i++) {
                    JSONObject e = target.optJSONObject(i);
                    if (e != null && n.equals(e.optString("name"))) { on = true; break; }
                }
                final String nm = n;
                TextView t = Ui.center(n, 12.5f, on ? Theme.ACC : Theme.TX, true);
                t.setMinHeight(Ui.px(42)); t.setMaxLines(2);
                t.setPadding(Ui.px(6), Ui.px(6), Ui.px(6), Ui.px(6));
                t.setBackground(Ui.bg(on ? Theme.ACC_BG : Theme.CARD2, 18));
                t.setOnClickListener(v -> { toggleIn(target, nm); paint[0].run(); });
                list.add(t);
                if (list.size() >= 90) break;
            }
            if (list.isEmpty()) list.add(Ui.center("没找到动作", 13, Theme.TX3, false));
            wrap(tiles, list, 3);
        };
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { paint[0].run(); }
        });
        paint[0].run();
        ScrollView sv = Ui.pageScroll(); sv.addView(root);
        int listH = Math.min(Ui.px(420), Math.round(Store.ctx.getResources().getDisplayMetrics().heightPixels * 0.55f));
        sv.setLayoutParams(new LinearLayout.LayoutParams(-1, listH));
        LinearLayout body = Ui.col(); body.addView(sv);
        final android.app.Dialog[] dref = new android.app.Dialog[1];
        dref[0] = App.dialog("添加动作", body, "完成", "acc", () -> dref[0].dismiss());
        dref[0].setOnDismissListener(d -> changed.run());
    }

    // ---------------------------------------------------------------- 记录卡片

    static View recordCard(final Activity a, final JSONObject s) {
        LinearLayout c = Ui.card();
        Ui.pad(c, Theme.PAD_H, 9, Theme.PAD_H, 9);

        /* 两行摘要：第一行突出时长和状态，第二行承载训练量与消耗估算。 */
        String duration = recordDuration(Store.sessMin(s));
        String state = s.optString("state");
        LinearLayout summaryBand = Ui.col();
        summaryBand.setPadding(0, Ui.px(1), 0, 0);
        LinearLayout timeRow = Ui.row();
        timeRow.setGravity(Gravity.CENTER_VERTICAL);
        String volume = Store.volOf(s) > 0 ? Store.tVol(s) : "—";
        TextView durationText = Ui.tv(duration, Theme.S_BODY, Theme.TX, Theme.W_SEMI);
        durationText.setSingleLine(true);
        timeRow.addView(durationText);
        addRecordSummaryDivider(timeRow);
        TextView stateText = Ui.tv(state.isEmpty() ? "未评价" : state,
                Theme.S_BODY, state.isEmpty() ? Theme.TX3 : Theme.TX, Theme.W_SEMI);
        stateText.setSingleLine(true);
        timeRow.addView(stateText);
        timeRow.addView(new View(Store.ctx), Ui.lp(0, 1, 1));
        IconView more = Ui.more(v -> recordMenu(a, s));
        LinearLayout.LayoutParams moreLp = Ui.lp(Ui.px(28), Ui.px(28));
        moreLp.leftMargin = Ui.px(4);
        timeRow.addView(more, moreLp);
        summaryBand.addView(timeRow);

        LinearLayout amountRow = Ui.row();
        amountRow.setGravity(Gravity.CENTER_VERTICAL);
        amountRow.setPadding(0, Ui.px(6), 0, 0);
        TextView setsText = Ui.tv(Store.sessionSetCountText(s), Theme.S_NOTE, Theme.TX2, Theme.W_MED);
        setsText.setSingleLine(true);
        setsText.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        Ui.fitSingleLine(setsText, 8, Theme.S_NOTE);
        amountRow.addView(setsText);
        TextView volumeText = Ui.tv(volume, Theme.S_NOTE, Theme.TX2, Theme.W_MED);
        volumeText.setSingleLine(true);
        volumeText.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        Ui.fitSingleLine(volumeText, 8, Theme.S_NOTE);
        LinearLayout.LayoutParams volumeLp = Ui.lp(-2, -2);
        volumeLp.leftMargin = Ui.px(14);
        amountRow.addView(volumeText, volumeLp);
        int estimatedKcal = Store.sessionCalories(s);
        TextView calorieText = Ui.tv(estimatedKcal > 0
                        ? "估算 " + estimatedKcal + " kcal" : "估算 —",
                Theme.S_NOTE, Theme.TX3, Theme.W_MED);
        calorieText.setSingleLine(true);
        calorieText.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        Ui.fitSingleLine(calorieText, 8, Theme.S_NOTE);
        LinearLayout.LayoutParams calorieLp = Ui.lp(-2, -2);
        calorieLp.leftMargin = Ui.px(14);
        amountRow.addView(calorieText, calorieLp);
        summaryBand.addView(amountRow);
        c.addView(summaryBand);

        /* 动作标题只显示名称，组数和容量不再重复。 */
        JSONArray es = s.optJSONArray("exercises");
        if (es == null || es.length() == 0) {
            TextView t = Ui.tv("这条记录没有动作明细", Theme.S_BODY, Theme.TX3, Theme.W_REG);
            t.setPadding(0, Ui.px(7), 0, 0);
            c.addView(t);
        } else {
            View firstDivider = Ui.divider();
            LinearLayout.LayoutParams firstDividerLp = Ui.lp(-1, 1);
            firstDividerLp.topMargin = Ui.px(4);
            firstDividerLp.bottomMargin = Ui.px(2);
            c.addView(firstDivider, firstDividerLp);
            for (int i = 0; i < es.length(); i++) {
                JSONObject e = es.optJSONObject(i);
                if (e != null) c.addView(recordExercise(s, e, i));
            }
        }
        /* 5. 备注 */
        if (!s.optString("note").isEmpty()) {
            LinearLayout noteBox = Ui.col();
            Ui.pad(noteBox, 0, 8, 0, 0);
            LinearLayout.LayoutParams np = Ui.lp(-1, -2);
            np.topMargin = Ui.px(12);
            noteBox.setLayoutParams(np);
            noteBox.addView(Ui.eyebrow("备注"));
            TextView note = Ui.tv(s.optString("note"), Theme.S_BODY, Theme.TX2, Theme.W_REG);
            note.setPadding(0, Ui.px(4), 0, 0);
            note.setMaxLines(4);
            noteBox.addView(note);
            c.addView(noteBox);
        }
        return c;
    }

    private static void addRecordSummaryDivider(LinearLayout row) {
        View divider = new View(Store.ctx);
        divider.setBackgroundColor(Theme.LINE2);
        LinearLayout.LayoutParams lp = Ui.lp(1, Ui.px(18));
        lp.leftMargin = Ui.px(10);
        lp.rightMargin = Ui.px(10);
        row.addView(divider, lp);
    }

    private static String recordDuration(int min) {
        if (min <= 0) return "—";
        int h = min / 60, m = min % 60;
        return h > 0 ? h + "时" + (m > 0 ? m + "分" : "") : min + "分";
    }

    /** 一个动作：名称 + 组数容量 + 每一组的重量×次数（重量统一按 kg 记录，容量按 t 汇总）。 */
    private static View recordExercise(JSONObject session, JSONObject e, int index) {
        String name = e.optString("name");
        JSONArray sets = e.optJSONArray("sets");
        LinearLayout box = Ui.col();
        box.setPadding(0, Ui.px(index == 0 ? 5 : 4), 0, 0);
        if (index > 0) {
            View divider = Ui.divider();
            LinearLayout.LayoutParams dividerLp = Ui.lp(-1, 1);
            dividerLp.bottomMargin = Ui.px(6);
            box.addView(divider, dividerLp);
        }

        LinearLayout head = Ui.row();
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.actionNameBadge(name);
        if (Store.ctx.getResources().getConfiguration().screenWidthDp < 370)
            title.setMaxWidth(Ui.px(150));
        head.addView(title, Ui.lp(-2, -2));
        boolean cardio = Store.isCardio(name);
        if (!cardio) {
            double volume = 0;
            if (sets != null) for (int i = 0; i < sets.length(); i++)
                volume += Store.setVol(name, sets.optJSONObject(i), Store.sessionBodyWeightKg(session));
            String stats = Store.setCountText(sets)
                    + (volume > 0 ? "  " + Store.tText(volume) : "");
            TextView detail = Ui.tv(stats, Theme.S_NOTE, Theme.TX3, Theme.W_REG);
            Ui.fitSingleLine(detail, 8, Theme.S_NOTE);
            LinearLayout.LayoutParams detailLp = Ui.lp(0, -2, 1);
            detailLp.leftMargin = Ui.px(8);
            head.addView(detail, detailLp);
        }
        box.addView(head);

        if (cardio) {
            TextView detail = Ui.tv(cardioRecordText(name, sets), Theme.S_NOTE, Theme.TX2, Theme.W_MED);
            detail.setGravity(Gravity.CENTER);
            detail.setPadding(Ui.px(8), Ui.px(7), Ui.px(8), Ui.px(7));
            detail.setBackground(Ui.bgLine(android.graphics.Color.TRANSPARENT, Theme.LINE2, 9));
            LinearLayout.LayoutParams detailLp = Ui.lp(-1, -2);
            detailLp.topMargin = Ui.px(6);
            box.addView(detail, detailLp);
            return box;
        }

        if (sets == null || sets.length() == 0) {
            TextView empty = Ui.tv("没有记录具体组", Theme.S_NOTE, Theme.TX3, Theme.W_REG);
            empty.setPadding(0, Ui.px(7), 0, 0);
            box.addView(empty);
        } else {
            LinearLayout grid = Ui.col();
            LinearLayout gridRow = null;
            int columns = cardio ? 2 : 4;
            boolean twoLineSets = false;
            for (int i = 0; i < sets.length(); i++) {
                JSONObject candidate = sets.optJSONObject(i);
                if (!setDescriptor(name, candidate).isEmpty()) { twoLineSets = true; break; }
            }
            int setHeight = Ui.px(twoLineSets ? 40 : 30);
            for (int i = 0; i < sets.length(); i++) {
                JSONObject set = sets.optJSONObject(i);
                if (set == null) continue;
                if (i % columns == 0) {
                    gridRow = Ui.row();
                    if (i > 0) {
                        LinearLayout.LayoutParams rowLp = Ui.lp(-1, setHeight);
                        rowLp.topMargin = Ui.px(2);
                        grid.addView(gridRow, rowLp);
                    } else grid.addView(gridRow, Ui.lp(-1, setHeight));
                }
                TextView setRow = Ui.center(setText(name, set), Theme.S_NOTE, Theme.TX, Theme.W_MED);
                setRow.setIncludeFontPadding(false);
                setRow.setGravity(Gravity.CENTER);
                boolean twoLine = !setDescriptor(name, set).isEmpty();
                setRow.setSingleLine(!twoLine);
                setRow.setMaxLines(twoLine ? 2 : 1);
                if (twoLine) setRow.setLineSpacing(0, .9f);
                setRow.setEllipsize(null);
                setRow.setAutoSizeTextTypeUniformWithConfiguration(7, 12, 1,
                        android.util.TypedValue.COMPLEX_UNIT_SP);
                setRow.setBackground(Ui.bgLine(android.graphics.Color.TRANSPARENT, Theme.LINE2, 9));
                setRow.setPadding(Ui.px(2), 0, Ui.px(2), 0);
                LinearLayout.LayoutParams cellLp = Ui.lp(0, setHeight, 1);
                if (i % columns != 0) cellLp.leftMargin = Ui.px(3);
                gridRow.addView(setRow, cellLp);
            }
            int remainder = sets.length() % columns;
            if (remainder != 0 && gridRow != null) {
                for (int i = remainder; i < columns; i++) {
                    LinearLayout.LayoutParams spacerLp = Ui.lp(0, setHeight, 1);
                    if (i != 0) spacerLp.leftMargin = Ui.px(3);
                    gridRow.addView(new View(Store.ctx), spacerLp);
                }
            }
            LinearLayout.LayoutParams gridLp = Ui.lp(-1, -2);
            gridLp.topMargin = Ui.px(8);
            gridLp.bottomMargin = Ui.px(2);
            box.addView(grid, gridLp);
        }
        return box;
    }

    private static String cardioRecordText(String name, JSONArray sets) {
        if (sets == null || sets.length() == 0) return "还没有填写有氧数据";
        JSONObject merged = new JSONObject();
        double distance = 0, minutes = 0, incline = 0, speed = 0;
        for (int i = 0; i < sets.length(); i++) {
            JSONObject set = sets.optJSONObject(i);
            if (set == null) continue;
            distance += set.optDouble("weight", 0);
            minutes += set.optDouble("reps", 0);
            if (incline <= 0) incline = set.optDouble("incline", 0);
            if (speed <= 0) speed = set.optDouble("speed", 0);
        }
        try {
            merged.put("weight", distance); merged.put("reps", minutes);
            merged.put("incline", incline); merged.put("speed", speed);
        } catch (Exception ignored) {}
        return Store.cardioDetailText(name, merged);
    }

    private static String setText(String name, JSONObject x) {
        boolean cardio = Store.isCardio(name);
        String descriptor = setDescriptor(name, x);
        String prefix = descriptor.isEmpty() ? "" : descriptor + "\n";
        String w = trimNum(x.optDouble("weight", 0));
        String r = trimNum(x.optDouble("reps", 0));
        if (cardio) return Store.cardioSetText(name, x.optDouble("weight", 0), x.optDouble("reps", 0));
        if (Store.isAssisted(name))
            return prefix + (w.isEmpty() ? "—" : w) + "kg×"
                    + (r.isEmpty() ? "—" : r);
        if (Store.isWeightedBodyweight(name))
            return prefix + (w.isEmpty() ? "—" : w) + "kg×" + (r.isEmpty() ? "—" : r);
        if (Store.isBW(name)) return prefix + (r.isEmpty() ? "—" : r) + "次";
        return prefix + (w.isEmpty() ? "—kg"
                : w + "kg")
                + "×" + (r.isEmpty() ? "—" : r);
    }

    private static String setDescriptor(String name, JSONObject set) {
        String classification = Store.setClassificationLabel(set);
        String load = Store.isAssisted(name) ? "助力"
                : Store.isWeightedBodyweight(name) ? "负重"
                : Store.isBW(name) ? "自重" : "";
        if (classification.isEmpty()) return load;
        return load.isEmpty() ? classification : classification + " · " + load;
    }

    private static String setLine(String name, JSONArray sets) {
        if (sets == null || sets.length() == 0) return "没有记录具体组";
        boolean cardio = Store.isCardio(name);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < sets.length(); i++) {
            JSONObject x = sets.optJSONObject(i);
            if (x == null) continue;
            if (b.length() > 0) b.append("   ");
            String w = trimNum(x.optDouble("weight", 0));
            String r = trimNum(x.optDouble("reps", 0));
            if (cardio) b.append(Store.cardioSetText(name, x.optDouble("weight", 0), x.optDouble("reps", 0)));
            else if (Store.isWeightedBodyweight(name)) b.append("负重 ").append(w.isEmpty() ? "—" : w)
                    .append("kg × ").append(r.isEmpty() ? "—" : r);
            else b.append(w.isEmpty() ? (Store.isBW(name) ? "自重" : "—") : w)
                    .append(" × ").append(r.isEmpty() ? "—" : r);
        }
        return b.toString();
    }

    /** 记录的二级操作：编辑 / 删除。 */
    private static void recordMenu(final Activity a, final JSONObject s) {
        LinearLayout body = Ui.col();
        body.addView(menuRow("edit", "编辑这条记录", v -> {
            App.closeSheet();
            App.H.postDelayed(() -> editSession(a, copy(s), false), 180);
        }));
        body.addView(menuRow("trash", "删除这条记录", v -> {
            App.closeSheet();
            App.H.postDelayed(() -> App.confirm("删除这条记录",
                    Store.dateCN(s.optString("date")) + " 的记录会一起删除，无法恢复。", () -> {
                        JSONArray all = Store.sessions();
                        for (int i = 0; i < all.length(); i++) {
                            JSONObject x = all.optJSONObject(i);
                            if (x != null && s.optString("id").equals(x.optString("id"))) {

                                all.remove(i);
                                break;
                            }
                        }
                        Store.save();

                        if (a instanceof MainActivity) ((MainActivity) a).refreshRecordsPage();
                        App.vibe(new long[]{0, 60, 80, 60});
                    }), 180);
        }));
        App.openSheet("记录操作", body);
    }

    private static View menuRow(String icon, String label, View.OnClickListener cl) {
        LinearLayout r = Ui.row();
        r.setPadding(Ui.px(6), Ui.px(14), Ui.px(6), Ui.px(14));
        r.setMinimumHeight(Ui.px(52));
        r.setBackground(Ui.ripple(Ui.bg(android.graphics.Color.TRANSPARENT, 12)));
        IconView ic = IconView.make(icon, 18, Theme.TX2);
        ic.setLayoutParams(Ui.lp(Ui.px(24), Ui.px(24)));
        r.addView(ic);
        TextView t = Ui.tv(label, 14, Theme.TX);
        t.setPadding(Ui.px(12), 0, 0, 0);
        r.addView(t);
        r.setOnClickListener(cl);
        return r;
    }

    static void openNewSession(Activity a, String date) {
        String d = date == null || date.isEmpty() ? Store.today() : date;
        JSONObject s = new JSONObject();
        try {
            s.put("id", Store.newId()); s.put("date", d);
            s.put("start", d.equals(Store.today()) ? Store.hm() : "");
            s.put("end", ""); s.put("sec", 0); s.put("state", ""); s.put("note", "");
            s.put("exercises", new JSONArray()); s.put("pending", new JSONArray());
        } catch (Exception ignored) {}
        editSession(a, s, true);
    }

    // ---------------------------------------------------------------- 分析卡片

    static View trendCard(Activity a, String id, List<JSONObject> sessions) {
        final List<JSONObject> ss = sessions == null ? new ArrayList<JSONObject>() : sessions;
        if ("wvol".equals(id)) {
            return weekCard("训练容量", lastMetric(ss, s -> Store.volOf(s)), ss,
                    s -> Store.volOf(s), "每周总容量（重量 × 次数）", "kg", false);
        }
        if ("sets".equals(id)) {
            return weekCard("每周组数", lastInt(ss, s -> Store.setsOf(s), "组"), ss,
                    s -> Store.setsOf(s), "", "组", true);
        }
        if ("cardio".equals(id)) {
            return weekCard("有氧时长", lastInt(ss, s -> Store.cardioMin(s), "分钟"), ss,
                    s -> Store.cardioMin(s), "", "分钟", true);
        }
        if ("time".equals(id)) {
            return weekCard("训练时长", lastTime(ss), ss, s -> Store.sessMin(s),
                    "每周训练分钟数", "分", false);
        }
        if ("heat".equals(id)) return heatCard(ss);
        if ("cat".equals(id)) return catCard(ss);
        if ("ex".equals(id)) return exCard(ss);
        if ("pr".equals(id)) return prCard(ss);
        if ("gap".equals(id)) return gapCard(ss);
        if ("hour".equals(id)) return hourCard(ss);
        if ("weekday".equals(id)) return weekdayCard(ss);
        return null;
    }

    private static String lastMetric(List<JSONObject> ss, Metric m) {
        if (ss.isEmpty()) return "—";
        Buckets b = weekBuckets(ss, m);
        double v = b.vals.get(b.vals.size() - 1);
        return v > 0 ? Store.kgText(v) : "—";
    }

    private static String lastInt(List<JSONObject> ss, Metric m, String unit) {
        if (ss.isEmpty()) return "—";
        Buckets b = weekBuckets(ss, m);
        return (int) Math.round(b.vals.get(b.vals.size() - 1)) + " " + unit;
    }

    private static String lastTime(List<JSONObject> ss) {
        if (ss.isEmpty()) return "—";
        Buckets b = weekBuckets(ss, s -> Store.sessMin(s));
        int v = (int) Math.round(b.vals.get(b.vals.size() - 1));
        return v > 0 ? Store.durText(v) : "—";
    }

    private static View heatCard(List<JSONObject> ss) {
        Map<String, Integer> map = new HashMap<>();
        for (JSONObject s : ss) {
            double sessionBodyWeight = Store.sessionBodyWeightKg(s);
            int v = Store.setsOf(s);
            if (v > 0) map.put(s.optString("date"), (map.containsKey(s.optString("date")) ? map.get(s.optString("date")) : 0) + v);
        }
        int days = map.size();
        if (days == 0) return emptyCard("训练热图", "—", "这段时间还没有训练");
        int weeks = rangeWeeks(ss);
        int[] levels = new int[weeks * 7];
        int max = 1;
        for (int v : map.values()) if (v > max) max = v;
        String start = mondayOf(Store.today());
        start = Store.addDays(start, -(weeks - 1) * 7);
        for (int i = 0; i < levels.length; i++) {
            Integer v = map.get(Store.addDays(start, i));
            if (v == null || v == 0) continue;
            levels[i] = v <= max * .25 ? 1 : v <= max * .55 ? 2 : v <= max * .8 ? 3 : 4;
        }
        LinearLayout body = Ui.col();
        body.addView(new Charts.HeatView(levels, weeks));
        int rate = Math.min(100, Math.round(days * 100f / Math.max(1, App.trendDays > 0 ? App.trendDays : days * 7 / 5)));
        body.addView(statRow("打卡率", rate + "%"));
        body.addView(statRow("训练天数", days + " 天"));
        body.addView(statRow("单日最多", max + " 组"));
        return metricCard("训练热图", days + " 天", body);
    }

    private static View catCard(List<JSONObject> ss) {
        Map<String, Double> map = new HashMap<>();
        for (JSONObject s : ss) {
            JSONArray es = s.optJSONArray("exercises");
            if (es == null) continue;
            double sessionBodyWeight = Store.sessionBodyWeightKg(s);
            for (int i = 0; i < es.length(); i++) {
                JSONObject e = es.optJSONObject(i);
                if (e == null) continue;
                String name = e.optString("name");
                double vol = 0;
                JSONArray sets = e.optJSONArray("sets");
                if (sets != null) for (int j = 0; j < sets.length(); j++)
                    vol += Store.setVol(name, sets.optJSONObject(j), sessionBodyWeight);
                String c = Store.catOf(name);
                map.put(c, (map.containsKey(c) ? map.get(c) : 0) + (vol > 0 ? vol : sets == null ? 1 : sets.length()));
            }
        }
        if (map.isEmpty()) return emptyCard("部位分布", "—", "还没有动作数据");
        List<Map.Entry<String, Double>> arr = new ArrayList<>(map.entrySet());
        Collections.sort(arr, (x, y) -> Double.compare(y.getValue(), x.getValue()));
        double total = 0; for (Map.Entry<String, Double> e : arr) total += e.getValue();
        LinearLayout body = Ui.col();
        for (Map.Entry<String, Double> e : arr) {
            double p = total > 0 ? e.getValue() / total * 100 : 0;
            body.addView(barRow(e.getKey(), (int) Math.round(p) + "%", p, Store.partColor(e.getKey())));
        }
        return metricCard("部位分布", arr.size() + " 个部位", body);
    }

    private static final class Prog {
        String name, first, right;
        double pct;
        boolean neg;
    }

    private static View progList(List<Prog> arr) {
        LinearLayout body = Ui.col();
        for (Prog p : arr) body.addView(progRow(p.name, p.first, p.right, p.neg));
        return body;
    }

    private static View exCard(List<JSONObject> ss) {
        Map<String, double[]> map = new HashMap<>();
        for (JSONObject s : ss) {
            double sessionBodyWeight = Store.sessionBodyWeightKg(s);
            JSONArray es = s.optJSONArray("exercises");
            if (es == null) continue;
            for (int i = 0; i < es.length(); i++) {
                JSONObject e = es.optJSONObject(i);
                if (e == null || Store.isCardio(e.optString("name"))) continue;
                String rawName = e.optString("name");
                String name = Store.analysisExerciseKey(rawName);
                double best = 0;
                JSONArray sets = e.optJSONArray("sets");
                if (sets == null) continue;
                for (int j = 0; j < sets.length(); j++) {
                    JSONObject x = sets.optJSONObject(j);
                    double w = x == null ? 0 : x.optDouble("weight", 0);
                    double r = x == null ? 0 : x.optDouble("reps", 0);
                    double effective = Store.effectiveWeightKg(rawName, w, sessionBodyWeight);
                    double v = r > 0 ? effective * (1 + r / 30.0) : 0;
                    if (v > best) best = v;
                }
                if (best <= 0) continue;
                double[] o = map.get(name);
                if (o == null) map.put(name, new double[]{best, best, 1});
                else { o[1] = best; o[2]++; }
            }
        }
        List<Prog> arr = new ArrayList<>();
        for (Map.Entry<String, double[]> e : map.entrySet()) {
            double[] o = e.getValue();
            if (o[2] < 2) continue;
            Prog p = new Prog();
            p.name = e.getKey();
            p.pct = o[0] > 0 ? (o[1] - o[0]) / o[0] * 100 : 0;
            p.first = "估算 1RM " + (int) Math.round(o[0]) + " → " + (int) Math.round(o[1]) + " kg";
            p.right = (p.pct > 0 ? "+" : "") + (int) Math.round(p.pct) + "%";
            p.neg = p.pct < 0;
            arr.add(p);
        }
        if (arr.isEmpty()) return emptyCard("动作进步", "样本不足", "同一动作练 2 次以上才能比较进步");
        Collections.sort(arr, (x, y) -> Double.compare(y.pct, x.pct));
        return metricCard("动作进步", Math.min(6, arr.size()) + " 个动作", progList(arr.subList(0, Math.min(6, arr.size()))));
    }

    private static final class PR {
        double w, r;
        String date;
    }

    private static View prCard(List<JSONObject> ss) {
        Map<String, PR> map = new HashMap<>();
        for (JSONObject s : ss) {
            JSONArray es = s.optJSONArray("exercises");
            if (es == null) continue;
            for (int i = 0; i < es.length(); i++) {
                JSONObject e = es.optJSONObject(i);
                if (e == null || Store.isCardio(e.optString("name"))) continue;
                String name = e.optString("name");
                JSONArray sets = e.optJSONArray("sets");
                if (sets == null) continue;
                for (int j = 0; j < sets.length(); j++) {
                    JSONObject x = sets.optJSONObject(j);
                    double w = x == null ? 0 : x.optDouble("weight", 0);
                    if (w <= 0) continue;
                    PR o = map.get(name);
                    if (o == null || w > o.w) {
                        o = new PR(); o.w = w; o.r = x.optDouble("reps", 0); o.date = s.optString("date");
                        map.put(name, o);
                    }
                }
            }
        }
        if (map.isEmpty()) return emptyCard("最大重量", "—", "还没有重量记录");
        List<Map.Entry<String, PR>> arr = new ArrayList<>(map.entrySet());
        Collections.sort(arr, (x, y) -> Double.compare(y.getValue().w, x.getValue().w));
        List<Prog> out = new ArrayList<>();
        for (Map.Entry<String, PR> e : arr) {
            PR o = e.getValue();
            Prog p = new Prog(); p.name = e.getKey();
            p.first = Store.mmdd(o.date) + " · " + (int) Math.round(o.r) + " 次";
            p.right = (int) Math.round(o.w) + " kg";
            out.add(p);
            if (out.size() >= 8) break;
        }
        return metricCard("最大重量", out.get(0).right, progList(out));
    }

    private static View gapCard(List<JSONObject> ss) {
        List<String> ds = new ArrayList<>();
        for (JSONObject s : ss) {
            if (s == null) continue;
            String d = s.optString("date");
            if ((s.optJSONArray("exercises") != null && s.optJSONArray("exercises").length() > 0)
                    || !s.optString("start").isEmpty()) if (!ds.contains(d)) ds.add(d);
        }
        Collections.sort(ds);
        if (ds.size() < 3) return emptyCard("训练间隔", "样本不足", "至少练 3 次才能看间隔");
        List<Integer> gaps = new ArrayList<>();
        int sum = 0, longest = 0;
        for (int i = 1; i < ds.size(); i++) {
            int g = (int) Math.round((Store.parseDate(ds.get(i)).getTime() - Store.parseDate(ds.get(i - 1)).getTime()) / 86400000.0);
            if (g <= 0) continue;
            gaps.add(g); sum += g; if (g > longest) longest = g;
        }
        if (gaps.isEmpty()) return emptyCard("训练间隔", "—", "还没法比较间隔");
        LinearLayout body = Ui.col();
        int[][] defs = {{1, 2}, {3, 4}, {5, 999}};
        String[] labels = {"隔 1–2 天", "隔 3–4 天", "隔 5 天以上"};
        for (int i = 0; i < defs.length; i++) {
            int n = 0;
            for (int g : gaps) if (g >= defs[i][0] && g <= defs[i][1]) n++;
            int pct = Math.round(n * 100f / gaps.size());
            body.addView(barRow(labels[i], n + " 次 · " + pct + "%", pct, Theme.ACC));
        }
        body.addView(statRow("最长间隔", longest + " 天"));
        body.addView(statRow("共", gaps.size() + " 个间隔"));
        return metricCard("训练间隔", "平均 " + String.format(Locale.US, "%.1f", sum / (double) gaps.size()) + " 天", body);
    }

    private static View hourCard(List<JSONObject> ss) {
        String[] labels = {"早晨 5-11", "中午 11-14", "下午 14-18", "晚上 18-23", "深夜 23-5"};
        int[][] defs = {{5, 11}, {11, 14}, {14, 18}, {18, 23}, {23, 29}};
        int[] cnt = new int[5];
        int tot = 0;
        for (JSONObject s : ss) {
            if (s == null || s.optString("start").isEmpty()) continue;
            int h = (int) Store.parseNum(s.optString("start").split(":")[0], -1);
            for (int i = 0; i < defs.length; i++) {
                int b = defs[i][1] > 24 ? defs[i][1] - 24 : defs[i][1];
                boolean in = defs[i][1] > 24 ? (h >= defs[i][0] || h < b) : (h >= defs[i][0] && h < b);
                if (in) { cnt[i]++; tot++; break; }
            }
        }
        if (tot == 0) return emptyCard("时段偏好", "—", "记录里没有开始时间");
        LinearLayout body = Ui.col();
        int top = 0;
        for (int i = 0; i < cnt.length; i++) top = Math.max(top, cnt[i]);
        for (int i = 0; i < cnt.length; i++)
            body.addView(barRow(labels[i], cnt[i] + " 次", cnt[i] * 100f / tot, Theme.ACC));
        String metric = labels[0].split(" ")[0];
        for (int i = 0; i < cnt.length; i++) if (cnt[i] == top) { metric = labels[i].split(" ")[0]; break; }
        return metricCard("时段偏好", metric, body);
    }

    private static View weekdayCard(List<JSONObject> ss) {
        int[] cnt = new int[7];
        for (JSONObject s : ss) if (s != null) cnt[Store.parseDate(s.optString("date")).getDay()]++;
        int tot = 0, top = 0;
        for (int v : cnt) { tot += v; top = Math.max(top, v); }
        if (tot == 0) return emptyCard("周几分布", "—", "还没有训练记录");
        List<Double> vals = new ArrayList<>(); List<String> labs = new ArrayList<>();
        for (int i = 1; i <= 7; i++) {
            int d = i % 7;
            vals.add((double) cnt[d]); labs.add(WD[d].replace("周", ""));
        }
        String metric = WD[0];
        for (int i = 0; i < 7; i++) if (cnt[i] == top) { metric = WD[i]; break; }
        LinearLayout body = Ui.col();
        body.addView(new Charts.BarView(vals, labs, "次"));
        return metricCard("周几分布", metric, body);
    }

    // ---------------------------------------------------------------- 照片

    static void importLocalPhoto(byte[] data, String filename) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            int sample = 1;
            while (o.outWidth / sample > 1600 || o.outHeight / sample > 1600) sample *= 2;
            o.inJustDecodeBounds = false; o.inSampleSize = sample;
            Bitmap bm = BitmapFactory.decodeByteArray(data, 0, data.length, o);
            if (bm == null) throw new Exception("无法读取图片");
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            bm.compress(Bitmap.CompressFormat.JPEG, 82, bos);
            bm.recycle();
            String id = Store.newId();
            File f = Store.photoFile(id, "jpg");
            FileOutputStream out = new FileOutputStream(f);
            out.write(bos.toByteArray()); out.close();
            JSONObject p = new JSONObject();
            p.put("id", id); p.put("date", Store.today());
            p.put("angle", "");
            p.put("ext", "jpg");
            Store.photos().put(p);

            Store.save();

            App.vibe(10);
            if (App.act != null) Pages.refreshBody(App.act);
        } catch (Exception e) {
            App.toast("保存失败：" + e.getMessage());
        }
    }

    static void openViewer(final Context c, final List<JSONObject> list, final int index) {
        if (list == null || list.isEmpty()) return;
        final int[] at = {Math.max(0, Math.min(list.size() - 1, index))};
        final LinearLayout root = Ui.col();
        final Action[] paint = new Action[1];
        paint[0] = () -> {
            root.removeAllViews();
            final JSONObject p = list.get(at[0]);
            root.addView(Ui.center(Store.dateCN(p.optString("date")) + " · " + (at[0] + 1) + " / " + list.size(),
                    12.5f, Theme.TX3));

            FrameLayout frame = new FrameLayout(Store.ctx);
            frame.setBackground(Ui.bg(Theme.CARD2, 16));
            frame.setLayoutParams(new LinearLayout.LayoutParams(-1, Ui.px(400)));
            ImageView img = new ImageView(c);
            img.setScaleType(ImageView.ScaleType.FIT_CENTER);
            img.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
            PhotoLoader.load(img, p, 1200);
            frame.addView(img);
            root.addView(frame);

            LinearLayout navRow = Ui.row();
            navRow.setPadding(0, Ui.px(10), 0, 0);
            TextView prev = Ui.button("上一张", "line", v -> {
                if (at[0] > 0) { at[0]--; paint[0].run(); }
            });
            TextView next = Ui.button("下一张", "line", v -> {
                if (at[0] < list.size() - 1) { at[0]++; paint[0].run(); }
            });
            if (at[0] == 0) prev.setAlpha(0.4f);
            if (at[0] == list.size() - 1) next.setAlpha(0.4f);
            navRow.addView(prev, Ui.lp(0, -2, 1));
            LinearLayout.LayoutParams np = Ui.lp(0, -2, 1);
            np.leftMargin = Ui.px(10);
            navRow.addView(next, np);
            root.addView(navRow);

            LinearLayout acts = Ui.row();
            acts.setPadding(0, Ui.px(10), 0, 0);
            TextView del = Ui.button("删除", "danger", v -> App.confirm("删除照片", "这张照片会被永久删除。", () -> {


                PhotoLoader.invalidate(p);
                Store.photoFile(p.optString("id"), p.optString("ext", "jpg")).delete();
                JSONArray all = Store.photos();
                for (int i = 0; i < all.length(); i++) {
                    JSONObject x = all.optJSONObject(i);
                    if (x != null && p.optString("id").equals(x.optString("id"))) {
                        all.remove(i);
                        break;
                    }
                }
                Store.save();

                App.closeSheet();
                if (App.act != null) Pages.refreshBody(App.act);
                App.vibe(20);
            }));
            acts.addView(del, Ui.lp(0, -2, 1));
            LinearLayout.LayoutParams cp = Ui.lp(0, -2, 1);
            cp.leftMargin = Ui.px(10);
            acts.addView(Ui.button("关闭", "line", v -> App.closeSheet()), cp);
            root.addView(acts);
        };
        paint[0].run();
        App.openSheet("形体照片", root);
    }

    static void openPhotoManager(final Activity a) {
        final LinearLayout root = Ui.col();
        final Action[] paint = new Action[1];
        paint[0] = () -> {
            root.removeAllViews();
            List<JSONObject> all = new ArrayList<>();
            JSONArray raw = Store.photos();
            for (int i = 0; i < raw.length(); i++) if (raw.optJSONObject(i) != null) all.add(raw.optJSONObject(i));
            Collections.sort(all, (x, y) -> y.optString("date").compareTo(x.optString("date")));

            TextView add = Ui.button("添加照片", "acc", v -> {
                App.closeSheet();
                App.H.postDelayed(() -> App.pickImage(101), 180);
            });
            LinearLayout.LayoutParams addLp = Ui.lp(-1, Ui.px(46));
            addLp.bottomMargin = Ui.px(12);
            root.addView(add, addLp);

            if (all.isEmpty()) {
                LinearLayout empty = Ui.col();
                empty.setBackground(Ui.bgLine(Theme.CARD, Theme.LINE, 18));
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(Ui.px(16), Ui.px(26), Ui.px(16), Ui.px(26));
                empty.addView(Ui.center("还没有照片", 13.5f, Theme.TX2, true));
                root.addView(empty);
                return;
            }

            LinearLayout card = Ui.card();
            for (int i = 0; i < all.size(); i++) {
                final JSONObject photo = all.get(i);
                final int index = i;
                if (i > 0) card.addView(Ui.divider(16));
                LinearLayout row = Ui.row();
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Ui.px(10), Ui.px(8), Ui.px(8), Ui.px(8));
                ImageView thumb = new ImageView(Store.ctx);
                thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                thumb.setBackground(Ui.bg(Theme.CARD2, 10));
                thumb.setClipToOutline(true);
                PhotoLoader.load(thumb, photo, 128);
                thumb.setOnClickListener(v -> openViewer(a, all, index));
                row.addView(thumb, Ui.lp(Ui.px(48), Ui.px(48)));

                TextView date = Ui.tv(Store.dateCN(photo.optString("date")), Theme.S_BODY,
                        Theme.TX, Theme.W_MED);
                LinearLayout.LayoutParams dateLp = Ui.lp(0, -2, 1);
                dateLp.leftMargin = Ui.px(12);
                row.addView(date, dateLp);

                TextView edit = Ui.mini("修改", "line", v -> askPhotoDate(photo, paint[0]));
                LinearLayout.LayoutParams editLp = Ui.lp(-2, Ui.px(38));
                editLp.leftMargin = Ui.px(8);
                row.addView(edit, editLp);
                TextView delete = Ui.mini("删除", "dan", v -> deletePhoto(a, photo, paint[0]));
                LinearLayout.LayoutParams deleteLp = Ui.lp(-2, Ui.px(38));
                deleteLp.leftMargin = Ui.px(6);
                row.addView(delete, deleteLp);
                card.addView(row);
            }
            root.addView(card);
        };
        paint[0].run();
        App.openSheet("照片管理", root);
    }

    private static void askPhotoDate(final JSONObject photo, final Action repaint) {
        LinearLayout body = Ui.col();
        final EditText date = Ui.input("日期 yyyy-MM-dd", photo.optString("date", Store.today()), false);
        body.addView(date);
        final android.app.Dialog[] ref = new android.app.Dialog[1];
        ref[0] = App.dialog("修改日期", body, "保存", "acc", () -> {
            String value = date.getText().toString().trim();
            if (!value.matches("\\d{4}-\\d{2}-\\d{2}")) {
                App.toast("日期写成 2026-12-01");
                return;
            }
            try { photo.put("date", value); } catch (Exception ignored) {}
            Store.save();

            ref[0].dismiss();
            if (App.act != null) Pages.refreshBody(App.act);
            if (repaint != null) repaint.run();
            App.vibe(5);
        });
    }

    private static void deletePhoto(final Activity a, final JSONObject photo, final Action repaint) {
        App.confirm("删除照片", "删除 " + Store.dateCN(photo.optString("date")) + " 的照片？", () -> {


            PhotoLoader.invalidate(photo);
            Store.photoFile(photo.optString("id"), photo.optString("ext", "jpg")).delete();
            JSONArray arr = Store.photos();
            for (int i = arr.length() - 1; i >= 0; i--) {
                JSONObject x = arr.optJSONObject(i);
                if (x != null && photo.optString("id").equals(x.optString("id"))) {
                    arr.remove(i);
                    break;
                }
            }
            Store.save();

            Pages.refreshBody(a);
            if (repaint != null) repaint.run();
            App.vibe(20);
        });
    }

    // ---------------------------------------------------------------- 设置

    static void openSetting(final Activity a, String key) {
        if (key == null) return;
        if ("exp".equals(key)) { exportBackup(a); App.closeSheet(); return; }
        if ("imp".equals(key)) { App.pickFile(102); App.closeSheet(); return; }
        if ("del".equals(key)) {
            App.confirm("清空所有数据", "训练记录、体重、照片、自定义动作都会被删除，无法恢复。建议先导出备份。", () -> {
                for (int i = 0; i < Store.photos().length(); i++) {
                    JSONObject p = Store.photos().optJSONObject(i);
                    if (p != null) {

                        PhotoLoader.invalidate(p);
                        Store.photoFile(p.optString("id"), p.optString("ext", "jpg")).delete();
                    }
                }

                String[] arrays = {"sessions", "weights", "photos", "templates", "groups", "cats"};
                for (String k : arrays) {
                    try { Store.DATA.put(k, new JSONArray()); } catch (Exception ignored) {}
                }
                JSONArray cs = Store.DATA.optJSONArray("cats");
                for (String c : Store.CATS) cs.put(c);
                try {
                    Store.DATA.put("exercises", new JSONObject());
                    Store.DATA.put("eq", new JSONObject());
                } catch (Exception ignored) {}
                Store.save();

                App.refresh(); App.toast("已清空");
            });
            App.closeSheet(); return;
        }
        final LinearLayout root = Ui.col();
        if ("states".equals(key)) { settingStates(root); return; }
        else if ("lib".equals(key)) { settingLib(a, root); return; }
        else if ("groups".equals(key)) settingGroups(root);
        else if ("rest".equals(key)) { settingRest(root); return; }
        else if ("defsets".equals(key)) { settingDefSets(root); return; }
        else if ("bodyweight".equals(key)) { settingBodyWeight(root); return; }
        else if ("feedback".equals(key)) settingFeedback(root);
        else if ("analysis".equals(key)) settingAnalysis(root);
        else if ("blocks".equals(key)) settingBlocks(root);
        else if ("help".equals(key)) settingHelp(root);
        else { App.toast("暂不支持"); return; }
        App.openSheet(settingTitle(key), root);
    }

    private static String settingTitle(String key) {
        switch (key) {
            case "states": return "训练状态";
            case "lib": return "动作库";
            case "groups": return "动作组";
            case "rest": return "休息时长";
            case "defsets": return "默认训练组数";
            case "bodyweight": return "计算参考体重";
            case "feedback": return "提示音类型";
            case "analysis": return "分析周期";
            case "blocks": return "分析页显示与排序";
            case "help": return "使用说明";
            default: return "设置";
        }
    }

    private static void settingAnalysis(final LinearLayout root) {
        int days = Store.analysisDays();
        LinearLayout card = Ui.cardPad();
        card.addView(Ui.seg(new String[]{"30 天", "90 天", "半年"},
                days == 30 ? 0 : days == 90 ? 1 : 2, v -> {
                    int k = (int) v.getTag();
                    Store.setAnalysisDays(k == 0 ? 30 : k == 1 ? 90 : 180);
                    App.closeSheet();
                    Pages.updateSettingRows();
                }));
        root.addView(card);
    }

    private static void settingStates(final LinearLayout root) {
        final List<String> list = Store.states();
        final Action[] paint = new Action[1];
        paint[0] = () -> {
            root.removeAllViews();
            LinearLayout card = Ui.card();
            for (int i = 0; i < list.size(); i++) {
                final String s = list.get(i);
                if (i > 0) card.addView(Ui.divider(18));
                LinearLayout r = Ui.row();
                r.setPadding(Ui.px(18), Ui.px(7), Ui.px(10), Ui.px(7));
                r.setLayoutParams(Ui.lp(-1, Ui.px(58)));
                r.addView(Ui.tv(s, 15, Theme.TX, true), Ui.lp(0, -2, 1));
                View d = Ui.iconButton("trash", Theme.DANGER, 0, 34, "删除训练状态", null);
                d.setOnClickListener(v -> {
                    if (list.size() <= 1) { App.toast("至少留一个状态"); return; }
                    list.remove(s); Store.setStates(list); paint[0].run();
                });
                r.addView(d);
                card.addView(r);
            }
            TextView add = Ui.center("新增状态", 14, Theme.ACC2, Theme.W_MED);
            add.setMinHeight(Ui.px(58));
            add.setMaxHeight(Ui.px(58));
            add.setBackground(Ui.ripple(Ui.bg(Theme.ACC_BG, Theme.R_BTN)));
            add.setOnClickListener(v -> App.askText("新训练状态", "", "例如：睡眠不足", name -> {
                if (name.trim().isEmpty()) return;
                if (list.contains(name.trim())) { App.toast("已经有了"); return; }
                list.add(name.trim()); Store.setStates(list); paint[0].run();
            }));
            card.addView(Ui.divider(18));
            card.addView(add);
            root.addView(card);
        };
        paint[0].run();
        App.openSheetWithFooter("训练状态", root,
                singleSettingFooter(Ui.button("完成", "acc", v -> App.closeSheet())));
    }

    private static void settingLib(final Activity a, final LinearLayout root) {
        final String[] q = {""};
        final boolean[] customOnly = {false};
        final int[] limit = {100};
        final Action[] paintAll = new Action[1], paintRows = new Action[1];
        final LinearLayout[] rowsHolder = new LinearLayout[1];
        paintRows[0] = () -> {
            LinearLayout rows = rowsHolder[0];
            if (rows == null) return;
            rows.removeAllViews();
            int shown = 0;
            int remaining = limit[0];
            for (final String c : catsOfData()) {
                final List<String> matches = new ArrayList<>();
                for (String n : names(Store.exercises())) {
                    if (!Store.catalogShows(n) || !c.equals(Store.catOf(n))) continue;
                    if (customOnly[0] && Store.catalogPreset(n)) continue;
                    if (!q[0].trim().isEmpty() && !n.toLowerCase().contains(q[0].trim().toLowerCase())) continue;
                    matches.add(n);
                }
                Collections.sort(matches);
                if (matches.isEmpty()) continue;
                if (remaining == 0) {
                    rows.addView(Ui.button("显示更多动作", "line", v -> {
                        limit[0] += 100;
                        paintRows[0].run();
                    }));
                    break;
                }
                shown++;
                LinearLayout card = Ui.card();
                LinearLayout hd = Ui.row();
                hd.setGravity(Gravity.CENTER_VERTICAL);
                hd.setPadding(Ui.px(16), 0, Ui.px(10), 0);
                hd.setLayoutParams(Ui.lp(-1, Ui.px(52)));
                hd.addView(Ui.tv(c, Theme.S_BODY, Theme.TX, Theme.W_SEMI), Ui.lp(0, -2, 1));
                TextView count = Ui.tv(matches.size() + " 个", Theme.S_NOTE, Theme.TX3, Theme.W_REG);
                count.setPadding(0, 0, Ui.px(6), 0);
                hd.addView(count);
                if (!Arrays.asList(Store.CATS).contains(c)) {
                    View del = Ui.iconButton("trash", Theme.DANGER, 0, 34, "删除旧自定义部位", null);
                    del.setOnClickListener(v -> App.confirm("删除部位", "删除「" + c + "」及该部位下的所有动作？", () -> {
                        JSONObject ex = Store.exercises(), eq = Store.eq();
                        for (String n : new ArrayList<String>(names(ex))) if (c.equals(ex.optString(n))) {
                            Store.removeCatalogExercise(n);
                        }
                        JSONArray keep = new JSONArray();
                        for (String x : catsOfData()) if (!x.equals(c)) keep.put(x);
                        try { Store.DATA.put("cats", keep); } catch (Exception ignored) {} Store.save(); paintAll[0].run();
                    }));
                    hd.addView(del);
                }
                card.addView(hd);
                int visible = Math.min(remaining, matches.size());
                remaining -= visible;
                for (int i = 0; i < visible; i++) {
                    final String n = matches.get(i);
                    final boolean builtin = Store.catalogPreset(n);
                    card.addView(Ui.divider(16));
                    LinearLayout r = Ui.row();
                    r.setGravity(Gravity.CENTER_VERTICAL);
                    r.setPadding(Ui.px(16), 0, Ui.px(8), 0);
                    r.setLayoutParams(Ui.lp(-1, Ui.px(52)));
                    TextView nm = Ui.tv(n, Theme.S_NOTE, Theme.TX, Theme.W_MED);
                    nm.setSingleLine(true);
                    nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    r.addView(nm, Ui.lp(0, -2, 1));
                    TextView equipment = Ui.center(Store.eqOf(n), 10.5f, Theme.TX3, Theme.W_REG);
                    equipment.setSingleLine(true);
                    equipment.setBackground(Ui.bg(Theme.CARD2, 8));
                    equipment.setPadding(Ui.px(8), Ui.px(4), Ui.px(8), Ui.px(4));
                    LinearLayout.LayoutParams equipmentLp = Ui.lp(-2, -2);
                    equipmentLp.rightMargin = Ui.px(4);
                    r.addView(equipment, equipmentLp);
                    String modeText = loadModeShortLabel(Store.loadMode(n));
                    TextView mode = Ui.center(modeText, 10.5f, Theme.TX3, Theme.W_REG);
                    mode.setSingleLine(true);
                    mode.setBackground(Ui.bg(Theme.CARD2, 8));
                    mode.setPadding(Ui.px(8), Ui.px(4), Ui.px(8), Ui.px(4));
                    LinearLayout.LayoutParams modeLp = Ui.lp(-2, -2);
                    modeLp.rightMargin = Ui.px(4);
                    r.addView(mode, modeLp);
                    if (builtin) {
                        TextView preset = Ui.center("预设", 10.5f, Theme.TX3, Theme.W_MED);
                        preset.setBackground(Ui.bg(Theme.CARD2, 8));
                        preset.setPadding(Ui.px(9), Ui.px(4), Ui.px(9), Ui.px(4));
                        r.addView(preset);
                    } else {
                        View edit = Ui.iconButton("edit", Theme.ACC2, 0, 34, "编辑自定义动作", null);
                        edit.setOnClickListener(v -> askExercise(a, "编辑动作", n, Store.catOf(n), Store.eqOf(n),
                                Store.loadMode(n), (name, part, equipmentName, loadMode) -> {
                                    try {
                                        Store.exercises().put(n, part);
                                        Store.eq().put(n, equipmentName);
                                        Store.setLoadMode(n, loadMode);
                                    } catch (Exception ignored) {}
                                    Store.save();
                                    paintRows[0].run();
                                }));
                        r.addView(edit);
                        View d = Ui.iconButton("trash", Theme.DANGER, 0, 34, "删除自定义动作", null);
                        d.setOnClickListener(v -> App.confirm("删除动作", "删除「" + n + "」？", () -> {
                            Store.removeCatalogExercise(n); Store.save();
                            paintRows[0].run();
                        }));
                        r.addView(d);
                    }
                    card.addView(r);
                }
                rows.addView(card);
                rows.addView(Ui.gap(10));
                if (visible < matches.size()) {
                    rows.addView(Ui.button("显示更多动作", "line", v -> {
                        limit[0] += 100;
                        paintRows[0].run();
                    }));
                    break;
                }
            }
            if (shown == 0) rows.addView(Ui.center(customOnly[0] && q[0].trim().isEmpty()
                    ? "还没有自定义动作" : "没有找到动作", Theme.S_BODY, Theme.TX3, Theme.W_MED));
        };
        paintAll[0] = () -> {
            root.removeAllViews();
            int customCount = 0, selectableCount = 0;
            for (String name : names(Store.exercises())) {
                if (!Store.catalogShows(name)) continue;
                selectableCount++;
                if (!Store.catalogPreset(name)) customCount++;
            }
            root.addView(Ui.seg(new String[]{
                    "全部 " + selectableCount, "自定义 " + customCount
            }, customOnly[0] ? 1 : 0, v -> {
                boolean next = ((Integer) v.getTag()) == 1;
                if (customOnly[0] == next) return;
                customOnly[0] = next;
                paintAll[0].run();
                App.vibe(3);
            }));
            root.addView(Ui.gap(10));
            EditText search = Ui.input("搜动作名", q[0], false);
            search.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
                @Override public void afterTextChanged(Editable s) {
                    q[0] = s.toString(); limit[0] = 100; paintRows[0].run();
                }
            });
            root.addView(search); root.addView(Ui.gap(10));
            LinearLayout rows = Ui.col(); rowsHolder[0] = rows; root.addView(rows);
            paintRows[0].run();
        };
        paintAll[0].run();

        TextView ex = Ui.button("新建动作", "acc", v -> askExercise(a, "新增动作", null, null, null, null, (name, c, e, loadMode) -> {
                if (Store.exercises().has(name) && Store.catalogShows(name)) { App.toast("已经有了"); return; }
                try { Store.exercises().put(name, c); Store.eq().put(name, e); Store.setLoadMode(name, loadMode); Store.catalogAdd(name); }
                catch (Exception ignored) {}
                Store.save(); paintAll[0].run();
            }));
        LinearLayout footer = Ui.col();
        LinearLayout actions = Ui.row();
        actions.addView(ex, Ui.lp(0, -2, 1));
        View load = Ui.button("导入动作库", "line", v -> App.pickFile(MainActivity.REQ_CATALOG));
        actions.addView(load, Ui.lp(0, -2, 1));
        footer.addView(actions);
        if (Store.importedCatalog()) footer.addView(Ui.button("恢复内置动作库", "line", v ->
                App.confirm("恢复内置动作库", "恢复显示预设和已有自定义动作，不删除训练记录。", () ->
                        applyExerciseCatalog(a, null))));
        footer.setPadding(0, Ui.px(10), 0, 0);
        App.openSheetWithFooter("动作库", root, footer);
    }

    static void loadExerciseCatalog(final Activity a, final Uri uri) {
        AppExecutors.io(() -> {
            try (java.io.InputStream in = a.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IllegalArgumentException("无法读取文件");
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int len;
                while ((len = in.read(buffer)) != -1) {
                    if (len > ExerciseCatalog.MAX_BYTES - out.size())
                        throw new IllegalArgumentException("文件不能超过 2 MB");
                    out.write(buffer, 0, len);
                }
                List<ExerciseCatalog.Entry> entries = ExerciseCatalog.parse(out.toByteArray());
                App.H.post(() -> {
                    if (App.act == null || App.act.isFinishing()) return;
                    App.confirm("替换动作库", "已读到 " + entries.size() + " 个动作。替换后，动作选择器仅显示新库，已有训练、动作组、照片和体重不删除。", () ->
                            applyExerciseCatalog(App.act, entries));
                });
            } catch (Exception e) {
                App.H.post(() -> App.toast("动作库导入失败：" + e.getMessage(), 5000));
            }
        });
    }

    private static void applyExerciseCatalog(Activity a, List<ExerciseCatalog.Entry> entries) {
        try {
            if (!Store.replaceCatalog(entries)) return;
            App.refresh();
            openSetting(a, "lib");
            App.toast(entries == null ? "已恢复内置动作库" : "已导入 " + entries.size() + " 个动作");
        } catch (Exception e) {
            App.toast("无法更新动作库：" + e.getMessage(), 5000);
        }
    }

    private static void settingGroups(final LinearLayout root) {
        final Action[] paint = new Action[1];
        paint[0] = () -> {
            root.removeAllViews();
            JSONArray gs = Store.groups();
            if (gs.length() == 0) {
                TextView t = Ui.center("还没有动作组\n在「添加动作 → 动作库」里选好动作后可以存为动作组", 13, Theme.TX3, false);
                t.setPadding(0, Ui.px(36), 0, Ui.px(36)); root.addView(t); return;
            }
            for (int gi = 0; gi < gs.length(); gi++) { final JSONObject g = gs.optJSONObject(gi); if (g == null) continue;
                LinearLayout card = groupCard(g, true, null, v -> App.confirm(
                        "删除动作组", "删除「" + g.optString("name") + "」？", () -> {
                    removeGroup(g); Store.save(); paint[0].run();
                }));
                root.addView(card);
            }
        };
        paint[0].run();
    }

    private static List<String> names(JSONObject o) {
        List<String> out = new ArrayList<>();
        if (o == null) return out;
        for (Iterator<String> it = o.keys(); it.hasNext();) out.add(it.next());
        return out;
    }

    private static void removeGroup(JSONObject g) {
        JSONArray gs = Store.groups();
        for (int i = 0; i < gs.length(); i++) {
            JSONObject x = gs.optJSONObject(i);
            if (x != null && g.optString("id").equals(x.optString("id"))) { gs.remove(i); break; }
        }
    }

    private static void settingRest(final LinearLayout root) {
        final List<Double> draft = new ArrayList<>();
        JSONArray ps = Store.restPresets();
        for (int i = 0; i < ps.length(); i++) draft.add(ps.optDouble(i, 60));
        final List<EditText> fields = new ArrayList<>();
        final Action[] paint = new Action[1];
        paint[0] = () -> {
            root.removeAllViews(); fields.clear();
            LinearLayout card = Ui.card();
            for (int i = 0; i < draft.size(); i++) {
                final int idx = i;
                if (i > 0) card.addView(Ui.divider(18));
                LinearLayout r = Ui.row();
                r.setPadding(Ui.px(18), Ui.px(7), Ui.px(10), Ui.px(7));
                r.setLayoutParams(Ui.lp(-1, Ui.px(58)));
                EditText e = Ui.input("秒", String.valueOf((int) (double) draft.get(i)), true);
                e.setGravity(Gravity.CENTER);
                e.setLayoutParams(Ui.lp(Ui.px(96), Ui.px(44)));
                fields.add(e);
                r.addView(e);
                TextView unit = Ui.tv("秒", 12.5f, Theme.TX3);
                unit.setPadding(Ui.px(8), 0, 0, 0);
                r.addView(unit);
                r.addView(new android.widget.Space(Store.ctx), Ui.lp(0, 1, 1));
                View d = Ui.iconButton("trash", Theme.DANGER, 0, 32, "删除休息档位", null);
                d.setOnClickListener(v -> {
                    collect(fields, draft);
                    if (draft.size() <= 1) { App.toast("至少保留一个档位"); return; }
                    draft.remove(idx); paint[0].run();
                });
                r.addView(d);
                card.addView(r);
            }
            TextView add = Ui.center("新增档位", 14, Theme.ACC2, Theme.W_MED);
            add.setMinHeight(Ui.px(58));
            add.setMaxHeight(Ui.px(58));
            add.setBackground(Ui.ripple(Ui.bg(Theme.ACC_BG, Theme.R_BTN)));
            add.setOnClickListener(v -> {
                collect(fields, draft);
                if (draft.size() >= 8) { App.toast("最多 8 个档位"); return; }
                double last = draft.isEmpty() ? 60 : draft.get(draft.size() - 1);
                draft.add(Math.min(900, Math.max(10, last + 30))); paint[0].run();
            });
            card.addView(Ui.divider(18));
            card.addView(add);
            root.addView(card);
        };
        TextView reset = Ui.button("恢复默认", "soft", v -> {
            draft.clear(); draft.addAll(Arrays.asList(90.0, 120.0, 180.0, 300.0)); paint[0].run();
        });
        TextView save = Ui.button("完成", "acc", v -> {
            collect(fields, draft);
            JSONArray out = new JSONArray();
            for (double d : draft) out.put((int) Math.max(10, Math.min(900, d)));
            Store.setS("fitlog-rest-presets", out.toString());
            App.restSec = out.optInt(0, 90); App.restTotal = App.restSec;
            App.closeSheet(); App.refresh();
        });
        paint[0].run();
        LinearLayout footer = Ui.col();
        footer.addView(Ui.divider());
        LinearLayout btnRow = Ui.actionRow(reset, save);
        btnRow.setPadding(0, Ui.px(12), 0, 0);
        footer.addView(btnRow);
        App.openSheetWithFooter("休息时长", root, footer);
    }

    private static void collect(List<EditText> fields, List<Double> draft) {
        for (int i = 0; i < fields.size() && i < draft.size(); i++)
            draft.set(i, Store.parseNum(fields.get(i).getText().toString(), 60));
    }

    private static void settingDefSets(final LinearLayout root) {
        final int[] v = {Store.defaultSets()};
        final int[] first = {Store.firstUseSets()};
        final int[] quick = {1, 2, 3, 4, 5, 6, 8, 10, 12};
        LinearLayout card = Ui.cardPad();
        final LinearLayout chips = Ui.row();
        final LinearLayout firstChips = Ui.row();
        final EditText num = Ui.input("组数", String.valueOf(v[0]), true);
        final EditText firstNum = Ui.input("组数", String.valueOf(first[0]), true);
        final Action[] paint = new Action[1];
        paint[0] = () -> {
            chips.removeAllViews();
            List<View> list = new ArrayList<>();
            for (int n : quick) list.add(Ui.chip(n + " 组", n == v[0], x -> {
                v[0] = n; num.setText(String.valueOf(n)); paint[0].run();
            }));
            wrap(chips, list, 5);
            firstChips.removeAllViews();
            List<View> firstList = new ArrayList<>();
            for (int n : quick) firstList.add(Ui.chip(n + " 组", n == first[0], x -> {
                first[0] = n; firstNum.setText(String.valueOf(n)); paint[0].run();
            }));
            wrap(firstChips, firstList, 5);
        };
        card.addView(Ui.tv("常用动作", 13, Theme.TX, Theme.W_SEMI));
        card.addView(Ui.gap(8));
        card.addView(chips); card.addView(Ui.gap(10));
        LinearLayout r = Ui.row();
        r.addView(Ui.tv("自定义", 12.5f, Theme.TX3));
        LinearLayout.LayoutParams numLp = Ui.lp(0, -2, 1);
        numLp.leftMargin = Ui.px(8); numLp.rightMargin = Ui.px(8); r.addView(num, numLp);
        r.addView(Ui.tv("组（1–20）", 11.5f, Theme.TX3)); card.addView(r);
        card.addView(Ui.divider(16));
        card.addView(Ui.tv("首次使用动作", 13, Theme.TX, Theme.W_SEMI));
        card.addView(Ui.gap(8));
        card.addView(firstChips); card.addView(Ui.gap(10));
        LinearLayout firstRow = Ui.row();
        firstRow.addView(Ui.tv("自定义", 12.5f, Theme.TX3));
        LinearLayout.LayoutParams firstNumLp = Ui.lp(0, -2, 1);
        firstNumLp.leftMargin = Ui.px(8); firstNumLp.rightMargin = Ui.px(8);
        firstRow.addView(firstNum, firstNumLp);
        firstRow.addView(Ui.tv("组（1–20）", 11.5f, Theme.TX3));
        card.addView(firstRow);
        root.addView(card);
        TextView save = Ui.button("完成", "acc", x -> {
            int n = (int) Math.max(1, Math.min(20, Store.parseNum(num.getText().toString(), 4)));
            int firstN = (int) Math.max(1, Math.min(20, Store.parseNum(firstNum.getText().toString(), 1)));
            Store.setS("fitlog-default-sets", String.valueOf(n));
            Store.setS("fitlog-first-use-sets", String.valueOf(firstN));
            App.closeSheet(); App.refresh();
        });
        paint[0].run();
        App.openSheetWithFooter("默认训练组数", root, singleSettingFooter(save));
    }

    private static void settingBodyWeight(final LinearLayout root) {
        LinearLayout card = Ui.cardPad();
        LinearLayout r = Ui.row();
        r.addView(Ui.tv("体重", 12.5f, Theme.TX3));
        final EditText e = Ui.input("kg", Store.s("fitlog-bodyweight-fallback", "75"), true);
        LinearLayout.LayoutParams eLp = Ui.lp(0, -2, 1);
        eLp.leftMargin = Ui.px(8); eLp.rightMargin = Ui.px(8); r.addView(e, eLp);
        r.addView(Ui.tv("kg", 12, Theme.TX3)); card.addView(r);
        root.addView(card);
        TextView save = Ui.button("完成", "acc", v -> {
            double kg = Store.parseNum(e.getText().toString(), 75);
            if (kg < 20 || kg > 400) { App.toast("请输入 20–400 之间的体重"); return; }
            Store.setS("fitlog-bodyweight-fallback", String.valueOf(Math.round(kg * 10) / 10.0));
            App.closeSheet(); App.refresh();
        });
        App.openSheetWithFooter("计算参考体重", root, singleSettingFooter(save));
    }

    private static View singleSettingFooter(View action) {
        LinearLayout footer = Ui.col();
        footer.addView(Ui.divider());
        LinearLayout row = Ui.actionRow(action);
        row.setPadding(0, Ui.px(12), 0, 0);
        footer.addView(row);
        return footer;
    }

    private static void settingFeedback(final LinearLayout root) {
        root.removeAllViews();
        LinearLayout card = Ui.cardPad();
        String[] ids = {"bell", "chime", "pulse", "soft", "clear", "wood", "warm", "minimal"};
        String[] names = {"清脆", "和弦", "急促", "柔和", "清亮", "木音", "温和", "简短"};
        List<View> bs = new ArrayList<>();
        for (int i = 0; i < ids.length; i++) {
            final String id = ids[i];
            bs.add(Ui.chipCompact(names[i], id.equals(Store.bellName()), v -> {
                Store.setS("fitlog-opt-bell", id);
                App.syncRemind();
                App.vibe(new long[]{0, 60, 70, 60});
                App.bell(id);
                settingFeedback(root);
            }));
        }
        for (int start = 0; start < bs.size(); start += 4) {
            LinearLayout bells = Ui.row();
            for (int i = start; i < Math.min(start + 4, bs.size()); i++) {
                LinearLayout.LayoutParams lp = Ui.lp(0, Ui.px(46), 1);
                if (i > start) lp.leftMargin = Ui.px(6);
                bells.addView(bs.get(i), lp);
            }
            LinearLayout.LayoutParams rowLp = Ui.lp(-1, -2);
            if (start > 0) rowLp.topMargin = Ui.px(8);
            card.addView(bells, rowLp);
        }
        root.addView(card);
    }

    private static void settingBlocks(final LinearLayout root) {
        final Action[] paint = new Action[1];
        paint[0] = () -> {
            root.removeAllViews();
            final List<String> on = Store.prefsOn();
            List<String> order = new ArrayList<>(on);
            for (String id : Store.BLOCK_IDS) if (!order.contains(id)) order.add(id);
            for (int i = 0; i < order.size(); i++) {
                final String id = order.get(i);
                final int pos = on.indexOf(id);
                LinearLayout r = Ui.row(); r.setPadding(Ui.px(4), Ui.px(7), Ui.px(2), Ui.px(7));
                TextView nm = Ui.tv(Store.BLOCK_NAMES[Arrays.asList(Store.BLOCK_IDS).indexOf(id)], 13.5f,
                        pos >= 0 ? Theme.TX : Theme.TX3, true);
                nm.setLayoutParams(Ui.lp(0, -2, 1)); r.addView(nm);
                View sw = Ui.toggle(pos >= 0); r.addView(sw);
                IconView up = IconView.make("up", 16, pos > 0 ? Theme.TX2 : Theme.TX3);
                up.setLayoutParams(Ui.lp(Ui.px(48), Ui.px(48)));
                up.setContentDescription("上移分析卡片");
                if (android.os.Build.VERSION.SDK_INT >= 26) up.setTooltipText("上移");
                IconView down = IconView.make("down", 16,
                        pos >= 0 && pos < on.size() - 1 ? Theme.TX2 : Theme.TX3);
                down.setLayoutParams(Ui.lp(Ui.px(48), Ui.px(48)));
                down.setContentDescription("下移分析卡片");
                if (android.os.Build.VERSION.SDK_INT >= 26) down.setTooltipText("下移");
                up.setOnClickListener(v -> {
                    if (pos <= 0) return;
                    String t = on.get(pos - 1); on.set(pos - 1, id); on.set(pos, t);
                    Store.setPrefs(on); App.vibe(8); paint[0].run();
                });
                down.setOnClickListener(v -> {
                    if (pos < 0 || pos >= on.size() - 1) return;
                    String t = on.get(pos + 1); on.set(pos + 1, id); on.set(pos, t);
                    Store.setPrefs(on); App.vibe(8); paint[0].run();
                });
                r.setOnClickListener(v -> {
                    if (pos >= 0) {
                        if (on.size() <= 1) { App.toast("至少留一张卡片"); return; }
                        on.remove(pos);
                    } else on.add(id);
                    Store.setPrefs(on); App.vibe(5); paint[0].run();
                });
                r.addView(up); r.addView(down); root.addView(r); root.addView(Ui.gap(5));
            }
        };
        paint[0].run();
    }

    private static void settingHelp(final LinearLayout root) {
        String[][] rows = {
                {"训练", "点「开始」进入本次训练，添加动作后填写每组数据。完成的动作仍可退回修改或删除。"},
                {"休息与提醒", "勾选组可自动开始休息，也可手动选择组间休息。息屏提醒需要允许通知，并避免系统限制后台活动。"},
                {"记录与修改", "在日历选择日期，点「添加记录」进行补记。记录中的动作和组可以继续修改，样式与训练页一致。"},
                {"分析", "选择指标和部位，拖动日期轨道两端设置起止日期；在曲线上滑动可查看对应训练。"},
                {"体重与照片", "记录体重后可滑动曲线查看日期与数值；管理中可调整范围、修改或删除记录。"},
                {"训练热量", "有氧公式：MET × 3.5 × 体重(kg) ÷ 200 × 时间(分钟)。力量训练根据整场时长和组数密度按 3.5–6 MET 估算；有氧时间会从整场时长中扣除，避免重复计算。结果仅作训练参考。"},
                {"本地数据与备份", "训练、体重和照片优先保存在本机。手动导出为一份包含 JSON 和照片的 ZIP。"}
        };
        for (int i = 0; i < rows.length; i++) {
            if (i > 0) root.addView(Ui.divider());
            LinearLayout block = Ui.col();
            block.setPadding(0, Ui.px(12), 0, Ui.px(12));
            block.addView(Ui.tv(rows[i][0], Theme.S_BODY, Theme.TX, Theme.W_SEMI));
            TextView body = Ui.tv(rows[i][1], Theme.S_NOTE, Theme.TX2, Theme.W_REG);
            body.setPadding(0, Ui.px(5), 0, 0);
            body.setLineSpacing(0, 1.35f);
            block.addView(body);
            root.addView(block);
        }
    }

    // ---------------------------------------------------------------- 体重管理

    static void openWeightManager(final Activity a) {
        final LinearLayout root = Ui.col();
        final Action[] paint = new Action[1];
        paint[0] = () -> {
            root.removeAllViews();

            JSONArray ws = Store.weights();
            List<JSONObject> all = new ArrayList<>();
            for (int i = 0; i < ws.length(); i++) if (ws.optJSONObject(i) != null) all.add(ws.optJSONObject(i));
            Collections.sort(all, (x, y) -> x.optString("date").compareTo(y.optString("date")));
            String minDate = all.isEmpty() ? Store.today() : all.get(0).optString("date");
            String maxDate = all.isEmpty() ? minDate : all.get(all.size() - 1).optString("date");
            String mode = Store.s("fitlog-weight-range-mode", "30");
            String selectedStart = Store.s("fitlog-weight-range-start", "");
            String selectedEnd = Store.s("fitlog-weight-range-end", "");
            if (!"custom".equals(mode) || selectedStart.isEmpty() || selectedEnd.isEmpty()) {
                selectedEnd = maxDate;
                selectedStart = "all".equals(mode) ? minDate
                        : Store.addDays(maxDate, -Math.max(1, (int) Store.parseNum(mode, 30)) + 1);
            }
            if (selectedStart.compareTo(minDate) < 0) selectedStart = minDate;
            if (selectedStart.compareTo(maxDate) > 0) selectedStart = maxDate;
            if (selectedEnd.compareTo(selectedStart) < 0) selectedEnd = selectedStart;
            if (selectedEnd.compareTo(maxDate) > 0) selectedEnd = maxDate;

            LinearLayout rangeCard = Ui.card();
            Ui.pad(rangeCard, 14, 12, 14, 12);
            rangeCard.addView(Ui.tv("曲线范围", Theme.S_BODY, Theme.TX, Theme.W_SEMI));
            Charts.DateRangeView range = new Charts.DateRangeView(minDate, maxDate,
                    selectedStart, selectedEnd, (start, end) -> {
                        Store.setS("fitlog-weight-range-mode", "custom");
                        Store.setS("fitlog-weight-range-start", start);
                        Store.setS("fitlog-weight-range-end", end);
                        Pages.refreshBody(a);
                        App.vibe(3);
                    });
            LinearLayout.LayoutParams sliderLp = Ui.lp(-1, Ui.px(62));
            sliderLp.topMargin = Ui.px(5);
            rangeCard.addView(range, sliderLp);
            LinearLayout.LayoutParams rangeLp = Ui.lp(-1, -2);
            rangeLp.bottomMargin = Ui.px(8);
            root.addView(rangeCard, rangeLp);

            TextView addWeight = Ui.button("补记体重", "acc", v -> askWeight("", "", () -> paint[0].run()));
            LinearLayout.LayoutParams addWeightLp = Ui.lp(-1, Ui.px(46));
            addWeightLp.bottomMargin = Ui.px(12);
            root.addView(addWeight, addWeightLp);

            Collections.sort(all, (x, y) -> y.optString("date").compareTo(x.optString("date")));

            if (all.isEmpty()) {
                LinearLayout empty = Ui.col();
                empty.setBackground(Ui.bgLine(Theme.CARD, Theme.LINE, 18));
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(Ui.px(16), Ui.px(26), Ui.px(16), Ui.px(26));
                empty.addView(Ui.center("还没有体重记录", 13.5f, Theme.TX2, true));
                root.addView(empty);
            } else {
                LinearLayout card = Ui.card();
                for (int i = 0; i < all.size(); i++) {
                    final JSONObject w = all.get(i);
                    if (i > 0) card.addView(Ui.divider(16));
                    LinearLayout r = Ui.row();
                    r.setPadding(Ui.px(16), Ui.px(10), Ui.px(8), Ui.px(10));
                    r.setMinimumHeight(Ui.px(58));
                    r.addView(Ui.tv(Store.dateCN(w.optString("date")), Theme.S_BODY,
                            Theme.TX, Theme.W_MED), Ui.lp(0, -2, 1));
                    r.addView(Ui.tv(trimNum(w.optDouble("weight")) + " kg", 15, Theme.TX, true));
                    TextView edit = Ui.mini("修改", "line", v -> askWeight(w.optString("date"),
                            trimNum(w.optDouble("weight")), () -> paint[0].run()));
                    LinearLayout.LayoutParams editLp = Ui.lp(-2, Ui.px(38));
                    editLp.leftMargin = Ui.px(10);
                    r.addView(edit, editLp);
                    TextView delete = Ui.mini("删除", "dan", v -> deleteWeight(a, w, paint[0]));
                    LinearLayout.LayoutParams deleteLp = Ui.lp(-2, Ui.px(38));
                    deleteLp.leftMargin = Ui.px(6);
                    r.addView(delete, deleteLp);
                    card.addView(r);
                }
                root.addView(card);
            }
        };
        paint[0].run();
        App.openSheet("体重记录", root);
    }

    private static void deleteWeight(final Activity a, final JSONObject w, final Action repaint) {
        App.confirm("删除体重记录", "删除 " + Store.dateCN(w.optString("date")) + " 的体重记录？", () -> {

            JSONArray arr = Store.weights();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject x = arr.optJSONObject(i);
                if (x != null && w.optString("date").equals(x.optString("date"))) {
                    arr.remove(i);
                    break;
                }
            }
            Store.save();

            Pages.refreshBody(a);
            if (repaint != null) repaint.run();
            App.vibe(20);
        });
    }

    private static void askWeightRange(final Activity a, final Action repaint) {
        LinearLayout body = Ui.col();
        String savedStart = Store.s("fitlog-weight-range-start", "");
        String savedEnd = Store.s("fitlog-weight-range-end", "");
        final EditText start = Ui.input("开始日期 yyyy-MM-dd",
                savedStart.isEmpty() ? Store.addDays(Store.today(), -29) : savedStart, false);
        final EditText end = Ui.input("结束日期 yyyy-MM-dd",
                savedEnd.isEmpty() ? Store.today() : savedEnd, false);
        body.addView(start);
        body.addView(Ui.gap(8));
        body.addView(end);
        final android.app.Dialog[] ref = new android.app.Dialog[1];
        ref[0] = App.dialog("显示区间", body, "应用", "acc", () -> {
            String from = start.getText().toString().trim();
            String to = end.getText().toString().trim();
            if (!from.matches("\\d{4}-\\d{2}-\\d{2}") || !to.matches("\\d{4}-\\d{2}-\\d{2}")) {
                App.toast("日期写成 2026-11-29");
                return;
            }
            if (from.compareTo(to) > 0) {
                App.toast("开始日期不能晚于结束日期");
                return;
            }
            Store.setS("fitlog-weight-range-start", from);
            Store.setS("fitlog-weight-range-end", to);
            Store.setS("fitlog-weight-range-mode", "custom");
            ref[0].dismiss();
            Pages.refreshBody(a);
            if (repaint != null) repaint.run();
            App.vibe(3);
        });
    }

    /** 单条体重的二级操作，用弹层保持列表不被打断。 */
    private static void weightMenu(final Activity a, final JSONObject w, final Action repaint) {
        LinearLayout body = Ui.col();
        body.addView(menuRow("edit", "修改这一条", v -> {
            App.closeSheet();
            App.H.postDelayed(() -> askWeight(w.optString("date"), trimNum(w.optDouble("weight")),
                    () -> openWeightManager(a)), 180);
        }));
        body.addView(menuRow("trash", "删除这一条", v -> {
            App.closeSheet();
            App.H.postDelayed(() -> {

                JSONArray arr = Store.weights();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject x = arr.optJSONObject(i);
                    if (x != null && w.optString("date").equals(x.optString("date"))) {
                        arr.remove(i);
                        break;
                    }
                }
                Store.save();

                if (App.act != null) Pages.refreshBody(App.act);
                App.vibe(20);
                openWeightManager(a);
            }, 180);
        }));
        App.openSheet(Store.dateCN(w.optString("date")), body);
    }

    /** 补记 / 修改体重：一个日期 + 一个数字，别的不放。 */
    private static void askWeight(String date, String value, final Runnable done) {
        LinearLayout body = Ui.col();
        final EditText d = Ui.input("日期 yyyy-MM-dd", date == null || date.isEmpty() ? Store.today() : date, false);
        body.addView(d);
        body.addView(Ui.gap(8));
        final EditText kg = Ui.input("体重 kg", value == null ? "" : value, true);
        body.addView(kg);
        final android.app.Dialog[] ref = new android.app.Dialog[1];
        ref[0] = App.dialog("记录体重", body, "保存", "acc", () -> {
            String ds = d.getText().toString().trim();
            double v = Store.parseNum(kg.getText().toString(), 0);
            if (!ds.matches("\\d{4}-\\d{2}-\\d{2}")) { App.toast("日期写成 2026-11-27"); return; }
            if (v < 20 || v > 500) { App.toast("请输入 20–500 之间的体重"); return; }
            putWeight(ds, Math.round(v * 10) / 10.0);
            ref[0].dismiss();
            App.vibe(8);
            if (App.act != null) Pages.refreshBody(App.act);
            if (done != null) done.run();
        });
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
        sortByDate(ws);
        Store.save();

    }

    private static void sortByDate(JSONArray arr) {
        List<JSONObject> list = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) list.add(arr.optJSONObject(i));
        Collections.sort(list, (x, y) -> {
            String a = x == null ? "" : x.optString("date");
            String b = y == null ? "" : y.optString("date");
            return a.compareTo(b);
        });
        while (arr.length() > 0) arr.remove(0);
        for (JSONObject o : list) arr.put(o);
    }

    // ---------------------------------------------------------------- 备份导入导出

    private static String csvCell(String v) {
        if (v == null) v = "";
        return v.matches(".*[\",\\r\\n].*") ? "\"" + v.replace("\"", "\"\"") + "\"" : v;
    }

    static String csvRows() {
        StringBuilder b = new StringBuilder("\ufeff");
        String[] head = {"类型", "日期", "开始", "结束", "时长(分)", "状态", "备注", "动作", "组序", "重量(kg)", "次数", "容量(kg)", "体重(kg)", "照片"};
        b.append(joinCsv(head)).append("\r\n");
        List<JSONObject> list = new ArrayList<>();
        for (int i = 0; i < Store.sessions().length(); i++) list.add(Store.sessions().optJSONObject(i));
        Collections.sort(list, (x, y) -> x.optString("date").compareTo(y.optString("date")));
        for (JSONObject s : list) {
            if (s == null) continue;
            int min = Store.sessMin(s);
            JSONArray es = s.optJSONArray("exercises");
            if (es == null || es.length() == 0) {
                b.append(joinCsv(new String[]{"训练", s.optString("date"), s.optString("start"), s.optString("end"),
                        min == 0 ? "" : String.valueOf(min), s.optString("state"), s.optString("note"),
                        "", "", "", "", "", "", ""})).append("\r\n");
            } else for (int i = 0; i < es.length(); i++) {
                JSONObject e = es.optJSONObject(i);
                if (e == null) continue;
                JSONArray sets = e.optJSONArray("sets");
                if (sets == null || sets.length() == 0) continue;
                for (int j = 0; j < sets.length(); j++) {
                    JSONObject x = sets.optJSONObject(j);
                    double w = x == null ? 0 : x.optDouble("weight", 0);
                    double r = x == null ? 0 : x.optDouble("reps", 0);
                    b.append(joinCsv(new String[]{"训练", s.optString("date"), s.optString("start"), s.optString("end"),
                            min == 0 ? "" : String.valueOf(min), s.optString("state"), s.optString("note"),
                            e.optString("name"), String.valueOf(j + 1), trimNum(w), trimNum(r), trimNum(w * r), "", ""})).append("\r\n");
                }
            }
        }
        List<JSONObject> ws = new ArrayList<>();
        for (int i = 0; i < Store.weights().length(); i++) ws.add(Store.weights().optJSONObject(i));
        Collections.sort(ws, (x, y) -> x.optString("date").compareTo(y.optString("date")));
        for (JSONObject w : ws) if (w != null)
            b.append(joinCsv(new String[]{"体重", w.optString("date"), "", "", "", "", "", "", "", "", "", "",
                    trimNum(w.optDouble("weight")), ""})).append("\r\n");
        List<JSONObject> ps = new ArrayList<>();
        for (int i = 0; i < Store.photos().length(); i++) ps.add(Store.photos().optJSONObject(i));
        Collections.sort(ps, (x, y) -> x.optString("date").compareTo(y.optString("date")));
        for (JSONObject p : ps) if (p != null)
            b.append(joinCsv(new String[]{"照片", p.optString("date"), "", "", "", "", "", p.optString("angle"),
                    "", "", "", "", "", "照片/" + p.optString("id")
                    + "." + Store.photoExt(p.optString("ext", "jpg"))})).append("\r\n");
        return b.toString();
    }

    private static String joinCsv(String[] row) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < row.length; i++) {
            if (i > 0) b.append(",");
            b.append(csvCell(row[i]));
        }
        return b.toString();
    }

    static byte[] buildZip() throws Exception {
        return BackupArchive.create().data;
    }

    private static void exportBackup(final Activity a) {
        AppExecutors.io(() -> {
            try {
                final BackupArchive.Result archive = BackupArchive.create();
                final byte[] data = archive.data;
                final String name = "FitLog-备份-" + Store.today() + ".zip";
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Downloads.DISPLAY_NAME, name);
                cv.put(MediaStore.Downloads.MIME_TYPE, "application/zip");
                cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                Uri uri = a.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri == null) throw new Exception("无法创建下载文件");
                App.saveBytes(uri, data);
                App.H.post(() -> {
                    App.vibe(10);
                    String skipped = archive.skippedPhotos > 0
                            ? "，已跳过 " + archive.skippedPhotos + " 张损坏或缺失照片" : "";
                    App.toast("已导出 " + name + " 到下载目录" + skipped);
                });
            } catch (Exception e) {
                App.H.post(() -> App.toast("导出失败：" + e.getMessage()));
            }
        });
    }

    static void importBackup(byte[] data, String filename) {
        if (data == null) { App.toast("导入失败：文件为空"); return; }
        final byte[] bytes = data;
        AppExecutors.io(() -> {
            try {
                JSONObject json = null;
                JSONObject legacyJson = null;
                Map<String, byte[]> photos = new HashMap<>();
                boolean zip = filename != null && filename.toLowerCase().endsWith(".zip");
                if (!zip && bytes.length > 2 && (bytes[0] & 0xff) == 0x50 && (bytes[1] & 0xff) == 0x4b) zip = true;
                if (zip) {
                    ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(bytes), UTF8);
                    ZipEntry e;
                    while ((e = z.getNextEntry()) != null) {
                        String n = e.getName();
                        ByteArrayOutputStream out = new ByteArrayOutputStream();
                        byte[] buf = new byte[8192]; int k;
                        while ((k = z.read(buf)) > 0) out.write(buf, 0, k);
                        byte[] content = out.toByteArray();
                        String low = n.toLowerCase();
                        if (low.endsWith("fitlog-data.json")) {
                            json = new JSONObject(new String(content, "UTF-8"));
                        } else if (low.endsWith("fitlog.json") || low.endsWith("gym.json")) {
                            legacyJson = new JSONObject(new String(content, "UTF-8"));
                        } else if (n.startsWith("照片/") || low.endsWith(".jpg") || low.endsWith(".jpeg")
                                || low.endsWith(".png") || low.endsWith(".webp")
                                || low.endsWith(".heic") || low.endsWith(".heif")) {
                            photos.put(n.substring(n.lastIndexOf('/') + 1), content);
                        }
                    }
                    z.close();
                    if (json == null) json = legacyJson;
                    if (json == null) throw new Exception("压缩包里找不到 fitlog.json");
                } else json = new JSONObject(new String(bytes, "UTF-8"));
                JSONObject wrapped = json.optJSONObject("data");
                if (wrapped != null) json = wrapped;
                Store.importSettings(json.optJSONObject("settings"));
                Store.importProfile(json);
                json = Store.runtimeData(json);
                JSONObject inc = Store.normalize(json);
                inc.put("exercises_seeded", true);
                // A fresh installation can restore the selected catalog from its own backup.
                // Merging into an existing installation never changes its active selection.
                JSONArray backupCatalog = inc.optJSONArray("activeCatalog");
                if (backupCatalog != null && !Store.importedCatalog()
                        && Store.sessions().length() == 0 && Store.weights().length() == 0
                        && Store.photos().length() == 0 && Store.groups().length() == 0) {
                    JSONArray restoredCatalog = new JSONArray();
                    Store.DATA.put("activeCatalog", restoredCatalog);
                    JSONObject parts = inc.getJSONObject("exercises");
                    JSONObject gear = inc.getJSONObject("eq");
                    JSONObject modes = inc.getJSONObject("loadModes");
                    for (int i = 0; i < backupCatalog.length(); i++) {
                        String name = backupCatalog.optString(i);
                        if (name.isEmpty() || !parts.has(name) || Store.catalogShows(name)) continue;
                        restoredCatalog.put(name);
                        Store.exercises().put(name, parts.optString(name));
                        Store.eq().put(name, gear.optString(name));
                        Store.setLoadMode(name, modes.optString(name));
                    }
                }
                int addedS = 0, addedW = 0, addedP = 0, addedE = 0, addedFiles = 0;
                for (String k : names(inc.optJSONObject("exercises"))) {
                    if (!Store.exercises().has(k)) {
                        Store.exercises().put(k, inc.optJSONObject("exercises").optString(k));
                        try { Store.eq().put(k, inc.optJSONObject("eq").optString(k)); } catch (Exception ignored) {}
                        String importedMode = inc.optJSONObject("loadModes") == null ? ""
                                : inc.optJSONObject("loadModes").optString(k);
                        if (!importedMode.isEmpty()) Store.setLoadMode(k, importedMode);
                        addedE++;
                    } else if (Store.configuredLoadMode(k).isEmpty() && inc.optJSONObject("loadModes") != null) {
                        String importedMode = inc.optJSONObject("loadModes").optString(k);
                        if (!importedMode.isEmpty()) Store.setLoadMode(k, importedMode);
                    }
                }
                JSONArray cs = Store.DATA.optJSONArray("cats"), ic = inc.optJSONArray("cats");
                if (ic != null) for (int i = 0; i < ic.length(); i++) {
                    String c = ic.optString(i);
                    boolean has = false;
                    for (int j = 0; j < cs.length(); j++) if (c.equals(cs.optString(j))) has = true;
                    if (!has) cs.put(c);
                }
                JSONArray ss = inc.optJSONArray("sessions");
                for (int i = 0; i < ss.length(); i++) {
                    JSONObject s = ss.optJSONObject(i);
                    if (s == null) continue;
                    int same = -1;
                    for (int j = 0; j < Store.sessions().length(); j++) {
                        JSONObject x = Store.sessions().optJSONObject(j);
                        if (x != null && (x.optString("id").equals(s.optString("id"))
                                || x.optString("date").equals(s.optString("date")))) {
                            same = j; break;
                        }
                    }
                    if (same < 0) { Store.sessions().put(s); addedS++; }
                }
                JSONArray ws = inc.optJSONArray("weights");
                for (int i = 0; i < ws.length(); i++) {
                    JSONObject w = ws.optJSONObject(i);
                    if (w == null) continue;
                    boolean replaced = false;
                    for (int j = 0; j < Store.weights().length(); j++) {
                        JSONObject x = Store.weights().optJSONObject(j);
                        if (x != null && x.optString("date").equals(w.optString("date"))) {
                            Store.weights().put(j, w); replaced = true; break;
                        }
                    }
                    if (!replaced) { Store.weights().put(w); addedW++; }
                }
                JSONArray ps = inc.optJSONArray("photos");
                for (int i = 0; i < ps.length(); i++) {
                    JSONObject p = ps.optJSONObject(i);
                    if (p == null) continue;
                    int same = -1;
                    for (int j = 0; j < Store.photos().length(); j++) {
                        JSONObject x = Store.photos().optJSONObject(j);
                        if (x != null && x.optString("id").equals(p.optString("id"))) { same = j; break; }
                    }
                    if (same < 0) { Store.photos().put(p); addedP++; }
                }
                for (Map.Entry<String, byte[]> e : photos.entrySet()) {
                    String fn = e.getKey();
                    int dot = fn.lastIndexOf('.');
                    String ext = Store.photoExt(dot > 0 ? fn.substring(dot + 1) : "jpg");
                    String base = dot > 0 ? fn.substring(0, dot) : fn;
                    JSONObject found = null;
                    /* 4.0.0 起照片按唯一 ID 命名；旧 ZIP 继续兼容 日期_角度.ext。 */
                    for (int j = 0; j < Store.photos().length(); j++) {
                        JSONObject p = Store.photos().optJSONObject(j);
                        if (p != null && base.equals(p.optString("id"))) { found = p; break; }
                    }
                    if (found == null) {
                        String[] part = fn.split("_");
                        if (part.length < 2) continue;
                        String date = part[0];
                        String angle = dot > date.length() + 1 ? fn.substring(date.length() + 1, dot) : "正面";
                        for (int j = 0; j < Store.photos().length(); j++) {
                            JSONObject p = Store.photos().optJSONObject(j);
                            if (p != null && date.equals(p.optString("date"))
                                    && angle.equals(p.optString("angle", "photo"))) { found = p; break; }
                        }
                    }
                    if (found == null) continue;
                    PhotoLoader.invalidate(found);
                    try { found.put("ext", ext); } catch (Exception ignored) {}
                    PhotoLoader.invalidate(found);
                    FileOutputStream out = new FileOutputStream(Store.photoFile(found.optString("id"), ext));
                    out.write(e.getValue()); out.close(); addedFiles++;
                }
                sortByDate(Store.sessions());
                sortByDate(Store.weights());
                sortByDate(Store.photos());
                boolean saved = Store.saveNow();
                if (!saved) {
                    String detail = Store.lastPersistError();
                    throw new Exception(detail.isEmpty() ? "导入数据无法保存到本机" : detail);
                }
                final String msg = "导入完成 · 训练 " + addedS + " 天，体重 " + addedW + " 条，照片 "
                        + (addedP + addedFiles) + " 张"
                       ;
                App.H.post(() -> { App.refresh(); App.vibe(10); App.toast(msg); });
            } catch (Exception e) {
                final String msg = "导入失败：" + e.getMessage();
                App.H.post(() -> App.toast(msg));
            }
        });
    }
}
