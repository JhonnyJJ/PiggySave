# Idee da aggiungere

Non è un piano e non è un impegno: è la lista di cosa manca, in ordine di
quanto rende rispetto a quanto costa, con scritto accanto **perché** e **cosa
va deciso prima di cominciare**. Le decisioni aperte sono la parte che conta:
sono quelle che, prese di fretta a metà implementazione, si pagano dopo.

---

## 1. Il confronto col periodo precedente

Nelle statistiche: *«−12% rispetto a luglio»*, *«38 € in più in Spesa»*.

**Perché:** «278,10 €» non dice se è tanto. Un numero da solo non si giudica, si
giudica solo rispetto a qualcosa, e l'unico qualcosa che l'app conosce già è il
periodo prima.

**Perché costa poco:** i numeri ci sono già. `StatoConto.viste` contiene sempre
il periodo precedente **con i suoi totali calcolati**, perché servono a
disegnare l'anello sbiadito di fianco nel carosello. Oggi quel totale viene
calcolato e buttato via.

**Da decidere:** le statistiche non esistono ancora. Servirebbe un posto dove
mettere questa e le prossime — sotto la legenda nel pannello, o una schermata
sua nel pannello laterale. Fin quando è una riga sola la legenda basta; al
terzo numero serve un posto vero, e la legenda stessa probabilmente si
trasferisce lì.

**Attenzione al primo periodo:** non ha un precedente, e «−100% rispetto a un
mese in cui non c'era l'app» sarebbe una bugia. Nessun confronto è la risposta
giusta, non zero.

---

## 2. La ricerca nell'elenco

Un campo che filtra su nota e categoria, col totale delle righe trovate in cima.

**Perché:** adesso l'elenco è corto e si scorre. Fra un anno sono duemila righe
e *«quanto ho speso dal dentista a marzo?»* non ha risposta. È una mancanza che
non si sente il primo mese e non si recupera più al terzo anno: i dati ci sono
ma non sono raggiungibili.

**Da decidere:** se la ricerca segue il filtro del periodo o lo ignora. Secondo
me lo ignora — si cerca proprio quello che non si sa dove sia — ma allora il
totale mostrato in cima non è più quello del periodo, e va detto a schermo.

---

## 3. Leggere i messaggi della banca

Le spese si registrano da sole leggendo l'SMS o la notifica della banca
(«Acquisto di 30,00 EUR presso …»), invece di riscriverle a mano.

**Perché:** è la cosa che toglie più attrito di tutte. Il momento in cui
un'app di spese si abbandona non è quando manca una funzione, è la sera in cui
non hai voglia di battere tre numeri.

### Le due strade non sono la stessa cosa

- **SMS** — si legge **all'indietro**. Con `READ_SMS` si interroga
  `content://sms/inbox` quando l'app si apre e si guardano i messaggi arrivati
  dall'ultima volta. È esattamente «quando la apri legge la chat della banca».
  Non serve nessun servizio che gira, non serve che l'app fosse installata
  quando il messaggio è arrivato.
- **Notifiche push** — si leggono **solo in diretta**. Un
  `NotificationListenerService` (permesso speciale, si concede a mano da
  Impostazioni → Accesso alle notifiche) riceve le notifiche mentre arrivano;
  `getActiveNotifications()` dà solo quelle ancora visibili nella tenda. Quelle
  già scartate non si recuperano più. Quindi qui l'app **deve** avere un pezzo
  che gira in sottofondo e mette da parte, e «legge quando la apri» diventa
  «mostra quando la apri quello che ha raccolto nel frattempo».

Farei **prima l'SMS**: si prova sull'emulatore in un secondo
(`adb emu sms send 4242 "Acquisto di 30,00 EUR presso BAR SPORT"`), non chiede
niente all'utente se non un permesso normale, e soprattutto il pezzo difficile —
capire il testo — è lo stesso per tutte e due.

### Il pezzo difficile è capire il testo, ed è anche l'unico provabile

Il riconoscimento va scritto come **funzione pura** in `data/`, sulla falsariga
di `Interscambio.kt`: `(mittente, testo, quando) -> RigaImportata?`, niente
Android dentro, e un test con i messaggi veri delle banche copiati dentro. Il
`NotificationListenerService` e il lettore di SMS stanno fuori e la chiamano.
È l'unico modo di poter provare venti formati diversi senza un telefono in mano.

Le forme da riconoscere sono poche e stabili: importo con virgola o punto, la
valuta prima o dopo, il negozio dopo «presso»/«c/o», la data che a volte c'è e
a volte è quella del messaggio.

### Le tre cose che vanno decise prima di scrivere una riga

1. **Non si scrive niente da soli.** I messaggi si trasformano in *proposte* che
   l'utente conferma con un tocco, non in operazioni. Un riconoscimento
   sbagliato scrive un importo sbagliato senza che nessuno abbia toccato
   niente, e un numero falso che compare da sé è peggio di un numero mancante:
   te ne accorgi tre mesi dopo davanti a un saldo che non torna. La categoria
   poi non è nel messaggio, e indovinarla dal nome del negozio andrebbe storto
   abbastanza spesso da essere fastidioso — si impara dalle conferme
   precedenti, e la prima volta la sceglie l'utente.
2. **Idempotenza per costruzione (regola 17, terza strada).** Le ricorrenze
   scrivono da sole, l'import scrive in blocco, questo scrive quando arriva un
   messaggio: in tutti e tre i casi il guasto non è che non funzioni, è che
   funzioni **due volte**. Serve una chiave stabile per messaggio già visto
   (id dell'SMS, o `sbn.key` più l'istante) salvata **nella stessa transazione**
   che registra l'operazione.
3. **Lo stesso acquisto arriva due volte**, come SMS *e* come push. Qui però
   il lavoro è già fatto: `chiaveDiConfronto` in `Interscambio.kt` riconosce due
   operazioni uguali per giorno, verso, importo, categoria e nota. Le proposte
   vanno fatte passare di lì, come le righe di un CSV.

**Costo:** è la più ambiziosa della lista. Permesso, lettore, riconoscitore,
schermata delle proposte, e una migrazione per la tabella dei messaggi già
visti (regola 9). Ma si può fare a pezzi: il riconoscitore con i suoi test da
solo non serve a niente e non rompe niente, e si scrive in una sera.

**Nota:** un'app che legge SMS o notifiche non passerebbe le regole del Play
Store senza essere un'app di messaggistica. Non ci riguarda finché
l'installazione è la nostra, ma è il motivo per cui questa funzione, nelle app
di spese che si scaricano, o non c'è o è fatta con l'accesso bancario vero.

---

## 4. Il backup automatico

Riscrivere lo stesso file di backup ogni tanto, da solo, nella cartella scelta
una volta.

**Perché:** un backup che devi ricordarti di fare è un backup che non hai.
L'app tiene tutto e solo sul telefono, quindi l'unico guasto che perde davvero
i dati è il telefono perso — cioè esattamente il caso in cui non hai fatto il
backup ieri.

**Da fare:** `takePersistableUriPermission` sulla cartella quando l'utente la
sceglie (il permesso del selettore vale per un file solo e per una volta sola),
e un lavoro periodico che riscrive sempre lo stesso nome. Il formato e la
scrittura ci sono già: manca solo quello che ci gira attorno.

**Da decidere:** un file solo riscritto ogni volta, o uno per data? Uno solo è
più semplice e non riempie la cartella, ma se il database si corrompe il backup
buono viene sovrascritto da uno rotto. Terrei le ultime tre copie a rotazione.

---

## 5. Il budget per categoria

**Perché:** è la differenza fra un registro e uno strumento. Sapere di aver
speso 120 € in Spesa non dice niente; sapere che ne avevi messi da parte 200
sì. L'anello diventerebbe leggibile in un colpo d'occhio — quanto manca invece
di quanto è andato.

**Costo:** il più alto della lista. Entità nuova, migrazione (regola 9), e una
decisione di modello che non è banale.

**Da decidere prima:** un budget è mensile, ma il filtro dei periodi ha quattro
scale. Cosa mostra guardando «Oggi»? E «2026»? Le risposte sensate sono due
(rapportare il budget al periodo, oppure mostrarlo solo sul mese) e sono
diverse abbastanza da cambiare la struttura dei dati. Va scelta prima.

---

## 6. Il saldo di partenza

Un valore in `Impostazioni` che si somma al saldo.

**Perché:** oggi il saldo è `movimenti.sumOf { conSegno() }`, cioè parte da zero
il giorno dell'installazione. Chi ha 1.200 € sul conto, per vedere un saldo
giusto, deve registrare un'entrata finta da 1.200 €: e da quel momento se la
ritrova per sempre dentro il totale degli accrediti di quel mese, che diventa
falso.

**Costo:** piccolo. Sta in DataStore, quindi niente migrazione.

---

## Cose che non farei

- **Conti multipli** (contante, carta, conto). Aggiunge una dimensione a *ogni*
  schermata e a ogni filtro, per un guadagno che su un'app personale è dubbio.
- **Le foto degli scontrini.** Fanno crescere il backup di ordini di grandezza
  e trasformano l'app in un archivio di immagini con dei numeri attaccati.
- **La sincronizzazione cloud.** «Dati solo sul telefono, nessuna rete» è un
  pezzo del progetto, non una limitazione da togliere. Il backup automatico
  risolve il problema vero (perdere tutto) senza rinnegarla.

---

## Sul codice, non sulle funzioni

Non esiste `app/src/androidTest`: niente test strumentati. Con la regola
«prima di dire che una cosa è fatta, accendere l'app» si tiene, ma due difetti
già visti — la percentuale che sfonda il cerchietto, il cerchio che si sposta
quando compare la riga delle categorie non usate — un test di Compose li
vedrebbe in mezzo secondo, mentre a occhio si vedono solo sapendo dove guardare.
