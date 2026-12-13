# Unrot (test build)

Counts the Instagram Reels and YouTube Shorts you scroll, shows it as a "brain" score, and blocks
Reels and Shorts when your daily reel budget is used up. Android only. Free: no accounts, no
servers, no internet permission. Everything stays on the phone.

## What works now
- Live reel counter (Accessibility service) for Instagram Reels and YouTube Shorts
- Brain score (100% each morning, -0.5% per reel) and today's counts per app
- Daily reel budget (5–200), block screen with "Go back"
- Separate limits, each blocking only its own surface: a reel count for Reels/Shorts, and daily
  timers for Instagram Home (default 15 min) and Explore (default 10 min; 0 = off). The timer
  runs only while that tab is on screen and the screen is on. The block stops above the tab bar,
  so the other tabs (Messages, Profile, an unused Reels/Home/Explore) still work.
- A drag that snaps back to the same reel doesn't count (only a reel at rest is counted)
- Emergency break: 1 per week, 5 minutes, after a 10-second wait
- Beast Mode: no breaks, and settings lock once the budget is used
- Floating counter over Instagram/YouTube: shows the reel count, or a ⏱ icon on Home/Explore.
  Tap to expand into all of today's limits with live timers (collapses after 6 s), drag it
  anywhere (the spot is remembered), hold to save a screen dump for calibration

Not built yet: friends and battles (Supabase free tier, next step), iOS.

## Tested so far (2026-12-13)
On the Android 17 emulator with YouTube 21.18.164:
- Shorts counting: app counted 7, screen dumps show 7 distinct Shorts (10 swipes, 4 didn't
  advance). No count while a Short just plays.
- Block screen shows over Shorts with no "display over other apps" permission; no counting
  while blocked. "Go back" returns to YouTube Home, and the rest of YouTube stays usable.
- Home while blocked: block and bubble disappear (nothing stuck on the launcher).
- Emergency break: 10 s wait, then 5 min unblocked, counting resumes.
- Setup through Android's own Accessibility screens works.

- Partial drags (both directions, and holding mid-drag for 2 s) don't count; full swipes do.
  Each step matched the Shorts actually shown.

On a real Samsung phone (Android 17, Instagram 458.0.0.58.163):
- Counting and the Reels block worked in real use.
- Instagram's tab IDs (`feed_tab`, `search_tab`, `clips_tab`) and "selected" state confirmed;
  unit tests use those screens with all text removed.
- **Force-stopping the app turns its accessibility service off** (Android 17, seen on the phone
  and the emulator). Android Studio's Run force-stops the app, so after each Run turn it back on
  in Settings → Accessibility → Installed apps. Installing with `adb install -r` keeps it on.

Timers (emulator, using a temporary test config that timed YouTube's Home tab at 1 minute):
+25 s for 25 s on Home, +1 s for 20 s on Shorts, stopped at the limit; the block covered only
Home and ended exactly at the tab bar (y=2211); Shorts stayed usable; Home blocked again on return.

Not tested yet: Instagram Home/Explore timers on the phone, partial drags on
Instagram Reels, battery use, the end of a break re-blocking (unit tested only), APKs shared as
files ("restricted settings").

Known gaps:
- YouTube may move a blocked Short into picture-in-picture when you press Home; that one Short
  keeps playing in the small window (you can't swipe to more there).
- Counting compares the texts of the Short on screen; very fast flicking (under ~1 s per reel)
  can undercount.

## Run it

### Open in Android Studio
1. **File → Open** → select `~/unrot/android` (the `android` folder, not `unrot`).
2. Wait for Gradle sync to finish (first time downloads libraries).

### On your phone (best)
1. Phone: **Settings → About phone → tap "Build number" 7 times** → Developer options are on.
2. **Settings → Developer options → USB debugging** on.
3. Connect the USB cable, tap **Allow** on the phone.
4. In Android Studio pick your phone in the device list at the top, press **Run ▶**.

### Or on the emulator
**Device Manager → + → Pixel → a "Google Play" system image** → start it, sign in to the Play
Store, install Instagram and YouTube. Then **Run ▶**.

### Turn on counting
1. In Unrot tap **I agree, open Accessibility settings** → *Downloaded apps* →
   **Unrot reel counter** → on.
2. If the switch is greyed out ("Restricted setting"): **Settings → Apps → Unrot → ⋮ →
   Allow restricted settings**, then try again.
3. Set Unrot's battery use to **Unrestricted** (button in the app) so the phone doesn't stop it.

## Calibrate (week 1 goal: at least 95% accurate)
Instagram and YouTube view IDs are not public and change. In `app/src/main/assets/parser_ids.json`
the YouTube IDs are confirmed; the Instagram ones are **unverified guesses**.

1. Open Instagram Reels. The 🧠 bubble should appear top right.
2. Swipe 20 reels, counting by hand. Compare with the bubble.
3. If it stays at 0 or is off: hold the bubble while a reel plays (saves a screen dump), then in
   Unrot open **Calibration and debug → Show details**. Check "Feed view id" and the log. Use
   **Share** on the dump to send it to your computer.
4. Put the real feed ID into `parser_ids.json`. Dumps contain on-screen text (usernames,
   captions), so keep them private; to use them as test fixtures, anonymize them first:
   `python3 -I tools/anonymize_dumps.py OUT_DIR dump1.json dump2.json ...`
   (see `ReplayTest` for the YouTube session recorded this way).

Live logs: `adb logcat -s UnrotDetector UnrotOverlay`

## Command line
```bash
cd ~/unrot/android
./gradlew testDebugUnitTest assembleDebug          # tests + APK
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
Needs JDK 17+ (Android Studio's bundled JDK works). Versions: AGP 9.5.3, Gradle 9.7.1,
Kotlin 2.4.21, compileSdk 37.2, minSdk 26 (Android 8).

## Layout
```
android/app/src/main/java/app/unrot/
  detect/  ReelDetectorService (accessibility), FeedParser, ReelCounter, Snapshot, SnapJson
  block/   Budget rules, Overlays (bubble + block screen)
  data/    Store (SharedPreferences, on-device only)
  score/   BrainScore
  ui/      MainActivity, HomeScreen (Compose)
```
