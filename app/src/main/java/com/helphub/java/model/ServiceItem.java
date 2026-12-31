package com.helphub.java.model;

import com.google.gson.annotations.SerializedName;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class ServiceItem implements Serializable {
    @SerializedName("id")
    public String id;

    @SerializedName("name_en")
    public String nameEn;

    @SerializedName("name_bn")
    public String nameBn;

    @SerializedName("category")
    public String category;

    @SerializedName("description_en")
    public String descriptionEn;

    @SerializedName("description_bn")
    public String descriptionBn;

    @SerializedName("address_line")
    public String addressLine;

    @SerializedName("area_name")
    public String areaName;

    @SerializedName("division_id")
    public String divisionId;

    @SerializedName("district_id")
    public String districtId;

    @SerializedName("upazila_id")
    public String upazilaId;

    @SerializedName("latitude")
    public Double latitude;

    @SerializedName("longitude")
    public Double longitude;

    @SerializedName("opening_hours_text")
    public String openingHoursText;

    @SerializedName("availability_status")
    public String availabilityStatus;

    @SerializedName("verification_status")
    public String verificationStatus;

    @SerializedName("listing_tier")
    public String listingTier;

    @SerializedName("is_emergency_core")
    public boolean isEmergencyCore;

    @SerializedName("is_active")
    public boolean isActive;

    @SerializedName("source_note")
    public String sourceNote;

    @SerializedName("service_phone_numbers")
    public List<ServicePhone> phoneNumbers;

    @SerializedName("service_vehicle_types")
    public List<ServiceVehicleType> vehicleTypes;

    // Computed locally for distance sorting and display
    public transient double distanceKm = -1.0;

    public String getName(boolean bangla) {
        if (bangla && nameBn != null && !nameBn.trim().isEmpty()) {
            return nameBn;
        }
        return nameEn != null ? nameEn : "";
    }

    public String getDescription(boolean bangla) {
        if (bangla && descriptionBn != null && !descriptionBn.trim().isEmpty()) {
            return descriptionBn;
        }
        return descriptionEn != null ? descriptionEn : "";
    }

    public String getPrimaryPhone() {
        if (phoneNumbers == null || phoneNumbers.isEmpty()) {
            return isEmergencyCore ? "999" : null;
        }
        for (ServicePhone p : phoneNumbers) {
            if (p.isPrimary && p.phoneNumber != null && !p.phoneNumber.trim().isEmpty()) {
                return p.phoneNumber;
            }
        }
        ServicePhone first = phoneNumbers.get(0);
        return first.phoneNumber;
    }

    public List<ServicePhone> getSortedPhones() {
        if (phoneNumbers == null) return Collections.emptyList();
        List<ServicePhone> copy = new ArrayList<>(phoneNumbers);
        copy.sort(Comparator.comparing((ServicePhone p) -> !p.isPrimary)
                .thenComparingInt(p -> p.sortOrder));
        return copy;
    }

    public List<String> getVehicleTypeCodes() {
        List<String> codes = new ArrayList<>();
        if (vehicleTypes == null) return codes;
        for (ServiceVehicleType vt : vehicleTypes) {
            if (vt.vehicleType != null && !codes.contains(vt.vehicleType)) {
                codes.add(vt.vehicleType);
            }
        }
        return codes;
    }

    public boolean supportsVehicle(String vehicleType) {
        if (vehicleType == null || vehicleType.isEmpty() || "ALL".equalsIgnoreCase(vehicleType)) {
            return true;
        }
        if (vehicleTypes != null) {
            for (ServiceVehicleType vt : vehicleTypes) {
                if (vehicleType.equalsIgnoreCase(vt.vehicleType)) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean hasCoordinates() {
        return latitude != null && longitude != null
                && !Double.isNaN(latitude) && !Double.isNaN(longitude);
    }

    public boolean isVerified() {
        return "VERIFIED".equalsIgnoreCase(verificationStatus);
    }
}
