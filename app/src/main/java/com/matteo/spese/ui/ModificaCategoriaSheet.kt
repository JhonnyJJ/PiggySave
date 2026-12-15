package com.matteo.spese.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

import com.matteo.spese.R
import com.matteo.spese.data.Verso

/**
 * Il form di una categoria, usato sia per crearne una sia per modificarla.
 *
 * `voce` null significa "nuova": e' l'unica differenza fra i due casi, insieme
 * al titolo e alla presenza dei pulsanti che eliminano o archiviano. Un form solo invece di due
 * quasi identici, per lo stesso motivo di NuovoMovimentoSheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModificaCategoriaSheet(
    voce: VoceCategoria?,
    altre: List<VoceCategoria>,
    onChiudi: () -> Unit,
    onSalva: (nome: String, icona: String, coloreArgb: Int, verso: Verso) -> Unit,
    onArchivia: (Boolean) -> Unit,
    onElimina: () -> Unit
) {
    val statoSheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scuro = sfondoScuro()
    val categoria = voce?.categoria

    // rememberSaveable con una chiave sull'id: se ruoti il telefono col form
    // aperto non perdi quello che hai scritto, ma aprendo una categoria diversa
    // i campi ripartono dai suoi valori invece di restare su quelli di prima.
    var nome by rememberSaveable(categoria?.id) {
        mutableStateOf(categoria?.nome ?: "")
    }
    var icona by rememberSaveable(categoria?.id) {
        mutableStateOf(categoria?.icona ?: ICONE.keys.first())
    }
    var colore by rememberSaveable(categoria?.id) {
        mutableStateOf(categoria?.coloreArgb ?: TAVOLOZZA.first())
    }
    // USCITA come partenza per una categoria nuova: e' quello che sono quasi
    // tutte, ed e' quello che erano tutte fino alla versione 4 del database.
    var verso by rememberSaveable(categoria?.id) {
        mutableStateOf(categoria?.verso ?: Verso.USCITA)
    }
    // Vuoto e gia' usato sono due cose diverse, e vanno tenute separate: al
    // primo giro il nome e' per forza vuoto, e mostrare li' "c'e' gia' una
    // categoria con questo nome" sarebbe un rimprovero per una colpa
    // inesistente. Il campo vuoto spegne Salva e basta, senza dire niente.
    val vuoto = nome.isBlank()
    val nomeOccupato = !vuoto && !altre.nomeLibero(nome, sePropria = categoria?.id)
    val puoSalvare = !vuoto && !nomeOccupato

    ModalBottomSheet(onDismissRequest = onChiudi, sheetState = statoSheet) {
        Column(
            Modifier
                .fillMaxWidth()
                // Una quarantina di icone, diciotto colori, i cursori e tre
                // campi: su uno schermo piccolo, o con i caratteri di sistema
                // ingranditi, il pulsante Salva finirebbe sotto il bordo e la
                // categoria non si potrebbe salvare. Il foglio si trascina, ma
                // non scorre da solo.
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                stringResource(
                    if (categoria == null) R.string.nuova_categoria
                    else R.string.modifica_categoria
                ),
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
                    if (nomeOccupato) Text(stringResource(R.string.nome_gia_usato))
                },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(20.dp))
            Text(
                stringResource(R.string.campo_verso_categoria),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.height(8.dp))

            // Tre scelte e non una spunta "vale anche per le entrate": con la
            // spunta, "solo entrate" si direbbe togliendo il verso principale,
            // che non e' una cosa che si possa scrivere su un interruttore.
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                Verso.entries.forEachIndexed { indice, scelta ->
                    SegmentedButton(
                        selected = verso == scelta,
                        onClick = { verso = scelta },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = indice,
                            count = Verso.entries.size
                        )
                    ) {
                        Text(stringResource(etichettaVerso(scelta)))
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Text(
                stringResource(R.string.campo_icona),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.height(8.dp))

            SceltaIcona(icona = icona, colore = colore, scuro = scuro, onIcona = { icona = it })

            Spacer(Modifier.height(20.dp))
            Text(
                stringResource(R.string.campo_colore),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.height(8.dp))

            SceltaColore(
                colore = colore,
                scuro = scuro,
                onColore = { colore = it },
                chiave = categoria?.id
            )

            Spacer(Modifier.height(24.dp))

            Button(
                onClick = { onSalva(nome, icona, colore, verso) },
                enabled = puoSalvare,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.azione_salva))
            }

            // Le azioni compaiono solo su una categoria che esiste gia'.
            if (voce != null) {
                AzioniCategoria(voce, onArchivia = onArchivia, onElimina = onElimina)
            }
        }
    }
}

/**
 * Eliminare, archiviare o riattivare, o il motivo per cui non si puo'.
 *
 * Una categoria che nessuna operazione usa si elimina e basta. Una in uso si
 * archivia: e' il suo modo di essere eliminata senza portarsi via la storia
 * (vedi Categoria.archiviata). Come per i conti, dove un'azione non e'
 * permessa c'e' la frase che dice cosa la sblocca, non un pulsante spento.
 */
@Composable
private fun AzioniCategoria(
    voce: VoceCategoria,
    onArchivia: (Boolean) -> Unit,
    onElimina: () -> Unit
) {
    when {
        // Riattivare si puo' sempre: e' tornare a una cosa che era permessa.
        voce.categoria.archiviata -> {
            Spacer(Modifier.height(8.dp))
            AzioneSecondaria(
                icona = Icons.Default.Unarchive,
                testo = stringResource(R.string.azione_riattiva_categoria),
                onClick = { onArchivia(false) }
            )
        }
        // Libera: basta il pulsante qui sotto, archiviarla non servirebbe a
        // niente perche' non c'e' nessuna storia da conservare.
        voce.eliminabile -> Unit
        voce.archiviabile -> {
            Spacer(Modifier.height(8.dp))
            AzioneSecondaria(
                icona = Icons.Default.Archive,
                testo = stringResource(R.string.azione_archivia_categoria),
                onClick = { onArchivia(true) }
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.categoria_archivia_spiegazione),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        else -> {
            Spacer(Modifier.height(8.dp))
            Spiegazione(
                pluralStringResource(
                    R.plurals.categoria_non_archiviabile,
                    voce.ricorrenzeAttive,
                    voce.ricorrenzeAttive
                )
            )
        }
    }

    if (voce.eliminabile) {
        Spacer(Modifier.height(8.dp))
        AzioneSecondaria(
            icona = Icons.Default.Delete,
            testo = stringResource(R.string.azione_elimina_categoria),
            onClick = onElimina
        )
    }
}

/**
 * Come si chiama ogni verso a schermo.
 *
 * `when` e non una mappa, per la stessa ragione di `etichettaDi` in
 * ImpostazioniScreen: aggiungendo un valore a Verso, una mappa lo ignorerebbe in
 * silenzio e il pulsante uscirebbe senza scritta, mentre questo non compila
 * finche' non gli si da' un'etichetta.
 */
internal fun etichettaVerso(verso: Verso): Int = when (verso) {
    Verso.USCITA -> R.string.verso_uscite
    Verso.ENTRATA -> R.string.verso_entrate
    Verso.ENTRAMBI -> R.string.verso_entrambi
}
