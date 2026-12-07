package com.homeflixlab.bribebank.core.push

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.homeflixlab.bribebank.MainActivity
import com.homeflixlab.bribebank.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Builds and posts BribeBank notifications: channels, a tap that opens the right screen, buttons. */
@Singleton
class PushNotifier @Inject constructor(@ApplicationContext private val context: Context) {

    private val manager = NotificationManagerCompat.from(context)

    fun ensureChannels() {
        val system = context.getSystemService(NotificationManager::class.java)
        PushChannel.entries.forEach { channel ->
            val importance = if (channel.important) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT
            system.createNotificationChannel(
                NotificationChannel(channel.id, channel.title, importance).apply { description = channel.description },
            )
        }
    }

    fun canPost(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
            manager.areNotificationsEnabled()

    fun show(message: PushMessage) {
        if (!canPost()) return
        ensureChannels()
        val builder = base(message)
            .setContentText(message.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message.body))
            .setContentIntent(openIntent(message.destination, message.notificationId))
            .setAutoCancel(true)
        message.buttons.forEach { action ->
            val intent = if (action.background) actionIntent(message, action) else openIntent(message.destination, message.notificationId + action.ordinal)
            builder.addAction(0, action.label, intent)
        }
        post(message.notificationId, builder)
    }

    /** Replaces the buttons with "Approving…" while the work runs. */
    fun showWorking(message: PushMessage, action: PushAction) {
        if (!canPost() || action.doing.isEmpty()) return
        post(
            message.notificationId,
            base(message).setContentText(action.doing).setProgress(0, 0, true).setSilent(true).setOngoing(false),
        )
    }

    /** "Approved ✓", gone after a few seconds. */
    fun showDone(message: PushMessage, text: String) {
        if (!canPost()) return
        post(
            message.notificationId,
            base(message).setContentText(text).setSilent(true).setTimeoutAfter(DONE_TIMEOUT_MS).setAutoCancel(true)
                .setContentIntent(openIntent(message.destination, message.notificationId)),
        )
    }

    /** It didn't work: say so, and let a tap open the app to do it there. */
    fun showFailed(message: PushMessage, text: String) {
        if (!canPost()) return
        post(
            message.notificationId,
            base(message).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text)).setAutoCancel(true)
                .setContentIntent(openIntent(message.destination, message.notificationId)),
        )
    }

    fun cancel(message: PushMessage) = manager.cancel(message.notificationId)

    /** The present was unwrapped in the app: its "New reward" notification has done its job. */
    fun cancelNewReward(assignmentId: String) =
        manager.cancel(PushMessage("REWARD_ASSIGNED", "", "", "reward-assigned", assignmentId, emptyList()).notificationId)

    /** On sign-out: nothing about the family stays on the lock screen. */
    fun cancelAll() = manager.cancelAll()

    private fun base(message: PushMessage) = NotificationCompat.Builder(context, message.channel.id)
        .setSmallIcon(R.drawable.ic_stat_bribebank)
        .setColor(ContextCompat.getColor(context, R.color.notification_accent))
        .setContentTitle(message.title)
        .setCategory(if (message.channel == PushChannel.APPROVALS) NotificationCompat.CATEGORY_REMINDER else NotificationCompat.CATEGORY_SOCIAL)
        // Names and tasks stay off a locked screen; the title alone says what kind of thing it is.
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setPriority(if (message.channel.important) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)

    @Suppress("MissingPermission") // canPost() checked by every caller
    private fun post(id: Int, builder: NotificationCompat.Builder) {
        runCatching { manager.notify(id, builder.build()) }
    }

    private fun openIntent(destination: PushDestination, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context,
            requestCode,
            Intent(context, MainActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .setData(Uri.parse(destination.toUri()))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun actionIntent(message: PushMessage, action: PushAction): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            message.notificationId * 31 + action.ordinal,
            PushActionReceiver.intent(context, message, action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private companion object {
        const val DONE_TIMEOUT_MS = 4_000L
    }
}
