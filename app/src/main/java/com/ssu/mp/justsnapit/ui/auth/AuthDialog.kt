package com.ssu.mp.justsnapit.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ssu.mp.justsnapit.data.remote.ApiException
import com.ssu.mp.justsnapit.data.remote.AuthSession
import com.ssu.mp.justsnapit.ui.theme.Charcoal
import com.ssu.mp.justsnapit.ui.theme.Lime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
// 아이디와 비밀번호로 로그인하거나 회원가입하는 대화상자 표시
internal fun AuthDialog(
    onLogin: suspend (username: String, password: String) -> Unit,
    onSignup: suspend (username: String, password: String, nickname: String) -> Unit,
    onDismiss: () -> Unit
) {
    var isSignup by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var nickname by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    // 전체 배경 위에 인증 카드를 중앙 배치하고 바깥 클릭 시 닫기
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xCC000000))
            .clickable(enabled = !submitting) { onDismiss() }
            .safeDrawingPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        // 로그인·회원가입 탭과 입력 필드를 세로로 배치
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF161616))
                .border(1.5.dp, Lime.copy(alpha = 0.6f), RoundedCornerShape(28.dp))
                .clickable(enabled = false) {}
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                if (isSignup) "회원가입" else "로그인",
                color = Lime,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                "로그인 없이 로컬로 계속 쓸 수 있어요. 서버 동기화·친구·공동 보드 기능은 로그인이 필요해요.",
                color = Color.LightGray,
                fontSize = 12.sp
            )
            // 로그인과 회원가입 전환 버튼을 가로로 배치
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AuthTabButton("로그인", !isSignup, Modifier.weight(1f)) {
                    if (!submitting) { isSignup = false; error = null }
                }
                AuthTabButton("회원가입", isSignup, Modifier.weight(1f)) {
                    if (!submitting) { isSignup = true; error = null }
                }
            }
            OutlinedTextField(
                value = username,
                onValueChange = { username = it; error = null },
                enabled = !submitting,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("아이디") },
                placeholder = { Text("영문·숫자 3~32자") }
            )
            if (isSignup) {
                OutlinedTextField(
                    value = nickname,
                    onValueChange = { nickname = it; error = null },
                    enabled = !submitting,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("닉네임 (선택)") },
                    placeholder = { Text("비우면 아이디로 표시") }
                )
            }
            OutlinedTextField(
                value = password,
                onValueChange = { password = it; error = null },
                enabled = !submitting,
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
                label = { Text("비밀번호") },
                placeholder = { Text("4자 이상") }
            )
            if (isSignup) {
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it; error = null },
                    enabled = !submitting,
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("비밀번호 확인") }
                )
            }
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
            }
            Button(
                enabled = !submitting,
                onClick = {
                    val id = username.trim()
                    if (id.length < 3) {
                        error = "아이디는 3자 이상 입력해주세요."
                        return@Button
                    }
                    if (password.length < 4) {
                        error = "비밀번호는 4자 이상 입력해주세요."
                        return@Button
                    }
                    if (isSignup && password != confirmPassword) {
                        error = "비밀번호가 서로 일치하지 않아요."
                        return@Button
                    }
                    submitting = true
                    error = null
                    scope.launch {
                        try {
                            if (isSignup) onSignup(id, password, nickname.trim())
                            else onLogin(id, password)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: ApiException) {
                            error = e.detail ?: "요청을 처리하지 못했어요. (HTTP ${e.code})"
                        } catch (e: Exception) {
                            error = "서버에 연결할 수 없어요. 네트워크를 확인해주세요."
                        } finally {
                            submitting = false
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().height(46.dp)
            ) {
                Text(
                    when {
                        submitting -> "처리 중…"
                        isSignup -> "가입하고 시작하기"
                        else -> "로그인"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
            // 하단 로컬 모드 유지 버튼 우측 정렬 배치
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(enabled = !submitting, onClick = onDismiss) {
                    Text("로컬 모드로 계속", color = Color.LightGray)
                }
            }
        }
    }
}

@Composable
// 로그인된 사용자 정보 확인, 닉네임 변경, 수동 동기화 및 로그아웃 대화상자 표시
internal fun AccountDialog(
    session: AuthSession,
    online: Boolean,
    syncBusy: Boolean,
    onUpdateNickname: suspend (String) -> Unit,
    onRefresh: () -> Unit,
    onLogout: suspend () -> Unit,
    onDismiss: () -> Unit
) {
    var draftNickname by remember(session.nickname) { mutableStateOf(session.nickname) }
    var savingNickname by remember { mutableStateOf(false) }
    var nicknameMessage by remember { mutableStateOf<String?>(null) }
    var nicknameError by remember { mutableStateOf<String?>(null) }
    var loggingOut by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val busyAction = savingNickname || loggingOut

    AlertDialog(
        onDismissRequest = { if (!busyAction) onDismiss() },
        title = { Text("내 계정") },
        text = {
            // 계정 정보, 닉네임 수정 입력란, 동기화 상태를 세로로 배치
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("@${session.nickname}", color = Lime, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    "아이디: ${session.username} · 서버 ${if (online) "ON" else "OFF"}",
                    color = Color.LightGray,
                    fontSize = 12.sp
                )
                // 닉네임 입력란과 변경 버튼을 가로로 배치
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = draftNickname,
                        onValueChange = { draftNickname = it; nicknameError = null; nicknameMessage = null },
                        enabled = !busyAction,
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        label = { Text("닉네임") },
                        placeholder = { Text("2~32자 (중복 불가)") }
                    )
                    TextButton(
                        enabled = !busyAction && draftNickname.trim() != session.nickname,
                        onClick = {
                            val next = draftNickname.trim()
                            if (next.length < 2) {
                                nicknameError = "닉네임은 2자 이상 입력해주세요."
                                return@TextButton
                            }
                            savingNickname = true
                            nicknameError = null
                            nicknameMessage = null
                            scope.launch {
                                try {
                                    onUpdateNickname(next)
                                    nicknameMessage = "닉네임이 변경되었어요."
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: ApiException) {
                                    nicknameError = e.detail ?: "닉네임을 변경하지 못했어요."
                                } catch (e: Exception) {
                                    nicknameError = "서버에 연결할 수 없어요."
                                } finally {
                                    savingNickname = false
                                }
                            }
                        }
                    ) {
                        Text(if (savingNickname) "저장…" else "변경", color = Lime)
                    }
                }
                nicknameMessage?.let { Text(it, color = Lime, fontSize = 12.sp) }
                nicknameError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                Spacer(Modifier.height(2.dp))
                OutlinedButton(
                    enabled = !syncBusy && !busyAction,
                    onClick = { onDismiss(); onRefresh() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("지금 서버 동기화", color = Lime)
                }
                Text(
                    "로그아웃하면 이 기기의 로컬 데이터가 초기화되며, 다시 로그인하면 서버 데이터로 복원돼요.",
                    color = Color.Gray,
                    fontSize = 11.sp
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busyAction,
                onClick = {
                    loggingOut = true
                    scope.launch {
                        try {
                            onLogout()
                            onDismiss()
                        } finally {
                            loggingOut = false
                        }
                    }
                }
            ) {
                Text(if (loggingOut) "로그아웃 중…" else "로그아웃", color = Color(0xFFFF9B9B))
            }
        },
        dismissButton = {
            TextButton(enabled = !busyAction, onClick = onDismiss) {
                Text("닫기")
            }
        }
    )
}

@Composable
// 로그인과 회원가입 모드 전환 탭 버튼 표시
private fun AuthTabButton(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    // 선택 상태에 따라 배경과 글자색 강조 표시
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Lime else Charcoal)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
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
