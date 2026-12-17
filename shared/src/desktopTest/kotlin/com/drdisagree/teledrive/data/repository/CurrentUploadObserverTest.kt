package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.data.local.entity.FileEntity
import com.drdisagree.teledrive.data.local.entity.FolderEntity
import com.drdisagree.teledrive.data.local.entity.TransferEntity
import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.TransferState
import com.drdisagree.teledrive.domain.model.TransferType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CurrentUploadObserverTest {

    private val harness = SyncHarness()
    private val transfers = harness.database.transferDao()
    private val observer = CurrentUploadObserver(transfers, harness.database.fileDao(), harness.folderPaths)

    @After
    fun tearDown() = harness.close()

    @Test
    fun `shows the running upload with its local and drive paths`() = runBlocking {
        harness.database.folderDao().upsert(FolderEntity("a", TEST_CHAT, null, "Photos", createdAt = 1, modifiedAt = 1))
        harness.database.folderDao().upsert(FolderEntity("b", TEST_CHAT, "a", "2024", createdAt = 1, modifiedAt = 1))
        harness.database.fileDao().upsert(file("f", "b", "/Users/me/Pictures/pic.jpg"))
        transfers.upsert(transfer("q", TransferType.UPLOAD, TransferState.QUEUED))
        transfers.upsert(transfer("d", TransferType.DOWNLOAD, TransferState.RUNNING))
        transfers.upsert(transfer("f", TransferType.BACKUP, TransferState.RUNNING).copy(transferredBytes = 25))

        val upload = observer.observe().first()!!
        assertEquals("f", upload.name)
        assertEquals("/Users/me/Pictures/pic.jpg", upload.localPath)
        assertEquals("/Photos/2024", upload.targetPath)
        assertEquals(0.25f, upload.progress)
        assertEquals("q", upload.next?.name)
        assertNull(upload.next?.next)
    }

    @Test
    fun `no next upload when only one is left`() = runBlocking {
        transfers.upsert(transfer("f", TransferType.UPLOAD, TransferState.RUNNING))
        assertNull(observer.observe().first()!!.next)
    }

    @Test
    fun `queue lists running and queued uploads oldest first`() = runBlocking {
        transfers.upsert(transfer("new", TransferType.UPLOAD, TransferState.QUEUED).copy(createdAt = 3, priority = 9))
        transfers.upsert(transfer("old", TransferType.BACKUP, TransferState.RUNNING).copy(createdAt = 1))
        transfers.upsert(transfer("mid", TransferType.UPLOAD, TransferState.QUEUED).copy(createdAt = 2))
        transfers.upsert(transfer("dl", TransferType.DOWNLOAD, TransferState.QUEUED))
        transfers.upsert(transfer("done", TransferType.UPLOAD, TransferState.COMPLETED))

        assertEquals(listOf("old", "mid", "new"), observer.observeQueue().first().map { it.name })
    }

    @Test
    fun `nothing is shown when no upload runs`() = runBlocking {
        transfers.upsert(transfer("q", TransferType.UPLOAD, TransferState.QUEUED))
        assertNull(observer.observe().first())
    }

    private fun transfer(id: String, type: TransferType, state: TransferState) = TransferEntity(
        id = id,
        type = type,
        fileId = id,
        displayName = id,
        localPath = null,
        chatId = TEST_CHAT,
        messageId = null,
        remoteFileId = null,
        sizeBytes = 100,
        state = state,
        createdAt = 1,
        updatedAt = 1
    )

    private fun file(id: String, folderId: String, localPath: String) = FileEntity(
        id = id,
        folderId = folderId,
        name = "$id.jpg",
        sizeBytes = 100,
        mimeType = "image/jpeg",
        category = FileCategory.IMAGE,
        localPath = localPath,
        contentHash = null,
        chatId = TEST_CHAT,
        messageId = null,
        remoteFileId = null,
        remoteUniqueId = null,
        backupState = BackupState.NONE,
        createdAt = 1,
        modifiedAt = 1,
        addedAt = 1
    )
}
