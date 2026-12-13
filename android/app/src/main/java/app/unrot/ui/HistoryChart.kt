package app.unrot.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.unrot.data.DayUsage
import app.unrot.data.Store
import app.unrot.data.Today
import app.unrot.detect.AppRule

private const val HISTORY_DAYS = 7
private val CHART_HEIGHT = 132.dp
private val BUDGET_STROKE = 1.5.dp
private val DASH_ON = 6.dp
private val DASH_OFF = 4.dp

/**
 * "Last 7 days": reels per day against the budget, minutes per day on each timed tab
 * (Instagram Home and Explore) lined up under the bars, and yesterday against the day before.
 */
@Composable
fun HistorySection(today: Today, budget: Int, rules: List<AppRule>) {
    // Read again whenever today's numbers change: a reel, a few seconds, or a new day.
    val days = remember(today) { Store.history(HISTORY_DAYS) }
    val timed = remember(rules) {
        rules.flatMap { rule ->
            rule.timedTabs.map { tab -> tab.surface to tab.label.removePrefix(rule.appName).trim().ifEmpty { tab.label } }
        }
    }
    val small = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // A left column for the row names and the budget figure, so the minutes sit under their bars.
    val gutter = remember(timed, budget, small, density) {
        val widest = (timed.map { it.second } + budget.toString()).maxOf { measurer.measure(it, small).size.width }
        with(density) { widest.toDp() } + 12.dp
    }
    SectionLabel("Last 7 days")
    ReelsChart(days, budget, gutter, small)
    HistoryRow(gutter, "", days.map { HistoryText.dayLetter(it.date) }, small, description = null, Modifier.padding(top = 6.dp))
    timed.forEach { (surface, name) ->
        val cells = days.map { if (it.tracked) "${HistoryText.minutes(it, surface)}m" else "" }
        HistoryRow(gutter, name, cells, small, HistoryText.minutesDescription(name, surface, days))
    }
    HistoryText.yesterday(days)?.let {
        Text(it, style = MaterialTheme.typography.bodyMedium, color = Unrot.colors.ink, modifier = Modifier.padding(top = 12.dp))
    }
}

/**
 * One column per day: today in full ink, earlier days muted. The budget is a dashed line that
 * starts at its figure; only today's bar has its value printed. Days before Unrot have no bar.
 */
@Composable
private fun ReelsChart(days: List<DayUsage>, budget: Int, gutter: Dp, labelStyle: TextStyle) {
    if (days.isEmpty()) return
    val c = Unrot.colors
    val measurer = rememberTextMeasurer()
    val description = remember(days, budget) { HistoryText.chartDescription(days, budget) }
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(CHART_HEIGHT)
            .semantics { contentDescription = description },
    ) {
        val last = days.lastIndex
        val todayLabel = measurer.measure(days[last].reels.toString(), labelStyle.copy(color = c.ink, fontWeight = FontWeight.Medium))
        val budgetLabel = measurer.measure(budget.toString(), labelStyle.copy(color = c.inkSecondary))
        val values = days.map { if (it.tracked) it.reels else null }
        val plot = ChartGeometry.plot(values, budget, size.width, size.height, gutter.toPx(), todayLabel.size.height.toFloat(), density)
        val gap = ChartGeometry.LABEL_GAP_DP.dp.toPx()

        // The only axis: a hairline under the bars. No gridlines, no legend.
        val hairline = ChartGeometry.HAIRLINE_DP.dp.toPx()
        drawLine(c.hairline, Offset(plot.left, plot.baseline + hairline / 2), Offset(size.width, plot.baseline + hairline / 2), hairline)

        val bars = plot.columns.map { Rect(it.left, it.top, it.right, plot.baseline) to it }
        bars.forEach { (rect, column) ->
            // Rounded at the data end, square on the baseline.
            val r = CornerRadius(column.corner)
            val path = Path().apply { addRoundRect(RoundRect(rect, topLeft = r, topRight = r)) }
            drawPath(path, if (column.index == last) c.ink else c.inkSecondary)
        }

        // The budget, drawn over the bars. Muted bars share its color, so inside a bar the
        // dashes are cut out (background color) rather than drawn.
        val budgetY = plot.y(budget)
        val stroke = BUDGET_STROKE.toPx()
        val dashes = PathEffect.dashPathEffect(floatArrayOf(DASH_ON.toPx(), DASH_OFF.toPx()))
        val lineStart = Offset(budgetLabel.size.width + gap * 2, budgetY)
        val lineEnd = Offset(size.width, budgetY)
        drawLine(c.inkSecondary, lineStart, lineEnd, stroke, pathEffect = dashes)
        bars.forEach { (rect, _) ->
            if (rect.top < budgetY + stroke / 2) {
                clipRect(rect.left, rect.top, rect.right, rect.bottom) {
                    drawLine(c.background, lineStart, lineEnd, stroke, pathEffect = dashes)
                }
            }
        }
        val budgetTop = (budgetY - budgetLabel.size.height / 2f).coerceIn(0f, size.height - budgetLabel.size.height)
        drawText(budgetLabel, topLeft = Offset(0f, budgetTop))

        // Today's value on its cap, on a patch of background so the budget line never crosses it.
        val labelTopLeft = Offset(
            plot.centerX(last) - todayLabel.size.width / 2f,
            plot.y(days[last].reels) - gap - todayLabel.size.height,
        )
        val pad = 2.dp.toPx()
        drawRect(
            c.background,
            topLeft = Offset(labelTopLeft.x - pad, labelTopLeft.y),
            size = Size(todayLabel.size.width + pad * 2, todayLabel.size.height.toFloat()),
        )
        drawText(todayLabel, topLeft = labelTopLeft)
    }
}

/** A row lined up with the chart: [label] in the left column, then one cell per day (today in ink). */
@Composable
private fun HistoryRow(
    gutter: Dp,
    label: String,
    cells: List<String>,
    style: TextStyle,
    description: String?,
    modifier: Modifier = Modifier,
) {
    val c = Unrot.colors
    Row(
        modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            // The chart already reads out every day; a minutes row reads as one sentence.
            .clearAndSetSemantics { if (description != null) contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = style, color = c.inkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(gutter))
        cells.forEachIndexed { i, cell ->
            Text(
                cell,
                style = style,
                color = if (i == cells.lastIndex) c.ink else c.inkSecondary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
