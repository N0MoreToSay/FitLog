package com.fitlog.n0moretosay;

import java.nio.charset.StandardCharsets;
import java.util.List;

public final class ExerciseCatalogRegression {
    public static void main(String[] args) {
        csv();
        json();
        rejectsInvalidCatalogs();
        enforcesLimits();
        returnsReadOnlyEntries();
        System.out.println("ExerciseCatalog regression checks passed");
    }

    private static void csv() {
        List<ExerciseCatalog.Entry> entries = parse("\ufeff名称,部位,器械,负重模式\r\n"
                + "\"俯卧撑, 窄距\", 胸 ,无器械,bodyweight\r\n"
                + "\"划船 \"\"A\"\"\",背,哑铃,external\r\n");
        eq(2, entries.size());
        ExerciseCatalog.Entry first = entries.get(0);
        eq("俯卧撑, 窄距", first.name);
        eq("胸", first.part);
        eq("无器械", first.equipment);
        eq("bodyweight", first.mode);
        eq("划船 \"A\"", entries.get(1).name);
        eq("深蹲", parse("name;body_part\n深蹲;腿").get(0).name);
        eq("腿", parse("name\tbody_part\n深蹲\t腿").get(0).part);
        eq("腿", parse("\t \r\n\"name\";\"body_part\"\r\n深蹲;腿").get(0).part);
        eq("组合\r\n深蹲", parse("name\r\n\"组合\r\n深蹲\"").get(0).name);
        ExerciseCatalog.Entry minimal = parse("name\n深蹲").get(0);
        eq("其他", minimal.part);
        eq("", minimal.equipment);
        eq("", minimal.mode);
        eq("其他", parse("name,mode\n跑步,cardio").get(0).part);
    }

    private static void json() {
        List<ExerciseCatalog.Entry> entries = parse("\ufeff{\"exercises\":["
                + "{\"name\":\"Dumbbell Bench Press\",\"primaryMuscles\":[\"chest\",\"triceps\"],"
                + "\"equipment\":\"dumbbell\",\"images\":[\"example-image.png\"]},"
                + "{\"动作名称\":\"跑步\",\"部位\":\"有氧\",\"器械\":\"户外\",\"负重模式\":\" CARDIO \"}]}");
        eq(2, entries.size());
        eq("Dumbbell Bench Press", entries.get(0).name);
        eq("胸", entries.get(0).part);
        eq("哑铃", entries.get(0).equipment);
        eq("", entries.get(0).mode);
        eq("跑步", entries.get(1).name);
        eq("户外", entries.get(1).equipment);
        eq("cardio", entries.get(1).mode);
        ExerciseCatalog.Entry minimal = parse("[{\"exercise_name\":\"深蹲\",\"equipment\":null}]").get(0);
        eq("其他", minimal.part);
        eq("", minimal.equipment);
    }

    private static void rejectsInvalidCatalogs() {
        reject("动作目录为空", "\ufeff\r\n");
        reject("没有可导入", "name,body_part\n\n");
        reject("没有可导入", "[]");
        reject("缺少名称列", "body_part\n胸");
        reject("表头重复", "name,名称\n深蹲,深蹲");
        reject("第 2 条记录", "name,body_part\n深蹲");
        reject("引号未闭合", "name\n\"深蹲");
        reject("引号格式", "name\n\"深蹲\"额外");
        reject("缺少动作名称", "name,body_part\n,腿");
        reject("名称重复", "name\nBench Press\n bench press ");
        reject("无效的负重模式", "name,load_mode\n深蹲,unknown");
        reject("控制字符", "name\n深\u0000蹲");
        reject("exercises 数组", "{\"exercises\":{}}");
        reject("必须为 JSON 对象", "[{\"name\":\"深蹲\"},null]");
        reject("必须为文本", "[{\"name\":true}]");
        reject("名称重复", "[{\"name\":\"Straße\"},{\"name\":\"STRASSE\"}]");
        reject("名称重复", "name\nStraße\nSTRAẞE");
        reject("JSON 格式不正确", "[{name:\"深蹲\"}]");
        reject("JSON 格式不正确", "[{\"name\":\"深蹲\"},]");
        reject("JSON 格式不正确", "[{\"name\":\"深蹲\"}] {}");
        reject("JSON 格式不正确", "[{\"name\":\"深蹲\",\"na\\u006de\":\"卧推\"}]");
        reject("JSON 格式不正确", "[{\"name\":\"深蹲\",\"extra\":" + repeat("[", 64)
                + "0" + repeat("]", 64) + "}]");
        reject("UTF-8", new byte[] {(byte) 0xc3, (byte) 0x28});
    }

    private static void enforcesLimits() {
        eq(2 * 1024 * 1024, ExerciseCatalog.MAX_BYTES);
        reject("2 MiB", new byte[ExerciseCatalog.MAX_BYTES + 1]);
        StringBuilder csv = new StringBuilder("name\n");
        for (int i = 0; i < 2000; i++) csv.append("Exercise ").append(i).append('\n');
        eq(2000, parse(csv.toString()).size());
        reject("2000", csv.append("Too many").toString());
    }

    private static void returnsReadOnlyEntries() {
        try {
            parse("name\n深蹲").clear();
            throw new AssertionError("Expected catalog to be read-only");
        } catch (UnsupportedOperationException expected) {
            // Entries are also immutable.
        }
    }

    private static String repeat(String value, int count) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < count; i++) result.append(value);
        return result.toString();
    }

    private static void reject(String message, String input) {
        reject(message, input.getBytes(StandardCharsets.UTF_8));
    }

    private static void reject(String message, byte[] input) {
        try {
            ExerciseCatalog.parse(input);
            throw new AssertionError("Expected rejection: " + message);
        } catch (IllegalArgumentException expected) {
            if (!expected.getMessage().contains(message)) {
                throw new AssertionError("Expected message containing " + message, expected);
            }
        }
    }

    private static List<ExerciseCatalog.Entry> parse(String input) {
        return ExerciseCatalog.parse(input.getBytes(StandardCharsets.UTF_8));
    }

    private static void eq(Object expected, Object actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("Expected <" + expected + ">, got <" + actual + ">");
        }
    }
}
