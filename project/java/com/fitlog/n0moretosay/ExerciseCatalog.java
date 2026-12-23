package com.fitlog.n0moretosay;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

/** Parses a replacement catalog without performing I/O or changing app state. */
final class ExerciseCatalog {
    static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final int MAX_ROWS = 2000;
    private static final String[][] HEADERS = {
        {"name", "exercise_name", "名称", "动作", "动作名称"},
        {"body_part", "bodypart", "part", "部位", "训练部位"},
        {"equipment", "器械", "设备"},
        {"load_mode", "loadmode", "mode", "负重模式", "重量模式"}
    };

    static final class Entry {
        final String name, part, equipment, mode;

        private Entry(String name, String part, String equipment, String mode) {
            this.name = name;
            this.part = part;
            this.equipment = equipment;
            this.mode = mode;
        }
    }

    private ExerciseCatalog() {}

    static List<Entry> parse(byte[] data) throws IllegalArgumentException {
        if (data == null || data.length == 0) throw new IllegalArgumentException("动作目录为空");
        if (data.length > MAX_BYTES) throw new IllegalArgumentException("动作目录大小不能超过 2 MiB");
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(data)).toString();
        } catch (CharacterCodingException e) {
            throw new IllegalArgumentException("动作目录必须使用 UTF-8 编码", e);
        }
        if (text.startsWith("\ufeff")) text = text.substring(1);
        if (text.trim().isEmpty()) throw new IllegalArgumentException("动作目录为空");
        Catalog catalog = new Catalog();
        String trimmed = text.trim();
        if (trimmed.startsWith("[") || trimmed.startsWith("{")) parseJson(text, catalog);
        else parseCsv(text, catalog);
        if (catalog.entries.isEmpty()) throw new IllegalArgumentException("动作目录没有可导入的动作");
        return Collections.unmodifiableList(catalog.entries);
    }

    private static void parseJson(String text, Catalog catalog) {
        try {
            new JsonSyntax(text).check();
            Object root = new JSONTokener(text).nextValue();
            Object rows = root instanceof JSONObject ? ((JSONObject) root).opt("exercises") : root;
            if (!(rows instanceof JSONArray)) throw new IllegalArgumentException("JSON 必须为动作数组或包含 exercises 数组");
            JSONArray items = (JSONArray) rows;
            for (int i = 0; i < items.length(); i++) {
                int row = i + 1;
                JSONObject item = items.optJSONObject(i);
                if (item == null) throw error(row, "动作必须为 JSON 对象");
                String part = jsonField(item, 1, row);
                if (part.trim().isEmpty()) {
                    Object muscles = item.opt("primaryMuscles");
                    if (muscles != null && muscles != JSONObject.NULL) {
                        if (!(muscles instanceof JSONArray)) throw error(row, "primaryMuscles 必须为数组");
                        Object first = ((JSONArray) muscles).opt(0);
                        if (first != null) {
                            if (!(first instanceof String)) throw error(row, "primaryMuscles 首项必须为文本");
                            part = (String) first;
                        }
                    }
                }
                catalog.add(jsonField(item, 0, row), part, jsonField(item, 2, row), jsonField(item, 3, row), row);
            }
        } catch (JSONException e) {
            throw new IllegalArgumentException("动作目录 JSON 格式不正确", e);
        }
    }

    // Android's JSONTokener also accepts comments, trailing commas and unquoted keys.
    // Check the grammar and depth before handing the input to that parser.
    private static final class JsonSyntax {
        final String text;
        int pos;

        JsonSyntax(String text) {
            this.text = text;
        }

        void check() throws JSONException {
            value(0);
            space();
            if (pos != text.length()) throw invalid();
        }

        private void value(int depth) throws JSONException {
            if (depth > 32) throw invalid();
            space();
            if (take('{')) {
                space();
                if (take('}')) return;
                Set<String> keys = new HashSet<>();
                do {
                    space();
                    int start = pos;
                    string();
                    String key = (String) new JSONTokener(text.substring(start, pos)).nextValue();
                    if (!keys.add(key)) throw invalid();
                    space();
                    if (!take(':')) throw invalid();
                    value(depth + 1);
                    space();
                } while (take(','));
                if (!take('}')) throw invalid();
            } else if (take('[')) {
                space();
                if (take(']')) return;
                do {
                    value(depth + 1);
                    space();
                } while (take(','));
                if (!take(']')) throw invalid();
            } else if (pos < text.length() && text.charAt(pos) == '"') {
                string();
            } else if (text.startsWith("true", pos)) pos += 4;
            else if (text.startsWith("false", pos)) pos += 5;
            else if (text.startsWith("null", pos)) pos += 4;
            else {
                take('-');
                if (!take('0')) digits();
                if (take('.')) digits();
                if (take('e') || take('E')) {
                    if (!take('+')) take('-');
                    digits();
                }
            }
        }

        private void digits() throws JSONException {
            int start = pos;
            while (pos < text.length() && text.charAt(pos) >= '0' && text.charAt(pos) <= '9') pos++;
            if (start == pos) throw invalid();
        }

        private void string() throws JSONException {
            if (!take('"')) throw invalid();
            while (pos < text.length()) {
                char c = text.charAt(pos++);
                if (c == '"') return;
                if (c < ' ') throw invalid();
                if (c != '\\') continue;
                if (pos == text.length()) throw invalid();
                char escape = text.charAt(pos++);
                if (escape == 'u') {
                    for (int i = 0; i < 4; i++) {
                        if (pos == text.length() || "0123456789abcdefABCDEF".indexOf(text.charAt(pos++)) < 0) {
                            throw invalid();
                        }
                    }
                } else if ("\"\\/bfnrt".indexOf(escape) < 0) throw invalid();
            }
            throw invalid();
        }

        private void space() {
            while (pos < text.length() && " \t\r\n".indexOf(text.charAt(pos)) >= 0) pos++;
        }

        private boolean take(char expected) {
            if (pos == text.length() || text.charAt(pos) != expected) return false;
            pos++;
            return true;
        }

        private JSONException invalid() {
            return new JSONException("无效或嵌套过深的 JSON，字符位置 " + (pos + 1));
        }
    }

    private static String jsonField(JSONObject item, int column, int row) {
        String value = "";
        boolean found = false;
        for (String key : HEADERS[column]) {
            Object raw = item.opt(key);
            if (raw == null || raw == JSONObject.NULL) continue;
            if (!(raw instanceof String)) throw error(row, key + " 必须为文本");
            if (found) throw error(row, "字段重复：" + key);
            found = true;
            value = (String) raw;
        }
        return value;
    }

    private static void parseCsv(String text, Catalog catalog) {
        int start = firstHeaderLine(text);
        Csv csv = new Csv(text, delimiter(text, start));
        for (int i = 0; i < start; i++) {
            char c = text.charAt(i);
            if (c == '\n' || (c == '\r' && (i + 1 == start || text.charAt(i + 1) != '\n'))) csv.record++;
        }
        csv.pos = start;
        int[] columns = {-1, -1, -1, -1};
        List<String> header = csv.nextNonBlank();
        if (header == null) throw new IllegalArgumentException("动作目录缺少表头");
        for (int i = 0; i < header.size(); i++) {
            String key = header.get(i).trim().toLowerCase(Locale.ROOT);
            for (int j = 0; j < HEADERS.length; j++) {
                for (String alias : HEADERS[j]) {
                    if (alias.equals(key)) {
                        if (columns[j] >= 0) throw new IllegalArgumentException("动作目录表头重复：" + key);
                        columns[j] = i;
                        break;
                    }
                }
            }
        }
        if (columns[0] < 0) throw new IllegalArgumentException("动作目录缺少名称列 (name)");
        List<String> row;
        while ((row = csv.nextNonBlank()) != null) {
            if (row.size() != header.size()) throw error(csv.record, "列数与表头不一致");
            catalog.add(cell(row, columns[0]), cell(row, columns[1]),
                    cell(row, columns[2]), cell(row, columns[3]), csv.record);
        }
    }

    private static String cell(List<String> row, int column) {
        return column < 0 ? "" : row.get(column);
    }

    private static int firstHeaderLine(String text) {
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n' || c == '\r') start = i + 1;
            else if (c != ' ' && c != '\t') break;
        }
        return start;
    }

    private static char delimiter(String text, int start) {
        int commas = 0, semicolons = 0, tabs = 0;
        boolean quoted = false;
        for (int i = start; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"') quoted = !quoted;
            else if (!quoted) {
                if (c == ',') commas++;
                else if (c == ';') semicolons++;
                else if (c == '\t') tabs++;
                else if (c == '\n' || c == '\r') break;
            }
        }
        if (tabs > commas && tabs > semicolons) return '\t';
        return semicolons > commas ? ';' : ',';
    }

    private static final class Csv {
        final String text;
        final char delimiter;
        int pos, record;

        Csv(String text, char delimiter) {
            this.text = text;
            this.delimiter = delimiter;
        }

        List<String> nextNonBlank() {
            while (pos < text.length()) {
                int start = pos;
                List<String> row = next();
                // Skip only physical whitespace-only lines, not a quoted empty name or empty cells.
                if (row.size() != 1 || !text.substring(start, pos).trim().isEmpty()) return row;
            }
            return null;
        }

        private List<String> next() {
            record++;
            List<String> row = new ArrayList<>();
            StringBuilder field = new StringBuilder();
            boolean quoted = false, closed = false;
            while (pos < text.length()) {
                char c = text.charAt(pos++);
                if (quoted) {
                    if (c != '"') field.append(c);
                    else if (pos < text.length() && text.charAt(pos) == '"') {
                        pos++;
                        field.append('"');
                    } else {
                        quoted = false;
                        closed = true;
                    }
                } else if (c == delimiter || c == '\n' || c == '\r') {
                    row.add(field.toString());
                    if (c != delimiter) {
                        if (c == '\r' && pos < text.length() && text.charAt(pos) == '\n') pos++;
                        return row;
                    }
                    field.setLength(0);
                    closed = false;
                } else if (c == '"' && field.length() == 0 && !closed) {
                    quoted = true;
                } else if (c == '"' || closed) {
                    throw error(record, "引号格式不正确");
                } else {
                    field.append(c);
                }
            }
            if (quoted) throw error(record, "引号未闭合");
            row.add(field.toString());
            return row;
        }
    }

    private static final class Catalog {
        final List<Entry> entries = new ArrayList<>();
        final Set<String> names = new HashSet<>();

        void add(String name, String part, String equipment, String mode, int row) {
            if (entries.size() >= MAX_ROWS) throw error(row, "动作数量不能超过 " + MAX_ROWS);
            name = field(name, row, "名称");
            part = field(part, row, "部位");
            equipment = field(equipment, row, "器械");
            mode = field(mode, row, "负重模式").toLowerCase(Locale.ROOT);
            if (name.isEmpty()) throw error(row, "缺少动作名称");
            if (!mode.isEmpty() && !"external".equals(mode) && !"bodyweight".equals(mode)
                    && !"assisted".equals(mode) && !"cardio".equals(mode)) {
                throw error(row, "无效的负重模式：" + mode);
            }
            // Normalize capital ẞ to ß before allowing uppercase expansions such as ß → SS.
            if (!names.add(name.toLowerCase(Locale.ROOT).toUpperCase(Locale.ROOT))) {
                throw error(row, "动作名称重复：" + name);
            }
            if (part.isEmpty()) part = "其他";
            entries.add(new Entry(name, normalizePart(part), normalizeEquipment(equipment), mode));
        }
    }

    private static String normalizePart(String part) {
        switch (part.toLowerCase(Locale.ROOT)) {
            case "chest": return "胸";
            case "shoulder": case "shoulders": case "traps": return "肩";
            case "back": case "lats": case "middle back": case "lower back": return "背";
            case "legs": case "quadriceps": case "hamstrings": case "glutes": case "calves":
            case "adductors": case "abductors": return "腿";
            case "arms": case "biceps": case "triceps": case "forearms": return "手臂";
            case "abdominals": case "abs": case "core": return "腹";
            case "cardio": return "有氧";
            case "neck": case "other": return "其他";
            default: return part;
        }
    }

    private static String normalizeEquipment(String equipment) {
        switch (equipment.toLowerCase(Locale.ROOT)) {
            case "barbell": case "e-z curl bar": return "杠铃";
            case "dumbbell": return "哑铃";
            case "machine": return "固定器械";
            case "smith machine": return "史密斯机";
            case "cable": return "绳索";
            case "kettlebells": case "kettlebell": return "壶铃";
            case "bands": return "弹力带";
            case "body only": case "bodyweight": return "无器械";
            case "exercise ball": case "medicine ball": case "foam roll": case "other": return "其他器械";
            default: return equipment;
        }
    }

    private static String field(String value, int row, String label) {
        String trimmed = value.trim();
        for (int i = 0; i < value.length(); i++) {
            if (Character.isISOControl(value.charAt(i)) && value.charAt(i) != '\t'
                    && value.charAt(i) != '\r' && value.charAt(i) != '\n') {
                throw error(row, label + "包含控制字符");
            }
        }
        return trimmed;
    }

    private static IllegalArgumentException error(int row, String message) {
        return new IllegalArgumentException("动作目录第 " + row + " 条记录：" + message);
    }
}
