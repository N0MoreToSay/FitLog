package com.fitlog.n0moretosay;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.widget.RemoteViews;

import com.fitlog.n0moretosay.TrainingProgress.Target;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 1.6.0：组间休息提醒放到系统前台服务里跑。
 * 网页里的 setInterval 在 App 退到后台 / 锁屏后会被系统冻结，这是「后台不提醒」的根因。
 * 这里用前台服务和局部唤醒锁持续计时，不使用系统闹钟。
 * 到点播放应用内提示音、满幅震动，并通知本机界面更新。
 */
public class RestService extends Service {
    public static final String ACTION_DONE = "com.fitlog.rest.DONE";
    public static final String ACTION_UPDATED = "com.fitlog.workout.UPDATED";
    private static final String ACTION_REFRESH = "com.fitlog.workout.REFRESH";
    private static final String ACTION_COMPLETE_SET = "com.fitlog.workout.COMPLETE_SET";
    private static final String ACTION_START_REST = "com.fitlog.workout.START_REST";
    private static final String ACTION_SKIP_REST = "com.fitlog.workout.SKIP_REST";
    private static final String ACTION_ADD_REST = "com.fitlog.workout.ADD_REST";
    private static final String CHANNEL = "fitlog_workout3";
    private static final String[] LEGACY_CHANNELS = {
            "fitlog_rest_done3", "fitlog_rest2", "fitlog_rest",
            "fitlog_workout2", "fitlog_rest_done2"
    };
    private static final int NOTI_ID = 1001;
    static boolean running = false;
    private static MediaPlayer activePlayer;
    private static AudioManager activeAudioManager;
    private static boolean activePrepared;
    private static boolean activeStartRequested;
    private static String activeBell;

    private final Handler h = new Handler(Looper.getMainLooper());
    private long endAt;
    private int totalSec;
    private int lastLeft = -1;
    private boolean done = false;
    private PowerManager.WakeLock wakeLock;
    private MediaPlayer keepAlivePlayer;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            long remainMs = endAt - SystemClock.elapsedRealtime();
            int left = remainMs <= 0 ? 0 : (int) Math.ceil(remainMs / 1000d);
            if (left != lastLeft) { lastLeft = left; notifyProgress(left); }
            if (left <= 0) { finish(); return; }
            h.postDelayed(this, 250);
        }
    };

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (Store.DATA == null) Store.init(getApplicationContext());
        String action = intent == null ? null : intent.getAction();
        if (ACTION_COMPLETE_SET.equals(action)) {
            boolean completed = completeCurrentSet();
            if (completed && Store.optOn("auto_rest")) {
                intent = new Intent().putExtra("sec", Store.i("fitlog-rest-sec", 90));
            } else {
                showWorkoutNotification();
                return START_STICKY;
            }
        } else if (ACTION_START_REST.equals(action)) {
            intent = new Intent().putExtra("sec", Store.i("fitlog-rest-sec", 90));
        } else if (ACTION_SKIP_REST.equals(action)) {
            clearRestState();
            showWorkoutNotification();
            sendBroadcast(new Intent(ACTION_UPDATED).setPackage(getPackageName()));
            return START_STICKY;
        } else if (ACTION_ADD_REST.equals(action)) {
            extendRest(30);
            return START_STICKY;
        } else if (ACTION_REFRESH.equals(action)) {
            long activeEnd = Store.l("rest_end_at", 0);
            if (activeEnd <= System.currentTimeMillis()) {
                showWorkoutNotification();
                return START_STICKY;
            }
        }
        long now = System.currentTimeMillis();
        SharedPreferences prefs = getSharedPreferences("fitlog", MODE_PRIVATE);
        long storedEnd = Store.l("rest_end_at", 0);
        if (storedEnd > 0 && storedEnd <= now) {
            long notifiedAt = Store.l("rest_done_at", 0);
            prefs.edit().remove("rest_end_at").apply();
            if (notifiedAt < storedEnd) {
                prefs.edit().putLong("rest_done_at", now).apply();
                remind(this);
                sendBroadcast(new Intent(ACTION_DONE).setPackage(getPackageName()));
            }
            if (Store.l("fitlog-start-at", 0) > 0) showWorkoutNotification();
            else stopSelf();
            return START_NOT_STICKY;
        }
        int restored = storedEnd > now ? (int) Math.ceil((storedEnd - now) / 1000d) : 0;
        /* 持久化的结束时间优先：服务被系统回收后按剩余时间恢复，不能从完整时长重来。 */
        int sec = restored > 0 ? restored
                : intent != null ? intent.getIntExtra("sec", 0) : 0;
        if (sec <= 0) {
            prefs.edit().remove("rest_end_at").remove("rest_started_at").apply();
            if (Store.l("fitlog-start-at", 0) > 0) showWorkoutNotification();
            else stopSelf();
            return START_NOT_STICKY;
        }
        totalSec = Math.max(5, Math.min(900, sec));
        if (restored <= 0) {
            long startedAt = System.currentTimeMillis();
            long finishAt = startedAt + totalSec * 1000L;
            prefs.edit().putLong("rest_started_at", startedAt)
                    .putLong("rest_end_at", finishAt).apply();
            App.restEnd = finishAt;
            App.restTotal = totalSec;
        }
        endAt = SystemClock.elapsedRealtime() + totalSec * 1000L;
        done = false;
        running = true;
        lastLeft = -1;
        createChannel();
        acquireWakeLock();
        startKeepAliveAudio();
        if (Store.b("remind_sound", true)) {
            preloadBell(this, Store.s("bell", "clear"));
        }
        startForeground(NOTI_ID, restNotification(totalSec));
        h.removeCallbacks(tick);
        h.post(tick);
        return START_REDELIVER_INTENT;
    }

    @Override
    public void onDestroy() {
        h.removeCallbacks(tick);
        running = false;
        releaseWakeLock();
        stopKeepAliveAudio();
        /* 主动结束休息时释放已预加载但尚未播放的音频资源。 */
        if (!done) releasePlayer();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    private void createChannel() {
        ensureChannel(this);
    }

    static void ensureChannel(Context context) {
        if (Build.VERSION.SDK_INT < 26) return;
        try {
            NotificationManager nm = (NotificationManager) context.getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) return;
            for (String legacy : LEGACY_CHANNELS) {
                if (nm.getNotificationChannel(legacy) != null) {
                    nm.deleteNotificationChannel(legacy);
                }
            }
            if (nm.getNotificationChannel(CHANNEL) != null) return;
            /* LOW：倒计时挂在通知栏里安静更新，不要每次休息都弹横幅遮住界面；
               结束时的响铃/震动由闹钟与前台服务自己负责。 */
            NotificationChannel c = new NotificationChannel(CHANNEL, "训练与组间休息", NotificationManager.IMPORTANCE_LOW);
            c.setDescription("锁屏显示当前训练组与休息倒计时");
            c.setShowBadge(false);
            c.setSound(null, null);
            c.enableVibration(false);
            c.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(c);
        } catch (Throwable ignored) {}
    }

    private void acquireWakeLock() {
        try {
            releaseWakeLock();
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm == null) return;
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FitLog:RestCountdown");
            wakeLock.setReferenceCounted(false);
            wakeLock.acquire(16 * 60 * 1000L);
        } catch (Throwable ignored) {}
    }

    private void releaseWakeLock() {
        try {
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        } catch (Throwable ignored) {}
        wakeLock = null;
    }

    private PendingIntent serviceAction(String action, int requestCode) {
        Intent intent = new Intent(this, RestService.class).setAction(action);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT
                | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        return PendingIntent.getService(this, requestCode, intent, flags);
    }

    private PendingIntent openAction(int requestCode) {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT
                | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        return PendingIntent.getActivity(this, requestCode, appOpenIntent(), flags);
    }

    private Intent appOpenIntent() {
        return new Intent(this, MainActivity.class)
                .setAction("com.fitlog.n0moretosay.OPEN_FROM_NOTIFICATION")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }

    private Notification.Builder baseNotification(String title, String text) {
        int flag = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent pi = PendingIntent.getActivity(this, 0, appOpenIntent(), flag);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(this, CHANNEL);
        else b = new Notification.Builder(this);
        return b.setSmallIcon(com.fitlog.n0moretosay.R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(pi);
    }

    private Notification restNotification(int left) {
        Target next = findCurrentTarget();
        String title = next == null ? "组间休息" : next.name;
        String text = "剩余 " + Math.max(0, left) + " 秒"
                + (next == null ? "\n无待完成组"
                : "\n下一" + (next.setIndex + 1) + "组  " + compactSetText(next));
        PendingIntent skip = serviceAction(ACTION_SKIP_REST, 12);
        PendingIntent add = serviceAction(ACTION_ADD_REST, 13);
        RemoteViews compact = compactView(title, text, "跳过", skip, "+30s", add);
        Notification publicVersion = baseNotification(title, text)
                .setStyle(new Notification.DecoratedCustomViewStyle())
                .setCustomContentView(compact)
                .setCustomBigContentView(compact)
                .build();
        return baseNotification(title, text)
                .setStyle(new Notification.DecoratedCustomViewStyle())
                .setCustomContentView(compact)
                .setCustomBigContentView(compact)
                .setPublicVersion(publicVersion)
                .build();
    }

    private Notification workoutNotification() {
        JSONArray exercises = Store.batchOf(Store.sessionToday(false));
        Target target = TrainingProgress.firstUnchecked(exercises);
        Target next = TrainingProgress.nextUnchecked(exercises, target);
        boolean hasSets = hasWorkoutSets();
        String title = target == null ? "训练进行中" : target.name;
        String text = target == null
                ? hasSets ? "全部训练组已完成" : "添加动作后可在锁屏直接记录"
                : "当前" + (target.setIndex + 1) + "组  " + compactSetText(target)
                + (next == null ? "" : "\n下一" + (next.setIndex + 1) + "组  "
                + (next.exerciseIndex == target.exerciseIndex ? "" : next.name + "  ") + compactSetText(next));
        PendingIntent complete = target == null
                ? openAction(10) : serviceAction(ACTION_COMPLETE_SET, 10);
        PendingIntent rest = serviceAction(ACTION_START_REST, 11);
        String primaryLabel = target == null ? "查看" : "完成";
        RemoteViews compact = compactView(title, text, primaryLabel, complete, "休息", rest);
        Notification.Builder publicBuilder = baseNotification(title, text)
                .setStyle(new Notification.DecoratedCustomViewStyle())
                .setCustomContentView(compact)
                .setCustomBigContentView(compact);
        Notification.Builder builder = baseNotification(title, text)
                .setStyle(new Notification.DecoratedCustomViewStyle())
                .setCustomContentView(compact)
                .setCustomBigContentView(compact);
        builder.setPublicVersion(publicBuilder.build());
        return builder.build();
    }

    private boolean hasWorkoutSets() {
        JSONArray exercises = Store.batchOf(Store.sessionToday(false));
        for (int i = 0; i < exercises.length(); i++) {
            JSONObject exercise = exercises.optJSONObject(i);
            JSONArray sets = exercise == null ? null : exercise.optJSONArray("sets");
            if (sets != null && sets.length() > 0) return true;
        }
        return false;
    }

    private RemoteViews compactView(String title, String text,
                                    String primaryLabel, PendingIntent primary,
                                    String secondaryLabel, PendingIntent secondary) {
        RemoteViews view = new RemoteViews(getPackageName(), R.layout.notification_workout_compact);
        view.setTextViewText(R.id.notification_title, title);
        view.setTextViewText(R.id.notification_text, text);
        view.setTextViewText(R.id.notification_primary, primaryLabel);
        view.setTextViewText(R.id.notification_secondary, secondaryLabel);
        view.setOnClickPendingIntent(R.id.notification_primary, primary);
        view.setOnClickPendingIntent(R.id.notification_secondary, secondary);
        return view;
    }

    private void notifyProgress(int left) {
        try {
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(
                    NOTI_ID, restNotification(left));
        } catch (Throwable ignored) {}
    }

    private void finish() {
        h.removeCallbacks(tick);
        if (!done) {
            done = true;
            getSharedPreferences("fitlog", MODE_PRIVATE).edit()
                    .putLong("rest_done_at", System.currentTimeMillis())
                    .remove("rest_end_at").apply();
            remind(this);
            sendBroadcast(new Intent(ACTION_DONE).setPackage(getPackageName()));
        }
        // The countdown disappears immediately at zero; keep the audio/wake resources alive
        // for a few more seconds without leaving a stale "0 秒" notification on screen.
        try { startForeground(NOTI_ID, workoutNotification()); } catch (Throwable ignored) {}
        /* 给息屏状态下的音频管线留出启动和播放时间；播放器还会独立持有唤醒锁。 */
        h.postDelayed(() -> {
            running = false;
            stopKeepAliveAudio();
            releaseWakeLock();
            if (Store.l("fitlog-start-at", 0) > 0) showWorkoutNotification();
            else {
                try { stopForeground(true); } catch (Throwable ignored) {}
                stopSelf();
            }
        }, 5000);
    }

    private void showWorkoutNotification() {
        clearRestRuntime();
        if (Store.l("fitlog-start-at", 0) <= 0) {
            try { stopForeground(true); } catch (Throwable ignored) {}
            stopSelf();
            return;
        }
        createChannel();
        running = true;
        startForeground(NOTI_ID, workoutNotification());
    }

    private void clearRestRuntime() {
        h.removeCallbacks(tick);
        done = false;
        endAt = 0;
        lastLeft = -1;
        stopKeepAliveAudio();
        releaseWakeLock();
    }

    private void clearRestState() {
        clearRestRuntime();
        getSharedPreferences("fitlog", MODE_PRIVATE).edit()
                .remove("rest_end_at").remove("rest_started_at").apply();
        App.restEnd = 0;
    }

    private void extendRest(int seconds) {
        long now = System.currentTimeMillis();
        long stored = Store.l("rest_end_at", 0);
        if (stored <= now) {
            showWorkoutNotification();
            return;
        }
        long next = stored + seconds * 1000L;
        Store.setL("rest_end_at", next);
        App.restEnd = next;
        endAt += seconds * 1000L;
        totalSec += seconds;
        notifyProgress((int) Math.ceil((next - now) / 1000d));
        sendBroadcast(new Intent(ACTION_UPDATED).setPackage(getPackageName()));
    }

    private Target findCurrentTarget() {
        return TrainingProgress.firstUnchecked(Store.batchOf(Store.sessionToday(false)));
    }

    private String compactSetText(Target target) {
        double weight = target.set.optDouble("weight", 0);
        int reps = (int) Math.round(target.set.optDouble("reps", 0));
        if (Store.isAssisted(target.name)) return "助力" + trim(weight) + "kg×" + reps;
        if (Store.isWeightedBodyweight(target.name)) return "负重" + trim(weight) + "kg×" + reps;
        if (Store.isBW(target.name)) return "自重×" + reps;
        return trim(weight) + "kg×" + reps;
    }

    private String trim(double value) {
        return Math.abs(value - Math.rint(value)) < 0.001
                ? String.valueOf((long) Math.rint(value))
                : String.format(java.util.Locale.US, "%.1f", value);
    }

    private boolean completeCurrentSet() {
        JSONArray exercises = Store.batchOf(Store.sessionToday(false));
        Target target = TrainingProgress.firstUnchecked(exercises);
        if (target == null) return false;
        Store.prepareExercise(target.exercise);
        TrainingProgress.setUnitDone(exercises, target, true);
        Store.setS("fitlog-rest-anchor-exercise-id", target.exercise.optString("id"));
        Store.setS("fitlog-rest-anchor-set-id", target.set.optString("id"));
        Store.save();
        sendBroadcast(new Intent(ACTION_UPDATED).setPackage(getPackageName()));
        remindTap();
        return true;
    }

    private void remindTap() {
        if (!Store.optOn("vib")) return;
        try {
            Vibrator vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vibrator == null) return;
            if (Build.VERSION.SDK_INT >= 26) vibrator.vibrate(VibrationEffect.createOneShot(35, 90));
            else vibrator.vibrate(35);
        } catch (Throwable ignored) {}
    }

    static void syncWorkout(Context context) {
        if (context == null || Store.l("fitlog-start-at", 0) <= 0) return;
        Intent intent = new Intent(context, RestService.class).setAction(ACTION_REFRESH);
        try {
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent);
            else context.startService(intent);
        } catch (Throwable ignored) {}
    }

    static void stopWorkout(Context context) {
        if (context == null) return;
        try {
            NotificationManager manager = (NotificationManager) context.getSystemService(NOTIFICATION_SERVICE);
            if (manager != null) manager.cancel(NOTI_ID);
        } catch (Throwable ignored) {}
        try { context.stopService(new Intent(context, RestService.class)); } catch (Throwable ignored) {}
    }

    /** 静音循环音频让系统持续保留应用的音频与 CPU 调度，不显示媒体控制卡。 */
    private void startKeepAliveAudio() {
        try {
            stopKeepAliveAudio();
            MediaPlayer player = new MediaPlayer();
            keepAlivePlayer = player;
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            player.setWakeMode(getApplicationContext(), PowerManager.PARTIAL_WAKE_LOCK);
            player.setDataSource(this, android.net.Uri.parse("android.resource://"
                    + getPackageName() + "/" + com.fitlog.n0moretosay.R.raw.minimal));
            player.setLooping(true);
            player.setVolume(0f, 0f);
            player.setOnPreparedListener(p -> {
                if (p == keepAlivePlayer) p.start();
            });
            player.setOnErrorListener((p, what, extra) -> {
                stopKeepAliveAudio();
                return true;
            });
            player.prepareAsync();
        } catch (Throwable ignored) { stopKeepAliveAudio(); }
    }

    private void stopKeepAliveAudio() {
        try {
            if (keepAlivePlayer != null) {
                keepAlivePlayer.setOnPreparedListener(null);
                keepAlivePlayer.setOnErrorListener(null);
                if (keepAlivePlayer.isPlaying()) keepAlivePlayer.stop();
                keepAlivePlayer.release();
            }
        } catch (Throwable ignored) {}
        keepAlivePlayer = null;
    }

    /** 到点提醒：音色 / 开关从 SharedPreferences 读，和页面里的设置保持一致 */
    static void remind(Context c) {
        boolean sound = Store.b("remind_sound", true);
        boolean vib = Store.b("remind_vib", true);
        String bell = Store.s("bell", "clear");
        if (sound) playBell(c, bell);
        if (vib) vibrate(c);
    }

    static int rawId(String name) {
        if ("clear".equals(name)) return com.fitlog.n0moretosay.R.raw.clear;
        if ("wood".equals(name)) return com.fitlog.n0moretosay.R.raw.wood;
        if ("warm".equals(name)) return com.fitlog.n0moretosay.R.raw.warm;
        if ("minimal".equals(name)) return com.fitlog.n0moretosay.R.raw.minimal;
        if ("chime".equals(name)) return com.fitlog.n0moretosay.R.raw.chime;
        if ("pulse".equals(name)) return com.fitlog.n0moretosay.R.raw.pulse;
        if ("soft".equals(name)) return com.fitlog.n0moretosay.R.raw.soft;
        return com.fitlog.n0moretosay.R.raw.bell;
    }

    private static synchronized void playBell(Context c, String name) {
        try {
            if (activePlayer == null || !name.equals(activeBell)) preloadBell(c, name);
            requestBellFocus(c);
            activeStartRequested = true;
            if (activePrepared && activePlayer != null) activePlayer.start();
        } catch (Throwable ignored) { releasePlayer(); }
    }

    /** 休息开始时就准备音频管线，避免深度息屏后临时创建播放器而延迟到亮屏才响。 */
    private static synchronized void preloadBell(Context c, String name) {
        try {
            releasePlayer();
            MediaPlayer mp = new MediaPlayer();
            activePlayer = mp;
            activeBell = name;
            activePrepared = false;
            activeStartRequested = false;
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
            mp.setWakeMode(c.getApplicationContext(), PowerManager.PARTIAL_WAKE_LOCK);
            mp.setDataSource(c, android.net.Uri.parse("android.resource://" + c.getPackageName() + "/" + rawId(name)));
            mp.setVolume(1.0f, 1.0f);
            mp.setOnCompletionListener(p -> releasePlayer());
            mp.setOnErrorListener((p, what, extra) -> { releasePlayer(); return true; });
            mp.setOnPreparedListener(p -> {
                synchronized (RestService.class) {
                    if (p != activePlayer) return;
                    activePrepared = true;
                    if (activeStartRequested) p.start();
                }
            });
            mp.prepareAsync();
        } catch (Throwable ignored) { releasePlayer(); }
    }

    private static void requestBellFocus(Context c) {
        activeAudioManager = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (activeAudioManager != null) {
            activeAudioManager.requestAudioFocus(null, AudioManager.STREAM_ALARM,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
        }
    }

    private static synchronized void releasePlayer() {
        try {
            if (activePlayer != null) {
                activePlayer.setOnCompletionListener(null);
                activePlayer.setOnErrorListener(null);
                activePlayer.release();
            }
        } catch (Throwable ignored) {}
        activePlayer = null;
        activePrepared = false;
        activeStartRequested = false;
        activeBell = null;
        try {
            if (activeAudioManager != null) activeAudioManager.abandonAudioFocus(null);
        } catch (Throwable ignored) {}
        activeAudioManager = null;
    }

    private static void vibrate(Context c) {
        try {
            Vibrator v = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null || !v.hasVibrator()) return;
            long[] p = {0, 220, 120, 220, 120, 320};
            if (Build.VERSION.SDK_INT >= 26) {
                int[] amp = new int[p.length];
                java.util.Arrays.fill(amp, 255);
                v.vibrate(VibrationEffect.createWaveform(p, amp, -1));
            } else {
                v.vibrate(p, -1);
            }
        } catch (Throwable ignored) {}
    }

    /** 页面主动取消休息时调用 */
    static void cancel(Context c) {
        running = false;
        if (Store.l("fitlog-start-at", 0) > 0) {
            Intent intent = new Intent(c, RestService.class).setAction(ACTION_SKIP_REST);
            try { c.startService(intent); } catch (Throwable ignored) {}
        } else stopWorkout(c);
    }
}
