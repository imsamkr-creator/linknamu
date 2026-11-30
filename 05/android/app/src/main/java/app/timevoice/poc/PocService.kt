package app.timevoice.poc

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media.VolumeProviderCompat

/**
 * Phase 0 PoC 서비스.
 * 활성 MediaSession + 원격 VolumeProvider로 화면 꺼짐 상태의 볼륨 키를 받고, 모든 입력을 시각·간격과 함께 기록한다.
 *
 * 시각은 모두 elapsedRealtime() 기준이다. uptimeMillis()는 화면 꺼짐(딥슬립) 중 멈추므로 간격을 실제보다 짧게 잰다.
 * Δ는 콜백이 도착한 시각 차이이며, 물리적으로 키를 누른 순간이 아니라 기기 깨어남 지연이 포함된다.
 */
class PocService : Service() {

    private lateinit var audio: AudioManager
    private lateinit var prefs: PocPrefs
    private var session: MediaSessionCompat? = null
    private var silentPlayer: SilentPlayer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var appliedVoice: String? = null
    private var appliedLanguage: String? = null
    /** TTS 엔진을 다시 연결하는 동안 들어온 안내 요청. 연결되면 바로 읽는다 */
    private var pendingSpeak = false

    /**
     * 화면이 꺼지고 1분쯤 지나면 CPU가 깊은 절전에 들어간다. 볼륨 키는 콜백 동안만 CPU를 깨우므로,
     * speak()가 돌아온 직후 다시 잠들면 TTS 엔진(다른 프로세스)이 소리를 내기 전에 멈춘다.
     * 안내가 끝날 때까지(최대 WAKE_TIMEOUT_MS) CPU를 깨워 둔다.
     */
    private var wakeLock: PowerManager.WakeLock? = null

    /**
     * 삼성 TTS는 목소리를 앱이 아니라 엔진 설정에서 고르고, 이미 연결된 엔진은 연결할 때의 목소리를 계속 쓴다.
     * 그래서 설정에서 목소리를 바꿔도 서비스는 예전 목소리로 읽는다(미리 듣기는 화면을 열 때 새로 연결해 새 목소리).
     * 화면이 꺼질 때마다 엔진을 다시 연결해, 밤에 쓰기 전에 항상 최신 엔진 설정을 반영한다.
     */
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (tts?.isSpeaking == true || pendingSpeak) return // 안내 중에는 끊지 않는다
            PocLog.add(this@PocService, "화면 꺼짐: TTS 다시 연결 (엔진 목소리 설정 반영)")
            startTts()
        }
    }

    private var lastEventAt = 0L
    // 두 번 누르기 판정용. 일부 기기(예: Galaxy S20+)는 키를 뗄 때 dir=0을 보내므로 음량 단계 입력만 기록한다
    private var lastStepAt = 0L
    private var lastDirection = 0

    @Volatile
    private var speakRequestedAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        prefs = PocPrefs(this)
        val source = intent?.getStringExtra(EXTRA_SOURCE) ?: SOURCE_RESTART
        if (!goForeground(source)) {
            // startForegroundService() 뒤 startForeground()가 실패하면 일부 버전은 이어서 앱을 강제 종료한다.
            // 그 종료는 이 실패의 결과이지 별개의 문제가 아니다.
            PocLog.add(this, "서비스 중지: 이어서 플랫폼이 앱을 강제 종료할 수 있음 (위 실패의 결과)")
            stopSelf()
            return START_NOT_STICKY
        }
        if (session == null) setUp() else applySilentAudioSetting()
        return START_STICKY
    }

    private fun goForeground(source: String): Boolean {
        val (type, typeName) = when {
            Build.VERSION.SDK_INT >= 34 && prefs.fgsType == PocPrefs.TYPE_SPECIAL_USE ->
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE to "specialUse"
            // API 29~33에는 specialUse가 없으므로 mediaPlayback으로 시작한다
            Build.VERSION.SDK_INT >= 29 ->
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK to "mediaPlayback"
            else -> 0 to "none(API<29)"
        }
        return try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), type)
            PocLog.add(this, "FGS 시작 성공 source=$source type=$typeName | ${PocLog.deviceInfo}")
            true
        } catch (e: Exception) {
            PocLog.add(this, "FGS 시작 실패 source=$source type=$typeName ${e.javaClass.simpleName}: ${e.message}")
            false
        }
    }

    private fun setUp() {
        audio = getSystemService(AudioManager::class.java)
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TimeVoice:speak")
            .apply { setReferenceCounted(false) }

        val provider = object : VolumeProviderCompat(VolumeProviderCompat.VOLUME_CONTROL_RELATIVE, 100, 50) {
            override fun onAdjustVolume(direction: Int) = onVolumeKey(direction)
        }
        session = MediaSessionCompat(this, "TimeVoicePoC").apply {
            setPlaybackToRemote(provider)
            setPlaybackState(
                PlaybackStateCompat.Builder()
                    .setState(PlaybackStateCompat.STATE_PLAYING, 0L, 1f)
                    .setActions(PlaybackStateCompat.ACTION_PLAY_PAUSE)
                    .build()
            )
            isActive = true
        }

        applySilentAudioSetting()

        startTts()
        // 시스템 방송이라 exported 플래그가 필요 없다
        registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))

        PocLog.add(this, "세션 활성화 | ${snapshot()}")
    }

    /** 서비스가 이미 떠 있을 때 "서비스 시작"을 다시 눌러도 무음 오디오 설정이 반영되게 한다. */
    private fun applySilentAudioSetting() {
        val wanted = prefs.silentAudio
        val running = silentPlayer != null
        if (wanted == running) {
            PocLog.add(this, "무음 오디오 상태 유지: ${if (running) "ON" else "OFF"}")
            return
        }
        if (wanted) {
            silentPlayer = try {
                SilentPlayer().also { it.start() }
            } catch (e: Exception) {
                PocLog.add(this, "무음 오디오 시작 실패 ${e.javaClass.simpleName}: ${e.message}")
                null
            }
        } else {
            silentPlayer?.stop()
            silentPlayer = null
        }
        PocLog.add(this, "무음 오디오 변경: ${if (silentPlayer != null) "ON" else "OFF"}")
    }

    private fun startTts() {
        tts?.shutdown()
        ttsReady = false
        appliedLanguage = null
        tts = VoiceSettings.create(this, prefs) { engine, status -> onTtsInit(engine, status) }
    }

    /** speak()가 실패하면 엔진 연결이 끊긴 것으로 보고 다시 연결한 뒤 읽는다. */
    private fun restartTtsAndSpeak(reason: String) {
        PocLog.add(this, "TTS 다시 연결 ($reason)")
        pendingSpeak = true
        startTts()
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
    }

    private fun onTtsInit(engine: TextToSpeech, status: Int) {
        if (engine !== tts) return // 그사이 엔진을 다시 만든 경우
        if (status != TextToSpeech.SUCCESS) {
            PocLog.add(this, "TTS 초기화 실패 status=$status")
            pendingSpeak = false
            releaseWakeLock()
            return
        }
        val langResult = VoiceSettings.configure(engine, prefs)
        appliedLanguage = prefs.ttsLanguage
        appliedVoice = engine.voice?.name
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                val latency = SystemClock.elapsedRealtime() - speakRequestedAt
                PocLog.add(this@PocService, "TTS 재생 시작 (요청 후 ${latency}ms)")
            }

            override fun onDone(utteranceId: String?) {
                PocLog.add(this@PocService, "TTS 재생 끝")
                releaseWakeLock()
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) = releaseWakeLock()

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                PocLog.add(this@PocService, "TTS 재생 오류")
                releaseWakeLock()
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                PocLog.add(this@PocService, "TTS 재생 오류 errorCode=$errorCode")
                releaseWakeLock()
            }
        })
        ttsReady = langResult >= TextToSpeech.LANG_AVAILABLE
        PocLog.add(
            this,
            "TTS 초기화 engine=${engine.defaultEngine.takeIf { prefs.ttsEngine == null } ?: prefs.ttsEngine} " +
                "voice=$appliedVoice lang=$appliedLanguage setLanguage=$langResult → ${if (ttsReady) "사용 가능" else "이 언어 음성 없음, 안내 불가"}"
        )
        if (pendingSpeak) {
            pendingSpeak = false
            if (ttsReady) speakNow(retry = false) else releaseWakeLock()
        }
    }

    /** 메인 스레드에서 호출된다. */
    private fun onVolumeKey(direction: Int) {
        val now = SystemClock.elapsedRealtime()
        val delta = if (lastEventAt == 0L) -1L else now - lastEventAt
        val isStep = direction == AudioManager.ADJUST_RAISE || direction == AudioManager.ADJUST_LOWER

        // TTS 판정을 먼저 해서 음량 조절·상태 기록 시간이 TTS 지연 측정에 섞이지 않게 한다
        val stepDelta = if (lastStepAt == 0L) -1L else now - lastStepAt
        val triggerTts = prefs.naiveTts && isStep && direction == lastDirection && stepDelta in 0..500
        if (triggerTts) speakNow()

        if (delta < 0 || delta > 2000) {
            PocLog.add(this, "--- 새 입력 묶음 | ${snapshot()}")
        }

        val screenOn = getSystemService(PowerManager::class.java).isInteractive
        val line = StringBuilder("KEY dir=$direction Δ=${delta}ms screenOn=$screenOn")
        if (!isStep) line.append(" (음량 단계가 아닌 코드: mute/toggle 등)")

        if (prefs.forwardToAlarm && isStep) {
            val before = audio.getStreamVolume(AudioManager.STREAM_ALARM)
            try {
                audio.adjustStreamVolume(AudioManager.STREAM_ALARM, direction, 0) // 플래그 0: 음량 UI 미표시
            } catch (e: SecurityException) {
                line.append(" adjustErr=${e.message}")
            }
            val after = audio.getStreamVolume(AudioManager.STREAM_ALARM)
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            line.append(" alarm $before→$after/$max")
        }

        if (triggerTts) {
            line.append(" → TTS 요청")
        } else if (prefs.naiveTts && isStep && direction == lastDirection && stepDelta > 500) {
            // 깊은 절전에서 깨어나는 지연으로 두 번 누르기가 판정 창(500ms)을 넘었는지 확인용
            line.append(" (두 번 누르기 간격 초과 step Δ=${stepDelta}ms)")
        }
        PocLog.add(this, line.toString())

        lastEventAt = now
        if (isStep) {
            lastStepAt = now
            // 두 번 누르기로 판정되면 기록을 초기화해 세 번째 입력이 다시 TTS를 내지 않게 한다 (FR-1.6)
            lastDirection = if (triggerTts) 0 else direction
        }
        // dir=0(키 뗌, mute/toggle 등)은 판정 상태를 건드리지 않는다
    }

    private fun speakNow(retry: Boolean = true) {
        // 엔진 연결·합성·재생이 끝날 때까지 CPU를 깨워 둔다. 해제는 onDone/onStop/onError, 못 받으면 시간 초과로
        wakeLock?.acquire(WAKE_TIMEOUT_MS)
        val engine = tts
        if (engine == null || appliedLanguage == null) {
            // 아직 초기화 중이면 끝난 뒤 읽는다
            PocLog.add(this, "TTS 준비 중, 준비되면 안내")
            pendingSpeak = true
            if (engine == null) startTts()
            return
        }
        // 화면에서 바꾼 언어·목소리·속도를 서비스 재시작 없이 반영한다. 조회는 바뀌었을 때만 한다
        if (prefs.ttsLanguage != appliedLanguage) {
            val langResult = VoiceSettings.applyLanguage(engine, prefs)
            appliedLanguage = prefs.ttsLanguage
            appliedVoice = engine.voice?.name
            ttsReady = langResult >= TextToSpeech.LANG_AVAILABLE
            PocLog.add(this, "안내 언어 변경 lang=$appliedLanguage setLanguage=$langResult voice=$appliedVoice")
        } else if (prefs.ttsVoice != null && prefs.ttsVoice != appliedVoice) {
            appliedVoice = VoiceSettings.applyVoice(engine, prefs.ttsVoice)
        }
        if (!ttsReady) {
            PocLog.add(this, "이 언어 음성이 없어 안내 생략 lang=$appliedLanguage")
            releaseWakeLock()
            return
        }
        engine.setSpeechRate(prefs.ttsRate / 100f)
        speakRequestedAt = SystemClock.elapsedRealtime()
        val result = engine.speak(
            VoiceSettings.timeText(prefs.ttsLanguage), TextToSpeech.QUEUE_FLUSH, VoiceSettings.params(prefs),
            "poc-$speakRequestedAt"
        )
        if (result != TextToSpeech.SUCCESS) {
            PocLog.add(this, "TTS speak() 실패 result=$result")
            if (retry) restartTtsAndSpeak("speak 실패") else releaseWakeLock()
        }
    }

    /** PoC (d) 조건 기록: 무음/진동, 방해 금지, 다른 앱 재생, 통화, 배터리 최적화 */
    private fun snapshot(): String {
        val nm = getSystemService(NotificationManager::class.java)
        val pm = getSystemService(PowerManager::class.java)
        val ringer = when (audio.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> "silent"
            AudioManager.RINGER_MODE_VIBRATE -> "vibrate"
            else -> "normal"
        }
        val dnd = when (nm.currentInterruptionFilter) {
            NotificationManager.INTERRUPTION_FILTER_ALL -> "off"
            NotificationManager.INTERRUPTION_FILTER_PRIORITY -> "priority"
            NotificationManager.INTERRUPTION_FILTER_ALARMS -> "alarmsOnly"
            NotificationManager.INTERRUPTION_FILTER_NONE -> "totalSilence"
            else -> "unknown"
        }
        val mode = when (audio.mode) {
            AudioManager.MODE_IN_CALL -> "inCall"
            AudioManager.MODE_IN_COMMUNICATION -> "inCommunication"
            AudioManager.MODE_RINGTONE -> "ringtone"
            else -> "normal"
        }
        return "silentAudio=${silentPlayer != null} forwardToAlarm=${prefs.forwardToAlarm} naiveTts=${prefs.naiveTts} " +
            "ringer=$ringer dnd=$dnd musicActive=${audio.isMusicActive} audioMode=$mode " +
            "batteryOptIgnored=${pm.isIgnoringBatteryOptimizations(packageName)} " +
            "alarmVol=${audio.getStreamVolume(AudioManager.STREAM_ALARM)}/${audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)}"
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "PoC 서비스", NotificationManager.IMPORTANCE_LOW)
        )
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("TimeVoice PoC 실행 중")
            .setContentText("볼륨 키 입력을 기록하고 있습니다")
            .setOngoing(true)
            .setContentIntent(openApp)
            .build()
    }

    override fun onDestroy() {
        session?.run {
            isActive = false
            release()
        }
        if (session != null) unregisterReceiver(screenOffReceiver)
        session = null
        silentPlayer?.stop()
        silentPlayer = null
        tts?.shutdown()
        tts = null
        releaseWakeLock()
        PocLog.add(this, "서비스 종료")
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "poc"
        private const val NOTIFICATION_ID = 1
        private const val EXTRA_SOURCE = "source"
        private const val WAKE_TIMEOUT_MS = 10_000L

        const val SOURCE_UI = "ui"
        const val SOURCE_BOOT = "boot"
        const val SOURCE_RESTART = "systemRestart"

        fun intent(context: Context, source: String): Intent =
            Intent(context, PocService::class.java).putExtra(EXTRA_SOURCE, source)
    }
}
