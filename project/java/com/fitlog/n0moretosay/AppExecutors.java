package com.fitlog.n0moretosay;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

final class AppExecutors {
    private static final ExecutorService IO = Executors.newFixedThreadPool(2, named("fitlog-io"));
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    static void io(Runnable task) {
        if (task != null) IO.execute(task);
    }

    static void main(Runnable task) {
        if (task != null) MAIN.post(task);
    }

    private static ThreadFactory named(String prefix) {
        AtomicInteger next = new AtomicInteger(1);
        return task -> {
            Thread thread = new Thread(task, prefix + "-" + next.getAndIncrement());
            thread.setPriority(Thread.NORM_PRIORITY - 1);
            return thread;
        };
    }

    private AppExecutors() {}
}
