package com.helphub.java.ui;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.helphub.java.R;
import com.helphub.java.data.AppState;

public class MainActivity extends AppCompatActivity implements AppState.NavigationListener {

    private static final String TAG_HOME = "tab_home";
    private static final String TAG_NEARBY = "tab_nearby";
    private static final String TAG_MAP = "tab_map";
    private static final String TAG_VEHICLE = "tab_vehicle";

    private BottomNavigationView bottomNav;
    private Fragment homeFragment;
    private Fragment nearbyFragment;
    private Fragment mapFragment;
    private Fragment vehicleFragment;
    private Fragment activeFragment;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppState.getInstance().init(this);
        AppState.getInstance().setNavigationListener(this);

        setContentView(R.layout.activity_main);
        bottomNav = findViewById(R.id.bottom_nav);

        // Keep top/bottom UI clear of API 35/37 edge-to-edge system bars
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.fragment_container), (v, insets) -> {
            Insets sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(0, sysBars.top, 0, 0);
            return insets;
        });

        FragmentManager fm = getSupportFragmentManager();
        if (savedInstanceState == null) {
            // Only create and attach HomeFragment at cold launch.
            // Nearby, Map (osmdroid), and Vehicle tabs are created lazily on first tap
            // to keep startup instant and avoid main-thread stalls / ANRs.
            homeFragment = new HomeFragment();
            activeFragment = homeFragment;
            fm.beginTransaction()
                    .add(R.id.fragment_container, homeFragment, TAG_HOME)
                    .commit();
        } else {
            homeFragment = fm.findFragmentByTag(TAG_HOME);
            nearbyFragment = fm.findFragmentByTag(TAG_NEARBY);
            mapFragment = fm.findFragmentByTag(TAG_MAP);
            vehicleFragment = fm.findFragmentByTag(TAG_VEHICLE);

            if (nearbyFragment != null && !nearbyFragment.isHidden()) activeFragment = nearbyFragment;
            else if (mapFragment != null && !mapFragment.isHidden()) activeFragment = mapFragment;
            else if (vehicleFragment != null && !vehicleFragment.isHidden()) activeFragment = vehicleFragment;
            else {
                if (homeFragment == null) {
                    homeFragment = new HomeFragment();
                    fm.beginTransaction().add(R.id.fragment_container, homeFragment, TAG_HOME).commit();
                }
                activeFragment = homeFragment;
            }
        }

        bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_home) {
                switchTo(TAG_HOME);
                return true;
            } else if (id == R.id.nav_nearby) {
                switchTo(TAG_NEARBY);
                return true;
            } else if (id == R.id.nav_map) {
                switchTo(TAG_MAP);
                return true;
            } else if (id == R.id.nav_vehicle) {
                switchTo(TAG_VEHICLE);
                return true;
            }
            return false;
        });
    }

    private Fragment getOrCreateFragment(String tag) {
        if (TAG_HOME.equals(tag)) {
            if (homeFragment == null) homeFragment = new HomeFragment();
            return homeFragment;
        } else if (TAG_NEARBY.equals(tag)) {
            if (nearbyFragment == null) nearbyFragment = new NearbyFragment();
            return nearbyFragment;
        } else if (TAG_MAP.equals(tag)) {
            if (mapFragment == null) mapFragment = new MapFragment();
            return mapFragment;
        } else {
            if (vehicleFragment == null) vehicleFragment = new VehicleHelpFragment();
            return vehicleFragment;
        }
    }

    private void switchTo(String tag) {
        Fragment target = getOrCreateFragment(tag);
        if (target == activeFragment && target.isAdded() && !target.isHidden()) {
            return;
        }
        FragmentTransaction ft = getSupportFragmentManager().beginTransaction();
        if (activeFragment != null && activeFragment.isAdded()) {
            ft.hide(activeFragment);
        }
        if (!target.isAdded()) {
            ft.add(R.id.fragment_container, target, tag);
        } else {
            ft.show(target);
        }
        ft.commit();
        activeFragment = target;
    }

    @Override
    public void openNearby(String category, String searchQuery) {
        // Pending values are already saved on AppState so a newly created NearbyFragment reads them.
        if (nearbyFragment instanceof NearbyFragment && nearbyFragment.isAdded()) {
            ((NearbyFragment) nearbyFragment).applyExternalFilter(category, searchQuery);
        }
        bottomNav.setSelectedItemId(R.id.nav_nearby);
    }

    @Override
    public void openVehicleHelp(String vehicleType) {
        if (vehicleFragment instanceof VehicleHelpFragment && vehicleFragment.isAdded()) {
            ((VehicleHelpFragment) vehicleFragment).selectVehicleType(vehicleType);
        }
        bottomNav.setSelectedItemId(R.id.nav_vehicle);
    }

    @Override
    public void openMap() {
        bottomNav.setSelectedItemId(R.id.nav_map);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        AppState.getInstance().setNavigationListener(null);
    }
}
