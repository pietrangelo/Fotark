package dev.fotark.esperimenti

import java.io.File

/** Chiamate di sistema che Android non espone. Un valore negativo e' -errno. */
object Sonda {
    init { System.loadLibrary("sonda") }

    external fun tipo(fd: Int): Long
    external fun residenza(fd: Int, lunghezza: Long): Int
    external fun scarta(fd: Int): Int
    external fun diretto(fd: Int): Int
    external fun data(fd: Int, secondi: Long): Int
    external fun leggi(fd: Int, posizione: Long, dest: ByteArray): Int

    fun nomeTipo(t: Long) = when (t) {
        0x4d44L -> "FAT32 (accesso diretto)"
        0x2011BAB0L -> "exFAT (accesso diretto)"
        0x65735546L -> "FUSE (accesso mediato: il tipo vero non si vede)"
        else -> if (t < 0) "non leggibile (errno ${-t})" else "0x" + t.toString(16)
    }

    /** Byte che questo processo ha davvero chiesto a un supporto, non alla memoria. */
    fun byteDalSupporto(): Long? = runCatching {
        File("/proc/self/io").readLines().first { it.startsWith("read_bytes:") }
            .substringAfter(':').trim().toLong()
    }.getOrNull()
}
