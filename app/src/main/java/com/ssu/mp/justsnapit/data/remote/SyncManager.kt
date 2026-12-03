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

// 로그인 사용자 기준으로 Room DB와 Azure 서버 간 스냅샷·이미지 동기화 처리
internal class SyncManager(
    context: Context,
    private val authStore: AuthStore = AuthStore(context)
) {
    private val app = context.applicationContext
    private val db = StickerDatabase.get(app)
    private val api = ApiClient(tokenProvider = { authStore.token() })
    private companion object { val lock = Mutex() }
    val enabled: Boolean get() = api.enabled

    // 현재 로그인 사용자 전용 기준 스냅샷 파일 반환
    private fun baselineFile(): AtomicFile {
        val uid = authStore.userId().ifEmpty { "guest" }
        return AtomicFile(File(app.noBackupFilesDir, "justsnapit-sync-v2-$uid.json"))
    }

    // 아이디와 비밀번호로 회원가입 후 세션을 로컬 저장
    suspend fun signup(username: String, password: String, nickname: String): AuthSession = withContext(Dispatchers.IO) {
        val session = api.signup(username, password, nickname)
        authStore.save(session)
        session
    }

    // 아이디와 비밀번호로 로그인 후 세션을 로컬 저장
    suspend fun login(username: String, password: String): AuthSession = withContext(Dispatchers.IO) {
        val session = api.login(username, password)
        authStore.save(session)
        session
    }

    // 서버 세션을 만료하고 로컬 인증 정보를 제거
    suspend fun logout() = withContext(Dispatchers.IO) {
        runCatching { api.logout() }
        authStore.clear()
    }

    private suspend fun readRows() = Workspace(
        db.stickers().syncReadStickers(), db.boards().syncReadBoards(),
        db.boards().syncReadPlacements(), db.printRequests().syncReadPrintRequests()
    ).canonical()

    private suspend fun localSnapshot(): Workspace = db.withTransaction { readRows() }

    private fun loadBaseline(): RemoteSnapshot? = try {
        SnapshotCodec.decode(JSONObject(baselineFile().readFully().toString(Charsets.UTF_8)))
    } catch (_: FileNotFoundException) { null }

    private fun saveBaseline(workspace: Workspace, revision: Long) {
        val file = baselineFile()
        val stream = file.startWrite()
        try {
            stream.write(SnapshotCodec.encode(workspace, revision).toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(stream)
        } catch (error: Exception) {
            file.failWrite(stream)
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

    // 시작 시 또는 수동 새로고침 시 서버·로컬 병합 및 이미지 동기화 수행
    suspend fun refresh(): Boolean = sync(pull = true)

    // 새 로그인 또는 계정 전환 시 로컬 병합 없이 서버 스냅샷 기준으로 복원
    suspend fun pullServerOnly(): Boolean = withContext(Dispatchers.IO) {
        if (!enabled) return@withContext false
        lock.withLock {
            val remote = api.getSnapshot()
            val serverWorkspace = remote.workspace.canonical()
            for (ref in images(serverWorkspace)) {
                currentCoroutineContext().ensureActive()
                val file = localFile(ref)
                if (!file.isFile) api.download(ref, file)
            }
            db.withTransaction {
                replaceRows(serverWorkspace)
            }
            saveBaseline(serverWorkspace, remote.revision)
            true
        }
    }

    // 앱 사용 중 로컬 변경 사항만 서버에 자동 업로드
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
