# Test log

What has been checked, on what, and what hasn't been checked yet.

## 2026-12-13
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

## Bubble (2026-12-13, emulator, temporary YouTube-Home timer)
- On a timed tab the bubble is a ⏱ icon only (94 px wide). Tap expands it into "Today · Reels ·
  Home 1:40 left" with live timers; it collapses after about 6 s.
- Drag to (260, 1500): centre landed at (255, 1507); the spot is saved and restored after leaving
  and reopening the app. Hold saves a screen dump without moving or expanding it.

## On the phone (2026-12-13, Instagram)
- Unrot recorded 76 s on Home and 109 s on Explore against 20-minute limits. Its log showed 13
  checks on Home, 32 on Explore and 18 on screens with no limit.
- With reels at 30/30, Reels was blocked while Home and Explore stayed open: each limit blocks
  only its own surface.

## TikTok (2026-12-14)
Not tried on a phone or the emulator yet. Unit tests cover the config (both packages share one
15-minute limit) and the whole-app surface (no tab bar is kept free). Still to check on a device: the
timer runs only while TikTok is on screen with the screen on, the block covers the whole screen,
**Go back** goes to the home screen, and the overlays disappear after leaving TikTok.
