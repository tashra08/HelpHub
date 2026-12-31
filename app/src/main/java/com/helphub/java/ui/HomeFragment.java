package com.helphub.java.ui;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.helphub.java.R;
import com.helphub.java.data.AppState;
import com.helphub.java.data.SupabaseRepository;
import com.helphub.java.model.EmergencyContact;
import com.helphub.java.model.LocationArea;
import com.helphub.java.ui.adapter.QuickCategoryAdapter;
import com.helphub.java.util.AsyncUtil;
import com.helphub.java.util.IntentUtil;

import java.util.ArrayList;
import java.util.List;

import okhttp3.Call;

public class HomeFragment extends Fragment implements AppState.Listener {

    private Spinner spinnerDivision;
    private Spinner spinnerDistrict;
    private Spinner spinnerUpazila;
    private TextView tvActiveLocation;
    private TextView tvTagline;
    private TextView tvAreaHeader;
    private TextView tvQuickCatTitle;
    private TextView tvVehicleTitle;
    private TextView tvVehicleSub;
    private TextView tvHotlinesTitle;
    private MaterialButton btnLangToggle;
    private MaterialButton btnUseGps;
    private EditText etSearch;
    private LinearLayout containerHotlines;
    private QuickCategoryAdapter categoryAdapter;

    private final List<LocationArea> divisions = new ArrayList<>();
    private final List<LocationArea> districts = new ArrayList<>();
    private final List<LocationArea> upazilas = new ArrayList<>();
    private boolean suppressSpinnerEvents = false;
    private boolean initialLoadDone = false;

    private Call divisionsCall;
    private Call districtsCall;
    private Call upazilasCall;
    private Call hotlinesCall;

    private final ActivityResultLauncher<String[]> locationPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                Boolean fine = result.getOrDefault(Manifest.permission.ACCESS_FINE_LOCATION, false);
                Boolean coarse = result.getOrDefault(Manifest.permission.ACCESS_COARSE_LOCATION, false);
                if (Boolean.TRUE.equals(fine) || Boolean.TRUE.equals(coarse)) {
                    readDeviceGpsAsync();
                } else if (isAdded()) {
                    Toast.makeText(requireContext(), "Location permission denied. Using selected area.",
                            Toast.LENGTH_SHORT).show();
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        spinnerDivision = view.findViewById(R.id.spinner_division);
        spinnerDistrict = view.findViewById(R.id.spinner_district);
        spinnerUpazila = view.findViewById(R.id.spinner_upazila);
        tvActiveLocation = view.findViewById(R.id.tv_active_location);
        tvTagline = view.findViewById(R.id.tv_tagline);
        tvAreaHeader = view.findViewById(R.id.tv_area_header);
        tvQuickCatTitle = view.findViewById(R.id.tv_quick_cat_title);
        tvVehicleTitle = view.findViewById(R.id.tv_vehicle_banner_title);
        tvVehicleSub = view.findViewById(R.id.tv_vehicle_banner_sub);
        tvHotlinesTitle = view.findViewById(R.id.tv_hotlines_title);
        btnLangToggle = view.findViewById(R.id.btn_lang_toggle);
        btnUseGps = view.findViewById(R.id.btn_use_gps);
        etSearch = view.findViewById(R.id.et_home_search);
        containerHotlines = view.findViewById(R.id.container_hotlines);

        view.findViewById(R.id.btn_call_999)
                .setOnClickListener(v -> IntentUtil.dialPhone(requireContext(), "999"));

        btnLangToggle.setOnClickListener(v ->
                AppState.getInstance().setBangla(!AppState.getInstance().isBangla()));

        btnUseGps.setOnClickListener(v -> requestGpsLocation());

        view.findViewById(R.id.btn_home_search).setOnClickListener(v -> submitSearch());
        etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                submitSearch();
                return true;
            }
            return false;
        });

        view.findViewById(R.id.btn_browse_nearby)
                .setOnClickListener(v -> AppState.getInstance().requestOpenNearby("ALL", ""));
        view.findViewById(R.id.btn_open_map)
                .setOnClickListener(v -> AppState.getInstance().requestOpenMap());

        view.findViewById(R.id.btn_vehicle_bike)
                .setOnClickListener(v -> AppState.getInstance().requestOpenVehicleHelp("BIKE"));
        view.findViewById(R.id.btn_vehicle_car)
                .setOnClickListener(v -> AppState.getInstance().requestOpenVehicleHelp("CAR"));
        view.findViewById(R.id.btn_vehicle_other)
                .setOnClickListener(v -> AppState.getInstance().requestOpenVehicleHelp("OTHER"));

        RecyclerView rvCats = view.findViewById(R.id.rv_quick_categories);
        rvCats.setLayoutManager(new GridLayoutManager(requireContext(), 4));
        categoryAdapter = new QuickCategoryAdapter(cat ->
                AppState.getInstance().requestOpenNearby(cat, ""));
        rvCats.setAdapter(categoryAdapter);

        setupSpinnerListeners();
        applyLanguageUi();
        AppState.getInstance().addListener(this);

        // Show immediate offline 999 fallback before network finishes so UI is always useful
        renderOfflineHotlineFallback();

        // Defer network calls by one frame so first paint is instant
        view.post(() -> {
            if (!isAdded()) return;
            loadDivisions();
            loadEmergencyHotlines();
        });
    }

    private void submitSearch() {
        String q = etSearch.getText().toString().trim();
        AppState.getInstance().requestOpenNearby("ALL", q);
    }

    private void setupSpinnerListeners() {
        spinnerDivision.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (suppressSpinnerEvents || pos < 0 || pos >= divisions.size()) return;
                LocationArea div = divisions.get(pos);
                if (div.id == null || div.id.isEmpty()) {
                    districts.clear();
                    upazilas.clear();
                    bindDistrictSpinner(new ArrayList<>());
                    bindUpazilaSpinner(new ArrayList<>());
                    AppState.getInstance().setLocation("", "All Bangladesh", "", "", "", "", 23.6850, 90.3563);
                } else {
                    loadDistricts(div, false);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        spinnerDistrict.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (suppressSpinnerEvents || pos < 0 || pos >= districts.size()) return;
                LocationArea dist = districts.get(pos);
                LocationArea div = getSelectedDivision();
                if (div == null) return;
                if (dist.id == null || dist.id.isEmpty()) {
                    upazilas.clear();
                    bindUpazilaSpinner(new ArrayList<>());
                    AppState.getInstance().setLocation(div.id, div.nameEn, "", "", "", "",
                            safeLat(div.centerLat, 23.8103), safeLng(div.centerLng, 90.4125));
                } else {
                    loadUpazilas(div, dist, false);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        spinnerUpazila.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (suppressSpinnerEvents || pos < 0 || pos >= upazilas.size()) return;
                LocationArea upz = upazilas.get(pos);
                LocationArea div = getSelectedDivision();
                LocationArea dist = getSelectedDistrict();
                if (div == null || dist == null) return;
                if (upz.id == null || upz.id.isEmpty()) {
                    AppState.getInstance().setLocation(div.id, div.nameEn, dist.id, dist.nameEn,
                            "", "",
                            safeLat(dist.centerLat, 24.8949), safeLng(dist.centerLng, 91.8687));
                } else {
                    AppState.getInstance().setLocation(div.id, div.nameEn, dist.id, dist.nameEn,
                            upz.id, upz.nameEn,
                            safeLat(upz.centerLat, safeLat(dist.centerLat, 24.8949)),
                            safeLng(upz.centerLng, safeLng(dist.centerLng, 91.8687)));
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private LocationArea getSelectedDivision() {
        int pos = spinnerDivision.getSelectedItemPosition();
        return (pos >= 0 && pos < divisions.size()) ? divisions.get(pos) : null;
    }

    private LocationArea getSelectedDistrict() {
        int pos = spinnerDistrict.getSelectedItemPosition();
        return (pos >= 0 && pos < districts.size()) ? districts.get(pos) : null;
    }

    private double safeLat(Double val, double fallback) {
        return val != null ? val : fallback;
    }

    private double safeLng(Double val, double fallback) {
        return val != null ? val : fallback;
    }

    private void loadDivisions() {
        SupabaseRepository.cancelQuietly(divisionsCall);
        tvActiveLocation.setText(AppState.getInstance().isBangla()
                ? "এলাকা লোড হচ্ছে…" : "Loading areas…");

        divisionsCall = SupabaseRepository.getInstance().fetchDivisions(
                new SupabaseRepository.Callback<List<LocationArea>>() {
                    @Override
                    public void onSuccess(List<LocationArea> result) {
                        if (!isAdded()) return;
                        divisions.clear();
                        divisions.add(new LocationArea("", "All Bangladesh", "সারা বাংলাদেশ", 23.6850, 90.3563));
                        if (result != null) divisions.addAll(result);

                        suppressSpinnerEvents = true;
                        spinnerDivision.setAdapter(makeAreaAdapter(divisions));

                        String savedDivId = AppState.getInstance().getDivisionId();
                        int selectIdx = 0;
                        for (int i = 0; i < divisions.size(); i++) {
                            if (savedDivId != null && savedDivId.equals(divisions.get(i).id)) {
                                selectIdx = i;
                                break;
                            }
                        }
                        spinnerDivision.setSelection(selectIdx, false);
                        suppressSpinnerEvents = false;
                        updateActiveLocationText();

                        LocationArea chosen = divisions.get(selectIdx);
                        if (chosen.id != null && !chosen.id.isEmpty()) {
                            loadDistricts(chosen, !initialLoadDone);
                        }
                        initialLoadDone = true;
                    }

                    @Override
                    public void onError(String message) {
                        if (!isAdded()) return;
                        updateActiveLocationText();
                        Toast.makeText(requireContext(), "Could not load divisions: " + message,
                                Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void loadDistricts(LocationArea division, boolean restoreSaved) {
        SupabaseRepository.cancelQuietly(districtsCall);
        SupabaseRepository.cancelQuietly(upazilasCall);
        spinnerDistrict.setEnabled(false);
        spinnerUpazila.setEnabled(false);
        tvActiveLocation.setText("Loading districts…");

        districtsCall = SupabaseRepository.getInstance().fetchDistricts(division.id,
                new SupabaseRepository.Callback<List<LocationArea>>() {
                    @Override
                    public void onSuccess(List<LocationArea> result) {
                        if (!isAdded()) return;
                        spinnerDistrict.setEnabled(true);
                        List<LocationArea> list = new ArrayList<>();
                        list.add(new LocationArea("", "All Districts", "সব জেলা",
                                division.centerLat, division.centerLng));
                        if (result != null) list.addAll(result);
                        bindDistrictSpinner(list);

                        String targetDistId = restoreSaved ? AppState.getInstance().getDistrictId() : "";
                        int selectIdx = 0;
                        if (!targetDistId.isEmpty()) {
                            for (int i = 0; i < districts.size(); i++) {
                                if (targetDistId.equals(districts.get(i).id)) {
                                    selectIdx = i;
                                    break;
                                }
                            }
                        }
                        suppressSpinnerEvents = true;
                        spinnerDistrict.setSelection(selectIdx, false);
                        suppressSpinnerEvents = false;

                        LocationArea chosenDist = districts.get(selectIdx);
                        if (chosenDist.id != null && !chosenDist.id.isEmpty()) {
                            loadUpazilas(division, chosenDist, restoreSaved);
                        } else {
                            spinnerUpazila.setEnabled(true);
                            bindUpazilaSpinner(new ArrayList<>());
                            if (!restoreSaved) {
                                AppState.getInstance().setLocation(division.id, division.nameEn, "", "", "", "",
                                        safeLat(division.centerLat, 23.8103),
                                        safeLng(division.centerLng, 90.4125));
                            }
                            updateActiveLocationText();
                        }
                    }

                    @Override
                    public void onError(String message) {
                        if (!isAdded()) return;
                        spinnerDistrict.setEnabled(true);
                        spinnerUpazila.setEnabled(true);
                        updateActiveLocationText();
                        Toast.makeText(requireContext(), "Could not load districts: " + message,
                                Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void loadUpazilas(LocationArea division, LocationArea district, boolean restoreSaved) {
        SupabaseRepository.cancelQuietly(upazilasCall);
        spinnerUpazila.setEnabled(false);

        upazilasCall = SupabaseRepository.getInstance().fetchUpazilas(district.id,
                new SupabaseRepository.Callback<List<LocationArea>>() {
                    @Override
                    public void onSuccess(List<LocationArea> result) {
                        if (!isAdded()) return;
                        spinnerUpazila.setEnabled(true);
                        List<LocationArea> list = new ArrayList<>();
                        list.add(new LocationArea("", "All Upazilas", "সব উপজেলা",
                                district.centerLat, district.centerLng));
                        if (result != null) list.addAll(result);
                        bindUpazilaSpinner(list);

                        String targetUpzId = restoreSaved ? AppState.getInstance().getUpazilaId() : "";
                        int selectIdx = 0;
                        if (!targetUpzId.isEmpty()) {
                            for (int i = 0; i < upazilas.size(); i++) {
                                if (targetUpzId.equals(upazilas.get(i).id)) {
                                    selectIdx = i;
                                    break;
                                }
                            }
                        }
                        suppressSpinnerEvents = true;
                        spinnerUpazila.setSelection(selectIdx, false);
                        suppressSpinnerEvents = false;

                        LocationArea chosenUpz = upazilas.get(selectIdx);
                        if (!restoreSaved) {
                            AppState.getInstance().setLocation(
                                    division.id, division.nameEn,
                                    district.id, district.nameEn,
                                    chosenUpz.id, chosenUpz.id.isEmpty() ? "" : chosenUpz.nameEn,
                                    safeLat(chosenUpz.centerLat, safeLat(district.centerLat, 24.8949)),
                                    safeLng(chosenUpz.centerLng, safeLng(district.centerLng, 91.8687)));
                        }
                        updateActiveLocationText();
                    }

                    @Override
                    public void onError(String message) {
                        if (!isAdded()) return;
                        spinnerUpazila.setEnabled(true);
                        bindUpazilaSpinner(new ArrayList<>());
                        updateActiveLocationText();
                    }
                });
    }

    private void bindDistrictSpinner(List<LocationArea> list) {
        districts.clear();
        districts.addAll(list);
        suppressSpinnerEvents = true;
        spinnerDistrict.setAdapter(makeAreaAdapter(districts));
        suppressSpinnerEvents = false;
    }

    private void bindUpazilaSpinner(List<LocationArea> list) {
        upazilas.clear();
        if (list.isEmpty()) {
            upazilas.add(new LocationArea("", "All Upazilas", "সব উপজেলা", null, null));
        } else {
            upazilas.addAll(list);
        }
        suppressSpinnerEvents = true;
        spinnerUpazila.setAdapter(makeAreaAdapter(upazilas));
        suppressSpinnerEvents = false;
    }

    private ArrayAdapter<String> makeAreaAdapter(List<LocationArea> items) {
        boolean bangla = AppState.getInstance().isBangla();
        List<String> names = new ArrayList<>();
        for (LocationArea a : items) {
            names.add(a.getDisplayName(bangla));
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                requireContext(), R.layout.item_spinner_selected, names);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return adapter;
    }

    private void loadEmergencyHotlines() {
        SupabaseRepository.cancelQuietly(hotlinesCall);
        hotlinesCall = SupabaseRepository.getInstance().fetchEmergencyContacts(
                new SupabaseRepository.Callback<List<EmergencyContact>>() {
                    @Override
                    public void onSuccess(List<EmergencyContact> result) {
                        if (!isAdded()) return;
                        if (result != null && !result.isEmpty()) {
                            renderHotlines(result);
                        }
                    }

                    @Override
                    public void onError(String message) {
                        if (!isAdded()) return;
                        renderOfflineHotlineFallback();
                    }
                });
    }

    private void renderOfflineHotlineFallback() {
        List<EmergencyContact> fallback = new ArrayList<>();
        EmergencyContact c = new EmergencyContact();
        c.titleEn = "National Emergency Service";
        c.titleBn = "জাতীয় জরুরি সেবা";
        c.descriptionEn = "Police, Fire & Ambulance — 24/7 toll-free.";
        c.descriptionBn = "পুলিশ, ফায়ার ও অ্যাম্বুলেন্স — ২৪/৭ টোল-ফ্রি।";
        c.phoneNumber = "999";
        fallback.add(c);
        renderHotlines(fallback);
    }

    private void renderHotlines(List<EmergencyContact> list) {
        if (!isAdded() || containerHotlines == null) return;
        containerHotlines.removeAllViews();
        if (list == null || list.isEmpty()) return;
        boolean bangla = AppState.getInstance().isBangla();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        int count = Math.min(list.size(), 6);
        for (int i = 0; i < count; i++) {
            EmergencyContact c = list.get(i);
            View row = inflater.inflate(R.layout.item_emergency_hotline, containerHotlines, false);
            TextView tvTitle = row.findViewById(R.id.tv_hotline_title);
            TextView tvDesc = row.findViewById(R.id.tv_hotline_desc);
            MaterialButton btnCall = row.findViewById(R.id.btn_hotline_call);

            tvTitle.setText(c.getTitle(bangla));
            tvDesc.setText(c.getDescription(bangla));
            btnCall.setText(c.phoneNumber);
            btnCall.setOnClickListener(v -> IntentUtil.dialPhone(requireContext(), c.phoneNumber));
            containerHotlines.addView(row);
        }
    }

    private void requestGpsLocation() {
        boolean fine = ContextCompat.checkSelfPermission(requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean coarse = ContextCompat.checkSelfPermission(requireContext(),
                Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (fine || coarse) {
            readDeviceGpsAsync();
        } else {
            locationPermLauncher.launch(new String[] {
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });
        }
    }

    @SuppressLint("MissingPermission")
    private void readDeviceGpsAsync() {
        final Context appContext = requireContext().getApplicationContext();
        btnUseGps.setEnabled(false);
        btnUseGps.setText("...");

        AsyncUtil.runBackground(() -> {
            Location best = null;
            try {
                LocationManager lm = (LocationManager) appContext.getSystemService(Context.LOCATION_SERVICE);
                if (lm != null) {
                    for (String provider : new String[] {
                            LocationManager.GPS_PROVIDER,
                            LocationManager.NETWORK_PROVIDER
                    }) {
                        try {
                            Location loc = lm.getLastKnownLocation(provider);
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
                btnUseGps.setEnabled(true);
                btnUseGps.setText(getString(R.string.use_gps));
                if (found != null) {
                    AppState.getInstance().setGpsLocation(found.getLatitude(), found.getLongitude());
                    Toast.makeText(requireContext(), "GPS location updated", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(requireContext(),
                            "No GPS fix yet. Enable Location or select your area below.",
                            Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void updateActiveLocationText() {
        if (!isAdded()) return;
        boolean bangla = AppState.getInstance().isBangla();
        String gpsTag = AppState.getInstance().isUsingGps() ? " (GPS active)" : "";
        tvActiveLocation.setText((bangla ? "সক্রিয় এলাকা: " : "Active: ")
                + AppState.getInstance().getLocationSummary() + gpsTag);
    }

    private void applyLanguageUi() {
        boolean bangla = AppState.getInstance().isBangla();
        btnLangToggle.setText(bangla ? "EN" : "বাং");
        tvTagline.setText(bangla
                ? "প্রয়োজনীয় প্রতিটি সেবা, এক ট্যাপেই"
                : getString(R.string.app_tagline));
        tvAreaHeader.setText(bangla ? "আপনার এলাকা" : getString(R.string.location_card_title));
        tvQuickCatTitle.setText(bangla ? "দ্রুত সেবা" : getString(R.string.quick_categories));
        tvVehicleTitle.setText(bangla ? "যানবাহন সহায়তা" : getString(R.string.vehicle_help_title));
        tvVehicleSub.setText(bangla
                ? "বাইক, কার এবং অন্যান্য যানবাহনের মেকানিক ও টোয়িং"
                : getString(R.string.vehicle_help_subtitle));
        tvHotlinesTitle.setText(bangla ? "জরুরি হটলাইন" : getString(R.string.emergency_hotlines));

        updateActiveLocationText();

        if (categoryAdapter != null) {
            categoryAdapter.setBangla(bangla);
        }
    }

    @Override
    public void onStateChanged() {
        if (isAdded()) {
            applyLanguageUi();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        SupabaseRepository.cancelQuietly(divisionsCall);
        SupabaseRepository.cancelQuietly(districtsCall);
        SupabaseRepository.cancelQuietly(upazilasCall);
        SupabaseRepository.cancelQuietly(hotlinesCall);
        AppState.getInstance().removeListener(this);
    }
}
