package com.homeflixlab.bribebank.feature.library

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homeflixlab.bribebank.core.data.family.FamilyDataRepository
import com.homeflixlab.bribebank.core.data.remote.ActivityRemoteDataSource
import com.homeflixlab.bribebank.core.model.TemplateImportResult
import com.homeflixlab.bribebank.core.network.ApiError
import com.homeflixlab.bribebank.core.network.ApiResult
import com.homeflixlab.bribebank.core.realtime.SyncTarget
import com.homeflixlab.bribebank.di.IoDispatcher
import com.homeflixlab.bribebank.feature.parent.ParentViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.LocalDate
import javax.inject.Inject

/** Which library list a file holds; [wire] is the export/import `type`. */
enum class TemplateKind(val wire: String, val noun: String) {
    TASKS("bounties", "tasks"),
    REWARDS("rewards", "rewards"),
}

/**
 * Checks a file before it's sent: the same shape the server's validator wants (it checks every
 * field again), so a wrong file gets a plain answer instead of a server error.
 */
object TemplateFile {
    const val MAX_BYTES = 2 * 1024 * 1024
    const val MAX_ITEMS = 1000

    sealed interface Check {
        data class Ok(val kind: TemplateKind, val items: Int, val document: JsonObject) : Check
        data class Bad(val why: String) : Check
    }

    fun check(text: String): Check {
        val root = runCatching { Json.parseToJsonElement(text) }.getOrNull() as? JsonObject
            ?: return Check.Bad("That file isn't a BribeBank library file.")
        val kind = when ((root["type"] as? JsonPrimitive)?.contentOrNull) {
            "bounties" -> TemplateKind.TASKS
            "rewards" -> TemplateKind.REWARDS
            else -> return Check.Bad("That file isn't a BribeBank library file.")
        }
        val items = root["items"] as? JsonArray ?: return Check.Bad("That file has no ${kind.noun} in it.")
        return when {
            items.isEmpty() -> Check.Bad("That file has no ${kind.noun} in it.")
            items.size > MAX_ITEMS -> Check.Bad("That file has more than $MAX_ITEMS ${kind.noun}.")
            items.any { item -> ((item as? JsonObject)?.get("name") as? JsonPrimitive)?.contentOrNull.isNullOrBlank() } ->
                Check.Bad("Some ${kind.noun} in that file have no name.")
            else -> Check.Ok(kind, items.size, root)
        }
    }

    /** "Added 3 tasks. 2 were already there". */
    fun importMessage(kind: TemplateKind, result: TemplateImportResult): String {
        val added = result.created ?: result.imported
        val already = (result.imported - added).coerceAtLeast(0)
        return buildString {
            append(if (added == 0) "No new ${kind.noun}" else "Added $added ${if (added == 1) kind.noun.removeSuffix("s") else kind.noun}")
            if (already > 0) append(". $already ${if (already == 1) "was" else "were"} already there")
            if (result.errors.isNotEmpty()) append(". ${result.errors.size} couldn't be added")
        }
    }

    fun fileName(kind: TemplateKind, today: LocalDate = LocalDate.now()) = "bribebank-${kind.noun}-$today.json"
}

/** Saves the library's tasks or rewards to a file the parent picks, and adds them from one. */
@HiltViewModel
class TemplateTransferViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val activity: ActivityRemoteDataSource,
    private val repository: FamilyDataRepository,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    private val pretty = Json { prettyPrint = true }

    fun export(kind: TemplateKind, to: Uri) = work {
        when (val result = activity.exportTemplates(kind.wire)) {
            is ApiResult.Failure -> say(ParentViewModel.errorText(result.error))
            is ApiResult.Success -> {
                val written = withContext(io) {
                    runCatching {
                        context.contentResolver.openOutputStream(to, "wt")!!.use {
                            it.write(pretty.encodeToString(JsonObject.serializer(), result.data).toByteArray())
                        }
                    }.isSuccess
                }
                val count = (result.data["items"] as? JsonArray)?.size ?: 0
                say(if (written) "Saved $count ${kind.noun}" else "That file couldn't be saved. Try another place.")
            }
        }
    }

    fun import(from: Uri) = work {
        val text = withContext(io) {
            runCatching {
                context.contentResolver.openInputStream(from)!!.use { input ->
                    val bytes = input.readUpTo(TemplateFile.MAX_BYTES + 1)
                    if (bytes.size > TemplateFile.MAX_BYTES) null else bytes.decodeToString()
                }
            }.getOrNull()
        }
        if (text == null) return@work say("That file couldn't be read, or it's too big.")
        when (val check = TemplateFile.check(text)) {
            is TemplateFile.Check.Bad -> say(check.why)
            is TemplateFile.Check.Ok -> when (val result = activity.importTemplates(check.document)) {
                is ApiResult.Failure -> say(importError(result.error))
                is ApiResult.Success -> {
                    repository.refresh(setOf(SyncTarget.BOUNTY_TEMPLATES, SyncTarget.REWARD_TEMPLATES))
                    say(TemplateFile.importMessage(check.kind, result.data))
                }
            }
        }
    }

    private fun importError(error: ApiError): String =
        if (error is ApiError.Http && error.status == 400) "Some of that file isn't right, so nothing was added."
        else ParentViewModel.errorText(error)

    private fun work(block: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                block()
            } finally {
                _busy.value = false
            }
        }
    }

    private fun say(text: String) {
        _messages.trySend(text)
    }
}

/** Reads at most [limit] bytes (InputStream.readNBytes needs Android 13). */
internal fun java.io.InputStream.readUpTo(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    while (out.size() < limit) {
        val read = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (read < 0) break
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}
