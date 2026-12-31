package com.helphub.java.data;

import androidx.annotation.NonNull;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.helphub.java.BuildConfig;
import com.helphub.java.model.EmergencyContact;
import com.helphub.java.model.LocationArea;
import com.helphub.java.model.SafetyTip;
import com.helphub.java.model.ServiceItem;
import com.helphub.java.util.AsyncUtil;
import com.helphub.java.util.DistanceUtil;

import java.io.IOException;
import java.lang.reflect.Type;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Asynchronous Supabase PostgREST repository.
 * Every network request, JSON parse, filter, distance calculation, and sort runs off the main thread.
 * Results are always posted back to the Android main thread.
 */
public class SupabaseRepository {

    public interface Callback<T> {
        void onSuccess(T result);
        void onError(String message);
    }

    public interface ResultTransformer<T> {
        T transform(T parsed);
    }

    private static volatile SupabaseRepository instance;

    private final OkHttpClient client;
    private final Gson gson;

    private static final String SERVICE_SELECT =
            "id,name_en,name_bn,category,description_en,description_bn,address_line,area_name,"
                    + "division_id,district_id,upazila_id,latitude,longitude,opening_hours_text,"
                    + "availability_status,verification_status,listing_tier,is_emergency_core,"
                    + "is_active,source_note,"
                    + "service_phone_numbers(id,service_id,label_en,label_bn,phone_number,is_primary,is_verified,sort_order),"
                    + "service_vehicle_types(vehicle_type)";

    private SupabaseRepository() {
        client = new OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(12, TimeUnit.SECONDS)
                .writeTimeout(10, TimeUnit.SECONDS)
                .callTimeout(15, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build();
        gson = new Gson();
    }

    public static SupabaseRepository getInstance() {
        if (instance == null) {
            synchronized (SupabaseRepository.class) {
                if (instance == null) {
                    instance = new SupabaseRepository();
                }
            }
        }
        return instance;
    }

    public static void cancelQuietly(Call call) {
        if (call != null && !call.isCanceled()) {
            try {
                call.cancel();
            } catch (Exception ignored) {}
        }
    }

    private String baseUrl() {
        String url = BuildConfig.SUPABASE_URL;
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private <T> Call executeGet(String pathAndQuery,
                                Type type,
                                ResultTransformer<T> backgroundTransform,
                                Callback<T> callback) {
        Request request = new Request.Builder()
                .url(baseUrl() + "/rest/v1/" + pathAndQuery)
                .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + BuildConfig.SUPABASE_ANON_KEY)
                .addHeader("Accept", "application/json")
                .build();

        Call call = client.newCall(request);
        call.enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(@NonNull Call c, @NonNull IOException e) {
                if (c.isCanceled()) return;
                String msg = e.getMessage() != null && !e.getMessage().isEmpty()
                        ? e.getMessage()
                        : "Network timeout. Check internet connection.";
                AsyncUtil.postMain(() -> callback.onError(msg));
            }

            @Override
            public void onResponse(@NonNull Call c, @NonNull Response response) {
                try (Response res = response) {
                    if (c.isCanceled()) return;
                    if (!res.isSuccessful() || res.body() == null) {
                        String msg = "Server error (" + res.code() + ")";
                        AsyncUtil.postMain(() -> callback.onError(msg));
                        return;
                    }
                    String body = res.body().string();
                    T parsed = gson.fromJson(body, type);
                    T finalResult = backgroundTransform != null ? backgroundTransform.transform(parsed) : parsed;
                    if (c.isCanceled()) return;
                    AsyncUtil.postMain(() -> callback.onSuccess(finalResult));
                } catch (IOException e) {
                    if (c.isCanceled()) return;
                    String msg = e.getMessage() != null ? e.getMessage() : "Network error. Please retry.";
                    AsyncUtil.postMain(() -> callback.onError(msg));
                } catch (Exception e) {
                    if (c.isCanceled()) return;
                    String msg = "Failed to parse data: " + e.getMessage();
                    AsyncUtil.postMain(() -> callback.onError(msg));
                }
            }
        });
        return call;
    }

    private String enc(String val) {
        return URLEncoder.encode(val, StandardCharsets.UTF_8);
    }

    public Call fetchDivisions(Callback<List<LocationArea>> callback) {
        Type type = new TypeToken<List<LocationArea>>() {}.getType();
        return executeGet(
                "divisions?select=id,code,name_en,name_bn,center_lat,center_lng&order=name_en.asc",
                type, null, callback);
    }

    public Call fetchDistricts(String divisionId, Callback<List<LocationArea>> callback) {
        Type type = new TypeToken<List<LocationArea>>() {}.getType();
        String query = "districts?select=id,division_id,code,name_en,name_bn,center_lat,center_lng"
                + "&division_id=eq." + enc(divisionId)
                + "&order=name_en.asc";
        return executeGet(query, type, null, callback);
    }

    public Call fetchUpazilas(String districtId, Callback<List<LocationArea>> callback) {
        Type type = new TypeToken<List<LocationArea>>() {}.getType();
        String query = "upazilas?select=id,district_id,division_id,code,name_en,name_bn,center_lat,center_lng"
                + "&district_id=eq." + enc(districtId)
                + "&order=name_en.asc";
        return executeGet(query, type, null, callback);
    }

    public Call fetchServices(String divisionId,
                              String districtId,
                              String upazilaId,
                              String category,
                              String searchQuery,
                              String vehicleType,
                              boolean ignoreLocation,
                              double refLat,
                              double refLng,
                              boolean requireCoordinates,
                              Callback<List<ServiceItem>> callback) {
        StringBuilder sb = new StringBuilder();
        sb.append("services?select=").append(SERVICE_SELECT);
        sb.append("&is_active=eq.true");

        if (!ignoreLocation) {
            if (upazilaId != null && !upazilaId.isEmpty()) {
                sb.append("&upazila_id=eq.").append(enc(upazilaId));
            } else if (districtId != null && !districtId.isEmpty()) {
                sb.append("&district_id=eq.").append(enc(districtId));
            } else if (divisionId != null && !divisionId.isEmpty()) {
                sb.append("&division_id=eq.").append(enc(divisionId));
            }
        }

        if (category != null && !category.isEmpty() && !"ALL".equalsIgnoreCase(category)) {
            sb.append("&category=eq.").append(enc(category));
        }

        sb.append("&order=is_emergency_core.desc,name_en.asc&limit=150");

        final String q = searchQuery != null ? searchQuery.trim().toLowerCase(Locale.ROOT) : "";
        final boolean filterVehicle = vehicleType != null && !vehicleType.isEmpty()
                && !"ALL".equalsIgnoreCase(vehicleType);

        Type type = new TypeToken<List<ServiceItem>>() {}.getType();
        return executeGet(sb.toString(), type, result -> {
            List<ServiceItem> processed = new ArrayList<>();
            if (result != null) {
                for (ServiceItem item : result) {
                    if (requireCoordinates && !item.hasCoordinates()) {
                        continue;
                    }
                    if (filterVehicle && !item.supportsVehicle(vehicleType)) {
                        continue;
                    }
                    if (!q.isEmpty()) {
                        String hay = ((item.nameEn != null ? item.nameEn : "") + " "
                                + (item.nameBn != null ? item.nameBn : "") + " "
                                + (item.category != null ? item.category : "") + " "
                                + (item.areaName != null ? item.areaName : "") + " "
                                + (item.addressLine != null ? item.addressLine : "") + " "
                                + (item.descriptionEn != null ? item.descriptionEn : ""))
                                .toLowerCase(Locale.ROOT);
                        if (!hay.contains(q)) {
                            continue;
                        }
                    }
                    item.distanceKm = item.hasCoordinates()
                            ? DistanceUtil.haversineKm(refLat, refLng, item.latitude, item.longitude)
                            : -1.0;
                    processed.add(item);
                }
                processed.sort(Comparator.comparingDouble(
                        (ServiceItem s) -> s.distanceKm < 0 ? 99999.0 : s.distanceKm));
            }
            return processed;
        }, callback);
    }

    public Call fetchEmergencyContacts(Callback<List<EmergencyContact>> callback) {
        Type type = new TypeToken<List<EmergencyContact>>() {}.getType();
        String query = "emergency_contacts?select=id,title_en,title_bn,category,phone_number,"
                + "description_en,description_bn,scope,division_id,district_id,priority,"
                + "verification_status,is_toll_free,is_active&is_active=eq.true&order=priority.asc&limit=20";
        return executeGet(query, type, null, callback);
    }

    public Call fetchSafetyTips(Callback<List<SafetyTip>> callback) {
        Type type = new TypeToken<List<SafetyTip>>() {}.getType();
        String query = "safety_tips?select=id,emergency_type,title_en,title_bn,summary_en,summary_bn,"
                + "steps_en,steps_bn,do_not_en,do_not_bn,priority&is_active=eq.true&order=priority.asc&limit=10";
        return executeGet(query, type, null, callback);
    }
}
