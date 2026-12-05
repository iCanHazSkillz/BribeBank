package com.homeflixlab.bribebank.feature.account

import com.homeflixlab.bribebank.core.model.Family
import com.homeflixlab.bribebank.core.model.Role
import com.homeflixlab.bribebank.core.model.User
import com.homeflixlab.bribebank.core.network.ApiError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountTest {
    private fun user(id: String, role: Role, familyId: String = "f") = User(id, familyId, id, id.uppercase(), role, "", null, 0)
    private val mom = user("mom", Role.PARENT)
    private val dad = user("dad", Role.PARENT)
    private val ava = user("ava", Role.CHILD)
    private val leo = user("leo", Role.CHILD)
    private val family = Family("f", "Smiths", null, null, ownerId = "mom")

    @Test
    fun `same rules as the server for who manages whom`() {
        assertTrue(FamilyPermissions.canManage(mom, dad, family))
        assertTrue(FamilyPermissions.canManage(dad, ava, family))
        assertTrue(FamilyPermissions.canManage(dad, dad, family))
        assertFalse(FamilyPermissions.canManage(dad, mom, family))
        assertTrue(FamilyPermissions.canManage(ava, ava, family))
        assertFalse(FamilyPermissions.canManage(ava, leo, family))
        assertFalse(FamilyPermissions.canManage(mom, user("x", Role.CHILD, familyId = "other"), family))
    }

    @Test
    fun `only the owner changes roles and hands over, never to or for themselves`() {
        assertTrue(FamilyPermissions.canChangeRole(mom, ava, family))
        assertTrue(FamilyPermissions.canChangeRole(mom, dad, family))
        assertFalse(FamilyPermissions.canChangeRole(mom, mom, family))
        assertFalse(FamilyPermissions.canChangeRole(dad, ava, family))
        assertTrue(FamilyPermissions.canMakeOwner(mom, dad, family))
        assertFalse(FamilyPermissions.canMakeOwner(mom, ava, family))
        assertFalse(FamilyPermissions.canMakeOwner(dad, mom, family))
    }

    @Test
    fun `account forms check what they need`() {
        assertNull(AccountRules.profile("Ava", "ava"))
        assertEquals("Usernames can't have spaces.", AccountRules.profile("Ava", "a va"))
        assertEquals("Enter your current password.", AccountRules.password("longenough", "longenough", ""))
        assertNull(AccountRules.password("longenough", "longenough", null))
        assertEquals("The passwords don't match.", AccountRules.password("longenough", "longenougx", "old"))
        assertEquals("The new password needs at least 8 characters.", AccountRules.password("short", "short", null))
    }

    @Test
    fun `account errors read clearly`() {
        assertEquals("That isn't your current password.", AccountViewModel.errorText(ApiError.Http(400, "WRONG_PASSWORD")))
        assertEquals("Only the family's owner can do that.", AccountViewModel.errorText(ApiError.Http(403, "OWNER_ONLY")))
    }

    @Test
    fun `a timezone is a real zone, typed loosely`() {
        assertEquals("America/Toronto", AccountRules.timezone(" america/toronto "))
        assertEquals("America/New_York", AccountRules.timezone("America/New York"))
        assertEquals("UTC", AccountRules.timezone("UTC"))
        assertNull(AccountRules.timezone("Mars/Base"))
        assertNull(AccountRules.timezone("EST5"))
    }
}
