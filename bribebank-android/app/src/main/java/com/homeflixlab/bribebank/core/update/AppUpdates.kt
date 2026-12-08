package com.homeflixlab.bribebank.core.update

import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Google Play In-App Updates for [activity]. A new version downloads in the background
 * (flexible flow) and, once it's there, [ready] asks for a restart. An update marked high
 * priority in Play (4 or 5) is installed straight away instead (immediate flow), for fixes that
 * can't wait. Installs not from Play (debug builds, sideloads) simply never see an update.
 */
class AppUpdates(private val activity: ComponentActivity) : DefaultLifecycleObserver {
    // Created on first use: this object is built with the activity, before it has a context.
    private val manager: AppUpdateManager by lazy { AppUpdateManagerFactory.create(activity) }
    private val launcher: ActivityResultLauncher<IntentSenderRequest> =
        activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { }

    private val _ready = MutableStateFlow(false)
    /** Downloaded and waiting for a restart. */
    val ready: StateFlow<Boolean> = _ready

    /** Asked once per run: "Later" (or backing out of Play's sheet) isn't asked again until next launch. */
    private var asked = false

    private val listener = InstallStateUpdatedListener { state ->
        if (state.installStatus() == InstallStatus.DOWNLOADED) _ready.value = true
    }

    init {
        activity.lifecycle.addObserver(this)
    }

    override fun onCreate(owner: LifecycleOwner) {
        manager.registerListener(listener)
    }

    override fun onResume(owner: LifecycleOwner) {
        manager.appUpdateInfo.addOnSuccessListener(::handle).addOnFailureListener { Log.d(TAG, "No update check: ${it.message}") }
    }

    override fun onDestroy(owner: LifecycleOwner) {
        manager.unregisterListener(listener)
    }

    private fun handle(info: AppUpdateInfo) {
        when {
            info.installStatus() == InstallStatus.DOWNLOADED -> _ready.value = true
            // An immediate update left half-done (the app was closed): carry on with it.
            info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS ->
                start(info, AppUpdateType.IMMEDIATE)
            info.updateAvailability() != UpdateAvailability.UPDATE_AVAILABLE || asked -> Unit
            info.updatePriority() >= HIGH_PRIORITY && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) ->
                start(info, AppUpdateType.IMMEDIATE)
            info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) -> start(info, AppUpdateType.FLEXIBLE)
        }
    }

    private fun start(info: AppUpdateInfo, type: Int) {
        asked = true
        runCatching { manager.startUpdateFlowForResult(info, launcher, AppUpdateOptions.newBuilder(type).build()) }
            .onFailure { Log.w(TAG, "Update flow didn't start", it) }
    }

    /** Installs the downloaded update (the app restarts). */
    fun restart() {
        _ready.value = false
        manager.completeUpdate()
    }

    fun later() {
        _ready.value = false
    }

    private companion object {
        const val TAG = "AppUpdates"
        const val HIGH_PRIORITY = 4
    }
}

/** "A new version is ready" once it has downloaded. */
@Composable
fun AppUpdatePrompt(updates: AppUpdates) {
    val ready by updates.ready.collectAsStateWithLifecycle()
    if (!ready) return
    AlertDialog(
        onDismissRequest = updates::later,
        title = { Text("Update ready") },
        text = { Text("A new version of BribeBank has downloaded. Restart to start using it.") },
        confirmButton = { TextButton(onClick = updates::restart) { Text("Restart") } },
        dismissButton = { TextButton(onClick = updates::later) { Text("Later") } },
    )
}
