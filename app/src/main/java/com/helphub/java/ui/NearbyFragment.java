package com.helphub.java.ui;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.helphub.java.R;
import com.helphub.java.data.AppState;
import com.helphub.java.data.SupabaseRepository;
import com.helphub.java.model.ServiceItem;
import com.helphub.java.ui.adapter.ServiceAdapter;
import com.helphub.java.util.CategoryUtil;

import java.util.List;

import okhttp3.Call;

public class NearbyFragment extends Fragment implements AppState.Listener {

    private EditText etSearch;
    private TextView btnClearSearch;
    private TextView tvLocationPill;
    private TextView tvResultCount;
    private TextView tvEmptyTitle;
    private TextView tvEmptyHint;
    private MaterialButton btnToggleAllBd;
    private ChipGroup chipGroup;
    private SwipeRefreshLayout swipeRefresh;
    private LinearLayout layoutEmpty;
    private ProgressBar progressBar;
    private ServiceAdapter adapter;

    private String selectedCategory = "ALL";
    private String currentQuery = "";
    private boolean showAllBangladesh = false;
    private boolean dirtyWhenShown = false;

    private final Handler searchHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingSearch;
    private boolean chipsBuilt = false;
    private boolean suppressTextWatcher = false;
    private Call activeCall;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_nearby, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // Pick up any filter requested from Home before this lazy fragment was created
        selectedCategory = AppState.getInstance().getPendingNearbyCategory();
        if (selectedCategory == null || selectedCategory.isEmpty()) selectedCategory = "ALL";
        currentQuery = AppState.getInstance().getPendingNearbyQuery();
        if (currentQuery == null) currentQuery = "";

        etSearch = view.findViewById(R.id.et_nearby_search);
        btnClearSearch = view.findViewById(R.id.btn_clear_search);
        tvLocationPill = view.findViewById(R.id.tv_nearby_location_pill);
        tvResultCount = view.findViewById(R.id.tv_result_count);
        tvEmptyTitle = view.findViewById(R.id.tv_empty_title);
        tvEmptyHint = view.findViewById(R.id.tv_empty_hint);
        btnToggleAllBd = view.findViewById(R.id.btn_toggle_all_bd);
        chipGroup = view.findViewById(R.id.chip_group_categories);
        swipeRefresh = view.findViewById(R.id.swipe_refresh);
        layoutEmpty = view.findViewById(R.id.layout_empty);
        progressBar = view.findViewById(R.id.progress_nearby);

        RecyclerView rv = view.findViewById(R.id.rv_services);
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new ServiceAdapter(item -> ServiceDetailActivity.start(requireContext(), item));
        rv.setAdapter(adapter);

        buildCategoryChips();

        if (!currentQuery.isEmpty()) {
            suppressTextWatcher = true;
            etSearch.setText(currentQuery);
            btnClearSearch.setVisibility(View.VISIBLE);
            suppressTextWatcher = false;
        }

        btnClearSearch.setOnClickListener(v -> etSearch.setText(""));
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                if (suppressTextWatcher) return;
                String q = s.toString().trim();
                btnClearSearch.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);
                if (pendingSearch != null) searchHandler.removeCallbacks(pendingSearch);
                pendingSearch = () -> {
                    currentQuery = q;
                    fetchServices();
                };
                searchHandler.postDelayed(pendingSearch, 300);
            }
        });
        etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                if (pendingSearch != null) searchHandler.removeCallbacks(pendingSearch);
                currentQuery = etSearch.getText().toString().trim();
                fetchServices();
                return true;
            }
            return false;
        });

        btnToggleAllBd.setOnClickListener(v -> {
            showAllBangladesh = !showAllBangladesh;
            updateScopeUi();
            fetchServices();
        });

        view.findViewById(R.id.btn_empty_retry).setOnClickListener(v -> {
            showAllBangladesh = true;
            selectedCategory = "ALL";
            checkChipForCategory("ALL");
            updateScopeUi();
            fetchServices();
        });

        swipeRefresh.setColorSchemeResources(R.color.primary, R.color.secondary);
        swipeRefresh.setOnRefreshListener(this::fetchServices);

        AppState.getInstance().addListener(this);
        updateScopeUi();
        fetchServices();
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
            chip.setCheckedIconVisible(false);
            chip.setOnClickListener(v -> {
                selectedCategory = cat;
                fetchServices();
            });
            chipGroup.addView(chip);
        }
        chipsBuilt = true;
    }

    private void checkChipForCategory(String cat) {
        if (chipGroup == null) return;
        for (int i = 0; i < chipGroup.getChildCount(); i++) {
            View child = chipGroup.getChildAt(i);
            if (child instanceof Chip && cat.equals(child.getTag())) {
                ((Chip) child).setChecked(true);
                break;
            }
        }
    }

    public void applyExternalFilter(String category, String query) {
        this.selectedCategory = category != null && !category.isEmpty() ? category : "ALL";
        this.currentQuery = query != null ? query : "";
        if (isAdded() && etSearch != null) {
            suppressTextWatcher = true;
            etSearch.setText(this.currentQuery);
            btnClearSearch.setVisibility(this.currentQuery.isEmpty() ? View.GONE : View.VISIBLE);
            suppressTextWatcher = false;
            checkChipForCategory(this.selectedCategory);
            dirtyWhenShown = false;
            fetchServices();
        }
    }

    private void updateScopeUi() {
        String locText = showAllBangladesh
                ? getString(R.string.all_bangladesh)
                : AppState.getInstance().getLocationSummary();
        tvLocationPill.setText(locText);
        btnToggleAllBd.setText(showAllBangladesh ? "Use my area" : "Show all BD");
    }

    private void fetchServices() {
        if (!isAdded()) return;
        SupabaseRepository.cancelQuietly(activeCall);

        if (!swipeRefresh.isRefreshing()) {
            progressBar.setVisibility(View.VISIBLE);
        }
        layoutEmpty.setVisibility(View.GONE);
        tvResultCount.setText("Loading…");

        AppState state = AppState.getInstance();
        activeCall = SupabaseRepository.getInstance().fetchServices(
                state.getDivisionId(),
                state.getDistrictId(),
                state.getUpazilaId(),
                selectedCategory,
                currentQuery,
                null,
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

                        boolean bangla = state.isBangla();
                        adapter.setItems(result, bangla);

                        int count = result != null ? result.size() : 0;
                        String scope = showAllBangladesh ? "All Bangladesh" : state.getLocationSummary();
                        tvResultCount.setText(count + (count == 1 ? " service" : " services")
                                + " near " + scope);

                        if (count == 0) {
                            tvEmptyTitle.setText(getString(R.string.no_services_found));
                            tvEmptyHint.setText(showAllBangladesh
                                    ? "Try clearing your search or selecting All categories."
                                    : "No services seeded in " + state.getLocationSummary()
                                    + ". Tap below to browse all Bangladesh.");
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
                        tvResultCount.setText("Error loading services");
                        tvEmptyTitle.setText("Connection error");
                        tvEmptyHint.setText(message);
                        layoutEmpty.setVisibility(View.VISIBLE);
                    }
                });
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden && dirtyWhenShown && isAdded()) {
            dirtyWhenShown = false;
            if (chipsBuilt) buildCategoryChips();
            updateScopeUi();
            fetchServices();
        }
    }

    @Override
    public void onStateChanged() {
        if (!isAdded()) return;
        if (isHidden()) {
            dirtyWhenShown = true;
            return;
        }
        if (chipsBuilt) buildCategoryChips();
        updateScopeUi();
        fetchServices();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (pendingSearch != null) searchHandler.removeCallbacks(pendingSearch);
        SupabaseRepository.cancelQuietly(activeCall);
        AppState.getInstance().removeListener(this);
    }
}
