# M0: esperimenti su telefono reale

Stato: **aperta**. Mancano le prove sui telefoni. Nessuna decisione è presa finché la tabella finale è vuota.

L'app di prova è in `esperimenti/`. È usa e getta: non fa parte di Fotark. Genera da sola i propri file, non legge le foto personali e non ha il permesso Internet.

## Cosa serve

- Pixel e Motorola, con la batteria sopra il 60%.
- Una chiavetta FAT32 e una exFAT, **senza dati importanti**, con almeno 12 GB liberi. Se una delle due è economica, meglio.
- Per collegarle, un connettore USB-C o un adattatore.

## Come fare le prove

Quattro giri: ogni telefono con ogni chiavetta. In ogni giro:

1. Collega la chiavetta e premi **1**. Nel selettore usa la cartella che si apre e conferma.
2. Premi **2** e aspetta "Prove rapide: FINE" (pochi minuti).
3. Scollega la chiavetta, ricollegala, premi **3**.
4. Riavvia il telefono con la chiavetta collegata, riapri l'app, premi di nuovo **3**.
5. Premi **4** e aspetta "S5: FINE". Con una chiavetta lenta può servire un'ora o più.
6. Premi **5**, spegni lo schermo e non toccare il telefono per 60 minuti. Il telefono non deve essere in carica.
7. Solo se **5** si interrompe o rallenta: premi **6** e ripeti.
8. Facoltativa: premi **7** e stacca la chiavetta mentre scrive. Poi riapri l'app, ricollega la chiavetta e premi **3**.
9. Facoltativa, almeno una volta con la chiavetta economica: premi **8**. Riempie tutto lo spazio libero e può durare ore.
10. Premi **Condividi il rapporto** e invialo nella conversazione del progetto.
11. Premi **Cancella i file di prova** e poi **Ricomincia il rapporto**, prima del giro successivo.

Se il tempo è poco, i passi da 1 a 3 su entrambi i telefoni bastano per decidere S1, S2, S3 e una parte di S6.

## Cosa misura ogni prova

| Prova | Misura | Esito accettabile |
|---|---|---|
| S6 | Lettura e scrittura senza chiedere di nuovo il permesso, dopo il ricollegamento e dopo il riavvio | Sempre riuscite |
| S3 | 100 rinomine da `.part`, controllate subito e dopo il ricollegamento; nomi uguali, maiuscole, emoji, nomi lunghi; aggiunta di righe al registro | 0 errori e nessun file precedente sovrascritto |
| S2 | Tre modi di rileggere 128 MB: normale, diretto, dopo aver scartato la memoria. Per ognuno: velocità, parte già in memoria, byte chiesti davvero al supporto | Almeno un modo legge dalla chiavetta su entrambi i telefoni e formati |
| S1 | Data di modifica sulla chiavetta e sul telefono; data di scatto al ripristino, con e senza EXIF | Qualunque: decide solo se basta il registro |
| S5 | Tempo per 10 GB: foto da 4 MB e video da 1 GB, con verifica immediata e rilettura finale di tutto | Nessuna impronta diversa |
| S4 | 60 minuti di lavoro continuo a schermo spento: pause, sonno del telefono, batteria, temperatura | Nessuna chiusura e nessuna pausa lunga |

**Limite di S2.** Le misure provano che i dati non vengono dalla memoria del telefono. Non escludono la piccola memoria interna della chiavetta, che si azzera solo togliendo l'alimentazione.

**Limite di S4.** Il limite di 6 ore di Android per questo tipo di servizio non viene raggiunto da una prova di 60 minuti.

## Prove nate dalle osservazioni

I numeri sono quelli della sezione "Osservazioni sulla specifica". Nel rapporto compaiono come `OSS`.

| Osservazione | Prova nell'app | Pulsanti |
|---|---|---|
| 1. Capacità falsa | Riempie la chiavetta e rilegge tutto; inoltre S5 rilegge tutti i file alla fine | 8, 4 |
| 1 e 3. Copia rovinata dopo la verifica, registro che la dà per buona | Altera un byte di una copia già verificata, a parità di dimensione: la rilettura deve scoprirlo | 2, poi 3 |
| 2. Nome definitivo solo dopo la verifica | Due `.part`, uno alterato: dopo il ricollegamento solo quello integro riceve il nome definitivo | 2, poi 3 |
| 4. `WAKE_LOCK` | S4 senza e con blocco CPU | 5, 6 |
| 5. Distacco durante la copia | Scrive e rinomina di continuo: dopo il distacco ogni file definitivo deve essere integro; registra se Android chiude l'app | 7, poi 3 |
| 6. Formato non leggibile | Se la chiavetta non è utilizzabile, scrive come la vede Android | 1 |
| 7. Licenza | Non si può provare: è una decisione | |

Queste prove controllano telefoni e chiavette, non il codice di Fotark, che nasce in M1. Lì le osservazioni 1, 2 e 3, se approvate, diventano test automatici del dominio accanto a I1-I4 e I7.

## Prova generale in emulatore

Eseguita il 25 dicembre 2026 su Android 15 con un disco FAT32 virtuale: tutte le prove arrivano in fondo e quelle sulle osservazioni risultano superate. Serve solo a sapere che l'app funziona: **non vale come risultato di M0**. Indica però cosa guardare sui telefoni:

- La lettura normale ha preso dal disco solo 69 MB su 128: il dubbio di S2 è fondato. La lettura diretta e quella dopo lo scarto li hanno presi tutti e 128.
- Il valore "già in memoria" era 100% anche quando i dati arrivavano dal disco: non è affidabile. Per S2 conta "letti dal supporto".
- Se il nome esiste già, la rinomina non fallisce: Android assegna un altro nome, per esempio `Foto (1).jpg`. Fotark dovrà controllare sempre il nome ottenuto.
- Nessuno dei due metodi ha potuto impostare la data di modifica. Al ripristino, la data di scatto è rimasta solo nella foto con EXIF.

## Risultati

Da compilare con i rapporti.

| Prova | Pixel FAT32 | Pixel exFAT | Motorola FAT32 | Motorola exFAT |
|---|---|---|---|---|
| S6 | | | | |
| S3 | | | | |
| S2 | | | | |
| S1 | | | | |
| S5 | | | | |
| S4 (provvisorio fino a M3) | | | | |

## Decisioni

| Prova | Decisione | Motivo |
|---|---|---|
| S1 | | |
| S2 | | |
| S3 | | |
| S4 | | |
| S5 | | |
| S6 | | |

## Osservazioni sulla specifica

Emerse leggendo la bozza 3. Le proposte non sono applicate: servono l'approvazione di Pietrangelo.

1. **Chiavette con capacità falsa (I1, I2).** Una chiavetta contraffatta può superare la verifica subito dopo la copia e perdere quel file più tardi, quando la memoria reale finisce e i file nuovi sovrascrivono i vecchi. I2 ricalcola l'impronta dell'originale prima della liberazione, ma nessun invariante chiede di rileggere la copia. *Proposta:* subito prima della liberazione si rilegge anche la copia sull'unità.
2. **Verifica dopo il ricollegamento (I3, I4).** Se S2 obbliga a verificare dopo aver ricollegato l'unità, il file ha già il nome definitivo. Se risulta alterato, I4 vieta di toglierlo e resta sulla chiavetta con l'aspetto di una copia valida. *Proposta:* in quel caso il nome resta `.part` fino alla verifica.
3. **Registro come prova (I1, I7).** Una riga del registro può essere vecchia o manipolata. *Proposta:* scrivere esplicitamente che `Verificato` nasce solo dalla rilettura del file, mai dal registro. Vale anche per "stessa impronta già presente: non copiare".
4. **Schermo spento e permessi (sezione 7).** Un servizio in primo piano non garantisce da solo che il processore resti acceso. Il rimedio sarebbe `WAKE_LOCK`, che non è tra i permessi previsti. S4 si prova prima senza; se fallisce, serve l'approvazione.
5. **Distacco durante la copia (sezione 8).** Android può chiudere le app che hanno file aperti su un'unità rimossa. La sessione "in pausa" potrebbe quindi essere un'app chiusa: è il motivo della prova 7.
6. **exFAT su Android 11 e 12.** Alcuni telefoni con queste versioni non leggono exFAT, formato comune nelle chiavette grandi. Con `minSdk 30` una parte degli utenti vedrà rifiutata una chiavetta sana.
7. **Licenza (sezione 11).** La specifica propone GPL-3.0-or-later, ma nel repository c'è la AGPL-3.0. Conviene decidere prima di accettare contributi esterni.
