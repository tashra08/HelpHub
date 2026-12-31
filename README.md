# HelpHub (Java + XML)

*A platform designed to connect people with helpful services and community support.*

**Every service you need, one tap away**

HelpHub is an Android emergency and roadside assistance app built with **pure Java + XML** (no Kotlin, no Jetpack Compose). It connects directly to a live **Supabase (PostgreSQL) REST API** and uses **OpenStreetMap (osmdroid)** for free interactive maps and road routing with no paid API key required.

---

## Features

- **Cascading Location Selection:** Select **Division → District → Upazila** across Bangladesh, persisted with `SharedPreferences`, plus optional **GPS** detection via Android `LocationManager`.
- **Search & Nearby Services:** Debounced keyword search, category filter chips (`Hospital`, `Ambulance`, `Police`, `Fire & Rescue`, `Mechanic`, `Towing`, `Restaurant`, `Rest House`), pull-to-refresh, **All Bangladesh** toggle, and Haversine distance sorting.
- **Interactive OpenStreetMap:** Powered by **osmdroid 6.1.20** (`MAPNIK` tiles, free, no API key) with category-colored markers, batched overlay loading, and a quick preview card (**Call**, **Directions**, **Details**).
- **Vehicle Help:** Dedicated **Bike**, **Car**, and **Other** selector cards with Mechanic and Towing sub-filters.
- **Service Details & In-App Directions:** Full service info, phone numbers list, supported vehicle chips, embedded OSM mini-map, **Call Now**, **Share**, and an in-app **DirectionsActivity** powered by free **OSRM** road routing (plus optional **Open OSM Web** / **External App** launch).
- **Emergency Hotlines & Bilingual UI:** One-tap **999** button, live `emergency_contacts` hotlines (with offline `999` fallback), and **English / বাংলা** toggle.

---

## Tech Stack

- **Language & UI:** Java 17, XML Layouts, Material Components (`1.12.0`), ViewBinding
- **Networking & JSON:** OkHttp (`4.12.0`) async callbacks + Gson (`2.10.1`)
- **Backend / Database:** Supabase PostgreSQL via PostgREST API
- **Maps & Routing:** osmdroid (`6.1.20`) with OpenStreetMap tiles + OSRM public driving route API

---

## Supabase Database Tables

| Table | Purpose |
| --- | --- |
| `divisions` | 8 Bangladesh divisions with center coordinates |
| `districts` | 64 districts linked to `division_id` |
| `upazilas` | Upazilas linked to `district_id` and `division_id` |
| `services` | Active emergency & roadside services with coordinates and metadata |
| `service_phone_numbers` | Multiple phone numbers per service (primary/verified flags) |
| `service_vehicle_types` | Supported vehicle types (`BIKE`, `CAR`, `OTHER`) per service |
| `emergency_contacts` | National & regional emergency hotlines (`999`, `16263`, etc.) |
| `safety_tips` | Safety guidance table (modeled in `SafetyTip.java` / `fetchSafetyTips()`) |
| `service_media` | Service images metadata |

---

## Project Structure

```text
app/src/main/java/com/helphub/java/
├── HelpHubApp.java                 # Off-thread osmdroid config & cache setup
├── data/
│   ├── SupabaseRepository.java     # Async OkHttp + Gson PostgREST client
│   ├── AppState.java               # Shared state across tabs
│   └── LocationPreferences.java    # SharedPreferences persistence
├── model/
│   ├── ServiceItem.java
│   ├── ServicePhone.java
│   ├── ServiceVehicleType.java
│   ├── LocationArea.java
│   ├── EmergencyContact.java
│   └── SafetyTip.java
├── ui/
│   ├── MainActivity.java           # Lazy-loaded 4-tab navigation host
│   ├── HomeFragment.java           # Search, location spinners, GPS, hotlines
│   ├── NearbyFragment.java         # Filtered service list & distance sorting
│   ├── MapFragment.java            # Interactive OpenStreetMap + markers
│   ├── VehicleHelpFragment.java    # Bike / Car / Other roadside assistance
│   ├── ServiceDetailActivity.java  # Full service info + embedded OSM map
│   ├── DirectionsActivity.java     # In-app OSRM road route on OpenStreetMap
│   └── adapter/
│       ├── ServiceAdapter.java
│       └── QuickCategoryAdapter.java
└── util/
    ├── AsyncUtil.java              # Background executor & main-thread poster
    ├── OsmTileHelper.java          # OkHttp timeout tile downloader & safe bounds fit
    ├── CategoryUtil.java           # Category icons, colors, EN/BN labels
    ├── DistanceUtil.java           # Haversine distance & formatting
    └── IntentUtil.java             # Dialer, share, in-app directions, browser OSM
```

---

## Performance & ANR Prevention

- All Supabase REST requests, JSON parsing, filtering, and distance sorting run asynchronously off the main thread via OkHttp `enqueue`.
- `osmdroid` `Configuration.load(...)`, `SqlTileWriter`, and `MapTileProviderBasic` are initialized off-thread in `HelpHubApp` and `OsmTileHelper`.
- Custom `OkHttpTileDownloader` enforces explicit connect/read/call timeouts on map tiles.
- Replaced `MapView.zoomToBoundingBox()` with O(1) Web-Mercator math in `OsmTileHelper.fitPointsSafely()` to avoid `osmdroid 6.1.20`'s infinite-loop ANR (`Projection.getCloserPixel`) and single-point longitude wrap bug.
- Tabs are lazy-loaded in `MainActivity`, and map markers are added in small frame-paced batches (`25` per batch).

---

## Setup & Run

1. Open `HelpHubJava` in **Android Studio** (JDK 17, Android SDK 35).
2. Create `local.properties` in the project root with your SDK path:
   ```properties
   sdk.dir=C:/Users/<YourUser>/AppData/Local/Android/Sdk
   ```
3. Sync Gradle and run the `app` configuration on an emulator or Android device (API 24+).
4. Supabase credentials (`SUPABASE_URL` and the **publishable/anon** client key `SUPABASE_ANON_KEY`) are configured in `app/build.gradle` as `BuildConfig` fields. Ensure Row Level Security (RLS) is enabled on Supabase for public read access.
