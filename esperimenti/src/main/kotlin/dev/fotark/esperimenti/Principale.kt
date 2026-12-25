package dev.fotark.esperimenti

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.storage.StorageManager
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class Principale : Activity() {
    private lateinit var stato: TextView
    private lateinit var testo: TextView
    private val principale = Handler(Looper.getMainLooper())
    private val ridisegna = Runnable {
        stato.text = Rapporto.stato
        testo.text = Rapporto.testo().takeLast(6000)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val colonna = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        stato = TextView(this).apply { textSize = 18f }
        testo = TextView(this).apply { textSize = 12f; setTextIsSelectable(true) }
        colonna.addView(stato)

        fun pulsante(etichetta: String, azione: () -> Unit) =
            colonna.addView(Button(this).apply { text = etichetta; isAllCaps = false; setOnClickListener { azione() } })

        pulsante("1. Scegli la chiavetta") { scegli() }
        pulsante("2. Prove rapide (S6, S3, S2, S1, osservazioni)") { avvia("Prove rapide", true) { it.rapide() } }
        pulsante("3. Controllo dopo aver ricollegato") { avvia("Controllo", false) { it.dopoRicollegamento() } }
        pulsante("4. Velocità, 10 GB (S5)") { avvia("S5", true) { it.s5(intent.getLongExtra("megabyte", 10_240)) } }
        pulsante("5. Schermo spento, 60 minuti (S4)") { avvia("S4", true) { it.s4(intent.getLongExtra("minuti", 60), false) } }
        pulsante("6. Come 5, con blocco CPU (solo se 5 fallisce)") { avvia("S4 con blocco CPU", true) { it.s4(intent.getLongExtra("minuti", 60), true) } }
        pulsante("7. Stacca durante la copia (facoltativa)") { avvia("Distacco", true) { it.distacco() } }
        pulsante("8. Capacità vera: riempie la chiavetta (facoltativa)") {
            chiedi("La prova riempie tutto lo spazio libero e può durare ore. Continuare?") {
                avvia("Capacità", true) { it.capacita(intent.getLongExtra("riempi", Long.MAX_VALUE)) }
            }
        }
        pulsante("Condividi il rapporto") { condividi() }
        pulsante("Interrompi la prova") { Lavoro.interrompi("pulsante") }
        pulsante("Cancella i file di prova dalla chiavetta") {
            chiedi("Cancellare la cartella FotarkProva dalla chiavetta?") { avvia("Pulizia", false) { it.pulisci() } }
        }
        pulsante("Ricomincia il rapporto") {
            chiedi("Cancellare il rapporto salvato su questo telefono?") { Rapporto.ricomincia(this) }
        }
        colonna.addView(testo)

        setContentView(ScrollView(this).apply {
            addView(colonna)
            clipToPadding = false
            setOnApplyWindowInsetsListener { v: View, i: WindowInsets ->
                val b = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                v.setPadding(b.left + 24, b.top + 24, b.right + 24, b.bottom + 24)
                i
            }
        })
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        Rapporto.suAggiornamento = {
            principale.removeCallbacks(ridisegna)
            principale.postDelayed(ridisegna, 200)
        }
        ridisegna.run()
    }

    override fun onStop() {
        Rapporto.suAggiornamento = null
        super.onStop()
    }

    private fun scegli() {
        val rimovibili = getSystemService(StorageManager::class.java).storageVolumes.filter { it.isRemovable }
        val unita = rimovibili.firstOrNull { it.state == "mounted" }
        if (unita == null) {
            // Osservazione 6: distinguere "non c'e'" da "c'e', ma il formato non si legge".
            Rapporto.riga("OSS6 nessuna chiavetta utilizzabile. Android vede: " +
                rimovibili.joinToString { "${it.getDescription(this)} (${it.state})" }.ifEmpty { "nessuna unità" })
            return
        }
        @Suppress("DEPRECATION")
        startActivityForResult(unita.createOpenDocumentTreeIntent(), 1)
    }

    @Deprecated("Basta per codice usa e getta")
    override fun onActivityResult(codice: Int, esito: Int, dati: Intent?) {
        val uri = dati?.data
        if (codice != 1 || esito != RESULT_OK || uri == null) return
        contentResolver.takePersistableUriPermission(
            uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        memoria.edit().putString("albero", uri.toString()).commit()
        Rapporto.riga("--- Chiavetta scelta: ${uri.lastPathSegment}")
    }

    private fun avvia(nome: String, conServizio: Boolean, prova: (Prove) -> Unit) {
        val albero = memoria.getString("albero", null)
        if (albero == null) {
            Rapporto.riga("Prima scegli la chiavetta (pulsante 1)")
            return
        }
        val prove = Prove(applicationContext, Uri.parse(albero))
        Lavoro.avvia(this, nome, conServizio) { prova(prove) }
    }

    private fun chiedi(domanda: String, si: () -> Unit) {
        AlertDialog.Builder(this).setMessage(domanda)
            .setPositiveButton("Sì") { _, _ -> si() }
            .setNegativeButton("No", null).show()
    }

    private fun condividi() {
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, Rapporto.testo())
        }, "Condividi il rapporto"))
    }
}
