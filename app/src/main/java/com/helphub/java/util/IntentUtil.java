package com.helphub.java.util;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import com.helphub.java.model.ServiceItem;
import com.helphub.java.ui.DirectionsActivity;

import java.util.Locale;

public final class IntentUtil {

    private IntentUtil() {}

    public static void dialPhone(Context context, String phoneNumber) {
        if (phoneNumber == null || phoneNumber.trim().isEmpty()) {
            Toast.makeText(context, "No phone number available", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_DIAL);
        intent.setData(Uri.parse("tel:" + phoneNumber.trim()));
        try {
            context.startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(context, "Unable to open dialer", Toast.LENGTH_SHORT).show();
        }
    }

    public static void openDirections(Context context, double lat, double lng, String label) {
        // Open HelpHub's built-in OpenStreetMap Directions screen instead of launching external
        // Google Maps directly (which can ANR on low-RAM / API 37 emulators).
        DirectionsActivity.start(context, lat, lng, label);
    }

    public static void openOsmDirectionsInBrowser(Context context,
                                                  double originLat, double originLng,
                                                  double destLat, double destLng) {
        String osmUrl = String.format(Locale.US,
                "https://www.openstreetmap.org/directions?engine=fossgis_osrm_car&route=%f%%2C%f%%3B%f%%2C%f",
                originLat, originLng, destLat, destLng);
        Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(osmUrl));
        try {
            context.startActivity(browserIntent);
        } catch (Exception e) {
            Toast.makeText(context, "No browser app found", Toast.LENGTH_SHORT).show();
        }
    }

    public static void openExternalMapApp(Context context, double lat, double lng, String label) {
        String encodedLabel = Uri.encode(label != null ? label : "Destination");
        Uri geoUri = Uri.parse(String.format(Locale.US, "geo:%f,%f?q=%f,%f(%s)",
                lat, lng, lat, lng, encodedLabel));
        Intent mapIntent = new Intent(Intent.ACTION_VIEW, geoUri);
        try {
            if (mapIntent.resolveActivity(context.getPackageManager()) != null) {
                context.startActivity(mapIntent);
                return;
            }
        } catch (Exception ignored) {}
        Toast.makeText(context, "No external maps app available", Toast.LENGTH_SHORT).show();
    }

    public static void shareService(Context context, ServiceItem item, boolean bangla) {
        StringBuilder sb = new StringBuilder();
        sb.append(item.getName(bangla)).append("\n");
        sb.append(CategoryUtil.getDisplayName(item.category, bangla)).append("\n");
        if (item.addressLine != null && !item.addressLine.isEmpty()) {
            sb.append(item.addressLine).append("\n");
        }
        String phone = item.getPrimaryPhone();
        if (phone != null && !phone.isEmpty()) {
            sb.append("Phone: ").append(phone).append("\n");
        }
        if (item.hasCoordinates()) {
            sb.append(String.format(Locale.US,
                    "Map: https://www.openstreetmap.org/?mlat=%f&mlon=%f#map=16/%f/%f",
                    item.latitude, item.longitude, item.latitude, item.longitude));
        }

        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_SUBJECT, item.getName(bangla));
        share.putExtra(Intent.EXTRA_TEXT, sb.toString());
        context.startActivity(Intent.createChooser(share, "Share service"));
    }
}
