package app.unrot.detect

import android.accessibilityservice.AccessibilityService
import app.unrot.BuildConfig
import android.content.Intent
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast
import app.unrot.block.BubbleState
import app.unrot.block.BubbleText
import app.unrot.block.Budget
import app.unrot.block.OffTime
import app.unrot.block.TimedUsage
import app.unrot.block.Overlays
import app.unrot.data.DebugInfo
import app.unrot.data.Protection
import app.unrot.data.Store
import app.unrot.data.TrustedTime
import java.io.File
import java.time.Instant
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Counts Reels/Shorts and blocks them over budget.
 *
 * Events arrive on the main thread and are handed to a worker thread. After scrolling stops (or
 * has gone on for a while, see [SettleSchedule]), the worker "settles": it finds the feed, reads
 * the current reel's signature, and lets [ReelCounter] decide whether a new reel was watched.
 * Overlays are drawn on the main thread. If anything is unclear, it fails open: overlays are
 * hidden, never left stuck on screen.
 */
class ReelDetectorService : AccessibilityService() {

    private sealed interface FeedResult {
        data class Found(val node: SnapNode) : FeedResult
        data object NotFound : FeedResult
        /** Couldn't check this time (rate-limited full-screen search). */
        data object Unknown : FeedResult
    }

    private val main = Handler(Looper.getMainLooper())
    private lateinit var workerThread: HandlerThread
    private lateinit var worker: Handler
    /** Screen dumps are slow (thousands of nodes); keep them off the counting thread. */
    private lateinit var dumpThread: HandlerThread
    private lateinit var dumper: Handler
    private lateinit var overlays: Overlays
    private lateinit var friction: FrictionController
    private var rules: Map<String, AppRule> = emptyMap()
    private var parsers: Map<String, FeedParser> = emptyMap()

    // Worker-thread state only (counter and learnedIds live in the companion, see below).
    private val eventCounts = HashMap<String, Long>()
    private val log = ArrayDeque<String>()
    private val settles = SettleSchedule()
    private var lastSettleAt = 0L
    private var lastFallbackAt = 0L
    private var polling = false
    private var lastFeedId: String? = null
    private var lastSignatureHash: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        Store.init(this)
        val loaded = assets.open(ParserConfig.ASSET).bufferedReader().use { ParserConfig.parse(it.readText()) }
        rules = ParserConfig.byPackage(loaded) // both TikTok packages map to one rule
        parsers = loaded.associate { it.pkg to FeedParser(it) }
        workerThread = HandlerThread("unrot-detector").apply { start() }
        worker = Handler(workerThread.looper)
        dumpThread = HandlerThread("unrot-dump").apply { start() }
        dumper = Handler(dumpThread.looper)
        overlays = Overlays(
            service = this,
            onBubbleLongPress = { dumper.postDelayed({ dumpScreen() }, DUMP_DELAY_MS) },
            bubblePosition = {
                Store.settings.value.let { if (it.bubbleX >= 0 && it.bubbleY >= 0) it.bubbleX to it.bubbleY else null }
            },
            onBubbleMoved = { x, y -> Store.updateSettings { it.copy(bubbleX = x, bubbleY = y) } },
            onGoBack = ::goBack,
            onStartBreak = ::startBreak,
        )
        friction = FrictionController(this, overlays, resettle = { worker.post { scheduleSettle(debounce = true) } }) { message ->
            worker.post { addLog(message) }
        }
        running = true
        Log.i(TAG, "connected")
        worker.post {
            addLog("Detector connected")
            publishDebug()
        }
        OffNotice.cancel(this)
        worker.post {
            // Before the first heartbeat: was Unrot off since the last one?
            Protection.onConnected(this)?.let { addLog("Was off ${OffTime.duration(it.seconds)} (${it.reason.label})") }
            publishDebug()
            worker.postDelayed(heartbeat, Protection.HEARTBEAT_MS)
        }
    }

    /** Proof of life once a minute, so a kill or force-stop shows up as a gap later. */
    private val heartbeat: Runnable = object : Runnable {
        override fun run() {
            Protection.heartbeat()
            worker.postDelayed(this, Protection.HEARTBEAT_MS)
        }
    }

    /** Switched off (Settings, the accessibility shortcut): note the time and say so. */
    override fun onUnbind(intent: Intent?): Boolean {
        Protection.onTurnedOff()
        OffNotice.show(this)
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!::worker.isInitialized) return
        if (!Store.consented.value) return // nothing is read before the user agrees in the app
        val pkg = event.packageName?.toString() ?: return
        if (pkg !in rules) return
        val type = event.eventType // copy now: the event object is recycled after this call
        worker.post { onEvent(type) }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        Log.i(TAG, "destroyed")
        running = false
        Protection.onTurnedOff()
        if (::overlays.isInitialized) overlays.hideAll()
        if (::workerThread.isInitialized) workerThread.quitSafely()
        if (::dumpThread.isInitialized) dumpThread.quitSafely()
        super.onDestroy()
    }

    // ---- worker thread ----

    private fun onEvent(type: Int) {
        val name = AccessibilityEvent.eventTypeToString(type)
        eventCounts[name] = (eventCounts[name] ?: 0L) + 1
        if (type != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) Log.d(TAG, "event $name")
        when (type) {
            AccessibilityEvent.TYPE_VIEW_SCROLLED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            -> scheduleSettle(debounce = true)
            // Content changes fire constantly while a video plays (and YouTube sends almost no
            // scroll events), so check about once a second without debouncing.
            else -> if (!settles.pending && SystemClock.uptimeMillis() - lastSettleAt > PERIODIC_CHECK_MS) {
                scheduleSettle(debounce = false)
            }
        }
    }

    private val settleRunnable = Runnable {
        settles.ran()
        try {
            settle()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Settle failed", e)
            addLog("Error: ${e.javaClass.simpleName}")
        }
    }

    /** [debounce]: wait for the scrolling to stop, up to a cap ([SettleSchedule]). */
    private fun scheduleSettle(debounce: Boolean) {
        val delay = settles.request(SystemClock.uptimeMillis(), debounce) ?: return
        worker.removeCallbacks(settleRunnable)
        worker.postDelayed(settleRunnable, delay)
    }

    private fun settle() {
        lastSettleAt = SystemClock.uptimeMillis()
        val decidedAt = blockGeneration // a Go back or Start break from here on wins over this check's block
        flushTime()
        val root = appRoot()
        val rule = root?.packageName?.toString()?.let(rules::get)
        if (root == null || rule == null) {
            main.post { overlays.hideAll() }
            return
        }
        val (w, h) = screenSize()
        val parser = parsers.getValue(rule.pkg)
        val result = locateFeed(root, rule, w, h)
        val tabs = tabsOn(root, parser)
        val settings = Store.settings.value
        val breaks = Store.breaks.value
        val now = TrustedTime.now() // a changed clock can't end a break early or stretch it
        var today = Store.refreshToday()
        var partCount = -1
        var motion: Motion? = null
        var counted = false

        // Which limit applies to this screen. Each limit blocks only its own surface.
        val surface: Surface? = when {
            result is FeedResult.Found || tabs.reelTabSelected -> Surface.Reels
            tabs.timedTab != null -> Surface.Timed(tabs.timedTab)
            result is FeedResult.NotFound || tabs.barVisible -> Surface.Free
            else -> null // can't tell: leave the block as it is
        }
        if (result is FeedResult.Found) lastFeedFoundAt = SystemClock.uptimeMillis()
        // Bedtime blocks Reels and the timed tabs at night (FrictionController).
        val bedtime = friction.bedtimeBlock(rule, surface == Surface.Reels || surface is Surface.Timed, tabs.barVisible, now, breaks.until)
        val blocking = bedtime != null || when (surface) {
            Surface.Reels -> Budget.shouldBlock(today.total, settings.budget, settings.blockEnabled, now, breaks.until)
            is Surface.Timed -> Budget.shouldBlockTime(
                today.secondsOn(surface.tab.surface), settings.limitMinutes(surface.tab), settings.blockEnabled, now, breaks.until,
            )
            Surface.Free, null -> false
        }
        // The pause before Reels and the stopping cue: nothing is counted while either is up.
        var gate = friction.onSettle(rule, onReels = surface == Surface.Reels, known = surface != null, blocked = blocking)

        if (result is FeedResult.Found) {
            lastFeedId = result.node.viewId
            val parts = parser.reelParts(result.node, w, h)
            lastSignatureHash = parts.takeIf { it.isNotEmpty() }?.hashCode()?.let(Integer::toHexString)
            partCount = parts.size
            motion = parser.motion(result.node)
            counted = !blocking && gate.letsCount && counter.onFeedSettled(rule.pkg, parts, motion)
            if (counted) {
                today = Store.increment(rule.pkg)
                app.unrot.ui.widget.WidgetUpdater.request(this, now = true)
                addLog("+1 ${rule.label} (today ${today.total})")
                val usedUp = Budget.shouldBlock(today.total, settings.budget, settings.blockEnabled, now, breaks.until)
                gate = friction.onCounted(rule, gate, blockedNext = usedUp)
            }
        }
        if (surface is Surface.Timed && !blocking) startTicking()
        Log.d(
            TAG,
            "settle ${rule.pkg} result=${result.javaClass.simpleName} surface=$surface feed=$lastFeedId sig=$lastSignatureHash " +
                "parts=$partCount motion=$motion counted=$counted blocking=$blocking today=${today.total}",
        )
        publishDebug()

        val breakAvailable = Budget.breakAvailable(settings.beastMode, breaks.lastWeek, Budget.isoWeek(TrustedTime.dateOf(now)))
        val content = bedtime ?: if (blocking) blockContent(surface!!, rule, today, settings, tabs.barVisible) else null
        if (content != null) goHomeOnGoBack = surface is Surface.Timed && surface.tab.wholeApp
        val bubble = bubbleState(rule, today, settings, (surface as? Surface.Timed)?.tab)
        val card = gate
        main.post {
            when {
                // Decided before a Go back or Start break: skip it, a fresh settle is on its way.
                content != null -> if (decidedAt == blockGeneration) overlays.showBlock(content, breakAvailable, tabs.barTop)
                surface != null -> overlays.hideBlock()
            }
            friction.render(card, tabs.barTop)
            // The block screen already shows the count; keep the bubble out of the way there.
            if (settings.bubbleEnabled && !overlays.blockVisible) overlays.showBubble(bubble) else overlays.hideBubble()
            if (overlays.anyVisible) worker.post(::startPolling)
        }
    }

    private sealed interface Surface {
        data object Reels : Surface
        data class Timed(val tab: TimedTab) : Surface
        /** Messages, Profile, anything without a limit. */
        data object Free : Surface
    }

    private fun blockContent(
        surface: Surface,
        rule: AppRule,
        today: app.unrot.data.Today,
        settings: app.unrot.data.AppSettings,
        tabBar: Boolean,
    ): Overlays.BlockContent {
        val rest = if (tabBar) {
            "The rest of ${rule.appName} still works: use the tabs below."
        } else {
            "Put the phone down for a bit. Your brain will thank you."
        }
        return when (surface) {
            is Surface.Timed -> {
                val limit = settings.limitMinutes(surface.tab)
                val name = surface.tab.label.removePrefix(rule.appName).trim().ifEmpty { surface.tab.label }
                Overlays.BlockContent(
                    figure = (today.secondsOn(surface.tab.surface) / 60).toString(),
                    caption = "of $limit ${if (limit == 1) "minute" else "minutes"} on $name",
                    title = "That's your $name time for today",
                    message = rest,
                )
            }
            else -> Overlays.BlockContent(
                figure = today.total.toString(),
                caption = "of ${settings.budget} reels",
                title = "That's your reels for today",
                message = rest,
            )
        }
    }

    /**
     * Finds the app's bottom tabs. A tab is matched by view ID, or by its label for apps whose
     * tabs have no IDs ("desc:Home": a node whose description is exactly "Home", in the bottom
     * fifth of the screen).
     */
    private fun tabsOn(root: AccessibilityNodeInfo, parser: FeedParser): TabState {
        val screenH = screenSize().second
        val found = parser.tabIds.flatMap { id ->
            if (id.startsWith(DESC_PREFIX)) {
                val label = id.removePrefix(DESC_PREFIX)
                root.findAccessibilityNodeInfosByText(label)
                    .filter { it.contentDescription?.toString() == label }
                    .map { Snapshot.of(it, 0, 1).copy(viewId = id) }
                    .filter { it.bounds.top >= screenH * 0.8 }
            } else {
                root.findAccessibilityNodeInfosByViewId(id).map { Snapshot.of(it, 0, 1) }
            }
        }
        return parser.tabState(found)
    }

    // ---- timer for Home / Explore (worker thread)

    private var ticking = false
    private var lastTickAt = 0L
    private var lastFeedFoundAt = 0L
    private var pendingSurface: String? = null
    private var pendingMillis = 0L

    /** Counts time once a second while a timed tab (Instagram Home or Explore) or a timed app (TikTok) is on screen. */
    private fun startTicking() {
        if (ticking) return
        ticking = true
        lastTickAt = SystemClock.uptimeMillis()
        worker.postDelayed(tickRunnable, TICK_MS)
    }

    private val tickRunnable: Runnable = object : Runnable {
        override fun run() {
            val now = SystemClock.uptimeMillis()
            val elapsed = (now - lastTickAt).coerceIn(0, MAX_TICK_GAP_MS) // a long gap (sleep) doesn't count
            lastTickAt = now
            val root = if (screenOn()) appRoot() else null
            val rule = root?.packageName?.toString()?.let(rules::get)
            val tab = if (root != null && rule != null) tabsOn(root, parsers.getValue(rule.pkg)).timedTab else null
            if (tab == null || overlays.blockVisible) {
                flushTime()
                ticking = false
                return
            }
            // Reels opened from Home count as reels, not Home time.
            if (now - lastFeedFoundAt > REELS_GRACE_MS) addTime(tab.surface, elapsed)
            val settings = Store.settings.value
            val used = liveSeconds(tab.surface, Store.today.value)
            if (settings.bubbleEnabled) {
                val bubble = bubbleState(rule!!, Store.today.value, settings, tab)
                main.post { if (!overlays.blockVisible) overlays.showBubble(bubble) }
            }
            if (Budget.shouldBlockTime(used, settings.limitMinutes(tab), settings.blockEnabled, TrustedTime.now(), Store.breaks.value.until)) {
                flushTime()
                ticking = false
                scheduleSettle(debounce = false) // shows the block soon, even while the screen keeps scrolling
                return
            }
            worker.postDelayed(this, TICK_MS)
        }
    }

    /** Seconds used today on [surface], including time counted but not saved yet. */
    private fun liveSeconds(surface: String, today: app.unrot.data.Today): Int =
        today.secondsOn(surface) + if (pendingSurface == surface) (pendingMillis / 1000).toInt() else 0

    private fun bubbleState(rule: AppRule, today: app.unrot.data.Today, settings: app.unrot.data.AppSettings, current: TimedTab?): BubbleState {
        val timed = rule.timedTabs.map { tab ->
            TimedUsage(
                surface = tab.surface,
                name = tab.label.removePrefix(rule.appName).trim().ifEmpty { tab.label },
                usedSeconds = liveSeconds(tab.surface, today),
                limitMinutes = settings.limitMinutes(tab),
            )
        }
        return BubbleText.build(today.total, settings.budget, timed, current?.surface)
    }

    private fun addTime(surface: String, millis: Long) {
        if (pendingSurface != surface) flushTime()
        pendingSurface = surface
        pendingMillis += millis
        if (pendingMillis >= FLUSH_MS) flushTime()
    }

    /** Saves whole seconds counted so far; keeps the remainder. */
    private fun flushTime() {
        val surface = pendingSurface ?: return
        val seconds = (pendingMillis / 1000).toInt()
        if (seconds > 0) {
            Store.addSeconds(surface, seconds)
            app.unrot.ui.widget.WidgetUpdater.request(this) // throttled: at most every 30 s
            pendingMillis -= seconds * 1000L
        }
    }

    private fun screenOn(): Boolean = getSystemService(PowerManager::class.java)?.isInteractive != false

    private fun locateFeed(root: AccessibilityNodeInfo, rule: AppRule, w: Int, h: Int): FeedResult {
        if (!rule.countsReels) return FeedResult.NotFound // timed as a whole (TikTok): no feed to search for
        val parser = parsers.getValue(rule.pkg)
        // Config IDs first, in order (the scrolling list before a single page, so motion can be
        // read), then an ID learned from the hints on this phone.
        for (id in (rule.feedIds + listOfNotNull(learnedIds[rule.pkg])).distinct()) {
            for (node in root.findAccessibilityNodeInfosByViewId(id)) {
                val snap = Snapshot.of(node, FEED_DEPTH, FEED_NODES)
                if (parser.isFeed(snap, w, h)) {
                    confirmed.add(rule.pkg)
                    return FeedResult.Found(snap)
                }
            }
        }
        // Once a feed ID has worked on this phone, missing it means we're not in the feed.
        if (rule.pkg in confirmed) return FeedResult.NotFound

        // Otherwise search the whole screen for an ID hint, at most every few seconds.
        val now = SystemClock.uptimeMillis()
        if (now - lastFallbackAt < FALLBACK_INTERVAL_MS) return FeedResult.Unknown
        lastFallbackAt = now
        // Search by layout only (no text), then read just the feed it finds.
        val shape = parser.findFeed(Snapshot.of(root, ROOT_DEPTH, ROOT_NODES, withText = false), w, h) ?: return FeedResult.NotFound
        val found = shape.viewId?.let { id ->
            root.findAccessibilityNodeInfosByViewId(id).map { Snapshot.of(it, FEED_DEPTH, FEED_NODES) }.firstOrNull { parser.isFeed(it, w, h) }
        } ?: return FeedResult.NotFound
        found.viewId?.let {
            learnedIds[rule.pkg] = it
            confirmed.add(rule.pkg)
            addLog("Learned feed id $it")
        }
        return FeedResult.Found(found)
    }

    /** Hide overlays as soon as the user leaves the apps in [rules] (we get no events from other apps). */
    private fun startPolling() {
        if (polling) return
        polling = true
        worker.postDelayed(pollRunnable, POLL_MS)
    }

    private val pollRunnable: Runnable = object : Runnable {
        override fun run() {
            if (!overlays.anyVisible) {
                polling = false
                return
            }
            val pkg = appRoot()?.packageName?.toString()
            if (pkg == null || pkg !in rules) {
                main.post { overlays.hideAll() }
                polling = false
                return
            }
            worker.postDelayed(this, POLL_MS)
        }
    }

    /** Root of the app the user is in, skipping our own overlay windows (e.g. while touching them). */
    private fun appRoot(): AccessibilityNodeInfo? {
        val active = rootInActiveWindow
        if (active != null && active.packageName?.toString() != packageName) return active
        return windows
            .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            .mapNotNull { it.root }
            .firstOrNull { it.packageName?.toString() != packageName }
    }

    private fun dumpScreen() {
        if (!BuildConfig.DEBUG) return // calibration tool: debug builds only
        val root = appRoot()
        if (root == null || root.packageName?.toString() !in rules) {
            toast("Nothing to save")
            return
        }
        val (w, h) = screenSize()
        val dump = ScreenDump(
            pkg = root.packageName?.toString(),
            screenW = w,
            screenH = h,
            savedAt = Instant.now().toString(),
            // Texts become tokens before anything is written: a dump never holds words.
            root = Tokens.scrub(Snapshot.of(root, DUMP_DEPTH, DUMP_NODES), Store.dumpSalt()),
        )
        val dir = File(filesDir, DUMPS_DIR).apply { mkdirs() }
        val file = File(dir, "${dump.pkg ?: "unknown"}-${System.currentTimeMillis()}.json")
        file.writeText(SnapJson.encode(dump))
        val ids = dump.root.walk().mapNotNull { it.viewId }.distinct().count()
        Log.i(TAG, "Saved ${file.absolutePath}")
        worker.post {
            addLog("Saved ${file.name} ($ids view ids)")
            publishDebug()
        }
        toast("Screen saved")
    }

    // ---- main thread (overlay buttons) ----

    /** Set with each block. Back may not leave an app blocked as a whole (TikTok), so Home does. */
    @Volatile private var goHomeOnGoBack = false

    /** Goes up with Go back and Start break, so a block decided before the tap isn't shown after it. */
    @Volatile private var blockGeneration = 0L

    private fun goBack() {
        blockGeneration++
        performGlobalAction(if (goHomeOnGoBack) GLOBAL_ACTION_HOME else GLOBAL_ACTION_BACK)
        overlays.hideBlock()
        worker.post { scheduleSettle(debounce = true) }
    }

    private fun startBreak() {
        Store.startBreak(TrustedTime.now())
        blockGeneration++ // after the break is saved: a check that sees the new generation sees the break
        overlays.hideBlock()
        worker.post {
            addLog("Break started (${Budget.BREAK_MINUTES} min)")
            scheduleSettle(debounce = true)
        }
    }

    // ---- helpers ----

    private fun screenSize(): Pair<Int, Int> =
        resources.displayMetrics.let { it.widthPixels to it.heightPixels }

    private fun addLog(message: String) {
        log.addFirst("${LocalTime.now().format(TIME)}  $message")
        while (log.size > LOG_SIZE) log.removeLast()
    }

    private fun publishDebug() = Store.publishDebug(
        DebugInfo(eventCounts.toMap(), lastFeedId, lastSignatureHash, learnedIds.toMap(), log.toList()),
    )

    private fun toast(message: String) {
        main.post { Toast.makeText(this, message, Toast.LENGTH_SHORT).show() }
    }

    companion object {
        const val DUMPS_DIR = "dumps"
        @Volatile var running = false
            private set

        // Kept across service restarts in the same process, so a restart doesn't re-count the reel on screen.
        private val counter = ReelCounter()
        private val learnedIds = java.util.concurrent.ConcurrentHashMap<String, String>()
        private val confirmed: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

        private const val TAG = "UnrotDetector"
        private const val DESC_PREFIX = "desc:"
        private const val TICK_MS = 1000L
        private const val MAX_TICK_GAP_MS = 2000L
        private const val FLUSH_MS = 5000L
        private const val REELS_GRACE_MS = 2500L
        private const val PERIODIC_CHECK_MS = 600L
        private const val FALLBACK_INTERVAL_MS = 3000L
        private const val POLL_MS = 1000L
        private const val DUMP_DELAY_MS = 400L
        private const val FEED_DEPTH = 14
        private const val FEED_NODES = 300
        private const val ROOT_DEPTH = 40
        private const val ROOT_NODES = 1500
        private const val DUMP_DEPTH = 80
        private const val DUMP_NODES = 2500
        private const val LOG_SIZE = 30
        private val TIME = DateTimeFormatter.ofPattern("HH:mm:ss")
    }
}
