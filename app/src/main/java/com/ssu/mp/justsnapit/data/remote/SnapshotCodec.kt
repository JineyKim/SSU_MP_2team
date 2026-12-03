package com.ssu.mp.justsnapit.data.remote

import com.ssu.mp.justsnapit.data.*
import org.json.JSONArray
import org.json.JSONObject

internal data class Workspace(
    val stickers: List<StickerEntity> = emptyList(),
    val boards: List<BoardEntity> = emptyList(),
    val placements: List<BoardStickerEntity> = emptyList(),
    val printRequests: List<PrintRequestEntity> = emptyList()
) {
    fun canonical() = Workspace(
        stickers.map { it.copy(pendingSync = false) }.sortedBy { it.id },
        boards.map { it.copy(pendingSync = false) }.sortedBy { it.id },
        placements.map { it.copy(pendingSync = false) }.sortedWith(compareBy({ it.boardId }, { it.stickerId })),
        printRequests.map { it.copy(pendingSync = false) }.sortedBy { it.id }
    )
}

internal data class RemoteSnapshot(val revision: Long, val workspace: Workspace)

internal object SnapshotCodec {
    fun encode(workspace: Workspace, revision: Long = 0): JSONObject = JSONObject().apply {
        put("revision", revision)
        put("stickers", JSONArray().apply { workspace.stickers.forEach { put(encodeStickerEntity(it)) } })
        put("boards", JSONArray().apply { workspace.boards.forEach { put(encodeBoardEntity(it)) } })
        put("board_stickers", JSONArray().apply { workspace.placements.forEach { put(encodeBoardStickerEntity(it)) } })
        put("print_requests", JSONArray().apply { workspace.printRequests.forEach { put(encodePrintRequestEntity(it)) } })
    }

    fun decode(json: JSONObject): RemoteSnapshot = RemoteSnapshot(
        json.getLong("revision"), Workspace(
            stickers = readRows(json.getJSONArray("stickers"), ::decodeStickerEntity),
            boards = readRows(json.getJSONArray("boards"), ::decodeBoardEntity),
            placements = readRows(json.getJSONArray("board_stickers"), ::decodeBoardStickerEntity),
            printRequests = readRows(json.getJSONArray("print_requests"), ::decodePrintRequestEntity),
        ).canonical()
    )

    private fun <T> readRows(rows: JSONArray, decode: (JSONObject) -> T): List<T> =
        List(rows.length()) { decode(rows.getJSONObject(it)) }

    private fun encodeStickerEntity(row: StickerEntity) = JSONObject().apply {
        put("id", row.id)
        put("imageName", row.imageName)
        put("createdAt", row.createdAt)
        put("updatedAt", row.updatedAt)
        put("title", row.title)
        put("memo", row.memo)
        put("deleted", row.deleted)
    }

    private fun decodeStickerEntity(row: JSONObject) = StickerEntity(
        id = row.getString("id"),
        imageName = row.getString("imageName"),
        createdAt = row.getLong("createdAt"),
        updatedAt = row.getLong("updatedAt"),
        title = row.getString("title"),
        memo = row.getString("memo"),
        pendingSync = false,
        deleted = row.getBoolean("deleted"),
    )

    private fun encodeBoardEntity(row: BoardEntity) = JSONObject().apply {
        put("id", row.id)
        put("name", row.name)
        put("createdAt", row.createdAt)
        put("updatedAt", row.updatedAt)
        put("isDefault", row.isDefault)
        put("backgroundType", row.backgroundType)
        put("backgroundValue", row.backgroundValue)
        put("deleted", row.deleted)
    }

    private fun decodeBoardEntity(row: JSONObject) = BoardEntity(
        id = row.getString("id"),
        name = row.getString("name"),
        createdAt = row.getLong("createdAt"),
        updatedAt = row.getLong("updatedAt"),
        isDefault = row.getBoolean("isDefault"),
        backgroundType = row.getString("backgroundType"),
        backgroundValue = row.getString("backgroundValue"),
        pendingSync = false,
        deleted = row.getBoolean("deleted"),
    )

    private fun encodeBoardStickerEntity(row: BoardStickerEntity) = JSONObject().apply {
        put("boardId", row.boardId)
        put("stickerId", row.stickerId)
        put("addedAt", row.addedAt)
        put("updatedAt", row.updatedAt)
        put("fixed", row.fixed)
        put("posX", row.posX.toDouble())
        put("posY", row.posY.toDouble())
        put("scale", row.scale.toDouble())
        put("rotation", row.rotation.toDouble())
        put("zIndex", row.zIndex)
    }

    private fun decodeBoardStickerEntity(row: JSONObject) = BoardStickerEntity(
        boardId = row.getString("boardId"),
        stickerId = row.getString("stickerId"),
        addedAt = row.getLong("addedAt"),
        updatedAt = row.getLong("updatedAt"),
        pendingSync = false,
        fixed = row.getBoolean("fixed"),
        posX = row.getDouble("posX").toFloat(),
        posY = row.getDouble("posY").toFloat(),
        scale = row.getDouble("scale").toFloat(),
        rotation = row.getDouble("rotation").toFloat(),
        zIndex = row.getInt("zIndex"),
    )

    private fun encodePrintRequestEntity(row: PrintRequestEntity) = JSONObject().apply {
        put("id", row.id)
        put("targetType", row.targetType)
        put("boardId", row.boardId)
        put("boardName", row.boardName)
        put("stickerIdsJson", row.stickerIdsJson)
        put("stickerCount", row.stickerCount)
        put("finish", row.finish)
        put("sizeOption", row.sizeOption)
        put("quantity", row.quantity)
        put("recipientName", row.recipientName)
        put("phone", row.phone)
        put("address", row.address)
        put("note", row.note)
        put("status", row.status)
        put("createdAt", row.createdAt)
    }

    private fun decodePrintRequestEntity(row: JSONObject) = PrintRequestEntity(
        id = row.getString("id"),
        targetType = row.getString("targetType"),
        boardId = row.getString("boardId"),
        boardName = row.getString("boardName"),
        stickerIdsJson = row.getString("stickerIdsJson"),
        stickerCount = row.getInt("stickerCount"),
        finish = row.getString("finish"),
        sizeOption = row.getString("sizeOption"),
        quantity = row.getInt("quantity"),
        recipientName = row.getString("recipientName"),
        phone = row.getString("phone"),
        address = row.getString("address"),
        note = row.getString("note"),
        status = row.getString("status"),
        createdAt = row.getLong("createdAt"),
        pendingSync = false,
    )

}
