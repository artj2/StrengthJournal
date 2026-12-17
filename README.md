# Strength Journal

An Android strength training journal and multi-sport training log built for Garmin watch users. Pull your completed workouts directly from **Garmin Connect** using the official read-only **Garmin Connect Personal API**, inspect chronological exercise blocks and set-by-set history, track local progression notes, and view all your activities in a weekly training calendar.

---

## Features

### Training Log (`Log` Tab — Default Home)
- **Weekly Activity Calendar:** Downwards-scrollable Monday–Sunday weekly rows (newest week at the top) with weekly total active duration, optional weekly distance total (`km`/`mi`, hidden when `0`), and a today indicator.
- **Multi-Sport Support:** Displays strength sessions alongside running, hiking, walking, cycling, swimming, rowing, climbing, yoga, skiing, racquet sports, cardio, and any other Garmin activity types.
- **Duration-Scaled Activity Icons:** Color-coded circles scaled by activity duration with crisp sport icons. Multi-activity days cluster tightly (up to 4 individually scaled circles with smaller sessions in front, plus a centered `+N` badge for 5+).
- **Dynamic Activity Filter & Weekly Distance Toggles:** Multi-select filter dropdown built automatically from your synced activity types, updating weekly duration and distance totals live, plus persisted **Running** (on by default), **Hiking**, and **Walking** toggles controlling which activities count toward each week's distance total.
- **One-Tap Inspection:**
  - Single strength session opens **Workout Detail** directly.
  - Single non-strength session opens an **Activity Summary** sheet (duration, distance, average pace or speed, average/max heart rate, elevation gain, and calories).
  - Multi-activity days open a **Day Activities** sheet listing every session for that date.

### Workouts (`Workouts` Tab)
- **Full Workout Cards:** Lists every synced strength workout with date, duration, routine name, note indicator, and **every** exercise performed.
- **Search & Multi-Select Routine Filter:** Search across both routine names and exercises, or tap the right-end filter icon in the search bar to filter by one or more workout routines with live narrowing.
- **Chronological Workout Detail:** View exercises in **strict chronological blocks** (preserving supersets and repeated blocks) with sets, reps or timed durations (e.g., `45s`), and weights (`kg`, `lbs`, or `BW`), automatically hiding Garmin `REST` intervals.
- **Per-Workout Re-Sync:** Re-fetch a single workout from Garmin Connect if you edited reps or weights in Garmin Connect after uploading — while preserving all local notes.
- **Local Notes & Hide/Restore:** Add per-workout notes locally and hide accidental recordings so they never reappear on future syncs (restorable anytime from Settings).

### Exercises (`Exercises` Tab)
- **Last-Session Summary at a Glance:** Each exercise shows its muscle groups and a compact summary of the most recent session (`Date · sets × reps · weight`, showing `MMM d` within 12 months or `yyyy` if older, `~` for averaged reps/weights when sets vary, and `(+BW)` when a session mixes bodyweight and weighted sets).
- **Granular Muscle-Group Filtering:** Multi-select search-bar filter across 11 muscle groups (**Chest**, **Back**, **Shoulders**, **Biceps**, **Triceps**, **Quads**, **Hamstrings**, **Glutes**, **Calves**, **Core**, **Full Body**, plus **Other** fallback) automatically classified from Garmin FIT categories, compound-lift rules, and keyword fallbacks.
- **Custom Local Muscle Overrides:** Tap **Muscle groups** on any exercise's history screen to customize its muscle groups locally (with **Reset to auto**), surviving syncs and re-syncs.
- **Clean Exercise History:** Full newest-first timeline of every time you performed an exercise across all routines, with routine filtering, originating-workout highlighting, and persistent per-exercise notes.

### Plan (`Plan` Tab)
- **Clipboard JSON Weekly Plans:** Paste a weekly training plan JSON directly from your clipboard (completely separate from Garmin Connect data) with validation and replace confirmation if a date range already exists.
- **Multi-Week Storage & Switcher:** Store multiple imported weeks locally, automatically selecting the week covering today's date, with a bottom-sheet week switcher and per-week deletion.
- **Week Overview & Workout Checkboxes:** Displays the plan title, phase, focus, planned volume metrics, collapsible **Notes & HR Zones**, and 7 day cards highlighting **Today** with local completion checkboxes per workout.
- **Detailed Session Views:** Tap any planned workout to open its dedicated detail screen synced with the **Done** toggle — supporting structured **Run** steps (including nested `Repeat` blocks), numbered **Strength** exercises (sets, reps, weight/load, rest, tempo, split, RIR, prescriptions, cues, and structured levels), **Foot** sessions (collapsible rest/progression guidance and level tables), and **Rest** days.
- **Swipeable Workouts Companion (Strength Plans):** While viewing a planned **Strength** workout, swipe right to browse past **Workouts**, open a specific **Workout Detail**, or inspect **Exercise History**, then swipe left to return to your planned workout and swipe right again right back to where you left off.

### Navigation & Settings
- **Swipeable 4-Tab Layout:** Compact `60 dp` Material 3 bottom bar (**Workouts | Log | Exercises | Plan**, with **Log** as default home) featuring finger-tracked swiping, smooth direct slides between non-adjacent tabs without flashing intermediate screens, and native Android slide transitions across detail and settings screens.
- **Garmin Personal API Key & Expiry Tracking:** Select your key's active duration (**30 days**, **90 days**, **180 days**, or **1 year**) when saving so the app displays remaining days and warns when your key is expiring within 7 days or has expired. Includes a **Test connection** check.
- **Flexible Sync Range:** Choose how far back **Synchronise** looks using presets (**12 months**, **6 months**, **1 month**, **None**) or a custom date picker. Ongoing syncs only fetch brand-new activities.
- **Independent Units:** Separate toggles for **Weight unit** (`kg` / `lbs`, default `kg`) and **Distance unit** (`km` / `mi`, default `km`).

---

## Getting Started & Garmin Connect Setup

Strength Journal uses the official, read-only **Garmin Connect Personal API** (`https://personal.connectapi.garmin.com`) — your Garmin password is never requested or stored.

1. **Generate a Personal API Key:**
   - Sign in to **Garmin Connect Web** in your browser.
   - Open **Account Settings** and navigate to **Personal API Key**.
   - Create a new Personal API Key and note the validity period you select (**30 days**, **90 days**, **180 days**, or **1 year**).
2. **Configure Strength Journal:**
   - Open the app and tap the **Settings** gear icon in the top bar.
   - Under **Garmin Connect**, tap **Set key**, paste your Personal API Key, select the matching active duration, and tap **Save**.
   - Tap **Test connection** to verify token exchange succeeds.
3. **Choose Your Sync Range & Sync:**
   - Under **Sync Start Date**, pick a preset (**12 months**, **6 months**, **1 month**, **None**) or a **Custom date**.
   - Return to **Training Log** or **Workouts** and tap the top-bar **Sync** icon (`↻`) to pull your strength workouts and other Garmin activities.

---

## Building & Installing

### Requirements
- **Android Device:** Android 14+ (`minSdk = 34`, `targetSdk = 36`)
- **JDK:** Java 21
- **Android Studio** (or Android SDK Platform 36 + Build-Tools 36)

### Build from Source
```bash
git clone https://github.com/artj2/StrengthJournal.git
cd StrengthJournal
./gradlew assembleDebug
```

The debug APK will be generated at `app/build/outputs/apk/debug/app-debug.apk`. You can also open the project directly in Android Studio and run it on your device.

---

## Architecture & Tech Stack

- **Language & UI:** Kotlin, Jetpack Compose, Material 3 (dynamic color on Android 14+), Navigation Compose, `HorizontalPager`
- **Architecture:** Single-activity MVVM with `ViewModel` / `AndroidViewModel` and reactive `StateFlow` pipelines
- **Local Storage:**
  - **Room (with KSP)** for strength workouts, chronological `exercise_sets`, non-strength `garmin_activities`, local workout/exercise notes, custom muscle-group overrides, and separate locally imported `training_plan_weeks` (with non-destructive schema migrations)
  - **DataStore Preferences** for display units, sync range, and API key expiration metadata
  - **Android Keystore (AES-256-GCM)** for encrypting the stored Garmin Personal API Key locally
- **Networking & Decoding:**
  - **OkHttp** for Garmin Connect Personal API token exchange, paginated activity search, and activity file downloads
  - **Official Garmin FIT SDK (`com.garmin:fit`)** for decoding strength training `.fit` files (`SetMesg`, `ExerciseTitleMesg`, and Garmin's 51 official exercise name catalogs)

---

## Privacy & Disclaimer

- **Unofficial App:** Strength Journal is an independent personal project and is **not** affiliated with, endorsed by, or sponsored by Garmin Ltd. or its subsidiaries.
- **On-Device Storage Only:** All synced workouts, activities, local notes, and overrides are stored strictly on your device. The app only communicates with Garmin's official Personal API (`personal.connectapi.garmin.com`) when you manually trigger a sync, workout re-sync, or connection test.
- **Credential Security:** Your Garmin Personal API Key is encrypted using the Android Keystore and stored in a dedicated DataStore excluded from Android cloud backup and device transfer.

---

## License

All rights reserved. This repository is shared for personal reference and inspection; redistribution or commercial use without permission is not granted.
