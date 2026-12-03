package com.ssu.mp.justsnapit.data.remote

import android.content.Context

data class AuthSession(
    val token: String,
    val userId: String,
    val username: String,
    val nickname: String
)

// 로그인한 사용자의 인증 토큰과 계정 정보를 로컬 설정에 보관
internal class AuthStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("auth_session", Context.MODE_PRIVATE)

    // 저장된 로그인 세션을 조회하고 없으면 null 반환
    fun load(): AuthSession? {
        val token = prefs.getString("token", "")?.trim().orEmpty()
        val userId = prefs.getString("user_id", "")?.trim().orEmpty()
        val username = prefs.getString("username", "")?.trim().orEmpty()
        val nickname = prefs.getString("nickname", "")?.trim().orEmpty()
        if (token.isEmpty() || userId.isEmpty() || username.isEmpty()) return null
        return AuthSession(token, userId, username, nickname.ifEmpty { username })
    }

    // 현재 로그인 세션의 Bearer 토큰 반환
    fun token(): String = prefs.getString("token", "")?.trim().orEmpty()

    // 현재 로그인 세션의 사용자 식별자 반환
    fun userId(): String = prefs.getString("user_id", "")?.trim().orEmpty()

    // 로그인 세션을 로컬 설정에 저장
    fun save(session: AuthSession) {
        prefs.edit()
            .putString("token", session.token)
            .putString("user_id", session.userId)
            .putString("username", session.username)
            .putString("nickname", session.nickname)
            .apply()
    }

    // 저장된 로그인 세션을 제거
    fun clear() {
        prefs.edit().clear().apply()
    }
}
