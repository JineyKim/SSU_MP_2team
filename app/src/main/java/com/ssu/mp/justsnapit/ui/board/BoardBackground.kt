package com.ssu.mp.justsnapit.ui.board

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ssu.mp.justsnapit.data.BG_PRESET_BLACK
import com.ssu.mp.justsnapit.data.BG_PRESET_DEFAULT
import com.ssu.mp.justsnapit.data.BG_TYPE_IMAGE
import com.ssu.mp.justsnapit.data.BG_TYPE_PRESET
import com.ssu.mp.justsnapit.data.Board
import com.ssu.mp.justsnapit.ui.theme.Lime

internal enum class BoardPattern { SOLID, GRID, DOT }

internal data class BoardBackgroundPreset(
    val key: String,
    val label: String,
    val baseColor: Color,
    val pattern: BoardPattern = BoardPattern.SOLID,
    val patternColor: Color = Color.Transparent,
    val isLight: Boolean = false
)

internal val BoardBackgroundPresets = listOf(
    BoardBackgroundPreset(BG_PRESET_DEFAULT, "크림 점", Color(0xFFF5F1E6), BoardPattern.DOT, Color(0x38000000), isLight = true),
    BoardBackgroundPreset("cream_grid", "크림 모눈", Color(0xFFF5F1E6), BoardPattern.GRID, Color(0x22000000), isLight = true),
    BoardBackgroundPreset("cream", "크림", Color(0xFFF3EFE4), isLight = true),
    BoardBackgroundPreset("dark_dot", "다크 점", Color(0xFF141517), BoardPattern.DOT, Color(0x40FFFFFF)),
    BoardBackgroundPreset("dark_grid", "다크 모눈", Color(0xFF141517), BoardPattern.GRID, Color(0x28FFFFFF)),
    BoardBackgroundPreset(BG_PRESET_BLACK, "블랙", Color(0xFF000000)),
    BoardBackgroundPreset("charcoal", "차콜", Color(0xFF1D1F22)),
    BoardBackgroundPreset("navy", "네이비", Color(0xFF131D2E)),
    BoardBackgroundPreset("olive", "올리브", Color(0xFF1B241A))
)

// 프리셋 키에 해당하는 배경 정의를 조회하고 없으면 기본 크림 점 반환
internal fun findBackgroundPreset(key: String): BoardBackgroundPreset =
    BoardBackgroundPresets.firstOrNull { it.key == key } ?: BoardBackgroundPresets.first()

// 보드 배경이 밝은 계열인지 판별
internal fun isLightBoardBackground(board: Board?, hasPhoto: Boolean): Boolean {
    if (board?.backgroundType == BG_TYPE_IMAGE && hasPhoto) return false
    return findBackgroundPreset(board?.backgroundValue ?: BG_PRESET_DEFAULT).isLight
}

@Composable
// 보드에 설정된 단색·모눈·점 프리셋 또는 사용자 사진 배경을 그리기
internal fun BoardBackgroundLayer(
    board: Board?,
    photoBitmap: Bitmap?,
    modifier: Modifier = Modifier
) {
    if (board?.backgroundType == BG_TYPE_IMAGE && photoBitmap != null) {
        // 사용자 사진 배경을 보드 영역에 꽉 차게 표시
        Box(modifier) {
            Image(
                bitmap = photoBitmap.asImageBitmap(),
                contentDescription = "보드 배경 사진",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High
            )
            // 스티커 시인성을 위해 사진 위에 아주 옅은 어둠 레이어 겹침
            Box(Modifier.fillMaxSize().background(Color(0x14000000)))
        }
        return
    }
    val preset = findBackgroundPreset(board?.backgroundValue ?: BG_PRESET_DEFAULT)
    PresetBackgroundCanvas(preset = preset, modifier = modifier)
}

@Composable
// 단색, 모눈종이 또는 점 패턴 배경을 캔버스에 그리기
internal fun PresetBackgroundCanvas(preset: BoardBackgroundPreset, modifier: Modifier = Modifier) {
    Canvas(modifier.background(preset.baseColor)) {
        when (preset.pattern) {
            BoardPattern.SOLID -> Unit
            BoardPattern.GRID -> {
                val step = 24.dp.toPx()
                val stroke = 1.dp.toPx()
                var x = step
                while (x < size.width) {
                    drawLine(preset.patternColor, Offset(x, 0f), Offset(x, size.height), stroke)
                    x += step
                }
                var y = step
                while (y < size.height) {
                    drawLine(preset.patternColor, Offset(0f, y), Offset(size.width, y), stroke)
                    y += step
                }
            }
            BoardPattern.DOT -> {
                val step = 22.dp.toPx()
                val radius = 1.6.dp.toPx()
                var y = step / 2f
                while (y < size.height) {
                    var x = step / 2f
                    while (x < size.width) {
                        drawCircle(preset.patternColor, radius, Offset(x, y))
                        x += step
                    }
                    y += step
                }
            }
        }
    }
}

@Composable
// 단색·모눈·점 프리셋과 갤러리 사진 배경을 선택하는 대화상자 표시
internal fun BoardBackgroundDialog(
    board: Board,
    saving: Boolean,
    error: String?,
    onSelectPreset: (String) -> Unit,
    onPickPhoto: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("'${board.name}' 배경 설정") },
        text = {
            // 프리셋 격자, 갤러리 사진 선택 버튼 및 오류 안내 세로 배치
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // 단색·모눈·점 프리셋을 3열 격자로 표시
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxWidth().height(236.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(BoardBackgroundPresets, key = { it.key }) { preset ->
                        val selected = board.backgroundType == BG_TYPE_PRESET && board.backgroundValue == preset.key
                        // 개별 프리셋 미리보기와 이름 세로 배치
                        Column(
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) Lime else Color.White.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable(enabled = !saving) { onSelectPreset(preset.key) }
                                .padding(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            PresetBackgroundCanvas(
                                preset = preset,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                preset.label,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) Lime else Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }
                OutlinedButton(
                    enabled = !saving,
                    onClick = onPickPhoto,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (board.backgroundType == BG_TYPE_IMAGE) "갤러리 사진 변경" else "갤러리에서 사진 선택",
                        color = Lime
                    )
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(enabled = !saving, onClick = onDismiss) {
                Text(if (saving) "적용 중…" else "닫기")
            }
        }
    )
}
