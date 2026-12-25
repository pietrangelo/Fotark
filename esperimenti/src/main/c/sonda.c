#define _GNU_SOURCE
#define _FILE_OFFSET_BITS 64
#include "sonda.h"

#include <errno.h>
#include <fcntl.h>
#include <stdlib.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <sys/vfs.h>
#include <time.h>
#include <unistd.h>

int64_t sonda_tipo(int fd) {
    struct statfs s;
    if (fstatfs(fd, &s) != 0) return -errno;
    return (int64_t)(uint32_t)s.f_type;
}

int sonda_residenza(int fd, size_t lunghezza) {
    size_t pagina = (size_t)sysconf(_SC_PAGESIZE);
    size_t pagine = (lunghezza + pagina - 1) / pagina;
    if (pagine == 0) return -EINVAL;
    void *m = mmap(NULL, lunghezza, PROT_READ, MAP_SHARED, fd, 0);
    if (m == MAP_FAILED) return -errno;
    unsigned char *v = malloc(pagine);
    int esito;
    if (v == NULL) {
        esito = -ENOMEM;
    } else if (mincore(m, lunghezza, v) != 0) {
        esito = -errno;
    } else {
        size_t presenti = 0;
        for (size_t i = 0; i < pagine; i++) presenti += v[i] & 1;
        // Arrotonda per eccesso: 0 significa davvero nessuna pagina.
        esito = (int)((presenti * 100 + pagine - 1) / pagine);
    }
    free(v);
    munmap(m, lunghezza);
    return esito;
}

int sonda_scarta(int fd) {
    if (fsync(fd) != 0) return -errno;
    return -posix_fadvise(fd, 0, 0, POSIX_FADV_DONTNEED);
}

int sonda_diretto(int fd) {
    int f = fcntl(fd, F_GETFL);
    if (f < 0) return -errno;
    if (fcntl(fd, F_SETFL, f | O_DIRECT) != 0) return -errno;
    f = fcntl(fd, F_GETFL);
    return (f & O_DIRECT) ? 0 : -EOPNOTSUPP;
}

int sonda_data(int fd, int64_t secondi) {
    struct timespec t[2] = {{0, UTIME_OMIT}, {(time_t)secondi, 0}};
    return futimens(fd, t) == 0 ? 0 : -errno;
}

ssize_t sonda_leggi(int fd, int64_t posizione, void *allineato, size_t lunghezza) {
    ssize_t n;
    do {
        n = pread(fd, allineato, lunghezza, (off_t)posizione);
    } while (n < 0 && errno == EINTR);
    return n < 0 ? -errno : n;
}
