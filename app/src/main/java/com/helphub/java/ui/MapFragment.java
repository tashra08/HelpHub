package com.helphub.java.ui;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.location.Location;
import android.location.LocationManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.helphub.java.R;
import com.helphub.java.data.AppState;
import com.helphub.java.data.SupabaseRepository;
import com.helphub.java.model.ServiceItem;
import com.helphub.java.util.AsyncUtil;
import com.helphub.java.util.CategoryUtil;
import com.helphub.java.util.DistanceUtil;
import com.helphub.java.util.IntentUtil;
import com.helphub.java.util.OsmTileHelper;

import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Overlay;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import okhttp3.Call;

public class MapFragment extends Fragment implements AppState.Listener {

    private static final int MARKER_BATCH_SIZE = 25;

    private FrameLayout mapContainer;
    private MapView mapView;
    private ChipGroup chipGroup;
    private TextView tvStatus;
    private FloatingActionButton fabGps;
    private MaterialCardView cardPreview;
    private FrameLayout previewIconBg;
    private ImageView ivPreviewIcon;
    private TextView tvPreviewName;
    private TextView tvPreviewMeta;

    private String selectedCategory = "ALL";
    private boolean showAllBangladesh = true;
    private boolean mapInitialized = false;
    private boolean dirtyWhenShown = false;
    private boolean servicesLoadedOnce = false;
    private ServiceItem selectedService;
    private final List<ServiceItem> mapServices = new ArrayList<>();
    private final Map<String, Drawable> pinIconCache = new HashMap<>();
    private Drawable myLocationIcon;
    private Call activeCall;
    private int renderGeneration = 0;

    private final ActivityResultLauncher<String[]> locationPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                Boolean fine = result.getOrDefault(Manifest.permission.ACCESS_FINE_LOCATION, false);
                Boolean coarse = result.getOrDefault(Manifest.permission.ACCESS_COARSE_LOCATION, false);
                if (Boolean.TRUE.equals(fine) || Boolean.TRUE.equals(coarse)) {
                    centerOnGpsAsync();
                } else if (isAdded()) {
                    Toast.makeText(requireContext(), "Location permission denied.", Toast.LENGTH_SHORT).show();
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_map, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        mapContainer = view.findViewById(R.id.osm_map_container);
        chipGroup = view.findViewById(R.id.chip_group_map_categories);
        tvStatus = view.findViewById(R.id.tv_map_status);
        fabGps = view.findViewById(R.id.fab_map_gps);
        cardPreview = view.findViewById(R.id.card_map_preview);
        previewIconBg = view.findViewById(R.id.map_preview_icon_bg);
        ivPreviewIcon = view.findViewById(R.id.iv_map_preview_icon);
        tvPreviewName = view.findViewById(R.id.tv_map_preview_name);
        tvPreviewMeta = view.findViewById(R.id.tv_map_preview_meta);

        fabGps.setOnClickListener(v -> requestGpsAndCenter());
        view.findViewById(R.id.fab_map_show_all).setOnClickListener(v -> {
            showAllBangladesh = !showAllBangladesh;
            loadMapServices();
        });

        view.findViewById(R.id.btn_map_preview_close).setOnClickListener(v -> cardPreview.setVisibility(View.GONE));
        view.findViewById(R.id.btn_map_call).setOnClickListener(v -> {
            if (selectedService != null) {
                IntentUtil.dialPhone(requireContext(), selectedService.getPrimaryPhone());
            }
        });
        view.findViewById(R.id.btn_map_directions).setOnClickListener(v -> {
            if (selectedService != null && selectedService.hasCoordinates()) {
                IntentUtil.openDirections(requireContext(),
                        selectedService.latitude,
                        selectedService.longitude,
                        selectedService.getName(AppState.getInstance().isBangla()));
            }
        });
        view.findViewById(R.id.btn_map_details).setOnClickListener(v -> {
            if (selectedService != null) {
                ServiceDetailActivity.start(requireContext(), selectedService);
            }
        });

        buildCategoryChips();
        AppState.getInstance().addListener(this);

        tvStatus.setText("Initializing OpenStreetMap…");

        // Kick off Supabase fetch in parallel with off-thread osmdroid + SqlTileWriter setup
        loadMapServices();

        OsmTileHelper.prepareTileProviderAsync(requireContext(), provider -> {
            if (!isAdded() || mapContainer == null) {
                provider.detach();
                return;
            }

            MapView mv = new MapView(requireContext(), provider);
            mv.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            mv.setTileSource(TileSourceFactory.MAPNIK);
            mv.setMultiTouchControls(true);
            mv.setTilesScaledToDpi(true);
            mv.getController().setZoom(13.5);
            mv.getController().setCenter(new GeoPoint(
                    AppState.getInstance().getReferenceLat(),
                    AppState.getInstance().getReferenceLng()));

            mapContainer.removeAllViews();
            mapContainer.addView(mv);
            mapView = mv;
            mapInitialized = true;

            if (!isHidden()) {
                mapView.onResume();
            }

            if (servicesLoadedOnce) {
                renderMarkersBatchedAsync();
            }
        });
    }

    private void buildCategoryChips() {
        chipGroup.removeAllViews();
        boolean bangla = AppState.getInstance().isBangla();
        for (String cat : CategoryUtil.ALL_CATEGORIES) {
            Chip chip = new Chip(requireContext());
            chip.setText(CategoryUtil.getDisplayName(cat, bangla));
            chip.setTag(cat);
            chip.setCheckable(true);
            chip.setChecked(cat.equals(selectedCategory));
            chip.setChipBackgroundColorResource(R.color.chip_bg_selector);
            chip.setTextColor(requireContext().getColorStateList(R.color.chip_text_selector));
            chip.setChipStrokeColorResource(R.color.chip_stroke_selector);
            chip.setChipStrokeWidth(2f);
            chip.setElevation(2f);
            chip.setCheckedIconVisible(false);
            chip.setOnClickListener(v -> {
                selectedCategory = cat;
                cardPreview.setVisibility(View.GONE);
                loadMapServices();
            });
            chipGroup.addView(chip);
        }
    }

    private Drawable getPinDrawable(String category) {
        String key = category != null ? category.toUpperCase() : "DEFAULT";
        Drawable cached = pinIconCache.get(key);
        if (cached != null) return cached;

        Drawable base = ContextCompat.getDrawable(requireContext(), R.drawable.ic_service_generic);
        if (base != null) {
            Drawable wrapped = DrawableCompat.wrap(base.mutate());
            DrawableCompat.setTint(wrapped, CategoryUtil.getColor(category));
            pinIconCache.put(key, wrapped);
            return wrapped;
        }
        return null;
    }

    private Drawable getMyLocationDrawable() {
        if (myLocationIcon != null) return myLocationIcon;
        Drawable base = ContextCompat.getDrawable(requireContext(), R.drawable.ic_gps);
        if (base != null) {
            Drawable wrapped = DrawableCompat.wrap(base.mutate());
            DrawableCompat.setTint(wrapped, Color.parseColor("#2563EB"));
            myLocationIcon = wrapped;
        }
        return myLocationIcon;
    }

    private void loadMapServices() {
        if (!isAdded()) return;
        SupabaseRepository.cancelQuietly(activeCall);
        tvStatus.setText("Loading OpenStreetMap pins…");
        AppState state = AppState.getInstance();

        activeCall = SupabaseRepository.getInstance().fetchServices(
                state.getDivisionId(),
                state.getDistrictId(),
                state.getUpazilaId(),
                selectedCategory,
                "",
                null,
                showAllBangladesh,
                state.getReferenceLat(),
                state.getReferenceLng(),
                true,
                new SupabaseRepository.Callback<List<ServiceItem>>() {
                    @Override
                    public void onSuccess(List<ServiceItem> result) {
                        if (!isAdded()) return;
                        mapServices.clear();
                        if (result != null) {
                            mapServices.addAll(result);
                        }
                        servicesLoadedOnce = true;
                        if (mapInitialized && mapView != null) {
                            renderMarkersBatchedAsync();
                        }
                    }

                    @Override
                    public void onError(String message) {
                        if (!isAdded()) return;
                        tvStatus.setText("Map error: " + message);
                    }
                });
    }

    private void renderMarkersBatchedAsync() {
        if (mapView == null || !isAdded()) return;
        final int gen = ++renderGeneration;
        final List<ServiceItem> snapshot = new ArrayList<>(mapServices);
        final boolean bangla = AppState.getInstance().isBangla();
        final double refLat = AppState.getInstance().getReferenceLat();
        final double refLng = AppState.getInstance().getReferenceLng();
        final boolean isGps = AppState.getInstance().isUsingGps();
        final String locationSummary = AppState.getInstance().getLocationSummary();
        final String scope = showAllBangladesh ? "All BD" : locationSummary;

        // Precompute GeoPoints, labels, and BoundingBox off the main thread
        AsyncUtil.runBackground(() -> {
            final GeoPoint refPoint = new GeoPoint(refLat, refLng);
            final List<GeoPoint> points = new ArrayList<>(snapshot.size());
            final List<String> titles = new ArrayList<>(snapshot.size());
            final List<String> subDescs = new ArrayList<>(snapshot.size());
            for (ServiceItem item : snapshot) {
                points.add(new GeoPoint(item.latitude, item.longitude));
                titles.add(item.getName(bangla));
                subDescs.add(CategoryUtil.getDisplayName(item.category, bangla));
            }
            BoundingBox computedBox = null;
            if (points.size() > 1) {
                try {
                    computedBox = BoundingBox.fromGeoPointsSafe(points).increaseByScale(1.25f);
                } catch (Exception ignored) {}
            }
            final BoundingBox box = computedBox;

            AsyncUtil.postMain(() -> {
                if (!isAdded() || mapView == null || gen != renderGeneration) return;

                mapView.getOverlays().clear();

                Marker myMarker = new Marker(mapView);
                myMarker.setPosition(refPoint);
                myMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER);
                myMarker.setTitle(isGps ? "Your GPS Location" : locationSummary);
                Drawable myPin = getMyLocationDrawable();
                if (myPin != null) myMarker.setIcon(myPin);
                mapView.getOverlays().add(myMarker);

                if (points.size() > 1) {
                    OsmTileHelper.fitPointsSafely(mapView, points, 1.25, 90);
                } else if (points.size() == 1) {
                    mapView.getController().setZoom(15.0);
                    mapView.getController().setCenter(points.get(0));
                } else {
                    mapView.getController().setZoom(13.5);
                    mapView.getController().setCenter(refPoint);
                }

                tvStatus.setText(snapshot.size() + " services on map · " + scope);

                if (snapshot.isEmpty()) {
                    mapView.invalidate();
                    return;
                }

                addMarkerBatch(gen, snapshot, points, titles, subDescs, 0);
            });
        });
    }

    /**
     * Adds markers in small batches across animation frames via addAll(...)
     * so touch gestures and UI clicks remain responsive even with large result sets.
     */
    private void addMarkerBatch(int gen,
                                List<ServiceItem> snapshot,
                                List<GeoPoint> points,
                                List<String> titles,
                                List<String> subDescs,
                                int startIndex) {
        if (!isAdded() || mapView == null || gen != renderGeneration) return;

        int endIndex = Math.min(startIndex + MARKER_BATCH_SIZE, snapshot.size());
        List<Overlay> batch = new ArrayList<>(endIndex - startIndex);

        for (int i = startIndex; i < endIndex; i++) {
            final ServiceItem item = snapshot.get(i);
            final GeoPoint pt = points.get(i);

            Marker marker = new Marker(mapView);
            marker.setPosition(pt);
            marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
            marker.setTitle(titles.get(i));
            marker.setSubDescription(subDescs.get(i));
            Drawable pin = getPinDrawable(item.category);
            if (pin != null) marker.setIcon(pin);

            marker.setOnMarkerClickListener((m, mv) -> {
                showPreviewCard(item);
                if (mapView != null) {
                    mapView.getController().animateTo(pt);
                }
                return true;
            });
            batch.add(marker);
        }

        mapView.getOverlays().addAll(batch);
        mapView.invalidate();

        if (endIndex < snapshot.size()) {
            mapView.post(() -> addMarkerBatch(gen, snapshot, points, titles, subDescs, endIndex));
        }
    }

    private void showPreviewCard(ServiceItem item) {
        this.selectedService = item;
        boolean bangla = AppState.getInstance().isBangla();
        int fg = CategoryUtil.getColor(item.category);
        int bg = CategoryUtil.getBgColor(item.category);

        ViewCompat.setBackgroundTintList(previewIconBg, ColorStateList.valueOf(bg));
        ivPreviewIcon.setImageResource(CategoryUtil.getIconRes(item.category));
        ivPreviewIcon.setColorFilter(fg);

        tvPreviewName.setText(item.getName(bangla));
        String dist = DistanceUtil.formatDistance(item.distanceKm);
        tvPreviewMeta.setText(CategoryUtil.getDisplayName(item.category, bangla)
                + (dist.isEmpty() ? "" : " · " + dist)
                + (item.areaName != null && !item.areaName.isEmpty() ? " · " + item.areaName : ""));

        cardPreview.setVisibility(View.VISIBLE);
    }

    private void requestGpsAndCenter() {
        boolean fine = ContextCompat.checkSelfPermission(requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean coarse = ContextCompat.checkSelfPermission(requireContext(),
                Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (fine || coarse) {
            centerOnGpsAsync();
        } else {
            locationPermLauncher.launch(new String[] {
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });
        }
    }

    @SuppressLint("MissingPermission")
    private void centerOnGpsAsync() {
        final Context appContext = requireContext().getApplicationContext();
        fabGps.setEnabled(false);
        tvStatus.setText("Finding GPS location…");

        AsyncUtil.runBackground(() -> {
            Location best = null;
            try {
                LocationManager lm = (LocationManager) appContext.getSystemService(Context.LOCATION_SERVICE);
                if (lm != null) {
                    for (String p : new String[] {
                            LocationManager.GPS_PROVIDER,
                            LocationManager.NETWORK_PROVIDER
                    }) {
                        try {
                            Location loc = lm.getLastKnownLocation(p);
                            if (loc != null && (best == null || loc.getAccuracy() < best.getAccuracy())) {
                                best = loc;
                            }
                        } catch (Exception ignored) {}
                    }
                }
            } catch (Exception ignored) {}

            final Location found = best;
            AsyncUtil.postMain(() -> {
                if (!isAdded()) return;
                fabGps.setEnabled(true);
                if (mapView == null) return;
                if (found != null) {
                    AppState.getInstance().setGpsLocation(found.getLatitude(), found.getLongitude());
                    mapView.getController().animateTo(new GeoPoint(found.getLatitude(), found.getLongitude()));
                    mapView.getController().setZoom(14.5);
                } else {
                    Toast.makeText(requireContext(), "No GPS fix yet. Centering on selected area.",
                            Toast.LENGTH_SHORT).show();
                    mapView.getController().animateTo(new GeoPoint(
                            AppState.getInstance().getReferenceLat(),
                            AppState.getInstance().getReferenceLng()));
                    tvStatus.setText(mapServices.size() + " services on map");
                }
            });
        });
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (mapView != null && mapInitialized) {
            if (hidden) {
                mapView.onPause();
            } else {
                mapView.onResume();
                if (dirtyWhenShown) {
                    dirtyWhenShown = false;
                    buildCategoryChips();
                    loadMapServices();
                }
            }
        }
    }

    @Override
    public void onStateChanged() {
        if (!isAdded()) return;
        if (isHidden()) {
            dirtyWhenShown = true;
            return;
        }
        buildCategoryChips();
        loadMapServices();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (mapView != null && mapInitialized && !isHidden()) {
            mapView.onResume();
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        if (mapView != null && mapInitialized) {
            mapView.onPause();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        renderGeneration++;
        SupabaseRepository.cancelQuietly(activeCall);
        AppState.getInstance().removeListener(this);
        pinIconCache.clear();
        myLocationIcon = null;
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
