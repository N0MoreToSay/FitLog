package com.fitlog.n0moretosay;

import android.app.Activity;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Activity-scoped records page; view references die with their owning activity. */
final class RecordsPage {
    private final Activity activity;
    private LinearLayout calendarBox;
    private LinearLayout dayListBox;
    private final Map<String, LinearLayout> calendarCells = new HashMap<>();
    private final Map<String, Integer> calendarValues = new HashMap<>();

    RecordsPage(Activity activity) {
        this.activity = activity;
    }

    View create() {
        LinearLayout box = Ui.col();
        calendarBox = Ui.card();
        calendarBox.setPadding(Ui.px(14), Ui.px(8), Ui.px(14), Ui.px(8));
        box.addView(calendarBox);
        dayListBox = Ui.col();
        dayListBox.setPadding(0, Ui.px(6), 0, 0);
        box.addView(dayListBox);
        refresh();
        return box;
    }

    void refresh() {
        paintCalendar();
        paintDayList();
    }

    void release() {
        calendarBox = null;
        dayListBox = null;
        calendarCells.clear();
        calendarValues.clear();
    }

    private void paintCalendar() {
        if (calendarBox == null) return;
        calendarBox.removeAllViews();
        calendarCells.clear();
        calendarValues.clear();

        LinearLayout header = Ui.row();
        TextView month = Ui.tv(App.calYear + " / " + String.format(Locale.US, "%02d", App.calMonth + 1),
                Theme.S_HEAD, Theme.TX, Theme.W_SEMI);
        month.setLayoutParams(Ui.lp(0, -2, 1));
        header.addView(month);
        IconView previous = IconView.make("back", 17, Theme.TX2);
        previous.setLayoutParams(Ui.lp(Ui.px(36), Ui.px(36)));
        previous.setContentDescription("上个月");
        previous.setBackground(Ui.ripple(Ui.bg(Color.TRANSPARENT, 17)));
        previous.setOnClickListener(v -> shiftMonth(-1));
        IconView next = IconView.make("forward", 17, Theme.TX2);
        next.setContentDescription("下个月");
        next.setBackground(Ui.ripple(Ui.bg(Color.TRANSPARENT, 17)));
        next.setOnClickListener(v -> shiftMonth(1));
        LinearLayout.LayoutParams nextParams = Ui.lp(Ui.px(36), Ui.px(36));
        nextParams.leftMargin = Ui.px(4);
        header.addView(previous);
        header.addView(next, nextParams);
        calendarBox.addView(header);

        LinearLayout weekdays = Ui.row();
        weekdays.setPadding(0, Ui.px(5), 0, Ui.px(2));
        for (String label : new String[]{"一", "二", "三", "四", "五", "六", "日"}) {
            weekdays.addView(Ui.center(label, 10.5f, Theme.TX3), Ui.lp(0, Ui.px(20), 1));
        }
        calendarBox.addView(weekdays);

        for (int i = 0; i < Store.sessions().length(); i++) {
            JSONObject session = Store.sessions().optJSONObject(i);
            if (session == null || Store.setsOf(session) <= 0) continue;
            String date = session.optString("date");
            int value = calendarValues.getOrDefault(date, 0) + Store.setsOf(session);
            calendarValues.put(date, value);
        }

        GridLayout grid = new GridLayout(Store.ctx);
        grid.setColumnCount(7);
        java.util.Calendar calendar = java.util.Calendar.getInstance();
        calendar.clear();
        calendar.set(App.calYear, App.calMonth, 1);
        int lead = (calendar.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7;
        int maximum = calendar.getActualMaximum(java.util.Calendar.DAY_OF_MONTH);
        int rows = 1 + (lead + maximum - 1) / 7;
        for (int i = 0; i < rows * 7; i++) {
            int number = i - lead + 1;
            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = 0;
            params.height = Ui.px(34);
            params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            params.setMargins(Ui.px(2), Ui.px(1), Ui.px(2), Ui.px(1));
            if (number < 1 || number > maximum) {
                grid.addView(new Space(Store.ctx), params);
                continue;
            }
            String date = String.format(Locale.US, "%04d-%02d-%02d", App.calYear, App.calMonth + 1, number);
            LinearLayout cell = Ui.col();
            cell.setGravity(Gravity.CENTER);
            cell.addView(Ui.center(String.valueOf(number), Theme.S_BODY, Theme.TX2, Theme.W_REG));
            View mark = new View(Store.ctx);
            LinearLayout.LayoutParams markParams = Ui.lp(Ui.px(5), Ui.px(5));
            markParams.topMargin = Ui.px(2);
            cell.addView(mark, markParams);
            styleCell(cell, date);
            cell.setOnClickListener(v -> selectDate(date));
            calendarCells.put(date, cell);
            grid.addView(cell, params);
        }
        calendarBox.addView(grid);
    }

    private void styleCell(LinearLayout cell, String date) {
        int value = calendarValues.getOrDefault(date, 0);
        boolean selected = date.equals(App.calSel);
        boolean today = date.equals(Store.today());
        if (selected) cell.setBackground(Ui.bg(Theme.ACC, 12));
        else if (today) cell.setBackground(Ui.bgLine(Color.TRANSPARENT, Theme.LINE2, 12));
        else cell.setBackgroundColor(Color.TRANSPARENT);
        TextView text = (TextView) cell.getChildAt(0);
        text.setTextColor(selected ? Theme.ON_ACC : value > 0 ? Theme.TX : Theme.TX2);
        text.setTypeface(Ui.tf(selected || today ? Theme.W_SEMI : Theme.W_REG));
        View mark = cell.getChildAt(1);
        mark.setVisibility(value > 0 ? View.VISIBLE : View.INVISIBLE);
        mark.setBackground(Ui.bg(selected ? Theme.ON_ACC : Theme.ACC, 3));
    }

    private void selectDate(String date) {
        if (date.equals(App.calSel)) return;
        App.calSel = date;
        for (Map.Entry<String, LinearLayout> entry : calendarCells.entrySet()) {
            styleCell(entry.getValue(), entry.getKey());
        }
        paintDayList();
        App.vibe(3);
    }

    private void shiftMonth(int delta) {
        App.calMonth += delta;
        if (App.calMonth < 0) { App.calMonth = 11; App.calYear--; }
        if (App.calMonth > 11) { App.calMonth = 0; App.calYear++; }
        App.calSel = String.format(Locale.US, "%04d-%02d-01", App.calYear, App.calMonth + 1);
        refresh();
    }

    private void paintDayList() {
        if (dayListBox == null) return;
        dayListBox.removeAllViews();
        List<JSONObject> sessions = new ArrayList<>();
        for (int i = 0; i < Store.sessions().length(); i++) {
            JSONObject session = Store.sessions().optJSONObject(i);
            if (session != null && App.calSel.equals(session.optString("date"))) sessions.add(session);
        }
        Collections.sort(sessions, (left, right) -> left.optString("start").compareTo(right.optString("start")));

        LinearLayout header = Ui.row();
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.px(2), Ui.px(7), Ui.px(2), Ui.px(9));
        header.addView(Ui.tv(Store.dateCN(App.calSel), 15, Theme.TX, true), Ui.lp(0, -2, 1));
        dayListBox.addView(header);

        if (sessions.isEmpty()) {
            LinearLayout empty = Ui.col();
            empty.setBackground(Ui.bgLine(Theme.CARD, Theme.LINE, 20));
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(Ui.px(18), Ui.px(26), Ui.px(18), Ui.px(26));
            empty.addView(Ui.center("这天还没有训练记录", 13.5f, Theme.TX2, true));
            LinearLayout.LayoutParams params = Ui.lp(-1, -2);
            params.bottomMargin = Ui.px(Theme.GAP);
            dayListBox.addView(empty, params);
        } else {
            for (JSONObject session : sessions) dayListBox.addView(Sheets.recordCard(activity, session));
        }
        TextView add = Ui.button("添加训练", "acc", v -> {
            App.vibe(3);
            Sheets.openNewSession(activity, App.calSel);
        });
        dayListBox.addView(add, Ui.lp(-1, Ui.px(50)));
    }
}
