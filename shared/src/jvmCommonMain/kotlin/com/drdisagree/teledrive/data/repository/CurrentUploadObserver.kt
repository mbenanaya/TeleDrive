package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.data.local.dao.FileDao
import com.drdisagree.teledrive.data.local.dao.TransferDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

data class CurrentUpload(
    val name: String,
    val localPath: String?,
    val targetPath: String,
    val sizeBytes: Long,
    val transferredBytes: Long
) {
    val progress: Float
        get() = if (sizeBytes > 0) (transferredBytes.toFloat() / sizeBytes).coerceIn(0f, 1f) else 0f
}

/** The upload running right now, with where it comes from and where it goes in the drive. */
class CurrentUploadObserver(
    private val transferDao: TransferDao,
    private val fileDao: FileDao,
    private val folderPaths: FolderPathResolver
) {
    fun observe(): Flow<CurrentUpload?> = flow {
        // Paths are looked up once per transfer, not on every progress tick.
        var pathsFor: String? = null
        var paths: Pair<String?, String> = null to "/"
        transferDao.observeRunningUpload().map { transfer ->
            transfer ?: return@map null
            if (transfer.id != pathsFor) {
                paths = pathsOf(transfer.fileId, transfer.localPath)
                pathsFor = transfer.id
            }
            CurrentUpload(
                name = transfer.displayName,
                localPath = paths.first,
                targetPath = paths.second,
                sizeBytes = transfer.sizeBytes,
                transferredBytes = transfer.transferredBytes
            )
        }.distinctUntilChanged().collect { emit(it) }
    }

    private suspend fun pathsOf(fileId: String?, transferPath: String?): Pair<String?, String> {
        val file = fileId?.let { fileDao.byId(it) }
        return (transferPath ?: file?.localPath) to "/" + folderPaths.pathOf(file?.folderId)
    }
}
