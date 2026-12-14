# Security and privacy

Unrot runs an Accessibility service, so trust matters. What it does and doesn't do:
- **No internet permission:** the app itself can't send anything anywhere.
- **Reads only Instagram, YouTube and TikTok** (`com.instagram.android`, `com.google.android.youtube`,
  `com.zhiliaoapp.musically`, `com.ss.android.ugc.trill`). It reads their on-screen text and layout in
  memory to tell reels apart and to see which tab is open. It stores only counts, minutes and settings.
- **Nothing is read before you agree** to the disclosure inside the app.
- **No backups or phone-to-phone transfer** of its data.
- **Screen dumps exist only in debug builds** (hold the floating counter). Every text is replaced by a
  code before the dump is written, so even a dump holds no words.

## Reporting a vulnerability
Please **don't** open a public issue. Use GitHub's private reporting instead: the repo's
**Security** tab → **Report a vulnerability**. I'll reply as soon as I can.

Especially welcome: ways the app could leak screen content, read apps it shouldn't, or be used
by another app to read the screen.
