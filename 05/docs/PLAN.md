# PLAN: 버튼으로 시간 듣기 앱

> 상태: **승인됨 (2026-11-29)** — Phase 0 PoC 진행 중
> 근거 문서: [PRD.md](./PRD.md) — 아래 `PRD §n`, `FR-x.y`는 이 문서를 가리킨다.

## 0. 요약

PRD의 핵심 위험은 "화면이 꺼진 상태에서 볼륨 키를 앱이 받을 수 있는가"(PRD §7, §8)다. 이것이 안 되면 나머지는 의미가 없으므로 **Phase 0 PoC를 먼저 끝내고 Go/No-Go를 판단**한 뒤 본 구현에 들어간다. 입력 판정과 안내 문구는 Android에 의존하지 않는 순수 Kotlin으로 분리해 단위 테스트로 PRD 표(입력 판정 예시 6개, 안내 문구 규격)를 그대로 검증한다.

## 1. 요구사항 요약

| 영역 | PRD 근거 | 계획상 담당 컴포넌트 |
|---|---|---|
| 볼륨 키 감지(화면 꺼짐) | FR-1.1, FR-1.8, §7 | `VolumeKeyService`(FGS `specialUse`) + `MediaSessionCompat` + `VolumeProviderCompat` |
| 한 번/두 번/길게 누르기 판정 | FR-1.2~1.7, 입력 판정 예시 | `PressClassifier` (순수 Kotlin) |
| 알람 음량 조절 | FR-1.3, §7 | `AlarmVolumeController` (`AudioManager.adjustStreamVolume(STREAM_ALARM)`) |
| 현재 시각 TTS | FR-2.1~2.4 | `TimeAnnouncer` (`TextToSpeech`, `USAGE_ALARM`, `QUEUE_FLUSH`) |
| 안내 문구 생성 | FR-2 안내 문구 규격 | `TimePhraseFormatter` (순수 Kotlin) |
| 12/24시간제 | FR-3.1~3.2 | `SettingsRepository` (DataStore), 기본값 `DateFormat.is24HourFormat()` |
| 한국어/영어 | FR-4.1~4.3 | `SettingsRepository` + `AppCompatDelegate.setApplicationLocales()` |
| 서비스 켜기/끄기, 상시 알림 | FR-5.1~5.2 | `MainScreen` 스위치 → `VolumeKeyService` 시작/중지 |
| 재부팅 복구 | FR-5.3 | `BootReceiver` (FGS 타입 `specialUse`, §6 R1) |
| 단일 화면 | PRD §5 | `MainScreen` (Jetpack Compose) |

## 2. 기술 선택

| 항목 | 선택 | 이유 |
|---|---|---|
| 언어 | Kotlin | Android 표준 |
| UI | Jetpack Compose, 단일 Activity | 화면 1개(PRD §5) |
| minSdk / targetSdk | 26 / 35 이상 | 26 미만은 FGS·알림 채널 분기가 늘어남. Play 스토어 target 요건 충족 |
| 저장소 | Preferences DataStore | 설정값 3개(PRD §6 데이터) |
| 미디어 | `androidx.media` (`MediaSessionCompat`, `VolumeProviderCompat`) | PRD §7 |
| 테스트 | JUnit5 (순수 로직), Robolectric 없이 실기기 수동 QA | 핵심 위험은 실기기에서만 재현됨 |

권한: `POST_NOTIFICATIONS`(런타임 요청, Android 13+)만 사용자에게 요청한다. `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `RECEIVE_BOOT_COMPLETED`는 설치 시 자동 부여되는 일반 권한이라 PRD §6 "알림 권한만 요청"과 충돌하지 않는다. `INTERNET`은 선언하지 않는다.

## 3. 프로젝트 구조(제안)

```
05/android/                          # 링크나무(Next.js)와 분리된 Gradle 프로젝트
└─ app/src/
   ├─ main/java/.../timevoice/
   │  ├─ MainActivity.kt
   │  ├─ ui/MainScreen.kt
   │  ├─ service/VolumeKeyService.kt
   │  ├─ service/AlarmVolumeController.kt
   │  ├─ service/TimeAnnouncer.kt
   │  ├─ boot/BootReceiver.kt
   │  ├─ settings/SettingsRepository.kt
   │  └─ core/                       # Android 의존성 없음
   │     ├─ PressClassifier.kt
   │     └─ TimePhraseFormatter.kt
   ├─ main/res/values/strings.xml     # 영어
   ├─ main/res/values-ko/strings.xml  # 한국어
   └─ test/java/.../core/
      ├─ PressClassifierTest.kt
      └─ TimePhraseFormatterTest.kt
```

## 4. 단계별 구현

### Phase 0 — PoC: 화면 꺼짐 볼륨 키 수신 (Go/No-Go 관문)

목표: PRD §8의 "PoC 필수 검증 항목"을 본 구현 전에 확인한다.

1. 최소 앱: `specialUse` FGS + 활성 `MediaSessionCompat`(`setPlaybackToRemote(VolumeProviderCompat.VOLUME_CONTROL_RELATIVE)`, `PlaybackState = STATE_PLAYING`).
2. `onAdjustVolume(direction)` 호출마다 `SystemClock.uptimeMillis()`와 방향을 로그로 남긴다.
3. 다음을 기종 3종 이상에서 기록한다.
   - (a) 화면 꺼짐에서 이벤트가 오는지, 화면이 켜지지 않는지
   - (b) **세션을 "재생 중"으로 인정받으려면 무음 오디오 재생이 필요한지** (일부 버전은 실제 오디오 출력이 있어야 볼륨 키를 세션에 보냄)
   - (c) 길게 누를 때 이벤트 간격(최초 지연·반복 간격, ms) — Phase 2 임계값 근거
   - (d) 음악 앱 재생 중 / 통화 중 / 방해 금지 모드 / 배터리 최적화 상태에서의 동작 (PRD §8 2·3·4·6번)
   - (e) `adjustStreamVolume(STREAM_ALARM, …, 0)`이 기기별로 정상 동작하는지
   - (f) `specialUse` FGS에서도 (a)가 동일하게 동작하는지, Android 15+ 기기에서 `BOOT_COMPLETED` 직후 서비스 시작이 허용되는지
4. 결과를 `05/docs/POC_RESULT.md`에 표로 남긴다.

**Go 기준:** 3종 중 3종에서 (a)·(e)·(f)가 정상. (f)만 실패하면 R1 대안 (b)로 전환한다. 하나라도 실패하면 PRD 범위를 재검토한다.

### Phase 1 — 프로젝트 골격
1. `05/android/` Gradle 프로젝트 생성, Compose·DataStore·androidx.media 의존성.
2. `AndroidManifest.xml`: 권한 4종, `VolumeKeyService`(`foregroundServiceType="specialUse"` + `<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE">`에 용도 기술), `BootReceiver`.
3. 알림 채널 1개(중요도 LOW, 소리 없음).

### Phase 2 — 입력 판정기 `PressClassifier` (FR-1.2~1.7)
순수 상태 기계. 입력: `onPress(direction, nowMs)`, `onTimer(nowMs)`. 출력: `Adjust(+1|-1)` 또는 `Announce`. 시계는 주입해 테스트 가능하게 한다.

규칙:
- 첫 입력 → 대기 상태, 500ms 타이머 시작.
- 500ms 안에 **같은 방향** 입력 → `Announce`, 상태 초기화(FR-1.5, FR-1.6).
- 500ms 안에 **다른 방향** 입력 → 첫 입력을 즉시 `Adjust`로 확정, 새 입력을 대기 상태로(FR-1.4).
- 타이머 만료 → `Adjust` 1회(FR-1.3).
- **길게 누르기(FR-1.7):** 직전 입력과의 간격이 `REPEAT_THRESHOLD_MS`(Phase 0 (c) 측정값 기반, 초기값 120ms) 미만이면 반복 입력으로 보고 즉시 `Adjust`, 반복이 끝날 때까지 두 번 누르기 판정을 하지 않는다.
  - 주의: 길게 누를 때 첫 반복은 보통 ~400–500ms 뒤에 온다. 이 첫 반복이 "두 번 누르기"로 오판되지 않도록, 같은 방향 두 번째 입력 후 `REPEAT_THRESHOLD_MS`만큼 기다려 세 번째 입력이 오지 않을 때만 `Announce`를 낸다. 지연은 최대 ~120ms로 PRD §6 "1초 안에 시작" 예산 안이다.

### Phase 3 — 안내 문구 `TimePhraseFormatter` (FR-2 문구 규격)
`format(hour, minute, language, is24h): String`. 초는 버린다.

| 입력 | ko/12h | ko/24h | en/12h | en/24h |
|---|---|---|---|---|
| 15:05 | 오후 3시 5분 | 15시 5분 | 3:05 PM | 15:05 |
| 15:00 | 오후 3시입니다 | 15시입니다 | It's 3 PM | It's 15:00 |

PRD에 없는 경계값은 아래 기본값으로 구현하고 §7 미결 사항으로 확인받는다: 00:05 → 오전 12시 5분 / 0시 5분 / It's 12:05 AM / It's 0:05, 12:00 → 오후 12시 / 12시 / It's 12 PM / It's 12:00.

### Phase 4 — 설정 저장 `SettingsRepository` (FR-3, FR-4, PRD §6 데이터)
- 키 3개: `serviceEnabled: Boolean`, `is24h: Boolean?`, `language: ko|en?`.
- null이면 기본값: `DateFormat.is24HourFormat(context)`(FR-3.2), 기기 언어 `ko`면 한국어 그 외 영어(FR-4.3).
- `Flow`로 노출 → 서비스와 UI가 변경을 즉시 반영(완료 기준 6·7번).

### Phase 5 — 서비스 통합 `VolumeKeyService`
1. `startForeground()` + 상시 알림(FR-5.2).
2. MediaSession 활성화(Phase 0에서 확정한 방식; 필요하면 무음 오디오 루프).
3. `onAdjustVolume` → `PressClassifier`; 타이머는 `Handler.postDelayed`(주기 작업·wake lock 없음, PRD §6 배터리).
4. `Adjust` → `AlarmVolumeController`: `adjustStreamVolume(STREAM_ALARM, ADJUST_RAISE/LOWER, 0)` — 플래그 0으로 UI 미표시(FR-1.8).
5. `Announce` → `TimeAnnouncer`: `setAudioAttributes(USAGE_ALARM, CONTENT_TYPE_SPEECH)`, 언어별 `setLanguage(Locale.KOREA|Locale.US)`, `speak(…, QUEUE_FLUSH, …)`로 진행 중 안내를 끊고 새로 읽음(FR-2.2~2.4).
6. TTS는 서비스 시작 시 1회 초기화해 둔다(1초 응답 예산). 언어 음성이 없으면(`LANG_MISSING_DATA`) 알림 문구로 알린다(PRD §8-5).

### Phase 6 — 화면 `MainScreen` (PRD §5)
- 서비스 스위치, 시간 표기 라디오 2개, 언어 라디오 2개. 그 외 요소 없음.
- 스위치 ON 시 Android 13+면 `POST_NOTIFICATIONS` 요청 → 거부되어도 서비스는 시작(FGS 자체는 동작, 알림만 숨겨짐).
- 언어 변경 → `AppCompatDelegate.setApplicationLocales()`로 화면 문구 즉시 전환(FR-4.2).

### Phase 7 — 재부팅 복구 `BootReceiver` (FR-5.3)
- `BOOT_COMPLETED` 수신 → `serviceEnabled == true`면 서비스 시작.
- Android 15+의 `BOOT_COMPLETED` FGS 제한은 `mediaPlayback` 등 특정 타입에만 적용되므로 `specialUse`로 회피한다(결정 D7). Phase 0 (f)에서 실측 확인.

### Phase 8 — 실기기 QA
§5 인수 기준을 기종 3종 이상에서 체크하고 결과를 `05/docs/QA_RESULT.md`에 기록한다.

## 5. 인수 기준 (PRD §10 → 측정 방법)

| # | 기준 | 검증 방법 |
|---|---|---|
| AC1 | 화면 꺼짐 + 같은 키 2회(≤500ms) → 화면 꺼진 채 안내 | 실기기 수동, 3종 |
| AC2 | 입력 판정 예시 6개가 표와 일치 | `PressClassifierTest` 6개 케이스 통과 + 실기기 확인 |
| AC3 | 1회 누르기로 `STREAM_ALARM` 값 변경 | 누르기 전후 `getStreamVolume(STREAM_ALARM)` 로그 비교 |
| AC4 | 바뀐 알람 음량으로 안내 재생 | 음량 최소/최대에서 청취 비교 |
| AC5 | 무음·진동 모드에서 안내 | 실기기 수동 |
| AC6 | 12/24시간제 변경이 다음 안내에 바로 반영 | 앱 재시작 없이 변경 후 안내 |
| AC7 | 언어 변경이 음성과 화면에 바로 반영 | 앱 재시작 없이 변경 후 확인 |
| AC8 | 문구가 FR-2 규격과 일치 | `TimePhraseFormatterTest` (§4 Phase 3 표의 8개 + 경계값) |
| AC9 | 재부팅 뒤 서비스 유지 | 재부팅 후 AC1 재확인 (R1 결정 반영) |
| AC10 | 응답 시간: 두 번째 입력 후 ≤1000ms에 음성 시작 | `onAdjustVolume` 시각과 `UtteranceProgressListener.onStart` 시각 차이 로그, 10회 중 최댓값 |
| AC11 | 권한: 런타임 요청은 알림 1개뿐, `INTERNET` 미선언 | 병합된 매니페스트 확인 |

## 6. 위험과 대응

| ID | 위험 | 영향 | 대응 |
|---|---|---|---|
| R1 | Android 15+에서 `BOOT_COMPLETED`로 `mediaPlayback` FGS 시작 불가 → FR-5.3 위반 | 높음 | **결정(D7): (a) FGS 타입 `specialUse` 사용.** Play Console에 사용 사유(화면 꺼짐 상태 하드웨어 키로 접근성 성격의 시각 안내) 제출. 심사 거절 또는 Phase 0 (f) 실패 시 대안 (b) 부팅 시 "탭하면 다시 켜짐" 알림으로 전환 |
| R2 | 화면 꺼짐에서 볼륨 키가 세션에 오지 않음 | 치명적 | Phase 0 관문. 무음 오디오 재생 방식 시도, 실패 시 범위 재검토 |
| R3 | 길게 누르기 첫 반복이 두 번 누르기로 오판 | 중간 | Phase 2의 반복 간격 기반 판정 + Phase 0 실측 임계값 |
| R4 | 무음 오디오 재생이 다른 앱의 오디오 포커스를 빼앗음 | 중간 | 포커스를 요청하지 않는 무음 재생, 다른 앱 재생 중에는 동작 안 함을 수용(PRD §8-2) |
| R5 | 제조사 배터리 최적화로 서비스 종료 | 중간 | 앱 화면에 배터리 최적화 해제 안내 문구 1줄(새 화면 추가 없음), QA에서 기종별 기록 |
| R6 | TTS 음성 미설치 | 낮음 | 상시 알림 문구로 안내, 크래시 없이 무시 |

## 7. 미결 사항

1. ~~R1 부팅 복구 방식~~ → D7 `specialUse`로 결정 (2026-11-29)
2. ~~자정·정오 문구~~ → §4 Phase 3 기본값으로 확정 (2026-11-29)
3. ~~Android 프로젝트 위치~~ → `05/android/`로 확정 (2026-11-29)
4. ~~서비스 OFF 시 볼륨 키~~ → OS 기본 동작, 별도 처리 없음으로 확정 (2026-11-29)

## 8. 추가 결정 사항

| # | 항목 | 결정 |
|---|---|---|
| D7 | 포그라운드 서비스 타입 | `specialUse` (Android 15+ 부팅 복구 제한 회피, FR-5.3 유지) |

## 9. 검증 절차 요약

1. `./gradlew test` — `PressClassifierTest`, `TimePhraseFormatterTest` 전부 통과
2. `./gradlew assembleDebug` 및 lint 경고 0
3. 병합 매니페스트에서 권한 목록 확인(AC11)
4. 실기기 3종 이상에서 AC1~AC10 수동 QA, `QA_RESULT.md`에 기종·OS 버전·결과 기록
