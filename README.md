# SSU_MP_2team
숭실대학교 2026년 2학기 모바일프로그래밍 9조 팀프로젝트

## 앱 이름: Just Snap It

Kotlin / Jetpack Compose 기반 사진 스티커 수집, 개인·공유 보드 협업 및 클라우드 동기화 앱 (패키지: `com.ssu.mp.justsnapit`)

## 파일 구조

```text
app/src/main/java/com/ssu/mp/justsnapit/
├── MainActivity.kt
├── SnapApp.kt
├── data/
│   ├── StickerStore.kt
│   ├── StickerDatabase.kt
│   └── remote/
│       ├── ApiClient.kt
│       ├── AuthStore.kt
│       ├── SnapshotCodec.kt
│       ├── SyncManager.kt
│       └── WorkspaceMerge.kt
├── ui/
│   ├── auth/
│   │   └── AuthDialog.kt
│   ├── board/
│   │   ├── BoardManager.kt
│   │   └── BoardBackground.kt
│   ├── camera/
│   │   └── CameraScreen.kt
│   ├── collection/
│   │   ├── CollectionScreen.kt
│   │   ├── StickerJar.kt
│   │   └── StickerDetail.kt
│   ├── editor/
│   │   └── StickerEditor.kt
│   ├── print/
│   │   └── PrintRequestScreen.kt
│   ├── social/
│   │   └── FriendManager.kt
│   ├── components/
│   │   ├── RoundButton.kt
│   │   ├── ModeButton.kt
│   │   └── SnapIcon.kt
│   └── theme/
│       ├── Color.kt
│       ├── Theme.kt
│       └── Type.kt
└── physics/
    └── StickerPhysics.kt
```

| 파일 | 설명 |
|---|---|
| [MainActivity.kt](app/src/main/java/com/ssu/mp/justsnapit/MainActivity.kt) | 앱 진입점과 기본 다크·소프트 오프화이트 테마를 설정합니다. |
| [SnapApp.kt](app/src/main/java/com/ssu/mp/justsnapit/SnapApp.kt) | 앱 상태와 화면 전환, 계정·친구·공유 보드 실시간 폴링(5초), 핀 모드, 출력 신청 및 스티커 저장·삭제 흐름을 관리합니다. |
| [StickerStore.kt](app/src/main/java/com/ssu/mp/justsnapit/data/StickerStore.kt) | 스티커·메모·태그 보드·고정 배치·고화질 배경·출력 신청 저장 및 배경 제거·테두리·지우개 처리를 담당합니다. |
| [StickerDatabase.kt](app/src/main/java/com/ssu/mp/justsnapit/data/StickerDatabase.kt) | Room 테이블(v4), 데이터 보존 마이그레이션(v1→v4)과 DAO, 데이터베이스 인스턴스를 정의합니다. |
| [ApiClient.kt](app/src/main/java/com/ssu/mp/justsnapit/data/remote/ApiClient.kt) | Azure 백엔드(FastAPI + MySQL)의 인증, 닉네임, 동기화, 친구, 보드 초대, 공유 보드 및 온라인 상태 API 호출을 처리합니다. |
| [AuthStore.kt](app/src/main/java/com/ssu/mp/justsnapit/data/remote/AuthStore.kt) | 로그인 토큰, 계정 정보, 닉네임 및 로컬 인증 세션을 저장·복원합니다. |
| [SnapshotCodec.kt](app/src/main/java/com/ssu/mp/justsnapit/data/remote/SnapshotCodec.kt) | 로컬 Room 데이터와 서버 동기화 스냅샷 JSON 간 직렬화·역직렬화를 담당합니다. |
| [SyncManager.kt](app/src/main/java/com/ssu/mp/justsnapit/data/remote/SyncManager.kt) | 로그인 시 서버 기준 동기화, 오프라인→온라인 3-way 병합, 공유 보드 조회·추가·배치·메모 반영 및 변경 감지를 수행합니다. |
| [WorkspaceMerge.kt](app/src/main/java/com/ssu/mp/justsnapit/data/remote/WorkspaceMerge.kt) | 로컬·서버·직전 기준 스냅샷 간의 3-way 병합 규칙을 계산합니다. |
| [AuthDialog.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/auth/AuthDialog.kt) | 로그인·회원가입 화면과 계정 정보·닉네임 변경·로그아웃 대화상자를 제공합니다. |
| [BoardManager.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/board/BoardManager.kt) | 내 보드와 수락된 공동 보드 목록, 보드 생성·편집·삭제, 보드 공유(초대) 및 스티커 다중 태그 편집을 제공합니다. |
| [BoardBackground.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/board/BoardBackground.kt) | 단색·모눈·점 프리셋과 고화질 갤러리 사진 보드 배경 렌더링 및 배경 선택 대화상자를 제공합니다. |
| [CameraScreen.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/camera/CameraScreen.kt) | 카메라 권한, 미리보기, 탭 초점(포커스 링), 핀치 줌, 고화질 촬영 및 전후면 전환을 처리합니다. |
| [CollectionScreen.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/collection/CollectionScreen.kt) | 상단 헤더(타이틀·로그인/온라인 상태), 보드 영역, 공유 보드 참여자·온라인 배지(`👥 N · ● M ON`), 격자 보기 및 각종 액션 버튼을 표시합니다. |
| [StickerJar.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/collection/StickerJar.kt) | 물리 루프 기반 스티커 낙하·충돌·기울기 반응, 핀 고정·해제(크기 유지·핀 배지 상시 표시), 친구 추가 스티커 5분 초록 테두리 및 따라다니는 `@닉네임` 배지를 렌더링합니다. |
| [StickerDetail.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/collection/StickerDetail.kt) | 제목, 기기 현지 시간대의 생성 시각, 확대 이미지, 스티커별 메모 작성·표시 및 닫기·삭제 버튼을 표시합니다. |
| [StickerEditor.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/editor/StickerEditor.kt) | 스티커 편집 이미지와 지우개 크기 조절, 원본 복구 및 저장 도구를 표시합니다. |
| [PrintRequestScreen.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/print/PrintRequestScreen.kt) | 출력 대상·옵션 선택(`Small 약 3cm`, `Normal 약 5cm`, `Big 약 8cm`)과 신청자 정보 입력의 2단계 출력 신청 및 내역 조회를 제공합니다. |
| [FriendManager.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/social/FriendManager.kt) | 친구 검색·요청·수락/거절, 보드 초대 관리(소유자 추방 포함), 온라인(`ON/OFF`) 표시 및 Owner 상단 고정 공유 보드 참여자 목록을 제공합니다. |
| [RoundButton.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/components/RoundButton.kt) | 아이콘, 크기, 강조 여부와 클릭 동작을 지정하는 공통 원형 버튼입니다. |
| [ModeButton.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/components/ModeButton.kt) | 카메라와 수집함 모드를 전환하고 선택 상태를 표시하는 버튼입니다. |
| [SnapIcon.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/components/SnapIcon.kt) | 선과 도형으로 공통 아이콘을 그립니다. |
| [Color.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/theme/Color.kt) | 소프트 오프화이트(`#F2F2F5`)와 다크 차콜(`#2B2C30`)을 비롯한 앱 공통 색상 팔레트를 정의합니다. |
| [StickerPhysics.kt](app/src/main/java/com/ssu/mp/justsnapit/physics/StickerPhysics.kt) | 스티커 간 충돌, 고정 스티커 장애물 충돌, 화면 회전 보정 기울기 중력 및 드래그 물리를 계산합니다. |

## 주요 구현 기능

- **UI 및 테마**: 다크 배경과 소프트 오프화이트 강조 테마, 보드 세로 공간을 극대화한 상단 1줄 헤더(`Just Snap It!` + `로그인하기` / `@닉네임 ON/OFF`), 카메라·수집함 전환
- **카메라 및 고화질 스티커 제작**: CameraX 고화질 촬영(`CAPTURE_MODE_MAXIMIZE_QUALITY`), 탭 초점(포커스 링), 핀치 줌, 전후면 전환, Photo Picker 사진 선택, ML Kit 피사체 배경 제거, 지우개 보정·원본 복구, 고해상도 흰색 스티커 테두리 생성
- **스티커 물리 및 인터랙션**: 통합 프레임 루프 기반 낙하·반사·드래그, 스티커 간 충돌 및 고정 스티커 장애물 충돌, 기기 방향 보정 기울기 중력 센서 반응, 클릭 시 상세 보기 및 스티커별 메모 작성·수정·삭제, 격자 보기
- **태그 기반 보드 및 핀(Pin) 모드**: 기본 `Home` 보드와 `#태그` 보드 다중 배치, 핀 버튼으로 스티커 고정·해제(고정 상태 핀 배지 상시 표시, 해제 시 조절한 크기 유지, 위치·크기·회전·겹침 순서 저장·복원), 단색·모눈·점 프리셋(기본 `크림 점`) 및 고화질 갤러리 사진 배경
- **계정 및 클라우드 동기화 (Azure FastAPI + MySQL)**: 회원가입·로그인·로그아웃, 고유 닉네임 설정·수정, 최초 로그인 시 서버 기준 동기화, 오프라인→온라인 전환 시 3-way 병합, 로그아웃 시 로컬 데이터 초기화
- **친구 및 실시간 공유 보드 협업**:
  - 친구 검색·요청·수락 및 보드 초대·참여자 관리, 홈 화면 수신 알림 배너
  - 수락한 공유 보드를 `공동 보드`로 표시하며 참여 친구도 스티커 추가·핀 고정·메모 수정 가능
  - 보드 좌측 상단 참여자 버튼(`👥 N · ● M ON`)으로 온라인 인원 즉시 확인 및 참여자 팝업(Owner 최상단 고정 + `ON/OFF` 표시)
  - 5초 주기 자동 폴링으로 앱 재시작 없이 공유 보드 변경 사항과 온라인 상태 실시간 반영
  - 친구가 추가한 스티커는 5분간 선명한 초록색(`#22C55E`) 외곽선과 스티커를 따라 움직이는 `@친구닉네임` 배지로 강조
- **출력 서비스 신청**: 보드 전체 또는 개별 스티커 선택, 크기(`Small`/`Normal`/`Big`)·마감·수량 설정, 2단계 신청 작성 및 로컬 신청 내역 관리

## 저장 및 동기화 구조

- 스티커 PNG는 앱 내부 `files/stickers` 폴더에, 사용자 배경 사진은 `files/board_backgrounds` 폴더에 저장하며, 스티커·메모·태그 보드·고정 배치·출력 신청 정보는 Room의 `stickers.db`(스키마 v4, v1→v4 데이터 보존 마이그레이션 지원)에 저장합니다.
- 이미지 파일명은 `SnappedAt20261102053025-UTC-a8f31c92.png` 형식(UTC 14자리 + 8자리 소문자 16진수 난수)을 사용하며, 중복 시 난수를 재생성합니다.
- SharedPreferences의 기존 수집함은 최초 접근 시 트랜잭션으로 Room에 이전하며, 완료 후에는 재가져오기를 생략합니다.
- 로컬 변경 시 `pendingSync`를 기록하고 로그인 상태에서 Azure 백엔드와 동기화합니다. 삭제한 스티커는 목록에서 숨기고 이미지 파일을 제거하며 삭제 기록은 서버 반영을 위해 보관합니다.

## 협업

`main`/`master`에서 직접 개발하지 않고 작업 브랜치에서 변경한 뒤 push하며, PR(Pull Request)로 통합합니다.
