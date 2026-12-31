package com.helphub.java.util;

import android.graphics.Color;

import com.helphub.java.R;

public final class CategoryUtil {

    private CategoryUtil() {}

    public static final String[] ALL_CATEGORIES = new String[] {
            "ALL",
            "HOSPITAL",
            "AMBULANCE",
            "POLICE",
            "FIRE_RESCUE",
            "VEHICLE_MECHANIC",
            "TOWING_SERVICE",
            "RESTAURANT",
            "REST_HOUSE"
    };

    public static String getDisplayName(String category, boolean bangla) {
        if (category == null) return bangla ? "সেবা" : "Service";
        switch (category.toUpperCase()) {
            case "ALL":
                return bangla ? "সব" : "All";
            case "HOSPITAL":
                return bangla ? "হাসপাতাল" : "Hospital";
            case "AMBULANCE":
                return bangla ? "অ্যাম্বুলেন্স" : "Ambulance";
            case "POLICE":
                return bangla ? "পুলিশ" : "Police";
            case "FIRE_RESCUE":
                return bangla ? "ফায়ার ও রেসকিউ" : "Fire & Rescue";
            case "VEHICLE_MECHANIC":
                return bangla ? "মেকানিক" : "Mechanic";
            case "TOWING_SERVICE":
                return bangla ? "টোয়িং সার্ভিস" : "Towing";
            case "RESTAURANT":
                return bangla ? "রেস্টুরেন্ট" : "Restaurant";
            case "REST_HOUSE":
                return bangla ? "রেস্ট হাউস" : "Rest House";
            default:
                return category.replace('_', ' ');
        }
    }

    public static int getColor(String category) {
        if (category == null) return Color.parseColor("#475569");
        switch (category.toUpperCase()) {
            case "HOSPITAL":
                return Color.parseColor("#DC2626");
            case "AMBULANCE":
                return Color.parseColor("#E11D48");
            case "POLICE":
                return Color.parseColor("#1D4ED8");
            case "FIRE_RESCUE":
                return Color.parseColor("#EA580C");
            case "VEHICLE_MECHANIC":
                return Color.parseColor("#0D9488");
            case "TOWING_SERVICE":
                return Color.parseColor("#0284C7");
            case "RESTAURANT":
                return Color.parseColor("#D97706");
            case "REST_HOUSE":
                return Color.parseColor("#7C3AED");
            default:
                return Color.parseColor("#475569");
        }
    }

    public static int getBgColor(String category) {
        if (category == null) return Color.parseColor("#F1F5F9");
        switch (category.toUpperCase()) {
            case "HOSPITAL":
                return Color.parseColor("#FEE2E2");
            case "AMBULANCE":
                return Color.parseColor("#FFE4E6");
            case "POLICE":
                return Color.parseColor("#DBEAFE");
            case "FIRE_RESCUE":
                return Color.parseColor("#FFEDD5");
            case "VEHICLE_MECHANIC":
                return Color.parseColor("#CCFBF1");
            case "TOWING_SERVICE":
                return Color.parseColor("#E0F2FE");
            case "RESTAURANT":
                return Color.parseColor("#FEF3C7");
            case "REST_HOUSE":
                return Color.parseColor("#EDE9FE");
            default:
                return Color.parseColor("#F1F5F9");
        }
    }

    public static int getIconRes(String category) {
        if (category == null) return R.drawable.ic_service_generic;
        switch (category.toUpperCase()) {
            case "HOSPITAL":
                return R.drawable.ic_hospital;
            case "AMBULANCE":
                return R.drawable.ic_ambulance;
            case "POLICE":
                return R.drawable.ic_police;
            case "FIRE_RESCUE":
                return R.drawable.ic_fire;
            case "VEHICLE_MECHANIC":
                return R.drawable.ic_mechanic;
            case "TOWING_SERVICE":
                return R.drawable.ic_towing;
            case "RESTAURANT":
                return R.drawable.ic_restaurant;
            case "REST_HOUSE":
                return R.drawable.ic_rest_house;
            default:
                return R.drawable.ic_service_generic;
        }
    }

    public static String getVehicleLabel(String code, boolean bangla) {
        if (code == null) return "";
        switch (code.toUpperCase()) {
            case "BIKE":
                return bangla ? "বাইক" : "Bike";
            case "CAR":
                return bangla ? "কার" : "Car";
            case "OTHER":
                return bangla ? "অন্যান্য" : "Other";
            default:
                return code;
        }
    }
}
