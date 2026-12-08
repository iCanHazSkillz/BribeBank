package com.homeflixlab.bribebank.core.data.family

import com.homeflixlab.bribebank.core.data.auth.SecretCipher
import com.homeflixlab.bribebank.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Last known family data on disk (encrypted with the session key), so the app can show the
 * wallet immediately on launch or while offline. Lives in no-backup storage and is deleted
 * on sign-out. Replaces the Room cache originally planned for M3: same benefit, far less code.
 */
class FamilySnapshotStore(
    /** Resolved on first use, on the IO dispatcher (finding the folder touches the disk). */
    fileProvider: () -> File,
    private val cipher: SecretCipher,
    private val json: Json,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val file by lazy(fileProvider)

    suspend fun load(): FamilySnapshot? = withContext(ioDispatcher) {
        if (!file.exists()) return@withContext null
        runCatching {
            json.decodeFromString(FamilySnapshot.serializer(), cipher.decrypt(file.readBytes()).decodeToString())
        }.getOrElse {
            file.delete() // unreadable (format change, key lost): start fresh
            null
        }
    }

    suspend fun save(snapshot: FamilySnapshot) = withContext(ioDispatcher) {
        val bytes = cipher.encrypt(json.encodeToString(FamilySnapshot.serializer(), snapshot).encodeToByteArray())
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    suspend fun clear() = withContext(ioDispatcher) {
        file.delete()
    }
}
