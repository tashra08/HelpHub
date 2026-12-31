package com.helphub.java.data;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

/**
 * Lightweight singleton state holder so Home, Nearby, Map, and Vehicle Help
 * stay synchronized when the user changes location, GPS coordinates, or language.
 */
public class AppState {

    public interface Listener {
        void onStateChanged();
    }

    public interface NavigationListener {
        void openNearby(String category, String searchQuery);
        void openVehicleHelp(String vehicleType);
        void openMap();
    }

    private static volatile AppState instance;

    private String divisionId = "sylhet";
    private String divisionName = "Sylhet";
    private String districtId = "sylhet";
    private String districtName = "Sylhet";
    private String upazilaId = "";
    private String upazilaName = "";

    private double referenceLat = 24.8949;
    private double referenceLng = 91.8687;
    private boolean usingGps = false;
    private boolean isBangla = false;

    private String pendingNearbyCategory = "ALL";
    private String pendingNearbyQuery = "";
    private String pendingVehicleType = "BIKE";

    private LocationPreferences prefs;
    private final List<Listener> listeners = new ArrayList<>();
    private NavigationListener navListener;

    private AppState() {}

    public static AppState getInstance() {
        if (instance == null) {
            synchronized (AppState.class) {
                if (instance == null) {
                    instance = new AppState();
                }
            }
        }
        return instance;
    }

    public void init(Context context) {
        if (prefs == null) {
            prefs = new LocationPreferences(context);
            divisionId = prefs.getDivisionId();
            divisionName = prefs.getDivisionName();
            districtId = prefs.getDistrictId();
            districtName = prefs.getDistrictName();
            upazilaId = prefs.getUpazilaId();
            upazilaName = prefs.getUpazilaName();
            referenceLat = prefs.getLat();
            referenceLng = prefs.getLng();
            isBangla = prefs.isBangla();
        }
    }

    public void addListener(Listener listener) {
        if (!listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    public void setNavigationListener(NavigationListener listener) {
        this.navListener = listener;
    }

    private void notifyListeners() {
        for (Listener l : new ArrayList<>(listeners)) {
            l.onStateChanged();
        }
    }

    public void setLocation(String divisionId, String divisionName,
                            String districtId, String districtName,
                            String upazilaId, String upazilaName,
                            double centerLat, double centerLng) {
        String nDivId = divisionId != null ? divisionId : "";
        String nDivName = divisionName != null ? divisionName : "";
        String nDistId = districtId != null ? districtId : "";
        String nDistName = districtName != null ? districtName : "";
        String nUpzId = upazilaId != null ? upazilaId : "";
        String nUpzName = upazilaName != null ? upazilaName : "";

        boolean unchanged = !this.usingGps
                && nDivId.equals(this.divisionId)
                && nDistId.equals(this.districtId)
                && nUpzId.equals(this.upazilaId)
                && Double.compare(centerLat, this.referenceLat) == 0
                && Double.compare(centerLng, this.referenceLng) == 0;
        if (unchanged) {
            return;
        }

        this.divisionId = nDivId;
        this.divisionName = nDivName;
        this.districtId = nDistId;
        this.districtName = nDistName;
        this.upazilaId = nUpzId;
        this.upazilaName = nUpzName;
        this.referenceLat = centerLat;
        this.referenceLng = centerLng;
        this.usingGps = false;

        if (prefs != null) {
            prefs.saveLocation(this.divisionId, this.divisionName,
                    this.districtId, this.districtName,
                    this.upazilaId, this.upazilaName,
                    centerLat, centerLng);
        }
        notifyListeners();
    }

    public void setGpsLocation(double lat, double lng) {
        this.referenceLat = lat;
        this.referenceLng = lng;
        this.usingGps = true;
        notifyListeners();
    }

    public void setBangla(boolean bangla) {
        if (this.isBangla != bangla) {
            this.isBangla = bangla;
            if (prefs != null) {
                prefs.setBangla(bangla);
            }
            notifyListeners();
        }
    }

    public void requestOpenNearby(String category, String query) {
        this.pendingNearbyCategory = category != null ? category : "ALL";
        this.pendingNearbyQuery = query != null ? query : "";
        if (navListener != null) {
            navListener.openNearby(this.pendingNearbyCategory, this.pendingNearbyQuery);
        }
    }

    public void requestOpenVehicleHelp(String vehicleType) {
        this.pendingVehicleType = vehicleType != null ? vehicleType : "BIKE";
        if (navListener != null) {
            navListener.openVehicleHelp(this.pendingVehicleType);
        }
    }

    public void requestOpenMap() {
        if (navListener != null) {
            navListener.openMap();
        }
    }

    public String getDivisionId() { return divisionId; }
    public String getDivisionName() { return divisionName; }
    public String getDistrictId() { return districtId; }
    public String getDistrictName() { return districtName; }
    public String getUpazilaId() { return upazilaId; }
    public String getUpazilaName() { return upazilaName; }
    public double getReferenceLat() { return referenceLat; }
    public double getReferenceLng() { return referenceLng; }
    public boolean isUsingGps() { return usingGps; }
    public boolean isBangla() { return isBangla; }
    public String getPendingNearbyCategory() { return pendingNearbyCategory; }
    public String getPendingNearbyQuery() { return pendingNearbyQuery; }
    public String getPendingVehicleType() { return pendingVehicleType; }

    public String getLocationSummary() {
        if (divisionId.isEmpty() && districtId.isEmpty() && upazilaId.isEmpty()) {
            return "All Bangladesh";
        }
        StringBuilder sb = new StringBuilder();
        if (!upazilaName.isEmpty()) {
            sb.append(upazilaName).append(", ");
        }
        if (!districtName.isEmpty()) {
            sb.append(districtName);
        } else if (!divisionName.isEmpty()) {
            sb.append(divisionName);
        }
        String res = sb.toString();
        return res.isEmpty() ? "Bangladesh" : res;
    }
}
