package com.matteo.spese.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
 * al titolo e alla presenza del pulsante che elimina. Un form solo invece di due
 * quasi identici, per lo stesso motivo di NuovoMovimentoSheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModificaCategoriaSheet(
    voce: VoceCategoria?,
    altre: List<VoceCategoria>,
    onChiudi: () -> Unit,
    onSalva: (nome: String, icona: String, coloreArgb: Int, verso: Verso) -> Unit,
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

            // L'eliminazione compare solo su una categoria che esiste gia'.
            if (voce != null) {
                Spacer(Modifier.height(8.dp))

                if (voce.eliminabile) {
                    OutlinedButton(
                        onClick = onElimina,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            stringResource(R.string.azione_elimina_categoria),
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                } else {
                    // Niente pulsante spento e basta: un pulsante grigio non
                    // dice perche' e' grigio. Qui il motivo e' scritto, con il
                    // numero esatto, perche' e' l'unica informazione che
                    // permette all'utente di sbloccarsi.
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(14.dp)
                    ) {
                        Text(
                            pluralStringResource(
                                R.plurals.categoria_non_eliminabile,
                                voce.operazioni,
                                voce.operazioni
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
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
