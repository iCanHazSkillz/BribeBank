package com.homeflixlab.bribebank.core.model

import java.time.Instant

data class HistoryEvent(
    val id: String,
    val familyId: String,
    val userId: String,
    val userName: String,
    val title: String,
    val emoji: String,
    val action: String,
    val actorName: String,
    /** Raw JSON lifecycle metadata (parsed in M6). */
    val metadata: String?,
    val timestamp: Instant,
)

data class AppNotification(
    val id: String,
    val userId: String,
    val message: String,
    val isRead: Boolean,
    val timestamp: Instant,
)

data class TemplateImportResult(val imported: Int, val errors: List<String>, val message: String?)
