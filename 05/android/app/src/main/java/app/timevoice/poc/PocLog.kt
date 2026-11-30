package app.timevoice.poc

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 앱 내부 파일에 남는 PoC 로그. 화면 꺼짐·재부팅 중 기록도 나중에 앱에서 확인/복사할 수 있다. */
object PocLog {
    private const val FILE_NAME = "poc_log.txt"
    private const val TAG = "TimeVoicePoC"
    private val mainHandler = Handler(Looper.getMainLooper())
    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    /** 화면이 열려 있을 때만 설정된다. 메인 스레드에서 호출된다. */
    @Volatile
    var listener: (() -> Unit)? = null

    val deviceInfo: String
        get() = "${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) / ${Build.FINGERPRINT}"

    @Synchronized
    fun add(context: Context, message: String) {
        Log.i(TAG, message)
        val line = "${timeFormat.format(Date())} $message\n"
        File(context.filesDir, FILE_NAME).appendText(line)
        notifyListener()
    }

    @Synchronized
    fun read(context: Context): String {
        val file = File(context.filesDir, FILE_NAME)
        return if (file.exists()) file.readText() else ""
    }

    @Synchronized
    fun clear(context: Context) {
        File(context.filesDir, FILE_NAME).delete()
        notifyListener()
    }

    private val notifyRunnable = Runnable { listener?.invoke() }

    /** 로그가 연달아 쌓여도 화면 갱신(파일 전체 읽기)은 200ms에 한 번만 한다. */
    private fun notifyListener() {
        mainHandler.removeCallbacks(notifyRunnable)
        mainHandler.postDelayed(notifyRunnable, 200)
    }
}
