package com.example.passi.core.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.passi.core.utility.Utility

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val ut = Utility()
        val raccoltaAttiva = ut.loadBoolean(context, ForegroundService.KEY_RACCOLTA_ATTIVA)
        if (!raccoltaAttiva || !ut.hasActivityRecognitionPermission(context)) {
            return
        }

        try {
            ContextCompat.startForegroundService(
                context,
                Intent(context, ForegroundService::class.java)
            )
        } catch (_: IllegalStateException) {
            // Su alcuni dispositivi con restrizioni batteria rigorose l'avvio da background
            // puo' essere bloccato; il servizio verra' riavviato all'apertura dell'app.
        } catch (_: SecurityException) {
            // Permesso revocato nel frattempo: nessun avvio finche' l'utente non lo concede.
        }
    }
}
