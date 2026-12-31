package com.helphub.java.ui;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.IntentCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.ViewCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.helphub.java.R;
import com.helphub.java.data.AppState;
import com.helphub.java.model.ServiceItem;
import com.helphub.java.model.ServicePhone;
import com.helphub.java.util.CategoryUtil;
import com.helphub.java.util.DistanceUtil;
import com.helphub.java.util.IntentUtil;
import com.helphub.java.util.OsmTileHelper;

import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;

import java.util.List;
import java.util.Locale;

public class ServiceDetailActivity extends AppCompatActivity {

    public static final String EXTRA_SERVICE = "extra_service";

    private FrameLayout mapContainer;
    private MapView mapView;
    private ServiceItem service;
    private boolean mapInitialized = false;

    public static void start(Context context, ServiceItem item) {
        Intent intent = new Intent(context, ServiceDetailActivity.class);
        intent.putExtra(EXTRA_SERVICE, item);
        context.startActivity(intent);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_service_detail);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        service = IntentCompat.getSerializableExtra(getIntent(), EXTRA_SERVICE, ServiceItem.class);
        if (service == null) {
            Toast.makeText(this, "Service details unavailable", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        boolean bangla = AppState.getInstance().isBangla();
        bindService(service, bangla);
    }

    private void bindService(ServiceItem item, boolean bangla) {
        int fgColor = CategoryUtil.getColor(item.category);
        int bgColor = CategoryUtil.getBgColor(item.category);

        FrameLayout iconBg = findViewById(R.id.detail_icon_bg);
        ImageView ivIcon = findViewById(R.id.iv_detail_icon);
        ViewCompat.setBackgroundTintList(iconBg, ColorStateList.valueOf(bgColor));
        ivIcon.setImageResource(CategoryUtil.getIconRes(item.category));
        ivIcon.setColorFilter(fgColor);

        TextView tvCategory = findViewById(R.id.tv_detail_category);
        tvCategory.setText(CategoryUtil.getDisplayName(item.category, bangla).toUpperCase(Locale.US));
        tvCategory.setTextColor(fgColor);

        TextView tvName = findViewById(R.id.tv_detail_name);
        tvName.setText(item.getName(bangla));

        TextView tvAlt = findViewById(R.id.tv_detail_name_alt);
        String alt = bangla ? item.nameEn : item.nameBn;
        if (alt != null && !alt.trim().isEmpty()) {
            tvAlt.setText(alt);
            tvAlt.setVisibility(View.VISIBLE);
        }

        TextView tvVerification = findViewById(R.id.tv_detail_verification);
        if (item.isVerified()) {
            tvVerification.setText(bangla ? "যাচাইকৃত" : "VERIFIED");
            tvVerification.setTextColor(ContextCompat.getColor(this, R.color.verified_fg));
            ViewCompat.setBackgroundTintList(tvVerification,
                    ColorStateList.valueOf(ContextCompat.getColor(this, R.color.verified_bg)));
        } else {
            tvVerification.setText(item.verificationStatus != null ? item.verificationStatus : "UNVERIFIED");
            tvVerification.setTextColor(ContextCompat.getColor(this, R.color.unverified_fg));
            ViewCompat.setBackgroundTintList(tvVerification,
                    ColorStateList.valueOf(ContextCompat.getColor(this, R.color.unverified_bg)));
        }

        TextView tvEmergency = findViewById(R.id.tv_detail_emergency_badge);
        tvEmergency.setVisibility(item.isEmergencyCore ? View.VISIBLE : View.GONE);

        TextView tvDistance = findViewById(R.id.tv_detail_distance);
        if (item.hasCoordinates()) {
            double km = DistanceUtil.haversineKm(
                    AppState.getInstance().getReferenceLat(),
                    AppState.getInstance().getReferenceLng(),
                    item.latitude, item.longitude);
            tvDistance.setText(DistanceUtil.formatDistance(km) + " away");
        } else {
            tvDistance.setVisibility(View.GONE);
        }

        // Primary actions
        MaterialButton btnCall = findViewById(R.id.btn_detail_call);
        String primaryPhone = item.getPrimaryPhone();
        btnCall.setEnabled(primaryPhone != null && !primaryPhone.isEmpty());
        btnCall.setText(primaryPhone != null && !primaryPhone.isEmpty()
                ? (bangla ? "কল করুন" : "Call Now")
                : "No Phone");
        btnCall.setOnClickListener(v -> IntentUtil.dialPhone(this, primaryPhone));

        MaterialButton btnDirections = findViewById(R.id.btn_detail_directions);
        btnDirections.setEnabled(item.hasCoordinates());
        btnDirections.setText(bangla ? "দিকনির্দেশনা" : "Directions");
        btnDirections.setOnClickListener(v -> {
            if (item.hasCoordinates()) {
                IntentUtil.openDirections(this, item.latitude, item.longitude, item.getName(bangla));
            }
        });

        MaterialButton btnShare = findViewById(R.id.btn_detail_share);
        btnShare.setOnClickListener(v -> IntentUtil.shareService(this, item, bangla));

        // Embedded free OpenStreetMap preview built off-thread so SqlTileWriter never stalls UI
        MaterialCardView cardMap = findViewById(R.id.card_detail_map);
        mapContainer = findViewById(R.id.detail_osm_map_container);
        if (item.hasCoordinates()) {
            cardMap.setVisibility(View.VISIBLE);
            TextView tvCoords = findViewById(R.id.tv_detail_coords);
            tvCoords.setText(String.format(Locale.US, "%.5f, %.5f", item.latitude, item.longitude));
            TextView tvRouteLink = findViewById(R.id.tv_open_route_link);
            tvRouteLink.setOnClickListener(v ->
                    IntentUtil.openDirections(this, item.latitude, item.longitude, item.getName(bangla)));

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

                GeoPoint point = new GeoPoint(item.latitude, item.longitude);
                mv.getController().setZoom(15.5);
                mv.getController().setCenter(point);

                Marker marker = new Marker(mv);
                marker.setPosition(point);
                marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
                marker.setTitle(item.getName(bangla));
                Drawable pin = ContextCompat.getDrawable(this, R.drawable.ic_service_generic);
                if (pin != null) {
                    Drawable wrapped = DrawableCompat.wrap(pin.mutate());
                    DrawableCompat.setTint(wrapped, fgColor);
                    marker.setIcon(wrapped);
                }
                mv.getOverlays().add(marker);

                mapContainer.removeAllViews();
                mapContainer.addView(mv);
                mapView = mv;
                mapInitialized = true;
                mapView.onResume();
                marker.showInfoWindow();
                mapView.invalidate();
            });
        } else {
            cardMap.setVisibility(View.GONE);
        }

        // Phone numbers list
        LinearLayout phoneContainer = findViewById(R.id.container_phone_numbers);
        phoneContainer.removeAllViews();
        List<ServicePhone> phones = item.getSortedPhones();
        if (phones.isEmpty() && primaryPhone != null) {
            addPhoneRow(phoneContainer, primaryPhone,
                    item.isEmergencyCore ? "National Emergency Dispatch" : "Primary", false);
        } else if (phones.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No phone numbers listed.");
            empty.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
            phoneContainer.addView(empty);
        } else {
            for (ServicePhone p : phones) {
                String label = p.getLabel(bangla)
                        + (p.isPrimary ? " · Primary" : "")
                        + (p.isVerified ? " · Verified" : "");
                addPhoneRow(phoneContainer, p.phoneNumber, label, p.isVerified);
            }
        }

        // Vehicle Types
        List<String> vehicleCodes = item.getVehicleTypeCodes();
        MaterialCardView cardVehicles = findViewById(R.id.card_detail_vehicles);
        if (!vehicleCodes.isEmpty()) {
            cardVehicles.setVisibility(View.VISIBLE);
            ChipGroup cg = findViewById(R.id.chip_group_detail_vehicles);
            cg.removeAllViews();
            for (String code : vehicleCodes) {
                Chip chip = new Chip(this);
                chip.setText(CategoryUtil.getVehicleLabel(code, bangla));
                chip.setClickable(false);
                chip.setChipBackgroundColor(
                        ColorStateList.valueOf(ContextCompat.getColor(this, R.color.secondary_soft)));
                chip.setTextColor(ContextCompat.getColor(this, R.color.secondary));
                cg.addView(chip);
            }
        }

        // Address, hours, description
        TextView tvAddress = findViewById(R.id.tv_detail_address);
        StringBuilder addr = new StringBuilder();
        if (item.addressLine != null && !item.addressLine.isEmpty()) addr.append(item.addressLine);
        if (item.areaName != null && !item.areaName.isEmpty()) {
            if (addr.length() > 0) addr.append(", ");
            addr.append(item.areaName);
        }
        tvAddress.setText(addr.length() > 0 ? addr.toString() : "Address not specified");

        TextView tvHours = findViewById(R.id.tv_detail_hours);
        tvHours.setText(item.openingHoursText != null && !item.openingHoursText.isEmpty()
                ? item.openingHoursText
                : "Hours not listed");

        TextView tvDesc = findViewById(R.id.tv_detail_description);
        String desc = item.getDescription(bangla);
        if (desc != null && !desc.trim().isEmpty()) {
            tvDesc.setText(desc);
            tvDesc.setVisibility(View.VISIBLE);
        } else {
            tvDesc.setVisibility(View.GONE);
        }

        TextView tvSource = findViewById(R.id.tv_source_note);
        if (item.sourceNote != null && !item.sourceNote.trim().isEmpty()) {
            tvSource.setText("Source: " + item.sourceNote);
            tvSource.setVisibility(View.VISIBLE);
        }
    }

    private void addPhoneRow(LinearLayout parent, String number, String label, boolean verified) {
        View row = LayoutInflater.from(this).inflate(R.layout.item_phone_row, parent, false);
        TextView tvNum = row.findViewById(R.id.tv_phone_number);
        TextView tvLabel = row.findViewById(R.id.tv_phone_label);
        MaterialButton btnCall = row.findViewById(R.id.btn_row_call);

        tvNum.setText(number);
        tvLabel.setText(label);
        if (verified) {
            tvLabel.setTextColor(ContextCompat.getColor(this, R.color.verified_fg));
        }
        btnCall.setOnClickListener(v -> IntentUtil.dialPhone(this, number));
        parent.addView(row);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mapView != null && mapInitialized) {
            mapView.onResume();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (mapView != null && mapInitialized) {
            mapView.onPause();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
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
