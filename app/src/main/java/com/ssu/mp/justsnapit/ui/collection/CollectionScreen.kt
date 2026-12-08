package com.ssu.mp.justsnapit.ui.collection

import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.*
import com.ssu.mp.justsnapit.ui.theme.Lime
import com.ssu.mp.justsnapit.ui.theme.Charcoal
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.ssu.mp.justsnapit.data.Board
import com.ssu.mp.justsnapit.data.Sticker
import com.ssu.mp.justsnapit.data.StickerPlacement
import com.ssu.mp.justsnapit.data.remote.SharedBoardMember
import com.ssu.mp.justsnapit.ui.board.BoardBackgroundLayer
import com.ssu.mp.justsnapit.ui.board.isLightBoardBackground
import com.ssu.mp.justsnapit.ui.components.RoundButton
import com.ssu.mp.justsnapit.ui.components.SnapIcon

@OptIn(ExperimentalFoundationApi::class)
@Composable
// 현재 보드 배경, 상단 계정·관리·핀·보기·공유 버튼, 공유 참여자 버튼 및 스티커 목록을 표시
internal fun CollectionScreen(
    board: Board?,
    boardKey: String?,
    boardBackgroundBitmap: Bitmap?,
    stickers: List<Sticker>,
    sharedMembers: List<SharedBoardMember>,
    friendBadges: Map<String, String>,
    pinMode: Boolean,
    selectedPinnedId: String?,
    grid: Boolean,
    loaded: Boolean,
    accountLabel: String,
    accountOnline: Boolean,
    accountEnabled: Boolean,
    onAccountClick: () -> Unit,
    onShowMembers: () -> Unit,
    onManageBoards: () -> Unit,
    onTogglePinMode: () -> Unit,
    onShareBoard: () -> Unit,
    onAdd: () -> Unit,
    onToggleGrid: () -> Unit,
    onSelect: (Sticker) -> Unit,
    onEditTags: (Sticker) -> Unit,
    onTogglePin: (Sticker, Float, Float) -> Unit,
    onSelectPinned: (String?) -> Unit,
    onPlacementChange: (Sticker, StickerPlacement, Boolean) -> Unit,
    onBringToFront: (Sticker) -> Unit,
    onSendToBack: (Sticker) -> Unit,
    modifier: Modifier = Modifier
) {
    val lightBackground = isLightBoardBackground(board, boardBackgroundBitmap != null)
    // 상단 메뉴와 보드 스티커 영역을 세로로 배치
    Column(modifier) {
        // 상단에 앱 이름·보드·로그인 정보와 보드 관리·핀·보기 전환·공유 버튼을 컴팩트하게 가로 배치
        Row(
            Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 앱 제목과 현재 보드·로그인 상태를 세로로 간결하게 표시
            Column(Modifier.weight(1f)) {
                Text(
                    "Just Snap It!",
                    color = Lime,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { onManageBoards() }
                )
                // 현재 보드 이름과 로그인 상태 배지를 가로로 배치
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    board?.let {
                        Text(
                            if (it.isDefault) it.name else "#${it.name}",
                            color = Color.LightGray,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { onManageBoards() }
                        )
                    }
                    Text("·", color = Color.Gray, fontSize = 12.sp)
                    Text(
                        accountLabel,
                        color = if (accountOnline) Lime else Color.Gray,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(enabled = accountEnabled) { onAccountClick() }
                    )
                }
            }
            RoundButton("▤", "보드 관리", size = 38, onClick = onManageBoards)
            // 상단 원형 버튼 사이의 간격을 확보
            Spacer(Modifier.width(5.dp))
            RoundButton("📍", "핀 고정", size = 38, accent = pinMode, onClick = onTogglePinMode)
            // 핀 버튼과 보기 전환 버튼 사이에 간격 추가
            Spacer(Modifier.width(5.dp))
            RoundButton(if (grid) "◉" else "⊞", "보기 전환", size = 38, onClick = { onToggleGrid() })
            // 보기 전환 버튼과 보드 공유 버튼 사이에 간격 추가
            Spacer(Modifier.width(5.dp))
            RoundButton("↗", "보드 공유", size = 38, onClick = onShareBoard)
        }
        // 보드 배경 위에 스티커 본문과 빈 보드 안내를 겹쳐 표시
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
        ) {
            BoardBackgroundLayer(
                board = board,
                photoBitmap = boardBackgroundBitmap,
                modifier = Modifier.fillMaxSize()
            )
            when {
                // 스티커를 한 줄에 세 개씩 배치하고 세로로 스크롤 지원
                grid -> LazyVerticalGrid(GridCells.Fixed(3), contentPadding = PaddingValues(8.dp)) {
                    items(stickers, key = { it.id }) { item ->
                        Image(
                            item.bitmap.asImageBitmap(),
                            item.title,
                            Modifier
                                .padding(8.dp)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(20.dp))
                                .background(Charcoal.copy(alpha = 0.85f))
                                .combinedClickable(
                                    onClick = { onSelect(item) },
                                    onLongClick = { onEditTags(item) }
                                )
                                .padding(8.dp)
                        )
                    }
                }
                else -> key(boardKey ?: board?.id) {
                    StickerJar(
                        stickers = stickers,
                        friendBadges = friendBadges,
                        pinMode = pinMode,
                        selectedPinnedId = selectedPinnedId,
                        onSelect = onSelect,
                        onEditTags = onEditTags,
                        onTogglePin = onTogglePin,
                        onSelectPinned = onSelectPinned,
                        onPlacementChange = onPlacementChange,
                        onBringToFront = onBringToFront,
                        onSendToBack = onSendToBack,
                        onExitPinMode = onTogglePinMode
                    )
                }
            }
            // 공유 보드일 때 보드 내부 좌측 상단에 참여자 수와 온라인 인원 표시 버튼 배치
            if (sharedMembers.size > 1 && !pinMode) {
                val onlineCount = sharedMembers.count { it.online }
                Row(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Charcoal.copy(alpha = 0.88f))
                        .border(1.dp, Lime.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                        .clickable(onClick = onShowMembers)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SnapIcon("👥", Lime, 16)
                    Text(
                        "${sharedMembers.size}",
                        color = Lime,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Box(
                        Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (onlineCount > 0) Color(0xFF4ADE80) else Color.Gray)
                    )
                    Text(
                        "$onlineCount ON",
                        color = if (onlineCount > 0) Color(0xFF4ADE80) else Color.LightGray,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            // 보드가 비어 있으면 안내 문구와 첫 스티커 추가 버튼을 중앙에 세로로 배치
            if (stickers.isEmpty() && loaded) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "Your little collection",
                    color = if (lightBackground) Charcoal else Lime,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold
                )
                // 제목과 설명 사이에 세로 여백 추가
                Spacer(Modifier.height(10.dp))
                Text(
                    "좋아하는 순간을 쏙 담아보세요",
                    color = if (lightBackground) Color(0xFF555555) else Color.Gray,
                    fontSize = 13.sp
                )
                TextButton(onClick = { onAdd() }) {
                    Text("첫 스티커 만들기 +", color = if (lightBackground) Charcoal else Lime)
                }
            }
        }
    }
}
