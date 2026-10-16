# IronLog

A dark-theme Android workout tracker. Everything is stored locally on the phone —
no account, no network. The only permission it asks for is notifications, for the
rest timer.

Built with Kotlin, Jetpack Compose (Material 3 Expressive) and Room.

---

## Running it

You need **Android Studio** (any recent version — it bundles the Android SDK and
Gradle). JDK 17 is already required and already installed on this machine.

1. Open Android Studio → **Open** → select this folder (`IronLog`).
2. Wait for the first Gradle sync. It downloads the SDK, Gradle 9.6 and the
   dependencies — several minutes the first time, then cached.
3. Plug in your phone with **USB debugging** on
   (Settings → About phone → tap *Build number* 7×, then Developer options → USB debugging),
   or pair it over Wi-Fi via Developer options → **Wireless debugging**.
4. Pick your device in the toolbar dropdown and press **Run** (▶).

The Gradle *wrapper jar* is deliberately not included (it is a binary). Android
Studio reads `gradle/wrapper/gradle-wrapper.properties` and handles this itself.
If you ever want to build from the command line, run `gradle wrapper` once in
this folder first (Gradle 9.x), then `./gradlew assembleDebug`. JDK 17+ is required;
Android Studio's bundled JBR works.

To build an APK you can install without a cable:
**Build → Build Bundle(s) / APK(s) → Build APK(s)** →
`app/build/outputs/apk/debug/app-debug.apk`.

---

## Features

| What you asked for | How it works |
| --- | --- |
| **Daily streak** | A run of days that survives rest days: up to 2 per Monday-Sunday week are allowed, so training 5 days a week keeps it going. The 3rd missed day in the same week ends it. Today never counts against you until it is over. The streak card shows how many rest days are left this week. |
| **Workout templates** | Save the workouts you repeat ("Push day", "Legs A") from Today -> *Create a template*, or with the bookmark button on any logged session. Start one from Today (or from an empty day) and the last session of that same template is copied in: same exercises, sets, kg and reps, ready to edit. Pick *New* for a blank session. |
| **Body part selection** | Chest, Shoulders, Back, Legs, Biceps, Triceps, Abs, Cardio. |
| **Multiple body parts per day** | The *day* is the container, not the body part. Add anything you like to one date; the editor groups exercises under a coloured header per body part. |
| **Common exercises per body part** | 94 built in (13 chest, 12 shoulders, 13 back, 14 legs, 11 biceps, 11 triceps, 10 abs, 10 cardio). You can also add your own via **Custom** in the picker — they are saved and reappear in the library. |
| **Month folders** | The History tab lists a folder card per month (sessions, exercises, total volume). Tap in to see that month's sessions. |
| **Set / weight rows** | Each exercise holds as many rows as you want. Weighted moves log **kg + reps**; cardio moves automatically switch to **minutes + km**. Adding a set carries the previous row's numbers forward so you usually only tweak one number. |
| **Icons** | Hand-drawn vector icons for each body part and each equipment type (barbell, dumbbell, machine, cable, bodyweight, cardio). Every body part has its own accent colour used consistently throughout. |
| **Edit saved workouts** | Everything is editable in place and saves as you type. Delete a set, an exercise, or a whole session. |
| **Dark theme** | Dark only — the system light/dark setting is ignored, so it looks identical everywhere. |
| **Android 16** | `minSdk 26`, `targetSdk 36`, compiled against API 37. Android 16-only features are version-gated, so older phones still run everything else. |
| **Daily quote** | 72 built-in lines, picked from the date so it's stable all day and rotates at midnight. No network. |

### Android 16 features

- **Live Update rest timer** — tap **Rest** on an exercise card after a set. The countdown
  docks at the bottom of the editor (a wavy ring that drains, with −15 / +15 / skip) and,
  outside the app, becomes an Android 16 *Live Update*: a promoted notification with a
  status-bar chip that ticks down by itself, a progress bar, and *+30s* / *Skip* actions.
  Adjusting a rest makes that length the default for the next one (starts at 90 s).
  It runs as a foreground service so it keeps going on a locked screen, and buzzes at
  the end. Promotion can be switched off per app in system settings ("Live notifications").
- **Envelope haptics** — Android 16 lets apps shape a vibration's intensity and sharpness
  over time. IronLog uses that for: a tick when you add a set, ticks in the last 3 s of
  a rest, a double swell when the rest is over, and a deep thump when you type a new
  **personal best** (a weight heavier than anything logged for that exercise on earlier
  days — the set number turns orange and shows *PR*). Older phones fall back to haptic
  primitives or plain clicks.
- **Material 3 Expressive** — the Android 16 design language: springy expressive motion
  scheme, the short navigation bar, shape-morphing buttons, and wavy progress bars on
  the Progress tab.
- **Predictive back** — targeting API 36, the back gesture previews the screen you're
  returning to before you let go.

### Extras

- **Progress tab** — total sessions, sets, volume, best streak, and a volume-by-body-part bar chart showing your actual split.
- Empty days are never saved: if you open a date and add nothing, no record is created.
- Deleting the last exercise of a day removes the day too, so it can't pad your streak.

---

## Project layout

```
app/src/main/java/com/ironlog/app/
├─ MainActivity.kt              edge-to-edge setup, theme entry point
├─ IronLogApplication.kt        Application + AppContainer (manual DI)
├─ core/Dates.kt                ISO date <-> label helpers, number formatting
├─ core/Haptics.kt              signature vibrations (Android 16 envelopes + fallbacks)
├─ rest/                        rest timer state + Live Update foreground service
├─ domain/Streak.kt             streak maths (pure, no Android deps)
├─ data/
│  ├─ WorkoutRepository.kt      all writes; transactions live here
│  ├─ local/                    Room entities, DAO, database
│  └─ model/                    BodyPart, Equipment, ExerciseCatalog, Quotes
└─ ui/
   ├─ IronLogApp.kt             NavHost + bottom bar
   ├─ theme/                    dark colour scheme + type scale
   ├─ icons/AppIcons.kt         drawable/ImageVector icon abstraction
   ├─ components/Common.kt      chips, badges, stat tiles, compact number field
   └─ screens/                  Today, History, Month, WorkoutEditor, Picker, Progress
```

Each screen file holds its own ViewModel next to the composable — the app is small
enough that splitting them across packages costs more than it saves.

---

## Notes

- Weights are in **kg**. To switch to lb, change the `"KG"` column label in
  `WorkoutEditorScreen.kt` and the `" kg"` suffixes — the stored numbers are unitless.
- The database is `ironlog.db`, included in Android auto-backup.
- There is **no destructive-migration fallback**. If you change a Room entity,
  bump `version` in `IronLogDatabase.kt` and add a migration, otherwise the app
  will throw on launch rather than quietly deleting your training history.
- The Today screen reads the date when it opens. If you leave the app open across
  midnight, reopen it to roll over.
