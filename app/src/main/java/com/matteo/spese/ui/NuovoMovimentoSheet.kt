package com.matteo.spese.ui

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.matteo.spese.R
import com.matteo.spese.data.Categoria
import com.matteo.spese.data.Conto
import com.matteo.spese.data.ID_CONTO_PRINCIPALE
import com.matteo.spese.data.Movimento
import com.matteo.spese.data.Tipo
import com.matteo.spese.data.aMezzanotteLocale
import com.matteo.spese.data.giornoDalCalendario
import com.matteo.spese.data.giornoLocale
import com.matteo.spese.data.perIlCalendario
import com.matteo.spese.data.parseImportoInCentesimi
import com.matteo.spese.data.perIlCampoImporto
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val formatoData = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ITALY)

/**
 * Il form di un'operazione, uguale per entrate e uscite salvo due dettagli: il
 * titolo e la scelta della categoria, che per un'entrata non ha senso.
 *
 * Lo stesso form serve a crearne una e a modificarne una esistente. `esistente`
 * null vuol dire "nuova"; altrimenti i campi partono dai suoi valori. Un form
 * solo invece di due quasi identici: se domani si aggiunge un campo, si aggiunge
 * una volta sola.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NuovoMovimentoSheet(
    tipo: Tipo,
    /**
     * I due elenchi fra cui scegliere, gia' divisi per verso dallo stato.
     *
     * Sono due parametri e non uno filtrato da chi chiama perche' il verso si
     * cambia **qui dentro**, col pulsante Addebito/Accredito: chi ci ha aperti
     * non sa su quale dei due si finira'. Filtrarli nel corpo del composable
     * sarebbe la strada piu' corta e la piu' sbagliata (regola 3).
     */
    categoriePerUscita: List<Categoria>,
    categoriePerEntrata: List<Categoria>,
    /**
     * Che giorno e'. Arriva dallo stato e non da `LocalDate.now()` qui dentro:
     * vedi la regola 3. Decide la data di partenza di un'operazione nuova e
     * fin dove arriva il calendario, che non deve lasciar scegliere il futuro.
     */
    oggi: LocalDate,
    /** Gia' scelta quando il form lo apre un'icona del grafico. */
    categoriaIniziale: Long? = null,
    /** L'operazione da modificare, oppure null per crearne una nuova. */
    esistente: Movimento? = null,
    /**
     * I conti fra cui scegliere, gia' pronti (vedi `contiPerIlForm`). Con uno
     * solo la scelta non compare.
     */
    conti: List<Conto> = emptyList(),
    /** Il conto proposto per un'operazione nuova; in modifica vale il suo. */
    contoIniziale: Long = ID_CONTO_PRINCIPALE,
    onChiudi: () -> Unit,
    onSalva: (
        centesimi: Long,
        tipo: Tipo,
        categoriaId: Long?,
        nota: String,
        data: Long,
        contoId: Long,
        contoDestinazioneId: Long?
    ) -> Unit
) {
    val statoSheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scuro = sfondoScuro()

    // Un trasferimento resta un trasferimento: non si trasforma in un addebito
    // dal selettore del verso, ne' viceversa. Sono due forme diverse (uno ha
    // due conti e nessuna categoria, l'altro il contrario), e passare dall'una
    // all'altra lascerebbe per strada meta' dei campi.
    val trasferimento = tipo == Tipo.TRASFERIMENTO

    // Il verso e' modificabile, quindi e' stato e non piu' solo il parametro.
    // La chiave comprende `tipo` perche' aprendo il form su un'operazione
    // diversa deve ripartire dal verso di quella, non da quello lasciato prima.
    var isUscita by rememberSaveable(esistente?.id, tipo) {
        mutableStateOf(tipo == Tipo.USCITA)
    }

    // rememberSaveable e non remember: se ruoti il telefono col form aperto,
    // quello che hai gia' digitato non va perso. La chiave sull'id fa ripartire
    // i campi quando si apre un'operazione diversa, invece di lasciarli su
    // quella di prima.
    var importo by rememberSaveable(esistente?.id) {
        mutableStateOf(esistente?.importoCentesimi?.perIlCampoImporto() ?: "")
    }
    var nota by rememberSaveable(esistente?.id) { mutableStateOf(esistente?.nota ?: "") }
    var categoriaId by rememberSaveable(esistente?.id) {
        mutableStateOf(esistente?.categoriaId ?: categoriaIniziale)
    }
    var dataMillis by rememberSaveable(esistente?.id) {
        // Mezzanotte di oggi, non "adesso": la data di un'operazione e' un
        // giorno, e portarsi dietro l'ora la farebbe cadere nel giorno
        // sbagliato appena la si confronta passando da un altro fuso.
        mutableStateOf(esistente?.data ?: oggi.aMezzanotteLocale())
    }
    var contoId by rememberSaveable(esistente?.id) {
        mutableStateOf(esistente?.contoId ?: contoIniziale)
    }
    // Per un trasferimento nuovo, il primo conto diverso da quello di
    // partenza: e' sempre una scelta valida, e con due conti soli e' anche
    // l'unica.
    var destinazioneId by rememberSaveable(esistente?.id) {
        mutableStateOf(
            esistente?.contoDestinazioneId
                ?: conti.firstOrNull { it.id != (esistente?.contoId ?: contoIniziale) }?.id
        )
    }
    var calendarioAperto by rememberSaveable { mutableStateOf(false) }

    val categorie = if (isUscita) categoriePerUscita else categoriePerEntrata

    // Cambiando verso la categoria scelta puo' non esistere piu' da questo lato:
    // "Stipendio" non e' una scelta valida per un addebito. Senza questo, il
    // form terrebbe l'id di prima — invisibile, perche' nessun chip risulta
    // selezionato — e salverebbe un'operazione agganciata a una categoria che
    // il suo stesso selettore non mostra.
    //
    // LaunchedEffect e non un controllo nel corpo: il corpo non e' il posto in
    // cui cambiare il mondo (regola 4), e qui si sta scrivendo su uno stato.
    LaunchedEffect(isUscita, categoriePerUscita, categoriePerEntrata) {
        if (categoriaId != null && categorie.none { it.id == categoriaId }) {
            categoriaId = null
        }
    }

    // La prima categoria e' preselezionata, ma solo finche' l'utente non tocca
    // nulla: cosi' salvare un'uscita al volo resta questione di due gesti.
    val categoriaScelta = categoriaId ?: categorie.firstOrNull()?.id

    val centesimi = parseImportoInCentesimi(importo)

    // L'importo buono, o null se non c'e'. Tenerlo in una variabile sola invece
    // di un booleano piu' un `centesimi!!` al momento di salvare: il `!!` era
    // corretto — il pulsante e' spento quando l'importo manca — ma affidava la
    // garanzia a una riga lontana, e sarebbe bastato spostare `enabled` per
    // trasformarlo in un crash.
    val importoDaSalvare = centesimi?.takeIf { it > 0 }
    val puoSalvare = importoDaSalvare != null &&
        (!trasferimento || (destinazioneId != null && destinazioneId != contoId))

    val dataScelta = remember(dataMillis) { dataMillis.giornoLocale() }

    ModalBottomSheet(onDismissRequest = onChiudi, sheetState = statoSheet) {
        Column(
            Modifier
                .fillMaxWidth()
                // Da quando c'e' anche la fila dei conti, su uno schermo
                // piccolo o con i caratteri ingranditi Salva puo' finire sotto
                // il bordo. Il foglio si trascina, ma non scorre da solo.
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                stringResource(
                    when {
                        esistente != null -> R.string.modifica_operazione
                        trasferimento -> R.string.nuovo_trasferimento
                        isUscita -> R.string.nuovo_addebito
                        else -> R.string.nuovo_accredito
                    }
                ),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(20.dp))

            // Il verso si sceglie solo in modifica. Creando, lo si e' appena
            // detto col pulsante Addebito o Accredito, e rifarlo chiedere sarebbe
            // un campo in piu' sulla strada piu' battuta; ma su un'operazione
            // gia' registrata questo e' l'unico posto in cui si puo' correggere.
            if (trasferimento) {
                // Una riga che dice cos'e': "trasferimento" da solo non dice
                // perche' non c'e' una categoria, ne' che il totale non cambia.
                Text(
                    stringResource(R.string.trasferimento_spiegazione),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
            }

            if (esistente != null && !trasferimento) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = isUscita,
                        onClick = { isUscita = true },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) { Text(stringResource(R.string.azione_addebito)) }
                    SegmentedButton(
                        selected = !isUscita,
                        onClick = { isUscita = false },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) { Text(stringResource(R.string.azione_accredito)) }
                }
                Spacer(Modifier.height(16.dp))
            }

            OutlinedTextField(
                value = importo,
                onValueChange = { importo = it },
                label = { Text(stringResource(R.string.campo_importo)) },
                suffix = { Text(stringResource(R.string.simbolo_euro)) },
                singleLine = true,
                // Fa comparire il tastierino numerico invece della tastiera intera.
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = importo.isNotBlank() && centesimi == null,
                supportingText = {
                    if (importo.isNotBlank() && centesimi == null) {
                        Text(stringResource(R.string.importo_non_valido))
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            // Il selettore compare per tutti e due i versi, ma sparisce se da
            // questo lato non c'e' ancora niente da scegliere: un'installazione
            // nuova non ha categorie di entrata, e un'intestazione "Categoria"
            // seguita dal vuoto sembrerebbe un pezzo di schermata rotto.
            if (categorie.isNotEmpty() && !trasferimento) {
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.campo_categoria),
                    style = MaterialTheme.typography.labelLarge
                )
                Spacer(Modifier.height(8.dp))

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    categorie.forEach { c ->
                        FilterChip(
                            selected = categoriaScelta == c.id,
                            onClick = { categoriaId = c.id },
                            label = { Text(c.nome) },
                            leadingIcon = {
                                Icon(
                                    iconaDi(c.icona),
                                    contentDescription = null,
                                    tint = c.coloreSu(scuro),
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = c.coloreSu(scuro).copy(alpha = 0.20f)
                            )
                        )
                    }
                }
            }

            // Dopo la categoria e non prima: la strada piu' battuta e' importo,
            // categoria, Salva, e il conto proposto e' quasi sempre gia' quello
            // giusto. Sta comunque sopra la nota, perche' e' un dato dei soldi e
            // la nota no.
            if (trasferimento) {
                // Scegliendo come partenza il conto che era l'arrivo, i due si
                // scambiano invece di coincidere: e' quasi sempre quello che si
                // voleva ("no, era al contrario"), e un trasferimento da un
                // conto a se stesso non esiste.
                SceltaConto(
                    conti = conti,
                    scelto = contoId,
                    onScelta = { nuovo ->
                        if (nuovo == destinazioneId) destinazioneId = contoId
                        contoId = nuovo
                    },
                    etichetta = R.string.campo_conto_da
                )
                SceltaConto(
                    conti = conti,
                    scelto = destinazioneId ?: -1L,
                    onScelta = { nuovo ->
                        if (nuovo == contoId) contoId = destinazioneId ?: contoId
                        destinazioneId = nuovo
                    },
                    etichetta = R.string.campo_conto_a
                )
            } else if (conti.size > 1) {
                SceltaConto(conti = conti, scelto = contoId, onScelta = { contoId = it })
            }

            Spacer(Modifier.height(16.dp))

            OutlinedTextField(
                value = nota,
                onValueChange = { nota = it },
                label = { Text(stringResource(R.string.campo_nota)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(12.dp))

            TextButton(onClick = { calendarioAperto = true }) {
                Text(stringResource(R.string.data_scelta, dataScelta.format(formatoData)))
            }

            Spacer(Modifier.height(12.dp))

            Button(
                onClick = {
                    importoDaSalvare?.let { valore ->
                        onSalva(
                            valore,
                            when {
                                trasferimento -> Tipo.TRASFERIMENTO
                                isUscita -> Tipo.USCITA
                                else -> Tipo.ENTRATA
                            },
                            // Anche per un'entrata, adesso. Resta null quando da
                            // questo lato non c'e' nessuna categoria fra cui
                            // scegliere, che e' il caso di chi non ne ha ancora
                            // create per le entrate.
                            if (trasferimento) null else categoriaScelta,
                            nota,
                            dataMillis,
                            contoId,
                            if (trasferimento) destinazioneId else null
                        )
                    }
                },
                enabled = puoSalvare,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.azione_salva))
            }
        }
    }

    if (calendarioAperto) {
        val statoCalendario = rememberDatePickerState(
            // perIlCalendario() e non dataMillis: quello e' mezzanotte LOCALE,
            // e il DatePicker legge i millisecondi come mezzanotte UTC. Passarlo
            // cosi' com'e' costa un giorno in tutti i fusi a est di Greenwich —
            // il campo diceva "5 agosto" e il calendario apriva sul 4. Vedi
            // data/Giorni.kt.
            initialSelectedDateMillis = dataScelta.perIlCalendario(),
            // Nessuno registra movimenti futuri: le date successive a oggi
            // restano visibili ma non selezionabili.
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    !utcTimeMillis.giornoDalCalendario().isAfter(oggi)

                override fun isSelectableYear(year: Int): Boolean =
                    year <= oggi.year
            }
        )

        DatePickerDialog(
            onDismissRequest = { calendarioAperto = false },
            confirmButton = {
                TextButton(onClick = {
                    statoCalendario.selectedDateMillis?.let { scelto ->
                        // Dal calendario (UTC) al giorno, e dal giorno a come si
                        // salva (mezzanotte locale). Le due sponde di Giorni.kt.
                        dataMillis = scelto.giornoDalCalendario().aMezzanotteLocale()
                    }
                    calendarioAperto = false
                }) { Text(stringResource(R.string.azione_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { calendarioAperto = false }) {
                    Text(stringResource(R.string.azione_annulla))
                }
            }
        ) {
            DatePicker(state = statoCalendario)
        }
    }
}
