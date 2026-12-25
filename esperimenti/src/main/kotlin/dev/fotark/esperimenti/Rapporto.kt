package dev.fotark.esperimenti

import android.content.Context
import android.os.Build
import android.system.Os
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Il rapporto e' scritto subito su file: deve sopravvivere alla chiusura forzata dell'app. */
object Rapporto {
    private lateinit var file: File
    @Volatile var suAggiornamento: (() -> Unit)? = null
    @Volatile var stato: String = "Pronto."
        set(v) { field = v; suAggiornamento?.invoke() }

    fun apri(c: Context) {
        file = File(c.filesDir, "rapporto.txt")
        if (!file.exists()) intestazione(c)
    }

    private fun intestazione(c: Context) {
        val versione = c.packageManager.getPackageInfo(c.packageName, 0).versionName
        riga("FOTARK PROVE M0, app $versione")
        riga("Telefono: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), patch ${Build.VERSION.SECURITY_PATCH}, kernel ${Os.uname().release}")
    }

    @Synchronized fun riga(t: String) {
        val ora = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM HH:mm:ss"))
        file.appendText("$ora $t\n")
        suAggiornamento?.invoke()
    }

    @Synchronized fun testo(): String = file.readText()

    @Synchronized fun ricomincia(c: Context) {
        file.delete()
        intestazione(c)
        suAggiornamento?.invoke()
    }
}
