package com.ssu.mp.justsnapit.data.remote

import android.content.Context
import android.util.AtomicFile
import androidx.room.withTransaction
import com.ssu.mp.justsnapit.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

// Room remains the UI's source of truth. All HTTP and filesystem work runs off the UI thread.
internal class SyncManager(context: Context) {
    private val app = context.applicationContext
    private val db = StickerDatabase.get(app)
    private val api = ApiClient()
    private val baselineFile = AtomicFile(File(app.noBackupFilesDir, "justsnapit-sync-v1.json"))
    // Also serialize an old/new Activity during configuration changes.
    private companion object { val lock = Mutex() }
    val enabled: Boolean get() = api.enabled

    private suspend fun readRows() = Workspace(
        db.stickers().syncReadStickers(), db.boards().syncReadBoards(),
        db.boards().syncReadPlacements(), db.printRequests().syncReadPrintRequests()
    ).canonical()

    private suspend fun localSnapshot(): Workspace = db.withTransaction { readRows() }

    private fun loadBaseline(): RemoteSnapshot? = try {
        SnapshotCodec.decode(JSONObject(baselineFile.readFully().toString(Charsets.UTF_8)))
    } catch (_: FileNotFoundException) { null }

    private fun saveBaseline(workspace: Workspace, revision: Long) {
        val stream = baselineFile.startWrite()
        try {
            stream.write(SnapshotCodec.encode(workspace, revision).toString().toByteArray(Charsets.UTF_8))
            baselineFile.finishWrite(stream)
        } catch (error: Exception) {
            baselineFile.failWrite(stream)
            throw error
        }
    }

    private fun images(workspace: Workspace): Set<ImageRef> = buildSet {
        workspace.stickers.filterNot { it.deleted }.forEach { add(ImageRef("stickers", it.imageName)) }
        workspace.boards.filter { !it.deleted && it.backgroundType == BG_TYPE_IMAGE }.forEach {
            add(ImageRef("board_backgrounds", it.backgroundValue))
        }
    }

    private fun localFile(ref: ImageRef) = File(File(app.filesDir, ref.kind), ref.filename)

    private suspend fun replaceRows(workspace: Workspace) {
        db.boards().syncClearPlacements()
        db.stickers().syncClearStickers()
        db.boards().syncClearBoards()
        db.printRequests().syncClearPrintRequests()
        db.stickers().syncWriteStickers(workspace.stickers)
        db.boards().syncWriteBoards(workspace.boards)
        db.boards().syncWritePlacements(workspace.placements)
        db.printRequests().syncWritePrintRequests(workspace.printRequests)
    }

    private suspend fun markClean() {
        db.stickers().syncMarkStickersClean()
        db.boards().syncMarkBoardsClean()
        db.boards().syncMarkPlacementsClean()
        db.printRequests().syncMarkPrintRequestsClean()
    }

    // Startup / manual refresh: merge both sides, fetch missing images, then replace Room atomically.
    suspend fun refresh(): Boolean = sync(pull = true)

    // Foreground auto-upload: only send local differences; never change the visible local workspace.
    suspend fun pushChanges(): Boolean = sync(pull = false)

    private suspend fun sync(pull: Boolean): Boolean = withContext(Dispatchers.IO) {
        if (!enabled) return@withContext false
        lock.withLock {
            val local = localSnapshot()
            val saved = loadBaseline()
            val baseline = saved?.workspace
            if (!pull && local == baseline) return@withLock false
            repeat(3) { attempt ->
                currentCoroutineContext().ensureActive()
                val remote = api.getSnapshot()
                if (saved != null && remote.revision < saved.revision) {
                    throw IOException("Server revision moved backwards; local data preserved")
                }
                val merged = WorkspaceMerge.merge(baseline, local, remote.workspace)
                val remoteImages = images(remote.workspace)
                val mergedImages = images(merged)

                // File names are immutable in the original app. Upload files before publishing their metadata.
                for (ref in mergedImages - remoteImages) {
                    currentCoroutineContext().ensureActive()
                    val file = localFile(ref)
                    if (!file.isFile) throw IOException("Missing local image")
                    api.upload(ref, file)
                }
                if (pull) {
                    for (ref in mergedImages) {
                        currentCoroutineContext().ensureActive()
                        val file = localFile(ref)
                        if (!file.isFile) api.download(ref, file)
                    }
                }
                currentCoroutineContext().ensureActive()
                val revision = try {
                    if (merged != remote.workspace) api.putSnapshot(merged, remote.revision) else remote.revision
                } catch (error: ApiException) {
                    if (error.code == 409 && attempt < 2) return@repeat
                    throw error
                }
                // Do not clobber new local changes that happened while the network request ran.
                val unchanged = db.withTransaction {
                    if (readRows() != local) false else {
                        if (pull && merged != local) replaceRows(merged) else markClean()
                        true
                    }
                }
                saveBaseline(if (pull && unchanged) merged else local, revision)
                if (pull && !unchanged) throw IOException("Local data changed during refresh; retry")
                return@withLock true
            }
            throw IOException("Repeated revision conflicts")
        }
    }
}
