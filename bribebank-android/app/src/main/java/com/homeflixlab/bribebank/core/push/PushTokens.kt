package com.homeflixlab.bribebank.core.push

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.homeflixlab.bribebank.BuildConfig
import com.homeflixlab.bribebank.core.data.auth.SessionRepository
import com.homeflixlab.bribebank.core.data.auth.SessionState
import com.homeflixlab.bribebank.core.data.remote.AppRemoteDataSource
import com.homeflixlab.bribebank.core.network.ApiError
import com.homeflixlab.bribebank.core.network.ApiResult
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * This phone's FCM token and its registration with the BribeBank server. Push is optional: a
 * build without Firebase settings (no google-services.json) simply has no token.
 */
@Singleton
class PushTokens @Inject constructor(
    @ApplicationContext private val context: Context,
    private val remote: AppRemoteDataSource,
) {
    val available: Boolean get() = FirebaseApp.getApps(context).isNotEmpty()

    suspend fun current(): String? = if (!available) null else FirebaseMessaging.getInstance().token.awaitOrNull()

    suspend fun register(): ApiResult<Unit>? {
        val token = current() ?: return null
        return remote.registerPushToken(token, Build.MODEL)
    }

    /** Before signing out on purpose: tell the server to stop (best effort, a few seconds at most). */
    suspend fun unregister() {
        withTimeoutOrNull(UNREGISTER_TIMEOUT_MS) {
            current()?.let { remote.unregisterPushToken(it) }
        }
    }

    /**
     * After any sign-out: a new token next time, so pushes for the old account can't arrive even
     * if the server never heard about it (it forgets the old token on its next send).
     */
    suspend fun forget() {
        if (available) FirebaseMessaging.getInstance().deleteToken().awaitOrNull()
    }

    fun syncSoon() = PushTokenWorker.enqueue(context)

    companion object {
        private const val UNREGISTER_TIMEOUT_MS = 3_000L

        /** Starts Firebase from the BuildConfig values when this build has them. */
        fun initFirebase(context: Context) {
            if (BuildConfig.FIREBASE_APP_ID.isEmpty() || FirebaseApp.getApps(context).isNotEmpty()) return
            val options = FirebaseOptions.Builder()
                .setApplicationId(BuildConfig.FIREBASE_APP_ID)
                .setApiKey(BuildConfig.FIREBASE_API_KEY)
                .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
                .setGcmSenderId(BuildConfig.FIREBASE_SENDER_ID)
                .build()
            runCatching { FirebaseApp.initializeApp(context, options) }
                .onFailure { Log.w("PushTokens", "Firebase could not start; push is off", it) }
        }
    }
}

private suspend fun <T> Task<T>.awaitOrNull(): T? = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task -> cont.resume(if (task.isSuccessful) task.result else null) }
}

/** Sends this phone's token to the server whenever someone signs in or Firebase rotates it. */
@HiltWorker
class PushTokenWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val sessions: SessionRepository,
    private val tokens: PushTokens,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val state = withTimeoutOrNull(10_000) { sessions.state.first { it !is SessionState.Loading } }
        if (state !is SessionState.SignedIn) return Result.success()
        return when (val result = tokens.register()) {
            null, is ApiResult.Success -> Result.success()
            is ApiResult.Failure -> when (result.error) {
                is ApiError.Network, is ApiError.Http -> if (runAttemptCount < 5) Result.retry() else Result.failure()
                else -> Result.success()
            }
        }
    }

    companion object {
        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<PushTokenWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("push-token", ExistingWorkPolicy.REPLACE, request)
        }
    }
}
