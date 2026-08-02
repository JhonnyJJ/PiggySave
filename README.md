# Spese

App Android per tenere traccia delle spese personali.
Kotlin + Jetpack Compose + Room, dati salvati solo sul telefono.

## Come compilarla

```powershell
. D:\Dev\env.ps1              # attiva JDK, SDK e adb
cd D:\Dev\progetti\spese

.\gradlew assembleDebug       # produce app\build\outputs\apk\debug\app-debug.apk
.\gradlew installDebug        # compila e installa sul dispositivo collegato
```

## Com'è fatta dentro

```
app/src/main/java/com/matteo/spese/
├── MainActivity.kt           punto di ingresso, monta Compose
├── data/                     il modello e il database. Non conosce la UI.
│   ├── Spesa.kt              la tabella + l'enum Categoria
│   ├── SpesaDao.kt           le query SQL
│   ├── AppDatabase.kt        configurazione di Room
│   └── Denaro.kt             conversioni centesimi <-> testo
└── ui/                       tutto ciò che si vede
    ├── SpeseViewModel.kt     stato della schermata + calcolo dei totali
    ├── SpeseScreen.kt        lista, riepilogo del mese, swipe per eliminare
    ├── AggiungiSpesaSheet.kt il form di inserimento
    ├── Categorie.kt          colore ed etichetta di ogni categoria
    └── theme/Theme.kt        palette Material 3
```

Il flusso dei dati è a senso unico:

```
Room (DB)  --Flow-->  ViewModel  --StateFlow-->  Compose
     ^                                              |
     +---------------- azioni utente ---------------+
```

Quando scrivi nel database, Room riemette la lista aggiornata, il ViewModel
ricalcola i totali e Compose ridisegna solo le parti cambiate. Non esiste da
nessuna parte un "aggiorna la lista": succede da solo.

## Scelte fatte, e perché

**Gli importi sono `Long` in centesimi, non `Double` in euro.** In virgola
mobile `0.1 + 0.2` fa `0.30000000000000004`; su un'app di soldi questo produce
totali sbagliati di qualche centesimo, impossibili da spiegare all'utente.

**Il layer `data` non importa niente da Compose.** Il colore e il nome visibile
delle categorie stanno in `ui/Categorie.kt`, non dentro l'enum: nell'enum ci
sono solo i nomi tecnici, quelli che finiscono scritti nel database. Così il
modello dati resta riutilizzabile (test, widget, export su file) senza
trascinarsi dietro la UI.

**Il `ViewModel` si fa passare il DAO, non se lo apre da solo.** È ciò che rende
possibile `SpeseViewModelTest`: girano sulla JVM in un istante, con un DAO finto
in memoria, senza telefono acceso. Chi costruisce l'oggetto vero è la `Factory`
dentro `SpeseViewModel`, unico punto del layer `ui` che conosce Room.

**I testi visibili stanno in `res/values/strings.xml`.** Non nel codice: così si
possono tradurre aggiungendo una cartella `values-xx/`, senza toccare Kotlin.

**Lo schema del DB viene esportato in `app/schemas/`.** Serve quando cambierai
la struttura delle tabelle: consente di scrivere una migrazione invece di
cancellare i dati già inseriti dall'utente.

## Idee per continuare

- Modifica di una spesa esistente (ora si può solo creare ed eliminare)
- Filtro per mese, con navigazione tra i mesi passati
- Budget mensile con avviso al superamento
- Export in CSV
- Spese ricorrenti (affitto, abbonamenti)
