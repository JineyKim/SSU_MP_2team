package com.ssu.mp.justsnapit.physics

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.hypot

internal data class FixedObstacle(val centerX: Float, val centerY: Float, val radius: Float)

internal class StickerPhysics {
    var x by mutableFloatStateOf(0f)
        private set
    var y by mutableFloatStateOf(-160f)
        private set
    var angle by mutableFloatStateOf(0f)
        private set

    var vx = 0f
        private set
    var vy = 0f
        private set
    private var angularVelocity = 0f

    var scale = 1f
    var dragging = false
        private set
    var placed = false
        private set

    // 수집함 너비와 목록 순서를 기준으로 스티커의 초기 가로 위치 설정
    fun place(width: Float, size: Float, index: Int) {
        if (placed) return
        val eff = size * scale
        val span = (width - eff).coerceAtLeast(0f)
        x = span * ((index * 0.31f + 0.18f) % 1f)
        y = (-eff * 0.8f - (index % 5) * (eff * 0.55f))
        vx = ((index % 3) - 1) * 45f
        vy = 0f
        angle = ((index % 5) - 2) * 5f
        angularVelocity = 0f
        placed = true
    }

    // 경과 시간과 기울기 중력 벡터에 따라 이동, 경계 충돌 및 부드러운 회전 계산
    fun step(dt: Float, gx: Float, gy: Float, width: Float, height: Float, size: Float) {
        if (dragging) {
            // 드래그 중에는 미세한 기울기만 천천히 보간해 급격한 회전 방지
            val targetAngle = (vx * 0.005f).coerceIn(-10f, 10f)
            angle += (targetAngle - angle) * (dt * 5f).coerceAtMost(1f)
            return
        }

        vx += gx * dt
        vy += gy * dt

        // 공기 저항을 살짝 적용해 움직임을 부드럽게 감쇠
        val airDrag = (1f - 0.45f * dt).coerceIn(0.9f, 1f)
        vx *= airDrag
        vy *= airDrag

        x += vx * dt
        y += vy * dt

        val eff = size * scale
        val wall = (width - eff).coerceAtLeast(0f)
        val floor = (height - eff).coerceAtLeast(0f)

        // 좌우 벽 충돌과 부드러운 반사 처리
        if (x < 0f) {
            x = 0f
            vx = if (abs(vx) < 40f) 0f else -vx * 0.34f
            vy *= 0.94f
            angularVelocity += vy * 0.015f
        } else if (x > wall) {
            x = wall
            vx = if (abs(vx) < 40f) 0f else -vx * 0.34f
            vy *= 0.94f
            angularVelocity -= vy * 0.015f
        }

        // 상하 경계 충돌과 바닥 마찰 처리
        if (y > floor) {
            y = floor
            vy = if (abs(vy) < 55f) 0f else -vy * 0.28f
            vx *= 0.92f
            angularVelocity *= 0.82f
        } else if (y < 0f) {
            y = 0f
            vy = if (abs(vy) < 55f) 0f else -vy * 0.28f
            vx *= 0.92f
            angularVelocity *= 0.82f
        }

        // 각속도 감쇠와 완만한 각도 복원으로 자연스러운 회전 유지
        angularVelocity = (angularVelocity * (1f - 4.5f * dt).coerceIn(0.65f, 1f)).coerceIn(-60f, 60f)
        angle = (angle + angularVelocity * dt).coerceIn(-22f, 22f)
        if (abs(vx) < 12f && abs(vy) < 12f) {
            angle += (0f - angle) * (dt * 2.5f).coerceAtMost(1f)
            if (abs(angularVelocity) < 3f) angularVelocity = 0f
        }
    }

    // 충돌 해결 후 스티커가 보드 경계 밖으로 나가지 않도록 위치 보정
    fun clampBounds(width: Float, height: Float, size: Float) {
        val eff = size * scale
        val wall = (width - eff).coerceAtLeast(0f)
        val floor = (height - eff).coerceAtLeast(0f)
        if (x < 0f) { x = 0f; if (vx < 0f) vx *= -0.25f }
        if (x > wall) { x = wall; if (vx > 0f) vx *= -0.25f }
        if (y < 0f) { y = 0f; if (vy < 0f) vy *= -0.25f }
        if (y > floor) { y = floor; if (vy > 0f) vy *= -0.25f }
    }

    // 드래그 시작 시 물리 낙하를 멈추고 속도 초기화
    fun startDrag() {
        dragging = true
        vx = 0f
        vy = 0f
        angularVelocity = 0f
    }

    // 손가락 이동량을 위치와 부드러운 관성 속도에 반영
    fun dragBy(dx: Float, dy: Float, width: Float, height: Float, size: Float) {
        val eff = size * scale
        x = (x + dx).coerceIn(0f, (width - eff).coerceAtLeast(0f))
        y = (y + dy).coerceIn(0f, (height - eff).coerceAtLeast(0f))
        val targetVx = (dx * 30f).coerceIn(-1300f, 1300f)
        val targetVy = (dy * 30f).coerceIn(-1300f, 1300f)
        vx = vx * 0.65f + targetVx * 0.35f
        vy = vy * 0.65f + targetVy * 0.35f
    }

    // 드래그 종료 시 관성 속도를 유지한 채 물리 계산 재개
    fun endDrag() {
        dragging = false
        angularVelocity = (vx * 0.018f).coerceIn(-28f, 28f)
    }

    companion object {
        // 비고정 스티커 간 충돌 및 고정 스티커 장애물과의 충돌 분리·탄성 반사 계산
        fun resolveCollisions(
            bodies: List<StickerPhysics>,
            obstacles: List<FixedObstacle>,
            width: Float,
            height: Float,
            size: Float
        ) {
            val baseRadius = size * 0.38f
            val restitution = 0.34f
            for (i in 0 until bodies.size) {
                val a = bodies[i]
                val halfA = size * 0.5f * a.scale
                val ra = baseRadius * a.scale
                for (j in i + 1 until bodies.size) {
                    val b = bodies[j]
                    val halfB = size * 0.5f * b.scale
                    val rb = baseRadius * b.scale
                    val dx = (b.x + halfB) - (a.x + halfA)
                    val dy = (b.y + halfB) - (a.y + halfA)
                    val dist = hypot(dx, dy)
                    val minDist = ra + rb
                    if (dist >= minDist) continue

                    val nx: Float
                    val ny: Float
                    if (dist > 0.001f) {
                        nx = dx / dist
                        ny = dy / dist
                    } else {
                        nx = 1f
                        ny = 0f
                    }
                    val overlap = minDist - dist

                    // 겹침 영역 분리 (드래그 중인 스티커는 손가락 위치를 유지하고 상대만 밀어냄)
                    when {
                        a.dragging && !b.dragging -> {
                            b.x += nx * overlap
                            b.y += ny * overlap
                        }
                        b.dragging && !a.dragging -> {
                            a.x -= nx * overlap
                            a.y -= ny * overlap
                        }
                        !a.dragging && !b.dragging -> {
                            val half = overlap * 0.5f
                            a.x -= nx * half
                            a.y -= ny * half
                            b.x += nx * half
                            b.y += ny * half
                        }
                    }

                    // 상대 속도가 가까워지는 방향일 때만 충돌 충격량 적용
                    val rvx = b.vx - a.vx
                    val rvy = b.vy - a.vy
                    val velAlongNormal = rvx * nx + rvy * ny
                    if (velAlongNormal < 0f) {
                        val impulse = -(1f + restitution) * velAlongNormal
                        when {
                            a.dragging && !b.dragging -> {
                                b.vx += impulse * nx
                                b.vy += impulse * ny
                                b.angularVelocity += (nx * rvy - ny * rvx) * 0.03f
                            }
                            b.dragging && !a.dragging -> {
                                a.vx -= impulse * nx
                                a.vy -= impulse * ny
                                a.angularVelocity -= (nx * rvy - ny * rvx) * 0.03f
                            }
                            !a.dragging && !b.dragging -> {
                                val halfImpulse = impulse * 0.5f
                                a.vx -= halfImpulse * nx
                                a.vy -= halfImpulse * ny
                                b.vx += halfImpulse * nx
                                b.vy += halfImpulse * ny
                                val spin = (nx * rvy - ny * rvx) * 0.02f
                                a.angularVelocity -= spin
                                b.angularVelocity += spin
                            }
                        }
                    }
                }
            }
            // 고정된 스티커를 움직이지 않는 장애물로 취급해 비고정 스티커와 충돌 처리
            if (obstacles.isNotEmpty()) {
                for (body in bodies) {
                    if (body.dragging) continue
                    val halfBody = size * 0.5f * body.scale
                    val bodyRadius = baseRadius * body.scale
                    for (obstacle in obstacles) {
                        val cx = body.x + halfBody
                        val cy = body.y + halfBody
                        val dx = cx - obstacle.centerX
                        val dy = cy - obstacle.centerY
                        val dist = hypot(dx, dy)
                        val combined = bodyRadius + obstacle.radius
                        if (dist >= combined) continue

                        val nx = if (dist > 0.001f) dx / dist else 0f
                        val ny = if (dist > 0.001f) dy / dist else -1f
                        val overlap = combined - dist
                        body.x += nx * overlap
                        body.y += ny * overlap

                        val velAlongNormal = body.vx * nx + body.vy * ny
                        if (velAlongNormal < 0f) {
                            val bounce = -(1f + 0.30f) * velAlongNormal
                            body.vx += bounce * nx
                            body.vy += bounce * ny
                            body.vx *= 0.96f
                            body.vy *= 0.96f
                            body.angularVelocity += (nx * body.vy - ny * body.vx) * 0.02f
                        }
                    }
                }
            }
            for (body in bodies) {
                if (!body.dragging) body.clampBounds(width, height, size)
            }
        }
    }
}
