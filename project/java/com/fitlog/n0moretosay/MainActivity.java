package com.fitlog.n0moretosay;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;

import org.json.JSONArray;

/** 原生 FitLog 主界面：5 页 + 底部导航 + 休息胶囊 + 底部弹层。 */
public class MainActivity extends Activity {
    private FrameLayout rootView;
    private FrameLayout pages;
    private View contentLayer;
    private LinearLayout nav;
    private FrameLayout bottomBar;
    private View dockGlassBorder;
    private Runnable clockTick;
    private Runnable restFillTick;
    private FrameLayout trainDock;
    private LinearLayout trainRow, dockRestRow;
    private LinearLayout restPresets;
    private RestFillView dockRestFill;
    private TextView dockTime, dockPending, dockCount;
    private boolean dockShown, navShown = true;
    private boolean keyboardVisible;
    private Runnable keyboardHideCheck;
    private boolean lastTraining;
    private boolean subPageOpen;
    private RecordsPage recordsPage;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        App.act = this;
        App.installCrashLog();
        App.init(this);
        RestService.ensureChannel(this);
        recordsPage = new RecordsPage(this);
        Theme.applySystemBars(this);
        setContentView(buildRoot());
        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 11);
        }
        /* Android 14（targetSdk 34）起：注册非系统广播必须显式声明导出标志，
           否则直接抛 SecurityException —— 这是"点开就闪退"的元凶。 */
        IntentFilter restFilter = new IntentFilter(RestService.ACTION_DONE);
        restFilter.addAction(RestService.ACTION_UPDATED);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(restDone, restFilter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(restDone, restFilter);
            }
        } catch (Throwable ignored) {}
        checkRestDone();
        lastTraining = Store.l("fitlog-start-at", 0) > 0;
        int pendingTab = Store.i("fitlog-recreate-tab", -1);
        int initialTab = pendingTab >= 0
                ? pendingTab
                : savedInstanceState == null
                ? App.tab
                : savedInstanceState.getInt("fitlog-active-tab", App.tab);
        if (pendingTab >= 0) Store.setI("fitlog-recreate-tab", -1);
        go(Math.max(0, Math.min(4, initialTab)));
        RestService.syncWorkout(this);
        startClock();
    }

    @Override protected void onDestroy() {
        try { unregisterReceiver(restDone); } catch (Throwable ignored) {}
        if (clockTick != null) App.H.removeCallbacks(clockTick);
        if (restFillTick != null) App.H.removeCallbacks(restFillTick);
        if (keyboardHideCheck != null) App.H.removeCallbacks(keyboardHideCheck);
        if (recordsPage != null) recordsPage.release();
        Pages.releaseViews();
        if (App.act == this) App.act = null;
        super.onDestroy();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        App.act = this;
        checkRestDone();
        Pages.refreshExerciseList(this);
        updateTrainDock(false);
        updateRestPill();
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        outState.putInt("fitlog-active-tab", App.tab);
        super.onSaveInstanceState(outState);
    }

    @Override protected void onStop() {
        Store.flushSave();

        super.onStop();
    }

    @Override public void onBackPressed() {
        if (App.sheetLayer != null && App.sheetLayer.getVisibility() == View.VISIBLE) {
            App.closeSheet();
            return;
        }
        if (subPageOpen) {
            closeSubPage();
            return;
        }
        super.onBackPressed();
    }

    private View buildRoot() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Theme.BG);
        rootView = root;
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                setKeyboardVisible(insets.isVisible(android.view.WindowInsets.Type.ime()));
                return insets;
            });
        }
        final android.graphics.Rect visibleFrame = new android.graphics.Rect();
        root.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            root.getWindowVisibleDisplayFrame(visibleFrame);
            int screen = getResources().getDisplayMetrics().heightPixels;
            boolean shown = screen - visibleFrame.bottom > screen * .18f;
            setKeyboardVisible(shown);
        });
        LinearLayout col = Ui.col();
        col.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
        root.addView(col);
        contentLayer = col;

        pages = new FrameLayout(this);
        pages.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1));
        col.addView(pages);

        nav = buildNav();
        /* 底栏与训练条共用同一块区域：训练时导航退场、训练条顶上来。 */
        bottomBar = new FrameLayout(this);
        FrameLayout.LayoutParams bbp = new FrameLayout.LayoutParams(-1, Ui.px(68));
        bbp.gravity = Gravity.BOTTOM;
        bbp.leftMargin = Ui.px(14);
        bbp.rightMargin = Ui.px(14);
        bbp.bottomMargin = Ui.px(14);
        bottomBar.setLayoutParams(bbp);
        bottomBar.setElevation(Ui.px(10));
        bottomBar.setClipToOutline(true);
        bottomBar.addView(nav, new FrameLayout.LayoutParams(-1, -1));
        trainDock = buildDock();
        trainDock.setVisibility(View.INVISIBLE);
        bottomBar.addView(trainDock, new FrameLayout.LayoutParams(-1, -1));
        dockGlassBorder = new View(this);
        dockGlassBorder.setClickable(false);
        bottomBar.addView(dockGlassBorder, new FrameLayout.LayoutParams(-1, -1));
        applyBottomBarGlass();
        root.addView(bottomBar);

        App.sheetLayer = new FrameLayout(this);
        App.sheetLayer.setBackgroundColor(Theme.SCRIM);
        App.sheetLayer.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
        App.sheetLayer.setVisibility(View.GONE);
        App.sheetPanel = buildSheet();
        App.sheetLayer.addView(App.sheetPanel);
        App.sheetLayer.setOnClickListener(v -> App.closeSheet());
        root.addView(App.sheetLayer);
        updateRestPill();
        return root;
    }

    private View buildSheet() {
        LinearLayout sheet = Ui.col();
        sheet.setClipChildren(true);
        sheet.setClipToPadding(true);
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(-1, -2);
        sp.gravity = Gravity.BOTTOM;
        sheet.setLayoutParams(sp);
        sheet.setBackground(Ui.bg(Theme.CARD, 20));
        sheet.setClipToOutline(true);
        sheet.setElevation(0);
        int h = Math.min(getResources().getDisplayMetrics().heightPixels * 84 / 100, Ui.px(760));
        sp.height = h;
        sheet.setLayoutParams(sp);
        sheet.setClickable(true);
        sheet.setOnClickListener(v -> {});
        LinearLayout hd = Ui.row();
        hd.setPadding(Ui.px(16), Ui.px(14), Ui.px(12), Ui.px(8));
        hd.setBackgroundColor(Color.TRANSPARENT);
        hd.setElevation(0);
        App.sheetTitle = Ui.tv("", Theme.S_HEAD, Theme.TX, Theme.W_SEMI);
        App.sheetTitle.setLetterSpacing(-0.01f);
        App.sheetTitle.setLayoutParams(Ui.lp(0, -2, 1));
        hd.addView(App.sheetTitle);
        IconView close = Ui.iconButton("close", Theme.TX2, Theme.CARD2, 36, "关闭",
                v -> App.closeSheet());
        hd.addView(close);
        App.sheetHead = hd;
        sheet.addView(hd);
        ScrollView sv = Ui.pageScroll();
        sv.setClipToPadding(true);
        sv.setClipChildren(true);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        App.sheetBody = Ui.col();
        App.sheetBody.setClipToPadding(true);
        App.sheetBody.setClipChildren(true);
        App.sheetBody.setPadding(Ui.px(16), Ui.px(8), Ui.px(16), Ui.px(20));
        sv.addView(App.sheetBody, new ScrollView.LayoutParams(-1, -2));
        sv.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1));
        sheet.addView(sv);
        App.sheetFooter = Ui.col();
        App.sheetFooter.setPadding(Ui.px(16), Ui.px(10), Ui.px(16), Ui.px(14));
        App.sheetFooter.setBackground(Ui.bg(Theme.CARD, 0));
        App.sheetFooter.setVisibility(View.GONE);
        sheet.addView(App.sheetFooter, new LinearLayout.LayoutParams(-1, -2));
        return sheet;
    }

    private LinearLayout buildNav() {
        LinearLayout n = new LinearLayout(this);
        n.setOrientation(LinearLayout.HORIZONTAL);
        n.setGravity(Gravity.CENTER_VERTICAL);
        n.setPadding(Ui.px(7), Ui.px(4), Ui.px(7), Ui.px(4));
        n.setBackgroundColor(Color.TRANSPARENT);
        n.setElevation(0);
        n.setLayoutParams(new LinearLayout.LayoutParams(-1, Ui.px(72)));
        String[] names = {"训练", "记录", "分析", "体型", "设置"};
        String[] icons = {"train", "log", "trend", "body", "settings"};
        for (int i = 0; i < 5; i++) {
            final int k = i;
            LinearLayout b = Ui.col();
            b.setGravity(Gravity.CENTER);
            b.setLayoutParams(Ui.lp(0, Ui.px(58), 1));
            FrameLayout iconShell = new FrameLayout(this);
            iconShell.setTag("navShell");
            LinearLayout.LayoutParams shellLp = Ui.lp(Ui.px(38), Ui.px(28)); shellLp.gravity = Gravity.CENTER_HORIZONTAL;
            iconShell.setLayoutParams(shellLp);
            IconView icon = IconView.make(icons[i], 22, Theme.TX3);
            icon.setTag("navIcon");
            iconShell.addView(icon, new FrameLayout.LayoutParams(Ui.px(22), Ui.px(22), Gravity.CENTER));
            b.addView(iconShell);
            TextView t = Ui.center(names[i], Theme.S_NOTE, Theme.TX3, false);
            t.setPadding(0, 0, 0, 0);
            t.setLetterSpacing(0);
            b.addView(t);
            View indicator = new View(this);
            indicator.setTag("navIndicator");
            LinearLayout.LayoutParams indicatorLp = Ui.lp(Ui.px(22), Ui.px(3));
            indicatorLp.topMargin = Ui.px(2);
            indicatorLp.gravity = Gravity.CENTER_HORIZONTAL;
            b.addView(indicator, indicatorLp);
            b.setTag("tab" + i);
            b.setOnClickListener(v -> go(k));
            n.addView(b);
        }
        return n;
    }

    void go(int i) { go(i, false); }

    void go(int i, boolean force) {
        subPageOpen = false;
        if (App.sheetLayer.getVisibility() == View.VISIBLE) App.closeSheet();
        if (!force && i == App.tab && pages.getChildCount() > 0) {
            updateTrainDock(false);
            return;
        }
        App.tab = i;
        boolean training = i == 0 && Store.l("fitlog-start-at", 0) > 0;
        View pageView = page(i);
        if (i == 0) {
            /* 训练页不参与滚动：内容按整屏编排，避免"空荡荡还能拖"。 */
            FrameLayout frame = new FrameLayout(this);
            frame.setPadding(Ui.px(16), Ui.px(8), Ui.px(16), Ui.px(94));
            frame.setClipChildren(false);
            frame.setClipToPadding(false);
            frame.addView(pageView, new FrameLayout.LayoutParams(-1, -1));
            pages.addView(frame, new FrameLayout.LayoutParams(-1, -1));
        } else {
            PageScroll sv = new PageScroll(this);
            /* 底部留出玻璃底栏的高度：内容从玻璃底下穿过去，才有磨砂感。 */
            sv.setPadding(Ui.px(16), Ui.px(8), Ui.px(16), Ui.px(106));
            sv.addView(pageView, new ScrollView.LayoutParams(-1, -2));
            pages.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        }
        while (pages.getChildCount() > 1) pages.removeViewAt(0);

        boolean live = Store.l("fitlog-start-at", 0) > 0;
        lastTraining = live;
        updateTrainDock(true);
        /* 切页不做淡入/位移：该出现就出现，多余的过渡只会让点击变慢。 */

        for (int k = 0; k < 5; k++) {
            View b = nav.findViewWithTag("tab" + k);
            boolean on = k == i;
            if (b instanceof ViewGroup) {
                ViewGroup shell = (ViewGroup) ((ViewGroup) b).getChildAt(0);
                shell.setBackgroundColor(Color.TRANSPARENT);
                ((IconView) shell.getChildAt(0)).setColor(on ? Theme.ACC2 : Theme.TX3);
                TextView label = (TextView) ((ViewGroup) b).getChildAt(1);
                label.setTextColor(on ? Theme.ACC2 : Theme.TX3);
                label.setTypeface(on ? Ui.W500 : Ui.W400);
                View indicator = ((ViewGroup) b).getChildAt(2);
                indicator.setBackground(Ui.bg(on ? Theme.ACC : Color.TRANSPARENT, 2));
            }
        }
    }

    void openSubPage(String title, View body) {
        openSubPage(title, body, null);
    }

    void openSubPage(String title, View body, View footer) {
        if (App.sheetLayer.getVisibility() == View.VISIBLE) App.closeSheet();
        subPageOpen = true;
        LinearLayout screen = Ui.col();
        screen.setBackgroundColor(Theme.BG);

        LinearLayout head = Ui.row();
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(Ui.px(16), Ui.px(8), Ui.px(16), Ui.px(8));
        FrameLayout back = new FrameLayout(this);
        back.setContentDescription("返回");
        back.setBackground(Ui.ripple(Ui.bg(Theme.CARD2, 20)));
        back.addView(IconView.make("back", 20, Theme.TX),
                new FrameLayout.LayoutParams(Ui.px(20), Ui.px(20), Gravity.CENTER));
        back.setOnClickListener(v -> closeSubPage());
        head.addView(back, Ui.lp(Ui.px(40), Ui.px(40)));
        TextView heading = Ui.tv(title, Theme.S_HEAD, Theme.TX, Theme.W_SEMI);
        LinearLayout.LayoutParams headingLp = Ui.lp(0, -2, 1);
        headingLp.leftMargin = Ui.px(12);
        head.addView(heading, headingLp);
        head.addView(new Space(this), Ui.lp(Ui.px(40), Ui.px(40)));
        screen.addView(head, Ui.lp(-1, Ui.px(56)));

        PageScroll scroll = new PageScroll(this);
        scroll.setPadding(Ui.px(16), Ui.px(4), Ui.px(16), Ui.px(footer == null ? 24 : 92));
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
        FrameLayout content = new FrameLayout(this);
        content.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        screen.addView(content, Ui.lp(-1, 0, 1));
        if (footer != null) {
            FrameLayout footerBar = new FrameLayout(this);
            footerBar.setElevation(Ui.px(10));
            footerBar.setClipToOutline(true);
            footerBar.setBackground(Ui.bg(Theme.CARD, 26));
            footerBar.addView(footer, new FrameLayout.LayoutParams(-1, -1));
            View footerBorder = new View(this);
            footerBorder.setClickable(false);
            footerBorder.setBackground(Ui.bgLine(Color.TRANSPARENT, Theme.LINE2, 26));
            footerBar.addView(footerBorder, new FrameLayout.LayoutParams(-1, -1));
            FrameLayout.LayoutParams footerLp = new FrameLayout.LayoutParams(-1, Ui.px(68), Gravity.BOTTOM);
            footerLp.leftMargin = Ui.px(14);
            footerLp.rightMargin = Ui.px(14);
            footerLp.bottomMargin = Ui.px(14);
            content.addView(footerBar, footerLp);
        }

        pages.addView(screen, new FrameLayout.LayoutParams(-1, -1));
        while (pages.getChildCount() > 1) pages.removeViewAt(0);
        if (bottomBar != null) bottomBar.setVisibility(View.INVISIBLE);
    }

    private void closeSubPage() {
        if (!subPageOpen) return;
        subPageOpen = false;
        go(App.tab, true);
        applyBottomBarVisibility();
        syncBar(false);
    }

    private void applyBottomBarGlass() {
        if (bottomBar == null) return;
        bottomBar.setBackground(Ui.bg(Theme.CARD, 26));
        if (dockGlassBorder != null) {
            dockGlassBorder.setBackground(Ui.bgLine(Color.TRANSPARENT, Theme.LINE2, 26));
        }
    }

    /** 保留兼容入口；底栏已改为静态背景，不再进行逐帧截图和模糊。 */
    void updateDockGlass() {
        // No-op by design.
    }

    /** 二级面板直接盖住整枚底部胶囊，关闭后再恢复。 */
    void revealDock(boolean allowReveal) {
        applyBottomBarVisibility();
        syncBar(allowReveal);
    }

    private void applyBottomBarVisibility() {
        if (bottomBar != null) bottomBar.setVisibility(
                App.sheetOpen || keyboardVisible || subPageOpen ? View.INVISIBLE : View.VISIBLE);
    }

    private void setKeyboardVisible(boolean visible) {
        if (visible) {
            if (keyboardHideCheck != null) App.H.removeCallbacks(keyboardHideCheck);
            keyboardHideCheck = null;
            if (!keyboardVisible) {
                keyboardVisible = true;
                applyBottomBarVisibility();
            }
            return;
        }
        if (!keyboardVisible || keyboardHideCheck != null) return;
        /* 聚焦后键盘动画尚未开始时会短暂报告 false，延迟确认避免胶囊闪回。 */
        keyboardHideCheck = () -> {
            keyboardHideCheck = null;
            keyboardVisible = false;
            applyBottomBarVisibility();
        };
        App.H.postDelayed(keyboardHideCheck, 280);
    }

    /** 输入框刚获得焦点时先隐藏胶囊；Insets 回调负责在键盘关闭后恢复。 */
    void onInputFocused() {
        setKeyboardVisible(true);
    }

    /** 训练条与休息控制共用悬浮胶囊。 */
    private FrameLayout buildDock() {
        FrameLayout wrap = new FrameLayout(this);
        wrap.setBackgroundColor(Color.TRANSPARENT);
        dockRestFill = new RestFillView();
        dockRestFill.setVisibility(View.GONE);
        wrap.addView(dockRestFill, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout box = Ui.col();
        box.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
        LinearLayout row = Ui.row();
        trainRow = row;
        row.setPadding(Ui.px(8), 0, Ui.px(8), 0);
        TextView rest = Ui.center("组间休息", Theme.S_BODY, Theme.ACC2, Theme.W_SEMI);
        rest.setBackground(Ui.ripple(Ui.bg(Theme.ACC_BG, 18)));
        rest.setOnClickListener(v -> App.startRest(Store.restPresets().optInt(0, 90)));
        row.addView(rest, Ui.lp(Ui.px(92), Ui.px(44)));
        dockTime = Ui.center("00:00", Theme.S_TITLE, Theme.TX, Theme.W_SEMI);
        Ui.tabular(dockTime);
        LinearLayout.LayoutParams timeLp = Ui.lp(0, Ui.px(44), 1);
        timeLp.leftMargin = Ui.px(8); timeLp.rightMargin = Ui.px(8);
        row.addView(dockTime, timeLp);
        TextView end = Ui.center("结束训练", Theme.S_BODY, Theme.DANGER, Theme.W_SEMI);
        end.setBackground(Ui.ripple(Ui.bg(Theme.DANGER_BG, 18)));
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(Ui.px(92), Ui.px(44));
        end.setOnClickListener(v -> App.confirm("结束训练", "计时会停止，今天已经完成的组会保存。",
                Pages::endTraining));
        row.addView(end, ep);
        box.addView(row, new LinearLayout.LayoutParams(-1, 0, 1));

        dockRestRow = Ui.row();
        dockRestRow.setGravity(Gravity.CENTER_VERTICAL);
        dockRestRow.setPadding(Ui.px(8), 0, Ui.px(8), 0);
        dockRestRow.setVisibility(View.GONE);
        restPresets = Ui.row();
        LinearLayout.LayoutParams presetsLp = Ui.lp(0, Ui.px(48), 1);
        dockRestRow.addView(restPresets, presetsLp);
        TextView finishRest = Ui.center("结束", Theme.S_BODY, Theme.DANGER, Theme.W_MED);
        finishRest.setBackground(Ui.ripple(Ui.bg(Theme.DANGER_BG, 20)));
        finishRest.setOnClickListener(v -> App.endRest(false));
        LinearLayout.LayoutParams finishLp = Ui.lp(Ui.px(60), Ui.px(48));
        finishLp.leftMargin = Ui.px(4);
        dockRestRow.addView(finishRest, finishLp);
        box.addView(dockRestRow, new LinearLayout.LayoutParams(-1, 0, 1));
        paintRestPresets();
        wrap.addView(box);
        return wrap;
    }

    /** 底栏 ⇄ 训练条：两条同高，一进一出，不跳布局。 */
    private void syncBar(boolean animate) {
        if (trainDock == null || nav == null) return;
        boolean live = Store.l("fitlog-start-at", 0) > 0;
        boolean showDock = live && !App.sheetOpen;
        if (showDock && !dockShown) {
            dockShown = true;
            trainDock.setVisibility(View.VISIBLE);
            trainDock.animate().cancel();
            trainDock.setAlpha(0f);
            trainDock.setTranslationY(Ui.px(56));
            if (animate) {
                trainDock.animate().alpha(1f).translationY(0f).setDuration(300)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).start();
            } else {
                trainDock.setAlpha(1f); trainDock.setTranslationY(0f);
            }
        } else if (!showDock && dockShown) {
            dockShown = false;
            trainDock.animate().cancel();
            trainDock.animate().alpha(0f).translationY(Ui.px(40)).setDuration(180)
                    .withEndAction(() -> {
                        if (!dockShown) trainDock.setVisibility(View.INVISIBLE);
                        trainDock.setAlpha(1f); trainDock.setTranslationY(0f);
                    }).start();
        }
        boolean showNav = !live;
        if (showNav && !navShown) {
            navShown = true;
            nav.setVisibility(View.VISIBLE);
            nav.animate().cancel();
            if (animate) {
                nav.setAlpha(0f); nav.setTranslationY(Ui.px(44));
                nav.animate().alpha(1f).translationY(0f).setDuration(300)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.4f)).start();
            } else {
                nav.setAlpha(1f); nav.setTranslationY(0f);
            }
        } else if (!showNav && navShown) {
            navShown = false;
            nav.animate().cancel();
            nav.animate().alpha(0f).translationY(Ui.px(48)).setDuration(220)
                    .setInterpolator(new android.view.animation.AccelerateInterpolator())
                    .withEndAction(() -> {
                        if (!navShown) nav.setVisibility(View.INVISIBLE);
                        nav.setAlpha(1f); nav.setTranslationY(0f);
                    }).start();
        }
    }

    /** 计时每秒刷新：只改文字与进度，不碰布局。 */
    private void updateTrainDock(boolean allowReveal) {
        if (trainDock == null) return;
        syncBar(allowReveal);
        long start = Store.l("fitlog-start-at", 0);
        if (start <= 0) return;
        int sec = (int) Math.max(0, (System.currentTimeMillis() - start) / 1000);
        if (dockTime != null) {
            dockTime.setText(sec >= 3600
                    ? String.format(java.util.Locale.US, "%d:%02d:%02d", sec / 3600, sec % 3600 / 60, sec % 60)
                    : String.format(java.util.Locale.US, "%02d:%02d", sec / 60, sec % 60));
        }
        if (dockPending != null) paintDockPending();
    }

    /** 本场训练完成度：已勾组数 / 本场总组数，不再依赖每日目标。 */
    private void paintDockPending() {
        try {
            org.json.JSONObject s = Store.sessionToday(false);
            int done = s == null ? 0 : Store.setsDone(s);
            int total = s == null ? 0 : Store.setsOf(s) + Store.setsCount(Store.batchOf(s));
            int warmupDone = s == null ? 0 : Store.warmupSetsDone(s);
            int warmupTotal = s == null ? 0 : Store.warmupSetsOf(s) + Store.warmupSetsCount(Store.batchOf(s));
            String warmup = warmupTotal > 0 ? "  热身 " + warmupDone + "/" + warmupTotal : "";
            dockPending.setText(done + " / " + Math.max(done, total) + " 正式" + warmup);
            Ui.fitSingleLine(dockPending, 8, Theme.S_NOTE);
        } catch (Throwable ignored) {}
    }

    /* ------------------------------------------------------------ 玻璃与滚动 */

    /** 统一页面滚动容器。 */
    private final class PageScroll extends ScrollView {
        PageScroll(Context c) {
            super(c);
            setFillViewport(true);
            setVerticalScrollBarEnabled(false);
            setFadingEdgeLength(0);
            setClipToPadding(false);
            setOverScrollMode(View.OVER_SCROLL_NEVER);
        }

    }

    /* ------------------------------------------------------------ 组间休息 */

    private void adjustRest(int deltaSec) {
        long now = System.currentTimeMillis();
        int left = (int) Math.max(1, (App.restEnd - now + 999) / 1000);
        int next = Math.max(10, left + deltaSec);
        App.restEnd = now + next * 1000L;
        App.restTotal = Math.max(next, App.restTotal + deltaSec);
        Store.setL("rest_end_at", App.restEnd);
        App.vibe(3);
        syncRestPanel();
    }

    /** 按 Store 里的档位重建胶囊；当前档位实心，其余浅底。 */
    private void paintRestPresets() {
        if (restPresets == null) return;
        restPresets.removeAllViews();
        dockCount = null;
        org.json.JSONArray presets = Store.restPresets();
        int shown = Math.min(4, presets.length());
        for (int i = 0; i < shown; i++) {
            final int sec = presets.optInt(i, 60);
            boolean on = sec == Math.max(1, App.restTotal);
            String text = on && App.restEnd > System.currentTimeMillis()
                    ? restTimeText((int) Math.ceil((App.restEnd - System.currentTimeMillis()) / 1000d))
                    : restTimeText(sec);
            TextView chip = Ui.center(text, 13, on ? Theme.ON_ACC : Theme.TX2,
                    on ? Theme.W_SEMI : Theme.W_REG);
            chip.setBackground(Ui.ripple(Ui.bg(on ? Theme.ACC : Theme.CARD2, 20)));
            chip.setOnClickListener(v -> {
                App.startRest(sec);
                paintRestPresets();
                App.vibe(4);
            });
            LinearLayout.LayoutParams cp = Ui.lp(0, Ui.px(48), 1);
            if (i > 0) cp.leftMargin = Ui.px(3);
            restPresets.addView(chip, cp);
            if (on) dockCount = chip;
        }
    }

    private static String restTimeText(int sec) {
        int safe = Math.max(0, sec);
        return safe >= 60 ? (safe / 60) + ":" + String.format(java.util.Locale.US, "%02d", safe % 60)
                : safe + "秒";
    }

    /** 休息时直接把底部训练状态条替换为倒计时控制。 */
    private void syncRestPanel() {
        if (trainRow == null || dockRestRow == null) return;
        long now = System.currentTimeMillis();
        boolean on = App.restEnd > now;
        trainRow.setVisibility(on ? View.GONE : View.VISIBLE);
        dockRestRow.setVisibility(on ? View.VISIBLE : View.GONE);
        if (!on) {
            if (restFillTick != null) App.H.removeCallbacks(restFillTick);
            restFillTick = null;
            if (dockRestFill != null) dockRestFill.setVisibility(View.GONE);
            applyBottomBarGlass();
            return;
        }
        applyBottomBarGlass();
        if (dockRestFill != null) dockRestFill.setVisibility(View.VISIBLE);
        paintRestFill(now);
        startRestCapsuleAnimation();
        paintRestPresets();
    }

    private void paintRestFill(long now) {
        int total = Math.max(1, App.restTotal);
        float left = Math.max(0f, App.restEnd - now) / 1000f;
        float ratio = Math.max(0f, Math.min(1f, left / total));
        if (dockRestFill != null) dockRestFill.setRatio(ratio);
        if (dockCount != null) {
            String text = restTimeText((int) Math.ceil(left));
            if (!text.contentEquals(dockCount.getText())) dockCount.setText(text);
        }
    }

    private void startRestCapsuleAnimation() {
        if (restFillTick != null) return;
        restFillTick = new Runnable() {
            @Override public void run() {
                long now = System.currentTimeMillis();
                if (App.restEnd <= now || dockRestRow == null || dockRestRow.getVisibility() != View.VISIBLE) {
                    restFillTick = null;
                    syncRestPanel();
                    return;
                }
                paintRestFill(now);
                App.H.postDelayed(this, 50);
            }
        };
        App.H.post(restFillTick);
    }

    private View page(int i) {
        try {
            switch (i) {
                case 0: return Pages.train(this);
                case 1: return recordsPage.create();
                case 2: return Pages.trend(this);
                case 3: return Pages.body(this);
                default: return Pages.me(this);
            }
        } catch (Throwable e) {
            return errorPage(i, e);
        }
    }

    void refreshRecordsPage() {
        if (recordsPage != null) recordsPage.refresh();
    }

    /** 某一页构建失败时不整机闪退：显示可读的错误页，同时把堆栈写进「下载」目录。 */
    private View errorPage(int i, Throwable e) {
        String file = App.writeCrash(Thread.currentThread().getName() + " / page " + i, e);
        LinearLayout box = Ui.col();
        LinearLayout hd = Ui.row(); hd.setPadding(Ui.px(2), Ui.px(18), Ui.px(2), Ui.px(10));
        hd.addView(Ui.h1("这一页打不开了"));
        box.addView(hd);
        LinearLayout card = Ui.card(); card.setPadding(Ui.px(16), Ui.px(16), Ui.px(16), Ui.px(16));
        String[] names = {"训练", "记录", "分析", "体型", "设置"};
        card.addView(Ui.tv("页面：" + names[Math.max(0, Math.min(4, i))], 13, Theme.TX2));
        String msg = e.getClass().getSimpleName() + (e.getMessage() == null ? "" : "：" + e.getMessage());
        TextView m = Ui.tv(msg, 12.5f, Theme.DANGER);
        m.setPadding(0, Ui.px(8), 0, Ui.px(8));
        card.addView(m);
        LinearLayout code = Ui.col();
        java.io.StringWriter sw = new java.io.StringWriter();
        e.printStackTrace(new java.io.PrintWriter(sw));
        TextView tv = Ui.tv(sw.toString(), 10.5f, Theme.TX3);
        tv.setPadding(Ui.px(10), Ui.px(10), Ui.px(10), Ui.px(10));
        tv.setBackground(Ui.bg(Theme.CARD2, 10));
        code.addView(tv);
        card.addView(code);
        TextView hint = Ui.tv(file == null
                ? "把上面这段发我就能定位。"
                : "已写入 下载/" + file + "，把这个文件发我就能定位。", 12, Theme.TX3);
        hint.setPadding(0, Ui.px(12), 0, Ui.px(4));
        card.addView(hint);
        box.addView(card);
        return box;
    }

    void refreshPages() {
        if (rootView != null) rootView.setBackgroundColor(Theme.BG);
        if (nav != null) nav.setBackgroundColor(Color.TRANSPARENT);
        applyBottomBarGlass();
        Theme.applySystemBars(this);
        if (App.tab >= 0 && App.tab < 5) go(App.tab, true);
    }

    /** 成功保存训练后的完整收尾：烟花、总结与状态选择合并在同一界面。 */
    void showFinishOverlay(String summary) {
        if (rootView == null) return;
        if (bottomBar != null) {
            bottomBar.animate().cancel();
            bottomBar.setVisibility(View.INVISIBLE);
        }
        final FrameLayout layer = new FrameLayout(this);
        layer.setBackgroundColor(Theme.BG);
        layer.setAlpha(0f);
        layer.setClickable(true);
        rootView.addView(layer, new FrameLayout.LayoutParams(-1, -1));
        final boolean[] closing = {false};
        Runnable dismiss = () -> {
            if (closing[0]) return;
            closing[0] = true;
            layer.animate().alpha(0f).setDuration(260)
                    .withEndAction(() -> {
                        try { rootView.removeView(layer); } catch (Throwable ignored) {}
                        applyBottomBarVisibility();
                        syncBar(false);
                    }).start();
        };

        FireworkView fireworks = new FireworkView();
        layer.addView(fireworks, new FrameLayout.LayoutParams(-1, -1));

        ScrollView contentScroll = new ScrollView(this);
        contentScroll.setFillViewport(true);
        contentScroll.setVerticalScrollBarEnabled(false);
        contentScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout box = Ui.col();
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(Ui.px(24), Ui.px(48), Ui.px(24), Ui.px(28));

        FrameLayout disc = new FrameLayout(this);
        disc.setBackground(Ui.bgLine(Theme.ACC_BG, Theme.ACC_LINE, 44));
        disc.setLayoutParams(new LinearLayout.LayoutParams(Ui.px(88), Ui.px(88)));
        disc.setAlpha(0f); disc.setTranslationY(Ui.px(14));
        disc.setScaleX(.72f); disc.setScaleY(.72f);
        disc.addView(IconView.make("muscle", 44, Theme.ACC2),
                new FrameLayout.LayoutParams(Ui.px(44), Ui.px(44), Gravity.CENTER));
        LinearLayout discWrap = Ui.col();
        discWrap.setGravity(Gravity.CENTER_HORIZONTAL);
        discWrap.addView(disc);
        box.addView(discWrap);

        String[] encouragements = {
                "完成得漂亮", "今天练完了", "稳稳拿下", "训练收官", "全部拿下",
                "状态拉满", "今天很强", "干得不错", "这一场漂亮", "训练完成",
                "进度到账", "力量已存档", "又赢下一场", "计划完成", "今天没有白练",
                "下一次更强", "漂亮收尾", "保持这个节奏", "训练有结果", "每一组都算数",
                "实力正在累积", "今天做到位了", "稳步变强", "这场值得记录"
        };
        TextView title = Ui.center("训练完成", Theme.S_TITLE, Theme.TX, Theme.W_SEMI);
        title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 32);
        title.setLetterSpacing(0);
        title.setAlpha(0f);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
        tp.topMargin = Ui.px(18);
        box.addView(title, tp);

        TextView encouragement = Ui.center(
                encouragements[new java.util.Random().nextInt(encouragements.length)],
                Theme.S_HEAD, Theme.ACC2, Theme.W_SEMI);
        encouragement.setSingleLine(true);
        encouragement.setAutoSizeTextTypeUniformWithConfiguration(14, 18, 1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
        encouragement.setAlpha(0f);
        LinearLayout.LayoutParams encouragementLp = new LinearLayout.LayoutParams(-1, Ui.px(34));
        encouragementLp.topMargin = Ui.px(4);
        box.addView(encouragement, encouragementLp);

        LinearLayout summaryCard = Ui.col();
        summaryCard.setGravity(Gravity.CENTER);
        summaryCard.setBackground(Ui.bg(Theme.CARD2, Theme.R_CARD));
        summaryCard.setPadding(Ui.px(10), Ui.px(14), Ui.px(10), Ui.px(14));
        summaryCard.setAlpha(0f); summaryCard.setTranslationY(Ui.px(12));
        String[] parts = summary.split("·");
        String[] metricLabels = {"训练时长", "完成组数", "训练容量", "消耗估算"};
        for (int i = 0; i < parts.length; i += 2) {
            LinearLayout summaryRow = Ui.row();
            summaryRow.setGravity(Gravity.CENTER);
            for (int j = 0; j < 2; j++) {
                int index = i + j;
                LinearLayout metric = Ui.col();
                metric.setGravity(Gravity.CENTER);
                TextView value = Ui.center(index < parts.length ? parts[index].trim() : "—",
                        21, Theme.TX, Theme.W_SEMI);
                value.setSingleLine(true);
                value.setAutoSizeTextTypeUniformWithConfiguration(14, 21, 1,
                        android.util.TypedValue.COMPLEX_UNIT_SP);
                metric.addView(value, Ui.lp(-1, Ui.px(31)));
                metric.addView(Ui.center(index < metricLabels.length ? metricLabels[index] : "",
                        Theme.S_NOTE, Theme.TX3, Theme.W_MED), Ui.lp(-1, Ui.px(23)));
                summaryRow.addView(metric, Ui.lp(0, Ui.px(60), 1));
                if (j == 0) {
                    View divider = new View(this);
                    divider.setBackgroundColor(Theme.LINE2);
                    summaryRow.addView(divider, Ui.lp(Ui.px(1), Ui.px(38)));
                }
            }
            if (i > 0) {
                View divider = Ui.divider();
                LinearLayout.LayoutParams dividerLp = Ui.lp(-1, Ui.px(1));
                dividerLp.leftMargin = Ui.px(14); dividerLp.rightMargin = Ui.px(14);
                summaryCard.addView(divider, dividerLp);
            }
            summaryCard.addView(summaryRow, Ui.lp(-1, Ui.px(60)));
        }
        LinearLayout.LayoutParams scp = new LinearLayout.LayoutParams(-1, -2);
        scp.topMargin = Ui.px(16);
        box.addView(summaryCard, scp);

        LinearLayout stretch = Ui.row();
        stretch.setGravity(Gravity.CENTER);
        stretch.setBackground(Ui.bg(Theme.ACC_BG, Theme.R_BTN));
        TextView stretchText = Ui.tv("拉伸几分钟 让恢复从现在开始",
                Theme.S_BODY, Theme.ACC2, Theme.W_SEMI);
        stretch.addView(stretchText, Ui.lp(-2, -2));
        LinearLayout.LayoutParams stretchLp = new LinearLayout.LayoutParams(-1, Ui.px(52));
        stretchLp.topMargin = Ui.px(12);
        box.addView(stretch, stretchLp);

        LinearLayout statePanel = Ui.col();
        statePanel.setAlpha(0f);
        statePanel.setTranslationY(Ui.px(10));
        TextView stateTitle = Ui.center("今天状态  可选", Theme.S_HEAD, Theme.TX, Theme.W_SEMI);
        statePanel.addView(stateTitle, Ui.lp(-1, Ui.px(42)));
        LinearLayout stateGrid = Ui.col();
        java.util.List<String> states = Store.states();
        final java.util.List<TextView> stateChoices = new java.util.ArrayList<>();
        final String[] selectedState = {Store.sessionToday(true).optString("state")};
        final Runnable[] paintStateChoices = new Runnable[1];
        for (int i = 0; i < states.size(); i += 2) {
            LinearLayout row = Ui.row();
            for (int j = 0; j < 2; j++) {
                if (i + j >= states.size()) {
                    row.addView(new android.widget.Space(this), Ui.lp(0, 1, 1));
                    continue;
                }
                String state = states.get(i + j);
                TextView choice = Ui.center(state, Theme.S_BODY, Theme.TX, Theme.W_MED);
                choice.setSingleLine(true);
                choice.setGravity(Gravity.CENTER);
                choice.setTag(state);
                stateChoices.add(choice);
                choice.setOnClickListener(v -> {
                    org.json.JSONObject session = Store.sessionToday(true);
                    try { session.put("state", state); } catch (Exception ignored) {}
                    Store.save();

                    selectedState[0] = state;
                    if (paintStateChoices[0] != null) paintStateChoices[0].run();
                    App.vibe(6);
                });
                LinearLayout.LayoutParams choiceLp = Ui.lp(0, Ui.px(48), 1);
                if (j > 0) choiceLp.leftMargin = Ui.px(8);
                row.addView(choice, choiceLp);
            }
            stateGrid.addView(row);
            stateGrid.addView(Ui.gap(8));
        }
        TextView custom = Ui.center("自定义状态", Theme.S_BODY, Theme.ACC2, Theme.W_MED);
        custom.setTag("");
        stateChoices.add(custom);
        custom.setOnClickListener(v -> App.askText("自定义训练状态", "", "例如：睡眠不足", name -> {
            String state = name.trim();
            if (state.isEmpty()) return;
            Store.addState(state);
            org.json.JSONObject session = Store.sessionToday(true);
            try { session.put("state", state); } catch (Exception ignored) {}
            Store.save();

            custom.setText(state);
            custom.setTag(state);
            selectedState[0] = state;
            if (paintStateChoices[0] != null) paintStateChoices[0].run();
            App.vibe(6);
        }));
        stateGrid.addView(custom, Ui.lp(-1, Ui.px(48)));
        paintStateChoices[0] = () -> {
            for (TextView choice : stateChoices) {
                String value = choice.getTag() instanceof String ? (String) choice.getTag() : "";
                boolean selected = !value.isEmpty() && value.equals(selectedState[0]);
                choice.setTextColor(selected ? Theme.ON_ACC : Theme.TX);
                choice.setTypeface(Ui.tf(selected ? Theme.W_SEMI : Theme.W_MED));
                choice.setBackground(Ui.ripple(selected
                        ? Ui.bg(Theme.ACC, Theme.R_BTN)
                        : Ui.bgLine(Theme.CARD, Theme.LINE2, Theme.R_BTN)));
            }
        };
        paintStateChoices[0].run();
        statePanel.addView(stateGrid, Ui.lp(-1, -2));
        TextView doneButton = Ui.button("完成", "acc", v -> dismiss.run());
        LinearLayout.LayoutParams doneButtonLp = Ui.lp(-1, Ui.px(50));
        doneButtonLp.topMargin = Ui.px(12);
        statePanel.addView(doneButton, doneButtonLp);
        LinearLayout.LayoutParams statePanelLp = new LinearLayout.LayoutParams(-1, -2);
        statePanelLp.topMargin = Ui.px(16);
        box.addView(statePanel, statePanelLp);

        contentScroll.addView(box, new ScrollView.LayoutParams(-1, -2));
        layer.addView(contentScroll, new FrameLayout.LayoutParams(-1, -1));

        layer.animate().alpha(1f).setDuration(220).start();
        disc.animate().alpha(1f).translationY(0).scaleX(1f).scaleY(1f).setDuration(420)
                .setInterpolator(new android.view.animation.OvershootInterpolator(.85f)).start();
        title.animate().alpha(1f).translationY(0).setStartDelay(160).setDuration(320).start();
        title.setTranslationY(Ui.px(10));
        encouragement.animate().alpha(1f).setStartDelay(210).setDuration(320).start();
        summaryCard.animate().alpha(1f).translationY(0).setStartDelay(240).setDuration(320).start();
        statePanel.animate().alpha(1f).translationY(0).setStartDelay(380).setDuration(360).start();
        App.vibe(new long[]{0, 26, 60, 26, 60, 40});
        App.finishSound();
    }

    void updateRestPill() {
        syncRestPanel();
    }

    /** 二级弹窗保留系统背景模糊；底栏不再使用实时截图磨玻璃。 */
    void setContentBlur(boolean on) {
        if (Build.VERSION.SDK_INT < 31 || contentLayer == null) return;
        RenderEffect effect = on
                ? RenderEffect.createBlurEffect(Ui.px(14), Ui.px(14), Shader.TileMode.CLAMP)
                : null;
        contentLayer.setRenderEffect(effect);
    }

    private void startClock() {
        clockTick = new Runnable() {
            @Override public void run() {
                if (Store.l("fitlog-start-at", 0) > 0) updateTrainDock(false);
                if (App.restEnd > 0) updateRestPill();
                App.H.postDelayed(this, 1000);
            }
        };
        App.H.post(clockTick);
    }

    private final BroadcastReceiver restDone = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (RestService.ACTION_DONE.equals(i.getAction())) App.endRest(true);
            else {
                long end = Store.l("rest_end_at", 0);
                App.restEnd = end > System.currentTimeMillis() ? end : 0;
                Pages.refreshExerciseList(MainActivity.this);
                updateTrainDock(false);
                updateRestPill();
            }
        }
    };

    private void checkRestDone() {
        long done = Store.l("rest_done_at", 0);
        long started = Store.l("rest_started_at", 0);
        if (done > started && started > 0) {
            Store.setL("rest_started_at", 0);
            Store.setL("rest_end_at", 0);
            if (App.restEnd > 0) App.endRest(true);
        }
        long end = Store.l("rest_end_at", 0);
        if (end > System.currentTimeMillis()) {
            App.restEnd = end;
            App.restTotal = Math.max(1, (int) ((end - Store.l("rest_started_at", System.currentTimeMillis())) / 1000));
            updateRestPill();
        }
    }

    static final int REQ_CATALOG = 105;

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (req == REQ_CATALOG) { Sheets.loadExerciseCatalog(this, uri); return; }
        byte[] bytes = App.read(uri);
        if (bytes == null) return;
        if (req == 101) {
            Sheets.importLocalPhoto(bytes, App.fileName(uri));
        } else if (req == 102) {
            Sheets.importBackup(bytes, App.fileName(uri));
        } else if (req == 103) {
            String name = App.fileName(uri);
            if (!Ui.installCustomFont(bytes, name)) {
                App.toast("请选择 25 MB 以内的 TTF、OTF 或 TTC 字体");
                return;
            }
            Store.setS("fitlog-font", "custom");
            Ui.applyFont();
            if (!Store.saveNow()) return;
            Store.setI("fitlog-recreate-tab", 4);
            recreate();
        }
    }
}
