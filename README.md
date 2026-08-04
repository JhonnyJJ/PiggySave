# PiggySave

App Android per tenere traccia delle spese personali.
Kotlin + Jetpack Compose + Room, dati salvati solo sul telefono, nessuna rete.

La schermata principale è un anello colorato con le categorie attorno: si sceglie
il periodo da guardare (giorno, settimana, mese, anno), si scorre indietro nel
tempo trascinando il cerchio, e da un pannello che si tira su dal basso arrivano
saldo, ripartizione ed elenco delle operazioni.

## Come compilarla

```powershell
. D:\Dev\env.ps1              # attiva JDK, SDK e adb
cd D:\Dev\progetti\spese

.\gradlew test                # 117 test JVM, pochi secondi, nessun dispositivo
.\gradlew assembleDebug       # produce app\build\outputs\apk\debug\app-debug.apk
.\gradlew installDebug        # compila e installa sul dispositivo collegato
```

In debug il pacchetto è `com.matteo.spese.debug`, **non** `com.matteo.spese`:
c'è un `applicationIdSuffix` perché la versione di sviluppo e quella "vera"
possano stare installate insieme. Sbagliarlo fa fallire ogni comando `adb`.

L'app si chiama PiggySave, ma dentro resta `com.matteo.spese`: il nome visibile
(`app_name`) e l'identità dell'app per Android (`applicationId`) sono due cose
separate, e vanno tenute separate. Cambiare il secondo farebbe vedere al telefono
**un'app diversa**: l'aggiornamento non si aggancia a quella installata e i dati
restano nella vecchia. Per lo stesso motivo il package Kotlin, la cartella del
progetto e gli stili `Theme.Spese` non sono stati toccati: sono identificatori,
non testi.

## Com'è fatta dentro

```
app/src/main/java/com/matteo/spese/
├── MainActivity.kt              punto di ingresso, monta Compose
│
├── data/                        il modello e il database. Non conosce la UI.
│   ├── Movimento.kt             la tabella delle operazioni + l'enum Tipo
│   ├── MovimentoDao.kt
│   ├── Categoria.kt             nome, icona, colore, ordine: sono dati, non codice
│   ├── CategoriaDao.kt
│   ├── Ricorrenza.kt            lo stampo da cui nascono le operazioni + Frequenza
│   ├── RicorrenzaDao.kt
│   ├── GeneratoreRicorrenze.kt  registra le scadenze arretrate, una volta sola
│   ├── AppDatabase.kt           configurazione di Room, migrazioni, categorie iniziali
│   ├── Denaro.kt                conversioni centesimi <-> testo
│   ├── Giorni.kt                mezzanotte locale <-> mezzanotte UTC del calendario
│   ├── Orologio.kt              che giorno è, e lo ridice a mezzanotte
│   ├── Periodo.kt               giorno / settimana / mese / anno, e come ci si sposta
│   └── Impostazioni.kt          la preferenza del tema, su DataStore
│
└── ui/                          tutto ciò che si vede
    ├── AppSpese.kt              navigazione: le altre schermate entrano da destra
    ├── SpeseScreen.kt           la principale: anello, pannello, swipe
    ├── GraficoCategorie.kt      l'anello e le icone in orbita
    ├── SpeseViewModel.kt        StatoConto: tutto già calcolato per la schermata
    ├── AvvioViewModel.kt        ciò che va fatto una volta sola all'apertura
    ├── NuovoMovimentoSheet.kt   il form, sia per creare sia per modificare
    ├── DettaglioMovimentoSheet.kt  cosa c'è dietro una riga, e cosa farci
    ├── CategorieScreen.kt + CategorieViewModel.kt + ModificaCategoriaSheet.kt
    ├── RicorrenzeScreen.kt + RicorrenzeViewModel.kt + NuovaRicorrenzaSheet.kt
    ├── ImpostazioniScreen.kt + ImpostazioniViewModel.kt
    ├── Categorie.kt             colori delle categorie e come si adattano al tema
    ├── Icone.kt                 il catalogo delle 43 icone, per chiave
    └── theme/Theme.kt           palette Material 3
```

Il flusso dei dati è a senso unico:

```
Room (DB)  --Flow-->  ViewModel  --StateFlow-->  Compose
     ^                                              |
     +---------------- azioni utente ---------------+
```

Quando scrivi nel database, Room riemette la lista aggiornata, il ViewModel
ricalcola i totali e Compose ridisegna solo le parti cambiate. Non esiste da
nessuna parte un "aggiorna la lista": succede da solo. Se ti ritrovi a volerne
uno, hai rotto lo schema.

## Scelte fatte, e perché

**Gli importi sono `Long` in centesimi, non `Double` in euro.** In virgola
mobile `0.1 + 0.2` fa `0.30000000000000004`; su un'app di soldi questo produce
totali sbagliati di qualche centesimo, impossibili da spiegare all'utente. Le
conversioni stanno tutte in `data/Denaro.kt` e passano da `BigDecimal`.

**L'importo di un movimento è sempre positivo: il verso lo dice `Tipo`.**
Salvare le uscite come numeri negativi renderebbe il saldo una somma secca, ma
un segno sbagliato passerebbe inosservato, mentre un `Tipo` sbagliato salta
all'occhio leggendo il codice.

**Il layer `data` non importa niente da Compose.** Nemmeno `R.string`. Le
categorie salvano il colore come `Int` ARGB e l'icona come stringa (`"bicchiere"`),
mai un `R.drawable`: quelli sono numeri rigenerati a ogni build, e dopo un
aggiornamento l'utente si ritroverebbe icone a caso sulle proprie categorie. La
traduzione da chiave a disegno sta in `ui/Icone.kt`.

**Il `ViewModel` si fa passare il DAO, non se lo apre da solo.** È ciò che rende
possibili i test: girano sulla JVM in un istante, con un DAO finto in memoria,
senza telefono acceso. Chi costruisce l'oggetto vero è la `Factory` nel
`companion object`, unico punto del layer `ui` che conosce Room.

**La UI disegna, non calcola.** Nessun `groupBy`, `sumOf` o `sortedBy` nel corpo
di un composable: il corpo rigira a ogni ricomposizione, anche decine di volte al
secondo. Tutto quello che serve alla schermata è già pronto dentro `StatoConto`,
che il ViewModel ricalcola solo quando cambiano i dati.

**Le ricorrenze sono idempotenti per costruzione.** `prossimaData` avanza dentro
la stessa transazione che inserisce l'operazione, quindi una scadenza appena
generata per il database non è più scaduta. Il rischio non era che non
funzionassero, era che funzionassero due volte — e un doppione non si nota il
giorno stesso, si nota fra tre mesi davanti a un saldo che non torna.

**I testi visibili stanno in `res/values/strings.xml`.** Non nel codice: così si
possono tradurre aggiungendo una cartella `values-xx/`, senza toccare Kotlin.

**Lo schema del DB viene esportato in `app/schemas/`.** Il database è alla
versione 4, con tre migrazioni scritte (`1→2`, `2→3`, `3→4`). Cambiare un campo
di un'entità senza migrazione fa crashare l'app all'avvio e perde i dati già
inseriti.

## I test

Stanno in `app/src/test/`, girano sulla JVM, si lanciano con `.\gradlew test`.

| File | Cosa copre |
|---|---|
| `DenaroTest` | la logica pura delle conversioni, casi limite compresi |
| `PeriodoTest` | i confini dei periodi e gli spostamenti avanti/indietro |
| `GeneratoreRicorrenzeTest` | il più importante: l'unico posto che scrive senza che nessuno tocchi niente |
| `SpeseViewModelTest` | lo stato della schermata, con un DAO finto in memoria |
| `RicorrenzeViewModelTest` | correggere una regola vale da adesso, non sui mesi già generati |
| `CategorieViewModelTest` | categorie, e le invarianti fra elenchi che il compilatore non vede |
| `GraficoCategorieTest` | le icone che si allontanano quando si accavallano, e restano nel riquadro |
| `GiorniTest` | mezzanotte locale contro mezzanotte UTC, coi fusi scritti a mano |
| `ImpostazioniTest` | DataStore vero, puntato a una cartella temporanea |

## Da leggere prima di scrivere codice

- **`CLAUDE.md`** — le regole del progetto. Non sono consigli generici: sono
  errori realmente commessi qui dentro e poi corretti, ognuno con il motivo per
  cui è facile rifarlo.
- **`DIARIO.md`** — cosa è stato fatto e perché, dove siamo rimasti, la tabella
  di marcia e le questioni ancora aperte.

Una in particolare vale anche per chi legge solo questo file: **compilare non
basta e i test non bastano.** Diversi difetti di questo progetto — la coda degli
snackbar, l'orologio bianco su fondo bianco, la riga che restava scostata dopo
uno swipe — non li avrebbe visti nessun test. Sono emersi solo accendendo l'app
e guardandola.
