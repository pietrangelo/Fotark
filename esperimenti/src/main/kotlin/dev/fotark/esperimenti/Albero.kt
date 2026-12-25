package dev.fotark.esperimenti

import android.content.ContentResolver
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.system.Os
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Random

const val MB = 1024 * 1024
const val BINARIO = "application/octet-stream"

data class Voce(val uri: Uri, val nome: String, val byte: Long, val modificato: Long)

enum class Lettura { NORMALE, SENZA_MEMORIA, DIRETTA }

data class EsitoLettura(
    val impronta: String,
    val byte: Long,
    val millis: Long,
    val residenzaPrima: Int,
    val dalSupporto: Long?,
) {
    val mbs get() = velocita(byte, millis)
}

fun velocita(byte: Long, millis: Long) = byte / MB.toDouble() / (millis.coerceAtLeast(1) / 1000.0)
fun Double.breve() = String.format(java.util.Locale.ROOT, "%.1f", this)
private fun ByteArray.esadecimale() = joinToString("") { "%02x".format(it) }

/** Accesso alla chiavetta solo attraverso il selettore di sistema, come fara' l'app vera. */
class Albero(private val cr: ContentResolver, val albero: Uri) {

    val radice: Uri = DocumentsContract.buildDocumentUriUsingTree(
        albero, DocumentsContract.getTreeDocumentId(albero))

    fun elenca(cartella: Uri): List<Voce> {
        val figli = DocumentsContract.buildChildDocumentsUriUsingTree(
            albero, DocumentsContract.getDocumentId(cartella))
        val voci = mutableListOf<Voce>()
        val c = cr.query(figli, COLONNE, null, null, null) ?: throw IOException("elenco non disponibile")
        c.use {
            while (it.moveToNext()) {
                val uri = DocumentsContract.buildDocumentUriUsingTree(albero, it.getString(0))
                voci += Voce(uri, it.getString(1), it.getLong(2), it.getLong(3))
            }
        }
        return voci
    }

    fun voce(uri: Uri): Voce {
        val c = cr.query(uri, COLONNE, null, null, null) ?: throw IOException("documento non disponibile")
        return c.use {
            if (!it.moveToFirst()) throw IOException("documento non trovato")
            Voce(uri, it.getString(1), it.getLong(2), it.getLong(3))
        }
    }

    fun cartella(padre: Uri, nome: String): Uri =
        elenca(padre).firstOrNull { it.nome == nome }?.uri ?: crea(padre, nome, Document.MIME_TYPE_DIR)

    fun crea(padre: Uri, nome: String, tipo: String = BINARIO): Uri =
        DocumentsContract.createDocument(cr, padre, tipo, nome) ?: throw IOException("creazione rifiutata: $nome")

    fun rinomina(uri: Uri, nome: String): Uri =
        DocumentsContract.renameDocument(cr, uri, nome) ?: throw IOException("rinomina rifiutata: $nome")

    fun elimina(uri: Uri): Boolean = DocumentsContract.deleteDocument(cr, uri)

    fun apri(uri: Uri, modo: String): ParcelFileDescriptor =
        cr.openFileDescriptor(uri, modo) ?: throw IOException("apertura rifiutata")

    /** Scrive dati di prova, sincronizza e chiude. Restituisce l'impronta di cio' che ha generato. */
    fun scrivi(uri: Uri, byte: Long, seme: Long, avanza: (Long) -> Unit = {}): String {
        val sha = MessageDigest.getInstance("SHA-256")
        val dati = DatiDiProva(seme)
        apri(uri, "rw").use { pfd ->
            FileOutputStream(pfd.fileDescriptor).let { out ->
                var fatti = 0L
                while (fatti < byte) {
                    Lavoro.controlla()
                    val n = minOf(MB.toLong(), byte - fatti).toInt()
                    val blocco = dati.blocco(fatti)
                    sha.update(blocco, 0, n)
                    out.write(blocco, 0, n)
                    fatti += n
                    avanza(n.toLong())
                }
            }
            Os.fsync(pfd.fileDescriptor)
        }
        return sha.digest().esadecimale()
    }

    fun leggi(uri: Uri, come: Lettura, avanza: (Long) -> Unit = {}): EsitoLettura = apri(uri, "r").use { pfd ->
        val fd = pfd.fd
        val sha = MessageDigest.getInstance("SHA-256")
        val dimensione = Os.fstat(pfd.fileDescriptor).st_size
        when (come) {
            Lettura.NORMALE -> Unit
            Lettura.SENZA_MEMORIA -> esige(Sonda.scarta(fd), "scarto della memoria")
            Lettura.DIRETTA -> esige(Sonda.diretto(fd), "lettura diretta")
        }
        val residenza = if (dimensione in 1..(256L * MB)) Sonda.residenza(fd, dimensione) else Int.MIN_VALUE
        val primaIo = Sonda.byteDalSupporto()
        val inizio = System.nanoTime()
        val buffer = ByteArray(MB)
        var fatti = 0L
        while (true) {
            Lavoro.controlla()
            val n = esige(Sonda.leggi(fd, fatti, buffer), "lettura")
            if (n == 0) break
            sha.update(buffer, 0, n)
            fatti += n
            avanza(n.toLong())
            // Con O_DIRECT una lettura non allineata dopo la fine darebbe errore.
            if (fatti >= dimensione) break
        }
        val millis = (System.nanoTime() - inizio) / 1_000_000
        val dopoIo = Sonda.byteDalSupporto()
        EsitoLettura(sha.digest().esadecimale(), fatti, millis, residenza,
            if (primaIo != null && dopoIo != null) dopoIo - primaIo else null)
    }

    fun spazioLibero(uri: Uri): Long = apri(uri, "r").use {
        Os.fstatvfs(it.fileDescriptor).run { f_bavail * f_frsize }
    }

    companion object {
        private val COLONNE = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED)

        fun esige(esito: Int, cosa: String): Int {
            if (esito < 0) throw IOException("$cosa non riuscita (errno ${-esito})")
            return esito
        }
    }
}

/**
 * Dati pseudocasuali economici. Ogni settore da 512 byte contiene seme e posizione,
 * cosi' una chiavetta con capacita' falsa, che riscrive su se stessa, viene scoperta.
 */
class DatiDiProva(private val seme: Long) {
    private val base = ByteArray(MB).also { Random(seme).nextBytes(it) }
    private val vista: ByteBuffer = ByteBuffer.wrap(base).order(ByteOrder.LITTLE_ENDIAN)

    fun blocco(posizione: Long): ByteArray {
        var i = 0
        while (i < MB) {
            vista.putLong(i, seme)
            vista.putLong(i + 8, posizione + i)
            i += 512
        }
        return base
    }
}
