package app.timevoice.poc

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/** PoC (f): Android 15+ / targetSdk 35에서 부팅 직후 FGS 시작이 허용되는지 확인한다. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val prefs = PocPrefs(context)
        PocLog.add(context, "BOOT_COMPLETED 수신 autoStart=${prefs.autoStartOnBoot} fgsType=${prefs.fgsType}")
        if (!prefs.autoStartOnBoot) return
        try {
            ContextCompat.startForegroundService(context, PocService.intent(context, PocService.SOURCE_BOOT))
        } catch (e: Exception) {
            PocLog.add(context, "부팅 시 startForegroundService 실패 ${e.javaClass.simpleName}: ${e.message}")
        }
    }
}
