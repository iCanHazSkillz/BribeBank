package com.homeflixlab.bribebank.feature.auth

import com.homeflixlab.bribebank.core.network.ApiError
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class AuthFormValidationTest {

    @Test fun `server error codes map to friendly messages`() {
        assertEquals("Incorrect username or password.", ApiError.Http(400, "Invalid credentials").toAuthMessage())
        assertEquals("That username is already taken. Please choose another.", ApiError.Http(409, "USERNAME_TAKEN").toAuthMessage())
        assertEquals(
            "That join code is invalid or has expired. Ask a parent for a new one.",
            ApiError.Http(400, "Invalid or expired join code").toAuthMessage(),
        )
        assertEquals(
            "Invalid recovery details. Check the username and recovery key.",
            ApiError.Http(401, "INVALID_RECOVERY_CREDENTIALS").toAuthMessage(),
        )
        assertEquals("The server had a problem. Please try again.", ApiError.Http(500, "INTERNAL_SERVER_ERROR").toAuthMessage())
        assertEquals("Something went wrong (WEIRD_CODE).", ApiError.Http(400, "WEIRD_CODE").toAuthMessage())
        assertEquals(
            "Can't reach the server. Check your connection and try again.",
            ApiError.Network(IOException()).toAuthMessage(),
        )
    }
}
