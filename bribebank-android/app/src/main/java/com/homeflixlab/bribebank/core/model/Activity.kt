@file:UseSerializers(InstantSerializer::class)

package com.homeflixlab.bribebank.core.model

import com.homeflixlab.bribebank.core.network.InstantSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.time.Instant

@Serializable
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

@Serializable
data class AppNotification(
    val id: String,
    val userId: String,
    val message: String,
    val isRead: Boolean,
    val timestamp: Instant,
)

@Serializable
data class TemplateImportResult(
    val imported: Int,
    val errors: List<String>,
    val message: String?,
    /** Newly added (the rest of [imported] were already in the library); null from older servers. */
    val created: Int? = null,
)
