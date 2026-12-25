# Fotark: specifica del prototipo

> Nome scelto: **Fotark** (foto + ark). Restano da verificare Play Store, F-Droid, marchi e dominio, prima di chiudere M2.
> Stato: bozza 3, 25 dicembre 2026. Destinatario: Claude Code.

## 0. Istruzioni per Claude Code

1. Leggi tutto il documento prima di scrivere codice.
2. Parti dalla **milestone M0** (sezione 10). Sono esperimenti su telefono reale: i risultati possono cambiare il progetto. Non iniziare M1 finché M0 non è chiusa e approvata.
3. Lavora in TDD: test che fallisce, codice minimo, refactoring. Nessuna funzione del dominio senza test.
4. Al termine di ogni milestone esegui la revisione avversaria (sezione 9) e correggi ciò che trova.
5. Se un'esigenza di comodità è in conflitto con un invariante della sezione 4, vince l'invariante.
6. I punti marcati **[DA VERIFICARE]** non sono fatti: controllali nella documentazione ufficiale o con una prova.
7. Se un requisito è ambiguo, chiedi. Non inventare comportamenti che riguardano la rimozione di file.

## 1. Obiettivo

Una persona poco pratica collega una chiavetta USB al telefono Android, preme un pulsante e ottiene una copia verificata di foto e video. Poi può togliere dal telefono solo ciò che è stato verificato.

**Promessa all'utente:** "Libera spazio senza perdere le foto."

**Vincoli del progetto**

- Nessun server, account, pubblicità o tracciamento.
- Nessun permesso Internet.
- Tutto gratuito e senza limiti di quantità.
- Codice aperto.
- Copie leggibili su qualsiasi computer, anche senza l'app.

**Il prototipo riesce se** almeno 4 persone poco pratiche su 5 completano da sole la prima copia, e in nessun test si perde o si altera un file.

## 2. Ambito

**Incluso**

- Copia di foto e video visibili in MediaStore verso una cartella su unità USB.
- Copie successive incrementali (solo i file nuovi o modificati).
- Verifica del contenuto di ogni file.
- Spostamento nel cestino di sistema dei soli file verificati.
- Ripristino dalla chiavetta al telefono.
- Interfaccia in italiano e inglese.

**Escluso dal prototipo**

- Eliminazione definitiva e immediata: si usa solo il cestino.
- Cifratura, documenti, contatti, chat, audio.
- Computer, NAS, Wi-Fi, cloud.
- Copie automatiche in background.
- Formattazione della chiavetta.
- iPhone.

## 3. Linguaggio del dominio

| Termine | Significato |
|---|---|
| **Elemento** | Una foto o un video presente sul telefono |
| **Unità** | La chiavetta o il disco USB, identificato da un UUID scritto dall'app |
| **Archivio** | La cartella `Fotark` sull'unità |
| **Copia** | Il file corrispondente a un elemento nell'archivio |
| **Impronta** | SHA-256 del contenuto originale completo |
| **Registro** | L'elenco delle copie, salvato sull'unità |
| **Sessione** | Un'esecuzione di copia, riprendibile |
| **Liberazione** | Lo spostamento nel cestino di elementi verificati |

**Stati di un elemento rispetto a un'unità**

```
Nuovo -> InCopia -> Copiato -> Verificato -> NelCestino
            |          |
            v          v
          Fallito   NonValido   (entrambi tornano a Nuovo)
```

- `Copiato`: scrittura completata e sincronizzata.
- `Verificato`: impronta riletta dall'unità e uguale all'originale, con il metodo deciso in M0-S2.
- Solo `Verificato` consente la liberazione.

## 4. Invarianti di sicurezza

Ognuno deve avere almeno un test automatico che fallisce se viene violato.

- **I1.** L'app non rimuove mai un elemento che non sia `Verificato` sull'unità collegata in quel momento.
- **I2.** Subito prima della liberazione l'app ricalcola l'impronta dell'originale. Se è cambiata, l'elemento torna `Nuovo` e resta sul telefono.
- **I3.** Un file incompleto non può mai sembrare completo: si scrive con estensione `.part` e si rinomina solo a scrittura conclusa.
- **I4.** L'app non sovrascrive né elimina mai file sull'unità, salvo i propri `.part`.
- **I5.** Se manca l'accesso ai dati originali (posizione oscurata da Android), l'elemento può essere copiato ma non liberato.
- **I6.** Se l'accesso alle foto è parziale, l'interfaccia non dice mai "tutte le foto".
- **I7.** Un registro mancante o danneggiato non causa perdite: l'app lo ricostruisce rileggendo l'archivio.
- **I8.** L'APK finale non contiene il permesso `INTERNET`, nemmeno ereditato da librerie.
- **I9.** Ogni rimozione passa dalla finestra di conferma di sistema. Non richiedere `MANAGE_MEDIA`.

## 5. Flusso dell'utente

### Schermata 1: Inizio
- Senza unità: "Collega una chiavetta USB al telefono", con un'illustrazione.
- Con unità: nome, spazio libero, numero e peso degli elementi da copiare.
- Un solo pulsante principale: **Salva le foto**.

### Schermata 2: Permessi
Una spiegazione breve prima di ogni richiesta di sistema:

1. Accesso a foto e video.
2. Posizione delle foto: "Serve per copiare le foto complete, compreso il luogo. Non esce dal telefono."
3. Scelta della chiavetta nel selettore di sistema.
4. Notifiche, per mostrare l'avanzamento.

Un rifiuto non blocca l'app: spiega cosa non sarà possibile e offre di riprovare.

### Schermata 3: Copia in corso
- Avanzamento, elementi rimasti e tempo stimato (solo quando è affidabile).
- "Non scollegare la chiavetta."
- Pulsante **Metti in pausa**.
- La copia continua a schermo spento.

### Schermata 4: Risultato
- "Salvate e controllate: 1.248 foto e 63 video."
- Eventuali errori in parole semplici, con l'elenco e **Riprova**.
- Avviso sempre visibile: "Una chiavetta può rompersi o perdersi. Per i ricordi importanti fai una seconda copia su un'altra chiavetta."
- Pulsanti **Fine** e **Libera spazio**.

### Schermata 5: Libera spazio
- Mostra quanti elementi sono verificati e quanto occupano.
- Predefinito: propone solo elementi più vecchi di 30 giorni; l'utente può cambiare.
- Testo obbligatorio: "Le foto vanno nel cestino del telefono. Lo spazio si libera quando il cestino viene svuotato. Se hai solo questa chiavetta, avrai una sola copia."
- Conferma di sistema.

### Schermata 6: Ripristina
- Sceglie tutto oppure per mese.
- Salta ciò che è già sul telefono, confrontando le impronte.
- Non modifica mai l'unità.

**Regole di interfaccia:** testi grandi, contrasto elevato, compatibilità con TalkBack, nessun termine tecnico (mai "OTG", "SAF", "hash"), nessuna azione principale nascosta nei menu.

## 6. Formato sull'unità

```
Fotark/
  README.txt
  2026/
    2026-08/
      IMG_20260814_101500.jpg
      IMG_20260814_101500__a1b2c3d4.jpg
  Undated/
  .fotark/
    drive.json
    index.jsonl
```

- **Cartella:** anno e mese di acquisizione. Ordine di ricerca: `DATE_TAKEN`, EXIF, data di modifica, `Undated`.
- **Nomi:** quello originale, con i caratteri non ammessi da FAT32/exFAT sostituiti da `_`. Confronto dei nomi senza distinzione tra maiuscole e minuscole.
- **Stesso nome, contenuto diverso:** aggiungere i primi 8 caratteri dell'impronta.
- **Stessa impronta già presente:** non copiare di nuovo; registrare il riferimento.
- **README.txt:** spiega in italiano e inglese che i file si aprono normalmente, senza l'app.

**`index.jsonl`** (il registro): una riga per copia, solo aggiunte. Una riga finale troncata va ignorata.

```json
{"v":1,"sha256":"...","bytes":3482112,"path":"2026/2026-08/IMG_20260814_101500.jpg","originalName":"IMG_20260814_101500.jpg","album":"Camera","takenAt":"2026-08-14T10:15:00+02:00","modifiedAt":"2026-08-14T10:15:02+02:00","copiedAt":"2026-12-25T11:20:00+01:00"}
```

Nomi e chiavi sull'unità sono in inglese e non cambiano con la lingua del telefono: così lo stesso archivio funziona ovunque.

Le date originali si salvano sempre nel registro, perché sull'unità Android può mostrare la data della copia.

## 7. Architettura

**Identificativo dell'app:** provvisorio fino a M4, per esempio `dev.fotark.prototype`. Quello definitivo va scelto dopo aver registrato il dominio e prima di caricare qualsiasi versione su Play, perché dopo la pubblicazione non si può più cambiare.

**Stack:** Kotlin, Jetpack Compose, coroutine. `minSdk 30` (Android 11), `targetSdk 36` o superiore. Nessuna dipendenza da Google Play Services.

| Modulo | Contenuto | Dipendenze Android |
|---|---|---|
| `:dominio` | Stati, invarianti, piano di copia, regole di nomi e duplicati | Nessuna (Kotlin/JVM puro) |
| `:applicazione` | Casi d'uso: `PianificaCopia`, `EseguiCopia`, `VerificaCopie`, `LiberaSpazio`, `Ripristina` | Nessuna |
| `:infrastruttura` | MediaStore, Storage Access Framework, servizio in primo piano, database locale | Sì |
| `:app` | Interfaccia, navigazione, composizione | Sì |

**Porte del dominio**

```kotlin
interface LibreriaFoto {
    fun elenca(): Flow<Elemento>
    suspend fun apriOriginale(id: ElementoId): LetturaOriginale // Completa oppure Oscurata
}

interface Unita {
    suspend fun identita(): UnitaId
    suspend fun spazioLibero(): Long?
    suspend fun creaTemporaneo(cartella: Percorso, nome: String): ScritturaTemporanea
    suspend fun leggi(percorso: Percorso): Source
    suspend fun elenca(cartella: Percorso): List<VoceUnita>
}

interface ScritturaTemporanea {
    val sink: Sink
    suspend fun sincronizza()
    suspend fun conferma(nomeFinale: String): Percorso
    suspend fun annulla()
}

interface Cestino {
    suspend fun chiediSpostamento(ids: List<ElementoId>): EsitoConferma
}
```

**Copia di un elemento**

1. Aprire l'originale non oscurato.
2. Creare il file `.part` con tipo `application/octet-stream`, per evitare estensioni aggiunte dal sistema.
3. Copiare a blocchi calcolando l'impronta dell'originale.
4. Sincronizzare sul supporto e chiudere.
5. Rileggere il file e confrontare impronta e dimensione.
6. Rinominare, poi aggiungere la riga al registro.

**Note tecniche**

- Leggere le foto con `MediaStore.setRequireOriginal()` e il permesso `ACCESS_MEDIA_LOCATION`, altrimenti Android può oscurare la posizione.
- Usare `DocumentsContract` con elenchi memorizzati per cartella. Evitare `DocumentFile.findFile()` in ciclo: è lento con migliaia di file.
- Usare un servizio in primo piano `dataSync`. Con target Android 15 o superiore ha un limite complessivo di 6 ore su 24: gestire `onTimeout()` e riprendere la sessione.
- Il servizio parte solo da un'azione dell'utente.
- Inviare le richieste al cestino in gruppi. Dimensione massima **[DA VERIFICARE]**.

**Permessi previsti:** `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `READ_MEDIA_VISUAL_USER_SELECTED`, `READ_EXTERNAL_STORAGE` (solo fino ad Android 12L), `ACCESS_MEDIA_LOCATION`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`. Ogni altro permesso richiede approvazione.

## 8. Errori e test

### Casi da gestire

| Situazione | Comportamento |
|---|---|
| Chiavetta staccata durante la copia | Sessione in pausa; alla riconnessione riprende dall'elemento interrotto |
| Chiavetta diversa da quella attesa | La riconosce dall'UUID e chiede se iniziare un nuovo archivio |
| Spazio insufficiente | Avvisa prima di iniziare; propone di copiare ciò che entra, dai più vecchi |
| Video oltre 4 GB su FAT32 | Segnala quali video non entrano; copia il resto |
| Unità in sola lettura o non riconosciuta | Spiega che va usata un'altra chiavetta; non propone di formattare |
| Impronta diversa dopo la copia | Un nuovo tentativo, poi `NonValido` e avviso che la chiavetta può essere difettosa |
| Foto modificata durante la copia | Scarta il temporaneo e la rimette in coda |
| Foto presente solo nel cloud | Non è sul telefono: non conteggiarla e non dichiararla salvata |
| Batteria sotto il 20% | Avvisa: con la chiavetta collegata il telefono spesso non può caricarsi |
| App chiusa dal sistema | Alla riapertura ricostruisce lo stato da database, registro e unità |

### Strategia di test

1. **Dominio:** test unitari e basati su proprietà. Per qualunque sequenza di eventi valgono I1-I4.
2. **Unità simulata con guasti:** si stacca dopo N byte, scrive meno del richiesto, altera un byte, finisce lo spazio, rifiuta file oltre 4 GB, ignora maiuscole e minuscole.
3. **Integrazione su Android:** un `DocumentsProvider` di prova con gli stessi guasti.
4. **Controllo dell'APK:** la build fallisce se il manifest finale contiene `INTERNET` o permessi non previsti.
5. **Telefoni reali:** Pixel e Motorola (disponibili) per M0-M2; un Samsung e uno Xiaomi in prestito prima di chiudere M3. Provare FAT32 ed exFAT e almeno una chiavetta economica. Annotare la versione di Android di ogni telefono; le versioni non disponibili si coprono con l'emulatore, che però non sostituisce le prove con una chiavetta vera.
6. **Volume:** 20.000 elementi e un singolo video da 10 GB, senza esaurire la memoria.
7. **Google Foto attivo:** verificare cosa accade alla copia cloud quando un elemento va nel cestino, e descriverlo all'utente.

I test usano solo foto di prova, mai la libreria personale di qualcuno.

## 9. Revisione avversaria

A fine milestone, un secondo agente riceve codice e specifica con questo compito: **"Fai perdere una foto all'utente."** Deve tentare almeno di:

- far liberare un elemento non verificato;
- far risultare valida una copia troncata o alterata;
- scambiare due unità tra verifica e liberazione;
- modificare l'originale tra verifica e liberazione;
- sfruttare nomi uguali, molto lunghi, con emoji o diversi solo per le maiuscole;
- usare un registro manipolato con percorsi come `../`;
- interrompere l'app in ogni punto della copia;
- trovare un testo che promette più di quanto sia vero.

Ogni difetto trovato diventa prima un test che fallisce, poi una correzione.

## 10. Milestone

### M0: esperimenti su telefono reale

Codice usa e getta. Risultato: un documento `docs/esperimenti.md` con prove e decisioni.

- **S1. Date dei file.** Con il selettore di sistema si può impostare la data di modifica sull'unità? E al ripristino sul telefono? Se no, bastano cartelle, EXIF e registro.
- **S2. Verifica reale.** Rileggere un file appena scritto può restituire dati dalla memoria del telefono e non dalla chiavetta. Stabilire se si può evitare. **Se non si può, un elemento diventa `Verificato` solo dopo aver scollegato e ricollegato l'unità.**
- **S3. Rinomina.** `renameDocument` funziona in modo affidabile su FAT32 ed exFAT con i telefoni di prova?
- **S4. Schermo spento.** La copia prosegue per 60 minuti su Pixel e Motorola? Ripetere su Samsung e Xiaomi in prestito prima di chiudere M3: fino ad allora il risultato è **provvisorio**.
- **S5. Velocità.** Tempo per 10 GB, compresa la verifica.
- **S6. Permesso persistente.** L'autorizzazione all'unità resta valida dopo averla ricollegata?

**Ordine consigliato:** S6, S3, S2, S1, S5, S4. Ogni prova va fatta su entrambi i telefoni, con una chiavetta FAT32 e una exFAT.

**Uscita:** decisione scritta su ogni punto. Se S2 o S4 non hanno una soluzione accettabile, fermarsi e rivalutare.

### M1: dominio e unità simulata
Regole, stati, nomi, duplicati, registro. **Uscita:** I1-I4 e I7 dimostrati con guasti simulati.

### M2: copia verificata
Permessi, scelta dell'unità, copia, pausa, ripresa. **Uscita:** 5.000 elementi copiati su Pixel e Motorola, con tre distacchi forzati per telefono e nessun errore nelle impronte.

### M3: prova con le persone
Schermate da 1 a 4, senza la liberazione. Scegliere, se possibile, partecipanti con telefoni Samsung e Xiaomi e usare foto di prova. **Uscita:** 4 persone su 5 completano la copia da sole e S4 è confermata su un Samsung e uno Xiaomi. Altrimenti si corregge e si ripete.

### M4: libera spazio e ripristina
Schermate 5 e 6. **Uscita:** I1-I9 verificati; ciclo completo copia, cestino e ripristino con impronte identiche.

### M5: preparazione alla pubblicazione
Build riproducibile, informativa sulla privacy, dichiarazione per l'accesso alle foto e per il servizio in primo piano, scheda Play Store, richiesta a F-Droid. **Uscita:** test chiuso con almeno 12 persone per 14 giorni consecutivi, se l'account Play è personale e creato dopo il 13 novembre 2023.

## 11. Decisioni aperte

| Decisione | Proposta |
|---|---|
| Licenza | GPL-3.0-or-later: senza un server, la clausola di rete della AGPL aggiunge poco |
| Eliminazione immediata | Rimandata; valutare dopo M4 con i dati raccolti |
| Cifratura | Rimandata; se aggiunta, sempre facoltativa e con chiave di recupero |
| Foto ricevute in chat | Incluse se visibili in MediaStore; decidere in M3 se separarle |
| Verifica del nome Fotark | Play Store, F-Droid, marchi (TMview) e dominio, prima di chiudere M2: da M3 le chiavette dei partecipanti conterranno la cartella `Fotark` |
| Titolo sul Play Store | "Fotark: USB Photo Backup"; in italiano "Fotark: foto su chiavetta USB" (massimo 30 caratteri **[DA VERIFICARE]**) |

## 12. Riferimenti

- Accesso ai file multimediali: https://developer.android.com/training/data-storage/shared/media
- Tipi di servizio in primo piano: https://developer.android.com/develop/background-work/services/fgs/service-types
- Limiti di durata: https://developer.android.com/develop/background-work/services/fgs/timeout
- Regole Play su foto e video: https://support.google.com/googleplay/android-developer/answer/14115180
- Livello API richiesto: https://support.google.com/googleplay/android-developer/answer/11926878
- Requisiti di test: https://support.google.com/googleplay/android-developer/answer/14151465
