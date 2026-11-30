# Phase 0 PoC 결과

> 근거: [PLAN.md](./PLAN.md) §4 Phase 0. PoC 앱 소스: `05/android/`
> **Go 기준:** 3종 중 3종에서 (a)·(e)·(f)가 정상. (f)만 실패하면 R1 대안 (b)로 전환.

## 1. 빌드와 설치

1. Android Studio(최신 안정판, JDK 17 내장)에서 `05/android/` 폴더를 연다. Gradle 동기화가 Gradle 8.9를 자동으로 내려받는다.
2. 휴대폰에서 개발자 옵션 → USB 디버깅을 켜고 연결한 뒤 Run ▶.
3. 처음 실행할 때 알림 권한을 허용한다.

## 2. 테스트 절차 (기기마다 반복)

각 단계 뒤 앱의 **로그 복사** 버튼으로 로그를 복사해 §4에 붙인다. `screenOn=false`가 찍힌 줄이 화면 꺼짐 상태의 입력이다.

| 단계 | 설정 | 동작 | 기록할 것 |
|---|---|---|---|
| a | FGS=specialUse, 무음 오디오 OFF | 서비스 시작 → 화면 끄기 → 업 1회, 다운 1회, 업 2회 빠르게 | `KEY` 줄이 찍히는지, 화면이 켜졌는지 |
| b | 무음 오디오 ON, 서비스 재시작 | a와 같음 | a에서 실패했다면 이번엔 되는지 |
| c | (a 또는 b의 성공 설정) | 화면 끈 채 업 키 2초 길게 누르기 ×3, 빠른 두 번 누르기 ×5 | 길게 누르기의 첫 Δ·반복 Δ, 두 번 누르기 Δ |
| d-1 | 같은 키 2회→TTS ON | 음악 앱 재생 중 화면 끄고 두 번 누르기 | 입력·TTS 여부 |
| d-2 | 〃 | 통화 중 두 번 누르기 | 〃 |
| d-3 | 〃 | 무음 모드 / 진동 모드 / 방해 금지(알람 허용) / 방해 금지(전체 차단) 각각 | 안내가 들리는지 |
| d-4 | 〃 | 배터리 최적화 기본 상태로 화면 끄고 30분 방치 후 두 번 누르기 | 서비스가 살아 있는지 |
| e | 알람 음량 전달 ON | 화면 끈 채 업·다운 | `alarm 이전→이후` 값이 바뀌는지 |
| f | FGS=specialUse, 부팅 시 자동 시작 ON | 재부팅 → 잠금 해제 → 1분 뒤 앱 열기 | `BOOT_COMPLETED 수신`, `FGS 시작 성공 source=boot` 여부 |
| f′ | FGS=mediaPlayback, 부팅 시 자동 시작 ON | 재부팅 (Android 15+ 기기만) | 실패하는지 (제한 재현 확인용) |

**로그 해석 시 주의**
- Δ는 `elapsedRealtime()` 기준으로 콜백이 도착한 시각의 차이입니다. 기기가 깨어나는 지연이 포함되므로 실제로 키를 누른 간격보다 길 수 있습니다.
- `KEY` 줄이 전혀 없으면 코드 문제가 아니라 기기 특성일 수 있습니다. Android 13 이상 일부 기기는 라우팅 세션이 없는 원격 세션에 볼륨 키를 보내지 않습니다. 이 경우 로그 첫 줄의 `FINGERPRINT`로 기기를 구분해 기록해 주세요.
- (f)는 잠금 해제 **이후** 시점을 측정합니다. `BOOT_COMPLETED`는 첫 잠금 해제 뒤에 전달됩니다.
- `startForeground` 실패 로그 바로 뒤에 앱이 강제 종료될 수 있습니다. 이는 그 실패의 결과이며 별개의 문제가 아닙니다.
- (d)의 TTS 지연은 (e) 음량 전달을 끈 상태로 재는 편이 정확합니다.

## 3. 결과 요약

| 항목 | 기기 1 | 기기 2 | 기기 3 |
|---|---|---|---|
| 제조사/모델/Android | Samsung Galaxy S20+ SM-G986N / Android 13 (API 33) | | |
| (a) 화면 꺼짐 키 수신, 화면 안 켜짐 | ✅ 2회 모두 수신, 화면 안 켜짐 (FGS는 API 33이라 mediaPlayback으로 시작) | | |
| (b) 무음 오디오 필요 여부 | 불필요 ((a)가 OFF로 성공) | | |
| (c) 길게 누르기 첫 반복 Δ / 반복 Δ (ms) | 384~401 / 대부분 46~56 (전체 27~71) | | |
| (c) 두 번 누르기 Δ 범위 (ms) | 180~201 (5회, (a)의 2회는 208~209). `dir=0`을 빼고 `dir=1`끼리 잰 값 | | |
| (d) 음악 재생 중 | ❌ 키가 앱에 오지 않음(로그 0줄), 음악 음량만 커짐. 서비스는 살아 있었음. PRD §8-2에서 수용한 한계와 일치 | | |
| (d) 통화 중 | 건너뜀 (사용자 결정: 주 용도가 잠자리 시각 확인이라 통화·음악 중 미동작 허용) | | |
| (d) 무음 / 진동 | 무음: ✅ 3회 모두 안내 들림 (ringer=silent) / 진동: ✅ 3회 모두 안내 들림, 화면 꺼진 채 | | |
| (d) 방해 금지 (알람 허용 / 전체 차단) | 알람 허용: ✅ 안내 들림 (dnd=priority, alarmVol=11/15) / 알람 차단: ❌ 안 들림 (키 수신·TTS 재생은 정상, 알람 음량이 0/15로 보고됨). 19:41:55·19:42:19·19:43:35~39가 이 상태. 예상된 동작이며, 본 앱은 alarmVol=0일 때 사용자에게 알릴 방법이 필요 | | |
| (d) 30분 방치 후 생존 | | | |
| (d) TTS 재생 시작 지연 (ms) | 첫 회 237, 이후 4 | | |
| (e) 알람 음량 조절 | | | |
| (f) specialUse 부팅 시작 | | | |
| (f′) mediaPlayback 부팅 시작 | | | |

**판정:** ☐ Go ☐ No-Go ☐ 대안 (b)로 전환
**Phase 2 `REPEAT_THRESHOLD_MS` 결정값:** ___ ms (근거: (c) 반복 Δ 최댓값과 두 번 누르기 Δ 최솟값 사이)
- 기기 1 기준: 반복 Δ 최댓값 71ms < 두 번 누르기 Δ 최솟값 180ms. 초기값 120ms는 양쪽에 각각 49ms, 60ms의 여유가 있어 유지 가능. 기기 2·3 결과를 본 뒤 확정.

## 4. 원본 로그

### 기기 1

**관찰:** 이 기기는 키를 뗄 때 `dir=0`을 하나 보냅니다. 짧게 누르면 `dir=±1` 다음 약 100~154ms 뒤에 오고, 길게 누르면 반복이 모두 끝난 뒤 한 번만 옵니다. 같은 키를 빠르게 두 번 누른 간격은 `dir=0`을 건너뛰고 `dir=±1`끼리 재야 합니다.

**Phase 2 주의:** `dir=0`을 입력으로 세면 안 됩니다. (c)에서 `dir=0` → 다음 `dir=1` 간격은 74~90ms라서, 이를 입력으로 치면 두 번 누르기가 `REPEAT_THRESHOLD_MS`(120ms) 미만의 길게 누르기로 잘못 판정됩니다.

(c) 원본 로그는 아래 블록의 19:29:38 이후입니다(길게 누르기 3회 → 두 번 누르기 5회).

**PoC 앱 수정 (2026-11-29 19:37):** 처음 버전은 `dir=0`이 오면 두 번 누르기 판정 기록을 지워서, 이 기기에서 TTS가 한 번도 나오지 않았습니다(19:35 진동 모드 테스트). `PocService.onVolumeKey`가 음량 단계 입력(`dir=±1`)끼리만 비교하도록 고친 뒤 19:38 테스트에서 3회 모두 안내가 나왔습니다. 로그 형식과 Δ 계산은 바뀌지 않았습니다.

**PoC 앱 추가 (2026-11-29 19:55):** 안내 음성 설정(음량·말하기 속도·엔진·목소리, 미리 듣기)을 추가했습니다(`VoiceSettings.kt`). 음량은 TTS `KEY_PARAM_VOLUME`이라 알람 음량은 바뀌지 않습니다. 기기 1 선택값: 삼성 TTS 기본 목소리, 음량 29%, 속도 100%. 삼성 TTS는 `getVoices()`가 한국어 목소리를 0개 돌려주므로 앱에서 목소리를 고를 수 없고, Google TTS는 오프라인 한국어 목소리 4개(ism·kob·koc·kod)를 제공합니다.

**PoC 앱 수정 (2026-11-30):** 기기 1에서 확인된 문제 2건을 고쳤고, 기기에서 해결을 확인했습니다.
- *화면을 끄고 약 1분 뒤 두 번 눌러도 안내 없음* → 깊은 절전 때문에 TTS가 소리를 내기 전에 CPU가 다시 잠드는 것으로 판단했습니다. 안내가 끝날 때까지 `PARTIAL_WAKE_LOCK`을 잡고(최대 10초) `speak()`가 실패하면 엔진을 다시 연결합니다. **본 구현에도 필요합니다.**
- *삼성 TTS에서 미리 듣기와 실제 안내의 목소리가 다름* → 삼성 TTS는 목소리를 엔진 설정에서 고르는데, 이미 연결된 엔진은 연결할 때의 목소리를 계속 씁니다. 그래서 화면이 꺼질 때마다(`ACTION_SCREEN_OFF`) 엔진을 다시 연결합니다. 안내 중일 때는 다시 연결하지 않습니다.
- 안내 문구를 "13시 45분" / "13:45"로 줄였습니다("입니다" 생략). 정각에는 "13시"라고 읽습니다. 한국어/English 언어 선택을 추가했습니다(PRD FR-4).

```
19:26:00.275 FGS 시작 성공 source=ui type=mediaPlayback | samsung SM-G986N / Android 13 (API 33) / samsung/y2qksx/y2q:13/TP1A.220624.014/G986NKSS8IYC2:user/release-keys
19:26:00.291 무음 오디오 상태 유지: OFF
19:26:00.313 세션 활성화 | silentAudio=false forwardToAlarm=false naiveTts=false ringer=vibrate dnd=off musicActive=false audioMode=normal batteryOptIgnored=false alarmVol=11/15
19:26:00.880 TTS 초기화 ko-KR setLanguage=1 → 사용 가능
19:26:05.811 --- 새 입력 묶음 | silentAudio=false forwardToAlarm=false naiveTts=false ringer=vibrate dnd=off musicActive=false audioMode=normal batteryOptIgnored=false alarmVol=11/15
19:26:05.812 KEY dir=1 Δ=-1ms screenOn=false
19:26:05.944 KEY dir=0 Δ=140ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:26:07.010 KEY dir=-1 Δ=1066ms screenOn=false
19:26:07.164 KEY dir=0 Δ=154ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:26:07.985 KEY dir=1 Δ=821ms screenOn=false
19:26:08.102 KEY dir=0 Δ=117ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:26:08.193 KEY dir=1 Δ=92ms screenOn=false
19:26:08.307 KEY dir=0 Δ=113ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:28:33.838 --- 새 입력 묶음 | silentAudio=false forwardToAlarm=false naiveTts=false ringer=vibrate dnd=off musicActive=false audioMode=normal batteryOptIgnored=false alarmVol=11/15
19:28:33.842 KEY dir=1 Δ=145527ms screenOn=false
19:28:33.986 KEY dir=0 Δ=153ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:28:34.863 KEY dir=-1 Δ=876ms screenOn=false
19:28:34.995 KEY dir=0 Δ=133ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:28:35.671 KEY dir=1 Δ=675ms screenOn=false
19:28:35.804 KEY dir=0 Δ=133ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:28:35.880 KEY dir=1 Δ=76ms screenOn=false
19:28:35.996 KEY dir=0 Δ=116ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:29:38.412 --- 새 입력 묶음 | silentAudio=false forwardToAlarm=false naiveTts=false ringer=vibrate dnd=off musicActive=false audioMode=normal batteryOptIgnored=false alarmVol=11/15
19:29:38.414 KEY dir=1 Δ=62411ms screenOn=false
19:29:38.792 KEY dir=1 Δ=384ms screenOn=false
19:29:38.841 KEY dir=1 Δ=50ms screenOn=false
19:29:38.892 KEY dir=1 Δ=51ms screenOn=false
19:29:38.949 KEY dir=1 Δ=56ms screenOn=false
19:29:38.996 KEY dir=1 Δ=49ms screenOn=false
19:29:39.048 KEY dir=1 Δ=51ms screenOn=false
19:29:39.118 KEY dir=1 Δ=71ms screenOn=false
19:29:39.146 KEY dir=1 Δ=27ms screenOn=false
19:29:39.199 KEY dir=1 Δ=53ms screenOn=false
19:29:39.250 KEY dir=1 Δ=51ms screenOn=false
19:29:39.301 KEY dir=1 Δ=51ms screenOn=false
19:29:39.351 KEY dir=1 Δ=49ms screenOn=false
19:29:39.401 KEY dir=1 Δ=51ms screenOn=false
19:29:39.454 KEY dir=1 Δ=53ms screenOn=false
19:29:39.504 KEY dir=1 Δ=50ms screenOn=false
19:29:39.555 KEY dir=1 Δ=50ms screenOn=false
19:29:39.607 KEY dir=1 Δ=52ms screenOn=false
19:29:39.655 KEY dir=1 Δ=49ms screenOn=false
19:29:39.708 KEY dir=1 Δ=52ms screenOn=false
19:29:39.761 KEY dir=1 Δ=54ms screenOn=false
19:29:39.809 KEY dir=1 Δ=47ms screenOn=false
19:29:39.858 KEY dir=1 Δ=50ms screenOn=false
19:29:39.913 KEY dir=1 Δ=55ms screenOn=false
19:29:39.959 KEY dir=1 Δ=46ms screenOn=false
19:29:40.011 KEY dir=1 Δ=51ms screenOn=false
19:29:40.059 KEY dir=1 Δ=49ms screenOn=false
19:29:40.113 KEY dir=1 Δ=53ms screenOn=false
19:29:40.162 KEY dir=1 Δ=50ms screenOn=false
19:29:40.214 KEY dir=1 Δ=52ms screenOn=false
19:29:40.259 KEY dir=1 Δ=46ms screenOn=false
19:29:40.314 KEY dir=1 Δ=53ms screenOn=false
19:29:40.328 KEY dir=0 Δ=16ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:29:40.877 KEY dir=1 Δ=548ms screenOn=false
19:29:41.276 KEY dir=1 Δ=399ms screenOn=false
19:29:41.326 KEY dir=1 Δ=51ms screenOn=false
19:29:41.376 KEY dir=1 Δ=49ms screenOn=false
19:29:41.428 KEY dir=1 Δ=52ms screenOn=false
19:29:41.478 KEY dir=1 Δ=50ms screenOn=false
19:29:41.528 KEY dir=1 Δ=50ms screenOn=false
19:29:41.578 KEY dir=1 Δ=50ms screenOn=false
19:29:41.629 KEY dir=1 Δ=51ms screenOn=false
19:29:41.680 KEY dir=1 Δ=51ms screenOn=false
19:29:41.729 KEY dir=1 Δ=49ms screenOn=false
19:29:41.780 KEY dir=1 Δ=51ms screenOn=false
19:29:41.831 KEY dir=1 Δ=51ms screenOn=false
19:29:41.885 KEY dir=1 Δ=53ms screenOn=false
19:29:41.936 KEY dir=1 Δ=51ms screenOn=false
19:29:41.983 KEY dir=1 Δ=49ms screenOn=false
19:29:42.036 KEY dir=1 Δ=51ms screenOn=false
19:29:42.086 KEY dir=1 Δ=50ms screenOn=false
19:29:42.140 KEY dir=1 Δ=55ms screenOn=false
19:29:42.188 KEY dir=1 Δ=48ms screenOn=false
19:29:42.236 KEY dir=1 Δ=49ms screenOn=false
19:29:42.290 KEY dir=1 Δ=53ms screenOn=false
19:29:42.343 KEY dir=1 Δ=53ms screenOn=false
19:29:42.391 KEY dir=1 Δ=48ms screenOn=false
19:29:42.442 KEY dir=1 Δ=51ms screenOn=false
19:29:42.492 KEY dir=1 Δ=50ms screenOn=false
19:29:42.544 KEY dir=1 Δ=51ms screenOn=false
19:29:42.595 KEY dir=1 Δ=52ms screenOn=false
19:29:42.646 KEY dir=1 Δ=51ms screenOn=false
19:29:42.696 KEY dir=1 Δ=50ms screenOn=false
19:29:42.748 KEY dir=1 Δ=51ms screenOn=false
19:29:42.796 KEY dir=1 Δ=49ms screenOn=false
19:29:42.849 KEY dir=1 Δ=54ms screenOn=false
19:29:42.898 KEY dir=1 Δ=48ms screenOn=false
19:29:42.949 KEY dir=1 Δ=51ms screenOn=false
19:29:43.000 KEY dir=1 Δ=51ms screenOn=false
19:29:43.052 KEY dir=1 Δ=52ms screenOn=false
19:29:43.101 KEY dir=1 Δ=49ms screenOn=false
19:29:43.153 KEY dir=1 Δ=52ms screenOn=false
19:29:43.203 KEY dir=1 Δ=50ms screenOn=false
19:29:43.251 KEY dir=1 Δ=48ms screenOn=false
19:29:43.304 KEY dir=1 Δ=54ms screenOn=false
19:29:43.356 KEY dir=1 Δ=50ms screenOn=false
19:29:43.406 KEY dir=1 Δ=51ms screenOn=false
19:29:43.456 KEY dir=1 Δ=50ms screenOn=false
19:29:43.507 KEY dir=1 Δ=51ms screenOn=false
19:29:43.558 KEY dir=1 Δ=51ms screenOn=false
19:29:43.610 KEY dir=1 Δ=52ms screenOn=false
19:29:43.631 KEY dir=0 Δ=21ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:29:45.008 KEY dir=1 Δ=1377ms screenOn=false
19:29:45.410 KEY dir=1 Δ=401ms screenOn=false
19:29:45.460 KEY dir=1 Δ=51ms screenOn=false
19:29:45.512 KEY dir=1 Δ=52ms screenOn=false
19:29:45.560 KEY dir=1 Δ=48ms screenOn=false
19:29:45.613 KEY dir=1 Δ=53ms screenOn=false
19:29:45.664 KEY dir=1 Δ=50ms screenOn=false
19:29:45.714 KEY dir=1 Δ=51ms screenOn=false
19:29:45.768 KEY dir=1 Δ=53ms screenOn=false
19:29:45.817 KEY dir=1 Δ=50ms screenOn=false
19:29:45.868 KEY dir=1 Δ=51ms screenOn=false
19:29:45.917 KEY dir=1 Δ=49ms screenOn=false
19:29:45.966 KEY dir=1 Δ=49ms screenOn=false
19:29:46.018 KEY dir=1 Δ=52ms screenOn=false
19:29:46.069 KEY dir=1 Δ=51ms screenOn=false
19:29:46.120 KEY dir=1 Δ=51ms screenOn=false
19:29:46.170 KEY dir=1 Δ=50ms screenOn=false
19:29:46.220 KEY dir=1 Δ=49ms screenOn=false
19:29:46.270 KEY dir=1 Δ=51ms screenOn=false
19:29:46.325 KEY dir=1 Δ=52ms screenOn=false
19:29:46.375 KEY dir=1 Δ=53ms screenOn=false
19:29:46.425 KEY dir=1 Δ=50ms screenOn=false
19:29:46.477 KEY dir=1 Δ=51ms screenOn=false
19:29:46.529 KEY dir=1 Δ=51ms screenOn=false
19:29:46.580 KEY dir=1 Δ=51ms screenOn=false
19:29:46.629 KEY dir=1 Δ=51ms screenOn=false
19:29:46.679 KEY dir=1 Δ=50ms screenOn=false
19:29:46.730 KEY dir=1 Δ=51ms screenOn=false
19:29:46.774 KEY dir=0 Δ=44ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:29:49.158 --- 새 입력 묶음 | silentAudio=false forwardToAlarm=false naiveTts=false ringer=vibrate dnd=off musicActive=false audioMode=normal batteryOptIgnored=false alarmVol=11/15
19:29:49.161 KEY dir=1 Δ=2380ms screenOn=false
19:29:49.257 KEY dir=0 Δ=103ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:29:49.341 KEY dir=1 Δ=84ms screenOn=false
19:29:49.450 KEY dir=0 Δ=108ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:29:50.954 KEY dir=1 Δ=1505ms screenOn=false
19:29:51.056 KEY dir=0 Δ=101ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:29:51.145 KEY dir=1 Δ=90ms screenOn=false
19:29:51.275 KEY dir=0 Δ=130ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:29:52.726 KEY dir=1 Δ=1451ms screenOn=false
19:29:52.838 KEY dir=0 Δ=113ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:29:52.927 KEY dir=1 Δ=88ms screenOn=false
19:29:53.067 KEY dir=0 Δ=140ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:29:54.359 KEY dir=1 Δ=1291ms screenOn=false
19:29:54.476 KEY dir=0 Δ=117ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:29:54.549 KEY dir=1 Δ=74ms screenOn=false
19:29:54.682 KEY dir=0 Δ=133ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:29:55.990 KEY dir=1 Δ=1307ms screenOn=false
19:29:56.099 KEY dir=0 Δ=110ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:29:56.186 KEY dir=1 Δ=86ms screenOn=false
19:29:56.319 KEY dir=0 Δ=134ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:35:32.109 --- 새 입력 묶음 | silentAudio=false forwardToAlarm=false naiveTts=true ringer=vibrate dnd=off musicActive=false audioMode=normal batteryOptIgnored=false alarmVol=11/15
19:35:32.114 KEY dir=1 Δ=335785ms screenOn=false
19:35:32.153 KEY dir=0 Δ=49ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:35:32.229 KEY dir=1 Δ=77ms screenOn=false
19:35:32.338 KEY dir=0 Δ=107ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:35:34.235 KEY dir=1 Δ=1898ms screenOn=false
19:35:34.306 KEY dir=0 Δ=71ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:35:34.380 KEY dir=1 Δ=74ms screenOn=false
19:35:34.506 KEY dir=0 Δ=125ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:35:35.995 KEY dir=1 Δ=1490ms screenOn=false
19:35:36.095 KEY dir=0 Δ=100ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:35:36.175 KEY dir=1 Δ=77ms screenOn=false
19:35:36.320 KEY dir=0 Δ=148ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:38:37.556 FGS 시작 성공 source=ui type=mediaPlayback | samsung SM-G986N / Android 13 (API 33) / samsung/y2qksx/y2q:13/TP1A.220624.014/G986NKSS8IYC2:user/release-keys
19:38:37.575 무음 오디오 상태 유지: OFF
19:38:37.586 세션 활성화 | silentAudio=false forwardToAlarm=false naiveTts=true ringer=vibrate dnd=off musicActive=false audioMode=normal batteryOptIgnored=false alarmVol=11/15
19:38:37.827 TTS 초기화 ko-KR setLanguage=1 → 사용 가능
19:38:45.169 --- 새 입력 묶음 | silentAudio=false forwardToAlarm=false naiveTts=true ringer=vibrate dnd=off musicActive=false audioMode=normal batteryOptIgnored=false alarmVol=11/15
19:38:45.170 KEY dir=1 Δ=-1ms screenOn=false
19:38:45.258 KEY dir=0 Δ=90ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:38:45.356 KEY dir=1 Δ=93ms screenOn=false → TTS 요청
19:38:45.462 KEY dir=0 Δ=112ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:38:45.587 TTS 재생 시작 (요청 후 237ms)
19:38:48.414 --- 새 입력 묶음 | silentAudio=false forwardToAlarm=false naiveTts=true ringer=vibrate dnd=off musicActive=false audioMode=normal batteryOptIgnored=false alarmVol=11/15
19:38:48.416 KEY dir=1 Δ=2947ms screenOn=false
19:38:48.529 KEY dir=0 Δ=119ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:38:48.595 TTS 재생 시작 (요청 후 4ms)
19:38:48.597 KEY dir=1 Δ=63ms screenOn=false → TTS 요청
19:38:48.706 KEY dir=0 Δ=115ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:38:51.094 --- 새 입력 묶음 | silentAudio=false forwardToAlarm=false naiveTts=true ringer=vibrate dnd=off musicActive=false audioMode=normal batteryOptIgnored=false alarmVol=11/15
19:38:51.096 KEY dir=1 Δ=2384ms screenOn=false
19:38:51.192 KEY dir=0 Δ=102ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:38:51.281 KEY dir=1 Δ=88ms screenOn=false → TTS 요청
19:38:51.284 TTS 재생 시작 (요청 후 4ms)
19:38:51.413 KEY dir=0 Δ=132ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:40:00.534 --- 새 입력 묶음 | silentAudio=false forwardToAlarm=false naiveTts=true ringer=silent dnd=off musicActive=false audioMode=normal batteryOptIgnored=false alarmVol=11/15
19:40:00.536 KEY dir=1 Δ=69119ms screenOn=false
19:40:00.615 KEY dir=0 Δ=83ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:40:00.715 KEY dir=1 Δ=75ms screenOn=false → TTS 요청
19:40:00.755 TTS 재생 시작 (요청 후 66ms)
19:40:00.788 KEY dir=0 Δ=98ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:40:03.367 --- 새 입력 묶음 | silentAudio=false forwardToAlarm=false naiveTts=true ringer=silent dnd=off musicActive=false audioMode=normal batteryOptIgnored=false alarmVol=11/15
19:40:03.371 KEY dir=1 Δ=2574ms screenOn=false
19:40:03.482 KEY dir=0 Δ=120ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:40:03.580 KEY dir=1 Δ=96ms screenOn=false → TTS 요청
19:40:03.584 TTS 재생 시작 (요청 후 7ms)
19:40:03.675 KEY dir=0 Δ=96ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:40:05.983 --- 새 입력 묶음 | silentAudio=false forwardToAlarm=false naiveTts=true ringer=silent dnd=off musicActive=false audioMode=normal batteryOptIgnored=false alarmVol=11/15
19:40:05.986 KEY dir=1 Δ=2303ms screenOn=false
19:40:06.086 KEY dir=0 Δ=109ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:40:06.170 KEY dir=1 Δ=82ms screenOn=false → TTS 요청
19:40:06.173 TTS 재생 시작 (요청 후 5ms)
19:40:06.270 KEY dir=0 Δ=101ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:41:55.953 --- 새 입력 묶음 | silentAudio=false forwardToAlarm=false naiveTts=true ringer=silent dnd=priority musicActive=false audioMode=normal batteryOptIgnored=false alarmVol=0/15
19:41:55.957 KEY dir=1 Δ=109680ms screenOn=false
19:41:56.066 KEY dir=0 Δ=117ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:41:56.132 KEY dir=1 Δ=60ms screenOn=false → TTS 요청
19:41:56.195 TTS 재생 시작 (요청 후 70ms)
19:41:56.238 KEY dir=0 Δ=112ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:42:04.284 --- 새 입력 묶음 | silentAudio=false forwardToAlarm=false naiveTts=true ringer=silent dnd=priority musicActive=false audioMode=normal batteryOptIgnored=false alarmVol=11/15
19:42:04.288 KEY dir=1 Δ=8040ms screenOn=false
19:42:04.404 KEY dir=0 Δ=126ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:42:04.493 KEY dir=1 Δ=86ms screenOn=false → TTS 요청
19:42:04.561 TTS 재생 시작 (요청 후 71ms)
19:42:04.597 KEY dir=0 Δ=107ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:42:08.145 --- 새 입력 묶음 | silentAudio=false forwardToAlarm=false naiveTts=true ringer=silent dnd=priority musicActive=false audioMode=normal batteryOptIgnored=false alarmVol=11/15
19:42:08.148 KEY dir=1 Δ=3546ms screenOn=false
19:42:08.245 KEY dir=0 Δ=102ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:42:08.310 KEY dir=1 Δ=62ms screenOn=false → TTS 요청
19:42:08.315 TTS 재생 시작 (요청 후 9ms)
19:42:08.406 KEY dir=0 Δ=99ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:42:11.557 --- 새 입력 묶음 | silentAudio=false forwardToAlarm=false naiveTts=true ringer=silent dnd=priority musicActive=false audioMode=normal batteryOptIgnored=false alarmVol=11/15
19:42:11.560 KEY dir=1 Δ=3148ms screenOn=false
19:42:11.662 KEY dir=0 Δ=108ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:42:11.738 KEY dir=1 Δ=75ms screenOn=false → TTS 요청
19:42:11.740 TTS 재생 시작 (요청 후 4ms)
19:42:11.840 KEY dir=0 Δ=101ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:42:19.452 --- 새 입력 묶음 | silentAudio=false forwardToAlarm=false naiveTts=true ringer=silent dnd=priority musicActive=false audioMode=normal batteryOptIgnored=false alarmVol=0/15
19:42:19.456 KEY dir=1 Δ=7608ms screenOn=false
19:42:19.568 KEY dir=0 Δ=122ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:42:19.640 KEY dir=1 Δ=69ms screenOn=false → TTS 요청
19:42:19.642 TTS 재생 시작 (요청 후 5ms)
19:42:19.755 KEY dir=0 Δ=117ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:43:35.007 --- 새 입력 묶음 | silentAudio=false forwardToAlarm=false naiveTts=true ringer=silent dnd=priority musicActive=false audioMode=normal batteryOptIgnored=false alarmVol=0/15
19:43:35.010 KEY dir=1 Δ=75250ms screenOn=false
19:43:35.109 KEY dir=0 Δ=105ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:43:35.188 KEY dir=1 Δ=63ms screenOn=false → TTS 요청
19:43:35.239 TTS 재생 시작 (요청 후 68ms)
19:43:35.289 KEY dir=0 Δ=117ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:43:37.009 KEY dir=1 Δ=1718ms screenOn=false
19:43:37.109 KEY dir=0 Δ=101ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:43:37.190 KEY dir=1 Δ=79ms screenOn=false → TTS 요청
19:43:37.197 TTS 재생 시작 (요청 후 9ms)
19:43:37.323 KEY dir=0 Δ=136ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:43:38.882 KEY dir=1 Δ=1559ms screenOn=false
19:43:39.007 KEY dir=0 Δ=125ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
19:43:39.083 KEY dir=1 Δ=74ms screenOn=false → TTS 요청
19:43:39.169 TTS 재생 시작 (요청 후 88ms)
19:43:39.223 KEY dir=0 Δ=143ms screenOn=false (음량 단계가 아닌 코드: mute/toggle 등)
```

### 기기 2
```
```

### 기기 3
```
```
