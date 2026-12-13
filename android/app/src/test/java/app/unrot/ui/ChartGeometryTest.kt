package app.unrot.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartGeometryTest {
    private val density = 2.625f // a typical 420 dpi phone
    private fun dp(value: Float) = value * density
    private val width = dp(312f)
    private val height = dp(132f)
    private val gutter = dp(58f)
    private val labelHeight = dp(18f)
    private val week = listOf(12, 30, 18, 45, 23, 16, 9)

    private fun plot(values: List<Int?>, budget: Int = 30, w: Float = width) =
        ChartGeometry.plot(values, budget, w, height, gutter, labelHeight, density)

    @Test fun columnsAreThinAndNeverFillTheirSlot() {
        val p = plot(week)
        p.columns.forEach { assertEquals(dp(24f), it.right - it.left, 0.01f) }
        assertTrue(p.slot - dp(24f) >= dp(2f))
    }

    @Test fun onANarrowScreenColumnsShrinkToKeepA2dpGap() {
        val p = plot(List(7) { 10 }, w = gutter + dp(7 * 20f))
        p.columns.zipWithNext().forEach { (a, b) -> assertEquals(dp(2f), b.left - a.right, 0.01f) }
    }

    @Test fun columnsGrowFromOneBaselineAndTheTallestReachesTheTop() {
        val p = plot(week)
        val tallest = p.columns.minBy { it.top }
        assertEquals(3, tallest.index)
        assertEquals(p.top, tallest.top, 0.01f)
        assertEquals(labelHeight + dp(4f), p.top, 0.01f) // room for today's value above the tallest
        assertEquals(height - dp(1f), p.baseline, 0.01f) // above the hairline
        assertTrue(p.columns.all { it.top < p.baseline })
    }

    @Test fun theScaleAlwaysReachesTheBudget() {
        val p = plot(listOf(1, 2, 3), budget = 30)
        assertEquals(p.top, p.y(30), 0.01f)
        assertTrue(p.columns.all { it.top > p.y(30) })
    }

    @Test fun noDataAndZeroDrawNoColumn() {
        assertEquals(listOf(2), plot(listOf(null, 0, 5)).columns.map { it.index })
    }

    @Test fun cornersAreAtMost4dpAndNeverTallerThanTheColumn() {
        val p = plot(listOf(30, 1), budget = 30)
        assertEquals(dp(4f), p.columns[0].corner, 0.01f)
        val short = p.columns[1]
        assertTrue(short.corner <= p.baseline - short.top + 0.01f)
    }

    @Test fun columnsAreCenteredInTheirSlotsAfterTheLabelColumn() {
        val p = plot(week)
        p.columns.forEach { assertEquals(gutter + p.slot * (it.index + 0.5f), (it.left + it.right) / 2, 0.01f) }
    }
}
