package com.homeflixlab.bribebank.feature.onboarding

import com.homeflixlab.bribebank.core.model.Role
import com.homeflixlab.bribebank.navigation.ParentInboxKey
import com.homeflixlab.bribebank.navigation.ParentKidsKey
import com.homeflixlab.bribebank.navigation.ParentLibraryKey
import com.homeflixlab.bribebank.navigation.TeenActivityKey
import com.homeflixlab.bribebank.navigation.TeenMeKey
import com.homeflixlab.bribebank.navigation.TeenShopKey
import com.homeflixlab.bribebank.navigation.TeenTodayKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingTest {
    @Test fun `parents are added before kids`() {
        assertEquals(listOf(Role.PARENT, Role.CHILD), SetupStep.entries.map { it.role })
    }

    @Test fun `the tour visits every tab`() {
        assertEquals(setOf(ParentKidsKey, ParentLibraryKey, ParentInboxKey), AppTour.stops(isParent = true, isOwner = true).map { it.tab }.toSet())
        assertEquals(listOf(TeenTodayKey, TeenShopKey, TeenActivityKey, TeenMeKey), AppTour.stops(isParent = false, isOwner = false).map { it.tab })
    }

    @Test fun `only the owner hears about the recovery key`() {
        assertTrue(AppTour.stops(isParent = true, isOwner = true).last().body.contains("recovery key"))
        assertFalse(AppTour.stops(isParent = true, isOwner = false).any { "recovery key" in it.body })
    }
}
