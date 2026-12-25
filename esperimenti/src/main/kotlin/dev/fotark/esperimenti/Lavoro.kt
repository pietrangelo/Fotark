package dev.fotark.esperimenti

import android.content.Context
import android.content.Intent
import java.util.concurrent.CancellationException
import java.util.concurrent.Executors

/** Una prova alla volta, su un solo thread. */
object Lavoro {
    private val esecutore = Executors.newSingleThreadExecutor()
    @Volatile var attivo = false
        private set
    @Volatile private var annullato = false

    fun controlla() { if (annullato) throw CancellationException() }

    fun interrompi(perche: String) {
        if (attivo) {
            Rapporto.riga("Interruzione richiesta: $perche")
            annullato = true
        }
    }

    fun avvia(c: Context, nome: String, conServizio: Boolean, prova: () -> Unit) {
        if (attivo) return
        attivo = true
        annullato = false
        val app = c.applicationContext
        app.memoria.edit().putString("inCorso", nome).putString("battito", "avvio").commit()
        if (conServizio) app.startForegroundService(Intent(app, Servizio::class.java).putExtra("nome", nome))
        Rapporto.stato = "$nome in corso…"
        esecutore.execute {
            try {
                prova()
                Rapporto.riga("$nome: FINE")
            } catch (e: CancellationException) {
                Rapporto.riga("$nome: interrotta")
            } catch (e: Throwable) {
                Rapporto.riga("$nome: ERRORE ${e.javaClass.simpleName}: ${e.message}")
            } finally {
                app.memoria.edit().remove("inCorso").commit()
                if (conServizio) app.stopService(Intent(app, Servizio::class.java))
                attivo = false
                Rapporto.stato = "Pronto. Ultima prova: $nome."
            }
        }
    }
}
