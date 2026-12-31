package com.helphub.java.data;

import android.content.Context;
import android.content.SharedPreferences;

public class LocationPreferences {
    private static final String PREFS = "helphub_prefs";
    private static final String KEY_DIVISION_ID = "division_id";
    private static final String KEY_DIVISION_NAME = "division_name";
    private static final String KEY_DISTRICT_ID = "district_id";
    private static final String KEY_DISTRICT_NAME = "district_name";
    private static final String KEY_UPAZILA_ID = "upazila_id";
    private static final String KEY_UPAZILA_NAME = "upazila_name";
    private static final String KEY_LAT = "center_lat";
    private static final String KEY_LNG = "center_lng";
    private static final String KEY_BANGLA = "is_bangla";

    private final SharedPreferences prefs;

    public LocationPreferences(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public void saveLocation(String divisionId, String divisionName,
                             String districtId, String districtName,
                             String upazilaId, String upazilaName,
                             double lat, double lng) {
        prefs.edit()
                .putString(KEY_DIVISION_ID, divisionId)
                .putString(KEY_DIVISION_NAME, divisionName)
                .putString(KEY_DISTRICT_ID, districtId)
                .putString(KEY_DISTRICT_NAME, districtName)
                .putString(KEY_UPAZILA_ID, upazilaId)
                .putString(KEY_UPAZILA_NAME, upazilaName)
                .putString(KEY_LAT, String.valueOf(lat))
                .putString(KEY_LNG, String.valueOf(lng))
                .apply();
    }

    public String getDivisionId() { return prefs.getString(KEY_DIVISION_ID, "sylhet"); }
    public String getDivisionName() { return prefs.getString(KEY_DIVISION_NAME, "Sylhet"); }
    public String getDistrictId() { return prefs.getString(KEY_DISTRICT_ID, "sylhet"); }
    public String getDistrictName() { return prefs.getString(KEY_DISTRICT_NAME, "Sylhet"); }
    public String getUpazilaId() { return prefs.getString(KEY_UPAZILA_ID, ""); }
    public String getUpazilaName() { return prefs.getString(KEY_UPAZILA_NAME, ""); }

    public double getLat() {
        try {
            return Double.parseDouble(prefs.getString(KEY_LAT, "24.8949"));
        } catch (NumberFormatException e) {
            return 24.8949;
        }
    }

    public double getLng() {
        try {
            return Double.parseDouble(prefs.getString(KEY_LNG, "91.8687"));
        } catch (NumberFormatException e) {
            return 91.8687;
        }
    }

    public boolean isBangla() {
        return prefs.getBoolean(KEY_BANGLA, false);
    }

    public void setBangla(boolean bangla) {
        prefs.edit().putBoolean(KEY_BANGLA, bangla).apply();
    }
}
