# Diario di lavoro

A cosa serve questo file: ripartire domani senza rileggersi tutto. Cosa è stato
fatto, perché, dove siamo rimasti e cosa c'è ancora sul tavolo.

Le **regole** del progetto stanno invece in `CLAUDE.md`, e vanno lette prima di
scrivere codice.

---

## Sessione del 2–3 agosto 2026

Si è partiti da un tracker spese funzionante ma essenziale (lista + totale del
mese) e si è arrivati a un'app col grafico ad anello, i movimenti in due versi e
il saldo. Dodici commit, da `c05a049` a `c76f8b8`.

### Parte 1 — Sistemare quello che già c'era

Prima di aggiungere funzioni, sono stati corretti sette difetti del codice
esistente. Tutti dello stesso genere: codice che funzionava per fortuna più che
per costruzione.

| Commit | Cosa |
|---|---|
| `c05a049` | Configurazione Gradle rimasta in sospeso |
| `6536ef7` | I sette fix (sotto) |
| `5459e65` | `CLAUDE.md` con le regole nate da quei fix |

I sette difetti:

1. Il raggruppamento per giorno stava dentro il composable e si rifaceva a ogni
   ridisegno. Spostato nel ViewModel.
2. L'eliminazione con lo swipe partiva da `confirmValueChange`, che Compose può
   invocare più volte durante il gesto. Spostata in un `LaunchedEffect`.
3. L'"Annulla" chiamava `aggiungi()`, che crea una riga nuova con un id diverso:
   una copia, non un annullamento. Ora c'è `ripristina()`.
4. Gli snackbar si accodavano: cancellando due righe di fila, l'"Annulla" visibile
   apparteneva ancora alla riga precedente.
5. I calcoli giravano sul thread principale. Aggiunto `flowOn`.
6. Le etichette "Oggi"/"Ieri" leggevano `LocalDate.now()` durante il disegno, e
   restavano sbagliate se l'app passava la mezzanotte aperta.
7. I testi visibili erano scritti nel codice Kotlin. Spostati in `strings.xml`.

Il ViewModel è stato reso testabile facendogli ricevere il DAO dall'esterno
invece di aprirsi il database da solo. È ciò che ha reso possibili i test.

### Parte 2 — La nuova schermata principale

| Commit | Cosa |
|---|---|
| `b9f28f0` | Categorie come tabella, spese → movimenti con verso, **migrazione 1→2** |
| `d29f2e8` | Grafico ad anello + due fix di tema scuro |
| `1e462c7` | Settori fissi (poi superato) |
| `1db8ee3` | Anello proporzionale + linee di collegamento (poi superato) |
| `6567c45` | Icone al centro del proprio spicchio (poi superato) |
| `544c273` | Traccia neutra a chiudere l'anello (poi superato) |
| `82c52c8` | **Anello interamente colorato** ← versione attuale |
| `ba5821c` | Il messaggio di eliminazione si chiude da solo |
| `c76f8b8` | Lessico: accrediti, addebiti, operazioni |

Le categorie erano un enum scritto nel codice; ora sono una tabella con nome,
icona, colore e ordine. Le spese andavano in una direzione sola; ora sono
movimenti con un `Tipo` e il totale del mese ha lasciato il posto al saldo.

I cinque commit sul grafico sono cinque versioni successive nate dalle
correzioni ricevute strada facendo. Vale la pena sapere **perché** è finito
com'è, per non rifare il giro:

- torta proporzionale classica → le fette si riordinavano a ogni spesa e non si
  capiva quale fosse quale;
- settori fissi uguali → comparivano "sezioni fantasma" per le categorie a zero;
- fette proporzionali + linee dall'icona → le linee tagliavano dentro il cerchio
  con importi qualsiasi;
- icone al centro del proprio spicchio → la linea diventa radiale e il problema
  sparisce alla radice, ma restano vuoti dove non hai speso;
- **versione attuale**: sul cerchio solo le categorie in cui è uscito qualcosa,
  fette che si toccano e riempiono i 360°, icona di ognuna davanti alla propria
  fetta. Le categorie inutilizzate stanno nella riga sotto il grafico.

### Cosa è stato imparato, oltre al codice

- Compilare non basta e i test non bastano. La coda degli snackbar e i due
  problemi di tema scuro sono emersi **solo accendendo l'app**.
- I gesti sintetici via `adb` (`input swipe`, `input tap`) sono inaffidabili e
  mancano spesso il bersaglio: vanno bene per riempire l'app di dati, non per
  concludere che un'interazione funziona.
- Uno strumento di misura può falsare la misura: cronometrare lo snackbar con
  `uiautomator` lo teneva in vita, perché `uiautomator` si collega come servizio
  di accessibilità, cioè proprio ciò che ne influenza la durata.

---

## Dove siamo adesso

L'app compila, **27 test verdi** (`.\gradlew test`), nessun crash nel logcat,
installata e funzionante sull'emulatore.

La schermata principale mostra: anello delle uscite del mese con le icone
attorno, saldo al centro, riga delle categorie non ancora usate, legenda con i
totali, elenco delle operazioni per giorno, e i due pulsanti Addebito/Accredito
in basso al centro.

### Cosa si può fare nell'app

- Registrare un addebito o un accredito, con importo, categoria, nota e data
- Toccare l'icona di una categoria per aprire il form già impostato su quella
- Eliminare con lo swipe a sinistra, con "Annulla" per 4 secondi
- Vedere saldo, totale del mese e ripartizione per categoria

### Cosa NON si può ancora fare

- Creare, rinominare o ricolorare una categoria (sono le sei di partenza)
- Modificare un'operazione già registrata (solo creare ed eliminare)
- Cambiare tema dall'app (segue il dispositivo)
- Navigare fra i mesi passati

---

## Tabella di marcia

| | Fetta | Stato |
|---|---|---|
| 1 | Modello: categorie come dati, movimenti con verso | ✅ fatta |
| 2 | Grafico ad anello con le icone | ✅ fatta |
| **3** | **Navigazione + Impostazioni, con tema chiaro/scuro/sistema** | ← prossima |
| 4 | Gestione categorie: crea, rinomina, cambia icona e colore | da fare |
| 5 | Rifiniture: animazioni, tipografia, stato vuoto | da fare |

### Note per la fetta 3

Due scelte tecniche già discusse e da confermare quando si parte:

- **Dove salvare la preferenza**: DataStore Preferences. Espone un `Flow`, quindi
  si incastra nell'architettura già in uso (`Flow → ViewModel → Compose`) invece
  di essere un corpo estraneo. `SharedPreferences` funzionerebbe ma è l'API
  vecchia e legge da disco sul thread principale.
- **Come navigare**: oggi c'è una sola schermata. Con la fetta 4 se ne
  aggiungerà un'altra, quindi conviene introdurre Navigation Compose subito
  invece di rifarlo dopo.

Attenzione a un dettaglio: la scelta del tema va letta **prima** di disegnare, in
`MainActivity`, altrimenti all'avvio l'app lampeggia un istante nel tema
sbagliato.

`SpeseTheme` accetta già un parametro `scuro`, quindi il lavoro non è "fare il
tema scuro" ma "farlo scegliere all'utente e ricordarselo".

Altre impostazioni possibili, se serviranno: valuta, giorno di inizio del mese
(utile se lo stipendio arriva il 27), esporta/importa i dati, categoria
predefinita per gli addebiti.

---

## Questioni aperte

### Perdita di dati non spiegata

Durante il lavoro sono sparite **quattro operazioni dal database** dopo uno
scorrimento verticale, con uno snackbar "eliminato" a schermo. Non è stato
riprodotto: provati lo scorrimento verticale (10 righe intatte), `uiautomator`
(intatte), e il conteggio delle righe sotto osservazione durante
un'eliminazione (nessun ciclo anomalo).

**Resta senza spiegazione.** Se dovessero sparire operazioni non cancellate a
mano, annotare cosa si stava facendo: è l'informazione che manca.

### Cose piccole rimandate

- Con molte categorie il cerchio diventerà affollato: con sei sta comodo, con
  dodici andrà ripensato. Da affrontare nella fetta 4, quando se ne potranno
  creare.
- Le icone sul cerchio cambiano posizione a ogni spesa registrata, perché
  seguono le fette. Va sentito usando l'app qualche giorno; se dà fastidio, la
  versione a posizioni fisse è nel commit `1e462c7`.
- La riga "Non ancora usate questo mese" compare e scompare, quindi il grafico
  si sposta un po' in verticale.
- Il numero e la spessore delle linee di collegamento (`alpha 0.55`, `2.dp`) non
  sono ancora stati giudicati su uno schermo vero, solo su screenshot.

---

## Promemoria pratici

```powershell
. D:\Dev\env.ps1                 # sempre per primo: JDK, SDK, adb
.\gradlew test                   # 27 test JVM, pochi secondi
.\gradlew installDebug           # compila e installa
```

Emulatore: AVD `Pixel7_API36`. Il pacchetto in debug è `com.matteo.spese.debug`,
**non** `com.matteo.spese`.

```powershell
& "$env:ANDROID_HOME\emulator\emulator.exe" -avd Pixel7_API36
adb shell am start -n com.matteo.spese.debug/com.matteo.spese.MainActivity
adb shell run-as com.matteo.spese.debug sqlite3 databases/spese.db "'select * from movimenti;'"
```

Per riempire l'app di dati di prova conviene scrivere il SQL in un file e
passarlo così, perché il quoting di `adb shell` è ostile:

```powershell
adb push semi.sql /data/local/tmp/semi.sql
adb shell 'cat /data/local/tmp/semi.sql | run-as com.matteo.spese.debug sqlite3 databases/spese.db'
```

Per provare il tema scuro senza toccare le impostazioni del dispositivo:

```powershell
adb shell cmd uimode night yes    # e 'no' per tornare indietro
```
