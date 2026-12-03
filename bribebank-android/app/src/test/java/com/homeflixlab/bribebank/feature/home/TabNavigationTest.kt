package com.homeflixlab.bribebank.feature.home

import androidx.compose.runtime.mutableIntStateOf
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.homeflixlab.bribebank.navigation.ParentInboxKey
import com.homeflixlab.bribebank.navigation.ParentKidKey
import com.homeflixlab.bribebank.navigation.ParentKidsKey
import com.homeflixlab.bribebank.navigation.ParentLibraryKey
import com.homeflixlab.bribebank.navigation.ParentProfileKey
import org.junit.Assert.assertEquals
import org.junit.Test

class TabNavigationTest {

    private val tabs = listOf(ParentInboxKey, ParentKidsKey, ParentLibraryKey)
    private val nav = TabNavigation(tabs, mutableIntStateOf(0), tabs.associateWith { NavBackStack<NavKey>(it) })

    @Test fun `each tab keeps its own stack`() {
        nav.navigate(ParentKidsKey)
        nav.navigate(ParentKidKey("leo"))
        nav.navigate(ParentLibraryKey)
        nav.navigate(ParentProfileKey)
        nav.navigate(ParentKidsKey)

        assertEquals(ParentKidsKey, nav.currentTab)
        assertEquals(listOf(ParentKidsKey, ParentKidKey("leo")), nav.stacks.getValue(ParentKidsKey).toList())
        assertEquals(listOf(ParentLibraryKey, ParentProfileKey), nav.stacks.getValue(ParentLibraryKey).toList())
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
}
