package dev.fotark.esperimenti

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.ExifInterface
import android.net.Uri
import android.os.BatteryManager
import android.os.PowerManager
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.MediaStore
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID

private const val CARTELLA = "FotarkProva"
private const val SEGNO = "prova.txt"

/** File definitivi tenuti sulla chiavetta durante la prova di distacco. */
private const val TENUTI = 5

/** 14 agosto 2020, 10:15:00 UTC: una data riconoscibile e ben diversa da oggi. */
private const val DATA_VECCHIA = 1597400100L

class Prove(private val c: Context, albero: Uri) {
    private val a = Albero(c.contentResolver, albero)
    private val m = c.memoria
    private fun r(t: String) = Rapporto.riga(t)

    private fun base(): Uri {
        val b = a.cartella(a.radice, CARTELLA)
        if (a.elenca(b).none { it.nome == SEGNO }) {
            val f = a.crea(b, SEGNO)
            a.apri(f, "rw").use { p ->
                java.io.FileOutputStream(p.fileDescriptor).write("Cartella di prova di Fotark. Si puo' cancellare.\n".toByteArray())
            }
        }
        return b
    }

    private fun nuovaCartella(nome: String): Uri {
        val b = base()
        a.elenca(b).filter { it.nome == nome }.forEach { a.elimina(it.uri) }
        return a.crea(b, nome, DocumentsContract.Document.MIME_TYPE_DIR)
    }

    fun descriviUnita() {
        val segno = a.elenca(base()).first { it.nome == SEGNO }.uri
        a.apri(segno, "r").use { p ->
            val strada = runCatching { android.system.Os.readlink("/proc/self/fd/${p.fd}") }.getOrElse { "?" }
            r("Unita': ${Sonda.nomeTipo(Sonda.tipo(p.fd))}, liberi ${a.spazioLibero(segno) / MB} MB, percorso $strada")
        }
    }

    // ---- S6, S3, S2, S1 e osservazioni in sequenza -------------------------------------------------------

    fun rapide() {
        descriviUnita()
        for ((nome, prova) in listOf<Pair<String, () -> Unit>>(
            "S6" to ::s6prepara, "S3" to ::s3, "S2" to ::s2, "S1" to ::s1, "OSS" to ::osservazioni)) {
            Rapporto.stato = "$nome in corso…"
            // Un errore in una prova non deve nascondere le altre.
            try {
                prova()
            } catch (e: java.util.concurrent.CancellationException) {
                throw e
            } catch (e: Exception) {
                r("$nome ERRORE ${e.javaClass.simpleName}: ${e.message}")
            }
        }
        r(">>> Ora scollega la chiavetta, ricollegala e premi il pulsante 3.")
    }

    private fun s6prepara() {
        val codice = UUID.randomUUID().toString()
        val d = nuovaCartella("S6")
        val f = a.crea(d, "codice.txt")
        a.apri(f, "rw").use { p ->
            java.io.FileOutputStream(p.fileDescriptor).write(codice.toByteArray())
            android.system.Os.fsync(p.fileDescriptor)
        }
        m.edit().putString("s6", codice).putInt("s6avvii", c.avvii)
            .putInt("s6distacchi", m.getInt("distacchi", 0)).commit()
        r("S6 preparata. Autorizzazione salvata: ${permessoSalvato()}")
    }

    private fun permessoSalvato() = c.contentResolver.persistedUriPermissions
        .any { it.uri == a.albero && it.isReadPermission && it.isWritePermission }

    private fun s3() {
        val d = nuovaCartella("S3")
        val impronte = StringBuilder()
        var errori = 0
        val inizio = SystemClock.elapsedRealtime()
        for (i in 1..100) {
            val finale = "IMG_%03d.jpg".format(i)
            val temporaneo = a.crea(d, "$finale.part")
            if (i == 1) r("S3 nome creato: ${a.voce(temporaneo).nome} (atteso $finale.part)")
            val sha = a.scrivi(temporaneo, 256L * 1024, 3000L + i)
            val nuovo = a.rinomina(temporaneo, finale)
            val ottenuto = a.voce(nuovo)
            val riletta = a.leggi(nuovo, Lettura.NORMALE).impronta
            if (ottenuto.nome != finale || riletta != sha || ottenuto.byte != 256L * 1024) {
                errori++
                r("S3 errore su $finale: nome ${ottenuto.nome}, ${ottenuto.byte} byte, impronta uguale ${riletta == sha}")
            }
            impronte.append(finale).append(' ').append(sha).append('\n')
        }
        val nomi = a.elenca(d).map { it.nome }
        r("S3 100 rinomine: $errori errori, ${nomi.count { it.endsWith(".jpg") }} file finali, " +
            "${nomi.count { it.endsWith(".part") }} .part rimasti, ${SystemClock.elapsedRealtime() - inizio} ms")
        File(c.filesDir, "s3.txt").writeText(impronte.toString())

        conflitto(d, "Foto.jpg", "Foto.jpg", "nome gia' presente")
        conflitto(d, "Mare.jpg", "mare.JPG", "nome diverso solo per le maiuscole")
        nomeSpeciale(d, "Festa 🎂 è già.jpg", "emoji e accenti")
        nomeSpeciale(d, "a".repeat(200) + ".jpg", "200 caratteri")
        nomeSpeciale(d, "a:b?c*.jpg", "caratteri vietati")
        aggiunta(d)
    }

    private fun conflitto(d: Uri, esistente: String, richiesto: String, cosa: String) {
        val primo = a.crea(d, "$esistente.part")
        val sha1 = a.scrivi(primo, 4096, 1)
        val uriPrimo = a.rinomina(primo, esistente)
        val secondo = a.crea(d, "seconda.part")
        val sha2 = a.scrivi(secondo, 4096, 2)
        val esito = runCatching { a.rinomina(secondo, richiesto) }
        val vivo = runCatching { a.leggi(uriPrimo, Lettura.NORMALE).impronta == sha1 }.getOrDefault(false)
        val descrizione = esito.fold(
            { "accettata come \"${a.voce(it).nome}\", contenuto giusto ${a.leggi(it, Lettura.NORMALE).impronta == sha2}" },
            { "rifiutata (${it.javaClass.simpleName}: ${it.message})" })
        r("S3 $cosa: rinomina $descrizione. Il file precedente e' intatto: $vivo")
    }

    private fun nomeSpeciale(d: Uri, nome: String, cosa: String) {
        val esito = runCatching {
            val f = a.crea(d, "speciale.part")
            val sha = a.scrivi(f, 4096, 9)
            val n = a.rinomina(f, nome)
            val v = a.voce(n)
            "nome uguale ${v.nome == nome}${if (v.nome == nome) "" else " (ottenuto \"${v.nome}\")"}, contenuto giusto ${a.leggi(n, Lettura.NORMALE).impronta == sha}"
        }.getOrElse { "rifiutata (${it.javaClass.simpleName}: ${it.message})" }
        r("S3 $cosa: $esito")
    }

    /** Il registro index.jsonl richiede di poter aggiungere righe senza riscrivere il file. */
    private fun aggiunta(d: Uri) {
        val esito = runCatching {
            val f = a.crea(d, "index.jsonl")
            for (i in 1..3) a.apri(f, "wa").use { p ->
                java.io.FileOutputStream(p.fileDescriptor).write("riga $i\n".toByteArray())
                android.system.Os.fsync(p.fileDescriptor)
            }
            val testo = c.contentResolver.openInputStream(f)!!.use { String(it.readBytes()) }
            if (testo == "riga 1\nriga 2\nriga 3\n") "funziona" else "NON funziona: \"${testo.replace("\n", "|")}\""
        }.getOrElse { "rifiutata (${it.javaClass.simpleName}: ${it.message})" }
        r("S3 aggiunta di righe al registro: $esito")
    }

    private fun s2() {
        val d = nuovaCartella("S2")
        val f = a.crea(d, "verifica.part")
        val byte = 128L * MB
        val inizio = SystemClock.elapsedRealtime()
        val sha = a.scrivi(f, byte, 22)
        r("S2 scritti 128 MB a ${velocita(byte, SystemClock.elapsedRealtime() - inizio).breve()} MB/s, sincronizzazione compresa")
        m.edit().putString("s2uri", f.toString()).putString("s2sha", sha).commit()

        val normale = provaLettura("normale", f, sha, Lettura.NORMALE)
        val diretta = provaLettura("diretta", f, sha, Lettura.DIRETTA)
        val senza = provaLettura("dopo aver scartato la memoria", f, sha, Lettura.SENZA_MEMORIA)
        for ((nome, e) in listOf("diretta" to diretta, "dopo scarto" to senza)) {
            r("S2 indizio, lettura $nome: ${giudizio(normale, e)}")
        }
    }

    private fun provaLettura(nome: String, f: Uri, sha: String, come: Lettura): EsitoLettura? = runCatching {
        a.leggi(f, come)
    }.onSuccess {
        val residenza = if (it.residenzaPrima >= 0) "${it.residenzaPrima}%" else "non leggibile (${it.residenzaPrima})"
        val supporto = it.dalSupporto?.let { b -> "${b / MB} MB" } ?: "non leggibile"
        r("S2 lettura $nome: ${it.mbs.breve()} MB/s, gia' in memoria $residenza, letti dal supporto $supporto, impronta uguale ${it.impronta == sha}")
    }.onFailure {
        if (it is java.util.concurrent.CancellationException) throw it
        r("S2 lettura $nome: non possibile (${it.message})")
    }.getOrNull()

    /** Solo un indizio: la decisione si prende confrontando i rapporti dei due telefoni. */
    private fun giudizio(normale: EsitoLettura?, e: EsitoLettura?): String {
        if (e == null) return "metodo non disponibile"
        val supporto = e.dalSupporto
        return when {
            supporto != null && supporto >= e.byte * 9 / 10 -> "i dati arrivano dalla chiavetta"
            supporto != null && supporto > 0 -> "i dati arrivano solo in parte dalla chiavetta"
            normale != null && e.mbs * 3 < normale.mbs -> "probabile lettura dalla chiavetta (molto piu' lenta), non dimostrata"
            else -> "NON dimostrato: i dati possono venire dalla memoria del telefono"
        }
    }

    private fun s1() {
        val d = nuovaCartella("S1")
        val f = a.rinomina(a.crea(d, "data.part").also { a.scrivi(it, 4096, 1) }, "data.jpg")
        val prima = a.voce(f).modificato / 1000

        val aggiornate = runCatching {
            c.contentResolver.update(f, ContentValues().apply {
                put(DocumentsContract.Document.COLUMN_LAST_MODIFIED, DATA_VECCHIA * 1000)
            }, null, null)
        }
        r("S1 chiavetta, via selettore: ${aggiornate.fold({ "$it righe" }, { "rifiutato (${it.javaClass.simpleName})" })}, " +
            "data impostata ${uguale(a.voce(f).modificato / 1000)}")

        val esito = a.apri(f, "rw").use { Sonda.data(it.fd, DATA_VECCHIA) }
        r("S1 chiavetta, via descrittore: esito $esito, data impostata ${uguale(a.voce(f).modificato / 1000)} " +
            "(prima ${Instant.ofEpochSecond(prima)}, dopo ${Instant.ofEpochMilli(a.voce(f).modificato)})")

        ripristino("con EXIF", conExif = true)
        ripristino("senza EXIF", conExif = false)
    }

    private fun uguale(secondi: Long) = kotlin.math.abs(secondi - DATA_VECCHIA) <= 2

    /** Inserisce nel telefono un'immagine generata dall'app, guarda le date e la toglie. */
    private fun ripristino(cosa: String, conExif: Boolean) {
        val locale = File(c.cacheDir, "prova.jpg")
        Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888).run {
            eraseColor(Color.BLUE)
            locale.outputStream().use { compress(Bitmap.CompressFormat.JPEG, 90, it) }
        }
        if (conExif) ExifInterface(locale.path).run {
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2020:08:14 10:15:00")
            setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, "+00:00")
            saveAttributes()
        }
        val byte = locale.readBytes()
        val cr = c.contentResolver
        val uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "fotark_prova_${System.currentTimeMillis()}.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/FotarkProva")
            put(MediaStore.MediaColumns.DATE_TAKEN, DATA_VECCHIA * 1000)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }) ?: throw java.io.IOException("MediaStore rifiuta l'inserimento")
        try {
            val esito = cr.openFileDescriptor(uri, "rw")!!.use { p ->
                java.io.FileOutputStream(p.fileDescriptor).write(byte)
                Sonda.data(p.fd, DATA_VECCHIA)
            }
            cr.update(uri, ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
                put(MediaStore.MediaColumns.DATE_TAKEN, DATA_VECCHIA * 1000)
                put(MediaStore.MediaColumns.DATE_MODIFIED, DATA_VECCHIA)
            }, null, null)
            SystemClock.sleep(1500)
            val sha = { b: ByteArray -> MessageDigest.getInstance("SHA-256").digest(b).toList() }
            val uguali = cr.openInputStream(uri)!!.use { sha(it.readBytes()) == sha(byte) }
            cr.query(uri, arrayOf(MediaStore.MediaColumns.DATE_TAKEN, MediaStore.MediaColumns.DATE_MODIFIED), null, null, null)!!.use {
                it.moveToFirst()
                r("S1 telefono, $cosa: data di scatto conservata ${uguale(it.getLong(0) / 1000)}, " +
                    "data di modifica conservata ${uguale(it.getLong(1))} (descrittore: esito $esito), contenuto uguale $uguali")
            }
        } finally {
            cr.delete(uri, null, null)
            locale.delete()
        }
    }

    // ---- Osservazioni sulla specifica (docs/esperimenti.md) ---------------------------------

    /**
     * Prepara tre copie che superano la verifica immediata. Due vengono poi alterate di un byte,
     * a parita' di dimensione: il controllo dopo il ricollegamento deve accorgersene da solo.
     */
    private fun osservazioni() {
        val d = nuovaCartella("Osservazioni")
        val registro = StringBuilder()
        for ((nome, conNomeFinale) in listOf("buona" to false, "rovinata" to false, "vecchia" to true)) {
            val f = a.crea(d, "$nome.jpg.part")
            val sha = a.scrivi(f, MB.toLong(), 700L + nome.length)
            val valida = a.leggi(f, Lettura.NORMALE).impronta == sha
            val uri = if (conNomeFinale) a.rinomina(f, "$nome.jpg") else f
            registro.append("$nome.jpg $sha\n")
            if (nome != "buona") altera(uri)
            r("OSS $nome: verifica immediata superata $valida${if (nome == "buona") "" else ", poi alterata di un byte"}")
        }
        File(c.filesDir, "oss.txt").writeText(registro.toString())
    }

    private fun altera(uri: Uri) = a.apri(uri, "rw").use { p ->
        val b = ByteArray(1)
        android.system.Os.pread(p.fileDescriptor, b, 0, 1, 500_000)
        b[0] = (b[0].toInt() xor 1).toByte()
        android.system.Os.pwrite(p.fileDescriptor, b, 0, 1, 500_000)
        android.system.Os.fsync(p.fileDescriptor)
    }

    private fun impronteAttese(file: String): Map<String, String> =
        File(c.filesDir, file).takeIf { it.exists() }?.readLines().orEmpty()
            .filter { it.count { ch -> ch == ' ' } == 1 }
            .associate { it.substringBefore(' ') to it.substringAfter(' ') }

    private fun controllaOsservazioni(d: Uri) {
        val attese = impronteAttese("oss.txt")
        val temporanei = a.elenca(d).filter { it.nome.endsWith(".part") }
        if (temporanei.isEmpty()) {
            r("OSS2 gia' controllata in un ricollegamento precedente")
        } else {
            // Osservazione 2: il nome definitivo arriva solo dopo la verifica.
            for (v in temporanei) {
                val finale = v.nome.removeSuffix(".part")
                if (a.leggi(v.uri, Lettura.NORMALE).impronta == attese[finale]) a.rinomina(v.uri, finale) else a.elimina(v.uri)
            }
            val nomi = a.elenca(d).map { it.nome }.sorted()
            val ok = nomi == listOf("buona.jpg", "vecchia.jpg")
            r("OSS2 nome definitivo solo dopo la verifica: ${if (ok) "SUPERATA" else "NON SUPERATA"} (sulla chiavetta: $nomi)")
        }
        // Osservazioni 1 e 3: il registro dice "verificata", solo la rilettura scopre il danno.
        val v = a.elenca(d).first { it.nome == "vecchia.jpg" }
        val scoperta = a.leggi(v.uri, Lettura.NORMALE).impronta != attese["vecchia.jpg"]
        r("OSS1/3 copia rovinata dopo la verifica: dimensione invariata ${v.byte == MB.toLong()}, " +
            "scoperta rileggendo la copia: ${if (scoperta) "SUPERATA" else "NON SUPERATA"}")
    }

    /** Osservazione 5: dopo un distacco, ogni file con nome definitivo deve essere integro. */
    private fun controllaDistacco(d: Uri) {
        val attese = impronteAttese("distacco.txt")
        val voci = a.elenca(d)
        val (parziali, finali) = voci.partition { it.nome.endsWith(".part") }
        val rotti = finali.filter { v ->
            runCatching { a.leggi(v.uri, Lettura.NORMALE).impronta }.getOrNull() != attese[v.nome]
        }.map { it.nome }
        val mancanti = attese.keys.toList().dropLast(1).takeLast(TENUTI - 1) - finali.map { it.nome }.toSet()
        r("OSS5 dopo il distacco: ${finali.size} file definitivi, ${parziali.size} .part, " +
            "definitivi rovinati $rotti, spariti $mancanti: ${if (rotti.isEmpty() && mancanti.isEmpty()) "SUPERATA" else "NON SUPERATA"}")
    }

    /**
     * Osservazione 1: riempie la chiavetta e poi rilegge tutto. E' il solo modo di scoprire
     * una capacita' falsa: 10 GB non bastano se la memoria reale e' piu' grande.
     */
    fun capacita(limite: Long) {
        descriviUnita()
        val d = nuovaCartella("Capacita")
        val segno = a.elenca(base()).first { it.nome == SEGNO }.uri
        val totale = minOf(limite, a.spazioLibero(segno) / MB - 64)
        r("OSS1 capacita': scrivo $totale MB e poi li rileggo")
        val fatti = mutableListOf<Pair<Uri, String>>()
        var scritti = 0L
        var subito = 0
        while (scritti < totale) {
            val n = minOf(1024L, totale - scritti)
            val f = a.crea(d, "C_%05d.part".format(fatti.size))
            val sha = a.scrivi(f, n * MB, 900_000L + fatti.size) { battito("Capacita': scritti $scritti di $totale MB") }
            if (runCatching { a.leggi(f, Lettura.SENZA_MEMORIA).impronta }.getOrNull() != sha) subito++
            fatti += f to sha
            scritti += n
        }
        val persi = fatti.indices.filter { i ->
            battito("Capacita': controllo finale ${i + 1} di ${fatti.size}")
            runCatching { a.leggi(fatti[i].first, Lettura.SENZA_MEMORIA).impronta }.getOrNull() != fatti[i].second
        }
        r("OSS1 capacita': $scritti MB in ${fatti.size} file, errori subito dopo la scrittura $subito, " +
            "errori alla rilettura finale ${persi.size}: ${if (persi.isEmpty()) "SUPERATA" else "NON SUPERATA, file $persi"}")
        a.elimina(d)
    }

    // ---- Dopo il ricollegamento ------------------------------------------------------------

    fun dopoRicollegamento() {
        val codice = m.getString("s6", null)
        if (codice == null) {
            r("Prima esegui le prove rapide (pulsante 2).")
            return
        }
        val riavvii = c.avvii - m.getInt("s6avvii", 0)
        val distacchi = m.getInt("distacchi", 0) - m.getInt("s6distacchi", 0)
        r("CONTROLLO: distacchi osservati $distacchi, riavvii del telefono $riavvii")
        if (distacchi == 0 && riavvii == 0) r("  ATTENZIONE: non ho visto la chiavetta scollegarsi, il controllo potrebbe non valere")
        r("S6 autorizzazione ancora salvata: ${permessoSalvato()}")
        val b = a.elenca(a.radice).first { it.nome == CARTELLA }.uri
        val cartelle = a.elenca(b).associateBy({ it.nome }, { it.uri })
        val f = a.elenca(cartelle.getValue("S6")).first { it.nome == "codice.txt" }.uri
        val letto = c.contentResolver.openInputStream(f)!!.use { String(it.readBytes()) }
        val scrittura = runCatching {
            val t = a.crea(cartelle.getValue("S6"), "dopo.part")
            a.scrivi(t, 4096, 5)
            a.elimina(t)
        }.isSuccess
        r("S6 lettura riuscita ${letto == codice}, scrittura riuscita $scrittura")

        val e = a.leggi(Uri.parse(m.getString("s2uri", null)), Lettura.NORMALE)
        r("S2 riletto dopo il ricollegamento: ${e.mbs.breve()} MB/s, letti dal supporto ${e.dalSupporto?.div(MB) ?: "?"} MB, impronta uguale ${e.impronta == m.getString("s2sha", null)}")

        val presenti = a.elenca(cartelle.getValue("S3")).associateBy { it.nome }
        val attesi = File(c.filesDir, "s3.txt").readLines().filter { it.isNotBlank() }
        val giusti = attesi.count {
            val (nome, sha) = it.split(' ')
            presenti[nome]?.let { v -> a.leggi(v.uri, Lettura.NORMALE).impronta == sha } ?: false
        }
        r("S3 dopo il ricollegamento: $giusti file rinominati su ${attesi.size} presenti e uguali")
        cartelle["Osservazioni"]?.let { controllaOsservazioni(it) }
        cartelle["Distacco"]?.let { controllaDistacco(it) }
    }

    // ---- S5 ----------------------------------------------------------------------------------

    private class Tempi { var scrittura = 0L; var verifica = 0L; var rinomina = 0L }

    private inline fun <T> cronometra(somma: (Long) -> Unit, azione: () -> T): T {
        val i = SystemClock.elapsedRealtime()
        return azione().also { somma(SystemClock.elapsedRealtime() - i) }
    }

    private fun metodo(uri: Uri): Lettura =
        if (runCatching { a.leggi(uri, Lettura.DIRETTA) }.isSuccess) Lettura.DIRETTA else Lettura.SENZA_MEMORIA

    fun s5(megabyte: Long) {
        descriviUnita()
        val d = nuovaCartella("S5")
        val libero = a.spazioLibero(a.elenca(base()).first { it.nome == SEGNO }.uri) / MB
        val totale = minOf(megabyte, libero * 9 / 10)
        if (totale < megabyte) r("S5 spazio insufficiente per $megabyte MB: ne uso $totale")
        val video = totale * 4 / 10
        val piano = mutableListOf<Long>()
        repeat(((totale - video) / 4).toInt()) { piano += 4L * MB }
        var resta = video
        while (resta > 0) { val v = minOf(1024L, resta); piano += v * MB; resta -= v }

        val byte = piano.sum()
        val sonda = a.crea(d, "sonda.part").also { a.scrivi(it, 4L * MB, 1) }
        val come = metodo(sonda)
        a.elimina(sonda)
        r("S5 inizio: ${piano.size} file, ${byte / MB} MB, verifica con lettura $come")

        val t = Tempi()
        val fatti = ArrayList<Pair<Uri, String>>(piano.size)
        var errori = 0
        var scritti = 0L
        val inizio = SystemClock.elapsedRealtime()
        val durate = LongArray(piano.size)
        piano.forEachIndexed { i, dimensione ->
            val iFile = SystemClock.elapsedRealtime()
            val f = cronometra({ t.rinomina += it }) { a.crea(d, "F_%05d.jpg.part".format(i)) }
            val sha = cronometra({ t.scrittura += it }) {
                a.scrivi(f, dimensione, 50_000L + i) {
                    scritti += it
                    if (scritti % (32L * MB) == 0L) battito("S5: scritti ${scritti / MB} di ${byte / MB} MB")
                }
            }
            val letto = cronometra({ t.verifica += it }) { a.leggi(f, come).impronta }
            if (letto != sha) errori++
            val finale = cronometra({ t.rinomina += it }) { a.rinomina(f, "F_%05d.jpg".format(i)) }
            fatti += finale to sha
            durate[i] = SystemClock.elapsedRealtime() - iFile
        }
        val millis = SystemClock.elapsedRealtime() - inizio
        val foto = piano.count { it == 4L * MB }
        val campione = minOf(100, foto)
        r("S5 copia e verifica: ${millis / 1000} s per ${byte / MB} MB (${velocita(byte, millis).breve()} MB/s), $errori impronte diverse")
        r("S5 dettaglio: scrittura ${t.scrittura / 1000} s, verifica ${t.verifica / 1000} s, creazione e rinomina ${t.rinomina / 1000} s")
        if (campione > 0) r("S5 una foto da 4 MB: prime $campione in media ${durate.take(campione).average().toLong()} ms, " +
            "ultime $campione in media ${durate.slice(foto - campione until foto).average().toLong()} ms")

        // Una chiavetta con capacita' falsa supera la verifica immediata e perde i primi file dopo.
        var riletti = 0L
        val iFinale = SystemClock.elapsedRealtime()
        val persi = fatti.count { (uri, sha) ->
            val e = a.leggi(uri, come) {
                riletti += it
                if (riletti % (32L * MB) == 0L) battito("S5: controllo finale ${riletti / MB} di ${byte / MB} MB")
            }
            e.impronta != sha
        }
        r("S5 rilettura finale di tutto: ${(SystemClock.elapsedRealtime() - iFinale) / 1000} s, $persi file non piu' uguali")
        a.elimina(d)
    }

    // ---- S4 ----------------------------------------------------------------------------------

    fun s4(minuti: Long, bloccoCpu: Boolean) {
        val nome = if (bloccoCpu) "S4 con blocco CPU" else "S4"
        val energia = c.getSystemService(PowerManager::class.java)
        val blocco = if (bloccoCpu) energia.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "fotark:s4") else null
        blocco?.acquire((minuti + 5) * 60_000)
        try {
            descriviUnita()
            val d = nuovaCartella("S4")
            val sonda = a.crea(d, "sonda.part").also { a.scrivi(it, 4L * MB, 1) }
            val come = metodo(sonda)
            a.elimina(sonda)
            r("$nome inizio: $minuti minuti, batteria ${batteria()}%, in carica ${inCarica()}. Spegni lo schermo.")
            val inizio = SystemClock.elapsedRealtime()
            val inizioSveglio = SystemClock.uptimeMillis()
            var ultimo = inizio
            var pausaMassima = 0L
            var cicli = 0
            var spento = 0
            var errori = 0
            var letti = 0L
            var prossimaRiga = 10L
            while (SystemClock.elapsedRealtime() - inizio < minuti * 60_000) {
                val iCiclo = SystemClock.elapsedRealtime()
                val f = a.crea(d, "ciclo.part")
                val sha = a.scrivi(f, 32L * MB, 400_000L + cicli)
                // Si riempie il ciclo rileggendo: lavoro continuo senza consumare la chiavetta.
                do {
                    val e = a.leggi(f, come)
                    letti += e.byte
                    if (e.impronta != sha) errori++
                } while (SystemClock.elapsedRealtime() - iCiclo < 10_000)
                a.elimina(f)
                cicli++
                if (!energia.isInteractive) spento++
                val ora = SystemClock.elapsedRealtime()
                pausaMassima = maxOf(pausaMassima, ora - ultimo)
                ultimo = ora
                val minuto = (ora - inizio) / 60_000
                battito("$nome: minuto $minuto di $minuti, batteria ${batteria()}%")
                if (minuto >= prossimaRiga) {
                    r("$nome minuto $minuto: $cicli cicli, batteria ${batteria()}%, stato termico ${energia.currentThermalStatus}")
                    prossimaRiga += 10
                }
            }
            val durata = SystemClock.elapsedRealtime() - inizio
            val sonno = durata - (SystemClock.uptimeMillis() - inizioSveglio)
            r("$nome risultato: $cicli cicli in ${durata / 60_000} minuti, schermo spento in $spento cicli, $errori impronte diverse, " +
                "ciclo piu' lungo ${pausaMassima / 1000} s, telefono addormentato ${sonno / 1000} s, scritti ${cicli * 32} MB, riletti ${letti / MB} MB, batteria ${batteria()}%")
            a.elimina(d)
        } finally {
            blocco?.release()
        }
    }

    private fun batteria() = c.getSystemService(BatteryManager::class.java)
        .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

    private fun inCarica() = c.getSystemService(BatteryManager::class.java).isCharging

    private fun battito(t: String) {
        m.edit().putString("battito", "$t (${java.time.LocalTime.now().withNano(0)})").apply()
        Rapporto.stato = t
    }

    // ---- Distacco durante la copia ------------------------------------------------------------

    fun distacco() {
        val d = nuovaCartella("Distacco")
        val impronte = File(c.filesDir, "distacco.txt").apply { writeText("") }
        r("DISTACCO: scrivo in continuazione. Stacca la chiavetta adesso.")
        val fine = SystemClock.elapsedRealtime() + 5 * 60_000
        try {
            var i = 0
            val finali = ArrayDeque<Uri>()
            while (SystemClock.elapsedRealtime() < fine) {
                val nome = "distacco_$i.jpg"
                val f = a.crea(d, "$nome.part")
                val sha = a.scrivi(f, 16L * MB, i.toLong()) { battito("Distacco: scrittura in corso, stacca la chiavetta") }
                // Annotata prima della rinomina: se l'app muore in mezzo, il file finale resta controllabile.
                impronte.appendText("$nome $sha\n")
                finali += a.rinomina(f, nome)
                if (finali.size > TENUTI) a.elimina(finali.removeFirst())
                i++
            }
            r("DISTACCO: la chiavetta non e' stata staccata entro 5 minuti")
        } catch (e: java.util.concurrent.CancellationException) {
            throw e
        } catch (e: Exception) {
            r("DISTACCO: l'app e' rimasta viva e ha ricevuto ${e.javaClass.simpleName}: ${e.message}")
            SystemClock.sleep(15_000)
            r("DISTACCO: l'app e' ancora viva dopo 15 secondi")
        }
    }

    fun pulisci() {
        val b = a.elenca(a.radice).firstOrNull { it.nome == CARTELLA }
        when {
            b == null -> r("Nessun file di prova sulla chiavetta")
            a.elenca(b.uri).none { it.nome == SEGNO } -> r("La cartella $CARTELLA non e' di questa app: non la tocco")
            else -> r("File di prova cancellati: ${a.elimina(b.uri)}")
        }
    }
}
