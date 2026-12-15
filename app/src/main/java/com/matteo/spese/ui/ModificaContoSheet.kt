package com.matteo.spese.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.matteo.spese.R
import com.matteo.spese.data.formattaEuro
import com.matteo.spese.data.parseImportoInCentesimi
import com.matteo.spese.data.perIlCampoImporto
import kotlin.math.abs

/**
 * Il form di un conto, per crearlo e per modificarlo, come ModificaCategoriaSheet.
 *
 * Dentro c'e' anche il saldo iniziale, che prima aveva una finestra sua nelle
 * impostazioni: adesso ogni conto ha il suo, e il posto naturale in cui
 * cambiarlo e' accanto al nome del conto a cui appartiene.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModificaContoSheet(
    voce: VoceConto?,
    altre: List<VoceConto>,
    colorePerNuovo: Int,
    onChiudi: () -> Unit,
    onSalva: (nome: String, icona: String, coloreArgb: Int, saldoIniziale: Long) -> Unit,
    onArchivia: (Boolean) -> Unit,
    onElimina: () -> Unit,
    /** Il saldo che c'e' davvero sul conto. Vedi ContiViewModel.sistemaSaldo. */
    onSistemaSaldo: (saldoVero: Long) -> Unit
) {
    // La finestra del saldo vero, aperta sopra il form.
    var sistemando by rememberSaveable(voce?.conto?.id) { mutableStateOf(false) }

    val statoSheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scuro = sfondoScuro()
    val conto = voce?.conto

    var nome by rememberSaveable(conto?.id) { mutableStateOf(conto?.nome ?: "") }
    var icona by rememberSaveable(conto?.id) { mutableStateOf(conto?.icona ?: ICONA_CONTO_NUOVO) }
    var colore by rememberSaveable(conto?.id) { mutableStateOf(conto?.coloreArgb ?: colorePerNuovo) }

    // Il segno vive in un booleano e il campo porta sempre un numero senza
    // segno, come nella finestra del saldo iniziale che c'era prima. Due
    // pulsanti e non un meno da digitare perche' quali tasti mostri il
    // tastierino lo decide la tastiera installata: su alcune il meno non c'e',
    // e un conto in rosso non si potrebbe scrivere. abs() e non il valore
    // com'e', o riaprendo un conto in rosso il campo direbbe "-100" e il
    // pulsante pure, e salvando si otterrebbero cento euro in positivo.
    var testoSaldo by rememberSaveable(conto?.id) {
        // Vuoto per un conto nuovo e non "0,00": da un campo vuoto si comincia
        // a scrivere, uno con dentro gli zeri va prima cancellato.
        mutableStateOf(conto?.let { abs(it.saldoInizialeCentesimi).perIlCampoImporto() } ?: "")
    }
    var inRosso by rememberSaveable(conto?.id) {
        mutableStateOf((conto?.saldoInizialeCentesimi ?: 0L) < 0)
    }

    // Regola 15, due volte. Un nome vuoto spegne Salva e non dice niente; solo
    // un nome gia' usato merita un messaggio. Per il saldo, vuoto vuol dire
    // zero: e' il caso normale di un conto nuovo, e costringere a scrivere "0"
    // sarebbe un passaggio in piu' per niente. Solo un testo scritto e
    // illeggibile diventa rosso.
    val vuoto = nome.isBlank()
    val nomeOccupato = !vuoto && !altre.nomeContoLibero(nome, sePropria = conto?.id)
    val saldo = if (testoSaldo.isBlank()) 0L else parseImportoInCentesimi(testoSaldo)
    val saldoIlleggibile = saldo == null
    val puoSalvare = !vuoto && !nomeOccupato && saldo != null

    ModalBottomSheet(onDismissRequest = onChiudi, sheetState = statoSheet) {
        Column(
            Modifier
                .fillMaxWidth()
                // Come per le categorie: con icone, colori e il saldo, su uno
                // schermo piccolo Salva finirebbe sotto il bordo.
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                stringResource(if (conto == null) R.string.nuovo_conto else R.string.modifica_conto),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(20.dp))

            OutlinedTextField(
                value = nome,
                onValueChange = { nome = it },
                label = { Text(stringResource(R.string.campo_nome_categoria)) },
                singleLine = true,
                isError = nomeOccupato,
                supportingText = {
                    if (nomeOccupato) Text(stringResource(R.string.nome_conto_gia_usato))
                },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.campo_saldo_iniziale),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.saldo_iniziale_spiegazione),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))

            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !inRosso,
                    onClick = { inRosso = false },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                ) {
                    Text(stringResource(R.string.saldo_in_positivo))
                }
                SegmentedButton(
                    selected = inRosso,
                    onClick = { inRosso = true },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                ) {
                    Text(stringResource(R.string.saldo_in_rosso))
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = testoSaldo,
                onValueChange = { testoSaldo = it },
                label = { Text(stringResource(R.string.campo_importo)) },
                suffix = { Text(stringResource(R.string.simbolo_euro)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = saldoIlleggibile,
                supportingText = {
                    if (saldoIlleggibile) Text(stringResource(R.string.importo_non_valido))
                },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.campo_icona), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            SceltaIcona(icona = icona, colore = colore, scuro = scuro, onIcona = { icona = it })

            Spacer(Modifier.height(20.dp))
            Text(stringResource(R.string.campo_colore), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            SceltaColore(colore = colore, scuro = scuro, onColore = { colore = it }, chiave = conto?.id)

            Spacer(Modifier.height(24.dp))
            Button(
                onClick = {
                    if (saldo != null) onSalva(nome, icona, colore, if (inRosso) -saldo else saldo)
                },
                enabled = puoSalvare,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.azione_salva))
            }

            if (voce != null) {
                // Fra le azioni e non accanto al saldo iniziale, anche se
                // parlano tutti e due di saldo: il saldo iniziale e' un campo
                // del form, che si salva con il resto; questa e' una cosa che
                // succede subito e lascia una riga fra le operazioni.
                Spacer(Modifier.height(8.dp))
                AzioneSecondaria(
                    icona = ICONA_RETTIFICA,
                    testo = stringResource(R.string.azione_sistema_saldo),
                    onClick = { sistemando = true }
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.sistema_saldo_sotto, voce.saldoCentesimi.formattaEuro()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                AzioniConto(voce = voce, onArchivia = onArchivia, onElimina = onElimina)
            }
        }
    }

    if (sistemando && voce != null) {
        SistemaSaldo(
            saldoSecondoLApp = voce.saldoCentesimi,
            onAnnulla = { sistemando = false },
            onConferma = { saldoVero ->
                sistemando = false
                onSistemaSaldo(saldoVero)
            }
        )
    }
}

/**
 * Archiviare ed eliminare, o il motivo per cui non si puo'.
 *
 * Come per le categorie, un pulsante spento non dice perche' e' spento: dove
 * un'azione non e' permessa, al suo posto c'e' la frase che spiega cosa la
 * sblocca. Il principale ha una frase sola, perche' il motivo e' uno.
 */
@Composable
private fun AzioniConto(
    voce: VoceConto,
    onArchivia: (Boolean) -> Unit,
    onElimina: () -> Unit
) {
    if (voce.principale) {
        Spacer(Modifier.height(8.dp))
        Spiegazione(stringResource(R.string.conto_principale_fisso))
        return
    }

    when {
        // Riattivare si puo' sempre: e' tornare a una cosa che era permessa.
        voce.conto.archiviato -> {
            Spacer(Modifier.height(8.dp))
            AzioneSecondaria(
                icona = Icons.Default.Unarchive,
                testo = stringResource(R.string.azione_riattiva_conto),
                onClick = { onArchivia(false) }
            )
        }
        voce.archiviabile -> {
            Spacer(Modifier.height(8.dp))
            AzioneSecondaria(
                icona = Icons.Default.Archive,
                testo = stringResource(R.string.azione_archivia_conto),
                onClick = { onArchivia(true) }
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.conto_archivia_spiegazione),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        else -> {
            Spacer(Modifier.height(8.dp))
            Spiegazione(
                pluralStringResource(
                    R.plurals.conto_non_archiviabile,
                    voce.ricorrenzeAttive,
                    voce.ricorrenzeAttive
                )
            )
        }
    }

    Spacer(Modifier.height(8.dp))
    when {
        voce.eliminabile -> AzioneSecondaria(
            icona = Icons.Default.Delete,
            testo = stringResource(R.string.azione_elimina_conto),
            onClick = onElimina
        )
        // Le operazioni prima delle ricorrenze: sono il motivo piu' comune, e
        // la frase che le riguarda porta anche la via d'uscita (archiviare).
        voce.operazioni > 0 -> Spiegazione(
            pluralStringResource(R.plurals.conto_non_eliminabile, voce.operazioni, voce.operazioni)
        )
        else -> Spiegazione(
            pluralStringResource(R.plurals.conto_con_ricorrenze, voce.ricorrenze, voce.ricorrenze)
        )
    }
}

/**
 * "Quanto c'e' davvero?": si scrive il saldo vero, e l'app fa la differenza.
 *
 * Si chiede il saldo e non la differenza perche' la differenza e' proprio il
 * calcolo che l'utente faceva a mano per inventarsi una spesa, ed e' quello
 * che questa finestra esiste per togliergli. Prima di confermare si vede
 * quanto verra' registrato: un numero che compare in elenco senza che
 * l'utente l'abbia mai scritto deve almeno essere stato visto.
 *
 * Con la conferma si chiude la finestra, non il form del conto: sotto il
 * pulsante il saldo dell'app diventa quello appena scritto, ed e' la conferma
 * piu' diretta che sia andata.
 */
@Composable
private fun SistemaSaldo(
    saldoSecondoLApp: Long,
    onAnnulla: () -> Unit,
    onConferma: (saldoVero: Long) -> Unit
) {
    // Stesso schema del saldo iniziale: un numero senza segno e due pulsanti,
    // perche' su alcune tastiere il meno non c'e' (vedi sopra). Il verso parte
    // da quello del saldo di adesso: chi ha la carta in rosso scrivera' quasi
    // certamente un altro rosso.
    var testo by rememberSaveable { mutableStateOf("") }
    var inRosso by rememberSaveable { mutableStateOf(saldoSecondoLApp < 0) }

    // Regola 15: vuoto non e' sbagliato, spegne e basta.
    val letto = if (testo.isBlank()) null else parseImportoInCentesimi(testo)
    val illeggibile = testo.isNotBlank() && letto == null
    val saldoVero = letto?.let { if (inRosso) -it else it }
    // Una sottrazione, non un calcolo sui dati: la regola 3 riguarda i giri
    // sulle liste, che qui non ci sono.
    val differenza = saldoVero?.let { it - saldoSecondoLApp }

    AlertDialog(
        onDismissRequest = onAnnulla,
        title = { Text(stringResource(R.string.sistema_saldo_titolo)) },
        text = {
            Column {
                Text(
                    stringResource(
                        R.string.sistema_saldo_spiegazione,
                        saldoSecondoLApp.formattaEuro()
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(16.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !inRosso,
                        onClick = { inRosso = false },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) {
                        Text(stringResource(R.string.saldo_in_positivo))
                    }
                    SegmentedButton(
                        selected = inRosso,
                        onClick = { inRosso = true },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) {
                        Text(stringResource(R.string.saldo_in_rosso))
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = testo,
                    onValueChange = { testo = it },
                    label = { Text(stringResource(R.string.campo_saldo_vero)) },
                    suffix = { Text(stringResource(R.string.simbolo_euro)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = illeggibile,
                    supportingText = {
                        when {
                            illeggibile -> Text(stringResource(R.string.importo_non_valido))
                            differenza == null -> Unit
                            differenza == 0L -> Text(stringResource(R.string.sistema_saldo_gia_giusto))
                            else -> Text(
                                stringResource(
                                    R.string.sistema_saldo_differenza,
                                    stringResource(
                                        if (differenza > 0) R.string.importo_accredito
                                        else R.string.importo_addebito,
                                        abs(differenza).formattaEuro()
                                    )
                                )
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { saldoVero?.let(onConferma) },
                // Spento anche quando la differenza e' zero: confermare non
                // farebbe niente, e un pulsante che non fa niente sembra rotto.
                enabled = differenza != null && differenza != 0L
            ) {
                Text(stringResource(R.string.azione_sistema))
            }
        },
        dismissButton = {
            TextButton(onClick = onAnnulla) {
                Text(stringResource(R.string.azione_annulla))
            }
        }
    )
}

@Composable
internal fun AzioneSecondaria(icona: ImageVector, testo: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Icon(icona, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(testo, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
internal fun Spiegazione(testo: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(14.dp)
    ) {
        Text(
            testo,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * L'icona proposta a un conto nuovo. Il portafoglio e non la banca, che e'
 * gia' del conto principale: il secondo conto che si crea e' quasi sempre
 * quello dei contanti o di una carta.
 */
internal const val ICONA_CONTO_NUOVO = "portafoglio"
