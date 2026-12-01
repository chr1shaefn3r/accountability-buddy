package dev.chr1shaefn3r.accountabilitybuddy.ui.widget

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

/**
 * How the apps are arranged on the widget: in [rows] of [columns], each cell
 * [cellWidth] by [cellHeight], with an icon of [iconSize]. With [sessionTile], the cell
 * after the [shown] apps offers to start a session.
 */
data class WidgetGrid(
    val shown: Int,
    val rows: Int,
    val columns: Int,
    val cellWidth: Dp,
    val cellHeight: Dp,
    val iconSize: Dp,
    val showBar: Boolean,
    val showText: Boolean,
    val sessionTile: Boolean = false,
) {
    /** Larger icons get larger text. */
    val largeText: Boolean get() = iconSize >= LARGE_TEXT_FROM

    companion object {
        val MIN_ICON = 20.dp
        val MAX_ICON = 64.dp

        /** The widget's own padding, on all sides together. */
        val PADDING = 8.dp
        private val BAR = 4.dp + 3.dp
        private val TEXT = 18.dp
        private val CELL_MARGIN = 6.dp
        private val SHOW_BAR_FROM = 44.dp
        private val SHOW_TEXT_FROM = 56.dp
        private val LARGE_TEXT_FROM = 48.dp

        /**
         * Arranges [apps] in a widget of [size]. In this order it matters most that all
         * apps are shown, then that their minutes are, then that the icons are large.
         */
        fun plan(
            apps: Int,
            size: DpSize,
            offerSession: Boolean = false,
        ): WidgetGrid {
            val forApps = planCells(apps, size)
            if (!offerSession || forApps.shown < apps) return forApps
            // The session tile only takes room the apps do not need: they keep their size and minutes.
            val withTile = planCells(apps + 1, size)
            val costsNothing =
                withTile.shown == apps + 1 &&
                    withTile.iconSize >= forApps.iconSize &&
                    (withTile.showText || !forApps.showText)
            return if (costsNothing) withTile.copy(shown = apps, sessionTile = true) else forApps
        }

        private fun planCells(
            apps: Int,
            size: DpSize,
        ): WidgetGrid {
            val width = size.width - PADDING
            val height = size.height - PADDING
            for (shown in apps downTo 1) {
                val candidates =
                    (1..shown).map { rows -> candidate(shown, rows, width, height) }.filter {
                        it.iconSize >=
                            MIN_ICON
                    }
                candidates
                    .maxWithOrNull(
                        compareBy<WidgetGrid>({ it.showText }, { it.iconSize }, { -it.rows }),
                    )?.let { return it }
            }
            return WidgetGrid(0, 0, 0, width, height, MIN_ICON, showBar = false, showText = false)
        }

        private fun candidate(
            shown: Int,
            rows: Int,
            width: Dp,
            height: Dp,
        ): WidgetGrid {
            val columns = ceil(shown.toDouble() / rows).toInt()
            val cellWidth = width / columns
            val cellHeight = height / rows
            val showBar = cellHeight >= SHOW_BAR_FROM
            val showText = cellHeight >= SHOW_TEXT_FROM
            val besideIcon = (if (showBar) BAR else 0.dp) + (if (showText) TEXT else 0.dp)
            val icon = minOf(cellWidth - CELL_MARGIN, cellHeight - besideIcon - CELL_MARGIN, MAX_ICON)
            return WidgetGrid(shown, rows, columns, cellWidth, cellHeight, icon, showBar, showText)
        }
    }
}
