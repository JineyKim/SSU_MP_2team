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
import com.ssu.mp.justsnapit.data.HOME_BOARD_ID
import com.ssu.mp.justsnapit.ui.theme.Charcoal
import com.ssu.mp.justsnapit.ui.theme.Lime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
// 보드 목록 조회, 전환, 생성, 이름 수정 및 삭제 화면 표시
internal fun BoardManager(
    boards: List<Board>,
    activeBoardId: String,
    onSelect: (Board) -> Unit,
    onCreate: suspend (String) -> Unit,
    onRename: suspend (Board, String) -> Unit,
    onCountStickers: suspend (Board) -> Int,
    onDelete: suspend (Board, BoardDeleteAction) -> Unit,
    onClose: () -> Unit
) {
    var creating by remember { mutableStateOf(false) }
    var editingBoard by remember { mutableStateOf<Board?>(null) }
    var deletingBoard by remember { mutableStateOf<Board?>(null) }
    var deletingStickerCount by remember { mutableStateOf<Int?>(null) }
    var deleteStickersToo by remember { mutableStateOf(false) }
    var moveTargetBoardId by remember { mutableStateOf(HOME_BOARD_ID) }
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
                .heightIn(max = 540.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF161616))
                .border(1.5.dp, Lime.copy(alpha = 0.6f), RoundedCornerShape(28.dp))
                .clickable(enabled = false) {}
                .padding(20.dp)
        ) {
            // 상단 제목과 새 보드 생성 버튼 가로 배치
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
                    Text("+ 새 보드", color = Lime, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(12.dp))
            // 등록된 보드 목록을 세로로 스크롤 표시
            LazyColumn(
                Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(boards, key = { it.id }) { board ->
                    val selected = board.id == activeBoardId
                    // 개별 보드 선택 영역과 편집·삭제 버튼 가로 배치
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (selected) Color(0xFF232919) else Charcoal)
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) Lime else Color.White.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(18.dp)
                            )
                            .clickable(enabled = !submitting) { onSelect(board) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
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
                                    board.name,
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
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Lime)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            if (selected) {
                                Text("현재 보드", color = Color.LightGray, fontSize = 12.sp)
                            }
                        }
                        if (!board.isDefault) {
                            TextButton(
                                enabled = !submitting,
                                onClick = {
                                    draftName = board.name
                                    actionError = null
                                    editingBoard = board
                                }
                            ) {
                                Text("편집", color = Color.White, fontSize = 13.sp)
                            }
                            TextButton(
                                enabled = !submitting,
                                onClick = {
                                    actionError = null
                                    deleteStickersToo = false
                                    moveTargetBoardId = HOME_BOARD_ID
                                    deletingStickerCount = null
                                    deletingBoard = board
                                    scope.launch {
                                        deletingStickerCount = runCatching { onCountStickers(board) }.getOrDefault(0)
                                    }
                                }
                            ) {
                                Text("삭제", color = Color(0xFFFF9B9B), fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            // 하단 닫기 버튼 우측 정렬 배치
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(enabled = !submitting, onClick = onClose) {
                    Text("닫기", color = Color.LightGray)
                }
            }
        }
    }

    if (creating) {
        BoardNameDialog(
            title = "새 보드 만들기",
            confirmLabel = "생성",
            name = draftName,
            onNameChange = { draftName = it; actionError = null },
            saving = submitting,
            error = actionError,
            onConfirm = {
                val input = draftName.trim()
                if (input.isEmpty()) {
                    actionError = "보드 이름을 입력해주세요."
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
            title = "보드 이름 편집",
            confirmLabel = "저장",
            name = draftName,
            onNameChange = { draftName = it; actionError = null },
            saving = submitting,
            error = actionError,
            onConfirm = {
                val input = draftName.trim()
                if (input.isEmpty()) {
                    actionError = "보드 이름을 입력해주세요."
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
                        actionError = e.message ?: "보드 이름을 수정하지 못했어요."
                    } finally {
                        submitting = false
                    }
                }
            },
            onDismiss = { if (!submitting) editingBoard = null }
        )
    }

    deletingBoard?.let { target ->
        val destinations = remember(boards, target.id) { boards.filter { it.id != target.id } }
        val selectedTargetId = if (destinations.any { it.id == moveTargetBoardId }) {
            moveTargetBoardId
        } else {
            destinations.firstOrNull { it.id == HOME_BOARD_ID }?.id ?: destinations.firstOrNull()?.id ?: HOME_BOARD_ID
        }
        val stickerCount = deletingStickerCount
        AlertDialog(
            onDismissRequest = { if (!submitting) deletingBoard = null },
            title = { Text("보드 삭제") },
            text = {
                // 삭제 확인 안내, 스티커 처리 옵션 및 이동 대상 보드 선택 세로 배치
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        stickerCount == null -> Text("'${target.name}' 보드를 확인하는 중…")
                        stickerCount == 0 -> Text("'${target.name}' 보드를 삭제할까요?")
                        else -> {
                            Text("'${target.name}' 보드에 스티커 ${stickerCount}개가 있어요. 스티커를 어떻게 할까요?")
                            // 스티커 유지 및 이동 옵션 가로 배치
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = !submitting) { deleteStickersToo = false }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = !deleteStickersToo,
                                    onClick = { if (!submitting) deleteStickersToo = false }
                                )
                                Text("스티커 유지 (다른 보드로 이동)", fontSize = 14.sp)
                            }
                            if (!deleteStickersToo && destinations.isNotEmpty()) {
                                // 이동할 보드 목록을 세로로 스크롤 표시
                                LazyColumn(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 160.dp)
                                        .padding(start = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    items(destinations, key = { it.id }) { destination ->
                                        val isPicked = destination.id == selectedTargetId
                                        // 이동 대상 보드 선택 항목 가로 배치
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (isPicked) Color(0xFF232919) else Charcoal)
                                                .border(
                                                    width = if (isPicked) 1.5.dp else 1.dp,
                                                    color = if (isPicked) Lime else Color.White.copy(alpha = 0.12f),
                                                    shape = RoundedCornerShape(12.dp)
                                                )
                                                .clickable(enabled = !submitting) { moveTargetBoardId = destination.id }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                destination.name,
                                                color = if (isPicked) Lime else Color.White,
                                                fontSize = 14.sp,
                                                fontWeight = if (isPicked) FontWeight.SemiBold else FontWeight.Normal,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (destination.isDefault) {
                                                Text(
                                                    "기본",
                                                    color = Color.Black,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(Lime)
                                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            // 스티커 함께 삭제 옵션 가로 배치
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = !submitting) { deleteStickersToo = true }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = deleteStickersToo,
                                    onClick = { if (!submitting) deleteStickersToo = true }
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
                    enabled = !submitting && stickerCount != null,
                    onClick = {
                        val action = if (stickerCount != null && stickerCount > 0 && deleteStickersToo) {
                            BoardDeleteAction.DeleteStickers
                        } else {
                            BoardDeleteAction.MoveStickers(selectedTargetId)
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
// 보드 이름 입력과 저장 확인을 처리하는 공통 대화상자 표시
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
            // 보드 이름 입력란과 오류 안내 세로 배치
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = onNameChange,
                    enabled = !saving,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("보드 이름 입력") }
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
// 선택한 스티커를 다른 보드로 이동하는 대상 선택 대화상자 표시
internal fun MoveStickerDialog(
    stickerTitle: String,
    boards: List<Board>,
    activeBoardId: String,
    onMove: suspend (Board) -> Unit,
    onDismiss: () -> Unit
) {
    var moving by remember { mutableStateOf(false) }
    var moveError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val targets = remember(boards, activeBoardId) { boards.filter { it.id != activeBoardId } }

    AlertDialog(
        onDismissRequest = { if (!moving) onDismiss() },
        title = { Text("보드 이동") },
        text = {
            // 안내 문구와 이동 가능한 보드 목록을 세로로 배치
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("'$stickerTitle' 스티커를 이동할 보드를 선택하세요.", fontSize = 13.sp)
                if (targets.isEmpty()) {
                    Text(
                        "이동할 다른 보드가 없어요. 보드 관리에서 새 보드를 만들어보세요.",
                        color = Color.Gray,
                        fontSize = 13.sp
                    )
                } else {
                    // 이동 대상 보드 목록을 세로로 스크롤 표시
                    LazyColumn(
                        Modifier.heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(targets, key = { it.id }) { board ->
                            // 이동 대상 보드 항목을 가로로 배치
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Charcoal)
                                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                                    .clickable(enabled = !moving) {
                                        moving = true
                                        moveError = null
                                        scope.launch {
                                            try {
                                                onMove(board)
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (e: Exception) {
                                                moveError = e.message ?: "스티커를 이동하지 못했어요."
                                            } finally {
                                                moving = false
                                            }
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    board.name,
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (board.isDefault) {
                                    Text(
                                        "기본",
                                        color = Color.Black,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Lime)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                moveError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(enabled = !moving, onClick = onDismiss) {
                Text(if (moving) "이동 중…" else "닫기")
            }
        }
    )
}
