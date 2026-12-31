package com.helphub.java.util;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.helphub.java.HelpHubApp;

import org.osmdroid.config.Configuration;
import org.osmdroid.config.IConfigurationProvider;
import org.osmdroid.tileprovider.MapTileProviderBasic;
import org.osmdroid.tileprovider.modules.CantContinueException;
import org.osmdroid.tileprovider.modules.IFilesystemCache;
import org.osmdroid.tileprovider.modules.INetworkAvailablityCheck;
import org.osmdroid.tileprovider.modules.MapTileDownloader;
import org.osmdroid.tileprovider.modules.NetworkAvailabliltyCheck;
import org.osmdroid.tileprovider.modules.SqlTileWriter;
import org.osmdroid.tileprovider.modules.TileDownloader;
import org.osmdroid.tileprovider.tilesource.ITileSource;
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.tileprovider.tilesource.TileSourcePolicy;
import org.osmdroid.tileprovider.util.Counters;
import org.osmdroid.tileprovider.util.SimpleRegisterReceiver;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.util.MapTileIndex;
import org.osmdroid.views.MapView;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Off-thread osmdroid MapTileProvider builder and OkHttp-backed TileDownloader.
 *
 * osmdroid 6.1.20's default TileDownloader uses HttpURLConnection without connect/read timeouts,
 * and inflating <org.osmdroid.views.MapView> in XML opens SqlTileWriter on the main UI thread.
 * This helper avoids both ANR causes.
 */
public final class OsmTileHelper {

    private static final String TAG = "OsmTileHelper";

    public interface TileProviderCallback {
        void onReady(MapTileProviderBasic provider);
    }

    private static volatile OkHttpClient tileHttpClient;

    private OsmTileHelper() {}

    private static OkHttpClient getTileHttpClient() {
        if (tileHttpClient == null) {
            synchronized (OsmTileHelper.class) {
                if (tileHttpClient == null) {
                    tileHttpClient = new OkHttpClient.Builder()
                            .connectTimeout(8, TimeUnit.SECONDS)
                            .readTimeout(10, TimeUnit.SECONDS)
                            .writeTimeout(8, TimeUnit.SECONDS)
                            .callTimeout(12, TimeUnit.SECONDS)
                            .followRedirects(true)
                            .followSslRedirects(true)
                            .retryOnConnectionFailure(false)
                            .build();
                }
            }
        }
        return tileHttpClient;
    }

    /**
     * Ensures osmdroid Configuration, cache directories, SqlTileWriter, and MapTileProviderBasic
     * are all initialized off the main thread, then delivers the ready provider on the main thread.
     */
    public static void prepareTileProviderAsync(Context context, TileProviderCallback callback) {
        final Context appContext = context.getApplicationContext();
        HelpHubApp.ensureOsmdroidConfigured(appContext, () ->
                AsyncUtil.runBackground(() -> {
                    IFilesystemCache tileWriter = null;
                    try {
                        SqlTileWriter.setCleanupOnStart(false);
                        tileWriter = new SqlTileWriter();
                    } catch (Exception e) {
                        Log.w(TAG, "SqlTileWriter init failed, using default cache: " + e.getMessage());
                    }

                    final MapTileProviderBasic provider = new HelpHubTileProvider(
                            appContext,
                            TileSourceFactory.MAPNIK,
                            tileWriter
                    );

                    AsyncUtil.postMain(() -> callback.onReady(provider));
                })
        );
    }

    /**
     * MapTileProviderBasic subclass that installs our timeout-safe OkHttpTileDownloader.
     */
    private static final class HelpHubTileProvider extends MapTileProviderBasic {

        HelpHubTileProvider(Context appContext, ITileSource tileSource, IFilesystemCache tileWriter) {
            super(new SimpleRegisterReceiver(appContext),
                    new NetworkAvailabliltyCheck(appContext),
                    tileSource,
                    appContext,
                    tileWriter);
        }

        @Override
        protected MapTileDownloader createDownloaderProvider(INetworkAvailablityCheck networkCheck,
                                                             ITileSource tileSource) {
            MapTileDownloader downloader = new MapTileDownloader(tileSource, tileWriter, networkCheck);
            downloader.setTileDownloader(new OkHttpTileDownloader(getTileHttpClient()));
            return downloader;
        }
    }

    /**
     * TileDownloader implementation backed by OkHttp with strict connect/read/call timeouts
     * and a meaningful User-Agent header.
     */
    private static final class OkHttpTileDownloader extends TileDownloader {

        private final OkHttpClient client;

        OkHttpTileDownloader(OkHttpClient client) {
            this.client = client;
        }

        @Override
        public Drawable downloadTile(long mapTileIndex,
                                     int redirectCount,
                                     String targetUrl,
                                     IFilesystemCache filesystemCache,
                                     OnlineTileSourceBase tileSource) throws CantContinueException {
            if (targetUrl == null || targetUrl.isEmpty() || redirectCount > 3) {
                return null;
            }

            IConfigurationProvider config = Configuration.getInstance();
            TileSourcePolicy policy = tileSource.getTileSourcePolicy();
            String userAgent = policy.normalizesUserAgent()
                    ? config.getNormalizedUserAgent()
                    : config.getUserAgentValue();
            if (userAgent == null || userAgent.trim().isEmpty()) {
                userAgent = "HelpHub/1.0.0 (com.helphub.java; Android)";
            }
            if (!policy.acceptsUserAgent(userAgent)) {
                Log.e(TAG, "Tile source rejected user agent: " + userAgent);
                return null;
            }

            Request.Builder reqBuilder = new Request.Builder()
                    .url(targetUrl)
                    .header(config.getUserAgentHttpHeader(), userAgent);

            Map<String, String> extraHeaders = config.getAdditionalHttpRequestProperties();
            if (extraHeaders != null) {
                for (Map.Entry<String, String> entry : extraHeaders.entrySet()) {
                    if (entry.getKey() != null && entry.getValue() != null) {
                        reqBuilder.header(entry.getKey(), entry.getValue());
                    }
                }
            }

            try (Response response = client.newCall(reqBuilder.build()).execute()) {
                if (!response.isSuccessful()) {
                    Counters.tileDownloadErrors++;
                    if (config.isDebugMode()) {
                        Log.w(TAG, "Tile HTTP " + response.code() + " for "
                                + MapTileIndex.toString(mapTileIndex));
                    }
                    return null;
                }

                ResponseBody body = response.body();
                if (body == null) {
                    return null;
                }

                byte[] data = body.bytes();
                if (data.length == 0) {
                    return null;
                }

                String expiresHeader = response.header("Expires");
                String cacheControlHeader = response.header("Cache-Control");
                long expirationTime = computeExpirationTime(
                        expiresHeader, cacheControlHeader, System.currentTimeMillis());

                if (filesystemCache != null) {
                    try (InputStream saveStream = new ByteArrayInputStream(data)) {
                        filesystemCache.saveFile(tileSource, mapTileIndex, saveStream, expirationTime);
                    } catch (Exception e) {
                        Log.w(TAG, "Tile cache write failed: " + e.getMessage());
                    }
                }

                try (InputStream decodeStream = new ByteArrayInputStream(data)) {
                    return tileSource.getDrawable(decodeStream);
                }
            } catch (Exception e) {
                Counters.tileDownloadErrors++;
                if (config.isDebugMode()) {
                    Log.w(TAG, "Tile download timeout/error for "
                            + MapTileIndex.toString(mapTileIndex) + ": " + e.getMessage());
                }
                return null;
            }
        }
    }

    /**
     * O(1) Web-Mercator bounding-box fit computed directly from GeoPoints.
     * Avoids both osmdroid 6.1.20's zoomToBoundingBox() infinite-loop ANR and
     * BoundingBox.increaseByScale() longitude wrap bug on single/identical points.
     */
    public static void fitPointsSafely(MapView mapView, java.util.List<GeoPoint> points,
                                       double scalePadding, int paddingPx) {
        if (mapView == null || points == null || points.isEmpty()) return;

        double minLat = Double.POSITIVE_INFINITY;
        double maxLat = Double.NEGATIVE_INFINITY;
        double minLon = Double.POSITIVE_INFINITY;
        double maxLon = Double.NEGATIVE_INFINITY;
        for (GeoPoint p : points) {
            if (p == null) continue;
            minLat = Math.min(minLat, p.getLatitude());
            maxLat = Math.max(maxLat, p.getLatitude());
            minLon = Math.min(minLon, p.getLongitude());
            maxLon = Math.max(maxLon, p.getLongitude());
        }
        if (Double.isInfinite(minLat) || Double.isInfinite(minLon)) return;

        minLat = Math.max(-85.0, Math.min(85.0, minLat));
        maxLat = Math.max(-85.0, Math.min(85.0, maxLat));

        double centerLat = (minLat + maxLat) * 0.5;
        double centerLon = (minLon + maxLon) * 0.5;
        GeoPoint center = new GeoPoint(centerLat, centerLon);

        double latSpan = Math.abs(maxLat - minLat);
        double lonSpan = Math.abs(maxLon - minLon);

        if (latSpan < 0.0005 && lonSpan < 0.0005) {
            mapView.getController().setZoom(15.5);
            mapView.getController().setCenter(center);
            return;
        }

        double paddedLatSpan = latSpan * Math.max(1.0, scalePadding);
        double paddedLonSpan = lonSpan * Math.max(1.0, scalePadding);
        BoundingBox safeBox = new BoundingBox(
                Math.min(85.0, centerLat + paddedLatSpan * 0.5),
                Math.min(180.0, centerLon + paddedLonSpan * 0.5),
                Math.max(-85.0, centerLat - paddedLatSpan * 0.5),
                Math.max(-180.0, centerLon - paddedLonSpan * 0.5)
        );
        fitBoundsSafely(mapView, safeBox, paddingPx);
    }

    /**
     * O(1) Web-Mercator bounding-box fit that avoids osmdroid 6.1.20's zoomToBoundingBox()
     * infinite-loop ANR inside Projection.getCloserPixel() when called before layout or with
     * tight/zero-width bounds.
     */
    public static void fitBoundsSafely(MapView mapView, BoundingBox box, int paddingPx) {
        if (mapView == null || box == null) return;

        double latNorth = Math.max(-85.0, Math.min(85.0, box.getLatNorth()));
        double latSouth = Math.max(-85.0, Math.min(85.0, box.getLatSouth()));
        double lonEast = box.getLonEast();
        double lonWest = box.getLonWest();

        double centerLat = (latNorth + latSouth) * 0.5;
        double centerLon = (lonEast + lonWest) * 0.5;
        GeoPoint center = new GeoPoint(centerLat, centerLon);

        double latSpan = Math.abs(latNorth - latSouth);
        double lonSpan = Math.abs(lonEast - lonWest);

        // If points are identical or nearly identical, zoom directly to street level
        if (latSpan < 0.0005 && lonSpan < 0.0005) {
            mapView.getController().setZoom(15.5);
            mapView.getController().setCenter(center);
            return;
        }

        int viewW = mapView.getWidth();
        int viewH = mapView.getHeight();
        if (viewW <= paddingPx * 2 || viewH <= paddingPx * 2) {
            // Fall back to safe approximate screen dimensions (never loop or wait indefinitely)
            viewW = mapView.getResources().getDisplayMetrics().widthPixels;
            viewH = (int) (mapView.getResources().getDisplayMetrics().heightPixels * 0.65f);
        }

        int usableW = Math.max(128, viewW - paddingPx * 2);
        int usableH = Math.max(128, viewH - paddingPx * 2);

        double lonFraction = Math.max(1e-6, lonSpan / 360.0);
        double latRadN = Math.toRadians(latNorth);
        double latRadS = Math.toRadians(latSouth);
        double mercN = Math.log(Math.tan(Math.PI / 4.0 + latRadN / 2.0));
        double mercS = Math.log(Math.tan(Math.PI / 4.0 + latRadS / 2.0));
        double latFraction = Math.max(1e-6, Math.abs(mercN - mercS) / (2.0 * Math.PI));

        double tileSize = 256.0;
        double zoomX = Math.log(usableW / (tileSize * lonFraction)) / Math.log(2.0);
        double zoomY = Math.log(usableH / (tileSize * latFraction)) / Math.log(2.0);
        double zoom = Math.min(zoomX, zoomY);
        zoom = Math.max(6.0, Math.min(16.5, zoom));

        mapView.getController().setZoom(zoom);
        mapView.getController().setCenter(center);
    }

    /**
     * Quick check to avoid blocking if a tile source fails on offline devices.
     */
    public static int resolveColor(Context context, int colorRes) {
        return ContextCompat.getColor(context, colorRes);
    }
}
