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

## Sessione del 3 agosto 2026 — fetta 3

Navigazione e Impostazioni, con il tema scelto dall'utente e ricordato.

Le due scelte tecniche rimaste in sospeso sono state confermate come stavano
scritte: **DataStore Preferences** per salvare (espone un `Flow`, quindi entra
nello schema `Flow → ViewModel → Compose` già in uso) e **Navigation Compose**
introdotto subito, anche se per due sole schermate sarebbe bastato un
`remember`: è lui a far funzionare da solo il gesto "indietro" del sistema, e
alla prossima schermata sarebbe stato da rifare.

Rotte come stringhe, non con la navigazione "type-safe": qui non si passano
argomenti fra schermate, quindi di quel meccanismo resterebbe solo il costo (il
plugin di serializzazione). Si cambia il giorno in cui servirà aprire "la
categoria numero 3".

### Il pezzo che non era in programma

`enableEdgeToEdge()` senza argomenti decide il colore delle icone della status
bar guardando la modalità notte **del telefono**. Finché il tema dell'app
coincideva col sistema funzionava per caso; dal momento in cui l'utente può
forzare chiaro o scuro, le due cose divergono e si ottiene un **orologio bianco
su fondo bianco**. Succedeva in entrambi i versi.

È diventata la regola 13 di `CLAUDE.md`. Nessun test lo avrebbe visto: è emerso
guardando uno screenshot con il sistema in scuro e l'app in chiaro.

### Il lampo all'avvio, misurato invece che immaginato

Il timore era: leggere la preferenza da disco prima di disegnare allunga
l'avvio. Strumentando `MainActivity` per un paio di build:

| | avvio 1 | avvio 2 | avvio 3 |
|---|---|---|---|
| DataStore emette il valore | 150 ms | 404 ms | 148 ms |
| Compose tenta il primo disegno | 773 ms | 403 ms | 776 ms |
| lo splash ha dovuto aspettare? | no | 1 fotogramma | no |

Il tema è quasi sempre già pronto **prima** che serva: l'attesa non costa nulla.
Gli ~1,26 s di avvio a freddo sono il costo di una build di debug su emulatore,
non della modifica. (Il primo avvio dopo un'installazione fa 3,7 s: è
verifica dex e ProfileInstaller, non è rappresentativo.)

### Due trappole del PC, non dell'app

- **I test possono scrivere su DataStore una volta sola.** DataStore scrive un
  `.tmp` e lo rinomina sopra l'originale; su Windows `File.renameTo` fallisce se
  la destinazione esiste. La seconda scrittura esplode con "Unable to rename",
  ma solo sul PC: su Android rinominare sovrascrive. Per questo manca un test
  "l'ultima scelta vince".
- **Uno screenshot preso troppo presto mente.** Al primo fotogramma il
  `StatoConto` è ancora quello vuoto, e l'app sembra aver perso tutti i dati:
  saldo 0,00 €, "Nessuna operazione", nemmeno le categorie. Il database aveva
  regolarmente le sue 10 righe. Vedi le questioni aperte più sotto.

---

## Sessione del 3 agosto 2026 — fetta 4

Gestione delle categorie: crearle, rinominarle, cambiare icona e colore.

Il terreno era più pronto di quanto ricordasse questo diario: `ui/Icone.kt`
aveva già diciotto icone a catalogo, `CategoriaDao` aveva già `inserisci`,
`aggiorna` ed `elimina` (nessuna delle tre usata), e lo schema aveva già
`ON DELETE SET NULL`. Mancava una tavolozza di colori.

### Le tre scelte fatte partendo

- **Eliminare una categoria in uso: si impedisce.** Il pulsante non compare, e
  al suo posto c'è scritto quante operazioni la trattengono.
- **Il colore si sceglie da una tavolozza fissa** di diciotto tonalità, tutte
  della stessa famiglia (Material 800). Non una ruota libera: sull'anello le
  fette si toccano, e due verdi quasi uguali lo renderebbero illeggibile.
- **Il riordino resta fuori.** Le nuove categorie si accodano in fondo.

### Il vicolo cieco che ne consegue

Impedire l'eliminazione ha un costo dichiarato: **oggi le operazioni non si
possono modificare**, quindi per liberare una categoria bisogna cancellare a
mano tutte le sue operazioni. È accettabile finché le categorie in uso sono
quelle che si vogliono tenere, ma è la ragione principale per cui "modificare
un'operazione" merita di salire nella tabella di marcia.

### Due difetti visti solo accendendo l'app

- **Il form nuovo accusava un duplicato inesistente.** Con il nome ancora vuoto
  compariva in rosso «C'è già una categoria con questo nome»: la validazione
  trattava "vuoto" e "già usato" come lo stesso caso. Ora il campo vuoto spegne
  Salva e tace. È la regola 15 di `CLAUDE.md`.
- **Il form non scorreva.** Diciotto icone più diciotto colori più tre campi: su
  questo schermo ci stavano, su uno più piccolo o con i caratteri ingranditi il
  pulsante Salva sarebbe finito sotto il bordo.

### Tre invarianti che il compilatore non vede

Sono elenchi separati che devono restare allineati, e ora li tiene insieme un
test (regola 16): `ICONE` e `NOMI_ICONE` con le stesse chiavi, `TAVOLOZZA` che
contiene i colori esatti delle categorie iniziali, e le icone delle categorie
iniziali che esistono nel catalogo. Se la tavolozza non contenesse il blu di
"Casa", aprendola non risulterebbe selezionato nessun colore e l'utente vedrebbe
una scelta che non ha mai fatto.

### Provato sull'emulatore

Creata "Palestra" (icona palestra, ciano) → nel database `ordine 6`, accodata.
Aperta "Casa" → nessun pulsante elimina, al suo posto «2 operazioni la stanno
usando». Eliminata "Palestra" → sei categorie, e il conteggio dei movimenti dice
10 totali con 1 senza categoria: è l'accredito, che non ne ha mai avuta. Nessuna
operazione ha perso la sua.

---

## Sessione del 3 agosto 2026 — aspetto e ricorrenze

Due fette in una sessione: la schermata principale rifatta, e le operazioni che
si ripetono da sole.

### Il cerchio si prende la schermata

Sotto il grafico c'era una lista che poteva essere lunga mille righe, e per
farle posto il cerchio stava stretto. Ora legenda ed elenco stanno in un
**pannello che si tira su dal basso**, e sopra resta solo ciò su cui si agisce.

Il grafico aveva misure in dp fissi, riquadro 344dp: l'87% di uno schermo
normale, quindi non poteva crescere, e su un telefono da 360dp sbordava. Ora
sono frazioni di un lato preso con `BoxWithConstraints`, e l'anello passa da
**188 a 233dp**.

Al centro dell'anello i due totali del mese con segno e colore. Il saldo se n'è
andato sulla linguetta del pannello: non è un numero del mese come gli altri
due, viene da sempre, e stargli in mezzo lo faceva leggere male.

Tre difetti visti solo accendendo l'app, tutti di edge-to-edge: la maniglia
finiva sotto la status bar, l'ultima operazione sotto la barra dei gesti, e il
pannello aperto copriva la barra in alto rendendo irraggiungibili le
impostazioni. Per l'ultimo serviva sottrarre anche l'altezza della maniglia, che
il pannello aggiunge *sopra* il contenuto che gli passi.

### Le ricorrenze

Una tabella nuova (`ricorrenze`) e la **migrazione 2→3**. Verificata sul
database vero dell'emulatore: versione 3, 10 movimenti e 6 categorie intatti,
nessun crash.

La scelta fatta partendo è "si registrano da sole alla scadenza", e il rischio
è preciso: **registrare due volte la stessa scadenza**. Non ci si difende
stando attenti — `prossimoGiorno` avanza dentro la stessa transazione che
inserisce l'operazione, quindi una scadenza generata per il database non è più
scaduta. L'idempotenza viene dalla struttura.

Verificato in due modi: dieci chiamate di fila nel test, e tre riavvii veri
sull'emulatore. In entrambi i casi una sola operazione.

Un buco trovato provando: creando una ricorrenza con scadenza **oggi** non
succedeva niente fino al riavvio, perché il generatore girava solo all'avvio.
Ora `crea()` lo richiama subito dopo l'inserimento — rifarlo non fa danni,
appunto perché è idempotente.

### Cose piccole sistemate guardando lo schermo

- La linguetta del pannello tagliava a metà una parola: un taglio in mezzo a una
  parola sembra un difetto, il bordo arrotondato della scheda sotto sembra un
  invito.
- Nella riga di una ricorrenza la data andava a capo spezzata. Cadenza e
  scadenza sono finite su due righe separate: due frasi corte si leggono meglio
  di una lunga che si rompe.

---

## Sessione del 3 agosto 2026 — modificare e capire

Le operazioni non si potevano modificare: era la cosa che mancava di più da due
fette. Ora si può, in due modi, e toccando una riga si vede cosa c'è dietro.

### I due gesti

Scorrendo a **sinistra** si elimina, come prima: il gesto che chi usa l'app ha
già nelle dita non ha cambiato significato. Scorrendo a **destra** si apre la
modifica, sul lato che prima non faceva niente. Toccando si apre una scheda con
data per esteso, importo, nota, origine e i pulsanti Modifica ed Elimina — che è
anche l'unico modo di scoprire quelle due azioni senza conoscere gli swipe.

### Da dove viene un'operazione

`Movimento` ha una colonna nuova, `ricorrenzaId`, e quindi c'è la **migrazione
3→4** (verificata sui dati veri: versione 4, movimenti e categorie intatti). È
l'unico riferimento del progetto senza foreign key, ed è voluto: con
`ON DELETE SET NULL` eliminare la ricorrenza cancellerebbe proprio
l'informazione che si vuole tenere.

Le righe che esistevano prima restano a NULL, cioè "scritta a mano". Per quelle
nate davvero a mano è esatto; per le poche generate mentre esisteva la versione
3 è una piccola bugia, ma il collegamento non era registrato da nessuna parte e
ricostruirlo a indovinare attribuirebbe origini sbagliate.

### Il difetto che è costato tre tentativi

Scorrendo a destra la riga **restava scostata per sempre**, con la matita ferma
a schermo: `SwipeToDismissBox` sposta la riga e la lascia lì, e per
un'eliminazione va bene perché la riga sparisce comunque, ma per un'azione che
non elimina no.

Il primo tentativo — `reset()` dentro il `LaunchedEffect` — non ha funzionato.
Il secondo — lo stesso `reset()` lanciato da uno scope che non viene annullato —
neanche: l'animazione di ritorno non arrivava mai in fondo. Ha funzionato
`snapTo`, che è istantaneo e non ha niente da farsi interrompere. Non si perde
niente, perché in quel momento il form copre già lo schermo.

È la regola 19 di `CLAUDE.md`. Nessun test lo avrebbe visto: si vede solo
facendo il gesto e guardando cosa resta a schermo.

---

## Sessione del 3 agosto 2026 — filtro, pannello, respiro

Quattro richieste in una: il filtro per periodo, via le animazioni fra schermate,
il nome della barra spostato, e uno spazio da usare attorno al cerchio.

### Il filtro

L'anello, le cifre al centro e la legenda ora guardano **oggi, questa settimana,
questo mese o quest'anno**. L'elenco delle operazioni no: resta completo, perché
il filtro serve a capire quanto si è speso, non a nascondere righe — un elenco
che si accorcia sembrerebbe che le altre siano sparite. Nemmeno il saldo lo
segue: cambiare periodo non cambia quanto hai sul conto.

Si cambia da due posti, come chiesto: l'etichetta sotto la barra («Questo mese ▾»)
e il pulsante calendario in alto a sinistra. Aprono lo stesso foglio dal basso —
un menu a tendina si sarebbe attaccato a chi lo chiama, e i chiamanti sono in due
punti diversi dello schermo.

### Il pannello al posto delle animazioni

Impostazioni, categorie e ricorrenze non sono più schermate impilate: scorrono da
**destra** sopra la principale, che resta visibile e scurita. Si chiude con il
gesto indietro o toccando la parte scoperta.

Non è solo estetica: con le schermate impilate si perde di vista da dove si è
partiti, mentre così la principale resta lì sotto e si capisce a colpo d'occhio
che quella aperta è una parentesi da chiudere.

### Il trabocchetto sulle date

La prima versione del filtro diceva «dall'inizio del periodo a **oggi**». È
ragionevole, ma ha fatto fallire un test che usava il giorno 5 del mese mentre
oggi è il 3 — e il primo del mese sarebbero falliti quasi tutti. Il periodo ora
arriva alla propria fine e non a oggi: per l'utente non cambia niente (le date
future non sono selezionabili), ma il risultato non dipende più dal giorno in
cui si guarda. È la regola 21 di `CLAUDE.md`.

### Le icone che si accavallavano

Con «oggi» capita spesso una spesa grande e tante piccole, e le icone delle fette
sottili finivano una sopra l'altra. Il problema c'era già — sta fra le cose
rimandate di due sessioni fa — ma il filtro lo rende normale.

Ora gli angoli delle icone passano da un rilassamento: si guarda ogni coppia di
vicine e, se troppo strette, si allontanano di metà della differenza ciascuna,
ripetuto qualche giro. Restano il più vicino possibile alla propria fetta e si
aprono a ventaglio invece di scivolare tutte da una parte. La linea di
collegamento ora parte dall'icona spostata e arriva al centro vero della fetta:
quella leggera pendenza è ciò che dice quale icona appartiene a quale.

### Sul nome dell'app

Rimandato, come chiesto. Per quando servirà: `app_name` in `strings.xml` cambia
il nome visibile ovunque ed è indolore. L'`applicationId` (`com.matteo.spese`) è
un'altra cosa — è l'identità dell'app per Android, e cambiarlo la fa vedere al
telefono come **un'app diversa**: l'aggiornamento non si aggancia e i dati
restano nella vecchia. I due sono scollegabili, e tenere l'applicationId com'è
è quasi sempre la scelta giusta.

---

## Sessione del 3 agosto 2026 — i periodi passati

L'etichetta sopra il cerchio è diventata il titolo della schermata: grande, e
non più cliccabile. Il periodo si sceglie dal calendario in alto a sinistra e si
**scorre trascinando il cerchio** — a destra si va indietro nel tempo, perché il
passato sta a sinistra come su una linea del tempo.

Non si va oltre il periodo corrente: in avanti non c'è niente da vedere, perché
un'operazione non può avere una data futura, e si resterebbe a guardare un
anello vuoto senza capire perché.

### Come si chiama quello che stai guardando

I due periodi più vicini hanno un nome proprio — «Oggi», «Ieri», «Questo mese»,
«Mese scorso» — perché è così che li chiamerebbe chiunque. Più indietro serve la
data vera: «sette mesi fa» non dice niente, «Gennaio» sì. L'anno compare solo
quando non è quello corrente.

### Due trappole

**Il calendario.** Partendo dal 31 gennaio, `plusMonths(1)` dà il 28 febbraio —
il 31 non esiste — e tornare indietro darebbe il 28 gennaio: ogni andata e
ritorno perderebbe giorni. `sposta()` normalizza all'inizio del periodo prima di
spostarsi, così il primo del mese resta il primo del mese quanti passi si
facciano. C'è un test che va avanti e indietro e verifica di essere tornato al
punto di partenza.

**Il gesto.** La prima versione contava i passi *durante* il trascinamento e ne
faceva uno ogni volta che superava la soglia. Un normale colpo di pollice ne
faceva due, e da agosto si finiva a giugno. Ora conta la distanza totale e
decide una volta sola alla fine: un gesto, un passo.

---

## Sessione del 3 agosto 2026 — il carosello e il nero vero

Il cerchio non è più solo: ai lati spuntano il periodo prima e quello dopo,
smorzati, e trascinando i tre si muovono sotto il dito assestandosi con
un'animazione. Non sono decorazione: dicono che c'è altro da vedere e da che
parte, cosa che una schermata ferma non può dire se non scrivendola.

Il ViewModel calcola ora **tre periodi** invece di uno. Senza, ai lati ci
sarebbero due cerchi vuoti — direbbero che nei periodi vicini non si è speso
niente, che è falso, e lo direbbero proprio mentre invitano a scorrere.

### Il passo è più corto della pagina

Sembra un errore ed è la cosa che fa funzionare tutto. L'anello occupa il 62%
del riquadro (il resto sono le icone in orbita), quindi con un passo largo
quanto la pagina il cerchio del vicino finisce **tutto fuori campo**: ai lati si
vedono solo le sue icone. La prima versione era così e non mostrava niente.
Accorciando il passo i vicini si sovrappongono un po' e la loro torta spunta
davvero.

Il compromesso dichiarato: intravedere qualcosa ai lati vuol dire lasciargli
dello spazio, quindi il cerchio è un po' più piccolo di prima.

### Il fotogramma in mezzo

Al rilascio: prima si finisce di scorrere fino a mettere al centro il vicino,
**poi** si azzera lo scostamento e si cambia periodo — di fila, senza
sospensioni fra le due cose. Con un fotogramma in mezzo si vedrebbe il nuovo
periodo comparire di lato e saltare al centro.

### Nero vero

Su OLED un pixel nero è un pixel spento: non consuma e il nero è nero, non un
grigio molto scuro. Material 3 di suo usa #141218, giusto per un LCD ma spreca
il vantaggio dell'OLED. Sono portati a nero solo `background` e `surface`, cioè
i grandi campi vuoti: le superfici dei contenitori restano quelle del tema,
perché sono loro a staccarsi dal fondo e annerirle renderebbe invisibile il
bordo di ogni scheda.

---

## Sessione del 3 agosto 2026 — icone e colore libero

Le icone fra cui scegliere passano da diciotto a **quarantatre**, tutte
generiche: cibo, casa, trasporti, bollette, svaghi, cura di sé. Le vecchie
restano con le stesse chiavi, quindi le categorie già create non cambiano
faccia. Ognuna ha anche il suo nome in `strings.xml` — con quarantatre caselle,
un selettore senza nomi sarebbe quarantatre volte muto per un lettore di
schermo, e il test sulle chiavi allineate impedisce di scordarsene.

In fondo alla tavolozza c'è ora una casella col **contagocce**: aprendola
compaiono due cursori, tonalità e intensità.

### Perché due cursori e non tre

Il terzo sarebbe la luminosità, ed è proprio quello che si può sbagliare: libera,
si arriva a un giallo quasi bianco (invisibile sul tema chiaro) e a un blu quasi
nero (invisibile su quello scuro), e nessun avviso lo impedirebbe. Tenendola
fissa al valore medio della tavolozza, qualunque colore si scelga resta
leggibile su entrambi i temi e non stona accanto agli altri.

Anche l'intensità ha un minimo: a zero tutte le categorie diventerebbero lo
stesso grigio e sull'anello non si distinguerebbero più.

### Una funzione che non doveva stare su Android

La conversione da colore ARGB a tonalità usava
`android.graphics.Color.colorToHSV`, che in un test JVM **non esiste e lancia**.
È aritmetica pura: riscritta in Kotlin, ora è provata dal test che verifica il
giro cursori → colore → cursori.

---

## Sessione del 5 agosto 2026 — pulizia e il nome

Due cose piccole e nessuna funzione nuova.

### La coda di questo file era rotta

In fondo al diario si erano accumulate **tre vecchie tabelle di marcia**,
incollate una dietro l'altra, ognuna che apriva con `---|---|---|` senza
intestazione — quindi markdown non valido — e la sezione «Cosa manca ancora»
compariva quattro volte. Gli aggiornamenti delle sessioni precedenti avevano
appeso in fondo invece di sostituire. Tolte 96 righe: resta una sola tabella.

Corretti anche due numeri che si erano scollati dalla realtà: i promemoria
dicevano «27 test JVM» (sono 104) e la fetta 10 annunciava «Tre cose» seguite da
due voci.

Il `README.md` descriveva un'app di cinque fette prima: `Spesa.kt`, `SpesaDao`,
l'enum `Categoria` scritto nel codice, e fra le «idee per continuare» elencava
cose già fatte da un pezzo (modificare una spesa, filtro per mese, ricorrenti).
Riscritto sull'albero vero.

**Il README non ripete più la tabella di marcia, rimanda qui.** Duplicarla è
esattamente ciò che ha prodotto il pasticcio appena ripulito: due copie della
stessa lista divergono sempre, e quella che si aggiorna non è mai quella che si
legge.

### L'app si chiama PiggySave

Cambiati due testi: `app_name` (il nome sotto l'icona, fra le app recenti, nelle
impostazioni di Android) e il titolo nella barra in alto. La chiave di
quest'ultimo si chiamava `titolo_spese`, che avrebbe contenuto "PiggySave":
rinominata `titolo_app`, aveva un solo uso.

**L'`applicationId` resta `com.matteo.spese`**, come era stato deciso quando la
cosa fu rimandata. Cambiarlo farebbe vedere al telefono un'app diversa: non si
aggancia a quella installata e i dati restano nella vecchia. Per lo stesso
motivo non sono stati toccati il package Kotlin, la cartella del progetto e gli
stili `Theme.Spese` — sono identificatori, non testi.

Verificato in tre modi, perché un nome sbagliato in un posto solo non si nota:
il titolo a schermo (screenshot), il nome nell'APK
(`aapt2 dump badging` → `application-label:'PiggySave'`), e i dati ancora al
loro posto dopo l'installazione (saldo 724,50 €, sei categorie) — che è la prova
che l'`applicationId` non è cambiato.

### I periodi passati si chiamano col loro nome

Il periodo appena passato diceva «Ieri», «Settimana scorsa», «Mese scorso»,
«Anno scorso». Ora dice la data vera come tutti gli altri: **«Luglio»**.

Il motivo non è che quei nomi fossero sbagliati — presi da soli si capiscono
benissimo. È che scorrendo indietro si leggeva «Questo mese», «Mese scorso»,
«Giugno», «Maggio»: due modi diversi di dire la stessa cosa nello stesso posto,
e il secondo non dice a colpo d'occhio *quale* mese sia. Con il nome vero la
sequenza è una sola — Agosto, Luglio, Giugno — e si legge come un calendario.

Il periodo **corrente** tiene il nome proprio, ed è l'unico che se lo merita:
è l'unico che non ha bisogno di essere collocato, perché è adesso.

La modifica toglie codice invece di aggiungerne: via la riga del caso speciale
in `nomeDelPeriodo`, via la funzione `etichettaPrecedenteDi` (un solo uso, e
nessun test la usava) e via le quattro stringhe. Tutto passa dal formatter che
già serviva i periodi più lontani.

Verificato sull'emulatore scorrendo due volte: Agosto → Luglio → Giugno. A
schermo è stato controllato il caso del mese; gli altri tre periodi passano
esattamente dalle stesse due righe.

### Un addebito può diventare un accredito

Era l'ultima cosa che non si poteva correggere di un'operazione già registrata.
La ragione per cui non si poteva era scritta nel codice: *«un addebito che
diventa accredito è quasi sempre un errore di chi tocca, non un'intenzione»*.
Vera a metà — il tocco sbagliato esiste, ma l'unica via d'uscita era eliminare e
riscrivere, che perde la data, la nota e il legame con la ricorrenza. Sbagliare
pulsante all'inizio è facile, e l'errore restava per sempre.

Il controllo esisteva già in `NuovaRicorrenzaSheet`, col suo commento: *«il verso
si sceglie qui e non con due pulsanti diversi come nella schermata principale:
lì sono l'azione, qui è un campo del form»*. Copiato quello invece di inventarne
un altro.

**Si vede solo in modifica.** Creando, il verso lo si è appena detto col pulsante
Addebito o Accredito, e richiederlo sarebbe un campo in più sulla strada più
battuta; su un'operazione già registrata è invece l'unico posto in cui si può
correggere.

Il punto delicato è la categoria. Un accredito non ne ha, quindi passando a
quel verso il campo va azzerato: il controllo in `modifica()` guarda il verso
**nuovo**, non quello di partenza, altrimenti l'operazione resterebbe agganciata
a una categoria che nell'anello non compare più. Nella direzione opposta la
prima categoria è preselezionata, come quando se ne crea una.

Tre test nuovi, e uno dice una cosa che conviene avere scritta: cambiare il verso
sposta il saldo di **due volte** l'importo, non di una — gli stessi soldi passano
da tolti ad aggiunti.

Provato sull'emulatore su un addebito vero da 20,00 €: nel database diventa
`ENTRATA` con `categoriaId` nullo, il saldo passa da 724,50 a 764,50 € (+40,00,
appunto il doppio), Casa scende da 900 a 880 e la riga nell'elenco diventa
«Accredito + 20,00 €» restando al suo giorno.

### Una ricorrenza si può correggere

Era l'ultima cosa rimasta ferma per una domanda aperta, e la domanda è stata
sciolta: **vale da adesso in poi**. Alzare l'affitto da 800 a 850 vuol dire che
il prossimo sarà 850, non che quelli dell'anno scorso lo siano sempre stati.

Da questa scelta discende tutto il resto, ed è il motivo per cui la modifica è
finita piccola: non c'è nessun ricalcolo all'indietro, è un aggiornamento della
riga della regola e basta.

**L'unico vincolo vero è la data.** La prossima scadenza si può spostare in
avanti — serve a saltare un mese senza spegnere la regola — ma mai indietro.
Portarla indietro rimetterebbe «da fare» delle scadenze già registrate, e alla
prima passata del generatore comparirebbero i doppioni che tutto il meccanismo
della regola 17 esiste per evitare. Il limite sta in due posti: nel form, che
non lascia scegliere prima; e nel ViewModel, perché è un invariante del modello,
non una gentilezza dell'interfaccia.

Si apre toccando la riga, come per le operazioni. Non un'icona a matita: la riga
ha già un interruttore e un cestino, e un terzo comando in fila renderebbe
ognuno più difficile da prendere.

Cinque test nuovi in `RicorrenzeViewModelTest`, che prima non esisteva. Quello
che conta di più dice che correggere una regola **non fa nascere nessuna
operazione**: se ne comparisse una, l'idempotenza sarebbe rotta da una strada
nuova.

Provato sull'emulatore sull'affitto vero: la regola passa da 800 a 850, e
l'operazione già generata resta a 800.

### Il pannello che si riapriva vuoto

Segnalato provando l'app: apri le Impostazioni, le chiudi, le riapri — e dentro
non c'è più niente. Un pannello bianco.

La causa è una riga sola, e il modo in cui sbagliava è istruttivo:

```kotlin
if (!navController.popBackStack()) { pannelloAperto = false }
```

L'idea era «prova a tornare indietro; se non c'era dove tornare, chiudi tutto».
Ma `popBackStack()` sull'ultima schermata rimasta **toglie anche quella** e poi
restituisce `false`, perché `false` significa «non sono arrivato da nessuna
parte», non «non ho fatto niente». Quindi il pannello si chiudeva — sembrava
funzionare — lasciando però il `NavHost` senza destinazioni. Alla riapertura non
c'era più niente da disegnare.

Due cose che l'hanno tenuto nascosto:

- **Il difetto non si vede nel gesto che lo causa**, si vede due gesti dopo. La
  chiusura funzionava perfettamente.
- **Non si vedeva da tutte le strade.** Chiudendo il pannello toccando la velina
  non succedeva niente di male, perché quella scorciatoia non passa da
  `popBackStack`. Solo la freccia ← e il gesto indietro del sistema lo
  innescavano.

Ora si guarda prima se c'è dove tornare (`previousBackStackEntry != null`)
invece di provarci e leggere l'esito. È la regola 28 di `CLAUDE.md`.

Verificati tutti e quattro i percorsi: freccia, gesto di sistema, velina, e il
ritorno da una sotto-schermata (Categorie → Impostazioni → chiudi → riapri).

### Una passata a caccia degli errori tipici

Richiesta esplicita: cercare nel codice gli sbagli che di solito si fanno
scrivendo un'app così, e correggerli. La maggior parte non c'era — sono proprio
quelli che le 28 regole hanno già impedito. Controllati e **puliti**:
`collectAsStateWithLifecycle` ovunque (mai `collectAsState`), nessun
`GlobalScope` né `runBlocking`, `key` su tutti gli `items`, nessun calcolo nel
corpo di un composable, singleton del database con `@Volatile` + doppio
controllo, nessun `MutableStateFlow` esposto, nessuna stringa scritta in Kotlin,
plurali veri per «1 operazione / 2 operazioni».

Tre cose invece c'erano.

**L'orologio letto mentre si disegna.** I due form leggevano `LocalDate.now()`
nel proprio corpo: è la regola 3, e c'era già `StatoConto.oggi` apposta. Il
flusso che riemette a mezzanotte era però privato dentro un solo ViewModel;
ora sta in `data/Orologio.kt` e lo usano in due. Averne due copie avrebbe voluto
dire che un giorno una passa la mezzanotte e l'altra no.

**Due `!!`.** `centesimi!!` al momento di salvare. Era corretto — il pulsante è
spento quando l'importo manca — ma affidava la garanzia a una riga lontana:
sarebbe bastato spostare `enabled` per trasformarlo in un crash. Ora l'importo
buono è una variabile sola.

**E uno vero, trovato per caso.** Vedi qui sotto.

### Il calendario che apriva sul giorno prima

Cercando le altre cose ne è saltata fuori una che nessuno aveva visto: nel form
di un'operazione il campo diceva **«Data: 5 agosto»** e il calendario apriva col
**4** selezionato. Confermando senza toccare niente, l'operazione slittava
indietro di un giorno in silenzio.

Il motivo sono due sponde diverse. Nel database il giorno è la sua **mezzanotte
locale** — «la spesa di martedì» vuol dire martedì dove sta chi l'ha fatta. Il
`DatePicker` di Material invece legge i millisecondi come **mezzanotte UTC**.
A Roma in agosto le due cose distano due ore: partendo da mezzanotte, un giorno
intero.

**Perché non si era mai visto: l'emulatore sta su GMT**, dove le due sponde
coincidono e qualunque confusione passa liscia. Si vede solo spostando il fuso:

```powershell
adb shell service call alarm 3 s16 Europe/Rome
```

Le quattro conversioni ora hanno un nome ciascuna in `data/Giorni.kt`, e
`GiorniTest` **nomina i fusi** invece di usare quello di sistema — un test che
gira su GMT non può accorgersi di un errore che esiste solo fuori da GMT. È la
regola 29.

Curiosità utile: il form delle ricorrenze era già giusto, perché salva il giorno
come `epochDay` e non come istante. Non c'era nessuna mezzanotte locale in mezzo
in cui sbagliarsi.

### L'icona è un salvadanaio

Il portafoglio stonava, ora che l'app si chiama PiggySave. Il disegno è un
vettore in `res/drawable/ic_launcher_foreground.xml`: niente PNG a cinque
risoluzioni, e soprattutto niente sfocature quando il sistema lo usa come icona
monocromatica.

**I dettagli scavati — fessura, occhio, narici — sono buchi veri**, cioè
sottopercorsi girati al contrario, non forme verniciate del colore di sfondo.
Nel file non compare `#1B5E4A` da nessuna parte. Serve perché lo stesso disegno
fa da icona monocromatica su Android 13+, e lì il sistema guarda solo la
trasparenza e tinge tutto il resto di un colore solo: una fessura verniciata di
verde sparirebbe, un buco resta un buco.

Ci sono voluti quattro giri, e ogni difetto si vedeva **solo ingrandendo lo
screenshot del launcher**, mai leggendo il path:

1. La fessura era strozzata in mezzo come una clessidra: gli archi avevano
   `sweep 0` e curvavano verso l'interno.
2. L'occhio stava a cavallo del bordo del muso e ci scavava una mezzaluna.
3. **Il muso sembrava staccato**, con una riga verde a separarlo. Corpo e muso
   stavano nello stesso path e giravano in versi opposti, quindi la loro
   sovrapposizione diventava un buco. Le zampe non avevano il problema perché
   erano già in path separati: il verso di percorrenza vale *dentro* un path,
   non fra path diversi. Ora il muso ha il suo.
4. La narice di sinistra era mangiata a metà dal corpo, che è disegnato dopo.

Tolta anche la codina: a 48dp si leggeva come il manico di una tazza.

*Nota pratica:* un'icona non si giudica sul file né sullo screenshot intero. Va
ritagliata e ingrandita — qui con `System.Drawing` in PowerShell — perché a 60
pixel questi quattro difetti sembravano tutti «va bene così».

### L'app sul telefono vero: per ora quella di debug

Serviva un APK da installare sul telefono. Le due build sono più diverse di
quanto sembri, e la differenza è stata misurata invece che immaginata:

| | debug | release |
|---|---|---|
| peso | **19,76 MB** | **1,86 MB** |
| pacchetto | `com.matteo.spese.debug` | `com.matteo.spese` |
| firma | chiave di debug | **nessuna** |
| R8 | no | sì |

`apksigner verify` sulla release risponde `DOES NOT VERIFY — Missing
META-INF/MANIFEST.MF`: senza una chiave non si installa e basta. Il dieci a uno
sul peso è tutto R8, che nella debug non gira.

**Scelta: si parte dalla debug, la release si fa dopo.** Il motivo per cui non è
una scelta neutra non è il peso, è il nome del pacchetto: registrare spese vere
nella debug e passare poi alla release significa che Android vede **un'app
diversa**, non aggiorna sopra, e i dati restano nella vecchia. Quindi la debug
serve a provare l'anello, i gesti e il tema scuro alla luce vera di un telefono
— cose che sull'emulatore si giudicano male — ma non a tenerci la contabilità.

Quando si farà la release servono tre cose, in quest'ordine: una chiave fuori
dal repo, le sue password in un file gitignorato, e **una prova della release
sull'emulatore prima di consegnarla**. R8 rimuove il codice che crede inutile, e
con Room va verificato invece che dato per buono: e' esattamente il tipo di cosa
che funziona in debug e si rompe solo nella build che poi usi tutti i giorni.

### «− 0,00 €» non è un totale

Su un periodo senza operazioni al centro dell'anello comparivano **«− 0,00 €» e
«+ 0,00 €»**. Il segno davanti a uno zero non significa niente, e due zeri non
si leggono come «qui non hai speso» ma come un numero che non è arrivato — è
esattamente l'equivoco della pista in fondo a questo file, dove un'app che
sembrava vuota aveva regolarmente i suoi dati.

Ora ogni riga compare solo se ha qualcosa da dire, e se non c'è niente si legge
**«Niente di registrato»**. Vale anche per il periodo in cui è solo entrato
qualcosa: lì l'assenza della riga rossa dice già tutto, senza bisogno di uno
zero col meno davanti.

---

## Sessione del 5 agosto 2026 — il pannello per categoria

Il pannello mostrava una cosa sola: le operazioni in ordine di tempo. Ma la
domanda che ci si fa aprendo l'app non è «cos'ho fatto martedì», è **«in cosa
se ne vanno»** — e a quella l'elenco per giorni risponde solo se uno se li somma
in testa. Adesso il pannello ha due elenchi e uno switch in alto a sinistra: per
categoria (quello di partenza) e lo storico di prima, invariato.

Ogni categoria è una riga con il suo totale, la sua quota e quante operazioni
sono; toccandola si apre la tendina con le righe vere — importo, nota, «Oggi» /
«Ieri» / «3 ago».

### L'invariante che tiene in piedi la tendina

I gruppi guardano **solo il periodo mostrato**, e non è una comodità: il numero
scritto in testa e le righe che si aprono sotto devono tornare. Un gruppo che
dicesse «Casa 24,00 €» e aprendosi mostrasse anche le spese di marzo sarebbe una
somma che non fa il suo totale — e nessuno lo verificherebbe a occhio, ci si
fida. C'è un test apposta (`un gruppo contiene solo le operazioni del periodo
che mostra`) che confronta il totale con la somma delle sue voci.

Da qui una differenza fra i due elenchi che vale la pena sapere: **lo storico
resta completo** (il filtro del periodo non lo tocca, per la ragione già scritta
in `cambiaPeriodo`), l'elenco per categoria no. Sono due domande diverse:
«quanto ho speso in questo mese e dove» contro «ritrovami quella riga».

### I due gruppi che nell'anello non esistono

Sull'anello gli accrediti e le uscite senza categoria non hanno una fetta: il
primo perché non è una spesa, le seconde perché non saprebbero che colore avere.
Nell'elenco per categoria invece **devono esserci lo stesso**, perché lì
l'elenco prende il posto della lista completa, e un'operazione che non compare
in nessuno dei due modi di guardare è un'operazione sparita. Hanno due chiavi
finte e negative (`CHIAVE_ACCREDITI`, `CHIAVE_SENZA_CATEGORIA`): gli id veri li
assegna Room e partono da 1, quindi non possono accavallarsi senza controlli.

Gli accrediti stanno in cima e non hanno percentuale — non sono una parte di
quello che è uscito. Le uscite senza categoria invece stanno nella classifica
con tutte le altre, e non in fondo: nasconderle in coda vorrebbe dire togliere
dall'occhio proprio quelle a cui manca qualcosa.

### La linguetta è cresciuta di 12dp, e non per estetica

Lo switch sta nella riga del saldo, cioè **l'unica riga che si vede a pannello
chiuso**: così si cambia elenco senza prima tirare su niente. Ma un pulsante
vuole 48dp di area toccabile, e con `ALTEZZA_LINGUETTA` a 104 restava mezzo
nascosto sotto il bordo. Ora è 116, misurata sull'emulatore a pannello chiuso.

L'offset di −12dp sull'`IconButton` recupera lo spazio che Material si tiene
attorno al disegno: senza, l'icona risultava rientrata rispetto alle schede
sotto, che sono allineate al bordo del pannello.

### Quali tendine sono aperte non lo sa il ViewModel

È stato di presentazione, non un dato: sta nella schermata. Ma `rememberSaveable`
sa cavarsela da solo solo con i tipi che entrano in un Bundle, e una lista
osservabile non è fra quelli — serve un `listSaver` scritto a mano, altrimenti
ruotando lo schermo si richiude tutto.

*Provato sull'emulatore, non solo compilato:* tendina aperta e richiusa, switch
avanti e indietro, tema scuro (i colori delle categorie si adattano, i pallini
si vedono), e un'eliminazione fatta **da dentro un gruppo** — conteggio,
percentuali, totale e saldo si sono aggiornati tutti insieme.

---

## Sessione del 6 agosto 2026 — arrivare da Monefy

Il punto di partenza era uno solo: **importare il backup di Monefy**, per non
riscrivere a mano un anno e mezzo di spese registrate là. È diventato tre pezzi,
e non per allargamento: le due domande che ho fatto prima di cominciare — cosa
farne delle categorie delle entrate, e cosa farne dei saldi di partenza dei
conti — hanno per risposta due funzioni che nell'app non esistevano. Senza
quelle, l'import avrebbe dovuto buttare via metà di quello che trovava.

L'ordine è stato: prima il saldo iniziale (mezz'ora, indipendente), poi le
categorie delle entrate (il lavoro vero, con una migrazione), poi l'import, che
così si è scritto una volta sola invece di due.

### Il saldo iniziale non è un'operazione

Serve a dire quanto c'era sul conto prima che l'app cominciasse a contare. La
strada facile era registrarlo come un accredito: si vede nell'elenco, si
modifica, si cancella come tutti gli altri. È anche la strada sbagliata, e per
un motivo che si vede solo dopo — **un movimento cade per forza dentro un
periodo**. Un accredito da 159.000 € datato marzo 2025 rende quel marzo un mese
con centocinquantanovemila euro di entrate che non sono mai entrate, e chi
guarda le statistiche di quel mese fra un anno non ha modo di capire perché.

Sta quindi in `Impostazioni` (DataStore, nessuna migrazione) e si somma in
`SpeseViewModel` **fuori** da `calcola()`, fra il `combine` e il `flowOn`. Non
avendo una data, non c'è nessun filtro per periodo che possa raccoglierlo per
sbaglio: l'invariante è data dalla forma, non dall'attenzione. C'è un test che
lo dice esplicitamente (`il saldo iniziale non entra nei totali del periodo`), e
sull'emulatore si vede: il saldo passa da 59,20 a 209,20 € e il centro
dell'anello non si muove di un centesimo.

Una cosa piccola ma reale: il segno **non si digita, si sceglie**. Un saldo
iniziale può essere negativo (si può cominciare a segnare le spese col conto già
in rosso), ma `KeyboardType.Decimal` chiede al sistema il tastierino numerico e
quali tasti ci siano lo decide la tastiera installata. Gboard sull'emulatore il
meno ce l'ha — l'ho visto in uno screenshot dopo aver scritto il contrario nel
commento, e il commento l'ho corretto — ma un'altra tastiera può non averlo, e
un campo che accetta un carattere che la sua tastiera non offre è un campo in
cui quel valore non si può scrivere. Due pulsanti «In positivo / In rosso»
risolvono la cosa e in più si dicono a parole.

### Le categorie hanno un verso

Fino a ieri «un'entrata non ha categoria» non era una dimenticanza: era imposto
in quattro punti diversi (`registra`, `modifica`, `importaOperazioni`, e il
nome stesso di `Categoria`, che era «categoria **di spesa**»). Adesso
`Categoria.verso` vale `USCITA`, `ENTRATA` o `ENTRAMBI`.

`ENTRAMBI` esiste per un caso concreto: i regali si fanno e si ricevono.
Costringere a crearne due con lo stesso nome avrebbe dato due voci
indistinguibili nella legenda e nell'elenco, dove del colore non c'è traccia.

Il pezzo che rende sicuro tutto il resto è che **a filtrare l'anello è il `Tipo`
del movimento**, non l'esistenza di una categoria. Finché era la categoria a
decidere, azzerarla sulle entrate era l'unico modo di tenerle fuori dal grafico;
da quando il filtro guarda il verso dell'operazione, la categoria di un'entrata
non arriva all'anello comunque, e può restare.

Da qui una regola nuova che non avevo previsto (la 33). `seminaCategorie()` —
che scrive le categorie di partenza — viene chiamata da **due mondi diversi**:
`onCreate`, dove lo schema è quello di oggi, e `MIGRAZIONE_1_2`, dove la tabella
è ancora quella della versione 2. Aggiungendo `verso` al suo INSERT,
l'aggiornamento di chi viene dalla versione 1 sarebbe fallito su una colonna che
lì non esiste ancora — e sarebbe fallito **solo** su quelle installazioni. La
via d'uscita è non nominarla: `@ColumnInfo(defaultValue = "USCITA")`
sull'entità, `DEFAULT 'USCITA'` nella migrazione, e l'INSERT resta quello di
prima.

Un'altra cosa è cambiata di posto: **il ViewModel non azzera più la categoria**
quando un addebito diventa accredito. Non è più affar suo — a sapere se la
categoria scelta va bene per il verso nuovo è il form, che è anche l'unico che
può rimediare mostrando le altre. Lo fa con un `LaunchedEffect` su `isUscita`
(regola 4: il corpo di un composable non è il posto in cui cambiare il mondo).
Il test che c'era su questo è stato riscritto, e con onestà dice che quella
parte adesso è Compose e va guardata sull'emulatore.

### Un backup di Monefy è un database, non un CSV

Il file `monefy_backup_...` è un **SQLite intero cifrato AES/ECB** con una
chiave fissa che sta dentro l'APK di Monefy. Non c'è niente di segreto da
scoprire: un'app che deve rileggere da sola i propri backup non può che
portarsi dietro il modo di aprirli.

Che fosse ECB si vede dai due file affiancati — 143376 byte cifrati contro
143360 in chiaro, cioè esattamente un blocco di padding in più, e blocchi
identici in chiaro danno blocchi identici cifrati, che su un file SQLite pieno
di zeri è evidentissimo.

La trappola vera è un'altra, ed è la regola 35: **con AES qualunque mucchio di
byte si «decifra» in qualcosa.** Il padding non torna quasi mai, ma quasi non è
mai — ogni tanto un file a caso passa, e quello che ne esce sono byte casuali
che finirebbero dritti dentro SQLite. Per questo si controlla la firma `SQLite
format 3` prima di restituire qualcosa, e il test prova cinquanta contenuti
diversi cifrati con un'altra chiave, non uno solo.

Il file decifrato va scritto da qualche parte, perché SQLite apre percorsi e non
array di byte. Va in `cacheDir` e si cancella in un `finally`: è la storia
finanziaria completa **in chiaro**, e lasciarne in giro una copia aperta sarebbe
disfare esattamente quello che Monefy aveva fatto cifrandola.

### Quello che resta fuori, e perché

- **I conti.** PiggySave non li ha. Le operazioni si fondono tutte insieme, e i
  saldi di partenza diventano — se l'utente spunta la casella — il saldo
  iniziale.
- **I trasferimenti fra conti.** Non sono né entrate né uscite: sono gli stessi
  soldi che cambiano tasca, e importarli conterebbe due volte dei soldi che non
  si sono mossi. Si contano e si dicono, però: chi ne aveva, altrimenti,
  conterebbe le righe e non tornerebbe.
- **Le valute diverse da quella base.** Monefy salva gli importi nella valuta
  del conto: 5000 su un conto in yen sono cinquanta yen. Importarli come euro
  non è un dato impreciso, è un numero che nessuno riconoscerebbe più. Si
  scartano e si dice quante.
- **Le ricorrenze.** Le operazioni che hanno già generato stanno in
  `transactions` e arrivano; la regola in sé no.

### Non è un ripristino, è un'importazione

Il file passa dallo stesso `importaOperazioni` del CSV, quindi si porta dietro
gratis la non-duplicazione della regola 17. È la differenza che conta rispetto a
«Ripristina un backup», che invece **sostituisce tutto**: qui le categorie e le
ricorrenze di PiggySave restano dove sono, e il file si può riprovare senza
paura.

La sola domanda che l'import non può decidere da solo è il saldo di partenza,
perché **sovrascrive** un valore che l'utente può aver messo a mano. Per poterla
fare bene il file si legge **prima** di chiedere: «159.000,00 €» è
un'informazione diversa da «il saldo dei conti». La casella parte spenta.

### Cosa ho visto davvero girare

Non solo compilato:

- la **migrazione 4→5** sopra il database vero dell'emulatore, che era in
  versione 4 con dei dati dentro: `user_version` passa a 5, le sei categorie
  esistenti restano `USCITA`, i sette movimenti ci sono ancora, logcat pulito;
- l'**import del backup vero**: 62 operazioni (11 entrate, 51 uscite), 0
  scartate, 9 categorie nuove col verso giusto;
- **la seconda importazione dello stesso file**: «0 operazioni aggiunte, 62 già
  presenti», e il database fermo dov'era;
- il **form di un accredito**, che adesso propone Depositi, Stipendio e
  Risparmi e nient'altro.

Le tre query SQL sono l'unica parte che nessun test JVM può coprire (regola 34).
Le ho provate **fuori dall'app**, con tre righe di Python su una copia del
backup, prima di scriverle in Kotlin: i numeri che ne uscivano sono gli stessi
che poi ha mostrato la finestra di conferma.

Due strade non le ho viste girare, e le scrivo qui invece di dire che è tutto
provato: l'allargamento a `ENTRAMBI` di una categoria usata da tutti e due i
versi (c'è il test unitario, ma nei dati veri il caso non capita) e
l'azzeramento della categoria quando si cambia verso dentro il form.

### E infatti c'era un errore, e l'ha trovato l'utente

Tutto quello scritto qui sopra era vero e il primo import era **sbagliato di
dieci volte**. La colonna di Monefy si chiama `amountCents` e non contiene
centesimi: contiene millesimi. Ci ho creduto sulla parola.

Niente ha dato errore, e non poteva darlo: 8300 è un numero perfettamente
valido, e una piadina da 83 euro è strana solo se sai cosa hai mangiato. Se n'è
accorto chi guardava l'elenco, non i test — e i test non avrebbero potuto,
perché erano scritti sulla stessa convinzione del codice.

C'era anche una **seconda** fonte che confermava lo sbaglio: `Currency.minorUnits`
per l'euro vale 2. Due indizi concordi e nessuno dei due utile, perché nessuno
dei due descrive come Monefy scrive i suoi numeri.

Quello che la prova l'ha data sono i dati veri **accanto al loro significato**.
Su 65 operazioni erano tutte e 65 divisibili per dieci, e le note hanno chiuso
il discorso: «Brawl pass» 7990, «Everhood 2» 17990, «Secret hitler» 12990.
Diviso mille fanno 7,99, 17,99 e 12,99. Diviso cento farebbero 79,90, 179,90 e
129,90 — e un listino che finisce tre volte di fila per «,90» non esiste.

Ne è nata la regola 37, che è la più semplice di tutte: prima di scrivere una
conversione su un formato altrui, prendere dieci righe vere e guardare se i
numeri hanno senso **come cose del mondo**. Un importo si controlla contro un
prezzo che si conosce.

### Il pulsante che serviva proprio in quel momento

Rimediare a un import sbagliato voleva dire cancellare 62 righe a mano. Sul
telefono vero, dove non c'è `adb`, non c'era altro modo — e questa è
esattamente la situazione in cui una funzione smette di essere una comodità.

«Cancella tutti i dati», ultima voce della scheda, con una conferma in rosso.

Era nato più timido — cancellava le sole operazioni e lasciava stare tutto il
resto — e alla prova è emerso perché non bastava: **un import andato storto non
lascia dentro solo delle righe**, lascia anche le categorie che ha creato, coi
loro nomi e le icone messe a caso. Cancellando solo le operazioni, «com'era
appena installata» semplicemente non era vero, e restava da fare a mano proprio
la parte noiosa.

Adesso porta via operazioni, ricorrenze e categorie, e **rimette le sei
categorie di partenza**. Quel passo non è un di più: senza, l'app resterebbe con
zero categorie e la prima spesa non si potrebbe registrare finché non se ne
fosse creata una. Il saldo iniziale torna a zero; il tema no, perché è una
preferenza su come si vede l'app e non un dato che ci si è messi dentro.

Le categorie di partenza esistevano già, ma solo come SQL dentro
`seminaCategorie()`. Ne è nata `categorieDiPartenza()`, che le espone come
entità vere partendo dalla **stessa lista**: due elenchi da tenere allineati
sarebbero stati un elenco di troppo, ed è esattamente il genere di cosa contro
cui esiste la regola 16.

L'ho usato per ripulire l'import sbagliato invece di passare da `adb`. Poi il
reimport con la conversione giusta — Bar 5,50, Piadina 8,30, Brawl pass 7,99 —
e il saldo di partenza che adesso propone 15.900,00 € invece di 159.000,00.

### Il numero fra parentesi

Sotto «Cerca aggiornamenti» c'era scritto «Versione 1.4 (4)». Il numero fra
parentesi è il `versionCode`, che conta per Android e non per chi legge: sono
due numeri che dicono la stessa cosa in due modi, e quello fra parentesi cresce
da solo a ogni release senza aggiungere niente a chi guarda la schermata. Via.

---

## Dove siamo adesso

L'app compila, **223 test verdi** (`.\gradlew test`), nessun crash nel logcat,
installata e funzionante sull'emulatore.

Quattro schermate: la principale (anello grande con le icone attorno, addebiti e
accrediti del mese al centro, categorie non ancora usate, due pulsanti, e il
pannello trascinabile con saldo, legenda ed elenco), le Impostazioni
(ingranaggio in alto a destra), la gestione delle Categorie e quella delle
operazioni Ricorrenti, entrambe dalle Impostazioni.

### Cosa si può fare nell'app

- Registrare un addebito o un accredito, con importo, categoria, nota e data
- Toccare l'icona di una categoria per aprire il form già impostato su quella
- Eliminare con lo swipe a sinistra, con "Annulla" per 4 secondi
- Vedere saldo, totale del mese e ripartizione per categoria
- Scegliere il tema fra chiaro, scuro e "come il sistema", e ritrovarlo al
  riavvio
- Creare una categoria, rinominarla, cambiarle icona (quarantatre fra cui
  scegliere) e colore, anche facendoselo con i cursori, ed eliminarla se non la
  usa nessuna operazione
- Creare operazioni ricorrenti (settimanali, mensili, annuali) che si registrano
  da sole alla scadenza; sospenderle e riattivarle senza perderle
- Tirare su il pannello per vedere saldo, ripartizione per categoria ed elenco
- Guardare le operazioni raggruppate per categoria, dalla più cara alla più
  piccola, e aprire la tendina di una per vedere da dove viene quel totale;
  con lo switch in alto a sinistra si torna allo storico in ordine di tempo
- Modificare un'operazione già registrata: scorrendo la riga a destra, oppure
  toccandola e scegliendo Modifica
- Toccare una riga per vedere data per esteso, nota e, se è nata da una
  ricorrenza, quale
- Guardare le spese di oggi, della settimana, del mese o dell'anno
- Tornare indietro nel tempo trascinando il cerchio, con i periodi vicini
  che si intravedono ai lati

- Correggere un'operazione anche nel verso: un addebito può diventare accredito
- Correggere una ricorrenza già creata, importo compreso: vale dalla prossima
  scadenza, e le operazioni già registrate restano come sono
- Dare una categoria anche a un'entrata: ogni categoria dice se si usa per le
  uscite, per le entrate o per entrambi, e il form propone solo quelle giuste
- Impostare un saldo iniziale, anche negativo: si somma al saldo e non compare
  fra le operazioni
- Esportare le operazioni in CSV e reimportarle, senza che i doppioni si
  raddoppino
- Salvare un backup completo (operazioni, categorie, ricorrenze) e ripristinarlo
- Importare un backup di Monefy, con le sue categorie e, se si vuole, il saldo
  di partenza dei conti
- Cancellare tutti i dati e ripartire come da installazione nuova: è il modo di
  rimediare a un import andato storto
- Cercare gli aggiornamenti e installarli senza passare dal Play Store

### Cosa NON si può ancora fare

- Riportare indietro la prossima scadenza di una ricorrenza (in avanti sì)
- Riordinare le categorie sull'anello (si accodano in fondo)
- Eliminare una categoria in uso, se non cancellando prima le sue operazioni
- Ritrovare le icone di Monefy: le categorie importate arrivano tutte con
  l'icona «•••» e un colore della tavolozza, da sistemare a mano

---

## Tabella di marcia

| | Fetta | Stato |
|---|---|---|
| 1 | Modello: categorie come dati, movimenti con verso | ✅ fatta |
| 2 | Grafico ad anello con le icone | ✅ fatta |
| 3 | Navigazione + Impostazioni, con tema chiaro/scuro/sistema | ✅ fatta |
| 4 | Gestione categorie: crea, rinomina, cambia icona e colore | ✅ fatta |
| 5 | Pannello trascinabile, cerchio più grande, addebiti e accrediti al centro | ✅ fatta |
| 6 | Operazioni ricorrenti | ✅ fatta |
| 7 | Modificare un'operazione, scheda di dettaglio, origine | ✅ fatta |
| 8 | Filtro per periodo, pannello laterale, barra centrata | ✅ fatta |
| 9 | Navigare fra i periodi passati | ✅ fatta |
| 10 | Rifiniture: animazioni, tipografia, stato vuoto | ← in corso |
| 11 | Portare i dati dentro e fuori: CSV, backup, aggiornamenti firmati | ✅ fatta |
| **12** | **Arrivare da Monefy: categorie anche per le entrate, saldo iniziale, import** | ✅ fatta |

Tutto quello che era stato deciso il 5 agosto è fatto: i periodi passati col loro
nome, il verso di un'operazione, la modifica di una ricorrenza e il «− 0,00 €».

La fetta 11 non ha una sua sessione qui dentro: il CSV, il backup completo e
l'aggiornamento automatico sono stati scritti senza passare dal diario. Il
codice c'è e le regole di `CLAUDE.md` (30-32) raccontano le trappole trovate
allora; qui manca il racconto, e non lo ricostruisco a posteriori per non
inventare motivi che nessuno ha avuto.

### Cosa resta della fetta 10

- **L'elenco nel pannello ignora il periodo.** È voluto, ma tornando a marzo si
  vede un anello di marzo sopra un elenco che parte da oggi. Va almeno pensato:
  è l'unico punto in cui due parti della stessa schermata parlano di due tempi
  diversi.
- Animazioni e tipografia, che non sono ancora state guardate con intenzione.

### Deciso di no, per ora

- **Riordinare le categorie.** Il campo `ordine` resta dov'è, si accodano in
  fondo.

### Cosa manca ancora, senza fretta

- Valuta e giorno di inizio del mese (utile se lo stipendio arriva il 27)
- **Mappare le icone di Monefy.** Il backup porta un numero d'icona suo
  (`categoryIcon`), che non ha corrispondenza con le nostre chiavi. Una tabella
  si può scrivere, ma sono un centinaio di voci e si sistemano in due minuti a
  mano: rimandato finché non lo chiede qualcuno.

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

**Una pista nuova, dal 3 agosto.** Uno screenshot preso 4 secondi dopo un avvio
a freddo ha mostrato l'app completamente vuota — saldo 0,00 €, "Nessuna
operazione", nemmeno la riga delle categorie inutilizzate — mentre il database
aveva regolarmente le sue 10 righe. Era il valore iniziale di `StatoConto`,
fotografato prima che Room emettesse.

Non spiega l'episodio originale, dove il database era stato controllato ed era
davvero più corto. Ma dice che **un'app che sembra vuota non è un'app che ha
perso i dati**, e che al primo avvio quella finestra esiste ed è visibile a
occhio nudo. Se ricapita: guardare il database prima di allarmarsi.

### Cose piccole rimandate

- Con molte categorie il cerchio diventerà affollato: con sei sta comodo, con
  dodici andrà ripensato. Da oggi se ne possono creare, quindi il caso è
  diventato raggiungibile: va provato mettendone una dozzina prima che capiti
  per caso.
- Le icone sul cerchio cambiano posizione a ogni spesa registrata, perché
  seguono le fette (e, da oggi, si allontanano fra loro quando servirebbe). Va sentito usando l'app qualche giorno; se dà fastidio, la
  versione a posizioni fisse è nel commit `1e462c7`.
- Con una ricorrenza mensile che parte il 29, 30 o 31, `plusMonths` la sposta al
  28 di febbraio e da lì in poi resta agganciata al 28, perché si riparte sempre
  dall'ultima data generata. È un compromesso accettato, non un bug scoperto: se
  desse fastidio, servirebbe salvare il giorno del mese voluto accanto alla
  scadenza.
- L'operazione generata da una ricorrenza è indistinguibile da una scritta a
  mano. Va bene finché sono poche; con molte, poter filtrare "solo le
  ricorrenti" diventerebbe utile.
- La riga "Non ancora usate questo mese" compare e scompare, quindi il grafico
  si sposta un po' in verticale.
- Il numero e la spessore delle linee di collegamento (`alpha 0.55`, `2.dp`) non
  sono ancora stati giudicati su uno schermo vero, solo su screenshot.

---

## Promemoria pratici

```powershell
. D:\Dev\env.ps1                 # sempre per primo: JDK, SDK, adb
.\gradlew test                   # 223 test JVM, pochi secondi
.\gradlew installDebug           # compila e installa
```

Per pubblicare una versione: alzare `versionCode` in `app/build.gradle.kts`,
poi `.\rilascia.ps1 -Note "..."`, che lascia in `build\rilascio\` l'APK firmato
e `aggiornamenti.json` da allegare **tutti e due** alla stessa release. I
dettagli e le ragioni stanno in `CLAUDE.md` (regole 30-32).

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

Per vedere il tema scelto, senza fidarsi di quello che si vede a schermo:

```powershell
adb shell run-as com.matteo.spese.debug cat files/datastore/impostazioni.preferences_pb
```

Due trappole nel fare screenshot da riga di comando:

- In PowerShell, `adb exec-out screencap -p > file.png` **corrompe il PNG**:
  la redirezione ci aggiunge una BOM e riscrive i byte. Conviene passare dal
  dispositivo: `adb shell screencap -p /sdcard/x.png` e poi `adb pull`.
- In Git Bash, `/sdcard/x.png` viene tradotto in un percorso Windows prima di
  arrivare ad adb, e `screencap` risponde stampando la sua guida. Serve
  `export MSYS_NO_PATHCONV=1`.
