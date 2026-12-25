#!/usr/bin/env python3
"""Prova automatica dell'app di M0 in un emulatore con un disco FAT virtuale.

Controlla che l'app funzioni prima di consegnarla. Non sostituisce le prove
con una chiavetta vera: i risultati di S2, S4, S5 e S6 qui non hanno valore.
"""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

APP = "dev.fotark.esperimenti"


def adb(*args, controlla=True):
    r = subprocess.run(["adb", *args], capture_output=True, text=True, timeout=120)
    if controlla and r.returncode != 0:
        raise RuntimeError(f"adb {' '.join(args)}: {r.stdout}{r.stderr}")
    return r.stdout.strip()


def shell(comando, controlla=True):
    return adb("shell", comando, controlla=controlla)


def nodi():
    shell("uiautomator dump /data/local/tmp/ui.xml", controlla=False)
    testo = shell("cat /data/local/tmp/ui.xml", controlla=False)
    try:
        return list(ET.fromstring(testo[testo.index("<?xml"):]).iter("node"))
    except (ValueError, ET.ParseError):
        return []


def tocca(*etichette, attesa=40, obbligatorio=True, scorri=False):
    fine = time.time() + attesa
    visti = []
    while time.time() < fine:
        visti = nodi()
        for n in visti:
            if n.get("text", "").lower() in [e.lower() for e in etichette] and n.get("enabled") == "true":
                x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
                shell(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
                time.sleep(1.5)
                return True
        if scorri:
            shell("input swipe 300 500 300 1100 200")
        time.sleep(1)
    if obbligatorio:
        raise RuntimeError(f"Non trovo {etichette}. Sullo schermo: {[n.get('text') for n in visti if n.get('text')]}")
    return False


def rapporto():
    return shell(f"run-as {APP} cat files/rapporto.txt", controlla=False)


def aspetta(testo, secondi):
    fine = time.time() + secondi
    while time.time() < fine:
        if testo in rapporto():
            return
        time.sleep(3)
    raise RuntimeError(f"Nel rapporto non compare: {testo}")


def annota(livello, titolo, testo):
    testo = testo.replace("%", "%25").replace("\r", "").replace("\n", "%0A")
    print(f"::{livello} title={titolo}::{testo}", flush=True)


def prova(apk):
    adb("root", controlla=False)
    adb("wait-for-device")
    shell("sm set-virtual-disk true")
    disco = ""
    for _ in range(30):
        disco = shell("sm list-disks")
        if disco:
            break
        time.sleep(1)
    shell(f"sm partition {disco.split()[0]} public")
    volume = ""
    for _ in range(30):
        volume = next((v for v in shell("sm list-volumes public").splitlines() if " mounted " in v), "")
        if volume:
            break
        time.sleep(1)
    if not volume:
        raise RuntimeError("Il disco virtuale non si monta: " + shell("sm list-volumes all"))
    ident, _, uuid = volume.split()
    # Android tratta il disco virtuale come una scheda SD e ne vieta la radice.
    shell(f"mkdir -p /mnt/media_rw/{uuid}/PROVA")

    adb("install", "-r", apk)
    shell(f"am start -W -n {APP}/.Principale --el megabyte 64 --el minuti 1 --el riempi 128")
    tocca("Allow", "Consenti", obbligatorio=False, attesa=15)
    tocca("1. Scegli la chiavetta")
    tocca("PROVA")
    tocca("Use this folder")
    tocca("Allow")
    aspetta("Chiavetta scelta", 20)

    tocca("2. Prove rapide (S6, S3, S2, S1, osservazioni)")
    aspetta("Prove rapide: FINE", 300)
    shell(f"sm unmount {ident}")
    time.sleep(3)
    shell(f"sm mount {ident}")
    time.sleep(5)
    tocca("3. Controllo dopo aver ricollegato")
    aspetta("Controllo: FINE", 120)
    tocca("4. Velocità, 10 GB (S5)")
    aspetta("S5: FINE", 300)
    tocca("5. Schermo spento, 60 minuti (S4)")
    aspetta("S4: FINE", 300)
    tocca("8. Capacità vera: riempie la chiavetta (facoltativa)")
    tocca("Sì")
    aspetta("Capacità: FINE", 300)
    tocca("7. Stacca durante la copia (facoltativa)")
    aspetta("DISTACCO: scrivo", 30)
    time.sleep(5)
    shell(f"sm unmount {ident}", controlla=False)
    time.sleep(20)
    # Se Android ha chiuso l'app, il rapporto lo dice alla riapertura.
    shell(f"am start -W -n {APP}/.Principale")
    time.sleep(4)
    shell(f"sm mount {ident}")
    time.sleep(5)
    tocca("3. Controllo dopo aver ricollegato")
    aspetta("OSS5 dopo il distacco", 120)

    testo = rapporto()
    if "NON SUPERATA" in testo or testo.count("SUPERATA") < 5:
        raise RuntimeError("Una prova sulle osservazioni non è superata o manca")
    if "ERRORE" in testo or "S3 100 rinomine: 0 errori" not in testo:
        raise RuntimeError("Il rapporto contiene errori")
    if "DISTACCO: l'app" not in testo and "Distacco INTERROTTA" not in testo:
        raise RuntimeError("Il distacco non lascia traccia nel rapporto")


if __name__ == "__main__":
    try:
        prova(sys.argv[1])
        annota("notice", "Rapporto emulatore", rapporto())
    except Exception as e:  # noqa: BLE001
        annota("error", "Prova in emulatore", f"{e}\n\n{rapporto()}\n\n{shell('logcat -d -b crash -t 60', controlla=False)}")
        sys.exit(1)
