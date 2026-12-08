package io.freeflix.tv.ui

import io.freeflix.tv.ui.components.KeepInViewBringIntoViewSpec
import org.junit.Assert.assertEquals
import org.junit.Test

class KeepInViewBringIntoViewSpecTest {

    @Test
    fun `fully visible item returns zero scroll distance`() {
        val spec = KeepInViewBringIntoViewSpec()
        assertEquals(0f, spec.calculateScrollDistance(offset = 120f, size = 240f, containerSize = 800f), 0.001f)
        assertEquals(0f, spec.calculateScrollDistance(offset = 0f, size = 800f, containerSize = 800f), 0.001f)
    }

    @Test
    fun `fully visible item respecting leading and trailing padding returns zero`() {
        val spec = KeepInViewBringIntoViewSpec(leadingPaddingPx = 86f, trailingPaddingPx = 24f)
        assertEquals(0f, spec.calculateScrollDistance(offset = 86f, size = 300f, containerSize = 800f), 0.001f)
        assertEquals(0f, spec.calculateScrollDistance(offset = 476f, size = 300f, containerSize = 800f), 0.001f)
    }

    @Test
    fun `item partially above leading padding aligns leading edge to leading padding`() {
        val spec = KeepInViewBringIntoViewSpec(leadingPaddingPx = 86f)
        assertEquals(-46f, spec.calculateScrollDistance(offset = 40f, size = 250f, containerSize = 800f), 0.001f)
    }

    @Test
    fun `item partially past trailing edge aligns trailing edge to trailing bound`() {
        val spec = KeepInViewBringIntoViewSpec(leadingPaddingPx = 86f, trailingPaddingPx = 24f)
        // trailingBound = 800 - 24 = 776; item trailing = 550 + 300 = 850 -> delta = +74
        assertEquals(74f, spec.calculateScrollDistance(offset = 550f, size = 300f, containerSize = 800f), 0.001f)
    }

    @Test
    fun `item larger than container spanning both bounds returns zero`() {
        val spec = KeepInViewBringIntoViewSpec(leadingPaddingPx = 86f, trailingPaddingPx = 24f)
        assertEquals(0f, spec.calculateScrollDistance(offset = -20f, size = 900f, containerSize = 800f), 0.001f)
    }

    @Test
    fun `non-positive container size returns zero`() {
        val spec = KeepInViewBringIntoViewSpec(leadingPaddingPx = 86f)
        assertEquals(0f, spec.calculateScrollDistance(offset = 50f, size = 200f, containerSize = 0f), 0.001f)
        assertEquals(0f, spec.calculateScrollDistance(offset = 50f, size = 200f, containerSize = -100f), 0.001f)
    }
}
