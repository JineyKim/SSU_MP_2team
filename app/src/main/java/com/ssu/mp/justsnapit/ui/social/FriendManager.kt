package com.ssu.mp.justsnapit.ui.social

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import com.ssu.mp.justsnapit.data.remote.ApiException
import com.ssu.mp.justsnapit.data.remote.BoardInvitesState
import com.ssu.mp.justsnapit.data.remote.FriendsState
import com.ssu.mp.justsnapit.data.remote.SearchUser
import com.ssu.mp.justsnapit.data.remote.SharedBoardMember
import com.ssu.mp.justsnapit.ui.theme.Charcoal
import com.ssu.mp.justsnapit.ui.theme.Lime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
// 닉네임 검색, 친구 요청 관리, 친구 목록 및 받은 보드 초대 관리 화면 표시
internal fun FriendManagerDialog(
    friendsState: FriendsState,
    invitesState: BoardInvitesState,
    loading: Boolean,
    initialTab: Int = 0,
    onSearch: suspend (String) -> List<SearchUser>,
    onSendRequest: suspend (String) -> String,
    onRespondRequest: suspend (String, Boolean) -> Unit,
    onRemoveFriend: suspend (String) -> Unit,
    onRespondInvite: suspend (String, Boolean) -> Unit,
    onRefresh: suspend () -> Unit,
    onClose: () -> Unit
) {
    var tab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<SearchUser>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val pendingInvites = remember(invitesState) { invitesState.incoming.filter { it.status == "pending" } }

    // 친구 관리 카드를 어두운 배경 위에 중앙 배치
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xCC000000))
            .clickable(enabled = !working) { onClose() }
            .safeDrawingPadding()
            .padding(18.dp),
        contentAlignment = Alignment.Center
    ) {
        // 제목, 탭 전환 및 본문 목록을 세로로 배치
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 580.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF161616))
                .border(1.5.dp, Lime.copy(alpha = 0.6f), RoundedCornerShape(28.dp))
                .clickable(enabled = false) {}
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 상단 제목과 새로고침·닫기 버튼 가로 배치
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("친구 관리", color = Lime, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Row {
                    TextButton(enabled = !working && !loading, onClick = {
                        scope.launch {
                            working = true
                            errorMessage = null
                            runCatching { onRefresh() }.onFailure { errorMessage = "목록을 새로고침하지 못했어요." }
                            working = false
                        }
                    }) { Text("새로고침", color = Lime, fontSize = 12.sp) }
                    TextButton(enabled = !working, onClick = onClose) {
                        Text("닫기", color = Color.LightGray, fontSize = 12.sp)
                    }
                }
            }

            // 친구 목록, 닉네임 추가, 받은 초대 탭을 가로로 배치
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SocialTab("친구 (${friendsState.friends.size})", tab == 0, Modifier.weight(1f)) { tab = 0 }
                SocialTab("친구 추가", tab == 1, Modifier.weight(1f)) { tab = 1 }
                val reqCount = friendsState.incoming.size + pendingInvites.size
                SocialTab("요청 ($reqCount)", tab == 2, Modifier.weight(1f)) { tab = 2 }
            }

            infoMessage?.let { Text(it, color = Lime, fontSize = 12.sp) }
            errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }

            if (loading) {
                // 로딩 표시를 중앙에 배치
                Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Lime)
                }
            } else {
                when (tab) {
                    0 -> {
                        if (friendsState.friends.isEmpty()) {
                            Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) {
                                Text("아직 등록된 친구가 없어요. 닉네임으로 친구를 추가해보세요.", color = Color.Gray, fontSize = 13.sp)
                            }
                        } else {
                            // 등록된 친구 목록을 세로로 스크롤 표시
                            LazyColumn(
                                Modifier.weight(1f, fill = false),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(friendsState.friends, key = { it.userId }) { friend ->
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Charcoal)
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(if (friend.online) Color(0xFF4ADE80) else Color.Gray)
                                            )
                                            Text(
                                                "@${friend.nickname}",
                                                color = Color.White,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                if (friend.online) "ON" else "OFF",
                                                color = if (friend.online) Color(0xFF4ADE80) else Color.Gray,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        TextButton(
                                            enabled = !working,
                                            onClick = {
                                                scope.launch {
                                                    working = true
                                                    errorMessage = null
                                                    infoMessage = null
                                                    try {
                                                        onRemoveFriend(friend.userId)
                                                        infoMessage = "@${friend.nickname} 님을 친구 목록에서 삭제했어요."
                                                    } catch (e: CancellationException) {
                                                        throw e
                                                    } catch (e: Exception) {
                                                        errorMessage = "친구를 삭제하지 못했어요."
                                                    } finally {
                                                        working = false
                                                    }
                                                }
                                            }
                                        ) {
                                            Text("삭제", color = Color(0xFFFF9B9B), fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    1 -> {
                        // 닉네임 검색 입력란과 검색 버튼을 가로로 배치
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it; errorMessage = null; infoMessage = null },
                                enabled = !working,
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                placeholder = { Text("친구 닉네임 검색") }
                            )
                            Button(
                                enabled = !working && searchQuery.trim().isNotEmpty(),
                                onClick = {
                                    scope.launch {
                                        working = true
                                        errorMessage = null
                                        infoMessage = null
                                        try {
                                            searchResults = onSearch(searchQuery.trim())
                                            searched = true
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            errorMessage = "검색하지 못했어요."
                                        } finally {
                                            working = false
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Color.Black)
                            ) {
                                Text("검색", fontWeight = FontWeight.Bold)
                            }
                        }
                        if (searched && searchResults.isEmpty()) {
                            Text("일치하는 닉네임이 없어요.", color = Color.Gray, fontSize = 13.sp)
                        } else {
                            // 검색 결과 사용자 목록을 세로로 스크롤 표시
                            LazyColumn(
                                Modifier.weight(1f, fill = false),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(searchResults, key = { it.id }) { user ->
                                    val alreadyFriend = friendsState.friends.any { it.userId == user.id }
                                    val alreadySent = friendsState.outgoing.any { it.userId == user.id }
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Charcoal)
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("@${user.nickname}", color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                        when {
                                            alreadyFriend -> Text("이미 친구", color = Color.LightGray, fontSize = 12.sp)
                                            alreadySent -> Text("요청 보냄", color = Lime, fontSize = 12.sp)
                                            else -> TextButton(
                                                enabled = !working,
                                                onClick = {
                                                    scope.launch {
                                                        working = true
                                                        errorMessage = null
                                                        infoMessage = null
                                                        try {
                                                            val status = onSendRequest(user.nickname)
                                                            infoMessage = if (status == "accepted") {
                                                                "@${user.nickname} 님과 친구가 되었어요!"
                                                            } else {
                                                                "@${user.nickname} 님에게 친구 요청을 보냈어요."
                                                            }
                                                        } catch (e: CancellationException) {
                                                            throw e
                                                        } catch (e: ApiException) {
                                                            errorMessage = e.detail ?: "요청을 보내지 못했어요."
                                                        } catch (e: Exception) {
                                                            errorMessage = "요청을 보내지 못했어요."
                                                        } finally {
                                                            working = false
                                                        }
                                                    }
                                                }
                                            ) {
                                                Text("요청", color = Lime, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        if (friendsState.incoming.isEmpty() && friendsState.outgoing.isEmpty() && pendingInvites.isEmpty()) {
                            Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) {
                                Text("대기 중인 친구 요청이나 보드 초대가 없어요.", color = Color.Gray, fontSize = 13.sp)
                            }
                        } else {
                            // 받은 친구 요청, 보낸 요청, 받은 보드 초대를 세로로 스크롤 표시
                            LazyColumn(
                                Modifier.weight(1f, fill = false),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (friendsState.incoming.isNotEmpty()) {
                                    item { Text("받은 친구 요청", color = Lime, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                    items(friendsState.incoming, key = { "in_${it.id}" }) { req ->
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(Charcoal)
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("@${req.nickname}", color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                            TextButton(enabled = !working, onClick = {
                                                scope.launch {
                                                    working = true
                                                    runCatching { onRespondRequest(req.id, true) }
                                                        .onSuccess { infoMessage = "@${req.nickname} 님과 친구가 되었어요!" }
                                                        .onFailure { errorMessage = "수락하지 못했어요." }
                                                    working = false
                                                }
                                            }) { Text("수락", color = Lime, fontSize = 12.sp) }
                                            TextButton(enabled = !working, onClick = {
                                                scope.launch {
                                                    working = true
                                                    runCatching { onRespondRequest(req.id, false) }
                                                        .onFailure { errorMessage = "거절하지 못했어요." }
                                                    working = false
                                                }
                                            }) { Text("거절", color = Color(0xFFFF9B9B), fontSize = 12.sp) }
                                        }
                                    }
                                }
                                if (pendingInvites.isNotEmpty()) {
                                    item { Text("받은 보드 초대", color = Lime, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                    items(pendingInvites, key = { "inv_${it.id}" }) { inv ->
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(Charcoal)
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(inv.boardName, color = Lime, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                                Text("@${inv.fromNickname} 님의 초대", color = Color.LightGray, fontSize = 12.sp)
                                            }
                                            TextButton(enabled = !working, onClick = {
                                                scope.launch {
                                                    working = true
                                                    runCatching { onRespondInvite(inv.id, true) }
                                                        .onSuccess { infoMessage = "'${inv.boardName}' 초대를 수락했어요." }
                                                        .onFailure { errorMessage = "초대를 수락하지 못했어요." }
                                                    working = false
                                                }
                                            }) { Text("수락", color = Lime, fontSize = 12.sp) }
                                            TextButton(enabled = !working, onClick = {
                                                scope.launch {
                                                    working = true
                                                    runCatching { onRespondInvite(inv.id, false) }
                                                        .onFailure { errorMessage = "초대를 거절하지 못했어요." }
                                                    working = false
                                                }
                                            }) { Text("거절", color = Color(0xFFFF9B9B), fontSize = 12.sp) }
                                        }
                                    }
                                }
                                if (friendsState.outgoing.isNotEmpty()) {
                                    item { Text("보낸 친구 요청", color = Color.LightGray, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                    items(friendsState.outgoing, key = { "out_${it.id}" }) { req ->
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(Charcoal)
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("@${req.nickname}", color = Color.White, fontSize = 14.sp)
                                            Text("수락 대기 중", color = Color.Gray, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
// 현재 보드를 친구에게 초대(공유)하고 참여·초대 중인 사용자를 관리하는 대화상자 표시
internal fun BoardInviteDialog(
    board: Board,
    friendsState: FriendsState,
    invitesState: BoardInvitesState,
    loading: Boolean,
    onSendInvite: suspend (toUserId: String, boardId: String, boardName: String) -> Unit,
    onRemoveInvite: suspend (inviteId: String) -> Unit,
    onOpenFriends: () -> Unit,
    onDismiss: () -> Unit
) {
    var workingId by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val boardLabel = if (board.isDefault) board.name else "#${board.name}"
    val sentForBoard = remember(invitesState, board.id) {
        invitesState.outgoing.filter { it.boardId == board.id && (it.status == "pending" || it.status == "accepted") }
    }

    AlertDialog(
        onDismissRequest = { if (workingId == null) onDismiss() },
        title = { Text("'$boardLabel' 보드 공유") },
        text = {
            // 초대·참여 사용자 관리와 친구 초대 목록을 세로로 배치
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("친구를 초대하거나 초대·참여 중인 사용자를 제거할 수 있어요.", color = Color.LightGray, fontSize = 12.sp)
                message?.let { Text(it, color = Lime, fontSize = 12.sp) }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                when {
                    loading -> {
                        Box(Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Lime)
                        }
                    }
                    friendsState.friends.isEmpty() && sentForBoard.isEmpty() -> {
                        Text("초대할 친구가 아직 없어요.", color = Color.Gray, fontSize = 13.sp)
                        TextButton(onClick = { onDismiss(); onOpenFriends() }) {
                            Text("친구 관리에서 친구 추가하기", color = Lime)
                        }
                    }
                    else -> {
                        // 참여·초대 중 사용자와 친구 초대 목록을 세로로 스크롤 표시
                        LazyColumn(
                            Modifier.heightIn(max = 260.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (sentForBoard.isNotEmpty()) {
                                item { Text("초대 / 참여 중", color = Lime, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                items(sentForBoard, key = { "member_${it.id}" }) { inv ->
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color(0xFF2B2C30))
                                            .border(1.dp, Lime.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text("@${inv.toNickname}", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                            Text(
                                                if (inv.status == "accepted") "참여 중" else "초대 대기 중",
                                                color = Lime,
                                                fontSize = 11.sp
                                            )
                                        }
                                        TextButton(
                                            enabled = workingId == null,
                                            onClick = {
                                                workingId = inv.id
                                                error = null
                                                message = null
                                                scope.launch {
                                                    try {
                                                        onRemoveInvite(inv.id)
                                                        message = "@${inv.toNickname} 님을 보드에서 제거했어요."
                                                    } catch (e: CancellationException) {
                                                        throw e
                                                    } catch (e: ApiException) {
                                                        error = e.detail ?: "제거하지 못했어요."
                                                    } catch (e: Exception) {
                                                        error = "제거하지 못했어요."
                                                    } finally {
                                                        workingId = null
                                                    }
                                                }
                                            }
                                        ) {
                                            Text(
                                                if (workingId == inv.id) "처리 중…" else if (inv.status == "accepted") "제거" else "취소",
                                                color = Color(0xFFFF9B9B),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                            val invitableFriends = friendsState.friends.filter { friend ->
                                sentForBoard.none { it.toUserId == friend.userId }
                            }
                            if (invitableFriends.isNotEmpty()) {
                                item { Text("친구 초대하기", color = Color.LightGray, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                items(invitableFriends, key = { it.userId }) { friend ->
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Charcoal)
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("@${friend.nickname}", color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                        TextButton(
                                            enabled = workingId == null,
                                            onClick = {
                                                workingId = friend.userId
                                                error = null
                                                message = null
                                                scope.launch {
                                                    try {
                                                        onSendInvite(friend.userId, board.id, boardLabel)
                                                        message = "@${friend.nickname} 님에게 보드 초대를 보냈어요."
                                                    } catch (e: CancellationException) {
                                                        throw e
                                                    } catch (e: ApiException) {
                                                        error = e.detail ?: "초대를 보내지 못했어요."
                                                    } catch (e: Exception) {
                                                        error = "초대를 보내지 못했어요."
                                                    } finally {
                                                        workingId = null
                                                    }
                                                }
                                            }
                                        ) {
                                            Text(
                                                if (workingId == friend.userId) "전송 중…" else "초대",
                                                color = Lime,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(enabled = workingId == null, onClick = onDismiss) {
                Text("닫기")
            }
        }
    )
}

@Composable
// 공유 보드에 참여 중인 사용자 목록을 Owner 최상단 고정으로 표시
internal fun SharedBoardMembersDialog(
    boardTitle: String,
    members: List<SharedBoardMember>,
    isCurrentUserOwner: Boolean,
    onRemoveMember: suspend (inviteId: String) -> Unit,
    onDismiss: () -> Unit
) {
    var removingId by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val ordered = remember(members) { members.sortedByDescending { it.isOwner } }

    AlertDialog(
        onDismissRequest = { if (removingId == null) onDismiss() },
        title = { Text("'$boardTitle' 참여자 (${ordered.size})") },
        text = {
            // Owner를 맨 위에 고정하고 참여 중인 친구 목록을 세로로 배치
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                LazyColumn(
                    Modifier.heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(ordered, key = { it.userId }) { member ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (member.isOwner) Color(0xFF2B2C30) else Charcoal)
                                .border(
                                    1.dp,
                                    if (member.isOwner) Lime.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.12f),
                                    RoundedCornerShape(14.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (member.online) Color(0xFF4ADE80) else Color.Gray)
                                )
                                Text(
                                    "@${member.nickname}",
                                    color = if (member.isOwner) Lime else Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = if (member.isOwner) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (member.isOwner) {
                                    Text(
                                        "Owner",
                                        color = Color.Black,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Lime)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    if (member.online) "ON" else "OFF",
                                    color = if (member.online) Color(0xFF4ADE80) else Color.Gray,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (isCurrentUserOwner && !member.isOwner && member.inviteId.isNotBlank()) {
                                TextButton(
                                    enabled = removingId == null,
                                    onClick = {
                                        removingId = member.inviteId
                                        error = null
                                        scope.launch {
                                            try {
                                                onRemoveMember(member.inviteId)
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (e: Exception) {
                                                error = "참여자를 제거하지 못했어요."
                                            } finally {
                                                removingId = null
                                            }
                                        }
                                    }
                                ) {
                                    Text(
                                        if (removingId == member.inviteId) "제거 중…" else "제거",
                                        color = Color(0xFFFF9B9B),
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(enabled = removingId == null, onClick = onDismiss) {
                Text("닫기")
            }
        }
    )
}

@Composable
// 친구 관리 상단 탭 버튼 표시
private fun SocialTab(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Lime else Charcoal)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) Color.Black else Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
