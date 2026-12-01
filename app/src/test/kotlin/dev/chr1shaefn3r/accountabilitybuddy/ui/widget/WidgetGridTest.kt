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

    // ---- Session tile ---------------------------------------------------------------

    @Test
    fun `a 2x2 widget with three apps uses its fourth cell to offer a session`() {
        val grid = WidgetGrid.plan(apps = 3, size = twoByTwo, offerSession = true)

        assertTrue(grid.sessionTile)
        assertEquals(3, grid.shown)
        assertEquals(2, grid.rows)
        assertEquals(2, grid.columns)
        assertEquals(WidgetGrid.plan(apps = 3, size = twoByTwo).iconSize, grid.iconSize)
    }

    @Test
    fun `a 2x1 widget with three apps has no room to offer a session`() {
        val grid = WidgetGrid.plan(apps = 3, size = twoByOne, offerSession = true)

        assertEquals(false, grid.sessionTile)
        assertEquals(WidgetGrid.plan(apps = 3, size = twoByOne), grid)
    }

    @Test
    fun `a wide widget offers a session when it costs the apps nothing`() {
        val grid = WidgetGrid.plan(apps = 3, size = fourByOne, offerSession = true)

        assertTrue(grid.sessionTile)
        assertEquals(1, grid.rows)
        assertEquals(4, grid.columns)
        assertEquals(WidgetGrid.plan(apps = 3, size = fourByOne).iconSize, grid.iconSize)
    }

    @Test
    fun `a full 2x2 widget offers no session`() {
        assertEquals(false, WidgetGrid.plan(apps = 4, size = twoByTwo, offerSession = true).sessionTile)
    }

    @Test
    fun `the session tile never takes the minutes away from the apps`() {
        val cases =
            (1..8).flatMap { apps ->
                listOf(72, 130, 200, 280).flatMap { width ->
                    listOf(70, 150, 220).map { height ->
                        apps to
                            DpSize(width.dp, height.dp)
                    }
                }
            }
        for ((apps, size) in cases) {
            val without = WidgetGrid.plan(apps, size)
            val with = WidgetGrid.plan(apps, size, offerSession = true)
            assertEquals(without.shown, with.shown, "$apps apps in $size")
            assertTrue(with.iconSize >= without.iconSize, "$apps apps in $size")
            assertTrue(!without.showText || with.showText, "$apps apps in $size")
            assertTrue(!with.sessionTile || with.rows * with.columns >= with.shown + 1, "$apps apps in $size")
        }
    }

    @Test
    fun `no session is offered unless asked for`() {
        assertEquals(false, WidgetGrid.plan(apps = 3, size = twoByTwo).sessionTile)
    }
}
