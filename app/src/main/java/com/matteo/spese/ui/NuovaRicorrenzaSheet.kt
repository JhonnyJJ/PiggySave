package com.matteo.spese.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import com.matteo.spese.data.Frequenza
import com.matteo.spese.data.Ricorrenza
import com.matteo.spese.data.Tipo
import com.matteo.spese.data.giornoDalCalendario
import com.matteo.spese.data.perIlCalendario
import com.matteo.spese.data.parseImportoInCentesimi
import com.matteo.spese.data.perIlCampoImporto
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val formatoData = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ITALY)

/**
 * Quanto indietro puo' partire una ricorrenza.
 *
 * La prima scadenza puo' stare nel passato, ed e' voluto: serve a inserire un
 * affitto che si paga gia' da qualche mese. Ma ogni scadenza arretrata diventa
 * un'operazione vera appena si salva, quindi lasciare scegliere il 2019
 * significherebbe generare settanta addebiti con un tocco. Un anno e' il limite
 * oltre il quale la cosa smette di essere un recupero e diventa un incidente.
 */
private const val MESI_INDIETRO = 12L

/**
 * Il form di una ricorrenza, per crearne una o correggerne una esistente.
 *
 * La modifica prima non c'era, perche' la domanda "cambiare l'importo vale da
 * adesso o anche per i mesi gia' generati?" non era stata sciolta. Ora lo e':
 * vale **da adesso**. Le operazioni gia' registrate non sono una previsione,
 * sono soldi che si sono mossi, e riscriverle cambierebbe mesi gia' chiusi.
 *
 * Da questo discende l'unico vincolo del form: la prossima scadenza si puo'
 * spostare in avanti, mai indietro. Portarla indietro rimetterebbe "da fare"
 * delle scadenze gia' registrate, e alla prima passata del generatore
 * comparirebbero dei doppioni.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NuovaRicorrenzaSheet(
    categorie: List<Categoria>,
    /**
     * Che giorno e'. Arriva dallo stato e non da `LocalDate.now()` qui dentro:
     * vedi la regola 3. Serve alla data di partenza, al limite all'indietro e
     * all'avviso sulle scadenze arretrate.
     */
    oggi: LocalDate,
    /** La regola da correggere, oppure null per crearne una nuova. */
    esistente: Ricorrenza? = null,
    /** Come nel form delle operazioni: con uno solo, la scelta non compare. */
    conti: List<Conto> = emptyList(),
    onChiudi: () -> Unit,
    onSalva: (
        centesimi: Long,
        tipo: Tipo,
        categoriaId: Long?,
        nota: String,
        frequenza: Frequenza,
        primaScadenza: LocalDate,
        contoId: Long
    ) -> Unit
) {
    val statoSheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scuro = sfondoScuro()

    // Come nel form delle operazioni, la chiave sull'id fa ripartire i campi
    // quando si apre una regola diversa invece di lasciarli su quella di prima.
    var importo by rememberSaveable(esistente?.id) {
        mutableStateOf(esistente?.importoCentesimi?.perIlCampoImporto() ?: "")
    }
    var nota by rememberSaveable(esistente?.id) { mutableStateOf(esistente?.nota ?: "") }
    var uscita by rememberSaveable(esistente?.id) {
        mutableStateOf(esistente?.tipo != Tipo.ENTRATA)
    }
    var categoriaId by rememberSaveable(esistente?.id) {
        mutableStateOf(esistente?.categoriaId)
    }
    var frequenza by rememberSaveable(esistente?.id) {
        mutableStateOf(esistente?.frequenza ?: Frequenza.MENSILE)
    }
    var giorno by rememberSaveable(esistente?.id) {
        mutableStateOf(esistente?.prossimoGiorno ?: oggi.toEpochDay())
    }
    // Una regola nuova parte dal primo conto in uso, cioe' di solito il
    // principale: e' li' che arrivano lo stipendio e partono gli addebiti
    // fissi, molto piu' spesso che dal portafoglio.
    var contoId by rememberSaveable(esistente?.id) {
        mutableStateOf(esistente?.contoId ?: conti.firstOrNull()?.id ?: ID_CONTO_PRINCIPALE)
    }
    var calendarioAperto by rememberSaveable { mutableStateOf(false) }

    // Il primo giorno scegliibile. Creando si puo' tornare indietro fino a un
    // anno per recuperare un affitto che si paga da qualche mese; correggendo
    // non si puo' andare prima della scadenza gia' raggiunta, o si
    // rigenererebbero operazioni gia' registrate.
    val giornoMinimo = remember(esistente?.id, oggi) {
        esistente?.let { LocalDate.ofEpochDay(it.prossimoGiorno) }
            ?: oggi.minusMonths(MESI_INDIETRO)
    }

    val scadenza = remember(giorno) { LocalDate.ofEpochDay(giorno) }
    val categoriaScelta = categoriaId ?: categorie.firstOrNull()?.id

    val centesimi = parseImportoInCentesimi(importo)

    // Come nel form delle operazioni: l'importo buono in una variabile sola,
    // invece di un booleano piu' un `centesimi!!` al momento di salvare.
    val importoDaSalvare = centesimi?.takeIf { it > 0 }
    val puoSalvare = importoDaSalvare != null

    ModalBottomSheet(onDismissRequest = onChiudi, sheetState = statoSheet) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                stringResource(
                    if (esistente != null) R.string.modifica_ricorrenza
                    else R.string.nuova_ricorrenza
                ),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(20.dp))

            // Il verso si sceglie qui e non con due pulsanti diversi come nella
            // schermata principale: li' sono l'azione, qui e' un campo del form.
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = uscita,
                    onClick = { uscita = true },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                ) { Text(stringResource(R.string.azione_addebito)) }
                SegmentedButton(
                    selected = !uscita,
                    onClick = { uscita = false },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                ) { Text(stringResource(R.string.azione_accredito)) }
            }

            Spacer(Modifier.height(16.dp))

            OutlinedTextField(
                value = importo,
                onValueChange = { importo = it },
                label = { Text(stringResource(R.string.campo_importo)) },
                suffix = { Text(stringResource(R.string.simbolo_euro)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = importo.isNotBlank() && centesimi == null,
                supportingText = {
                    if (importo.isNotBlank() && centesimi == null) {
                        Text(stringResource(R.string.importo_non_valido))
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            if (uscita) {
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

            if (conti.size > 1) {
                SceltaConto(conti = conti, scelto = contoId, onScelta = { contoId = it })
            }

            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.campo_frequenza),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Frequenza.entries.forEach { f ->
                    FilterChip(
                        selected = frequenza == f,
                        onClick = { frequenza = f },
                        label = { Text(stringResource(etichettaDi(f))) }
                    )
                }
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
                Text(
                    stringResource(
                        if (esistente != null) R.string.prossima_scadenza
                        else R.string.prima_scadenza,
                        scadenza.format(formatoData)
                    )
                )
            }

            // Avvisa prima di salvare, non dopo: con una data passata il saldo
            // cambia nell'istante in cui si preme, e senza spiegazione
            // sembrerebbe un errore dell'app.
            if (scadenza.isBefore(oggi)) {
                Text(
                    stringResource(R.string.avviso_scadenze_arretrate),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            Spacer(Modifier.height(12.dp))

            Button(
                onClick = {
                    importoDaSalvare?.let { valore ->
                        onSalva(
                            valore,
                            if (uscita) Tipo.USCITA else Tipo.ENTRATA,
                            if (uscita) categoriaScelta else null,
                            nota,
                            frequenza,
                            scadenza,
                            contoId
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
            // Qui non c'e' la trappola del form delle operazioni: una
            // ricorrenza salva il giorno come epochDay, non come istante,
            // quindi non c'e' nessuna mezzanotte locale in mezzo. Le due
            // sponde erano gia' tutte e due UTC; ora hanno anche un nome.
            initialSelectedDateMillis = scadenza.perIlCalendario()
        )

        DatePickerDialog(
            onDismissRequest = { calendarioAperto = false },
            confirmButton = {
                TextButton(onClick = {
                    statoCalendario.selectedDateMillis?.let { scelto ->
                        val giornoScelto = scelto.giornoDalCalendario()
                        // Il limite all'indietro e' qui e non nel DatePicker:
                        // selectableDates nasconde le date, ma il campanello
                        // d'allarme serve anche a chi digita.
                        giorno = maxOf(giornoScelto, giornoMinimo).toEpochDay()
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
