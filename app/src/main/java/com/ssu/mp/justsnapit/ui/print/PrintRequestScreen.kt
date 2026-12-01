package com.ssu.mp.justsnapit.ui.print

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ssu.mp.justsnapit.data.Board
import com.ssu.mp.justsnapit.data.PRINT_TARGET_BOARD
import com.ssu.mp.justsnapit.data.PRINT_TARGET_STICKERS
import com.ssu.mp.justsnapit.data.PrintRequest
import com.ssu.mp.justsnapit.data.PrintRequestDraft
import com.ssu.mp.justsnapit.data.Sticker
import com.ssu.mp.justsnapit.ui.theme.Charcoal
import com.ssu.mp.justsnapit.ui.theme.Lime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private data class PrintSizeChoice(val label: String, val detail: String) {
    // 저장 및 요약에 표시할 크기 문자열 생성
    val value: String get() = "$label ($detail)"
}

private val FinishOptions = listOf("유광", "무광", "투명")
private val SizeOptions = listOf(
    PrintSizeChoice("Small", "약 3cm"),
    PrintSizeChoice("Normal", "약 5cm"),
    PrintSizeChoice("Big", "약 8cm")
)

@Composable
// 출력 서비스 2단계 신청 작성과 신청 내역 조회 화면을 표시
internal fun PrintRequestScreen(
    boards: List<Board>,
    activeBoardId: String,
    allStickers: List<Sticker>,
    requests: List<PrintRequest>,
    onLoadBoardStickerIds: suspend (String) -> List<String>,
    onSubmit: suspend (PrintRequestDraft) -> PrintRequest,
    onDeleteRequest: suspend (String) -> Unit,
    onClose: () -> Unit
) {
    var showHistory by remember { mutableStateOf(false) }
    var step by remember { mutableIntStateOf(1) }
    var targetType by remember { mutableStateOf(PRINT_TARGET_BOARD) }
    var selectedBoardId by remember(activeBoardId) { mutableStateOf(activeBoardId) }
    var stickerFilterBoardId by remember(activeBoardId) { mutableStateOf(activeBoardId) }
    var boardStickerIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var filteredBoardStickerIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var loadingBoardIds by remember { mutableStateOf(false) }
    var loadingFilteredStickers by remember { mutableStateOf(false) }
    var selectedStickerIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var finish by remember { mutableStateOf(FinishOptions[1]) }
    var sizeOption by remember { mutableStateOf(SizeOptions[1].value) }
    var quantity by remember { mutableIntStateOf(1) }
    var recipientName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
    var completedRequest by remember { mutableStateOf<PrintRequest?>(null) }
    var deletingRequest by remember { mutableStateOf<PrintRequest?>(null) }
    val scope = rememberCoroutineScope()

    val selectedBoard = remember(boards, selectedBoardId) {
        boards.firstOrNull { it.id == selectedBoardId } ?: boards.firstOrNull()
    }
    val stickerFilterBoard = remember(boards, stickerFilterBoardId) {
        boards.firstOrNull { it.id == stickerFilterBoardId } ?: boards.firstOrNull()
    }
    val visibleStickers = remember(allStickers, filteredBoardStickerIds) {
        allStickers.filter { it.id in filteredBoardStickerIds }
    }

    LaunchedEffect(selectedBoard?.id, targetType) {
        val boardId = selectedBoard?.id ?: return@LaunchedEffect
        if (targetType == PRINT_TARGET_BOARD) {
            loadingBoardIds = true
            boardStickerIds = runCatching { onLoadBoardStickerIds(boardId) }.getOrDefault(emptyList())
            loadingBoardIds = false
        }
    }

    LaunchedEffect(stickerFilterBoard?.id, targetType) {
        val boardId = stickerFilterBoard?.id ?: return@LaunchedEffect
        if (targetType == PRINT_TARGET_STICKERS) {
            loadingFilteredStickers = true
            filteredBoardStickerIds = runCatching { onLoadBoardStickerIds(boardId).toSet() }.getOrDefault(emptySet())
            loadingFilteredStickers = false
        }
    }

    BackHandler(!showHistory && step == 2 && !submitting) {
        step = 1
        formError = null
    }

    // 출력 신청 전체 화면을 검정 배경 위에 배치
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xF0000000))
            .safeDrawingPadding()
            .padding(16.dp)
    ) {
        // 상단 제목, 탭 전환 및 본문을 세로로 배치
        Column(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF141414))
                .border(1.5.dp, Lime.copy(alpha = 0.55f), RoundedCornerShape(28.dp))
                .padding(18.dp)
        ) {
            // 상단 제목과 닫기 버튼을 가로로 배치
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("출력 서비스 신청", color = Lime, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                TextButton(enabled = !submitting, onClick = onClose) {
                    Text("닫기", color = Color.LightGray)
                }
            }
            // 신청 작성 탭과 신청 내역 탭을 가로로 배치
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TabChip(
                    label = "신청하기",
                    selected = !showHistory,
                    modifier = Modifier.weight(1f),
                    onClick = { showHistory = false }
                )
                TabChip(
                    label = "신청 내역 (${requests.size})",
                    selected = showHistory,
                    modifier = Modifier.weight(1f),
                    onClick = { showHistory = true }
                )
            }

            if (showHistory) {
                PrintHistoryList(
                    requests = requests,
                    onDeleteClick = { deletingRequest = it },
                    modifier = Modifier.weight(1f)
                )
            } else if (step == 1) {
                // 1단계: 출력 대상, 옵션 및 수량 선택 영역을 세로로 스크롤 배치
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    SectionLabel("1. 출력 대상 선택")
                    // 보드 전체 출력과 개별 스티커 선택 버튼을 가로로 배치
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChoiceChip(
                            label = "보드 전체",
                            selected = targetType == PRINT_TARGET_BOARD,
                            modifier = Modifier.weight(1f),
                            onClick = { targetType = PRINT_TARGET_BOARD; formError = null }
                        )
                        ChoiceChip(
                            label = "개별 스티커",
                            selected = targetType == PRINT_TARGET_STICKERS,
                            modifier = Modifier.weight(1f),
                            onClick = { targetType = PRINT_TARGET_STICKERS; formError = null }
                        )
                    }

                    if (targetType == PRINT_TARGET_BOARD) {
                        // 출력할 보드 선택 목록을 세로로 배치
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            boards.forEach { board ->
                                val isPicked = board.id == selectedBoard?.id
                                val boardTitle = if (board.isDefault) board.name else "#${board.name}"
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (isPicked) Color(0xFF232919) else Charcoal)
                                        .border(
                                            1.dp,
                                            if (isPicked) Lime else Color.White.copy(alpha = 0.12f),
                                            RoundedCornerShape(14.dp)
                                        )
                                        .clickable { selectedBoardId = board.id; formError = null }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        boardTitle,
                                        color = if (isPicked) Lime else Color.White,
                                        fontWeight = if (isPicked) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isPicked) {
                                        Text(
                                            if (loadingBoardIds) "확인 중…" else "스티커 ${boardStickerIds.size}개",
                                            color = Color.LightGray,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // 보드별로 스티커를 필터링할 보드 칩을 가로로 스크롤 배치
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(boards, key = { it.id }) { board ->
                                val picked = board.id == stickerFilterBoard?.id
                                val label = if (board.isDefault) board.name else "#${board.name}"
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (picked) Lime else Charcoal)
                                        .border(
                                            1.dp,
                                            if (picked) Lime else Color.White.copy(alpha = 0.14f),
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable { stickerFilterBoardId = board.id }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        label,
                                        color = if (picked) Color.Black else Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                        Text(
                            "총 ${selectedStickerIds.size}개 선택됨 (눌러서 선택/해제)",
                            color = Lime,
                            fontSize = 12.sp
                        )
                        when {
                            loadingFilteredStickers -> {
                                Text("보드 스티커를 불러오는 중…", color = Color.Gray, fontSize = 13.sp)
                            }
                            visibleStickers.isEmpty() -> {
                                Text("이 보드에 스티커가 없어요.", color = Color.Gray, fontSize = 13.sp)
                            }
                            else -> {
                                // 선택한 보드에 속한 스티커 목록을 세로로 배치
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    visibleStickers.forEach { sticker ->
                                        val checked = sticker.id in selectedStickerIds
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(if (checked) Color(0xFF232919) else Charcoal)
                                                .border(
                                                    1.dp,
                                                    if (checked) Lime else Color.White.copy(alpha = 0.12f),
                                                    RoundedCornerShape(14.dp)
                                                )
                                                .clickable {
                                                    selectedStickerIds = if (checked) {
                                                        selectedStickerIds - sticker.id
                                                    } else {
                                                        selectedStickerIds + sticker.id
                                                    }
                                                    formError = null
                                                }
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Checkbox(
                                                checked = checked,
                                                onCheckedChange = { isChecked ->
                                                    selectedStickerIds = if (isChecked) {
                                                        selectedStickerIds + sticker.id
                                                    } else {
                                                        selectedStickerIds - sticker.id
                                                    }
                                                    formError = null
                                                }
                                            )
                                            Image(
                                                bitmap = sticker.bitmap.asImageBitmap(),
                                                contentDescription = sticker.title,
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(Color.Black.copy(alpha = 0.4f))
                                                    .padding(4.dp),
                                                contentScale = ContentScale.Fit
                                            )
                                            Text(
                                                sticker.title,
                                                color = if (checked) Lime else Color.White,
                                                fontSize = 14.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SectionLabel("2. 용지·마감 및 크기")
                    // 용지 마감 선택 버튼을 가로로 배치
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FinishOptions.forEach { option ->
                            ChoiceChip(
                                label = option,
                                selected = finish == option,
                                modifier = Modifier.weight(1f),
                                onClick = { finish = option }
                            )
                        }
                    }
                    // 출력 크기 선택 버튼을 가로로 배치
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SizeOptions.forEach { option ->
                            ChoiceChip(
                                label = option.label,
                                subLabel = option.detail,
                                selected = sizeOption == option.value,
                                modifier = Modifier.weight(1f),
                                onClick = { sizeOption = option.value }
                            )
                        }
                    }
                    // 수량 조절 영역을 가로로 배치
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Charcoal)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("수량", color = Color.White, fontSize = 14.sp)
                        // 수량 감소·표시·증가 버튼을 가로로 배치
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(enabled = quantity > 1, onClick = { quantity-- }) {
                                Text("−", color = Lime, fontSize = 18.sp)
                            }
                            Text("${quantity}부", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            TextButton(enabled = quantity < 99, onClick = { quantity++ }) {
                                Text("+", color = Lime, fontSize = 18.sp)
                            }
                        }
                    }

                    formError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                    }
                    Button(
                        enabled = !loadingBoardIds && !loadingFilteredStickers,
                        onClick = {
                            val ids = if (targetType == PRINT_TARGET_BOARD) boardStickerIds else selectedStickerIds.toList()
                            if (ids.isEmpty()) {
                                formError = if (targetType == PRINT_TARGET_BOARD) {
                                    "선택한 보드에 스티커가 없어요."
                                } else {
                                    "출력할 스티커를 1개 이상 선택해주세요."
                                }
                                return@Button
                            }
                            formError = null
                            step = 2
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("다음", fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(8.dp))
                }
            } else {
                val summaryTarget = if (targetType == PRINT_TARGET_BOARD) {
                    val boardTitle = selectedBoard?.let { if (it.isDefault) it.name else "#${it.name}" } ?: ""
                    "$boardTitle 전체 · ${boardStickerIds.size}개"
                } else {
                    "개별 스티커 · ${selectedStickerIds.size}개"
                }
                // 2단계: 선택 요약과 신청자 정보 입력 영역을 세로로 스크롤 배치
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1단계에서 선택한 대상과 옵션을 요약 카드로 표시
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Charcoal)
                            .border(1.dp, Lime.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("선택한 출력 정보", color = Lime, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(summaryTarget, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("$finish · $sizeOption · ${quantity}부", color = Color.LightGray, fontSize = 13.sp)
                    }

                    SectionLabel("신청자 정보 입력")
                    OutlinedTextField(
                        value = recipientName,
                        onValueChange = { recipientName = it; formError = null },
                        enabled = !submitting,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("받으시는분 성함") }
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it; formError = null },
                        enabled = !submitting,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("전화번호") },
                        placeholder = { Text("010-0000-0000") }
                    )
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it; formError = null },
                        enabled = !submitting,
                        singleLine = false,
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("주소") }
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        enabled = !submitting,
                        singleLine = false,
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("요청사항 (선택)") }
                    )
                    Text(
                        "실제 결제·제작·배송 없이 출력 신청 접수 단계까지만 저장됩니다.",
                        color = Color.Gray,
                        fontSize = 12.sp
                    )
                    formError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                    }
                    // 이전 단계 복귀 버튼과 출력 신청 버튼을 가로로 배치
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            enabled = !submitting,
                            onClick = { step = 1; formError = null },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("이전", color = Color.White)
                        }
                        Button(
                            enabled = !submitting,
                            onClick = {
                                val ids = if (targetType == PRINT_TARGET_BOARD) boardStickerIds else selectedStickerIds.toList()
                                if (recipientName.isBlank() || phone.isBlank() || address.isBlank()) {
                                    formError = "받으시는분 성함, 전화번호, 주소를 모두 입력해주세요."
                                    return@Button
                                }
                                val targetBoard = selectedBoard
                                val draft = PrintRequestDraft(
                                    targetType = targetType,
                                    boardId = if (targetType == PRINT_TARGET_BOARD) (targetBoard?.id ?: "") else "",
                                    boardName = if (targetType == PRINT_TARGET_BOARD) {
                                        targetBoard?.let { if (it.isDefault) it.name else "#${it.name}" } ?: ""
                                    } else {
                                        "개별 스티커"
                                    },
                                    stickerIds = ids,
                                    finish = finish,
                                    sizeOption = sizeOption,
                                    quantity = quantity,
                                    recipientName = recipientName,
                                    phone = phone,
                                    address = address,
                                    note = note
                                )
                                submitting = true
                                formError = null
                                scope.launch {
                                    try {
                                        val saved = onSubmit(draft)
                                        completedRequest = saved
                                        note = ""
                                        selectedStickerIds = emptySet()
                                        step = 1
                                        showHistory = true
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        formError = e.message ?: "출력 신청을 저장하지 못했어요."
                                    } finally {
                                        submitting = false
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Color.Black),
                            modifier = Modifier.weight(2f).height(48.dp)
                        ) {
                            Text(
                                if (submitting) "신청 접수 중…" else "출력 신청하기",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }

    completedRequest?.let { saved ->
        AlertDialog(
            onDismissRequest = { completedRequest = null },
            title = { Text("출력 신청 완료") },
            text = {
                // 신청 완료 요약 정보를 세로로 배치
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("출력 신청이 정상적으로 접수되었어요.")
                    Text(
                        "대상: ${saved.boardName} (${saved.stickerCount}개)",
                        color = Lime,
                        fontSize = 13.sp
                    )
                    Text(
                        "옵션: ${saved.finish} · ${saved.sizeOption} · ${saved.quantity}부",
                        fontSize = 13.sp
                    )
                    Text("받으시는분: ${saved.recipientName} (${saved.phone})", fontSize = 13.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { completedRequest = null }) { Text("확인") }
            }
        )
    }

    deletingRequest?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!submitting) deletingRequest = null },
            title = { Text("신청 내역 삭제") },
            text = { Text("'${target.boardName}' 출력 신청 내역을 삭제할까요?") },
            confirmButton = {
                TextButton(
                    enabled = !submitting,
                    onClick = {
                        submitting = true
                        scope.launch {
                            try {
                                onDeleteRequest(target.id)
                                deletingRequest = null
                            } finally {
                                submitting = false
                            }
                        }
                    }
                ) {
                    Text("삭제", color = Color(0xFFFF9B9B))
                }
            },
            dismissButton = {
                TextButton(enabled = !submitting, onClick = { deletingRequest = null }) {
                    Text("취소")
                }
            }
        )
    }
}

@Composable
// 저장된 출력 신청 내역 목록을 최신순으로 표시
private fun PrintHistoryList(
    requests: List<PrintRequest>,
    onDeleteClick: (PrintRequest) -> Unit,
    modifier: Modifier = Modifier
) {
    if (requests.isEmpty()) {
        // 신청 내역이 없을 때 중앙 안내 문구 표시
        Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text("아직 접수된 출력 신청이 없어요.", color = Color.Gray, fontSize = 14.sp)
        }
        return
    }
    val formatter = remember {
        SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.getDefault()).apply {
            timeZone = TimeZone.getDefault()
        }
    }
    // 신청 내역 카드를 세로로 스크롤 표시
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(requests, key = { it.id }) { item ->
            // 개별 출력 신청 카드 정보를 세로로 배치
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Charcoal)
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // 상태 배지, 신청 시각 및 삭제 버튼을 가로로 배치
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            item.status,
                            color = Color.Black,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Lime)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                        Text(
                            formatter.format(Date(item.createdAt)),
                            color = Color.LightGray,
                            fontSize = 12.sp
                        )
                    }
                    TextButton(
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        onClick = { onDeleteClick(item) }
                    ) {
                        Text("삭제", color = Color(0xFFFF9B9B), fontSize = 12.sp)
                    }
                }
                Text(
                    "${item.boardName} · 스티커 ${item.stickerCount}개",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
                Text(
                    "${item.finish} · ${item.sizeOption} · ${item.quantity}부",
                    color = Lime,
                    fontSize = 13.sp
                )
                Text(
                    "${item.recipientName} / ${item.phone}",
                    color = Color.LightGray,
                    fontSize = 12.sp
                )
                Text(item.address, color = Color.Gray, fontSize = 12.sp)
                if (item.note.isNotBlank()) {
                    Text("요청사항: ${item.note}", color = Color.Gray, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
// 신청 양식 섹션 제목 표시
private fun SectionLabel(text: String) {
    Text(text, color = Lime, fontSize = 14.sp, fontWeight = FontWeight.Bold)
}

@Composable
// 신청하기와 신청 내역 상단 전환 버튼 표시
private fun TabChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    // 탭 선택 상태에 따라 배경과 테두리 강조 표시
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) Lime else Charcoal)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) Color.Black else Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
// 출력 대상·마감·크기 선택용 칩 버튼 표시
private fun ChoiceChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    subLabel: String? = null,
    onClick: () -> Unit
) {
    // 선택 여부에 따라 테두리와 배경색 전환
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Color(0xFF232919) else Charcoal)
            .border(
                1.dp,
                if (selected) Lime else Color.White.copy(alpha = 0.14f),
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            label,
            color = if (selected) Lime else Color.White,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
        subLabel?.let {
            Text(
                it,
                color = if (selected) Lime.copy(alpha = 0.85f) else Color.LightGray,
                fontSize = 11.sp
            )
        }
    }
}
