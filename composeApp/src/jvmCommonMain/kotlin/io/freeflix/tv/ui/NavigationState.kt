package io.freeflix.tv.ui

import androidx.compose.runtime.staticCompositionLocalOf
import io.freeflix.tv.ui.components.TopTab

enum class MainTabBackAction {
    CLEAR_DISCOVER_PLATFORM,
    CLEAR_DISCOVER_GENRE,
    SCROLL_HOME_TO_TOP,
    FOCUS_TOP_NAV,
    SWITCH_TO_HOME,
    SHOW_EXIT_CONFIRM,
    ALLOW_SYSTEM_EXIT
}

fun resolveMainTabBackAction(
    selectedTab: TopTab,
    isCompact: Boolean,
    topNavHasFocus: Boolean,
    homeIsAtTop: Boolean,
    discoverHasSelectedGenre: Boolean,
    exitConfirmPending: Boolean,
    discoverHasSelectedPlatform: Boolean = false
): MainTabBackAction {
    return when {
        selectedTab == TopTab.DISCOVER && discoverHasSelectedPlatform -> MainTabBackAction.CLEAR_DISCOVER_PLATFORM
        selectedTab == TopTab.DISCOVER && discoverHasSelectedGenre -> MainTabBackAction.CLEAR_DISCOVER_GENRE
        selectedTab == TopTab.HOME && !homeIsAtTop -> MainTabBackAction.SCROLL_HOME_TO_TOP
        !isCompact && !topNavHasFocus -> MainTabBackAction.FOCUS_TOP_NAV
        selectedTab != TopTab.HOME -> MainTabBackAction.SWITCH_TO_HOME
        !exitConfirmPending -> MainTabBackAction.SHOW_EXIT_CONFIRM
        else -> MainTabBackAction.ALLOW_SYSTEM_EXIT
    }
}

class BackPressDispatcher {
    private val entries = mutableListOf<() -> Unit>()

    fun push(entry: () -> Unit) {
        entries.remove(entry)
        entries.add(entry)
    }

    fun remove(entry: () -> Unit) {
        entries.remove(entry)
    }

    fun dispatch(): Boolean {
        val top = entries.lastOrNull() ?: return false
        top.invoke()
        return true
    }

    fun size(): Int = entries.size
}

val LocalDesktopBackDispatcher = staticCompositionLocalOf<BackPressDispatcher?> { null }
