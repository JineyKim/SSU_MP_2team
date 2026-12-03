package com.ssu.mp.justsnapit.data.remote

import com.ssu.mp.justsnapit.data.*

// Apply local changes since the last acknowledged LOCAL snapshot to the latest server snapshot.
// Unchanged local rows never overwrite remote rows. Physical deletions are represented by absence.
internal object WorkspaceMerge {
    private fun <K, T> mergeRows(before: List<T>, local: List<T>, remote: List<T>, key: (T) -> K): List<T> {
        val previous = before.associateBy(key)
        val current = local.associateBy(key)
        val result = remote.associateBy(key).toMutableMap()
        for (k in previous.keys + current.keys) {
            val old = previous[k]
            val changed = current[k]
            if (old == changed) continue
            if (changed == null) result.remove(k) else result[k] = changed
        }
        return result.values.toList()
    }

    fun merge(baseline: Workspace?, local: Workspace, remote: Workspace): Workspace {
        val before = baseline ?: Workspace()
        // A fresh installation creates Home with a new timestamp. Do not reset an existing cloud Home.
        val seededHome = local.boards.firstOrNull {
            it.id == HOME_BOARD_ID && it.isDefault && !it.deleted && it.createdAt == it.updatedAt &&
                it.name == HOME_BOARD_NAME && it.backgroundType == BG_TYPE_PRESET && it.backgroundValue == BG_PRESET_DEFAULT
        }
        val localBoards = if (baseline == null && seededHome != null && remote.boards.any { it.id == HOME_BOARD_ID && !it.deleted }) {
            local.boards.filterNot { it.id == HOME_BOARD_ID }
        } else local.boards
        val stickers = mergeRows(before.stickers, local.stickers, remote.stickers) { it.id }
        val boards = mergeRows(before.boards, localBoards, remote.boards) { it.id }
        val activeStickers = stickers.filterNot { it.deleted }.map { it.id }.toSet()
        val activeBoards = boards.filterNot { it.deleted }.map { it.id }.toSet()
        val links = mergeRows(before.placements, local.placements, remote.placements) { it.boardId to it.stickerId }
            .filter { it.boardId in activeBoards && it.stickerId in activeStickers }.toMutableList()
        // If a concurrent board deletion removes the last placement, retain the sticker in Home.
        if (HOME_BOARD_ID in activeBoards) {
            val placed = links.map { it.stickerId }.toSet()
            stickers.filter { !it.deleted && it.id !in placed }.forEach {
                links.add(BoardStickerEntity(HOME_BOARD_ID, it.id, it.updatedAt, pendingSync = false))
            }
        }
        return Workspace(stickers, boards, links,
            mergeRows(before.printRequests, local.printRequests, remote.printRequests) { it.id }).canonical()
    }
}
