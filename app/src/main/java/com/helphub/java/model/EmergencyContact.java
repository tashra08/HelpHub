package com.helphub.java.model;

import com.google.gson.annotations.SerializedName;

import java.io.Serializable;

public class EmergencyContact implements Serializable {
    @SerializedName("id")
    public String id;

    @SerializedName("title_en")
    public String titleEn;

    @SerializedName("title_bn")
    public String titleBn;

    @SerializedName("category")
    public String category;

    @SerializedName("phone_number")
    public String phoneNumber;

    @SerializedName("description_en")
    public String descriptionEn;

    @SerializedName("description_bn")
    public String descriptionBn;

    @SerializedName("scope")
    public String scope;

    @SerializedName("division_id")
    public String divisionId;

    @SerializedName("district_id")
    public String districtId;

    @SerializedName("priority")
    public int priority;

    @SerializedName("verification_status")
    public String verificationStatus;

    @SerializedName("is_toll_free")
    public boolean isTollFree;

    @SerializedName("is_active")
    public boolean isActive;

    public String getTitle(boolean bangla) {
        if (bangla && titleBn != null && !titleBn.trim().isEmpty()) {
            return titleBn;
        }
        return titleEn != null ? titleEn : "";
    }

    public String getDescription(boolean bangla) {
        if (bangla && descriptionBn != null && !descriptionBn.trim().isEmpty()) {
            return descriptionBn;
        }
        return descriptionEn != null ? descriptionEn : "";
    }
}
