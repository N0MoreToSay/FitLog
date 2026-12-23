package com.fitlog.n0moretosay;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.system.Os;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.TimeZone;
import java.security.MessageDigest;

/** 原生版的数据层：JSON 落盘 + SharedPreferences 设置，键名沿用网页版。 */
final class Store {
    private static final int RANK_DATA_VERSION = 3;
    private static final int DATA_SCHEMA_VERSION = 6;
    private static final int EXERCISE_CATALOG_VERSION = 17;
    private static final String DATA_FILE = "fitlog-data.json";
    private static final String DATA_PREVIOUS_FILE = "fitlog-data.previous.json";
    static final String[] CATS = {"胸", "肩", "背", "腿", "手臂", "腹", "有氧", "其他"};
    static final String[] EQUIP = {"杠铃", "哑铃", "固定器械", "史密斯机", "绳索", "壶铃",
            "弹力带", "单杠/双杠", "无器械", "其他器械"};
    static final String[] CARDIO_EQUIP = {"跑步机", "单车", "椭圆机", "划船机", "滑雪机",
            "跳绳", "游泳", "徒手", "户外", "其他方式"};
    static final String[] STATES = {"状态不错", "力量充沛", "有点疲惫", "状态一般"};
    static final String[] BLOCK_IDS = {"wvol", "sets", "cardio", "time", "heat", "cat", "ex", "pr", "gap", "hour", "weekday"};
    static final String[] BLOCK_NAMES = {"训练容量", "每周组数", "有氧时长", "训练时长", "训练热图", "部位分布", "动作进步", "最大重量", "训练间隔", "时段偏好", "周几分布"};

    static final Map<String, String> LIB_EX = new LinkedHashMap<>();
    static final Map<String, String> LIB_EQ = new LinkedHashMap<>();
    static JSONObject DATA;
    static Context ctx;
    private static SharedPreferences sp;
    private static long dataRevision;
    private static volatile boolean localDataDurable = true;
    private static volatile String lastPersistError = "";

    /** 固定常用部位顺序；自定义部位排在默认部位之后。 */
    static int catRank(String cat) {
        for (int i = 0; i < CATS.length; i++) if (CATS[i].equals(cat)) return i;
        return CATS.length;
    }

    static void init(Context c) {
        ctx = c.getApplicationContext();
        sp = ctx.getSharedPreferences("fitlog", Context.MODE_PRIVATE);
        seedLib();
        load();
        repairWorkoutState();
        applyInstallDefaults();
    }

    static String appVersion() {
        if (ctx == null) return "";
        try {
            android.content.pm.PackageInfo info = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return info.versionName == null ? "" : info.versionName;
        } catch (Exception ignored) { return ""; }
    }

    /** 升级后清掉旧版本遗留的“仍在训练”标记，但保留真正未结束的现场。 */
    private static void repairWorkoutState() {
        if (l("fitlog-start-at", 0) <= 0) return;
        JSONObject session = sessionToday(false);
        JSONObject timing = session == null ? null : session.optJSONObject("timing");
        boolean ended = session == null || session.optLong("t1", 0) > 0
                || !session.optString("end").trim().isEmpty()
                || timing != null && (timing.optLong("ended_at_ms", 0) > 0
                || !timing.optString("ended_at").trim().isEmpty());
        if (ended) setWorkoutStart(0);
    }

    /** 覆盖安装后的首次启动统一休息档位；普通启动不反复覆盖用户修改。 */
    private static void applyInstallDefaults() {
        try {
            if (!b("fitlog-analysis-range-touch-repair", false)) {
                sp.edit()
                        .remove("fitlog-analysis-start")
                        .remove("fitlog-analysis-end")
                        .putBoolean("fitlog-analysis-range-touch-repair", true)
                        .apply();
            }
            long updated = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).lastUpdateTime;
            long applied = l("fitlog-install-defaults-at", 0L);
            if (applied != updated) {
                sp.edit()
                        .putString("fitlog-rest-presets", "[90,120,180,300]")
                        .putLong("fitlog-install-defaults-at", updated)
                        .apply();
            }
        } catch (Exception ignored) {}
    }

    private static void seedLib() {
        if (!LIB_EX.isEmpty()) return;
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(ctx.getAssets().open("libdata.txt"), "UTF-8"));
            String line = r.readLine(); r.close();
            if (line == null) return;
            for (String rec : line.split(";")) {
                String[] p = rec.split("\\|");
                if (p.length == 3) {
                    LIB_EX.put(p[0], p[1]);
                    LIB_EQ.put(p[0], validEquipment(p[2]) ? p[2] : inferEquipment(p[0], p[1]));
                }
            }
            removeLibraryAlias("引体助力机");
            removeLibraryAlias("面拉");
            removeLibraryAlias("坐姿夹腿");
            removeLibraryAlias("器械飞鸟");
            removeLibraryAlias("窄距卧推");
            removeLibraryAlias("窄握杠铃卧推");
            removeLibraryAlias("行走弓步");
            removeLibraryAlias("哑铃锤式弯举");
            removeLibraryAlias("哑铃过顶臂屈伸");
            removeLibraryAlias("髋外展机");
            removeLibraryAlias("髋内收机");
            removeLibraryAlias("腹肌训练机");
            removeLibraryAlias("旋转训练机");
            removeLibraryAlias("哑铃直臂上拉");
            removeLibraryAlias("器械反向飞鸟");
            removeLibraryAlias("器械后束飞鸟");
            LIB_EX.put("泳池游泳", "有氧");
            LIB_EQ.put("泳池游泳", "游泳");
            LIB_EX.put("开放水域游泳", "有氧");
            LIB_EQ.put("开放水域游泳", "户外");
            LIB_EX.put("跑步机爬坡", "有氧");
            LIB_EQ.put("跑步机爬坡", "跑步机");
            addBuiltIn("助力引体向上机", "背");
            addBuiltIn("助力双杠臂屈伸机", "胸");
            addBuiltIn("负重引体向上", "背");
            addBuiltIn("负重双杠臂屈伸", "胸");
            addBuiltIn("胸托划船机", "背");
            addBuiltIn("单臂高位下拉机", "背");
            addBuiltIn("单侧推胸机", "胸");
            addBuiltIn("反向哈克深蹲", "腿");
            addBuiltIn("水平腿举机", "腿");
            addBuiltIn("站姿腿弯举机", "腿");
            addBuiltIns("手臂", "杠铃", "窄距杠铃卧推");
            LIB_EQ.put("锤式弯举", "哑铃");
            LIB_EQ.put("髋外展", "固定器械");
            LIB_EQ.put("髋内收", "固定器械");
            addBuiltIns("胸", "杠铃", "暂停杠铃卧推");
            addBuiltIns("胸", "哑铃", "哑铃地板卧推", "下斜哑铃卧推", "哑铃窄距卧推");
            addBuiltIns("胸", "固定器械", "器械上斜推胸", "器械下斜推胸", "器械单臂推胸");
            addBuiltIns("胸", "固定器械", "单臂上斜推胸机", "双杠臂屈伸机");
            addBuiltIns("胸", "绳索", "高位绳索夹胸", "低位绳索夹胸", "单臂绳索夹胸");
            addBuiltIns("胸", "无器械", "钻石俯卧撑", "下斜俯卧撑", "击掌俯卧撑");
            addBuiltIns("胸", "哑铃", "哑铃对握卧推", "哑铃挤压卧推");

            addBuiltIns("肩", "杠铃", "站姿杠铃推举", "坐姿杠铃推举", "借力推举");
            addBuiltIns("肩", "哑铃", "单臂哑铃肩推", "坐姿哑铃肩推", "哑铃古巴推举", "哑铃Y举");
            addBuiltIns("肩", "绳索", "单臂绳索侧平举", "绳索后束飞鸟", "绳索Y举");
            addBuiltIns("肩", "固定器械", "器械反向飞鸟", "器械后束飞鸟");
            addBuiltIns("肩", "杠铃", "地雷管推举");
            addBuiltIns("肩", "固定器械", "单臂肩推机");
            addBuiltIns("肩", "绳索", "绳索直立划船", "单臂绳索前平举");

            addBuiltIns("背", "单杠/双杠", "中立握引体向上", "窄握引体向上", "反向划船", "毛巾引体向上");
            addBuiltIns("背", "哑铃", "胸托哑铃划船", "双臂哑铃划船");
            addBuiltIns("背", "杠铃", "架上硬拉", "宽握杠铃划船", "反握杠铃划船");
            addBuiltIns("背", "绳索", "单臂绳索划船", "跪姿直臂下拉", "绳索高位划船");
            addBuiltIns("背", "固定器械", "高位下拉机", "单臂划船机", "低位划船机", "胸托T杠划船机");
            addBuiltIns("背", "杠铃", "地雷管划船", "陷阱杠硬拉");
            addBuiltIns("背", "绳索", "中立握高位下拉", "反握高位下拉", "窄握坐姿划船");
            addBuiltIns("背", "固定器械", "器械直臂下拉", "器械上拉", "单臂高位划船机");
            addBuiltIns("背", "单杠/双杠", "肩胛引体向上");
            addBuiltIns("背", "其他器械", "山羊挺身");

            addBuiltIns("腿", "杠铃", "相扑硬拉", "臀推", "泽奇深蹲", "箱式深蹲", "早安式");
            addBuiltIns("腿", "哑铃", "高脚杯深蹲", "哑铃保加利亚分腿蹲", "哑铃登台阶", "哑铃臀桥");
            addBuiltIns("腿", "史密斯机", "史密斯臀推", "史密斯箭步蹲", "史密斯保加利亚分腿蹲");
            addBuiltIns("腿", "固定器械", "钟摆深蹲机", "腰带深蹲机", "单腿腿举", "俯卧腿弯举机",
                    "臀桥机", "髋外展机", "髋内收机", "驴式提踵机");
            addBuiltIns("腿", "绳索", "绳索髋外展", "绳索髋内收", "绳索拉力硬拉");
            addBuiltIns("腿", "无器械", "北欧腿弯举", "西西深蹲", "单腿臀桥", "台阶上步", "行走弓步");
            addBuiltIns("腿", "杠铃", "安全杠深蹲", "相扑深蹲", "杠铃反向箭步蹲");
            addBuiltIns("腿", "哑铃", "哑铃反向箭步蹲", "哑铃相扑深蹲", "单腿哑铃罗马尼亚硬拉");
            addBuiltIns("腿", "固定器械", "单腿腿屈伸", "单腿腿弯举", "腿举机提踵", "哈克机提踵");
            addBuiltIns("腿", "绳索", "绳索保加利亚分腿蹲");

            addBuiltIns("手臂", "杠铃", "EZ杠弯举", "反握杠铃弯举", "窄握杠铃卧推", "JM推举");
            addBuiltIns("手臂", "哑铃", "哑铃集中弯举", "哑铃交替弯举", "哑铃锤式弯举", "哑铃过顶臂屈伸");
            addBuiltIns("手臂", "绳索", "绳索牧师凳弯举", "绳索过顶臂屈伸", "单臂绳索下压", "反握绳索下压");
            addBuiltIns("手臂", "绳索", "直杆三头下压", "绳索三头下压", "V把三头下压", "反握直杆三头下压");
            addBuiltIns("手臂", "固定器械", "器械三头下压");
            addBuiltIns("手臂", "杠铃", "蜘蛛弯举", "腕弯举", "反向腕弯举");
            addBuiltIns("手臂", "哑铃", "哑铃蜘蛛弯举", "哑铃牧师凳弯举", "哑铃腕弯举");
            addBuiltIns("手臂", "绳索", "贝叶斯弯举", "绳索俯身臂屈伸");
            addBuiltIns("手臂", "固定器械", "器械锤式弯举");

            addBuiltIns("腹", "单杠/双杠", "悬垂屈膝举腿");
            addBuiltIns("腹", "无器械", "仰卧举腿", "V字卷腹", "鸟狗式", "空心支撑");
            addBuiltIns("腹", "绳索", "Pallof抗旋转", "绳索转体", "跪姿绳索卷腹");
            addBuiltIns("腹", "固定器械", "腹肌训练机", "旋转训练机");
            addBuiltIns("腹", "无器械", "仰卧交替触踝", "俄罗斯转体", "登山跑", "反向平板支撑");
            addBuiltIns("腹", "其他器械", "下斜板卷腹", "负重平板支撑");

            addBuiltIns("有氧", "跑步机", "跑步机冲刺", "跑步机变速跑");
            addBuiltIns("有氧", "单车", "风阻单车", "卧式健身车");
            addBuiltIns("有氧", "滑雪机", "滑雪机");
            addBuiltIns("有氧", "户外", "登山徒步", "越野跑");
            addBuiltIns("有氧", "游泳", "自由泳", "蛙泳", "仰泳", "蝶泳");
            addBuiltIns("有氧", "单车", "风阻单车间歇");
            addBuiltIns("有氧", "椭圆机", "椭圆机间歇");
            addBuiltIns("有氧", "其他方式", "楼梯机", "台阶训练");
            addBuiltIns("有氧", "户外", "户外快走", "轮滑");

            addBuiltIns("其他", "杠铃", "高翻", "抓举", "挺举");
            addBuiltIns("其他", "其他器械", "雪橇推", "雪橇拉", "药球砸地");
            addBuiltIns("其他", "壶铃", "壶铃高翻", "壶铃抓举");
            addBuiltIns("其他", "壶铃", "土耳其起立", "壶铃推举");
            addBuiltIns("其他", "杠铃", "杠铃推举深蹲", "高翻推举");
            String[] aliases = {"窄距卧推", "窄握杠铃卧推", "行走弓步", "哑铃锤式弯举",
                    "哑铃过顶臂屈伸", "髋外展机", "髋内收机", "腹肌训练机", "旋转训练机",
                    "哑铃直臂上拉", "器械反向飞鸟", "器械后束飞鸟", "三头下压"};
            for (String alias : aliases) removeLibraryAlias(alias);
        } catch (IOException ignored) {}
    }

    private static void addBuiltIn(String name, String category) {
        LIB_EX.put(name, category);
        LIB_EQ.put(name, inferEquipment(name, category));
    }

    private static void addBuiltIns(String category, String equipment, String... names) {
        for (String name : names) {
            LIB_EX.put(name, category);
            LIB_EQ.put(name, normalizeEquipment(equipment, name, category));
        }
    }

    private static void movePresetIfUnchanged(JSONObject exercises, JSONObject equipment, String name,
                                              String oldCategory, String newCategory, String newEquipment)
            throws JSONException {
        if (!oldCategory.equals(exercises.optString(name))) return;
        exercises.put(name, newCategory);
        equipment.put(name, newEquipment);
    }

    private static void movePresetEquipmentIfUnchanged(JSONObject equipment, String name,
                                                        String oldEquipment, String newEquipment)
            throws JSONException {
        if (oldEquipment.equals(equipment.optString(name))) equipment.put(name, newEquipment);
    }

    private static void removeLibraryAlias(String name) {
        LIB_EX.remove(name);
        LIB_EQ.remove(name);
    }

    static String s(String k, String def) {
        try {
            return sp.getString(k, def);
        } catch (ClassCastException ignored) {
            Object raw = sp.getAll().get(k);
            if (!(raw instanceof Number) && !(raw instanceof Boolean)) return def;
            String value = String.valueOf(raw);
            sp.edit().putString(k, value).apply();
            return value;
        }
    }
    static void setS(String k, String v) {
        sp.edit().putString(k, v).apply();
        scheduleSettingSave(k);
    }
    static void setS(String k, int v) {
        sp.edit().putInt(k, v).apply();
        scheduleSettingSave(k);
    }
    static boolean b(String k, boolean def) {
        try {
            return sp.getBoolean(k, def);
        } catch (ClassCastException ignored) {
            Object raw = sp.getAll().get(k);
            boolean value;
            if (raw instanceof Number) value = ((Number) raw).longValue() != 0;
            else if (raw instanceof String) {
                String text = ((String) raw).trim();
                if ("1".equals(text) || "true".equalsIgnoreCase(text)) value = true;
                else if ("0".equals(text) || "false".equalsIgnoreCase(text)) value = false;
                else return def;
            } else return def;
            sp.edit().putBoolean(k, value).apply();
            return value;
        }
    }
    static void setB(String k, boolean v) {
        sp.edit().putBoolean(k, v).apply();
        scheduleSettingSave(k);
    }
    static int i(String k, int def) {
        try {
            return sp.getInt(k, def);
        } catch (ClassCastException ignored) {
            Object raw = sp.getAll().get(k);
            Integer value = preferenceInt(raw);
            if (value == null) return def;
            sp.edit().putInt(k, value).apply();
            return value;
        }
    }
    static void setI(String k, int v) {
        sp.edit().putInt(k, v).apply();
        scheduleSettingSave(k);
    }
    static long l(String k, long def) {
        try {
            return sp.getLong(k, def);
        } catch (ClassCastException ignored) {
            Object raw = sp.getAll().get(k);
            Long value = preferenceLong(raw);
            if (value == null) return def;
            sp.edit().putLong(k, value).apply();
            return value;
        }
    }
    static void setL(String k, long v) {
        sp.edit().putLong(k, v).apply();
        scheduleSettingSave(k);
    }

    /** 训练状态决定首页和常驻通知，开始/结束时同步写盘，避免进程退出后回到旧状态。 */
    static void setWorkoutStart(long value) {
        sp.edit().putLong("fitlog-start-at", value).commit();
    }

    private static Integer preferenceInt(Object raw) {
        if (raw instanceof Number) return ((Number) raw).intValue();
        if (!(raw instanceof String)) return null;
        try { return (int) Double.parseDouble(((String) raw).trim()); }
        catch (NumberFormatException ignored) { return null; }
    }

    private static Long preferenceLong(Object raw) {
        if (raw instanceof Number) return ((Number) raw).longValue();
        if (!(raw instanceof String)) return null;
        try { return (long) Double.parseDouble(((String) raw).trim()); }
        catch (NumberFormatException ignored) { return null; }
    }

    static String opt(String name, boolean def) {
        String v = s("fitlog-opt-" + name, null);
        return v == null ? (def ? "1" : "0") : v;
    }
    static boolean optOn(String name) { return "1".equals(opt(name, true)); }
    static void setOpt(String name, boolean on) { setS("fitlog-opt-" + name, on ? "1" : "0"); }

    static String today() { return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date()); }
    static String hm() { return new SimpleDateFormat("HH:mm", Locale.US).format(new Date()); }
    static String ymd(Date d) { return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(d); }
    static String addDays(String s, int n) {
        try {
            Date d = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(s);
            d.setTime(d.getTime() + n * 86400000L);
            return ymd(d);
        } catch (Exception e) { return s; }
    }

    static int daysBetween(String start, String end) {
        try {
            Date a = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(start);
            Date b = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(end);
            if (a == null || b == null) return 0;
            return (int) Math.round((b.getTime() - a.getTime()) / 86400000.0);
        } catch (Exception ignored) {
            return 0;
        }
    }
    static Date parseDate(String s) {
        try { return new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(s); }
        catch (Exception e) { return new Date(); }
    }
    static String mmdd(String s) {
        Date d = parseDate(s);
        return (d.getMonth() + 1) + "/" + (d.getDate());
    }
    static String dateCN(String s) {
        Date d = parseDate(s);
        String[] wd = {"周日", "周一", "周二", "周三", "周四", "周五", "周六"};
        return (d.getMonth() + 1) + "月" + d.getDate() + "日 " + wd[d.getDay()];
    }
    static String newId() {
        return UUID.randomUUID().toString();
    }

    static void load() {
        JSONObject primary = readDataFile(new File(ctx.getFilesDir(), DATA_FILE));
        JSONObject previous = readDataFile(new File(ctx.getFilesDir(), DATA_PREVIOUS_FILE));
        JSONObject prefV1 = parseData(s("fitlog-data-v1", null));
        JSONObject prefMirror = parseData(s("fitlog-data-mirror", null));
        JSONObject legacy = parseData(ctx.getSharedPreferences("fitlog_native", Context.MODE_PRIVATE)
                .getString("data", null));
        try {
            JSONObject selected = isCanonicalSnapshot(primary) ? primary
                    : chooseData(primary, previous, prefV1, prefMirror, legacy);
            boolean selectedFromLegacy = selected == legacy;
            boolean selectedFromPrimary = selected == primary;
            JSONObject selectedSource = selected;
            JSONObject storedSettings = selected == null ? null : selected.optJSONObject("settings");
            selected = runtimeData(selected);
            boolean needsPersist = primary == null || selected == null || !selectedFromPrimary
                    || !isCanonicalSnapshot(primary) || requiresNormalization(selected);
            DATA = normalize(selected);
            JSONObject settings = storedSettings != null ? storedSettings : DATA.optJSONObject("settings");
            if (selectedFromPrimary) importMissingSettings(settings);
            else importSettings(settings);
            importProfile(selectedSource);
            if (selectedFromLegacy) importLegacySettings(legacy);
            localDataDurable = true;
            if (needsPersist) persist(false);
        } catch (Exception e) {
            try {
                JSONObject fallback = chooseData(previous, prefV1, prefMirror, legacy);
                JSONObject storedSettings = fallback == null ? null : fallback.optJSONObject("settings");
                DATA = normalize(runtimeData(fallback));
                importSettings(storedSettings != null ? storedSettings : DATA.optJSONObject("settings"));
                importProfile(fallback);
                localDataDurable = true;
                if (fallback != null) persist(false);
            } catch (Exception ignored) {
                try { DATA = normalize(null); } catch (Exception ignoredAgain) { DATA = new JSONObject(); }
                localDataDurable = false;
                lastPersistError = "无法读取本地数据：" + e.getMessage();
                sp.edit().putString("fitlog-last-data-error", lastPersistError).apply();
            }
        }
    }

    private static JSONObject chooseData(JSONObject... candidates) {
        JSONObject best = null;
        int bestScore = -1;
        long bestUpdated = -1;
        boolean bestCanonical = false;
        if (candidates == null) return null;
        for (JSONObject candidate : candidates) {
            if (!isRecognizedData(candidate)) continue;
            int score = dataScore(candidate);
            long updated = candidate.optLong("updated_at_ms", 0);
            if (updated <= 0) updated = parseIsoMillis(candidate.optString("exported_at"));
            boolean canonical = isCanonicalSnapshot(candidate);
            if (best == null || score > bestScore
                    || (score == bestScore && updated > bestUpdated)
                    || (score == bestScore && updated == bestUpdated && canonical && !bestCanonical)) {
                best = candidate;
                bestScore = score;
                bestUpdated = updated;
                bestCanonical = canonical;
            }
        }
        return best;
    }

    private static boolean isCanonicalSnapshot(JSONObject data) {
        return data != null && data.optInt("schema_version", 0) == DATA_SCHEMA_VERSION
                && data.opt("training_sessions") instanceof JSONArray
                && data.opt("weight_records") instanceof JSONArray
                && data.opt("photo_records") instanceof JSONArray
                && data.opt("exercise_library") instanceof JSONObject;
    }

    private static boolean isRecognizedData(JSONObject data) {
        if (data == null) return false;
        if (isCanonicalSnapshot(data)) return true;
        String[] keys = {"sessions", "weights", "photos", "templates", "groups", "cats",
                "exercises", "eq", "settings", "training_sessions", "weight_records",
                "photo_records", "exercise_library"};
        for (String key : keys) if (data.has(key)) return true;
        return false;
    }

    private static boolean requiresNormalization(JSONObject data) {
        if (data == null || data.optInt("rankDataVersion", 0) < RANK_DATA_VERSION
                || data.optInt("libVersion", 0) < EXERCISE_CATALOG_VERSION
                || !data.optBoolean("exercises_seeded")) return true;
        String[] arrays = {"sessions", "weights", "photos", "templates", "cats", "groups"};
        for (String key : arrays) if (!(data.opt(key) instanceof JSONArray)) return true;
        if (!(data.opt("exercises") instanceof JSONObject) || !(data.opt("eq") instanceof JSONObject)
                || !(data.opt("loadModes") instanceof JSONObject)) return true;
        JSONArray sessions = data.optJSONArray("sessions");
        for (int i = 0; sessions != null && i < sessions.length(); i++) {
            JSONObject session = sessions.optJSONObject(i);
            if (session == null || session.optString("id").isEmpty()
                    || !(session.opt("exercises") instanceof JSONArray)) return true;
            if (!(session.opt("pending") instanceof JSONArray)
                    || !session.has("start") || !session.has("end")
                    || !session.has("state") || !session.has("note")) return true;
            if (needsDurationRepair(session)) return true;
            JSONArray exercises = session.optJSONArray("exercises");
            for (int j = 0; exercises != null && j < exercises.length(); j++) {
                JSONObject exercise = exercises.optJSONObject(j);
                if (exercise == null || exercise.optString("id").isEmpty()) return true;
                if (exercise.optString("body_part").isEmpty()) {
                    String knownPart = data.optJSONObject("exercises") == null ? ""
                            : data.optJSONObject("exercises").optString(
                                    canonicalExercise(exercise.optString("name")));
                    if (!knownPart.isEmpty()) return true;
                }
                JSONArray sets = exercise.optJSONArray("sets");
                for (int k = 0; sets != null && k < sets.length(); k++) {
                    JSONObject set = sets.optJSONObject(k);
                    if (set == null || set.optString("id").isEmpty() || set.optInt("order", 0) != k + 1)
                        return true;
                }
            }
        }
        return false;
    }

    private static JSONObject readDataFile(File file) {
        if (file == null || !file.isFile() || file.length() <= 0 || file.length() > 64L * 1024L * 1024L)
            return null;
        try {
            FileInputStream in = new FileInputStream(file);
            byte[] bytes = new byte[(int) file.length()];
            int offset = 0, count;
            while (offset < bytes.length && (count = in.read(bytes, offset, bytes.length - offset)) > 0)
                offset += count;
            in.close();
            if (offset != bytes.length) return null;
            return parseData(new String(bytes, StandardCharsets.UTF_8));
        } catch (Exception ignored) { return null; }
    }

    private static JSONObject parseData(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try { return new JSONObject(raw); }
        catch (Exception ignored) { return null; }
    }

    /** Convert the stable local backup schema to the compact runtime shape used by the UI. */
    static JSONObject runtimeData(JSONObject source) throws JSONException {
        if (source == null) return null;
        boolean stable = source.has("training_sessions")
                || source.has("weight_records") || source.has("photo_records")
                || source.has("exercise_library");
        if (!stable) return source;
        JSONObject library = source.optJSONObject("exercise_library");
        JSONObject out = new JSONObject();
        JSONArray sourceSessions = source.optJSONArray("training_sessions");
        JSONArray sessions = new JSONArray();
        for (int i = 0; sourceSessions != null && i < sourceSessions.length(); i++) {
            JSONObject session = runtimeSession(sourceSessions.optJSONObject(i));
            if (session != null) sessions.put(session);
        }
        out.put("sessions", sessions);
        JSONArray weights = source.optJSONArray("weight_records");
        JSONArray photos = source.optJSONArray("photo_records");
        JSONArray runtimeWeights = weights == null ? new JSONArray() : new JSONArray(weights.toString());
        for (int i = 0; i < runtimeWeights.length(); i++) {
            JSONObject weight = runtimeWeights.optJSONObject(i);
            if (weight == null) continue;
            if (!weight.has("weight") && weight.has("weight_kg"))
                weight.put("weight", weight.optDouble("weight_kg"));
            if (weight.optString("date").isEmpty())
                weight.put("date", localDateFromIso(weight.optString("measured_at")));
        }
        out.put("weights", runtimeWeights);
        JSONArray runtimePhotos = photos == null ? new JSONArray() : new JSONArray(photos.toString());
        for (int i = 0; i < runtimePhotos.length(); i++) {
            JSONObject photo = runtimePhotos.optJSONObject(i);
            if (photo == null) continue;
            if (photo.optString("date").isEmpty())
                photo.put("date", localDateFromIso(photo.optString("taken_at")));
            JSONObject file = photo.optJSONObject("file");
            if (file != null) {
                String filename = file.optString("name");
                int dot = filename.lastIndexOf('.');
                if (dot >= 0) photo.put("ext", photoExt(filename.substring(dot + 1)));
                photo.put("sha256", file.optString("sha256"));
                photo.put("size", file.optLong("size_bytes"));
            }
        }
        out.put("photos", runtimePhotos);
        out.put("templates", library == null || library.optJSONArray("templates") == null
                ? new JSONArray() : new JSONArray(library.optJSONArray("templates").toString()));
        out.put("groups", library == null || library.optJSONArray("groups") == null
                ? new JSONArray() : new JSONArray(library.optJSONArray("groups").toString()));
        JSONArray categories = new JSONArray();
        for (String category : CATS) categories.put(category);
        out.put("cats", categories);
        JSONObject exercises = new JSONObject(), equipment = new JSONObject(), modes = new JSONObject();
        JSONObject definitionIds = new JSONObject();
        if (library != null && library.optJSONObject("exercises") != null) {
            exercises = new JSONObject(library.optJSONObject("exercises").toString());
            equipment = library.optJSONObject("equipment") == null ? new JSONObject()
                    : new JSONObject(library.optJSONObject("equipment").toString());
            modes = library.optJSONObject("load_modes") == null ? new JSONObject()
                    : new JSONObject(library.optJSONObject("load_modes").toString());
        } else {
            // Schema 6 only stores custom exercises and changed built-ins. Rebuild the complete
            // preset catalog first, then apply those sparse entries as additions/overrides.
            for (Map.Entry<String, String> entry : LIB_EX.entrySet()) {
                exercises.put(entry.getKey(), entry.getValue());
                equipment.put(entry.getKey(), LIB_EQ.get(entry.getKey()));
            }
            if (library != null) {
                applyLibraryEntries(library.optJSONArray("custom_exercises"), exercises, equipment, modes, definitionIds);
                applyLibraryEntries(library.optJSONArray("overrides"), exercises, equipment, modes, definitionIds);
            }
        }
        out.put("exercises", exercises);
        out.put("eq", equipment);
        out.put("loadModes", modes);
        out.put("exerciseDefinitionIds", definitionIds);
        if (library != null && library.optJSONArray("active_catalog") != null)
            out.put("activeCatalog", new JSONArray(library.optJSONArray("active_catalog").toString()));
        java.util.Iterator<String> exerciseNames = exercises.keys();
        while (exerciseNames.hasNext()) {
            String part = exercises.optString(exerciseNames.next());
            if (!part.isEmpty() && !arrayContains(categories, part)) categories.put(part);
        }
        out.put("rankDataVersion", source.optInt("rank_data_version", RANK_DATA_VERSION));
        out.put("libVersion", library == null ? source.optInt("library_version", EXERCISE_CATALOG_VERSION)
                : library.optInt("catalog_version", source.optInt("library_version", EXERCISE_CATALOG_VERSION)));
        out.put("documentId", source.optString("document_id"));
        out.put("exercises_seeded", true);
        return out;
    }

    private static void applyLibraryEntries(JSONArray entries, JSONObject exercises,
                                            JSONObject equipment, JSONObject modes,
                                            JSONObject definitionIds) throws JSONException {
        for (int i = 0; entries != null && i < entries.length(); i++) {
            JSONObject item = entries.optJSONObject(i);
            if (item == null) continue;
            String name = item.optString("name").trim();
            if (name.isEmpty()) continue;
            exercises.put(name, item.optString("body_part", "其他"));
            equipment.put(name, item.optString("equipment", "其他"));
            String mode = item.optString("load_mode");
            if (!mode.isEmpty() && !"cardio".equals(mode)) modes.put(name, mode);
            if (!item.optString("id").isEmpty()) definitionIds.put(name, item.optString("id"));
        }
    }

    private static JSONObject runtimeSession(JSONObject source) throws JSONException {
        if (source == null) return null;
        if (source.has("date") || source.has("pending") || source.has("sec"))
            return new JSONObject(source.toString());
        JSONObject out = new JSONObject();
        out.put("id", nonEmpty(source.optString("id"), newId()));
        out.put("date", source.optString("local_date"));
        out.put("state", source.optString("feeling"));
        out.put("sessionStatus", source.optString("status"));
        out.put("note", source.optString("note"));
        out.put("estimateWeightKg", source.optDouble("body_weight_kg", 0));
        out.put("bodyWeightSource", source.optString("body_weight_source"));
        JSONObject sourceSummary = source.optJSONObject("summary");
        if (sourceSummary != null && sourceSummary.has("estimated_kcal"))
            out.put("estimatedKcal", sourceSummary.optInt("estimated_kcal"));
        JSONObject timing = source.optJSONObject("timing");
        out.put("sec", timing == null ? 0 : timing.optInt("duration_seconds", 0));
        String startedAt = timing == null ? "" : timing.optString("started_at");
        String endedAt = timing == null ? "" : timing.optString("ended_at");
        out.put("start", localHm(startedAt));
        out.put("end", localHm(endedAt));
        long t0 = parseIsoMillis(startedAt), t1 = parseIsoMillis(endedAt);
        if (t0 > 0) out.put("t0", t0);
        if (t1 > 0) out.put("t1", t1);
        JSONArray done = new JSONArray(), pending = new JSONArray();
        JSONArray sourceExercises = source.optJSONArray("exercises");
        for (int i = 0; sourceExercises != null && i < sourceExercises.length(); i++) {
            JSONObject canonical = sourceExercises.optJSONObject(i);
            JSONObject exercise = runtimeExercise(canonical);
            if (exercise == null) continue;
            if ("completed".equals(canonical.optString("status"))) done.put(exercise);
            else pending.put(exercise);
        }
        out.put("exercises", done);
        out.put("pending", pending);
        return out;
    }

    private static JSONObject runtimeExercise(JSONObject source) throws JSONException {
        if (source == null) return null;
        JSONObject out = new JSONObject();
        String name = source.optString("name").trim();
        out.put("id", nonEmpty(source.optString("id"), newId()));
        out.put("name", name);
        out.put("body_part", source.optString("body_part"));
        out.put("equipment", source.optString("equipment"));
        out.put("load_mode", source.optString("load_mode"));
        out.put("definition_id", source.optString("definition_id"));
        out.put("canonical_id", source.optString("canonical_id"));
        if (source.optJSONObject("timing") != null)
            out.put("timing", new JSONObject(source.optJSONObject("timing").toString()));
        JSONArray sets = new JSONArray();
        if ("cardio".equals(source.optString("load_mode")) || source.optJSONObject("cardio") != null) {
            JSONObject cardio = source.optJSONObject("cardio");
            JSONArray segments = cardio == null ? null : cardio.optJSONArray("segments");
            if (segments != null && segments.length() > 0) {
                for (int i = 0; i < segments.length(); i++) {
                    JSONObject set = runtimeCardioSet(name, segments.optJSONObject(i));
                    if (set != null) sets.put(set);
                }
            } else if (cardio != null) sets.put(runtimeCardioSet(name, cardio));
        } else {
            JSONArray sourceSets = source.optJSONArray("sets");
            for (int i = 0; sourceSets != null && i < sourceSets.length(); i++) {
                JSONObject item = sourceSets.optJSONObject(i);
                if (item == null) continue;
                JSONObject set = new JSONObject();
                set.put("id", nonEmpty(item.optString("id"), newId()));
                set.put("reps", item.optDouble("reps", 0));
                String status = item.optString("status");
                set.put("done", status.isEmpty() ? item.optBoolean("completed", true)
                        : "completed".equals(status));
                copySetClassification(item, set);
                JSONObject load = item.optJSONObject("load");
                String mode = source.optString("load_mode", load == null ? "external" : load.optString("mode"));
                double weight = 0;
                if (load != null) {
                    if ("assisted".equals(mode)) weight = load.optDouble("assistance_kg", load.optDouble("assist_weight_kg", 0));
                    else if ("bodyweight".equals(mode)) weight = load.optDouble("additional_kg", load.optDouble("additional_weight_kg", 0));
                    else weight = load.optDouble("external_kg", load.optDouble("external_weight_kg", 0));
                }
                set.put("weight", weight);
                sets.put(set);
            }
        }
        out.put("sets", sets);
        return out;
    }

    private static void copySetClassification(JSONObject source, JSONObject target) throws JSONException {
        String type = normalizedSetType(source.optString("set_type"));
        if (!"working".equals(type)) target.put("set_type", type);
        String label = source.optString("set_label").trim();
        if (!label.isEmpty()) target.put("set_label", label);
        JSONObject group = source.optJSONObject("set_group");
        if (group != null) {
            String id = group.optString("id").trim();
            String kind = group.optString("type").trim();
            String groupLabel = group.optString("label").trim();
            if (!id.isEmpty()) target.put("group_id", id);
            if (!kind.isEmpty()) target.put("group_type", kind);
            if (!groupLabel.isEmpty()) target.put("group_label", groupLabel);
            if (group.has("round")) target.put("group_round", Math.max(1, group.optInt("round", 1)));
            if (group.has("position")) target.put("group_position", Math.max(1, group.optInt("position", 1)));
        }
    }

    private static JSONObject runtimeCardioSet(String name, JSONObject item) throws JSONException {
        if (item == null) return null;
        JSONObject set = new JSONObject();
        set.put("id", nonEmpty(item.optString("id"), newId()));
        double distanceM = item.optDouble("distance_m", 0);
        double repetitions = item.optDouble("repetitions", 0);
        set.put("weight", isJumpCardioName(name) ? repetitions : distanceM / 1000.0);
        set.put("reps", item.optDouble("duration_seconds", 0) / 60.0);
        JSONObject metrics = item.optJSONObject("metrics");
        if (metrics != null) {
            if (metrics.has("speed_kmh")) set.put("speed", metrics.optDouble("speed_kmh"));
            if (metrics.has("incline_percent")) set.put("incline", metrics.optDouble("incline_percent"));
        }
        if (item.has("estimated_kcal")) set.put("estimated_kcal", item.optInt("estimated_kcal"));
        set.put("done", true);
        return set;
    }

    /** 只比较用户内容，不让默认动作库数量掩盖真正的训练记录。 */
    private static int dataScore(JSONObject d) {
        if (d == null) return 0;
        int score = 0;
        JSONArray sessions = d.optJSONArray("sessions");
        if (sessions == null) sessions = d.optJSONArray("training_sessions");
        JSONArray weights = d.optJSONArray("weights");
        if (weights == null) weights = d.optJSONArray("weight_records");
        JSONArray photos = d.optJSONArray("photos");
        if (photos == null) photos = d.optJSONArray("photo_records");
        JSONObject library = d.optJSONObject("exercise_library");
        JSONArray templates = d.optJSONArray("templates");
        if (templates == null && library != null) templates = library.optJSONArray("templates");
        JSONArray groups = d.optJSONArray("groups");
        if (groups == null && library != null) groups = library.optJSONArray("groups");
        score += (sessions == null ? 0 : sessions.length() * 20);
        score += (weights == null ? 0 : weights.length() * 4);
        score += (photos == null ? 0 : photos.length() * 4);
        score += (templates == null ? 0 : templates.length() * 4);
        score += (groups == null ? 0 : groups.length() * 4);
        JSONObject exercises = d.optJSONObject("exercises");
        if (exercises == null && library != null) exercises = library.optJSONObject("exercises");
        if (exercises != null) {
            java.util.Iterator<String> keys = exercises.keys();
            while (keys.hasNext()) if (!LIB_EX.containsKey(keys.next())) score += 2;
        }
        if (library != null && exercises == null) {
            JSONArray custom = library.optJSONArray("custom_exercises");
            JSONArray overrides = library.optJSONArray("overrides");
            score += (custom == null ? 0 : custom.length() * 2);
            score += (overrides == null ? 0 : overrides.length());
        }
        return score;
    }


    /** 导入旧原生版/网页版设置；只写旧数据明确提供的字段。 */
    private static void importLegacySettings(JSONObject source) {
        if (source == null) return;
        JSONObject settings = source.optJSONObject("settings");
        if (settings != null) {
            String theme = settings.optString("theme", "");
            if (!theme.isEmpty()) setS("theme", theme);
            if (settings.has("accent")) {
                int at = Math.max(0, Math.min(Theme.ACCENT_IDS.length - 1, settings.optInt("accent", 0)));
                setS("accent", Theme.ACCENT_IDS[at]);
            }
            if (settings.has("defaultSets")) setS("fitlog-default-sets", String.valueOf(settings.optInt("defaultSets", 4)));
            if (settings.has("bodyweight")) setS("fitlog-bodyweight-fallback", String.valueOf(settings.optInt("bodyweight", 75)));
            JSONArray presets = settings.optJSONArray("restPresets");
            if (presets != null && presets.length() > 0) setS("fitlog-rest-presets", presets.toString());
            if (settings.has("bell")) setS("fitlog-opt-bell", settings.optString("bell", "clear"));
            if (settings.has("floatRest")) setOpt("float", settings.optBoolean("floatRest", true));
            if (settings.has("sound")) setOpt("sound", settings.optBoolean("sound", true));
            if (settings.has("vibration")) setOpt("vib", settings.optBoolean("vibration", true));
            if (settings.has("workoutStart")) setL("fitlog-start-at", settings.optLong("workoutStart", 0));
            if (settings.has("analysisDays")) setAnalysisDays(settings.optInt("analysisDays", 90));
        }
        JSONArray states = source.optJSONArray("states");
        if (states != null && states.length() > 0) setS("fitlog-states-v2", states.toString());
        JSONArray blocks = source.optJSONArray("analysisBlocks");
        if (blocks != null && blocks.length() > 0) setS("fitlog-trend-blocks-2", blocks.toString());
    }

    /** Restore only user-visible settings; internal runtime state is excluded. */
    static void importSettings(JSONObject settings) {
        importSettings(settings, false);
    }

    private static void importMissingSettings(JSONObject settings) {
        importSettings(settings, true);
    }

    private static void importSettings(JSONObject settings, boolean missingOnly) {
        if (settings == null || sp == null) return;
        SharedPreferences.Editor editor = sp.edit();
        java.util.Iterator<String> keys = settings.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (!isPortableSetting(key) || (missingOnly && sp.contains(key))) continue;
            Object value = settings.opt(key);
            if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
            else if (value instanceof Integer) editor.putInt(key, (Integer) value);
            else if (value instanceof Long) editor.putLong(key, (Long) value);
            else if (value instanceof Number) editor.putLong(key, ((Number) value).longValue());
            else if (value != null && value != JSONObject.NULL) editor.putString(key, String.valueOf(value));
        }
        editor.apply();
    }

    static void importProfile(JSONObject source) {
        JSONObject profile = source == null ? null : source.optJSONObject("profile");
        double value = profile == null ? 0 : profile.optDouble("default_body_weight_kg", 0);
        if (value > 0) setS("fitlog-bodyweight-fallback", String.valueOf(value));
    }

    static JSONObject portableSettings() {
        JSONObject out = new JSONObject();
        if (sp == null) return out;
        for (Map.Entry<String, ?> entry : sp.getAll().entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (!isPortableSetting(key) || value == null || value instanceof java.util.Set) continue;
            try { out.put(key, value); } catch (Exception ignored) {}
        }
        return out;
    }

    private static boolean isPortableSetting(String key) {
        if (key == null) return false;
        switch (key) {
            case "theme": case "accent": case "fitlog-font": case "fitlog-custom-font-name":
            case "fitlog-default-sets": case "fitlog-first-use-sets": case "fitlog-rest-presets":
            case "fitlog-rest-sec": case "fitlog-states-v2": case "fitlog-trend-blocks-2":
            case "fitlog-opt-bell": case "fitlog-opt-auto_rest": case "fitlog-opt-float":
            case "fitlog-opt-vib": case "fitlog-opt-sound": case "fitlog-hidden-recents":
            case "fitlog-analysis-days": case "fitlog-analysis-cat": case "fitlog-analysis-eq":
            case "fitlog-analysis-metric": case "fitlog-analysis-start": case "fitlog-analysis-end":
            case "fitlog-weight-range-end": case "fitlog-weight-range-mode": case "fitlog-weight-range-start":
                return true;
            default: return false;
        }
    }

    static JSONObject normalize(JSONObject raw) throws JSONException {
        JSONObject d = raw != null ? raw : new JSONObject();
        String[] arrs = {"sessions", "weights", "photos", "templates", "cats", "groups"};
        for (String k : arrs) if (!(d.opt(k) instanceof JSONArray)) d.put(k, new JSONArray());
        if (!(d.opt("exercises") instanceof JSONObject)) {
            JSONObject ex = new JSONObject();
            JSONArray a = d.optJSONArray("exercises");
            if (a != null) for (int i = 0; i < a.length(); i++) ex.put(a.optString(i), "其他");
            d.put("exercises", ex);
        }
        if (!(d.opt("eq") instanceof JSONObject)) d.put("eq", new JSONObject());
        if (!(d.opt("loadModes") instanceof JSONObject)) d.put("loadModes", new JSONObject());
        if (!(d.opt("exerciseDefinitionIds") instanceof JSONObject))
            d.put("exerciseDefinitionIds", new JSONObject());
        // Normalize aliases before reseeding the immutable catalog so sessions, groups and
        // library keys all reference the same exercise name after an upgrade.
        renameExerciseAliases(d);
        if (d.optInt("libVersion") < 8) {
            JSONObject ex = d.getJSONObject("exercises"), eq = d.getJSONObject("eq");
            String[] aliases = {"引体助力机", "面拉", "坐姿夹腿", "器械飞鸟"};
            for (String alias : aliases) { ex.remove(alias); eq.remove(alias); }
        }
        JSONArray cats = d.getJSONArray("cats");
        if (cats.length() == 0) for (String c : CATS) cats.put(c);
        else {
            boolean has = false;
            for (int i = 0; i < cats.length(); i++) if ("有氧".equals(cats.optString(i))) has = true;
            if (!has) {
                int at = -1;
                for (int i = 0; i < cats.length(); i++) if ("其他".equals(cats.optString(i))) at = i;
                cats.put(at < 0 ? cats.length() : at, "有氧");
            }
        }
        int previousLibraryVersion = d.optInt("libVersion");
        if (!d.optBoolean("exercises_seeded") || previousLibraryVersion < EXERCISE_CATALOG_VERSION) {
            JSONObject ex = d.getJSONObject("exercises"), eq = d.getJSONObject("eq");
            JSONObject modes = d.getJSONObject("loadModes");
            JSONObject definitionIds = d.getJSONObject("exerciseDefinitionIds");
            for (Map.Entry<String, String> e : LIB_EX.entrySet()) {
                if (!ex.has(e.getKey())) ex.put(e.getKey(), e.getValue());
                if (isAssistedName(e.getKey()) || !eq.has(e.getKey()) || !validEquipment(eq.optString(e.getKey())))
                    eq.put(e.getKey(), LIB_EQ.get(e.getKey()));
            }
            if (previousLibraryVersion < 17) {
                boolean used = containsExerciseReference(d.optJSONArray("sessions"), "三头下压")
                        || containsExerciseReference(d.optJSONArray("groups"), "三头下压")
                        || containsExerciseReference(d.optJSONArray("templates"), "三头下压");
                if (used) {
                    ex.put("三头下压", "手臂");
                    eq.put("三头下压", "绳索");
                    String id = customExerciseId(definitionIds.optString("三头下压"));
                    if (id.isEmpty()) definitionIds.put("三头下压", UUID.randomUUID().toString());
                } else {
                    ex.remove("三头下压");
                    eq.remove("三头下压");
                    modes.remove("三头下压");
                    definitionIds.remove("三头下压");
                }
            }
            if (previousLibraryVersion < 12) {
                movePresetIfUnchanged(ex, eq, "波比跳", "其他", "有氧", "徒手");
                movePresetIfUnchanged(ex, eq, "开合跳", "其他", "有氧", "徒手");
                movePresetIfUnchanged(ex, eq, "战绳", "其他", "有氧", "其他方式");
            }
            if (previousLibraryVersion < 13) {
                movePresetEquipmentIfUnchanged(eq, "地雷管推举", "其他器械", "杠铃");
                movePresetEquipmentIfUnchanged(eq, "地雷管划船", "其他器械", "杠铃");
                movePresetEquipmentIfUnchanged(eq, "陷阱杠硬拉", "其他器械", "杠铃");
                movePresetEquipmentIfUnchanged(eq, "壶铃高翻", "其他器械", "壶铃");
                movePresetEquipmentIfUnchanged(eq, "壶铃抓举", "其他器械", "壶铃");
            }
            d.put("exercises_seeded", true); d.put("libVersion", EXERCISE_CATALOG_VERSION);
        }
        // Presets are immutable. Keep every built-in present and canonical while leaving all
        // user-created names untouched. Historical sessions already carry their own metadata.
        JSONObject fixedExercises = d.getJSONObject("exercises");
        JSONObject fixedEquipment = d.getJSONObject("eq");
        JSONObject fixedModes = d.getJSONObject("loadModes");
        JSONArray activeCatalog = d.optJSONArray("activeCatalog");
        for (Map.Entry<String, String> entry : LIB_EX.entrySet()) {
            if (fixedExercises.has(entry.getKey()) && arrayContains(activeCatalog, entry.getKey())) continue;
            fixedExercises.put(entry.getKey(), entry.getValue());
            fixedEquipment.put(entry.getKey(), LIB_EQ.get(entry.getKey()));
            fixedModes.remove(entry.getKey());
        }
        JSONObject fixedDefinitionIds = d.getJSONObject("exerciseDefinitionIds");
        registerReferencedExercises(d.optJSONArray("sessions"), fixedExercises, fixedEquipment,
                fixedModes, fixedDefinitionIds);
        registerReferencedExercises(d.optJSONArray("groups"), fixedExercises, fixedEquipment,
                fixedModes, fixedDefinitionIds);
        registerReferencedExercises(d.optJSONArray("templates"), fixedExercises, fixedEquipment,
                fixedModes, fixedDefinitionIds);
        for (String builtinName : LIB_EX.keySet()) fixedDefinitionIds.remove(builtinName);
        // Every library entry is either a current preset or a user-defined exercise with a UUID.
        // Do not retain a third hidden/legacy exercise class.
        java.util.Iterator<String> exerciseNames = fixedExercises.keys();
        while (exerciseNames.hasNext()) {
            String name = exerciseNames.next();
            if (LIB_EX.containsKey(name)) continue;
            String id = customExerciseId(fixedDefinitionIds.optString(name));
            if (id.isEmpty()) fixedDefinitionIds.put(name, UUID.randomUUID().toString());
        }
        JSONObject normalizedExercises = d.getJSONObject("exercises");
        JSONObject normalizedEquipment = d.getJSONObject("eq");
        java.util.Iterator<String> equipmentKeys = normalizedEquipment.keys();
        while (equipmentKeys.hasNext()) {
            String name = equipmentKeys.next();
            normalizedEquipment.put(name, normalizeEquipment(normalizedEquipment.optString(name), name,
                    normalizedExercises.optString(name, "其他")));
        }
        JSONArray ss = d.getJSONArray("sessions");
        for (int i = 0; i < ss.length(); i++) {
            JSONObject s = ss.optJSONObject(i);
            if (s == null) continue;
            JSONObject sessionTiming = s.optJSONObject("timing");
            if (sessionTiming != null) {
                sessionTiming.remove("rest_periods");
                if (sessionTiming.length() == 0) s.remove("timing");
            }
            if (!(s.opt("exercises") instanceof JSONArray)) s.put("exercises", new JSONArray());
            if (!(s.opt("pending") instanceof JSONArray)) s.put("pending", new JSONArray());
            if (s.optString("id").isEmpty()) s.put("id", newId());
            if (!s.has("start")) s.put("start", "");
            if (!s.has("end")) s.put("end", "");
            if (!s.has("state")) s.put("state", "");
            if (!s.has("note")) s.put("note", "");
            int clockSeconds = clockDurationSeconds(s);
            if (needsDurationRepair(s) && clockSeconds > 0) {
                s.put("sec", clockSeconds);
                s.remove("t0");
                s.remove("t1");
            }
            normalizeSessionExercises(d, s.optJSONArray("exercises"));
            normalizeSessionExercises(d, s.optJSONArray("pending"));
        }
        JSONArray weights = d.getJSONArray("weights");
        for (int i = 0; i < weights.length(); i++) {
            JSONObject item = weights.optJSONObject(i);
            if (item != null && item.optString("id").isEmpty())
                item.put("id", "weight-" + stableKey(item.optString("date") + ":" + i));
        }
        JSONArray photos = d.getJSONArray("photos");
        for (int i = 0; i < photos.length(); i++) {
            JSONObject item = photos.optJSONObject(i);
            if (item != null && item.optString("id").isEmpty()) item.put("id", newId());
        }
        normalizeAnalysisMetadata(d);
        return d;
    }

    private static boolean containsExerciseReference(Object node, String name) {
        if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;
            for (int i = 0; i < array.length(); i++)
                if (containsExerciseReference(array.opt(i), name)) return true;
            return false;
        }
        if (node instanceof JSONObject) {
            JSONObject object = (JSONObject) node;
            if (name.equals(object.optString("name"))) return true;
            java.util.Iterator<String> keys = object.keys();
            while (keys.hasNext())
                if (containsExerciseReference(object.opt(keys.next()), name)) return true;
        }
        return false;
    }

    private static void registerReferencedExercises(Object node, JSONObject exercises,
                                                    JSONObject equipment, JSONObject modes,
                                                    JSONObject definitionIds) throws JSONException {
        if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;
            for (int i = 0; i < array.length(); i++)
                registerReferencedExercises(array.opt(i), exercises, equipment, modes, definitionIds);
            return;
        }
        if (!(node instanceof JSONObject)) return;
        JSONObject object = (JSONObject) node;
        String rawName = object.optString("name").trim();
        boolean exerciseShape = object.has("sets") || object.has("body_part")
                || object.has("equipment") || object.has("load_mode") || object.has("cardio");
        if (!rawName.isEmpty() && exerciseShape) {
            String name = canonicalExercise(rawName);
            if (!LIB_EX.containsKey(name)) {
                String part = standardBodyPart(object.optString("body_part",
                        exercises.optString(name, "其他")));
                if (!exercises.has(name)) exercises.put(name, part);
                if (!equipment.has(name)) equipment.put(name, normalizeEquipment(
                        object.optString("equipment"), name, part));
                String mode = object.optString("load_mode").trim();
                if (!mode.isEmpty() && !modes.has(name)) modes.put(name, mode);
                String id = customExerciseId(definitionIds.optString(name));
                if (id.isEmpty()) {
                    id = customExerciseId(object.optString("definition_id"));
                    definitionIds.put(name, id.isEmpty() ? UUID.randomUUID().toString() : id);
                }
            }
        }
        java.util.Iterator<String> keys = object.keys();
        while (keys.hasNext())
            registerReferencedExercises(object.opt(keys.next()), exercises, equipment, modes, definitionIds);
    }

    private static void normalizeSessionExercises(JSONObject root, JSONArray sessionExercises) throws JSONException {
        JSONObject parts = root.optJSONObject("exercises"), equipment = root.optJSONObject("eq");
        JSONObject modes = root.optJSONObject("loadModes");
        for (int j = sessionExercises == null ? -1 : sessionExercises.length() - 1; j >= 0; j--)
            if (sessionExercises.optJSONObject(j) == null) sessionExercises.remove(j);
        for (int j = 0; sessionExercises != null && j < sessionExercises.length(); j++) {
            JSONObject exercise = sessionExercises.optJSONObject(j);
            if (exercise == null) continue;
            if (exercise.optString("id").isEmpty()) exercise.put("id", newId());
            String name = exercise.optString("name"), key = canonicalExercise(name);
            String part = exercise.optString("body_part");
            if (part.isEmpty()) {
                part = parts == null ? "其他" : parts.optString(key, "其他");
                exercise.put("body_part", part);
            }
            String eqName = exercise.optString("equipment");
            if (eqName.isEmpty()) eqName = equipment == null ? "" : equipment.optString(key);
            eqName = normalizeEquipment(eqName, name, part);
            exercise.put("equipment", eqName);
            if (exercise.optString("load_mode").isEmpty()) {
                String mode = modes == null ? "" : modes.optString(key);
                if (mode.isEmpty()) {
                    if ("有氧".equals(part)) mode = "cardio";
                    else if ((name.contains("助力") || name.contains("辅助"))
                            && (name.contains("引体") || name.contains("双杠"))) mode = "assisted";
                    else if ("自重".equals(eqName) || isWeightedBodyweight(name)) mode = "bodyweight";
                    else mode = "external";
                }
                exercise.put("load_mode", mode);
            }
            JSONArray sets = exercise.optJSONArray("sets");
            for (int k = sets == null ? -1 : sets.length() - 1; k >= 0; k--)
                if (sets.optJSONObject(k) == null) sets.remove(k);
            for (int k = 0; sets != null && k < sets.length(); k++) {
                JSONObject set = sets.optJSONObject(k);
                if (set == null) continue;
                if (set.optString("id").isEmpty()) set.put("id", newId());
                set.put("order", k + 1);
                normalizeSetClassification(set);
            }
        }
    }

    private static void normalizeSetClassification(JSONObject set) throws JSONException {
        String type = normalizedSetType(set.optString("set_type"));
        if ("working".equals(type)) set.remove("set_type");
        else set.put("set_type", type);
        trimOptional(set, "set_label");
        trimOptional(set, "group_id");
        trimOptional(set, "group_type");
        trimOptional(set, "group_label");
        if (set.has("group_round") && set.optInt("group_round", 0) <= 0) set.remove("group_round");
        if (set.has("group_position") && set.optInt("group_position", 0) <= 0) set.remove("group_position");
        if (!set.has("group_id") && !set.has("group_type") && !set.has("group_label")) {
            set.remove("group_round");
            set.remove("group_position");
        }
    }

    private static void trimOptional(JSONObject object, String key) throws JSONException {
        if (!object.has(key)) return;
        String value = object.optString(key).trim();
        if (value.isEmpty()) object.remove(key);
        else object.put(key, value);
    }

    /**
     * 旧记录只补能够从原始字段确定的数据，不根据容量或组数反推重量与次数。
     * exercises[] 中的动作已经属于已完成区，因此其有效组可安全标记 completed。
     */
    private static void normalizeAnalysisMetadata(JSONObject root) throws JSONException {
        JSONArray sessions = root.optJSONArray("sessions");
        if (sessions == null) return;
        JSONObject library = root.optJSONObject("exercises");
        for (int i = 0; i < sessions.length(); i++) {
            JSONObject session = sessions.optJSONObject(i);
            if (session == null) continue;
            if (session.optDouble("estimateWeightKg", 0) <= 0) {
                session.put("estimateWeightKg", bodyWeightKgAt(root, session.optString("date")));
            }
            JSONArray exercises = session.optJSONArray("exercises");
            if (exercises == null) continue;
            for (int j = 0; j < exercises.length(); j++) {
                JSONObject exercise = exercises.optJSONObject(j);
                if (exercise == null) continue;
                if (exercise.optString("body_part").isEmpty()) {
                    String part = library == null ? "" : library.optString(
                            canonicalExercise(exercise.optString("name")));
                    if (!part.isEmpty()) exercise.put("body_part", part);
                }
                JSONArray sets = exercise.optJSONArray("sets");
                if (sets == null && (exercise.has("weight") || exercise.has("reps"))) {
                    double weight = exercise.optDouble("weight", 0);
                    double reps = exercise.optDouble("reps", 0);
                    if (reps > 0) {
                        JSONObject set = new JSONObject();
                        set.put("weight", weight);
                        set.put("reps", reps);
                        sets = new JSONArray().put(set);
                        exercise.put("sets", sets);
                    }
                }
                if (sets == null) continue;
                for (int k = 0; k < sets.length(); k++) {
                    JSONObject set = sets.optJSONObject(k);
                    if (set != null && set.optDouble("reps", 0) > 0)
                        set.put("completed", true);
                }
            }
        }
        root.put("rankDataVersion", RANK_DATA_VERSION);
    }

    static String canonicalExercise(String name) {
        if (name == null) return "";
        String value = name.trim();
        if ("引体助力机".equals(value)
                || ((value.contains("助力") || value.contains("辅助")) && value.contains("引体")))
            return "助力引体向上机";
        if ((value.contains("助力") || value.contains("辅助")) && value.contains("双杠"))
            return "助力双杠臂屈伸机";
        if ("面拉".equals(value)) return "绳索面拉";
        if ("坐姿夹腿".equals(value) || "坐姿髋内收".equals(value)) return "髋内收";
        if ("器械飞鸟".equals(value) || "蝴蝶机飞鸟".equals(value)) return "蝴蝶机夹胸";
        if ("窄距卧推".equals(value) || "窄握杠铃卧推".equals(value)) return "窄距杠铃卧推";
        if ("行走弓步".equals(value)) return "箭步走";
        if ("哑铃锤式弯举".equals(value)) return "锤式弯举";
        if ("哑铃过顶臂屈伸".equals(value)) return "哑铃颈后臂屈伸";
        if ("髋外展机".equals(value)) return "髋外展";
        if ("髋内收机".equals(value)) return "髋内收";
        if ("腹肌训练机".equals(value)) return "卷腹机";
        if ("旋转训练机".equals(value)) return "器械转体";
        if ("哑铃直臂上拉".equals(value)) return "哑铃仰卧上拉";
        if ("器械反向飞鸟".equals(value) || "器械后束飞鸟".equals(value)) return "蝴蝶机反向飞鸟";
        if ("直杆下压".equals(value) || "直杠下压".equals(value) || "直杠三头下压".equals(value))
            return "直杆三头下压";
        if ("绳索下压".equals(value) || "绳索三头肌下压".equals(value)) return "绳索三头下压";
        if ("V把下压".equals(value) || "V型把下压".equals(value) || "V型把手下压".equals(value))
            return "V把三头下压";
        if ("反握直杆下压".equals(value) || "反握直杠下压".equals(value)) return "反握直杆三头下压";
        if ("罗马椅挺身".equals(value) || "罗马椅背伸".equals(value) || "背部伸展".equals(value))
            return "山羊挺身";
        return value;
    }

    /** 本地统计把同一动作的徒手与负重形式合并，历史展示名称保持不变。 */
    static String analysisExerciseKey(String name) {
        String value = canonicalExercise(name);
        if (isWeightedBodyweight(value) && value.startsWith("负重"))
            return value.substring(2).trim();
        return value;
    }

    private static void renameExerciseAliases(Object node) throws JSONException {
        if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;
            for (int i = 0; i < array.length(); i++) {
                Object value = array.opt(i);
                if (value instanceof String) array.put(i, canonicalExercise((String) value));
                else renameExerciseAliases(value);
            }
            return;
        }
        if (!(node instanceof JSONObject)) return;
        JSONObject object = (JSONObject) node;
        List<String> keys = new ArrayList<>();
        java.util.Iterator<String> iterator = object.keys();
        while (iterator.hasNext()) keys.add(iterator.next());
        for (String key : keys) {
            Object value = object.opt(key);
            if (value instanceof String) {
                String renamed = canonicalExercise((String) value);
                if (!renamed.equals(value)) object.put(key, renamed);
            } else renameExerciseAliases(value);
            String renamedKey = canonicalExercise(key);
            if (!renamedKey.equals(key)) {
                Object moved = object.remove(key);
                if (!object.has(renamedKey)) object.put(renamedKey, moved);
            }
        }
    }

    static void save() {
        if (persist(true)) dataRevision++;
    }

    static boolean saveNow() {
        boolean saved = persist(true);
        if (saved) dataRevision++;
        return saved;
    }

    private static boolean persist(boolean showError) {
        if (DATA == null) return false;
        if (pendingSave != null) { H.removeCallbacks(pendingSave); pendingSave = null; }
        if (pendingSettingSave != null) { H.removeCallbacks(pendingSettingSave); pendingSettingSave = null; }
        File temp = new File(ctx.getFilesDir(), DATA_FILE + ".tmp");
        try {
            byte[] bytes = localDataCopy().toString().getBytes(StandardCharsets.UTF_8);
            File target = new File(ctx.getFilesDir(), DATA_FILE);
            File previous = new File(ctx.getFilesDir(), DATA_PREVIOUS_FILE);
            try (FileOutputStream out = new FileOutputStream(temp, false)) {
                out.write(bytes);
                out.flush();
                out.getFD().sync();
            }
            if (target.isFile()) copyFile(target, previous);
            Os.rename(temp.getAbsolutePath(), target.getAbsolutePath());
            localDataDurable = true;
            lastPersistError = "";
            sp.edit().remove("fitlog-last-data-error").apply();
        } catch (Exception error) {
            localDataDurable = false;
            lastPersistError = "本地保存失败：" + (error.getMessage() == null ? "存储不可用" : error.getMessage());
            sp.edit().putString("fitlog-last-data-error", lastPersistError).apply();
            if (temp.exists()) temp.delete();
            if (showError) App.H.post(() -> App.toast(lastPersistError, 3500));
            return false;
        }
        return true;
    }

    static boolean localDataDurable() { return localDataDurable; }
    static String lastPersistError() { return lastPersistError; }

    private static void copyFile(File source, File target) throws IOException {
        FileInputStream in = new FileInputStream(source);
        FileOutputStream out = new FileOutputStream(target, false);
        byte[] buffer = new byte[32768];
        int count;
        while ((count = in.read(buffer)) > 0) out.write(buffer, 0, count);
        out.flush();
        out.getFD().sync();
        in.close();
        out.close();
    }

    static JSONObject localDataCopy() throws JSONException {
        JSONObject out = new JSONObject();
        out.put("schema_version", DATA_SCHEMA_VERSION);
        String documentId = DATA.optString("documentId").trim();
        if (documentId.isEmpty()) {
            documentId = UUID.randomUUID().toString();
            DATA.put("documentId", documentId);
        }
        out.put("document_id", documentId);
        out.put("app_version", appVersion());
        out.put("exported_at", isoAt(System.currentTimeMillis()));
        JSONObject profile = new JSONObject();
        profile.put("default_body_weight_kg", configuredBodyWeightKg());
        out.put("profile", profile);
        out.put("settings", portableSettings());
        JSONObject library = canonicalLibrary();
        library.put("groups", new JSONArray(DATA.optJSONArray("groups").toString()));
        JSONArray templates = DATA.optJSONArray("templates");
        library.put("templates", templates == null ? new JSONArray() : new JSONArray(templates.toString()));
        out.put("exercise_library", library);
        out.put("weight_records", canonicalWeights());
        out.put("photo_records", canonicalPhotos());
        out.put("training_sessions", canonicalSessions());
        validateCanonical(out);
        return out;
    }

    private static JSONObject canonicalLibrary() throws JSONException {
        JSONObject library = new JSONObject();
        library.put("catalog_version", EXERCISE_CATALOG_VERSION);
        if (DATA.optJSONArray("activeCatalog") != null)
            library.put("active_catalog", new JSONArray(DATA.optJSONArray("activeCatalog").toString()));
        JSONArray custom = new JSONArray(), overrides = new JSONArray();
        JSONObject definitions = DATA.optJSONObject("exerciseDefinitionIds");
        JSONObject exercises = exercises(), equipment = eq(), modes = loadModes();
        java.util.Iterator<String> keys = exercises.keys();
        while (keys.hasNext()) {
            String name = keys.next();
            String part = standardBodyPart(exercises.optString(name, "其他"));
            String eqName = equipment.optString(name, "其他");
            String mode = loadMode(name);
            boolean builtin = LIB_EX.containsKey(name);
            boolean changed = builtin && (!part.equals(LIB_EX.get(name))
                    || !eqName.equals(LIB_EQ.get(name)) || !configuredLoadMode(name).isEmpty());
            if (builtin && !changed) continue;
            JSONObject item = new JSONObject();
            String definitionId;
            if (builtin) definitionId = "builtin:" + stableKey(name);
            else {
                definitionId = customExerciseId(definitions.optString(name));
                if (definitionId.isEmpty()) {
                    definitionId = UUID.randomUUID().toString();
                    definitions.put(name, definitionId);
                }
            }
            if (builtin) item.put("definition_id", definitionId);
            else item.put("id", definitionId);
            item.put("name", name);
            if (!builtin) item.put("canonical_id", "custom:" + definitionId);
            item.put("body_part", part);
            item.put("equipment", eqName);
            item.put("load_mode", mode);
            (builtin ? overrides : custom).put(item);
        }
        library.put("custom_exercises", custom);
        library.put("overrides", overrides);
        return library;
    }

    private static JSONArray canonicalWeights() throws JSONException {
        JSONArray out = new JSONArray(), source = weights();
        for (int i = 0; source != null && i < source.length(); i++) {
            JSONObject item = source.optJSONObject(i);
            if (item == null) throw new JSONException("invalid weight record at " + i);
            double value = item.optDouble("weight", item.optDouble("weight_kg", 0));
            if (value <= 0) throw new JSONException("missing weight value at " + i);
            JSONObject record = new JSONObject();
            String date = item.optString("date");
            record.put("id", canonicalUuid("weight", nonEmpty(item.optString("id"), date + ":" + i)));
            record.put("measured_at", validIsoOrDate(item.optString("measured_at"), date));
            record.put("weight_kg", value);
            record.put("note", item.optString("note"));
            out.put(record);
        }
        return out;
    }

    private static JSONArray canonicalPhotos() throws JSONException {
        JSONArray out = new JSONArray(), source = photos();
        for (int i = 0; source != null && i < source.length(); i++) {
            JSONObject item = source.optJSONObject(i);
            if (item == null) throw new JSONException("invalid photo record at " + i);
            String localId = item.optString("id").trim();
            String ext = photoExt(item.optString("ext", "jpg"));
            File file = photoFile(localId, ext);
            if (!file.isFile() || file.length() <= 0 || file.length() > 25L * 1024L * 1024L) continue;
            String hash;
            try { hash = sha256(file); }
            catch (Exception ignored) { continue; }
            String id = archivePhotoId(item);
            JSONObject record = new JSONObject();
            record.put("id", id);
            record.put("taken_at", validIsoOrDate(item.optString("created_at"), item.optString("date")));
            if (item.optDouble("weight_kg", 0) > 0) record.put("weight_kg", item.optDouble("weight_kg"));
            record.put("note", nonEmpty(item.optString("note"), item.optString("angle")));
            JSONObject metadata = new JSONObject();
            metadata.put("name", id + "." + ext);
            metadata.put("mime_type", photoMimeType(ext));
            metadata.put("size_bytes", file.length());
            metadata.put("sha256", hash);
            record.put("file", metadata);
            out.put(record);
        }
        return out;
    }

    private static JSONArray canonicalSessions() throws JSONException {
        JSONArray out = new JSONArray(), source = sessions();
        for (int i = 0; source != null && i < source.length(); i++) {
            JSONObject session = source.optJSONObject(i);
            if (session == null) continue;
            JSONObject item = new JSONObject();
            item.put("id", canonicalUuid("session", nonEmpty(session.optString("id"), session.optString("date") + ":" + i)));
            item.put("local_date", session.optString("date"));
            item.put("status", sessionCompleted(session)
                    || "completed".equals(session.optString("sessionStatus")) ? "completed" : "in_progress");
            item.put("feeling", session.optString("state"));
            item.put("note", session.optString("note"));
            double bodyWeight = sessionBodyWeightKg(session);
            item.put("body_weight_kg", bodyWeight);
            item.put("body_weight_source", bodyWeightSource(session));
            item.put("timing", canonicalTiming(session));
            JSONArray allExercises = new JSONArray();
            appendCanonicalExercises(allExercises, session.optJSONArray("exercises"), true, bodyWeight);
            appendCanonicalExercises(allExercises, session.optJSONArray("pending"), false, bodyWeight);
            item.put("exercises", allExercises);
            JSONObject summary = new JSONObject();
            summary.put("formula_version", 2);
            summary.put("exercise_count", allExercises.length());
            summary.put("completed_set_count", canonicalCompletedSetCount(allExercises));
            summary.put("volume_kg", canonicalVolume(allExercises));
            summary.put("estimated_kcal", sessionCalories(session));
            item.put("summary", summary);
            out.put(item);
        }
        return out;
    }

    private static JSONObject canonicalTiming(JSONObject session) throws JSONException {
        JSONObject out = new JSONObject();
        long t0 = session.optLong("t0", 0), t1 = session.optLong("t1", 0);
        out.put("started_at", t0 > 0 ? isoAt(t0) : JSONObject.NULL);
        out.put("ended_at", t1 > 0 ? isoAt(t1) : JSONObject.NULL);
        out.put("duration_seconds", sessionSeconds(session));
        return out;
    }

    private static void appendCanonicalExercises(JSONArray target, JSONArray source, boolean completed,
                                                  double bodyWeight) throws JSONException {
        for (int i = 0; source != null && i < source.length(); i++) {
            JSONObject exercise = source.optJSONObject(i);
            if (exercise == null) continue;
            String name = exercise.optString("name").trim();
            String canonicalName = canonicalExercise(name);
            String mode = nonEmpty(exercise.optString("load_mode"), loadMode(name));
            JSONObject item = new JSONObject();
            item.put("id", canonicalUuid("exercise", nonEmpty(exercise.optString("id"), name + ":" + i)));
            String storedDefinition = exercise.optString("definition_id");
            String resolvedDefinition;
            if (LIB_EX.containsKey(canonicalName)) resolvedDefinition = definitionId(canonicalName);
            else {
                resolvedDefinition = customExerciseId(storedDefinition);
                if (resolvedDefinition.isEmpty()) resolvedDefinition = definitionId(canonicalName);
            }
            item.put("definition_id", resolvedDefinition);
            item.put("name", canonicalName);
            String canonicalId = LIB_EX.containsKey(canonicalName)
                    ? stableKey(analysisExerciseKey(canonicalName))
                    : "custom:" + resolvedDefinition;
            item.put("canonical_id", canonicalId);
            item.put("body_part", standardBodyPart(nonEmpty(exercise.optString("body_part"), catOf(name))));
            item.put("equipment", nonEmpty(exercise.optString("equipment"), eqOf(name)));
            item.put("load_mode", mode);
            item.put("status", completed ? "completed" : "active");
            if (exercise.optJSONObject("timing") != null)
                item.put("timing", canonicalExerciseTiming(exercise.optJSONObject("timing")));
            if ("cardio".equals(mode)) canonicalCardioExercise(item, exercise, bodyWeight);
            else canonicalStrengthExercise(item, exercise, mode, bodyWeight, completed);
            target.put(item);
        }
    }

    private static void canonicalStrengthExercise(JSONObject target, JSONObject source, String mode,
                                                  double bodyWeight, boolean completedExercise) throws JSONException {
        JSONArray sets = new JSONArray(), sourceSets = source.optJSONArray("sets");
        double volume = 0, max = 0, oneRm = 0; int completedCount = 0;
        Map<String, Boolean> completedDropGroups = new HashMap<>();
        for (int i = 0; sourceSets != null && i < sourceSets.length(); i++) {
            JSONObject raw = sourceSets.optJSONObject(i);
            if (raw == null) continue;
            JSONObject set = new JSONObject();
            set.put("id", canonicalUuid("set", nonEmpty(raw.optString("id"), target.optString("id") + ":" + i)));
            set.put("order", i + 1);
            int reps = Math.max(0, Math.min(1000, (int) Math.round(raw.optDouble("reps", 0))));
            boolean completed = raw.has("completed") ? raw.optBoolean("completed")
                    : raw.has("done") ? raw.optBoolean("done") : completedExercise && reps > 0;
            set.put("reps", reps);
            set.put("status", completed ? "completed" : "planned");
            String setType = normalizedSetType(raw.optString("set_type"));
            if (!"working".equals(setType)) set.put("set_type", setType);
            String setLabel = raw.optString("set_label").trim();
            if (!setLabel.isEmpty()) set.put("set_label", setLabel);
            JSONObject setGroup = canonicalSetGroup(raw);
            if (setGroup != null) set.put("set_group", setGroup);
            putNullable(set, "completed_at", timestampValue(raw, "completed_at", "completed_at_ms"));
            double recorded = Math.max(0, raw.optDouble("weight", 0));
            double effective = "assisted".equals(mode) ? Math.max(0, bodyWeight - recorded)
                    : "bodyweight".equals(mode) ? Math.max(0, bodyWeight + recorded) : recorded;
            JSONObject load = new JSONObject();
            if ("assisted".equals(mode)) {
                load.put("body_weight_kg", bodyWeight); load.put("assistance_kg", recorded);
            } else if ("bodyweight".equals(mode)) {
                load.put("body_weight_kg", bodyWeight); load.put("additional_kg", recorded);
            } else load.put("external_kg", recorded);
            load.put("effective_kg", effective);
            set.put("load", load);
            if (!"warmup".equals(setType)) {
                boolean validCompleted = completed && reps > 0;
                if (isDropSetGroup(raw)) {
                    String groupId = raw.optString("group_id");
                    boolean allCompleted = completedDropGroups.containsKey(groupId)
                            ? completedDropGroups.get(groupId) : true;
                    completedDropGroups.put(groupId, allCompleted && validCompleted);
                } else if (validCompleted) completedCount++;
            }
            if (completed && reps > 0 && !"warmup".equals(setType)) {
                volume += effective * reps; max = Math.max(max, effective);
                oneRm = Math.max(oneRm, effective * (1 + reps / 30.0));
            }
            sets.put(set);
        }
        for (Boolean allCompleted : completedDropGroups.values())
            if (Boolean.TRUE.equals(allCompleted)) completedCount++;
        target.put("sets", sets); target.put("cardio", JSONObject.NULL);
        JSONObject summary = new JSONObject();
        summary.put("completed_set_count", completedCount); summary.put("volume_kg", volume);
        summary.put("max_effective_load_kg", max); summary.put("estimated_1rm_kg", oneRm);
        target.put("summary", summary);
    }

    private static JSONObject canonicalSetGroup(JSONObject raw) throws JSONException {
        String id = raw.optString("group_id").trim();
        String type = raw.optString("group_type").trim();
        String label = raw.optString("group_label").trim();
        if (id.isEmpty() && type.isEmpty() && label.isEmpty()) return null;
        JSONObject group = new JSONObject();
        group.put("id", canonicalUuid("set-group", id.isEmpty() ? type + ":" + label : id));
        group.put("type", type.isEmpty() ? "custom" : type);
        if (!label.isEmpty()) group.put("label", label);
        if (raw.has("group_round")) group.put("round", Math.max(1, raw.optInt("group_round", 1)));
        if (raw.has("group_position")) group.put("position", Math.max(1, raw.optInt("group_position", 1)));
        return group;
    }

    private static void canonicalCardioExercise(JSONObject target, JSONObject source,
                                                double bodyWeight) throws JSONException {
        JSONArray segments = new JSONArray(), sourceSets = source.optJSONArray("sets");
        long duration = 0; double distance = 0, repetitions = 0; int kcal = 0;
        for (int i = 0; sourceSets != null && i < sourceSets.length(); i++) {
            JSONObject raw = sourceSets.optJSONObject(i);
            if (raw == null) continue;
            JSONObject segment = new JSONObject();
            segment.put("id", canonicalUuid("segment", nonEmpty(raw.optString("id"), target.optString("id") + ":" + i)));
            long seconds = Math.max(0L, Math.round(raw.optDouble("reps", 0) * 60.0));
            double primary = Math.max(0, raw.optDouble("weight", 0));
            segment.put("duration_seconds", seconds);
            if (isJumpCardioName(source.optString("name"))) segment.put("repetitions", primary);
            else segment.put("distance_m", primary * 1000.0);
            JSONObject metrics = new JSONObject();
            if (raw.has("speed")) metrics.put("speed_kmh", raw.optDouble("speed"));
            if (raw.has("incline")) metrics.put("incline_percent", raw.optDouble("incline"));
            segment.put("metrics", metrics);
            int segmentKcal = cardioCalories(source.optString("name"), raw, bodyWeight);
            segment.put("estimated_kcal", segmentKcal);
            duration += seconds; kcal += segmentKcal;
            if (isJumpCardioName(source.optString("name"))) repetitions += primary;
            else distance += primary * 1000.0;
            segments.put(segment);
        }
        JSONObject cardio = new JSONObject();
        cardio.put("duration_seconds", duration);
        JSONObject metrics = new JSONObject();
        if (isJumpCardioName(source.optString("name"))) metrics.put("repetitions", repetitions);
        else cardio.put("distance_m", distance);
        cardio.put("estimated_kcal", kcal); cardio.put("metrics", metrics);
        cardio.put("segments", segments);
        target.put("sets", new JSONArray());
        target.put("cardio", cardio);
        JSONObject summary = new JSONObject();
        summary.put("completed_set_count", segments.length()); summary.put("volume_kg", 0);
        summary.put("estimated_kcal", kcal); target.put("summary", summary);
    }

    private static JSONObject canonicalExerciseTiming(JSONObject timing) throws JSONException {
        JSONObject out = new JSONObject();
        String started = timing.optString("started_at"), ended = timing.optString("ended_at");
        if (started.isEmpty() && timing.optLong("started_at_ms", 0) > 0) started = isoAt(timing.optLong("started_at_ms"));
        if (ended.isEmpty() && timing.optLong("ended_at_ms", 0) > 0) ended = isoAt(timing.optLong("ended_at_ms"));
        putNullable(out, "started_at", started); putNullable(out, "ended_at", ended);
        if (timing.has("duration_seconds")) out.put("duration_seconds", timing.optInt("duration_seconds"));
        return out;
    }

    private static int canonicalCompletedSetCount(JSONArray exercises) {
        int count = 0;
        for (int i = 0; i < exercises.length(); i++) {
            JSONObject exercise = exercises.optJSONObject(i);
            if (exercise == null) continue;
            JSONObject summary = exercise.optJSONObject("summary");
            count += summary == null ? 0 : summary.optInt("completed_set_count", 0);
        }
        return count;
    }

    private static double canonicalVolume(JSONArray exercises) {
        double value = 0;
        for (int i = 0; i < exercises.length(); i++) {
            JSONObject exercise = exercises.optJSONObject(i);
            JSONObject summary = exercise == null ? null : exercise.optJSONObject("summary");
            if (summary != null) value += summary.optDouble("volume_kg", 0);
        }
        return value;
    }

    private static void validateCanonical(JSONObject snapshot) throws JSONException {
        if (snapshot.optInt("schema_version") != DATA_SCHEMA_VERSION) throw new JSONException("schema version mismatch");
        JSONArray canonicalSessions = snapshot.optJSONArray("training_sessions");
        if (canonicalSessions == null || canonicalSessions.length() != sessions().length())
            throw new JSONException("session count mismatch");
        if (snapshot.optJSONArray("weight_records").length() != weights().length())
            throw new JSONException("weight record count mismatch");
        if (snapshot.optJSONArray("photo_records").length() > photos().length())
            throw new JSONException("photo record count mismatch");
        int runtimeExercises = 0, runtimeSets = 0, canonicalExercises = 0, canonicalSets = 0;
        for (int i = 0; i < sessions().length(); i++) {
            JSONObject session = sessions().optJSONObject(i);
            JSONArray[] groups = {session == null ? null : session.optJSONArray("exercises"),
                    session == null ? null : session.optJSONArray("pending")};
            for (JSONArray group : groups) for (int j = 0; group != null && j < group.length(); j++) {
                JSONObject exercise = group.optJSONObject(j); runtimeExercises++;
                JSONArray sets = exercise == null ? null : exercise.optJSONArray("sets");
                runtimeSets += sets == null ? 0 : sets.length();
            }
            JSONObject canonicalSession = canonicalSessions.optJSONObject(i);
            JSONArray exercises = canonicalSession == null ? null : canonicalSession.optJSONArray("exercises");
            canonicalExercises += exercises == null ? 0 : exercises.length();
            for (int j = 0; exercises != null && j < exercises.length(); j++) {
                JSONObject exercise = exercises.optJSONObject(j);
                JSONArray sets = exercise == null ? null : exercise.optJSONArray("sets");
                JSONObject cardio = exercise == null ? null : exercise.optJSONObject("cardio");
                JSONArray segments = cardio == null ? null : cardio.optJSONArray("segments");
                canonicalSets += sets != null && sets.length() > 0 ? sets.length() : segments == null ? 0 : segments.length();
            }
        }
        if (runtimeExercises != canonicalExercises || runtimeSets != canonicalSets)
            throw new JSONException("training detail count mismatch");
    }

    private static String definitionId(String name) throws JSONException {
        if (LIB_EX.containsKey(name)) return "builtin:" + stableKey(name);
        JSONObject ids = DATA.optJSONObject("exerciseDefinitionIds");
        String id = customExerciseId(ids.optString(name));
        if (id.isEmpty()) { id = UUID.randomUUID().toString(); ids.put(name, id); }
        return id;
    }

    private static String customExerciseId(String value) {
        String id = value == null ? "" : value.trim();
        if (id.startsWith("custom:")) id = id.substring("custom:".length());
        try { return UUID.fromString(id).toString(); }
        catch (Exception ignored) { return ""; }
    }

    private static String stableKey(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(
                    (value == null ? "" : value.trim()).getBytes(StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < 10; i++) out.append(String.format(Locale.US, "%02x", digest[i]));
            return out.toString();
        } catch (Exception ignored) { return Integer.toHexString(String.valueOf(value).hashCode()); }
    }

    private static String timestampValue(JSONObject source, String isoKey, String millisKey) {
        String value = source.optString(isoKey);
        if (!value.isEmpty()) return value;
        long millis = source.optLong(millisKey, 0);
        return millis > 0 ? isoAt(millis) : "";
    }

    private static void putNullable(JSONObject target, String key, String value) throws JSONException {
        target.put(key, value == null || value.trim().isEmpty() ? JSONObject.NULL : value);
    }

    private static String nonEmpty(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }

    private static boolean arrayContains(JSONArray array, String value) {
        for (int i = 0; array != null && i < array.length(); i++)
            if (value.equals(array.optString(i))) return true;
        return false;
    }

    private static boolean exerciseHasCompletedSet(JSONObject exercise) {
        JSONArray sets = exercise == null ? null : exercise.optJSONArray("sets");
        for (int i = 0; sets != null && i < sets.length(); i++) {
            JSONObject set = sets.optJSONObject(i);
            if (set != null && (set.optBoolean("completed") || set.optBoolean("done"))) return true;
        }
        return false;
    }

    private static boolean sessionCompleted(JSONObject session) {
        if (session.optLong("t1", 0) > 0 || !session.optString("end").trim().isEmpty()) return true;
        JSONObject timing = session.optJSONObject("timing");
        if (timing != null && (!timing.optString("ended_at").isEmpty()
                || timing.optLong("ended_at_ms", 0) > 0)) return true;
        if (l("fitlog-start-at", 0) > 0 && today().equals(session.optString("date"))) return false;
        String date = session.optString("date");
        if (!date.isEmpty() && date.compareTo(today()) > 0) return false;
        JSONArray completed = session.optJSONArray("exercises");
        for (int i = 0; completed != null && i < completed.length(); i++) {
            JSONObject exercise = completed.optJSONObject(i);
            JSONArray sets = exercise == null ? null : exercise.optJSONArray("sets");
            for (int j = 0; sets != null && j < sets.length(); j++) {
                JSONObject set = sets.optJSONObject(j);
                if (set != null && set.optDouble("reps", 0) > 0) return true;
            }
        }
        return false;
    }

    private static String bodyWeightSource(JSONObject session) {
        String explicit = session.optString("bodyWeightSource", session.optString("body_weight_source"));
        if (!explicit.isEmpty()) return explicit;
        return hasNearestWeightRecord(session.optString("date")) ? "nearest_record"
                : sp != null && sp.contains("fitlog-bodyweight-fallback") ? "configured_default" : "fallback_75";
    }

    private static boolean hasNearestWeightRecord(String date) {
        if (dateTime(date) <= 0) return false;
        for (int i = 0; weights() != null && i < weights().length(); i++) {
            JSONObject item = weights().optJSONObject(i);
            if (item != null && item.optDouble("weight", 0) > 0 && dateTime(item.optString("date")) > 0) return true;
        }
        return false;
    }

    private static double configuredBodyWeightKg() {
        return parseNum(s("fitlog-bodyweight-fallback", "75"), 75);
    }

    private static boolean isJumpCardioName(String name) {
        return name != null && name.contains("跳绳");
    }

    private static String isoAt(long millis) {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date(millis));
    }

    private static String localDateFromIso(String value) {
        if (value != null && value.length() >= 10) {
            String date = value.substring(0, 10);
            if (date.matches("\\d{4}-\\d{2}-\\d{2}")) return date;
        }
        long millis = parseIsoMillis(value);
        return millis <= 0 ? "" : new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(millis));
    }

    private static String validIsoOrDate(String iso, String date) throws JSONException {
        if (iso != null && iso.matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(?:\\.\\d+)?(?:Z|[+-]\\d{2}:\\d{2})"))
            return iso;
        if (date != null && date.matches("\\d{4}-\\d{2}-\\d{2}")) {
            TimeZone zone = TimeZone.getDefault();
            long noon;
            try {
                SimpleDateFormat input = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
                input.setTimeZone(zone);
                noon = input.parse(date + " 12:00:00").getTime();
            } catch (Exception e) { throw new JSONException("invalid local date: " + date); }
            int offsetMinutes = zone.getOffset(noon) / 60000;
            char sign = offsetMinutes < 0 ? '-' : '+';
            int absolute = Math.abs(offsetMinutes);
            return date + "T12:00:00" + sign
                    + String.format(Locale.US, "%02d:%02d", absolute / 60, absolute % 60);
        }
        throw new JSONException("missing timestamp");
    }

    private static String canonicalUuid(String namespace, String value) {
        String raw = value == null ? "" : value.trim();
        try { return UUID.fromString(raw).toString(); }
        catch (Exception ignored) {}
        if (raw.isEmpty()) return newId();
        return UUID.nameUUIDFromBytes((namespace + ":" + raw).getBytes(StandardCharsets.UTF_8)).toString();
    }

    private static String standardBodyPart(String value) {
        String part = value == null ? "" : value.trim();
        for (String allowed : CATS) if (allowed.equals(part)) return part;
        return "其他";
    }

    static String archivePhotoId(JSONObject photo) {
        return canonicalUuid("photo", photo == null ? "" : photo.optString("id"));
    }

    private static String photoMimeType(String ext) {
        if ("png".equals(ext)) return "image/png";
        if ("webp".equals(ext)) return "image/webp";
        if ("heic".equals(ext)) return "image/heic";
        if ("heif".equals(ext)) return "image/heif";
        return "image/jpeg";
    }

    private static String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[32768]; int count;
            while ((count = in.read(buffer)) > 0) digest.update(buffer, 0, count);
        }
        StringBuilder out = new StringBuilder();
        for (byte value : digest.digest()) out.append(String.format(Locale.US, "%02x", value & 0xff));
        return out.toString();
    }

    private static long parseIsoMillis(String value) {
        if (value == null || value.trim().isEmpty()) return 0;
        String normalized = value.trim();
        int dot = normalized.indexOf('.');
        if (dot >= 0) {
            int zone = normalized.indexOf('Z', dot);
            if (zone < 0) {
                int plus = normalized.indexOf('+', dot), minus = normalized.indexOf('-', dot);
                zone = plus >= 0 ? plus : minus;
            }
            if (zone > dot + 4) normalized = normalized.substring(0, dot + 4) + normalized.substring(zone);
        }
        String[] patterns = {"yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ssXXX",
                "yyyy-MM-dd'T'HH:mm:ss.SSSX", "yyyy-MM-dd'T'HH:mm:ssX"};
        for (String pattern : patterns) try { return new SimpleDateFormat(pattern, Locale.US).parse(normalized).getTime(); }
        catch (Exception ignored) {}
        return 0;
    }

    private static String localHm(String iso) {
        long millis = parseIsoMillis(iso);
        return millis <= 0 ? "" : new SimpleDateFormat("HH:mm", Locale.US).format(new Date(millis));
    }

    /** Runtime-only revision for derived UI caches; it is never serialized. */
    static long dataRevision() { return dataRevision; }

    private static final Handler H = new Handler(Looper.getMainLooper());
    private static Runnable pendingSave;
    private static Runnable pendingSettingSave;

    private static void scheduleSettingSave(String key) {
        if (DATA == null || !isPortableSetting(key)) return;
        if (pendingSettingSave != null) H.removeCallbacks(pendingSettingSave);
        pendingSettingSave = () -> {
            pendingSettingSave = null;
            persist(true);
        };
        H.postDelayed(pendingSettingSave, 500);
    }

    /**
     * 组输入每敲一个字符都会改数据，但没必要每个字符写一次盘。
     * 合并到 350ms 后再落盘，打字时不卡；离开页面时 flushSave 兜底。
     */
    static void saveSoon() {
        if (DATA == null) return;
        if (pendingSave != null) H.removeCallbacks(pendingSave);
        pendingSave = new Runnable() {
            @Override public void run() { pendingSave = null; save(); }
        };
        H.postDelayed(pendingSave, 350);
    }

    static void flushSave() {
        if (pendingSave != null) save();
        else if (pendingSettingSave != null) persist(true);
    }

    /**
     * UI code expects the compact runtime containers to always exist. A schema-6 snapshot or a
     * partially recovered legacy file can briefly reach memory through import/recovery paths, so
     * repair the shape at the data boundary instead of forcing every page to handle null values.
     */
    private static synchronized void ensureRuntimeShape() {
        if (DATA != null
                && DATA.opt("sessions") instanceof JSONArray
                && DATA.opt("weights") instanceof JSONArray
                && DATA.opt("photos") instanceof JSONArray
                && DATA.opt("groups") instanceof JSONArray
                && DATA.opt("exercises") instanceof JSONObject
                && DATA.opt("eq") instanceof JSONObject
                && DATA.opt("loadModes") instanceof JSONObject
                && DATA.opt("exerciseDefinitionIds") instanceof JSONObject) return;
        try {
            DATA = normalize(runtimeData(DATA));
            localDataDurable = true;
            return;
        } catch (Exception error) {
            if (DATA == null) DATA = new JSONObject();
            try {
                if (!(DATA.opt("sessions") instanceof JSONArray)) DATA.put("sessions", new JSONArray());
                if (!(DATA.opt("weights") instanceof JSONArray)) DATA.put("weights", new JSONArray());
                if (!(DATA.opt("photos") instanceof JSONArray)) DATA.put("photos", new JSONArray());
                if (!(DATA.opt("templates") instanceof JSONArray)) DATA.put("templates", new JSONArray());
                if (!(DATA.opt("cats") instanceof JSONArray)) DATA.put("cats", new JSONArray());
                if (!(DATA.opt("groups") instanceof JSONArray)) DATA.put("groups", new JSONArray());
                if (!(DATA.opt("exercises") instanceof JSONObject)) DATA.put("exercises", new JSONObject());
                if (!(DATA.opt("eq") instanceof JSONObject)) DATA.put("eq", new JSONObject());
                if (!(DATA.opt("loadModes") instanceof JSONObject)) DATA.put("loadModes", new JSONObject());
                if (!(DATA.opt("exerciseDefinitionIds") instanceof JSONObject))
                    DATA.put("exerciseDefinitionIds", new JSONObject());
            } catch (JSONException ignored) {}
            localDataDurable = false;
            lastPersistError = "数据结构恢复失败：" + (error.getMessage() == null ? "未知错误" : error.getMessage());
            if (sp != null) sp.edit().putString("fitlog-last-data-error", lastPersistError).apply();
        }
    }

    static JSONArray sessions() { ensureRuntimeShape(); return DATA.optJSONArray("sessions"); }
    static JSONArray weights() { ensureRuntimeShape(); return DATA.optJSONArray("weights"); }
    static JSONArray photos() { ensureRuntimeShape(); return DATA.optJSONArray("photos"); }
    static JSONArray groups() { ensureRuntimeShape(); return DATA.optJSONArray("groups"); }
    static JSONObject exercises() { ensureRuntimeShape(); return DATA.optJSONObject("exercises"); }
    static JSONObject eq() { ensureRuntimeShape(); return DATA.optJSONObject("eq"); }
    static JSONObject loadModes() { ensureRuntimeShape(); return DATA.optJSONObject("loadModes"); }

    static JSONObject sessionToday(boolean create) {
        String t = today();
        JSONArray ss = sessions();
        for (int i = ss.length() - 1; i >= 0; i--) {
            JSONObject s = ss.optJSONObject(i);
            if (s != null && t.equals(s.optString("date"))) return s;
        }
        if (!create) return null;
        return createTodaySession(ss, t);
    }

    /** 同一天可以有多场训练；已完成的当天记录不能被下一场重新打开。 */
    static JSONObject sessionForWorkoutStart() {
        JSONObject latest = sessionToday(false);
        if (latest != null && !sessionCompleted(latest)) return latest;
        return createTodaySession(sessions(), today());
    }

    private static JSONObject createTodaySession(JSONArray ss, String date) {
        JSONObject s = new JSONObject();
        try {
            s.put("id", newId()); s.put("date", date); s.put("start", ""); s.put("end", "");
            s.put("sec", 0); s.put("state", ""); s.put("note", "");
            s.put("exercises", new JSONArray()); s.put("pending", new JSONArray());
        } catch (Exception ignored) {}
        ss.put(s); save();
        return s;
    }

    static void prepareExercise(JSONObject exercise) {
        if (exercise == null) return;
        try {
            if (exercise.optString("id").isEmpty()) exercise.put("id", newId());
            JSONObject timing = exercise.optJSONObject("timing");
            if (timing == null) { timing = new JSONObject(); exercise.put("timing", timing); }
            if (!timing.has("started_at_ms") && l("fitlog-start-at", 0) > 0)
                timing.put("started_at_ms", System.currentTimeMillis());
            JSONArray sets = exercise.optJSONArray("sets");
            for (int i = 0; sets != null && i < sets.length(); i++) prepareSet(sets.optJSONObject(i), i);
        } catch (Exception ignored) {}
    }

    static void prepareSet(JSONObject set, int order) {
        if (set == null) return;
        try {
            if (set.optString("id").isEmpty()) set.put("id", newId());
            set.put("order", order + 1);
            if (!set.has("created_at_ms")) set.put("created_at_ms", System.currentTimeMillis());
            normalizeSetClassification(set);
        } catch (Exception ignored) {}
    }

    static String normalizedSetType(String value) {
        String type = value == null ? "" : value.trim().toLowerCase(Locale.US);
        if ("warmup".equals(type) || "drop".equals(type) || "failure".equals(type)
                || "backoff".equals(type) || "custom".equals(type)) return type;
        return "working";
    }

    static boolean isWarmupSet(JSONObject set) {
        return set != null && "warmup".equals(normalizedSetType(set.optString("set_type")));
    }

    static boolean isDropSetGroup(JSONObject set) {
        return set != null && "drop_set".equals(set.optString("group_type"))
                && !set.optString("group_id").trim().isEmpty();
    }

    static String setClassificationLabel(JSONObject set) {
        if (set == null) return "";
        String groupType = set.optString("group_type");
        if (!groupType.isEmpty()) {
            String label = set.optString("group_label").trim();
            if ("drop_set".equals(groupType)) {
                int position = Math.max(1, set.optInt("group_position", 1));
                return "降" + position;
            }
            return "superset".equals(groupType)
                    ? (label.isEmpty() ? "超级" : "超" + label) : (label.isEmpty() ? "组合" : label);
        }
        String type = normalizedSetType(set.optString("set_type"));
        if ("warmup".equals(type)) return "热";
        if ("drop".equals(type)) return "降";
        if ("failure".equals(type)) return "力竭";
        if ("backoff".equals(type)) return "回退";
        if ("custom".equals(type)) return nonEmpty(set.optString("set_label"), "特殊");
        return "";
    }

    static void finishExerciseTiming(JSONObject exercise) {
        if (exercise == null) return;
        try {
            prepareExercise(exercise);
            JSONObject timing = exercise.optJSONObject("timing");
            long end = System.currentTimeMillis();
            timing.put("ended_at_ms", end);
            long start = timing.optLong("started_at_ms", 0);
            if (start > 0) timing.put("elapsed_seconds", Math.max(0, (end - start) / 1000));
        } catch (Exception ignored) {}
    }

    static void recordRestStart(int plannedSeconds, String label) {
        // Countdown remains a runtime feature. Detailed rest history is not analyzed, so it is
        // deliberately excluded from the durable JSON until a real consumer exists.
    }

    static void recordRestEnd(boolean completed) {
        setS("fitlog-active-rest-id", "");
        setS("fitlog-rest-anchor-exercise-id", "");
        setS("fitlog-rest-anchor-set-id", "");
    }

    static JSONArray batchOf(JSONObject s) {
        if (s == null) return new JSONArray();
        JSONArray p = s.optJSONArray("pending");
        if (p == null) {
            p = new JSONArray();
            try { s.put("pending", p); } catch (Exception ignored) {}
        }
        return p;
    }
    /** Official set count used by local analysis. Warm-up sets are recorded separately. */
    static int setsOf(JSONObject s) { return countSets(s == null ? null : s.optJSONArray("exercises"), false, true); }
    static int setsCount(JSONArray es) { return countSets(es, false, false); }
    static int warmupSetsOf(JSONObject s) { return countSets(s == null ? null : s.optJSONArray("exercises"), true, true); }
    static int warmupSetsCount(JSONArray es) { return countSets(es, true, false); }
    static int recordedSetsOf(JSONObject s) {
        return setsOf(s) + warmupSetsOf(s);
    }
    static int recordedSetsCount(JSONArray es) {
        return setsCount(es) + warmupSetsCount(es);
    }
    private static int countSets(JSONArray exercises, boolean warmup, boolean meaningfulOnly) {
        int n = 0;
        for (int i = 0; exercises != null && i < exercises.length(); i++) {
            JSONObject exercise = exercises.optJSONObject(i);
            JSONArray sets = exercise == null ? null : exercise.optJSONArray("sets");
            Set<String> countedDropGroups = new HashSet<>();
            for (int j = 0; sets != null && j < sets.length(); j++) {
                JSONObject set = sets.optJSONObject(j);
                if (set == null || isWarmupSet(set) != warmup
                        || meaningfulOnly && !isMeaningfulSet(set)) continue;
                if (!warmup && isDropSetGroup(set)) {
                    if (countedDropGroups.add(set.optString("group_id"))) n++;
                } else n++;
            }
        }
        return n;
    }
    static int workingSetCount(JSONArray sets) { return countDirectSets(sets, false); }
    static int warmupSetCount(JSONArray sets) { return countDirectSets(sets, true); }
    private static int countDirectSets(JSONArray sets, boolean warmup) {
        int n = 0;
        Set<String> countedDropGroups = new HashSet<>();
        for (int i = 0; sets != null && i < sets.length(); i++) {
            JSONObject set = sets.optJSONObject(i);
            if (set == null || isWarmupSet(set) != warmup || !isMeaningfulSet(set)) continue;
            if (!warmup && isDropSetGroup(set)) {
                if (countedDropGroups.add(set.optString("group_id"))) n++;
            } else n++;
        }
        return n;
    }

    /** 次数（有氧为分钟）大于 0 才是可保存、可统计的训练数据。 */
    static boolean isMeaningfulSet(JSONObject set) {
        return set != null && set.optDouble("reps", 0) > 0;
    }

    /** 清理已完成区中的默认空组；不修改任何有实际次数的训练数据。 */
    static void pruneCompletedSession(JSONObject session) {
        if (session == null) return;
        JSONArray source = session.optJSONArray("exercises");
        JSONArray exercises = new JSONArray();
        for (int i = 0; source != null && i < source.length(); i++) {
            JSONObject exercise = source.optJSONObject(i);
            JSONArray sourceSets = exercise == null ? null : exercise.optJSONArray("sets");
            JSONArray sets = new JSONArray();
            for (int j = 0; sourceSets != null && j < sourceSets.length(); j++) {
                JSONObject set = sourceSets.optJSONObject(j);
                if (!isMeaningfulSet(set)) continue;
                prepareSet(set, sets.length());
                sets.put(set);
            }
            if (exercise == null || sets.length() == 0) continue;
            try { exercise.put("sets", sets); } catch (Exception ignored) {}
            exercises.put(exercise);
        }
        try { session.put("exercises", exercises); } catch (Exception ignored) {}
    }

    /** 递减组的所有分段都完成后，才把整组计入已完成正式组。 */
    private static int completedWorkingSetCount(JSONArray sets) {
        int count = 0;
        Map<String, Boolean> completedDropGroups = new HashMap<>();
        for (int i = 0; sets != null && i < sets.length(); i++) {
            JSONObject set = sets.optJSONObject(i);
            if (set == null || isWarmupSet(set)) continue;
            boolean done = isMeaningfulSet(set)
                    && (set.optBoolean("done") || set.optBoolean("completed"));
            if (isDropSetGroup(set)) {
                String groupId = set.optString("group_id");
                boolean allCompleted = completedDropGroups.containsKey(groupId)
                        ? completedDropGroups.get(groupId) : true;
                completedDropGroups.put(groupId, allCompleted && done);
            } else if (done) count++;
        }
        for (Boolean allCompleted : completedDropGroups.values())
            if (Boolean.TRUE.equals(allCompleted)) count++;
        return count;
    }
    static String setCountText(JSONArray sets) {
        int working = workingSetCount(sets), warmup = warmupSetCount(sets);
        if (warmup <= 0) return working + "组";
        if (working <= 0) return "热身" + warmup + "组";
        return "正式" + working + "组  热身" + warmup + "组";
    }
    static String sessionSetCountText(JSONObject session) {
        int working = setsOf(session), warmup = warmupSetsOf(session);
        if (warmup <= 0) return working + "组";
        if (working <= 0) return "热身" + warmup + "组";
        return "正式" + working + "组  热身" + warmup + "组";
    }
    /** 这场已经勾掉的组数：已完成的动作 + 未完成动作里打了勾的组。 */
    static int setsDone(JSONObject s) {
        if (s == null) return 0;
        int n = setsOf(s);
        JSONArray pending = batchOf(s);
        if (pending != null) for (int i = 0; i < pending.length(); i++) {
            JSONObject e = pending.optJSONObject(i);
            JSONArray sets = e == null ? null : e.optJSONArray("sets");
            n += completedWorkingSetCount(sets);
        }
        return n;
    }

    static int warmupSetsDone(JSONObject s) {
        if (s == null) return 0;
        int n = warmupSetsOf(s);
        JSONArray pending = batchOf(s);
        for (int i = 0; pending != null && i < pending.length(); i++) {
            JSONObject exercise = pending.optJSONObject(i);
            JSONArray sets = exercise == null ? null : exercise.optJSONArray("sets");
            for (int j = 0; sets != null && j < sets.length(); j++) {
                JSONObject set = sets.optJSONObject(j);
                if (set != null && set.optBoolean("done") && isWarmupSet(set)) n++;
            }
        }
        return n;
    }

    static double volOf(JSONObject s) {
        double v = 0;
        if (s == null) return 0;
        double bodyWeight = sessionBodyWeightKg(s);
        JSONArray es = s.optJSONArray("exercises");
        if (es != null) for (int i = 0; i < es.length(); i++) {
            JSONObject e = es.optJSONObject(i);
            if (e == null) continue;
            JSONArray sets = e.optJSONArray("sets");
            if (sets == null) continue;
            for (int j = 0; j < sets.length(); j++)
                v += setVol(e.optString("name"), sets.optJSONObject(j), bodyWeight);
        }
        return v;
    }
    static double setVol(String name, JSONObject x) {
        return setVol(name, x, bodyWeightKg());
    }
    static double setVol(String name, JSONObject x, double bodyWeight) {
        if (x == null || isCardio(name) || isWarmupSet(x)) return 0;
        double w = x.optDouble("weight", 0), r = x.optDouble("reps", 0);
        return effectiveWeightKg(name, w, bodyWeight) * r;
    }
    /** 一场训练的容量，直接用吨表述。 */
    static String tVol(JSONObject s) { return tText(volOf(s)); }

    private static int clockDurationSeconds(JSONObject s) {
        if (s == null) return 0;
        String a = s.optString("start"), b = s.optString("end");
        if (a.isEmpty() || b.isEmpty()) return 0;
        try {
            String[] p = a.split(":"), q = b.split(":");
            int startMinutes = Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]);
            int endMinutes = Integer.parseInt(q[0]) * 60 + Integer.parseInt(q[1]);
            if (endMinutes < startMinutes) endMinutes += 24 * 60;
            return Math.max(0, endMinutes - startMinutes) * 60;
        } catch (Exception e) { return 0; }
    }

    static boolean needsDurationRepair(JSONObject s) {
        int clockSeconds = clockDurationSeconds(s);
        if (clockSeconds <= 0) return false;
        int storedSeconds = s.optInt("sec", 0);
        return storedSeconds <= 0 || Math.abs(storedSeconds - clockSeconds) > 120;
    }

    static void applyEditedDuration(JSONObject s) throws JSONException {
        int seconds = clockDurationSeconds(s);
        String date = s.optString("date").trim();
        long start = localDateTimeMillis(date, s.optString("start"));
        long end = localDateTimeMillis(date, s.optString("end"));
        if (seconds > 0 && start > 0 && end >= start) {
            s.put("sec", seconds);
            s.put("t0", start);
            s.put("t1", end);
        } else {
            s.remove("sec");
            s.remove("t0");
            s.remove("t1");
        }
        JSONObject timing = s.optJSONObject("timing");
        if (timing != null) {
            timing.remove("started_at");
            timing.remove("ended_at");
            timing.remove("started_at_ms");
            timing.remove("ended_at_ms");
            timing.remove("duration_seconds");
        }
    }

    private static long localDateTimeMillis(String date, String time) {
        if (date == null || time == null || !date.matches("\\d{4}-\\d{2}-\\d{2}")
                || !time.trim().matches("(?:[01]\\d|2[0-3]):[0-5]\\d")) return 0;
        try {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
            format.setLenient(false);
            return format.parse(date + " " + time.trim()).getTime();
        } catch (Exception ignored) { return 0; }
    }

    static int sessionSeconds(JSONObject s) {
        if (s == null) return 0;
        int sec = s.optInt("sec", 0);
        int measured = sec > 0 ? sec : 0;
        long startedAt = s.optLong("t0", 0), endedAt = s.optLong("t1", 0);
        if (measured <= 0 && startedAt > 0 && endedAt > startedAt)
            measured = (int) Math.min(Integer.MAX_VALUE, Math.round((endedAt - startedAt) / 1000.0));
        if (measured <= 0) measured = clockDurationSeconds(s);
        int cardioSeconds = (int) Math.min(Integer.MAX_VALUE, Math.ceil(cardioMin(s) * 60.0));
        return Math.max(measured, cardioSeconds);
    }
    static int sessMin(JSONObject s) {
        int sec = sessionSeconds(s);
        return sec <= 0 ? 0 : Math.max(1, Math.round(sec / 60f));
    }
    static double cardioMin(JSONObject s) {
        if (s == null) return 0;
        double m = 0;
        JSONArray es = s.optJSONArray("exercises");
        if (es != null) for (int i = 0; i < es.length(); i++) {
            JSONObject e = es.optJSONObject(i);
            if (e == null || !isCardio(e.optString("name"))) continue;
            JSONArray sets = e.optJSONArray("sets");
            if (sets != null) for (int j = 0; j < sets.length(); j++) {
                JSONObject set = sets.optJSONObject(j);
                if (set != null) m += set.optDouble("reps", 0);
            }
        }
        return m;
    }
    static boolean importedCatalog() { return DATA.optJSONArray("activeCatalog") != null; }

    static int catalogCount() {
        JSONArray active = DATA.optJSONArray("activeCatalog");
        return active == null ? exercises().length() : active.length();
    }

    static boolean catalogShows(String name) {
        return !importedCatalog() || arrayContains(DATA.optJSONArray("activeCatalog"), name);
    }

    static void catalogAdd(String name) {
        JSONArray active = DATA.optJSONArray("activeCatalog");
        if (active != null && !arrayContains(active, name)) active.put(name);
    }

    static boolean catalogPreset(String name) { return !importedCatalog() && LIB_EX.containsKey(name); }

    static void removeCatalogExercise(String name) {
        JSONArray active = DATA.optJSONArray("activeCatalog");
        if (active != null) {
            for (int i = active.length() - 1; i >= 0; i--)
                if (name.equals(active.optString(i))) active.remove(i);
        } else {
            exercises().remove(name); eq().remove(name); loadModes().remove(name);
        }
    }

    static boolean replaceCatalog(List<ExerciseCatalog.Entry> items) throws JSONException {
        JSONObject old = DATA;
        JSONObject next = new JSONObject(old.toString());
        if (items != null) {
            if (items.isEmpty()) throw new IllegalArgumentException("动作库不能为空");
            JSONArray active = new JSONArray();
            java.util.HashSet<String> names = new java.util.HashSet<>();
            for (ExerciseCatalog.Entry item : items) {
                String name = canonicalExercise(item.name);
                if (!names.add(name.toLowerCase(Locale.ROOT)))
                    throw new IllegalArgumentException("动作名称重复：" + name);
                String part = "cardio".equals(item.mode) ? "有氧" : standardBodyPart(item.part);
                next.getJSONObject("exercises").put(name, part);
                next.getJSONObject("eq").put(name, normalizeEquipment(item.equipment, name, part));
                JSONObject modes = next.getJSONObject("loadModes");
                if (item.mode.isEmpty() || "cardio".equals(item.mode)) modes.remove(name);
                else modes.put(name, item.mode);
                active.put(name);
            }
            next.put("activeCatalog", active);
        } else {
            next.remove("activeCatalog");
            for (Map.Entry<String, String> entry : LIB_EX.entrySet()) {
                String name = entry.getKey();
                next.getJSONObject("exercises").put(name, entry.getValue());
                next.getJSONObject("eq").put(name, LIB_EQ.get(name));
                next.getJSONObject("loadModes").remove(name);
            }
        }
        DATA = next;
        boolean saved = false;
        try { saved = saveNow(); return saved; }
        finally { if (!saved) DATA = old; }
    }

    static String catOf(String name) {
        String c = exercises().optString(canonicalExercise(name));
        return c.isEmpty() ? "其他" : c;
    }
    static String eqOf(String name) {
        String e = eq().optString(canonicalExercise(name));
        return e.isEmpty() ? "其他器械" : e;
    }
    static boolean isBW(String name) {
        String configured = configuredLoadMode(name);
        if (!configured.isEmpty()) return "bodyweight".equals(configured);
        return isWeightedBodyweight(name) || "无器械".equals(eqOf(name))
                || "单杠/双杠".equals(eqOf(name));
    }
    static boolean isAssisted(String name) {
        String configured = configuredLoadMode(name);
        if (!configured.isEmpty()) return "assisted".equals(configured);
        return isAssistedName(name);
    }

    /** Pure name check used while DATA is still being initialized. */
    private static boolean isAssistedName(String name) {
        String value = canonicalExercise(name);
        return value.contains("助力") && (value.contains("引体") || value.contains("双杠"));
    }
    static boolean isWeightedBodyweight(String name) {
        String value = name == null ? "" : name.trim();
        return value.contains("负重") && (value.contains("引体") || value.contains("双杠")
                || value.contains("俯卧撑") || value.contains("悬垂") || value.contains("倒立撑"));
    }
    static boolean locksBodyweightInput(String name) {
        return isBW(name) && !isWeightedBodyweight(name);
    }
    static String loadMode(String name) {
        if (isCardio(name)) return "cardio";
        String configured = configuredLoadMode(name);
        if (!configured.isEmpty()) return configured;
        if (isAssisted(name)) return "assisted";
        if (isBW(name)) return "bodyweight";
        return "external";
    }
    static String configuredLoadMode(String name) {
        JSONObject modes = loadModes();
        if (modes == null) return "";
        String value = modes.optString(canonicalExercise(name));
        return "external".equals(value) || "bodyweight".equals(value) || "assisted".equals(value)
                ? value : "";
    }
    static void setLoadMode(String name, String mode) {
        JSONObject modes = loadModes();
        if (modes == null || name == null || name.trim().isEmpty()) return;
        try {
            if ("external".equals(mode) || "bodyweight".equals(mode) || "assisted".equals(mode))
                modes.put(name.trim(), mode);
            else modes.remove(name.trim());
        } catch (Exception ignored) {}
    }
    static double effectiveWeightKg(String name, double recordedWeight, double bodyWeight) {
        double weight = Math.max(0, recordedWeight);
        if (isAssisted(name)) return Math.max(0, bodyWeight - weight);
        if (isBW(name)) return Math.max(0, bodyWeight) + weight;
        return weight;
    }
    static boolean isCardio(String name) { return "有氧".equals(catOf(name)); }
    static boolean isJumpCardio(String name) { return isCardio(name) && name.contains("跳绳"); }
    static boolean isBikeCardio(String name) {
        String equipment = eqOf(name);
        return isCardio(name) && (name.contains("单车") || name.contains("骑行")
                || "动感单车".equals(equipment) || "风阻单车".equals(equipment) || "健身车".equals(equipment));
    }
    static boolean isRowCardio(String name) { return isCardio(name) && name.contains("划船机"); }
    static boolean isSwimCardio(String name) {
        return isCardio(name) && ("泳池".equals(eqOf(name)) || name.contains("游泳")
                || name.contains("自由泳") || name.contains("蛙泳") || name.contains("仰泳") || name.contains("蝶泳"));
    }
    static boolean isInclineCardio(String name) { return isCardio(name) && name.contains("爬坡"); }
    static boolean hasSpeedCardio(String name) {
        return isCardio(name) && !isJumpCardio(name) && !isSwimCardio(name) && !isRowCardio(name);
    }
    static String cardioPrimaryLabel(String name) { return isJumpCardio(name) ? "次数" : "距离 km"; }
    static String cardioPrimaryUnit(String name) { return isJumpCardio(name) ? "次" : "km"; }
    static double cardioPrimaryStep(String name) {
        if (isJumpCardio(name)) return 100;
        if (isSwimCardio(name)) return 0.1;
        return 0.5;
    }

    static String cardioSetText(String name, double primary, double minutes) {
        String first = compact(primary);
        String time = compact(minutes);
        if (isJumpCardio(name)) return (first.isEmpty() ? "—" : first) + " 次 · "
                + (time.isEmpty() ? "—" : time) + " 分";
        String base = (first.isEmpty() ? "—" : first) + " km · "
                + (time.isEmpty() ? "—" : time) + " 分";
        if (primary <= 0 || minutes <= 0) return base;
        if (isBikeCardio(name)) {
            double speed = primary / (minutes / 60.0);
            return base + " · " + String.format(Locale.US, "%.1f km/h", speed);
        }
        double sec = isRowCardio(name) ? minutes * 60.0 / (primary * 2.0)
                : isSwimCardio(name) ? minutes * 60.0 / (primary * 10.0)
                : minutes * 60.0 / primary;
        int rounded = Math.max(0, (int) Math.round(sec));
        String pace = String.format(Locale.US, "%d'%02d\"", rounded / 60, rounded % 60);
        return base + " · " + pace + (isRowCardio(name) ? "/500m"
                : isSwimCardio(name) ? "/100m" : "/km");
    }

    /** 有氧单条记录的完整摘要；旧记录没有扩展字段时仍能正常显示。 */
    static String cardioDetailText(String name, JSONObject set) {
        if (set == null) return "还没有填写有氧数据";
        double primary = set.optDouble("weight", 0);
        double minutes = set.optDouble("reps", 0);
        double incline = set.optDouble("incline", 0);
        double speed = set.optDouble("speed", 0);
        String measure = isJumpCardio(name) ? "次数  " + valueOrDash(primary) + " 次"
                : "距离  " + valueOrDash(primary) + " km";
        String duration = "时间  " + valueOrDash(minutes) + " 分";
        StringBuilder out = new StringBuilder(measure).append("     ").append(duration);

        List<String> details = new ArrayList<>();
        if (isInclineCardio(name) && incline > 0) details.add("坡度  " + compact(incline) + "%");
        if (hasSpeedCardio(name) && speed > 0) details.add("速度  " + compact(speed) + " km/h");
        else {
            String pace = cardioPaceText(name, primary, minutes);
            if (!pace.isEmpty()) details.add(pace);
        }
        int kcal = cardioCalories(name, set);
        if (kcal > 0) details.add("估算  " + kcal + " kcal");
        if (!details.isEmpty()) {
            out.append('\n');
            for (int i = 0; i < details.size(); i++) {
                if (i > 0) out.append("     ");
                out.append(details.get(i));
            }
        }
        return out.toString();
    }

    private static String valueOrDash(double value) {
        String text = compact(value);
        return text.isEmpty() ? "—" : text;
    }

    private static String cardioPaceText(String name, double primary, double minutes) {
        if (primary <= 0 || minutes <= 0 || isJumpCardio(name)) return "";
        if (isBikeCardio(name)) {
            return "均速  " + String.format(Locale.US, "%.1f km/h", primary / (minutes / 60.0));
        }
        double seconds = isRowCardio(name) ? minutes * 60.0 / (primary * 2.0)
                : isSwimCardio(name) ? minutes * 60.0 / (primary * 10.0)
                : minutes * 60.0 / primary;
        int rounded = Math.max(0, (int) Math.round(seconds));
        return "配速  " + String.format(Locale.US, "%d'%02d\"", rounded / 60, rounded % 60)
                + (isRowCardio(name) ? "/500m" : isSwimCardio(name) ? "/100m" : "/km");
    }

    /** 依据活动类型、速度/坡度、时长和最近体重给出保守的热量估算。 */
    static int cardioCalories(String name, JSONObject set) {
        return cardioCalories(name, set, bodyWeightKg());
    }

    private static int cardioCalories(String name, JSONObject set, double bodyWeight) {
        if (set == null) return 0;
        double minutes = set.optDouble("reps", 0);
        if (minutes <= 0) return 0;
        double speed = set.optDouble("speed", 0);
        double incline = Math.max(0, set.optDouble("incline", 0)) / 100.0;
        double met;
        if (isInclineCardio(name) || (name != null && (name.contains("走") || name.contains("步行")))) {
            double kph = speed > 0 ? speed : 5.0;
            double metersPerMinute = kph * 1000.0 / 60.0;
            met = kph >= 8.0
                    ? (0.2 * metersPerMinute + 0.9 * metersPerMinute * incline + 3.5) / 3.5
                    : (0.1 * metersPerMinute + 1.8 * metersPerMinute * incline + 3.5) / 3.5;
        } else if (name != null && name.contains("跑")) {
            double kph = speed > 0 ? speed : 8.0;
            double metersPerMinute = kph * 1000.0 / 60.0;
            met = (0.2 * metersPerMinute + 0.9 * metersPerMinute * incline + 3.5) / 3.5;
        } else if (isJumpCardio(name)) met = 11.0;
        else if (isSwimCardio(name)) met = 8.0;
        else if (isRowCardio(name)) met = 7.0;
        else if (isBikeCardio(name)) {
            double distance = set.optDouble("weight", 0);
            double average = distance > 0 ? distance / (minutes / 60.0) : 0;
            met = average >= 24 ? 10.0 : average >= 19 ? 8.0 : 6.0;
        } else if (name != null && name.contains("椭圆")) met = 6.0;
        else met = 6.0;
        met = Math.max(2.0, Math.min(18.0, met));
        return Math.max(1, (int) Math.round(met * 3.5 * bodyWeight / 200.0 * minutes));
    }

    /** 整场训练估算：有氧单独计算，剩余时长按力量训练密度采用 3.5–6 MET。 */
    static int sessionCalories(JSONObject session) {
        return sessionCalories(session, sessMin(session));
    }

    static int sessionCalories(JSONObject session, int durationMinutes) {
        if (session == null) return 0;
        double bodyWeight = sessionBodyWeightKg(session);
        double cardioMinutes = 0;
        int cardioKcal = 0;
        int strengthSets = 0;
        JSONArray[] groups = {session.optJSONArray("exercises"), session.optJSONArray("pending")};
        for (int groupIndex = 0; groupIndex < groups.length; groupIndex++) {
            JSONArray exercises = groups[groupIndex];
            if (exercises == null) continue;
            for (int i = 0; i < exercises.length(); i++) {
                JSONObject exercise = exercises.optJSONObject(i);
                if (exercise == null) continue;
                String name = exercise.optString("name");
                JSONArray sets = exercise.optJSONArray("sets");
                if (sets == null) continue;
                for (int j = 0; j < sets.length(); j++) {
                    JSONObject set = sets.optJSONObject(j);
                    if (set == null) continue;
                    if (isCardio(name)) {
                        double minutes = Math.max(0, set.optDouble("reps", 0));
                        cardioMinutes += minutes;
                        cardioKcal += cardioCalories(name, set, bodyWeight);
                    } else if (isMeaningfulSet(set)) {
                        strengthSets++;
                    }
                }
            }
        }

        double strengthMinutes;
        if (durationMinutes > cardioMinutes) strengthMinutes = durationMinutes - cardioMinutes;
        else strengthMinutes = strengthSets * 2.5;
        if (strengthSets == 0 || strengthMinutes <= 0) return cardioKcal;
        double density = strengthSets / strengthMinutes;
        double strengthMet = density >= 0.5 ? 6.0 : density >= 0.3 ? 4.5 : 3.5;
        int strengthKcal = (int) Math.round(strengthMet * 3.5 * bodyWeight / 200.0 * strengthMinutes);
        return Math.max(0, cardioKcal + strengthKcal);
    }

    private static String compact(double value) {
        if (value <= 0) return "";
        return Math.abs(value - Math.rint(value)) < 0.001
                ? String.valueOf((long) Math.rint(value))
                : String.format(Locale.US, "%.1f", value);
    }
    static String[] equipsFor(String cat) { return "有氧".equals(cat) ? CARDIO_EQUIP : EQUIP; }

    static String normalizeEquipment(String value, String name, String cat) {
        String equipment = value == null ? "" : value.trim();
        if (equipment.isEmpty() && (name == null || name.trim().isEmpty())) return "";
        if ("自重".equals(equipment)) return inferEquipment(name == null ? "" : name, cat);
        if ("其他".equals(equipment)) return "有氧".equals(cat) ? "其他方式" : "其他器械";
        if ("动感单车".equals(equipment) || "风阻单车".equals(equipment)
                || "健身车".equals(equipment)) return "单车";
        if ("泳池".equals(equipment)) return "游泳";
        return validEquipment(equipment) ? equipment : inferEquipment(name == null ? "" : name, cat);
    }

    private static boolean validEquipment(String value) {
        for (String x : EQUIP) if (x.equals(value)) return true;
        for (String x : CARDIO_EQUIP) if (x.equals(value)) return true;
        return false;
    }

    private static String inferEquipment(String name, String cat) {
        if ("有氧".equals(cat)) {
            if (name.contains("游泳")) return name.contains("开放") ? "户外" : "游泳";
            if (name.contains("滑雪机")) return "滑雪机";
            if (name.contains("波比") || name.contains("开合跳")) return "徒手";
            if (name.contains("战绳")) return "其他方式";
            if (name.contains("爬坡")) return "跑步机";
            if (name.contains("跑")) return name.contains("户外") || name.contains("越野") ? "户外" : "跑步机";
            if (name.contains("单车") || name.contains("骑")) return "单车";
            if (name.contains("椭圆")) return "椭圆机";
            if (name.contains("划船")) return "划船机";
            if (name.contains("跳绳")) return "跳绳";
            return "其他方式";
        }
        if (name.contains("哑铃") || name.contains("阿诺德")) return "哑铃";
        if (name.contains("壶铃")) return "壶铃";
        if (name.contains("弹力带") || name.contains("阻力带")) return "弹力带";
        if (name.contains("史密斯")) return "史密斯机";
        if (name.contains("杠铃") || name.startsWith("T杠") || name.equals("硬拉")
                || name.contains("潘德利") || name.contains("地雷管") || name.contains("陷阱杠")) return "杠铃";
        if (name.contains("农夫行走")) return "哑铃";
        if (name.contains("绳索") || name.contains("拉力器") || name.contains("下压")
                || name.contains("面拉")) return "绳索";
        if (name.contains("助力") && (name.contains("引体") || name.contains("双杠"))) return "固定器械";
        if (name.contains("引体") || name.contains("双杠") || name.contains("悬垂")) return "单杠/双杠";
        if (name.contains("俯卧撑") || name.contains("平板") || name.contains("卷腹")
                || name.contains("仰卧起坐") || name.contains("健腹轮") || name.contains("倒立撑")
                || name.contains("徒手深蹲") || name.contains("凳上反屈伸") || name.contains("死虫")) return "无器械";
        if (name.contains("机") || name.contains("器械") || name.contains("腿举")
                || name.contains("哈克") || name.contains("蝴蝶")) return "固定器械";
        return "其他器械";
    }
    static int partColor(String c) {
        switch (c) {
            case "胸": return 0xFFE0796D;
            case "背": return 0xFF5F9DDB;
            case "肩": return 0xFFD9A44E;
            case "腿": return 0xFF7FB069;
            case "手臂": return 0xFFA98BD6;
            case "腹": return 0xFF4FB3AD;
            case "有氧": return 0xFFE8964E;
            default: return 0xFF8A93A3;
        }
    }
    static double bodyWeightKg() {
        JSONArray ws = weights();
        if (ws != null && ws.length() > 0) {
            JSONObject last = null;
            for (int i = 0; i < ws.length(); i++) {
                JSONObject w = ws.optJSONObject(i);
                if (w != null && (last == null || w.optString("date").compareTo(last.optString("date")) >= 0)) last = w;
            }
            if (last != null && last.optDouble("weight") > 0) return last.optDouble("weight");
        }
        return parseNum(s("fitlog-bodyweight-fallback", "75"), 75);
    }
    static double bodyWeightKgAt(String date) {
        return bodyWeightKgAt(DATA, date);
    }
    static double sessionBodyWeightKg(JSONObject session) {
        if (session == null) return bodyWeightKg();
        double explicit = session.optDouble("body_weight_kg", session.optDouble("estimateWeightKg", 0));
        if (explicit > 0) return explicit;
        return bodyWeightKgAt(session.optString("date"));
    }
    private static double bodyWeightKgAt(JSONObject root, String date) {
        JSONArray ws = root == null ? null : root.optJSONArray("weights");
        JSONObject nearest = null;
        long nearestDistance = Long.MAX_VALUE;
        long targetTime = dateTime(date);
        if (ws != null) for (int i = 0; i < ws.length(); i++) {
            JSONObject w = ws.optJSONObject(i);
            if (w == null || w.optDouble("weight", 0) <= 0) continue;
            String d = w.optString("date");
            long weightTime = dateTime(d);
            if (targetTime <= 0 || weightTime <= 0) continue;
            long distance = Math.abs(weightTime - targetTime);
            if (nearest == null || distance < nearestDistance
                    || (distance == nearestDistance && d.compareTo(nearest.optString("date")) < 0)) {
                nearest = w;
                nearestDistance = distance;
            }
        }
        if (nearest != null) return nearest.optDouble("weight");
        return parseNum(s("fitlog-bodyweight-fallback", "75"), 75);
    }
    private static long dateTime(String date) {
        if (date == null || date.isEmpty()) return 0;
        try { return new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date).getTime(); }
        catch (Exception ignored) { return 0; }
    }
    static double parseNum(String s, double def) {
        try { return s == null || s.isEmpty() ? def : Double.parseDouble(s); }
        catch (Exception e) { return def; }
    }
    static int defaultSets() { return (int) parseNum(s("fitlog-default-sets", "4"), 4); }
    static int firstUseSets() { return (int) parseNum(s("fitlog-first-use-sets", "1"), 1); }
    static String bellName() { return s("fitlog-opt-bell", "clear"); }
    static String bellLabel(String n) {
        String[] ids = {"bell", "chime", "pulse", "soft", "clear", "wood", "warm", "minimal"};
        String[] names = {"清脆", "和弦", "急促", "柔和", "清亮", "木音", "温和", "简短"};
        for (int i = 0; i < ids.length; i++) if (ids[i].equals(n)) return names[i];
        return "清亮";
    }
    static JSONArray restPresets() {
        try {
            JSONArray a = new JSONArray(s("fitlog-rest-presets", "[90,120,180,300]"));
            return a.length() > 0 ? a : new JSONArray("[90,120,180,300]");
        } catch (Exception e) { return new JSONArray(); }
    }
    static List<String> states() {
        List<String> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(s("fitlog-states-v2", new JSONArray(java.util.Arrays.asList(STATES)).toString()));
            for (int i = 0; i < a.length(); i++) out.add(a.optString(i));
        } catch (Exception e) { out.addAll(java.util.Arrays.asList(STATES)); }
        return out;
    }
    static void setStates(List<String> list) {
        JSONArray a = new JSONArray();
        for (String x : list) a.put(x);
        setS("fitlog-states-v2", a.toString());
    }
    static void addState(String name) {
        List<String> a = states();
        if (!a.contains(name)) a.add(name);
        setStates(a);
    }
    /** 删除一个状态；今天这场如果正用着它，一并清掉（同网页 delState）。 */
    static void delState(String name) {
        List<String> a = states();
        a.remove(name);
        setStates(a);
        JSONObject s = sessionToday(false);
        if (s != null && name.equals(s.optString("state"))) { s.remove("state"); save(); }
    }
    static List<String> prefsOn() {
        List<String> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(s("fitlog-trend-blocks-2", new JSONArray(java.util.Arrays.asList(BLOCK_IDS)).toString()));
            for (int i = 0; i < a.length(); i++) {
                String id = a.optString(i);
                if (java.util.Arrays.asList(BLOCK_IDS).contains(id)) out.add(id);
            }
        } catch (Exception e) { out.addAll(java.util.Arrays.asList(BLOCK_IDS)); }
        return out;
    }
    static void setPrefs(List<String> list) {
        JSONArray a = new JSONArray();
        for (String x : list) a.put(x);
        setS("fitlog-trend-blocks-2", a.toString());
    }
    static File photoFile(String id, String ext) {
        File dir = new File(ctx.getFilesDir(), "photos");
        if (!dir.exists()) dir.mkdirs();
        String safeId = id == null ? "" : id.trim();
        if (!safeId.matches("[A-Za-z0-9_-]{1,128}"))
            safeId = Integer.toHexString(safeId.hashCode());
        return new File(dir, safeId + "." + photoExt(ext));
    }

    static String photoExt(String ext) {
        String value = ext == null ? "" : ext.trim().toLowerCase(Locale.US);
        if ("jpeg".equals(value)) return "jpg";
        if ("jpg".equals(value) || "png".equals(value) || "webp".equals(value)
                || "heic".equals(value) || "heif".equals(value)) return value;
        return "jpg";
    }
    static String kgText(double v) {
        if (v >= 1000) {
            double t = v / 1000;
            return (t >= 10 ? String.format(Locale.US, "%.0f", t) : String.format(Locale.US, "%.1f", t).replace(".0", "")) + " t";
        }
        return String.format(Locale.US, "%d", Math.round(v)) + " kg";
    }

    /** 容量统一用吨：0.48 t / 3.2 t / 46 t。 */
    static String tText(double kg) {
        double t = kg / 1000;
        if (t <= 0) return "0 t";
        if (t >= 100) return String.format(Locale.US, "%.0f t", t);
        if (t >= 10) return String.format(Locale.US, "%.1f t", t);
        return String.format(Locale.US, "%.2f t", t);
    }


    /** 分析页默认回看天数。 */
    static int analysisDays() { return i("fitlog-analysis-days", 90); }
    static void setAnalysisDays(int v) { setI("fitlog-analysis-days", v <= 0 ? 90 : v); }
    /** 分析页动作进步指标：0 容量 / 1 推测 1RM / 2 最大重量。 */
    static int analysisMetric() { return Math.max(0, Math.min(2, i("fitlog-analysis-metric", 0))); }
    static void setAnalysisMetric(int v) { setI("fitlog-analysis-metric", Math.max(0, Math.min(2, v))); }
    /** 分析页部位筛选；旧版本的空值会在打开分析页时迁移到首个可用部位。 */
    static String analysisCat() { return s("fitlog-analysis-cat", ""); }
    static void setAnalysisCat(String v) { setS("fitlog-analysis-cat", v == null ? "" : v); }
    /** 分析页器械筛选：空串 = 全部。 */
    static String analysisEq() { return s("fitlog-analysis-eq", ""); }
    static void setAnalysisEq(String v) { setS("fitlog-analysis-eq", v == null ? "" : v); }
    static String nf(double v) { return String.format(Locale.US, "%d", Math.round(v)); }
    static String durText(int m) {
        if (m == 0) return "—";
        int h = m / 60, mm = m % 60;
        return h > 0 ? (mm > 0 ? h + " 小时 " + mm + " 分" : h + " 小时") : mm + " 分钟";
    }
    static String mmss(int n) { return String.format(Locale.US, "%02d:%02d", n / 60, n % 60); }
}
