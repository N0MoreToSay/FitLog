package com.fitlog.n0moretosay;

import org.json.JSONArray;
import org.json.JSONObject;

public final class TrainingProgressRegression {
    public static void main(String[] args) throws Exception {
        checkStateDeterminesTargets();
        dropUnitCanBeToggledFromAnySegment();
        supersetToggleStaysInItsRound();
    }

    private static void checkStateDeterminesTargets() throws Exception {
        JSONArray workout = new JSONArray("[{'name':'Squat','sets':[{'done':true},{'completed':true},{}]},"
                + "{'name':'Press','sets':[{}]}]");
        JSONObject squat = workout.getJSONObject(0);
        JSONObject first = squat.getJSONArray("sets").getJSONObject(1);
        JSONObject second = squat.getJSONArray("sets").getJSONObject(2);
        JSONObject later = workout.getJSONObject(1).getJSONArray("sets").getJSONObject(0);
        later.put("weight", 85).put("reps", 5);
        expectTargets(workout, first, second);
        TrainingProgress.setUnitDone(workout, new TrainingProgress.Target(1, 0, workout.getJSONObject(1), later), true);
        expectTargets(workout, first, second);
        TrainingProgress.setUnitDone(workout, TrainingProgress.firstUnchecked(workout), true);
        expectTargets(workout, second, null);
        TrainingProgress.setUnitDone(workout, new TrainingProgress.Target(0, 1, squat, first), false);
        expectTargets(workout, first, second);
        expectTargets(new JSONArray(), null, null);
    }

    private static void dropUnitCanBeToggledFromAnySegment() throws Exception {
        JSONArray workout = new JSONArray("[{'sets':[{'group_type':'drop_set','group_id':'D'},"
                + "{'group_type':'drop_set','group_id':'D'},{'group_type':'drop_set','group_id':'D'},{}]},"
                + "{'sets':[{'group_type':'drop_set','group_id':'D'}]}]");
        JSONObject exercise = workout.getJSONObject(0);
        JSONArray sets = exercise.getJSONArray("sets");
        JSONObject otherExercise = workout.getJSONObject(1).getJSONArray("sets").getJSONObject(0);
        expectTargets(workout, sets.getJSONObject(0), sets.getJSONObject(3));
        TrainingProgress.setUnitDone(workout, new TrainingProgress.Target(0, 2, exercise, sets.getJSONObject(2)), true);
        for (int i = 0; i < 3; i++) expectMarked(sets.getJSONObject(i), true);
        expectMarked(otherExercise, false);
        expectTargets(workout, sets.getJSONObject(3), otherExercise);
        TrainingProgress.setUnitDone(workout, new TrainingProgress.Target(0, 1, exercise, sets.getJSONObject(1)), false);
        for (int i = 0; i < 3; i++) expectMarked(sets.getJSONObject(i), false);
        expectTargets(workout, sets.getJSONObject(0), sets.getJSONObject(3));
    }

    private static void supersetToggleStaysInItsRound() throws Exception {
        JSONArray workout = new JSONArray("[{'sets':[{'group_type':'superset','group_id':'A','group_round':1},"
                + "{'group_type':'superset','group_id':'A','group_round':2}]},"
                + "{'sets':[{'group_type':'superset','group_id':'A'},"
                + "{'group_type':'superset','group_id':'A','group_round':2},"
                + "{'group_type':'superset','group_id':'B','group_round':1}]}]");
        JSONObject left = workout.getJSONObject(0), right = workout.getJSONObject(1);
        JSONArray firstLeg = left.getJSONArray("sets"), secondLeg = right.getJSONArray("sets");
        JSONObject a1 = firstLeg.getJSONObject(0), a2 = firstLeg.getJSONObject(1);
        JSONObject b1 = secondLeg.getJSONObject(0), b2 = secondLeg.getJSONObject(1);
        JSONObject otherGroup = secondLeg.getJSONObject(2);
        expectTargets(workout, a1, a2);
        TrainingProgress.setUnitDone(workout, new TrainingProgress.Target(1, 0, right, b1), true);
        expectMarked(a1, true);
        expectMarked(b1, true);
        expectMarked(a2, false);
        expectMarked(b2, false);
        expectMarked(otherGroup, false);
        expectTargets(workout, a2, otherGroup);
        TrainingProgress.setUnitDone(workout, new TrainingProgress.Target(0, 0, left, a1), false);
        expectMarked(a1, false);
        expectMarked(b1, false);
        expectTargets(workout, a1, a2);
    }

    private static void expectTargets(JSONArray exercises, JSONObject current, JSONObject next) {
        TrainingProgress.Target target = TrainingProgress.firstUnchecked(exercises);
        require((target == null ? null : target.set) == current, "wrong current set");
        TrainingProgress.Target following = TrainingProgress.nextUnchecked(exercises, target);
        require((following == null ? null : following.set) == next, "wrong next set");
    }

    private static void expectMarked(JSONObject set, boolean checked) {
        require(set.optBoolean("done") == checked, "wrong checked state: " + set);
        require(set.optBoolean("completed") == checked, "wrong completion state: " + set);
        require(set.has("completed_at_ms") == checked, "wrong completion timestamp: " + set);
    }

    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
