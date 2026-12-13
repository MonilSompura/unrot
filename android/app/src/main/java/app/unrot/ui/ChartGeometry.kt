package app.unrot.ui

/**
 * Where the "Last 7 days" marks go, in pixels. Pure, so the mark rules are unit tested: columns
 * at most 24dp wide (never filling their slot) and at least 2dp apart, all growing from one
 * baseline, rounded by up to 4dp at the data end only.
 */
internal object ChartGeometry {
    const val BAR_MAX_WIDTH_DP = 24f
    const val BAR_GAP_DP = 2f
    const val BAR_CORNER_DP = 4f
    const val HAIRLINE_DP = 1f
    const val LABEL_GAP_DP = 4f

    /** One column; it always ends on the baseline. [corner] rounds its top corners only. */
    data class Column(val index: Int, val left: Float, val top: Float, val right: Float, val corner: Float)

    data class Plot(
        val left: Float,
        val slot: Float,
        val top: Float,
        val baseline: Float,
        val scaleMax: Int,
        val columns: List<Column> = emptyList(),
    ) {
        /** Where [value] sits: the baseline for 0, [top] for the scale's maximum. */
        fun y(value: Int): Float = baseline - (baseline - top) * value / scaleMax

        fun centerX(index: Int): Float = left + slot * (index + 0.5f)
    }

    /**
     * One slot per value, oldest first; null (no data) and 0 draw no column. [gutter] is the left
     * column for labels, and [labelHeight] is kept free above the tallest column for its value.
     * The scale always reaches the budget, so its line is always on the chart.
     */
    fun plot(values: List<Int?>, budget: Int, width: Float, height: Float, gutter: Float, labelHeight: Float, density: Float): Plot {
        val slot = (width - gutter) / values.size.coerceAtLeast(1)
        val barWidth = minOf(BAR_MAX_WIDTH_DP * density, slot - BAR_GAP_DP * density).coerceAtLeast(1f)
        val baseline = height - HAIRLINE_DP * density
        val scaleMax = maxOf(budget, values.maxOfOrNull { it ?: 0 } ?: 0, 1)
        val plot = Plot(gutter, slot, labelHeight + LABEL_GAP_DP * density, baseline, scaleMax)
        val columns = values.mapIndexedNotNull { i, value ->
            if (value == null || value <= 0) return@mapIndexedNotNull null
            val top = plot.y(value)
            val center = plot.centerX(i)
            Column(i, center - barWidth / 2, top, center + barWidth / 2, minOf(BAR_CORNER_DP * density, barWidth / 2, baseline - top))
        }
        return plot.copy(columns = columns)
    }
}
