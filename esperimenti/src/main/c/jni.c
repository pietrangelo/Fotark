#include <errno.h>
#include <jni.h>
#include <stdlib.h>

#include "sonda.h"

#define F(nome) Java_dev_fotark_esperimenti_Sonda_##nome

JNIEXPORT jlong JNICALL F(tipo)(JNIEnv *e, jobject o, jint fd) {
    (void)e; (void)o;
    return sonda_tipo(fd);
}

JNIEXPORT jint JNICALL F(residenza)(JNIEnv *e, jobject o, jint fd, jlong lunghezza) {
    (void)e; (void)o;
    return sonda_residenza(fd, (size_t)lunghezza);
}

JNIEXPORT jint JNICALL F(scarta)(JNIEnv *e, jobject o, jint fd) {
    (void)e; (void)o;
    return sonda_scarta(fd);
}

JNIEXPORT jint JNICALL F(diretto)(JNIEnv *e, jobject o, jint fd) {
    (void)e; (void)o;
    return sonda_diretto(fd);
}

JNIEXPORT jint JNICALL F(data)(JNIEnv *e, jobject o, jint fd, jlong secondi) {
    (void)e; (void)o;
    return sonda_data(fd, secondi);
}

JNIEXPORT jint JNICALL F(leggi)(JNIEnv *e, jobject o, jint fd, jlong posizione, jbyteArray dest) {
    (void)o;
    // Le prove girano su un solo thread: il buffer resta allocato e si riusa.
    static void *buffer = NULL;
    static jsize capienza = 0;
    jsize n = (*e)->GetArrayLength(e, dest);
    if (n > capienza) {
        free(buffer);
        buffer = NULL;
        capienza = 0;
        if (posix_memalign(&buffer, 65536, (size_t)n) != 0) return -ENOMEM;
        capienza = n;
    }
    ssize_t letti = sonda_leggi(fd, posizione, buffer, (size_t)n);
    if (letti > 0) (*e)->SetByteArrayRegion(e, dest, 0, (jsize)letti, buffer);
    return (jint)letti;
}
