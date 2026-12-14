<div align="center">

# 🧠 Unrot

**Scroll less. See it happen.**

Unrot counts the Instagram Reels and YouTube Shorts you watch, and times Instagram Home, Explore
and TikTok. When a limit runs out it blocks only what ran out, so Instagram Messages still work.

[![Android CI](https://github.com/MonilSompura/unrot/actions/workflows/android.yml/badge.svg)](https://github.com/MonilSompura/unrot/actions/workflows/android.yml)
![Android 8+](https://img.shields.io/badge/Android-8%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4)
![No internet permission](https://img.shields.io/badge/internet%20permission-none-success)
![Status: test build](https://img.shields.io/badge/status-test%20build-orange)

<img src="docs/screenshots/home-light.png" width="200" alt="Home screen, light" />
<img src="docs/screenshots/home-dark.png" width="200" alt="Home screen, dark" />
<img src="docs/screenshots/limits.png" width="200" alt="Today and limits" />
<img src="docs/screenshots/setup.png" width="200" alt="Turning on counting" />

</div>

## Why

Short-form video is built to never end. Studies find that limits people can't instantly undo
cut use by about 16%, and a short pause with a one-tap "Close" stops about a third of app opens
([research notes](docs/research.md)). Unrot brings those ideas to the feeds that matter most and
leaves the rest of the app alone.

## Features

| | |
|---|---|
| 🎞️ **Reel counter** | Counts each reel or Short you actually land on. Drags that snap back and reels that just keep playing don't count. |
| ⏱️ **Timers for Home, Explore and TikTok** | Separate daily minutes for Instagram Home and Explore, and one limit for all of TikTok. A timer runs only while its tab or app is on screen and the screen is on. |
| 🚫 **Blocks only what ran out** | Each limit blocks only its own surface. The block stops above Instagram's tab bar, so Messages and Profile stay one tap away. TikTok's block covers the whole app. |
| 🫧 **Floating counter** | Shows your reel count, or a ⏱ icon on Home, Explore and TikTok. Tap it to see all of today's limits, and drag it anywhere. |
| 📱 **Home-screen widget** | Today's reels against your budget with a thin bar, your brain, and the time left on Home, Explore and TikTok, without opening the app. |
| 📊 **Last 7 days** | Reels per day against your budget, minutes on Home and Explore, and yesterday compared with the day before. |
| ✅ **Make it stick** | A short checklist: grayscale, Instagram notifications off, keep Unrot running, phone out of the bedroom. |
| 🧠 **Brain score** | Starts at 100% each morning and drops a little with every reel. |
| 🆘 **Emergency break** | 5 minutes, once a week, after a 10-second wait. |
| 😈 **Beast Mode** | No breaks, and no changes once a limit is used. |
| 🔒 **Private by design** | No account, no servers, **no internet permission**. It reads the screen text of Instagram, YouTube and TikTok in memory to tell reels apart, and stores only counts and minutes. Nothing runs until you agree in the app. |

## How it works

An Android `AccessibilityService` that listens **only** to Instagram, YouTube and TikTok: the
packages `com.instagram.android`, `com.google.android.youtube`, `com.zhiliaoapp.musically` and
`com.ss.android.ugc.trill` (`detector_config.xml`).

1. It finds the full-screen reels list by its view ID (`parser_ids.json`).
2. It reads the texts of the reel on screen (channel, title, like count). It ignores labels that
   appear on every reel, like "Share" and "Remix", which it learns per app.
3. It counts a new reel when those texts change **and** the list is at rest. A drag that snaps
   back never counts.
4. It reads which bottom tab is selected (`feed_tab`, `search_tab`, `clips_tab`) to time Home and
   Explore.
5. TikTok's whole UI is a short-video feed, so it needs no view IDs: Unrot times the whole app
   while it's on screen, with one limit for both of its packages. When that runs out, the block
   covers the full screen and **Go back** goes to the home screen.
6. It draws the block screen and the bubble as accessibility overlays, so it doesn't need the
   "display over other apps" permission.

Details: [`detect/`](android/app/src/main/java/app/unrot/detect) ·
[test log](docs/testing.md) · [calibration](docs/calibration.md)

### Not covered yet

- **Instagram Lite and Facebook Reels.** There are no verified view IDs for their reels feeds,
  so Unrot can't tell Reels from the rest of those apps, and timing the whole app would block
  everything else in them too. They need screen dumps from a real phone first
  ([details](docs/research.md#5-not-covered-yet)).
- Snapchat Spotlight, browsers (instagram.com/reels, youtube.com/shorts) and modded clients.

## Build and run

Requires Android Studio (or JDK 17+) and the Android SDK; the project uses compileSdk 37.2.

```bash
git clone https://github.com/MonilSompura/unrot.git
cd unrot/android
./gradlew testDebugUnitTest assembleDebug        # 55 unit tests + debug APK
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Or open the `android/` folder in Android Studio and press **Run ▶**.

**Then on the phone:** Unrot → **Turn on** → *Installed apps* → **Unrot reel counter** → On →
Allow. Then set Unrot's battery use to **Unrestricted**.

- **Switch greyed out?** App info → ⋮ → *Allow restricted settings*.
- **Android 17:** force-stopping the app (including Android Studio's Run) switches its
  accessibility service off. Turn it back on afterwards; `adb install -r` keeps it on.

## Project layout

```
android/app/src/main/java/app/unrot/
  detect/   ReelDetectorService, FeedParser (feed, motion, tabs), ReelCounter, Snapshot
  block/    Budget rules, Overlays (bubble + block screen), BubbleText
  data/     Store: settings and today's counts (SharedPreferences, on-device only)
  score/    BrainScore
  ui/       Compose screens and theme; widget/ is the home-screen widget
android/app/src/test/   unit tests + replays of real screens (all text anonymized)
tools/                  scripts that turn screen dumps into text-free test fixtures
docs/                   research, test log, calibration, screenshots
```

## Roadmap

Next up, from the [research notes](docs/research.md#4-the-plan-easiest-to-see-the-effect-first):
- ✅ Done: self-bypasses closed. Loosening a limit applies tomorrow, changing the clock is ignored,
  and Unrot shows how long it was off ([loopholes 1–4](docs/research.md#3-loopholes-in-unrot-today)).
- A pause before Reels, with a one-tap **Close**.
- A daily summary notification ("Yesterday 23 reels, −30%").
- Stopping cues inside the feed, and a cooldown after a block.
- Cover Instagram Lite and Facebook Reels ([not covered yet](#not-covered-yet)).
- Friends and squads.

## Contributing

Issues and ideas are welcome: see [CONTRIBUTING.md](CONTRIBUTING.md). If Instagram or YouTube
changes and counting breaks, use the **Detection broke** issue template.

## License

Not licensed yet: this is a test build and all rights are reserved for now.
