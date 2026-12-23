package com.fitlog.n0moretosay;

import org.json.JSONArray;
import org.json.JSONObject;

/** Resolves workout targets in display order without an edit or completion cursor. */
final class TrainingProgress {
    private TrainingProgress() {}

    static final class Target {
        final int exerciseIndex;
        final int setIndex;
        final JSONObject exercise;
        final JSONObject set;
        final String name;

        Target(int exerciseIndex, int setIndex, JSONObject exercise, JSONObject set) {
            this.exerciseIndex = exerciseIndex;
            this.setIndex = setIndex;
            this.exercise = exercise;
            this.set = set;
            this.name = exercise.optString("name");
        }
    }

    static Target firstUnchecked(JSONArray exercises) {
        return findUnchecked(exercises, null);
    }

    static Target nextUnchecked(JSONArray exercises, Target current) {
        return current == null ? null : findUnchecked(exercises, current);
    }

    private static Target findUnchecked(JSONArray exercises, Target after) {
        for (int i = after == null ? 0 : after.exerciseIndex;
                exercises != null && i < exercises.length(); i++) {
            JSONObject exercise = exercises.optJSONObject(i);
            JSONArray sets = exercise == null ? null : exercise.optJSONArray("sets");
            int startSet = after != null && i == after.exerciseIndex ? after.setIndex + 1 : 0;
            for (int j = startSet; sets != null && j < sets.length(); j++) {
                JSONObject set = sets.optJSONObject(j);
                if (set != null && !set.optBoolean("done") && !sameUnit(after, i, j, set)) {
                    return new Target(i, j, exercise, set);
                }
            }
        }
        return null;
    }

    static boolean sameUnit(Target target, int exerciseIndex, int setIndex, JSONObject set) {
        if (target == null || set == null) return false;
        if (target.exerciseIndex == exerciseIndex && target.setIndex == setIndex) return true;
        String type = target.set.optString("group_type");
        String id = target.set.optString("group_id", "").trim();
        if (id.isEmpty() || !type.equals(set.optString("group_type"))
                || !id.equals(set.optString("group_id", "").trim())) return false;
        if ("drop_set".equals(type)) return target.exerciseIndex == exerciseIndex;
        return "superset".equals(type)
                && Math.max(1, target.set.optInt("group_round", 1))
                    == Math.max(1, set.optInt("group_round", 1));
    }

    static void setUnitDone(JSONArray exercises, Target target, boolean done) {
        long timestamp = System.currentTimeMillis();
        for (int i = 0; i < exercises.length(); i++) {
            JSONObject exercise = exercises.optJSONObject(i);
            JSONArray sets = exercise == null ? null : exercise.optJSONArray("sets");
            for (int j = 0; sets != null && j < sets.length(); j++) {
                JSONObject set = sets.optJSONObject(j);
                if (!sameUnit(target, i, j, set)) continue;
                Store.prepareSet(set, j);
                try {
                    set.put("done", done);
                    set.put("completed", done);
                    if (!done) set.remove("completed_at_ms");
                    else if (set.optLong("completed_at_ms", 0) <= 0) set.put("completed_at_ms", timestamp);
                } catch (org.json.JSONException ignored) {}
            }
        }
    }
}
