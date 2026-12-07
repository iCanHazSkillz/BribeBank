package com.homeflixlab.bribebank.feature.home

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.google.firebase.FirebaseApp
import com.homeflixlab.bribebank.core.designsystem.component.BlockCard
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.component.BrandButtonStyle
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme

/** Whether this phone shows BribeBank notifications, and how to turn them on. */
class NotificationAccess(
    val pushAvailable: Boolean,
    val granted: Boolean,
    val dismissed: Boolean,
    val request: () -> Unit,
    val openSettings: () -> Unit,
    val dismiss: () -> Unit,
)

@Composable
fun rememberNotificationAccess(): NotificationAccess {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var granted by remember { mutableStateOf(isGranted(context)) }
    var dismissed by remember { mutableStateOf(prefs(context).getBoolean(KEY_DISMISSED, false)) }
    // Coming back from system settings: check again.
    LifecycleResumeEffect(Unit) {
        granted = isGranted(context)
        onPauseOrDispose {}
    }
    val openSettings = {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = isGranted(context)
        // Said no for good: the system won't ask again, so the next tap goes to settings.
        if (!ok) prefs(context).edit { putBoolean(KEY_ASKED, true) }
    }
    return NotificationAccess(
        pushAvailable = remember { FirebaseApp.getApps(context).isNotEmpty() },
        granted = granted,
        dismissed = dismissed,
        request = {
            val canAsk = !prefs(context).getBoolean(KEY_ASKED, false) ||
                activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == true
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && canAsk) {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                openSettings()
            }
        },
        openSettings = openSettings,
        dismiss = {
            dismissed = true
            prefs(context).edit { putBoolean(KEY_DISMISSED, true) }
        },
    )
}

/**
 * Asks at a moment it makes sense: a kid has just sent a task for a check, or a parent has
 * something waiting. "Not now" hides it for good; the Me screen can still turn them on.
 */
@Composable
fun NotificationAskCard(isParent: Boolean, modifier: Modifier = Modifier) {
    val access = rememberNotificationAccess()
    if (!access.pushAvailable || access.granted || access.dismissed) return
    val colors = BribeBankTheme.colors
    BlockCard(modifier = modifier, accent = colors.recap) {
        Text(
            if (isParent) "Get a ping when something's waiting" else "Want to know the moment it's approved?",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            if (isParent) "Approve tasks right from the notification, without opening the app."
            else "Turn on notifications for approvals, new rewards and deadlines.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BrandButton("Turn on", onClick = access.request)
            BrandButton("Not now", onClick = access.dismiss, style = BrandButtonStyle.Secondary)
        }
    }
}

private const val PREFS = "notifications"
private const val KEY_DISMISSED = "askDismissed"
private const val KEY_ASKED = "askedBefore"

private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

private fun isGranted(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
        NotificationManagerCompat.from(context).areNotificationsEnabled()
