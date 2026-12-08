package com.ssu.mp.justsnapit.data.remote

import com.ssu.mp.justsnapit.BuildConfig
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

internal class ApiException(val code: Int, val detail: String? = null) : IOException(detail ?: "HTTP $code")

data class SearchUser(val id: String, val nickname: String)
data class FriendUser(val id: String, val userId: String, val nickname: String, val online: Boolean = false)
data class FriendsState(
    val friends: List<FriendUser> = emptyList(),
    val incoming: List<FriendUser> = emptyList(),
    val outgoing: List<FriendUser> = emptyList()
)
data class BoardInvite(
    val id: String,
    val fromUserId: String,
    val toUserId: String,
    val fromNickname: String,
    val toNickname: String,
    val boardId: String,
    val boardName: String,
    val status: String,
    val createdAt: Long,
    val fromOnline: Boolean = false,
    val toOnline: Boolean = false
)
data class BoardInvitesState(
    val incoming: List<BoardInvite> = emptyList(),
    val outgoing: List<BoardInvite> = emptyList()
)
data class SharedBoardSummary(
    val inviteId: String,
    val ownerUserId: String,
    val ownerNickname: String,
    val boardId: String,
    val boardName: String,
    val isDefault: Boolean,
    val backgroundType: String,
    val backgroundValue: String,
    val memberCount: Int
) {
    // 소유자와 보드 식별자를 결합한 고유 키 반환
    val key: String get() = "$ownerUserId:$boardId"
}
data class SharedBoardMember(
    val userId: String,
    val nickname: String,
    val isOwner: Boolean,
    val inviteId: String,
    val online: Boolean = false
)
internal data class SharedStickerDto(
    val id: String,
    val imageName: String,
    val createdAt: Long,
    val updatedAt: Long,
    val title: String,
    val memo: String,
    val addedByNickname: String,
    val fixed: Boolean,
    val posX: Float,
    val posY: Float,
    val scale: Float,
    val rotation: Float,
    val zIndex: Int
)
internal data class SharedBoardPayload(
    val ownerUserId: String,
    val ownerNickname: String,
    val boardId: String,
    val boardName: String,
    val boardCreatedAt: Long,
    val isDefault: Boolean,
    val backgroundType: String,
    val backgroundValue: String,
    val members: List<SharedBoardMember>,
    val stickers: List<SharedStickerDto>
)

internal data class ImageRef(val kind: String, val filename: String) {
    init {
        require(kind == "stickers" || kind == "board_backgrounds")
        require(Regex("[A-Za-z0-9][A-Za-z0-9_.-]{0,239}\\.(png|jpg|jpeg|webp)", RegexOption.IGNORE_CASE).matches(filename)) {
            "Unsupported image filename"
        }
    }
    val path: String get() = "/images/$kind/$filename"
}

// 안드로이드 기본 HTTP 클라이언트로 인증, 동기화 및 이미지 전송 처리
internal class ApiClient(
    private val baseUrl: String = BuildConfig.SYNC_BASE_URL,
    private val tokenProvider: () -> String = { "" }
) {
    val enabled: Boolean get() = tokenProvider().isNotBlank()
    private val maxImage = 15 * 1024 * 1024
    private val maxJson = 16 * 1024 * 1024

    // 지정한 경로로 HTTP 연결을 생성하고 필요 시 Bearer 인증 헤더 추가
    private fun connection(path: String, method: String, requireAuth: Boolean = true): HttpURLConnection {
        val currentToken = tokenProvider()
        if (requireAuth) check(currentToken.isNotBlank()) { "로그인이 필요해요." }
        return (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 5000
            readTimeout = 12000
            instanceFollowRedirects = false
            useCaches = false
            if (requireAuth) setRequestProperty("Authorization", "Bearer $currentToken")
            setRequestProperty("Accept", "application/json")
        }
    }

    // 응답 코드를 확인하고 오류 응답 본문의 detail 메시지를 추출
    private fun checkResponse(conn: HttpURLConnection) {
        val code = conn.responseCode
        if (code in 200..299) return
        val detail = runCatching {
            val raw = conn.errorStream?.readLimited(65536)?.toString(Charsets.UTF_8) ?: return@runCatching null
            val json = JSONObject(raw)
            when (val d = json.opt("detail")) {
                is String -> d
                is JSONObject -> d.optString("message", "").ifBlank { null }
                else -> null
            }
        }.getOrNull()
        throw ApiException(code, detail)
    }

    // 최대 바이트 제한 안에서 응답 스트림 읽기
    private fun InputStream.readLimited(max: Int): ByteArray = use { input ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n
            if (total > max) throw IOException("Response exceeds size limit")
            output.write(buffer, 0, n)
        }
        output.toByteArray()
    }

    // JSON 본문을 전송하고 응답 JSON 객체를 반환
    private fun postJson(path: String, payload: JSONObject, requireAuth: Boolean = false): JSONObject {
        val body = payload.toString().toByteArray(Charsets.UTF_8)
        val conn = connection(path, "POST", requireAuth = requireAuth)
        try {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setFixedLengthStreamingMode(body.size)
            conn.outputStream.use { it.write(body) }
            checkResponse(conn)
            val raw = conn.inputStream.readLimited(65536).toString(Charsets.UTF_8)
            return if (raw.isBlank()) JSONObject() else JSONObject(raw)
        } finally {
            conn.disconnect()
        }
    }

    // 인증 응답 JSON에서 세션 정보를 파싱
    private fun parseAuthSession(json: JSONObject): AuthSession {
        val token = json.getString("token")
        val user = json.getJSONObject("user")
        return AuthSession(
            token = token,
            userId = user.getString("id"),
            username = user.getString("username"),
            nickname = user.optString("nickname", user.getString("username"))
        )
    }

    // 아이디와 비밀번호로 새 계정을 생성하고 세션 토큰 발급
    fun signup(username: String, password: String, nickname: String): AuthSession {
        val payload = JSONObject()
            .put("username", username.trim())
            .put("password", password)
            .put("nickname", nickname.trim())
        return parseAuthSession(postJson("/auth/signup", payload, requireAuth = false))
    }

    // 아이디와 비밀번호로 로그인하고 세션 토큰 발급
    fun login(username: String, password: String): AuthSession {
        val payload = JSONObject()
            .put("username", username.trim())
            .put("password", password)
        return parseAuthSession(postJson("/auth/login", payload, requireAuth = false))
    }

    // 현재 세션 토큰을 서버에서 만료 처리
    fun logout() {
        if (!enabled) return
        postJson("/auth/logout", JSONObject(), requireAuth = true)
    }

    // 인증된 GET 요청으로 JSON 객체 응답 조회
    private fun getJson(path: String): JSONObject {
        val conn = connection(path, "GET", requireAuth = true)
        try {
            checkResponse(conn)
            val raw = conn.inputStream.readLimited(maxJson).toString(Charsets.UTF_8)
            return if (raw.isBlank()) JSONObject() else JSONObject(raw)
        } finally {
            conn.disconnect()
        }
    }

    // 인증된 DELETE 요청 수행
    private fun deleteRequest(path: String) {
        val conn = connection(path, "DELETE", requireAuth = true)
        try {
            checkResponse(conn)
            conn.inputStream.readLimited(65536)
        } finally {
            conn.disconnect()
        }
    }

    // 현재 로그인 사용자의 닉네임을 변경하고 갱신된 닉네임 반환
    fun updateNickname(nickname: String): String {
        val res = postJson("/auth/nickname", JSONObject().put("nickname", nickname.trim()), requireAuth = true)
        return res.getString("nickname")
    }

    // 닉네임 기준으로 다른 사용자 검색
    fun searchUsersByNickname(query: String): List<SearchUser> {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val arr = getJson("/friends/search?nickname=$encoded").optJSONArray("users") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(SearchUser(obj.getString("id"), obj.getString("nickname")))
            }
        }
    }

    // 내 친구 목록과 받은·보낸 친구 요청 조회
    fun listFriends(): FriendsState {
        val json = getJson("/friends")
        fun parseList(key: String): List<FriendUser> {
            val arr = json.optJSONArray(key) ?: return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        FriendUser(
                            id = o.getString("id"),
                            userId = o.getString("userId"),
                            nickname = o.getString("nickname"),
                            online = o.optBoolean("online", false)
                        )
                    )
                }
            }
        }
        return FriendsState(
            friends = parseList("friends"),
            incoming = parseList("incoming"),
            outgoing = parseList("outgoing")
        )
    }

    // 닉네임으로 친구 요청 전송
    fun sendFriendRequest(nickname: String): String {
        val res = postJson("/friends/request", JSONObject().put("nickname", nickname.trim()), requireAuth = true)
        return res.optString("status", "pending")
    }

    // 받은 친구 요청 수락 또는 거절
    fun respondFriendRequest(requestId: String, accept: Boolean) {
        postJson("/friends/respond", JSONObject().put("id", requestId).put("accept", accept), requireAuth = true)
    }

    // 친구 관계 삭제
    fun removeFriend(friendUserId: String) {
        deleteRequest("/friends/$friendUserId")
    }

    // 받은·보낸 보드 초대 목록 조회
    fun listBoardInvites(): BoardInvitesState {
        val json = getJson("/board-invites")
        fun parseList(key: String): List<BoardInvite> {
            val arr = json.optJSONArray(key) ?: return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        BoardInvite(
                            id = o.getString("id"),
                            fromUserId = o.getString("fromUserId"),
                            toUserId = o.getString("toUserId"),
                            fromNickname = o.getString("fromNickname"),
                            toNickname = o.getString("toNickname"),
                            boardId = o.getString("boardId"),
                            boardName = o.getString("boardName"),
                            status = o.getString("status"),
                            createdAt = o.getLong("createdAt"),
                            fromOnline = o.optBoolean("fromOnline", false),
                            toOnline = o.optBoolean("toOnline", false)
                        )
                    )
                }
            }
        }
        return BoardInvitesState(incoming = parseList("incoming"), outgoing = parseList("outgoing"))
    }

    // 친구에게 현재 보드 초대 전송
    fun sendBoardInvite(toUserId: String, boardId: String, boardName: String) {
        postJson(
            "/board-invites",
            JSONObject()
                .put("toUserId", toUserId)
                .put("boardId", boardId)
                .put("boardName", boardName),
            requireAuth = true
        )
    }

    // 받은 보드 초대 수락 또는 거절
    fun respondBoardInvite(inviteId: String, accept: Boolean) {
        postJson("/board-invites/respond", JSONObject().put("id", inviteId).put("accept", accept), requireAuth = true)
    }

    // 보드 관리자가 초대했거나 참여 중인 사용자를 제거
    fun removeBoardInvite(inviteId: String) {
        deleteRequest("/board-invites/$inviteId")
    }

    // 인증된 PUT 요청으로 JSON 본문을 전송
    private fun putJson(path: String, payload: JSONObject): JSONObject {
        val body = payload.toString().toByteArray(Charsets.UTF_8)
        val conn = connection(path, "PUT", requireAuth = true)
        try {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setFixedLengthStreamingMode(body.size)
            conn.outputStream.use { it.write(body) }
            checkResponse(conn)
            val raw = conn.inputStream.readLimited(65536).toString(Charsets.UTF_8)
            return if (raw.isBlank()) JSONObject() else JSONObject(raw)
        } finally {
            conn.disconnect()
        }
    }

    // 내가 수락해 참여 중인 공동 보드 목록 조회
    fun listSharedBoards(): List<SharedBoardSummary> {
        val arr = getJson("/shared-boards").optJSONArray("sharedBoards") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    SharedBoardSummary(
                        inviteId = o.getString("inviteId"),
                        ownerUserId = o.getString("ownerUserId"),
                        ownerNickname = o.getString("ownerNickname"),
                        boardId = o.getString("boardId"),
                        boardName = o.getString("boardName"),
                        isDefault = o.optInt("isDefault", 0) != 0 || o.optBoolean("isDefault", false),
                        backgroundType = o.optString("backgroundType", "preset"),
                        backgroundValue = o.optString("backgroundValue", "cream_dot"),
                        memberCount = o.optInt("memberCount", 2)
                    )
                )
            }
        }
    }

    // 지정한 공동 보드의 보드 정보, 참여자 목록 및 스티커·배치 조회
    fun readSharedBoard(ownerUserId: String, boardId: String): SharedBoardPayload {
        val json = getJson("/shared-boards/$ownerUserId/$boardId")
        val b = json.getJSONObject("board")
        val memberArr = json.optJSONArray("members")
        val members = buildList {
            if (memberArr != null) {
                for (i in 0 until memberArr.length()) {
                    val m = memberArr.getJSONObject(i)
                    add(
                        SharedBoardMember(
                            userId = m.getString("userId"),
                            nickname = m.getString("nickname"),
                            isOwner = m.optBoolean("isOwner", false),
                            inviteId = m.optString("inviteId", ""),
                            online = m.optBoolean("online", false)
                        )
                    )
                }
            }
        }
        val stickerArr = json.optJSONArray("stickers")
        val stickers = buildList {
            if (stickerArr != null) {
                for (i in 0 until stickerArr.length()) {
                    val s = stickerArr.getJSONObject(i)
                    add(
                        SharedStickerDto(
                            id = s.getString("id"),
                            imageName = s.getString("imageName"),
                            createdAt = s.getLong("createdAt"),
                            updatedAt = s.getLong("updatedAt"),
                            title = s.getString("title"),
                            memo = s.optString("memo", ""),
                            addedByNickname = s.optString("addedByNickname", ""),
                            fixed = s.optInt("fixed", 0) != 0 || s.optBoolean("fixed", false),
                            posX = s.optDouble("posX", 0.5).toFloat(),
                            posY = s.optDouble("posY", 0.5).toFloat(),
                            scale = s.optDouble("scale", 1.0).toFloat(),
                            rotation = s.optDouble("rotation", 0.0).toFloat(),
                            zIndex = s.optInt("zIndex", 0)
                        )
                    )
                }
            }
        }
        return SharedBoardPayload(
            ownerUserId = json.getString("ownerUserId"),
            ownerNickname = json.getString("ownerNickname"),
            boardId = b.getString("id"),
            boardName = b.getString("name"),
            boardCreatedAt = b.optLong("createdAt", 0L),
            isDefault = b.optBoolean("isDefault", false),
            backgroundType = b.optString("backgroundType", "preset"),
            backgroundValue = b.optString("backgroundValue", "cream_dot"),
            members = members,
            stickers = stickers
        )
    }

    // 공동 보드의 스티커 또는 배경 이미지를 로컬 캐시로 다운로드
    fun downloadSharedImage(ownerUserId: String, boardId: String, ref: ImageRef, destination: File) {
        val conn = connection("/shared-boards/$ownerUserId/$boardId/images/${ref.kind}/${ref.filename}", "GET")
        var tmp: File? = null
        try {
            conn.setRequestProperty("Accept", "image/*")
            checkResponse(conn)
            val raw = conn.inputStream.readLimited(maxImage)
            check(raw.isNotEmpty()) { "Empty image" }
            val parent = requireNotNull(destination.parentFile)
            check(parent.isDirectory || parent.mkdirs())
            val output = File.createTempFile(".shared-", ".tmp", parent)
            tmp = output
            output.writeBytes(raw)
            Files.move(output.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } finally {
            tmp?.delete()
            conn.disconnect()
        }
    }

    // 공동 보드에 추가할 스티커 PNG 파일을 소유자 저장소에 업로드
    fun uploadSharedStickerImage(ownerUserId: String, boardId: String, filename: String, file: File) {
        require(file.isFile && file.length() in 1L..maxImage.toLong()) { "Missing or oversized local image" }
        val boundary = "Snap${UUID.randomUUID().toString().replace("-", "")}"
        val prefix = ("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"$filename\"\r\n" +
            "Content-Type: image/png\r\n\r\n").toByteArray(Charsets.UTF_8)
        val suffix = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        val conn = connection("/shared-boards/$ownerUserId/$boardId/images/stickers/$filename", "PUT")
        try {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            conn.setFixedLengthStreamingMode(prefix.size.toLong() + file.length() + suffix.size)
            conn.outputStream.use { out ->
                out.write(prefix)
                file.inputStream().use { it.copyTo(out) }
                out.write(suffix)
            }
            checkResponse(conn)
            conn.inputStream.readLimited(65536)
        } finally { conn.disconnect() }
    }

    // 공동 보드에 새 스티커 메타데이터 등록
    fun addSharedSticker(ownerUserId: String, boardId: String, id: String, imageName: String, createdAt: Long, title: String) {
        postJson(
            "/shared-boards/$ownerUserId/$boardId/stickers",
            JSONObject()
                .put("id", id)
                .put("imageName", imageName)
                .put("createdAt", createdAt)
                .put("updatedAt", createdAt)
                .put("title", title)
                .put("memo", ""),
            requireAuth = true
        )
    }

    // 공동 보드 스티커의 핀 고정 및 위치·크기·회전·순서 저장
    fun updateSharedPlacement(
        ownerUserId: String,
        boardId: String,
        stickerId: String,
        fixed: Boolean,
        posX: Float,
        posY: Float,
        scale: Float,
        rotation: Float,
        zIndex: Int
    ) {
        putJson(
            "/shared-boards/$ownerUserId/$boardId/stickers/$stickerId/placement",
            JSONObject()
                .put("fixed", fixed)
                .put("posX", posX.toDouble())
                .put("posY", posY.toDouble())
                .put("scale", scale.toDouble())
                .put("rotation", rotation.toDouble())
                .put("zIndex", zIndex)
        )
    }

    // 공동 보드 스티커의 메모 수정
    fun updateSharedMemo(ownerUserId: String, boardId: String, stickerId: String, memo: String) {
        putJson(
            "/shared-boards/$ownerUserId/$boardId/stickers/$stickerId/memo",
            JSONObject().put("memo", memo)
        )
    }

    // 현재 로그인 사용자의 최신 서버 스냅샷 조회
    fun getSnapshot(): RemoteSnapshot {
        val conn = connection("/sync", "GET")
        try {
            checkResponse(conn)
            return SnapshotCodec.decode(JSONObject(conn.inputStream.readLimited(maxJson).toString(Charsets.UTF_8)))
        } finally { conn.disconnect() }
    }

    // 병합된 워크스페이스 스냅샷을 서버에 저장하고 새 revision 반환
    fun putSnapshot(workspace: Workspace, revision: Long): Long {
        val body = SnapshotCodec.encode(workspace, revision).toString().toByteArray(Charsets.UTF_8)
        require(body.size <= maxJson) { "Snapshot too large" }
        val conn = connection("/sync", "PUT")
        try {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setFixedLengthStreamingMode(body.size)
            conn.outputStream.use { it.write(body) }
            checkResponse(conn)
            return JSONObject(conn.inputStream.readLimited(maxJson).toString(Charsets.UTF_8)).getLong("revision")
        } finally { conn.disconnect() }
    }

    // 로컬 스티커 또는 배경 이미지 파일을 서버에 업로드
    fun upload(ref: ImageRef, file: File) {
        require(file.isFile && file.length() in 1L..maxImage.toLong()) { "Missing or oversized local image" }
        val boundary = "Snap${UUID.randomUUID().toString().replace("-", "")}"
        val mime = when (file.extension.lowercase()) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> "image/jpeg"
        }
        val prefix = ("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"${ref.filename}\"\r\n" +
            "Content-Type: $mime\r\n\r\n").toByteArray(Charsets.UTF_8)
        val suffix = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        val conn = connection(ref.path, "PUT")
        try {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            conn.setFixedLengthStreamingMode(prefix.size.toLong() + file.length() + suffix.size)
            conn.outputStream.use { out ->
                out.write(prefix)
                file.inputStream().use { it.copyTo(out) }
                out.write(suffix)
            }
            checkResponse(conn)
            conn.inputStream.readLimited(65536)
        } finally { conn.disconnect() }
    }

    // 서버 이미지를 내려받아 임시 파일 경유 원자적 교체로 로컬 저장
    fun download(ref: ImageRef, destination: File) {
        val conn = connection(ref.path, "GET")
        var tmp: File? = null
        try {
            conn.setRequestProperty("Accept", "image/*")
            checkResponse(conn)
            val raw = conn.inputStream.readLimited(maxImage)
            check(raw.isNotEmpty()) { "Empty image" }
            val parent = requireNotNull(destination.parentFile)
            check(parent.isDirectory || parent.mkdirs())
            val output = File.createTempFile(".sync-", ".tmp", parent)
            tmp = output
            output.writeBytes(raw)
            Files.move(output.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } finally {
            tmp?.delete()
            conn.disconnect()
        }
    }
}
