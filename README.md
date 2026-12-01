# SSU_MP_2team
숭실대학교 2026년 2학기 모바일프로그래밍 9조 팀프로젝트

## 앱 이름: Just Snap It

Kotlin / Jetpack Compose 기반 사진 스티커 수집 및 보드 관리 앱 (패키지: `com.ssu.mp.justsnapit`)

## 파일 구조

```text
app/src/main/java/com/ssu/mp/justsnapit/
├── MainActivity.kt
├── SnapApp.kt
├── data/
│   ├── StickerStore.kt
│   └── StickerDatabase.kt
├── ui/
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
| [MainActivity.kt](app/src/main/java/com/ssu/mp/justsnapit/MainActivity.kt) | 앱 진입점과 기본 다크·스카이 블루 테마를 설정합니다. |
| [SnapApp.kt](app/src/main/java/com/ssu/mp/justsnapit/SnapApp.kt) | 앱 상태와 화면 전환, 보드·태그·핀 모드·출력 신청 및 스티커 저장·삭제 흐름을 관리합니다. |
| [StickerStore.kt](app/src/main/java/com/ssu/mp/justsnapit/data/StickerStore.kt) | 스티커·메모·태그 보드·고정 배치·배경·출력 신청 저장 및 배경 제거·테두리·지우개 처리를 담당합니다. |
| [StickerDatabase.kt](app/src/main/java/com/ssu/mp/justsnapit/data/StickerDatabase.kt) | Room 테이블(v4), 데이터 보존 마이그레이션(v1→v4)과 DAO, 데이터베이스 인스턴스를 정의합니다. |
| [BoardManager.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/board/BoardManager.kt) | 태그 기반 보드 목록·생성·편집·삭제와 스티커 다중 태그 편집 화면을 표시합니다. |
| [BoardBackground.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/board/BoardBackground.kt) | 단색·모눈·점 프리셋과 갤러리 사진 보드 배경 렌더링 및 배경 선택 대화상자를 제공합니다. |
| [CameraScreen.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/camera/CameraScreen.kt) | 카메라 권한, 미리보기, 촬영 및 전후면 전환을 처리합니다. |
| [CollectionScreen.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/collection/CollectionScreen.kt) | 보드 배경, 상단 보드 관리·핀·보기 전환·추가 버튼, 격자 보기 및 빈 상태 안내를 표시합니다. |
| [StickerJar.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/collection/StickerJar.kt) | 스티커의 낙하 애니메이션, 핀 고정·해제, 고정 스티커의 위치·크기·회전·겹침 순서 편집을 처리합니다. |
| [StickerDetail.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/collection/StickerDetail.kt) | 제목, 기기 현지 시간대의 생성 시각, 확대 이미지, 스티커별 메모 작성·표시 및 닫기·삭제 버튼을 표시합니다. |
| [StickerEditor.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/editor/StickerEditor.kt) | 스티커 편집 이미지와 지우개 크기 조절, 원본 복구 및 저장 도구를 표시합니다. |
| [PrintRequestScreen.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/print/PrintRequestScreen.kt) | 출력 대상·옵션 선택과 신청자 정보 입력의 2단계 출력 신청 및 신청 내역 조회를 제공합니다. |
| [RoundButton.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/components/RoundButton.kt) | 아이콘, 크기, 강조 여부와 클릭 동작을 지정하는 공통 원형 버튼입니다. |
| [ModeButton.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/components/ModeButton.kt) | 카메라와 수집함 모드를 전환하고 선택 상태를 표시하는 버튼입니다. |
| [SnapIcon.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/components/SnapIcon.kt) | 선과 도형으로 공통 아이콘을 그립니다. |
| [Color.kt](app/src/main/java/com/ssu/mp/justsnapit/ui/theme/Color.kt) | 스카이 블루 강조 색상을 비롯한 앱 공통 색상 팔레트를 정의합니다. |
| [StickerPhysics.kt](app/src/main/java/com/ssu/mp/justsnapit/physics/StickerPhysics.kt) | 고정되지 않은 스티커의 위치·속도·중력·드래그 및 바닥·벽 충돌을 계산합니다. |

## 기본 구현 범위

- 스카이 블루 테마 기반 UI, 카메라와 수집함 전환
- Photo Picker 사진 선택, CameraX 촬영과 전후면 전환
- ML Kit 피사체 배경 제거, 지우개 크기 조절 및 원본 복구
- 투명 여백 자르기와 흰색 스티커 테두리 생성
- 상단 낙하, 바닥/벽 반사, 드래그와 놓기, 클릭 상세 보기
- 스티커별 메모 작성·수정·삭제 및 격자 보기
- 태그 기반 보드 관리(태그 없는 스티커는 기본 `Home` 보드, 태그별 `#태그` 보드 다중 배치, 최근 방문 보드 복원, 태그 삭제 시 단독/다중 태그 분기 처리)
- 핀(Pin) 모드(전용 핀 버튼으로 스티커 고정·해제, 고정된 스티커의 상대 위치·크기·회전·겹침 순서 저장 및 복원)
- 보드 배경 설정(단색·모눈·점 프리셋, 기본값 `크림 점`, 갤러리 사진 배경 지원)
- 출력 서비스 신청 흐름(보드 전체 또는 보드별 개별 스티커 선택, 마감·크기·수량 설정, 2단계 신청 작성 및 로컬 신청 내역 관리)
- 생성일 확인, 삭제, 앱 재실행 후 로컬 데이터 유지

스티커 PNG는 앱 내부 `files/stickers` 폴더에, 사용자 배경 사진은 `files/board_backgrounds` 폴더에 저장하며, 스티커·메모·태그 보드·고정 배치·출력 신청 정보는 Room의 `stickers.db`(스키마 v4, v1→v4 데이터 보존 마이그레이션 지원)에 저장합니다.
SharedPreferences의 수집함은 최초 접근 때 트랜잭션으로 가져오며, 완료 상태도 데이터베이스에 함께 기록합니다. 설정 파일은 보관하되 완료 후에는 다시 가져오지 않습니다.
스티커·보드·태그 배치·출력 신청의 추가·수정·삭제 시 `pendingSync`를 표시합니다. 삭제한 스티커는 목록에서 숨기고 이미지 파일을 지우며, 삭제 기록은 서버 반영을 위해 남깁니다. 실제 서버 통신과 동기화 처리는 아직 구현하지 않았습니다.
이미지 파일명은 `SnappedAt20261102053025-UTC-a8f31c92.png` 형식입니다. UTC(협정 세계시) 저장 시각과 8자리 소문자 16진수 난수를 사용하며, 동일한 파일명이나 식별자가 있으면 난수를 다시 생성하여 재시도합니다.
이 형식의 식별자와 일치하는 파일만 불러옵니다. 파일명과 화면 표시 이름은 별개이며 사용자가 원하는 이름으로 수정할 수 있습니다.
이미지는 목록을 불러올 때 디코딩하며, 큰 컬렉션을 위한 이미지 캐시는 후속 범위입니다.

## 추가 할 사항

- ML Kit Subject Segmentation은 베타이며 Google Play services가 필요합니다. 최초 모델 다운로드에는 인터넷이 필요합니다.
- 배경 제거 결과는 사진에 따라 다릅니다. 모델 다운로드/처리 실패 시 안내를 표시합니다.
- 낙하와 드래그는 단순 물리 구현입니다. 스티커 간 충돌과 기울기 센서는 추후 구현해야 합니다.
- 서버 통신 및 동기화(`pendingSync` 반영·인증·충돌 해결), 친구에게 스티커 선물하기, 공동 보드, 편집 확대/축소와 복원 브러시는 후속 범위입니다.

## 협업

`main`/`master`에서 직접 개발하지 않고 작업 브랜치에서 변경한 뒤 push하며, PR(Pull Request)로 통합합니다.
