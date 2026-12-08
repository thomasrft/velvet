package io.freeflix.tv.ui

import io.freeflix.tv.ui.components.TopTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationLogicTest {

    @Test
    fun `resolveMainTabBackAction clears discover genre before focusing top nav or switching tab`() {
        assertEquals(
            MainTabBackAction.CLEAR_DISCOVER_GENRE,
            resolveMainTabBackAction(
                selectedTab = TopTab.DISCOVER,
                isCompact = false,
                topNavHasFocus = false,
                homeIsAtTop = true,
                discoverHasSelectedGenre = true,
                exitConfirmPending = false
            )
        )
        assertEquals(
            MainTabBackAction.CLEAR_DISCOVER_GENRE,
            resolveMainTabBackAction(
                selectedTab = TopTab.DISCOVER,
                isCompact = true,
                topNavHasFocus = false,
                homeIsAtTop = true,
                discoverHasSelectedGenre = true,
                exitConfirmPending = false
            )
        )
    }

    @Test
    fun `resolveMainTabBackAction scrolls home to top before focusing top nav`() {
        assertEquals(
            MainTabBackAction.SCROLL_HOME_TO_TOP,
            resolveMainTabBackAction(
                selectedTab = TopTab.HOME,
                isCompact = false,
                topNavHasFocus = false,
                homeIsAtTop = false,
                discoverHasSelectedGenre = false,
                exitConfirmPending = false
            )
        )
        assertEquals(
            MainTabBackAction.SCROLL_HOME_TO_TOP,
            resolveMainTabBackAction(
                selectedTab = TopTab.HOME,
                isCompact = true,
                topNavHasFocus = false,
                homeIsAtTop = false,
                discoverHasSelectedGenre = false,
                exitConfirmPending = false
            )
        )
    }

    @Test
    fun `resolveMainTabBackAction focuses top nav on TV when at top and top nav unfocused`() {
        assertEquals(
            MainTabBackAction.FOCUS_TOP_NAV,
            resolveMainTabBackAction(
                selectedTab = TopTab.HOME,
                isCompact = false,
                topNavHasFocus = false,
                homeIsAtTop = true,
                discoverHasSelectedGenre = false,
                exitConfirmPending = false
            )
        )
        assertEquals(
            MainTabBackAction.FOCUS_TOP_NAV,
            resolveMainTabBackAction(
                selectedTab = TopTab.DISCOVER,
                isCompact = false,
                topNavHasFocus = false,
                homeIsAtTop = true,
                discoverHasSelectedGenre = false,
                exitConfirmPending = false
            )
        )
    }

    @Test
    fun `resolveMainTabBackAction switches non-home tab to home when top nav focused or in compact mode`() {
        assertEquals(
            MainTabBackAction.SWITCH_TO_HOME,
            resolveMainTabBackAction(
                selectedTab = TopTab.SETTINGS,
                isCompact = false,
                topNavHasFocus = true,
                homeIsAtTop = true,
                discoverHasSelectedGenre = false,
                exitConfirmPending = false
            )
        )
        assertEquals(
            MainTabBackAction.SWITCH_TO_HOME,
            resolveMainTabBackAction(
                selectedTab = TopTab.SEARCH,
                isCompact = true,
                topNavHasFocus = false,
                homeIsAtTop = true,
                discoverHasSelectedGenre = false,
                exitConfirmPending = false
            )
        )
    }

    @Test
    fun `resolveMainTabBackAction requires double back confirmation to exit from home`() {
        assertEquals(
            MainTabBackAction.SHOW_EXIT_CONFIRM,
            resolveMainTabBackAction(
                selectedTab = TopTab.HOME,
                isCompact = false,
                topNavHasFocus = true,
                homeIsAtTop = true,
                discoverHasSelectedGenre = false,
                exitConfirmPending = false
            )
        )
        assertEquals(
            MainTabBackAction.ALLOW_SYSTEM_EXIT,
            resolveMainTabBackAction(
                selectedTab = TopTab.HOME,
                isCompact = false,
                topNavHasFocus = true,
                homeIsAtTop = true,
                discoverHasSelectedGenre = false,
                exitConfirmPending = true
            )
        )
        assertEquals(
            MainTabBackAction.SHOW_EXIT_CONFIRM,
            resolveMainTabBackAction(
                selectedTab = TopTab.HOME,
                isCompact = true,
                topNavHasFocus = false,
                homeIsAtTop = true,
                discoverHasSelectedGenre = false,
                exitConfirmPending = false
            )
        )
        assertEquals(
            MainTabBackAction.ALLOW_SYSTEM_EXIT,
            resolveMainTabBackAction(
                selectedTab = TopTab.HOME,
                isCompact = true,
                topNavHasFocus = false,
                homeIsAtTop = true,
                discoverHasSelectedGenre = false,
                exitConfirmPending = true
            )
        )
    }

    @Test
    fun `BackPressDispatcher dispatches LIFO and restores parent after removal`() {
        val dispatcher = BackPressDispatcher()
        assertFalse(dispatcher.dispatch())

        val events = mutableListOf<String>()
        val parentHandler: () -> Unit = { events += "parent" }
        val modalHandler: () -> Unit = { events += "modal" }

        dispatcher.push(parentHandler)
        dispatcher.push(modalHandler)
        assertEquals(2, dispatcher.size())

        assertTrue(dispatcher.dispatch())
        assertEquals(listOf("modal"), events)

        dispatcher.remove(modalHandler)
        assertEquals(1, dispatcher.size())

        assertTrue(dispatcher.dispatch())
        assertEquals(listOf("modal", "parent"), events)

        dispatcher.remove(parentHandler)
        assertFalse(dispatcher.dispatch())
    }
}
