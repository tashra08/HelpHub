package com.helphub.java.model;

import com.google.gson.annotations.SerializedName;

import java.io.Serializable;

public class LocationArea implements Serializable {
    @SerializedName("id")
    public String id;

    @SerializedName("division_id")
    public String divisionId;

    @SerializedName("district_id")
    public String districtId;

    @SerializedName("code")
    public String code;

    @SerializedName("name_en")
    public String nameEn;

    @SerializedName("name_bn")
    public String nameBn;

    @SerializedName("center_lat")
    public Double centerLat;

    @SerializedName("center_lng")
    public Double centerLng;

    public LocationArea() {}

    public LocationArea(String id, String nameEn, String nameBn, Double centerLat, Double centerLng) {
        this.id = id;
        this.nameEn = nameEn;
        this.nameBn = nameBn;
        this.centerLat = centerLat;
        this.centerLng = centerLng;
    }

    public String getDisplayName(boolean bangla) {
        if (bangla && nameBn != null && !nameBn.trim().isEmpty()) {
            return nameBn;
        }
        return nameEn != null ? nameEn : (id != null ? id : "");
    }

    @Override
    public String toString() {
        return nameEn != null ? nameEn : "";
    }
}
