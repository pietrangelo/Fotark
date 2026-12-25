package dev.fotark.esperimenti

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import android.provider.Settings

class Applicazione : Application() {
    override fun onCreate() {
        super.onCreate()
        Rapporto.apri(this)
        segnalaInterruzione()
        getSystemService(StorageManager::class.java).registerStorageVolumeCallback(
            mainExecutor,
            object : StorageManager.StorageVolumeCallback() {
                override fun onStateChanged(volume: StorageVolume) {
                    if (!volume.isRemovable) return
                    Rapporto.riga("Unita' \"${volume.getDescription(this@Applicazione)}\": stato ${volume.state}")
                    if (volume.state == "unmounted" || volume.state == "bad_removal" || volume.state == "removed") {
                        memoria.edit().putInt("distacchi", memoria.getInt("distacchi", 0) + 1).commit()
                    }
                }
            })
    }

    /** Se una prova era in corso, il processo e' stato chiuso: e' un risultato, va scritto. */
    private fun segnalaInterruzione() {
        val prova = memoria.getString("inCorso", null) ?: return
        val battito = memoria.getString("battito", "nessuno")
        Rapporto.riga("$prova INTERROTTA: l'app e' stata chiusa. Ultimo segno di vita: $battito")
        val uscita = getSystemService(ActivityManager::class.java)
            .getHistoricalProcessExitReasons(packageName, 0, 1).firstOrNull()
        if (uscita != null) {
            Rapporto.riga("  motivo di Android: codice ${uscita.reason}, stato ${uscita.status}, ${uscita.description}")
        }
        memoria.edit().remove("inCorso").commit()
    }
}

val Context.memoria: SharedPreferences
    get() = applicationContext.getSharedPreferences("prove", Context.MODE_PRIVATE)

val Context.avvii: Int
    get() = Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, -1)
