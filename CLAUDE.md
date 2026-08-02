# Regole del progetto Spese

App Android per le spese personali. Kotlin + Jetpack Compose + Room, dati solo
sul telefono, nessuna rete. Progetto anche didattico: chi lo scrive vuole capire
cosa succede, quindi le scelte non ovvie vanno spiegate in un commento.

Questo file lo legge Claude a ogni sessione. Le regole qui sotto non sono
consigli generici: sono errori realmente commessi in questo repo e corretti nel
commit `6536ef7`. Rifarli e' il modo piu' rapido di far tornare quei bug.

---

## Comandi

```powershell
. D:\Dev\env.ps1                 # attiva JDK, SDK e adb. Serve sempre, per primo.
.\gradlew test                   # test JVM, pochi secondi, nessun dispositivo
.\gradlew installDebug           # compila e installa sul dispositivo collegato
```

Emulatore: l'AVD si chiama `Pixel7_API36`.

```powershell
& "$env:ANDROID_HOME\emulator\emulator.exe" -avd Pixel7_API36
adb shell am start -n com.matteo.spese.debug/com.matteo.spese.MainActivity
```

Il pacchetto in debug e' `com.matteo.spese.debug` (c'e' un `applicationIdSuffix`),
non `com.matteo.spese`. Sbagliarlo fa fallire ogni comando adb.

Per guardare dentro il database sul dispositivo:

```powershell
adb shell run-as com.matteo.spese.debug sqlite3 databases/spese.db "'select * from spese;'"
```

Il quoting di `adb shell` e' ostile: per SQL con parentesi o apici conviene
scrivere il comando in un file `.sql`, farne `adb push` e poi
`adb shell 'cat /data/local/tmp/x.sql | run-as ... sqlite3 databases/spese.db'`.

## Come e' fatto

```
data/   il modello e il database. NON importa niente da Compose ne' da android.R
ui/     tutto cio' che si vede
```

Il flusso e' a senso unico: `Room --Flow--> ViewModel --StateFlow--> Compose`,
e le azioni utente tornano indietro fino al DAO. Non esiste da nessuna parte un
"aggiorna la lista": se ti ritrovi a volerne uno, hai rotto lo schema.

---

## Regole

### 1. Il layer `data` non conosce Android

Niente import di Compose e niente `R.string` dentro `data/`. L'enum `Categoria`
contiene solo i nomi tecnici; colore ed etichetta stanno in `ui/Categorie.kt`.

*Perche':* il modello resta usabile da un test JVM, da un widget o da un export
su file senza trascinarsi dietro mezzo framework.

### 2. Il denaro e' `Long` in centesimi, mai `Double`

`0.1 + 0.2` fa `0.30000000000000004`. Le conversioni testo <-> centesimi stanno
tutte in `data/Denaro.kt` e passano da `BigDecimal`.

`parseImportoInCentesimi` non deve mai lanciare: viene chiamata a ogni carattere
digitato, dentro la ricomposizione, dove un'eccezione fa cadere l'app. Restituisce
`null` e decide il chiamante.

### 3. La UI disegna, non calcola

Tutto quello che serve alla schermata sta gia' pronto dentro `StatoSpese`.
Nessun `groupBy`, `sumOf`, `filter` o `sortedBy` nel corpo di un composable.

*Perche':* il corpo di un composable rigira a ogni ricomposizione, che puo'
capitare decine di volte al secondo. Il ViewModel ricalcola solo quando cambiano
i dati.

Corollario: niente `LocalDate.now()` (o qualsiasi altra lettura dell'orologio)
durante il disegno. Il giorno corrente arriva da `StatoSpese.oggi`, che un flusso
riemette allo scoccare della mezzanotte. Cosi' le etichette "Oggi"/"Ieri" si
aggiornano da sole ed e' possibile testarle fingendo un giorno qualsiasi.

### 4. Le callback di gesto e di disegno non cambiano il mondo

`confirmValueChange`, `canScroll`, i lambda di misura: Compose li chiama quando
vuole e quante volte vuole. Sono *domande*, non *azioni*. Per agire si usa
`LaunchedEffect`, che parte una volta sola quando cambia la sua chiave.

### 5. I calcoli non stanno sul thread principale

Nel ViewModel, `.flowOn(dispatcher)` prima di `stateIn`. Il dispatcher e' un
parametro del costruttore con default `Dispatchers.Default`, cosi' i test possono
passarne uno a tempo virtuale.

Ricorda che `flowOn` agisce all'indietro: tocca tutto cio' che sta *sopra* di lui.

### 6. I testi visibili stanno in `res/values/strings.xml`

Mai stringhe da mostrare scritte nel codice Kotlin, comprese le
`contentDescription`.

`stringResource` e' `@Composable`: non si puo' chiamare dentro una coroutine o
una callback. I testi che servono piu' tardi (per esempio in uno snackbar) vanno
letti prima nel corpo del composable e tenuti in una `val`.

### 7. Il ViewModel riceve le dipendenze, non se le prende

`SpeseViewModel(dao, dispatcher)`. Chi costruisce l'oggetto vero e' la `Factory`
nel `companion object`, unico punto del layer `ui` che conosce Room.

*Perche':* e' l'unica cosa che rende il ViewModel testabile sulla JVM. Finche' si
apriva il database da solo, per provarlo serviva un telefono acceso, e in pratica
non lo provava nessuno.

### 8. Annullare non e' reinserire

`ripristina(spesa)` reinserisce l'entita' con il suo id. `aggiungi(...)` ne crea
una nuova con id 0, che Room rimpiazza con un id mai visto. Sullo schermo sembra
uguale, ma non e' un annullamento: e' una copia, e si vede appena qualcosa si
appoggia all'id.

Prima di mostrare uno snackbar nuovo: `snackbarHost.currentSnackbarData?.dismiss()`.
Senza, i messaggi si accodano e l'"Annulla" visibile appartiene alla riga
precedente, riportando indietro la spesa sbagliata.

### 9. Cambiare `Spesa.kt` significa scrivere una migrazione

Aggiungere o togliere un campo dell'entita' senza una `Migration` in
`AppDatabase.kt` fa crashare l'app all'avvio con `IllegalStateException`, e i dati
gia' inseriti dall'utente sono persi. Lo schema viene esportato in `app/schemas/`
apposta per poterle scrivere.

Stesso discorso per i nomi dell'enum `Categoria`: finiscono scritti tali e quali
nel database.

### 10. `key` obbligatoria negli `items` di LazyColumn

Senza, cancellando un elemento le animazioni si confondono e lo stato finisce
sulla riga sbagliata.

### 11. Nessun colore scritto a mano

I colori si prendono da `MaterialTheme.colorScheme`. Un
`Color.Black.copy(alpha = 0.08f)` si vede benissimo sul tema chiaro ed e' nero
su nero su quello scuro: e' successo davvero, sulle barre delle categorie, e se
n'e' accorto solo uno screenshot col tema scuro attivo.

L'unica eccezione sono i colori delle categorie, che sono **dati dell'utente** e
non parte del tema. Quelli non si sostituiscono, si adattano: vedi
`Categoria.coloreSu(sfondoScuro)` in `ui/Categorie.kt`.

Per sapere se il tema in uso e' scuro si usa `sfondoScuro()`, che guarda la
luminanza della superficie vera, **non** `isSystemInDarkTheme()`: quella dice
com'e' messo il sistema, e appena l'utente potra' forzare chiaro o scuro dalle
impostazioni le due cose divergeranno.

### 12. Il testo dentro una forma va vincolato alla forma

Un `Column` centrato dentro un `Box` prende tutta la larghezza del Box, non
quella del buco dell'anello in cui sembra stare: il testo esce e finisce sopra
il disegno. Se un contenuto deve stare dentro una figura, la sua larghezza va
calcolata dalle misure della figura (vedi `LARGHEZZA_CENTRO` in
`ui/GraficoCategorie.kt`), non lasciata al caso.

---

## Test

Stanno in `app/src/test/`, girano sulla JVM, si lanciano con `.\gradlew test`.

- `DenaroTest` prova la logica pura: e' il posto giusto per i casi limite.
- `SpeseViewModelTest` usa un `DaoFinto` in memoria che implementa `SpesaDao`.
  Il DAO e' un'interfaccia proprio per questo.

Due trappole gia' incontrate:

- Serve `Dispatchers.setMain(dispatcher)`: fuori da Android il main thread non
  esiste e `viewModelScope` non parte.
- **Mai `advanceUntilIdle()`** in questi test: il flusso del giorno corrente non
  finisce mai e l'orologio virtuale andrebbe avanti all'infinito. Usare
  `runCurrent()`.

Le date nei test si ancorano al mese corrente vero (`YearMonth.now().atDay(n)`),
non a date fisse: il ViewModel filtra su "questo mese", e una data fissa farebbe
fallire il test al cambio di mese.

## Prima di dire che una cosa e' fatta

Compilare non basta, e nemmeno i test. **Accendere l'app sull'emulatore.**

La coda degli snackbar (regola 8) non l'avrebbe trovata nessun test e nessuna
rilettura del codice: e' emersa solo facendo due gesti di fila come farebbe una
persona vera. Gli errori che restano dopo aver seguito tutte le regole qui sopra
sono di quel tipo.

Nota pratica: i gesti sintetici (`adb shell input swipe/tap`) sono inaffidabili e
mancano spesso il bersaglio. Vanno bene per riempire l'app di dati, non per
concludere che un'interazione funziona. Per verificare si guarda lo stato reale
(screenshot, oppure il database con `run-as sqlite3`), e le interazioni delicate
si fanno provare all'utente.

## Stile

- Commenti e nomi in italiano, come il resto del progetto.
- Nei file `.kt` i commenti sono in ASCII: si scrive `e'`, `perche'`, `piu'`.
  Gli accenti veri stanno in `strings.xml`.
- I commenti spiegano **perche'**, non cosa. Se una scelta ha un'alternativa
  ovvia che e' stata scartata, dire quale e per quale motivo.
- Un commit per un'idea sola, messaggio in italiano che spiega il perche'.
