package dev.fotark.esperimenti

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder

/** Servizio in primo piano di tipo dataSync, lo stesso previsto per Fotark. */
class Servizio : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val canale = NotificationChannel("prove", "Prove in corso", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(canale)
        val apri = PendingIntent.getActivity(
            this, 0, Intent(this, Principale::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notifica = Notification.Builder(this, "prove")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(intent?.getStringExtra("nome") ?: "Prova in corso")
            .setContentText("Non scollegare la chiavetta.")
            .setContentIntent(apri)
            .setOngoing(true)
            .build()
        startForeground(1, notifica, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Lavoro.interrompi("Android ha raggiunto il limite di durata del servizio")
        stopSelf()
    }
}
