package com.homeflixlab.bribebank.feature.parent

import com.homeflixlab.bribebank.core.model.Family
import com.homeflixlab.bribebank.core.model.FamilyLimits
import com.homeflixlab.bribebank.core.model.Role
import com.homeflixlab.bribebank.core.model.User
import com.homeflixlab.bribebank.core.network.ApiError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AddMemberTest {

    private fun user(id: String, role: Role) = User(id, "f", id, id.uppercase(), role, "", null, 0)

    private val owner = user("mom", Role.PARENT)
    private val other = user("dad", Role.PARENT)
    private val family = Family("f", "Smiths", "ABC123", null, ownerId = "mom")

    @Test
    fun `the owner can add kids and parents, another parent only kids`() {
        val members = listOf(owner, other, user("kid", Role.CHILD))
        assertEquals(listOf(Role.CHILD, Role.PARENT), FamilyRoom.of(members, family, owner).roles)
        assertEquals(listOf(Role.CHILD), FamilyRoom.of(members, family, other).roles)
        assertEquals(listOf(Role.CHILD), FamilyRoom.of(members, family.copy(ownerId = null), owner).roles)
    }

    @Test
    fun `counts and fullness follow the family limits`() {
        val kids = (1..FamilyLimits.MAX_KIDS).map { user("k$it", Role.CHILD) }
        val room = FamilyRoom.of(kids + owner, family, owner)
        assertTrue(room.full(Role.CHILD))
        assertFalse(room.full(Role.PARENT))
        assertEquals("10 of 10 kids", room.count(Role.CHILD))
        assertEquals("1 of 10 parents", room.count(Role.PARENT))
    }

    @Test
    fun `the form checks fields in the order they appear`() {
        // Built at runtime: no password-like literals in the repo.
        val longEnough = "a".repeat(com.homeflixlab.bribebank.feature.auth.MIN_PASSWORD_LENGTH)
        val ok = AddMemberForm(displayName = "Ava", username = "ava", password = longEnough, confirmPassword = longEnough)
        assertNull(AddMemberRules.check(ok))
        assertEquals("Add their name.", AddMemberRules.check(ok.copy(displayName = " ")))
        assertEquals("Pick a username for them.", AddMemberRules.check(ok.copy(username = "")))
        assertEquals("Usernames can't have spaces.", AddMemberRules.check(ok.copy(username = "ava b")))
        assertEquals("The password needs at least 8 characters.", AddMemberRules.check(ok.copy(password = "a".repeat(5), confirmPassword = "a".repeat(5))))
        assertEquals("The passwords don't match.", AddMemberRules.check(ok.copy(confirmPassword = "different1")))
    }

    @Test
    fun `family limits and owner rules read clearly`() {
        assertEquals("Your family already has 10 kids, the most it can have.", ParentViewModel.errorText(ApiError.Http(409, "FAMILY_FULL_KIDS")))
        assertEquals("Only the family's owner can do that.", ParentViewModel.errorText(ApiError.Http(403, "OWNER_ONLY")))
    }

    @Test
    fun `owner check needs a recorded owner`() {
        assertTrue(family.isOwner("mom"))
        assertFalse(family.isOwner("dad"))
        assertFalse(family.copy(ownerId = null).isOwner(null))
    }

    @Test
    fun `limits only show once the family is close to one`() {
        val kids = { n: Int -> (1..n).map { user("k$it", Role.CHILD) } }
        assertNull(FamilyRoom.of(kids(7) + owner, family, owner).nearNote)
        assertEquals("8 of 10 kids", FamilyRoom.of(kids(8) + owner, family, owner).nearNote)
    }

    @Test
    fun `giving several reads naturally`() {
        val r = { t: String -> Gift.Reward(com.homeflixlab.bribebank.core.model.RewardTemplate(t, "f", t, "🎁", "", com.homeflixlab.bribebank.core.model.PrizeType.FOOD, null)) }
        assertEquals("Give Pizza to Ava", ParentCopy.giveButton(listOf(r("Pizza")), listOf("Ava")))
        assertEquals("Give 2 rewards to Ava and Leo", ParentCopy.giveButton(listOf(r("Pizza"), r("Movie")), listOf("Ava", "Leo")))
        assertEquals("2 rewards for Ava", ParentCopy.gave(listOf(r("Pizza"), r("Movie")), listOf("Ava")))
    }
}
