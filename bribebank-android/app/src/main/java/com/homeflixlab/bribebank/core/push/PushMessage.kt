package com.homeflixlab.bribebank.core.push

/**
 * A push from the server, as the FCM data message carries it (see the API's `fcmDataFor`):
 * `type`, `title`, `body`, `tag`, `targetId` and the comma-separated `actions` that can work for
 * it. The app builds the notification itself, so the channel, the buttons and where a tap goes
 * are decided here.
 */
data class PushMessage(
    val type: String,
    val title: String,
    val body: String,
    val tag: String?,
    val targetId: String?,
    val serverActions: List<String>,
) {
    val channel: PushChannel get() = channelFor(type)

    val destination: PushDestination get() = destinationFor(type, targetId)

    /** Buttons shown, in order (Android shows at most three). */
    val buttons: List<PushAction>
        get() = buildList {
            if (targetId == null) return@buildList
            when (type) {
                // Parents: approve from the shade, or open it to look first (or send it back).
                in APPROVAL_TYPES -> {
                    if ("APPROVE" in serverActions) add(PushAction.APPROVE)
                    add(PushAction.REVIEW)
                }
                // Kids: take it, say it's done, or be reminded later.
                "TASK_ASSIGNED", "DEADLINE_WARNING" -> {
                    if ("GET_IT" in serverActions) add(PushAction.GET_IT)
                    if ("DONE" in serverActions) add(PushAction.DONE)
                    if (type == "TASK_ASSIGNED") add(PushAction.REMIND)
                }
            }
        }

    /** One notification per thing: a newer push about the same task replaces the older one. */
    val notificationId: Int get() = "${tag ?: type}:${targetId.orEmpty()}".hashCode()

    /** For carrying a message through an intent or a worker. */
    fun toMap(): Map<String, String> = buildMap {
        put("type", type)
        put("title", title)
        put("body", body)
        tag?.let { put("tag", it) }
        targetId?.let { put("targetId", it) }
        put("actions", serverActions.joinToString(","))
    }

    companion object {
        /** Task or claim that waits for a parent. */
        val APPROVAL_TYPES = setOf("TASK_COMPLETED", "REWARD_CLAIMED", "STORE_PURCHASE")

        private val WIN_TYPES = setOf(
            "TASK_VERIFIED", "REWARD_VERIFIED", "REWARD_APPROVED", "STORE_FULFILLED", "GOAL_REACHED", "REWARD_ASSIGNED",
        )

        /** Null when it isn't a BribeBank push (no title, or nothing at all). */
        fun parse(data: Map<String, String>): PushMessage? {
            val title = data["title"]?.takeIf { it.isNotBlank() } ?: return null
            return PushMessage(
                type = data["type"]?.takeIf { it.isNotBlank() } ?: "GENERAL",
                title = title,
                body = data["body"].orEmpty(),
                tag = data["tag"]?.takeIf { it.isNotBlank() },
                targetId = data["targetId"]?.takeIf { it.isNotBlank() },
                serverActions = data["actions"].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() },
            )
        }

        fun channelFor(type: String): PushChannel = when (type) {
            in APPROVAL_TYPES -> PushChannel.APPROVALS
            "DEADLINE_WARNING" -> PushChannel.DEADLINES
            in WIN_TYPES -> PushChannel.WINS
            "TICKETS_GIVEN" -> PushChannel.TICKETS
            else -> PushChannel.UPDATES
        }

        fun destinationFor(type: String, targetId: String?): PushDestination = when (type) {
            "TASK_COMPLETED" -> targetId?.let { PushDestination.Review(it) } ?: PushDestination.Inbox
            "REWARD_CLAIMED", "STORE_PURCHASE" -> PushDestination.Inbox
            "GOAL_REACHED", "STORE_ITEM_ADDED", "STORE_DENIED" -> PushDestination.Shop
            "TICKETS_GIVEN" -> PushDestination.Activity
            else -> PushDestination.Home
        }
    }
}

/** What a button does. [background] ones run without opening the app. */
enum class PushAction(val label: String, val background: Boolean, val doing: String, val done: String) {
    APPROVE("Approve", true, "Approving…", "Approved ✓"),
    REVIEW("Review", false, "", ""),
    GET_IT("Get it", true, "Taking it…", "It's yours ✓"),
    DONE("Done", true, "Sending…", "Sent for a check ✓"),
    REMIND("Remind me", true, "", "I'll remind you in an hour"),
}

/** Notification channels: people can mute each kind on its own in system settings. */
enum class PushChannel(val id: String, val title: String, val description: String, val important: Boolean) {
    APPROVALS("approvals", "Waiting for you", "Tasks and rewards to check", true),
    DEADLINES("deadlines", "Deadlines", "A task is about to run out of time", true),
    WINS("wins", "Wins", "Approved tasks, new rewards and goals reached", false),
    TICKETS("tickets", "Tickets", "Tickets given to you", false),
    UPDATES("updates", "Tasks and family news", "New tasks, changes and shop news", false),
}

/** Where a tap opens the app. Also the target of app shortcuts. */
sealed interface PushDestination {
    /** The first tab: Today for kids, Inbox for parents. */
    data object Home : PushDestination
    data object Inbox : PushDestination
    data class Review(val assignmentId: String) : PushDestination
    data object Shop : PushDestination
    data object Activity : PushDestination
    data object Give : PushDestination

    fun toUri(): String = when (this) {
        Home -> "bribebank://open"
        Inbox -> "bribebank://open?to=inbox"
        is Review -> "bribebank://open?to=review&id=$assignmentId"
        Shop -> "bribebank://open?to=shop"
        Activity -> "bribebank://open?to=activity"
        Give -> "bribebank://open?to=give"
    }

    companion object {
        private val ID = Regex("^[A-Za-z0-9_-]{1,64}$")

        /** Reads `bribebank://open?to=…`; anything else is null. */
        fun parse(uri: String?): PushDestination? {
            val text = uri ?: return null
            if (!text.startsWith("bribebank://open")) return null
            val rest = text.removePrefix("bribebank://open")
            if (rest.isNotEmpty() && !rest.startsWith("?")) return null
            val query = rest.removePrefix("?").split('&').filter { it.isNotEmpty() }.associate {
                it.substringBefore('=') to it.substringAfter('=', "")
            }
            return when (query["to"]) {
                null, "" -> Home
                "inbox" -> Inbox
                "review" -> query["id"]?.takeIf { ID.matches(it) }?.let { Review(it) } ?: Inbox
                "shop" -> Shop
                "activity" -> Activity
                "give" -> Give
                else -> Home
            }
        }
    }
}
