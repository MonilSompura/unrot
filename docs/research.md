# Making Unrot work: research, other apps, loopholes, plan

*December 2026. Every number below comes from the linked source. Items marked "unverified" are
from memory or secondary sources.*

## In short

1. **Limits work; counters alone don't.** Showing people their usage changes little. Limits they
   can't instantly undo cut use by about 16% over 12 weeks.
2. **A pause with a one-tap "Close" is the cheapest big win.** In the one sec field study, 36% of
   attempts to open an app were abandoned at the pause. Total opens fell 57% over 6 weeks.
3. **People bypass their own limits.** The common routes are raising the limit, switching off
   the blocker, changing the clock, or using a browser or another app. Unrot has most of these
   holes today (table 3).
4. **Strict lockouts work, but people dislike them.** In one study only 13.9% preferred the
   strictest mode, so strictness should stay opt-in (Beast Mode).
5. **Make progress visible outside the app.** Most exits from a feed come from outside it. A
   widget, a daily summary and in-feed "you've watched 20" cues are how people actually notice.

---

## 1. What the research says

| Study | Design | Key result | What it means for Unrot |
|---|---|---|---|
| Grüning et al. 2023, *PNAS* ([doi](https://doi.org/10.1073/pnas.2213114120)) | 6-week field study, N=280 (no control group); experiment N=500 | A 10-second pause plus a "dismiss" button: 36% of attempts abandoned, opens −57% after 6 weeks. The **dismiss option** was the strongest part. A generic 3-second message did nothing. | Add a pause with a one-tap **Close** before Reels. Let users write their own reason. |
| Kim et al. 2019, *CHI* (LocknType) ([doi](https://doi.org/10.1145/3290605.3300927)) | 3-week field study, N=40 | Launches abandoned: tap OK 12.9%, type 10 digits 26.5%, type 30 digits 46.2%. | The more effort it takes to get in, the more people give up. Raise the effort on repeat opens. |
| Kim et al. 2019, *IMWUT* (GoalKeeper) ([doi](https://doi.org/10.1145/3314403)) | 4-week within-subject, N=36 | Weekday use cut: warning 32 min/day (not significant), weak lockout 50, strong lockout 74. Frustration rose; only 13.9% preferred strong. | Strict mode works but must stay **opt-in**. |
| Allcott, Gentzkow & Song 2022, *AER* ([doi](https://doi.org/10.1257/aer.20210867), [pdf](https://web.stanford.edu/~gentzkow/research/DigitalAddiction.pdf)) | RCT on Android, N=1,938 | Limits where **loosening applies the next day**: −22 min/day (−16%) over 12 weeks; 78% kept binding limits. About 12 min/day moved to other apps. Self-control problems explain 31% of use. | Raising a limit should apply **tomorrow**; lowering it applies now. Watch for use moving to other apps. |
| Meinhardt et al. 2026, *IMWUT* ([doi](https://doi.org/10.1145/3831979)) | Randomized 7-day field study, N=104, Accessibility-based, Reels/Shorts/TikTok | After 15 min, an explicit pop-up ended sessions faster than gradual visual friction (hazard ratio 0.71). Ignored pop-ups lost their effect; 13.7% came back within 5 minutes. | Keep a clear block screen, and add a **cooldown before re-entry**. |
| Rixen et al. 2023, *PACM-HCI* ([doi](https://doi.org/10.1145/3604275)); Zhang et al. 2022, *CHI* ([pdf](https://faculty.washington.edu/alexisr/chirp.pdf)) | Field N=46; within-subject N=31 | Most exits from infinite feeds came from outside the app. "You're caught up" cues raised users' sense of control; dashboards did not. | Put **stopping cues inside the feed** (e.g. every 20 reels) instead of relying on stats in the app. |
| Zimmermann & Sobolev 2023, *CBSN* ([doi](https://doi.org/10.1089/cyber.2022.0027)) | RCT, N=112, about 3 weeks | Grayscale: about 50 min/day below a monitoring-only control (which didn't drop). Limits people could override made no difference on average. | Only showing the count isn't enough. Suggest grayscale. |
| Olson et al. 2022, *IJMHA* ([doi](https://doi.org/10.1007/s11469-022-00826-w)) | RCT, N=70 | Self-chosen nudges (grayscale, notifications off, phone away at night): −57 vs −11 min/day; better sleep. | A one-time **setup checklist**. |
| Ko et al. 2015, *CSCW* (NUGU) ([doi](https://doi.org/10.1145/2675133.2675244)) | 3 weeks, N=62 | Group goals: 234→177 min/day (d=0.99); solo goals not significant. | **Friends and squads** are worth building. |
| Ko et al. 2016, *CHI* (Lock n' LoL) ([pdf](https://ic.kaist.ac.kr/publications/papers/ko2016lock.pdf)) | Deployment, N=976 | A shared 5-minute "unlimit" was used in 44% of sessions, mostly for messages, and was judged appropriate. | A scarce emergency break is the right idea. |
| Hiniker et al. 2016, *CHI* (MyTime) ([doi](https://doi.org/10.1145/2858036.2858403)) | 2-week deployment, N=23 | Apps users rated "waste of time" fell 21%; apps they valued didn't change. | Let users pick **which surfaces** to limit (as Unrot already does). |
| Kovacs et al. 2018–2021 (HabitLab) ([doi](https://doi.org/10.1145/3274364), [arXiv](https://arxiv.org/abs/2101.11743)) | Logs from 217 to 8,000+ users | Static nudges fade. Rotating them cut time 34% but doubled uninstalls; 73% had dropped interventions by the 200th visit. | Plan for drift: **lock settings** (Beast Mode) and vary the friction. |
| Chiossi et al. 2023, *CHI* ([arXiv](https://arxiv.org/abs/2302.03714)); Nguyen et al. 2025, *Psychol. Bull.* ([doi](https://doi.org/10.1037/bul0000498)) | Lab N=60; meta-analysis of 71 studies | 10 min of TikTok-style video impaired memory for intentions. Short-video use correlates with worse attention (r=−.38). | Short-form video deserves the strictest treatment. |
| Pieh et al. 2025, *BMC Med* ([doi](https://doi.org/10.1186/s12916-025-03944-z)); He et al. 2020, *PLoS One* ([doi](https://doi.org/10.1371/journal.pone.0228756)) | RCT N=111 (3 weeks); pilot RCT N=38 | Capping use at 2 h/day improved depression, sleep, stress and wellbeing (the effect faded by week 7). No phone 30 min before bed: fell asleep 12 min sooner. | Keep limits permanent, and add a **bedtime mode**. |

Weak spots in the evidence: most trials run 4 weeks or less with student samples. Nobody has
tested a reel-*count* limit. The one sec field study had no control group. Whether the time saved
just moves to other apps is disputed (Allcott: about half did; Kovacs: none).

## 2. What other apps do

| App | What it does | Price | Worth copying | How people get around it |
|---|---|---|---|---|
| [one sec](https://one-sec.app/faq) | A pause before the app opens, then another after X minutes | Free for 1 app; $19.99/yr | A friend sets the lock code | Using the browser version |
| [Opal](https://www.opalapp.com/pricing) | Time and open-count limits; Deep Focus can't be cancelled | Free for 3 rules; $99.99/yr | **Limits on how many times you open an app** | Apps already open stay unblocked |
| [ScreenZen](https://www.screenzen.co) | A delay that grows with each open; settings lock; streaks | Free | A waiting period before limits can be changed | Changing the clock on Android |
| [Freedom](https://support.freedom.to/en/articles/1802927-locked-mode) | Locked Mode with time zone locked; Device Admin stops uninstalling | $39.99/yr | Covers about 40 Android browsers | Repeating the break |
| [AppBlock](https://appblock.app/how-to-use-strict-mode-2) | Strict Mode locks Settings, recent apps, split screen and reinstalling | $30–60/yr | Unlock only while charging, after a cooldown, or with someone's approval | Picture-in-picture |
| [Clearspace](https://www.getclearspace.com) | Do push-ups to unlock | $50/yr | A partner is alerted if you break the rule or delete the app | — |
| [Brick](https://getbrick.com/pages/faq) / [Unpluq](https://unpluq.com/pages/faq) | A physical key or tag you have to tap to unlock | $59 / $59.99/yr | The key lives in another room | Deleting the app; battery savers kill it |
| [BrainPal](https://brainpalapp.ai) | Reel counter (Lite apps too); "brain" picture; friend battles | ₹99/mo | Counting Instagram/Facebook Lite too | No anti-bypass features listed |
| [BePresent](https://www.bepresentapp.com) | Group sessions, Beast Mode, money stakes, rewards | $25–60/yr | Stakes and groups | Using Safari |
| [YouTube](https://support.google.com/youtube/answer/16671528) | A Shorts feed limit (since Oct 2025), can be set to 0 | Free | — | "Dismiss" or "ignore" |
| [Instagram](https://techcrunch.com/2022/02/21/instagram-limits-daily-time-limits) | Daily limit reminder, at least 30 min | Free | — | It's only a reminder for adults |

Common ways around blockers, with the best counter for each:

| Bypass | Counter |
|---|---|
| Switching off the permission | Block Settings, or let a friend hold the code |
| Raising the limit or pressing "ignore" | Cooldowns and waits that grow |
| Uninstalling | Device Admin; alert a partner |
| Using the browser | Cover browsers too |
| Using another app (Lite, modded clients) | Cover more packages |
| Changing the clock | Lock the time / measure elapsed time instead |
| Picture-in-picture or split screen | Lock those modes too |
| Repeating the break | Make breaks scarce or let users turn them off |

## 3. Loopholes in Unrot today

| # | Loophole | How someone does it | Severity | Fix |
|---|---|---|---|---|
| 1 | **"Reset today"** wipes the counts | Developer section → Reset today | ✅ Fixed | Debug builds only, and hidden in Beast Mode |
| 2 | **Raise a limit or switch blocking off** instantly | − / + buttons and the switch, any time (Beast Mode only locks after the limit is used) | ✅ Fixed | Loosening (more reels or minutes; a time limit, blocking or Beast Mode switched off) applies the next day; tightening applies now and cancels it. In the first 24 hours every change applies at once (the Allcott design) |
| 3 | **Switch off the accessibility service or force-stop Unrot** | Settings → Accessibility, or App info → Force stop (Android 17 then turns the service off) | ✅ Fixed (detected) | A heartbeat and Android's exit reasons find the gap: "Unrot was off for 2 h 10 min today (force-stopped)", and an "Unrot is off" notification. Still open: blocking those settings pages in Beast Mode |
| 4 | **Change the date or time** | Set the clock forward: a new day with fresh limits and a new weekly break. Set it back: a 5-minute break lasts hours | ✅ Fixed | A trusted clock: within a boot, jumps over 5 minutes are ignored (`elapsedRealtime`); across restarts it never goes back. Known gap: clock forward, then restart the phone |
| 5 | **Other apps and browsers** | Instagram Lite, Facebook Reels, Snapchat Spotlight, instagram.com/reels or youtube.com/shorts in Chrome, ReVanced. (TikTok now has a whole-app timer.) | 🔴 High | Add packages once their view IDs are verified ([not covered yet](#5-not-covered-yet)), then browsers |
| 6 | **Picture-in-picture** | Press Home on a blocked Short; it keeps playing | 🟠 Medium | Treat a PiP window as the same surface |
| 7 | **Silent breakage** | An Instagram update renames views, or a battery saver kills the service. Counting stops and nobody notices | 🟠 Medium | A "protection health" check; warn when the feed hasn't been seen for a while |
| 8 | **Re-entry right after a block** | Leave and come back straight away | 🟡 Low | A cooldown after a block |
| 9 | **Stories and others' profile grids** | Unlimited by design | 🟡 Low (your choice) | Optional timers later |

## 4. The plan (easiest to see the effect first)

| When | Change | Why (evidence) | Effort |
|---|---|---|---|
| **Now** | Close loopholes 1, 2, 4 | Allcott (loosen tomorrow); ScreenZen and Freedom (clock) | S |
| **Now** | **Pause before Reels**: 5–10 s, with your own reason and one big **Close** button, showing "Opened 7× today" | Grüning (36% abandon, −57% opens); LocknType (effort works) | M |
| ✅ **Done** | **See it without opening the app**: a home-screen widget (reels, a thin bar, time left on Home and Explore) and a 7-day chart in the app with "Yesterday 23 reels · −30% vs the day before". Still to do: that summary as a daily notification | Rixen and Zhang (exits come from outside the feed) | M |
| **Next** | **Stopping cues in the feed**: a soft card every 20 reels ("20 reels. Keep going?") | Rixen and Zhang; Meinhardt (explicit beats gradual) | S |
| **Next** | **Cooldown** after a block or a long session (e.g. 30 min) | Meinhardt (13.7% came back within 5 min) | S |
| **Next** | **Protection check**: alert when the service is off, log "off" gaps, guide battery settings | Unpluq and AppBlock docs; silent failure is why people quit | M |
| **Done** | Cover **TikTok**: one whole-app timer for both of its packages, no view IDs needed | Allcott (about 12 min/day moved to other apps); BrainPal | M |
| **Next** | Cover **Instagram Lite, Facebook Reels** once their view IDs are verified ([not covered yet](#5-not-covered-yet)) | Allcott (use moves to other apps); BrainPal | M |
| ✅ **Done** | **Setup checklist** ("Make it stick"): grayscale, Instagram notifications off, keep Unrot running, phone out of the bedroom. Still to do: a bedtime cutoff | Olson (−57 min/day), Zimmermann & Sobolev, He (sleep) | S |
| **Later** | **Friends and squads**, partner-held unlock code | NUGU (d=0.99); one sec and Clearspace partner features | L |
| **Dropped** | Blocking Unrot's App-info or Accessibility pages, or Device Admin against uninstalling: Google Play forbids using Accessibility to stop people disabling or uninstalling an app. Unrot records and shows the off time instead | Play permissions policy | — |
| **Later** | Browsers, PiP, remote parser updates (needs internet: a trade-off with "no internet") | AppBlock (PiP), Freedom (browsers) | L |

**Keep:** blocking only the surface that ran out, with Messages always open. MyTime found people
keep apps they value, and in Castelo et al. 2025 ([doi](https://doi.org/10.1093/pnasnexus/pgaf017))
only 25.5% complied with a full mobile-internet block. Also keep the scarce emergency break
(Lock n' LoL) and Beast Mode staying opt-in (GoalKeeper).

## 5. Not covered yet

Unrot listens only to the packages in `detector_config.xml`: Instagram (`com.instagram.android`),
YouTube (`com.google.android.youtube`) and TikTok (`com.zhiliaoapp.musically` and
`com.ss.android.ugc.trill`). TikTok's whole UI is a short-video feed, so it has one timer for the
whole app (15 minutes a day by default, shared by both packages) instead of a reel count; that
needs no view IDs. Covering more apps matters because use moves: in Allcott et al. 2022 about
12 min/day moved to other apps, and BrainPal counts the Lite apps too.

| App | Why it isn't covered | What adding it takes |
|---|---|---|
| Instagram Lite | No verified view IDs for its reels feed or tabs, so Unrot can't tell Reels from Messages. Timing the whole app would block Messages too. | A text-free dump of its Reels and Home screens from a real phone (`uiautomator dump`, then `tools/uiautomator_to_fixture.py`); feed and tab IDs in `parser_ids.json`; the package in `detector_config.xml` and the privacy copy; a replay test. |
| Facebook Reels | Same: no verified view IDs. Reels is one part of the Facebook app, so a whole-app timer would block all of Facebook. | Same as Instagram Lite. |

Also not covered: Snapchat Spotlight, browsers (instagram.com/reels, youtube.com/shorts) and modded
clients such as ReVanced (loophole 5). TikTok's timer is unit-tested but not yet tried on a phone
([test log](testing.md)).

## 6. Using the time you win back

Blocking frees time; these studies say what helps people spend it well.

| Study | Design | Key result | What Unrot does with it |
|---|---|---|---|
| Gollwitzer & Sheeran 2006 ([doi](https://doi.org/10.1016/S0065-2601(06)38002-1)); Sheeran 2025 ([doi](https://doi.org/10.1080/10463283.2024.2334563)) | Meta-analyses, 94 and 642 tests | "If X, then I will Y" plans: d=.65; stronger with if-then wording and when the plan is seen again at the moment of the urge | An if-then plan shown on the pause and block screens |
| Adriaanse et al. 2011 ([doi](https://doi.org/10.1177/0146167210390523)) | Experiments | "If X, then *not* Y" plans backfired | The plan always names a replacement, never just "don't scroll" |
| Hansen et al. 2026, preprint ([doi](https://doi.org/10.31234/osf.io/ruvp3_v2)) | Field RCT, 269 teens | Planning when opening the app cut daily use 33.8%; reflection alone ≈ 0 | Plan at the urge, not only a weekly review |
| Brailovskaia et al. 2022 ([doi](https://doi.org/10.1007/s10389-022-01751-x)) | RCT, N=642 | Less social media **plus** 30 min of activity worked best and lasted 6 months | Offline blocks with a named activity |
| Castelo et al. 2025 ([doi](https://doi.org/10.1093/pnasnexus/pgaf017)) | RCT, n=467 | Gains partly came through more socialising, exercise and time in nature | Ideas lean on walking, outside and people |
| Hu 2026, Li 2025, Zhou 2024, Feng 2026 (meta-analyses) | Correlational | Problem use goes with boredom (r=.41), stress (.40), procrastination (.38), loneliness (.29) | The menu starts with "Bored, stressed, lonely or avoiding something?" |
| Albulescu 2022 ([doi](https://doi.org/10.1371/journal.pone.0272460)); Edwards 2018 ([doi](https://doi.org/10.15171/hpp.2018.23)); Balban 2023 ([doi](https://doi.org/10.1016/j.xcrm.2022.100895)) | Meta-analysis N=2,335; RCTs | Micro-breaks raise vigour (d=.36); a 10-min walk lifts mood; 5 min of cyclic sighing beat mindfulness | A 2–10 minute menu with a built-in breathing guide |
| Liu et al. 2023 ([doi](https://doi.org/10.1037/pspi0000402)); Allcott et al. 2020 ([doi](https://doi.org/10.1257/aer.20190658)) | Experiments; deactivation RCT | People value being reached out to more than senders expect; leaving Facebook increased socialising | "Send someone a one-line hello" |
| Harkin et al. 2016 ([doi](https://doi.org/10.1037/bul0000025)) | Meta-analysis, 138 studies | Monitoring progress d=.40, larger when it's recorded | A log of what you did instead, and a weekly review |
| Silverman & Barasch 2023 ([doi](https://doi.org/10.1093/jcr/ucac029)); Milkman et al. 2021 ([doi](https://doi.org/10.1038/s41586-021-04128-4)) | 7 studies; megastudy N=61,293 | Broken streaks cut engagement; repair helps. Rewarding a return after a miss did best | A forgiving streak with freezes and a welcome back |
| Thrul et al. 2025 ([doi](https://doi.org/10.1037/ppm0000574)) | Reanalysis | Breaks under a week did worse (d=−.18); a week or more did better (d=.16) | 7-day challenges rather than one-off days |

Other apps: one sec suggests "healthy alternatives" at the interruption; Opal asks for an intention
before a break; ScreenZen lets people "earn" opens by breathing or journaling; Forest grows a tree
while you're offline; Duolingo's streak freezes keep people coming back.
