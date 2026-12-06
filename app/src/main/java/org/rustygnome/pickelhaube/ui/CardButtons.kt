package org.rustygnome.pickelhaube.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints

/**
 * A card's answers, the main one last: side by side at the card's end while they fit in one row; else
 * one below the other, each at the end – the main one on top, as a dialog stacks its buttons. Never one
 * of them alone on a second row.
 */
@Composable
internal fun CardButtons(modifier: Modifier = Modifier, buttons: @Composable () -> Unit) {
    Layout(buttons, modifier) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        // Whether they fit side by side, asked before measuring (each is measured once only).
        val rowWidth = measurables.sumOf { it.maxIntrinsicWidth(Constraints.Infinity) }
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else rowWidth
        if (rowWidth <= width) {
            val inRow = measurables.map { it.measure(loose) }
            val height = inRow.maxOf { it.height }
            layout(width, height) {
                var x = width - inRow.sumOf { it.width }
                inRow.forEach {
                    it.place(x, (height - it.height) / 2)
                    x += it.width
                }
            }
        } else {
            // Each as wide as it needs, at most the card's width (its text wraps then).
            val stacked = measurables.map { it.measure(loose) }.reversed()
            layout(width, stacked.sumOf { it.height }) {
                var y = 0
                stacked.forEach {
                    it.place(width - it.width, y)
                    y += it.height
                }
            }
        }
    }
}
