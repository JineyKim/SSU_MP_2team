package com.ssu.mp.justsnapit.data.remote
import com.ssu.mp.justsnapit.data.*
import org.junit.Test

class WorkspaceMergeTest {
@Test fun mergeLocalChangesWithoutLosingRemoteRows() {
    val home = BoardEntity("home", "Home", 1, 1, isDefault=true, pendingSync=false)
    val a = StickerEntity("a", "a.png", 2, 2, "A", pendingSync=false)
    val b = StickerEntity("b", "b.png", 3, 3, "B", pendingSync=false)
    val placement = BoardStickerEntity("home", "a", 2, pendingSync=false)
    val order = PrintRequestEntity("order", "stickers", "", "", "[\"a\"]", 1, "matte", "small", 1, "test", "000", "test", createdAt=3, pendingSync=false)
    val initial = Workspace(listOf(a), listOf(home), listOf(placement), listOf(order)).canonical()
    val cloud = initial.copy(stickers=listOf(a,b), placements=listOf(placement, BoardStickerEntity("home", "b", 3, pendingSync=false))).canonical()
    // New install must not reset server Home or server's stickers.
    val fresh = Workspace(boards=listOf(home.copy(createdAt=9, updatedAt=9))).canonical()
    check(WorkspaceMerge.merge(null, fresh, cloud)==cloud)
    // Local memo update preserves other device's newly added sticker.
    val edit = initial.copy(stickers=listOf(a.copy(memo="new", updatedAt=4)))
    val merged = WorkspaceMerge.merge(initial, edit, cloud)
    check(merged.stickers.size==2 && merged.stickers.first().memo=="new")
    // Physical deletion of print request propagates without deleting another user's row.
    val deletion = initial.copy(printRequests=emptyList())
    check(WorkspaceMerge.merge(initial, deletion, cloud).printRequests.isEmpty())
    // Tombstone and deleted placement propagate; remote added sticker remains.
    val removed = initial.copy(stickers=listOf(a.copy(deleted=true)), placements=emptyList())
    val result = WorkspaceMerge.merge(initial, removed, cloud)
    check(result.stickers.first().deleted && result.placements.single().stickerId=="b")
    // Unchanged local state does not resurrect an item remotely deleted.
    check(WorkspaceMerge.merge(initial, initial, result)==result)
    // Concurrent edits on same row follow documented local delta wins rule.
    check(WorkspaceMerge.merge(initial, edit, cloud.copy(stickers=listOf(a.copy(memo="other"),b))).stickers.first().memo=="new")
    // Fresh install with locally captured image and cloud data preserves both.
    check(WorkspaceMerge.merge(null, fresh.copy(stickers=listOf(b)), initial).stickers.size==2)

}
}
