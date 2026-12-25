#pragma once
#include <stddef.h>
#include <stdint.h>
#include <sys/types.h>

// Tutte le funzioni restituiscono -errno in caso di errore.

// Tipo di filesystem visto dal descrittore (statfs.f_type).
int64_t sonda_tipo(int fd);
// Percentuale (0-100) di pagine del file presenti nella memoria del telefono.
int sonda_residenza(int fd, size_t lunghezza);
// Sincronizza e chiede al kernel di dimenticare le pagine del file.
int sonda_scarta(int fd);
// Attiva O_DIRECT su un descrittore gia' aperto.
int sonda_diretto(int fd);
// Imposta la data di modifica (secondi Unix).
int sonda_data(int fd, int64_t secondi);
// Legge in un buffer allineato, adatto a O_DIRECT.
ssize_t sonda_leggi(int fd, int64_t posizione, void *allineato, size_t lunghezza);
