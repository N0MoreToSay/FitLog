# Exercise catalog import formats

`ExerciseCatalog.parse(byte[])` accepts UTF-8 text with an optional leading BOM. It returns a read-only list of immutable entries in source order, or throws `IllegalArgumentException` with a Chinese error message. A catalog must have 1–2,000 entries and be at most 2 MiB. A malformed entry rejects the whole catalog. Names must be nonempty after trimming and unique under locale-independent case normalization. The parser does not perform I/O or change the current catalog.

## Delimited text

Use a header row and comma, semicolon, or tab delimiters. The delimiter is detected from the header. Header names are case-insensitive; column order does not matter. A quoted field may contain delimiters or line breaks; write `""` for a quote inside it. LF, CRLF and CR are accepted. Blank lines are skipped and each nonblank row must match the header's column count. Unrecognized columns are ignored.

```csv
name,body_part,equipment,load_mode
哑铃卧推,胸,哑铃,external
俯卧撑,胸,无器械,bodyweight
```

## JSON

Use a JSON array of exercise objects or a JSON object containing an `exercises` array. Keys are case-sensitive. Only `name` (or an alias) is required; optional fields can be omitted or `null`. Recognized values must be strings, except for `primaryMuscles`. Duplicate JSON keys and trailing content are rejected.

```json
{"exercises":[{"name":"哑铃卧推","body_part":"胸","equipment":"哑铃","load_mode":"external"}]}
```

Free Exercise DB arrays are supported: if no nonblank body part is supplied, the importer reads `primaryMuscles[0]`, if present. Common English muscle and equipment labels are mapped to FitLog labels (for example, `chest` → `胸` and `dumbbell` → `哑铃`); unrecognized labels are preserved. Other metadata, including images and URLs, is ignored and never fetched. Native wger exports are not supported; convert them to the flat JSON rows or delimited text described here.

## Field aliases (delimited text and JSON)

| Field | Accepted headers / keys |
| --- | --- |
| Name | `name`, `exercise_name`, `名称`, `动作`, `动作名称` |
| Body part | `body_part`, `bodypart`, `part`, `部位`, `训练部位` |
| Equipment | `equipment`, `器械`, `设备` |
| Load mode | `load_mode`, `loadmode`, `mode`, `负重模式`, `重量模式` |

Values are trimmed. A missing body part defaults to `其他`. Missing equipment and mode remain empty. Explicit modes are `external`, `bodyweight`, `assisted`, and `cardio` (case-insensitive). Use `有氧` as the body part for cardio exercises.

## JVM regression tests

From the repository root, set `FITLOG_ANDROID_JSON_JAR` to the local Android-compatible JSON jar described in the README and run:

```sh
python3 -m unittest discover -s tests -v
```
