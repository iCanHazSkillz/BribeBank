package com.homeflixlab.bribebank.core.push

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * Android 13 added a runtime permission for notifications. Before it (Android 12), there is
 * nothing to ask for: notifications only need to be switched on in system settings, and
 * checking POST_NOTIFICATIONS there always says "denied".
 */
object NotificationPermission {
    val hasRuntimePermission: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** The runtime permission still has to be granted (always false before Android 13). */
    fun needsRequest(context: Context): Boolean =
        hasRuntimePermission &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    /** BribeBank notifications would be shown right now. */
    fun canPost(context: Context): Boolean =
        !needsRequest(context) && NotificationManagerCompat.from(context).areNotificationsEnabled()
}
