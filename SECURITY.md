# Security and privacy

Unrot runs an Accessibility service, so trust matters. What it promises:
- **No internet permission:** nothing can leave the phone.
- It only listens to Instagram, YouTube and TikTok: exactly the packages `com.instagram.android`,
  `com.google.android.youtube`, `com.zhiliaoapp.musically` and `com.ss.android.ugc.trill`
  (`detector_config.xml`). It keeps counts, settings and seconds used, and never stores messages
  or video content.
- Screen dumps are saved only when you hold the floating counter. They stay in the app's private
  storage until you delete them or share them yourself.

## Reporting a vulnerability
Please **don't** open a public issue. Use GitHub's private reporting instead: the repo's
**Security** tab → **Report a vulnerability**. I'll reply as soon as I can.

Especially welcome: ways the app could leak screen content, read apps it shouldn't, or be used
by another app to read the screen.
