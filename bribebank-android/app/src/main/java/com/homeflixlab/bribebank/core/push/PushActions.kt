package com.homeflixlab.bribebank.core.push

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.IntentCompat
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.homeflixlab.bribebank.core.data.auth.SessionRepository
import com.homeflixlab.bribebank.core.data.auth.SessionState
import com.homeflixlab.bribebank.core.data.family.FamilyDataRepository
import com.homeflixlab.bribebank.core.data.remote.BountyRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.RewardRemoteDataSource
import com.homeflixlab.bribebank.core.network.ApiError
import com.homeflixlab.bribebank.core.network.ApiResult
import com.homeflixlab.bribebank.core.realtime.SyncTarget
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/** A notification button was pressed: hand it to WorkManager so it survives a bad connection. */
class PushActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.getStringExtra(EXTRA_ACTION)?.let { runCatching { PushAction.valueOf(it) }.getOrNull() } ?: return
        @Suppress("UNCHECKED_CAST")
        val fields = (IntentCompat.getSerializableExtra(intent, EXTRA_MESSAGE, HashMap::class.java) as? HashMap<String, String>) ?: return
        val message = PushMessage.parse(fields) ?: return
        PushActionWorker.enqueue(context, message, action)
    }

    companion object {
        private const val EXTRA_ACTION = "action"
        private const val EXTRA_MESSAGE = "message"

        fun intent(context: Context, message: PushMessage, action: PushAction): Intent =
            Intent(context, PushActionReceiver::class.java)
                .putExtra(EXTRA_ACTION, action.name)
                .putExtra(EXTRA_MESSAGE, HashMap(message.toMap()))
    }
}

/** How a button's call ended, decided from the server's answer. */
enum class PushOutcome { DONE, ALREADY_HANDLED, NEEDS_APP, RETRY, SIGNED_OUT }

object PushOutcomes {
    /**
     * Approving twice, taking a task someone already took, or acting on a task that's gone all
     * end the same way: nothing left to do here. A photo the task needs can only come from the app.
     */
    fun of(result: ApiResult<*>): PushOutcome = when (result) {
        is ApiResult.Success -> PushOutcome.DONE
        is ApiResult.Failure -> when (val error = result.error) {
            is ApiError.Unauthorized -> PushOutcome.SIGNED_OUT
            is ApiError.Http -> when {
                error.errorCode == "PHOTO_REQUIRED" -> PushOutcome.NEEDS_APP
                error.status == 403 -> PushOutcome.NEEDS_APP
                error.status in 400..499 -> PushOutcome.ALREADY_HANDLED
                else -> PushOutcome.RETRY
            }
            is ApiError.Network -> PushOutcome.RETRY
            ApiError.NoServer -> PushOutcome.SIGNED_OUT
            is ApiError.Unexpected -> PushOutcome.NEEDS_APP
        }
    }

    fun failedText(action: PushAction, outcome: PushOutcome): String = when {
        outcome == PushOutcome.NEEDS_APP && action == PushAction.DONE -> "This one needs a photo. Tap to add it."
        outcome == PushOutcome.ALREADY_HANDLED && action == PushAction.GET_IT -> "This one's already taken."
        outcome == PushOutcome.ALREADY_HANDLED -> "Already taken care of."
        else -> "That didn't go through. Tap to open BribeBank."
    }
}

/**
 * Runs a notification button in the background. The calls are idempotent on the server, so a
 * retry after a lost answer can't approve or pay twice.
 */
@HiltWorker
class PushActionWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val sessions: SessionRepository,
    private val bounties: BountyRemoteDataSource,
    private val rewards: RewardRemoteDataSource,
    private val family: FamilyDataRepository,
    private val notifier: PushNotifier,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val fields = inputData.keyValueMap.filterKeys { it != KEY_ACTION }.mapValues { it.value.toString() }
        val message = PushMessage.parse(fields) ?: return Result.success()
        val action = inputData.getString(KEY_ACTION)?.let { runCatching { PushAction.valueOf(it) }.getOrNull() }
            ?: return Result.success()
        // The reminder is the same notification, shown again an hour later.
        if (action == PushAction.REMIND) {
            if (signedIn()) notifier.show(message)
            return Result.success()
        }
        if (!signedIn()) {
            notifier.cancel(message)
            return Result.success()
        }
        val target = message.targetId ?: return Result.success()
        val outcome = PushOutcomes.of(perform(message, action, target))
        when (outcome) {
            PushOutcome.DONE -> notifier.showDone(message, action.done)
            PushOutcome.RETRY -> if (runAttemptCount < MAX_RETRIES) return Result.retry() else notifier.showFailed(message, PushOutcomes.failedText(action, outcome))
            PushOutcome.SIGNED_OUT -> notifier.cancel(message)
            PushOutcome.ALREADY_HANDLED, PushOutcome.NEEDS_APP -> notifier.showFailed(message, PushOutcomes.failedText(action, outcome))
        }
        if (outcome == PushOutcome.DONE || outcome == PushOutcome.ALREADY_HANDLED) {
            runCatching { family.refresh(setOf(SyncTarget.BOUNTY_ASSIGNMENTS, SyncTarget.ASSIGNED_REWARDS, SyncTarget.HOME, SyncTarget.INBOX)) }
        }
        return Result.success()
    }

    private suspend fun signedIn(): Boolean =
        withTimeoutOrNull(SESSION_WAIT_MS) { sessions.state.first { it !is SessionState.Loading } } is SessionState.SignedIn

    private suspend fun perform(message: PushMessage, action: PushAction, target: String): ApiResult<*> = when (action) {
        PushAction.APPROVE -> if (message.type == "TASK_COMPLETED") bounties.verify(target) else rewards.approve(target)
        PushAction.GET_IT -> bounties.accept(target)
        PushAction.DONE -> {
            // A new task is taken first; if it was already taken, that's fine too.
            val taken = if (message.type == "TASK_ASSIGNED") bounties.accept(target) else ApiResult.Success(Unit)
            val already = taken is ApiResult.Failure && (taken.error as? ApiError.Http)?.status == 400
            if (taken is ApiResult.Success || already) bounties.complete(target) else taken
        }
        PushAction.REVIEW, PushAction.REMIND -> ApiResult.Success(Unit)
    }

    companion object {
        private const val KEY_ACTION = "pushAction"
        private const val MAX_RETRIES = 4
        private const val SESSION_WAIT_MS = 10_000L
        private const val REMIND_AFTER_MINUTES = 60L

        fun enqueue(context: Context, message: PushMessage, action: PushAction) {
            val notifier = PushNotifier(context.applicationContext)
            val data = Data.Builder().putAll(message.toMap()).putString(KEY_ACTION, action.name).build()
            val request = OneTimeWorkRequestBuilder<PushActionWorker>().setInputData(data)
            if (action == PushAction.REMIND) {
                notifier.cancel(message)
                request.setInitialDelay(REMIND_AFTER_MINUTES, TimeUnit.MINUTES)
            } else {
                notifier.showWorking(message, action)
                request
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            }
            WorkManager.getInstance(context).enqueueUniqueWork(
                "push-action-${message.notificationId}-${action.name}",
                ExistingWorkPolicy.KEEP,
                request.build(),
            )
        }
    }
}
