package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.data.local.dao.FileDao
import com.drdisagree.teledrive.data.local.dao.TransferDao
import com.drdisagree.teledrive.data.local.entity.TransferEntity
import com.drdisagree.teledrive.domain.model.TransferState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

data class CurrentUpload(
    val name: String,
    val localPath: String?,
    val targetPath: String,
    val sizeBytes: Long,
    val transferredBytes: Long,
    val createdAt: Long = 0,
    val running: Boolean = true,
    /** The upload that starts after this one, if any. */
    val next: CurrentUpload? = null
) {
    val progress: Float
        get() = if (sizeBytes > 0) (transferredBytes.toFloat() / sizeBytes).coerceIn(0f, 1f) else 0f
}

/** The upload running right now and the one after it, with where each comes from and goes in the drive. */
class CurrentUploadObserver(
    private val transferDao: TransferDao,
    private val fileDao: FileDao,
    private val folderPaths: FolderPathResolver
) {
    fun observe(): Flow<CurrentUpload?> = flow {
        // Paths are looked up once per transfer, not on every progress tick.
        var paths = emptyMap<String, Pair<String?, String>>()
        transferDao.observeCurrentAndNextUpload().map { rows ->
            val current = rows.firstOrNull()?.takeIf { it.state == TransferState.RUNNING } ?: return@map null
            paths = rows.associate { it.id to (paths[it.id] ?: pathsOf(it)) }
            current.toUpload(paths).copy(next = rows.getOrNull(1)?.toUpload(paths))
        }.distinctUntilChanged().collect { emit(it) }
    }

    /** Every running or queued upload, oldest first. */
    fun observeQueue(): Flow<List<CurrentUpload>> = flow {
        var paths = emptyMap<String, Pair<String?, String>>()
        transferDao.observeQueuedUploads().map { rows ->
            paths = rows.associate { it.id to (paths[it.id] ?: pathsOf(it)) }
            rows.map { it.toUpload(paths) }
        }.distinctUntilChanged().collect { emit(it) }
    }

    private fun TransferEntity.toUpload(paths: Map<String, Pair<String?, String>>) = CurrentUpload(
        name = displayName,
        localPath = paths.getValue(id).first,
        targetPath = paths.getValue(id).second,
        sizeBytes = sizeBytes,
        transferredBytes = transferredBytes,
        createdAt = createdAt,
        running = state == TransferState.RUNNING
    )

    private suspend fun pathsOf(transfer: TransferEntity): Pair<String?, String> {
        val file = transfer.fileId?.let { fileDao.byId(it) }
        return (transfer.localPath ?: file?.localPath) to "/" + folderPaths.pathOf(file?.folderId)
    }
}
