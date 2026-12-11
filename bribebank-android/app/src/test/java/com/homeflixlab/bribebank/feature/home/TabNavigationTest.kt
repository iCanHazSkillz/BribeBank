package com.homeflixlab.bribebank.feature.home

import androidx.compose.runtime.mutableIntStateOf
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.homeflixlab.bribebank.navigation.ParentInboxKey
import com.homeflixlab.bribebank.navigation.ParentKidKey
import com.homeflixlab.bribebank.navigation.ParentKidsKey
import com.homeflixlab.bribebank.navigation.ParentLibraryKey
import com.homeflixlab.bribebank.navigation.ParentProfileKey
import com.homeflixlab.bribebank.core.push.PushDestination
import org.junit.Assert.assertEquals
import org.junit.Test

class TabNavigationTest {

    private val tabs = listOf(ParentInboxKey, ParentKidsKey, ParentLibraryKey)
    private val nav = TabNavigation(tabs, mutableIntStateOf(0), tabs.associateWith { NavBackStack<NavKey>(it) })

    @Test fun `each tab keeps its own stack`() {
        nav.navigate(ParentKidsKey)
        nav.navigate(ParentKidKey("leo"))
        nav.navigate(ParentLibraryKey)
        nav.navigate(ParentKidsKey)

        assertEquals(ParentKidsKey, nav.currentTab)
        assertEquals(listOf(ParentKidsKey, ParentKidKey("leo")), nav.stacks.getValue(ParentKidsKey).toList())
        assertEquals(listOf<NavKey>(ParentLibraryKey), nav.stacks.getValue(ParentLibraryKey).toList())
    }

    @Test fun `profile closes when you switch tabs, so the tab shows itself on return`() {
        nav.navigate(ParentProfileKey) // opened over the inbox
        nav.navigate(ParentKidsKey)
        nav.navigate(ParentInboxKey)

        assertEquals(ParentInboxKey, nav.currentTab)
        assertEquals(listOf<NavKey>(ParentInboxKey), nav.stacks.getValue(ParentInboxKey).toList())
    }

    @Test fun `back pops the tab, then returns to the first tab`() {
        nav.navigate(ParentKidsKey)
        nav.navigate(ParentKidKey("leo"))
        nav.goBack()
        assertEquals(listOf<NavKey>(ParentKidsKey), nav.stacks.getValue(ParentKidsKey).toList())
        nav.goBack()
        assertEquals(ParentInboxKey, nav.currentTab)
    }

    @Test fun `reselecting a tab pops it to its root`() {
        nav.navigate(ParentKidsKey)
        nav.navigate(ParentKidKey("leo"))
        nav.navigate(ParentKidsKey)
        assertEquals(listOf<NavKey>(ParentKidsKey), nav.stacks.getValue(ParentKidsKey).toList())
    }

    @Test fun `a parent with nothing waiting opens on Kids`() {
        assertEquals(ParentKidsKey, parentStartTab(inboxCount = 0, opening = null))
    }

    @Test fun `a parent with something waiting opens on the Inbox`() {
        assertEquals(ParentInboxKey, parentStartTab(inboxCount = 2, opening = null))
    }

    @Test fun `a notification about waiting work opens on the Inbox even if it's empty now`() {
        assertEquals(ParentInboxKey, parentStartTab(0, PushDestination.Review("task1")))
        assertEquals(ParentInboxKey, parentStartTab(0, PushDestination.Inbox))
    }

    @Test fun `shortcuts that aren't about the inbox follow the count`() {
        assertEquals(ParentKidsKey, parentStartTab(0, PushDestination.Give))
        assertEquals(ParentKidsKey, parentStartTab(0, PushDestination.Home))
        assertEquals(ParentInboxKey, parentStartTab(1, PushDestination.Shop))
    }

    @Test fun `opened on Kids, back returns to Kids, not the Inbox`() {
        val fromKids = TabNavigation(tabs, mutableIntStateOf(1), tabs.associateWith { NavBackStack<NavKey>(it) }, home = 1)
        assertEquals(ParentKidsKey, fromKids.currentTab)
        fromKids.navigate(ParentInboxKey)
        fromKids.goBack()
        assertEquals(ParentKidsKey, fromKids.currentTab)
        assertEquals(ParentKidsKey, fromKids.homeTab)
    }
}
