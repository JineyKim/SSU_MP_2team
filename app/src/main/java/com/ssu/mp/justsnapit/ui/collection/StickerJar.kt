package com.ssu.mp.justsnapit.ui.collection

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.ssu.mp.justsnapit.data.Sticker
import com.ssu.mp.justsnapit.data.StickerPlacement
import com.ssu.mp.justsnapit.physics.StickerPhysics
import com.ssu.mp.justsnapit.ui.components.SnapIcon
import com.ssu.mp.justsnapit.ui.theme.Charcoal
import com.ssu.mp.justsnapit.ui.theme.Lime
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

@Composable
// 보드 영역에 스티커를 표시하고 물리 낙하, 핀 고정·해제, 배치 변형 및 태그 편집 호출을 처리
internal fun StickerJar(
    stickers: List<Sticker>,
    pinMode: Boolean,
    selectedPinnedId: String?,
    onSelect: (Sticker) -> Unit,
    onEditTags: (Sticker) -> Unit,
    onTogglePin: (Sticker, Float, Float) -> Unit,
    onSelectPinned: (String?) -> Unit,
    onPlacementChange: (Sticker, StickerPlacement, Boolean) -> Unit,
    onBringToFront: (Sticker) -> Unit,
    onSendToBack: (Sticker) -> Unit,
    onExitPinMode: () -> Unit
) {
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnEditTags by rememberUpdatedState(onEditTags)
    val currentOnTogglePin by rememberUpdatedState(onTogglePin)
    val currentOnSelectPinned by rememberUpdatedState(onSelectPinned)
    val currentOnPlacementChange by rememberUpdatedState(onPlacementChange)
    var bounds by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val size = with(density) { 112.dp.toPx() }
    val editingSticker = remember(stickers, pinMode, selectedPinnedId) {
        if (!pinMode) null else stickers.firstOrNull { it.id == selectedPinnedId && it.placement.fixed }
    }

    // 스티커를 좌표에 따라 자유롭게 배치하고 영역 크기를 물리·상대 좌표 계산에 사용
    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { bounds = it }
    ) {
        stickers.forEachIndexed { index, sticker ->
            key(sticker.id) {
                // 터치 시 메모와 배치 정보가 반영된 최신 스티커 객체 참조
                val currentSticker by rememberUpdatedState(sticker)
                val isFixed = sticker.placement.fixed
                val isSelectedPinned = pinMode && isFixed && selectedPinnedId == sticker.id

                if (isFixed) {
                    val maxX = (bounds.width - size).coerceAtLeast(1f)
                    val maxY = (bounds.height - size).coerceAtLeast(1f)
                    val pxX = (bounds.width - size).coerceAtLeast(0f) * sticker.placement.x
                    val pxY = (bounds.height - size).coerceAtLeast(0f) * sticker.placement.y

                    // 고정 스티커 이미지와 핀 모드 배지를 겹쳐 배치
                    Box(
                        Modifier
                            .zIndex(sticker.placement.zIndex.toFloat() + if (isSelectedPinned) 1000f else 0f)
                            .size(112.dp)
                            .graphicsLayer {
                                translationX = pxX
                                translationY = pxY
                                scaleX = sticker.placement.scale
                                scaleY = sticker.placement.scale
                                rotationZ = sticker.placement.rotation
                            }
                            .then(
                                if (isSelectedPinned) {
                                    Modifier.border(2.dp, Lime, RoundedCornerShape(14.dp))
                                } else {
                                    Modifier
                                }
                            )
                            .pointerInput(sticker.id, pinMode) {
                                detectTapGestures(
                                    onTap = {
                                        if (pinMode) {
                                            currentOnTogglePin(
                                                currentSticker,
                                                currentSticker.placement.x,
                                                currentSticker.placement.y
                                            )
                                        } else {
                                            currentOnSelect(currentSticker)
                                        }
                                    },
                                    onLongPress = {
                                        if (!pinMode) currentOnEditTags(currentSticker)
                                    }
                                )
                            }
                            .pointerInput(sticker.id, bounds, pinMode) {
                                if (pinMode) {
                                    detectTransformGestures { _, pan, zoom, rotation ->
                                        currentOnSelectPinned(currentSticker.id)
                                        val p = currentSticker.placement
                                        val next = p.copy(
                                            x = (p.x + pan.x / maxX).coerceIn(0f, 1f),
                                            y = (p.y + pan.y / maxY).coerceIn(0f, 1f),
                                            scale = (p.scale * zoom).coerceIn(0.45f, 2.6f),
                                            rotation = (p.rotation + rotation) % 360f
                                        )
                                        currentOnPlacementChange(currentSticker, next, true)
                                    }
                                }
                            }
                    ) {
                        Image(
                            bitmap = sticker.bitmap.asImageBitmap(),
                            contentDescription = sticker.title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                        // 핀 모드에서는 고정된 스티커 상단에 핀 표시 배지 노출
                        if (pinMode) {
                            Box(
                                Modifier
                                    .align(Alignment.TopCenter)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(Lime)
                                    .border(1.dp, Color.Black, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                SnapIcon("📍", Color.Black, 13)
                            }
                        }
                    }
                } else {
                    val body = remember { StickerPhysics() }
                    LaunchedEffect(bounds) {
                        if (bounds.width == 0) return@LaunchedEffect
                        body.place(bounds.width.toFloat(), size, index)
                        var last = 0L
                        while (true) {
                            if (body.dragging || body.isResting(bounds.height.toFloat(), size)) {
                                last = 0L
                                delay(50.milliseconds)
                                continue
                            }
                            withFrameNanos { now ->
                                val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.032f)
                                last = now
                                body.update(dt, bounds.width.toFloat(), bounds.height.toFloat(), size)
                            }
                        }
                    }
                    Image(
                        bitmap = sticker.bitmap.asImageBitmap(),
                        contentDescription = sticker.title,
                        modifier = Modifier
                            .zIndex(sticker.placement.zIndex.toFloat())
                            .size(112.dp)
                            .graphicsLayer {
                                translationX = body.x
                                translationY = body.y
                                rotationZ = body.angle
                            }
                            .pointerInput(sticker.id, bounds, pinMode) {
                                detectTapGestures(
                                    onTap = {
                                        if (pinMode) {
                                            val relX = if (bounds.width > size) (body.x / (bounds.width - size)).coerceIn(0f, 1f) else 0.5f
                                            val relY = if (bounds.height > size) (body.y / (bounds.height - size)).coerceIn(0f, 1f) else 0.5f
                                            currentOnTogglePin(currentSticker, relX, relY)
                                        } else {
                                            currentOnSelect(currentSticker)
                                        }
                                    },
                                    onLongPress = {
                                        if (!pinMode) currentOnEditTags(currentSticker)
                                    }
                                )
                            }
                            .pointerInput(sticker.id, bounds) {
                                detectDragGestures(
                                    onDragStart = { body.startDrag() },
                                    onDragEnd = { body.endDrag() },
                                    onDragCancel = { body.endDrag() }
                                ) { change, delta ->
                                    change.consume()
                                    body.dragBy(delta.x, delta.y, bounds.width.toFloat(), bounds.height.toFloat(), size)
                                }
                            },
                        contentScale = ContentScale.Fit
                    )
                }
            }
        }

        // 핀 모드가 켜져 있을 때 상단 안내 배너 표시
        if (pinMode) {
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(10.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Charcoal.copy(alpha = 0.92f))
                    .border(1.dp, Lime.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .zIndex(2000f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "핀 모드 · 스티커를 눌러 고정/해제, 드래그·두 손가락으로 조절",
                    color = Lime,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    onClick = onExitPinMode
                ) {
                    Text("완료", color = Lime, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 핀 모드에서 고정된 스티커를 선택했을 때 하단에 크기·회전·겹침 순서 조절 막대 표시
        editingSticker?.let { target ->
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(10.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Charcoal.copy(alpha = 0.94f))
                    .border(1.dp, Lime.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .zIndex(2000f),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(contentPadding = PaddingValues(horizontal = 6.dp), onClick = {
                    val p = target.placement
                    onPlacementChange(target, p.copy(scale = (p.scale - 0.15f).coerceIn(0.45f, 2.6f)), true)
                }) { Text("작게", color = Color.White, fontSize = 12.sp) }
                TextButton(contentPadding = PaddingValues(horizontal = 6.dp), onClick = {
                    val p = target.placement
                    onPlacementChange(target, p.copy(scale = (p.scale + 0.15f).coerceIn(0.45f, 2.6f)), true)
                }) { Text("크게", color = Color.White, fontSize = 12.sp) }
                TextButton(contentPadding = PaddingValues(horizontal = 6.dp), onClick = {
                    val p = target.placement
                    onPlacementChange(target, p.copy(rotation = (p.rotation - 15f) % 360f), true)
                }) { Text("↺", color = Color.White, fontSize = 14.sp) }
                TextButton(contentPadding = PaddingValues(horizontal = 6.dp), onClick = {
                    val p = target.placement
                    onPlacementChange(target, p.copy(rotation = (p.rotation + 15f) % 360f), true)
                }) { Text("↻", color = Color.White, fontSize = 14.sp) }
                TextButton(contentPadding = PaddingValues(horizontal = 6.dp), onClick = { onBringToFront(target) }) {
                    Text("맨 앞", color = Lime, fontSize = 12.sp)
                }
                TextButton(contentPadding = PaddingValues(horizontal = 6.dp), onClick = { onSendToBack(target) }) {
                    Text("맨 뒤", color = Color.LightGray, fontSize = 12.sp)
                }
            }
        }
    }
}
