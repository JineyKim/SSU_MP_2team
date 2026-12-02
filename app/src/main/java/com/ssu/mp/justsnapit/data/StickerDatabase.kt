package com.ssu.mp.justsnapit.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

const val HOME_BOARD_ID = "home"
const val HOME_BOARD_NAME = "Home"
const val BG_TYPE_PRESET = "preset"
const val BG_TYPE_IMAGE = "image"
const val BG_PRESET_BLACK = "black"
const val BG_PRESET_DEFAULT = "cream_dot"

@Entity(tableName = "stickers")
data class StickerEntity(
    @PrimaryKey val id: String,
    val imageName: String,
    val createdAt: Long,
    val updatedAt: Long,
    val title: String,
    val memo: String = "",
    val pendingSync: Boolean = true,
    val deleted: Boolean = false
)

@Entity(tableName = "storage_state")
data class StorageState(@PrimaryKey val key: String)

@Entity(tableName = "boards")
data class BoardEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val isDefault: Boolean = false,
    val backgroundType: String = BG_TYPE_PRESET,
    val backgroundValue: String = BG_PRESET_DEFAULT,
    val pendingSync: Boolean = true,
    val deleted: Boolean = false
)

@Entity(
    tableName = "board_stickers",
    primaryKeys = ["boardId", "stickerId"]
)
data class BoardStickerEntity(
    val boardId: String,
    val stickerId: String,
    val addedAt: Long,
    val updatedAt: Long = addedAt,
    val pendingSync: Boolean = true,
    val fixed: Boolean = false,
    val posX: Float = 0.5f,
    val posY: Float = 0.5f,
    val scale: Float = 1f,
    val rotation: Float = 0f,
    val zIndex: Int = 0
)

data class BoardStickerRow(
    @Embedded val sticker: StickerEntity,
    val fixed: Boolean,
    val posX: Float,
    val posY: Float,
    val scale: Float,
    val rotation: Float,
    val zIndex: Int
)

@Entity(tableName = "print_requests")
data class PrintRequestEntity(
    @PrimaryKey val id: String,
    val targetType: String,
    val boardId: String,
    val boardName: String,
    val stickerIdsJson: String,
    val stickerCount: Int,
    val finish: String,
    val sizeOption: String,
    val quantity: Int,
    val recipientName: String,
    val phone: String,
    val address: String,
    val note: String = "",
    val status: String = "신청 완료",
    val createdAt: Long,
    val pendingSync: Boolean = true
)

@Dao
interface StickerDao {

    // Cloud snapshot access; includes tombstones and physical deletion tracking.
    @Query("SELECT * FROM stickers")
    suspend fun syncReadStickers(): List<StickerEntity>

    @Query("DELETE FROM stickers")
    suspend fun syncClearStickers()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun syncWriteStickers(rows: List<StickerEntity>)

    @Query("UPDATE stickers SET pendingSync = 0 WHERE pendingSync = 1")
    suspend fun syncMarkStickersClean()


    // 삭제되지 않은 스티커를 생성 순서대로 조회
    @Query("SELECT * FROM stickers WHERE deleted = 0 ORDER BY createdAt, id")
    suspend fun load(): List<StickerEntity>

    // 삭제되지 않은 전체 스티커 개수를 조회
    @Query("SELECT COUNT(*) FROM stickers WHERE deleted = 0")
    suspend fun countActive(): Int

    // 식별자가 같은 스티커의 존재 여부를 확인
    @Query("SELECT COUNT(*) FROM stickers WHERE id = :id")
    suspend fun count(id: String): Int

    // 스티커 정보를 추가하고 중복 식별자는 오류로 처리
    @Insert
    suspend fun insert(sticker: StickerEntity)

    // 저장된 스티커를 덮어쓰지 않고 가져오기
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun importItems(stickers: List<StickerEntity>)

    // 메모와 수정 시각을 변경하고 서버 반영이 필요한 상태로 표시
    @Query("UPDATE stickers SET memo = :memo, updatedAt = :now, pendingSync = 1 WHERE id = :id AND deleted = 0")
    suspend fun updateMemo(id: String, memo: String, now: Long): Int

    // 삭제 사실을 서버에 전달할 수 있도록 기록 보관
    @Query("UPDATE stickers SET deleted = 1, updatedAt = :now, pendingSync = 1 WHERE id = :id AND deleted = 0")
    suspend fun markDeleted(id: String, now: Long)

    // 설정 파일에서 데이터를 가져왔는지 확인
    @Query("SELECT COUNT(*) FROM storage_state WHERE `key` = 'preferences_imported'")
    suspend fun imported(): Int

    // 데이터 가져오기 완료 상태를 저장
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun setState(state: StorageState)
}

@Dao
interface BoardDao {

    // Cloud snapshot access; includes tombstones and physical deletion tracking.
    @Query("SELECT * FROM boards")
    suspend fun syncReadBoards(): List<BoardEntity>

    @Query("DELETE FROM boards")
    suspend fun syncClearBoards()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun syncWriteBoards(rows: List<BoardEntity>)

    @Query("UPDATE boards SET pendingSync = 0 WHERE pendingSync = 1")
    suspend fun syncMarkBoardsClean()

    @Query("SELECT * FROM board_stickers")
    suspend fun syncReadPlacements(): List<BoardStickerEntity>

    @Query("DELETE FROM board_stickers")
    suspend fun syncClearPlacements()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun syncWritePlacements(rows: List<BoardStickerEntity>)

    @Query("UPDATE board_stickers SET pendingSync = 0 WHERE pendingSync = 1")
    suspend fun syncMarkPlacementsClean()


    // 삭제되지 않은 보드를 기본 보드 우선, 생성 순서대로 조회
    @Query("SELECT * FROM boards WHERE deleted = 0 ORDER BY isDefault DESC, createdAt ASC, id ASC")
    suspend fun loadBoards(): List<BoardEntity>

    // 식별자가 같은 보드의 존재 여부를 확인
    @Query("SELECT COUNT(*) FROM boards WHERE id = :id")
    suspend fun countBoard(id: String): Int

    // 지정한 식별자의 삭제되지 않은 보드를 조회
    @Query("SELECT * FROM boards WHERE id = :id AND deleted = 0 LIMIT 1")
    suspend fun findBoardById(id: String): BoardEntity?

    // 이름이 같은 삭제되지 않은 보드를 대소문자 구분 없이 조회
    @Query("SELECT * FROM boards WHERE deleted = 0 AND LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun findBoardByName(name: String): BoardEntity?

    // 삭제되지 않은 지정 보드의 존재 여부를 확인
    @Query("SELECT COUNT(*) FROM boards WHERE id = :id AND deleted = 0")
    suspend fun countActiveBoard(id: String): Int

    // 새 보드를 추가하고 중복 식별자는 오류로 처리
    @Insert
    suspend fun insertBoard(board: BoardEntity)

    // 기본 보드가 없을 때만 추가
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun ensureBoard(board: BoardEntity)

    // 기본 보드 이름을 표준 이름으로 보정
    @Query("UPDATE boards SET name = :name WHERE id = :id AND isDefault = 1 AND name != :name")
    suspend fun normalizeDefaultBoardName(id: String, name: String)

    // 기본 보드를 제외한 보드의 이름과 수정 시각을 변경
    @Query("UPDATE boards SET name = :name, updatedAt = :now, pendingSync = 1 WHERE id = :id AND isDefault = 0 AND deleted = 0")
    suspend fun renameBoard(id: String, name: String, now: Long): Int

    // 보드의 배경 설정과 수정 시각을 변경
    @Query("UPDATE boards SET backgroundType = :backgroundType, backgroundValue = :backgroundValue, updatedAt = :now, pendingSync = 1 WHERE id = :id AND deleted = 0")
    suspend fun updateBackground(id: String, backgroundType: String, backgroundValue: String, now: Long): Int

    // 기본 보드를 제외한 보드를 삭제 상태로 표시
    @Query("UPDATE boards SET deleted = 1, updatedAt = :now, pendingSync = 1 WHERE id = :id AND isDefault = 0 AND deleted = 0")
    suspend fun markBoardDeleted(id: String, now: Long): Int

    // 보드와 스티커 연결을 저장
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBoardSticker(link: BoardStickerEntity)

    // 여러 보드와 스티커 연결을 일괄 저장
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBoardStickers(links: List<BoardStickerEntity>)

    // 지정한 보드에 배치된 스티커의 고정 상태와 좌표·크기·회전·순서를 갱신
    @Query(
        """
        UPDATE board_stickers
        SET fixed = :fixed, posX = :posX, posY = :posY, scale = :scale, rotation = :rotation, zIndex = :zIndex, updatedAt = :now, pendingSync = 1
        WHERE boardId = :boardId AND stickerId = :stickerId
        """
    )
    suspend fun updatePlacement(
        boardId: String,
        stickerId: String,
        fixed: Boolean,
        posX: Float,
        posY: Float,
        scale: Float,
        rotation: Float,
        zIndex: Int,
        now: Long
    ): Int

    // 특정 보드에서 지정 스티커 연결만 제거
    @Query("DELETE FROM board_stickers WHERE boardId = :boardId AND stickerId = :stickerId")
    suspend fun deleteBoardSticker(boardId: String, stickerId: String)

    // 지정한 스티커에 연결된 삭제되지 않은 보드 식별자 목록을 조회
    @Query(
        """
        SELECT bs.boardId FROM board_stickers bs
        INNER JOIN boards b ON b.id = bs.boardId
        WHERE bs.stickerId = :stickerId AND b.deleted = 0
        """
    )
    suspend fun loadBoardIdsForSticker(stickerId: String): List<String>

    // 지정한 보드에만 유일하게 태그된 스티커 개수를 조회
    @Query(
        """
        SELECT COUNT(*) FROM board_stickers bs
        INNER JOIN stickers s ON s.id = bs.stickerId
        WHERE bs.boardId = :boardId AND s.deleted = 0
        AND (
            SELECT COUNT(*) FROM board_stickers bs2
            INNER JOIN boards b2 ON b2.id = bs2.boardId
            WHERE bs2.stickerId = bs.stickerId AND b2.deleted = 0 AND b2.isDefault = 0
        ) = 1
        """
    )
    suspend fun countExclusiveStickersInBoard(boardId: String): Int

    // 지정한 보드 외에 다른 태그도 함께 가진 스티커 개수를 조회
    @Query(
        """
        SELECT COUNT(*) FROM board_stickers bs
        INNER JOIN stickers s ON s.id = bs.stickerId
        WHERE bs.boardId = :boardId AND s.deleted = 0
        AND (
            SELECT COUNT(*) FROM board_stickers bs2
            INNER JOIN boards b2 ON b2.id = bs2.boardId
            WHERE bs2.stickerId = bs.stickerId AND b2.deleted = 0 AND b2.isDefault = 0
        ) > 1
        """
    )
    suspend fun countSharedStickersInBoard(boardId: String): Int

    // 지정한 보드에 속한 삭제되지 않은 스티커 식별자 목록을 조회
    @Query(
        """
        SELECT bs.stickerId FROM board_stickers bs
        INNER JOIN stickers s ON s.id = bs.stickerId
        WHERE bs.boardId = :boardId AND s.deleted = 0
        """
    )
    suspend fun loadStickerIdsInBoard(boardId: String): List<String>

    // 특정 스티커가 연결된 삭제되지 않은 태그 보드 개수를 조회
    @Query(
        """
        SELECT COUNT(*) FROM board_stickers bs
        INNER JOIN boards b ON b.id = bs.boardId
        WHERE bs.stickerId = :stickerId AND b.deleted = 0 AND b.isDefault = 0
        """
    )
    suspend fun countTagBoardsForSticker(stickerId: String): Int

    // 특정 보드의 스티커 연결을 모두 제거
    @Query("DELETE FROM board_stickers WHERE boardId = :boardId")
    suspend fun deleteBoardStickers(boardId: String)

    // 특정 스티커의 보드 연결을 모두 제거
    @Query("DELETE FROM board_stickers WHERE stickerId = :stickerId")
    suspend fun deleteStickerFromBoards(stickerId: String)

    // 지정한 보드에 속한 삭제되지 않은 스티커와 배치 정보를 조회
    @Query(
        """
        SELECT s.*, bs.fixed, bs.posX, bs.posY, bs.scale, bs.rotation, bs.zIndex
        FROM stickers s
        INNER JOIN board_stickers bs ON s.id = bs.stickerId
        WHERE bs.boardId = :boardId AND s.deleted = 0
        ORDER BY bs.zIndex ASC, bs.addedAt ASC, s.createdAt ASC, s.id ASC
        """
    )
    suspend fun loadStickersForBoard(boardId: String): List<BoardStickerRow>
}

@Dao
interface PrintRequestDao {

    // Cloud snapshot access; includes tombstones and physical deletion tracking.
    @Query("SELECT * FROM print_requests")
    suspend fun syncReadPrintRequests(): List<PrintRequestEntity>

    @Query("DELETE FROM print_requests")
    suspend fun syncClearPrintRequests()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun syncWritePrintRequests(rows: List<PrintRequestEntity>)

    @Query("UPDATE print_requests SET pendingSync = 0 WHERE pendingSync = 1")
    suspend fun syncMarkPrintRequestsClean()


    // 저장된 출력 신청 내역을 최신 순서대로 조회
    @Query("SELECT * FROM print_requests ORDER BY createdAt DESC, id DESC")
    suspend fun loadPrintRequests(): List<PrintRequestEntity>

    // 식별자가 같은 출력 신청의 존재 여부를 확인
    @Query("SELECT COUNT(*) FROM print_requests WHERE id = :id")
    suspend fun countPrintRequest(id: String): Int

    // 새 출력 신청 내역을 저장
    @Insert
    suspend fun insertPrintRequest(request: PrintRequestEntity)

    // 지정한 출력 신청 내역을 삭제
    @Query("DELETE FROM print_requests WHERE id = :id")
    suspend fun deletePrintRequest(id: String): Int
}

@Database(
    entities = [
        StickerEntity::class,
        StorageState::class,
        BoardEntity::class,
        BoardStickerEntity::class,
        PrintRequestEntity::class
    ],
    version = 4,
    exportSchema = true
)
abstract class StickerDatabase : RoomDatabase() {
    // 스티커 저장 작업을 수행할 데이터 접근 객체를 반환
    abstract fun stickers(): StickerDao

    // 보드 저장 작업을 수행할 데이터 접근 객체를 반환
    abstract fun boards(): BoardDao

    // 출력 신청 저장 작업을 수행할 데이터 접근 객체를 반환
    abstract fun printRequests(): PrintRequestDao

    companion object {
        @Volatile private var instance: StickerDatabase? = null

        // 버전 1의 스티커 데이터를 유지하면서 기본 home 보드와 연결 테이블 추가
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `boards` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `isDefault` INTEGER NOT NULL,
                        `pendingSync` INTEGER NOT NULL,
                        `deleted` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `board_stickers` (
                        `boardId` TEXT NOT NULL,
                        `stickerId` TEXT NOT NULL,
                        `addedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`boardId`, `stickerId`)
                    )
                    """.trimIndent()
                )
                val now = System.currentTimeMillis()
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `boards` (`id`, `name`, `createdAt`, `updatedAt`, `isDefault`, `pendingSync`, `deleted`)
                    VALUES ('$HOME_BOARD_ID', '$HOME_BOARD_NAME', $now, $now, 1, 1, 0)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `board_stickers` (`boardId`, `stickerId`, `addedAt`)
                    SELECT '$HOME_BOARD_ID', `id`, `createdAt` FROM `stickers` WHERE `deleted` = 0
                    """.trimIndent()
                )
            }
        }

        // 버전 2의 보드와 스티커 데이터를 유지하면서 보드 배경과 스티커 고정 배치·동기화 필드 추가
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `boards` ADD COLUMN `backgroundType` TEXT NOT NULL DEFAULT '$BG_TYPE_PRESET'")
                db.execSQL("ALTER TABLE `boards` ADD COLUMN `backgroundValue` TEXT NOT NULL DEFAULT '$BG_PRESET_DEFAULT'")
                db.execSQL("ALTER TABLE `board_stickers` ADD COLUMN `updatedAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `board_stickers` ADD COLUMN `pendingSync` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `board_stickers` ADD COLUMN `fixed` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `board_stickers` ADD COLUMN `posX` REAL NOT NULL DEFAULT 0.5")
                db.execSQL("ALTER TABLE `board_stickers` ADD COLUMN `posY` REAL NOT NULL DEFAULT 0.5")
                db.execSQL("ALTER TABLE `board_stickers` ADD COLUMN `scale` REAL NOT NULL DEFAULT 1.0")
                db.execSQL("ALTER TABLE `board_stickers` ADD COLUMN `rotation` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `board_stickers` ADD COLUMN `zIndex` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE `board_stickers` SET `updatedAt` = `addedAt` WHERE `updatedAt` = 0")
            }
        }

        // 버전 3의 데이터를 유지하면서 출력 서비스 신청 테이블 추가
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `print_requests` (
                        `id` TEXT NOT NULL,
                        `targetType` TEXT NOT NULL,
                        `boardId` TEXT NOT NULL,
                        `boardName` TEXT NOT NULL,
                        `stickerIdsJson` TEXT NOT NULL,
                        `stickerCount` INTEGER NOT NULL,
                        `finish` TEXT NOT NULL,
                        `sizeOption` TEXT NOT NULL,
                        `quantity` INTEGER NOT NULL,
                        `recipientName` TEXT NOT NULL,
                        `phone` TEXT NOT NULL,
                        `address` TEXT NOT NULL,
                        `note` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `pendingSync` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        // 앱 전체에서 하나의 데이터베이스 인스턴스를 사용
        fun get(context: Context): StickerDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                StickerDatabase::class.java,
                "stickers.db"
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).build().also { instance = it }
        }
    }
}
