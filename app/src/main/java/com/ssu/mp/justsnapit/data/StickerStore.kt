package com.ssu.mp.justsnapit.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.room.withTransaction
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.security.SecureRandom
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import androidx.core.graphics.scale
import androidx.core.graphics.createBitmap

data class StickerPlacement(
    val fixed: Boolean = false,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val scale: Float = 1f,
    val rotation: Float = 0f,
    val zIndex: Int = 0
)

data class Sticker(
    val id: String,
    val bitmap: Bitmap,
    val created: Long,
    val title: String,
    val memo: String = "",
    val placement: StickerPlacement = StickerPlacement()
)

data class Board(
    val id: String,
    val name: String,
    val created: Long,
    val isDefault: Boolean = false,
    val backgroundType: String = BG_TYPE_PRESET,
    val backgroundValue: String = BG_PRESET_DEFAULT
)

data class BoardSnapshot(val boards: List<Board>, val activeBoardId: String, val stickers: List<Sticker>)

data class BoardDeleteInfo(val exclusiveCount: Int, val sharedCount: Int)

sealed interface BoardDeleteAction {
    data object KeepInHome : BoardDeleteAction
    data object DeleteExclusiveStickers : BoardDeleteAction
}

const val PRINT_TARGET_BOARD = "board"
const val PRINT_TARGET_STICKERS = "stickers"

data class PrintRequestDraft(
    val targetType: String,
    val boardId: String,
    val boardName: String,
    val stickerIds: List<String>,
    val finish: String,
    val sizeOption: String,
    val quantity: Int,
    val recipientName: String,
    val phone: String,
    val address: String,
    val note: String
)

data class PrintRequest(
    val id: String,
    val targetType: String,
    val boardId: String,
    val boardName: String,
    val stickerIds: List<String>,
    val stickerCount: Int,
    val finish: String,
    val sizeOption: String,
    val quantity: Int,
    val recipientName: String,
    val phone: String,
    val address: String,
    val note: String,
    val status: String,
    val createdAt: Long
)

class StickerStore(private val context: Context, private val database: StickerDatabase = StickerDatabase.get(context)) {
    private val directory = File(context.filesDir, "stickers").apply { mkdirs() }
    private val backgroundDir = File(context.filesDir, "board_backgrounds").apply { mkdirs() }
    private val prefs = context.getSharedPreferences("collection", Context.MODE_PRIVATE)
    private val dao = database.stickers()
    private val boardDao = database.boards()
    private val printDao = database.printRequests()
    private val filenamePattern = Regex("SnappedAt[0-9]{14}-UTC-[0-9a-f]{8}")
    private val timestampFormat = DateTimeFormatter.ofPattern("yyyyMMddHHmmss", Locale.ROOT).withZone(ZoneOffset.UTC)
    private val random = SecureRandom()
    private val lastBoardKey = "last_board_id"

    // Cloud sync must run after the existing local storage migration.
    internal suspend fun prepareForSync() = withContext(Dispatchers.IO) { prepareStorage() }

    // 기본 보드와 최근 방문 보드, 해당 보드의 스티커 목록을 복원
    suspend fun loadWorkspace(): BoardSnapshot = withContext(Dispatchers.IO) {
        prepareStorage()
        val boards = loadBoardsInternal()
        val savedId = prefs.getString(lastBoardKey, HOME_BOARD_ID) ?: HOME_BOARD_ID
        val activeId = if (boards.any { it.id == savedId }) savedId else HOME_BOARD_ID
        saveLastBoardId(activeId)
        BoardSnapshot(boards, activeId, loadBoardStickersInternal(activeId))
    }

    // 지정한 보드의 스티커 목록을 복원하고 최근 방문 보드로 기록
    suspend fun openBoard(boardId: String): List<Sticker> = withContext(Dispatchers.IO) {
        prepareStorage()
        saveLastBoardId(boardId)
        loadBoardStickersInternal(boardId)
    }

    // 새 태그 보드를 생성하고 중복 이름을 방지한 뒤 전체 보드 목록과 생성 보드를 반환
    suspend fun createBoard(name: String, switchToBoard: Boolean = true): Pair<List<Board>, Board> = withContext(Dispatchers.IO) {
        prepareStorage()
        val trimmed = normalizeTagName(name)
        require(trimmed.isNotEmpty()) { "태그 이름을 입력해주세요." }
        require(!trimmed.equals(HOME_BOARD_NAME, ignoreCase = true)) { "Home 이름은 기본 보드 전용이에요." }
        require(boardDao.findBoardByName(trimmed) == null) { "이미 같은 이름의 태그 보드가 있어요." }
        val now = System.currentTimeMillis()
        val timestamp = timestampFormat.format(Instant.ofEpochMilli(now))
        var id: String
        while (true) {
            currentCoroutineContext().ensureActive()
            val suffix = String.format(Locale.ROOT, "%08x", random.nextInt())
            id = "Board$timestamp-UTC-$suffix"
            if (boardDao.countBoard(id) == 0) break
        }
        val entity = BoardEntity(id = id, name = trimmed, createdAt = now, updatedAt = now, isDefault = false)
        boardDao.insertBoard(entity)
        if (switchToBoard) saveLastBoardId(id)
        loadBoardsInternal() to entity.toBoard()
    }

    // 기본 보드를 제외한 태그 보드의 이름을 변경하고 갱신된 보드 목록을 반환
    suspend fun renameBoard(boardId: String, name: String): List<Board> = withContext(Dispatchers.IO) {
        prepareStorage()
        require(boardId != HOME_BOARD_ID) { "기본 Home 보드의 이름은 수정할 수 없어요." }
        val trimmed = normalizeTagName(name)
        require(trimmed.isNotEmpty()) { "태그 이름을 입력해주세요." }
        require(!trimmed.equals(HOME_BOARD_NAME, ignoreCase = true)) { "Home 이름은 기본 보드 전용이에요." }
        val existing = boardDao.findBoardByName(trimmed)
        require(existing == null || existing.id == boardId) { "이미 같은 이름의 태그 보드가 있어요." }
        check(boardDao.renameBoard(boardId, trimmed, System.currentTimeMillis()) == 1) { "보드를 찾을 수 없어요." }
        loadBoardsInternal()
    }

    // 보드 배경을 프리셋으로 변경하고 기존 사진 배경 파일을 정리
    suspend fun updateBoardPresetBackground(boardId: String, presetKey: String): List<Board> = withContext(Dispatchers.IO) {
        prepareStorage()
        val current = boardDao.findBoardById(boardId)
        check(current != null) { "보드를 찾을 수 없어요." }
        check(boardDao.updateBackground(boardId, BG_TYPE_PRESET, presetKey, System.currentTimeMillis()) == 1) {
            "배경을 변경하지 못했어요."
        }
        if (current.backgroundType == BG_TYPE_IMAGE && current.backgroundValue.isNotBlank()) {
            File(backgroundDir, current.backgroundValue).delete()
        }
        loadBoardsInternal()
    }

    // 갤러리 사진을 앱 내부 저장소에 복사하고 보드 배경으로 적용
    suspend fun updateBoardImageBackground(boardId: String, uri: Uri): List<Board> = withContext(Dispatchers.IO) {
        prepareStorage()
        val current = boardDao.findBoardById(boardId)
        check(current != null) { "보드를 찾을 수 없어요." }
        val bitmap = decode(uri, maxDimension = 4096)
        val fileName = "bg_${boardId}_${System.currentTimeMillis()}.jpg"
        val targetFile = File(backgroundDir, fileName)
        try {
            targetFile.outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 98, it)) { "배경 이미지를 저장하지 못했어요." }
            }
            check(boardDao.updateBackground(boardId, BG_TYPE_IMAGE, fileName, System.currentTimeMillis()) == 1) {
                "배경을 변경하지 못했어요."
            }
            if (current.backgroundType == BG_TYPE_IMAGE && current.backgroundValue.isNotBlank() && current.backgroundValue != fileName) {
                File(backgroundDir, current.backgroundValue).delete()
            }
            loadBoardsInternal()
        } catch (error: Exception) {
            targetFile.delete()
            throw error
        } finally {
            bitmap.recycle()
        }
    }

    // 사진 배경이 설정된 보드의 비트맵을 원본 해상도와 32비트 색상으로 로드
    suspend fun loadBoardBackgroundBitmap(board: Board?): Bitmap? = withContext(Dispatchers.IO) {
        if (board == null || board.backgroundType != BG_TYPE_IMAGE || board.backgroundValue.isBlank()) return@withContext null
        val file = File(backgroundDir, board.backgroundValue)
        if (!file.isFile) return@withContext null
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inScaled = false
        }
        BitmapFactory.decodeFile(file.path, options)
    }

    // 삭제 대상 태그 보드의 단독 태그 스티커 수와 다중 태그 스티커 수를 조회
    suspend fun inspectBoardDelete(boardId: String): BoardDeleteInfo = withContext(Dispatchers.IO) {
        prepareStorage()
        BoardDeleteInfo(
            exclusiveCount = boardDao.countExclusiveStickersInBoard(boardId),
            sharedCount = boardDao.countSharedStickersInBoard(boardId)
        )
    }

    // 태그 보드를 삭제하고 다중 태그 스티커는 태그만 제거, 단독 태그 스티커는 Home 유지 또는 삭제 처리
    suspend fun deleteBoard(
        boardId: String,
        currentBoardId: String,
        action: BoardDeleteAction = BoardDeleteAction.KeepInHome
    ): BoardSnapshot = withContext(Dispatchers.IO) {
        prepareStorage()
        require(boardId != HOME_BOARD_ID) { "기본 Home 보드는 삭제할 수 없어요." }
        val current = boardDao.findBoardById(boardId)
        val now = System.currentTimeMillis()
        val deletedStickerIds = mutableListOf<String>()
        database.withTransaction {
            val stickerIds = boardDao.loadStickerIdsInBoard(boardId)
            boardDao.deleteBoardStickers(boardId)
            check(boardDao.markBoardDeleted(boardId, now) == 1) { "보드를 삭제할 수 없어요." }
            for (stickerId in stickerIds) {
                // 다른 태그 보드가 하나도 남지 않은 단독 태그 스티커만 선택 규칙 적용
                if (boardDao.countTagBoardsForSticker(stickerId) == 0) {
                    when (action) {
                        BoardDeleteAction.KeepInHome -> {
                            boardDao.insertBoardSticker(BoardStickerEntity(HOME_BOARD_ID, stickerId, now))
                        }
                        BoardDeleteAction.DeleteExclusiveStickers -> {
                            dao.markDeleted(stickerId, now)
                            deletedStickerIds.add(stickerId)
                        }
                    }
                }
            }
        }
        for (stickerId in deletedStickerIds) {
            File(directory, "$stickerId.png").delete()
        }
        if (current?.backgroundType == BG_TYPE_IMAGE && current.backgroundValue.isNotBlank()) {
            File(backgroundDir, current.backgroundValue).delete()
        }
        val boards = loadBoardsInternal()
        val nextBoardId = if (currentBoardId == boardId || boards.none { it.id == currentBoardId }) HOME_BOARD_ID else currentBoardId
        saveLastBoardId(nextBoardId)
        BoardSnapshot(boards, nextBoardId, loadBoardStickersInternal(nextBoardId))
    }

    // 지정한 스티커에 연결된 태그 보드 식별자 집합을 조회
    suspend fun loadStickerTagIds(stickerId: String): Set<String> = withContext(Dispatchers.IO) {
        prepareStorage()
        boardDao.loadBoardIdsForSticker(stickerId).filter { it != HOME_BOARD_ID }.toSet()
    }

    // 스티커의 태그 목록을 갱신하고 태그가 없으면 Home 보드로, 있으면 해당 태그 보드들에 배치
    suspend fun updateStickerTags(
        stickerId: String,
        tagBoardIds: Set<String>,
        currentBoardId: String
    ): List<Sticker> = withContext(Dispatchers.IO) {
        prepareStorage()
        val activeTagIds = loadBoardsInternal()
            .filter { !it.isDefault && it.id in tagBoardIds }
            .map { it.id }
            .toSet()
        val now = System.currentTimeMillis()
        database.withTransaction {
            val existingIds = boardDao.loadBoardIdsForSticker(stickerId).toSet()
            if (activeTagIds.isEmpty()) {
                for (existingId in existingIds) {
                    if (existingId != HOME_BOARD_ID) boardDao.deleteBoardSticker(existingId, stickerId)
                }
                boardDao.insertBoardSticker(BoardStickerEntity(HOME_BOARD_ID, stickerId, now))
            } else {
                if (HOME_BOARD_ID in existingIds) {
                    boardDao.deleteBoardSticker(HOME_BOARD_ID, stickerId)
                }
                for (existingId in existingIds) {
                    if (existingId != HOME_BOARD_ID && existingId !in activeTagIds) {
                        boardDao.deleteBoardSticker(existingId, stickerId)
                    }
                }
                for (targetId in activeTagIds) {
                    if (targetId !in existingIds) {
                        boardDao.insertBoardSticker(BoardStickerEntity(targetId, stickerId, now))
                    }
                }
            }
        }
        loadBoardStickersInternal(currentBoardId)
    }

    // 지정한 보드에서 스티커의 고정 상태와 배치 정보를 저장
    suspend fun savePlacement(boardId: String, stickerId: String, placement: StickerPlacement) = withContext(Dispatchers.IO) {
        prepareStorage()
        boardDao.updatePlacement(
            boardId = boardId,
            stickerId = stickerId,
            fixed = placement.fixed,
            posX = placement.x.coerceIn(0f, 1f),
            posY = placement.y.coerceIn(0f, 1f),
            scale = placement.scale.coerceIn(0.45f, 2.6f),
            rotation = placement.rotation,
            zIndex = placement.zIndex,
            now = System.currentTimeMillis()
        )
        Unit
    }

    // 저장된 목록과 이미지 파일을 읽어 전체 스티커 목록을 복원
    suspend fun load(): List<Sticker> = withContext(Dispatchers.IO) {
        prepareStorage()
        decodeStickers(dao.load().map { BoardStickerRow(it, false, 0.5f, 0.5f, 1f, 0f, 0) })
    }

    // 기본 보드 생성과 설정 파일 데이터 이전을 하나의 트랜잭션으로 준비
    private suspend fun prepareStorage() {
        database.withTransaction {
            val now = System.currentTimeMillis()
            boardDao.ensureBoard(
                BoardEntity(
                    id = HOME_BOARD_ID,
                    name = HOME_BOARD_NAME,
                    createdAt = now,
                    updatedAt = now,
                    isDefault = true
                )
            )
            boardDao.normalizeDefaultBoardName(HOME_BOARD_ID, HOME_BOARD_NAME)
            if (dao.imported() != 0) return@withTransaction
            val list = JSONArray(prefs.getString("items", "[]"))
            val items = buildList {
                for (i in 0 until list.length()) {
                    val item = list.getJSONObject(i)
                    val id = item.getString("id")
                    if (!filenamePattern.matches(id)) continue
                    val created = item.getLong("created")
                    add(StickerEntity(id, "$id.png", created, created,
                        item.optString("title", "My snap"), item.optString("memo", "")))
                }
            }
            dao.importItems(items)
            boardDao.insertBoardStickers(items.map { BoardStickerEntity(HOME_BOARD_ID, it.id, it.createdAt) })
            dao.setState(StorageState("preferences_imported"))
        }
    }

    // 태그 이름 앞의 '#' 기호와 앞뒤 공백을 정리
    private fun normalizeTagName(raw: String): String = raw.trim().trimStart('#').trim()

    // 저장된 보드 목록을 화면 모델로 변환하여 반환
    private suspend fun loadBoardsInternal(): List<Board> = boardDao.loadBoards().map { it.toBoard() }

    // 지정한 보드에 연결된 스티커 이미지와 배치 정보를 복원하여 반환
    private suspend fun loadBoardStickersInternal(boardId: String): List<Sticker> =
        decodeStickers(boardDao.loadStickersForBoard(boardId))

    // 최근 방문한 보드 식별자를 설정 파일에 기록
    private fun saveLastBoardId(boardId: String) {
        prefs.edit().putString(lastBoardKey, boardId).apply()
    }

    // 데이터베이스 스티커 목록에서 유효한 이미지 파일만 읽어 화면 모델로 변환
    private fun decodeStickers(rows: List<BoardStickerRow>): List<Sticker> = buildList {
        for (row in rows) {
            val item = row.sticker
            val id = item.id
            // SnappedAt + 14자리 시각 + -UTC- + 8자리 16진수 형식의 식별자만 불러오기
            if (!filenamePattern.matches(id)) continue
            // 저장 목록과 실제 파일명이 다르면 불러오기 생략, 폴더 내 파일 재검색 생략
            if (item.imageName != "$id.png") continue
            val file = File(directory, item.imageName)
            if (!file.isFile) continue
            val bitmap = BitmapFactory.decodeFile(file.path)
            if (bitmap != null) add(
                Sticker(
                    id = id,
                    bitmap = bitmap,
                    created = item.createdAt,
                    title = item.title,
                    memo = item.memo,
                    placement = StickerPlacement(
                        fixed = row.fixed,
                        x = row.posX,
                        y = row.posY,
                        scale = row.scale,
                        rotation = row.rotation,
                        zIndex = row.zIndex
                    )
                )
            )
        }
    }

    // 중복되지 않는 파일명으로 이미지와 정보를 저장하고 선택한 보드에 연결
    suspend fun add(bitmap: Bitmap, current: List<Sticker>, boardId: String = HOME_BOARD_ID): Sticker = withContext(Dispatchers.IO) {
        prepareStorage()
        val created = System.currentTimeMillis()
        val timestamp = timestampFormat.format(Instant.ofEpochMilli(created))
        var id: String
        var file: File
        // UTC(협정 세계시) 저장 시각과 8자리 난수로 이름을 만들고, 중복되면 난수를 다시 생성
        while (true) {
            currentCoroutineContext().ensureActive()
            val suffix = String.format(Locale.ROOT, "%08x", random.nextInt())
            id = "SnappedAt$timestamp-UTC-$suffix"
            file = File(directory, "$id.png")
            // 파일 생성과 존재 확인을 한 번에 수행하여 이미 있는 파일을 덮어쓰기 방지
            if (dao.count(id) == 0 && file.createNewFile()) break
        }
        val nextNumber = max(dao.countActive(), current.size) + 1
        val sticker = Sticker(id, bitmap, created, "Snap $nextNumber")
        try {
            file.outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) { "이미지를 저장하지 못했어요." }
            }
            database.withTransaction {
                dao.insert(StickerEntity(id, file.name, created, created, sticker.title))
                boardDao.insertBoardSticker(BoardStickerEntity(boardId, id, created))
            }
            sticker
        } catch (error: Exception) {
            // 이번 저장에 실패한 경우 새로 만든 파일만 정리
            file.delete()
            throw error
        }
    }

    // 대상 스티커를 저장 목록과 보드 연결에서 제외하고 이미지 파일을 삭제
    suspend fun delete(sticker: Sticker) = withContext(Dispatchers.IO) {
        prepareStorage()
        database.withTransaction {
            dao.markDeleted(sticker.id, System.currentTimeMillis())
            boardDao.deleteStickerFromBoards(sticker.id)
        }
        File(directory, "${sticker.id}.png").delete()
        Unit
    }

    // 선택한 스티커의 메모를 저장하고 갱신된 목록을 반환
    suspend fun updateMemo(id: String, memo: String, current: List<Sticker>): List<Sticker> = withContext(Dispatchers.IO) {
        prepareStorage()
        check(dao.updateMemo(id, memo, System.currentTimeMillis()) == 1) { "스티커를 찾을 수 없어요." }
        val updated = current.map { if (it.id == id) it.copy(memo = memo) else it }
        updated
    }

    // 저장된 출력 신청 내역 목록을 최신순으로 조회
    suspend fun loadPrintRequests(): List<PrintRequest> = withContext(Dispatchers.IO) {
        prepareStorage()
        printDao.loadPrintRequests().map { it.toPrintRequest() }
    }

    // 지정한 보드에 포함된 스티커 식별자 목록을 조회
    suspend fun loadBoardStickerIds(boardId: String): List<String> = withContext(Dispatchers.IO) {
        prepareStorage()
        boardDao.loadStickerIdsInBoard(boardId)
    }

    // 입력된 출력 신청 정보를 검증하고 로컬 데이터베이스에 저장
    suspend fun submitPrintRequest(draft: PrintRequestDraft): Pair<List<PrintRequest>, PrintRequest> = withContext(Dispatchers.IO) {
        prepareStorage()
        val recipient = draft.recipientName.trim()
        val phone = draft.phone.trim()
        val address = draft.address.trim()
        val note = draft.note.trim()
        val stickerIds = draft.stickerIds.distinct()
        require(stickerIds.isNotEmpty()) { "출력할 스티커가 최소 1개 이상 필요해요." }
        require(draft.quantity in 1..99) { "수량은 1개 이상 99개 이하로 입력해주세요." }
        require(recipient.isNotEmpty()) { "받으시는분 성함을 입력해주세요." }
        require(phone.isNotEmpty()) { "전화번호를 입력해주세요." }
        require(address.isNotEmpty()) { "주소를 입력해주세요." }

        val now = System.currentTimeMillis()
        val timestamp = timestampFormat.format(Instant.ofEpochMilli(now))
        var id: String
        while (true) {
            currentCoroutineContext().ensureActive()
            val suffix = String.format(Locale.ROOT, "%08x", random.nextInt())
            id = "Print$timestamp-UTC-$suffix"
            if (printDao.countPrintRequest(id) == 0) break
        }
        val entity = PrintRequestEntity(
            id = id,
            targetType = draft.targetType,
            boardId = draft.boardId,
            boardName = draft.boardName,
            stickerIdsJson = JSONArray(stickerIds).toString(),
            stickerCount = stickerIds.size,
            finish = draft.finish,
            sizeOption = draft.sizeOption,
            quantity = draft.quantity,
            recipientName = recipient,
            phone = phone,
            address = address,
            note = note,
            status = "신청 완료",
            createdAt = now,
            pendingSync = true
        )
        printDao.insertPrintRequest(entity)
        printDao.loadPrintRequests().map { it.toPrintRequest() } to entity.toPrintRequest()
    }

    // 지정한 출력 신청 내역을 삭제하고 갱신된 목록을 반환
    suspend fun deletePrintRequest(id: String): List<PrintRequest> = withContext(Dispatchers.IO) {
        prepareStorage()
        check(printDao.deletePrintRequest(id) == 1) { "신청 내역을 찾을 수 없어요." }
        printDao.loadPrintRequests().map { it.toPrintRequest() }
    }

    // 보드 엔티티를 화면 모델로 변환
    private fun BoardEntity.toBoard(): Board = Board(
        id = id,
        name = name,
        created = createdAt,
        isDefault = isDefault,
        backgroundType = backgroundType,
        backgroundValue = backgroundValue
    )

    // 출력 신청 엔티티를 화면 모델로 변환
    private fun PrintRequestEntity.toPrintRequest(): PrintRequest {
        val array = runCatching { JSONArray(stickerIdsJson) }.getOrNull()
        val ids = buildList {
            if (array != null) {
                for (i in 0 until array.length()) add(array.getString(i))
            }
        }
        return PrintRequest(
            id = id,
            targetType = targetType,
            boardId = boardId,
            boardName = boardName,
            stickerIds = ids,
            stickerCount = stickerCount,
            finish = finish,
            sizeOption = sizeOption,
            quantity = quantity,
            recipientName = recipientName,
            phone = phone,
            address = address,
            note = note,
            status = status,
            createdAt = createdAt
        )
    }

    // 사진을 읽고 지정한 최대 해상도 이내로 비트맵을 반환
    suspend fun decode(uri: Uri, maxDimension: Int = 2048): Bitmap = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val ratio = min(1f, maxDimension.toFloat() / max(info.size.width, info.size.height))
                decoder.setTargetSize(max(1, (info.size.width * ratio).toInt()), max(1, (info.size.height * ratio).toInt()))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
            val options = BitmapFactory.Options()
            while (max(bounds.outWidth, bounds.outHeight) / options.inSampleSize > maxDimension) options.inSampleSize *= 2
            context.contentResolver.openInputStream(uri).use { requireNotNull(BitmapFactory.decodeStream(it, null, options)) }
        }
    }
}

// 사진에서 피사체를 분리하여 배경이 제거된 이미지를 반환
suspend fun cutOut(bitmap: Bitmap): Bitmap {
    val client = SubjectSegmentation.getClient(SubjectSegmenterOptions.Builder().enableForegroundBitmap().build())
    return client.use { client ->
        requireNotNull(client.process(InputImage.fromBitmap(bitmap, 0)).await().foregroundBitmap)
    }
}

// 투명 여백을 자르고 고해상도 크기를 유지한 뒤 비율에 맞는 흰색 테두리를 추가
fun outlined(source: Bitmap): Bitmap {
    val pixels = IntArray(source.width * source.height)
    source.getPixels(pixels, 0, source.width, 0, 0, source.width, source.height)
    var left = source.width; var top = source.height; var right = -1; var bottom = -1
    pixels.forEachIndexed { i, pixel ->
        if ((pixel ushr 24) > 30) {
            val x = i % source.width; val y = i / source.width
            left = min(left, x); right = max(right, x); top = min(top, y); bottom = max(bottom, y)
        }
    }
    require(right >= left) { "남아 있는 피사체가 없어요." }
    val crop = Bitmap.createBitmap(source, left, top, right - left + 1, bottom - top + 1)
    val ratio = min(1f, 1280f / max(crop.width, crop.height))
    val scaled =
        crop.scale(max(1, (crop.width * ratio).toInt()), max(1, (crop.height * ratio).toInt()))
    val border = max(14, (max(scaled.width, scaled.height) * 0.022f).toInt())
    val result = createBitmap(scaled.width + border * 2, scaled.height + border * 2)
    val canvas = Canvas(result)
    val mask = scaled.extractAlpha()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
    for (degree in 0 until 360 step 10) {
        val angle = Math.toRadians(degree.toDouble())
        canvas.drawBitmap(mask, border + (kotlin.math.cos(angle) * border).toFloat(), border + (kotlin.math.sin(angle) * border).toFloat(), paint)
    }
    canvas.drawBitmap(scaled, border.toFloat(), border.toFloat(), null)
    mask.recycle()
    return result
}

// 이미지 복사본에서 지정한 위치의 원형 영역을 투명하게 지우기
fun erase(source: Bitmap, x: Float, y: Float, radius: Float): Bitmap = source.copy(Bitmap.Config.ARGB_8888, true).also {
    Canvas(it).drawCircle(x, y, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    })
}
