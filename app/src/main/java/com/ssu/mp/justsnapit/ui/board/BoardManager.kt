package com.ssu.mp.justsnapit.ui.board

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ssu.mp.justsnapit.data.Board
import com.ssu.mp.justsnapit.data.BoardDeleteAction
import com.ssu.mp.justsnapit.data.BoardDeleteInfo
import com.ssu.mp.justsnapit.data.remote.SharedBoardSummary
import com.ssu.mp.justsnapit.ui.theme.Charcoal
import com.ssu.mp.justsnapit.ui.theme.Lime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
// 태그 기반 보드와 참여 중인 공동 보드 목록 조회·전환·생성·편집·배경·삭제 화면 표시
internal fun BoardManage
    boards: List<Board>,
    activeBoardId: String,
    sharedBoards: List<SharedBoardSummary>,
    activeSharedKey: String?,
    onSelect: (Board) -> Unit,
    onSelectShared: (SharedBoardSummary) -> Unit,
    onCreate: suspend (String) -> Unit,
    onRename: suspend (Board, String) -> Unit,
    onEditBackground: (Board) -> Unit,
    onOpenPrint: () -> Unit,
    onInspectDelete: suspend (Board) -> BoardDeleteInfo,
    onDelete: suspend (Board, BoardDeleteAction) -> Unit,
    onClose: () -> Unit
) {
    var creating by remember { mutableStateOf(false) }
    var editingBoard by remember { mutableStateOf<Board?>(null) }
    var deletingBoard by remember { mutableStateOf<Board?>(null) }
    var deleteInfo by remember { mutableStateOf<BoardDeleteInfo?>(null) }
    var deleteExclusiveStickers by remember { mutableStateOf(false) }
    var draftName by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var actionError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    // 보드 관리 화면을 전체 배경 위에 겹치고 바깥 영역 클릭 시 닫기
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xCC000000))
            .clickable(enabled = !submitting) { onClose() }
            .safeDrawingPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        // 보드 목록과 관리 버튼을 담은 카드 컨테이너 배치
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF161616))
                .border(1.5.dp, Lime.copy(alpha = 0.6f), RoundedCornerShape(28.dp))
                .clickable(enabled = false) {}
                .padding(20.dp)
        ) {
            // 상단 제목과 새 태그 보드 생성 버튼 가로 배치
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("보드 관리", color = Lime, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                TextButton(
                    enabled = !submitting,
                    onClick = {
                        draftName = ""
                        actionError = null
                        creating = true
                    }
                ) {
                    Text("+ 새 태그 보드", color = Lime, fontWeight = FontWeight.SemiBold)
                }
            }
            Text(
                "태그 없는 스티커는 Home에, 태그가 붙은 스티커는 각 태그 보드에 표시돼요.",
                color = Color.Gray,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(12.dp))
            // 등록된 개인 보드와 수락된 공동 보드 목록을 세로로 스크롤 표시
            LazyColumn(
                Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(boards, key = { it.id }) { board ->
                    val selected = activeSharedKey == null && board.id == activeBoardId
                    val displayName = if (board.isDefault) board.name else "#${board.name}"
                    // 개별 보드 선택 영역과 배경·편집·삭제 버튼 가로 배치
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (selected) Color(0xFF2B2C30) else Charcoal)
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) Lime else Color.White.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(18.dp)
                            )
                            .clickable(enabled = !submitting) { onSelect(board) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 보드 이름과 기본 보드 표시 세로 배치
                        Column(Modifier.weight(1f)) {
                            // 보드 이름과 기본 배지 가로 배치
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    displayName,
                                    color = if (selected) Lime else Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (board.isDefault) {
                                    Text(
                                        "기본",
                                        color = Color.Black,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Lime)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            if (selected) {
                                Text("현재 보드", color = Color.LightGray, fontSize = 11.sp)
                            }
                        }
                        TextButton(
                            enabled = !submitting,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            onClick = { onEditBackground(board) }
                        ) {
                            Text("배경", color = Lime, fontSize = 12.sp)
                        }
                        if (!board.isDefault) {
                            TextButton(
                                enabled = !submitting,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                onClick = {
                                    draftName = board.name
                                    actionError = null
                                    editingBoard = board
                                }
                            ) {
                                Text("편집", color = Color.White, fontSize = 12.sp)
                            }
                            TextButton(
                                enabled = !submitting,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                onClick = {
                                    actionError = null
                                    deleteExclusiveStickers = false
                                    deleteInfo = null
                                    deletingBoard = board
                                    scope.launch {
                                        deleteInfo = runCatching { onInspectDelete(board) }
                                            .getOrDefault(BoardDeleteInfo(0, 0))
                                    }
                                }
                            ) {
                                Text("삭제", color = Color(0xFFFF9B9B), fontSize = 12.sp)
                            }
                        }
                    }
                }
                if (sharedBoards.isNotEmpty()) {
                    item {
                        Text(
                            "공동 보드",
                            color = Lime,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    items(sharedBoards, key = { "shared_${it.key}" }) { shared ->
                        val selected = activeSharedKey == shared.key
                        val title = if (shared.isDefault) shared.boardName else "#${shared.boardName}"
                        // 초대받아 참여 중인 공동 보드 항목을 가로로 배치
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (selected) Color(0xFF2B2C30) else Charcoal)
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) Lime else Color.White.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(18.dp)
                                )
                                .clickable(enabled = !submitting) { onSelectShared(shared) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    title,
                                    color = if (selected) Lime else Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "@${shared.ownerNickname} · 참여 ${shared.memberCount}명",
                                    color = Color.LightGray,
                                    fontSize = 11.sp
                                )
                            }
                            Text(
                                if (selected) "열림" else "공유",
                                color = Lime,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            // 하단 출력 신청 버튼과 닫기 버튼을 양쪽 정렬 배치
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(enabled = !submitting, onClick = onOpenPrint) {
                    Text("출력 신청", color = Lime, fontWeight = FontWeight.SemiBold)
                }
                TextButton(enabled = !submitting, onClick = onClose) {
                    Text("닫기", color = Color.LightGray)
                }
            }
        }
    }

    if (creating) {
        BoardNameDialog(
            title = "새 태그 보드 만들기",
            confirmLabel = "생성",
            name = draftName,
            onNameChange = { draftName = it; actionError = null },
            saving = submitting,
            error = actionError,
            onConfirm = {
                val input = draftName.trim().trimStart('#').trim()
                if (input.isEmpty()) {
                    actionError = "태그 이름을 입력해주세요."
                    return@BoardNameDialog
                }
                submitting = true
                actionError = null
                scope.launch {
                    try {
                        onCreate(input)
                        creating = false
                        onClose()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        actionError = e.message ?: "보드를 만들지 못했어요."
                    } finally {
                        submitting = false
                    }
                }
            },
            onDismiss = { if (!submitting) creating = false }
        )
    }

    editingBoard?.let { target ->
        BoardNameDialog(
            title = "태그 이름 편집",
            confirmLabel = "저장",
            name = draftName,
            onNameChange = { draftName = it; actionError = null },
            saving = submitting,
            error = actionError,
            onConfirm = {
                val input = draftName.trim().trimStart('#').trim()
                if (input.isEmpty()) {
                    actionError = "태그 이름을 입력해주세요."
                    return@BoardNameDialog
                }
                submitting = true
                actionError = null
                scope.launch {
                    try {
                        onRename(target, input)
                        editingBoard = null
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        actionError = e.message ?: "태그 이름을 수정하지 못했어요."
                    } finally {
                        submitting = false
                    }
                }
            },
            onDismiss = { if (!submitting) editingBoard = null }
        )
    }

    deletingBoard?.let { target ->
        val info = deleteInfo
        AlertDialog(
            onDismissRequest = { if (!submitting) deletingBoard = null },
            title = { Text("'#${target.name}' 태그 보드 삭제") },
            text = {
                // 태그 삭제 영향 안내와 단독 태그 스티커 처리 선택 세로 배치
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        info == null -> Text("보드에 연결된 스티커를 확인하는 중…")
                        info.exclusiveCount == 0 && info.sharedCount == 0 -> {
                            Text("'#${target.name}' 태그 보드를 삭제할까요?")
                        }
                        info.exclusiveCount == 0 -> {
                            Text(
                                "이 보드의 스티커 ${info.sharedCount}개는 다른 태그도 가지고 있어 '#${target.name}' 태그만 제거되고 그대로 유지돼요."
                            )
                        }
                        else -> {
                            if (info.sharedCount > 0) {
                                Text(
                                    "다른 태그도 있는 스티커 ${info.sharedCount}개는 '#${target.name}' 태그만 제거돼요.",
                                    color = Color.LightGray,
                                    fontSize = 13.sp
                                )
                            }
                            Text("'#${target.name}' 태그만 가진 스티커 ${info.exclusiveCount}개를 어떻게 할까요?")
                            // 단독 태그 스티커 Home 유지 선택 항목 가로 배치
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = !submitting) { deleteExclusiveStickers = false }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = !deleteExclusiveStickers,
                                    onClick = { if (!submitting) deleteExclusiveStickers = false }
                                )
                                Text("Home 보드에 남기기", fontSize = 14.sp)
                            }
                            // 단독 태그 스티커 함께 삭제 선택 항목 가로 배치
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = !submitting) { deleteExclusiveStickers = true }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = deleteExclusiveStickers,
                                    onClick = { if (!submitting) deleteExclusiveStickers = true }
                                )
                                Text("스티커 함께 삭제", color = Color(0xFFFF9B9B), fontSize = 14.sp)
                            }
                        }
                    }
                    actionError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !submitting && info != null,
                    onClick = {
                        val action = if (info != null && info.exclusiveCount > 0 && deleteExclusiveStickers) {
                            BoardDeleteAction.DeleteExclusiveStickers
                        } else {
                            BoardDeleteAction.KeepInHome
                        }
                        submitting = true
                        actionError = null
                        scope.launch {
                            try {
                                onDelete(target, action)
                                deletingBoard = null
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                actionError = e.message ?: "보드를 삭제하지 못했어요."
                            } finally {
                                submitting = false
                            }
                        }
                    }
                ) {
                    Text(if (submitting) "삭제 중…" else "삭제", color = Color(0xFFFF9B9B))
                }
            },
            dismissButton = {
                TextButton(enabled = !submitting, onClick = { deletingBoard = null }) {
                    Text("취소")
                }
            }
        )
    }
}

@Composable
// 보드 태그 이름 입력과 저장 확인을 처리하는 공통 대화상자 표시
private fun BoardNameDialog(
    title: String,
    confirmLabel: String,
    name: String,
    onNameChange: (String) -> Unit,
    saving: Boolean,
    error: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            // 태그 이름 입력란과 오류 안내 세로 배치
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = onNameChange,
                    enabled = !saving,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    prefix = { Text("#") },
                    placeholder = { Text("태그 이름 입력") }
                )
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !saving, onClick = onConfirm) {
                Text(if (saving) "저장 중…" else confirmLabel)
            }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = onDismiss) {
                Text("취소")
            }
        }
    )
}

@Composable
// 스티커에 연결할 태그를 여러 개 선택하거나 새 태그를 추가하는 대화상자 표시
internal fun StickerTagsDialog(
    stickerTitle: String,
    tagBoards: List<Board>,
    initialTagIds: Set<String>,
    onCreateTagBoard: suspend (String) -> Board,
    onSaveTags: suspend (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedIds by remember(initialTagIds) { mutableStateOf(initialTagIds) }
    var newTagName by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("'$stickerTitle' 태그 편집") },
        text = {
            // 안내 문구, 새 태그 입력란, 기존 태그 체크 목록을 세로로 배치
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "태그를 여러 개 선택하면 각 태그 보드에 모두 표시되고, 모두 해제하면 Home에 표시돼요.",
                    color = Color.LightGray,
                    fontSize = 12.sp
                )
                // 새 태그 이름 입력란과 추가 버튼을 가로로 배치
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = newTagName,
                        onValueChange = { newTagName = it; error = null },
                        enabled = !saving,
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        prefix = { Text("#") },
                        placeholder = { Text("새 태그 추가") }
                    )
                    TextButton(
                        enabled = !saving,
                        onClick = {
                            val input = newTagName.trim().trimStart('#').trim()
                            if (input.isEmpty()) {
                                error = "태그 이름을 입력해주세요."
                                return@TextButton
                            }
                            saving = true
                            error = null
                            scope.launch {
                                try {
                                    val created = onCreateTagBoard(input)
                                    selectedIds = selectedIds + created.id
                                    newTagName = ""
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    error = e.message ?: "태그를 만들지 못했어요."
                                } finally {
                                    saving = false
                                }
                            }
                        }
                    ) {
                        Text("추가", color = Lime)
                    }
                }
                if (tagBoards.isEmpty()) {
                    Text("아직 만든 태그가 없어요. 위에서 새 태그를 추가해보세요.", color = Color.Gray, fontSize = 13.sp)
                } else {
                    // 선택 가능한 태그 보드 목록을 세로로 스크롤 표시
                    LazyColumn(
                        Modifier.heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(tagBoards, key = { it.id }) { board ->
                            val checked = board.id in selectedIds
                            // 태그 체크박스와 이름을 가로로 배치
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (checked) Color(0xFF2B2C30) else Charcoal)
                                    .border(
                                        1.dp,
                                        if (checked) Lime else Color.White.copy(alpha = 0.12f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable(enabled = !saving) {
                                        selectedIds = if (checked) selectedIds - board.id else selectedIds + board.id
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    enabled = !saving,
                                    onCheckedChange = { isChecked ->
                                        selectedIds = if (isChecked) selectedIds + board.id else selectedIds - board.id
                                    }
                                )
                                Text(
                                    "#${board.name}",
                                    color = if (checked) Lime else Color.White,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving,
                onClick = {
                    saving = true
                    error = null
                    scope.launch {
                        try {
                            onSaveTags(selectedIds)
                            onDismiss()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = e.message ?: "태그를 저장하지 못했어요."
                        } finally {
                            saving = false
                        }
                    }
                }
            ) {
                Text(if (saving) "저장 중…" else "저장")
            }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = onDismiss) {
                Text("취소")
            }
        }
    )
}
