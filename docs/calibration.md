# Calibrating detection

Goal: at least 95% of reels counted.
Instagram and YouTube view IDs are not public and change. In `app/src/main/assets/parser_ids.json`
the YouTube IDs are confirmed; the Instagram ones are **unverified guesses**.

1. Open Instagram Reels. The 🧠 bubble should appear top right.
2. Swipe 20 reels, counting by hand. Compare with the bubble.
3. If it stays at 0 or is off: hold the bubble while a reel plays (saves a screen dump), then in
   Unrot open **Developer → Show details**. Check "Feed view id" and the log. Use
   **Share** on the dump to send it to your computer.
4. Put the real feed ID into `parser_ids.json`. Dumps contain on-screen text (usernames,
   captions), so keep them private; to use them as test fixtures, anonymize them first:
   `python3 -I tools/anonymize_dumps.py OUT_DIR dump1.json dump2.json ...`
   (see `ReplayTest` for the YouTube session recorded this way).

Live logs: `adb logcat -s UnrotDetector UnrotOverlay`
