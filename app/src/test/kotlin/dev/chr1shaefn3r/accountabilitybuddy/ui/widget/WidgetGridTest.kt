package dev.chr1shaefn3r.accountabilitybuddy.ui.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WidgetGridTest {
    private val twoByOne = DpSize(130.dp, 70.dp)
    private val twoByTwo = DpSize(130.dp, 150.dp)
    private val fourByOne = DpSize(280.dp, 70.dp)

    @Test
    fun `in a 2x1 widget three apps sit side by side with their minutes`() {
        val grid = WidgetGrid.plan(apps = 3, size = twoByOne)

        assertEquals(3, grid.shown)
        assertEquals(1, grid.rows)
        assertEquals(3, grid.columns)
        assertTrue(grid.showText)
        assertTrue(grid.showBar)
    }

    @Test
    fun `in a 2x2 widget three apps get larger icons, in two rows`() {
        val small = WidgetGrid.plan(apps = 3, size = twoByOne)
        val large = WidgetGrid.plan(apps = 3, size = twoByTwo)

        assertEquals(3, large.shown)
        assertEquals(2, large.rows)
        assertEquals(2, large.columns)
        assertTrue(large.iconSize > small.iconSize)
        assertTrue(large.showText)
    }

    @Test
    fun `a wider widget gives three apps larger icons in one row`() {
        val small = WidgetGrid.plan(apps = 3, size = twoByOne)
        val wide = WidgetGrid.plan(apps = 3, size = fourByOne)

        assertEquals(1, wide.rows)
        assertTrue(wide.iconSize >= small.iconSize)
    }

    @Test
    fun `a 2x2 widget shows six apps in a grid`() {
        val grid = WidgetGrid.plan(apps = 6, size = twoByTwo)

        assertEquals(6, grid.shown)
        assertEquals(2, grid.rows)
        assertEquals(3, grid.columns)
    }

    @Test
    fun `a 2x1 widget shows more apps than three when they fit`() {
        val grid = WidgetGrid.plan(apps = 4, size = twoByOne)

        assertEquals(4, grid.shown)
    }

    @Test
    fun `all apps are shown before the minutes are`() {
        val grid = WidgetGrid.plan(apps = 3, size = DpSize(72.dp, 70.dp))

        assertEquals(3, grid.shown)
        assertEquals(false, grid.showText)
    }

    @Test
    fun `a tiny widget shows as many apps as fit`() {
        val grid = WidgetGrid.plan(apps = 3, size = DpSize(48.dp, 48.dp))

        assertEquals(1, grid.shown)
        assertEquals(false, grid.showText)
        assertEquals(false, grid.showBar)
    }

    @Test
    fun `one app in a large widget does not get an oversized icon`() {
        val grid = WidgetGrid.plan(apps = 1, size = DpSize(300.dp, 300.dp))

        assertEquals(WidgetGrid.MAX_ICON, grid.iconSize)
    }

    @Test
    fun `icons are never smaller than can be tapped and recognised`() {
        for (apps in 1..12) {
            for (width in listOf(40, 72, 130, 200, 280)) {
                for (height in listOf(40, 70, 150, 220)) {
                    val grid = WidgetGrid.plan(apps, DpSize(width.dp, height.dp))
                    assertTrue(grid.iconSize >= WidgetGrid.MIN_ICON, "$apps apps in ${width}x$height")
                    assertTrue(grid.shown in 1..apps)
                    assertTrue(grid.rows * grid.columns >= grid.shown)
                }
            }
        }
    }

    @Test
    fun `without apps there is nothing to lay out`() {
        assertEquals(0, WidgetGrid.plan(apps = 0, size = twoByOne).shown)
    }
}
