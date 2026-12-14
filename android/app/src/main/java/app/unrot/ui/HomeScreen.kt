package app.unrot.ui

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.unrot.BuildConfig
import app.unrot.block.BubbleText
import app.unrot.block.Budget
import app.unrot.block.OffTime
import app.unrot.block.SettingChanges.Limit
import app.unrot.block.TimedUsage
import app.unrot.data.AppSettings
import app.unrot.data.BreakState
import app.unrot.data.DebugInfo
import app.unrot.data.LimitChanges
import app.unrot.data.Protection
import app.unrot.data.Store
import app.unrot.data.Today
import app.unrot.data.TrustedTime
import app.unrot.detect.AppRule
import app.unrot.detect.ParserConfig
import app.unrot.detect.TimedTab
import app.unrot.score.BrainScore
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun HomeScreen() {
    val context = LocalContext.current
    val settings by Store.settings.collectAsStateWithLifecycle()
    val today by Store.today.collectAsStateWithLifecycle()
    val breaks by Store.breaks.collectAsStateWithLifecycle()
    val debug by Store.debug.collectAsStateWithLifecycle()
    val off by Protection.today.collectAsStateWithLifecycle()
    val rules = remember { loadRules(context) }
    val labels = remember(rules) { rules.filter { it.countsReels }.associate { it.pkg to it.label } }
    val timedTabs = remember(rules) { rules.flatMap { it.timedTabs } }
    var detectorEnabled by remember { mutableStateOf(SystemActions.isDetectorEnabled(context)) }
    var dumps by remember { mutableStateOf(SystemActions.listDumps(context)) }
    var showSetup by rememberSaveable { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        detectorEnabled = SystemActions.isDetectorEnabled(context)
        Store.refreshToday()
        Protection.refresh()
        dumps = SystemActions.listDumps(context)
        onPauseOrDispose { }
    }
    LaunchedEffect(debug.log) { dumps = SystemActions.listDumps(context) }

    Box(Modifier.fillMaxSize().background(Unrot.colors.background)) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding() // outside the scroll: content never slides under the clock
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp),
        ) {
            Header(today)
            Hero(today, settings.budget)
            if (!detectorEnabled) {
                Spacer(Modifier.height(28.dp))
                CountingOffBanner(onTurnOn = { showSetup = true })
            } else if (off.seconds > OffTime.BANNER_MIN_SECONDS) {
                Spacer(Modifier.height(28.dp))
                OffTimeBanner(off)
            }
            TodaySection(today, labels, settings, timedTabs)
            HistorySection(today, settings.budget, rules)
            LimitsSection(settings, today, breaks, timedTabs)
            FrictionSection(settings)
            MakeItStickSection(context)
            PhoneSection(context, settings)
            DeveloperSection(context, settings, debug, dumps) { dumps = SystemActions.listDumps(context) }
            Spacer(Modifier.height(48.dp))
        }
    }

    val consented by Store.consented.collectAsStateWithLifecycle()
    // Switched on in Android Settings without agreeing here first: ask now (nothing is read until then).
    if (showSetup || (detectorEnabled && !consented)) SetupSheet(context, onDismiss = { showSetup = false })
}

@Composable
private fun Header(today: Today) {
    val date = LocalDate.parse(today.date).format(DateTimeFormatter.ofPattern("EEE, d MMM"))
    Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Unrot", style = MaterialTheme.typography.titleMedium, color = Unrot.colors.ink, modifier = Modifier.weight(1f))
        Text(date, style = MaterialTheme.typography.bodyMedium, color = Unrot.colors.inkSecondary)
    }
}

@Composable
private fun Hero(today: Today, budget: Int) {
    val c = Unrot.colors
    val level = Budget.level(today.total, budget)
    val health = BrainScore.health(today.total)
    val stage = BrainScore.stage(health)
    val status = if (level == Budget.Level.USED) "Budget used" else "${budget - today.total} left"
    Column(Modifier.fillMaxWidth().padding(top = 48.dp)) {
        Text(today.total.toString(), style = MaterialTheme.typography.displayLarge, color = c.ink)
        Text("of $budget reels today", style = MaterialTheme.typography.bodyLarge, color = c.inkSecondary)
        Spacer(Modifier.height(24.dp))
        Meter(
            fraction = today.total.toFloat() / budget,
            color = meterColor(level),
            description = "${today.total} of $budget reels used. $status.",
        )
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${stage.emoji}  Brain $health% · ${stage.label}",
                style = MaterialTheme.typography.bodyMedium,
                color = c.ink,
                modifier = Modifier.weight(1f),
            )
            StatusLabel(status, level)
        }
    }
}

/** Status text with a small dot: the dot repeats the meter color, the words carry the meaning. */
@Composable
private fun StatusLabel(text: String, level: Budget.Level) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (level != Budget.Level.NORMAL) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(meterColor(level)))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Unrot.colors.inkSecondary)
    }
}

@Composable
private fun CountingOffBanner(onTurnOn: () -> Unit) {
    Panel {
        Text("Counting is off", style = MaterialTheme.typography.titleMedium, color = Unrot.colors.ink)
        Text(
            "Turn it on once and Unrot counts your Reels and Shorts in the background.",
            style = MaterialTheme.typography.bodyMedium,
            color = Unrot.colors.inkSecondary,
        )
        Spacer(Modifier.height(4.dp))
        Pill("Turn on", onTurnOn)
    }
}

@Composable
private fun TodaySection(today: Today, labels: Map<String, String>, settings: AppSettings, timedTabs: List<TimedTab>) {
    SectionLabel("Today")
    val rows = labels.map { (pkg, label) ->
        val n = today.perApp[pkg] ?: 0
        UsageRowData(label, n.toString(), n.toFloat() / settings.budget, Budget.level(n, settings.budget), "$label: $n reels")
    } + timedTabs.map { tab ->
        val used = today.secondsOn(tab.surface)
        val limit = settings.limitMinutes(tab)
        val value = BubbleText.longLabel(TimedUsage(tab.surface, tab.label, used, limit))
        UsageRowData(tab.label, value, if (limit > 0) used / (limit * 60f) else 0f, Budget.timeLevel(used, limit), "${tab.label}: $value")
    }
    rows.forEachIndexed { i, r ->
        Column(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(r.label, style = MaterialTheme.typography.bodyLarge, color = Unrot.colors.ink, modifier = Modifier.weight(1f))
                if (r.level == Budget.Level.USED) StatusLabel("Used", r.level) else Text(r.value, style = MaterialTheme.typography.bodyLarge, color = Unrot.colors.ink)
            }
            Spacer(Modifier.height(10.dp))
            val color = if (r.level == Budget.Level.NORMAL) Unrot.colors.inkSecondary else meterColor(r.level)
            Meter(r.fraction, color, height = 4.dp, description = r.description)
        }
        if (i < rows.size - 1) Hairline()
    }
}

private data class UsageRowData(val label: String, val value: String, val fraction: Float, val level: Budget.Level, val description: String)

@Composable
private fun LimitsSection(settings: AppSettings, today: Today, breaks: BreakState, timedTabs: List<TimedTab>) {
    val beast = settings.beastMode
    val reelsOver = Budget.isOver(today.total, settings.budget)
    val anyOver = reelsOver || timedTabs.any { Budget.timeOver(today.secondsOn(it.surface), settings.limitMinutes(it)) }
    val globalLocked = beast && anyOver
    // Loosening waits until tomorrow, tightening applies now (LimitChanges); rows show today's value.
    val pending by LimitChanges.pending.collectAsStateWithLifecycle()
    SectionLabel("Limits")
    SetupPeriodNote()
    StepperRow(
        title = "Reels a day",
        subtitle = "Instagram Reels and YouTube Shorts together.",
        value = settings.budget.toString(),
        onMinus = { LimitChanges.step(Limit.Reels, -BUDGET_STEP) },
        onPlus = { LimitChanges.step(Limit.Reels, BUDGET_STEP) },
        enabled = !(beast && reelsOver),
    )
    PendingNote(pending, Limit.Reels)
    timedTabs.forEach { tab ->
        val limit = settings.limitMinutes(tab)
        val over = Budget.timeOver(today.secondsOn(tab.surface), limit)
        val key = Limit.Minutes(tab.surface, tab.defaultMinutes)
        Hairline()
        StepperRow(
            title = tab.label,
            subtitle = if (tab.wholeApp) "Minutes a day. All of ${tab.label} is blocked when it runs out." else "Minutes a day. Only this tab is blocked when it runs out.",
            value = if (limit > 0) "$limit min" else "Off",
            onMinus = { LimitChanges.step(key, -Budget.TIME_STEP_MINUTES) },
            onPlus = { LimitChanges.step(key, Budget.TIME_STEP_MINUTES) },
            enabled = !(beast && over),
        )
        PendingNote(pending, key)
    }
    if (globalLocked) {
        Text(
            "Beast Mode is on and a limit is used. Changes unlock tomorrow.",
            style = MaterialTheme.typography.bodySmall,
            color = Unrot.colors.inkSecondary,
            modifier = Modifier.padding(vertical = 8.dp),
        )
    }
    Hairline()
    SwitchRow("Block when a limit is used", settings.blockEnabled, enabled = !globalLocked) { on ->
        LimitChanges.set(Limit.Blocking, on)
    }
    PendingNote(pending, Limit.Blocking)
    Hairline()
    SwitchRow(
        "Beast Mode",
        settings.beastMode,
        subtitle = "No breaks, and no changes once a limit is used.",
        enabled = !globalLocked,
    ) { on -> LimitChanges.set(Limit.BeastMode, on) }
    PendingNote(pending, Limit.BeastMode)
    Hairline()
    val now = TrustedTime.now()
    val breakValue = when {
        breaks.until > now -> "Until ${formatTime(TrustedTime.toWall(breaks.until))}"
        settings.beastMode -> "Off"
        Budget.breakAvailable(false, breaks.lastWeek, Budget.isoWeek(TrustedTime.dateOf(now))) -> "1 left"
        else -> "Used"
    }
    ListRow("Emergency break", "${Budget.BREAK_MINUTES} minutes for everything, once a week, after a ${Budget.BREAK_WAIT_SECONDS}-second wait.") {
        Text(breakValue, style = MaterialTheme.typography.bodyMedium, color = Unrot.colors.inkSecondary)
    }
}

@Composable
private fun PhoneSection(context: Context, settings: AppSettings) {
    SectionLabel("Phone")
    SwitchRow(
        "Floating counter",
        settings.bubbleEnabled,
        subtitle = "Shows reels over Instagram and YouTube, and the time left on Home, Explore and TikTok. Tap it to see all your limits.",
    ) { on -> Store.updateSettings { it.copy(bubbleEnabled = on) } }
    Hairline()
    LinkRow("Keep Unrot running", "Set battery use to Unrestricted so the phone doesn't stop it.") {
        SystemActions.openBatterySettings(context)
    }
    Hairline()
    LinkRow("Accessibility settings", "Turn Unrot back on here if it stops counting.") {
        SystemActions.openAccessibilitySettings(context)
    }
}

@Composable
private fun DeveloperSection(context: Context, settings: AppSettings, debug: DebugInfo, dumps: List<File>, onDumpsChanged: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val mono = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
    val c = Unrot.colors
    SectionLabel("Developer")
    ListRow(if (open) "Hide details" else "Show details", onClick = { open = !open }) {
        Text(if (open) "−" else "+", style = MaterialTheme.typography.headlineSmall, color = c.inkSecondary)
    }
    AnimatedVisibility(open) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
            if (BuildConfig.DEBUG) {
                Text("Hold the floating counter to save a screen dump (texts are replaced by codes).", style = mono, color = c.inkSecondary)
            }
            Text("Feed view id: ${debug.lastFeedId ?: "not found yet"}", style = mono, color = c.inkSecondary)
            if (debug.learnedIds.isNotEmpty()) {
                Text("Learned ids: " + debug.learnedIds.values.joinToString(), style = mono, color = c.inkSecondary)
            }
            Text("Reel signature: ${debug.lastSignatureHash ?: "-"}", style = mono, color = c.inkSecondary)
            Text(
                "Events: " + debug.eventsByType.entries.joinToString { "${it.key.removePrefix("TYPE_")}=${it.value}" }.ifEmpty { "none yet" },
                style = mono,
                color = c.inkSecondary,
            )
            Text(debug.log.joinToString("\n").ifEmpty { "Log is empty" }, style = mono, color = c.inkSecondary)
            if (BuildConfig.DEBUG) dumps.take(10).forEach { file ->
                ListRow(file.name, onClick = { SystemActions.shareDump(context, file) }) {
                    Text("Share", style = MaterialTheme.typography.bodyMedium, color = c.ink)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (BuildConfig.DEBUG || dumps.isNotEmpty()) Pill(
                    "Delete dumps",
                    {
                        SystemActions.deleteDumps(context)
                        onDumpsChanged()
                    },
                    Modifier.weight(1f),
                    primary = false,
                )
                // A test tool: debug builds only, and never in Beast Mode.
                if (BuildConfig.DEBUG && !settings.beastMode) {
                    Pill("Reset today", { Store.resetToday() }, Modifier.weight(1f), primary = false)
                }
            }
            EndSetupPeriodButton()
        }
    }
}

/** The prominent disclosure shown before sending the user to Accessibility settings. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetupSheet(context: Context, onDismiss: () -> Unit) {
    val c = Unrot.colors
    val consented by Store.consented.collectAsStateWithLifecycle()
    val askNotifications = notificationsNeedAsking()
    val askThenClose = rememberAskNotificationsThen { onDismiss() }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.surface,
        contentColor = c.ink,
        scrimColor = c.ink.copy(alpha = 0.32f),
    ) {
        Column(
            Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Turn on reel counting", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Unrot uses Android's Accessibility feature. To count reels, time Instagram Home, Explore and " +
                    "TikTok, and block each one when its limit is used, it reads the text and layout on screen " +
                    "in Instagram, YouTube and TikTok: for example the creator, caption and like count of the " +
                    "reel you're on, and which tab is open.",
                style = MaterialTheme.typography.bodyMedium,
                color = c.inkSecondary,
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Promise("Reads only Instagram, YouTube and TikTok")
                Promise("Compares what it reads in memory and keeps only counts and minutes")
                Promise("Has no internet permission, so it can't send anything anywhere")
            }
            if (!consented) {
                Text(
                    "Next: Installed apps → Unrot reel counter → On → Allow. Android warns that the app gets " +
                        "“full control”: that's the standard warning for every Accessibility app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary,
                )
                Pill("Agree and open Settings", {
                    Store.giveConsent()
                    SystemActions.openAccessibilitySettings(context)
                    onDismiss()
                })
                Pill("Not now", onDismiss, primary = false)
                Pill("Switch greyed out? Allow restricted settings", { SystemActions.openAppInfo(context) }, primary = false)
            } else {
                Text("You agreed. Unrot starts counting once its Accessibility switch is on.", style = MaterialTheme.typography.bodySmall, color = c.inkSecondary)
                if (askNotifications) {
                    Pill("Allow notifications", askThenClose, primary = false)
                    Text(
                        "So Unrot can tell you if it gets switched off.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary,
                    )
                }
                Pill("Open Settings", {
                    SystemActions.openAccessibilitySettings(context)
                    onDismiss()
                })
            }
        }
    }
}

@Composable
private fun Promise(text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text("✓", style = MaterialTheme.typography.bodyLarge, color = Unrot.colors.ink)
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = Unrot.colors.ink)
    }
}

private const val BUDGET_STEP = 5

private fun loadRules(context: Context): List<AppRule> =
    context.assets.open(ParserConfig.ASSET).bufferedReader().use { reader -> ParserConfig.parse(reader.readText()) }

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private fun formatTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(TIME_FORMAT)
