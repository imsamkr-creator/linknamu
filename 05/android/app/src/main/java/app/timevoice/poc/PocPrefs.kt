package app.timevoice.poc

import android.content.Context
import java.util.Locale

/** PoC 실험 스위치. 서비스는 시작할 때 값을 읽으므로 바꾼 뒤 서비스를 재시작해야 한다(음량 전달·TTS는 즉시 반영). */
class PocPrefs(context: Context) {
    private val sp = context.getSharedPreferences("poc", Context.MODE_PRIVATE)

    var fgsType: String
        get() = sp.getString(KEY_FGS_TYPE, TYPE_SPECIAL_USE) ?: TYPE_SPECIAL_USE
        set(value) = sp.edit().putString(KEY_FGS_TYPE, value).apply()

    /** PoC (b): 세션이 "재생 중"으로 인정받으려면 실제 오디오 출력이 필요한지 */
    var silentAudio: Boolean
        get() = sp.getBoolean(KEY_SILENT_AUDIO, false)
        set(value) = sp.edit().putBoolean(KEY_SILENT_AUDIO, value).apply()

    /** PoC (e): 받은 키 입력을 STREAM_ALARM 음량 조절로 넘긴다 */
    var forwardToAlarm: Boolean
        get() = sp.getBoolean(KEY_FORWARD_ALARM, true)
        set(value) = sp.edit().putBoolean(KEY_FORWARD_ALARM, value).apply()

    /** PoC (d): 같은 방향 2회(500ms 이내)면 TTS. 길게 누르기를 구분하지 않는 단순 판정 */
    var naiveTts: Boolean
        get() = sp.getBoolean(KEY_NAIVE_TTS, false)
        set(value) = sp.edit().putBoolean(KEY_NAIVE_TTS, value).apply()

    /** PoC (f): BOOT_COMPLETED에서 서비스 자동 시작 */
    var autoStartOnBoot: Boolean
        get() = sp.getBoolean(KEY_AUTO_BOOT, false)
        set(value) = sp.edit().putBoolean(KEY_AUTO_BOOT, value).apply()

    /** 안내 음량, 알람 음량 대비 % (10~100) */
    var ttsVolume: Int
        get() = sp.getInt(KEY_TTS_VOLUME, 50)
        set(value) = sp.edit().putInt(KEY_TTS_VOLUME, value).apply()

    /** 말하기 속도 % (100 = 엔진 기본) */
    var ttsRate: Int
        get() = sp.getInt(KEY_TTS_RATE, 90)
        set(value) = sp.edit().putInt(KEY_TTS_RATE, value).apply()

    /** TTS 엔진 패키지 이름. null이면 시스템 기본 (서비스 재시작 시 적용) */
    var ttsEngine: String?
        get() = sp.getString(KEY_TTS_ENGINE, null)
        set(value) = sp.edit().putString(KEY_TTS_ENGINE, value).apply()

    /** 목소리 이름(Voice.name). null이면 엔진 기본 한국어 목소리 */
    var ttsVoice: String?
        get() = sp.getString(KEY_TTS_VOICE, null)
        set(value) = sp.edit().putString(KEY_TTS_VOICE, value).apply()

    /** 안내 언어. 저장값이 없으면 기기 언어가 한국어면 한국어, 그 밖에는 영어 (PRD FR-4.3) */
    var ttsLanguage: String
        get() = sp.getString(KEY_TTS_LANGUAGE, null)
            ?: if (Locale.getDefault().language == "ko") LANG_KO else LANG_EN
        set(value) = sp.edit().putString(KEY_TTS_LANGUAGE, value).apply()

    companion object {
        const val LANG_KO = "ko"
        const val LANG_EN = "en"

        const val TYPE_SPECIAL_USE = "specialUse"
        const val TYPE_MEDIA_PLAYBACK = "mediaPlayback"

        private const val KEY_FGS_TYPE = "fgsType"
        private const val KEY_SILENT_AUDIO = "silentAudio"
        private const val KEY_FORWARD_ALARM = "forwardToAlarm"
        private const val KEY_NAIVE_TTS = "naiveTts"
        private const val KEY_AUTO_BOOT = "autoStartOnBoot"
        private const val KEY_TTS_VOLUME = "ttsVolume"
        private const val KEY_TTS_RATE = "ttsRate"
        private const val KEY_TTS_ENGINE = "ttsEngine"
        private const val KEY_TTS_VOICE = "ttsVoice"
        private const val KEY_TTS_LANGUAGE = "ttsLanguage"
    }
}
