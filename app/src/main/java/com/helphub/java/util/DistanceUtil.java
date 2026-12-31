package com.helphub.java.util;

import java.util.Locale;

public final class DistanceUtil {

    private DistanceUtil() {}

    public static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        final double R = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return R * c;
    }

    public static String formatDistance(double distanceKm) {
        if (distanceKm < 0 || Double.isNaN(distanceKm)) {
            return "";
        }
        if (distanceKm < 1.0) {
            int meters = (int) Math.round(distanceKm * 1000.0);
            return meters + " m";
        }
        if (distanceKm < 10.0) {
            return String.format(Locale.US, "%.1f km", distanceKm);
        }
        return String.format(Locale.US, "%.0f km", distanceKm);
    }
}
