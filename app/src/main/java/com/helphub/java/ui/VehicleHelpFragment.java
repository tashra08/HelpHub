package com.helphub.java.ui;

import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.ChipGroup;
import com.helphub.java.R;
import com.helphub.java.data.AppState;
import com.helphub.java.data.SupabaseRepository;
import com.helphub.java.model.ServiceItem;
import com.helphub.java.ui.adapter.ServiceAdapter;

import java.util.List;

import okhttp3.Call;

public class VehicleHelpFragment extends Fragment implements AppState.Listener {

    private MaterialCardView cardBike;
    private MaterialCardView cardCar;
    private MaterialCardView cardOther;
    private ImageView ivBike, ivCar, ivOther;
    private TextView tvBike, tvCar, tvOther;
    private MaterialButton btnScope;
    private SwipeRefreshLayout swipeRefresh;
    private LinearLayout layoutEmpty;
    private TextView tvEmpty;
    private ProgressBar progressBar;
    private ServiceAdapter adapter;

    private String selectedVehicle = "BIKE";
    private String selectedCategory = "ALL"; // ALL, VEHICLE_MECHANIC, TOWING_SERVICE
    private boolean showAllBangladesh = false;
    private boolean dirtyWhenShown = false;
    private Call activeCall;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_vehicle_help, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        String pendingVehicle = AppState.getInstance().getPendingVehicleType();
        if (pendingVehicle != null && !pendingVehicle.isEmpty()) {
            selectedVehicle = pendingVehicle;
        }

        cardBike = view.findViewById(R.id.card_select_bike);
        cardCar = view.findViewById(R.id.card_select_car);
        cardOther = view.findViewById(R.id.card_select_other);
        ivBike = view.findViewById(R.id.iv_select_bike);
        ivCar = view.findViewById(R.id.iv_select_car);
        ivOther = view.findViewById(R.id.iv_select_other);
        tvBike = view.findViewById(R.id.tv_select_bike);
        tvCar = view.findViewById(R.id.tv_select_car);
        tvOther = view.findViewById(R.id.tv_select_other);
        btnScope = view.findViewById(R.id.btn_v_scope);
        swipeRefresh = view.findViewById(R.id.swipe_vehicle);
        layoutEmpty = view.findViewById(R.id.layout_vehicle_empty);
        tvEmpty = view.findViewById(R.id.tv_vehicle_empty);
        progressBar = view.findViewById(R.id.progress_vehicle);

        RecyclerView rv = view.findViewById(R.id.rv_vehicle_services);
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new ServiceAdapter(item -> ServiceDetailActivity.start(requireContext(), item));
        rv.setAdapter(adapter);

        cardBike.setOnClickListener(v -> selectVehicleType("BIKE"));
        cardCar.setOnClickListener(v -> selectVehicleType("CAR"));
        cardOther.setOnClickListener(v -> selectVehicleType("OTHER"));

        ChipGroup cg = view.findViewById(R.id.chip_group_vehicle_cat);
        cg.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.contains(R.id.chip_v_mechanic)) {
                selectedCategory = "VEHICLE_MECHANIC";
            } else if (checkedIds.contains(R.id.chip_v_towing)) {
                selectedCategory = "TOWING_SERVICE";
            } else {
                selectedCategory = "ALL";
            }
            fetchVehicleServices();
        });

        btnScope.setOnClickListener(v -> {
            showAllBangladesh = !showAllBangladesh;
            btnScope.setText(showAllBangladesh ? "My Area" : "All BD");
            fetchVehicleServices();
        });

        view.findViewById(R.id.btn_vehicle_show_all_bd).setOnClickListener(v -> {
            showAllBangladesh = true;
            btnScope.setText("My Area");
            fetchVehicleServices();
        });

        swipeRefresh.setColorSchemeResources(R.color.secondary, R.color.primary);
        swipeRefresh.setOnRefreshListener(this::fetchVehicleServices);

        AppState.getInstance().addListener(this);
        updateVehicleCardsUi();
        fetchVehicleServices();
    }

    public void selectVehicleType(String vehicleType) {
        this.selectedVehicle = vehicleType != null ? vehicleType : "BIKE";
        if (isAdded()) {
            dirtyWhenShown = false;
            updateVehicleCardsUi();
            fetchVehicleServices();
        }
    }

    private void updateVehicleCardsUi() {
        styleCard(cardBike, ivBike, tvBike, "BIKE".equals(selectedVehicle),
                ContextCompat.getColor(requireContext(), R.color.bike_color));
        styleCard(cardCar, ivCar, tvCar, "CAR".equals(selectedVehicle),
                ContextCompat.getColor(requireContext(), R.color.car_color));
        styleCard(cardOther, ivOther, tvOther, "OTHER".equals(selectedVehicle),
                ContextCompat.getColor(requireContext(), R.color.other_color));
    }

    private void styleCard(MaterialCardView card, ImageView icon, TextView label,
                           boolean selected, int accentColor) {
        if (selected) {
            card.setCardBackgroundColor(Color.WHITE);
            card.setStrokeColor(Color.WHITE);
            card.setCardElevation(4f);
            icon.setColorFilter(accentColor);
            label.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));
        } else {
            card.setCardBackgroundColor(Color.parseColor("#26FFFFFF"));
            card.setStrokeColor(Color.parseColor("#66FFFFFF"));
            card.setCardElevation(0f);
            icon.setColorFilter(Color.WHITE);
            label.setTextColor(Color.WHITE);
        }
    }

    private void fetchVehicleServices() {
        if (!isAdded()) return;
        SupabaseRepository.cancelQuietly(activeCall);

        if (!swipeRefresh.isRefreshing()) {
            progressBar.setVisibility(View.VISIBLE);
        }
        layoutEmpty.setVisibility(View.GONE);

        AppState state = AppState.getInstance();
        activeCall = SupabaseRepository.getInstance().fetchServices(
                state.getDivisionId(),
                state.getDistrictId(),
                state.getUpazilaId(),
                selectedCategory,
                "",
                selectedVehicle,
                showAllBangladesh,
                state.getReferenceLat(),
                state.getReferenceLng(),
                false,
                new SupabaseRepository.Callback<List<ServiceItem>>() {
                    @Override
                    public void onSuccess(List<ServiceItem> result) {
                        if (!isAdded()) return;
                        progressBar.setVisibility(View.GONE);
                        swipeRefresh.setRefreshing(false);

                        adapter.setItems(result, state.isBangla());
                        if (result == null || result.isEmpty()) {
                            tvEmpty.setText("No " + selectedVehicle.toLowerCase()
                                    + " assistance services found in "
                                    + (showAllBangladesh ? "Bangladesh." : state.getLocationSummary() + "."));
                            layoutEmpty.setVisibility(View.VISIBLE);
                        } else {
                            layoutEmpty.setVisibility(View.GONE);
                        }
                    }

                    @Override
                    public void onError(String message) {
                        if (!isAdded()) return;
                        progressBar.setVisibility(View.GONE);
                        swipeRefresh.setRefreshing(false);
                        tvEmpty.setText("Error: " + message);
                        layoutEmpty.setVisibility(View.VISIBLE);
                    }
                });
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden && dirtyWhenShown && isAdded()) {
            dirtyWhenShown = false;
            fetchVehicleServices();
        }
    }

    @Override
    public void onStateChanged() {
        if (!isAdded()) return;
        if (isHidden()) {
            dirtyWhenShown = true;
            return;
        }
        fetchVehicleServices();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        SupabaseRepository.cancelQuietly(activeCall);
        AppState.getInstance().removeListener(this);
    }
}
