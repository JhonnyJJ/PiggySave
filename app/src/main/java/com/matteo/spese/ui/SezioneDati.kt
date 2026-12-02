package com.matteo.spese.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.matteo.spese.R
import com.matteo.spese.data.EsitoImportazione
import com.matteo.spese.data.EsitoMonefy
import com.matteo.spese.data.formattaEuro
import com.matteo.spese.data.leggiBackupMonefy
import java.time.LocalDate

/**
 * Portare i dati fuori e riportarli dentro, dalle Impostazioni.
 *
 * Le voci sono divise in schede per **dove vanno**, non per verso: ogni
 * scheda e' una coppia che esce e rientra dallo stesso posto. Prima stavano
 * tutte in una scheda, prima le uscite e poi le entrate, e la voce per
 * rimettere dentro un backup stava a due righe da quella che lo salva, con un
 * nome che non la faceva riconoscere.
 *
 * Le due coppie si somigliano e non sono la stessa cosa: il CSV esce e rientra
 * **fondendosi** con quello che c'e', il backup esce e rientra **sostituendo**
 * tutto. I sottotitoli esistono per dirlo prima, non dopo. In fondo le due
 * voci che si usano una volta sola o quasi mai (l'arrivo da Monefy, la
 * cancellazione). Il backup c'era gia' stato ed era stato tolto (vedi
 * data/Backup.kt): e' tornato perche' il CSV perde icone, colori, conti e
 * ricorrenze, e chi cambia telefono se ne accorge troppo tardi.
 *
 * **Il file non lo apre ne' questo composable ne' il ViewModel.** Qui si apre
 * il selettore di sistema, che restituisce un `Uri`; da quello si ricavano una
 * funzione che legge e una che scrive, e sono quelle a essere passate al
 * ViewModel. Cosi' il ViewModel resta senza niente di Android dentro e
 * provabile sulla JVM (vedi DatiViewModel), e l'app non deve chiedere il
 * permesso di leggere tutta la memoria del telefono per salvare un file: il
 * selettore le da' accesso a quel file soltanto.
 */
@Composable
fun SezioneDati(
    snackbar: SnackbarHostState,
    modifier: Modifier = Modifier,
    vm: DatiViewModel = viewModel(factory = DatiViewModel.Factory)
) {
    val contesto = LocalContext.current
    val esito by vm.esito.collectAsStateWithLifecycle()
    val inCorso = esito == EsitoDati.InCorso

    // stringResource e' @Composable: va letta qui, nel corpo, perche' dentro le
    // callback dei selettori e delle coroutine non si puo' chiamare (regola 6).
    val erroreFile = stringResource(R.string.dati_file_non_accessibile)

    // Una domanda che sopravvive alla rotazione, non un booleano che sparisce
    // portandosi via la domanda mentre il telefono gira.
    var daSvuotare by rememberSaveable { mutableStateOf(false) }

    // Il backup scelto, in attesa di conferma. rememberSaveable per la stessa
    // ragione di daSvuotare: un Uri e' Parcelable, e ruotando il telefono con
    // la domanda aperta resterebbe la domanda senza piu' sapere su quale file.
    var daRipristinare by rememberSaveable { mutableStateOf<Uri?>(null) }

    val esportaCsv = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(TIPO_CSV)
    ) { uri ->
        // null = l'utente ha chiuso il selettore senza scegliere. Non e' un
        // errore e non va raccontato: ha gia' visto lui cos'e' successo.
        if (uri != null) vm.salvaCsv { testo -> contesto.scrivi(uri, testo, erroreFile) }
    }

    val salvaBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(TIPO_JSON)
    ) { uri ->
        if (uri != null) {
            vm.salvaBackup(
                scrivi = { testo -> contesto.scrivi(uri, testo, erroreFile) },
                // In una callback, non mentre si disegna: regola 3 rispettata.
                adesso = System.currentTimeMillis()
            )
        }
    }

    val scegliBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        // Qui non si ripristina ancora niente: si tiene da parte il file e si
        // chiede. La domanda arriva DOPO la scelta, cosi' la vede solo chi e'
        // arrivato davvero fino in fondo, e non chi ha toccato la voce per
        // vedere cosa fa.
        daRipristinare = uri
    }

    val importaCsv = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) vm.caricaCsv { contesto.leggi(uri, erroreFile) }
    }

    val importaMonefy = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vm.leggiMonefy {
                // cacheDir e non filesDir: il file decifrato e' la storia
                // finanziaria completa in chiaro, e la cache e' il posto che il
                // sistema puo' svuotare da solo se qualcosa andasse storto
                // prima che facciamo in tempo a cancellarlo noi.
                leggiBackupMonefy(
                    cifrato = contesto.leggiByte(uri, erroreFile),
                    cartellaTemporanea = contesto.cacheDir
                )
            }
        }
    }

    val messaggio = messaggioDi(esito)
    // Un avviso da leggere fino in fondo, non un resoconto da intravedere:
    // resta di piu' e si chiude a mano. In quattro secondi una frase che
    // chiede di controllare un saldo non la finisce nessuno.
    val conAvviso = (esito as? EsitoDati.Importato)?.esito?.contiSenzaSaldo?.isNotEmpty() == true
    LaunchedEffect(messaggio) {
        if (messaggio == null) return@LaunchedEffect
        // Regola 8: senza, i messaggi si accodano e si finisce per leggere il
        // resoconto di un'operazione mentre se ne guarda un'altra.
        snackbar.currentSnackbarData?.dismiss()
        snackbar.showSnackbar(
            message = messaggio,
            withDismissAction = conAvviso,
            duration = if (conAvviso) SnackbarDuration.Long else SnackbarDuration.Short
        )
        // Solo adesso: showSnackbar torna quando il messaggio se n'e' andato.
        // Azzerandolo subito, il messaggio verrebbe tolto nell'istante in cui
        // compare, perche' cambierebbe la chiave di questo LaunchedEffect.
        vm.esitoVisto()
    }

    // Quattro schede invece di una sola con sei voci. In una scheda unica le
    // voci erano in fila senza dire chi andava con chi, e "Ripristina da un
    // altro telefono" non si riconosceva come la voce per rimettere dentro un
    // backup di PiggySave. Ora ogni scheda e' una coppia che va e torna dallo
    // stesso posto, e il suo titolo dice quale.
    Column(modifier, verticalArrangement = Arrangement.spacedBy(24.dp)) {
        // Il backup per primo: e' l'unico che porta via tutto, ed e' quello
        // che serve il giorno in cui si cambia telefono. Il CSV no: perde i
        // conti e il loro saldo iniziale.
        GruppoDati(stringResource(R.string.dati_gruppo_backup)) {
            VoceImpostazioni(
                icona = Icons.Default.Save,
                titolo = stringResource(R.string.impostazioni_backup),
                sottotitolo = stringResource(R.string.impostazioni_backup_sotto),
                abilitata = !inCorso,
                onClick = { salvaBackup.launch(vm.nomeFile("json", LocalDate.now())) }
            )
            HorizontalDivider()
            VoceImpostazioni(
                icona = Icons.Default.SettingsBackupRestore,
                titolo = stringResource(R.string.impostazioni_ripristina),
                sottotitolo = stringResource(R.string.impostazioni_ripristina_sotto),
                abilitata = !inCorso,
                onClick = { scegliBackup.launch(QUALUNQUE_FILE) }
            )
        }

        GruppoDati(stringResource(R.string.dati_gruppo_csv)) {
            // Le due frecce guardano dal punto di vista del telefono, non
            // dell'app: esportare manda un file FUORI di qui, importare lo tira
            // dentro. E' il verso opposto a quello che verrebbe da pensare
            // stando dalla parte dell'app, ed e' proprio invertendo quel punto
            // di vista che erano finite al contrario.
            VoceImpostazioni(
                icona = Icons.Default.FileUpload,
                titolo = stringResource(R.string.impostazioni_esporta_csv),
                sottotitolo = stringResource(R.string.impostazioni_esporta_csv_sotto),
                abilitata = !inCorso,
                // LocalDate.now() qui va bene: siamo in una callback, non nel
                // corpo del composable. La regola 3 vieta di leggere l'orologio
                // mentre si disegna, non quando si tocca.
                onClick = { esportaCsv.launch(vm.nomeFile("csv", LocalDate.now())) }
            )
            HorizontalDivider()
            VoceImpostazioni(
                icona = Icons.Default.FileDownload,
                titolo = stringResource(R.string.impostazioni_importa_csv),
                sottotitolo = stringResource(R.string.impostazioni_importa_csv_sotto),
                abilitata = !inCorso,
                onClick = { importaCsv.launch(QUALUNQUE_FILE) }
            )
        }

        // Una scheda per una voce sola, e non in coda al CSV: e' un altro
        // mondo (un file cifrato di un'altra app) e si usa una volta sola, il
        // giorno in cui si arriva da Monefy.
        GruppoDati(stringResource(R.string.dati_gruppo_altre_app)) {
            VoceImpostazioni(
                icona = Icons.Default.SwapHoriz,
                titolo = stringResource(R.string.impostazioni_monefy),
                sottotitolo = stringResource(R.string.impostazioni_monefy_sotto),
                abilitata = !inCorso,
                onClick = { importaMonefy.launch(QUALUNQUE_FILE) }
            )
        }

        // Ultima, e da sola: e' la sola voce che toglie qualcosa senza
        // rimetterci niente. Chi scorre distratto la incontra dopo aver
        // superato tutte le altre, e non sta in una scheda dove la si potrebbe
        // scambiare per la sorella di una voce innocua.
        GruppoDati(titolo = null) {
            VoceImpostazioni(
                icona = Icons.Default.DeleteSweep,
                titolo = stringResource(R.string.impostazioni_svuota),
                sottotitolo = stringResource(R.string.impostazioni_svuota_sotto),
                abilitata = !inCorso,
                onClick = { daSvuotare = true }
            )
        }

        // Un file di duemila righe non e' istantaneo, e senza niente che si
        // muova sembra che il tocco non sia arrivato. Sta in fondo e non sopra:
        // comparendo sopra spingerebbe giu' le righe proprio mentre il dito e'
        // ancora li'.
        if (inCorso) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }

    val monefy by vm.anteprimaMonefy.collectAsStateWithLifecycle()
    monefy?.let { letto ->
        DomandaMonefy(
            letto = letto,
            onAnnulla = vm::anteprimaMonefyScartata,
            onImporta = { conSaldo ->
                vm.confermaMonefy(conSaldo)
            }
        )
    }

    if (daSvuotare) {
        AlertDialog(
            onDismissRequest = { daSvuotare = false },
            title = { Text(stringResource(R.string.svuota_conferma_titolo)) },
            text = { Text(stringResource(R.string.svuota_conferma_messaggio)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        daSvuotare = false
                        vm.cancellaTuttiIDati()
                    },
                    // Rosso: e' l'unica azione dell'app che toglie tutto in un
                    // colpo, e il colore lo dice prima che il dito arrivi.
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(stringResource(R.string.svuota_conferma_azione))
                }
            },
            dismissButton = {
                TextButton(onClick = { daSvuotare = false }) {
                    Text(stringResource(R.string.azione_annulla))
                }
            }
        )
    }

    val backup = daRipristinare
    if (backup != null) {
        AlertDialog(
            onDismissRequest = { daRipristinare = null },
            title = { Text(stringResource(R.string.ripristino_conferma_titolo)) },
            text = { Text(stringResource(R.string.ripristino_conferma_messaggio)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        daRipristinare = null
                        vm.ripristinaBackup { contesto.leggi(backup, erroreFile) }
                    },
                    // Rosso come "Cancella tutto": prima di rimettere il
                    // backup, toglie tutto quello che c'e'.
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(stringResource(R.string.ripristino_conferma_azione))
                }
            },
            dismissButton = {
                TextButton(onClick = { daRipristinare = null }) {
                    Text(stringResource(R.string.azione_annulla))
                }
            }
        )
    }

}

/**
 * Una scheda della sezione dati, con il suo titolo sopra.
 *
 * `titolo` null e' per la scheda che non ne ha bisogno: "Cancella tutti i
 * dati" si spiega da sola, e un titolo come "Pericolo" la farebbe sembrare
 * piu' importante delle altre.
 */
@Composable
private fun GruppoDati(titolo: String?, voci: @Composable () -> Unit) {
    Column {
        if (titolo != null) {
            Text(
                titolo,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
            Column { voci() }
        }
    }
}

/** Il tipo che il selettore propone salvando. */
private const val TIPO_CSV = "text/csv"
private const val TIPO_JSON = "application/json"

/**
 * Che file far scegliere aprendo: tutti.
 *
 * Filtrare sarebbe piu' pulito e non funzionerebbe. Lo stesso CSV arriva
 * dichiarato come `text/csv`, `text/comma-separated-values`,
 * `application/vnd.ms-excel` o `application/octet-stream` a seconda di chi lo
 * ha scritto e di dove sta, e un filtro fa sparire dal selettore proprio il
 * file che l'utente vede con i suoi occhi nella cartella. Meglio lasciar
 * scegliere qualunque cosa e dirlo dopo se non si legge: e' il motivo per cui
 * `importaCsv`, `leggiBackup` e `decifraMonefy` non lanciano mai.
 */
private val QUALUNQUE_FILE = arrayOf("*/*")

/**
 * Scrive un testo nel file che il selettore ha restituito.
 *
 * Modalita' **"wt"**, non "w": "w" scrive dall'inizio ma non accorcia il file,
 * quindi riscrivendo sopra un'esportazione piu' lunga resterebbe attaccata in
 * coda la fine di quella vecchia. Il CSV finirebbe con delle righe che non
 * appartengono a nessuno, e il backup sarebbe un JSON rotto proprio nel file
 * che serve a rimettere le cose a posto.
 * La "t" sta per truncate.
 */
private fun Context.scrivi(uri: Uri, testo: String, seNonSiApre: String) {
    // In UTF-8: gli accenti nelle note e nei nomi delle categorie sono la
    // normalita' in italiano, e la codifica di sistema su Windows non li scrive
    // negli stessi byte.
    val flusso = contentResolver.openOutputStream(uri, "wt") ?: error(seNonSiApre)
    flusso.use { it.write(testo.toByteArray()) }
}

/**
 * Il messaggio non e' un testo scritto qui a caso: `error()` lancia, e chi
 * chiama (DatiViewModel.lavora) trasforma qualunque eccezione nel resoconto che
 * l'utente legge. Per questo la frase arriva da fuori, gia' letta da
 * strings.xml nel corpo del composable (regola 6).
 */
private fun Context.leggi(uri: Uri, seNonSiApre: String): String {
    val flusso = contentResolver.openInputStream(uri) ?: error(seNonSiApre)
    return flusso.use { it.readBytes().decodeToString() }
}

/**
 * Come sopra, ma senza trasformare i byte in testo.
 *
 * Un backup di Monefy e' cifrato: passarlo da `decodeToString()` sostituirebbe
 * ogni byte che non e' UTF-8 valido con il carattere di sostituzione, cioe'
 * quasi tutti, e il file arriverebbe qui irrimediabilmente diverso da com'era.
 */
private fun Context.leggiByte(uri: Uri, seNonSiApre: String): ByteArray {
    val flusso = contentResolver.openInputStream(uri) ?: error(seNonSiApre)
    return flusso.use { it.readBytes() }
}

/**
 * Cosa c'e' nel file, e la sola domanda che l'import non puo' decidere da solo.
 *
 * Le operazioni si fondono e basta: reimportare due volte lo stesso backup non
 * raddoppia niente (regola 17), quindi non c'e' niente da chiedere. Il saldo
 * iniziale invece **sovrascrive** un valore che l'utente puo' aver messo a mano,
 * e per un'app di soldi cambiare un saldo senza chiedere e' la cosa peggiore
 * che si possa fare: chi lo rilegge non ha modo di sapere perche' e' diverso.
 */
@Composable
private fun DomandaMonefy(
    letto: EsitoMonefy.Letto,
    onAnnulla: () -> Unit,
    onImporta: (conSaldoIniziale: Boolean) -> Unit
) {
    // Parte spento: aggiungere e' un'azione, sovrascrivere il saldo un'altra.
    var conSaldo by rememberSaveable { mutableStateOf(false) }
    val quante = letto.lettura.righe.size

    AlertDialog(
        onDismissRequest = onAnnulla,
        title = { Text(stringResource(R.string.monefy_titolo)) },
        text = {
            Column {
                Text(pluralStringResource(R.plurals.monefy_trovate, quante, quante))

                if (letto.lettura.scartate.isNotEmpty()) {
                    val scartate = letto.lettura.scartate.size
                    Spacer(Modifier.height(8.dp))
                    Text(
                        pluralStringResource(R.plurals.dati_scartate, scartate, scartate),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (letto.saldoInizialeCentesimi != 0L) {
                    Spacer(Modifier.height(16.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            // Il tocco vale su tutta la riga e non solo sulla
                            // casella, che da sola e' un bersaglio scomodo.
                            .toggleable(
                                value = conSaldo,
                                role = Role.Checkbox,
                                onValueChange = { conSaldo = it }
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // onCheckedChange = null: il tocco lo gestisce gia' la
                        // riga, e due bersagli sovrapposti confonderebbero un
                        // lettore di schermo.
                        Checkbox(checked = conSaldo, onCheckedChange = null)
                        Text(
                            stringResource(
                                R.string.monefy_saldo_iniziale,
                                letto.saldoInizialeCentesimi.formattaEuro()
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = quante > 0,
                onClick = { onImporta(conSaldo) }
            ) {
                Text(stringResource(R.string.monefy_azione_importa))
            }
        },
        dismissButton = {
            TextButton(onClick = onAnnulla) {
                Text(stringResource(R.string.azione_annulla))
            }
        }
    )
}

/**
 * Com'e' andata, in una frase.
 *
 * Sta qui e non nel ViewModel perche' e' testo, e il testo sta in strings.xml:
 * un ViewModel che leggesse le risorse avrebbe bisogno di un Context, cioe'
 * proprio della cosa che tenerlo fuori dalla UI serve a evitare.
 */
@Composable
private fun messaggioDi(esito: EsitoDati?): String? = when (esito) {
    null, EsitoDati.InCorso -> null
    is EsitoDati.Esportato ->
        pluralStringResource(R.plurals.dati_esportate, esito.quante, esito.quante)
    is EsitoDati.Importato -> riassuntoImport(esito.esito)
    is EsitoDati.Svuotato ->
        pluralStringResource(R.plurals.dati_svuotato, esito.quante, esito.quante)
    is EsitoDati.Ripristinato ->
        pluralStringResource(R.plurals.dati_ripristinato, esito.movimenti, esito.movimenti)
    EsitoDati.FileNonValido -> stringResource(R.string.dati_non_valido)
    EsitoDati.BackupNonValido -> stringResource(R.string.dati_backup_non_valido)
    EsitoDati.VersioneTroppoNuova -> stringResource(R.string.dati_versione_nuova)
    is EsitoDati.Fallito -> stringResource(R.string.dati_fallito, esito.messaggio)
}

/**
 * "12 operazioni aggiunte, 3 gia' presenti, 2 categorie nuove".
 *
 * Le aggiunte si dicono sempre, anche zero: reimportando lo stesso file due
 * volte la risposta giusta e' "0 aggiunte, 40 gia' presenti", e un messaggio
 * che tacesse lo zero sembrerebbe che non sia successo niente. Il resto compare
 * solo se c'e' qualcosa da dire, altrimenti ogni import finirebbe con una fila
 * di zeri da leggere.
 */
@Composable
private fun riassuntoImport(esito: EsitoImportazione): String {
    val parti = buildList {
        add(pluralStringResource(R.plurals.dati_importate, esito.aggiunte, esito.aggiunte))
        if (esito.saltate > 0) {
            add(pluralStringResource(R.plurals.dati_saltate, esito.saltate, esito.saltate))
        }
        if (esito.categorieCreate.isNotEmpty()) {
            val quante = esito.categorieCreate.size
            add(pluralStringResource(R.plurals.dati_categorie_create, quante, quante))
        }
        // Va detto anche se e' una sola: e' l'unica cosa che un import cambia a
        // dei dati che c'erano gia', e tacerla vorrebbe dire modificare in
        // silenzio una categoria che l'utente aveva impostato a mano.
        if (esito.categorieAllargate.isNotEmpty()) {
            val quante = esito.categorieAllargate.size
            add(pluralStringResource(R.plurals.dati_categorie_allargate, quante, quante))
        }
        // Come le categorie: un conto comparso da solo nel selettore in cima,
        // senza che nessuno l'abbia detto, sembrerebbe un errore.
        if (esito.contiCreati.isNotEmpty()) {
            val quanti = esito.contiCreati.size
            add(pluralStringResource(R.plurals.dati_conti_creati, quanti, quanti))
        }
        // Subito dopo, e non in fondo: e' il seguito della frase sui conti
        // nuovi. Un saldo sbagliato non da' errori e non si nota finche' non
        // lo si confronta con la banca, quindi va detto qui o non lo dira'
        // nessuno.
        if (esito.contiSenzaSaldo.isNotEmpty()) {
            val quanti = esito.contiSenzaSaldo.size
            add(pluralStringResource(R.plurals.dati_conti_senza_saldo, quanti, quanti))
        }
        if (esito.scartate.isNotEmpty()) {
            val quante = esito.scartate.size
            add(pluralStringResource(R.plurals.dati_scartate, quante, quante))
        }
    }
    return parti.joinToString(", ")
}
