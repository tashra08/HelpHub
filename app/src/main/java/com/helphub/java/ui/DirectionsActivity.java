package com.helphub.java.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.helphub.java.R;
import com.helphub.java.data.AppState;
import com.helphub.java.util.AsyncUtil;
import com.helphub.java.util.DistanceUtil;
import com.helphub.java.util.IntentUtil;
import com.helphub.java.util.OsmTileHelper;

import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polyline;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * In-app OpenStreetMap Directions screen.
 * Avoids launching external Google Maps (which can ANR on low-memory/API 37 emulators)
 * while still giving users a live road route via free OSRM + optional browser/external launch.
 */
public class DirectionsActivity extends AppCompatActivity {

    public static final String EXTRA_DEST_LAT = "dest_lat";
    public static final String EXTRA_DEST_LNG = "dest_lng";
    public static final String EXTRA_DEST_LABEL = "dest_label";

    private static volatile OkHttpClient routeClient;

    private FrameLayout mapContainer;
    private MapView mapView;
    private TextView tvStatus;
    private TextView tvMetrics;
    private ProgressBar progressBar;

    private double originLat;
    private double originLng;
    private double destLat;
    private double destLng;
    private String destLabel;

    private Call routeCall;
    private boolean mapInitialized = false;
    private List<GeoPoint> pendingRoutePoints;
    private boolean routeWasFallback = false;

    public static void start(Context context, double destLat, double destLng, String label) {
        Intent intent = new Intent(context, DirectionsActivity.class);
        intent.putExtra(EXTRA_DEST_LAT, destLat);
        intent.putExtra(EXTRA_DEST_LNG, destLng);
        intent.putExtra(EXTRA_DEST_LABEL, label != null ? label : "Destination");
        context.startActivity(intent);
    }

    private static OkHttpClient getRouteClient() {
        if (routeClient == null) {
            synchronized (DirectionsActivity.class) {
                if (routeClient == null) {
                    routeClient = new OkHttpClient.Builder()
                            .connectTimeout(7, TimeUnit.SECONDS)
                            .readTimeout(9, TimeUnit.SECONDS)
                            .callTimeout(10, TimeUnit.SECONDS)
                            .build();
                }
            }
        }
        return routeClient;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_directions);

        MaterialToolbar toolbar = findViewById(R.id.toolbar_directions);
        toolbar.setNavigationOnClickListener(v -> finish());

        mapContainer = findViewById(R.id.directions_map_container);
        tvStatus = findViewById(R.id.tv_route_status);
        tvMetrics = findViewById(R.id.tv_dir_metrics);
        progressBar = findViewById(R.id.progress_route);

        AppState state = AppState.getInstance();
        state.init(this);

        originLat = state.getReferenceLat();
        originLng = state.getReferenceLng();
        destLat = getIntent().getDoubleExtra(EXTRA_DEST_LAT, originLat);
        destLng = getIntent().getDoubleExtra(EXTRA_DEST_LNG, originLng);
        destLabel = getIntent().getStringExtra(EXTRA_DEST_LABEL);
        if (destLabel == null || destLabel.isEmpty()) destLabel = "Destination";

        TextView tvDest = findViewById(R.id.tv_dir_dest_name);
        tvDest.setText(destLabel);

        TextView tvOrigin = findViewById(R.id.tv_dir_origin);
        String originName = state.isUsingGps() ? "Your GPS location" : state.getLocationSummary();
        tvOrigin.setText("From: " + originName);

        double straightKm = DistanceUtil.haversineKm(originLat, originLng, destLat, destLng);
        tvMetrics.setText("≈ " + DistanceUtil.formatDistance(straightKm) + " away");

        findViewById(R.id.btn_dir_browser).setOnClickListener(v ->
                IntentUtil.openOsmDirectionsInBrowser(this, originLat, originLng, destLat, destLng));
        findViewById(R.id.btn_dir_external).setOnClickListener(v ->
                IntentUtil.openExternalMapApp(this, destLat, destLng, destLabel));

        // Fetch free OSRM route in parallel with off-thread osmdroid + SqlTileWriter setup
        fetchRouteAsync();

        OsmTileHelper.prepareTileProviderAsync(this, provider -> {
            if (isFinishing() || isDestroyed() || mapContainer == null) {
                provider.detach();
                return;
            }
            MapView mv = new MapView(this, provider);
            mv.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            mv.setTileSource(TileSourceFactory.MAPNIK);
            mv.setMultiTouchControls(true);
            mv.setTilesScaledToDpi(true);

            mapContainer.removeAllViews();
            mapContainer.addView(mv);
            mapView = mv;
            mapInitialized = true;
            mapView.onResume();

            if (pendingRoutePoints != null) {
                drawRoute(pendingRoutePoints, routeWasFallback);
            } else {
                List<GeoPoint> initial = new ArrayList<>();
                initial.add(new GeoPoint(originLat, originLng));
                initial.add(new GeoPoint(destLat, destLng));
                drawRoute(initial, true);
            }
        });
    }

    private void fetchRouteAsync() {
        String url = String.format(Locale.US,
                "https://router.project-osrm.org/route/v1/driving/%f,%f;%f,%f?overview=full&geometries=geojson",
                originLng, originLat, destLng, destLat);

        Request req = new Request.Builder()
                .url(url)
                .header("User-Agent", "HelpHub/1.0.0 (com.helphub.java; Android)")
                .build();

        routeCall = getRouteClient().newCall(req);
        routeCall.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (call.isCanceled()) return;
                useFallbackLine("Showing direct path (road routing unavailable)");
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                try (Response res = response) {
                    if (call.isCanceled()) return;
                    if (!res.isSuccessful() || res.body() == null) {
                        useFallbackLine("Showing direct path");
                        return;
                    }
                    String body = res.body().string();
                    JsonObject root = JsonParser.parseString(body).getAsJsonObject();
                    JsonArray routes = root.getAsJsonArray("routes");
                    if (routes == null || routes.size() == 0) {
                        useFallbackLine("Showing direct path");
                        return;
                    }
                    JsonObject route = routes.get(0).getAsJsonObject();
                    double distanceMeters = route.get("distance").getAsDouble();
                    double durationSec = route.get("duration").getAsDouble();

                    JsonArray coords = route.getAsJsonObject("geometry").getAsJsonArray("coordinates");
                    List<GeoPoint> points = new ArrayList<>(coords.size());
                    for (int i = 0; i < coords.size(); i++) {
                        JsonArray pair = coords.get(i).getAsJsonArray();
                        points.add(new GeoPoint(pair.get(1).getAsDouble(), pair.get(0).getAsDouble()));
                    }

                    final String metricText = String.format(Locale.US, "%s · %d min drive",
                            DistanceUtil.formatDistance(distanceMeters / 1000.0),
                            Math.max(1, (int) Math.round(durationSec / 60.0)));

                    AsyncUtil.postMain(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        progressBar.setVisibility(View.GONE);
                        tvMetrics.setText(metricText);
                        tvStatus.setText("OpenStreetMap route ready");
                        pendingRoutePoints = points;
                        routeWasFallback = false;
                        if (mapInitialized && mapView != null) {
                            drawRoute(points, false);
                        }
                    });
                } catch (Exception e) {
                    if (!call.isCanceled()) {
                        useFallbackLine("Showing direct path");
                    }
                }
            }
        });
    }

    private void useFallbackLine(String statusText) {
        List<GeoPoint> fallback = new ArrayList<>();
        fallback.add(new GeoPoint(originLat, originLng));
        fallback.add(new GeoPoint(destLat, destLng));
        AsyncUtil.postMain(() -> {
            if (isFinishing() || isDestroyed()) return;
            progressBar.setVisibility(View.GONE);
            tvStatus.setText(statusText);
            pendingRoutePoints = fallback;
            routeWasFallback = true;
            if (mapInitialized && mapView != null) {
                drawRoute(fallback, true);
            }
        });
    }

    private void drawRoute(List<GeoPoint> routePoints, boolean isFallback) {
        if (mapView == null || isFinishing() || isDestroyed()) return;

        mapView.getOverlays().clear();

        Polyline line = new Polyline(mapView);
        line.setPoints(routePoints);
        line.getOutlinePaint().setColor(isFallback
                ? Color.parseColor("#64748B")
                : Color.parseColor("#2563EB"));
        line.getOutlinePaint().setStrokeWidth(isFallback ? 7f : 11f);
        mapView.getOverlays().add(line);

        GeoPoint start = new GeoPoint(originLat, originLng);
        GeoPoint end = new GeoPoint(destLat, destLng);

        Marker startMarker = new Marker(mapView);
        startMarker.setPosition(start);
        startMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER);
        startMarker.setTitle(AppState.getInstance().isUsingGps() ? "Your Location" : "Start Area");
        Drawable startPin = ContextCompat.getDrawable(this, R.drawable.ic_gps);
        if (startPin != null) {
            Drawable wrapped = DrawableCompat.wrap(startPin.mutate());
            DrawableCompat.setTint(wrapped, Color.parseColor("#2563EB"));
            startMarker.setIcon(wrapped);
        }
        mapView.getOverlays().add(startMarker);

        Marker endMarker = new Marker(mapView);
        endMarker.setPosition(end);
        endMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
        endMarker.setTitle(destLabel);
        Drawable endPin = ContextCompat.getDrawable(this, R.drawable.ic_service_generic);
        if (endPin != null) {
            Drawable wrapped = DrawableCompat.wrap(endPin.mutate());
            DrawableCompat.setTint(wrapped, ContextCompat.getColor(this, R.color.primary));
            endMarker.setIcon(wrapped);
        }
        mapView.getOverlays().add(endMarker);

        OsmTileHelper.fitPointsSafely(mapView, routePoints, 1.3, 90);

        endMarker.showInfoWindow();
        mapView.invalidate();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mapView != null && mapInitialized) mapView.onResume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (mapView != null && mapInitialized) mapView.onPause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (routeCall != null && !routeCall.isCanceled()) {
            routeCall.cancel();
        }
        if (mapView != null) {
            mapView.onDetach();
            mapView = null;
        }
        if (mapContainer != null) {
            mapContainer.removeAllViews();
            mapContainer = null;
        }
        mapInitialized = false;
    }
}
