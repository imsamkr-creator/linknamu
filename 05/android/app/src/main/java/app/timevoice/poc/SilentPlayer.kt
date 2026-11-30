package app.timevoice.poc

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

/**
 * 무음 PCM을 무한 반복 재생한다. 오디오 포커스는 요청하지 않는다(다른 앱 재생을 끊지 않기 위해).
 * 일부 Android 버전은 실제로 오디오를 출력하는 세션에만 볼륨 키를 보내므로 PoC (b)에서 켜고 끄며 비교한다.
 */
class SilentPlayer {
    private var track: AudioTrack? = null

    fun start() {
        if (track != null) return
        val sampleRate = 8000
        val samples = sampleRate // 1초 분량
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples * 2)
            .build()
        t.write(ShortArray(samples), 0, samples)
        t.setLoopPoints(0, samples, -1)
        t.play()
        track = t
    }

    fun stop() {
        track?.run {
            stop()
            release()
        }
        track = null
    }
}
