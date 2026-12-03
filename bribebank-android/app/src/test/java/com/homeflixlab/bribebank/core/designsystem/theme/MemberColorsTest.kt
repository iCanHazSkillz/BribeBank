package com.homeflixlab.bribebank.core.designsystem.theme

import com.homeflixlab.bribebank.core.model.Role
import com.homeflixlab.bribebank.core.model.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class MemberColorsTest {

    private fun user(id: String, role: Role = Role.CHILD, joined: Long = 0) =
        User(id, "f", id, id, role, "bg-blue-500", null, 0, Instant.ofEpochSecond(joined))

    @Test fun `kids get palette colors by join order, parents the action color`() {
        val dad = user("dad", Role.PARENT)
        val ava = user("ava", joined = 1)
        val leo = user("leo", joined = 2)
        val members = listOf(leo, dad, ava)
        val c = MidnightColors
        assertEquals(c.kidAccent(0), MemberColors.accentFor(ava, members, c))
        assertEquals(c.kidAccent(1), MemberColors.accentFor(leo, members, c))
        assertEquals(c.action, MemberColors.accentFor(dad, members, c))
    }

    @Test fun `template colors map onto accents`() {
        val c = SorbetColors
        assertEquals(c.streak, MemberColors.accentForTemplate("bg-red-100 text-red-800 border-red-200", c))
        assertEquals(c.win, MemberColors.accentForTemplate("bg-purple-100 text-purple-800", c))
        assertEquals(c.recap, MemberColors.accentForTemplate("bg-pink-100", c))
        assertNull(MemberColors.accentForTemplate(null, c))
        assertNull(MemberColors.accentForTemplate("bg-gray-100", c))
    }
}
