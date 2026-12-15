# Regole del progetto Spese

App Android per le spese personali. Kotlin + Jetpack Compose + Room, dati solo
sul telefono. Progetto anche didattico: chi lo scrive vuole capire cosa succede,
quindi le scelte non ovvie vanno spiegate in un commento.

**La rete c'e' in un punto solo**, ed e' bene sapere quale: l'app non passa dal
Play Store e si aggiorna da sola, quindi chiede a un indirizzo se e' uscita una
versione nuova e ne scarica l'APK (`data/Rete.kt`, regola 30). Le spese non
escono da li' e non c'e' nessun server a cui potrebbero andare: se ti ritrovi a
mandare in rete qualcosa che non sia una richiesta di aggiornamento, ti sei
perso.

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

## Pubblicare una versione

```powershell
.\rilascia.ps1 -Note "Cos'e' cambiato, in una frase."
```

Compila la release firmata, ne calcola lo `sha256` e scrive in `build\rilascio\`
i due file da allegare alla release su GitHub: l'APK e `aggiornamenti.json`.
Prima di lanciarlo va alzato `versionCode` in `app/build.gradle.kts`.

La chiave di firma sta **fuori dal repo** e le sue password in
`keystore.properties`, che non e' versionato (il modello e'
`keystore.properties.esempio`). Perdere quel file `.jks` significa non poter piu'
aggiornare le installazioni esistenti: vedi la regola 31.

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

Niente import di Compose e niente `R.string` dentro `data/`. L'entita'
`Categoria` porta il colore come `Int` ARGB e l'icona come chiave testuale, non
come `Color` e `ImageVector`: la traduzione in roba che si disegna sta in
`ui/Categorie.kt` e `ui/Icone.kt`. Stessa cosa per gli enum (`Tipo`, `Verso`,
`Frequenza`), che contengono solo i nomi tecnici: le etichette da leggere stanno
in `strings.xml`.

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

E adattarli non vuol dire sbiancarli. La prima versione schiariva mescolando
bianco (`lerp(colore, White, 0.4f)`): funziona come schiaritura, ma il bianco
che entra si porta via anche l'intensita'. Sul tema scuro il verde diventava
`82B184`, il verde acqua `66A59D` e il marrone `958582` — tre pastelli che
sull'anello, una fetta accanto all'altra, si leggevano come lo stesso grigio.
Ora il colore si scompone, gli si tiene la **tonalita'** — l'unica cosa che
distingue una fetta da un'altra — e si rimonta con luminosita' fissa: quello
schiarisce senza scolorire, e la luminosita' fissa garantisce che nessun colore
possa restare troppo scuro per vedersi sul nero pieno del tema scuro.

*Perche' e' facile non accorgersene:* sul tema chiaro non cambia niente,
perche' li' `adattaA` restituisce il colore intatto. E in scuro non si vede
guardando **un** colore — ognuno preso da solo e' un colore ragionevole. Si
vede solo mettendone diversi vicini, cioe' guardando l'anello o il pannello.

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

### 13. Le barre di sistema non le disegna Compose

L'orologio, la batteria e il wi-fi in cima allo schermo li disegna il sistema
*sopra* l'app. `enableEdgeToEdge()` senza argomenti sceglie se farli chiari o
scuri guardando la modalita' notte **del telefono**.

Finche' il tema dell'app coincideva sempre col sistema la cosa funzionava per
caso. Da quando l'utente puo' forzare chiaro o scuro le due cose divergono, e si
ottiene un orologio bianco su fondo bianco. E' successo davvero, in entrambi i
versi, ed e' stato visto solo guardando uno screenshot.

Va chiamata cosi', con `scuro` preso dal tema davvero in uso (vedi
`MainActivity.kt`):

```kotlin
LaunchedEffect(scuro) {
    enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.auto(TRANSPARENT, TRANSPARENT) { scuro },
        navigationBarStyle = SystemBarStyle.auto(SCRIM_CHIARO, SCRIM_SCURO) { scuro }
    )
}
```

Il `LaunchedEffect` c'e' perche' va rifatto quando l'utente cambia tema, non solo
all'avvio.

*Perche' e' facile non accorgersene:* nessun test lo vede, e con sistema e app
tutti e due in chiaro non succede niente. Si vede **solo** mettendo il sistema in
scuro e l'app in chiaro, o viceversa (`adb shell cmd uimode night yes`).

### 14. La preferenza del tema si legge prima di disegnare

Sta su file (DataStore, `data/Impostazioni.kt`) e si legge in modo asincrono. Se
l'app disegnasse subito, il primo fotogramma userebbe un tema inventato e chi ha
scelto lo scuro vedrebbe un lampo bianco a ogni avvio.

Per questo `MainActivity` tiene a schermo la schermata d'avvio finche' il valore
non arriva (`setKeepOnScreenCondition`), e `ImpostazioniViewModel.tema` e' un
`StateFlow<TemaScelto?>` dove `null` significa "non ancora letto".

Due conseguenze da non dimenticare:

- `Impostazioni.tema` **deve** intercettare gli errori di lettura ed emettere
  comunque un valore. Se il flusso cadesse, la condizione resterebbe vera per
  sempre e l'app non partirebbe piu'.
- Non e' un compromesso fra bellezza e velocita': misurato sull'emulatore,
  DataStore emette dopo ~150 ms e Compose prova a disegnare dopo ~775 ms, quindi
  quasi sempre l'attesa e' gia' finita quando serve.

### 15. Un campo vuoto non e' un campo sbagliato

Nel form di una categoria nuova il nome parte per forza vuoto. Se la validazione
tratta "vuoto" e "gia' usato" come lo stesso caso, il form si apre gia' rosso e
accusa l'utente di un duplicato che non ha ancora scritto. E' successo davvero,
in `ModificaCategoriaSheet`.

Vanno tenute separate: il campo vuoto **spegne** il pulsante Salva e non dice
niente; solo un valore effettivamente scritto e sbagliato merita un messaggio.

### 16. I due elenchi che devono restare allineati

Alcune cose sono legate fra loro ma il compilatore non lo sa. In questo progetto
sono tre, e le tiene insieme `CategorieViewModelTest`:

- `ICONE` e `NOMI_ICONE` (`ui/Icone.kt`) devono avere le stesse chiavi, o il
  selettore mostra una casella muta per chi usa un lettore di schermo.
- `TAVOLOZZA` (`ui/Categorie.kt`) deve contenere i colori esatti di
  `CATEGORIE_INIZIALI` (`data/AppDatabase.kt`), altrimenti aprendo "Casa"
  nessuna casella risulta selezionata e l'utente vede una scelta mai fatta.
- Le icone di `CATEGORIE_INIZIALI` devono esistere in `ICONE`.

Quando aggiungi un'icona o un colore, il test fallisce prima di te: e' il posto
giusto in cui accorgersene.

### 17. Quello che scrive da solo dev'essere idempotente per costruzione

Le ricorrenze registrano operazioni senza che l'utente tocchi niente. Il rischio
non e' che non funzionino: e' che funzionino **due volte**, e un doppione non si
nota il giorno stesso, si nota fra tre mesi davanti a un saldo che non torna.

Non ci si arriva stando attenti. Ci si arriva facendo in modo che la stessa
scadenza non possa essere vista due volte: `Ricorrenza.prossimoGiorno` avanza
**dentro la stessa transazione** che inserisce l'operazione, quindi appena
generata quella scadenza per il database non e' piu' scaduta.

Due conseguenze:

- L'inserimento e l'avanzamento non si possono separare. Se il processo morisse
  in mezzo, alla riapertura la scadenza risulterebbe ancora da fare. Per questo
  esiste `InTransazione`, che nei test e' un blocco che esegue e basta.
- Serve un tetto alle scadenze recuperate in un colpo solo
  (`MASSIMO_PER_VOLTA`): una regola settimanale con una data di partenza remota
  genererebbe centinaia di righe mentre l'utente guarda la schermata d'avvio.

Il test che conta e' `riaprire l'app dieci volte non registra dieci volte`.

### 18. Le misure di un disegno sono frazioni, non dp fissi

Il grafico aveva `LATO_TOTALE = 344.dp`: su uno schermo da 360dp sbordava, e su
uno normale era gia' l'87% della larghezza, quindi non poteva crescere. Ora le
misure sono frazioni di un lato che il composable si prende con
`BoxWithConstraints`.

Il vincolo che le tiene insieme (`F_RAGGIO_ICONE + F_LATO_ICONA / 2 <= 0.5`, o
le icone escono dal riquadro) lo verifica un test, perche' sforarlo non si vede
finche' una categoria non finisce proprio in cima.

### 19. Uno swipe che non elimina va rimesso a posto a mano

`SwipeToDismissBox` non toglie niente da solo: sposta la riga e la lascia li'.
Per l'eliminazione va bene, perche' la riga sparisce quando Room riemette la
lista senza di lei. Per un'azione che NON elimina — a destra si apre la modifica
— la riga resta scostata per sempre, con lo sfondo colorato a schermo.

Va riportata al suo posto con
`statoSwipe.snapTo(SwipeToDismissBoxValue.Settled)`, lanciato da un
`rememberCoroutineScope()`.

*Perche' snapTo e non reset():* `reset()` anima il ritorno, e quell'animazione
sull'emulatore non arrivava mai in fondo, nemmeno lanciandola da uno scope che
non viene annullato. `snapTo` e' istantaneo e non ha niente da farsi
interrompere. Non si perde niente: in quel momento il form copre gia' lo
schermo.

### 20. Un'informazione che serve a ricostruire la storia non si cancella da sola

`Movimento.ricorrenzaId` e' l'unico riferimento del progetto **senza** foreign
key, ed e' voluto. Con `ON DELETE SET NULL`, come per `categoriaId`, eliminare
una ricorrenza azzererebbe il campo su tutte le operazioni gia' generate: cioe'
cancellerebbe proprio la cosa che si vuole sapere, che quei soldi non li hai
scritti tu.

Meglio un id che punta a una regola non piu' esistente: la schermata di
dettaglio distingue i due casi (`ricorrenzaId` null = scritta a mano; id
presente ma regola sparita = "generata da una ricorrenza che non c'e' piu'").

### 21. I test non devono dipendere dal giorno in cui girano

Le date nei test si ancorano al mese corrente (`YearMonth.now().atDay(n)`), e
questo va bene finche' il codice non guarda *dove* si e' arrivati dentro il mese.

Il filtro per periodo ci e' inciampato subito. La prima versione diceva "il
periodo va dall'inizio a **oggi**", il che e' ragionevole; ma allora un test che
usa il giorno 5 passa il 6 del mese e fallisce il 3, e il primo del mese
fallirebbero quasi tutti. Ora il periodo arriva alla propria fine (`fineA`), non
a oggi.

Non cambia un solo numero per l'utente, perche' un'operazione non puo' avere una
data futura: il calendario del form non la fa scegliere e il generatore delle
ricorrenze non va oltre oggi. Cambia solo che il risultato non dipende piu'
dall'ora in cui si guarda.

*Regola generale:* se una funzione prende `oggi` come parametro, chiedersi
sempre se il risultato cambia a seconda di quale giorno e'. Se cambia e non
dovrebbe, e' un bug che si presenta da solo fra qualche settimana.

### 22. Un gesto, un passo

Un trascinamento che sposta di una posizione va deciso **alla fine del gesto**,
sulla distanza totale, non contando i passi mentre il dito si muove.

La prima versione dello scorrimento fra periodi faceva un passo ogni volta che
superava la soglia durante il trascinamento: un normale colpo di pollice ne
faceva due, e da agosto si finiva a giugno. Si accumula in `onDrag` e si decide
in `onDragEnd`.

### 23. Spostarsi sul calendario parte sempre dall'inizio del periodo

`plusMonths(1)` dal 31 gennaio da' il 28 febbraio, perche' il 31 non esiste; e
da li' `plusMonths(-1)` da' il 28 gennaio. Ogni andata e ritorno perde giorni,
e dopo qualche avanti-indietro si e' su un giorno che non si e' mai scelto.

`Periodo.sposta()` normalizza all'inizio del periodo prima di spostarsi: il
primo del mese resta il primo del mese e il lunedi' resta lunedi', quanti passi
si facciano. C'e' un test che va avanti e torna indietro e verifica di essere
al punto di partenza.

### 24. In un carosello il passo non e' per forza la larghezza della pagina

Nel grafico l'anello occupa il 62% del riquadro: il resto e' lo spazio in cui
orbitano le icone. Spostando il carosello di una pagina intera, il cerchio del
vicino finisce **tutto fuori campo** e ai lati si vedono solo le sue icone.

Il passo (`QUOTA_PASSO`) e' quindi piu' corto della pagina
(`QUOTA_PAGINA`): i vicini si sovrappongono un po' e la loro torta spunta
davvero. Regolarlo e' un compromesso — piu' corto entrano di piu', ma a un
certo punto coprono le icone di quello al centro.

*Regola generale:* quando si affianca qualcosa che ha molto margine attorno al
suo contenuto visibile, il passo va misurato sul contenuto, non sul riquadro.

### 25. Fra l'animazione e il cambio dei dati non ci deve stare un fotogramma

Al rilascio di uno scorrimento: prima si finisce di animare fino a mettere al
centro il vicino, **poi** si azzera lo scostamento e si cambia periodo, di fila
e senza sospensioni in mezzo.

```kotlin
trascinamento.animateTo(-verso * passo, ASSESTAMENTO)
trascinamento.snapTo(0f)   // niente sospensioni fra queste due righe
onSposta(verso)
```

Se fra le due ultime righe ci fosse un punto di sospensione, Compose
disegnerebbe un fotogramma con i dati nuovi e lo scostamento vecchio: si
vedrebbe il nuovo periodo comparire di lato e saltare al centro.

### 26. Le funzioni di calcolo non devono passare da android.graphics

`android.graphics.Color.colorToHSV` in un test JVM non esiste: lancia
`RuntimeException: not mocked`. Vale per tutto il pacchetto `android.graphics`,
`android.text`, `android.util` — sono classi del framework, e nei test JVM sono
gusci vuoti.

Convertire un colore in tonalita' e' aritmetica: sta scritta a mano in
`ui/Categorie.kt` e ha i suoi test. Prima di usare una funzione di `android.*`
per fare un conto, chiedersi se il conto si puo' scrivere — quasi sempre si
puo', ed e' l'unico modo di poterlo provare.

*Da non confondere con:* usare `android.*` per cose che sono davvero di Android
(Context, Room, DataStore) e' giusto e va fatto. La regola riguarda i calcoli.

### 27. Una manopola in meno e' spesso una garanzia in piu'

Il colore fatto a mano ha due cursori, non tre. Il terzo — la luminosita' — e'
proprio quello che permette di scegliere un colore illeggibile: un giallo quasi
bianco sparisce sul tema chiaro, un blu quasi nero su quello scuro. Tenendola
fissa, **qualunque** scelta resta leggibile, e non serve nessun avviso.

Stessa idea per il minimo dell'intensita': sotto una certa soglia tutte le
categorie diventerebbero lo stesso grigio, e sull'anello non si
distinguerebbero.

Quando si apre una scelta all'utente, guardare quali valori porterebbero a un
risultato rotto e togliere quelli dall'intervallo, invece di lasciarli
raggiungibili e poi lamentarsene.

### 28. Un valore di ritorno non dice cosa e' successo per strada

`navController.popBackStack()` sull'ultima schermata rimasta **toglie anche
quella** e restituisce `false`, perche' `false` vuol dire "non sono arrivato da
nessuna parte", non "non ho fatto niente".

Il pannello si chiudeva usando quel `false` come segnale:

```kotlin
if (!navController.popBackStack()) { pannelloAperto = false }   // SBAGLIATO
```

Sembrava funzionare — il pannello si chiudeva davvero — ma il `NavHost` restava
senza destinazioni, e **alla riapertura il pannello era vuoto**. Si guarda prima
se c'e' dove tornare, invece di provarci e leggere l'esito:

```kotlin
if (navController.previousBackStackEntry != null) navController.popBackStack()
else pannelloAperto = false
```

*Perche' e' facile non accorgersene:* il difetto non si vede nel gesto che lo
causa, si vede due gesti dopo. E non si vede da tutte le strade: chiudendo il
pannello toccando la velina non succedeva, perche' quella non passa da
`popBackStack`. Un'interazione va provata **anche rifacendola**, non solo la
prima volta.

*Regola generale:* prima di usare il valore di ritorno di una funzione come
condizione, chiedersi che cosa ha gia' cambiato quando restituisce quel valore.

### 29. Una data attraversa due fusi, e vanno chiamati per nome

Nel database il giorno di un'operazione e' la sua **mezzanotte locale**: "la
spesa di martedi'" vuol dire martedi' dove sta chi l'ha fatta. Il `DatePicker`
di Material invece parla solo in **mezzanotte UTC**: non e' una scelta di questo
progetto, e' come e' fatto quel componente.

Passargli la mezzanotte locale costa esattamente un giorno. E' successo: il form
diceva «Data: 5 agosto» e il calendario apriva col **4** selezionato, quindi
confermando senza toccare niente l'operazione slittava indietro.

Le quattro conversioni stanno in `data/Giorni.kt` e hanno un nome ciascuna
(`aMezzanotteLocale`, `giornoLocale`, `perIlCalendario`, `giornoDalCalendario`).
Non scriverle a mano: e' proprio scrivendole a mano che si sbaglia sponda.

*Perche' e' facile non accorgersene:* **l'emulatore sta su GMT**, e li' le due
sponde coincidono. Qualunque confusione fra locale e UTC e' invisibile finche'
non si sposta il fuso:

```powershell
adb shell service call alarm 3 s16 Europe/Rome    # e GMT per tornare indietro
```

Per lo stesso motivo `GiorniTest` **nomina i fusi** invece di usare quello di
sistema: un test che gira su GMT non puo' accorgersi di un errore che esiste
solo fuori da GMT.

### 30. Quello che si scarica va verificato prima di proporlo

Senza Play Store non c'e' nessuno che garantisca che l'APK arrivato sia quello
pubblicato. HTTPS protegge il trasporto e non dice niente sul contenuto: un
download troncato, una release rifatta a meta' o un mirror sbagliato passano
lo stesso.

Per questo l'annuncio (`aggiornamenti.json`) porta lo `sha256` dell'APK,
`Rete.scarica` lo calcola **sui byte che scrive** mentre li scrive, e se non
combacia il file viene cancellato senza nemmeno essere proposto. Calcolarlo
rileggendo il file dopo sarebbe lavoro doppio; tenerlo tutto in memoria per
poi passarlo a una funzione vorrebbe dire caricare decine di megabyte nella
heap.

Tre cose che non vanno toccate:

- `leggiAnnuncio` **non lancia mai**. Quel testo viene da fuori, e un'eccezione
  li' dentro sarebbe un crash all'avvio causato da un file scritto male su un
  server, cioe' da un posto che non si puo' raggiungere per rimediare.
- `Json { ignoreUnknownKeys = true }`. Il giorno in cui si aggiunge un campo
  all'annuncio, tutte le versioni gia' installate devono continuare a leggerlo:
  se smettessero, si perderebbe proprio il canale con cui aggiustarle.
- Solo `https://`, sia per l'annuncio sia per l'APK. `http://` vorrebbe dire
  scaricare da chiunque stia sulla stessa rete wi-fi un file che poi si chiede
  all'utente di installare.

L'impronta non protegge da chi controlla il server: quello cambierebbe annuncio
e impronta insieme. Contro quello vale la firma (regola 31), che sta su un
disco e non su un server.

*Trappola gia' incontrata:* `MessageDigest.digest()` **azzera** l'oggetto.
Leggere l'impronta due volte da' la seconda volta quella di zero byte, e un APK
scaricato benissimo verrebbe rifiutato con un messaggio che accusa il server.
Per questo `Impronta.risultato()` calcola una volta sola e tiene il valore.

*Altra trappola, trovata alla prima prova di `rilascia.ps1`:* PowerShell 5.1
con `Set-Content -Encoding utf8` scrive un BOM, tre byte invisibili in testa al
file. Il JSON diventa illeggibile per un parser rigoroso e l'app dichiara
"annuncio illeggibile" un file che a occhio e' perfetto. Lo script ora scrive
senza BOM **e** `leggiAnnuncio` lo perdona lo stesso, perche' l'annuncio puo'
essere scritto anche a mano.

### 31. La chiave di firma e' l'unica cosa che non si puo' rigenerare

Android installa una versione nuova sopra quella vecchia **solo se le due sono
firmate dalla stessa chiave**. Non e' una formalita': e' cio' che rende
possibile aggiornare invece che disinstallare, e disinstallare porta via i dati
dell'utente.

Ne consegue che:

- il `.jks` non sta nel repo e non ci deve entrare mai. Una chiave finita nella
  storia di git non si toglie piu';
- `keystore.properties` (che contiene le password) e' gitignorato, e il modello
  senza segreti e' `keystore.properties.esempio`;
- se il file delle credenziali non c'e', il `signingConfig` **non viene creato**
  e la release esce non firmata. Crearlo comunque con i campi vuoti farebbe
  fallire `assembleRelease` con un errore che non dice qual e' il problema;
- una copia dell'archivio va tenuta fuori da questo computer.

`versionCode` e' l'unico numero che conta: e' quello che l'app confronta e
quello che Android usa per rifiutare un'installazione all'indietro. Va alzato di
uno a ogni release e non deve mai tornare indietro. `versionName` e' solo la
scritta che legge l'utente.

*Da sapere:* con `minSdk 26` AGP salta comunque la firma v1, anche chiedendola.
Vederla assente in `apksigner verify` e' normale, non e' un problema da
inseguire.

### 32. L'app non installa niente: lo chiede al sistema

L'ultimo passo di un aggiornamento non lo fa l'app e non lo potrebbe fare. Si
scarica, si verifica, e poi si passa il file all'installer di Android, che
mostra una schermata che non e' nostra e chiede il permesso all'utente.

Due dettagli che non si scoprono leggendo il codice:

- il file **non** si passa come `file://`. Da Android 7 mandare a un'altra app
  un percorso dentro casa nostra fa cadere l'app con `FileUriExposedException`.
  Serve il `FileProvider` dichiarato nel manifest, con authority
  `${applicationId}.aggiornamenti` — con `${applicationId}` e non un nome
  scritto a mano, perche' in debug il pacchetto ha il suffisso `.debug` e due
  app con la stessa authority non si installano insieme;
- `REQUEST_INSTALL_PACKAGES` da solo non basta: da Android 8 l'utente deve
  autorizzare **questa** app dalle impostazioni di sistema, e non esiste modo di
  ottenerlo da dentro l'app. Si guarda `canRequestPackageInstalls()`, si spiega
  perche' serve, e si apre `ACTION_MANAGE_UNKNOWN_APP_SOURCES` con
  `Uri.parse("package:$packageName")`: senza il `package:` si apre l'elenco di
  tutte le app e l'utente deve cercarsi la nostra.

Al ritorno da quella schermata si riprova da soli. Mandare qualcuno a girare un
interruttore e poi fargli ritrovare la stessa schermata ferma, da toccare di
nuovo, sembra che non sia servito a niente.

### 33. Una colonna nuova la scrive il default, non l'INSERT

`seminaCategorie()` mette in tabella le categorie di partenza, e la chiamano in
**due mondi diversi**: `onCreate`, dove lo schema e' quello di oggi, e
`MIGRAZIONE_1_2`, dove la tabella e' ancora quella della versione 2. Aggiungendo
`verso` all'INSERT, l'aggiornamento di chi viene dalla versione 1 fallirebbe su
una colonna che li' non esiste ancora — e fallirebbe **solo** su quelle
installazioni, cioe' da nessuna parte dove si guarda.

La via d'uscita e' non nominarla: `@ColumnInfo(defaultValue = "USCITA")`
sull'entita', `DEFAULT 'USCITA'` nella migrazione, e l'INSERT resta quello di
prima. A scrivere il valore e' SQLite, in tutti e due i casi.

I due default devono combaciare **carattere per carattere**: Room confronta lo
schema vero con quello atteso a ogni apertura, e una virgoletta diversa basta a
fargli rifiutare il database. Il modo di accorgersene e' guardare il `.json`
nuovo in `app/schemas/` dopo aver compilato.

*Regola generale:* prima di aggiungere un campo a un'entita', cercare chi scrive
quella tabella in SQL a mano. Se qualcuno lo fa da dentro una migrazione
vecchia, quel codice vive in uno schema che non e' quello di adesso.

### 34. Quello che non si puo' provare non deve decidere niente

L'import da Monefy legge un database SQLite, e `android.database` in un test JVM
non esiste (regola 26). Non si puo' aggirare: quel file va aperto per forza da
Android.

Quello che si puo' fare e' che nella parte non provabile **non ci sia nessuna
decisione**. In `data/Monefy.kt` le tre query estraggono righe e basta;
`righeDaMonefy` — che decide il verso, il giorno, cosa si scarta e perche' — e'
una funzione pura che prende liste, e ha i suoi test. Se domani l'import
sbagliasse un giorno, il posto in cui cercare e' provabile.

Il modo di controllare la parte che resta e' provare le query **fuori
dall'app**, sul file vero, prima di scriverle: tre righe di Python su una copia
del backup dicono in un secondo se i nomi delle colonne sono quelli.

### 35. Decifrare non e' riconoscere

Con AES **qualunque** mucchio di byte si "decifra" in qualcosa. Il padding non
torna quasi mai, ma quasi non e' mai: ogni tanto un file a caso passa, e quello
che ne esce sono byte casuali che finirebbero dritti dentro SQLite. Per questo
`decifraMonefy` controlla la firma `SQLite format 3` **prima** di restituire
qualcosa, e il test prova cinquanta contenuti diversi cifrati con un'altra
chiave, non uno solo.

Vale la stessa cosa della regola 30: il file arriva da fuori, l'ha scelto
l'utente da un selettore che accetta qualunque cosa, e "hai preso il file
sbagliato" e' il caso **normale**. Quindi non si lancia mai: si restituisce
`null` e lo dice la schermata.

Due cose in piu', che riguardano i dati di chi usa l'app:

- il file decifrato e' la sua storia finanziaria **in chiaro**. Va scritto in
  `cacheDir` e cancellato in un `finally`: Monefy lo aveva cifrato, e lasciarne
  in giro una copia aperta sarebbe disfare proprio quello.
- un backup vero non entra nel repo. I dati di prova dei test se li costruisce
  il test — `monefy_backup_*` e' gitignorato apposta.

### 36. Un numero che non e' un'operazione non deve avere una data

Il saldo iniziale e' quanto c'era sul conto prima che l'app cominciasse a
contare. Da movimento sarebbe stato piu' facile — si vede, si modifica, si
cancella come tutti — ma un movimento **cade per forza dentro un periodo**, e
quel marzo qualsiasi risulterebbe con centomila euro di entrate che non sono mai
entrate.

Sta quindi in `Impostazioni` (DataStore) e si somma in `SpeseViewModel`
**fuori** da `calcola()`, dopo il `combine` e prima di `flowOn`. Non avendo una
data, non c'e' nessun filtro che possa raccoglierlo per sbaglio: l'invariante e'
data dalla forma, non dall'attenzione.

*Regola generale:* prima di rappresentare qualcosa come un'operazione, chiedersi
se ha davvero un giorno in cui e' successa. Se non ce l'ha, dargliene uno finto
significa farla comparire in un totale a cui non appartiene.

### 37. Il nome di una colonna non e' una fonte

La colonna di Monefy si chiama `amountCents` e **non contiene centesimi**:
contiene millesimi. Ci ho creduto sulla parola, e il primo import ha
moltiplicato per dieci ogni importo — una piadina da 8,30 finita in archivio
come 83,00. Niente ha dato errore, perche' 8300 e' un numero perfettamente
valido: se ne e' accorto l'utente guardando l'elenco.

Il fatto peggiore e' che c'era anche una **seconda** fonte che diceva la stessa
cosa sbagliata: `Currency.minorUnits` per l'euro vale 2. Due indizi concordi e
tutti e due inutili, perche' nessuno dei due descrive come Monefy scrive i suoi
numeri.

La verifica che funziona costa un minuto e sono i **dati veri accanto al loro
significato**. Su 65 operazioni erano tutte e 65 divisibili per dieci — gia' un
segnale — ma la prova e' venuta dalle note: "Brawl pass" 7990, "Everhood 2"
17990, "Secret hitler" 12990. Diviso mille fanno 7,99, 17,99 e 12,99. Diviso
cento farebbero 79,90, 179,90 e 129,90, e un listino che finisce tre volte di
fila per ",90" non esiste.

*Regola generale:* quando si legge il formato di qualcun altro, prima di
scrivere la conversione si prendono dieci righe vere e si guarda **se i numeri
hanno senso come cose del mondo**. Un importo si controlla contro un prezzo che
si conosce, una data contro un giorno che ci si ricorda. Il resto — nomi di
colonne, documentazione, campi di metadati — dice quello che qualcun altro
credeva di star facendo.

*Da qui anche la scelta di chiamare il campo `millesimi` e non `centesimi` in
`TransazioneMonefy`:* la colonna da cui viene ha un nome che dice un'altra cosa,
e non deve poter ingannare due volte.

### 38. In una Row lo spazio che avanza lo prende uno solo

Una `Row` misura prima i figli senza `weight`, poi divide quello che resta fra
quelli che ce l'hanno. Un figlio con `weight(1f, fill = false)` puo' venire
piu' stretto della sua parte, e quello che non usa **non torna agli altri**:
resta un buco alla fine della riga.

Le righe della tendina avevano due elementi elastici — la nota con
`weight(1f, fill = false)` e subito dopo uno `Spacer(Modifier.weight(1f))` —
quindi l'avanzo si divideva a meta'. La nota lasciava indietro la sua parte, e
quel resto finiva **dopo la data**, che percio' non arrivava mai al margine: si
fermava piu' in la' o piu' in qua a seconda di quanto erano lunghe la nota e la
data stessa. Bastava un "Oggi" al posto di un "3 ago" per spostarla, e in un
elenco le date non risultavano in colonna.

Un solo elemento elastico per riga: la nota quando c'e', uno `Spacer` al suo
posto quando non c'e'. Cosi' l'avanzo e' tutto suo e l'ultimo elemento si
appoggia davvero al bordo.

*Regola generale:* se in una riga vuoi che qualcosa stia a filo di un margine,
conta quanti `weight` ci sono prima di lui. Se sono due, non ci sta a filo, ci
sta **quasi**, ed e' il tipo di difetto che si vede solo confrontando due righe
diverse — mai guardandone una.

### 39. Un tipo nuovo passa da dove si scrive "diverso da"

I `when` esaustivi sul `Tipo` li controlla il compilatore: aggiungendo
`RETTIFICA` non compilavano finche' non le si dava un ramo. Ma due confronti
erano scritti per **negazione**, e quelli il compilatore non li vede:

- `Verso.ENTRAMBI.vaBenePer` diceva `tipo != TRASFERIMENTO`, cioe' "tutto
  tranne i trasferimenti". La rettifica ci passava, e una categoria "per
  entrambi" sarebbe stata proposta per una cosa che una categoria non ce l'ha;
- l'import dava una categoria a ogni riga `!= TRASFERIMENTO`, e una rettifica
  letta da un CSV avrebbe fatto nascere una categoria per lei.

Tutti e due compilavano e funzionavano con i tipi che c'erano quando sono
stati scritti. Ora elencano quelli che vogliono (`== ENTRATA || == USCITA`).

*Regola generale:* su un enum che cresce, si nomina quello che si vuole, non
quello che si esclude. Prima di aggiungere un valore, cercare `!= Tipo.` e
`else ->`: sono i posti in cui il valore nuovo entrera' senza bussare.

---

## Test

Stanno in `app/src/test/`, girano sulla JVM, si lanciano con `.\gradlew test`.

- `DenaroTest` prova la logica pura: e' il posto giusto per i casi limite.
- `SpeseViewModelTest` usa dei DAO finti in memoria. I DAO sono interfacce
  proprio per questo.
- `ImpostazioniTest` punta un DataStore vero a una cartella temporanea.
- `CategorieViewModelTest` copre il conteggio delle operazioni, il rifiuto di
  eliminare una categoria in uso (si archivia: le operazioni passate la
  tengono, e una ricorrenza accesa lo impedisce), e le invarianti della
  regola 16. Copre anche
  l'adattamento del colore al tema scuro (regola 11): che sul chiaro non tocchi
  niente, e che sullo scuro nessun colore resti troppo scuro per vedersi ne'
  sbiadisca in grigio, ne' cambi tonalita'. Sono garanzie sulla **formula**,
  quindi valgono anche per il colore che un domani si aggiungera' alla
  tavolozza.
- `RicorrenzeViewModelTest` copre la modifica di una regola: che valga da adesso
  e non sui mesi gia' generati, e che correggerla non faccia nascere operazioni.
- `ContiViewModelTest` copre i saldi per conto e il totale (che deve essere lo
  stesso numero del saldo della schermata principale, archiviati compresi), e
  quando un conto si puo' archiviare o eliminare. E il "Sistema il saldo":
  `sistemare due volte allo stesso saldo registra una rettifica sola` sta al
  doppio tocco come il test delle ricorrenze sta alla riapertura dell'app. `ContiFinti` e' condiviso e
  fa la parte della foreign key RESTRICT: eliminare un conto ancora in uso
  lancia, come farebbe SQLite.
- `ContoTest` copre il trasloco del saldo iniziale dalle impostazioni al conto
  principale: che imposti e non sommi, anche se interrotto a meta'.
- `MovimentoTest` copre come un'operazione cambia i saldi: che un
  trasferimento sommato su tutti i conti faccia zero, e che non possa esistere
  da un conto a se stesso o senza destinazione. E la rettifica, l'unica con
  l'importo col segno: che sposti solo il suo conto, che a zero non esista, e
  che nessuna categoria valga per lei (regola 39).
- `GiorniTest` copre le conversioni della regola 29, nominando i fusi.
- `PeriodoTest` copre i confini dei periodi e l'andata e ritorno sul calendario.
- `GraficoCategorieTest` copre le icone che si allontanano quando si accavallano.
- `GeneratoreRicorrenzeTest` e' il piu' importante di tutti: e' l'unico posto
  dell'app che scrive senza che nessuno abbia toccato niente. Le date li' sono
  ancorate a un giorno fisso e non a `LocalDate.now()`, perche' e' il tempo
  stesso l'oggetto del test.
- `AggiornamentiTest` prova che un annuncio storto, troncato o ostile diventi
  un "no" e non un crash: e' l'unico testo che l'app prende da fuori.
- `AggiornamentiViewModelTest` e' il gemello del precedente per il
  comportamento: `riaprire l'app dieci volte non fa dieci controlli` sta al
  controllo automatico come il test omonimo sta alle ricorrenze, e
  `un apk con l'impronta sbagliata viene rifiutato e cancellato` e' la ragione
  per cui l'impronta esiste. La rete e' un'interfaccia (`Rete`) proprio per
  poterli scrivere senza un server acceso.
- `BackupTest` copre il giro completo del backup (scrivi, rileggi, deve
  tornare identico, icone e conti compresi) e soprattutto i rifiuti: il
  ripristino **cancella prima di scrivere**, quindi un file che non sta in
  piedi (un tipo sconosciuto, un conto che non c'e', un `{}` qualunque) va
  respinto prima di toccare niente, non scoperto a meta'.
- `MonefyTest` copre tutto l'import da Monefy tranne le tre query (regola 34):
  che un file qualunque diventi un "no" invece di un crash, che il verso lo dia
  la categoria e non il segno dell'importo, e che il giorno si ricavi nel fuso
  locale — con il fuso **nominato**, perche' su GMT quell'errore non esiste
  (regola 29). Nessun backup vero fra i dati di prova.
  `amountCents non contiene centesimi ma millesimi` e' il test della regola 37:
  gli importi che porta dentro sono quelli veri che hanno fatto scoprire
  l'errore, e finiscono per ",99" solo dalla parte giusta della divisione.

Tre trappole gia' incontrate:

- Serve `Dispatchers.setMain(dispatcher)`: fuori da Android il main thread non
  esiste e `viewModelScope` non parte.
- **Mai `advanceUntilIdle()`** in questi test: il flusso del giorno corrente non
  finisce mai e l'orologio virtuale andrebbe avanti all'infinito. Usare
  `runCurrent()`.
- In `ImpostazioniTest` ogni test puo' scrivere **una volta sola**. Per non
  lasciare file mezzo scritti DataStore scrive un `.tmp` e poi lo rinomina
  sopra l'originale: su Linux (cioe' su Android) rinominare sovrascrive, su
  Windows `File.renameTo` fallisce se la destinazione esiste gia'. La seconda
  scrittura esplode con "Unable to rename", ma solo sul PC.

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
