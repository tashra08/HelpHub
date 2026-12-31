package com.helphub.java;

import android.app.Application;
import android.content.Context;

import com.helphub.java.util.AsyncUtil;

import org.osmdroid.config.Configuration;
import org.osmdroid.config.IConfigurationProvider;
import org.osmdroid.tileprovider.modules.SqlTileWriter;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class HelpHubApp extends Application {

    private static final Object OSM_LOCK = new Object();
    private static volatile boolean osmdroidReady = false;
    private static volatile boolean osmdroidLoading = false;
    private static final List<Runnable> pendingOsmCallbacks = new ArrayList<>();

    @Override
    public void onCreate() {
        super.onCreate();
        // Warm up osmdroid configuration off the main UI thread so cold startup never stalls.
        ensureOsmdroidConfigured(this, null);
    }

    public static boolean isOsmdroidReady() {
        return osmdroidReady;
    }

    /**
     * Loads osmdroid SharedPreferences and prepares tile cache directories/settings on a
     * background thread, then invokes onReady on the main thread. Safe to call concurrently.
     */
    public static void ensureOsmdroidConfigured(Context context, Runnable onReady) {
        if (osmdroidReady) {
            if (onReady != null) {
                AsyncUtil.postMain(onReady);
            }
            return;
        }

        final Context appContext = context.getApplicationContext();
        synchronized (OSM_LOCK) {
            if (osmdroidReady) {
                if (onReady != null) {
                    AsyncUtil.postMain(onReady);
                }
                return;
            }
            if (onReady != null) {
                pendingOsmCallbacks.add(onReady);
            }
            if (osmdroidLoading) {
                return;
            }
            osmdroidLoading = true;
        }

        AsyncUtil.runBackground(() -> {
            try {
                // Prevent heavy synchronous SQLite cleanup scans when opening maps
                SqlTileWriter.setCleanupOnStart(false);

                IConfigurationProvider config = Configuration.getInstance();
                config.load(
                        appContext,
                        appContext.getSharedPreferences("osmdroid_prefs", MODE_PRIVATE)
                );

                // Meaningful User-Agent accepted by OpenStreetMap tile servers
                String userAgent = "HelpHub/" + BuildConfig.VERSION_NAME
                        + " (" + appContext.getPackageName() + "; Android)";
                config.setUserAgentHttpHeader("User-Agent");
                config.setUserAgentValue(userAgent);
                config.setMapTileDownloaderFollowRedirects(true);

                File basePath = new File(appContext.getCacheDir(), "osmdroid");
                File tileCache = new File(basePath, "tiles");
                if (!tileCache.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    tileCache.mkdirs();
                }
                config.setOsmdroidBasePath(basePath);
                config.setOsmdroidTileCache(tileCache);

                // Conservative thread pools, queues, and GC pacing for smooth emulator & phone performance
                config.setTileDownloadThreads((short) 2);
                config.setTileFileSystemThreads((short) 2);
                config.setTileDownloadMaxQueueSize((short) 24);
                config.setTileFileSystemMaxQueueSize((short) 24);
                config.setCacheMapTileCount((short) 16);
                config.setCacheMapTileOvershoot((short) 8);

                config.setTileFileSystemCacheMaxBytes(50L * 1024L * 1024L);
                config.setTileFileSystemCacheTrimBytes(30L * 1024L * 1024L);
                config.setTileGCFrequencyInMillis(30_000L);
                config.setTileGCBulkSize(10);
                config.setTileGCBulkPauseInMillis(500L);
                // Keep cached tiles valid for 7 days to reduce repeated network fetches
                config.setExpirationExtendedDuration(7L * 24L * 60L * 60L * 1000L);
            } catch (Exception ignored) {
                // Fall back to osmdroid defaults if storage probing fails
            } finally {
                List<Runnable> callbacks;
                synchronized (OSM_LOCK) {
                    osmdroidReady = true;
                    osmdroidLoading = false;
                    callbacks = new ArrayList<>(pendingOsmCallbacks);
                    pendingOsmCallbacks.clear();
                }
                for (Runnable cb : callbacks) {
                    AsyncUtil.postMain(cb);
                }
            }
        });
    }
}
