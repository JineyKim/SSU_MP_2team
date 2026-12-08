package com.ssu.mp.justsnapit

import com.ssu.mp.justsnapit.data.Board
import com.ssu.mp.justsnapit.data.HOME_BOARD_ID
import com.ssu.mp.justsnapit.data.PrintRequest
import com.ssu.mp.justsnapit.data.Sticker
import com.ssu.mp.justsnapit.data.StickerPlacement
import com.ssu.mp.justsnapit.data.StickerStore
import com.ssu.mp.justsnapit.data.cutOut
import com.ssu.mp.justsnapit.data.outlined
import com.ssu.mp.justsnapit.data.remote.AuthSession
import com.ssu.mp.justsnapit.data.remote.AuthStore
import com.ssu.mp.justsnapit.data.remote.BoardInvitesState
import com.ssu.mp.justsnapit.data.remote.FriendsState
import com.ssu.mp.justsnapit.data.remote.SharedBoardLoaded
import com.ssu.mp.justsnapit.data.remote.SharedBoardMember
import com.ssu.mp.justsnapit.data.remote.SharedBoardSummary
import com.ssu.mp.justsnapit.data.remote.SyncManager
import com.ssu.mp.justsnapit.data.remote.ApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ssu.mp.justsnapit.ui.auth.AccountDialog
import com.ssu.mp.justsnapit.ui.auth.AuthDialog
import com.ssu.mp.justsnapit.ui.board.BoardBackgroundDialog
import com.ssu.mp.justsnapit.ui.board.BoardManager
import com.ssu.mp.justsnapit.ui.board.StickerTagsDialog
import com.ssu.mp.justsnapit.ui.camera.CameraScreen
import com.ssu.mp.justsnapit.ui.collection.CollectionScreen
import com.ssu.mp.justsnapit.ui.collection.StickerDetail
import com.ssu.mp.justsnapit.ui.components.ModeButton
import com.ssu.mp.justsnapit.ui.components.RoundButton
import com.ssu.mp.justsnapit.ui.editor.StickerEditor
import com.ssu.mp.justsnapit.ui.print.PrintRequestScreen
import com.ssu.mp.justsnapit.ui.social.BoardInviteDialog
import com.ssu.mp.justsnapit.ui.social.FriendManagerDialog
import com.ssu.mp.justsnapit.ui.social.SharedBoardMembersDialog
import com.ssu.mp.justsnapit.ui.theme.Lime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
// 앱 상태를 관리하고 카메라, 보드, 편집, 보드 관리, 태그 편집 및 상세 화면을 표시
fun SnapApp() {
    val context = LocalContext.current
    val store = remember { StickerStore(context) }
    val scope = rememberCoroutineScope()
    val authStore = remember(context.applicationContext) { AuthStore(context.applicationContext) }
    val cloud = remember(context.applicationContext) { SyncManager(context.applicationContext, authStore) }
    var authSession by remember { mutableStateOf<AuthSession?>(authStore.load()) }
    var showAuthDialog by rememberSaveable { mutableStateOf(false) }
    var showAccountDialog by rememberSaveable { mutableStateOf(false) }
    var showFriendsDialog by rememberSaveable { mutableStateOf(false) }
    var friendsInitialTab by remember { mutableIntStateOf(0) }
    var showShareDialog by rememberSaveable { mutableStateOf(false) }
    var showMembersDialog by rememberSaveable { mutableStateOf(false) }
    var socialLoading by remember { mutableStateOf(false) }
    var friendsState by remember { mutableStateOf(FriendsState()) }
    var invitesState by remember { mutableStateOf(BoardInvitesState()) }
    var sharedBoards by remember { mutableStateOf<List<SharedBoardSummary>>(emptyList()) }
    var activeShared by remember { mutableStateOf<SharedBoardLoaded?>(null) }
    var stickerAuthorMap by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var cloudOnline by remember { mutableStateOf(false) }
    var refreshingCloud by remember { mutableStateOf(false) }
    var boards by remember { mutableStateOf(emptyList<Board>()) }
    var activeBoardId by rememberSaveable { mutableStateOf(HOME_BOARD_ID) }
    var stickers by remember { mutableStateOf(emptyList<Sticker>()) }
    var boardBackgroundBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var managingBoards by rememberSaveable { mutableStateOf(false) }
    var printing by rememberSaveable { mutableStateOf(false) }
    var allStickersForPrint by remember { mutableStateOf(emptyList<Sticker>()) }
    var printRequests by remember { mutableStateOf(emptyList<PrintRequest>()) }
    var backgroundEditingBoardId by remember { mutableStateOf<String?>(null) }
    var backgroundSaving by remember { mutableStateOf(false) }
    var backgroundError by remember { mutableStateOf<String?>(null) }
    var pinMode by rememberSaveable { mutableStateOf(false) }
    var selectedPinnedId by remember { mutableStateOf<String?>(null) }
    var camera by rememberSaveable { mutableStateOf(false) }
    var grid by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Sticker?>(null) }
    var tagEditingSticker by remember { mutableStateOf<Sticker?>(null) }
    var tagEditingInitialIds by remember { mutableStateOf<Set<String>?>(null) }
    var editing by remember { mutableStateOf<Bitmap?>(null) }
    var original by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }

    val currentBoard = remember(boards, activeBoardId, activeShared) {
        activeShared?.board ?: boards.firstOrNull { it.id == activeBoardId } ?: boards.firstOrNull()
    }
    val activeBoardMembers = remember(activeShared, authSession, activeBoardId, invitesState) {
        val shared = activeShared
        if (shared != null) {
            shared.members
        } else {
            val session = authSession
            if (session == null) emptyList()
            else {
                val accepted = invitesState.outgoing.filter { it.boardId == activeBoardId && it.status == "accepted" }
                if (accepted.isEmpty()) emptyList()
                else listOf(SharedBoardMember(session.userId, session.nickname, isOwner = true, inviteId = "", online = cloudOnline)) +
                    accepted.map { SharedBoardMember(it.toUserId, it.toNickname, isOwner = false, inviteId = it.id, online = it.toOnline) }
            }
        }
    }
    val friendHighlightBadges = remember(stickers, stickerAuthorMap, authSession?.nickname, nowMillis) {
        val myNick = authSession?.nickname.orEmpty()
        val windowMs = 5 * 60 * 1000L
        buildMap {
            for (s in stickers) {
                val author = stickerAuthorMap[s.id].orEmpty()
                if (author.isNotBlank() && author != myNick && (nowMillis - s.created) in 0L..windowMs) {
                    put(s.id, author)
                }
            }
        }
    }
    val backgroundEditingBoard = remember(boards, backgroundEditingBoardId) {
        boards.firstOrNull { it.id == backgroundEditingBoardId }
    }
    val tagBoards = remember(boards) { boards.filter { !it.isDefault } }

    // 시작 시 또는 사용자 요청 시 서버 동기화 수행
    suspend fun refreshCloud() {
        if (!cloud.enabled) {
            cloudOnline = false
            return
        }
        try {
            store.prepareForSync()
            cloud.refresh()
            cloudOnline = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            cloudOnline = false
            if (e.code == 401) {
                authStore.clear()
                authSession = null
            }
        } catch (e: Exception) {
            cloudOnline = false
        }
    }

    // 친구 목록, 보드 초대 목록 및 수락된 공동 보드 목록을 서버에서 새로 조회
    suspend fun refreshSocial() {
        if (!cloud.enabled) return
        socialLoading = true
        try {
            friendsState = cloud.listFriends()
            invitesState = cloud.listBoardInvites()
            sharedBoards = cloud.listSharedBoards()
            cloudOnline = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            if (e.code == 401) {
                authStore.clear()
                authSession = null
                cloudOnline = false
                showFriendsDialog = false
                showShareDialog = false
                showAuthDialog = true
            } else {
                error = e.detail ?: "친구 정보를 불러오지 못했어요."
            }
        } catch (e: Exception) {
            cloudOnline = false
            error = "서버에 연결할 수 없어요."
        } finally {
            socialLoading = false
        }
    }

    // 선택한 공동 보드의 배경, 스티커 및 참여자 목록을 서버에서 불러와 전환
    fun openSharedBoard(summary: SharedBoardSummary) {
        scope.launch {
            busy = true
            try {
                val loadedShared = cloud.loadSharedBoard(summary.ownerUserId, summary.boardId)
                activeShared = loadedShared
                stickers = loadedShared.stickers
                stickerAuthorMap = loadedShared.addedByMap
                nowMillis = System.currentTimeMillis()
                boardBackgroundBitmap = loadedShared.backgroundBitmap
                selected = null
                pinMode = false
                selectedPinnedId = null
                managingBoards = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                error = e.detail ?: "공동 보드를 열지 못했어요."
            } catch (e: Exception) {
                error = "공동 보드를 열지 못했어요."
            } finally {
                busy = false
            }
        }
    }

    // 친구 관리 화면 열기 (비로그인 시 로그인 화면으로 유도)
    fun openFriends(initialTab: Int = 0) {
        if (authSession == null) {
            showAuthDialog = true
            return
        }
        pinMode = false
        selectedPinnedId = null
        friendsInitialTab = initialTab
        showFriendsDialog = true
        scope.launch { refreshSocial() }
    }

    // 현재 보드 초대 화면 열기 (비로그인 시 로그인 화면으로 유도)
    fun openShareBoard() {
        if (authSession == null) {
            showAuthDialog = true
            return
        }
        pinMode = false
        selectedPinnedId = null
        showShareDialog = true
        scope.launch { refreshSocial() }
    }

    suspend fun reloadWorkspace() {
        val snapshot = store.loadWorkspace()
        boards = snapshot.boards
        activeBoardId = snapshot.activeBoardId
        stickers = snapshot.stickers
        boardBackgroundBitmap = store.loadBoardBackgroundBitmap(boards.firstOrNull { it.id == activeBoardId })
    }

    LaunchedEffect(Unit) {
        try {
            refreshCloud()
            reloadWorkspace()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "보드를 읽지 못했어요."
        } finally {
            loaded = true
        }
    }

    // 로그인 상태일 때 5초마다 친구 온라인 상태·초대·공동 보드 실시간 변경을 자동 반영
    LaunchedEffect(loaded, authSession?.token) {
        if (!loaded || authSession == null) return@LaunchedEffect
        while (true) {
            nowMillis = System.currentTimeMillis()
            runCatching {
                friendsState = cloud.listFriends()
                invitesState = cloud.listBoardInvites()
                sharedBoards = cloud.listSharedBoards()
                val shared = activeShared
                val canAutoUpdate = !pinMode && editing == null && !busy && !refreshingCloud && selected == null
                if (shared != null && canAutoUpdate) {
                    val latest = cloud.loadSharedBoard(shared.ownerUserId, shared.board.id)
                    activeShared = latest
                    stickerAuthorMap = latest.addedByMap
                    val sameMeta = stickers.size == latest.stickers.size &&
                        stickers.zip(latest.stickers).all { (a, b) ->
                            a.id == b.id && a.memo == b.memo && a.placement == b.placement
                        }
                    if (!sameMeta) {
                        stickers = latest.stickers
                    }
                    if (latest.backgroundBitmap != null && boardBackgroundBitmap == null) {
                        boardBackgroundBitmap = latest.backgroundBitmap
                    }
                } else if (shared == null && canAutoUpdate && !managingBoards && !printing) {
                    val session = authSession
                    val hasAcceptedMembers = invitesState.outgoing.any {
                        it.boardId == activeBoardId && it.status == "accepted"
                    }
                    if (session != null && hasAcceptedMembers) {
                        if (cloud.pullIfRemoteChanged()) {
                            reloadWorkspace()
                        }
                        stickerAuthorMap = cloud.loadSharedAddedByMap(session.userId, activeBoardId)
                    }
                }
            }
            delay(5000)
        }
    }

    // 로그인 상태일 때 3초마다 로컬 변경을 확인하여 서버에 자동 업로드
    LaunchedEffect(loaded, authSession?.token) {
        if (!loaded || authSession == null) return@LaunchedEffect
        while (true) {
            delay(3000)
            if (refreshingCloud) continue
            try {
                if (cloud.pushChanges() && !refreshingCloud) cloudOnline = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                cloudOnline = false
                if (e.code == 401) {
                    authStore.clear()
                    authSession = null
                    return@LaunchedEffect
                }
                delay(7000)
            } catch (e: Exception) {
                cloudOnline = false
                delay(7000)
            }
        }
    }

    fun manualCloudRefresh() {
        if (!cloud.enabled || !loaded || busy || refreshingCloud || selected != null || managingBoards || printing || editing != null || backgroundSaving || pinMode) return
        refreshingCloud = true
        busy = true
        scope.launch {
            try {
                refreshCloud()
                reloadWorkspace()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "보드를 읽지 못했어요."
            } finally {
                refreshingCloud = false
                busy = false
            }
        }
    }

    LaunchedEffect(activeShared?.ownerUserId, currentBoard?.id, currentBoard?.backgroundType, currentBoard?.backgroundValue) {
        if (activeShared == null) {
            boardBackgroundBitmap = runCatching { store.loadBoardBackgroundBitmap(currentBoard) }.getOrNull()
        }
    }

    // 사진의 배경을 제거하고 결과를 편집 화면에 전달
    fun process(bitmap: Bitmap) {
        scope.launch {
            busy = true
            try {
                val result = cutOut(bitmap)
                original = result; editing = result
            } catch (e: Exception) {
                error = "배경을 제거하지 못했어요. 처음 사용 시 모델 다운로드를 위해 인터넷 연결이 필요합니다. 잠시 후 다시 시도해주세요."
            } finally { busy = false }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try { process(store.decode(uri)) } catch (e: Exception) { busy = false; error = "사진을 열지 못했어요." }
        }
    }
    val backgroundPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val targetId = backgroundEditingBoardId ?: return@rememberLauncherForActivityResult
        if (uri != null) scope.launch {
            backgroundSaving = true
            backgroundError = null
            try {
                boards = store.updateBoardImageBackground(targetId, uri)
                backgroundEditingBoardId = null
            } catch (e: Exception) {
                backgroundError = e.message ?: "배경 사진을 적용하지 못했어요."
            } finally {
                backgroundSaving = false
            }
        }
    }
    // 처리 중이 아닐 때 시스템 사진 선택 화면 열기
    fun pick() { if (!busy) picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    // 선택한 내 보드로 전환하고 해당 보드의 스티커 목록 복원
    fun switchBoard(board: Board) {
        if (activeShared == null && board.id == activeBoardId) {
            managingBoards = false
            return
        }
        scope.launch {
            busy = true
            try {
                activeShared = null
                stickers = store.openBoard(board.id)
                activeBoardId = board.id
                boardBackgroundBitmap = store.loadBoardBackgroundBitmap(board)
                selected = null
                pinMode = false
                selectedPinnedId = null
                managingBoards = false
            } catch (e: Exception) {
                error = "보드를 열지 못했어요."
            } finally {
                busy = false
            }
        }
    }

    // 스티커의 고정 배치 상태를 메모리와 로컬 또는 공동 보드 서버에 반영
    fun applyPlacement(sticker: Sticker, placement: StickerPlacement, persist: Boolean) {
        stickers = stickers.map { if (it.id == sticker.id) it.copy(placement = placement) else it }
        if (selected?.id == sticker.id) selected = selected?.copy(placement = placement)
        if (persist) {
            val shared = activeShared
            if (shared != null) {
                scope.launch {
                    runCatching {
                        cloud.updateSharedPlacement(shared.ownerUserId, shared.board.id, sticker.id, placement)
                    }.onFailure { error = "공동 보드 스티커 배치를 저장하지 못했어요." }
                }
            } else {
                val boardId = activeBoardId
                scope.launch {
                    runCatching { store.savePlacement(boardId, sticker.id, placement) }
                        .onFailure { error = "스티커 배치를 저장하지 못했어요." }
                }
            }
        }
    }

    // 지정한 스티커의 겹침 순서를 현재 보드의 가장 앞으로 이동
    fun bringToFront(sticker: Sticker) {
        val maxZ = stickers.maxOfOrNull { it.placement.zIndex } ?: 0
        applyPlacement(sticker, sticker.placement.copy(zIndex = maxZ + 1), persist = true)
    }

    // 지정한 스티커의 겹침 순서를 현재 보드의 가장 뒤로 이동
    fun sendToBack(sticker: Sticker) {
        val minZ = stickers.minOfOrNull { it.placement.zIndex } ?: 0
        applyPlacement(sticker, sticker.placement.copy(zIndex = minZ - 1), persist = true)
    }

    // 핀 모드에서 스티커의 핀 고정 상태를 전환하고 현재 위치를 저장
    fun toggleStickerPin(sticker: Sticker, relX: Float, relY: Float) {
        val nextFixed = !sticker.placement.fixed
        val nextZ = if (nextFixed) (stickers.maxOfOrNull { it.placement.zIndex } ?: 0) + 1 else 0
        val nextPlacement = if (nextFixed) {
            sticker.placement.copy(
                fixed = true,
                x = relX,
                y = relY,
                zIndex = nextZ
            )
        } else {
            sticker.placement.copy(
                fixed = false,
                x = relX,
                y = relY,
                zIndex = 0
            )
        }
        applyPlacement(sticker, nextPlacement, persist = true)
        selectedPinnedId = if (nextFixed) sticker.id else if (selectedPinnedId == sticker.id) null else selectedPinnedId
    }

    // 선택한 스티커의 태그 편집 대화상자를 열기
    fun openTagEditor(sticker: Sticker) {
        tagEditingSticker = sticker
        tagEditingInitialIds = null
        scope.launch {
            runCatching { store.loadStickerTagIds(sticker.id) }
                .onSuccess { tagEditingInitialIds = it }
                .onFailure {
                    tagEditingSticker = null
                    error = "태그 정보를 읽지 못했어요."
                }
        }
    }

    // 출력 서비스 신청 화면을 열고 전체 스티커와 기존 신청 내역을 로드
    fun openPrintScreen() {
        managingBoards = false
        pinMode = false
        selectedPinnedId = null
        printing = true
        scope.launch {
            runCatching {
                allStickersForPrint = store.load()
                printRequests = store.loadPrintRequests()
            }.onFailure {
                error = "출력 신청 정보를 읽지 못했어요."
            }
        }
    }

    BackHandler(
        showMembersDialog ||
            showShareDialog ||
            showFriendsDialog ||
            showAuthDialog ||
            showAccountDialog ||
            printing ||
            backgroundEditingBoardId != null ||
            tagEditingSticker != null ||
            pinMode ||
            selected != null ||
            managingBoards ||
            editing != null ||
            camera ||
            grid
    ) {
        when {
            showMembersDialog -> showMembersDialog = false
            showShareDialog -> showShareDialog = false
            showFriendsDialog -> showFriendsDialog = false
            showAuthDialog -> showAuthDialog = false
            showAccountDialog -> showAccountDialog = false
            printing -> printing = false
            backgroundEditingBoardId != null -> if (!backgroundSaving) backgroundEditingBoardId = null
            tagEditingSticker != null -> { tagEditingSticker = null; tagEditingInitialIds = null }
            pinMode -> { pinMode = false; selectedPinnedId = null }
            selected != null -> selected = null
            managingBoards -> managingBoards = false
            editing != null -> { editing = null; original = null }
            grid -> grid = false
            else -> camera = false
        }
    }
    // 전체 화면의 검정 배경 위에 상세·보드 관리·로딩 화면을 겹쳐 표시
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // 상단 메뉴, 본문, 하단 전환 버튼을 세로로 배치하고 덮개 화면이 열리면 배경 흐림 처리
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .then(if (selected != null || managingBoards || printing || showAuthDialog || showFriendsDialog) Modifier.blur(20.dp) else Modifier)
        ) {
            if (editing == null) {
                val pendingFriendCount = friendsState.incoming.size
                val pendingInviteCount = invitesState.incoming.count { it.status == "pending" }
                val totalPendingSocial = pendingFriendCount + pendingInviteCount
                // 받은 친구 요청이나 보드 초대가 있으면 메인 화면 상단에 알림 배너 표시
                if (!camera && authSession != null && totalPendingSocial > 0) {
                    val notice = buildList {
                        if (pendingFriendCount > 0) add("친구 요청 ${pendingFriendCount}건")
                        if (pendingInviteCount > 0) add("보드 초대 ${pendingInviteCount}건")
                    }.joinToString(" · ")
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF2B2C30))
                            .border(1.dp, Lime.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                            .clickable { openFriends(initialTab = 2) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "새 $notice 도착",
                            color = Lime,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text("확인", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                // 하단 전환 버튼 위의 남은 공간에 현재 선택한 화면을 표시
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (camera) {
                        CameraScreen(onPhoto = ::process, onGallery = ::pick, onError = { error = it })
                    } else {
                        val session = authSession
                        val accountLabel = if (session != null) {
                            "@${session.nickname} ${if (cloudOnline) "ON" else "OFF"}"
                        } else {
                            "로그인하기"
                        }
                        CollectionScreen(
                            board = currentBoard,
                            boardKey = activeShared?.let { "${it.ownerUserId}:${it.board.id}" } ?: currentBoard?.id,
                            boardBackgroundBitmap = boardBackgroundBitmap,
                            stickers = stickers,
                            sharedMembers = activeBoardMembers,
                            friendBadges = friendHighlightBadges,
                            pinMode = pinMode,
                            selectedPinnedId = selectedPinnedId,
                            grid = grid,
                            loaded = loaded,
                            accountLabel = accountLabel,
                            accountOnline = session == null || cloudOnline,
                            accountEnabled = loaded && !busy && !refreshingCloud && !pinMode && selected == null && !managingBoards && !printing,
                            onAccountClick = {
                                if (session == null) showAuthDialog = true else showAccountDialog = true
                            },
                            onShowMembers = { showMembersDialog = true },
                            onManageBoards = {
                                pinMode = false
                                selectedPinnedId = null
                                managingBoards = true
                                if (authSession != null) scope.launch { refreshSocial() }
                            },
                            onTogglePinMode = {
                                if (pinMode) {
                                    pinMode = false
                                    selectedPinnedId = null
                                } else {
                                    grid = false
                                    pinMode = true
                                    selectedPinnedId = null
                                }
                            },
                            onShareBoard = {
                                if (activeShared != null) showMembersDialog = true else openShareBoard()
                            },
                            onAdd = ::pick,
                            onToggleGrid = {
                                pinMode = false
                                selectedPinnedId = null
                                grid = !grid
                            },
                            onSelect = { selected = it },
                            onEditTags = { target ->
                                if (activeShared == null) openTagEditor(target)
                            },
                            onTogglePin = ::toggleStickerPin,
                            onSelectPinned = { selectedPinnedId = it },
                            onPlacementChange = ::applyPlacement,
                            onBringToFront = ::bringToFront,
                            onSendToBack = ::sendToBack,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                // 화면 하단 좌측에 출력 신청, 중앙에 카메라·수집함 전환, 우측에 친구 관리 버튼을 배치
                Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)) {
                    if (!camera) {
                        Box(Modifier.align(Alignment.CenterStart)) {
                            RoundButton("🖨", "출력 신청", size = 48, onClick = ::openPrintScreen)
                        }
                    }
                    // 화면 아래 중앙에 카메라와 수집함 전환 버튼을 나란히 배치
                    Row(
                        Modifier
                            .align(Alignment.Center)
                            .border(2.dp, Lime, CircleShape)
                            .padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ModeButton("▣", "카메라", camera) { pinMode = false; selectedPinnedId = null; camera = true }
                        ModeButton("☺", "수집함", !camera) { camera = false }
                    }
                    if (!camera) {
                        Box(Modifier.align(Alignment.CenterEnd)) {
                            RoundButton("👥", "친구 관리", size = 48, onClick = { openFriends(if (totalPendingSocial > 0) 2 else 0) })
                            if (authSession != null && totalPendingSocial > 0) {
                                // 대기 중인 친구 요청·보드 초대 개수 배지 표시
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFFF6B6B))
                                        .border(1.5.dp, Color.Black, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        if (totalPendingSocial > 9) "9+" else "$totalPendingSocial",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                StickerEditor(requireNotNull(editing), onEdit = { editing = it }, onReset = { editing = original },
                    onCancel = { editing = null; original = null }, onSave = {
                        if (!busy) scope.launch {
                            busy = true
                            try {
                                val image = withContext(Dispatchers.Default) { outlined(requireNotNull(editing)) }
                                val shared = activeShared
                                val sticker = if (shared != null) {
                                    cloud.addStickerToSharedBoard(shared.ownerUserId, shared.board.id, image, stickers.size)
                                } else {
                                    store.add(image, stickers, activeBoardId)
                                }
                                stickers = stickers + sticker; editing = null; original = null; camera = false; grid = false
                            } catch (e: Exception) { error = e.message ?: "저장하지 못했어요." }
                            finally { busy = false }
                        }
                    })
            }
        }
        if (managingBoards) {
            BoardManager(
                boards = boards,
                activeBoardId = activeBoardId,
                sharedBoards = sharedBoards,
                activeSharedKey = activeShared?.let { "${it.ownerUserId}:${it.board.id}" },
                onSelect = ::switchBoard,
                onSelectShared = ::openSharedBoard,
                onCreate = { name ->
                    val (updatedBoards, created) = store.createBoard(name, switchToBoard = true)
                    activeShared = null
                    boards = updatedBoards
                    activeBoardId = created.id
                    stickers = emptyList()
                    selected = null
                    pinMode = false
                    selectedPinnedId = null
                },
                onRename = { board, name ->
                    boards = store.renameBoard(board.id, name)
                },
                onEditBackground = { board ->
                    backgroundError = null
                    backgroundEditingBoardId = board.id
                },
                onOpenPrint = ::openPrintScreen,
                onInspectDelete = { board ->
                    store.inspectBoardDelete(board.id)
                },
                onDelete = { board, action ->
                    val snapshot = store.deleteBoard(board.id, activeBoardId, action)
                    boards = snapshot.boards
                    activeBoardId = snapshot.activeBoardId
                    stickers = snapshot.stickers
                    selected = null
                    pinMode = false
                    selectedPinnedId = null
                },
                onClose = { managingBoards = false }
            )
        }
        if (printing) {
            PrintRequestScreen(
                boards = boards,
                activeBoardId = activeBoardId,
                allStickers = allStickersForPrint,
                requests = printRequests,
                onLoadBoardStickerIds = { boardId -> store.loadBoardStickerIds(boardId) },
                onSubmit = { draft ->
                    val (updated, saved) = store.submitPrintRequest(draft)
                    printRequests = updated
                    saved
                },
                onDeleteRequest = { id ->
                    printRequests = store.deletePrintRequest(id)
                },
                onClose = { printing = false }
            )
        }
        backgroundEditingBoard?.let { targetBoard ->
            BoardBackgroundDialog(
                board = targetBoard,
                saving = backgroundSaving,
                error = backgroundError,
                onSelectPreset = { presetKey ->
                    scope.launch {
                        backgroundSaving = true
                        backgroundError = null
                        try {
                            boards = store.updateBoardPresetBackground(targetBoard.id, presetKey)
                            backgroundEditingBoardId = null
                        } catch (e: Exception) {
                            backgroundError = e.message ?: "배경을 변경하지 못했어요."
                        } finally {
                            backgroundSaving = false
                        }
                    }
                },
                onPickPhoto = {
                    if (!backgroundSaving) {
                        backgroundPhotoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                },
                onDismiss = { if (!backgroundSaving) backgroundEditingBoardId = null }
            )
        }
        val tagTarget = tagEditingSticker
        val tagInitialIds = tagEditingInitialIds
        if (tagTarget != null && tagInitialIds != null) {
            StickerTagsDialog(
                stickerTitle = tagTarget.title,
                tagBoards = tagBoards,
                initialTagIds = tagInitialIds,
                onCreateTagBoard = { name ->
                    val (updatedBoards, created) = store.createBoard(name, switchToBoard = false)
                    boards = updatedBoards
                    created
                },
                onSaveTags = { chosenIds ->
                    stickers = store.updateStickerTags(tagTarget.id, chosenIds, activeBoardId)
                    if (stickers.none { it.id == tagTarget.id }) {
                        if (selected?.id == tagTarget.id) selected = null
                        if (selectedPinnedId == tagTarget.id) selectedPinnedId = null
                    }
                },
                onDismiss = {
                    tagEditingSticker = null
                    tagEditingInitialIds = null
                }
            )
        }
        selected?.let { item ->
            StickerDetail(
                sticker = item,
                onSaveMemo = { memo ->
                    val shared = activeShared
                    if (shared != null) {
                        cloud.updateSharedMemo(shared.ownerUserId, shared.board.id, item.id, memo)
                        val updated = stickers.map { if (it.id == item.id) it.copy(memo = memo) else it }
                        stickers = updated
                        selected = updated.first { it.id == item.id }
                    } else {
                        val updated = store.updateMemo(item.id, memo, stickers)
                        stickers = updated
                        selected = updated.first { it.id == item.id }
                    }
                },
                onClose = { selected = null },
                onDelete = {
                    if (activeShared != null) {
                        error = "공동 보드의 스티커는 소유자만 삭제할 수 있어요."
                    } else scope.launch {
                        try {
                            store.delete(item)
                            stickers = stickers.filterNot { it.id == item.id }
                            if (selectedPinnedId == item.id) selectedPinnedId = null
                            selected = null
                        } catch (e: Exception) {
                            error = "삭제하지 못했어요."
                        }
                    }
                }
            )
        }
        if (showAuthDialog) {
            AuthDialog(
                onLogin = { username, password ->
                    val session = cloud.login(username, password)
                    authSession = session
                    showAuthDialog = false
                    scope.launch {
                        refreshingCloud = true
                        busy = true
                        try {
                            cloud.pullServerOnly()
                            cloudOnline = true
                            reloadWorkspace()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            cloudOnline = false
                        } finally {
                            refreshingCloud = false
                            busy = false
                        }
                    }
                },
                onSignup = { username, password, nickname ->
                    val session = cloud.signup(username, password, nickname)
                    authSession = session
                    showAuthDialog = false
                    scope.launch {
                        refreshingCloud = true
                        busy = true
                        try {
                            refreshCloud()
                            reloadWorkspace()
                        } finally {
                            refreshingCloud = false
                            busy = false
                        }
                    }
                },
                onDismiss = { showAuthDialog = false }
            )
        }
        val activeSession = authSession
        if (showAccountDialog && activeSession != null) {
            AccountDialog(
                session = activeSession,
                online = cloudOnline,
                syncBusy = busy || refreshingCloud,
                onUpdateNickname = { nextNickname ->
                    authSession = cloud.updateNickname(nextNickname)
                },
                onRefresh = ::manualCloudRefresh,
                onLogout = {
                    showAccountDialog = false
                    scope.launch {
                        busy = true
                        try {
                            cloud.logout()
                            authSession = null
                            cloudOnline = false
                            friendsState = FriendsState()
                            invitesState = BoardInvitesState()
                            sharedBoards = emptyList()
                            activeShared = null
                            stickers = emptyList()
                            boards = emptyList()
                            activeBoardId = HOME_BOARD_ID
                            selected = null
                            pinMode = false
                            selectedPinnedId = null
                            allStickersForPrint = emptyList()
                            printRequests = emptyList()
                            boardBackgroundBitmap = null
                            reloadWorkspace()
                        } finally {
                            busy = false
                        }
                    }
                },
                onDismiss = { showAccountDialog = false }
            )
        }
        if (showFriendsDialog && activeSession != null) {
            FriendManagerDialog(
                friendsState = friendsState,
                invitesState = invitesState,
                loading = socialLoading,
                initialTab = friendsInitialTab,
                onSearch = { query -> cloud.searchUsersByNickname(query) },
                onSendRequest = { nick ->
                    val res = cloud.sendFriendRequest(nick)
                    friendsState = cloud.listFriends()
                    res
                },
                onRespondRequest = { id, accept ->
                    cloud.respondFriendRequest(id, accept)
                    friendsState = cloud.listFriends()
                },
                onRemoveFriend = { friendUserId ->
                    cloud.removeFriend(friendUserId)
                    friendsState = cloud.listFriends()
                },
                onRespondInvite = { inviteId, accept ->
                    cloud.respondBoardInvite(inviteId, accept)
                    invitesState = cloud.listBoardInvites()
                    sharedBoards = cloud.listSharedBoards()
                },
                onRefresh = ::refreshSocial,
                onClose = { showFriendsDialog = false }
            )
        }
        val shareBoard = currentBoard
        if (showShareDialog && activeSession != null && shareBoard != null) {
            BoardInviteDialog(
                board = shareBoard,
                friendsState = friendsState,
                invitesState = invitesState,
                loading = socialLoading,
                onSendInvite = { toUserId, boardId, boardName ->
                    cloud.sendBoardInvite(toUserId, boardId, boardName)
                    invitesState = cloud.listBoardInvites()
                },
                onRemoveInvite = { inviteId ->
                    cloud.removeBoardInvite(inviteId)
                    invitesState = cloud.listBoardInvites()
                },
                onOpenFriends = { openFriends(0) },
                onDismiss = { showShareDialog = false }
            )
        }
        val membersBoard = currentBoard
        if (showMembersDialog && activeSession != null && membersBoard != null && activeBoardMembers.isNotEmpty()) {
            val boardTitle = if (membersBoard.isDefault) membersBoard.name else "#${membersBoard.name}"
            SharedBoardMembersDialog(
                boardTitle = boardTitle,
                members = activeBoardMembers,
                isCurrentUserOwner = activeShared == null,
                onRemoveMember = { inviteId ->
                    cloud.removeBoardInvite(inviteId)
                    invitesState = cloud.listBoardInvites()
                },
                onDismiss = { showMembersDialog = false }
            )
        }
        // 처리 중에는 어두운 덮개를 표시하고 아래 화면의 터치 입력 차단
        if (busy || !loaded) Box(Modifier.fillMaxSize().background(Color(0xCC000000)).clickable(enabled = true, onClick = {}), contentAlignment = Alignment.Center) {
            // 로딩 표시와 대기 안내 문구를 화면 중앙에 세로로 배치
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Lime)
                // 로딩 표시와 안내 문구 사이의 간격
                Spacer(Modifier.height(16.dp))
                Text("잠시만 기다려주세요…", color = Lime)
            }
        }
        error?.let { message -> AlertDialog(onDismissRequest = { error = null }, title = { Text("안내") },
            text = { Text(message) }, confirmButton = { TextButton(onClick = { error = null }) { Text("확인") } }) }
    }
}
