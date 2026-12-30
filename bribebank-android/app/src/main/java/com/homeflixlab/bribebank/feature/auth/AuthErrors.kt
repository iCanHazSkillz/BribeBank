package com.homeflixlab.bribebank.feature.auth

import com.homeflixlab.bribebank.core.model.FamilyLimits
import com.homeflixlab.bribebank.core.network.ApiError

/** User-facing text for auth API failures. Codes come from bribebank-api's authController. */
fun ApiError.toAuthMessage(): String = when (this) {
    ApiError.NoServer -> "No server is set up yet. Add your server address first."
    is ApiError.Network -> "Can't reach the server. Check your connection and try again."
    is ApiError.Unauthorized -> "Your session expired. Please sign in again."
    is ApiError.Unexpected -> "The server sent an unexpected response. Is this a BribeBank server?"
    is ApiError.Http -> when (errorCode) {
        "Invalid credentials", "MISSING_CREDENTIALS" -> "Incorrect username or password."
        "USERNAME_TAKEN" -> "That username is already taken. Please choose another."
        "Invalid or expired join code" -> "That join code is invalid or has expired. Ask a parent for a new one."
        "INVALID_RECOVERY_CREDENTIALS" -> "Invalid recovery details. Check the username and recovery key."
        "TOO_MANY_ATTEMPTS" -> "Too many attempts. Please wait a few minutes and try again."
        "WEAK_PASSWORD" -> "The new password must be at least $MIN_PASSWORD_LENGTH characters."
        "PASSWORD_TOO_SHORT" -> "The password must be at least $MIN_PASSWORD_LENGTH characters."
        "FAMILY_FULL_KIDS" -> "This family already has ${FamilyLimits.MAX_KIDS} kids, the most it can have. Ask a parent."
        "FAMILY_FULL_PARENTS" -> "This family already has ${FamilyLimits.MAX_PARENTS} parents, the most it can have."
        "INVALID_INVITE" -> "This invite has expired or was replaced. Ask for a new link."
        "INVITE_REQUIRED" -> "This server only takes new families with an invite. Ask whoever runs it for a link."
        "MISSING_FIELDS" -> "Please fill in all fields."
        else -> if (status >= 500) "The server had a problem. Please try again." else "Something went wrong (${errorCode ?: status})."
    }
}

/** Same rule the API applies to password resets; the app also uses it for new parent accounts. */
const val MIN_PASSWORD_LENGTH = 8
