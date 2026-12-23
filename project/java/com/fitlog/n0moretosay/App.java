package com.fitlog.n0moretosay;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.MediaStore;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/** 全局 UI 状态与原生能力（震动、提示音、弹层、文件）。 */
final class App {
    static MainActivity act;
    static final Handler H = new Handler(Looper.getMainLooper());
    static int tab = 0;
    static String calSel = Store.today();
    static int calYear, calMonth;
    static int trendDays = 90;
    static int bodyDays = 90;
    static String photoFilter = "全部";
    static long restEnd = 0;
    static int restSec = 60;
    static int restTotal = 60;
    static String restLabel = "";
    static Runnable restTick;
    static TextView toastView;
    static long toastUntil;
    static FrameLayout sheetLayer;
    static View sheetPanel;
    static TextView sheetTitle;
    static View sheetHead;
    static LinearLayout sheetBody;
    static LinearLayout sheetFooter;
    static Runnable onSheetClose;

    static void init(MainActivity a) {
        act = a;
        Store.init(a);
        Ui.applyFont();
        Theme.apply(a);
        java.util.Calendar c = java.util.Calendar.getInstance();
        calYear = c.get(java.util.Calendar.YEAR);
        calMonth = c.get(java.util.Calendar.MONTH);
        int p = Store.restPresets().optInt(0, 90);
        restSec = Store.i("fitlog-rest-sec", p);
        restTotal = restSec;
        syncRemind();
    }

    /** 把声音和震动设置交给本机前台服务。 */
    static void syncRemind() {
        if (act == null) return;
        act.getSharedPreferences("fitlog", Context.MODE_PRIVATE).edit()
                .putBoolean("remind_sound", Store.optOn("sound"))
                .putBoolean("remind_vib", Store.optOn("vib"))
                .putString("bell", Store.bellName()).apply();
    }

    static void toast(String s) { Toast.makeText(act, s, Toast.LENGTH_SHORT).show(); }
    static void toast(String s, int ms) {
        Toast.makeText(act, s, ms >= 2000 ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT).show();
    }

    static void vibe(int ms) {
        if (!Store.optOn("vib")) return;
        try {
            Vibrator v = (Vibrator) act.getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null || !v.hasVibrator()) return;
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(Math.min(2000, Math.max(15, ms * 2)), 255));
            else v.vibrate(Math.min(2000, Math.max(15, ms * 2)));
        } catch (Throwable ignored) {}
    }
    static void vibe(long[] pattern) {
        if (!Store.optOn("vib")) return;
        try {
            Vibrator v = (Vibrator) act.getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null || !v.hasVibrator()) return;
            long[] p = new long[pattern.length];
            for (int i = 0; i < p.length; i++) p[i] = i == 0 && pattern[i] == 0 ? 0 : Math.min(2000, pattern[i] * 2);
            if (Build.VERSION.SDK_INT >= 26) {
                int[] amp = new int[p.length]; java.util.Arrays.fill(amp, 255);
                v.vibrate(VibrationEffect.createWaveform(p, amp, -1));
            } else v.vibrate(p, -1);
        } catch (Throwable ignored) {}
    }

    static void bell(String name) {
        if (!Store.optOn("sound")) return;
        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            mp.setDataSource(act, Uri.parse("android.resource://" + act.getPackageName() + "/" + RestService.rawId(name)));
            mp.setVolume(1f, 1f);
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override public void onCompletion(MediaPlayer p) { p.release(); }
            });
            mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override public void onPrepared(MediaPlayer p) { p.start(); }
            });
            mp.prepareAsync();
        } catch (Throwable ignored) {}
    }

    /** 结束训练沿用用户在应用内选择的提示音。 */
    static void finishSound() {
        bell(Store.bellName());
    }

    private static void tone(final String name, final float speed, int delay) {
        H.postDelayed(new Runnable() {
            @Override public void run() {
                try {
                    MediaPlayer mp = new MediaPlayer();
                    mp.setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
                    mp.setDataSource(act, Uri.parse("android.resource://" + act.getPackageName()
                            + "/" + RestService.rawId(name)));
                    mp.setVolume(.9f, .9f);
                    if (Build.VERSION.SDK_INT >= 23 && Math.abs(speed - 1f) > 0.01f) {
                        mp.setPlaybackParams(new android.media.PlaybackParams().setSpeed(speed));
                    }
                    mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                        @Override public void onCompletion(MediaPlayer p) { p.release(); }
                    });
                    mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                        @Override public void onPrepared(MediaPlayer p) { p.start(); }
                    });
                    mp.prepareAsync();
                } catch (Throwable ignored) {}
            }
        }, delay);
    }

    static boolean sheetOpen = false;

    static void openSheet(String title, View body, View footer, Runnable onClose) {
        if (sheetLayer == null) return;
        act.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        sheetOpen = true;
        syncDock();
        sheetPanel.animate().cancel();
        sheetTitle.setText(title);
        sheetBody.removeAllViews();
        sheetBody.addView(body);
        sheetFooter.removeAllViews();
        if (footer != null) {
            sheetFooter.addView(footer);
            sheetFooter.setVisibility(View.VISIBLE);
        } else sheetFooter.setVisibility(View.GONE);
        onSheetClose = onClose;
        sheetLayer.setVisibility(View.VISIBLE);
        if (act instanceof MainActivity) ((MainActivity) act).setContentBlur(true);
        sheetPanel.post(new Runnable() {
            @Override public void run() {
                int width = act.getResources().getDisplayMetrics().widthPixels - Ui.px(32);
                body.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                int max = act.getResources().getDisplayMetrics().heightPixels * 82 / 100;
                int footerHeight = footer == null ? 0 : 68;
                int headHeight = 64;
                if (sheetHead != null) {
                    sheetHead.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                    headHeight = sheetHead.getMeasuredHeight() / Math.max(1, Ui.px(1));
                }
                int desired = Math.max(Ui.px(210), Math.min(max,
                        Ui.px(headHeight + footerHeight + 32) + body.getMeasuredHeight()));
                ViewGroup.LayoutParams lp = sheetPanel.getLayoutParams();
                lp.height = desired; sheetPanel.setLayoutParams(lp);
                sheetPanel.setTranslationY(Ui.px(20));
                sheetPanel.setAlpha(1f);
                sheetPanel.animate().translationY(0).setDuration(180)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.4f)).start();
                // 量完之后再校一次：内容比可视区高就继续长高，避免最后一行被切掉。
                sheetPanel.post(new Runnable() {
                    @Override public void run() {
                        View sv = (View) sheetBody.getParent();
                        if (sv == null || sv.getHeight() <= 0) return;
                        int over = sheetBody.getHeight() - sv.getHeight();
                        if (over <= 0) return;
                        ViewGroup.LayoutParams p2 = sheetPanel.getLayoutParams();
                        int cap = act.getResources().getDisplayMetrics().heightPixels * 88 / 100;
                        int want = Math.min(cap, p2.height + over);
                        if (want > p2.height) { p2.height = want; sheetPanel.setLayoutParams(p2); }
                    }
                });
            }
        });
    }
    static void openSheet(String title, View body, Runnable onClose) {
        openSheet(title, body, null, onClose);
    }
    static void openSheet(String title, View body) { openSheet(title, body, null, null); }
    static void openSheetWithFooter(String title, View body, View footer) {
        openSheet(title, body, footer, null);
    }
    /** 面板一开一关，训练悬浮条要跟着收起或回来。 */
    static void syncDock() {
        if (act instanceof MainActivity) ((MainActivity) act).revealDock(false);
    }

    static void closeSheet() {
        if (sheetLayer == null || sheetLayer.getVisibility() != View.VISIBLE) return;
        View focused = act.getCurrentFocus();
        if (focused != null) {
            try {
                ((android.view.inputmethod.InputMethodManager) act.getSystemService(Context.INPUT_METHOD_SERVICE))
                        .hideSoftInputFromWindow(focused.getWindowToken(), 0);
            } catch (Throwable ignored) {}
            focused.clearFocus();
        }
        sheetPanel.animate().cancel();
        final Runnable r = onSheetClose; onSheetClose = null;
        sheetPanel.animate().translationY(Ui.px(18)).setDuration(130)
                .setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        sheetLayer.setVisibility(View.GONE);
                        sheetPanel.setTranslationY(0);
                        sheetPanel.setAlpha(1f);
                        sheetBody.removeAllViews();
                        sheetFooter.removeAllViews();
                        sheetFooter.setVisibility(View.GONE);
                        sheetOpen = false;
                        act.getWindow().setSoftInputMode(
                                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                                        | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
                        syncDock();
                        if (act instanceof MainActivity) ((MainActivity) act).setContentBlur(false);
                        if (r != null) r.run();
                    }
                }).start();
    }

    /** 与 App 弹层同一套视觉的轻量对话框（替代 Material AlertDialog，避免深/浅色割裂）。 */
    private static Dialog panelDialog(String title, LinearLayout body) {
        final Dialog d = new Dialog(act);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel = new LinearLayout(act);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Ui.bg(Theme.withAlpha(Theme.CARD, Theme.LIGHT ? 250 : 248), 28));
        panel.setPadding(Ui.px(20), Ui.px(18), Ui.px(20), Ui.px(18));
        TextView t = new TextView(act);
        t.setText(title);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        t.setTextColor(Theme.TX);
        t.setTypeface(t.getTypeface(), Typeface.BOLD);
        t.setPadding(0, 0, 0, Ui.px(14));
        panel.addView(t);
        panel.addView(body);
        d.setContentView(panel);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = Math.round(act.getResources().getDisplayMetrics().widthPixels * 0.86f);
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0.55f);
            /* 独立输入弹窗只做最小幅度平移，避免整个弹窗被缩到屏幕上方。 */
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
            if (Build.VERSION.SDK_INT >= 31) {
                w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                w.getAttributes().setBlurBehindRadius(Ui.px(18));
            }
        }
        return d;
    }

    /** 居中模态卡片；强制登录等流程不再借用底部二级菜单。 */
    static Dialog modal(String title, LinearLayout body, boolean cancellable) {
        Dialog d = panelDialog(title, body);
        d.setCancelable(cancellable);
        d.setCanceledOnTouchOutside(cancellable);
        d.show();
        return d;
    }

    private static LinearLayout dialogButtons(final Dialog d, String okText, String okStyle, final Runnable ok) {
        return Ui.actionRow(
                Ui.button("取消", "soft", v -> d.dismiss()),
                Ui.button(okText, okStyle, v -> ok.run()));
    }

    /** 供别处复用的同款对话框：body 里已有内容，这里只补底部两个按钮。 */
    static Dialog dialog(String title, LinearLayout body, String okText, String okStyle, Runnable ok) {
        LinearLayout slot = Ui.col();
        slot.setPadding(0, Ui.px(16), 0, 0);
        body.addView(slot);
        final Dialog d = panelDialog(title, body);
        slot.addView(dialogButtons(d, okText, okStyle, ok));
        d.show();
        return d;
    }

    static void askText(String title, String current, String hint, final TextCallback cb) {
        LinearLayout body = Ui.col();
        final EditText e = Ui.input(hint, current == null ? "" : current, false);
        body.addView(e);
        final Dialog[] ref = new Dialog[1];
        ref[0] = dialog(title, body, "确定", "acc", new Runnable() {
            @Override public void run() {
                String v = e.getText().toString().trim();
                if (v.isEmpty()) { toast("写个名字"); return; }
                ref[0].dismiss();
                cb.onText(v);
            }
        });
    }

    static void askNum(String title, String current, String hint, final TextCallback cb) {
        LinearLayout body = Ui.col();
        final EditText e = Ui.input(hint, current == null ? "" : current, true);
        body.addView(e);
        final Dialog[] ref = new Dialog[1];
        ref[0] = dialog(title, body, "确定", "acc", new Runnable() {
            @Override public void run() {
                String v = e.getText().toString().trim();
                if (v.isEmpty()) { toast("填个数字"); return; }
                ref[0].dismiss();
                cb.onText(v);
            }
        });
    }

    static void confirm(String title, String msg, final Runnable yes) {
        LinearLayout body = Ui.col();
        TextView t = Ui.tv(msg, Theme.S_BODY, Theme.TX2, Theme.W_REG);
        t.setLineSpacing(Ui.px(4), 1f);
        body.addView(t);
        final boolean danger = title.contains("删除") || title.contains("清空");
        final Dialog[] ref = new Dialog[1];
        ref[0] = dialog(title, body, danger ? "删除" : "确定", danger ? "danger" : "acc", new Runnable() {
            @Override public void run() {
                ref[0].dismiss();
                yes.run();
            }
        });
    }
    interface TextCallback { void onText(String s); }

    static void pickImage(int req) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.putExtra(Intent.EXTRA_LOCAL_ONLY, true);
        i.setType("image/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
        act.startActivityForResult(i, req);
    }
    static void pickFile(int req) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.putExtra(Intent.EXTRA_LOCAL_ONLY, true);
        i.setType("*/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
        act.startActivityForResult(i, req);
    }
    static void pickFont(int req) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.putExtra(Intent.EXTRA_LOCAL_ONLY, true);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "font/ttf", "font/otf", "application/x-font-ttf",
                "application/x-font-opentype", "application/font-sfnt", "application/octet-stream"
        });
        act.startActivityForResult(i, req);
    }
    static byte[] read(Uri uri) {
        try {
            InputStream in = act.getContentResolver().openInputStream(uri);
            if (in == null) return null;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[8192]; int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
            in.close(); return out.toByteArray();
        } catch (Exception e) { return null; }
    }
    static void saveBytes(Uri uri, byte[] data) {
        try {
            OutputStream out = act.getContentResolver().openOutputStream(uri);
            if (out == null) return;
            out.write(data); out.close();
        } catch (Exception ignored) {}
    }
    static String fileName(Uri uri) {
        String n = "", p = uri.getLastPathSegment();
        if (p != null) n = p.substring(p.lastIndexOf('/') + 1);
        return n;
    }
    static File cacheFile(String name, byte[] data) {
        try {
            File f = new File(act.getCacheDir(), name);
            FileOutputStream o = new FileOutputStream(f); o.write(data); o.close(); return f;
        } catch (Exception e) { return null; }
    }

    static void refresh() { if (act != null) act.refreshPages(); }

    // ---------------------------------------------------------------- 崩溃与异常

    /** 兜底：任何未捕获异常都写一份到「下载」目录，顺便记下崩在哪个页面。 */
    static void installCrashLog() {
        final Thread.UncaughtExceptionHandler def = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override public void uncaughtException(Thread t, Throwable e) {
                try { writeCrash(t.getName(), e); } catch (Throwable ignored) {}
                if (def != null) def.uncaughtException(t, e);
            }
        });
    }

    /** 返回写好的文件名（失败返回 null）。 */
    static String writeCrash(String thread, Throwable e) {
        try {
            java.io.StringWriter sw = new java.io.StringWriter();
            java.io.PrintWriter pw = new java.io.PrintWriter(sw);
            pw.println("time: " + new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
                    .format(new java.util.Date()));
            pw.println("thread: " + thread);
            pw.println("version: " + Store.appVersion() + " / tab=" + tab
                    + " / sheet=" + (sheetLayer != null && sheetLayer.getVisibility() == View.VISIBLE));
            pw.println("device: " + Build.MANUFACTURER + " " + Build.MODEL + " / Android "
                    + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")");
            pw.println();
            e.printStackTrace(pw);
            pw.flush();
            String text = sw.toString();
            String name = "FitLog-crash-" + System.currentTimeMillis() + ".txt";
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Downloads.DISPLAY_NAME, name);
            cv.put(MediaStore.Downloads.MIME_TYPE, "text/plain");
            cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            Uri uri = act.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            if (uri == null) throw new Exception("no uri");
            saveBytes(uri, text.getBytes("UTF-8"));
            return name;
        } catch (Throwable ex) {
            try {
                File f = new File(act.getExternalFilesDir(null), "crash-" + System.currentTimeMillis() + ".txt");
                FileOutputStream o = new FileOutputStream(f);
                o.write(("time: " + new java.util.Date() + "\nthread: " + thread + "\n\n").getBytes("UTF-8"));
                java.io.StringWriter sw = new java.io.StringWriter();
                e.printStackTrace(new java.io.PrintWriter(sw));
                o.write(sw.toString().getBytes("UTF-8"));
                o.close();
                return f.getName();
            } catch (Throwable ignored) { return null; }
        }
    }

    static void startRest(int sec) {
        restSec = sec; restTotal = sec;
        Store.setI("fitlog-rest-sec", sec);
        long startedAt = System.currentTimeMillis();
        restEnd = startedAt + sec * 1000L;
        Store.setL("rest_started_at", startedAt);
        Store.setL("rest_end_at", restEnd);
        Store.recordRestStart(sec, restLabel);
        syncRemind();
        Intent service = new Intent(act, RestService.class).putExtra("sec", sec);
        if (Build.VERSION.SDK_INT >= 26) act.startForegroundService(service);
        else act.startService(service);
        if (restTick != null) H.removeCallbacks(restTick);
        restTick = null;
        act.updateRestPill();
        vibe(8);
    }

    static void endRest(boolean done) {
        if (restTick != null) H.removeCallbacks(restTick);
        restTick = null; restEnd = 0;
        if (!done) RestService.cancel(act);
        act.updateRestPill();
        Store.setL("rest_end_at", 0);
        Store.recordRestEnd(done);
        if (done) toast("休息结束，开始下一组");
    }

    interface PageBuilder { View build(); }
}
