
# Buy or Bye — Frontend (Android)

> 살까, 말까? 고민되는 물건을 올리면 다른 사람들이 **투표와 댓글로 구매 결정을 도와주는** 소셜 앱
> Team 24 · Android (Kotlin / Jetpack Compose)

다른 사람의 결정을 도와주면 포인트를 받고, 그 포인트로 내 위시를 올리는 **순환 구조**가 핵심입니다.

---

## 주요 기능

| 기능 | 설명 |
|---|---|
| 회원가입 · 로그인 | 이메일 가입, 닉네임 중복 확인, 프로필 사진. 가입 시 **200P** 지급 |
| 위시 작성 | 사진, 가격(USD), 카테고리, 마감 시간, 공개 범위(Everyone / Followers) 설정. 작성 시 **−30P** |
| 홈 피드 | Following / All 탭, 카테고리 필터, 6가지 정렬 |
| 투표 | Buy / Bye 투표와 실시간 비율 표시. 위시별 첫 투표 **+10P** |
| 댓글 · AI 요약 | 댓글 작성·수정·삭제(Undo), 댓글을 AI가 한 줄로 요약 |
| 알림 | VOTE · ENDING(마감 1시간 전) · RESULT 알림 |
| 구매 결과 | 작성자가 구매 여부와 후기를 등록하고, 투표 결과와 일치했는지 표시. 첫 구매 결과 **+15P** |
| 마이페이지 | 내 위시, 내 투표, 내 댓글, Liked, Not interested, 포인트 내역 |
| 친구 · 프로필 | 팔로우 / 팔로워, 다른 사용자 프로필 |

---

## 기술 스택

| 구분 | 사용 기술 |
|---|---|
| Language | Kotlin 2.2 |
| UI | Jetpack Compose (Material 3), Navigation Compose |
| 비동기 | Coroutines, Flow (StateFlow) |
| 아키텍처 | MVVM + Repository |
| 이미지 | Coil 3 |
| 테스트 | JUnit4 (단위 테스트), Compose UI Test (계측 테스트) |
| 빌드 | Gradle (Kotlin DSL), Version Catalog (`gradle/libs.versions.toml`) |

- minSdk 26 · targetSdk 36 · compileSdk 37

---

## 실행 방법

### 1. 최종 APK 설치 (권장)

- [BuyOrBye.apk 다운로드](https://github.com/buy-or-bye-team/Frontend/releases/download/v1.0.0/BuyOrBye.apk)
- [Release v1.0.0](https://github.com/buy-or-bye-team/Frontend/releases/tag/v1.0.0)

Android 8.0(API 26) 이상의 기기에 APK를 다운로드하여 설치합니다.
필요한 경우 APK를 다운로드한 앱의 '알 수 없는 앱 설치' 권한을 허용합니다.

해당 APK는 실제 Firebase 서버와 연동된 최종 제출 버전이며, 별도의 개발 환경이나 Firebase 설정 없이 실행할 수 있습니다.

### 2. Source Code 빌드

1. Android Studio (AGP 9.2 이상 지원 버전), JDK 21, Android SDK 37 환경을 준비합니다.
2. Android Studio에서 프로젝트를 엽니다.
3. 프로젝트에 해당하는 Firebase 설정 파일(`google-services.json`)을 별도로 준비하여 `app/` 디렉터리에 배치합니다.
4. Gradle Sync 후 다음 명령어로 Firebase 버전의 APK를 빌드합니다.

```bash
./gradlew assembleDemo
```

| Build Type | 기본 실행 Mode | 용도 |
|---|---|---|
| Debug (`assembleDebug`) | Mock | 개발 및 테스트 |
| Demo (`assembleDemo`) | Firebase | 실제 서버 연동 및 최종 제출 |

> `main` 브랜치에는 최종 Firebase 통합 소스코드가 반영되어 있습니다.
> Firebase 연동에 대한 자세한 내용은 Backend 저장소의 [BACKEND_INTEGRATION_GUIDE.md](https://github.com/buy-or-bye-team/Backend/blob/main/BACKEND_INTEGRATION_GUIDE.md)를 참고하세요.

---

## 테스트

```bash
./gradlew testDebugUnitTest          # 단위 테스트 (ViewModel, 입력 검증, Repository)
./gradlew connectedDebugAndroidTest  # Compose UI 테스트 (에뮬레이터/기기 필요)
```

- 단위 테스트: 로그인·회원가입 검증, 위시 작성 검증, 마감 시간 계산, 홈 피드 ViewModel, 팔로우 상태 등
- UI 테스트: 로그인, 회원가입, 홈 피드, 위시 작성, 상세, 알림, 마이페이지, 내비게이션 흐름
- 통합 개발 단계 검증 결과: **490 JVM tests passed**, 이후 주요 기능 회귀 테스트와 실기기 UAT 진행

---

- 폰트: Inter, Noto Sans KR — SIL Open Font License (`app/src/main/assets/licenses/`)
