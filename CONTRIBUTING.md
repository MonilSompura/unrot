# Contributing to Unrot

Thanks for helping people scroll less. Unrot is a small test build, so keep changes focused.

## Get it running
```bash
cd android
./gradlew testDebugUnitTest lintDebug assembleDebug
```
You need JDK 17+ and the Android SDK (compileSdk 37.2). Opening `android/` in Android Studio
works too. To try it on a phone, see the [README](README.md#build-and-run).

## Ground rules
- **Privacy first.** Unrot has no internet permission and keeps only counts on the phone. Don't
  add permissions, network calls or analytics without discussing it in an issue first.
- **No personal data in the repo.** Screen dumps contain usernames and captions. Turn them into
  text-free fixtures before committing: `python3 -I tools/anonymize_dumps.py OUT_DIR dump.json`.
- **Evidence over taste.** Changes to counting or blocking should come with a unit test, ideally a
  replay of a real (anonymized) screen. New ideas are easier to accept with a study or a working
  example behind them ([research notes](docs/research.md)).
- **Fail open.** If the app can't tell what's on screen, it must never leave a block stuck on
  screen.

## Where things live
| Area | Files |
|---|---|
| Finding the feed, motion, tabs | `detect/FeedParser.kt`, `assets/parser_ids.json` |
| Deciding when a reel is new | `detect/ReelCounter.kt` |
| Limits, breaks, Beast Mode | `block/Budget.kt` |
| Block screen and floating counter | `block/Overlays.kt`, `block/BubbleText.kt` |
| Screens | `ui/` |

## When Instagram or YouTube changes
1. Hold the floating counter on the broken screen to save a dump.
2. Anonymize it, then add it under `app/src/test/resources/dumps/`.
3. Fix the IDs in `parser_ids.json` or the parser, and add a replay test.

## Pull requests
Keep them small, describe how you tested, and fill in the privacy check in the template.
