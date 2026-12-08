package com.ssu.mp.justsnapit.ui.collection

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.Surface
import android.view.WindowManager
import androidx.core.graphics.createBitmap
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.ssu.mp.justsnapit.data.Sticker
import com.ssu.mp.justsnapit.data.StickerPlacement
import com.ssu.mp.justsnapit.physics.FixedObstacle
import com.ssu.mp.justsnapit.physics.StickerPhysics
import com.ssu.mp.justsnapit.ui.components.SnapIcon
import com.ssu.mp.justsnapit.ui.theme.Charcoal
import com.ssu.mp.justsnapit.ui.theme.Lime

private val FriendHighlightGreen = Color(0xFF22C55E)

// 친구가 최근 추가한 스티커 외곽에 눈에 띄는 초록색 윤곽선 비트맵 생성
private fun greenHighlightedBitmap(source: Bitmap): Bitmap {
    val border = max(8, (max(source.width, source.height) * 0.022f).toInt())
    val result = createBitmap(source.width + border * 2, source.height + border * 2)
    val canvas = Canvas(result)
    val mask = source.extractAlpha()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.rgb(34, 197, 94) }
    for (degree in 0 until 360 step 15) {
        val rad = Math.toRadians(degree.toDouble())
        canvas.drawBitmap(
            mask,
            border + (cos(rad) * border).toFloat(),
            border + (sin(rad) * border).toFloat(),
            paint
        )
    }
    canvas.drawBitmap(source, border.toFloat(), border.toFloat(), null)
    mask.recycle()
    return result
}

@Composable
// 보드 영역에 스티커를 표시하고 기울기 중력, 스티커 간 충돌, 핀 고정·해제, 배치 변형 및 태그 편집 호출을 처리
internal fun StickerJar(
    stickers: List<Sticker>,
    friendBadges: Map<String, String> = emptyMap(),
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
    val context = LocalContext.current
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnEditTags by rememberUpdatedState(onEditTags)
    val currentOnTogglePin by rememberUpdatedState(onTogglePin)
    val currentOnSelectPinned by rememberUpdatedState(onSelectPinned)
    val currentOnPlacementChange by rememberUpdatedState(onPlacementChange)
    val currentStickers by rememberUpdatedState(stickers)

    var bounds by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val size = with(density) { 112.dp.toPx() }
    val bodies = remember { mutableMapOf<String, StickerPhysics>() }

    // 기기 기울기에 따른 화면 기준 중력 가속도 벡터 보관
    val gravity = remember { floatArrayOf(0f, 1650f) }

    // 중력 또는 가속도 센서를 현재 화면 회전 방향에 맞춰 보정해 중력 벡터로 변환
    DisposableEffect(context) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (manager == null || sensor == null) {
            onDispose {}
        } else {
            val baseGravity = 1650f
            val alpha = 0.16f
            val listener = object : SensorEventListener {
                @Suppress("DEPRECATION")
                private fun displayRotation(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    runCatching { context.display?.rotation }.getOrNull()
                        ?: windowManager?.defaultDisplay?.rotation
                        ?: Surface.ROTATION_0
                } else {
                    windowManager?.defaultDisplay?.rotation ?: Surface.ROTATION_0
                }

                override fun onSensorChanged(event: SensorEvent) {
                    val ax = event.values[0]
                    val ay = event.values[1]
                    val (rawGx, rawGy) = when (displayRotation()) {
                        Surface.ROTATION_90 -> ay to ax
                        Surface.ROTATION_180 -> ax to -ay
                        Surface.ROTATION_270 -> -ay to -ax
                        else -> -ax to ay
                    }
                    val normGx = (rawGx / 9.81f).coerceIn(-1.2f, 1.2f)
                    val normGy = (rawGy / 9.81f).coerceIn(-1.2f, 1.2f)
                    val targetGx = if (abs(normGx) < 0.06f) 0f else normGx * baseGravity
                    val targetGy = if (abs(normGy) < 0.06f) 0f else normGy * baseGravity
                    gravity[0] = gravity[0] + (targetGx - gravity[0]) * alpha
                    gravity[1] = gravity[1] + (targetGy - gravity[1]) * alpha
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
            onDispose { manager.unregisterListener(listener) }
        }
    }

    // 고정되지 않은 스티커 전체의 물리 이동과 스티커 간 충돌을 단일 프레임 루프로 계산
    LaunchedEffect(bounds) {
        if (bounds.width == 0 || bounds.height == 0) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val rawDt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.025f)
                last = now
                val unfixed = currentStickers.filter { !it.placement.fixed }
                val activeIds = unfixed.map { it.id }.toSet()
                bodies.keys.retainAll(activeIds)

                val activeBodies = unfixed.mapIndexed { index, sticker ->
                    val body = bodies.getOrPut(sticker.id) { StickerPhysics() }
                    body.scale = sticker.placement.scale
                    body.place(bounds.width.toFloat(), size, index)
                    body
                }

                if (rawDt > 0f && activeBodies.isNotEmpty()) {
                    val w = bounds.width.toFloat()
                    val h = bounds.height.toFloat()
                    val spanX = (w - size).coerceAtLeast(0f)
                    val spanY = (h - size).coerceAtLeast(0f)
                    val halfSize = size * 0.5f
                    val obstacles = currentStickers
                        .filter { it.placement.fixed }
                        .map { fixedSticker ->
                            FixedObstacle(
                                centerX = spanX * fixedSticker.placement.x + halfSize,
                                centerY = spanY * fixedSticker.placement.y + halfSize,
                                radius = size * 0.38f * fixedSticker.placement.scale
                            )
                        }
                    val subSteps = 2
                    val stepDt = rawDt / subSteps
                    repeat(subSteps) {
                        for (body in activeBodies) {
                            body.step(stepDt, gravity[0], gravity[1], w, h, size)
                        }
                        StickerPhysics.resolveCollisions(activeBodies, obstacles, w, h, size)
                    }
                }
            }
        }
    }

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
                val friendAuthor = friendBadges[sticker.id]
                val displayBitmap = remember(sticker.id, friendAuthor != null) {
                    if (friendAuthor != null) greenHighlightedBitmap(sticker.bitmap) else sticker.bitmap
                }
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
                            bitmap = displayBitmap.asImageBitmap(),
                            contentDescription = sticker.title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                        // 친구가 5분 이내에 추가한 스티커에 친구 닉네임 배지 함께 표시
                        friendAuthor?.let { author ->
                            Text(
                                "@$author",
                                color = Color.Black,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(FriendHighlightGreen)
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                        // 고정된 스티커 상단에 핀 표시 배지 상시 노출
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
                } else {
                    val stickerScale = sticker.placement.scale
                    val effSizePx = size * stickerScale
                    val body = bodies.getOrPut(sticker.id) {
                        StickerPhysics().also {
                            it.scale = stickerScale
                            if (bounds.width > 0) it.place(bounds.width.toFloat(), size, index)
                        }
                    }.also { it.scale = stickerScale }
                    // 비고정 스티커 이미지와 친구 닉네임 배지를 함께 이동·회전되도록 묶어 배치
                    Box(
                        modifier = Modifier
                            .zIndex(sticker.placement.zIndex.toFloat())
                            .size(112.dp * stickerScale)
                            .graphicsLayer {
                                translationX = body.x
                                translationY = body.y
                                rotationZ = body.angle
                            }
                            .pointerInput(sticker.id, bounds, pinMode, stickerScale) {
                                detectTapGestures(
                                    onTap = {
                                        if (pinMode) {
                                            val relX = if (bounds.width > effSizePx) (body.x / (bounds.width - effSizePx)).coerceIn(0f, 1f) else 0.5f
                                            val relY = if (bounds.height > effSizePx) (body.y / (bounds.height - effSizePx)).coerceIn(0f, 1f) else 0.5f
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
                            }
                    ) {
                        Image(
                            bitmap = displayBitmap.asImageBitmap(),
                            contentDescription = sticker.title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                        // 친구가 5분 이내에 추가한 스티커와 함께 움직이는 친구 이름 배지 표시
                        friendAuthor?.let { author ->
                            Text(
                                "@$author",
                                color = Color.Black,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(FriendHighlightGreen)
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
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
