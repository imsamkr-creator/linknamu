package app.timevoice.poc

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Calendar
import java.util.Locale

/** 서비스의 안내와 화면의 미리 듣기가 같은 음성 설정을 쓰도록 모아 둔다. */
object VoiceSettings {

    private val ATTRS: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM) // 무음·진동·방해 금지(알람 허용)에서도 들리도록 알람 채널로 낸다
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    /** prefs에 고른 엔진이 있으면 그 엔진으로, 없으면 시스템 기본 엔진으로 만든다. */
    fun create(context: Context, prefs: PocPrefs, onInit: (TextToSpeech, Int) -> Unit): TextToSpeech {
        lateinit var engine: TextToSpeech
        val listener = TextToSpeech.OnInitListener { status -> onInit(engine, status) }
        val name = prefs.ttsEngine
        engine = if (name == null) TextToSpeech(context, listener) else TextToSpeech(context, listener, name)
        return engine
    }

    /** 고를 수 있는 안내 언어 (PRD FR-4: 한국어·영어). 첫 값은 언어 태그, 둘째 값은 화면 표시 이름 */
    val LANGUAGES = listOf(PocPrefs.LANG_KO to "한국어", PocPrefs.LANG_EN to "English")

    fun locale(language: String): Locale = if (language == PocPrefs.LANG_KO) Locale.KOREA else Locale.US

    /** 초기화 직후 한 번 호출한다. setLanguage 결과를 돌려준다. */
    fun configure(engine: TextToSpeech, prefs: PocPrefs): Int {
        engine.setAudioAttributes(ATTRS)
        val lang = applyLanguage(engine, prefs)
        engine.setSpeechRate(prefs.ttsRate / 100f)
        return lang
    }

    /** 언어를 바꾸고 그 언어의 저장된 목소리를 다시 고른다. setLanguage가 목소리를 기본값으로 되돌리기 때문이다. */
    fun applyLanguage(engine: TextToSpeech, prefs: PocPrefs): Int {
        val lang = engine.setLanguage(locale(prefs.ttsLanguage))
        applyVoice(engine, prefs.ttsVoice)
        return lang
    }

    /** 목소리를 바꾼다. 찾지 못하면 엔진의 기본 한국어 목소리를 그대로 쓴다. 적용된 이름을 돌려준다. */
    fun applyVoice(engine: TextToSpeech, name: String?): String? {
        if (name == null) return engine.voice?.name
        val voice = engine.voices?.firstOrNull { it.name == name } ?: return engine.voice?.name
        engine.voice = voice
        return voice.name
    }

    /** 발화마다 넘기는 음량. 알람 음량 대비 비율이라 알람 소리 자체는 바뀌지 않는다. */
    fun params(prefs: PocPrefs): Bundle = Bundle().apply {
        putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, prefs.ttsVolume / 100f)
    }

    /**
     * 기기에 설치돼 인터넷 없이 쓸 수 있는, 고른 언어의 목소리. 이름순.
     * 인터넷이 필요한 목소리는 밤에 연결이 끊기면 안내가 늦거나 안 나오므로 뺀다.
     * Google의 "ko-KR-language"·"en-US-language"는 기본 목소리를 가리키는 별칭이라 중복이어서 뺀다.
     */
    fun offlineVoices(engine: TextToSpeech, language: String): List<Voice> =
        engine.voices.orEmpty()
            .filter { it.locale.language == locale(language).language && !it.isNetworkConnectionRequired }
            .filterNot { it.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) == true }
            .filterNot { it.features?.contains("legacySetLanguageVoice") == true }
            .sortedBy { it.name }

    /** Google 한국어 목소리 코드 → 사람이 알아볼 이름. 성별은 들어 보고 확인할 것. */
    private val GOOGLE_KO_NAMES = mapOf(
        "ko-kr-x-ism-local" to "여성 1",
        "ko-kr-x-kob-local" to "여성 2",
        "ko-kr-x-koc-local" to "남성 1",
        "ko-kr-x-kod-local" to "남성 2",
    )

    fun label(voice: Voice): String = GOOGLE_KO_NAMES[voice.name]?.let { "$it (${voice.name})" } ?: voice.name

    /** 시각만 짧게 읽는다 (PRD §FR-2 문구 규격, 24시간제). 예: "13시 45분", "13시", "13:45", "13:00" */
    fun timeText(language: String): String {
        val cal = Calendar.getInstance()
        val h = cal.get(Calendar.HOUR_OF_DAY)
        val m = cal.get(Calendar.MINUTE)
        return if (language == PocPrefs.LANG_KO) {
            if (m == 0) "${h}시" else "${h}시 ${m}분"
        } else {
            String.format(Locale.US, "%d:%02d", h, m)
        }
    }
}
