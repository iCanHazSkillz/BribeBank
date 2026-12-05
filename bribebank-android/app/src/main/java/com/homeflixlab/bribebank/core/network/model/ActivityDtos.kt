@file:UseSerializers(InstantSerializer::class)

package com.homeflixlab.bribebank.core.network.model

import com.homeflixlab.bribebank.core.network.InstantSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.time.Instant

@Serializable
data class HistoryEventDto(
    val id: String,
    val familyId: String,
    val userId: String,
    /** Snapshot of the child's name. */
    val userName: String,
    val title: String,
    val emoji: String,
    /** e.g. `TASK_ASSIGNED`, `REWARD_CLAIMED`, `WHEEL_SPIN_WON` (open-ended). */
    val action: String,
    /** Snapshot of the actor's name (parent, child, or e.g. "Prize Wheel"). */
    val assignerName: String,
    /** JSON string with lifecycle metadata for the activity feed (parsed in M6). */
    val metadata: String? = null,
    val createdAt: Instant,
)

@Serializable
data class NotificationDto(
    val id: String,
    val userId: String,
    val message: String,
    val isRead: Boolean = false,
    val createdAt: Instant,
)

@Serializable
data class TemplateImportResultDto(
    val success: Boolean = false,
    val imported: Int = 0,
    /** New templates only (servers before 2.0 leave it out). */
    val created: Int? = null,
    val errors: List<String>? = null,
    val message: String? = null,
)
