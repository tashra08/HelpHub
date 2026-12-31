package com.helphub.java.model;

import com.google.gson.annotations.SerializedName;

import java.io.Serializable;

public class ServicePhone implements Serializable {
    @SerializedName("id")
    public String id;

    @SerializedName("service_id")
    public String serviceId;

    @SerializedName("label_en")
    public String labelEn;

    @SerializedName("label_bn")
    public String labelBn;

    @SerializedName("phone_number")
    public String phoneNumber;

    @SerializedName("is_primary")
    public boolean isPrimary;

    @SerializedName("is_verified")
    public boolean isVerified;

    @SerializedName("sort_order")
    public int sortOrder;

    public String getLabel(boolean bangla) {
        if (bangla && labelBn != null && !labelBn.trim().isEmpty()) {
            return labelBn;
        }
        return labelEn != null && !labelEn.trim().isEmpty() ? labelEn : "Phone";
    }
}
