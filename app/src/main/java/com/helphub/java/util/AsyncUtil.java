package com.helphub.java.util;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Shared background executor and main-thread poster so disk I/O, GPS binder calls,
 * JSON/filter processing, and osmdroid setup never block the UI thread.
 */
public final class AsyncUtil {

    private static final ExecutorService IO_EXECUTOR = Executors.newFixedThreadPool(4);
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private AsyncUtil() {}

    public static void runBackground(Runnable task) {
        IO_EXECUTOR.execute(task);
    }

    public static void postMain(Runnable task) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            task.run();
        } else {
            MAIN_HANDLER.post(task);
        }
    }

    public static void postMainDelayed(Runnable task, long delayMs) {
        MAIN_HANDLER.postDelayed(task, delayMs);
    }
}
