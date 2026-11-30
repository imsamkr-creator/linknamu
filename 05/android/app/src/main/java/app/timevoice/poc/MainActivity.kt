package app.timevoice.poc

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat

/** PoC 조작 화면. 본 구현의 단일 화면(PRD §5)과는 별개다. */
class MainActivity : Activity() {

    private lateinit var prefs: PocPrefs
    private lateinit var logView: TextView
    private lateinit var engineGroup: RadioGroup
    private lateinit var voiceSpinner: Spinner

    /** 미리 듣기 전용 엔진. 서비스의 엔진과 별개라 서비스가 꺼져 있어도 들어 볼 수 있다. */
    private var previewTts: TextToSpeech? = null
    private var previewReady = false
    private var voiceNames: List<String> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = PocPrefs(this)
        setContentView(buildLayout())
        requestNotificationPermissionIfNeeded()
        startPreviewEngine()
    }

    override fun onDestroy() {
        previewTts?.shutdown()
        previewTts = null
        super.onDestroy()
    }

    private fun startPreviewEngine() {
        previewTts?.shutdown()
        previewReady = false
        previewTts = VoiceSettings.create(this, prefs) { engine, status ->
            runOnUiThread { onPreviewEngineReady(engine, status) }
        }
    }

    private fun onPreviewEngineReady(engine: TextToSpeech, status: Int) {
        if (engine !== previewTts) return // 그사이 엔진을 또 바꾼 경우
        if (status != TextToSpeech.SUCCESS) {
            toast("음성 엔진을 열지 못했습니다")
            return
        }
        val langResult = VoiceSettings.configure(engine, prefs)
        previewReady = true
        if (langResult < TextToSpeech.LANG_AVAILABLE) {
            toast("이 엔진에는 고른 언어의 음성이 없습니다. 다른 엔진을 고르거나 음성 데이터를 설치해 주세요")
        }
        val currentEngine = prefs.ttsEngine ?: engine.defaultEngine
        val currentVoice = prefs.ttsVoice ?: engine.voice?.name

        engineGroup.setOnCheckedChangeListener(null)
        engineGroup.removeAllViews()
        engine.engines.forEach { info ->
            val rb = RadioButton(this).apply { id = View.generateViewId(); text = info.label; tag = info.name }
            engineGroup.addView(rb)
            if (info.name == currentEngine) engineGroup.check(rb.id)
        }
        engineGroup.setOnCheckedChangeListener { group, checkedId ->
            val name = group.findViewById<RadioButton>(checkedId)?.tag as? String ?: return@setOnCheckedChangeListener
            if (name == currentEngine) return@setOnCheckedChangeListener
            prefs.ttsEngine = name
            prefs.ttsVoice = null // 목소리 이름은 엔진마다 다르다
            startPreviewEngine()
            toast("엔진을 바꿨습니다. 서비스를 중지했다가 다시 시작해 주세요")
        }

        val language = prefs.ttsLanguage
        val allInLang = engine.voices.orEmpty()
            .filter { it.locale.language == VoiceSettings.locale(language).language }
            .sortedBy { it.name }
        PocLog.add(
            this,
            "음성 목록 engine=$currentEngine $language=${allInLang.size}개: " + allInLang.joinToString(", ") {
                "${it.name}[net=${it.isNetworkConnectionRequired} q=${it.quality} feat=${it.features}]"
            }
        )
        val voices = VoiceSettings.offlineVoices(engine, language)
        voiceNames = voices.map { it.name }
        val labels = voices.map { VoiceSettings.label(it) }
            .ifEmpty { listOf("기본 목소리 (이 엔진은 앱에서 목소리를 고를 수 없음)") }
        voiceSpinner.onItemSelectedListener = null
        voiceSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
        val selected = voiceNames.indexOf(currentVoice)
        if (selected >= 0) voiceSpinner.setSelection(selected, false)
        voiceSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val name = voiceNames.getOrNull(position) ?: return
                // 화면을 열 때 지금 목소리가 다시 선택되는 호출은 무시한다
                if (name == (prefs.ttsVoice ?: engine.voice?.name)) return
                prefs.ttsVoice = name
                preview()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }

    private fun preview() {
        val engine = previewTts
        if (engine == null || !previewReady) {
            toast("음성 엔진을 준비하는 중입니다")
            return
        }
        VoiceSettings.applyVoice(engine, prefs.ttsVoice)
        engine.setSpeechRate(prefs.ttsRate / 100f)
        engine.speak(
            VoiceSettings.timeText(prefs.ttsLanguage), TextToSpeech.QUEUE_FLUSH, VoiceSettings.params(prefs), "preview"
        )
    }

    override fun onResume() {
        super.onResume()
        PocLog.listener = { refreshLog() }
        refreshLog()
    }

    override fun onPause() {
        PocLog.listener = null
        super.onPause()
    }

    private fun buildLayout(): View {
        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        root.addView(TextView(this).apply {
            text = PocLog.deviceInfo
            setTypeface(typeface, Typeface.BOLD)
        })

        root.addView(button("서비스 시작") {
            ContextCompat.startForegroundService(this, PocService.intent(this, PocService.SOURCE_UI))
        })
        root.addView(button("서비스 중지") {
            stopService(PocService.intent(this, PocService.SOURCE_UI))
        })

        root.addView(label("FGS 타입 (서비스 재시작 시 적용, API 34 미만은 항상 mediaPlayback)"))
        root.addView(RadioGroup(this).apply {
            orientation = RadioGroup.HORIZONTAL
            val special = RadioButton(context).apply { id = View.generateViewId(); text = "specialUse" }
            val media = RadioButton(context).apply { id = View.generateViewId(); text = "mediaPlayback" }
            addView(special)
            addView(media)
            check(if (prefs.fgsType == PocPrefs.TYPE_SPECIAL_USE) special.id else media.id)
            setOnCheckedChangeListener { _, checkedId ->
                prefs.fgsType = if (checkedId == special.id) PocPrefs.TYPE_SPECIAL_USE else PocPrefs.TYPE_MEDIA_PLAYBACK
            }
        })

        root.addView(checkBox("(b) 무음 오디오 재생 (재시작 시 적용)", prefs.silentAudio) { prefs.silentAudio = it })
        root.addView(checkBox("(e) 키 입력을 알람 음량 조절로 전달", prefs.forwardToAlarm) { prefs.forwardToAlarm = it })
        root.addView(checkBox("(d) 같은 키 2회 → TTS (단순 판정)", prefs.naiveTts) { prefs.naiveTts = it })
        root.addView(checkBox("(f) 부팅 시 자동 시작", prefs.autoStartOnBoot) { prefs.autoStartOnBoot = it })

        root.addView(label("안내 음성 (언어·음량·속도·목소리는 바로 적용, 엔진은 서비스 재시작 시 적용)"))
        root.addView(RadioGroup(this).apply {
            orientation = RadioGroup.HORIZONTAL
            VoiceSettings.LANGUAGES.forEach { (tag, name) ->
                val rb = RadioButton(context).apply { id = View.generateViewId(); text = name; this.tag = tag }
                addView(rb)
                if (tag == prefs.ttsLanguage) check(rb.id)
            }
            setOnCheckedChangeListener { group, checkedId ->
                val tag = group.findViewById<RadioButton>(checkedId)?.tag as? String ?: return@setOnCheckedChangeListener
                if (tag == prefs.ttsLanguage) return@setOnCheckedChangeListener
                prefs.ttsLanguage = tag
                prefs.ttsVoice = null // 목소리는 언어마다 다르다
                startPreviewEngine() // 목소리 목록을 새 언어로 다시 채운다
            }
        })
        root.addView(slider("음량 (알람 음량 대비)", 10, 100, prefs.ttsVolume) { prefs.ttsVolume = it })
        root.addView(slider("말하기 속도", 50, 150, prefs.ttsRate) { prefs.ttsRate = it })
        engineGroup = RadioGroup(this).apply { orientation = RadioGroup.VERTICAL }
        root.addView(engineGroup)
        voiceSpinner = Spinner(this)
        root.addView(voiceSpinner)
        root.addView(button("미리 듣기") { preview() })

        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(button("로그 복사") { copyLog() })
            addView(button("로그 지우기") { PocLog.clear(this@MainActivity) })
        })

        logView = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 11f
            setTextIsSelectable(true)
        }
        root.addView(logView)

        return ScrollView(this).apply { addView(root) }
    }

    private fun refreshLog() {
        val text = PocLog.read(this)
        logView.text = text.ifEmpty { "(로그 없음)" }
    }

    private fun copyLog() {
        val clipboard = getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("poc-log", "${PocLog.deviceInfo}\n${PocLog.read(this)}"))
        Toast.makeText(this, "로그를 복사했습니다", Toast.LENGTH_SHORT).show()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    private fun button(text: String, onClick: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        setOnClickListener { onClick() }
    }

    private fun label(text: String) = TextView(this).apply {
        this.text = text
        setPadding(0, 24, 0, 0)
    }

    /** 손을 떼면 바로 미리 듣기로 들려준다. */
    private fun slider(name: String, min: Int, max: Int, initial: Int, onChange: (Int) -> Unit): View {
        val text = TextView(this).apply { this.text = "$name ${initial}%" }
        val bar = SeekBar(this).apply {
            this.min = min
            this.max = max
            progress = initial
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, value: Int, fromUser: Boolean) {
                    text.text = "$name ${value}%"
                    if (fromUser) onChange(value)
                }

                override fun onStartTrackingTouch(seekBar: SeekBar) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar) = preview()
            })
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(text)
            addView(bar)
        }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private fun checkBox(text: String, initial: Boolean, onChange: (Boolean) -> Unit) = CheckBox(this).apply {
        this.text = text
        isChecked = initial
        setOnCheckedChangeListener { _, checked -> onChange(checked) }
    }
}
