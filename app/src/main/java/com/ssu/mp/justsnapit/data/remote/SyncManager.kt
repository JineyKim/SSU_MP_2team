package com.ssu.mp.justsnapit.data.remote

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import java.security.SecureRandom
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

data class SharedBoardLoaded(
    val ownerUserId: String,
    val ownerNickname: String,
    val board: Board,
    val backgroundBitmap: Bitmap?,
    val members: List<SharedBoardMember>,
    val stickers: List<Sticker>,
    val addedByMap: Map<String, String> = emptyMap()
)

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

    // 서버 세션을 만료하고 로컬 인증 정보, Room 데이터 및 캐시 이미지를 모두 초기화
    suspend fun logout() = withContext(Dispatchers.IO) {
        lock.withLock {
            runCatching { api.logout() }
            baselineFile().delete()
            authStore.clear()
            db.withTransaction {
                db.boards().syncClearPlacements()
                db.stickers().syncClearStickers()
                db.boards().syncClearBoards()
                db.printRequests().syncClearPrintRequests()
            }
            File(app.filesDir, "stickers").listFiles()?.forEach { it.delete() }
            File(app.filesDir, "board_backgrounds").listFiles()?.forEach { it.delete() }
            app.getSharedPreferences("collection", Context.MODE_PRIVATE)
                .edit()
                .putString("last_board_id", HOME_BOARD_ID)
                .apply()
        }
    }

    // 로그인 사용자의 닉네임을 서버와 로컬 세션에 반영
    suspend fun updateNickname(nickname: String): AuthSession = withContext(Dispatchers.IO) {
        val current = authStore.load() ?: error("로그인이 필요해요.")
        val updated = api.updateNickname(nickname)
        val next = current.copy(nickname = updated)
        authStore.save(next)
        next
    }

    // 닉네임으로 사용자 검색
    suspend fun searchUsersByNickname(query: String): List<SearchUser> = withContext(Dispatchers.IO) {
        api.searchUsersByNickname(query)
    }

    // 친구 목록과 요청 상태 조회
    suspend fun listFriends(): FriendsState = withContext(Dispatchers.IO) {
        api.listFriends()
    }

    // 닉네임으로 친구 요청 전송
    suspend fun sendFriendRequest(nickname: String): String = withContext(Dispatchers.IO) {
        api.sendFriendRequest(nickname)
    }

    // 받은 친구 요청 응답
    suspend fun respondFriendRequest(requestId: String, accept: Boolean) = withContext(Dispatchers.IO) {
        api.respondFriendRequest(requestId, accept)
    }

    // 친구 삭제
    suspend fun removeFriend(friendUserId: String) = withContext(Dispatchers.IO) {
        api.removeFriend(friendUserId)
    }

    // 보드 초대 목록 조회
    suspend fun listBoardInvites(): BoardInvitesState = withContext(Dispatchers.IO) {
        api.listBoardInvites()
    }

    // 친구에게 보드 초대 전송
    suspend fun sendBoardInvite(toUserId: String, boardId: String, boardName: String) = withContext(Dispatchers.IO) {
        api.sendBoardInvite(toUserId, boardId, boardName)
    }

    // 받은 보드 초대 응답
    suspend fun respondBoardInvite(inviteId: String, accept: Boolean) = withContext(Dispatchers.IO) {
        api.respondBoardInvite(inviteId, accept)
    }

    // 보드 초대 취소 또는 참여 사용자 제거
    suspend fun removeBoardInvite(inviteId: String) = withContext(Dispatchers.IO) {
        api.removeBoardInvite(inviteId)
    }

    // 내가 참여 중인 공동 보드 목록 조회
    suspend fun listSharedBoards(): List<SharedBoardSummary> = withContext(Dispatchers.IO) {
        api.listSharedBoards()
    }

    // 공동 보드 캐시 파일 경로 반환
    private fun sharedCacheFile(ownerUserId: String, kind: String, filename: String): File =
        File(File(File(File(app.filesDir, "shared_cache"), ownerUserId), kind), filename)

    // 공동 보드의 정보, 참여자, 배경 및 스티커 이미지를 로드
    suspend fun loadSharedBoard(ownerUserId: String, boardId: String): SharedBoardLoaded = withContext(Dispatchers.IO) {
        val payload = api.readSharedBoard(ownerUserId, boardId)
        val board = Board(
            id = payload.boardId,
            name = payload.boardName,
            created = payload.boardCreatedAt,
            isDefault = payload.isDefault,
            backgroundType = payload.backgroundType,
            backgroundValue = payload.backgroundValue
        )
        val bgBitmap = if (board.backgroundType == BG_TYPE_IMAGE && board.backgroundValue.isNotBlank()) {
            val bgFile = sharedCacheFile(ownerUserId, "board_backgrounds", board.backgroundValue)
            if (!bgFile.isFile) {
                runCatching {
                    api.downloadSharedImage(ownerUserId, boardId, ImageRef("board_backgrounds", board.backgroundValue), bgFile)
                }
            }
            if (bgFile.isFile) {
                BitmapFactory.decodeFile(
                    bgFile.path,
                    BitmapFactory.Options().apply {
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                        inScaled = false
                    }
                )
            } else null
        } else null

        val stickers = buildList {
            for (dto in payload.stickers) {
                val imgFile = sharedCacheFile(ownerUserId, "stickers", dto.imageName)
                if (!imgFile.isFile) {
                    runCatching {
                        api.downloadSharedImage(ownerUserId, boardId, ImageRef("stickers", dto.imageName), imgFile)
                    }
                }
                if (!imgFile.isFile) continue
                val bmp = BitmapFactory.decodeFile(imgFile.path) ?: continue
                add(
                    Sticker(
                        id = dto.id,
                        bitmap = bmp,
                        created = dto.createdAt,
                        title = dto.title,
                        memo = dto.memo,
                        placement = StickerPlacement(
                            fixed = dto.fixed,
                            x = dto.posX,
                            y = dto.posY,
                            scale = dto.scale,
                            rotation = dto.rotation,
                            zIndex = dto.zIndex
                        )
                    )
                )
            }
        }
        SharedBoardLoaded(
            ownerUserId = payload.ownerUserId,
            ownerNickname = payload.ownerNickname,
            board = board,
            backgroundBitmap = bgBitmap,
            members = payload.members,
            stickers = stickers,
            addedByMap = payload.stickers
                .filter { it.addedByNickname.isNotBlank() }
                .associate { it.id to it.addedByNickname }
        )
    }

    // 지정한 보드의 스티커별 추가 작성자 닉네임 매핑 조회
    suspend fun loadSharedAddedByMap(ownerUserId: String, boardId: String): Map<String, String> =
        withContext(Dispatchers.IO) {
            api.readSharedBoard(ownerUserId, boardId).stickers
                .filter { it.addedByNickname.isNotBlank() }
                .associate { it.id to it.addedByNickname }
        }

    // 서버 revision이 로컬 기준보다 증가한 경우에만 최신 스냅샷을 당겨와 반영
    suspend fun pullIfRemoteChanged(): Boolean = withContext(Dispatchers.IO) {
        if (!enabled) return@withContext false
        val savedRev = loadBaseline()?.revision ?: -1L
        val remoteRev = api.getSnapshot().revision
        if (remoteRev <= savedRev) return@withContext false
        sync(pull = true)
    }

    // 공동 보드에 새 스티커 이미지를 업로드하고 메타데이터를 추가
    suspend fun addStickerToSharedBoard(
        ownerUserId: String,
        boardId: String,
        bitmap: Bitmap,
        currentCount: Int
    ): Sticker = withContext(Dispatchers.IO) {
        val created = System.currentTimeMillis()
        val ts = DateTimeFormatter.ofPattern("yyyyMMddHHmmss", Locale.ROOT)
            .withZone(ZoneOffset.UTC)
            .format(Instant.ofEpochMilli(created))
        val suffix = String.format(Locale.ROOT, "%08x", SecureRandom().nextInt())
        val id = "SnappedAt$ts-UTC-$suffix"
        val filename = "$id.png"
        val cacheFile = sharedCacheFile(ownerUserId, "stickers", filename)
        cacheFile.parentFile?.mkdirs()
        try {
            cacheFile.outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) { "이미지를 저장하지 못했어요." }
            }
            api.uploadSharedStickerImage(ownerUserId, boardId, filename, cacheFile)
            val title = "Snap ${currentCount + 1}"
            api.addSharedSticker(ownerUserId, boardId, id, filename, created, title)
            Sticker(id = id, bitmap = bitmap, created = created, title = title)
        } catch (error: Exception) {
            cacheFile.delete()
            throw error
        }
    }

    // 공동 보드 스티커의 핀 고정 및 배치 정보를 서버에 저장
    suspend fun updateSharedPlacement(
        ownerUserId: String,
        boardId: String,
        stickerId: String,
        placement: StickerPlacement
    ) = withContext(Dispatchers.IO) {
        api.updateSharedPlacement(
            ownerUserId = ownerUserId,
            boardId = boardId,
            stickerId = stickerId,
            fixed = placement.fixed,
            posX = placement.x.coerceIn(0f, 1f),
            posY = placement.y.coerceIn(0f, 1f),
            scale = placement.scale.coerceIn(0.45f, 2.6f),
            rotation = placement.rotation,
            zIndex = placement.zIndex
        )
    }

    // 공동 보드 스티커의 메모를 서버에 저장
    suspend fun updateSharedMemo(ownerUserId: String, boardId: String, stickerId: String, memo: String) =
        withContext(Dispatchers.IO) {
            api.updateSharedMemo(ownerUserId, boardId, stickerId, memo)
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
